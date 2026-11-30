package io.github.c1589190.bma3.app.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.c1589190.agentmosire.agentlib.permission.AccessToken;
import io.github.c1589190.agentmosire.agentlib.permission.AgentIdentity;
import io.github.c1589190.agentmosire.agentlib.permission.AgentPermissionSet;
import io.github.c1589190.agentmosire.agentlib.tool.ToolContext;
import io.github.c1589190.agentmosire.agentlib.tool.ToolResult;
import io.github.c1589190.bma3.app.config.AppConfig;
import io.github.c1589190.bma3.app.config.ConfigLoader;
import io.github.c1589190.bma3.app.config.ConfigWatcher;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code set_config} is the single write path for scores: it validates before touching the live
 * file, then the watcher hot-reloads it. The two assertions that matter are "a valid patch takes
 * effect in the running process" and "an invalid patch changes nothing on disk".
 */
class SetConfigToolTest {

    @TempDir
    Path root;

    private static ToolContext call(Map<String, Object> arguments) {
        return new ToolContext(AccessToken.DEFAULT,
                AgentPermissionSet.unrestricted(AccessToken.DEFAULT),
                Map.of(), arguments, AgentIdentity.external());
    }

    private void writeConfig() throws Exception {
        Path configDir = root.resolve("config");
        Files.createDirectories(configDir);
        Files.writeString(configDir.resolve("app.yaml"), """
                dataDir: %s
                server:
                  tokenEnv: BMA3_TEST_TOKEN
                inbox:
                  display:
                    maxMessagesPerItem: 6
                weighting:
                  immediateThreshold: 300
                  sourcePriority:
                    "*": 0
                    qq_private: 300
                    qq_group: 200
                """.formatted(root.resolve("data")));
    }

    @Test
    void aValidPatchIsPersistedAndHotReloaded() throws Exception {
        writeConfig();
        Map<String, String> env = Map.of("BMA3_TEST_TOKEN", "token");
        AtomicReference<AppConfig> effective = new AtomicReference<>(ConfigLoader.load(root, env));
        try (ConfigWatcher watcher = ConfigWatcher.watch(root, env, effective::set)) {
            SetConfigTool tool = new SetConfigTool(new ConfigToolContext(root, env, effective::get));

            ToolResult result = tool.execute(call(Map.of(
                    "patch", Map.of("weighting.sourcePriority.qq_group", 150))));

            assertThat(result.success()).as(result.message()).isTrue();
            assertThat(effective.get().weighting().sourcePriority()).containsEntry("qq_group", 150);
            assertThat(Files.readString(root.resolve("config/app.yaml")))
                    .contains("qq_group: 150");
        }
    }

    @Test
    void normalDelayCanBeHotReloadedUpToTwentyFourHours() throws Exception {
        writeConfig();
        Map<String, String> env = Map.of("BMA3_TEST_TOKEN", "token");
        Path file = root.resolve("config/app.yaml");
        AtomicReference<AppConfig> effective = new AtomicReference<>(ConfigLoader.load(root, env));
        try (ConfigWatcher watcher = ConfigWatcher.watch(root, env, effective::set)) {
            SetConfigTool tool = new SetConfigTool(new ConfigToolContext(root, env, effective::get));
            for (int delay : new int[]{1800, 86_400}) {
                ToolResult result = tool.execute(call(Map.of(
                        "patch", Map.of("weighting.normalDelaySeconds", delay))));
                assertThat(result.success()).as(result.message()).isTrue();
                assertThat(new ObjectMapper().readTree(result.message()).path("reloaded")
                        .asBoolean()).isTrue();
                assertThat(effective.get().weighting().normalDelaySeconds()).isEqualTo(delay);
                assertThat(ConfigLoader.load(root, env).weighting().normalDelaySeconds())
                        .isEqualTo(delay);
            }

            String valid = Files.readString(file);
            ToolResult rejected = tool.execute(call(Map.of(
                    "patch", Map.of("weighting.normalDelaySeconds", 86_401))));
            assertThat(rejected.success()).isFalse();
            assertThat(rejected.code()).isEqualTo("CONFIG_INVALID");
            assertThat(Files.readString(file)).isEqualTo(valid);
            assertThat(effective.get().weighting().normalDelaySeconds()).isEqualTo(86_400);
        }
    }

    @Test
    void getConfigExposesOfficialSafeViewWithoutSecretValues() throws Exception {
        Path configDir = root.resolve("config");
        Files.createDirectories(configDir);
        Files.writeString(configDir.resolve("app.yaml"), """
                qqofficial:
                  accounts:
                    - accountId: official-main
                      appId: "synthetic-app-id-main"
                      appSecretEnv: BMA3_QQ_OFFICIAL_APP_SECRET
                      enabled: true
                      shard: [0, 1]
                    - accountId: official-disabled
                      appId: "synthetic-app-id-disabled"
                      appSecretFile: /run/secrets/synthetic-official.secret
                      enabled: false
                      shard: [0, 1]
                  transport: websocket
                  reconnect:
                    initialMs: 1500
                    maxMs: 120000
                    jitter: false
                  http:
                    connectTimeoutSeconds: 7
                    requestTimeoutSeconds: 25
                  matching:
                    mode: loose
                    strictTimeToleranceSeconds: 12
                """);
        String sentinelSecret = "phase1-get-config-secret-sentinel-6d82";
        Map<String, String> env = Map.of(
                "BMA3_QQ_OFFICIAL_APP_SECRET", sentinelSecret);
        AppConfig config = ConfigLoader.load(root, env);
        GetConfigTool tool = new GetConfigTool(new ConfigToolContext(root, env, () -> config));

        ToolResult result = tool.execute(call(Map.of()));

        assertThat(result.success()).as(result.message()).isTrue();
        JsonNode official = new ObjectMapper().readTree(result.message()).path("qqofficial");
        assertThat(official.path("transport").asText()).isEqualTo("websocket");
        assertThat(official.path("accounts").size()).isEqualTo(2);
        JsonNode enabled = official.path("accounts").get(0);
        assertThat(enabled.path("accountId").asText()).isEqualTo("official-main");
        assertThat(enabled.path("appId").asText()).isEqualTo("synthetic-app-id-main");
        assertThat(enabled.path("enabled").asBoolean()).isTrue();
        assertThat(enabled.path("shard").toString()).isEqualTo("[0,1]");
        assertThat(enabled.path("appSecretEnv").asText())
                .isEqualTo("BMA3_QQ_OFFICIAL_APP_SECRET");
        assertThat(enabled.path("appSecretFile").asText()).isEmpty();
        JsonNode disabled = official.path("accounts").get(1);
        assertThat(disabled.path("accountId").asText()).isEqualTo("official-disabled");
        assertThat(disabled.path("enabled").asBoolean()).isFalse();
        assertThat(disabled.path("appSecretEnv").asText()).isEmpty();
        assertThat(disabled.path("appSecretFile").asText())
                .isEqualTo("/run/secrets/synthetic-official.secret");
        assertThat(official.path("reconnect").path("initialMs").asInt()).isEqualTo(1500);
        assertThat(official.path("reconnect").path("jitter").asBoolean()).isFalse();
        assertThat(official.path("http").path("requestTimeoutSeconds").asInt()).isEqualTo(25);
        assertThat(official.path("matching").path("mode").asText()).isEqualTo("loose");
        assertThat(official.path("matching").path("strictTimeToleranceSeconds").asInt())
                .isEqualTo(12);
        assertThat(result.message())
                .doesNotContain(sentinelSecret)
                .doesNotContain("phase1-get-config-secret-sentinel");
    }

    @Test
    void anInvalidPatchNeverReachesTheFile() throws Exception {
        writeConfig();
        Map<String, String> env = Map.of("BMA3_TEST_TOKEN", "token");
        AtomicReference<AppConfig> effective = new AtomicReference<>(ConfigLoader.load(root, env));
        String before = Files.readString(root.resolve("config/app.yaml"));
        try (ConfigWatcher watcher = ConfigWatcher.watch(root, env, effective::set)) {
            SetConfigTool tool = new SetConfigTool(new ConfigToolContext(root, env, effective::get));

            ToolResult result = tool.execute(call(Map.of(
                    "patch", Map.of("inbox.display.maxMessagesPerItem", 0))));

            assertThat(result.success()).isFalse();
            assertThat(result.code()).isEqualTo("CONFIG_INVALID");
            assertThat(Files.readString(root.resolve("config/app.yaml"))).isEqualTo(before);
            assertThat(effective.get().inbox().display().maxMessagesPerItem()).isEqualTo(6);
        }
    }

    @Test
    void misplacedAttributesAreRejectedBeforeReplacingTheFile() throws Exception {
        writeConfig();
        Path file = root.resolve("config/app.yaml");
        String before = Files.readString(file);
        String person = "qq_person_id/10101";
        List<Map<String, Object>> patches = List.of(
                Map.of("weighting.sourcePriority." + person, 50, "inbox.display.maxMessagesPerItem", 7),
                Map.of("weighting.sourcePriority.qq_person_id", 50),
                Map.of("weighting.sourcePriority", Map.of("qq_at_bot", 100)),
                Map.of("weighting.sourcePriority", Map.of("${ENV:TEST_WEIGHT_KEY}", 50)));
        Map<String, String> env = Map.of("TEST_WEIGHT_KEY", person);
        AppConfig config = ConfigLoader.load(root, env);
        var tool = new SetConfigTool(new ConfigToolContext(root, env, () -> config));
        for (Map<String, Object> patch : patches) {
            ToolResult result = tool.execute(call(Map.of("patch", patch)));
            assertThat(result.success()).as("%s", patch).isFalse();
            assertThat(result.code()).isEqualTo("CONFIG_INVALID");
            assertThat(result.message()).contains("weighting.sourcePriority.", "weighting.attributes.");
            assertThat(Files.readString(file)).isEqualTo(before);
        }
    }

    @Test
    void weightEditsRejectTypesAndValuesThatWouldOtherwiseBeCoerced() throws Exception {
        writeConfig();
        Path file = root.resolve("config/app.yaml");
        String before = Files.readString(file);
        AppConfig config = ConfigLoader.load(root);
        var tool = new SetConfigTool(new ConfigToolContext(root, Map.of(), () -> config));
        String field = "weighting.attributes.qq_at_all";
        List<Map<String, Object>> patches = List.of(
                Map.of(field, "20"), Map.of(field, true), Map.of(field, 20.5),
                Map.of(field, 1001), Map.of(field, 4294967297L), Map.of(field, Map.of("value", 20)),
                Map.of("weighting.attributes", List.of(20)), Map.of("weighting", false));
        for (Map<String, Object> patch : patches) {
            ToolResult result = tool.execute(call(Map.of("patch", patch)));
            assertThat(result.success()).as("%s", patch).isFalse();
            assertThat(result.code()).isEqualTo("CONFIG_INVALID");
            assertThat(result.message()).contains("weighting");
            assertThat(Files.readString(file)).isEqualTo(before);
        }
    }

    @Test
    void legacyWeightsAreReadableAndCanBeMigratedInOneEdit() throws Exception {
        writeConfig();
        Path file = root.resolve("config/app.yaml");
        Files.writeString(file, "    qq_person_id/10101: 50\n    qq_group/20202: \"280\"\n",
                StandardOpenOption.APPEND);
        var effective = new AtomicReference<>(ConfigLoader.load(root));
        var context = new ConfigToolContext(root, Map.of(), effective::get);
        var reader = new GetConfigTool(context);
        var writer = new SetConfigTool(context);
        var mapper = new ObjectMapper();
        var before = mapper.readTree(reader.execute(call(Map.of())).message()).path("weighting");
        assertThat(before.path("warnings").get(0).path("field").asText())
                .isEqualTo("weighting.sourcePriority.qq_person_id/10101");
        assertThat(before.path("sourcePriority").path("qq_group/20202").asInt()).isEqualTo(280);

        try (var watcher = ConfigWatcher.watch(root, Map.of(), effective::set)) {
            ToolResult unrelated = writer.execute(call(Map.of(
                    "patch", Map.of("inbox.display.maxMessagesPerItem", 7))));
            assertThat(unrelated.success()).as(unrelated.message()).isTrue();
            assertThat(mapper.readTree(unrelated.message()).path("reloaded").asBoolean()).isTrue();
            assertThat(effective.get().inbox().display().maxMessagesPerItem()).isEqualTo(7);

            ToolResult migrated = writer.execute(call(Map.of(
                    "patch", Map.of("weighting.attributes.qq_person_id/10101", 50),
                    "unset", List.of("weighting.sourcePriority.qq_person_id/10101"))));
            assertThat(migrated.success()).as(migrated.message()).isTrue();
            assertThat(mapper.readTree(migrated.message()).path("reloaded").asBoolean()).isTrue();
            assertThat(effective.get().weighting().attributes()).containsEntry("qq_person_id/10101", 50);
            assertThat(effective.get().weighting().sourcePriority())
                    .doesNotContainKey("qq_person_id/10101").containsEntry("qq_group/20202", 280);
            var after = mapper.readTree(reader.execute(call(Map.of())).message()).path("weighting");
            assertThat(after.path("warnings")).isEmpty();
        }
    }

    @Test
    void unsetRemovesARuleEntirely() throws Exception {
        writeConfig();
        Map<String, String> env = Map.of("BMA3_TEST_TOKEN", "token");
        AtomicReference<AppConfig> effective = new AtomicReference<>(ConfigLoader.load(root, env));
        try (ConfigWatcher watcher = ConfigWatcher.watch(root, env, effective::set)) {
            SetConfigTool tool = new SetConfigTool(new ConfigToolContext(root, env, effective::get));

            ToolResult result = tool.execute(call(Map.of(
                    "unset", java.util.List.of("weighting.sourcePriority.qq_group"))));

            assertThat(result.success()).as(result.message()).isTrue();
            assertThat(effective.get().weighting().sourcePriority()).doesNotContainKey("qq_group");
        }
    }
}
