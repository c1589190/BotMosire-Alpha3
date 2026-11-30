# 0.0.9-fix3 Bot 使用反馈排查

> 类型：调查（时间点快照，只作追溯，不作当前事实）
> 日期：2026-11-30（UTC+8）
> 触发：肥鱼弗洛洛报告配置、Inbox、文件查看、MCP 工具和旧会话恢复问题。
> 方法：核对 `feat/0.0.9-early` / `cc44bd8`（`0.0.9-fix3` 标签指向的提交），追踪各公开入口，使用临时配置、SQLite、假 OneBot 和回环 MCP 验证。

## 已确认事实与修改建议

### 1. 人员权重写错表后会报告成功

`weighting.sourcePriority` 匹配来源键，按斜线边界取最具体的一条作为基准分。OneBot 入站先把 `qq_group/<account>/<group>` 投影为 `qq_group/<group>`，然后才叠加属性、发送人和正文规则。只有 `weighting.attributes.qq_person_id/<QQ号>` 会在发送人 QQ 号精确命中时加分。配置加载时两张表都接受任意非空键，值经 `asInt()` 转换后校验范围。实际用 `set_config` 把人员键写到 `sourcePriority`，返回 `applied=true, reloaded=true`，群消息仍是 200 分。移到正确的表后才变成 250 分。[来源键](../../../bma3-qqconnect/src/main/java/io/github/c1589190/bma3/qqconnect/tools/QqSourceKeyer.java#L15) · [算分](../../../bma3-app/src/main/java/io/github/c1589190/bma3/app/priority/PriorityResolver.java#L51) · [配置解析](../../../bma3-app/src/main/java/io/github/c1589190/bma3/app/config/ConfigLoader.java#L589) · [写入与重载结果](../../../bma3-app/src/main/java/io/github/c1589190/bma3/app/tools/SetConfigTool.java#L69)

`bma3_priority_explain` 还有一个会干扰排查的差异。它使用相同的算分器，但把传入的 `source` 直接交给算分器。按它当前 schema 的三段式示例传入地址时，可能漏掉实际入站会命中的两段式群规则。样例中三段式算出 200，投影后的同一来源算出 280。另外，`attributes` 由调用方提供，从纯文本写一个 `@` 不会模拟结构化点名。[解释工具](../../../bma3-app/src/main/java/io/github/c1589190/bma3/app/priority/PriorityTools.java#L52) · [OneBot 入站](../../../bma3-app/src/main/java/io/github/c1589190/bma3/app/Bma3App.java#L765)

建议在写入前拒绝已知的错位键，错误带字段路径和正确位置。旧配置中的此类键在启动、热重载与 `get_config` 中给出同样可读的诊断，便于迁移。保留来源键的通用扩展能力。顺带把配置映射改为严格整数校验，避免非法值悄悄变成 0。解释工具接受看板地址时复用入站投影，返回实际匹配的键和计分明细。现有配置映射整体覆盖默认表，落首个属性之前应先核对其余默认项是否需要一并写入。[配置模板](../../../bma3-app/src/main/resources/config-template/app.yaml#L97) · [配置生效视图](../../../bma3-app/src/main/java/io/github/c1589190/bma3/app/tools/ConfigView.java#L79)

### 2. 面板自动 ACK 与手工 ACK 有不同的目标

插件在 `agent.followup()` 成功并持久化待 ACK 记录后立即安排确认，此时模型可能还在处理面板。它向 HTTP `/ack` 提交 Inbox 身份、原面板 revision 和该批次的精确条目 ID。服务端按条目校验，已经 ACK 的已知 ID 可以幂等返回。MCP 的序号和区间路径则校验全局面板 revision，ACK、插入和合并都可能使旧序号失效。在复现中，自动 ACK 后按旧序号读取得到 `REVISION_CONFLICT`，手工 ACK 得到 `ACK_REJECTED`，详情为 `REVISION_CONFLICT`，重用原条目 ID 则成功返回 `alreadyAckedItemIds`。服务端另有按优先级和滞留时长运行的 watchdog 自动 dismiss，出厂关闭。[自动 ACK 时点](../../../dsh-plugin/lib/inbox.js#L2304) · [请求参数](../../../dsh-plugin/lib/inbox.js#L1568) · [序号校验](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/core/InboxService.java#L1056) · [自动 dismiss 开关](../../../bma3-app/src/main/resources/config-template/app.yaml#L88)

MCP 的 `inbox_ack({revision:N})` 会忽略 N，落入无参 `ackPanel()`，把所有当前未 ACK 项标为已确认。隔离样例仅显示一条新项，调用后新项和窗口外的项都被确认。历史审查在旧版也复现过。HTTP 的 revision-only 路径是另一套算法，按当时已冻结且 `eventRevision ≤ N` 挑选，并以全局 `ackedRevision` 短路。复现中先逐条确认新批次后，旧批次里仍未 ACK 的冻结项因此被跳过。面板 revision 与推送批次水位本来就是两个字段，冻结推进后者，因而一个面板 revision 也可能对应多个不同的 SSE 批次。[MCP 分派](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/tools/InboxAckTool.java#L54) · [两种 ackPanel](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/core/InboxService.java#L728) · [冻结](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/core/InboxService.java#L1273) · [11-21 审查](2026-11-21-architecture-audit.md#L37)

建议优先拒绝仅传 revision 和无效选择器的 MCP ACK，给出可行动的错误。正常自动注入继续由插件确认，并明确告知模型面板已由插件接管确认。确实要一键确认当前看到的内容时，由服务端生成有界、可过期的批次凭证，绑定 Inbox 身份及实际渲染的条目和版本，按原批次逐条确认并返回已确认、已处理或已无法核验。列表条目及其 revision 要在同一读快照中取得，目前 `inbox_items` 分两次读取。明确要忽略未读内容时，已有 `inbox_dismiss` 提供带过滤条件的清理。[当前列表读取](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/tools/InboxItemsTool.java#L46) · [精确 ACK 设计](../specs/2026-11-15-delivery-safety-design.md#L50)

### 3. 单来源积压会丢掉点名的预览

未冻结的同源条目合并时累计 `totalMessages`，只保留最近 `maxMessagesPerItem` 条，优先级取合并期间的最高分。随后面板再套用条目数和字符限制。默认 `auto` 按未 ACK 条目的个数判断，超过 8 个才切 `summary`。这个模式每项仅截取最新的一条预览。一个条目内的 420 条消息不会触发它。实测 420 条得到 `shown=6`、`omitted=414`、`priority=300`，早期的点名已不在面板或 `inbox_get` 的预览窗口内。通过入站筛选的完整消息仍在消息板。[合并](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/core/InboxService.java#L638) · [显示模式](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/core/InboxService.java#L659) · [消息窗裁剪](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/core/InboxService.java#L1597) · [摘要原设计](../specs/2026-11-16-inbox-source-wait-summary-design.md#L155)

建议在最近几条预览之外，为积压保存少量被折叠的高价值事件线索，例如本批点名机器人的次数、最近一次的消息板引用。QQ 适配器提供结构化的点名和引用信号，Inbox 按通用字段处理并保持条目预算。若 Agent 要看最近 N 条，提供按来源且限定窗口的消息板读取。当前 `qq_conversation_history` 是 `afterSeq` 后的顺序读取，直接增大 `limit` 不能保证拿到尾部。修改 `maxMessagesPerItem` 也无法补回已有条目裁掉的预览。另有一个提示失配，Linux 插件用 `inbox_list` 判定 MCP 可用，而日常入口提供的是 `inbox_items` 和 `inbox_get`。省略提示应引用当前会话能调用的工具。[消息板读取](../../../bma3-core/src/main/java/io/github/c1589190/bma3/core/store/SqliteMessageBoardStore.java#L306) · [MCP 判断](../../../dsh-plugin/lib/plugin.js#L117) · [省略提示](../../../dsh-plugin/lib/inbox.js#L586)

### 4. `@全体` 已单独计分，默认只加 20

OneBot 提取器通过目标 `all` 或当前 `self_id` 分别产生 `qq_at_all` 和 `qq_at_bot`，QQ 官方适配器也采用这两个属性。默认普通群 200 分、快档阈值 300，只有 `@全体` 是 220 分，直接点名是 300 分。普通档照常延迟推送，还可能被同一批到点的条目带走。实测把该群基准设为 280，`@全体` 就达到 300。发送者、正文规则及同源窗口内其他高分消息也会影响最终是否进快档。[OneBot 提取](../../../bma3-qqconnect/src/main/java/io/github/c1589190/bma3/qqconnect/tools/QqSignalExtractor.java#L41) · [官方提取](../../../bma3-qq-official-connect/src/main/java/io/github/c1589190/bma3/qqofficial/tools/QqOfficialSignalExtractor.java#L46) · [调度](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/core/InboxService.java#L1204)

建议把 `qq_at_all` 的默认加分改为 0，同时保留可配属性和直接点名加分。已有显式配置可以将该键设为 0。生效后普通群消息的批次规则照常工作。如果产品希望广播有一种独立的投递政策，需要单独裁定广播与群基准、发送人、正文信号同时命中时谁决定快档。

### 5. 合并转发和群文件的标识没有接到媒体下载

消息板详情的 `segments[].fileId` 是 BMA3 用来源、消息 ID 和段号编码的定位符。`qq_media_view` 解码后查消息板，再用 `get_msg`、`get_image` 或存量 URL 找下载地址并限额下载。群文件列表里的协议端 `file_id` 属于另一种标识，直接传入会得到 `INVALID_ARGUMENT / INVALID_FILE_ID`。群文件相关动作当前可经 `qq_provider_action` 显式调用，调用方需要检查协议端 `retcode`。例如 go-cqhttp 群文件扩展先通过根目录或子目录列文件，再使用该群、文件 ID 和 `busid` 取链接。[消息板引用](../../../bma3-qqconnect/src/main/java/io/github/c1589190/bma3/qqconnect/tools/QqToolSupport.java#L152) · [媒体查找](../../../bma3-qqconnect/src/main/java/io/github/c1589190/bma3/qqconnect/tools/QqMediaSupport.java#L56) · [通用动作](../../../bma3-qqconnect/src/main/java/io/github/c1589190/bma3/qqconnect/tools/QqProviderActionTool.java#L66) · [go-cqhttp 群文件扩展](https://docs.go-cqhttp.org/api/#%E8%8E%B7%E5%8F%96%E7%BE%A4%E6%96%87%E4%BB%B6%E8%B5%84%E6%BA%90%E9%93%BE%E6%8E%A5)

`qq_forward_view` 调用 `get_forward_msg` 后只返回展开结果，外层 `includeSegments=true` 时返回 `type/text/data`，没有生成内层段的 BMA3 下载引用。第二层展开目前仅返回文本与发送者等元数据。解析器的文件白名单只保留 `file/url/name/size`。假协议端同时给出名称、`file_id` 与 `busid` 时，工具输出只保留名称；如果协议端自身只给名称，同样无法唯一定位文件。[段白名单](../../../bma3-qqconnect/src/main/java/io/github/c1589190/bma3/qqconnect/onebot/OneBot11Codec.java#L22) · [转发结构化结果](../../../bma3-qqconnect/src/main/java/io/github/c1589190/bma3/qqconnect/tools/QqForwardViewTool.java#L119) · [第二层展开](../../../bma3-qqconnect/src/main/java/io/github/c1589190/bma3/qqconnect/tools/QqForwardViewTool.java#L189)

建议让转发视图给可定位的子段生成下载引用，并保留协议端提供的必要字段。给群文件列表提供有类型的入口，由返回的引用携带账号、群和协议端定位所需参数，再复用现有大小、超时和落盘策略。只在账号和群归属已有证据时查目录。文件名重复或协议端缺字段时返回候选或明确原因，避免取错文件。协议端返回形状用实际部署的只读样本确认。

### 6. 默认工具入口缺少转发展开是配置行为

Linux 托管预设通过 DSH 原生 MCP 客户端把 Java 的 `/mcp/daily` 注册为 `bma3`。`qq_media_view` 在日常入口，`qq_forward_view`、`qq_provider_action`、`set_config` 和 `bma3_priority_explain` 在 `/mcp/ops` 与原全量入口 `/mcp`。日常、额外入口从同一组工具实例筛出，互为补集。若 `bma3inspect` 连的是同一实例的全量入口，同时挂载会重复暴露日常工具。历史设计记录过以两个别名挂载同定义工具。当前报告会话的实际连接未验证。[Java 分组](../../../bma3-app/src/main/java/io/github/c1589190/bma3/app/McpToolSurfaces.java#L11) · [握手](../../../dsh-plugin/lib/runtime.js#L51) · [预设挂载](../../../dsh-plugin/lib/preset-mcp.js#L22) · [历史记录](../specs/2026-11-23-mcp-daily-tools-design.md#L5)

建议用 `preset.enableOps: true` 挂载同一后端的互补入口，转发工具会出现在 `mcp__bma3_ops__qq_forward_view`。查清旧全量连接实际服务哪个实例和会话再迁移。诊断应显示实际生效的端点类型、服务端版本、工具数和会话来源。若转发展开确是高频操作，可在 D-088 的入口设计内重新裁定它所属的组。[插件使用说明](../../../dsh-plugin/README.md#L23)

### 7. 重启后旧会话补挂预设

`fix2` 已复现 Inbox 比 Web 界面先恢复绑定会话，`agents.resume()` 有历史而缺少回挂预设的 setup。`fix3` 已在该路径加入 setup，通过 `presetForSession(agent.session)` 找会话投影并在发布前 mount。随后完整发行又修了工作区 `systemprompt.md` 的查找。11-24 的隔离 DSH Web 升级验证实际执行了 Bash 和日常 MCP。本轮插件测试复核 recorded preset 进入 mount 的路径。当前代码直接使用宿主中已经存在的 Agent，`agentLive` 表示对象存在，无法证明该会话的预设和应有工具均已就绪。[冷恢复](../../../dsh-plugin/lib/inbox.js#L1011) · [人设读取](../../../dsh-plugin/lib/persona.js#L68) · [发布验证](../../agents/STATUS.md#2026-11-24完整-009-fix3-linux-一键包)

建议在 `/inbox status` 报告绑定会话记录的预设、实际挂载结果、人设来源以及该会话的 MCP 就绪状态，保留最近恢复错误码。若确认完整 `fix3` 仍需手工补挂，优先核对实际加载的插件和发行构建，以及会话是否由其他路径先发布，再定位对应恢复入口。

## 推断与现场待核对

- 一天十几次冲突的较可能路径是模型按过期序号再次读或 ACK 已注入面板。用实际工具名、选择器、原 revision、错误详情和插件的 ACK 结果区分。服务端的 `ackConflicts` 计数目前也没有覆盖序号路径的严格 revision 检查。[冲突计数](../../../bma3-inbox/src/main/java/io/github/c1589190/bma3/inbox/core/InboxService.java#L1060)
- `@全体` 的远端实际唤醒档位应对照归一化后的来源键、属性和阈值。两套工具的差异应对照会话可见别名的实际后端、版本和路由。远端会话、当次真实 QQ provider 响应和手工补挂预设的发生时点为 `NOT_RUN`。

## 待用户拍板

- 建议优先给 ACK 入口止损并为配置写入增加诊断。批次全 ACK、兼容的无参清理入口和可过期批次凭证属于后续契约。
- 建议单来源积压先显示可追查的点名线索，并考虑将广播默认加分置零。是否同时提供消息板尾读、是否调整日常转发工具和已有部署的默认迁移方式待定。

## 本轮验证

在临时源码副本运行以下 Maven 命令，回环验证和补齐临时缓存中的 JNA 依赖后 rc=0，105 项通过，证据为 `/tmp/bma3-feedback-1130.4YWwYN/src/*/target/surefire-reports/TEST-*.xml`。首轮受沙箱回环限制，随后离线运行的部分模块通过，应用模块因缓存缺 JNA 未能开始。最终用项目声明的依赖完成了全部选定测试。

```bash
./mvnw -B -ntp -C -Dmaven.repo.local=/tmp/bma3-feedback-1130.4YWwYN/maven-repo \
  -pl bma3-app -am \
  -Dtest=SetConfigToolTest,PriorityResolverTest,QqOfficialPriorityDefaultsTest,InboxPanelTest,InboxToolsTest,InboxAckProofTest,InboxAckGuardedHttpTest,InboxSourceWaitTest,QqMediaViewToolTest,OneBot11CodecTest,QqSignalExtractorCommandPrefixTest,Bma3McpServerTest,Bma3AppFakeQqTest \
  -Dsurefire.failIfNoSpecifiedTests=false test
```

Node 26 选定插件测试 rc=0，50 项通过，证据 `/tmp/bma3-feedback-1130-dsh.EN1gkm.log`。

```bash
env -u DEEPSEEK_API_KEY node --test --experimental-test-isolation=none \
  dsh-plugin/test/inbox.test.mjs dsh-plugin/test/inbox-ack-recovery.test.mjs \
  dsh-plugin/test/runtime-mcp-surfaces.test.mjs dsh-plugin/test/preset.test.mjs \
  dsh-plugin/test/persona.test.mjs
```

`python3 /tmp/bma3-feedback-1130.4YWwYN/run-probe.py` rc=0，输出 9 项观察，证据 `/tmp/bma3-feedback-1130.4YWwYN/probe.log`。全量门禁、真实 QQ、当前远端 DSH 会话与现场重启复验为 `NOT_RUN`。
