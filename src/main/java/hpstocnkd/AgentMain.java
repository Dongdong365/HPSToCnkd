package hpstocnkd;

import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.implementation.MethodDelegation;
import net.bytebuddy.matcher.ElementMatchers;
import net.bytebuddy.utility.JavaModule;

import java.lang.instrument.Instrumentation;
import java.util.Arrays;

/**
 * HPSToCnkd 前置补丁 Agent。
 *
 * 在服务器启动时通过 -javaagent 注入，在目标类加载时动态补上缺失的旧方法，
 * 让 RW-HPS 时代的老插件在 CNKD-NEXT 服务器上无需修改源码即可运行。
 *
 * 设计目标：社区通用。所有修复都复用 {@link GenericForwardingInterceptor}，
 * 社区只需在 {@link FixRegistry} 中注册条目（或编辑 hps-to-cnkd.json），无需编写新的拦截器。
 *
 * <p>关键实现细节（踩过的坑）：</p>
 * <ul>
 *   <li>{@link CompatEntry} 的类型是<b>懒加载</b>的，必须在 transform 回调里
 *       先用目标类的 ClassLoader 调 {@code resolve()}，否则 transform 抛 NPE，
 *       ByteBuddy 静默回退原始字节码，补丁等于没打。</li>
 *   <li>要补的是<b>旧方法</b>（oldMethod + oldParamTypes）。若误用 newParamTypes，
 *       会与已存在的新方法签名冲突，补丁失效或类验证失败。</li>
 *   <li>接口（interface）不能用 defineMethod+MethodDelegation 补方法——会生成抽象方法，
 *       所有实现类直接 ClassFormatError。老插件经接口类型发起的 INVOKEINTERFACE
 *       调用会按 JVMS 5.4.3.5 自动解析到唯一实现类的同名方法，所以条目只需指向实现类
 *       （如 GameVersionServer）；接口条目在此被显式跳过并提示。</li>
 *   <li>transform 失败不再静默：挂了带日志的 Listener，onError 直接打到 stderr，
 *       控制台能看到"[HPSToCnkd] 补丁失败"行。</li>
 * </ul>
 */
public class AgentMain {
    public static void premain(String agentArgs, Instrumentation inst) {
        System.out.println("[HPSToCnkd] Agent 启动，已注册修复条目：" + FixRegistry.FIXES.size());

        // 向通用拦截器注册所有条目
        for (CompatEntry entry : FixRegistry.FIXES) {
            GenericForwardingInterceptor.register(entry);
        }

        // 为每个条目安装字节码补丁
        for (final CompatEntry entry : FixRegistry.FIXES) {
            new AgentBuilder.Default()
                .with(new LoggingListener(entry.targetClassName()))
                .type(ElementMatchers.named(entry.targetClassName()))
                .transform((builder, typeDescription, classLoader, module, protectionDomain) -> {
                    // 关键 1: 条目类型懒加载，必须先按目标类的 ClassLoader 解析。
                    // 不 resolve 就 ForLoadedType.of(null) / Arrays.stream(null) 会 NPE，
                    // 导致 ByteBuddy 静默使用原始字节码（补丁未生效但日志看似正常）。
                    entry.resolve(classLoader);

                    // 关键 2: 补的是旧方法 —— 旧名 + 旧参数，方法体转发到新方法并补齐默认参数。
                    TypeDescription returnType = TypeDescription.ForLoadedType.of(entry.returnType());
                    TypeDescription[] oldParams = Arrays.stream(entry.oldParamTypes())
                            .map(TypeDescription.ForLoadedType::of)
                            .toArray(TypeDescription[]::new);

                    // 关键 3: 目标是接口时，"带方法体 + public + 非 abstract" 即 Java 8 default 方法。
                    // MethodDelegation 已提供方法体，ByteBuddy 会在接口上把该方法写为 default（ACC_DUMMY），
                    // 老插件经接口类型发起的 INVOKEINTERFACE 只查接口方法表，只有接口上存在同名
                    // 同签名方法调用才能链接成功；只补实现类对接口调用无效。
                    // entry.modifiers() 恒为 PUBLIC(0x0001)，对接口正好构成 default 方法。
                    int modFlags = entry.modifiers();

                    System.out.println("[HPSToCnkd] 正在修补 " + entry.targetClassName()
                            + "#" + entry.oldMethodName() + Arrays.toString(entry.oldParamTypes())
                            + (typeDescription.isInterface() ? " (default)" : "")
                            + " -> " + entry.newMethodName() + Arrays.toString(entry.newParamTypes()));

                    if (entry.mode() == CompatEntry.Mode.REPLACE) {
                        // REPLACE: 旧方法在目标类里仍然存在（老插件调得到，不缺方法），
                        // 但行为不对（如 CallManage.sendSystemMessage(String) 把换行折叠掉了）。
                        // 这里重写该方法的方法体，转发到新方法并补齐默认参数。
                        // Kotlin 的 final 方法在字节码层面并非 ACC_FINAL 语义上的不可重写，
                        // ByteBuddy 可直接改写其方法体。
                        System.out.println("[HPSToCnkd]   (重定向已有方法体: " + entry.oldMethodName() + ")");
                        // 按参数**类型**精确匹配，避免误伤目标类上参数个数相同的其它重载
                        // （如 CallManage 同时有 sendSystemMessage(String) 与 (String, Object...)）。
                        return builder.method(
                                ElementMatchers.named(entry.oldMethodName())
                                        .and(ElementMatchers.takesArguments(oldParams))
                        ).intercept(MethodDelegation.to(GenericForwardingInterceptor.class));
                    }

                    return builder.defineMethod(
                            entry.oldMethodName(),
                            returnType,
                            modFlags
                    ).withParameters(oldParams)
                     .intercept(MethodDelegation.to(GenericForwardingInterceptor.class));
                })
                .installOn(inst);
        }

        System.out.println("[HPSToCnkd] Agent 安装完成，就绪。");
    }

    /** 让 transform 失败可见（ByteBuddy 默认在没有日志框架时静默吞掉失败）。 */
    private static class LoggingListener implements AgentBuilder.Listener {
        private final String target;

        LoggingListener(String target) {
            this.target = target;
        }

        @Override
        public void onDiscovery(String type, ClassLoader classLoader, JavaModule module, boolean loaded) {
        }

        @Override
        public void onTransformation(TypeDescription typeDescription, ClassLoader classLoader,
                                    JavaModule module, boolean loaded, DynamicType dynamicType) {
            System.out.println("[HPSToCnkd] 补丁已生效: " + typeDescription.getName());
        }

        @Override
        public void onIgnored(TypeDescription typeDescription, ClassLoader classLoader,
                              JavaModule module, boolean loaded) {
        }

        @Override
        public void onError(String type, ClassLoader classLoader, JavaModule module,
                            boolean loaded, Throwable thrown) {
            System.err.println("[HPSToCnkd] 补丁失败: " + target + " -> " + thrown);
            thrown.printStackTrace(System.err);
        }

        @Override
        public void onComplete(String type, ClassLoader classLoader, JavaModule module, boolean loaded) {
        }
    }
}
