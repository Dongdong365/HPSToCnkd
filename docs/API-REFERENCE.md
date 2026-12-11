# 已确认 API 对照表（RW-HPS → CNKD-NEXT）

> 本文件集中记录**已确认且已落地**的 API 差异对照，作为 [`hps-to-cnkd.json`](../hps-to-cnkd.json) 条目的索引。
> 新增条目前先看这里，避免重复；全量差异的排查方法见 [API-DIFF-PLANS.md](API-DIFF-PLANS.md)。

## 两类差异

### 形态一：方法缺失（`mode: add`，默认）

新端把部分 Kotlin 方法从 `fun f(a: X)` 改成 `fun f(a: X, b: Y = 默认)` 且**未加 `@JvmOverloads`** →
Java 字节码层面的单参方法消失 → 老插件（Java 编译）调用时抛 `NoSuchMethodError`。

Agent 用 `defineMethod` 补出旧方法，转发时按 `defaultArgs` 填上缺失参数。

### 形态二：方法还在但行为不符预期（`mode: replace`）

新端**保留**了单参重载（老插件调得到，不缺方法），但它内部走的服务端默认行为与老端不同 ——
典型如 `CallManage.sendSystemMessage(String)`：内部落到 `PlayerHess` 的默认模式
`DEFAULT`，而该模式会把多行文案里的换行符折叠成空格，老端（RW-HPS）是原样透传。

此时 `add` 模式无效（没有方法可补），需要 `replace`：**重写该方法的方法体**，
转发到新方法并按 `defaultArgs` 填参数。

Kotlin 的 `final` 方法在字节码层面并非不可重写，ByteBuddy 可直接改写其方法体。

## 已落地条目（对应 hps-to-cnkd.json）

| # | mode | 目标类 | 老端签名（RW-HPS-master） | 新端签名（CNKD-NEXT-Survival-bypass） | 转发默认参数 | 状态 |
|---|---|---|---|---|---|---|
| 1 | add | `net.rwhps.server.game.player.PlayerHess` | `sendSystemMessage(String)` | `sendSystemMessage(String, SystemMessageTextMode)` | `SystemMessageTextMode#CONFIG_NOTICE` | 已验证 |
| 2 | add | `net.rwhps.server.net.core.server.AbstractNetConnectServer`（接口） | `sendSystemMessage(String)` | `sendSystemMessage(String, SystemMessageTextMode = DEFAULT)` | `SystemMessageTextMode#CONFIG_NOTICE` | 已验证 |
| 3 | add | `net.rwhps.server.plugin.internal.headless.inject.net.GameVersionServer` | `sendSystemMessage(String)` | `sendSystemMessage(String, SystemMessageTextMode)` | `SystemMessageTextMode#CONFIG_NOTICE` | 已验证 |
| 4 | **replace** | `net.rwhps.server.game.manage.CallManage` | `sendSystemMessage(String)` | `sendSystemMessage(String)` 与 `sendSystemMessage(String, SystemMessageTextMode)` **并存** | `SystemMessageTextMode#CONFIG_NOTICE` | 已验证 |

条目 2 是接口：Agent 在其上补 Java 8 default 方法，老插件经接口类型的 `INVOKEINTERFACE`
调用按 JVMS 5.4.3.5 解析到该 default 方法。

条目 4 覆盖的是老插件的**整房广播**路径：amazinglobby 的 `interval` / `timed` / `hourly` / `start`
都走 `room.getCall().sendSystemMessage(...)`，即 `CallManage` 的单参重载。
条目 1~3 覆盖的是**单玩家**路径（`player.getCon().sendSystemMessage(...)`）。
两条路径都要有补丁，多行文案才能在 CNKD 上完整显示。

### 为什么默认参数填 `CONFIG_NOTICE` 而不是 `DEFAULT`

CNKD 新增的 `SystemMessageTextSupport.normalize` 按模式处理文本：

| 模式 | 处理 | 换行 |
|---|---|---|
| `DEFAULT` / `WINNER_RESULT` | 所有空白（含 `\n` `\r` `\t`）折叠为单个空格 | **丢失** |
| `CONFIG_NOTICE` / `HELP` | 仅 `trim()` | 保留 |

老插件（如 amazinglobby）的多行文案依赖换行显示，老端（RW-HPS）行为是原样透传。
`CONFIG_NOTICE` 是行为最接近老端、且对单行消息无副作用的模式，故作为转发时的默认参数。

## 反例（确认过、**不要**加条目）

| 类#方法 | 结论 |
|---|---|
| `net.rwhps.server.game.manage.CallManage#sendSystemMessageLocal(String, Object...)` | 新端保留原样，与老端一致，无需补丁 |

## 新增条目流程

1. 按 [API-DIFF-PLANS.md](API-DIFF-PLANS.md) 的方案找出候选差异。
2. 判断差异属于哪一类：**方法缺失**（`add`，默认）还是**行为不符**（`replace`）。
   先用 `javap` 看新端到底有没有这个签名 —— 有但行为不对，才用 `replace`。
3. 在 `hps-to-cnkd.json` 的 `fixes` 数组追加一条（字段与 `defaultArgs` 语义见 [CONTRIBUTING.md](../CONTRIBUTING.md) §2）。
4. 跑一遍冒烟测试：`python -I tools/apidiff/smoke_smoke.py`
   （`add` 条目：不带 Agent 必须复现 `NoSuchMethodError`，带 Agent 必须转发成功；
   `replace` 条目：不带 Agent 走服务端原始实现，带 Agent 转发到新方法）。
5. 回到本表登记：填 mode、目标类、两端签名、默认参数、状态。

**约定：JSON 与 Java 默认值不再维护两套**——`FixRegistry` 缺失配置时直接启动失败（fail fast），
对照信息统一记录在本文件，代码里不留重复的条目副本。
