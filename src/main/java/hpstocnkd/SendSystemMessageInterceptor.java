package hpstocnkd;

import net.bytebuddy.implementation.bind.annotation.Argument;
import net.bytebuddy.implementation.bind.annotation.This;

import java.lang.reflect.Method;

/**
 * 拦截旧端的单参数发消息调用：
 *   con.sendSystemMessage("欢迎进服")
 *
 * 转发到新端的双参数方法：
 *   con.sendSystemMessage("欢迎进服", SystemMessageTextMode.DEFAULT)
 */
public class SendSystemMessageInterceptor {

    private static Method target;
    private static Object defaultMode;

    static {
        try {
            Class<?> modeClass = Class.forName("net.rwhps.server.util.game.SystemMessageTextMode");
            defaultMode = modeClass.getField("DEFAULT").get(null);
        } catch (Exception e) {
            throw new ExceptionInInitializerError("HPSToCnkd: 无法加载 SystemMessageTextMode：" + e);
        }
    }

    public static void sendSystemMessage(@This Object self, @Argument(0) String msg) {
        if (target == null) {
            try {
                target = self.getClass().getMethod("sendSystemMessage", String.class, defaultMode.getClass());
            } catch (NoSuchMethodException e) {
                throw new RuntimeException("HPSToCnkd: 未找到目标方法 sendSystemMessage(String, SystemMessageTextMode)", e);
            }
        }
        try {
            target.invoke(self, msg, defaultMode);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
