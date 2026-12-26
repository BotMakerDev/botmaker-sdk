// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.calls.CallResult;
import com.botmaker.bot.calls.CalledBot;
import com.botmaker.bot.calls.Calls;
import com.botmaker.sdk.api.bot.Bot;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Navigate;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.ocr.LineMatch;
import com.botmaker.sdk.internal.params.RunFacts;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.RunReach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.ScreenWalk;
import com.botmaker.sdk.internal.trace.Say;

import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The calls a pressed {@link Do} makes, run where its press went as the map says: by the plan run, by a walk doing it
 * on sight, and by {@code Navigate.press}. First the words it answers ({@link Do#ifShown}): seen within {@link #WATCH}
 * of the press, {@link Do#answeredBy}'s bot is called and the input pressed once more. Then {@link Do#then}'s bot.
 * Each caller keeps the press as one that did not work when a call did not end done, but for a way it spent
 * ({@link Failure#waySpent}).
 */
public final class ThenCall {

    /** How long after a press its words are looked for: a toast shows about two seconds. */
    static final Duration WATCH = Duration.ofSeconds(4);
    private static final long NO_FRAME_MS = 200;
    /** How many {@link #WATCH}es a ranked press's {@link Do#spentIf} words are looked for: a page loads after it. */
    private static final int SPENT_WATCH_TIMES = 3;
    /** How many looks in a row without the words on the page a press led to end a {@code spentIf} watch. */
    private static final int MOVED_LOOKS = 2;

    private ThenCall() {}

    /**
     * Why a press did not do what it is for.
     *
     * @param why      said in the run's log ({@code "GoogleChooseAccount failed: no account"})
     * @param waySpent whether it only spent the way pressed ({@link Do#spentIf}) and its order ranks another: no failed
     *                 record is kept then, so the action is due again at once and its next press takes the next way
     */
    public record Failure(String why, boolean waySpent) {}

    /** What a caller gives to answer a press's words: the game's frames, and the same press made once more. */
    public interface Answering {

        /** The game's picture now; empty when none could be taken. */
        Optional<BufferedImage> frame();

        /** Presses the action's input again where it was pressed; false when it could not be. */
        boolean pressAgain();

        /**
         * Whether the press left a goal {@code action} serves unmet: the run back on the screen it was pressed on, its
         * goals' facts read again there, one says no. False when none could be read so.
         */
        default boolean leftUnmet(Do action) {
            return false;
        }

        /**
         * Whether the game shows no screen of the map now: the press led out of the game (another app's page over it,
         * Google's sign-in), where its goals cannot be read until the called bot has had it.
         */
        default boolean offTheMap() {
            return false;
        }

        /** Back on the screen the action was pressed on, for its press once more; false when the walk failed. */
        default boolean back() {
            return true;
        }

        /**
         * Whether the game is, in {@code frame}, on a screen of the map other than the one the press was made on: the
         * page the press led to has loaded. An overlay that opens by itself is never that page. False when the
         * press's screen is not known.
         */
        default boolean movedOn(BufferedImage frame) {
            return false;
        }

        /** An answering of these frames and this press again. */
        static Answering of(Supplier<Optional<BufferedImage>> frames, BooleanSupplier again) {
            return of(frames, again, null);
        }

        /**
         * An answering of these frames and this press again, made on {@code screen}, the map's constant, which a goal
         * left unmet is read again on; null for none.
         */
        static Answering of(Supplier<Optional<BufferedImage>> frames, BooleanSupplier again, String screen) {
            return new Answering() {
                @Override
                public Optional<BufferedImage> frame() {
                    return frames.get();
                }

                @Override
                public boolean pressAgain() {
                    return again.getAsBoolean();
                }

                @Override
                public boolean leftUnmet(Do action) {
                    return screen != null && back() && ThenCall.unmet(action, screen);
                }

                @Override
                public boolean back() {
                    return screen == null || walkedBack(screen);
                }

                @Override
                public boolean offTheMap() {
                    return screen != null && Navigate.where().isEmpty();
                }

                @Override
                public boolean movedOn(BufferedImage frame) {
                    if (screen == null) return false;
                    ScreenGraph map = ScreenMaps.installed();
                    // An overlay that opens by itself is no place: the page under it would read as the next one at
                    // once.
                    if (map.screen(screen).isPresent() && map.onlyByItself(screen)) return false;
                    return new ScreenWalk(map, new RunReach(), ScreenWalk.STEP_MS, null).placeOn(frame, screen)
                            .filter(at -> !at.equals(screen)).isPresent();
                }
            };
        }

        /** What the parameter that ranks {@code action}'s ways holds now. */
        default Object orderOf(Do action) {
            return new RunReach().valueOf(action.ranked().order());
        }

        /** The lines of text {@code frame} shows, read by OCR. */
        default List<String> lines(BufferedImage frame) {
            return Reach.ocr(frame).stream().map(TextResult::text).toList();
        }
    }

    /**
     * Runs {@code action}'s calls and waits for their end: empty when it has none or they did what they are for, else
     * why not, said in the run's log. A call that was stopped stops this run ({@link Bot#stop()}).
     */
    public static Optional<Failure> failed(Do action, Answering answering) {
        return failed(action, answering, bot -> Calls.bot(bot).run(), WATCH);
    }

    static Optional<Failure> failed(Do action, Answering answering, Function<CalledBot, CallResult> calls,
                                    Duration watch) {
        // A ranked way the game says it cannot use now: spent for the run, so the next press takes the next way. The
        // words may come with the next page, slower than a toast.
        if (action.spends() && shown(action.ranked().spentIf(), answering, watch.multipliedBy(SPENT_WATCH_TIMES),
                true)) {
            // Only a way newly spent leaves the next one to take: anything else would be pressed again without end.
            Optional<Enum<?>> spent = SpentWays.spendLast();
            boolean next = spent.isPresent()
                    && !Ranks.before(SpentWays.unspent(answering.orderOf(action)), action.ranked()).isEmpty();
            // Words still up at the next way's press would be taken for its own, and spend it untried.
            if (next) untilGone(action.ranked().spentIf(), answering, watch);
            return said("\"" + action.ranked().spentIf().text() + "\" shown after " + action.input().label()
                    + spent.map(way -> ": " + way.name() + " is spent for this run, "
                            + (next ? "the next way is taken" : "and no way is left after it")).orElse(""), next);
        }
        if (action.answers() && shown(action.ifShown(), answering, watch)) {
            CalledBot answer = action.answeredBy();
            Say.info("\"" + action.ifShown().text() + "\" shown after " + action.input().label() + ": calling "
                    + answer.artifactId() + ".");
            Optional<Failure> unanswered = called(answer, calls);
            if (unanswered.isPresent()) return unanswered;
            if (!answering.pressAgain()) {
                return said(action.input().label() + " could not be pressed again after " + answer.artifactId());
            }
            // Once per press: words seen again are not answered again, so no press loops on them.
            if (shown(action.ifShown(), answering, watch)) {
                return said("\"" + action.ifShown().text() + "\" shown again after " + answer.artifactId());
            }
        } else if (action.answersUnmet() && (answering.offTheMap() || answering.leftUnmet(action))) {
            // Led out of the game, the called bot has it first; else the goal read again said no. The game's goal is
            // read again by the next round either way.
            CalledBot answer = action.answeredBy();
            Say.info(action.input().label() + " left the game or its goal unmet: calling " + answer.artifactId() + ".");
            Optional<Failure> unanswered = called(answer, calls);
            if (unanswered.isPresent()) return unanswered;
            // The called bot had the game: back where the press was made before it is made once more. Once per press.
            if (!answering.back() || !answering.pressAgain()) {
                return said(action.input().label() + " could not be pressed again after " + answer.artifactId());
            }
        }
        return action.then() == null ? Optional.empty() : called(action.then(), calls);
    }

    /** Whether a frame taken within {@code watch} shows {@code words} on a line of its own or within one. */
    static boolean shown(Words words, Answering answering, Duration watch) {
        return shown(words, answering, watch, false);
    }

    /**
     * {@link #shown(Words, Answering, Duration)}, ended early when {@code untilMovedOn} and a frame without the words
     * shows the page the press led to ({@link Answering#movedOn}): words that come with the next page are on it once
     * it shows (2026-12-15: Two step list's every ranked press watched its whole 12 s, a sixth of a sign-in run).
     */
    static boolean shown(Words words, Answering answering, Duration watch, boolean untilMovedOn) {
        long end = System.nanoTime() + watch.toNanos();
        BufferedImage last = null;
        int movedLooks = 0;
        do {
            Optional<BufferedImage> frame = answering.frame();
            // A frame the same as the one read last reads the same: not read again (OCR is a frame's slowest look).
            if (frame.isPresent() && last != null && samePixels(frame.get(), last)) frame = Optional.empty();
            Optional<List<String>> lines = frame.flatMap(f -> read(answering, f));
            if (lines.isPresent()) {
                last = frame.get();
                if (lines.get().stream().anyMatch(line -> LineMatch.within(line, words.text()))) return true;
                // Two looks in a row on the next page: words that come with a page drawn in two steps have their look.
                movedLooks = untilMovedOn && answering.movedOn(last) ? movedLooks + 1 : 0;
                if (movedLooks >= MOVED_LOOKS) return false;
                continue;
            }
            // No frame, or one that did not read: waited a little before the next, so nothing spins.
            try {
                Thread.sleep(NO_FRAME_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        } while (System.nanoTime() < end && !Thread.currentThread().isInterrupted());
        return false;
    }

    /** Waits, at most {@code watch}, for a frame that reads without {@code words} or shows the page the press led to. */
    private static void untilGone(Words words, Answering answering, Duration watch) {
        long end = System.nanoTime() + watch.toNanos();
        while (System.nanoTime() < end) {
            Optional<BufferedImage> frame = answering.frame();
            if (frame.isPresent() && (answering.movedOn(frame.get()) || read(answering, frame.get())
                    .filter(lines -> lines.stream().noneMatch(line -> LineMatch.within(line, words.text())))
                    .isPresent())) return;
            try {
                Thread.sleep(NO_FRAME_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Whether two frames have the same size and every pixel alike. */
    static boolean samePixels(BufferedImage a, BufferedImage b) {
        if (a == b) return true;
        int w = a.getWidth(), h = a.getHeight();
        if (w != b.getWidth() || h != b.getHeight()) return false;
        int[] rowA = new int[w], rowB = new int[w];
        for (int y = 0; y < h; y++) {
            a.getRGB(0, y, w, 1, rowA, 0, w);
            b.getRGB(0, y, w, 1, rowB, 0, w);
            if (!Arrays.equals(rowA, rowB)) return false;
        }
        return true;
    }

    /** {@code frame}'s lines; empty when it does not read, so its words are not shown. */
    private static Optional<List<String>> read(Answering answering, BufferedImage frame) {
        try {
            return Optional.of(answering.lines(frame));
        } catch (RuntimeException e) {
            Debug.log("A frame watched for a press's words did not read: " + e.getMessage());
            return Optional.empty();
        }
    }

    /** Whether the game shows {@code screen} again, walked to by the map; said when it could not be. */
    static boolean walkedBack(String screen) {
        ScreenGraph map = ScreenMaps.installed();
        if (map.instance(screen).map(Navigate::to).orElse(false)) return true;
        Say.warn("The run could not walk back to " + map.shown(screen) + " after a press there.");
        return false;
    }

    /** Whether a goal {@code action} serves says no, its facts read again on {@code screen}, which the game shows. */
    static boolean unmet(Do action, String screen) {
        Set<Method> facts = new LinkedHashSet<>();
        action.serves().forEach(goal -> facts.addAll(FactsRead.of(goal)));
        RunFacts.readAgain(screen, facts);
        return action.serves().stream().anyMatch(goal -> goal instanceof Goal.Of of && of.answer() == Answer.NO);
    }

    /** {@code bot} called and waited for: empty when it ended done, else why not. */
    private static Optional<Failure> called(CalledBot bot, Function<CalledBot, CallResult> calls) {
        // A called bot is lent this run's claims, its account among them: a setup walk is dealt none.
        SetupRun.refuseAccount();
        Say.info("Calling " + bot.artifactId() + ".");
        // It sets nothing: the called bot runs on what the top bot keeps for it and the run's pool row.
        CallResult result = calls.apply(bot);
        // The game stood still or moved while another bot had it: neither is this run's input left unanswered.
        Watchdog.reset();
        if (result instanceof CallResult.Done) return Optional.empty();
        // A stop, this run's or the called one's user's, stops this run too: nothing more is pressed, no failure kept.
        if (result instanceof CallResult.Stopped) Bot.stop();
        return said(bot.artifactId() + " " + result.words());
    }

    private static Optional<Failure> said(String why) {
        return said(why, false);
    }

    private static Optional<Failure> said(String why, boolean waySpent) {
        Say.warn(why);
        return Optional.of(new Failure(why, waySpent));
    }
}
