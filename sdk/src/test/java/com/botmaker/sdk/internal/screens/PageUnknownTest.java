// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.internal.trace.MissFrames;
import com.botmaker.shared.emulator.tree.UiTree;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageUnknownTest {

    private static final String EMAIL = "someone@example.com";
    private static final String TYPED = "typed-into-the-field";
    private static final UiTree PAGE = UiTree.parse("""
            <hierarchy rotation="0">
              <node index="0" text="" resource-id="" class="android.widget.FrameLayout" package="com.android.systemui"
                    content-desc="" bounds="[0,0][1080,60]">
                <node index="0" text="12:45" resource-id="com.android.systemui:id/clock" class="android.widget.TextView"
                      package="com.android.systemui" content-desc="" bounds="[20,0][120,60]"/>
              </node>
              <node index="1" text="" resource-id="" class="android.widget.FrameLayout" package="com.google.android.gms"
                    content-desc="" bounds="[0,60][1080,1920]">
                <node index="0" text="Welcome" resource-id="com.google.android.gms:id/title"
                      class="android.widget.TextView" package="com.google.android.gms" content-desc="" bounds="[40,100][1040,180]"/>
                <node index="1" text="%s" resource-id="" class="android.widget.TextView" package="com.google.android.gms"
                      content-desc="Account %s" bounds="[40,200][1040,260]"/>
                <node index="2" text="Enter the 6-digit code" resource-id="" class="android.view.View"
                      package="com.google.android.gms" content-desc="" bounds="[40,300][1040,360]"/>
                <node index="3" text="%s" resource-id="com.google.android.gms:id/code" class="android.widget.EditText"
                      package="com.google.android.gms" content-desc="" password="false" bounds="[40,400][1040,480]"/>
              </node>
            </hierarchy>
            """.formatted(EMAIL, EMAIL, TYPED));

    @TempDir
    Path run;

    private final AtomicLong clock = new AtomicLong(1_700_000_000_000L);
    private final AtomicInteger reads = new AtomicInteger();

    @AfterEach
    void reset() {
        UnknownPages.use(System::currentTimeMillis, Optional::empty, Optional::empty, frame -> List.of());
    }

    @Test
    void theMaskingLeavesNoAddressDigitOrFieldValue() {
        PageUnknown page = UnknownPages.masked(PAGE, 1);

        List<String> texts = texts(page.roots());
        assertTrue(texts.contains("Welcome"), texts.toString());
        for (String text : texts) {
            assertFalse(text.contains("@"), text);
            assertFalse(text.chars().anyMatch(Character::isDigit), text);
            assertFalse(text.contains(TYPED), text);
        }
        assertTrue(texts.contains("•".repeat(EMAIL.length())), "the address keeps its length");
    }

    @Test
    void theStatusBarIsDropped() {
        PageUnknown page = UnknownPages.masked(PAGE, 1);

        assertEquals(1, page.roots().size());
        assertEquals("FrameLayout", page.roots().getFirst().className());
        assertTrue(page.roots().getFirst().children().stream().anyMatch(n -> n.field() && n.id().equals("code")));
    }

    @Test
    void aRunLostTenSecondsSavesThePageOnce() throws Exception {
        use();

        UnknownPages.seen(false);
        clock.addAndGet(UnknownPages.LOST.toMillis() - 1);
        UnknownPages.seen(false);
        assertEquals(0, saved());

        clock.addAndGet(1);
        UnknownPages.seen(false);
        clock.addAndGet(UnknownPages.LOST.toMillis());
        UnknownPages.seen(false);
        assertEquals(1, saved());
        String written = Files.readString(only(), StandardCharsets.UTF_8);
        assertFalse(written.contains(EMAIL) || written.contains(TYPED), "the file holds the masked page only");
    }

    @Test
    void aKnownScreenBetweenStartsANewStretch() throws Exception {
        use();

        UnknownPages.seen(false);
        clock.addAndGet(UnknownPages.LOST.toMillis());
        UnknownPages.seen(false);
        UnknownPages.seen(true);
        UnknownPages.seen(false);
        clock.addAndGet(UnknownPages.LOST.toMillis());
        UnknownPages.seen(false);

        assertEquals(2, saved());
    }

    @Test
    void askingTheUserToLookSavesAtOnceAndNotAgain() throws Exception {
        use();

        UnknownPages.now();
        clock.addAndGet(UnknownPages.LOST.toMillis());
        UnknownPages.seen(false);
        UnknownPages.now();

        assertEquals(1, saved());
        assertEquals(1, reads.get(), "the tree is read for the save only");
    }

    @Test
    void aWindowWithNoTreeSavesItsPictureAndHidesTheWordsThatTell() {
        PageUnknown page = UnknownPages.page(window(), frame -> List.of(word("Shop", 400, 100, 280, 80),
                word("Player 4821", 400, 600, 280, 80), word(EMAIL, 100, 1200, 880, 80)), 1, "HOME", "shop")
                .orElseThrow();

        assertEquals(List.of(), page.roots());
        assertEquals("HOME", page.from());
        assertEquals("shop", page.by());
        assertHidden(false, at(page, 540, 140), "a word that tells nothing");
        assertHidden(true, at(page, 540, 640), "a digit");
        assertHidden(true, at(page, 540, 1240), "an address");
        assertEquals(3, page.shot().words().size(), "where its words are, and none of what they say");
        assertEquals(1080, page.shot().width());
    }

    @Test
    void aTreesFieldsAddressesAndDigitsAreHiddenThoughNoWordWasRead() {
        PageUnknown page = UnknownPages.page(look(PAGE), frame -> List.of(), 1, null, null).orElseThrow();

        assertHidden(false, at(page, 540, 140), "Welcome");
        assertHidden(true, at(page, 540, 230), "the address");
        assertHidden(true, at(page, 540, 330), "the digit");
        assertHidden(true, at(page, 540, 440), "the field");
        assertHidden(false, at(page, 540, 1500), "the rest");
    }

    @Test
    void aPasswordWithTheFocusSavesNothing() {
        UiTree focused = UiTree.parse("""
                <hierarchy rotation="0"><node index="0" text="" resource-id="" class="android.widget.EditText"
                  package="game" content-desc="" password="true" focused="true" bounds="[40,400][1040,480]"/></hierarchy>
                """);

        assertTrue(UnknownPages.page(look(focused), frame -> List.of(), 1, null, null).isEmpty());
    }

    @Test
    void wordsThatDoNotReadLeaveNoPicture() {
        Function<BufferedImage, List<TextResult>> broken = frame -> {
            throw new Reach.TextUnread(new IllegalStateException("no reader"));
        };

        assertTrue(UnknownPages.page(window(), broken, 1, null, null).isEmpty(), "a window has nothing else");
        PageUnknown page = UnknownPages.page(look(PAGE), broken, 1, null, null).orElseThrow();
        assertNull(page.shot());
        assertEquals(1, page.roots().size());
    }

    @Test
    void aTypedSecretSavesNothingUntilAnotherScreenIsSeen() {
        use();
        UnknownPages.pressing("SIGN_IN", "password");
        UnknownPages.typesSecret();

        UnknownPages.now();
        UnknownPages.on("SIGN_IN");
        UnknownPages.now();
        clock.addAndGet(UnknownPages.LOST.toMillis() + 1);
        UnknownPages.now();
        assertEquals(0, saved(), "still on the screen it was typed on, as far as is known");

        UnknownPages.on("HOME");
        UnknownPages.now();
        assertEquals(1, saved());
    }

    @Test
    void aSecretTypedOnNoKnownScreenWaitsForTheSecondOneSeen() {
        use();
        UnknownPages.typesSecret();

        UnknownPages.on("SIGN_IN");
        UnknownPages.now();
        assertEquals(0, saved());

        UnknownPages.on("HOME");
        UnknownPages.now();
        assertEquals(1, saved());
    }

    @Test
    void aPageSaysWhereTheRunCameFromAndByWhat() {
        use();
        UnknownPages.on("HOME");
        UnknownPages.pressing("HOME", "shop");
        UnknownPages.now();
        UnknownPages.on("HOME");
        UnknownPages.seen(true);
        UnknownPages.now();

        List<PageUnknown> pages = PageUnknown.readFrom(run);
        assertEquals("shop", pages.getFirst().by());
        assertEquals("HOME", pages.getLast().from());
        assertNull(pages.getLast().by(), "seen on it again since: that press did not leave it");
    }

    @Test
    void aPictureReadsBackAsItWasWritten() throws Exception {
        PageUnknown page = UnknownPages.page(window(), frame -> List.of(word("Shop", 400, 100, 280, 80)), 1, "HOME",
                "shop").orElseThrow();

        page.writeTo(run);

        assertEquals(List.of(page), PageUnknown.readFrom(run));
    }

    @Test
    void aPageReadsBackAsItWasWritten() throws Exception {
        PageUnknown.Node field = new PageUnknown.Node("identifierId", "EditText", "", "Email or phone", true,
                new Rect(10, 20, 300, 40), List.of());
        PageUnknown.Node next = new PageUnknown.Node("", "Button", "Next", "", false, null, List.of());
        PageUnknown page = new PageUnknown(1_700_000_000_000L,
                List.of(new PageUnknown.Node("", "FrameLayout", "", "", false, null, List.of(field, next))));

        Path file = page.writeTo(run).orElseThrow();

        assertEquals("page-unknown-01.json", file.getFileName().toString());
        assertEquals(List.of(page), PageUnknown.readFrom(run));
    }

    @Test
    void aFileEditedByHandIsMaskedAgainAsItIsRead() throws Exception {
        Files.writeString(run.resolve("page-unknown-01.json"),
                "{\"t\":1,\"roots\":[{\"text\":\"someone@example.com\",\"field\":true},{\"label\":\"06 12\"}]}",
                StandardCharsets.UTF_8);

        PageUnknown page = PageUnknown.readFrom(run).getFirst();

        assertEquals("", page.roots().get(0).text());
        assertEquals("•".repeat(5), page.roots().get(1).label());
    }

    @Test
    void aRunKeepsTenPagesAtMost() throws Exception {
        PageUnknown page = new PageUnknown(1, List.of());
        for (int i = 0; i < PageUnknown.KEEP; i++) assertTrue(page.writeTo(run).isPresent());

        assertTrue(page.writeTo(run).isEmpty());
        assertEquals(PageUnknown.KEEP, PageUnknown.readFrom(run).size());
    }

    @Test
    void theRecentRunsPagesAreListedNewestRunFirst() throws Exception {
        Path runs = run.resolve(MissFrames.FOLDER);
        PageUnknown older = new PageUnknown(1, List.of());
        PageUnknown newer = new PageUnknown(2, List.of());
        older.writeTo(runs.resolve("20261115-100000"));
        newer.writeTo(runs.resolve("20261115-110000"));
        newer.writeTo(runs.resolve("20261115-110000"));
        Files.createDirectories(runs.resolve("20261115-120000"));

        List<PageUnknown.Saved> saved = PageUnknown.recent(run, 10);

        assertEquals(List.of("20261115-110000", "20261115-110000", "20261115-100000"),
                saved.stream().map(PageUnknown.Saved::run).toList());
        assertEquals("page-unknown-02.json", saved.get(1).file());
        assertEquals(2, PageUnknown.recent(run, 2).size(), "only the newest two runs are read, one of them empty");
        assertTrue(PageUnknown.recent(run.resolve("none"), 10).isEmpty());
    }

    @Test
    void aGapBetweenLooksStartsTheCountAgain() {
        use();

        UnknownPages.seen(false);
        clock.addAndGet(UnknownPages.LOST.toMillis() + 1);
        UnknownPages.seen(false);

        assertEquals(0, saved(), "lost only while looked at");
    }

    @Test
    void aNewRunStartsAfresh() throws Exception {
        Path second = run.resolve("second");
        AtomicReference<Path> folder = new AtomicReference<>(run);
        UnknownPages.use(clock::get, () -> Optional.of(folder.get()),
                () -> Optional.of(look(PAGE)), frame -> List.of());

        UnknownPages.now();
        folder.set(second);
        UnknownPages.now();

        assertEquals(1, saved());
        assertEquals(1, PageUnknown.readFrom(second).size(), "the new run's page is saved too");
    }

    @Test
    void aTreeThatDoesNotReadIsTriedOnceAStretch() {
        UnknownPages.use(clock::get, () -> Optional.of(run), () -> {
            reads.incrementAndGet();
            return Optional.of(new UnknownPages.Look(frame(), true, Optional.empty()));
        }, frame -> List.of());

        UnknownPages.seen(false);
        for (int i = 0; i < 5; i++) {
            clock.addAndGet(UnknownPages.LOST.toMillis());
            UnknownPages.seen(false);
        }

        assertEquals(1, reads.get());
    }

    @Test
    void theNextFileFollowsTheHighestNumberAndAHalfWrittenOneIsSkipped() throws Exception {
        Path one = run.resolve(MissFrames.FOLDER).resolve("20261115-100000");
        Files.createDirectories(one);
        Files.writeString(one.resolve("page-unknown-03.json"), "{\"t\":", StandardCharsets.UTF_8);

        Path file = new PageUnknown(1, List.of()).writeTo(one).orElseThrow();

        assertEquals("page-unknown-04.json", file.getFileName().toString());
        assertEquals(List.of("page-unknown-04.json"),
                PageUnknown.recent(run, 10).stream().map(PageUnknown.Saved::file).toList());
    }

    private void use() {
        UnknownPages.use(clock::get, () -> Optional.of(run), () -> {
            reads.incrementAndGet();
            return Optional.of(look(PAGE));
        }, frame -> List.of());
    }

    /** A white screen of 1080 × 1920, as {@link #PAGE}'s. */
    private static BufferedImage frame() {
        BufferedImage frame = new BufferedImage(1080, 1920, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = frame.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 1080, 1920);
        g.dispose();
        return frame;
    }

    private static UnknownPages.Look look(UiTree tree) {
        return new UnknownPages.Look(frame(), true, Optional.of(tree));
    }

    /** What a game's window on this PC gives: a frame, and never a tree. */
    private static UnknownPages.Look window() {
        return new UnknownPages.Look(frame(), false, Optional.empty());
    }

    private static TextResult word(String text, int x, int y, int width, int height) {
        return new TextResult(text, new Rect(x, y, width, height), 90, TextResult.Level.LINE);
    }

    /** What the saved picture shows at {@code x}, {@code y} of the frame. */
    private static Color at(PageUnknown page, int x, int y) {
        BufferedImage small = page.shot().image().orElseThrow();
        assertEquals(UnknownPages.SHOT_WIDTH, small.getWidth());
        return new Color(small.getRGB(x * small.getWidth() / 1080, y * small.getHeight() / 1920));
    }

    /** Whether {@code colour} is the grey a hidden place is painted, or white, within what making it small rounds. */
    private static void assertHidden(boolean hidden, Color colour, String what) {
        assertEquals(hidden ? 128 : 255, colour.getRed(), 3, what);
    }

    private int saved() {
        return PageUnknown.readFrom(run).size();
    }

    private Path only() throws Exception {
        try (Stream<Path> files = Files.list(run)) {
            return files.filter(f -> f.getFileName().toString().endsWith(".json")).findFirst().orElseThrow();
        }
    }

    private static List<String> texts(List<PageUnknown.Node> nodes) {
        List<String> out = new ArrayList<>();
        for (PageUnknown.Node node : nodes) {
            out.add(node.text());
            out.add(node.label());
            out.add(node.id());
            out.addAll(texts(node.children()));
        }
        return out;
    }
}
