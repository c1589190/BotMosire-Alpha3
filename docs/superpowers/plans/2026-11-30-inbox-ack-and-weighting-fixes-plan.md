# Inbox 确认与权重配置修复计划

对应 [专题设计](../specs/2026-11-30-inbox-ack-and-weighting-fixes-design.md)。

1. 收紧 MCP 和 HTTP 确认请求，合并序号解析与快照读取，标出 DSH 自动确认。以 `InboxToolsTest`、`InboxAckGuardedHttpTest`、`InboxHttpServerTest` 和 `dsh-plugin/test/inbox.test.mjs` 验证。状态见 [STATUS](../../agents/STATUS.md)。
2. 在配置写入校验中拒绝新增及变更的错位键与无效权重，展示旧配置警告。接入实际来源投影。以 `SetConfigToolTest`、`ConfigWatcherTest`、`PriorityResolverTest` 及应用 MCP 回环验证。状态见 [STATUS](../../agents/STATUS.md)。
3. 运行 `./mvnw -B -ntp test`、`node --test --experimental-test-isolation=none` 和 `git diff --check`，将结果记入 [STATUS](../../agents/STATUS.md)。变更涉及输入校验和显示，回退使用原代码与现有配置、数据库格式。
