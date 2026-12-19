// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.vision;

import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.time.Wait;
import com.botmaker.sdk.internal.bot.BotStuckException;
import com.botmaker.sdk.internal.bot.Stillness;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * How a vision loop ends when its action does not end it. Each loop counts its rounds and throws
 * {@link BotStuckException} past {@link BotSettings#maxRounds()}, which the run recovers from: the watchdog's
 * checkpoint runs between activities only, so a loop inside a body that never ends was never seen by it. And each
 * round gives its action {@link BotSettings#patience()} to show before the loop looks again, so a round is not a
 * blind re-find of a screen the game has not redrawn yet.
 *
 * <p>A loop also tells a frozen game (2026-10-14): it acts every round, so a whole frame that stays the same
 * from round to round for {@link BotSettings#frozenAfter()} is a game that no longer answers, and the loop throws
 * before it has run its rounds out. Each loop watches its own frames, with its own acts: a program-wide count of
 * clicks and captures credited acts to screens the bot never looked at.
 */
final class Rounds {

    /** The time a still screen is measured in; a test replaces it. */
    static LongSupplier clock = System::currentTimeMillis;

    /** How often a round looks at the screen while it waits. */
    static final int POLL_MS = 100;

    /** A box this much bigger on each side, at least, is compared: the text beside a button changes, not it. */
    static final int MARGIN = 16;

    /** A mean difference per channel above this, out of 255, is a change; below it, noise and compression. */
    static final double CHANGED = 6;

    /** {@link ImageFinder}'s vision loops: the method a loop that throws names. */
    enum Loop {
        WHILE_FIND("whileFind"), WHILE_FIND_COMPARE("whileFindCompare"), UNTIL_FIND("untilFind"),
        WHILE_FIND_ANY("whileFindAny"), WHILE_FIND_ALL("whileFindAll"), UNTIL_FIND_ANY("untilFindAny"),
        UNTIL_FIND_ALL("untilFindAll");

        private final String method;

        Loop(String method) {
            this.method = method;
        }

        /** The loop's method name, as a bot calls it. */
        String method() {
            return method;
        }
    }

    /** The loop and the arguments it was called with: what a loop that throws names. */
    private final Loop loop;
    private final Object[] args;
    private final int max;
    private final int frozenAfter;
    private int done;
    /** This loop's own frames and acts: how long its screen stayed still while it acted. */
    private final Stillness still = new Stillness();

    private Rounds(Loop loop, Object... args) {
        this.loop = loop;
        this.args = args;
        this.max = BotSettings.current().maxRounds();
        this.frozenAfter = BotSettings.current().frozenAfter();
    }

    /** The rounds of {@code loop}, called with {@code args}: {@code Loop.WHILE_FIND_ANY, group, source, action}. */
    static Rounds of(Loop loop, Object... args) {
        return new Rounds(loop, args);
    }

    /**
     * {@code whileFindAny(mail, claim)}: the loop's method and the pictures it looks for, shown only when a
     * loop throws. The source and the action say nothing a reader can use, so they are left out.
     */
    String named() {
        return loop.method() + "(" + Arrays.stream(args).map(Rounds::shown).filter(Objects::nonNull)
                .collect(Collectors.joining(", ")) + ")";
    }

    private static String shown(Object arg) {
        return switch (arg) {
            case ImageTemplate template -> template.id();
            case ImageTemplateGroup group -> group.templates().stream().map(ImageTemplate::id)
                    .collect(Collectors.joining(", "));
            case Duration patience -> patience.toMillis() + " ms";
            case null, default -> null;
        };
    }

    /**
     * Counts one round about to act on {@code seen}, the frame it looked at (null when there is none): false when
     * the run is stopping (its thread interrupted), so the loop ends without acting again; throws when the loop
     * has run all its rounds, or when its frames have not moved for {@link BotSettings#frozenAfter()}.
     */
    boolean next(BufferedImage seen) {
        if (Thread.currentThread().isInterrupted()) return false;
        if (seen != null) {
            long now = clock.getAsLong();
            // The round about to act counts as acting on this frame: a loop that has acted every round since the
            // screen last moved is frozen before its next act.
            still.saw(seen, now);
            still.acted(now);
            long stillMs = still.stillAfterInput();
            if (stillMs >= frozenAfter) {
                throw new BotStuckException("The game looks frozen: " + named() + " acted on the same screen for "
                        + stillMs / 1000 + " s (BotSettings.frozenAfter)");
            }
        }
        if (++done > max) {
            throw new BotStuckException(named() + " ran " + max + " rounds and did not end; its action does not "
                    + "change what it looks for (BotSettings.maxRounds)");
        }
        return true;
    }

    /** Waits until {@code seen} is true, looking every {@link #POLL_MS}, at most {@code patienceMs}. */
    static boolean await(BooleanSupplier seen, long patienceMs) {
        long deadline = System.currentTimeMillis() + patienceMs;
        while (System.currentTimeMillis() < deadline) {
            Wait.milliseconds(POLL_MS);
            if (Thread.currentThread().isInterrupted()) return false;
            if (seen.getAsBoolean()) return true;
        }
        return false;
    }

    /**
     * Waits until what {@code frame} matched looks different on {@code source}, at most {@code patienceMs}: the
     * matched boxes, each grown by {@link #MARGIN}, compared with the frame's own pixels. A frame without pixels
     * or matches has nothing to wait on.
     */
    static void awaitChange(Vision.Frame frame, long patienceMs) {
        BufferedImage before = frame.pixels();
        if (before == null || frame.matches().isEmpty() || patienceMs <= 0) return;
        List<Rect> areas = areas(frame, before);
        if (areas.isEmpty()) return;
        await(() -> {
            BufferedImage after = frame.source().capture();
            return after == null || after.getWidth() != before.getWidth() || after.getHeight() != before.getHeight()
                    || areas.stream().anyMatch(a -> changed(before, after, a));
        }, patienceMs);
    }

    /** The matched boxes in the frame's own pixels, grown and kept inside it. */
    static List<Rect> areas(Vision.Frame frame, BufferedImage pixels) {
        Point origin = frame.source().origin();
        Rect whole = new Rect(0, 0, pixels.getWidth(), pixels.getHeight());
        List<Rect> areas = new ArrayList<>();
        for (MatchResult match : frame.matches().all()) {
            Rect r = match.rect();
            int grow = Math.max(MARGIN, Math.max(r.width(), r.height()) / 4);
            Rect inside = new Rect(r.x() - origin.x(), r.y() - origin.y(), r.width(), r.height()).expand(grow)
                    .intersection(whole);
            if (inside != null && inside.width() > 0 && inside.height() > 0) areas.add(inside);
        }
        return areas;
    }

    /** Whether {@code area} of the two images differs by more than {@link #CHANGED} on average. */
    static boolean changed(BufferedImage before, BufferedImage after, Rect area) {
        long sum = 0;
        int step = Math.max(1, Math.min(area.width(), area.height()) / 32);
        int samples = 0;
        for (int y = area.y(); y < area.y() + area.height(); y += step) {
            for (int x = area.x(); x < area.x() + area.width(); x += step) {
                int a = before.getRGB(x, y);
                int b = after.getRGB(x, y);
                sum += Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF))
                        + Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF))
                        + Math.abs((a & 0xFF) - (b & 0xFF));
                samples++;
            }
        }
        return samples > 0 && sum / (3.0 * samples) > CHANGED;
    }
}
