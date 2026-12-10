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

    private static final Map<String, CompatEntry> ENTRIES = new ConcurrentHashMap<>();

    /** 由 AgentMain 在安装前注册所有修复条目。 */
    static void register(CompatEntry entry) {
        ENTRIES.put(entry.targetClassName() + "#" + entry.oldMethodName(), entry);
    }

    @RuntimeType
    public static Object forward(@This Object self,
                                 @Origin Method origin,
                                 @AllArguments Object[] allArgs) {
        String key = origin.getDeclaringClass().getName() + "#" + origin.getName();
        CompatEntry entry = ENTRIES.get(key);
        if (entry == null) {
            throw new IllegalStateException("HPSToCnkd: 未注册该兼容条目：" + key);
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
            throw new RuntimeException("HPSToCnkd: 转发失败：" + key, e);
        }
    }
}
