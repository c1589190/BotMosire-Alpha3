# BMA3 预设加载工作区指令

> **已确认** · 2026-12-01（UTC+8）· [D-095](../DESIGN_RULINGS.md)

## 需求与范围

> 所以实际要做的只有让插件的bma3预设支持standard预设的@deepseek-ai/dsh-agent-instructions，能否实现目标？

BMA3 在预设作用域挂载 Standard 使用的 DSH 原生工作区指令插件，使用同样的 `maxBytes: 65536`。用户在会话工作目录维护 `AGENTS.md`，系统提示词按原有文件规则加载。宿主负责读取、注入和更新工作区指令。长会话由 billion-context 的既有持久消息保护覆盖。 [Standard 配置](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/bundle/web-app/presets/standard.patch.yml#L10-L18) · [宿主与代理验证](2026-12-01-dsh-agents-md-read-reminders-design.md#简化选项直接加载工作区正文)

## 不变量

- 文件正文以 DSH 原生 `agent-instructions` 用户上下文在首个请求准入。工作区发现、预算、恢复及刷新均沿用 Standard。宿主外部编辑沿用原生刷新边界。
- BMA3 预设内挂载工作区指令。不同工作区的文件按照各自会话的工作目录发现。
- 系统提示词、Inbox 唤醒和 ACK 各自沿用现有入口。压缩由 billion-context 按现有策略管理，工作区指令正文使用其原生持久身份。

## 验收判据

1. BMA3 预设可加载宿主原生包，预算与 Standard 一致。
2. 在 DSH `0.2.2-rc.5` 组合环境中，两个 BMA3 会话在首轮各收到自己工作目录的 `AGENTS.md` 正文和配置的系统提示词。后续回合复用已准入基线。
3. 无匹配工作区文件时，原生加载器依其默认发现与回退行为运行。不同预设维持各自的工作区指令挂载关系。
4. 使用 DSH 实际生成的基线在 billion-context `0.1.218` 回环折叠后，Mock 上游仍收到原文。真实模型的指令遵循单独记录。

## 未决问题

当前方案覆盖模型取得工作区指令正文。每次折叠后重新读取磁盘的场景由提醒设计草案另行记录。
