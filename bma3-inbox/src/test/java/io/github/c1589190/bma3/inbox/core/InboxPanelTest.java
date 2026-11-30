package io.github.c1589190.bma3.inbox.core;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.c1589190.bma3.core.source.SourceView;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InboxPanelTest {

    @TempDir
    Path tempDir;

    private static InboxService service(SqliteInboxStore store, int maxMessages, int maxItems) {
        return service(store, maxMessages, maxItems, "auto", 200, 8);
    }

    private static InboxService service(SqliteInboxStore store, int maxMessages, int maxItems,
                                        String mode, int summaryMaxChars, int summaryAbove) {
        return new InboxService(store,
                new DeliveryPolicy(200, Duration.ofSeconds(1), Duration.ofSeconds(30)),
                "bma3", () -> new InboxRuntime(maxMessages, maxItems, true, -1000, 30, 5000,
                        1200, 60, Integer.MIN_VALUE, 1800, 200, mode, summaryMaxChars,
                        summaryAbove, InboxWaitPolicy.defaults()));
    }

    @Test
    void keepsOnlyTheMostRecentWindowButCountsEverything() {
        Instant t0 = Instant.parse("2026-11-10T00:00:00Z");
        try (SqliteInboxStore store = new SqliteInboxStore(tempDir.resolve("inbox.db"))) {
            InboxService service = service(store, 6, 6);
            SourceView source = SourceView.of("qq_group/bot-1/955432692", "QQ群 955432692");
            for (int i = 1; i <= 50; i++) {
                service.appendOrMerge(AppendItem.of(source,
                        new InboxEntry(i, t0.plusSeconds(i), "LvtN", "line-" + i,
                                i == 50 ? List.of("[@3924945183]", "[引用 #49 Bob]", "[图片]")
                                        : List.of()),
                        300, t0.plusSeconds(i)));
            }
            InboxItem item = store.activeForSource(source.raw()).orElseThrow();
            assertThat(item.entries()).hasSize(6);
            assertThat(item.totalMessages()).isEqualTo(50);
            assertThat(item.summary().lines()).hasSize(6);
            assertThat(item.summary()).doesNotContain("line-1\n");

            InboxPanel panel = service.panel();
            assertThat(panel.items()).hasSize(1);
            assertThat(panel.items().getFirst().sourceLabel()).isEqualTo("QQ群 955432692");
            assertThat(panel.items().getFirst().omittedMessages()).isEqualTo(44);
            String lastLine = panel.items().getFirst().entries().getLast().line();
            assertThat(lastLine).contains("LvtN").contains("[@3924945183]")
                    .contains("[引用 #49 Bob]").contains("[图片]");
            assertThat(lastLine).doesNotContain("multimedia.nt.qq.com.cn");
        }
    }

    @Test
    void aFoldedMentionKeepsItsBoardReferenceAcrossRestart() throws Exception {
        Path database = tempDir.resolve("mentions.db");
        SourceView source = SourceView.of("qq_thread/fixture", "group");
        String rawSource = "qq_group/bot-a/123";
        Instant now = Instant.now();
        InboxEntry mention = new InboxEntry(1, now, "sender", "direct mention", List.of())
                .withMentionSource(rawSource);
        AppendItem first = AppendItem.projected(source, mention, 300, now, "primary",
                java.util.Map.of());
        try (SqliteInboxStore store = new SqliteInboxStore(database)) {
            InboxService inbox = service(store, 6, 6);
            inbox.appendProjectedOnce("first", first);
            inbox.appendProjectedOnce("first", first);
            inbox.appendProjected(AppendItem.projected(source, mention, 300,
                    now, "secondary", java.util.Map.of()));
            assertThat(inbox.panel().items().getFirst().attention()).isNull();
            for (int seq = 2; seq <= 420; seq++) {
                InboxEntry entry = new InboxEntry(seq, now, "sender", "ordinary", List.of());
                inbox.appendProjected(AppendItem.projected(source, entry, 200, now,
                        "primary", java.util.Map.of()));
            }
        }
        try (SqliteInboxStore store = new SqliteInboxStore(database)) {
            InboxService inbox = service(store, 6, 6);
            PanelItem item = inbox.panel().items().getFirst();
            assertThat(item.totalMessages()).isEqualTo(420);
            assertThat(item.entries()).extracting(InboxEntry::localSeq)
                    .containsExactly(415L, 416L, 417L, 418L, 419L, 420L);
            assertThat(item.omittedMessages()).isEqualTo(414);
            assertThat(item.attention()).isEqualTo(new InboxAttention(1, rawSource, 1));
            InboxPanel pushed = inbox.awaitPush(0, Duration.ofSeconds(2));
            assertThat(pushed.items().getFirst().attention()).isEqualTo(item.attention());
            assertThat(inbox.ackItemsGuarded(java.util.Set.of(item.id()), pushed.revision(),
                    pushed.inboxIdentity()).complete()).isTrue();
            assertThat(inbox.item(item.id()).attention()).isEqualTo(item.attention());
        }
    }

    @Test
    void limitsPanelItemsAndSortsByPriority() {
        Instant t0 = Instant.parse("2026-11-10T00:00:00Z");
        try (SqliteInboxStore store = new SqliteInboxStore(tempDir.resolve("inbox.db"))) {
            InboxService service = service(store, 6, 4);
            for (int i = 0; i < 8; i++) {
                SourceView source = SourceView.of("bilibili/" + (100 + i), "B站 " + (100 + i));
                service.appendOrMerge(AppendItem.of(source,
                        new InboxEntry(i, t0.plusSeconds(i), "user", "post-" + i,
                                List.of("[图片]")),
                        100 + i * 10, t0.plusSeconds(i)));
            }
            InboxPanel panel = service.panel();
            assertThat(panel.items()).hasSize(4);
            assertThat(panel.totalItems()).isEqualTo(8);
            assertThat(panel.omittedItems()).isEqualTo(4);
            assertThat(panel.items()).extracting(PanelItem::priority)
                    .containsExactly(170, 160, 150, 140);
            assertThat(panel.items().getFirst().sourceLabel()).startsWith("B站 ");
        }
    }

    @Test
    void ackingAnOlderRevisionDoesNotConsumeANewerItem() {
        Instant t0 = Instant.parse("2026-11-10T00:00:00Z");
        try (SqliteInboxStore store = new SqliteInboxStore(tempDir.resolve("target-ack.db"))) {
            InboxService service = service(store, 6, 6);
            SourceView first = SourceView.of("qq_group/bot-1/1", "QQ群 1");
            service.appendOrMerge(AppendItem.of(first,
                    new InboxEntry(1, t0, "u", "first", List.of()), 300, t0));
            InboxPanel pushed = service.awaitPush(service.pushRevision(), Duration.ofSeconds(2));
            assertThat(pushed).isNotNull();
            long seen = pushed.revision();

            SourceView second = SourceView.of("qq_group/bot-1/2", "QQ群 2");
            service.appendOrMerge(AppendItem.of(second,
                    new InboxEntry(2, t0.plusSeconds(1), "u", "second", List.of()),
                    300, t0.plusSeconds(1)));

            InboxAck ack = service.ackPanel(seen);
            assertThat(ack.ackedRevision()).isEqualTo(seen);
            assertThat(service.panel().items()).hasSize(1);
            assertThat(service.panel().items().getFirst().source()).isEqualTo(second.raw());
        }
    }

    @Test
    void summaryModeKeepsOnlyTheNewestEntryAndPreservesExpansion() {
        Instant t0 = Instant.parse("2026-11-10T00:00:00Z");
        try (SqliteInboxStore store = new SqliteInboxStore(tempDir.resolve("summary.db"))) {
            InboxService service = service(store, 6, 6, "summary", 200, 8);
            SourceView source = SourceView.of("qq_group/bot-1/1", "QQ群 1");
            for (int i = 1; i <= 6; i++) {
                service.appendOrMerge(AppendItem.of(source,
                        new InboxEntry(i, t0.plusSeconds(i), "u", "m" + i, List.of()),
                        300, t0.plusSeconds(i)));
            }

            PanelItem panelItem = service.panel().items().getFirst();
            assertThat(panelItem.entries()).hasSize(1);
            assertThat(panelItem.entries().getFirst().text()).isEqualTo("m6");
            assertThat(panelItem.omittedMessages()).isEqualTo(5);
            assertThat(panelItem.entries().getFirst().line()).isNotBlank();

            String itemId = service.items().getFirst().id();
            assertThat(service.items().getFirst().entries()).hasSize(6);
            assertThat(service.item(itemId).entries()).hasSize(6);
        }
    }

    @Test
    void autoModeSwitchesToSummaryAboveThresholdAndHonorsHotReload() {
        Instant t0 = Instant.parse("2026-11-10T00:00:00Z");
        try (SqliteInboxStore store = new SqliteInboxStore(tempDir.resolve("auto.db"))) {
            java.util.concurrent.atomic.AtomicReference<String> mode =
                    new java.util.concurrent.atomic.AtomicReference<>("auto");
            InboxService service = new InboxService(store,
                    new DeliveryPolicy(200, Duration.ofSeconds(1), Duration.ofSeconds(30)),
                    "bma3", () -> new InboxRuntime(6, 6, true, -1000, 30, 5000, 1200, 60,
                            Integer.MIN_VALUE, 1800, 200, mode.get(), 200, 2,
                            InboxWaitPolicy.defaults()));
            SourceView first = SourceView.of("bma3_task/one", "任务 1");
            for (int i = 0; i < 3; i++) {
                service.appendOrMerge(AppendItem.of(first,
                        new InboxEntry(i, t0.plusSeconds(i), "u", "m" + i, List.of()),
                        300, t0.plusSeconds(i)));
            }
            for (int i = 0; i < 2; i++) {
                SourceView other = SourceView.of("bma3_task/" + (i + 2), "任务 " + (i + 2));
                service.appendOrMerge(AppendItem.of(other,
                        new InboxEntry(i, t0.plusSeconds(10 + i), "u", "x" + i, List.of()),
                        250, t0.plusSeconds(10 + i)));
            }
            PanelItem autoFirst = service.panel().items().stream()
                    .filter(item -> item.source().equals(first.raw())).findFirst().orElseThrow();
            assertThat(autoFirst.entries()).hasSize(1);
            assertThat(autoFirst.omittedMessages()).isEqualTo(2);

            mode.set("full");
            PanelItem fullFirst = service.panel().items().stream()
                    .filter(item -> item.source().equals(first.raw())).findFirst().orElseThrow();
            assertThat(fullFirst.entries()).hasSize(3);
            assertThat(fullFirst.omittedMessages()).isZero();
        }
    }

    @Test
    void windowSizeIsReadFromTheLivePolicy() {
        Instant t0 = Instant.parse("2026-11-10T00:00:00Z");
        try (SqliteInboxStore store = new SqliteInboxStore(tempDir.resolve("hot.db"))) {
            java.util.concurrent.atomic.AtomicInteger maxMessages =
                    new java.util.concurrent.atomic.AtomicInteger(6);
            InboxService service = new InboxService(store,
                    new DeliveryPolicy(200, Duration.ofSeconds(1), Duration.ofSeconds(30)),
                    "bma3", () -> new InboxRuntime(maxMessages.get(), 6, true));
            SourceView source = SourceView.of("qq_group/bot-1/1", "QQ群 1");
            for (int i = 1; i <= 6; i++) {
                service.appendOrMerge(AppendItem.of(source,
                        new InboxEntry(i, t0.plusSeconds(i), "u", "m" + i, List.of()),
                        300, t0.plusSeconds(i)));
            }
            assertThat(store.activeForSource(source.raw()).orElseThrow().entries()).hasSize(6);

            maxMessages.set(4);
            service.appendOrMerge(AppendItem.of(source,
                    new InboxEntry(7, t0.plusSeconds(7), "u", "m7", List.of()),
                    300, t0.plusSeconds(7)));
            assertThat(store.activeForSource(source.raw()).orElseThrow().entries()).hasSize(4);
        }
    }

    @Test
    void ackAdvancesThePanelCursorWithoutBlockingNewItems() {
        Instant t0 = Instant.parse("2026-11-10T00:00:00Z");
        try (SqliteInboxStore store = new SqliteInboxStore(tempDir.resolve("inbox.db"))) {
            InboxService service = service(store, 6, 6);
            SourceView source = SourceView.of("qq_private/bot-1/123", "QQ私聊 123");
            service.appendOrMerge(AppendItem.of(source,
                    new InboxEntry(1, t0, "Alice", "hello", List.of()), 300, t0));
            assertThat(service.panel().items()).hasSize(1);

            InboxAck ack = service.ackPanel();
            assertThat(ack.ackedRevision()).isPositive();
            assertThat(service.panel().items()).isEmpty();

            service.appendOrMerge(AppendItem.of(source,
                    new InboxEntry(2, t0.plusSeconds(1), "Alice", "again", List.of()),
                    300, t0.plusSeconds(1)));
            assertThat(service.panel().items()).hasSize(1);
            assertThat(service.panel().items().getFirst().entries().getFirst().text())
                    .isEqualTo("again");
        }
    }
}
