# RW-HPS ↔ CNKD-NEXT API 全量差异比对方案（交接文档）

> **已落地条目与两端签名对照见 [API-REFERENCE.md](API-REFERENCE.md)。** 本文件只管"怎么系统性地找出新差异"；找出来的候选条目落地后，到 API-REFERENCE.md 登记。

> 目的：不靠逐个 `NoSuchMethodError` 排查，而是**系统性地找出两端几乎所有对老插件可见的 API 不同步点**，生成可供 [`hps-to-cnkd.json`](../hps-to-cnkd.json) 使用的候选条目。
> 本目录是给"执行 AI"的交接说明，方案 A/B/C/D 可单用或组合。先读文末「共通规则」，那几节是所有方案都硬性的。

## 0. 背景与物料

| 物料 | 路径 | 说明 |
| --- | --- | --- |
| 老端源码（基线） | `F:\CnkdToHPS\RW-HPS-master\` | `Server-Core`、`Server-All`、`ASM-Framework`、`TimeTaskQuartz`；有 `gradlew` |
| 新端源码（现状） | `F:\CnkdToHPS\CNKD-NEXT-Survival-bypass\server\` | 包名仍是 `net.rwhps.*`（**没有** `net.cnkd.*`），有 `gradlew` + `settings.gradle.kts` |
| 老插件样本 | `F:\CnkdToHPS\amazinglobby\`（源码）；服务端实际在用的 `AmazingLobby-TEST.jar`、`touplist-v26.11.25.jar` | 方案 C 用 |
| 兼容条目规范 | `../CONTRIBUTING.md` §「AI 贡献指南」 | 生成 json 条目的所有硬性约束（前缀匹配、defaultArgs 解析语义、注册键冲突、接口 default 方法） |
| 已确认差异（样例） | `../hps-to-cnkd.json` | 3 条 `sendSystemMessage` 单参→双参（`+SystemMessageTextMode`），已端到端验证 |
| 冒烟测试范式 | 临时目录三件套（本仓 `test/` 曾按此做过一次验证，目录已删，做法照抄即可）：① 按**新端**签名写最小类（如 `sendSystemMessage(String, SystemMessageTextMode)`，包路径与条目 `targetClass` 一致）；② 按**老 API**（单参）编译一个调用类；③ 不带 `-javaagent` 跑一次，**必须**复现 `NoSuchMethodError`；④ 带 `build/libs/HPSToCnkd-1.0.0.jar` 跑一次，必须成功且副作用可观测（sink 里出现转发结果） | 每条候选条目落地前都要过这个 |

**核心问题形态**（已验证）：新端把部分 Kotlin 方法从
`fun f(a: X)` 改成 `fun f(a: X, b: Y = 默认)` 且**未加 `@JvmOverloads`** →
Java 字节码层面单参方法消失 → 老插件（Java 编译，`INVOKEVIRTUAL/INVOKEINTERFACE f(X)`）抛 `NoSuchMethodError`。
已知 3 例：`PlayerHess#sendSystemMessage`、接口 `AbstractNetConnectServer#sendSystemMessage`、`GameVersionServer#sendSystemMessage`。
另有一类**行为差异**（方法还在、但语义变了）：`CallManage#sendSystemMessage(String)` 新端保留了单参重载，
但它内部走 `DEFAULT` 模式会把换行折叠掉，与老端原样透传的行为不符 —— 这类用 `mode: replace` 处理，
详见 [API-REFERENCE.md](API-REFERENCE.md)。

## 方案 A：字节码级全量 diff（精度最高，推荐主力）

**思路**：两端各自把服务端核心模块构建出 class 文件，用 `javap` 把"插件可见面"的所有 public/protected 方法签名导出成规范文本，做集合 diff；对"老端有、新端无"的签名，自动寻找同类的"同名+前缀参数"新签名，生成候选条目。

**步骤**
1. 构建：
   - `RW-HPS-master\`：`gradlew :Server-Core:jar :Server-All:jar`（若 `gradlew` 拉不到离线依赖，用本机 JDK21 + 已缓存的 Gradle 依赖）。
   - `CNKD-NEXT-Survival-bypass\server\`：`gradlew :Server-Core:jar`（**注意**：其构建依赖 jbsdiff/重定向表与游戏类缓存 `GameModularReusableClass.bin`，若构建失败→降级走方案 B）。
2. 写脚本 `dump_api.py`（或 Java）：对每个 class 文件 `javap -p -s` 取方法描述符，输出 `类全限定名#方法名(描述符) [访问修饰符]`，过滤 `package-private`/`private`，存成 `old_api.txt` / `new_api.txt`。
3. 写脚本 `diff_api.py`：
   - 只比对**白名单包**（见共通规则 §1）；
   - 输出三类结果：`MISSING`（老有/新无）、`NEW`（新增，仅记录）、`CHANGED`（同名不同描述符，按"前缀匹配"规则配对，见共通规则 §2）；
   - 对每个可配对的 `CHANGED`，直接产出**候选 json 条目草稿**（`defaultArgs` 留 `TODO`，由执行 AI 按新端源码补默认值规范）。
4. 人工/AI 审阅：按共通规则 §3 的 7 项清单逐条过，把通过的写进 `hps-to-cnkd.json`，跑方案 D 的冒烟验证。

**产物**：`api-diff-report.md`（全量差异表，含"是否需要条目/理由"两列）+ 若干 json 条目。
**优点**：字节码是 Java 插件链接的 ground truth，Kotlin 默认参数/`@JvmOverloads` 的影响全部自动体现，**真正"近乎全量"**。
**风险**：CNKD 构建卡游戏类 → 有方案 B 兜底；`javap` 泛型/内部类名需规范化处理。

## 方案 B：源码级静态扫描（不依赖构建成功，安全兜底）

**思路**：直接扫两端 `.kt`/`.java` 源文件，提取"public API 方法声明"，做与方案 A 相同的配对与 diff。

**步骤**
1. 写脚本 `scan_api.py`：对 `fun`（Kotlin）/方法头（Java）做声明抽取，记录：类 FQN、方法名、参数列表、**每个参数是否有默认值**、方法/类上是否有 `@JvmOverloads`、是否 `open`、修饰符。
   - Kotlin 关键判定：**参数有默认值且方法没有 `@JvmOverloads` 且不是 `open fun` 被 Java 子类重载** → 对 Java 调用者而言，缺省参数的重载不存在（这正是本次事故形态）。
   - `data class` 的 `copy`/`componentN`、`companion object` 静态、`internal` 可见性（Java 插件**看不到** internal，排除）都要处理。
2. 白名单包内做与方案 A 步骤 3 完全相同的配对/diff/条目生成。
3. 审阅与验证同方案 A 步骤 4。

**优点**：不碰构建，任何机器可执行；Kotlin 默认参数语义在源码层最清楚（比字节码"反推"更不易误判）。
**缺点**：正则/轻解析器对复杂 Kotlin 语法（内联类、`where` 子句、`reified`）会有漏报——所以**结论定位为"候选"，最终以方案 A/D 验证**；若两端都能构建成功，优先 A。
**建议**：A、B 并行跑，两表**求并集**再审阅，可互相纠错（A 漏 Kotlin 语义、B 漏编译期合成方法）。

## 方案 C：老插件调用面驱动（范围最小、优先级排序器）

**思路**：不做全量 diff，而是先算出"老插件实际调用了哪些 `net.rwhps.*` 方法"，再只对这些做新老对照。全量报告（A/B）出来后用本方案给条目排优先级。

**步骤**
1. 从老插件提取调用面：
   - 有源码的（`amazinglobby`）：直接 grep `net.rwhps.` import 与方法调用；
   - 只有 jar 的（`touplist` 等）：`javap -c` 反汇编后收集 `INVOKE* net/rwhps/...` 的目标类+方法+描述符（**同时记录调用种类 `INVOKEINTERFACE` vs `INVOKEVIRTUAL`**，决定条目加在接口还是类上）。
2. 对每个被调用的签名查新端是否存在（`javap` 新端 class 或源码搜索）；不存在则按前缀规则找等价新方法 → 候选条目。
3. 全量报告（A/B）里"无插件调用"的差异**只记录、不加条目**（保持 json 最小化、零风险）。

**优点**：工作量最小、产出即插即用、天然按"影响面"排序。
**缺点**：只覆盖已知插件——满足"修好现有插件"，不满足"近乎全量"，故定位为 A/B 的**过滤器**而非替代。

## 方案 D：运行时探针（验证器，建议随 A 一起交付）

**思路**：写一个一次性"探针"（可做成一个最小 V1 插件，复用框架插件加载机制，避免动服务端），在 CNKD 启动后对**白名单类**用反射枚举实际存在的 `public` 方法（含默认参数在 Java 层是否可见），与方案 A 生成的 `old_api.txt` 基线比对，输出"真实缺失"报告。

**步骤**
1. 探针类清单直接取方案 A 的 `MISSING/CHANGED` 涉及的类；对每个类 `Class#getMethods()`，与基线签名表逐条比对，打印 `类#方法(描述符) 缺失/存在`。
2. 把报告贴回执行 AI，与 A/B 的静态结论对账（字节码 diff 说缺失、探针说存在的 → 说明新端有等价重载，删候选条目；反之保留）。
3. 探针**同时**是最终验收工具：`hps-to-cnkd.json` 每加一条，跑一次"探针 + 冒烟测试"（带/不带 `-javaagent` 各一次），要求：不带时目标签名缺失（报 `NoSuchMethodError`）、带时调用成功且转发到双参方法（返回值/副作用可观测）。

**优点**：消除静态分析误差（类加载顺序、条件加载、ASM 运行时重定向表对签名的影响）；对"Survival-bypass 这种运行时改写字节码"的发行版尤其重要——**静态源码说的和 JVM 里实际的可能不一样**。
**缺点**：需要一次真实/可运行的服务端环境；探针插件要过 CNKD 的插件锁（见 amazinglobby README 的 Plugin Lock 一节）。

## 方案选择建议

| 场景 | 选 |
| --- | --- |
| 两端都能 `gradlew` 构建成功 | **A 主力 + C 排序 + D 验证**（B 可选交叉核对） |
| CNKD 构建失败（游戏类/重定向表缺失） | **B 主力 + C 排序 + D 验证** |
| 只想尽快修好现有插件 | **C 单独跑**（小时级），全量再排期 |
| 精力/时间富余 | A+B 并行走并集，最全 |

优先级原则：先跑 C（当天可用），A/B（全量报告），D（验收闭环）。

---

## 共通规则（所有方案硬性的）

### §1 比对白名单（"插件可见面"）
只在这些包/类上做 diff，其它内部类（`plugin.internal.headless.support.*` 等）排除，避免几百条无意义差异：

- `net.rwhps.server.plugin`（`Plugin` 基类）与 `net.rwhps.server.plugin.api.**`（V2 SDK）
- `net.rwhps.server.game.player`（`PlayerHess`、`AiPlayer`、`PlayerRelay`）
- `net.rwhps.server.game.manage`（`CallManage`、`HeadlessModuleManage`、`IRwHpsManage`、`PlayerManage`）
- `net.rwhps.server.game.room`（`ServerRoom`、`RelayRoom`）
- `net.rwhps.server.game.event.**`（全部事件类 + `EventManage`/`EventListenerHost`）
- `net.rwhps.server.net.core.server`（`AbstractNetConnectServer`、`AbstractNetConnectRelay`、`AbstractNetConnect`）
- `net.rwhps.server.util.game.command`（`CommandHandler`）、`net.rwhps.server.func`（`StrCons`）、`net.rwhps.server.data.global`（`Data`）、`net.rwhps.server.util.log`（`Log`）、`net.rwhps.server.util.file`（`FileUtils`/`I18NBundle`）、`net.rwhps.server.util.concurrent.fature`（`AbstractFuture`）
- 例外：`net.rwhps.server.plugin.internal.headless.inject.net.GameVersionServer` 虽在 internal 包，但**老插件经接口 `AbstractNetConnectServer` 调用时 JVM 会链接到它的实现方法**，保留在白名单。

### §2 等价配对规则（"CHANGED"如何判）
老端方法 `M(p1..pn)` 与新端方法候选 `M'(q1..qm)` 配对需**全部**满足：
1. 同类（FQN 相同）且方法名相同；
2. `q1..qn == p1..pn`（**前缀**逐参数类型一致——对应 `GenericForwardingInterceptor` 的"旧参数占新参数前部"模型）；
3. `m >= n`；`m - n` 即追加参数个数 = 条目 `defaultArgs` 长度；
4. 新端追加参数有"合理默认值"可表达：枚举常量/静态字段（`类#字段`）、`null`（仅引用类型）、`String`/`Object` 字面量（**基本类型追加参数若默认值不是 0/false 且无法用 `类#字段` 表达 → 该条不可用通用框架，标记"需改 Java"**）。
- 若老端方法是 `vararg`（`[Ljava.lang.Object;` 描述符）而新端不是（或反之）→ 不配对，标记"需人工"。
- 同名多重载（如 `CallManage` 的 4 个 `sendSystemMessage`）：按"注册键 = 类#旧方法名#参数个数"规则，**每个类的每个旧方法签名只能出一条**，多签名冲突的标记"需人工"。
- 新端**仍保留**旧签名的（方法不缺，只是行为不符预期）⇒ 标为 `mode: replace` 候选，不走"消失"的配对逻辑。

### §3 条目落地 7 项清单（照 `CONTRIBUTING.md` §2.7 执行）
类名真实存在（新端核实，**禁止猜包路径**）/ 旧签名的存在情况已用 `javap` 确认并据此选 `mode` / 新签名逐字一致 / 默认值语义等价 / 满足 §2 / 无注册键重复 / 不违反"新端仍保留旧方法则必须用 replace"。

### §4 输出物规范
- `api-diff-report.md`：一张总表 `老端签名 | 新端签名 | 调用种类(V/IF) | 插件是否调用 | 建议(加条目/不加/需人工) | 理由`；
- 每个"加条目"候选附：json 片段 + §3 清单打勾 + 冒烟测试步骤；
- 全部条目合并进 `hps-to-cnkd.json` 前，跑一次全量冒烟（每条各一个最小用例），并带 `-javaagent` 在 CNKD 真实服务端验证 `补丁已生效` 逐类出现。

### §5 红线
- 只改 `hps-to-cnkd.json`（外加探针代码作为独立 PR）；**不改两端服务端源码、不改老插件**。
- 每条 `note` 写清：哪个插件/哪类调用触发、新端等价签名、验证方式。
- 日志/报告分享前脱敏（玩家信息、IP、凭据）。
