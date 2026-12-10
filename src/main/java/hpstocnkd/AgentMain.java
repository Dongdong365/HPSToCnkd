package hpstocnkd;

import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.implementation.MethodDelegation;
import net.bytebuddy.matcher.ElementMatchers;

import java.lang.instrument.Instrumentation;
import java.util.Arrays;

/**
 * HPSToCnkd 前置补丁 Agent。
 *
 * 在服务器启动时通过 -javaagent 注入，在目标类加载时动态补上缺失的旧方法，
 * 让 RW-HPS 时代的老插件在 CNKD-NEXT 服务器上无需修改源码即可运行。
 *
 * 设计目标：社区通用。所有修复都复用 {@link GenericForwardingInterceptor}，
 * 社区只需在 {@link FixRegistry} 中注册新条目，无需编写新的拦截器 Java 类。
 */
public class AgentMain {
    public static void premain(String agentArgs, Instrumentation inst) {
        System.out.println("[HPSToCnkd] Agent 启动，已注册修复条目：" + FixRegistry.FIXES.size());

        // 向通用拦截器注册所有条目
        for (CompatEntry entry : FixRegistry.FIXES) {
            GenericForwardingInterceptor.register(entry);
        }

        // 为每个条目安装字节码补丁
        for (CompatEntry entry : FixRegistry.FIXES) {
            new AgentBuilder.Default()
                .type(ElementMatchers.named(entry.targetClassName()))
                .transform((builder, typeDescription, classLoader, module, protectionDomain) -> {
                    System.out.println("[HPSToCnkd] 正在修补 " + entry.targetClassName()
                            + "#" + entry.oldMethodName()
                            + " -> " + entry.newMethodName());
                    TypeDescription returnType = TypeDescription.ForLoadedType.of(entry.returnType());
                    TypeDescription[] paramTypes = Arrays.stream(entry.newParamTypes())
                            .map(TypeDescription.ForLoadedType::of)
                            .toArray(TypeDescription[]::new);
                    return builder.defineMethod(
                            entry.oldMethodName(),
                            returnType,
                            entry.modifiers()
                    ).withParameters(paramTypes)
                     .intercept(MethodDelegation.to(GenericForwardingInterceptor.class));
                })
                .installOn(inst);
        }

        System.out.println("[HPSToCnkd] Agent 安装完成，就绪。");
    }
}
