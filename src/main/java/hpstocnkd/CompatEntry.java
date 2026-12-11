package hpstocnkd;

import java.lang.reflect.Modifier;

/**
 * 单条兼容修复记录。
 *
 * 描述一个 RW-HPS 旧方法在 CNKD-NEXT 中缺失，需要 Agent 在目标类加载时临时补上的情况。
 * 所有类型名均以字符串形式存储，在拦截器首次调用时才通过目标对象的 ClassLoader 懒加载，
 * 避免 Agent 类加载器在 premain 阶段找不到服务端类。
 *
 * 社区开发者可在 {@link FixRegistry} 中追加新条目，无需修改 AgentMain。
 */
public class CompatEntry {

    private final String targetClassName;
    private final String oldMethodName;
    private final String[] oldParamTypeNames;   // 旧方法参数类型名，如 {"java.lang.String"}
    private final String returnTypeName;        // 旧方法返回类型名，如 "void" 或 "java.lang.Void"
    /** 新端等价方法的名称（同一类上） */
    private final String newMethodName;
    /** 新端等价方法的参数类型名 */
    private final String[] newParamTypeNames;
    /** 新端方法中多出参数的默认值规范，格式：
     *  - "CLASSNAME#FIELDNAME"：取该类的静态字段值（如枚举常量）
     *  - 其他：按字符串字面量处理 */
    private final String[] defaultArgSpecs;

    /**
     * 补丁模式：
     *  - {@link Mode#ADD}（默认）：目标类<b>缺失</b>旧方法，用 defineMethod 补出并转发到新方法。
     *  - {@link Mode#REPLACE}：目标类<b>仍有</b>旧方法（老插件能正常调用，不缺方法），
     *    但旧方法的行为不符合预期（如把换行折叠掉了），需要重写其方法体转发到新方法。
     */
    private final Mode mode;

    public enum Mode {
        ADD,
        REPLACE
    }

    // ---- 懒加载缓存 ----
    private volatile Class<?>[] oldParamTypes;
    private volatile Class<?> returnType;
    private volatile Class<?>[] newParamTypes;
    private volatile Object[] defaultArgs;
    private volatile boolean resolved;

    public CompatEntry(String targetClassName, String oldMethodName,
                       String[] oldParamTypeNames, String returnTypeName,
                       String newMethodName, String[] newParamTypeNames,
                       String[] defaultArgSpecs) {
        this(targetClassName, oldMethodName, oldParamTypeNames, returnTypeName,
             newMethodName, newParamTypeNames, defaultArgSpecs, Mode.ADD);
    }

    public CompatEntry(String targetClassName, String oldMethodName,
                       String[] oldParamTypeNames, String returnTypeName,
                       String newMethodName, String[] newParamTypeNames,
                       String[] defaultArgSpecs, Mode mode) {
        this.targetClassName = targetClassName;
        this.oldMethodName = oldMethodName;
        this.oldParamTypeNames = oldParamTypeNames;
        this.returnTypeName = returnTypeName;
        this.newMethodName = newMethodName;
        this.newParamTypeNames = newParamTypeNames;
        this.defaultArgSpecs = defaultArgSpecs;
        this.mode = mode;
    }

    public String targetClassName() { return targetClassName; }
    public String oldMethodName() { return oldMethodName; }
    public String[] oldParamTypeNames() { return oldParamTypeNames; }
    public String returnTypeName() { return returnTypeName; }
    public String newMethodName() { return newMethodName; }
    public String[] newParamTypeNames() { return newParamTypeNames; }
    public String[] defaultArgSpecs() { return defaultArgSpecs; }
    public Mode mode() { return mode; }

    /** 使用给定的 ClassLoader 懒加载并缓存所有类型与参数值。 */
    public void resolve(ClassLoader cl) {
        if (resolved) return;
        synchronized (this) {
            if (resolved) return;
            oldParamTypes = resolveTypes(oldParamTypeNames, cl);
            returnType = resolveType(returnTypeName, cl);
            newParamTypes = resolveTypes(newParamTypeNames, cl);
            defaultArgs = resolveDefaultArgs(defaultArgSpecs, cl);
            resolved = true;
        }
    }

    public Class<?>[] oldParamTypes() { return oldParamTypes; }
    public Class<?> returnType() { return returnType; }
    public Class<?>[] newParamTypes() { return newParamTypes; }
    public Object[] defaultArgs() { return defaultArgs; }

    public int modifiers() {
        return Modifier.PUBLIC;
    }

    /* ---------- 内部解析工具 ---------- */

    private static Class<?>[] resolveTypes(String[] names, ClassLoader cl) {
        Class<?>[] out = new Class<?>[names.length];
        for (int i = 0; i < names.length; i++) {
            out[i] = resolveType(names[i], cl);
        }
        return out;
    }

    private static Class<?> resolveType(String name, ClassLoader cl) {
        if ("void".equals(name)) return void.class;
        if ("boolean".equals(name)) return boolean.class;
        if ("byte".equals(name)) return byte.class;
        if ("char".equals(name)) return char.class;
        if ("short".equals(name)) return short.class;
        if ("int".equals(name)) return int.class;
        if ("long".equals(name)) return long.class;
        if ("float".equals(name)) return float.class;
        if ("double".equals(name)) return double.class;
        try {
            return Class.forName(name, false, cl);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("HPSToCnkd: 无法加载类 " + name, e);
        }
    }

    private static Object[] resolveDefaultArgs(String[] specs, ClassLoader cl) {
        if (specs == null) return new Object[0];
        Object[] out = new Object[specs.length];
        for (int i = 0; i < specs.length; i++) {
            String spec = specs[i];
            if (spec != null && spec.contains("#")) {
                String[] parts = spec.split("#", 2);
                try {
                    Class<?> fieldClass = Class.forName(parts[0], false, cl);
                    java.lang.reflect.Field field = fieldClass.getField(parts[1]);
                    out[i] = field.get(null);
                } catch (Exception e) {
                    throw new IllegalStateException(
                        "HPSToCnkd: 无法解析默认参数规范 '" + spec + "'", e);
                }
            } else {
                out[i] = spec; // 字符串字面量
            }
        }
        return out;
    }
}
