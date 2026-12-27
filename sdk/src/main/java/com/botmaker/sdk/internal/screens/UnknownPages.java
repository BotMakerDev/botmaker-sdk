// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.internal.emulator.ReadableSource;
import com.botmaker.sdk.internal.trace.MissFrames;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.sdk.internal.vision.Images;
import com.botmaker.sdk.internal.vision.ShotMask;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * A page no screen of the run's map matched, saved masked in the run's folder ({@link PageUnknown}) so the bot's
 * author can map it from the run's report. Saved once per stretch the run spends lost: when it has been lost for
 * {@link #LOST}, or at once when the bot asks the user to look ({@link #now}). Only a run with a folder saves.
 *
 * <p>Its picture shows no typed text and no code, by three rules (2026-12-27):
 * <ol>
 *   <li>nothing is saved while a password field has the focus, nor from the moment the run types a secret until it is
 *       seen on another screen of the map ({@link #typesSecret}). A source that reads trees and did not read this
 *       page's saves nothing either: whether a password has the focus is not known;</li>
 *   <li>the picture saved is {@value #SHOT_WIDTH} pixels wide, where no body text can be read;</li>
 *   <li>before it is made small, fields and every text with an {@code @} or a digit are painted over: those of the
 *       tree, and those of the words read off the frame, which find what a tree leaves out. With words that do not
 *       read there is no picture.</li>
 * </ol>
 *
 * <p>The tree is masked before it leaves memory: Android's status and navigation bars are dropped, a field keeps no
 * value, and a text holding an {@code @} or a digit keeps only its length ({@link PageUnknown#masked}).
 */
public final class UnknownPages {

    /** How long the run is lost before the page it is on is saved. */
    public static final Duration LOST = Duration.ofSeconds(10);
    /** How wide the picture saved is: no body text could be read at it in 80 real shots (2026-12-27). */
    public static final int SHOT_WIDTH = 72;
    /** How much of its height a painted box is grown by, each way: a word's box may cut its first and last strokes. */
    private static final double MARGIN = 0.25;
    /** The key of the run's line value naming the page's file. */
    public static final String VALUE = "pageUnknown";
    private static final String SOURCE = "Screens";
    private static final String SYSTEM_UI = "com.android.systemui";
    private static final List<String> BARS = List.of("status_bar", "statusBarBackground", "navigation_bar",
            "navigationBarBackground");

    private static LongSupplier clock = System::currentTimeMillis;
    private static Supplier<Optional<Path>> folder = MissFrames::folder;
    private static Supplier<Optional<Look>> looks = UnknownPages::look;
    private static Function<BufferedImage, List<TextResult>> words = Reach::ocr;
    /** The run folder the state below belongs to: another run starts it afresh. */
    private static Path stretchRun;
    /** When the run last looked where it is, or -1. */
    private static long lastLook = -1;
    /** When the run got lost, or -1 while it is on a known screen. */
    private static long lostSince = -1;
    /** Whether this stretch's page was tried: saved, or not to be. One try a stretch. */
    private static boolean saved;
    /** The screen the run was last on, or presses on; null before any. */
    private static String from;
    /** The button of {@link #from} pressed since the run was last seen; null for none. */
    private static String by;
    /** Whether a secret was typed and the run not seen on another screen since: nothing is saved. */
    private static boolean secret;
    /** The screen the secret was typed on; null while that is not known. */
    private static String secretOn;

    /**
     * What a page is read from: the frame, whether its source reads trees at all, and the frame's tree, empty when it
     * did not read.
     */
    record Look(BufferedImage frame, boolean readsTrees, Optional<UiTree> tree) {}

    private UnknownPages() {}

    /** A run starts: it was on no screen and typed no secret. */
    public static synchronized void start() {
        from = null;
        by = null;
        secret = false;
        secretOn = null;
    }

    /** The run was seen on {@code constant}, a screen of its map: what it presses next is what it may leave by. */
    static synchronized void on(String constant) {
        from = constant;
        by = null;
        if (!secret) return;
        if (secretOn == null) secretOn = constant;
        else if (!secretOn.equals(constant)) secret = false;
    }

    /**
     * The run presses on screen {@code constant}: {@code button} is the field it pressed, null before it did and for a
     * way with no field. One it did not find is never told, so no page is said to be reached by it.
     */
    static synchronized void pressing(String constant, String button) {
        from = constant;
        by = button;
    }

    /** The run is about to type a secret: nothing is saved until it is seen on another screen. */
    static synchronized void typesSecret() {
        secret = true;
        secretOn = from;
    }

    /**
     * The run looked where it is: {@code known} when a screen matched. Saves the page once it was lost {@link #LOST}.
     * A stretch is lost only while looked at: a gap of more than {@link #LOST} between two looks starts a new one.
     */
    public static void seen(boolean known) {
        Optional<Path> run = folder.get();
        if (run.isEmpty()) return;
        synchronized (UnknownPages.class) {
            long now = look(run.get());
            if (known) {
                lostSince = -1;
                saved = false;
                return;
            }
            if (lostSince < 0) lostSince = now;
            if (secret || saved || now - lostSince < LOST.toMillis()) return;
            saved = true;
        }
        save(run.get());
    }

    /** The bot asks the user to look at a page it doesn't know: the page is saved now, unless this stretch's was. */
    public static void now() {
        Optional<Path> run = folder.get();
        if (run.isEmpty()) return;
        synchronized (UnknownPages.class) {
            long now = look(run.get());
            if (lostSince < 0) lostSince = now;
            if (secret || saved) return;
            saved = true;
        }
        save(run.get());
    }

    /** Notes a look in run {@code run} now, the state started afresh for a new run or after a gap; the time. */
    private static long look(Path run) {
        long now = clock.getAsLong();
        if (!run.equals(stretchRun) || lastLook >= 0 && now - lastLook > LOST.toMillis()) {
            stretchRun = run;
            lostSince = -1;
            saved = false;
        }
        lastLook = now;
        return now;
    }

    private static void save(Path run) {
        String origin;
        String button;
        synchronized (UnknownPages.class) {
            origin = from;
            button = by;
        }
        try {
            Optional<PageUnknown> page = looks.get()
                    .flatMap(look -> page(look, words, clock.getAsLong(), origin, button));
            if (page.isEmpty()) return;
            Optional<Path> file = page.get().writeTo(run);
            file.ifPresent(f -> SdkRun.info(new SdkRun.Origin(SOURCE, "", ""),
                    "No screen of the map is this page; saved it, masked, for the map: " + f.getFileName(),
                    Map.of(VALUE, f.getFileName().toString())));
        } catch (IOException | RuntimeException e) {
            SdkRun.warn(SOURCE, "A page no screen matched could not be saved: " + e.getMessage());
        }
    }

    /**
     * What {@code look} is saved as, by the three rules of this class, {@code words} reading the frame's; empty when
     * nothing of it may be, or nothing is left to save: no tree, and words that did not read.
     */
    static Optional<PageUnknown> page(Look look, Function<BufferedImage, List<TextResult>> words, long atMillis,
                                      String from, String by) {
        if (look.readsTrees() && look.tree().isEmpty()) return Optional.empty();
        List<UiNode> nodes = look.tree().map(UiTree::all).orElse(List.of());
        if (nodes.stream().anyMatch(node -> node.has(Trait.FOCUSED) && node.has(Trait.PASSWORD))) {
            return Optional.empty();
        }
        Optional<PageUnknown.Shot> shot = shot(look.frame(), nodes, words);
        if (shot.isEmpty() && look.tree().isEmpty()) return Optional.empty();
        List<PageUnknown.Node> roots = look.tree().map(tree -> masked(tree, atMillis).roots()).orElse(List.of());
        return Optional.of(new PageUnknown(atMillis, roots, from, by, shot.orElse(null)));
    }

    /** {@code frame} painted over and made small; empty when its words did not read. */
    private static Optional<PageUnknown.Shot> shot(BufferedImage frame, List<UiNode> nodes,
                                                   Function<BufferedImage, List<TextResult>> words) {
        List<TextResult> read;
        try {
            read = words.apply(frame);
        } catch (RuntimeException | LinkageError unread) {
            SdkRun.warn(SOURCE, "The words of a page no screen matched did not read, so no picture of it is kept: "
                    + unread.getMessage());
            return Optional.empty();
        }
        List<Rectangle> hidden = new ArrayList<>();
        for (UiNode node : nodes) {
            if (field(node) || tells(node.text()) || tells(node.label())) hidden.add(grown(node.bounds()));
        }
        for (TextResult word : read) {
            Rect at = word.bounds();
            if (tells(word.text())) hidden.add(grown(new Rectangle(at.x(), at.y(), at.width(), at.height())));
        }
        try {
            return Optional.of(PageUnknown.Shot.of(Images.shrunk(ShotMask.greyed(frame, hidden), SHOT_WIDTH),
                    frame.getWidth(), frame.getHeight(), read.stream().map(TextResult::bounds).toList()));
        } catch (IOException unwritten) {
            return Optional.empty();
        }
    }

    /** Whether {@code text} could tell of the user: what {@link PageUnknown#masked} masks. */
    private static boolean tells(String text) {
        return text != null && !PageUnknown.masked(text).equals(text);
    }

    private static Rectangle grown(Rectangle box) {
        Rectangle grown = new Rectangle(box);
        int by = (int) Math.ceil(box.height * MARGIN);
        grown.grow(by, by);
        return grown;
    }

    private static boolean field(UiNode node) {
        return ElementMatch.isField(node) || node.has(Trait.PASSWORD);
    }

    /** {@code tree} as a page keeps it, masked; Android's bars dropped. */
    public static PageUnknown masked(UiTree tree, long atMillis) {
        return new PageUnknown(atMillis, tree.roots().stream().map(UnknownPages::node).filter(Objects::nonNull)
                .toList());
    }

    private static PageUnknown.Node node(UiNode node) {
        if (SYSTEM_UI.equals(node.packageName()) || BARS.contains(node.shortId())) return null;
        Rectangle b = node.bounds();
        Rect rect = b.isEmpty() ? null : new Rect(b.x, b.y, b.width, b.height);
        String type = node.className();
        return new PageUnknown.Node(node.shortId(), type.substring(type.lastIndexOf('.') + 1), node.text(),
                node.label(), field(node), rect,
                node.children().stream().map(UnknownPages::node).filter(Objects::nonNull).toList());
    }

    /** The frame first, then its tree, as every element is read ({@link RunReach#treeOn}). */
    private static Optional<Look> look() {
        BufferedImage frame = Source.current().capture();
        if (frame == null) return Optional.empty();
        return Optional.of(Source.current().base() instanceof ReadableSource source
                ? new Look(frame, true, source.tree()) : new Look(frame, false, Optional.empty()));
    }

    /** Tests only: the clock, the run's folder, what is looked at and what reads its words, and a run just started. */
    static synchronized void use(LongSupplier now, Supplier<Optional<Path>> run, Supplier<Optional<Look>> look,
                                 Function<BufferedImage, List<TextResult>> read) {
        clock = now;
        folder = run;
        looks = look;
        words = read;
        stretchRun = null;
        lastLook = -1;
        lostSince = -1;
        saved = false;
        start();
    }
}
