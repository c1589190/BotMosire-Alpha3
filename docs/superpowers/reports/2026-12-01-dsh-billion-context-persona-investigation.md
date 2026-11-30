# DSH rc.5 与 billion-context 的人设注入调查

> 类型：调查（时间点快照，只作追溯，不作当前事实）
>
> 日期：2026-12-01（UTC+8）
>
> 方法：核对本机安装版本与对应源码，让发布版 DSH 核心生成合成人设快照，再交给同版本的 billion-context HTTP 代理，对比压缩前后 Mock 模型实际收到的请求。
>
> 触发：用户实测系统提示词中的 Bot 人设和注意事项表现不稳定，希望先查清可用的 user 上下文注入机制。

## 已确认事实

### 版本和两层上下文

- 本机 `dsh --version` 为 `0.2.2-rc.5`，Web profile 安装了 `billion-context@0.1.216` 与 `dsh-context@0.84.1`。调查使用 DSH tag `dsh-v0.2.2-rc.5`（`9c2670d3bce5275e0d1610272958121af87787bb`）和 `npm view billion-context@0.1.216 gitHead` 指向的 `6a641f378537e06e7430ec90c9abf035ffa12377`。已安装版本只能确认本机取证基线，使用反馈中的远端会话版本及代理模式仍待核对。
- DSH 保存会话事件和当前请求使用的历史视图。原生 agent loop 先提交经过准入的消息，再从会话构造模型请求。DSH 随路由能力处理系统提示词变更。DeepSeek Messages 把有效系统提示词放在顶层 `system`，声明支持在历史中更新的路由还可在后续回合插入 `system` 更新。人的输入与紧随其后的 user 上下文可以合并到同一个 `role: "user"` 的不同文本块。宿主内部的 `source.kind` 不随这些文本块发送。[`agent.ts`](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/core/agent-loop/src/agent.ts#L441-L496) · [DeepSeek Messages 序列化](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/llm/llm-deepseek/src/serialize.ts#L80-L157)
- billion-context 的 DSH 原生插件在工具就绪且请求能归属会话时标记 `x-bili-plugin: dsh` 和会话 ID。代理按会话维护自己的压缩段和摘要，重建发给上游模型的请求。模型可以调用 `compress` 折叠一段历史，通过 `search_context` 或 `decompress` 查询或恢复。代理压缩可以改变模型看到的历史，而 DSH 会话日志仍保有原始事件。`dsh-context` 的 `/context` 是 DSH 侧的查看入口。查这类问题时需要同时看它和代理转发结果。插件未就绪时存在无身份的 wire 模式。 [原生插件请求归属](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/src/agent/dsh-native.ts#L2598-L2623) · [代理的压缩工具](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/README.md#context-management-tools) · [BMA3 压缩责任 D-082](../DESIGN_RULINGS.md)

### Bot 人设、Inbox 和原生 user 上下文

| 入口 | DSH 如何提交 | 代理压缩后的含义 |
| --- | --- | --- |
| BMA3 `systemprompt.md` | BMA3 预设的人设插件读取显式文件、适用的工作区文件或 DSH 共享文件，组装为系统提示词。默认完整替换系统提示词的段落。共享文件已有非空内容时，空文件会沿用上次读到的正文。 | 两种协议的回环压缩均保留了对照所用的稳定系统提示词。模型执行人设的稳定性和线上实际请求仍待单独测量。 |
| BMA3 Inbox | `agent.followup()` 排入一条 `role: "user"`，`source.kind` 为 `bma3-inbox`，可唤醒 Agent。 | 普通历史输入，沿用代理对当前轮、最近消息和可折叠范围的通用规则。Inbox 的确认由 BMA3 自己管理。 |
| DSH `systemPrompt.context()` | DSH 把各命名贡献合成一个 `<system-reminder>` 文本块，作为 `user/message` 写入会话。首次、内容变化、清空或宿主替换了当前快照后，下一次请求可生成新快照。内容相同则沿用已有历史。 | 代理须识别并保护这段文本，才能在长会话折叠时保住原文。`required: true` 仅参与 DSH 自身的可选上下文筛选。 |

[BMA3 人设](../../../dsh-plugin/lib/persona.js#L89) · [BMA3 Inbox 注入](../../../dsh-plugin/lib/inbox.js#L2315) · [DSH PromptContext 契约](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/docs/subsystems/system-prompt.md#L80-L96) · [DSH 快照恢复与更新](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/core/agent-loop/src/runtime-context.ts#L125-L179)

### 本次复现的兼容缺口

1. billion-context `0.1.216` 在 DSH 路径通过文本归类持久上下文。运行时快照需要包含 `Current runtime context` 才会归为 `durable/runtime-context`。默认 `protectedLatestTools` 的 `durable/*` 只保护每类最新一条。用户配置任何 `durable` 保护模式会接管整组默认规则。 [代理分类](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/src/durable-message-guards.ts#L136-L158) · [DSH 专属分支与保护配置](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/src/durable-message-guards.ts#L362-L410)
2. DSH rc.5 的**首次和更新**快照都改用 `The following information describes your current session`，只有清空通知仍使用旧标记。用发布版 DSH 核心生成的首次和更新快照都被真实代理折叠。后续 Mock 模型请求含摘要和系统提示词，人设原文标记消失。含旧标记的对照和清空通知均保留。这个结果在 Chat Completions、Messages 和将人的输入与快照放在同一个 Messages user 消息的不同文本块时均成立。 [DSH 发出的文本](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/core/agent-loop/src/runtime-context.ts#L164-L179) · [代理按文本块解析 Messages](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/kernel/src/wire/anthropic.ts#L100-L139)
3. DSH 只有在自己的历史发生替换或上下文变化时补发。宿主仍保留原快照时，代理单独折叠该位置不会触发补发。一次注入在短会话和刚更新时可见，积累到能折叠的位置后便可能只剩摘要。实验的摘要刻意省略原文，用于验证代理能否保证原文留存。有可能由真实模型把部分信息写进摘要，具体由当次摘要内容决定。 [DSH 的保留状态](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/core/agent-loop/src/runtime-context.ts#L125-L167)

## 推断

- 把人设直接从 `systemPrompt.section()` 改到 `systemPrompt.context()` 会改变模型收到的角色，也会引入上述压缩缺口。把旧标记加在同一个 DSH 原生快照里可以复用现有保护，对照已验证。该身份属于合成后的整条运行时快照，由工作区人设和其他贡献共用，升级后仍需按完整生命周期复验。另造一条独立消息并借用旧标记会竞争同一个“最新快照”身份。
- 系统提示词长期表现不稳定可能涉及预设恢复、路由上的系统提示词更新、上下文位置或模型对内容的执行。现有实验只验证文本去了哪里。已有稳定系统提示词跨过了此次折叠，尚无证据把线上表现归因于代理删除系统提示词。

## 待用户拍板

| 路径 | 效果和取舍 |
| --- | --- |
| BMA3 按会话作用域使用 `systemPrompt.context()`，同时修正代理对 rc.5 快照格式的识别 | 人设和注意事项通过原生 user 快照进入，保留内容变更才更新的生命周期。可让代理认识 rc.5 两种非空格式及清空格式。若短期只改 BMA3，可评估给合成快照加兼容标记。旧会话、清空、其他原生贡献一起纳入验收。 |
| BMA3 在每次真正唤醒的首个 `agent/pre-step` 注入简短 user 提醒 | 人设或关键注意事项跟在当前人工输入或 Inbox 唤醒后，不依赖旧历史里的一条消息长期可见。每轮会增加输入和宿主日志条目。依靠 DSH 的有作用域准入钩子保持原消息来源及 ACK 身份。对一次性手工注入，`agent.inject()` 可以排到下一步且不唤醒空闲 Agent。 |
| DSH 工作区 `AGENTS.md` 作为静态试验入口 | 原生 `agent-instructions` 把工作区基线组装成 user 上下文，代理以 `Instructions from:` 识别并保留基线。回环已验证该文本格式能穿过压缩。BMA3 预设本身没有挂该模块，现场还需确认作用域。文件更新走 DSH 的指令协调，增量有自己的格式，不能按基线保护来推断。 |

[DSH 准入钩子](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/docs/subsystems/core.md#L383-L397) · [无唤醒注入](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/docs/subsystems/core.md#L135-L143) · [工作区指令基线](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/context/agent-instructions/src/index.ts#L192-L221) · [BMA3 预设组成](../../../dsh-plugin/lib/preset.js#L108)

## 验证记录

证据目录为 `/tmp/bma3-dsh-context.KLKpa3/`。脚本只使用合成输入、隔离 HOME 和 127.0.0.1。DSH 部分使用发布版核心和 Mock LLM 适配器，代理部分使用精确版本源码和 Mock HTTP 上游。两段以 DSH 实际生成的合成快照为交接数据。

- `node --import <tsx loader> <DSH 源码目录>/role-probe.ts <证据目录>/dsh-fixture.json`，rc=0，5 项断言组通过。涵盖普通输入后的快照位置、原文保留、Inbox 来源、内容变化、宿主替换后补发和清空。日志 `dsh-role.log`。
- 在 billion-context 源码目录执行 `node --import <tsx loader> --import <证据目录>/resolve-proxy.mjs --import ./tests/preload-test-env.mjs --test tests/issue2481-dsh-runtime-context.test.ts`，rc=0，4/4。日志 `bili-upstream.log`。
- 同一测试命令分别换用 `tests/local-rc5-context.test.ts` 和 `tests/local-rc5-merged-messages.test.ts`，传入 `PROBE_FIXTURE=<证据目录>/dsh-fixture.json`，两轮均 rc=0，分别为 11/11 和 7/7。证据为 `bili-rc5-fold.log` 与 `bili-rc5-merged-messages.log`。
- 反馈中的远端 DSH 实例、真实 DeepSeek 输出与人设遵循效果、代理自动触发折叠的时机，均为 `NOT_RUN`。

## 后续核对：恢复、检查点和保留配置

- `search_context` 可定位压缩历史，`decompress({blockId, full:true})` 可按块读取仍可访问的原文。回取是工具结果，大块可写到文件，后续请求仍使用折叠视图。显式开启 `compress.blockOps.enabled` 时，`acp_restore` 将已经用 `acp_retire` 移出的摘要放回常驻视图。 [原文回取](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/src/decompress-shared.ts#L148-L163) · [压缩块操作](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/docs/configuration.zh-CN.md#L1626-L1637)
- 使用统一存储的代理可经本机 `POST /__bili/replicas` 保存当时的会话状态，支持 `label` 和 `pinned`。`POST /__bili/replicas/<cpId>/restore` 恢复成新的代理会话 ID，保存点已有的压缩状态随之恢复。DSH 侧分支走独立的宿主 fork 与代理状态继承。 [管理路由](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/src/server/admin.ts#L698-L775) · [存储恢复](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/src/persist.ts#L2788-L2819) · [DSH 分支继承](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/src/agent/dsh-native.ts#L1366-L1381)
- `compress.preserveRecentMessages`、`compress.preserveRecentTokens` 保护最近窗口，`compress.protectedTools` 和 `compress.protectedLatestTools` 按工具或代理已识别的持久身份做硬保护。配置没有按任意 user 消息 ID 或关键词钉住原文的入口。可选的 `compress.rules: true` 经原生插件的工具清单提供 `acp_rule`，在会话中保护短规则的工具调用与结果。 [保留范围](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/docs/configuration.zh-CN.md#L1503-L1515) · [保护工具](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/docs/configuration.zh-CN.md#L1537-L1553) · [规则工具](https://github.com/ranxianglei/billion-context/blob/6a641f378537e06e7430ec90c9abf035ffa12377/src/config.ts#L600-L611)
- 沿用上述 Node 命令，将测试入口换成 `tests/storage-replicas.test.ts` 和 `tests/local-rc5-recovery.test.ts`。分别 rc=0、4/4 和 2/2，日志 `bili-replicas.log` 与 `bili-rc5-recovery-rerun.log`。前者验证创建、恢复新 ID 和保留标记，后者验证已折叠的人设原文可以回取、下一轮仍沿用折叠视图。现场 DSH 恢复操作为 `NOT_RUN`。

## 后续核对：0.1.217、0.1.218 和主分支

本机 Web profile 与本机全局 npm 安装仍是 `0.1.216`。2026-12-01 查询 npm，`latest` 为 `0.1.218`（`459b5d23a5463f280e423ca6139c651b0b2a5430`），`master` 为 `0.0.1354-master.bc0d6e9`（`bc0d6e996e1201fe99820b41fde5f00dc50b91a4`）。下述能力已在稳定版源码中找到。此前关于标记不匹配和无法配置普通 user 正文保护的结论适用于 `0.1.216`。 [0.1.217 发行](https://github.com/ranxianglei/billion-context/releases/tag/v0.1.217) · [0.1.218 发行](https://github.com/ranxianglei/billion-context/releases/tag/v0.1.218)

- **原生快照。** `0.1.217` 合入 #7087，识别 DSH 从 rc.3 开始使用的两种非空快照文本，同时兼容旧文案和清空通知。DSH rc.5 仍用同样的格式。`0.1.218` 的默认策略按 `durable/runtime-context` 保留最新快照。直接使用 `systemPrompt.context()` 的合成贡献即可复用这套识别。 [上游问题](https://github.com/ranxianglei/billion-context/issues/7085) · [合并修复](https://github.com/ranxianglei/billion-context/pull/7087) · [0.1.218 分类器](https://github.com/ranxianglei/billion-context/blob/v0.1.218/src/durable-message-guards.ts#L230-L245)
- **普通 user 消息。** `0.1.217` 和 `0.1.218` 都支持 `compress.protectedUserPatterns`，在 user 文本块上按子串做硬保护。匹配的每次注入都保留，旧版本也会留在历史里。作用域分全局、provider 和模型，最深层整数组替换。实时保存最新人设更适合走原生快照，一次性的独立上下文可按专用标记配置。 [配置契约](https://github.com/ranxianglei/billion-context/blob/v0.1.218/docs/configuration.md#L1592-L1597)
- **工作区指令。** 新版把 DSH 的 `AGENTS.md` 基线与编辑、新发现和移除的通知分别归类。默认保护原基线和每个文件路径上的最新通知。使用这条路径的前提仍是目标 DSH 会话挂载 `agent-instructions`。 [工作区变更归类](https://github.com/ranxianglei/billion-context/blob/v0.1.218/src/durable-message-guards.ts#L118-L156)
- **断点。** 对外 fork 原始快照默认容量从 `0.1.216` 的 16 MiB 提到 `0.1.218` 的 100 MiB。新版还带默认关闭的 SQLite 出站操作日志。已启用该机制的会话走当前点分支，`/__bili/replicas` 会拒绝早于当前水位的 `opSeq`。操作日志的内部重放能力与对外可用的任意历史点恢复有区别。 [容量配置](https://github.com/ranxianglei/billion-context/blob/v0.1.218/docs/configuration.md#L1072-L1077) · [默认开关与依赖](https://github.com/ranxianglei/billion-context/blob/v0.1.218/docs/egress-plane.zh-CN.md#L84-L99) · [管理 API 水位门禁](https://github.com/ranxianglei/billion-context/blob/v0.1.218/src/server/admin.ts#L829-L858)

在 `0.1.218` 源码目录沿用 Node 测试命令，解析入口换为 `resolve-proxy218.mjs`。上游 `tests/issue2481-dsh-runtime-context.test.ts`、`tests/protected-user-patterns.test.ts`、`tests/issue2447-dsh-workspace-instructions.test.ts` 合跑 rc=0、14/14，日志 `bili218-upstream.log`。使用 rc.5 生成的快照和 DSH Messages 合并形态运行 `tests/local-rc5-latest.test.ts`，rc=0、5/5，日志 `bili218-rc5.log`。首次快照保住，更新后只保留最新快照，清空后只保留清空通知。普通 user 对照可折叠，加匹配配置后两个历史版本均保留。原 profile 原地升级、既有压缩块升级后的自动恢复、主分支运行期及真实模型行为均为 `NOT_RUN`。

## 后续核对：普通 user 正文保护的注入边界

- 代理的配置作用于进入压缩内核的 user 文本块。对于 DeepSeek Messages，DSH 可能把相邻 user 消息合成一条 wire 消息，代理仍按其中的文本块分别匹配。带标记块受到硬保护，同一 wire 消息中的普通块仍可折叠。标记应与需保留的正文放在同一文本块。压缩内核另外保留开场 user wire 消息，复现时将测试人设放在中间回合，排除开场保留影响。 [DSH 合并角色](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/llm/llm-deepseek/src/serialize.ts#L118-L129) · [代理按块解析](https://github.com/ranxianglei/billion-context/blob/v0.1.218/kernel/src/wire/anthropic.ts#L125-L139) · [开场保留](https://github.com/ranxianglei/billion-context/blob/v0.1.218/kernel/src/prune.ts#L521-L543)
- 验证发布版 DSH 的 `agent.inject()` 在空闲时只排队，`agent/pre-step` 追加的自定义 user 消息可随 Inbox 唤醒进入同一次请求，后续回合沿用已经准入的消息。BMA3 若使用该入口，应按预设或会话挂载，由 DSH 将准入消息写进会话。已有 Inbox 消息、ACK 身份以及 Java 上下文镜像各有自己的流程。 [DSH 准入提交](https://github.com/deepseek-ai/deepseek-harness/blob/dsh-v0.2.2-rc.5/packages/core/agent-loop/src/agent.ts#L468-L485) · [BMA3 上下文镜像](../../../dsh-plugin/lib/context.js#L181-L187)
- 实测 `POST /__bili/config/reload` 让匹配规则进入下一轮有效配置，已压缩的旧原文仍由现有摘要覆盖。匹配规则没有替换、撤销或自动回取语义。重新注入可得到一条受保护的新消息。将多个历史版本都打上同一标记会保留所有版本。 [重载实现](https://github.com/ranxianglei/billion-context/blob/v0.1.218/src/server/admin.ts#L1065-L1083) · [匹配和配置组合](https://github.com/ranxianglei/billion-context/blob/v0.1.218/src/compress-settings.ts#L311-L332)
- 沿用前述 DSH 命令执行 `prestep-pin-probe.ts`，rc=0、1 项断言组，日志 `dsh-prestep-pin.log`。沿用 `0.1.218` 探针命令执行 `tests/local-protected-pattern-reload.test.ts` 与 `tests/local-protected-block-isolation.test.ts`（后者用 `--test-name-pattern=configured-user`），均 rc=0、1/1。日志 `bili218-protection-reload.log` 与 `bili218-protected-block-isolation.log`。真实 DSH Web profile 装配、原地撤回旧消息和模型遵循效果为 `NOT_RUN`。
