# 参与 HPSToCnkd 贡献

HPSToCnkd 是一个**通用的方法签名兼容前置补丁（Java Agent）**：它让 RW-HPS 时代的老插件（如 `amazinglobby`）在 CNKD-NEXT 服务端上无需改源码即可继续运行。

绝大多数社区贡献都**不需要修改 Java 源码**——只需编辑配置文件 [`hps-to-cnkd.json`](hps-to-cnkd.json) 追加一条新修复条目，再替换部署 jar 与配置、重启服务端即可。下面按"由易到难"介绍三类贡献路径。

## 贡献路径速查

| 我想…… | 要做的 | 是否改 Java |
| --- | --- | --- |
| 修一个新出现的方法签名不同步 | 编辑 `hps-to-cnkd.json` 追加条目 | 否 |
| 修配置解析 / 拦截器逻辑本身的 bug | 改 `src/main/java/hpstocnkd/` 下对应类并重新打包 | 是 |
| 给框架加新能力（新的转发语义等） | 改 Java 并附说明 | 是 |

**绝大多数需求落在第一行。** 只有在通用转发语义无法表达时，才考虑改 Java。

---

## 一、追加一条新修复（最常见）

### 1. 定位需要补齐的方法

老插件报 `NoSuchMethodError`（或功能"完全没反应"，因为老插件常把异常吞掉）时，从服务端日志里确认：

- 目标类全限定名（`targetClass`）
- 旧方法名（`oldMethod`）与旧参数类型（`oldParamTypes`）
- 新端等价方法名（`newMethod`）与新参数类型（`newParamTypes`）
- 返回类型（`returnType`）

### 2. 在 `hps-to-cnkd.json` 的 `fixes` 数组里追加条目

条目格式：

```json
{
  "targetClass": "net.rwhps.server.some.OtherClass",
  "oldMethod": "oldMethodName",
  "oldParamTypes": ["int", "java.lang.String"],
  "returnType": "boolean",
  "newMethod": "newMethodName",
  "newParamTypes": ["int", "java.lang.String", "boolean"],
  "defaultArgs": [null, "true"],
  "note": "一句话说明这条修复解决什么"
}
```

字段说明：

1. `targetClass` — 要补丁的目标类全限定名
2. `oldMethod` — 旧端已有、新端缺失的方法名
3. `oldParamTypes` — 旧方法的参数类型名数组（**必须与老插件实际调用的签名一致**，否则匹配不上）
4. `returnType` — 旧方法的返回类型名（`"void"`、`"int"`、`"boolean"`，或全限定类名）
5. `newMethod` — 新端等价方法名（与旧方法在同一类上）
6. `newParamTypes` — 新方法的参数类型名数组（比旧方法**多出的参数**用默认值补齐）
7. `defaultArgs` — 针对 `newParamTypes` 中比 `oldParamTypes` 多出来的那部分，逐个给默认值规范：
   - `"类全限定名#字段名"`：取该静态字段的值（如 `net.rwhps.server.util.game.SystemMessageTextMode#DEFAULT`）
   - `null`：用 Java 默认值（对象为 `null`，基本类型为 `0`/`false`）
   - 其他字符串：直接作为字面量
8. `note`（可选）— 方便后来者理解该条目作用

> `defaultArgs` 的元素个数 = `newParamTypes` 比 `oldParamTypes` 多出来的参数个数，且顺序对应**多出来的那部分**，不要重复写旧方法已有的参数。

### 3. 验证

- 编译（无需改动 Java 也能出 jar，但重新打包更稳妥）：`gradlew build`，产物 `build/libs/HPSToCnkd-1.0.0.jar`。
- 部署：把 jar 与 `hps-to-cnkd.json` 放到服务端同目录，启动命令加 `-javaagent`。
- 看到日志 `[HPSToCnkd] 已从 hps-to-cnkd.json 加载 N 条修复`，且 `N` 包含你新增的条目；老插件功能恢复即可。

> Agent 启动时从**当前工作目录**加载 `hps-to-cnkd.json`，需与 jar 同目录；配置文件缺失或解析失败会回退到内置默认列表。

### 4. 提 PR

- 在独立分支改 `hps-to-cnkd.json`，写清：哪个老插件/哪类调用触发了这条、新端等价方法签名、你如何验证。
- 分享日志前去掉凭据、玩家个人信息与私有实例配置。
- 详见下方"PR 规范"。

---

## 二、修改 Java 框架（仅在通用转发语义不够用时）

框架核心：

- [`AgentMain.java`](src/main/java/hpstocnkd/AgentMain.java) — Agent 入口，按 `FixRegistry.FIXES` 安装字节码补丁。
- [`FixRegistry.java`](src/main/java/hpstocnkd/FixRegistry.java) — 从 `hps-to-cnkd.json` 加载条目；缺失时回退内置默认。
- [`CompatEntry.java`](src/main/java/hpstocnkd/CompatEntry.java) — 单条修复记录（类型懒加载）。
- [`GenericForwardingInterceptor.java`](src/main/java/hpstocnkd/GenericForwardingInterceptor.java) — 所有条目复用的通用转发拦截器。

原则：

- 优先用配置表达，能不改 Java 就不改 Java。
- 改动需保留上游署名（本项目基于 RW-HPS / CNKD 生态），并确认按 [`LICENSE`](LICENSE)（MIT）可分发。
- 改完在 `HPSToCnkd` 目录 `gradlew build`，并附宿主服务端版本、验证结果与兼容性说明。

> 注：[`SendSystemMessageInterceptor.java`](src/main/java/hpstocnkd/SendSystemMessageInterceptor.java) 是早期的定向实现，当前通用框架以 `GenericForwardingInterceptor` 为准；如确认无用可在单独 PR 中评估移除。

---

## 三、PR 规范

- 一个 PR 只做一件事，分支名体现改动（如 `fix/xxx-signature`、`feat/yyy`）。
- 标题简短清晰，正文说明：**解决了什么、怎么验证、对配置/旧版本的影响**。
- 涉及老插件：注明插件名与版本。
- 分享日志前脱敏（凭据、玩家个人信息、私有实例配置）。
- 维护者审核后合并；持续贡献者可依需获得仓库权限。

## 许可

本项目采用 MIT 许可证（见 [`LICENSE`](LICENSE)），需保留版权声明；贡献内容须可按 MIT 分发，并保留上游署名。

## 社区

- 铁锈战争 / CNKD 社区：QQ 群 **910085695**
- 上游与生态：[CNKD-NEXT](../CNKD-NEXT-Survival-bypass/README.md) · [RW-HPS](https://github.com/RW-HPS/RW-HPS)
