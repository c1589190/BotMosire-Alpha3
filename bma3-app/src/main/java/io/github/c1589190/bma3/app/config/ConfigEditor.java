package io.github.c1589190.bma3.app.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.github.c1589190.bma3.core.config.ConfigException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/**
 * Path-level editor for {@code config/app.yaml}.
 *
 * <p>Two rules keep this safe without a whitelist (the operator asked for unrestricted edits):</p>
 * <ol>
 *   <li><b>Validate before touching the real file.</b> The patched YAML is parsed and validated
 *       through {@link ConfigLoader} before replacing the file.</li>
 *   <li><b>Atomic replace.</b> The validated bytes are written next to the target and moved with
 *       {@code ATOMIC_MOVE}, so {@link ConfigWatcher} never observes a half-written file.</li>
 * </ol>
 *
 * <p>Note that a successful write only means "the file is valid". Whether the running process
 * actually adopted it is decided by the watcher; callers poll the effective snapshot for that.</p>
 */
public final class ConfigEditor {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    private ConfigEditor() {
    }

    public record Result(AppConfig config, String serialized) {
    }

    public static synchronized Result patch(Path root, Map<String, String> env,
                                            Map<String, Object> patch, List<String> unset) {
        Path file = ConfigLoader.configFile(root);
        String original = readFile(file);
        ObjectNode tree = readTree(original);
        JsonNode previousWeighting = tree.path("weighting").deepCopy();
        if (original.contains("${ENV:")) {
            try {
                previousWeighting = ConfigLoader.readYaml(original, env).path("weighting");
            } catch (ConfigException ignored) {
                // An invalid original may be the very reason for the patch.
            }
        }
        if (patch != null) {
            patch.forEach((path, value) -> apply(tree, path, value));
        }
        if (unset != null) {
            unset.forEach(path -> remove(tree, path));
        }
        String serialized;
        try {
            serialized = YAML.writerWithDefaultPrettyPrinter().writeValueAsString(tree);
        } catch (Exception failure) {
            throw new ConfigException("config", "序列化失败");
        }
        JsonNode candidate = ConfigLoader.readYaml(serialized, env);
        validateWeightingEdits(previousWeighting, candidate.path("weighting"));
        AppConfig config = ConfigLoader.validateParsed(candidate);
        write(file, serialized);
        return new Result(config, serialized);
    }

    private static String readFile(Path file) {
        try {
            return Files.exists(file) ? Files.readString(file) : "";
        } catch (IOException failure) {
            throw new ConfigException("config", ConfigLoader.safeIoMessage(failure));
        }
    }

    private static ObjectNode readTree(String raw) {
        if (raw.isBlank()) {
            return YAML.createObjectNode();
        }
        try {
            JsonNode node = YAML.readTree(raw);
            if (node == null || !node.isObject()) {
                throw new ConfigException("config", "配置文件根节点必须是映射");
            }
            return (ObjectNode) node;
        } catch (IOException failure) {
            throw new ConfigException("config", ConfigLoader.safeIoMessage(failure));
        }
    }

    private static void validateWeightingEdits(JsonNode previous, JsonNode candidate) {
        if (candidate.equals(previous) || candidate.isMissingNode() || candidate.isNull()) {
            return;
        }
        if (!candidate.isObject()) {
            throw new ConfigException("weighting", "必须是映射");
        }
        validateWeightTable(previous, candidate, "sourcePriority");
        validateWeightTable(previous, candidate, "attributes");
    }

    private static void validateWeightTable(JsonNode previous, JsonNode candidate, String table) {
        JsonNode oldTable = previous.path(table);
        JsonNode newTable = candidate.path(table);
        if (newTable.equals(oldTable) || newTable.isMissingNode() || newTable.isNull()) {
            return;
        }
        String field = "weighting." + table;
        if (!newTable.isObject()) {
            throw new ConfigException(field, "必须是映射");
        }
        for (var entry : newTable.properties()) {
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            if (value.equals(oldTable.get(key))) {
                continue;
            }
            if ("sourcePriority".equals(table)) {
                var misplaced = ConfigLoader.misplacedSourcePriorityKey(key);
                if (misplaced != null) {
                    throw new ConfigException(List.of(misplaced));
                }
            }
            if (key.isBlank() || !value.isIntegralNumber() || !value.canConvertToInt()
                    || value.intValue() < -1000 || value.intValue() > 1000) {
                throw new ConfigException(field, "键须非空，权重必须是 -1000..1000 的整数");
            }
        }
    }

    private static void write(Path file, String serialized) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temp = Files.createTempFile(parent, "app", ".yaml.tmp");
            Files.writeString(temp, serialized);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException failure) {
            throw new ConfigException("config", "写入失败: " + failure.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private static void apply(ObjectNode tree, String path, Object value) {
        String[] tokens = tokens(path);
        ObjectNode node = tree;
        for (int index = 0; index < tokens.length - 1; index++) {
            JsonNode child = node.get(tokens[index]);
            if (child == null || !child.isObject()) {
                child = node.putObject(tokens[index]);
            }
            node = (ObjectNode) child;
        }
        String leaf = tokens[tokens.length - 1];
        if (value == null) {
            node.remove(leaf);
        } else if (value instanceof Integer || value instanceof Long) {
            node.put(leaf, ((Number) value).longValue());
        } else if (value instanceof Number number) {
            node.put(leaf, number.doubleValue());
        } else if (value instanceof Boolean bool) {
            node.put(leaf, bool);
        } else if (value instanceof Map<?, ?> || value instanceof java.util.List<?>) {
            // 结构化值（weighting.rules 之类）必须落成 YAML 结构，不能 String.valueOf 成一行
            node.set(leaf, YAML.valueToTree(value));
        } else if (value instanceof JsonNode json) {
            node.set(leaf, json);
        } else {
            node.put(leaf, String.valueOf(value));
        }
    }

    private static void remove(ObjectNode tree, String path) {
        String[] tokens = tokens(path);
        ObjectNode node = tree;
        for (int index = 0; index < tokens.length - 1; index++) {
            JsonNode child = node.get(tokens[index]);
            if (child == null || !child.isObject()) {
                return;
            }
            node = (ObjectNode) child;
        }
        node.remove(tokens[tokens.length - 1]);
    }

    private static String[] tokens(String path) {
        if (path == null || path.isBlank()) {
            throw new ConfigException("config", "patch 路径不能为空");
        }
        String[] tokens = path.split("\\.");
        for (String token : tokens) {
            if (token.isBlank()) {
                throw new ConfigException("config", "patch 路径含空段: " + path);
            }
        }
        return tokens;
    }
}
