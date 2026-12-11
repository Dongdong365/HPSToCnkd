package hpstocnkd;

import net.bytebuddy.implementation.bind.annotation.AllArguments;
import net.bytebuddy.implementation.bind.annotation.Origin;
import net.bytebuddy.implementation.bind.annotation.RuntimeType;
import net.bytebuddy.implementation.bind.annotation.This;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 通用转发拦截器。
 *
 * 所有兼容修复复用这一个拦截器。旧方法被调用时，它会通过反射调用
 * 新端的等价方法，并自动补上缺失的默认参数。社区无需为每个新修复
 * 编写新的拦截器类，只需在 {@link FixRegistry} 中注册条目即可。
 */
public class GenericForwardingInterceptor {

    /**
     * 条目表。键为 "类名#方法名/参数个数" —— 同一类上的同名重载若参数不同，
     * 转发参数个数也不同（oldParamTypes 决定 defaultArgs 的填补方式），
     * 故键里带上参数个数区分，避免互相覆盖。
     */
    private static final Map<String, CompatEntry> ENTRIES = new ConcurrentHashMap<>();

    /** 由 AgentMain 在安装前注册所有修复条目。 */
    static void register(CompatEntry entry) {
        // 注意：此处条目尚未 resolve()，oldParamTypes() 还是 null，
        // 必须用声明里的参数个数（oldParamTypeNames.length）来建键。
        ENTRIES.put(key(entry.targetClassName(), entry.oldMethodName(),
                        entry.oldParamTypeNames().length), entry);
    }

    private static String key(String className, String methodName, int paramCount) {
        return className + "#" + methodName + "/" + paramCount;
    }

    @RuntimeType
    public static Object forward(@This Object self,
                                 @Origin Method origin,
                                 @AllArguments Object[] allArgs) {
        CompatEntry entry = lookup(origin, allArgs.length);
        String displayKey = origin.getDeclaringClass().getName() + "#" + origin.getName();
        if (entry == null) {
            throw new IllegalStateException("HPSToCnkd: 未注册该兼容条目：" + displayKey);
        }

        // 用目标对象的 ClassLoader 懒加载条目所需的类型（Agent 类加载器看不到服务端类）
        entry.resolve(self.getClass().getClassLoader());

        // 把旧参数和默认参数合并成新方法的完整参数列表
        int oldCount = allArgs.length;
        int newCount = entry.newParamTypes().length;
        Object[] combined = new Object[newCount];
        System.arraycopy(allArgs, 0, combined, 0, Math.min(oldCount, newCount));
        int defaultStart = Math.min(oldCount, newCount);
        Object[] defaults = entry.defaultArgs();
        for (int i = defaultStart; i < newCount; i++) {
            combined[i] = defaults[i - defaultStart];
        }

        try {
            Method target = self.getClass().getMethod(entry.newMethodName(), entry.newParamTypes());
            return target.invoke(self, combined);
        } catch (Exception e) {
            throw new RuntimeException("HPSToCnkd: 转发失败：" + displayKey, e);
        }
    }

    /**
     * 按 "类名#方法名/参数个数" 找条目。
     *
     * REPLACE 模式下 @Origin 的 declaringClass 可能与条目登记的类不同
     * （重写的是继承而来的方法体），故先按声明类精确查，再按
     * 方法名+参数个数回退查。
     */
    private static CompatEntry lookup(Method origin, int argCount) {
        CompatEntry entry = ENTRIES.get(
                key(origin.getDeclaringClass().getName(), origin.getName(), argCount));
        if (entry != null) {
            return entry;
        }
        return ENTRIES.get(key(origin.getDeclaringClass().getName(), origin.getName(), -1));
    }
}
