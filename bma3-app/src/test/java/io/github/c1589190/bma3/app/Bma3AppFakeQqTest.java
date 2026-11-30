package io.github.c1589190.bma3.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import io.github.c1589190.bma3.app.config.AppConfig;
import io.github.c1589190.bma3.app.channel.store.QqChannelObservationStore.CorrelationState;
import io.github.c1589190.bma3.core.message.Segment;
import io.github.c1589190.bma3.qqofficial.account.OfficialQqAccountClient;
import io.github.c1589190.bma3.qqofficial.account.OfficialQqAccountClientContext;
import io.github.c1589190.bma3.qqofficial.account.OfficialQqAccountClientFactory;
import io.github.c1589190.bma3.qqofficial.account.OfficialQqAccountErrorKind;
import io.github.c1589190.bma3.qqofficial.account.OfficialQqAccountRuntimeStatus;
import io.github.c1589190.bma3.qqofficial.account.OfficialQqAccountState;
import io.github.c1589190.bma3.qqofficial.event.OfficialQqEvent;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(30)
class Bma3AppFakeQqTest {

    @TempDir
    java.nio.file.Path tempDir;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void fakeOneBotMessageReachesInboxAndMcpTools() throws Exception {
        FakeOneBotServer oneBot = new FakeOneBotServer();
        oneBot.start();
        oneBot.awaitStarted(Duration.ofSeconds(3));
        Bma3App app = null;
        McpSyncClient mcp = null;
        try {
            AppConfig config = new AppConfig(
                    tempDir,
                    new AppConfig.Server("127.0.0.1", 0, "/mcp", "BMA3_TEST_TOKEN"),
                    new AppConfig.QqConnect(List.of(new AppConfig.Account(
                            "bot-1", "ws://127.0.0.1:" + oneBot.getPort(), "", true))),
                    new AppConfig.Inbox("bma3", 0),
                    new AppConfig.Logging("INFO", tempDir.resolve("logs").toString()));
            app = Bma3App.start(config, Map.of(), tempDir);
            String mcpToken = Bma3Env.read(tempDir.resolve(".bma3env")).get(Bma3Env.MCP_TOKEN);
            assertThat(app.mcpPort()).isPositive();
            assertThat(app.healthPort()).isPositive();
            assertThat(app.inboxHttpPort()).isPositive();

            oneBot.send("""
                    {"post_type":"message","message_type":"private","self_id":10001,
                     "user_id":20002,"message_id":9001,"time":1762700000,
                     "message":[{"type":"text","data":{"text":"hello-app"}},
                                {"type":"at","data":{"qq":"10001"}}],
                     "sender":{"nickname":"Alice"}}
                    """);

            long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (app.inboxService().status().available() == 0
                    && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            assertThat(app.inboxService().status().available()).isEqualTo(1);

            List<String> fullTools = toolNames(app.mcpPort(), "/mcp", mcpToken);
            List<String> opsTools = toolNames(app.mcpPort(), "/mcp/ops", mcpToken);
            HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                    .builder("http://127.0.0.1:" + app.mcpPort())
                    .endpoint("/mcp/daily")
                    .resumableStreams(false)
                    .connectTimeout(Duration.ofSeconds(5))
                    .httpRequestCustomizer((request, method, uri, body, context) ->
                            request.header("Authorization", "Bearer " + mcpToken))
                    .build();
            mcp = McpClient.sync(transport).build();
            mcp.initialize();
            List<String> dailyTools = mcp.listTools().tools().stream().map(McpSchema.Tool::name).toList();
            assertThat(dailyTools).hasSize(30)
                    .contains("inbox_items", "qq_conversation_send", "qq_official_reply", "memory_context");
            assertThat(opsTools).contains("get_config", "inbox_diagnose", "inbox_plugin_control", "qq_remote_history");
            assertThat(Stream.concat(dailyTools.stream(), opsTools.stream()).toList())
                    .doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(fullTools);

            McpSchema.CallToolResult read = mcp.callTool(new McpSchema.CallToolRequest(
                    "qq_conversation_read",
                    Map.of("source", "qq_private/bot-1/20002", "limit", 10)));
            assertThat(read.isError()).isFalse();
            JsonNode readJson = mapper.readTree(text(read));
            assertThat(readJson.path("messages").get(0).path("text").asText())
                    .isEqualTo("hello-app\n10001");

            McpSchema.CallToolResult items = mcp.callTool(new McpSchema.CallToolRequest(
                    "inbox_items", Map.of()));
            assertThat(items.isError()).isFalse();
            JsonNode itemList = mapper.readTree(text(items));
            assertThat(itemList.path("items")).hasSize(1);
            String itemId = itemList.path("items").get(0).path("id").asText();

            McpSchema.CallToolResult incompleteAck = mcp.callTool(new McpSchema.CallToolRequest(
                    "inbox_ack", Map.of("revision", itemList.path("revision").longValue())));
            assertThat(incompleteAck.isError()).isTrue();
            assertThat(text(incompleteAck)).contains("revision", "itemIds");
            assertThat(app.inboxService().status().unread()).isEqualTo(1);

            McpSchema.CallToolResult detail = mcp.callTool(new McpSchema.CallToolRequest(
                    "inbox_get", Map.of("itemId", itemId)));
            assertThat(detail.isError()).isFalse();
            JsonNode detailJson = mapper.readTree(text(detail));
            assertThat(detailJson.path("entries")).hasSize(1);
            JsonNode attention = detailJson.path("attention");
            assertThat(attention.path("directMentions").asInt()).isEqualTo(1);
            assertThat(attention.path("latestSource").asText()).isEqualTo("qq_private/bot-1/20002");
            assertThat(attention.path("latestSeq").asLong())
                    .isEqualTo(detailJson.path("entries").get(0).path("localSeq").asLong());

            McpSchema.CallToolResult acked = mcp.callTool(new McpSchema.CallToolRequest(
                    "inbox_ack", Map.of("itemIds", List.of(itemId))));
            assertThat(acked.isError()).isFalse();
            assertThat(mapper.readTree(text(acked)).path("remaining").asInt()).isZero();

            McpSchema.CallToolResult sent = mcp.callTool(new McpSchema.CallToolRequest(
                    "qq_conversation_send",
                    Map.of("source", "qq_private/bot-1/20002", "text", "reply")));
            assertThat(sent.isError()).isFalse();
            assertThat(mapper.readTree(text(sent)).get(0).path("state").asText()).isEqualTo("SENT");
        } finally {
            if (mcp != null) {
                mcp.closeGracefully();
            }
            if (app != null) {
                app.close();
            }
            oneBot.stop();
        }
    }

    private static List<String> toolNames(int port, String path, String token) {
        var transport = HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + port)
                .endpoint(path).resumableStreams(false).connectTimeout(Duration.ofSeconds(5))
                .httpRequestCustomizer((request, method, uri, body, context) ->
                        request.header("Authorization", "Bearer " + token))
                .build();
        McpSyncClient client = McpClient.sync(transport).build();
        try {
            client.initialize();
            return client.listTools().tools().stream().map(McpSchema.Tool::name).toList();
        } finally {
            client.closeGracefully();
        }
    }

    @Test
    void fakeOneBotAndOfficialProduceOneCanonicalWakeAfterMcpBinding() throws Exception {
        FakeOneBotServer oneBot = new FakeOneBotServer();
        oneBot.start();
        oneBot.awaitStarted(Duration.ofSeconds(3));
        FakeOfficialFactory official = new FakeOfficialFactory();
        Bma3App app = null;
        McpSyncClient mcp = null;
        try {
            AppConfig base = new AppConfig(
                    tempDir,
                    new AppConfig.Server("127.0.0.1", 0, "/mcp", "BMA3_TEST_TOKEN"),
                    new AppConfig.QqConnect(List.of(new AppConfig.Account(
                            "bot-1", "ws://127.0.0.1:" + oneBot.getPort(), "", true))),
                    new AppConfig.Inbox("bma3", 0),
                    AppConfig.Webconnect.defaults(),
                    new AppConfig.Weighting(0, -300, 1000, 1, 1,
                            Map.of("*", 0), AppConfig.Weighting.defaultAttributes(), List.of()),
                    new AppConfig.Logging("INFO", tempDir.resolve("logs").toString()));
            AppConfig.QqOfficial.Account officialAccount = new AppConfig.QqOfficial.Account(
                    "app-1", "synthetic-app-id", "BMA3_SYNTHETIC_SECRET", "", true);
            AppConfig.QqOfficial officialConfig = new AppConfig.QqOfficial(
                    List.of(officialAccount), "websocket", null, null, null);
            AppConfig config = new AppConfig(base.dataDir(), base.server(), base.qqconnect(),
                    officialConfig, base.inbox(), base.webconnect(), base.weighting(),
                    base.logging(), base.deployer(), base.watchdog(), base.xvfb(), base.security(),
                    base.debug(), base.schedule());
            app = Bma3App.start(config, Map.of("BMA3_SYNTHETIC_SECRET", "synthetic-secret"),
                    tempDir, official);
            String token = Bma3Env.read(tempDir.resolve(".bma3env")).get(Bma3Env.MCP_TOKEN);
            HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                    .builder("http://127.0.0.1:" + app.mcpPort())
                    .endpoint("/mcp").resumableStreams(false)
                    .connectTimeout(Duration.ofSeconds(5))
                    .httpRequestCustomizer((request, method, uri, body, context) ->
                            request.header("Authorization", "Bearer " + token))
                    .build();
            mcp = McpClient.sync(transport).build();
            mcp.initialize();

            String thread = "group.logical";
            String rawOneBot = "qq_group/bot-1/955432692";
            String rawOfficial = "qq_official_group/app-1/group-openid-1";
            callOk(mcp, "qq_thread_bind", Map.of("threadId", thread, "rawSource", rawOneBot,
                    "channel", "onebot", "label", "双渠道测试群"));
            callOk(mcp, "qq_thread_bind", Map.of("threadId", thread, "rawSource", rawOfficial,
                    "channel", "qq_official"));
            callOk(mcp, "qq_thread_set_preferred_channel", Map.of("threadId", thread,
                    "preferredChannel", "qq_official"));
            Map<String, String> scope = Map.of("type", "thread", "value", thread);
            callOk(mcp, "qq_thread_identity_bind", Map.of("threadId", thread,
                    "channel", "onebot", "channelUserId", "20002",
                    "canonicalUserId", "person-1", "scope", scope));
            callOk(mcp, "qq_thread_identity_bind", Map.of("threadId", thread,
                    "channel", "qq_official", "channelUserId", "openid-1",
                    "canonicalUserId", "person-1", "scope", scope));

            Instant at = Instant.ofEpochSecond(1762700000);
            official.context().dispatchSink().accept(new OfficialQqEvent(
                    "evt-1", "GROUP_MESSAGE_CREATE", "official-message-1", "group-openid-1",
                    "", "openid-1", "Alice", "", "", at,
                    List.of(new Segment("text", "same message")), "", "", "", false,
                    false, false, 1L, at, true));
            var pushed = app.inboxService().awaitPush(0L, Duration.ofSeconds(5));
            assertThat(pushed).isNotNull();
            assertThat(pushed.items()).singleElement().satisfies(item -> {
                assertThat(item.source()).isEqualTo("qq_thread/" + thread);
                assertThat(item.sourceLabel()).isEqualTo("双渠道测试群");
                assertThat(item.displayChannel()).isEqualTo("qq_official");
                assertThat(item.entries()).extracting(entry -> entry.text())
                        .containsExactly("same message");
            });
            long pushRevision = pushed.pushRevision();

            oneBot.send("""
                    {"post_type":"message","message_type":"group","self_id":10001,
                     "group_id":955432692,"user_id":20002,"message_id":9003,
                     "time":1762700000,
                     "message":[{"type":"text","data":{"text":"same message"}}],
                     "sender":{"nickname":"Alice"}}
                    """);
            Bma3App active = app;
            long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (active.channelRuntime().observations()
                    .findObservation(rawOneBot, "9003")
                    .filter(value -> value.routeState() != io.github.c1589190.bma3.app.channel.store
                            .QqChannelObservationStore.RouteState.PENDING_ROUTE).isEmpty()
                    && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            var observation = active.channelRuntime().observations()
                    .findObservation(rawOneBot, "9003").orElseThrow();
            assertThat(observation.correlationState()).isEqualTo(CorrelationState.MATCHED);
            assertThat(active.inboxService().panel().items()).hasSize(1);
            assertThat(active.inboxService().awaitPush(pushRevision, Duration.ofMillis(150)))
                    .isNull();
            assertThat(active.channelRuntime().observations().statusCounts(thread).observations())
                    .isEqualTo(2);
            JsonNode compared = mapper.readTree(text(callOk(mcp, "qq_thread_compare",
                    Map.of("threadId", thread))));
            assertThat(compared.toString()).doesNotContain("same message");
            JsonNode history = mapper.readTree(text(callOk(mcp, "qq_thread_history",
                    Map.of("threadId", thread, "limit", 20))));
            assertThat(history.toString()).contains("same message");
        } finally {
            if (mcp != null) mcp.closeGracefully();
            if (app != null) app.close();
            oneBot.stop();
        }
    }

    @Test
    void groupMentionEntersTheBoundedPanelWithRelationMarkers() throws Exception {
        FakeOneBotServer oneBot = new FakeOneBotServer();
        oneBot.start();
        oneBot.awaitStarted(Duration.ofSeconds(3));
        Bma3App app = null;
        try {
            AppConfig config = new AppConfig(
                    tempDir,
                    new AppConfig.Server("127.0.0.1", 0, "/mcp", "BMA3_TEST_TOKEN"),
                    new AppConfig.QqConnect(List.of(new AppConfig.Account(
                            "bot-1", "ws://127.0.0.1:" + oneBot.getPort(), "", true))),
                    new AppConfig.Inbox("bma3", 0),
                    AppConfig.Webconnect.defaults(),
                    new AppConfig.Weighting(300, -300, 1000, 1, 1,
                            java.util.Map.of("*", 0, "qq_private", 300, "qq_group", 0),
                            java.util.Map.of("qq_at_bot", 300, "qq_at_all", 0,
                                    "qq_at_other", 0, "qq_reply_to_bot", 0,
                                    "qq_self_name", 0, "qq_command", 0),
                            java.util.List.of()),
                    new AppConfig.Logging("INFO", tempDir.resolve("logs").toString()));
            app = Bma3App.start(config, Map.of(), tempDir);
            String mcpToken = Bma3Env.read(tempDir.resolve(".bma3env")).get(Bma3Env.MCP_TOKEN);

            oneBot.send("""
                    {"post_type":"message","message_type":"group","self_id":10001,
                     "group_id":955432692,"user_id":20002,"message_id":9002,
                     "time":1762700001,
                     "message":[
                       {"type":"at","data":{"qq":"10001"}},
                       {"type":"text","data":{"text":"欢迎回来？"}},
                       {"type":"reply","data":{"id":"8000"}},
                       {"type":"image","data":{"url":"https://multimedia.nt.qq.com.cn/download?rkey=SECRET"}}
                     ],
                     "sender":{"nickname":"LvtN"}}
                    """);

            long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (app.inboxService().panel().items().isEmpty()
                    && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            var panel = app.inboxService().panel();
            assertThat(panel.items()).hasSize(1);
            var item = panel.items().getFirst();
            assertThat(item.sourceLabel()).isEqualTo("QQ群 955432692");
            assertThat(item.priority()).isEqualTo(300);
            String line = item.entries().getLast().line();
            assertThat(line).contains("LvtN").contains("欢迎回来？")
                    .contains("[@10001]").contains("[引用 #8000]").contains("[图片]");
            assertThat(line).doesNotContain("multimedia.nt.qq.com.cn").doesNotContain("rkey");
        } finally {
            if (app != null) app.close();
            oneBot.stop();
        }
    }

    @Test
    void aMessageBelowDropLineIsDiscardedBeforeItIsStored() throws Exception {
        FakeOneBotServer oneBot = new FakeOneBotServer();
        oneBot.start();
        oneBot.awaitStarted(Duration.ofSeconds(3));
        Bma3App app = null;
        McpSyncClient mcp = null;
        try {
            AppConfig config = new AppConfig(
                    tempDir,
                    new AppConfig.Server("127.0.0.1", 0, "/mcp", "BMA3_TEST_TOKEN"),
                    new AppConfig.QqConnect(List.of(new AppConfig.Account(
                            "bot-1", "ws://127.0.0.1:" + oneBot.getPort(), "", true))),
                    new AppConfig.Inbox("bma3", 0),
                    AppConfig.Webconnect.defaults(),
                    new AppConfig.Weighting(300, -300, 1000, 30, 1,
                            Map.of("*", 0, "qq_group", -301, "qq_private", 300),
                            AppConfig.Weighting.defaultAttributes(),
                            java.util.List.of()),
                    new AppConfig.Logging("INFO", tempDir.resolve("logs").toString()));
            app = Bma3App.start(config, Map.of(), tempDir);
            String mcpToken = Bma3Env.read(tempDir.resolve(".bma3env")).get(Bma3Env.MCP_TOKEN);

            oneBot.send("""
                    {"post_type":"message","message_type":"group","self_id":10001,
                     "group_id":955432692,"user_id":20002,"message_id":9100,
                     "time":1762700010,
                     "message":[{"type":"text","data":{"text":"被丢弃的群消息"}}],
                     "sender":{"nickname":"Bob"}}
                    """);
            Thread.sleep(400L);

            assertThat(app.inboxService().panel().items()).isEmpty();

            HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                    .builder("http://127.0.0.1:" + app.mcpPort())
                    .endpoint("/mcp")
                    .resumableStreams(false)
                    .connectTimeout(Duration.ofSeconds(5))
                    .httpRequestCustomizer((request, method, uri, body, context) ->
                            request.header("Authorization", "Bearer " + mcpToken))
                    .build();
            mcp = McpClient.sync(transport).build();
            mcp.initialize();
            McpSchema.CallToolResult threads = mcp.callTool(new McpSchema.CallToolRequest(
                    "qq_thread_list", Map.of()));
            assertThat(mapper.readTree(text(threads)).path("threads"))
                    .as("低于 dropBelow 的消息连消息板都不该进")
                    .isEmpty();
        } finally {
            if (mcp != null) {
                mcp.closeGracefully();
            }
            if (app != null) {
                app.close();
            }
            oneBot.stop();
        }
    }

    private static McpSchema.CallToolResult callOk(McpSyncClient mcp, String name,
                                                   Map<String, Object> args) {
        McpSchema.CallToolResult result = mcp.callTool(new McpSchema.CallToolRequest(name, args));
        assertThat(result.isError()).as("%s: %s", name, text(result)).isFalse();
        return result;
    }

    private static final class FakeOfficialFactory implements OfficialQqAccountClientFactory {
        private final AtomicReference<OfficialQqAccountClientContext> context =
                new AtomicReference<>();

        @Override
        public OfficialQqAccountClient create(OfficialQqAccountClientContext value) {
            context.set(value);
            return new OfficialQqAccountClient() {
                private volatile boolean connected;

                @Override
                public String accountId() {
                    return value.config().accountId();
                }

                @Override
                public void start() {
                    connected = true;
                }

                @Override
                public OfficialQqAccountRuntimeStatus status() {
                    return new OfficialQqAccountRuntimeStatus(
                            connected ? OfficialQqAccountState.READY
                                    : OfficialQqAccountState.STOPPED,
                            connected, false, Instant.now(), null, null, null, 0,
                            OfficialQqAccountErrorKind.NONE, "", "", "");
                }

                @Override
                public void close() {
                    connected = false;
                }
            };
        }

        OfficialQqAccountClientContext context() {
            return java.util.Objects.requireNonNull(context.get(), "official factory not started");
        }
    }

    private static String text(McpSchema.CallToolResult result) {
        return result.content().stream()
                .filter(McpSchema.TextContent.class::isInstance)
                .map(McpSchema.TextContent.class::cast)
                .map(McpSchema.TextContent::text)
                .findFirst()
                .orElse("");
    }

    private static final class FakeOneBotServer extends WebSocketServer {

        private final CountDownLatch started = new CountDownLatch(1);
        private final AtomicReference<WebSocket> client = new AtomicReference<>();

        FakeOneBotServer() {
            super(new InetSocketAddress("127.0.0.1", 0));
        }

        @Override
        public void onOpen(WebSocket connection, ClientHandshake handshake) {
            client.set(connection);
        }

        @Override
        public void onClose(WebSocket connection, int code, String reason, boolean remote) {
            client.compareAndSet(connection, null);
        }

        @Override
        public void onMessage(WebSocket connection, String message) {
            if (message.contains("\"action\":\"send_private_msg\"")) {
                connection.send("""
                        {"status":"ok","retcode":0,"data":{"message_id":777},"echo":"%s"}
                        """.formatted(echo(message)));
            }
        }

        @Override
        public void onError(WebSocket connection, Exception exception) {
        }

        @Override
        public void onStart() {
            started.countDown();
        }

        void awaitStarted(Duration timeout) throws InterruptedException {
            assertThat(started.await(timeout.toMillis(), TimeUnit.MILLISECONDS)).isTrue();
        }

        void send(String event) {
            WebSocket target = client.get();
            if (target == null) {
                throw new IllegalStateException("fake OneBot 尚未连接");
            }
            target.send(event);
        }

        private static String echo(String message) {
            int start = message.indexOf("\"echo\":\"") + "\"echo\":\"".length();
            int end = message.indexOf('"', start);
            return message.substring(start, end);
        }
    }
}
