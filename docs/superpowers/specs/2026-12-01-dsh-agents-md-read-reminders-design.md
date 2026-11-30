# BMA3 会话启动与压缩后读取 AGENTS.md

> **草案** · 2026-12-01（UTC+8）

## 需求与范围

> 能否改成会话开始和每次触发bili压缩的时候注入一条消息提醒Agent查看AGENTS.md？我准备把具体人设放在AGENTS.md里，系统提示词改得简单一些

目标为 BMA3 预设的 DSH 会话。提醒以 `user` 文字进入模型请求，指向当前会话工作目录的 `AGENTS.md`。由用户维护文件和简单系统提示词。BMA3 继续按现有方式选择系统提示词文件，压缩继续归 billion-context。 [现有预设契约](2026-11-24-dsh-unified-plugin-linux-design.md#日常使用) · [D-082](../DESIGN_RULINGS.md) · [版本调查](../reports/2026-12-01-dsh-billion-context-persona-investigation.md)

## 提醒时机

| 触发 | 拟定行为 |
|---|---|
| 会话首个实际模型请求 | BMA3 预设的 `agent/pre-step` 在已准入的人工输入或 Inbox 唤醒后追加独立 `user` 提醒。宿主成功提交该消息后，在同一会话重启或恢复仍以已提交记录去重。 |
| Agent 调用 bili `compress` 且提交了折叠 | 下一次模型请求出现读取提醒。bili 的工具 HTTP 应答带结构化结果，现有 DSH 原生插件把它转换成纯文本工具结果。宿主可以观察这一回执，精确确认压缩提交需要结构化状态。 |
| bili 内部预压缩、溢出后折叠重试 | 折叠和下一次模型请求都可能发生在同一代理 HTTP 请求中间，DSH 没有工具回执。需要代理在首次发出带有新折叠的主会话请求时提供提醒。 |

建议文字为「请先读取当前工作目录中的 `AGENTS.md`，按其中的人设和注意事项继续处理当前任务。」代理压缩完成后可把首句换成「上下文刚完成压缩，请重新读取……」。保留最后一条历史提醒属于模型上下文生命周期问题。本方案按触发重新提醒，普通提醒保持可折叠。

[DSH 准入钩子](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/docs/subsystems/core.md#L1014-L1031) · [bili 的工具回执](https://github.com/ranxianglei/billion-context/blob/v0.1.218/src/agent/dsh-native.ts#L918-L943) · [代理请求内溢出恢复验证](https://github.com/ranxianglei/billion-context/blob/v0.1.218/tests/issue1195-overflow-refold.test.ts)

## 不变量

- 提醒只随目标 BMA3 会话已有的模型请求发送，加载插件、工具续步、失败重试与重复通知本身不唤醒会话。
- 以实际提交的折叠为触发，压缩提示、拒绝、空操作与重复响应不生成新的提醒。同一次压缩批次只发一条。
- 人工输入、Inbox 消息与提醒保持各自来源身份。提醒不修改 Inbox ACK、消息板和原有工具回执。
- 提醒只指向当前会话工作目录。多个会话或工作区的提醒及压缩事实按各自会话归属。
- 先确认代理压缩事实再发压缩提醒。失败或无法查证以受限状态呈现，保持普通会话请求可用。

## 代理接入与待确认事项

稳定版提供 `egressTransforms`，覆盖常规请求、重试和代理内部压缩循环。它得到会话 ID、出站请求和转发阶段，公开契约没有已提交折叠的身份或计数。要覆盖每次代理内部提交，需要由 billion-context 提供结构化折叠信号，或用户同意用可见摘要变化推断。后者可作为轻量方案，但无法要求对所有提交做逐次确认。

全覆盖建议由代理在首个压缩后请求中追加 `user` 提醒。代理内部继续请求时，DSH 尚未重新组装自己的请求。若业务要求在 DSH 会话日志也看到该提醒，需要另外把压缩事实通知宿主，并约定宿主何时写入及如何避免再次发送。待确认目标是模型收到提醒即可，还是还需要宿主日志同步。 [出站扩展契约](https://github.com/ranxianglei/billion-context/blob/v0.1.218/docs/configuration.md#L639-L650)

### DSH 显示与代码落点

- DSH Web rc.5 把已追加到会话且来源是插件的 `user/message` 投影成「上下文注入」行，详情默认折叠。使用 `form: 'notice'` 和短 `summary` 会在折叠行显示摘要。代理只改写模型出站请求时，没有相应的 DSH 会话事件可供该界面投影。 [消息投影](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/client/ui-chat/src/client/conversation-nodes/message.ts#L81-L111) · [默认折叠](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/client/ui-chat/src/client/chat/ContextInjectionRow.tsx#L20-L35) · [通知摘要](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/client/ui-chat/src/client/chat/ContextBody.tsx#L569-L573)
- BMA3 拟在 `dsh-plugin/lib/preset.js` 挂一个预设内提醒组件。组件负责 `agent/pre-step`、消息来源、按会话去重和定向测试。插件入口已有传递预设配置的能力，`persona.js` 继续从用户所选文件读取简单系统提示词。原有会话热更新时，宿主保留的预设作用域需另行验收。 [预设组成](../../../dsh-plugin/lib/preset.js#L108-L134) · [插件配置传递](../../../dsh-plugin/lib/plugin.js#L101-L127) · [现有预设恢复入口](../../../dsh-plugin/lib/preset-recovery.js#L10-L26)
- bili 配置可注册出站扩展代码，精确触发仍需要代理提供压缩提交标识。扩展按 BMA3 会话作用域启用，需有明确的会话归属信号；同一个模型可服务多个预设。若要求压缩提醒在 DSH 可见，另定义代理回报给宿主的接口，并按同一个压缩标识去重。 [出站扩展上下文字段](https://github.com/ranxianglei/billion-context/blob/v0.1.218/src/egress-transforms.ts#L45-L62)

## 验收判据

1. 新 BMA3 会话首个真实请求包含读取提醒，人工或 Inbox 的首轮输入均适用。重开相同会话、请求重试及非 BMA3 会话不重复首轮提醒。
2. 普通 `compress` 成功、代理发送前预压缩及代理溢出重试三种情况，Mock 上游看到首个压缩后主请求带独立 `user` 提醒。失败、无效和重复压缩不增加提醒。
3. 多会话并行时只影响对应会话。真实 DeepSeek 的读文件行为单独验收，不以 Mock 请求通过代替。
4. 用户放置的 `AGENTS.md` 和系统提示词可以独立维护。文件修改后下一次读取能见到新内容。

## 简化选项：直接加载工作区正文

若目标是模型在长会话里能看到工作区 `AGENTS.md`，可在 BMA3 预设挂载 DSH 自带的 `@deepseek-ai/dsh-agent-instructions`，沿用 Web Standard 的 `maxBytes: 65536`。DSH 在首轮把正文写成用户角色的工作区指令，界面可从「上下文注入」查看。billion-context `0.1.218` 已默认保护工作区基线和各文件的最新变更通知。这条路径直接复用宿主文件发现、状态与注入机制。DSH 不持续监视宿主外部编辑。 [Web Standard 挂载](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/bundle/web-app/presets/standard.patch.yml#L10-L18) · [宿主加载与刷新](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/context/agent-instructions/README.zh.md#L27-L48) · [代理按文件保护更新](https://github.com/ranxianglei/billion-context/blob/v0.1.218/src/durable-message-guards.ts#L118-L156)

发布版 DSH 探针验证两个普通目录分别注入各自的 `AGENTS.md`，Inbox 唤醒首轮收到原文，后续回合复用基线。使用该探针生成的实际文本跑 `0.1.218` HTTP 回环折叠，基线原文留在 Mock 上游请求中。日志为 `/tmp/bma3-dsh-context.KLKpa3/{dsh-native-agents-md,bili218-native-agents-md}.log`。用户确认采用后，正式设计及 BMA3 挂载验证见[工作区指令设计](2026-12-01-dsh-workspace-instructions-design.md)与[项目状态](../../agents/STATUS.md)。
