package io.github.c1589190.bma3.inbox.tools;

import io.github.c1589190.agentmosire.agentlib.tool.AgentTool;
import io.github.c1589190.agentmosire.agentlib.tool.ToolContext;
import io.github.c1589190.agentmosire.agentlib.tool.ToolResult;
import io.github.c1589190.bma3.inbox.core.InboxService;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Acks inbox items. Each item is acked independently; the global cursor is only an observation.
 *
 * <p>Three addressing modes, because they serve different call sites:</p>
 * <ul>
 *   <li>{@code itemIds} — exact, survives reordering;</li>
 *   <li>{@code indices} / {@code rangeFrom+rangeTo} — the 1-based positions in the panel the
 *       caller just read (pair with {@code revision} so a stale index cannot ack the wrong item);</li>
 *   <li>an empty request — manual acknowledgement of all unacked items.</li>
 * </ul>
 */
public final class InboxAckTool implements AgentTool {

    private static final Set<String> FIELDS = Set.of(
            "itemIds", "indices", "rangeFrom", "rangeTo", "revision");

    private final InboxService service;

    public InboxAckTool(InboxService service) {
        this.service = service;
    }

    @Override
    public String name() {
        return "inbox_ack";
    }

    @Override
    public String description() {
        return "手工确认 inbox 条目。DSH 自动注入的面板由插件负责确认。"
                + "itemIds[] 按 ID 确认，indices[] 或 rangeFrom/rangeTo 按 1-based 序号确认。"
                + "revision 用于校验所选条目，须与选择器一起传。"
                + "空参数会确认所有未确认条目，包括面板窗口外的条目。";
    }

    @Override
    public Map<String, Object> jsonSchema() {
        return Map.of("type", "object", "additionalProperties", false, "properties", Map.of(
                "itemIds", Map.of("type", "array", "minItems", 1, "uniqueItems", true,
                        "items", Map.of("type", "string")),
                "indices", Map.of("type", "array", "minItems", 1, "items", Map.of("type", "integer",
                        "minimum", 1)),
                "rangeFrom", Map.of("type", "integer", "minimum", 1),
                "rangeTo", Map.of("type", "integer", "minimum", 1),
                "revision", Map.of("type", "integer", "minimum", 0,
                        "description", "与 itemIds 或序号一起传，用于核验读取时的面板版本")));
    }

    @Override
    public ToolResult execute(ToolContext context) {
        Map<String, Object> args = context.arguments();
        try {
            if (args.isEmpty()) {
                return InboxTools.json(service.ackPanel());
            }
            if (!FIELDS.containsAll(args.keySet())) {
                return ToolResult.error("INVALID_ARGUMENT", "ACK 请求包含未知字段");
            }
            Long revision = nonNegativeInteger(args.get("revision"));
            if (args.containsKey("revision") && revision == null) {
                return ToolResult.error("INVALID_ARGUMENT", "revision 必须是 long 范围内的非负整数");
            }
            boolean hasIndices = args.containsKey("indices");
            boolean hasRange = args.containsKey("rangeFrom") || args.containsKey("rangeTo");
            if (args.containsKey("itemIds")) {
                Set<String> itemIds = strictItemIds(args.get("itemIds"));
                if (itemIds == null) {
                    return ToolResult.error("INVALID_ARGUMENT",
                            "itemIds 必须是非空、无重复的非空字符串数组");
                }
                if (hasIndices || hasRange) {
                    return ToolResult.error("INVALID_ARGUMENT", "itemIds 与序号选择器只能使用一种");
                }
                return InboxTools.json(service.ackItems(itemIds, revision));
            }
            if (!hasIndices && !hasRange) {
                return ToolResult.error("INVALID_ARGUMENT",
                        "仅凭 revision 无法确定要确认的条目。请提供 itemIds 或序号选择器。");
            }
            List<Integer> indices = hasIndices ? strictIndices(args.get("indices")) : List.of();
            if (indices == null) {
                return ToolResult.error("INVALID_ARGUMENT", "indices 必须是非空正整数数组");
            }
            Integer from = positiveIndex(args.get("rangeFrom"));
            Integer to = positiveIndex(args.get("rangeTo"));
            if ((args.containsKey("rangeFrom") && from == null)
                    || (args.containsKey("rangeTo") && to == null)) {
                return ToolResult.error("INVALID_ARGUMENT", "rangeFrom 和 rangeTo 必须是正整数");
            }
            if (from != null && to != null && to < from) {
                return ToolResult.error("INVALID_ARGUMENT", "rangeTo 不能小于 rangeFrom");
            }
            return InboxTools.json(service.ackIndices(indices, from, to, revision));
        } catch (IllegalArgumentException failure) {
            return ToolResult.error("ACK_REJECTED", failure.getMessage());
        }
    }

    /**
     * Strict parse of an explicitly supplied {@code itemIds}. {@code null} means the value is
     * malformed (not a list, empty, or containing a non-string/blank element); the caller must
     * reject it rather than fall through to another addressing mode.
     *
     * <p>Package-private so this contract — including an explicit {@code null} value, which the
     * tool-context boundary cannot carry — is directly unit-tested.</p>
     */
    static Set<String> strictItemIds(Object raw) {
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        Set<String> values = new LinkedHashSet<>();
        for (Object value : list) {
            if (!(value instanceof String text) || text.isBlank() || !values.add(text)) {
                return null;
            }
        }
        return values;
    }

    private static List<Integer> strictIndices(Object raw) {
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        List<Integer> values = new ArrayList<>();
        for (Object value : list) {
            Integer index = positiveIndex(value);
            if (index == null) {
                return null;
            }
            values.add(index);
        }
        return values;
    }

    private static Integer positiveIndex(Object raw) {
        Long value = nonNegativeInteger(raw);
        return value == null || value == 0 || value > Integer.MAX_VALUE ? null : value.intValue();
    }

    private static Long nonNegativeInteger(Object raw) {
        Long value = switch (raw) {
            case Byte number -> number.longValue();
            case Short number -> number.longValue();
            case Integer number -> number.longValue();
            case Long number -> number;
            case BigInteger number when number.signum() >= 0 && number.bitLength() <= 63 ->
                    number.longValue();
            case null, default -> null;
        };
        return value == null || value < 0 ? null : value;
    }
}
