# 贡献 HPSToCnkd

请先阅读 [CONTRIBUTING.md](CONTRIBUTING.md)，并根据改动类型选择对应章节。

## 改动说明

- 解决了什么 / 新增了什么：
- 涉及的老插件、服务端版本（如有）：
- 如何验证（部署、日志、功能确认）：
- 对配置（`hps-to-cnkd.json`）或旧版本的影响：

## 检查清单

- [ ] 配置改动：`hps-to-cnkd.json` 中 `oldParamTypes` 与老插件实际调用签名一致；`defaultArgs` 数量对应多出的参数
- [ ] Java 改动：`gradlew build` 通过，产物为 `build/libs/HPSToCnkd-1.0.0.jar`
- [ ] 日志已脱敏（无凭据、玩家个人信息、私有实例配置）
- [ ] 保留上游署名，符合 [LICENSE](LICENSE)（MIT）
