# RW-HPS ↔ CNKD-NEXT 插件可见面 API 差异报告

- 老端白名单签名数: 1066（剔除 Kotlin internal / 合成协变类 119 条）
- 新端白名单签名数: 2285
- 老端有、新端无: 33
- 其中已用 json 注册修复: 4
- 可前缀配对(待 json 注册): 0
- 需人工(新端同步彻底移除，json 无能为力): 29

## 差异总表

| 老端类 | 老方法 | 老参数 | 新端参数 | 分类 | 建议 | 理由 |
| --- | --- | --- | --- | --- | --- | --- |
| net.rwhps.server.game.room.ServerRoom | getBanUnit | `` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.game.room.ServerRoom | getSync | `` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.game.room.ServerRoom | setBanUnit | `net.rwhps.server.struct.list.Seq` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.game.room.ServerRoom | setMuteAll | `boolean` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.game.room.ServerRoom | setSync | `boolean` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.ConnectLimit$FuckEvent | handleException | `java.lang.Throwable` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.ConnectLimit$FuckEvent | limitConnect | `net.rwhps.server.game.event.global.NetConnectNewEvent` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.ConnectLimit$TimeAndNumberX | getCountLimit | `` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.ConnectLimit$TimeAndNumberX | getCountLimitB | `` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.ConnectLimit$TimeAndNumberX | setCountLimit | `net.rwhps.server.data.totalizer.TimeAndNumber` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.ConnectLimit$TimeAndNumberX | setCountLimitB | `net.rwhps.server.data.totalizer.TimeAndNumber` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.http.RwHpsWebApiMain | registerEvents | `net.rwhps.server.game.event.EventManage` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.http.RwHpsWebApiMain | registerGlobalEvents | `net.rwhps.server.game.event.EventGlobalManage` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.beta.http.data.GetData$GameInfo | copy | `float, boolean, int, boolean, boolean, java.util.List` | (float, boolean, int, int, boolean, boolean, java.util.List) | NO_PREFIX_MATCH | 需人工 | 新端有同名方法但参数不构成前缀关系（可能中间插参） |
| net.rwhps.server.plugin.internal.headless.HessMain | registerEvents | `net.rwhps.server.game.event.EventManage` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.internal.headless.README | getReadme | `` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.internal.headless.service.event.GameHeadlessEvent | handleException | `java.lang.Throwable` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.internal.headless.service.event.GameHeadlessEvent | registerPlayerJoin | `net.rwhps.server.game.event.game.PlayerJoinEvent` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.plugin.internal.headless.service.event.GameHeadlessEvent | registerPlayerJoin | `net.rwhps.server.game.event.game.PlayerOperationUnitEvent` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.FileScan | scanPacketPathClass | `java.lang.String` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | reLoadConfig | `` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | readBoolean | `java.lang.String, boolean` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | readFloat | `java.lang.String, float` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | readInt | `java.lang.String, int` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | readLong | `java.lang.String, long` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | readString | `java.lang.String` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | readString | `java.lang.String, java.lang.Object` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | save | `` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
| net.rwhps.server.util.file.load.LoadConfig | setObject | `java.lang.String, java.lang.Object` | — | NO_SAME_NAME | 需人工 | 新端该类无同名方法，无法用前缀转发表达 |
