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
 * 修复条目从外部配置文件 {@code hps-to-cnkd.json} 加载，社区可直接编辑
 * 该文件追加新修复，无需修改 Java 源码、无需重新编译整个项目。
 *
 * 配置文件格式参考 {@code hps-to-cnkd.json}。
 *
 * 配置文件缺失或解析失败时启动即失败（fail fast）：
 * 统一只认 JSON，不保留内置兜底条目，避免兜底行为与线上配置悄悄分叉。
 */
public class FixRegistry {
    public static final List<CompatEntry> FIXES = new ArrayList<>();

    private static final String CONFIG_FILE = "hps-to-cnkd.json";
    private static final Gson GSON = new Gson();

    static {
        List<CompatEntry> loaded = loadFromConfigFile();
        if (loaded == null || loaded.isEmpty()) {
            throw new IllegalStateException(
                "[HPSToCnkd] 未找到配置文件 " + CONFIG_FILE + " 或其内容为空，"
                + "无法确定修复条目。请将 hps-to-cnkd.json 放到服务端启动目录后重启。");
        }
        FIXES.addAll(loaded);
        System.out.println("[HPSToCnkd] 已从 " + CONFIG_FILE + " 加载 " + loaded.size() + " 条修复");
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
                // mode 缺省为 ADD（补出缺失的旧方法）；REPLACE 用于重写目标类里仍然存在的旧方法。
                CompatEntry.Mode mode = CompatEntry.Mode.ADD;
                if (o.has("mode") && !o.get("mode").isJsonNull()) {
                    mode = CompatEntry.Mode.valueOf(o.get("mode").getAsString().trim().toUpperCase());
                }
                list.add(new CompatEntry(targetClass, oldMethod, oldParamTypes, returnType, newMethod, newParamTypes, defaultArgs, mode));
            }
            return list;
        } catch (Exception e) {
            System.err.println("[HPSToCnkd] 加载配置文件 " + CONFIG_FILE + " 失败：" + e.getMessage());
            return null;
        }
    }
}
