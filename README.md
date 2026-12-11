# HPSToCnkd

RW-HPS → CNKD-NEXT 老插件兼容前置补丁（Java Agent）。

本项目旨在修复 CNKD-NEXT 服务端在版本演进中与 RW-HPS 老插件之间产生的方法签名不同步问题，让社区里的老插件（如 `amazinglobby`）无需修改源码、无需修改服务端，即可在 CNKD-NEXT 上继续运行。

## 快速上手（3 分钟，会复制粘贴就行）

> 你**不需要**会写 Java、**不需要**编译任何东西。跟着做，全程 3 个步骤。

### 第 1 步：下载两个文件

去 [最新 Release](../../releases/latest) 下载这两个文件：

- `HPSToCnkd-1.0.0.jar`
- `hps-to-cnkd.json`

（如果 Release 里没有 .json ，可以在本仓库根目录拿。）

### 第 2 步：放到服务端目录

把这两个文件放进你的 **CNKD-NEXT 服务端启动目录**（就放 `server.jar` 和启动脚本旁边，同一个文件夹就行）。

### 第 3 步：改一行启动脚本

打开你的启动脚本（`start.bat` 或 Linux 的 `start.sh`），找到以 `java` 开头的那一行，在 `java` 后面加一个参数：

改之前：

```
java -jar server.jar
```

改之后：

```
java -javaagent:./HPSToCnkd-1.0.0.jar -jar server.jar
```

只加了 `-javaagent:./HPSToCnkd-1.0.0.jar` 这一小段，别的别动。

> 注意：Agent 权限较高，会优先执行。
> 
> 如果你无法确认安全性，**不要运行**。
> 
> 本补丁开源。如心存顾虑，可以前往下方编译章节自行编译。Releases 内的版本由 GitHub Actions 自动上传。

### 重启，看控制台

重新启动服务端。控制台里看到这些行就是**成功了**（条目数 N 随 `hps-to-cnkd.json` 变化）：

```
[HPSToCnkd] 已从 hps-to-cnkd.json 加载 3 条修复
[HPSToCnkd] Agent 启动，已注册修复条目：3
```
在`无头服务器核心已就绪（耗时 95,081 ms）`之前显示
```
[HPSToCnkd] 正在修补 net.rwhps.server.net.core.server.AbstractNetConnectServer#sendSystemMessage[class java.lang.String] (default) -> ...
[HPSToCnkd] 补丁已生效: net.rwhps.server.net.core.server.AbstractNetConnectServer
[HPSToCnkd] 正在修补 net.rwhps.server.plugin.internal.headless.inject.net.GameVersionServer#sendSystemMessage[class java.lang.String] -> ...
[HPSToCnkd] 补丁已生效: net.rwhps.server.plugin.internal.headless.inject.net.GameVersionServer
...
```

**判定成功的标志是每一段"正在修补"后紧跟一行"补丁已生效"。** 如果只看到"正在修补"却**没有**"补丁已生效"，或出现 `[HPSToCnkd] 补丁失败` / `[HPSToCnkd] 转发失败`，说明该条目没生效，老插件照样会 `NoSuchMethodError`——往下看排错表。

完事了。现在老插件的进服欢迎词等功能恢复了。

### 做错了？对号入座

| 现象 | 怎么办 |
| --- | --- |
| 控制台完全没有 `[HPSToCnkd]` 开头的行 | jar 路径写错了，或 `java` 后没加参数；确认 json 和 jar 在同一目录；**注意 `-javaagent` 必须加在 server.jar 实际所在的那次 `java` 启动命令上**（有些服主用的是批处理/Docker 包装器，改的不是真正起进程那一行） |
| 有 `正在修补` 但没有紧随的 `补丁已生效`，或出现 `[HPSToCnkd] 补丁失败` | 条目与当前 CNKD-NEXT 版本不匹配（类名/方法名/参数类型写错），按"补丁失败"后面的异常信息修正 `hps-to-cnkd.json`；旧版 jar 会静默失败，务必用含 `LoggingListener` 的新版 jar |
| 服务端日志等级调成 `INFO` 仍没反应 | 老插件吞了别的异常，提 [Bug 反馈](.github/ISSUE_TEMPLATE/bug-report.yaml) 附上日志 |
| 提示找不到类 / 报错 | 你用的 CNKD-NEXT 版本和修复条目不匹配，去 [功能建议](.github/ISSUE_TEMPLATE/feature-request.yaml) 报版本，或参考 [CONTRIBUTING.md](CONTRIBUTING.md) 自己加条目 |

详细原理、配置格式、贡献方法见下文各章节。

如果有看不懂的内容，可以发给 AI 帮忙解析。每个人习惯的表达方式各不相同。

---

## 原理

CNKD-NEXT 对部分服务端内部类的方法签名做了变更（例如 `sendSystemMessage` 从单参数变为双参数）。老插件是 通过旧RW-HPS 编写的，直接调用单参数方法会在运行时抛 `NoSuchMethodError`，而很多老插件把异常吞掉了，表现为“部分功能完全没反映+无报错”。

本 Agent 在 JVM 启动时通过 `-javaagent` 注入，在目标类加载时动态补上缺失的旧方法，并把调用转发到新端的等价方法。

## 文件结构

```
HPSToCnkd/
├── build.gradle
├── settings.gradle
├── README.md
├── CONTRIBUTING.md          # 社区贡献指南（追加修复条目 / 改 Java 流程）
├── LICENSE                  # MIT 许可证
├── hps-to-cnkd.json          # 兼容修复配置文件（社区可直接编辑，无需改 Java）
├── .github/
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── ISSUE_TEMPLATE/
│       ├── bug-report.yaml
│       └── feature-request.yaml
├── libs/
│   ├── byte-buddy-1.14.14.jar
│   ├── byte-buddy-agent-1.14.14.jar
│   └── gson-2.10.1.jar
├── src/main/java/hpstocnkd/
│   ├── AgentMain.java              # Agent 入口，安装所有字节码补丁
│   ├── FixRegistry.java            # 兼容修复注册表（从 hps-to-cnkd.json 加载）
│   ├── CompatEntry.java            # 单条修复记录（懒加载类型）
│   └── GenericForwardingInterceptor.java  # 通用转发拦截器，所有修复复用
├── libs/byte-buddy-*.jar           # 编译依赖
└── build/libs/
    └── HPSToCnkd-1.0.0.jar         # 已编译的 fat jar，内嵌 gson，可直接使用
```

## 编译

在 `HPSToCnkd` 目录下执行：

```powershell
gradlew build
```

编译产物：`build/libs/HPSToCnkd-1.0.0.jar`

## 部署

将编译好的 `build/libs/HPSToCnkd-1.0.0.jar` 和配置文件 `hps-to-cnkd.json` 放到 CNKD-NEXT 服务端同一目录（推荐放在服务端根目录）。

在服务器启动脚本的 `java` 命令中加入 `-javaagent` 参数，例如：

```powershell
java -javaagent:./HPSToCnkd-1.0.0.jar -jar server.jar
```

启动后，服务器控制台应当能看到类似：

```
[HPSToCnkd] 已从 hps-to-cnkd.json 加载 3 条修复
[HPSToCnkd] Agent 启动，已注册修复条目：3
[HPSToCnkd] Agent 安装完成，就绪。
```

之后老插件（如 `amazinglobby`）里的 `con.sendSystemMessage("欢迎进服")` 就会自动转发到新端的双参数方法，进服欢迎词等功能恢复正常。

## 社区贡献：添加新修复

本项目是一套**通用修复框架**。如果 CNKD-NEXT 后续版本出现新的方法签名不一致问题，社区开发者仅需编辑 `hps-to-cnkd.json` 追加条目，更新服务端的 Jar 包与配置文件，重启服务器即可生效。**无需修改 Java 源码，也不用重新编译整个项目。**

> **已确认 API 差异的对照表（两端签名 + 默认参数选型依据）见 [docs/API-REFERENCE.md](docs/API-REFERENCE.md)；全量差异的排查方法见 [docs/API-DIFF-PLANS.md](docs/API-DIFF-PLANS.md)。**

我们希望以**通用补丁**的形式存在：腐竹只需要部署这一个补丁，就能完成适配，同时保持启动命令简洁干净。

如果你有新的修改，欢迎提交 PR，把你的改动分享出来。**请使用PR功能，而不是巨多的Fork！**

### hps-to-cnkd.json 条目格式

```json
{
  "targetClass": "net.rwhps.server.some.OtherClass",
  "mode": "add",
  "oldMethod": "oldMethodName",
  "oldParamTypes": ["int", "java.lang.String"],
  "returnType": "boolean",
  "newMethod": "newMethodName",
  "newParamTypes": ["int", "java.lang.String", "boolean"],
  "defaultArgs": [null, "true"],
  "note": "修复说明，方便社区理解该条目的作用"
}
```

字段说明：

1. `targetClass` — 要补丁的目标类全限定名
2. `mode`（可选）— 补丁模式，默认 `add`：
   - `add` — 目标类**缺失**旧方法（老插件抛 `NoSuchMethodError`），补出旧方法并转发到新方法
   - `replace` — 目标类**仍有**旧方法（老插件调得到），但其行为与老端不符（如把换行折叠掉了），重写其方法体转发到新方法
3. `oldMethod` — 旧端已有、新端缺失的方法名
4. `oldParamTypes` — 旧方法的参数类型名数组
5. `returnType` — 旧方法的返回类型名（`"void"`、`"int"`、`"boolean"` 等，或全限定类名）
6. `newMethod` — 新端等价方法的名称（同一类上）
7. `newParamTypes` — 新方法的参数类型名数组（新签名 = 旧签名 **+ 尾部追加参数**；中间插参的情况通用转发无法表达，需改 Java 框架）
8. `defaultArgs` — 针对**追加出来的**那部分参数逐个给默认值规范（个数 = `newParamTypes` 比 `oldParamTypes` 多的数量）：
   - `"类全限定名#字段名"`：取该类的静态字段值（现有条目实际使用 `SystemMessageTextMode#CONFIG_NOTICE`，保留换行排版，原因见 [docs/API-REFERENCE.md](docs/API-REFERENCE.md)）
   - `null`：传 `null`（仅引用类型参数可用；基本类型参数请用 `类#字段`）
   - 其他字符串：原样作为 `String` 字面量（仅追加参数是 String/Object 时可用）
9. `note`（可选）— 修复说明，方便社区理解

## 注意

- 本 Agent 需要修改服务器启动方式（加入 `-javaagent` 参数）。如果服主不允许改启动脚本，本方案不可用。
- 本 Agent 仅在类加载时动态补充缺失方法，不修改服务端任何类文件，不影响服务端本身的稳定性。
- 配置文件 `hps-to-cnkd.json` 需与 jar 放在同一目录，Agent 启动时从当前工作目录加载。
- 若配置文件缺失或解析失败，Agent 启动即失败（fail fast）：统一以 `hps-to-cnkd.json` 为唯一来源，请检查配置后重启。

## 贡献

参与贡献请阅读 [CONTRIBUTING.md](CONTRIBUTING.md)。
