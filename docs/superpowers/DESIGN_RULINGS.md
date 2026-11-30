# 设计裁定索引（D-xxx）

> 用户设计裁定的**逐字原话**与落点。维护裁定在 [`../agents/MAINTENANCE_RULINGS.md`](../agents/MAINTENANCE_RULINGS.md)。
> 引用格式：`D-xxx · 日期 · 来源 · 原话`。
> 标记 `〔转述〕` 的条目是压缩后的要点，不是逐字引文。

| ID | 日期 | 来源 | 裁定（原话或转述） | 落点 |
|---|---|---|---|---|
| D-001 | 2026-11-09 | 本会话用户消息 | 「当前目录将会作为隔壁项目的继承与重构被开发」 | 根 `AGENTS.md` §2；继承调查报告 |
| D-002 | 2026-11-09 | 本会话用户消息 | 「那QQ协议方面就用单正向WS吧」 | QQ 适配器第一版只开正向 WS：同一连接收事件/调 API，不双开 WS+HTTP |
| D-003 | 2026-11-09 | 本会话用户消息 | 「DSH插件不单单要维护Inbox的实际注入，还要维护一个简单的角色扮演用系统提示词、工具组预设，这两个东西是分开的小组件，但是统一在一个插件中维护」 | 一个 DSH 插件包，内部三个独立 module/row：Inbox 注入、角色提示词、工具组预设；配置/测试/失败域分开 |
| D-004 | 2026-11-09 | 本会话用户消息 | 「inbox肯定是要做成独立常驻服务的」<br>「单论Inbox服务端lib，只管单个Inbox的封装状态，包括有多少需要处理的条目、什么时候推送、什么时候被消费等」 | Inbox 独立常驻服务；服务端 lib 只封装单 Inbox 状态机，不拥有正文、不知道平台、不做传输 |
| D-005（提议） | 2026-11-09 | 本会话用户消息 | 「我的想法是，这种网页端比较成熟的应用，可以让服务端对接Windows/Linux的成熟Chronium，封装一套简单的登录、状态保存机制，方面Agent自己操作，进行登录、服务端linux屏幕控制等服务端本体环境不方便做的事」 | 浏览器 sidecar（Chromium/Playwright）负责网页登录/状态保存/截图操作；Linux 全桌面控制是否纳入，**未定，待评审** |
| D-006 | 2026-11-09 | 本会话用户消息 | 「走jlink+jpackage吧」<br>「类似billion context，首次安装时检测机器上是否有botmosire-a3程序，如果没有就从github上拉安装包安装，哦对了，botmosire的dsh插件也要做到一站式标准安装」 | Java 21 用 `jlink`/`jpackage` 产出自带运行时的 app-image；DSH 插件负责首次检测、从 GitHub Release 下载/校验/安装；服务由 systemd 常驻 |
| D-007 | 2026-11-09 | 本会话用户消息 | 「botmosire-a3的配置文件系统和日志系统必须优秀，允许部分服务热修改配置文件重连（例如qq连接……其实qq模块本来就该允许多账号热插拔吧？反正onebot协议本来就允许多开），日志则是该录入的调试信息都要录入」 | 配置采用分模块 schema + 热重载/对账；QQ 账号 registry 支持热插拔；日志结构化、分级、脱敏、可动态调级 |
| D-008 | 2026-11-09 | 本会话用户消息 | 「首先是底包……agentlib（带标准AgentTool实现，自动把AgentTool注册到MCP并走agentlib本土渠道暴露）、qqconnect……webconnect……是肯定需要的……此外还有新的inbox，inbox也要依赖agentlib，提供标准MCP、HttpAPI，最终全部整合到app，顺便挂WatchDog或者监控之类的」 | 初版模块：`agentlib` / `qqconnect` / `webconnect` / `inbox` / `app`；connect 模块实现标准 `AgentTool`，app 统一注册 MCP；**共享 core/store 是当前缺项，待确认** |
| D-009 | 2026-11-10 | 本会话用户消息 | 「对于单次inbox注入的单个显示条目，类似于QQ客户端的单个窗口（如图1），应当只显示大约4~8条最后消息」 | Inbox item 是会话窗口，只保留最近 N 条（N=4..8，默认 6）；完整消息在消息板；见 [spec](specs/2026-11-10-inbox-panel-sse-design.md) §4、§6 |
| D-010 | 2026-11-10 | 本会话用户消息 | 「对于显示条目本身，应当只显示优先级最高的前4~8个条目」 | 每次面板最多 M 个条目（M=4..8，默认 6）；默认保持最高优先级层、层内取前 M 个、不足不补；见 spec §4.3、§8 |
| D-011 | 2026-11-10 | 本会话用户消息 | 「消息来源、消息本身的自带关系（是否带有图片？是否带有引用关系？是否是嵌套聊天记录？不用完全展示，但是诸如引用等，概要是肯定要的），应当标清楚，实在无法在inbox中标清楚则也不需要上额外的提示词引导Agent去看history，Agent很聪明，不要浪费token」 | 行内标 source/时间/序号/发送者 + `[@]`/`[引用]`/`[图片]`/`[合并转发]` 摘要；不写 history 引导语；不出现图片 URL/rkey；见 spec §6 |
| D-012 | 2026-11-10 | 本会话用户消息 | 「不管是多少条消息还是多少个条目，都应该做进配置文件方便配置和热重载」 | `inbox.display.maxMessagesPerItem`、`maxItemsPerPanel` 等进 `config/app.yaml`；`ConfigWatcher` 热更新 `RuntimePolicy`；见 spec §5 |
| D-013 | 2026-11-10 | 本会话用户消息 | 「一个inbox总面板一个sse，其中的”窗口“事实上就是不同来源的inbox条目，它不需要被额外监听、订阅、维护，只需要等qqbot后端推送过来然后被动地添加就行，在查看上进行进一步限制——inbox总面板被推送的作用就是提示Agent干活，它不需要额外承担更多内容」 | 一个 inbox 一条 SSE；source 只是面板条目，没有 per-source subscription/lease；SSE 只推受限面板/心跳，ack 是面板游标；见 spec §3、§7 |
| D-014 | 2026-11-10 | 本会话用户消息 | 「来源字段的通用性，今天有qqconnect维护的qq来源（qqgroup/xxx/xxx、qqprivate/xxx），明天可能还有bilibili/xxx、wechat/xxx，这样的字段通用识别能实现吗？需要加一个简单的util方便inbox读取吗」 | `SourceAddress` 保持 `platform/...` opaque；`SourceView`+`SourceLabeler` 由 adapter 提供 label；Inbox 不 switch platform；保留 `qq_group/qq_private`，新平台用 `bilibili/...`、`wechat/...`；见 spec §4.1 |
| D-015 | 2026-11-10 | 本会话用户消息 | 「各类消息来源的通用优先级适配也一并整合」 | `PriorityResolver` 统一 platform 默认权重、per-source 覆盖、备注、信号权重、per-source threshold；QQ 只是第一个 adapter；见 spec §8 |
| D-016 | 2026-11-10 | 本会话用户消息 | 「消息发送tool等Agent自己写自己发的tool，硬限制应当是可配置的，默认设3000字因为这是qq的单条消息限制」 | 所有文本发送经 `QqSendSupport`；`maxTextChars` 默认 3000，可配置；按 code point 计数；reject/split；见 spec §9 |
| D-017 | 2026-11-11 | 本会话用户消息 | 「消息来源设置可由tool调整的权重，超过300权重的inbox消息在inbox收到后1秒推送，没超过的则等30秒（两个时间都可配置）再统一推送，如果inbox在短时间内压入多条优先级小于300的消息，则默认不重置时间，等第一条优先级大于300的消息出现然后立刻一起推送，或者等第一条压入的优先级小于300的等待时间超过30秒后再推送；此外，优先级有各自数值，排序自然也是需要的」 | 三档推送时序：`≥immediateThreshold` 走 `importantDelaySeconds`（默认1s），其余走 `normalDelaySeconds`（默认30s）；批次以**最早一条**的入队时间为锚、不重置；任一条立即项到点就把全部 pending 一起 flush；`priority` 同时用于排序；见 [spec](specs/2026-11-11-priority-rules-and-push-schedule-design.md) §5 |
| D-018 | 2026-11-11 | 本会话用户消息 | 「是的，所有拿到的信息都必须通过inbox队列推送给bot，虽然在qq面目前没有任何硬响应字段」 | **全量入队**：取消 `notifyThreshold` 作为"进不进 inbox"的闸门；信号/权重只决定分数、推送时序与排序；QQ 面没有"这是回应你"的硬字段，因此不靠猜来丢消息 |
| D-019 | 2026-11-11 | 本会话用户消息 | 「iibot本来就有一个download机制，如果Agent通过qq历史消息或者群文件查看等方法拿到一个文件，可以返回一个文件id，通过额外的查看工具可以直接查看图片/文本，如果不是图片或者文本，或者图片/文本太大无法通过工具查看，则下载到bma3运行目录下自动生成的downloads文件夹中，其他平台也是如此；可直接返回的图片/文本直接通过工具查看」 | 统一 `fileId` + 查看工具 + `<dataDir>/downloads`；已实现 `qq_media_view`（2026-11-11）；MCP ImageContent 通道待真实宿主验证 |
| D-020 | 2026-11-11 | 本会话用户消息 | 「是的，推送的inbox面板中文本只显示有限的未ack条目，已ack的条目应当直接从inbox面板项目中删除；此外应该加一个按优先级额外搞的条目排序，允许批量ack指定序号、指定序号范围的条目，做成工具」 | 面板只显示未 ack；item 按 priority 排序；批量 ack 按序号/范围做成工具（**本批落了前两条**，批量 ack 列入后续） |
| D-021 | 2026-11-11 | 本会话用户消息 | 「不考虑任何兼容性，Alpha阶段搞什么版本兼容？」 | 允许 breaking：删除 `qq_source_weight_*` 三工具、删除 `qq_user_note.priority`、旧表/旧列直接 DROP，不留兼容层 |
| D-022 | 2026-11-11 | 本会话用户消息 | 「直接规划0.0.3」 | 版本目标 0.0.3；本轮**不发版、不打 tag**，后续还有改动 |
| D-023 | 2026-11-11 | 本会话用户消息 | 「可以设置一个-300，默认大部分消息来源都是0，QQConnect的At字段消息和私聊消息设置成301，不过这都是可以修改的配置项，一切取决于Agent意愿（例如Agent不但可以把qq_private整个根消息字段优先级设置成250，还可以把qq_private:132843233这个具体的小消息来源优先级额外设置成350，这里可以引入一个配置规则优先级）」 | 来源分数用**最具体前缀胜**的规则表；`dropBelow=-300`；一切可被 Agent 用 `set_config` 改写 |
| D-024 | 2026-11-11 | 本会话用户消息 | 「这个就随便了，建议是300本身也立刻注入」 | 立即档边界为 `≥ immediateThreshold`（300 本身即立即） |
| D-025 | 2026-11-11 | 本会话用户消息 | 「可以根据来源字段做机制，qq_private 为300 qq_group为200，然后额外给qqconnect出专门的配置项（同以格式化字段写在总配置文件），qq_at字段设置为+100这种，让配置更加灵活、统一」 | `weighting.sourcePriority`（来源基准分）+ `weighting.attributes`（平台属性加分，**加法**叠加）；QQ 的属性名由 adapter 提供 |
| D-026 | 2026-11-11 | 本会话用户消息 | 「qq_private为什么会有三级字段？qq_private被qqconnect解析，应当只读取是否为qq_private，以及/后面的qq号……不过确实应该加一个qq_sender，qq_sender/xxxx可以配置+多少多少，qq_name/具体名称字段包含 也可以；qq_name应该改成qq_self_name，表示bot自己的qq名称——哦对了，应该额外出self_qq、self_name等配置项；这些都是可以自由配置的」 | 配置键只有两级（`qq_private/<对方QQ>`、`qq_group/<群号>`）；`qq_sender/<qq>` 与 `qq_name/<子串>` 是加分项；`qq_self_name` 指 bot 自己的名字；`self_qq`/`self_name` 每账号 |
| D-027 | 2026-11-11 | 本会话用户消息 | 「1、qq_sender为什么不能和qq_private叠加？ 2、对，如果来源优先级小于-300，那就不注入了，直接丢掉 …… 4、额，我本来设想的是，Agent有标准的set_config工具，方便格式化修改自己的配置文件并走reload热重载，你没做吗？」 | `qq_sender` 与来源分数**叠加**；`< dropBelow` 的消息**不注入且不落消息板**；`set_config` 是分数的唯一写入口，写完靠 `ConfigWatcher` 热重载 |
| D-028 | 2026-11-11 | 本会话用户消息 | 「a 不落！」「b 不搞白名单，Agent想咋改咋改」「c 是的」「d 叠加」「e 看Agent怎么配置，如果+300那确实应该立刻注入」「f 是的」 | 丢弃即不落库；`set_config` 无白名单；self 身份每账号可取；名称匹配叠加；分值由配置决定是否跨立即线；旧分数入口全部退休 |

| D-029 | 2026-11-11 | 本会话用户消息 | 「N1 是的，出inbox注入筛选配置，一轮inbox被推送之后，重置一下等待时间，然后根据优先级排序、重新算等待时间来注入；每一个条目独立出ack」 | 每个 item **独立 ack**（全局 revision 只作观测）；推送一轮后**重置等待时钟**，按优先级重排、重算等待再推；新增 `inbox.push.minPriority` 作为注入筛选 |
| D-030 | 2026-11-11 | 本会话用户消息 | 「N2 是的」 | 批量 ack 的序号 = **面板当前排序下的 1-based 显示序号**，并绑定 `revision` 校验；允许跨 source |
| D-031 | 2026-11-11 | 本会话用户消息 | 「N3 可以设一个比较长的等待时间和数量限制」 | 保留期可配：`inbox.retention.maxAgeDays`（默认 30）+ `maxItems`（默认 5000）；只清 ACKED |
| D-032 | 2026-11-11 | 本会话用户消息 | 「N4 是这样」 | `inbox_wait`：等"面板出现未 ack 条目"，默认 20s、硬顶 60s，**只读不 ack**，超时返回 `changed:false` |
| D-033 | 2026-11-11 | 本会话用户消息 | 「N5 允许」 | OneBot 连接诊断可在握手失败后主动探测同 host:port 的普通 HTTP，用于区分"HTTP API 端口"与"路径/token 问题" |
| D-034 | 2026-11-11 | 本会话用户消息 | 「N6 可以」 | MCP 401 响应体带 `errorCode`/`reason`/`headerPresent`/`hint`（只出现环境变量名，不出现 token 值），日志升 ERROR |
| D-035 | 2026-11-11 | 本会话用户消息 | 「N7 先走标准read_image吧」 | 媒体先走"落盘 + `read_image`"；MCP ImageContent（`assetDocIds`）暂不接 |


## D-029..D-035 代码环境语义

- **D-029**：`InboxService.ackItems/ackIndices`；`PanelItem.index`；`lastFlushAt` 作为新一轮的排程锚点；`InboxRuntime.pushMinPriority` 控制"进面板但不唤醒"。
- **D-030**：`inbox_ack` 的 `indices` / `rangeFrom+rangeTo`；`checkRevision` 拒绝过期 revision（`REVISION_CONFLICT`）。
- **D-031**：`InboxStore.purge(cutoff, maxItems)`；`InboxService` 每 100 次 append 与启动时清理。
- **D-032**：`InboxWaitTool`（`MAX_TIMEOUT_MS=60000`）；HTTP SSE 与工具共用 `InboxService.awaitPush`。
- **D-033**：`OneBotDiagnostics.of/probeHttp`；`AccountRegistry.Fault` + `recordFault`；`qq_account_list.lastError`。
- **D-034**：`Bma3McpServer.authFailure/unauthorizedBody` + `authHint`。
- **D-035**：`QqMediaViewTool` 返回 `path` + `hint`；`ToolAssetResolver` 未接线。

| D-036 | 2026-11-11 | 本会话用户消息 | 「删掉多余的工具和测试」 | 删除 legacy delivery 唤醒路径（`Delivery`/`DeliveryState`/`DeliveryAck`/`due()`/`ack(deliveryId)`/`/deliveries/*` HTTP/`inbox_delivery` 表/`retryTtl`+`maxAttempts`）与其专属测试；再删三个与保留工具重复的工具：`qq_recent_messages`、`qq_account_login_info`、`qq_user_note_get` |

## D-036 代码环境语义

- `bma3-inbox`：`ItemStatus` 只留 `AVAILABLE/ACKED`（老库里的 DELIVERED/UNDELIVERED 读成 AVAILABLE）；`InboxStatus` 收缩为 available/acked/remainingImportant/revision/unread。
- 工具面：QQ 16 + Inbox 6 + 配置 2 = 24 个；`inbox_ack` 只剩 itemIds/indices/range/revision。
- `dsh-plugin/lib/self.js` 的默认工具组补上 `inbox_items/inbox_get/inbox_wait/qq_media_view/qq_conversation_history/qq_message_get/get_config/set_config`。

| D-037 | 2026-11-11 | 本会话用户消息 | 「我的原话就是当前目录下的systemprompt.md作为直接的系统提示词注入对话，不注入其他东西」（并对"额外补安全约束"的提议明确否决） | `systemprompt.md` = 完整 system prompt：`self` 模块的 `prompt.complete` 默认 `true`（整份替换），插件不拼接任何默认人设/安全约束；文件缺失或为空时**不挂任何 section**；只有显式 `complete:false` 才退化为叠加；见 [spec](specs/2026-11-11-priority-rules-and-push-schedule-design.md) §12 与 `dsh-plugin/README.md` |
| D-038 | 2026-11-11 | 本会话用户消息 | 「已推送的 inbox 小条目，被推送后就冻结了，后续同来源算作新条目不就行了？」 | **推送即冻结**：条目被推送到客户端后 `frozen_revision>0`，此后同来源的新消息**另开新条目**（不再合并进已推送条目）；因此被 ack 的内容恒等于被推送的内容，ack 不再因「条目自身在客户端看到后又变了」而冲突。`activeForSource` 只匹配 `frozen_revision=0`；`flushPending()` 在 bump `pushRevision` 后冻结本轮窗口条目。见 [spec](specs/2026-11-11-priority-rules-and-push-schedule-design.md) §12 与 `InboxItem.frozen()`。**其中「同来源开新条目」部分被 D-039 取代** |
| D-039 | 2026-11-11 | 本会话用户消息 | 「做一个简单的去重吧……如果有同来源的旧冻结条目，那么让旧条目状态改为未冻结、打个简单的续标提醒然后把新条目追加到旧条目上，形成完整的新条目即可」 | **同来源只保留一条**：`appendOrMerge` 找不到 open 条目时，取该来源最新的「已推送未确认」冻结条目，解冻后把新消息**续**上去（新 entry 带 `续` 标记），不新开条目。由此 ack 的仍是这一条；若 ack 携带的是续接前的 revision，服务端按条目校验返回 409（内容确实变了，要求重看），该条目已重新 pending，下一轮会带 `续` 标重新推送。见 `InboxService.mergeInto` / `CONTINUATION_MARKER` |
| D-040 | 2026-11-11 | 本会话用户消息 | 「2 是的，加上」「3 是的，写一个统一的合并管理方法」 | ①条目视图暴露 `continued`（`inbox_items` / `inbox_get` / 面板条目），true = 该条目在被推送过之后又续上了新消息（行尾带「续」标）；②统一合并管理 `InboxService.consolidateSources()`：把同一来源的多条未确认条目并入最新那条（旧内容按时间序在前、接缝处打「续」标、被吸收的行删除，消息板仍是事实源），构造时自动跑一次以清理历史数据。见 spec §12 |
| D-041 | 2026-11-11 | 本会话用户消息 | 「加一个优先级加减法筛选功能，如果一条消息的开头、中间任意部分等地方出现任意可配置字段，那么自动根据配置增加/减少优先级……所有规则同时应用，可叠加；例如……群聊基础 0，`/` 开头 -300，@ 字段 +350，大肥鱼 +150，总优先级 200」 | **`weighting.rules`**：有序规则表 `{pattern, match: prefix|contains, delta, ignoreCase(默认 true)}`，对消息正文逐条匹配，命中即累加（可正可负、可叠加、与 `sourcePriority`/`attributes` 相加）；总分照旧 clamp 到 `maxPriority`，再与 `dropBelow`/`immediateThreshold` 比较。命中原因写进 `reasons`（`rule:prefix:/ -300`）。`set_config` 的结构化值必须落成 YAML 结构而不是一行字符串（已修 `ConfigEditor`）。见 `AppConfig.ContentRule` / `PriorityResolver.contentDelta` |
| D-042 | 2026-11-12 | 本会话用户消息 | 「P0-1 我认为应该保留一条不看直接清的通道，并且要足够自定义，例如优先级低于xxx的统一清空之类的等功能」 | **`inbox_dismiss`**：`scope=visible|filter|ids`，过滤 `sourcePrefix / priorityBelow / olderThanSeconds / limit`；标记 ACKED 不删除；默认跳过 `priority >= immediateThreshold`（`allowImportant` 才动）；支持 `dryRun`。HTTP `POST /dismiss`。见 [spec](specs/2026-11-12-0.0.4-watchdog-delivery-design.md) §3.4 |
| D-043 | 2026-11-12 | 本会话用户消息 | 「1 选B，两条就两条，能消费就行（而且根据我的理解，应该是在ack一条已经推送的条目时，同来源可能会出现第二条吧？这就是设计允许的）」 | **同源可多条**：推送后条目冻结，后续消息另开新条目；同一来源最多一条未冻结条目；删除 `consolidateSources()` 与续接合并；已推送条目内容不再变化，ack 不因同源新消息 409。见 spec §3 |
| D-044a | 2026-11-12 | 本会话用户消息 | 「远程的0.0.3 hotfix7似乎依然完全不推送消息优先级小于指定数（一般是300）的消息，能不能改成60秒后推送，而不是单纯注入？我记得我最开始的想法是，注入确实是都立刻注入，但是推送是延迟的」 | **推送不再有硬静音**：`inbox.push.minPriority` 废弃/忽略；所有未被 `weighting.dropBelow` 丢弃的条目都会推送——≥`immediateThreshold` 走 `importantDelaySeconds`（默认 3s），其余走 `normalDelaySeconds`（默认 60s）。只有 `dropBelow` 表示不注入/不落库。见 0.0.4 spec §4 |
| D-044 | 2026-11-12 | 本会话用户消息 | 「P1貌似都是一些易用性问题，这个你自己以首先必须方便使用、可以适当节省token为设计宗旨设计就行」<br>「补充2 那就每次都注入，但是标注一个“（消息更新活跃）”，来提醒Agent即可，Agent想要处理、想要ack随其便，bug直接修」<br>「3 普通档调整到60」<br>「4 不设总字符上限，设单条目字符上限+总条目显示上限，配置要可！控！」 | ①工具设计原则（方便第一、省 token 第二）进 spec §9；②同源新消息重置未冻结条目等待，推送后新消息另开条目并标「（消息更新活跃）」；③默认 `importantDelaySeconds=3`、`normalDelaySeconds=60`；④不设总字符上限，`inbox.display.maxCharsPerItem` + `maxItemsPerPanel`，范围放宽且可热重载。见 spec §4/§5/§9 |
| D-045 | 2026-11-12 | 本会话用户消息 | 「P0-2 活就活呗，bma3侧绑定了一个会话，那就一直绑着，其中的实现详情见我后面说的watchdog机制（是的要新加）」 | **绑定持久化 + 自动恢复**：插件持久化 `targetSessionId`/`paused`/`stopped`/`lastPushRevision`，加载时 `agents.get() ?? agents.resume()` 后自动 bind+start；`pushRevision` 落库；已冻结未确认条目重启不自动重推。见 spec §3.2/§6.5 |
| D-046 | 2026-11-12 | 本会话用户消息 | 「6 这就是鬼知道了，理论上来说自然是能看的东西越多越好，不能看的东西实在存在的话，我会让Agent自己连ssh读qq机的本地文件，因此不用硬来」 | **平台历史只读穿透**：`qq_remote_history` 不写消息板；~~`count` 1..1000，真实 LLBot 对 1000 不稳定 → 客户端降级 **1000→300→100** 并记录 attempts~~ **（该段被 D-056 取代：count ≤100 游标分页；理由是 count=1000 会让 provider 内部扇出 34 个 `SsoGetGroupMsg`，打死协议管道 —— 降级发生在管道已坏之后，救不了任何东西）**；`cursor=message_seq`；失败带 `errorCode/retcode`；读不到的由 Agent 自行 SSH。真实证据：955432692 的 100/300 正常、1000 失败（2026-11-12 只读探测）。见 spec §8.4 |
| D-047 | 2026-11-12 | 本会话用户消息 | 「5 部署的远程环境是不同机的，bma3应当走Onebot协议并处理好相关对接和安全性」<br>「6 你要知道，理论上bma3拿到的只是一个Onebot11 ws配置，尽可能在协议内实现文件收发，非常手段都要上bash了，bma3为啥要维护呢？」 | **文件只走 OneBot 协议**：`upload_group_file`/`upload_private_file`；`base64://` → 绝对路径 → `providerPath`（Agent 用 bash 放到 QQ 机）三档；不做 BMA3 文件服务器/共享 FS 假设；provider 不支持明确 `UNSUPPORTED_REMOTE_FILE`。**2026-11-15 局部收窄**：用户在确认保守发送安全设计后说「开始实现吧」；仅能证明前一种方式未产生远端副作用时才回退，超时、断线和无法证实无副作用的 provider 非零回复为 `UNKNOWN`、不得自动回退；不能可靠判断 provider 不支持时不再承诺返回 `UNSUPPORTED_REMOTE_FILE`。见 [止损设计 §4.3](specs/2026-11-15-delivery-safety-design.md#43-文件图片和超时)。**真实 LLBot 证据（2026-11-12）**：私聊 `upload_private_file` 接受 `base64://`，39B 文本文件 `SENT`；群文件未发。见 spec §8.3 |
| D-048 | 2026-11-12 | 本会话用户消息 | 「8 qq_name应该被取缔，使用qq_person_id/qq号 这个必定可用的静态地址，昵称、字段可以额外做一个通用大搜索功能」<br>「8 都没问题，通用搜索一起加」<br>「哦对了再加一个，qq群头衔查看、群昵称查看和区分等」 | **身份**：删除 `qq_name/`；`qq_sender/` 改名 `qq_person_id/<qq>`；`qq_self_name` 保留。消息模型加 `sender_card`/`sender_role`；新增 `qq-directory.db`（群名/成员/头衔）；`qq_group_members`/`qq_group_member_info`；`qq_search`（消息/人/群）。见 spec §7 |
| D-049 | 2026-11-12 | 本会话用户消息 | 「0.0.4别急着推送，以上这些东西涉及到了大量状态监控问题，因此引入一个可依赖除了app外所有包的新包watchdog，负责专门监控bma3的各种服务状态，同时可以做一个watchdog-spi，不依赖所有bma3包，来实现底层的通用性」<br>「5 a没问题，watchdog模块本身可以实现mcp接口，方便agent自己监控自己现在和之前的状态日志」<br>「b 是的，可以额外在core里加一个部署者qq配置，允许Agent修改，当出现问题时，给部署者的qq发一条私聊来报警，后续还可以支持更多功能」 | **`bma3-watchdog-spi`（JDK-only）+ `bma3-watchdog`（依赖除 app 外全部模块）**；引擎/探针/恢复/维护任务/MCP 工具/状态落盘；`bma3-app` 装配。部署者 QQ 配置 `deployer.qq/enabled`，DOWN 时私聊报警（冷却、统一发送出口、`UNKNOWN` 不重发）。见 spec §6 |
| D-050 | 2026-11-12 | 本会话用户消息 | 「9 先改代码，改完编译完在本机应用、进行全量真环境调试，调试完告诉我情况、自己改能改的bug，遇到没法解决的问题再找我要裁定」<br>「0.0.4别急着推送」 | 0.0.4 **先实现→编译→本机部署→全量本地真环境调试→自修可修 bug→汇报**；其中「本轮不提交/不打 tag/不推送」被 **D-051 覆盖**。见 [plan](plans/2026-11-12-0.0.4-plan.md) |
| D-052 | 2026-11-12 | 本会话用户消息 | 「发布0.0.4-hotfix1」 | **发布 `0.0.4-hotfix1`**：在 `0.0.4-early` 基础上修复 DSH 插件「重装后 bash/read_image 消失」（host-tools 负缓存 + lockedTools 诊断 + self_reload 不重挂 preset 行）。版本统一 `0.0.4-hotfix1`；tag `v0.0.4-hotfix1`；GitHub Pre-release（jar + dsh tgz + SHA256SUMS）。见 [repair report](reports/2026-11-12-dsh-plugin-locked-tools-repair.md) |
| D-051 | 2026-11-12 | 本会话用户消息 | 「没啥问题，发布0.0.4-early」 | **发布 `0.0.4-early`**：版本号统一为 `0.0.4-early`；本地门禁 + 真实 LLBot 私聊/只读验证通过后提交、打 tag `v0.0.4-early`、推送并创建 GitHub Pre-release（assets：`bma3-app-0.0.4-early.jar`、`mosire-bma3-dsh-0.0.4-early.tgz`、`SHA256SUMS`）。**覆盖 D-050 的「本轮不推送」**。 |
| D-053（提议） | 2026-11-13 | 本会话用户消息 | 「我的想法是，对于linux，干脆直接上全桌面ComputerUSE得了，Agent想搞浏览器还是啥自己搞」 | **Linux 侧选「全桌面 Computer Use」作为底座**：给 Agent 一个可操作的完整虚拟桌面（应用/浏览器/窗口管理），**浏览器不单独做一条产品线**，需要时由 Agent 在桌面内自行启动与操作。**部分取代 D-005** 的「Linux 全桌面控制是否纳入，未定，待评审」——方向已定（纳入、且作为底座），但**具体实现尚未裁定**：显示服务选型（Xvfb/X11 vs 无头 Wayland 合成器）、是否容器化/每会话隔离、桌面层工具面形状、是否复用 `computer-use-linux` 或自研、人机接力用 noVNC 还是 CDP 串流，均待评审。证据与候选见 [调查](reports/2026-11-13-computer-use-linux-routes-survey.md)。**未开始实现；按 §1 需先出 spec（不变量 + 验收判据）**。 |
| D-054 | 2026-11-13 | 本会话用户消息 | 「1 还是那句话，Agent想干什么干什么」<br>「2 如上」<br>「3 可以，加入watchdog豪华套餐」<br>「四.5 我不想接手。这个项目就是给Agent用的，Agent就是全权力用户本身」 | **不设策略闸门，边界只画在沙箱上**：① 显示服务 / 会话粒度 / 用不用浏览器，都由 Agent 自己决定，bma3 只提供原语、不做策略判断；② `bma3-webconnect` 保留并纳入 `bma3-watchdog-spi` 探针（与 desktop 同一套「豪华套餐」）；③ **取消 L3 人机接力**（noVNC / viewer / 一次性 URL / 交接 token 全部不做）——Agent 即全权力用户，不需要人接手；④ 推论：安全性不再靠「每次动作审批 / 白名单」，而**只靠容器或 VM 边界**（netns、挂载、cgroup、capabilities）；工具面因此可以更「生」（exec / eval / 剪贴板 / 任意路径），因为沙箱里没有值得保护的东西。 |
| D-055 | 2026-11-13 | 本会话用户消息 | 「那这个包应该叫xvbf功能封装包，额外带平台检测」<br>「1 能」<br>「2 什么都能挂，默认生成并提供一个当前目录下的xvbf工作区（有工作区概念吗？）」<br>「3 应当被支持？」 | **模块命名与三处「全放开」**：① 新模块名定为 **`bma3-xvfb`**（Xvfb 功能封装，非通用 desktop 抽象），内置平台检测（非 Linux / 无 `Xvfb` / 无容器运行时 ⇒ `supported=false` + 原因码），工具前缀 `xvfb_*`，由 `xvfb_status` **自描述能力与隔离级别**；② **出网不设限**；③ **挂载不设限**（任意 bind mount，含 `/`）；④ **特权容器允许**（`--privileged` 可开）。**推论（本条最重要）**：容器在此不再是安全边界，而是「依赖自足 + 可丢弃 + 可并发」的环境封装；`bma3` 主机因此等价于对 Agent 完全开放（root 级），部署前提改为「专用机 + 可重建 + 不放长期凭据」。默认工作区根 = `${cwd}/.xvfb/`（已加 `.gitignore`）。Windows 等平台的等价能力留待另立模块（IDD + 交互会话 + UIA + SendInput），不在 `bma3-xvfb` 内做兼容层。 |
| D-056 | 2026-11-13 | 本会话用户消息 | 「回到bma3的历史消息调用tool，有没有什么更加方便的方式？Onebot有没有那种分段获取历史消息的接口，以至于让单次历史消息获取不至于返回特别特别多的东西」 | **`qq_remote_history` 改为游标分页**：用 provider 真实支持的 `message_seq` 游标 + 小 `count` 取代「count 1..1000 + 失败降级 1000→300→100」。理由：LLBot 的 `GetGroupMsgHistory` 内部固定 30 条一窗、5 路并发，`count=1000` 会瞬间打出 34 个 `SsoGetGroupMsg` 打死 pmhq CMD-PIPE（2026-11-13 远端整机冻结事故的直接触发点）；`count ≤ 300` 实测秒回，游标翻页零重叠。见 [spec](specs/2026-11-13-remote-history-paging-design.md)、[事故调查](reports/2026-11-13-llbot-host-freeze-investigation.md) |
| D-057 | 2026-11-13 | 本会话用户消息 | 「我发现现有dsh插件还是没有手动输入/inbox status查看状态、unbind手动解绑inbox的命令，能不能补上」 | **DSH 插件新增 `/inbox` 斜杠命令**：`/inbox [status|bind [sessionId]|unbind|detach|restore|pause|resume|start|stop|ack]`，让**人**在输入框里直接查看挂载状态与解绑，不再依赖 Agent 调 `bma3_inbox`（被推送唤醒的会话往往就是目标会话本身，让它去解绑自己是自举死锁）。要点：结果由 UI 直接渲染、不进模型上下文；`unbind` 与工具语义一致（只清绑定、不停 SSE），彻底脱手用 `detach`；`commands` 服务缺失时跳过注册而不阻断 preset/self。见 [spec](specs/2026-11-13-dsh-inbox-slash-command-design.md) |
| D-058 | 2026-11-14 | 本会话用户消息 | 「对啊，就是要给Agent任意外连的能力，Agent是用户！用户！」 | **不设出网闸门**：bma3 预设不限制 Agent 连接任意 MCP server / 任意 URL / 任意 headers；这一能力与 D-054「不设策略闸门，边界只画在沙箱上」同源，本裁定把它从"动作"延伸到**网络出口**。安全边界由容器/VM/网络策略承担，插件不做白名单。**遗留冲突待裁定**：若 Agent 自行 `mcp_connector_configure`，Bearer token 必须作为工具参数传入 → 进入模型上下文与会话日志，与常驻红线 2「密钥零泄露」冲突；三条候选出路见 STATUS 2026-11-14 条目 |
| D-059 | 2026-11-14 | 本会话用户消息 | 「默认面肯定是窄的，只加bash、bma3的基础检查工具、mcp的配置和连接工具」 | **bma3 预设默认可见面 = 窄面**：`bash` + bma3 基础检查（状态类）+ MCP 配置/连接工具。业务工具（jar 的 `qq_*`/`inbox_*`/`xvfb_*`/`browser_*`）、DSH 搜索、文件、子 Agent 等**默认不可见**，由工具面管理工具按需加回。注意区分**已挂载面**与**可见面**：能被"加回"的前提是工具已在某个作用域注册（本机 base 层 `tool-bash`/`tool-fs`/`tool-subagent`/`tool-web` 全局行均为 `disabled: true`，只在 preset 内挂载），因此 preset 需要"挂得宽、显示得窄" |
| D-060 | 2026-11-14 | 本会话用户消息 | 「不是，能拿到运行日志的人不是管理员就是Agent自己（理论上Agent自己可能也很难），为啥要管？直接改规范」 | **红线 2 收窄口径**：token/凭据**不得**进入提交、配置样例、仓库内文件、MCP 工具结果；但**允许落进运行期会话日志**（可见者只有管理员与 Agent 本身）。理由：D-058 允许 Agent 自行配置任意 MCP 连接，而 `mcp_connector_configure` 的凭据是字面值参数（`dsh-mcp-connector/lib/index.js:2163-2210`），旧口径与 D-058 不可能同时成立。保留：凭据文件 0600；导出/快照/示例输出必须打码。落点：根 `AGENTS.md` §3 红线 2 |
| D-061 | 2026-11-14 | 本会话用户消息 | 「缺口1：是的，加单实例保护」 | **bma3 单实例**：同一 `dataDir` 同时只允许一个 jar 进程；启动时拿独占文件锁（`dataDir/.bma3.lock`），拿不到即退出并报出已有实例 pid。动因：D-058 允许 Agent 用 bash 起 jar，与 systemd 常驻实例并存会双写同一 SQLite（`bot.db`） |
| D-062 | 2026-11-14 | 本会话用户消息 | 「缺口2：那就是无token启动，Agent想这么干就这么干，直接无脑连」 | **允许无 token 启动**：jar 拿不到/未配置 token 时不 fail-fast，MCP 与 Inbox HTTP 以**无鉴权**模式运行；DSH 侧对应「不带 Authorization 直接连」。安全前提：无 token 只在回环成立（`Bma3McpServer.java:152-154` 与 `InboxHttpServer.java:54` 已硬编码拒绝非回环 host，不依赖配置）。启动时 WARN + `/healthz` 标记 `auth: none` |
| D-063 | 2026-11-14 | 本会话用户消息 | 「插件的那个删了，token统一交给bma3维护」 | **token 单一来源**：jar 在配置根目录生成 `.bma3env`（`MCP_TOKEN` / `INBOX_TOKEN`，0600、原子写、存在即复用不隐式轮换）；dsh 插件删除 `tokenFile`/`tokenEnv` 配置与读文件逻辑，改为只读该文件。两个 token 相互独立 ⇒ 轮换一个不会同时踢掉 MCP 与 Inbox SSE |
| D-064 | 2026-11-14 | 本会话用户消息 | 「J4 也可以是被配置的启动模式，Agent想用就用」 | **无鉴权改为显式启动模式**（收窄 D-062 的"缺 token 也照起"）：jar 增 `security.auth: token \| none`（或 CLI `--no-auth`），默认 `token`；`token` 模式下缺 token 仍 fail-fast（现状），`none` 模式跳过校验并 WARN。Agent 需要无鉴权时**显式**加参数启动。`/healthz` 必须报 `auth: token\|none`，供插件决定带不带 `Authorization` |
| D-065 | 2026-11-14 | 本会话用户消息 | 「C，动态工具问题这个就交给Agent自己排查了」<br>「defaultTools删了得了」<br>「Q2 先做前缀名」<br>「Q3 做」<br>「Q4 是的」<br>「Q5 包含」 | **0.0.6 设计稿 §8 五个未决问题全部关闭**：Q1=`toolFace` 走**混合（C）**——`agentconfig.json.toolFace` 只作初始默认，会话内 enable/disable 只改内存，`bma3_tools save` 才固化；动态工具排障交给 Agent 自己。`agentconfig.json.defaultTools` **删除**（旧影子清单语义一并废弃，v1 读到即忽略 + WARN）。Q2=分组先按**命名前缀**（`qq_*`/`xvfb_*`/`browser_*`/`inbox_*`），MCP `annotations` 透传推后。Q3=做 `--rotate-token`。Q4=无鉴权模式下 watchdog 敏感恢复动作降级为只读告警。Q5=默认窄面**包含** connector 的 `mcp_connector_configure`/`reconnect`（D-058 需要连任意 server） |
| D-066 | 2026-11-14 | 本会话用户消息 | 「不是不是，没让你把bma3预设（也就是自定义的系统提示词注入）给删掉，但是其它的可以都删掉了」<br>「我们只需要确保 1、bma3-jar的mcp服务可达并按dsh的mcpclient被Agent配置和连接 2、inbox被注入到dsh会话 即可，不需要更多额外事项」 | **删除工具面耦合层，插件收窄为两件事**：`inbox` 注入 + `bma3` 预设注入自定义系统提示词。删除：工具面 v2 全部（`toolFace`/`defaultTools`/`bma3_tools`/`bma3_status`/`bma3_connect`/`agentconfig.json`）、`lib/self.js` 与 per-agent 挂载（`agent/created`、`agent-preset/selected`、roster 扫描、WeakSet 幂等）、`lib/mcp-bridge.js`（预设内挂 dsh-mcp-client）、`lib/host-tools.js`（终端强制重挂）、`bma3_self_reload`/`bma3_self_repair`。预设只保留一行 `persona`：在预设作用域注册一个遮蔽 `deployment:persona-prefix` 的 section，文本来自 `$DSH_HOME/bma3/systemprompt.md`（或行配置 `promptFile`），每次组装重读、缺失即不挂、绝不内置替身。jar 的 MCP 走**未经插件改造**的标准 Streamable HTTP + Bearer，由 Agent 用 DSH 自带 `mcp_connector_configure` 自行配置连接（端点 `http://127.0.0.1:18765/mcp`，token 取 jar 数据目录 `.bma3env` 的 `MCP_TOKEN`）。取代 D-059/D-065 的工具面部分；D-058/D-060/D-062/D-063/D-064 仍然有效。动因：per-agent 组合依赖预设子树收到生命周期事件，实测在真实宿主里从未触发（三次冒烟全部落在旧进程，且 `agent/created` 被 scope carrier 过滤），而这套耦合唯一目的是「把已知端点交给 DSH」，与 DSH 自带 connector 能力重复 |
| D-067 | 2026-11-14 | 本会话用户消息 | 「所以事实上要改的是，首先把这个组别白名单给删了，agent想挂啥工具挂啥；其次是确保bma3-jar的mcp服务器支持dsh官方的mcp-client」 | **工具面改为「挂载即暴露」，不再有 allow 白名单**。删除 0.0.5 的组别白名单（`defaultTools` 组名 + `resolveToolGroups` + `tools.restrict({allow})`）：它依赖别的插件先把名字注册进全局层，且 allow 从**全局视图**算，会把预设自己挂的行一起裁掉。预设改为直接挂薄面 6 行 —— `persona`（自定义 system prompt）+ `tool-bash`/`tool-pwsh` + `tool-fs`（仅 `readImage`）+ `tool-subagent-control` + `tool-subagent`（`agentPreset: minimal`）+ `tool-plugin-manager`（有 `profileContext` 才挂）；**不再有任何策略层**。Agent 自己扩展面的三条路：MCP server 走 `mcp_connector_configure`（工具落**全局层**）、本地插件行走 `tool-plugin-manager`、按会话收窄走 `mcp_connector_session_tools`。jar 侧要求：MCP 必须能被 DSH **官方** `@deepseek-ai/dsh-mcp-client` 直接连上（Streamable HTTP + Bearer），已验证 PASS |
| D-068 | 2026-11-14 | 本会话用户消息 | 「我觉得要紧的事还是ORC、ASR和TTS」<br>「我觉得可以让bma3-dsh简单封装一个工具调用接口，专门对接deepseek的官方API」<br>「然后对于jar，允许下载语音消息到download，音频文件本来就是文件格式，应该不用额外下载吧？tts就算了」 | **第一批媒体能力 = OCR + ASR，放插件；jar 只负责下载**。插件新增预设行 `lib/media.js`（挂在 `bma3` 预设里，付费接口只在 BMA3 会话出现）注册两个工具：`bma3_ocr`（`POST /v1/tools/ocr`，multipart `file`+`purpose`，按页返回）与 `bma3_asr`（`POST /v1/tools/asr`，multipart `file`，先用 ffmpeg 转 16 kHz 单声道 16 位 PCM WAV，再上传；>120 s / >8 MiB 直接拒）。API key 只从 DSH `credentials` 的 `DEEPSEEK_API_KEY` 取（缺省退回同名环境变量），插件不新增密钥存放点、不回显密钥。jar 侧：`record` 语音本来就在 `QqMediaSupport.MEDIA_TYPES` 里，`qq_media_view` 已经会下载到 downloads；本次只补 `extension()` 的音频映射（原先一律 `.bin`）。**TTS 不做**。正文出境边界：只有 Agent 显式调用这两个工具时被指定的那一个文件会发往 `api.deepseek.com`，不批量、不缓存、不写回消息板 |
| D-069 | 2026-11-16 | 本会话用户消息 | 「硬等待是私聊群聊等消息来源都可用的，因为大部分即时聊天软件都有这个问题；具体看Agent意愿，Agent想怎么配怎么配，想怎么等怎么等，这可以吗？」 | **硬等待按来源规则，不写死 QQ 私聊/群聊**：所有 Inbox source 都可通过配置启用、关闭或设定不同静默/上限；Agent 是配置与调用主体，使用 `set_config` 或运行时等待工具表达意愿。配置应按 source 前缀匹配、最具体者胜；未配置来源保持中性（不等待）。`bma3_debug`/调度/看门狗等内部来源也在同一套规则内，但不得因默认值被无意延迟。Agent 自主等待工具必须接受任意 source/sourcePrefix，且不 ACK、不冻结。详见 [hotfix2 调查报告](reports/2026-11-16-hotfix2-feature-survey.md) 与后续专题 spec。 |
| D-070 | 2026-11-16 | 本会话用户消息 | 「对，就是这样，而这个工具是支持任意来源的」<br>「也许可以开始了？」 | **两种等待分开**：① Inbox 注入调度仍只有一套统一机制；新增的来源规则只修改它，不另起第二个注入器。硬等待出厂默认 **0 秒**，由 Agent 按 source 前缀显式配置。② `inbox_wait_quiet` 是 Agent 醒来后主动调用的独立只读等待工具，默认 `quietMs=2000`、可覆盖，支持任意 source/sourcePrefix；不改变 Inbox 推送节奏、不 ACK、不冻结、不创建 item。Agent 可在同一轮重复调用，决定继续等待或正式回复。 |
| D-071 | 2026-11-17 | 本会话用户消息 | 「我想创建0.0.8的windows系统/纯MCP适配版本」<br>「对于开发，我甚至不认为现在应该激进地把Codex插件实现出来，因为对于SnowLuma这种注入和我的需求，我只需要windows下的bma3提供一个易用的MCP给你来读我的QQ即可」 | **0.0.8 Windows 首期走纯 MCP**：SnowLuma 正向 OneBot WS → Windows 原生 BMA3 → MCP，由 Codex 等客户端主动读取 QQ。此版本不以 Codex 专用插件、主动唤醒或会话注入为目标；现有 QQ 写工具的移除或隐藏未被裁定。代码边界、候选契约与验收见 [Windows MCP 草案](specs/2026-11-17-windows-codex-snowluma-design.md)。 |
| D-072 | 2026-11-17 | 本会话用户消息 | 「其实你接下来的工作主要是易用性和通用性（Onebot11在各种平台上的表现各有不同，这一点你得注意）改动」<br>「对于xvfb的等价功能，目前Codex有能力提供ComputerUse吗？如果有的话就不用额外适配了」 | **0.0.8 优先易用性与跨 provider 通用性**：OneBot 11 标准动作和各实现的扩展契约应区分，无法识别的扩展应明确报告，不能把不同实现假定为同一种协议。当前 Codex 会话有 Computer Use 工具；本版本不新增 Windows Xvfb 等价后端。真实功能及权限边界见 [Windows MCP 设计](specs/2026-11-17-windows-codex-snowluma-design.md)。 |
| D-073 | 2026-11-17 | 本会话用户消息 | 「也许你并不需要准备inbox，因为inbox其实只管注入，我只需要你能看到我的QQ其中群聊等即可」<br>「不是，等一下，我让你通过bma3的工具封装走」 | **读取 QQ 使用 BMA3 封装的 MCP 工具**：例如账号、群列表、消息板与 provider 历史工具；不依赖 Inbox 注入或宿主唤醒。用户未要求删除已有 Inbox、消息板或其他能力。 |
| D-074 | 2026-11-17 | 本会话用户消息 | 「其实是A+B都要」 | **官方 QQ 机器人首期同时支持 A+B 二维码**：A = 使用腾讯官方 Connector 扫码创建/绑定机器人并取得 AppID/AppSecret；B = 运行期调用官方分享链接接口生成机器人分享/添加二维码。官方机器人以 `bma3-qq-official-connect` 接入，凭据仍只从受保护的运行时环境/文件读取；AppSecret 不得进入 MCP 结果、日志、配置样例或提交。详见 [官方 API 摘要](../upstream/2026-11-17-qq-official-bot-api.md)、[设计](specs/2026-11-17-qq-official-connect-and-inbox-channel-correlation-design.md)。 |
| D-075 | 2026-11-17 | 本会话用户消息 | 「此外还有一个问题，就是官机 qq机器人和Onebot渠道的inbox重复注入问题，我的建议是把两个渠道的来源统一起来，然后做一个一致性校验，在inbox层面，两个渠道的消息视为同一来源的不同渠道印证，单次只显示一个渠道、可以通过不同的tool分别调取两个负责模块的详细记录」 | **双渠道 Inbox 使用逻辑来源统一与跨渠道印证**：OneBot 与官方机器人各自保留原始消息板和详情工具；Inbox 可把两个渠道绑定到同一逻辑会话，只显示一个渠道的正文、只产生一次注入，并记录另一渠道的证据和一致性状态。绑定、展示、去重不等于删除原始事实；不同模块的详细记录继续由各自工具读取。详见 [设计](specs/2026-11-17-qq-official-connect-and-inbox-channel-correlation-design.md)。 |
| D-076 | 2026-11-17 | 本会话用户消息 | 「我认为，这可以交给Agent自己负责——允许Agent自己调用工具，把两个渠道的来源绑定在一起，如果绑定了，那么bma3再在来源里进行去重；也允许Agent主动关闭一个渠道的消息注入之类的，总之就是原则是，Agent是用户；其它的没啥问题」 | **Agent 是渠道控制面的用户**：新增 MCP 工具让 Agent 自行发现来源、绑定/解绑逻辑会话、设置发送者身份映射、设置首选展示渠道、暂停/恢复渠道或逻辑会话的 Inbox 注入；这些操作持久化、可逆、幂等并由服务端管理 revision/审计，不要求人工二次确认。暂停注入只影响后续 Inbox 注入，不删除消息板事实、不影响各模块详情读取、不自动 ACK/删除已有 Inbox item。详见 [设计](specs/2026-11-17-qq-official-connect-and-inbox-channel-correlation-design.md)。 |
| D-077 | 2026-11-17 | 本会话用户消息 | 「按你说的做吧，先记录完整的开发计划文档」 | **确认双渠道适配的安全默认**：① 绑定默认只影响后续消息，不改写既有 Inbox item；② 没有显式发送者映射时，消息级一致性默认标 `UNVERIFIED/CHANNEL_ONLY`，不以正文+时间静默冒充 `MATCHED`；③ 渠道绑定不合并发送路由，发送仍按具体渠道 fail-closed；④ 首选渠道不可用/已暂停注入时可回退到另一渠道并报告实际展示渠道；⑤ 一致/冲突/单侧状态必须可被 Agent 工具查询。详见 [设计](specs/2026-11-17-qq-official-connect-and-inbox-channel-correlation-design.md) 与 [计划](plans/2026-11-17-qq-official-connect-and-channel-correlation-plan.md)。 |



## D-017..D-028 代码环境语义

> 按 M-002：每条裁定除决定本身外，必须能定位到模块、数据结构、状态机、配置、并发/失败模式与验收。完整实现细节在 [spec](specs/2026-11-11-priority-rules-and-push-schedule-design.md)。

- **D-017**：`bma3-inbox` 的 `InboxService.awaitPush` + `DeliveryPolicy(importantThreshold, importantDelay, normalDelay)`；pending 判定用 `InboxItem.revision` 与内存 `pushedItems`；`flushPending()` 一次标记全部 pending 并 bump `pushRevision`；SSE 只推 flush 结果。
- **D-018**：`Bma3App.ingest` 先算分数再决定是否入库；`notifyThreshold` 语义删除。
- **D-019**：`Segment.data` + `chat_message.segments_json`（本批）；`fileId`/查看工具/`downloads` 目录待做。
- **D-020**：`InboxService.panel()` 过滤 ACKED（已有）；`PanelItem` 按 priority 排序（已有）；批量 ack 待做。
- **D-021**：`QqExtrasStore` 打开时 `DROP COLUMN priority` / `DROP TABLE qq_source_weight`；三个 `qq_source_weight_*` 工具删除。
- **D-022**：`docs/superpowers/plans/2026-11-11-0.0.3-plan.md`。
- **D-023**：`bma3-core` 的 `PriorityRules`（最具体前缀，`*` 兜底）+ `SourceKeyer`。
- **D-024**：`AppConfig.Weighting.immediateThreshold`（默认 300，`≥` 比较）。
- **D-025**：`AppConfig.Weighting.sourcePriority` / `attributes`；`PriorityResolver` 加法叠加 + `reasons` trace。
- **D-026**：`QqSourceKeyer` 把 `qq_group/<acct>/<gid>` 投成 `qq_group/<gid>`；`QqSignalExtractor` 产出 `qq_at_bot`/`qq_at_all`/`qq_at_other`/`qq_reply_to_bot`/`qq_self_name`/`qq_command`；`qq_sender/`、`qq_name/` 由 resolver 按配置匹配。
- **D-027/D-028**：`ConfigEditor`（校验后原子替换）+ `SetConfigTool`（`set_config`）/`GetConfigTool`（`get_config`）；`QqSendSupport` 发送成功后回写 `external_message_id`。

## D-009..D-016 代码环境语义

> 按 M-002：每条裁定除决定本身外，必须能定位到模块、数据结构、状态机、配置、并发/失败模式与验收。完整实现细节在 [spec](specs/2026-11-10-inbox-panel-sse-design.md)。

- **D-009**：`bma3-inbox` 的 `InboxItem/AppendItem/InboxService` 拥有有界 entries；`bma3-core` 消息板保留全量；`Bma3App.ingest` 构造 entry；SQLite `inbox_item` 加 entries/summary 迁移；并发 append 串行化；验收见 spec §11.1。
- **D-010**：`InboxService.panel()` 做 priority/lastAt 排序与 top M；`InboxPanel/PanelItem` 带 omitted；不改变消息板；验收 spec §11.2。
- **D-011**：`OneBot11Codec`/`Bma3App` 生成 `InboxEntry.markers`；`InboxEntry.render()` 统一格式；禁止 URL/rkey；验收 spec §11.3。
- **D-012**：`AppConfig.Inbox.Display`、`ConfigLoader`、`ConfigWatcher`、`AtomicReference<RuntimePolicy>`；非法配置 last-known-good；验收 spec §11.4。
- **D-013**：`InboxService` 的 panel revision/acked revision；`InboxHttpServer` 的 `/events` SSE；DSH 插件单连接；无 per-source 表/lease；验收 spec §11.5/§11.6。
- **D-014**：`SourceAddress`（core）+ `SourceView`/`SourceLabeler`/`SourceLabels`；`QqSourceLabeler`；Inbox 不 import QQ；验收 spec §11.8。
- **D-015**：`app/priority` 的 `PriorityResolver`；`AppConfig.Weighting` 的 platformWeights/signals；QQ adapter 提供 signals；验收 spec §11.7。
- **D-016**：`QqSendSupport` 单一发送出口；`AppConfig.QqConnect.Send`；所有发送工具；验收 spec §11.9。

## 2026-11-15 发送与 Inbox 止损确认

用户在收到设计主要取舍并被要求确认后回复「开始实现吧」；据此确认 [发送与 Inbox 确认止损设计](specs/2026-11-15-delivery-safety-design.md)。代码环境语义：`bma3-core` 消息板持久化出站发送状态及分片关联，`bma3-qqconnect` 对不确定发送不自动重试；`bma3-inbox` 与 `dsh-plugin` 保留并恢复已注入条目的精确 ACK。具体不变量与验收见该设计 §6–§7；不承诺跨系统精确一次。

## D-042..D-050 代码环境语义

> 完整设计见 [0.0.4 spec](specs/2026-11-12-0.0.4-watchdog-delivery-design.md)；计划见 [0.0.4 plan](plans/2026-11-12-0.0.4-plan.md)。

- **D-042**：`InboxService.dismiss(DismissRequest)` + `InboxHttpServer POST /dismiss` + `InboxDismissTool`；`DismissRequest(scope, itemIds, sourcePrefix, priorityBelow, priorityAtLeast, olderThanSeconds, limit, dryRun, allowImportant, reason)`；只写 `ItemStatus.ACKED`，不清正文；`priority >= immediateThreshold` 默认跳过。
- **D-043**：`InboxService.appendOrMerge` 只匹配 `frozen_revision = 0` 的 active item；无 active 时新建条目并置 `continued = hasUnackedFrozenForSource(source)`；删除 `reopenableForSource`/`mergeInto(continuation)`/`consolidateSources()`；`nextDue`/`flushPending` 用 `frozen_revision` 判定已推送。
- **D-044**：`InboxService.afterAppend` 用 `pendingSince.put(...)` 重置；`nextDue` 取 `min(softDue, firstSeen + maxFirstPushDelay)`；`mergeInto` 优先级取 max；`DeliveryPolicy` 由 `Supplier` 提供，`ConfigWatcher` 热更新 `RuntimePolicy`；`AppConfig.Display.maxCharsPerItem` + `PanelItem.truncatedChars`；`InboxDisplay` 上限放宽到 1..50。
- **D-045**：`inbox_meta.push_revision` 持久化；`dsh-plugin/lib/inbox.js` 持久化状态文件（默认 `~/.dsh/storages/bma3-inbox.json`）；`handleEvent` 用 `panel.pushRevision > injectedPushRevision` 判定注入；`wake()` 成功后持久化；`ctx.agents.resume({resumeSessionId})` 恢复会话并由 `ctx.effect` dispose。
- **D-046**：`QqRemoteHistoryTool` → `get_group_msg_history`/`get_friend_msg_history`；`count` schema 1..100；`message_seq` 游标；retcode 1200 空页；日志只记 action/count/retcode/elapsed/messages。
- **D-047**：`QqConversationSendFileTool` → 先写 `InboundMessage(OUTBOUND)`，再 `upload_group_file`/`upload_private_file`；`filePath`（dataDir 下）读字节试 `base64://`，失败试绝对路径，再失败用 `providerPath`；三态回写；`UNKNOWN` 不重试。
- **D-048**：`OneBotEvent.senderCard/senderRole`；`chat_message.sender_card/sender_role`；`QqDirectoryStore`（`qq_group`/`qq_member` 表）；`QqContactListTool` 写群名；`QqGroupMembersTool`/`QqGroupMemberInfoTool`；`QqSourceLabeler` 用群名；`PriorityResolver` 只认 `qq_person_id/`；`QqSearchTool` 走 `MessageBoardStore.search(...)` + 目录。
- **D-049**：`bma3-watchdog-spi`（JDK-only）+ `bma3-watchdog`（core/agentlib/qqconnect/inbox/webconnect）；`WatchdogEngine` 定时探针 + 退避恢复 + `state.json`/`events.jsonl`；`bma3_watchdog_status/probe/remediate`；`HealthServer` 固定端口 + `/healthz`/`/readyz`/`/watchdog`；`AppConfig.Deployer(qq, enabled)` + `QqNotifier` 私聊报警（冷却、统一出口、UNKNOWN 不重发）。
- **D-050**：`docs/superpowers/plans/2026-11-12-0.0.4-plan.md`；本轮工作树只改不提交，真机结果按 `PASS`/`NOT_RUN` 记录。
| D-078 | 2026-11-18 | 本会话用户消息 | 「R1 不自动」<br>「R2 不设遗忘……agent实在要忘，直接给记忆权重硬设为-1即可，这意味着虽然其依旧通过id查询能查到，但是不进入记忆搜索调用的list」<br>「R3 A」<br>「本来就是为了不那么大的会话日志而维护的，搞一个最大存储条目限制，允许Agent热修改」<br>「理论上来说这项功能其实不是什么对标人脑的记忆，这项功能对标的是人用的记事本，只不过更加智能」<br>「R6 也是可配置的权重增量值，默认10，其实0.1、-100也都行」<br>「1 A 2 B」 | **记忆层按"记事本"定位收口**：① 记忆与上下文一律**零自动注入**，只有 Agent 调用工具才出现，不进 `systemPrompt` 也不进回合位置；② **不设遗忘路径**——表只增，没有任何 delete/forget 工具，"退役"的唯一表达是 `weight = -1`：`memory_search` 的列表永不返回该行，`memory_view(id)` 仍可查到；③ 删掉 `confidence`/`scope` 等"人脑式"可信度分级，审计只靠 `source_kind`/`source_ref`/`context_ref`；④ `context_digest` 只存缩略以供目录调用，正文按需取；⑤ 滚动上下文条目上限可配置且**允许 Agent 热改**（走既有 `set_config`，不新增 schema）；⑥ 标签命中权重是**可配置增量**，默认 `10.0`，实现为 RRF `tagBoost/(60+rank_tag) + 1/(60+rank_text)`（FTS5 trigram 对 <3 字符子串不建索引，中文二字标签必须走 `tags_norm` 精确列匹配）。详见 [设计](specs/2026-11-18-memory-and-context-monitor-design.md)。 |
| D-079 | 2026-11-18 | 本会话用户消息 | 「1 A 2 B，并且允许读取和单独导出的最好不只是dsh的原生session event，还要允许读取bma3自己记录的完整上下文——你不会不知道，我准备在bma3里单独维护动态且相对有限的滚动上下文吧？」<br>「你能理解我的需求吗？只有这样watchdog才是watchdog」 | **读取面双份、watchdog 靠水位**：① `memory_rate` 的取值域为 `useful`/`useless`/`mute`，只有 `mute` 硬设 `weight = -1`，增量递减永不落到 −1（在 −0.9 处 clamp）；② 给 BMA3 预设**挂 DSH 自带的 5 个只读会话工具**（`session_event_read`/`session_event_search`/`session_event_trace`/`session_search`/`session_trace`），Agent 可直接读原生 session event；③ 同时 bma3 **自己维护一份动态且有限的滚动上下文**（`context_digest`，存完整正文、默认只给缩略目录、可按条取正文与导出 txt），因为"别让会话日志太大"是本功能的动机之一；④ 正因为 jar 手里有这份副本，watchdog 才有水位可比：新增"插件在线但上下文停更 / `event_seq` 断层 / 会话换绑仍推旧会话"探针——否则 watchdog 只能看进程存活，那不叫 watchdog。详见 [设计](specs/2026-11-18-memory-and-context-monitor-design.md)。 |
| D-080 | 2026-11-18 | 本会话实现取舍（P0 落地时发现，已回写设计） | 〔转述〕spec §6 原写「正文一律 `memory_fts MATCH`、`cursor` 为 `(score,id)` 不透明编码」，实现时发现两条站不住：① FTS5 `trigram` 不索引 <3 码点子串，中文二字查询（`例会`/`站会`）会永久零命中；② RRF 分数每次调用重算，`(score,id)` 游标没有稳定语义。 | **两处按"能用优先"收口**：① 正文腿在查询 <3 码点时回退 `text LIKE '%q%' ESCAPE '\'` 子串扫（`created_at` 降序入池），≥3 码点仍走 BM25，两腿共用同一 RRF 合并；② `cursor` 改为整数偏移（`next_cursor = offset + count`），并把"相邻页之间新建记忆可能重复或跳过一条"登记为已知取舍。见 [设计](specs/2026-11-18-memory-and-context-monitor-design.md) §6。 |

| D-081 | 2026-11-18 | 本会话实现取舍（P4 评估首次跑分后立即回写） | 〔转述〕A18 要求的「50 条语料、20 条真实提问、`recall@8 ≥ 0.7`」fixture 写完后首跑得 **0.30**（20 条只中 6 条）：整句被当作**一个短语**丢给 `memory_fts MATCH "\"phrase\""` 或 `text LIKE '%phrase%'`，而"谁负责部署"这类问句在正文里从不逐字出现，只有恰好是正文子串的短词（`站会`）能中。 | **引入 CJK 二字扩展**（`bma3-memory/src/main/java/io/mosire/bma3/memory/QueryTerms.java`）：每块整体保留、块内每个 CJK 连续段展开成全部二字 gram（＋段本身），去重后截到 `MAX_TERMS = 16`；正文腿改为**逐词检索**再按「命中不同词数降序 → 词内最小排名升序」编号，标签腿改用同一组取词。仍是纯词法匹配（无模型、无 embedding）。改后 `recall@8 = 1.00`，`RECALL_FLOOR` 未下调。见 [设计](specs/2026-11-18-memory-and-context-monitor-design.md) §6 与 §12。 |

| D-082 | 2026-11-18 | 用户裁定（m01525） | 〔原话〕"我一般不会使用无头dsh，把插件层有关compact的相关改动撤回"；同一轮对「给 BMA3 预设挂几个 DSH 会话工具」选 **A**（5 个全挂）。 | **① 撤回** `487bbc3` 在预设层挂的 `compaction-basic` + `command-compact` 两行：插件层不再参与压缩，`/compact` 维持"不开放"。**② 压缩归 `billion-context`**（`dsh web` 部署下的代理层压缩）；本机 `bma3test` profile 的 bundles 里没有 `billion-context`，但用户明确不使用无头宿主形态，这一点记为已知取舍而不是缺口。**③ 预设改挂 `@deepseek-ai/dsh-tool-session-query`**，Agent 因此能读宿主自己的会话日志（真相层），补齐 D-079 ②。**④ 顺带解掉一处隐患**：`billion-context` 的 gate 按 `row.name === '@deepseek-ai/dsh-compaction-basic'` 精确匹配后置 `disabled`，而预设行名是 `file:` URL，本就拦不住——撤回后不再存在"双压缩"这条路径。见 `dsh-plugin/lib/preset.js` 的 `sessionRows()` 注释。 |
| D-083 | 2026-11-19 | 本会话用户消息 | 「是的，你还要准备一个没有onebot连接时的纯调试状态测试机，包括基于http debug的简单调试推送和调试消息生成等，能做到吗？这次公开发布版本应当是0.0.8-early」 | 复用 `/debug/ask` 生成调试条目，空 QQ 账号列表，独立测试数据，经本机 `dsh web` 验收。见[调试机设计](specs/2026-11-19-debug-machine-design.md)。 |
| D-084 | 2026-11-21 | 本会话用户消息 | 「第二个问题是bot自己维护的，你不用管，你只需要出0.0.8-hotfix1来修复低权限消息的注入间隔无法设置很大就行，最高允许设置到24h」 | 普通优先级 Inbox 调度允许设置 0..86400 秒，修复首次推送上限与来源等待的交互。见[设计](specs/2026-11-21-inbox-long-normal-delay-design.md)与[发布计划](plans/2026-11-21-0.0.8-hotfix1-plan.md)。 |
| D-085 | 2026-11-23 | 本会话用户消息 | 「那么开始实现，注意，只提交并推送到远程，不要发布，因为我待会还要补windows上的整合发行包」 | Linux 整合包和普通插件的本地 JAR 共用 profile 级托管，自动接线原生 MCP 与 Inbox。D-066 的手动连接继续用于外部服务模式。见[设计](specs/2026-11-23-dsh-managed-bma3-bundle-design.md)及[实施计划](plans/2026-11-23-dsh-managed-bma3-implementation.md)。 |
| D-086 | 2026-11-23 | 本会话用户消息 | 「额，如果下移到bma3本体会不会更好？」<br>「开始实现吧。哦对了，你能就在当前环境验证这是否在wsl linux上同样可用吗？」 | OneBot 凭据由 BMA3 MCP 管理。账号支持 `tokenRef`，引用随实例持久化，凭据变更重新协调关联账号。缺失凭据时由对应账号报错，Agent 仍可通过 MCP 修复。见[设计](specs/2026-11-23-bma3-onebot-credentials-design.md)及[实施计划](plans/2026-11-23-bma3-onebot-credentials-implementation.md)。 |
| D-087 | 2026-11-23 | 本会话用户消息 | 「那有没有重试机制，就是dsh插件主动检测是否出现相关问题，如果有，取消本次注入、删除相关上下文元素之类的，是否可行？」<br>「那么开始修改？」 | Inbox 只在可归因于当前自动面板的第一步 `Content Exists Risk` 后替换该条预览，同一步重试一次，再次被拒则暂停自动唤醒。原始事件、消息板和原批次 ACK 保持各自语义。[设计](specs/2026-11-23-dsh-inbox-content-risk-recovery-design.md) · [实施计划](plans/2026-11-23-dsh-inbox-content-risk-recovery-implementation.md) |
| D-088 | 2026-11-23 | 本会话用户消息 | 「目前不管是查看还是Agent报告都说，目前bma3暴露的工具有一些太多了，而且还有不少重复，这是否可以改善？调查一下」<br>「那么开始吧」 | 保留现有全量 MCP 路径，新增同端口、同鉴权的日常与额外工具入口，两组互补。托管 DSH 只挂日常入口，旧 JAR 继续使用全量入口，低频能力可按需挂载。[设计](specs/2026-11-23-mcp-daily-tools-design.md) · [实施计划](plans/2026-11-23-mcp-daily-tools-implementation.md) |
| D-089 | 2026-11-24 | 本会话用户消息 | 「肯定包括啊，以及我说的三个模块是同一个总插件下的三个组件，不是直接加载为三个插件，这可以理解吧？可以开始设计工作流了」 | Linux 使用一个 DSH 插件入口。入口内部组合 Inbox、BMA3 预设与 JAR 运行时。Inbox 和运行时供同 profile 的各预设使用，BMA3 MCP 按后端就绪状态载入 BMA3 预设。运行时改配置包括 JAR 停机时修改 `app.yaml`。发行形态见 D-091。[设计草案](specs/2026-11-24-dsh-unified-plugin-linux-design.md) · [实施顺序草案](plans/2026-11-24-dsh-unified-plugin-linux-plan.md) |
| D-090 | 2026-11-24 | 本会话用户消息 | 「问题来了，类似一键包一样的安装即有运行时该如何达成？虽然说整合为了插件的正式功能，但是还是要区分带jar和不带jar的，我建议走的是把jar和运行时放在一键包里方便直接安装，这是否可行？」 | 历史发行设想为两种产物。D-091 取代双产物发行，保留一键包内置 BMA3 JAR 和 Java 的布局。 |
| D-091 | 2026-11-24 | 本会话用户消息 | 「算了，想了一下，纯插件包取缔掉吧，只提供一键包」 | Linux DSH 只发行内置 BMA3 JAR、Java 21 和启动器的一键包。新安装默认使用包内镜像。一条 DSH 插件入口组装三个组件，既有本地 JAR 或外部服务的配置走同一插件的来源选择与迁移流程。[发行与安装](specs/2026-11-24-dsh-unified-plugin-linux-design.md#发行与安装) |
| D-092 | 2026-11-24 | 本会话用户消息 | 「先提交并推送、发布0.0.9-fix2，其中只包括linux一键包」 | 提交并推送当前 Linux DSH 插件改动和升级修复。GitHub `v0.0.9-fix2` 预发布资产仅包含 Linux x86_64 一键包。 |
| D-093 | 2026-11-30 | 本会话用户消息 | 「那么，先开始修复吧」 | 按调查的首批范围修复 Inbox ACK 误确认和权重写入静默失效，统一优先级解释与入站的来源投影。[设计](specs/2026-11-30-inbox-ack-and-weighting-fixes-design.md) · [计划](plans/2026-11-30-inbox-ack-and-weighting-fixes-plan.md) |
| D-094 | 2026-12-01 | 本会话用户消息 | 「继续工作，已调整思考等级」 | 本轮接续处理单来源积压。Inbox 条目保存实际收录的直接点名次数和最近消息板定位，面板折叠点名时显示该线索。[设计](specs/2026-12-01-inbox-backlog-mentions-design.md) · [计划](plans/2026-12-01-inbox-backlog-mentions-plan.md) |
| D-095 | 2026-12-01 | 本会话用户消息 | 「所以实际要做的只有让插件的bma3预设支持standard预设的@deepseek-ai/dsh-agent-instructions，能否实现目标？」 | BMA3 预设按 Standard 挂载 DSH 原生工作区指令，用户在会话工作目录维护 `AGENTS.md`，压缩沿用代理已有保护。[设计](specs/2026-12-01-dsh-workspace-instructions-design.md) · [计划](plans/2026-12-01-dsh-workspace-instructions-plan.md) |

## 待裁定

以下问题部分已定、部分未定；未定项等 spec 确认，不得把提议当成既定设计。

| # | 问题 | 现状 |
|---|---|---|
| Q-A | 重构范围：保留并演进现有 Java 实现，还是重写？ | 未定；倾向重写，但语言未定 |
| Q-B | 仓库形态：单仓单模块、单仓多模块，还是回到多仓？ | 未定；当前远端是单仓 |
| Q-C | 运行时形态：外部宿主、进程内 Agent 循环，还是纯服务端？ | **已定方向**：DSH 为唯一宿主；Inbox 为独立常驻服务（D-004） |
| Q-D | Inbox/唤醒层：保留独立通知板、内嵌，还是取消 IPC 只留本地表？ | **已定**：独立服务；Inbox lib 只管单 inbox 状态（D-004） |
| Q-E | B 站能力与 Playwright：留在主产物、拆独立模块，还是移出？ | 未定；视频工具可复用，私信需适配器，Playwright 不应进主产物 |
| Q-F | 兼容性：旧配置键、`qq_*`/`inbox_*` 工具名、`source` 地址是否保持？ | **已定**：不考虑兼容（D-021） |
| Q-G | 数据迁移：旧 `bot.db`、`inbox.db`、媒体与凭据如何处理？ | 未定 |
| Q-H | 发布形态：fat jar、容器、服务端常驻，还是别的？ | **已定方向**：独立常驻服务；Java 用 `jlink`/`jpackage` 自带运行时（D-006） |
| Q-I | 语言：Java/Kotlin、TypeScript、Go？ | **已定**：Java 21 + `jlink`/`jpackage`（D-006） |
| Q-J | 浏览器 sidecar 范围：只做网页登录/状态保存，还是包含 Linux 桌面控制？ | 未定（D-005 是提议） |
| Q-K | 是否增加共享 `core`/`store`（Account/Conversation/Message/Source/Outbox/Media），让 qqconnect/webconnect/inbox 共用消息板？ | 未定；当前模块图缺此项，是本轮最大结构缺口 |
| Q-L | Inbox 是 app 内的模块，还是 app 之外的第二个进程？ | 倾向：app 是独立于 DSH 的常驻服务，Inbox 是 app 内模块；待确认 |

## 记录规则

- 用户给出新设计裁定后，先在本表登记逐字原话与日期，再写专题 spec；索引与 spec 互相链接。
- 旧项目的 D-xxx 不自动继承；只有被本项目 spec 明确吸收的，才以「继承自 D-xxx」标注。
- 被取代的裁定不删除，加状态头与取代者。
