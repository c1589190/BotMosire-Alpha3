# BMA3 工作区指令实施计划

对应[工作区指令设计](../specs/2026-12-01-dsh-workspace-instructions-design.md)。

1. 在 `dsh-plugin/lib/preset.js` 增加原生工作区指令挂载，预算沿用 Standard。复用宿主包入口解析。补充 `test/preset.test.mjs` 的挂载与预算断言。
2. 在隔离 DSH Web profile 构造两个工作区和 Mock 模型请求，核对首轮正文、工作区隔离、系统提示词和后续基线复用。产品测试执行 `node --test --experimental-test-isolation=none`。
3. 在插件使用指南和 `STATUS.md` 记录实际配置与验证。撤销原生挂载即可回退。

真实模型行为与现场部署验收初始状态为 `NOT_RUN`。
