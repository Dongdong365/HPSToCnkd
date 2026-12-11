# 已确认 API 对照表（RW-HPS → CNKD-NEXT）

> 本文件集中记录**已确认且已落地**的 API 差异对照，作为 [`hps-to-cnkd.json`](../hps-to-cnkd.json) 条目的索引。
> 新增条目前先看这里，避免重复；全量差异的排查方法见 [API-DIFF-PLANS.md](API-DIFF-PLANS.md)。

## 核心问题形态

新端把部分 Kotlin 方法从 `fun f(a: X)` 改成 `fun f(a: X, b: Y = 默认)` 且**未加 `@JvmOverloads`** →
Java 字节码层面的单参方法消失 → 老插件（Java 编译）调用时抛 `NoSuchMethodError`。
Agent 补出的旧方法转发时，`defaultArgs` 决定缺失参数填什么。

## 已落地条目（对应 hps-to-cnkd.json）

| # | 目标类 | 老端签名（RW-HPS-master） | 新端签名（CNKD-NEXT-Survival-bypass） | 转发默认参数 | 状态 |
|---|---|---|---|---|---|
| 1 | `net.rwhps.server.game.player.PlayerHess` | `sendSystemMessage(String)` | `sendSystemMessage(String, SystemMessageTextMode)` | `SystemMessageTextMode#CONFIG_NOTICE` | 已验证 |
| 2 | `net.rwhps.server.net.core.server.AbstractNetConnectServer`（接口） | `sendSystemMessage(String)` | `sendSystemMessage(String, SystemMessageTextMode = DEFAULT)` | `SystemMessageTextMode#CONFIG_NOTICE` | 已验证 |
| 3 | `net.rwhps.server.plugin.internal.headless.inject.net.GameVersionServer` | `sendSystemMessage(String)` | `sendSystemMessage(String, SystemMessageTextMode)` | `SystemMessageTextMode#CONFIG_NOTICE` | 已验证 |

条目 2 是接口：Agent 在其上补 Java 8 default 方法，老插件经接口类型的 `INVOKEINTERFACE`
调用按 JVMS 5.4.3.5 解析到该 default 方法。

### 为什么默认参数填 `CONFIG_NOTICE` 而不是 `DEFAULT`

CNKD 新增的 `SystemMessageTextSupport.normalize` 按模式处理文本：

| 模式 | 处理 | 换行 |
|---|---|---|
| `DEFAULT` / `WINNER_RESULT` | 所有空白（含 `\n` `\r` `\t`）折叠为单个空格 | **丢失** |
| `CONFIG_NOTICE` / `HELP` | 仅 `trim()` | 保留 |

老插件（如 amazinglobby）的多行文案依赖换行显示，老端（RW-HPS）行为是原样透传。
`CONFIG_NOTICE` 是行为最接近老端、且对单行消息无副作用的模式，故作为补出方法的默认参数。

## 反例（确认过、**不要**加条目）

| 类#方法 | 结论 |
|---|---|
| `net.rwhps.server.game.manage.CallManage#sendSystemMessage(String)` | 新端**保留**了单参重载（另有双参重载并存），无 `NoSuchMethodError`，不需要补丁 |

## 新增条目流程

1. 按 [API-DIFF-PLANS.md](API-DIFF-PLANS.md) 的方案找出候选差异。
2. 在 `hps-to-cnkd.json` 的 `fixes` 数组追加一条（字段与 `defaultArgs` 语义见 [CONTRIBUTING.md](../CONTRIBUTING.md) §2）。
3. 跑一遍冒烟测试（三件套：新端签名最小类 + 老 API 调用类，先无 Agent 复现 `NoSuchMethodError`，再带 Agent 验证成功）。
4. 回到本表登记：填目标类、两端签名、默认参数、状态。

**约定：JSON 与 Java 默认值不再维护两套**——`FixRegistry` 缺失配置时直接启动失败（fail fast），
对照信息统一记录在本文件，代码里不留重复的条目副本。
