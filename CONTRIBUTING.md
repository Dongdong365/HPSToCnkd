# 参与 HPSToCnkd 贡献

HPSToCnkd 是一个**通用的方法签名兼容前置补丁（Java Agent）**：它让 RW-HPS 时代的老插件（如 `amazinglobby`）在 CNKD-NEXT 服务端上无需改源码即可继续运行。

绝大多数社区贡献都**不需要修改 Java 源码**——只需编辑配置文件 [`hps-to-cnkd.json`](hps-to-cnkd.json) 追加一条新修复条目，再替换部署 jar 与配置、重启服务端即可。下面按"由易到难"介绍三类贡献路径。

## 贡献路径速查

| 我想…… | 要做的 | 是否改 Java |
| --- | --- | --- |
| 查已确认的 API 差异（两端签名对照） | 看 [docs/API-REFERENCE.md](docs/API-REFERENCE.md) | 否 |
| 修一个新出现的方法**缺失**（老插件抛 `NoSuchMethodError`） | 编辑 `hps-to-cnkd.json` 追加条目（默认 `mode: add`），并在 [docs/API-REFERENCE.md](docs/API-REFERENCE.md) 登记 | 否 |
| 修一个新出现的**行为差异**（方法还在，但语义与老端不符） | 编辑 `hps-to-cnkd.json` 追加条目并写 `"mode": "replace"`，同样在 API-REFERENCE 登记 | 否 |
| 我是 AI / 自动化代理，替用户加条目 | 先读下文"三、AI 贡献指南"，逐条过完检查清单再动手 | 否 |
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
7. `defaultArgs` — 针对 `newParamTypes` 中比 `oldParamTypes` **多出来的尾部参数**，逐个给默认值规范：
   - `"类全限定名#字段名"`：取该静态字段的值（如 `net.rwhps.server.util.game.SystemMessageTextMode#DEFAULT`；枚举常量、基本类型的常量字段均可）
   - `null`：传 Java `null`（**仅引用类型参数**；追加的是 `int`/`boolean` 等基本类型参数时必须用 `类#字段`）
   - 其他字符串：原样作为 `java.lang.String` 字面量（仅追加参数是 `String`/`Object` 时可用）
8. `note`（可选）— 方便后来者理解该条目作用

> `defaultArgs` 的元素个数 = `newParamTypes` 比 `oldParamTypes` 多出来的参数个数，且顺序对应**多出来的那部分**，不要重复写旧方法已有的参数。

### 3. 验证

- 编译（无需改动 Java 也能出 jar，但重新打包更稳妥）：`gradlew build`，产物 `build/libs/HPSToCnkd-1.0.0.jar`。
- 部署：把 jar 与 `hps-to-cnkd.json` 放到服务端同目录，启动命令加 `-javaagent`。
- 看到日志 `[HPSToCnkd] 已从 hps-to-cnkd.json 加载 N 条修复`，且 `N` 包含你新增的条目；老插件功能恢复即可。
- 新版 jar 会在每个目标类加载时打印 `[HPSToCnkd] 补丁已生效: <类名>`；若出现 `[HPSToCnkd] 补丁失败` / `转发失败`，说明该条目与当前 CNKD-NEXT 版本不匹配，按异常信息修正条目。

> Agent 启动时从**当前工作目录**加载 `hps-to-cnkd.json`，需与 jar 同目录；配置文件缺失或解析失败将直接启动失败（fail fast），请检查配置后重启。

### 4. 提 PR

- 在独立分支改 `hps-to-cnkd.json`，写清：哪个老插件/哪类调用触发了这条、新端等价方法签名、你如何验证。
- 分享日志前去掉凭据、玩家个人信息与私有实例配置。
- 详见下方"PR 规范"。

---

## 二、AI 贡献指南（自动化代理 / AI 编辑器）

本节是给 **AI 代理** 的机器可读式规范：它列出了 `hps-to-cnkd.json` 背后真实的代码语义（哪些约束由 [`FixRegistry`](src/main/java/hpstocnkd/FixRegistry.java)、[`CompatEntry`](src/main/java/hpstocnkd/CompatEntry.java)、[`GenericForwardingInterceptor`](src/main/java/hpstocnkd/GenericForwardingInterceptor.java)、[`AgentMain`](src/main/java/hpstocnkd/AgentMain.java) 强制执行）。逐条过完下面的检查清单再动手改 json，可以避免写出"能解析但运行时炸"或"看起来对但逻辑错"的条目。

### 2.1 解析器实际读取的字段（其余一律被忽略）

`FixRegistry.loadFromConfigFile` 用 Gson 解析，**每条 entry 只读取**：`targetClass`、`mode`、`oldMethod`、`oldParamTypes`、`returnType`、`newMethod`、`newParamTypes`、`defaultArgs`。顶层的 `version` / `description` 和各字段 `note` 只是文档，不参与逻辑。**不要**引入 `platform`、`kd` 之类的自造字段——解析器静默忽略它们，但会误导后来者以为有语义。

缺失必填字段（如漏写 `newParamTypes`）会让配置解析抛异常，Agent 启动即失败（fail fast，控制台可见异常），请修正 JSON 后重启。

`mode` 缺省为 `add`；取值 `replace` 时表示"目标类仍有旧方法，但行为与老端不符"，Agent 会重写其方法体而非补出新方法。

### 2.2 类型名规则（`CompatEntry.resolveType` 的实际行为）

- 基本类型必须写解析器识别的 9 个拼写：`void` `boolean` `byte` `char` `short` `int` `long` `float` `double`。
- 其余一律 `Class.forName(全限定名)`（在**目标类的 ClassLoader** 下懒加载）。因此：
  - 类/接口/枚举：必须写**全限定名**（如 `net.rwhps.server.util.game.SystemMessageTextMode`），不要写简名。
  - 数组参数：写 JVM 内部形式（如 `[Ljava.lang.String;`），并确认老插件字节码里确实是这个描述符。
- 类型名写错不会在加载时报错，而是在该类加载、补丁 transform 时报"补丁失败"——所以**条目里的每个类名都要在 CNKD-NEXT 源码树或部署 jar（`javap`）里核实存在**，不要凭兄弟项目猜包路径。

### 2.3 转发模型（拦截器的精确语义，写条目前先套公式）

老插件调用 `oldMethod(a1..aN)` 时，拦截器执行：

```
newMethod(a1..aN, d1..dk)      // k = len(newParamTypes) - len(oldParamTypes)
                                // d1..dk 按 defaultArgs 规格逐一解析后填入
```

由此推出的**硬性约束**（违反 = 逻辑错误）：

1. **前缀匹配**：旧参数必须占据新方法参数列表的**前部**，新方法是"旧签名 + 尾部追加参数"（Kotlin 加默认参数的典型形态）。若新签名在**中间**插入了参数（例如老端 `sendSystemMessageLocal(text, vararg obj)` → 新端 `sendSystemMessageLocal(text, mode, vararg obj)`），通用转发**无法表达**（默认值填不进中间位置）→ 不要写 json 条目，走"改 Java 框架"路径提需求。
2. `len(newParamTypes) >= len(oldParamTypes)`。若写反（新方法参数更少），多出的旧参数会被**静默截断**，行为错误且无报错。
3. `len(defaultArgs)` 必须恰好等于 `len(newParamTypes) - len(oldParamTypes)`。
4. 转发用 `self.getClass().getMethod(newMethod, 新参数表)` 反射调用 ⇒ `newMethod` 必须是目标类**可公开实例化方法**（public，且在该类或父类上）；new 端若是 `internal`/非 public，条目必炸。

### 2.4 `defaultArgs` 三种取值的真实解析（`CompatEntry.resolveDefaultArgs`）

| json 值 | 解析结果 | 适用场景 |
| --- | --- | --- |
| `"全限定类名#字段名"` | 反射读该类的 **public static 字段**值（枚举常量 OK） | 追加参数是枚举/对象且想给特定常量，如 `SystemMessageTextMode#DEFAULT` |
| `null` | 传 Java `null`（**仅限引用类型参数**；追加参数是 `int`/`boolean` 等基本类型时反射调用直接抛异常，此时必须用 `类#静态字段` 或确认基本类型 0/false 语义可另加条目表达） | 追加参数可空（如可选回调） |
| 其他字符串 | **原样作为 `java.lang.String` 字面量** | 仅当追加参数是 `Object`/`String` 时可用 |

常见错误：追加参数是 `int`/`boolean`/枚举却写字符串字面量 `"true"`/`"0"` —— 反射 `invoke` 会因类型不匹配直接抛异常。基本/枚举类型的"非默认"常量值一律用 `类#字段` 表达。

### 2.5 注册键冲突（框架的已知边界）

拦截器条目键 = `targetClass + "#" + oldMethod + "/" + 参数个数`（**含参数个数**）。
同一类上同名的多个重载（同一 `oldMethod` 不同 `oldParamTypes`）只要**参数个数不同**即可各自成条；
但**参数个数相同**的（仅类型不同）仍会互相覆盖，此时属"通用转发语义不够用"，走改 Java 路径。

### 2.6 接口 vs 具体类：按老插件的调用方式决定加哪条

- 老插件**经接口静态类型**调用（`AbstractNetConnectServer con = player.getCon(); con.sendSystemMessage(...)`，字节码是 `INVOKEINTERFACE`）⇒ 在**接口**上加条目（AgentMain 对接口生成带方法体的 `default` 方法，全实现类共享）。
- 老插件**经具体类静态类型**调用（字节码 `INVOKEVIRTUAL`）⇒ 在**具体类**上加条目。
- 两条路径都可能出现（`amazinglobby` 就是两条都走）⇒ **两条都加**（现状：接口 + 实现类 + 薄封装类 + `CallManage` 广播类）。
  判断方法：看老插件源码里那个调用点的**声明类型**，再反汇编字节码确认 `INVOKE*` 种类。
- 注意区分**调用路径**：`player.getCon().sendSystemMessage(...)`（单玩家）走 `AbstractNetConnectServer`/`PlayerHess`；
  `room.getCall().sendSystemMessage(...)`（整房广播）走 `CallManage`。两者是不同的类，需分别覆盖。

### 2.7 写条目前的核实清单（逐项打勾）

- [ ] 先用 `javap` 看新端到底有没有这个签名，据此选模式：
      - **新端已无此签名**（老插件抛 `NoSuchMethodError`）⇒ `mode: add`（默认）。
      - **新端仍保留此签名**但行为与老端不符 ⇒ `mode: replace`（重写方法体）。
      `mode: add` 用在"新端仍存在"的目标上会因方法重复声明而 transform 失败。
- [ ] `oldMethod` 单参（或少参）签名在 CNKD-NEXT 端的存在情况已用 `javap` 确认（不靠源码推测）。
- [ ] `newMethod` + `newParamTypes` 与新端源码逐字一致（参数个数、顺序、全限定名）。
- [ ] 每个类名在新端真实存在（包路径以新端源码/部署 jar 为准，**不推测**）。
- [ ] 追加参数语义：默认值填 `DEFAULT`/`null`/`0` 是否等价于旧行为（旧端无该参数时的行为）。
      多行文案场景注意 `DEFAULT` 会折叠换行，应填 `CONFIG_NOTICE`（见 [docs/API-REFERENCE.md](docs/API-REFERENCE.md)）。
- [ ] 不违反 2.3 的 1–4 条。
- [ ] 同 `targetClass#oldMethod` 无重复条目。

### 2.8 验证协议（改完 json 必做，不要只改不测）

1. **JSON 语法**：`python -m json.tool hps-to-cnkd.json`（或等价手段）确认合法、UTF-8。
2. **本地冒烟测试**（不依赖真实服务端）：`python -I tools/apidiff/smoke_smoke.py`
   - 脚本自动生成"模拟新端"（新签名）与"模拟老插件"（按旧 API 编译）；
   - 不带 `-javaagent` 跑一遍：`add` 条目应当复现 `NoSuchMethodError`（证明测试本身有效），
     `replace` 条目应当成功但落到服务端原始实现（证明方法确实存在、只是行为不符）；
   - 带 `build/libs/HPSToCnkd-1.0.0.jar` 再跑：应当全部成功且转发到新方法（`add` 与 `replace` 都应带上期望的 mode）。
   - `replace` 模式的用例需在 `tools/apidiff/smoke/gen_smoke.py` 里补上模拟类与断言。
3. **真实服务端**：启动日志中每个目标类都应出现 `[HPSToCnkd] 补丁已生效: <类名>`；出现 `补丁失败`/`转发失败` 即条目与新端不匹配，按异常修正。
4. 功能回归：老插件的实际功能（进服欢迎词等）恢复。

### 2.9 禁止事项（踩过的坑）

- ❌ 凭兄弟项目/命名习惯**猜测**全限定类名与包路径（历史上 `net.cnkd.*` 的假条目就是这么来的，真实包仍是 `net.rwhps.*`）。
- ❌ 用 `defaultArgs` 表达"中间插参"（2.3-1）。
- ❌ 给基本/枚举类型追加参数写字符串字面量（2.4）。
- ❌ 同一 `类#旧方法` 多条目（2.5）。
- ❌ 用 `mode: add` 给新端**仍存在**的旧方法加条目（方法重复声明 → transform 失败）；这类场景改用 `mode: replace`。
- ❌ 引入解析器不认识的自造字段来承载语义（2.1）。
- ❌ 条目无法用通用转发表达时硬凑 `defaultArgs` —— 按"贡献路径速查"走改 Java 路径。

---

## 三、修改 Java 框架（仅在通用转发语义不够用时）

框架核心：

- [`AgentMain.java`](src/main/java/hpstocnkd/AgentMain.java) — Agent 入口，按 `FixRegistry.FIXES` 安装字节码补丁（`add` 补方法 / `replace` 重写方法体）。
- [`FixRegistry.java`](src/main/java/hpstocnkd/FixRegistry.java) — 从 `hps-to-cnkd.json` 加载条目；缺失/解析失败时启动失败（fail fast）。
- [`CompatEntry.java`](src/main/java/hpstocnkd/CompatEntry.java) — 单条修复记录（类型懒加载 + `mode`）。
- [`GenericForwardingInterceptor.java`](src/main/java/hpstocnkd/GenericForwardingInterceptor.java) — 所有条目复用的通用转发拦截器。

原则：

- 优先用配置表达，能不改 Java 就不改 Java。
- 改动需保留上游署名（本项目基于 RW-HPS / CNKD 生态），并确认按 [`LICENSE`](LICENSE)（MIT）可分发。
- 改完在 `HPSToCnkd` 目录 `gradlew build`，并附宿主服务端版本、验证结果与兼容性说明。

---

## 四、PR 规范

- 一个 PR 只做一件事，分支名体现改动（如 `fix/xxx-signature`、`feat/yyy`）。
- 标题简短清晰，正文说明：**解决了什么、怎么验证、对配置/旧版本的影响**。
- 涉及老插件：注明插件名与版本。
- 分享日志前脱敏（凭据、玩家个人信息、私有实例配置）。
- 维护者审核后合并；持续贡献者可依需获得仓库权限。

## 许可

本项目采用 MIT 许可证（见 [`LICENSE`](LICENSE)），需保留版权声明；贡献内容须可按 MIT 分发，并保留上游署名。
