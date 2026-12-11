package hpstocnkd;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 兼容修复注册表。
 *
 * 修复条目优先从外部配置文件 {@code hps-to-cnkd.json} 加载，社区可直接编辑
 * 该文件追加新修复，无需修改 Java 源码、无需重新编译整个项目。
 *
 * 配置文件格式参考 {@code hps-to-cnkd.json}。
 *
 * 若外部配置文件缺失或解析失败，回退到内置默认列表（作为兜底）。
 */
public class FixRegistry {
    public static final List<CompatEntry> FIXES = new ArrayList<>();

    private static final String CONFIG_FILE = "hps-to-cnkd.json";
    private static final Gson GSON = new Gson();

    static {
        List<CompatEntry> loaded = loadFromConfigFile();
        if (loaded != null && !loaded.isEmpty()) {
            FIXES.addAll(loaded);
            System.out.println("[HPSToCnkd] 已从 " + CONFIG_FILE + " 加载 " + loaded.size() + " 条修复");
        } else {
            loadDefaults();
            System.out.println("[HPSToCnkd] 未找到配置文件或内容为空，使用内置默认修复：" + FIXES.size() + " 条");
        }
    }

    private static List<CompatEntry> loadFromConfigFile() {
        File f = new File(CONFIG_FILE);
        if (!f.exists()) {
            return null;
        }
        try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            JsonArray arr = root.getAsJsonArray("fixes");
            if (arr == null) return null;
            List<CompatEntry> list = new ArrayList<>();
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                String targetClass = o.get("targetClass").getAsString();
                String oldMethod = o.get("oldMethod").getAsString();
                JsonArray oldParams = o.getAsJsonArray("oldParamTypes");
                String[] oldParamTypes = new String[oldParams.size()];
                for (int i = 0; i < oldParams.size(); i++) {
                    oldParamTypes[i] = oldParams.get(i).getAsString();
                }
                String returnType = o.get("returnType").getAsString();
                String newMethod = o.get("newMethod").getAsString();
                JsonArray newParams = o.getAsJsonArray("newParamTypes");
                String[] newParamTypes = new String[newParams.size()];
                for (int i = 0; i < newParams.size(); i++) {
                    newParamTypes[i] = newParams.get(i).getAsString();
                }
                String[] defaultArgs = null;
                if (o.has("defaultArgs") && !o.get("defaultArgs").isJsonNull()) {
                    JsonArray da = o.getAsJsonArray("defaultArgs");
                    defaultArgs = new String[da.size()];
                    for (int i = 0; i < da.size(); i++) {
                        defaultArgs[i] = da.get(i).isJsonNull() ? null : da.get(i).getAsString();
                    }
                }
                list.add(new CompatEntry(targetClass, oldMethod, oldParamTypes, returnType, newMethod, newParamTypes, defaultArgs));
            }
            return list;
        } catch (Exception e) {
            System.err.println("[HPSToCnkd] 加载配置文件 " + CONFIG_FILE + " 失败：" + e.getMessage());
            return null;
        }
    }

    private static void loadDefaults() {
        FIXES.add(new CompatEntry(
            "net.rwhps.server.game.player.PlayerHess",
            "sendSystemMessage",
            new String[]{"java.lang.String"},
            "void",
            "sendSystemMessage",
            new String[]{"java.lang.String", "net.rwhps.server.util.game.SystemMessageTextMode"},
            new String[]{"net.rwhps.server.util.game.SystemMessageTextMode#DEFAULT"}
        ));
        // 接口条目：AgentMain 会识别并跳过（接口的旧方法调用按 JVMS 5.4.3.5
        // 自动解析到唯一实现类上的同签名方法），保留此行仅为文档化说明。
        FIXES.add(new CompatEntry(
            "net.rwhps.server.net.core.server.AbstractNetConnectServer",
            "sendSystemMessage",
            new String[]{"java.lang.String"},
            "void",
            "sendSystemMessage",
            new String[]{"java.lang.String", "net.rwhps.server.util.game.SystemMessageTextMode"},
            new String[]{"net.rwhps.server.util.game.SystemMessageTextMode#DEFAULT"}
        ));
        FIXES.add(new CompatEntry(
            "net.rwhps.server.plugin.internal.headless.inject.net.GameVersionServer",
            "sendSystemMessage",
            new String[]{"java.lang.String"},
            "void",
            "sendSystemMessage",
            new String[]{"java.lang.String", "net.rwhps.server.util.game.SystemMessageTextMode"},
            new String[]{"net.rwhps.server.util.game.SystemMessageTextMode#DEFAULT"}
        ));
    }
}
