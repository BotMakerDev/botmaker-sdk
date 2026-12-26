// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.calls.CallResult;
import com.botmaker.bot.calls.CalledBot;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.screens.WindowGame;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThenCallTest {

    private static final Words NO_CREDENTIALS = Words.of("No credentials available");
    private static final CalledBot SIGN_IN = CalledBot.from("com.github.x:sign-in:1.0");
    private static final CalledBot PICKER = CalledBot.from("com.github.x:picker:1.0");
    private static final Duration WATCH = Duration.ofMillis(300);
    private static final String TOAST = "[-101]No credentials available";

    /** A game whose frames read, one after the other, as scripted; past the script, they read nothing. */
    private static final class Game implements ThenCall.Answering {
        final Deque<List<String>> reads = new ArrayDeque<>();
        int presses;
        int looks;
        boolean unreadable;
        boolean unmet;
        boolean off;
        int backs;
        /** The look from which the frames show the next page; 0 for never. */
        int movedFrom;

        @Override
        public boolean movedOn(BufferedImage frame) {
            return movedFrom > 0 && looks >= movedFrom;
        }

        @Override
        public boolean leftUnmet(Do action) {
            return unmet;
        }

        @Override
        public boolean offTheMap() {
            return off;
        }

        @Override
        public boolean back() {
            backs++;
            return true;
        }

        Game reads(String... lines) {
            reads.add(List.of(lines));
            return this;
        }

        /** What the ranked press's parameter holds. */
        List<RanksTest.Way> order = List.of(RanksTest.Way.SMS_CODE, RanksTest.Way.BACKUP_CODE);

        @Override
        public Object orderOf(Do action) {
            return order;
        }

        int frames;
        /** Whether every frame is the same picture; else each differs from the one before. */
        boolean still;

        @Override
        public Optional<BufferedImage> frame() {
            BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
            if (!still) frame.setRGB(0, 0, ++frames);
            return Optional.of(frame);
        }

        @Override
        public boolean pressAgain() {
            presses++;
            return true;
        }

        @Override
        public List<String> lines(BufferedImage frame) {
            looks++;
            if (unreadable) throw new IllegalStateException("TextUnread");
            List<String> next = reads.poll();
            return next == null ? List.of() : next;
        }
    }

    private static Function<CalledBot, CallResult> calls(List<String> called, CallResult answer) {
        return bot -> {
            called.add(bot.artifactId());
            return bot == SIGN_IN ? answer : new CallResult.Done();
        };
    }

    private static Do linking() {
        return Do.press(click("link")).then(PICKER).ifShown(NO_CREDENTIALS).answeredBy(SIGN_IN);
    }

    /** The game's own goal decides, not another app's page: unmet after the press, answered and pressed again. */
    @Test
    void aGoalLeftUnmetIsAnsweredThePressMadeAgainAndThenItsCallRuns() {
        Game game = new Game();
        game.unmet = true;
        List<String> called = new ArrayList<>();
        Do linking = Do.press(click("link")).then(PICKER).ifUnmet().answeredBy(SIGN_IN);

        Optional<ThenCall.Failure> failed = ThenCall.failed(linking, game, calls(called, new CallResult.Done()), WATCH);

        assertTrue(failed.isEmpty(), "answered and done: " + failed);
        assertEquals(List.of("sign-in", "picker"), called);
        assertEquals(1, game.presses, "pressed once more after the answer");
        assertEquals(1, game.backs, "walked back before the press again");

        Game met = new Game();
        List<String> calledMet = new ArrayList<>();
        assertTrue(ThenCall.failed(linking, met, calls(calledMet, new CallResult.Done()), WATCH).isEmpty());
        assertEquals(List.of("picker"), calledMet, "a met goal calls only the press's own bot");
        assertEquals(0, met.presses);
    }

    /** A press that led out of the game, another app's page over it: the called bot has it before any goal is read. */
    @Test
    void aPressThatLeftTheGameIsAnsweredFirst() {
        Game game = new Game();
        game.off = true;
        List<String> called = new ArrayList<>();
        Do linking = Do.press(click("link")).then(PICKER).ifUnmet().answeredBy(SIGN_IN);

        Optional<ThenCall.Failure> failed = ThenCall.failed(linking, game, calls(called, new CallResult.Done()), WATCH);

        assertTrue(failed.isEmpty(), "answered and done: " + failed);
        assertEquals(List.of("sign-in", "picker"), called);
        assertEquals(1, game.backs, "walked back to the press's screen after the call");
        assertEquals(1, game.presses, "pressed once more");
    }

    /**
     * A still game is read once however long the watch: a frame like the one read last reads the same. A frame that
     * did not read is read again.
     */
    @Test
    void aFrameLikeTheLastIsNotReadAgain() {
        Game still = new Game();
        still.still = true;
        assertFalse(ThenCall.shown(NO_CREDENTIALS, still, Duration.ofMillis(800)));
        assertEquals(1, still.looks);

        Game unread = new Game();
        unread.still = true;
        unread.unreadable = true;
        assertFalse(ThenCall.shown(NO_CREDENTIALS, unread, Duration.ofMillis(800)));
        assertTrue(unread.looks > 1, "an unread frame is tried again");
    }

    /**
     * The page a ranked press led to showed without its spent words: the watch ends there, where it watched its whole
     * three windows (2026-12-15); words on the page before it still spend the way.
     */
    @Test
    void theSpentWatchEndsOnceTheNextPageShowsWithoutTheWords() {
        SpentWays.forget();
        try {
            Do choosing = Do.pressFirst(RanksTest.Running::ways, RanksTest.Way.SMS_CODE, click("sms"))
                    .or(RanksTest.Way.BACKUP_CODE, click("backup"))
                    .spentIf(Words.of("Too many failed attempts"));
            SpentWays.pressed(RanksTest.Way.SMS_CODE);
            Game next = new Game().reads("Loading").reads("Enter the code");
            next.movedFrom = 2;

            long start = System.nanoTime();
            assertTrue(ThenCall.failed(choosing, next, calls(new ArrayList<>(), new CallResult.Done()),
                    Duration.ofSeconds(5)).isEmpty());
            assertEquals(3, next.looks, "the watch ended on the next page's second look");
            assertTrue(System.nanoTime() - start < Duration.ofSeconds(5).toNanos());
            assertFalse(SpentWays.spent(RanksTest.Way.SMS_CODE));

            Game locked = new Game().reads("Too many failed attempts");
            locked.movedFrom = 1;
            assertTrue(ThenCall.failed(choosing, locked, calls(new ArrayList<>(), new CallResult.Done()),
                    Duration.ofSeconds(5)).isPresent(), "words on the frame win over the move");
        } finally {
            SpentWays.forget();
        }
    }

    /**
     * Google's two-step list (2026-12-12): SMS pressed, its page says too many codes were asked. The way is spent for
     * the run and the press fails, so the next ranked press takes the next way; words that never show spend nothing.
     */
    @Test
    void wordsShownAfterARankedPressSpendTheWayPressedForTheRun() {
        SpentWays.forget();
        try {
            Do choosing = Do.pressFirst(RanksTest.Running::ways, RanksTest.Way.SMS_CODE, click("sms"))
                    .or(RanksTest.Way.BACKUP_CODE, click("backup"))
                    .spentIf(Words.of("Too many failed attempts"));
            assertTrue(choosing.spends());

            SpentWays.pressed(RanksTest.Way.SMS_CODE);
            Game quiet = new Game();
            assertTrue(ThenCall.failed(choosing, quiet, calls(new ArrayList<>(), new CallResult.Done()), WATCH)
                    .isEmpty());
            assertFalse(SpentWays.spent(RanksTest.Way.SMS_CODE), "no words, nothing spent");

            Game locked = new Game().reads("Choose how you want to sign in").reads("Too many failed attempts");
            Optional<ThenCall.Failure> failed = ThenCall.failed(choosing, locked, calls(new ArrayList<>(),
                    new CallResult.Done()), WATCH);

            assertTrue(failed.orElseThrow().why().contains("SMS_CODE is spent"), failed.toString());
            assertTrue(failed.get().waySpent(), "a way spent is no failure to retry later");
            assertTrue(SpentWays.spent(RanksTest.Way.SMS_CODE));
            assertFalse(SpentWays.spent(RanksTest.Way.BACKUP_CODE));
            Do leaving = Do.pressFirst(RanksTest.Running::ways, RanksTest.Way.BACKUP_CODE, click("another"))
                    .staysFor(RanksTest.Way.SMS_CODE);
            assertEquals(List.of(RanksTest.Way.BACKUP_CODE), Ranks.before(SpentWays.unspent(
                            List.of(RanksTest.Way.SMS_CODE, RanksTest.Way.BACKUP_CODE)), leaving.ranked()).stream()
                    .map(Do.Way::constant).toList(), "a spent stay cuts nothing");
            assertEquals(0, locked.presses, "nothing pressed again");
            assertThrows(IllegalStateException.class, () -> Do.press(click("sms")).spentIf(NO_CREDENTIALS));
        } finally {
            SpentWays.forget();
        }
    }

    /** No way pressed that the words could newly spend: no next way to take, so the press failed as any other does. */
    @Test
    void wordsThatSpendNoNewWayAreAFailureLikeAnyOther() {
        SpentWays.forget();
        try {
            Do choosing = Do.pressFirst(RanksTest.Running::ways, RanksTest.Way.SMS_CODE, click("sms"))
                    .or(RanksTest.Way.BACKUP_CODE, click("backup"))
                    .spentIf(Words.of("Too many failed attempts"));
            Function<CalledBot, CallResult> none = calls(new ArrayList<>(), new CallResult.Done());

            assertFalse(ThenCall.failed(choosing, new Game().reads("Too many failed attempts"), none, WATCH)
                    .orElseThrow().waySpent(), "no way was pressed");

            SpentWays.pressed(RanksTest.Way.SMS_CODE);
            assertTrue(ThenCall.failed(choosing, new Game().reads("Too many failed attempts"), none, WATCH)
                    .orElseThrow().waySpent());
            assertFalse(ThenCall.failed(choosing, new Game().reads("Too many failed attempts"), none, WATCH)
                    .orElseThrow().waySpent(), "spent already");
        } finally {
            SpentWays.forget();
        }
    }

    /** The last way of its order: spent too, and with none to take next the press failed, for its retry to say when. */
    @Test
    void theLastWaySpentIsAFailureLikeAnyOther() {
        SpentWays.forget();
        try {
            Do choosing = Do.pressFirst(RanksTest.Running::ways, RanksTest.Way.SMS_CODE, click("sms"))
                    .or(RanksTest.Way.BACKUP_CODE, click("backup"))
                    .spentIf(Words.of("Too many failed attempts"));
            Game game = new Game().reads("Too many failed attempts");
            game.order = List.of(RanksTest.Way.SMS_CODE);
            SpentWays.pressed(RanksTest.Way.SMS_CODE);

            ThenCall.Failure failed = ThenCall.failed(choosing, game,
                    calls(new ArrayList<>(), new CallResult.Done()), WATCH).orElseThrow();

            assertFalse(failed.waySpent(), "no way is left to take at once");
            assertTrue(failed.why().endsWith("SMS_CODE is spent for this run, and no way is left after it"), failed.why());
            assertTrue(SpentWays.spent(RanksTest.Way.SMS_CODE));
        } finally {
            SpentWays.forget();
        }
    }

    /** The words of the way spent are gone before the next is pressed, or they would spend that one too. */
    @Test
    void theWordsOfASpentWayAreWaitedOut() {
        SpentWays.forget();
        try {
            Do choosing = Do.pressFirst(RanksTest.Running::ways, RanksTest.Way.SMS_CODE, click("sms"))
                    .or(RanksTest.Way.BACKUP_CODE, click("backup"))
                    .spentIf(Words.of("Too many failed attempts"));
            String words = "Too many failed attempts";
            Game game = new Game().reads(words).reads(words).reads(words).reads("Choose a way");
            SpentWays.pressed(RanksTest.Way.SMS_CODE);

            assertTrue(ThenCall.failed(choosing, game, calls(new ArrayList<>(), new CallResult.Done()),
                    Duration.ofSeconds(10)).orElseThrow().waySpent());

            assertEquals(4, game.looks, "looked until a frame without them");
        } finally {
            SpentWays.forget();
        }
    }

    @Test
    void wordsSeenOnceAreAnsweredThePressMadeAgainAndThenItsCallRuns() {
        Game game = new Game().reads(TOAST);
        List<String> called = new ArrayList<>();

        Optional<ThenCall.Failure> failed = ThenCall.failed(linking(), game,
                calls(called, new CallResult.Done()), WATCH);

        assertTrue(failed.isEmpty(), "answered and done: " + failed);
        assertEquals(List.of("sign-in", "picker"), called, "the answering bot first, then the press's own call");
        assertEquals(1, game.presses, "pressed once more after the answer");
    }

    @Test
    void wordsThatNeverShowLeaveTheCallAsItWasWithinTheWindow() {
        Game game = new Game();
        List<String> called = new ArrayList<>();

        long start = System.nanoTime();
        Optional<ThenCall.Failure> failed = ThenCall.failed(linking(), game,
                calls(called, new CallResult.Done()), WATCH);
        long tookMs = Duration.ofNanos(System.nanoTime() - start).toMillis();

        assertTrue(failed.isEmpty());
        assertEquals(List.of("picker"), called, "only the press's own call");
        assertEquals(0, game.presses, "nothing pressed again");
        assertTrue(tookMs < WATCH.toMillis() + 1000, "no wait past the window: " + tookMs + " ms");
    }

    @Test
    void wordsShownAgainAfterTheAnswerFailThePressWithNoThirdPress() {
        Game game = new Game().reads(TOAST).reads(TOAST);
        List<String> called = new ArrayList<>();

        Optional<ThenCall.Failure> failed = ThenCall.failed(linking(), game,
                calls(called, new CallResult.Done()), WATCH);

        assertEquals(Optional.of(new ThenCall.Failure("\"No credentials available\" shown again after sign-in", false)),
                failed);
        assertEquals(1, game.presses, "pressed again once, never a third time");
        assertEquals(List.of("sign-in"), called, "the press's own call does not run after a failure");
    }

    @Test
    void anAnswerThatFailsFailsThePressWithItsWords() {
        Game game = new Game().reads(TOAST);
        List<String> called = new ArrayList<>();

        Optional<ThenCall.Failure> failed = ThenCall.failed(linking(), game,
                calls(called, new CallResult.Failed("no account")), WATCH);

        assertTrue(failed.orElseThrow().why().startsWith("sign-in "), failed.toString());
        assertTrue(failed.get().why().contains("no account"), failed.toString());
        assertEquals(0, game.presses, "nothing pressed after a failed answer");
    }

    @Test
    void anAnswerThatWasStoppedStopsTheRunAndPressesNothingMore() {
        Game game = new Game().reads(TOAST);
        List<String> called = new ArrayList<>();

        assertThrows(RuntimeException.class,
                () -> ThenCall.failed(linking(), game, calls(called, new CallResult.Stopped()), WATCH));
        assertEquals(0, game.presses);
        assertEquals(List.of("sign-in"), called);
    }

    @Test
    void wordsAnsweredWithNoCallOfItsOwnEndDone() {
        Do action = Do.press(click("link")).ifShown(NO_CREDENTIALS).answeredBy(SIGN_IN);
        Game game = new Game().reads(TOAST);
        List<String> called = new ArrayList<>();

        Optional<ThenCall.Failure> failed = ThenCall.failed(action, game, calls(called, new CallResult.Done()), WATCH);

        assertTrue(failed.isEmpty(), "done: " + failed);
        assertEquals(List.of("sign-in"), called);
        assertEquals(1, game.presses);
    }

    @Test
    void aFrameThatDoesNotReadIsNotShownAndFailsNothing() {
        Game game = new Game();
        game.unreadable = true;
        List<String> called = new ArrayList<>();

        Optional<ThenCall.Failure> failed = ThenCall.failed(linking(), game,
                calls(called, new CallResult.Done()), WATCH);

        assertTrue(failed.isEmpty());
        assertEquals(List.of("picker"), called);
        assertEquals(0, game.presses);
        assertTrue(game.looks <= 3, "a frame that does not read is waited after, not spun on: " + game.looks);
    }

    /** The page a press led to has loaded: read of where the run is, a window over the page being that place. */
    @Test
    void movedOnIsReadOfTheWindowThePressWasMadeOn(@TempDir Path pictures) {
        WindowGame game = new WindowGame(pictures);
        try {
            ThenCall.Answering onWindow = ThenCall.Answering.of(Optional::empty, () -> true, "ITEM_INFO");
            ThenCall.Answering onHome = ThenCall.Answering.of(Optional::empty, () -> true, "HOME");
            ThenCall.Answering onOffer = ThenCall.Answering.of(Optional::empty, () -> true, "OFFER");

            assertTrue(onWindow.movedOn(game.capture()), "the window closed on the page under it");
            assertFalse(onHome.movedOn(game.capture()));

            game.open.add("info");
            assertFalse(onWindow.movedOn(game.capture()), "still on it, Home in view under it");
            assertTrue(onHome.movedOn(game.capture()), "the press opened a window");

            game.open.remove("info");
            game.open.add("offer");
            assertFalse(onHome.movedOn(game.capture()), "a window that opens by itself is never the next screen");
            assertFalse(onOffer.movedOn(game.capture()), "nor is the page under one a press was made on");
        } finally {
            WindowGame.leave();
        }
    }
}
