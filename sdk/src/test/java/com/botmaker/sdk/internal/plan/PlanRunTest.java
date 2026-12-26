// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.calls.CalledBot;
import com.botmaker.bot.params.Params;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.bot.calls.Ending;
import com.botmaker.sdk.internal.host.RunCard;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Keep;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Resend;
import com.botmaker.sdk.api.screens.Retry;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.signin.Refusal;
import com.botmaker.sdk.internal.bot.BotStuckException;
import com.botmaker.sdk.internal.params.fixture.params.bot.Hero;
import com.botmaker.sdk.internal.params.fixture.params.bot.Link;
import com.botmaker.sdk.internal.plan.PlanRun.End;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A plan run against a fake game: what it walks to, presses, reads and waits for, and when it ends. */
class PlanRunTest {

    private static final Instant NOON = Instant.parse("2026-11-06T12:00:00Z");

    @TempDir
    Path dir;

    private final Map<String, Map<String, Do>> placed = new LinkedHashMap<>();
    /** Screens with a mark, each added to {@link #map()} as it is: a needs-you or a refusing one. */
    private final Map<String, Setup> marked = new LinkedHashMap<>();
    private final MovingClock clock = new MovingClock(NOON);

    /** A clock the fake game moves on as it waits. */
    private static final class MovingClock extends Clock {
        private Instant now;

        MovingClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    /**
     * The game as the run sees it: where it is, what each press comes to and what it changes, which facts each screen
     * feeds and which are fresh. It moves the clock a second at each walk and press, and by the time it idles.
     */
    private class FakeGame implements PlanRun.Game {
        String at = "HOME";
        final List<String> did = new ArrayList<>();
        final List<String> said = new ArrayList<>();
        /** What the run told BotMaker of a marked screen. */
        final List<String> told = new ArrayList<>();
        /** Each status the run told, in order. */
        final List<RunCard> statuses = new ArrayList<>();
        /** The frame's still; null when none reads. */
        byte[] still;
        int stills;
        /** Each element cut off the frame; absent when its cut fails. */
        final Map<Element, byte[]> crops = new HashMap<>();
        String place;
        /** What each element shows on the screen now. */
        final Map<Element, String> words = new HashMap<>();
        final Map<String, Pressed.Result> results = new HashMap<>();
        final Map<String, Runnable> effects = new HashMap<>();
        final Map<Method, List<String>> feeds = new HashMap<>();
        /** Each wait, the slices of one idle (each followed by a look, nothing done between) summed as one. */
        final List<Duration> idled = new ArrayList<>();
        /** When each fact was last read; one read on a screen is read when that screen is read again. */
        final Map<Method, Instant> readAt = new HashMap<>();
        /** The screens each fact is read on when that screen is read; empty: by {@link #feeds}. */
        final Map<Method, List<String>> readOn = new HashMap<>();
        int looks;
        private boolean looked;
        /** What the next watchdog checkpoint throws, once: a restart Android's dialogs owe. */
        RuntimeException owed;
        int checkpoints;

        @Override
        public void checkpoint() {
            checkpoints++;
            RuntimeException thrown = owed;
            owed = null;
            if (thrown != null) throw thrown;
        }

        @Override
        public Optional<String> where() {
            return Optional.ofNullable(at);
        }

        @Override
        public boolean walk(String screen) {
            did.add("walk " + screen);
            at = screen;
            looked = false;
            tick();
            return true;
        }

        @Override
        public Pressed.Result press(Step step) {
            did.add("press " + step.key());
            looked = false;
            tick();
            Pressed.Result result = results.getOrDefault(step.key(), Pressed.Result.DONE);
            if (result == Pressed.Result.DONE || result == Pressed.Result.LEFT) {
                effects.getOrDefault(step.key(), () -> { }).run();
            }
            return result;
        }

        @Override
        public void readAgain(String screen, Set<Method> facts) {
            did.add("read " + screen);
            looked = false;
            for (Method fact : facts) {
                if (readOn.getOrDefault(fact, feeds.getOrDefault(fact, List.of())).contains(screen)) {
                    readAt.put(fact, clock.now);
                }
            }
        }

        @Override
        public Optional<Instant> readAt(Method fact) {
            return Optional.ofNullable(readAt.get(fact));
        }

        @Override
        public boolean look() {
            looks++;
            looked = true;
            return false;
        }

        @Override
        public List<String> screensOf(Method fact) {
            return feeds.getOrDefault(fact, List.of());
        }

        @Override
        public boolean fresh(Method fact) {
            return false;
        }

        @Override
        public void idle(Duration time) {
            if (looked) idled.set(idled.size() - 1, idled.getLast().plus(time));
            else idled.add(time);
            looked = false;
            clock.now = clock.now.plus(time);
        }

        @Override
        public void say(String line, Map<String, String> values) {
            said.add(line);
        }

        @Override
        public void needsYou(NeedsYou where, String says, String shows) {
            told.add("needs-you " + where.id() + (shows == null ? "" : " " + shows));
        }

        @Override
        public Pressed.Result resend(String screen, Input input) {
            did.add("resend " + screen);
            tick();
            return Pressed.Result.DONE;
        }

        @Override
        public void tell(RunCard status) {
            statuses.add(status);
        }

        @Override
        public Optional<byte[]> still() {
            stills++;
            return Optional.ofNullable(still);
        }

        @Override
        public Optional<byte[]> crop(Element element) {
            return Optional.ofNullable(crops.get(element));
        }

        @Override
        public Optional<String> place() {
            return Optional.ofNullable(place);
        }

        @Override
        public Optional<String> words(Element element) {
            return Optional.ofNullable(words.get(element));
        }

        @Override
        public void refused(Refusal why) {
            told.add("refused " + why.id());
        }

        @Override
        public String rest(Duration time, String why) {
            told.add("rest " + time + " " + why);
            return "rested.";
        }

        @Override
        public String updateGame() {
            told.add("update");
            return "updated.";
        }

        private void tick() {
            clock.now = clock.now.plusSeconds(1);
        }
    }

    private Do on(String screen, String field, Do action) {
        placed.computeIfAbsent(screen, s -> new LinkedHashMap<>()).put(field, action);
        return action;
    }

    /** A goal met once {@code flag} is set: its own, never equal to another. */
    private static Goal metWhen(AtomicBoolean flag) {
        return Goal.of(new Condition() {
            @Override
            public Answer answer() {
                return Answer.of(flag.get());
            }
        });
    }

    /** HOME opens SHOP and ARENA, each with its way back; each holds what {@link #on} put there. */
    private ScreenGraph map() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("HOME").start(), "HOME", Map.of("shop", click("shop"), "arena", click("arena"))));
        screens.put("SHOP", screen(Setup.named("SHOP").from(ref("HOME", "shop")), "SHOP",
                Map.of("item", click("item"))));
        screens.put("ARENA", screen(Setup.named("ARENA").from(ref("HOME", "arena")), "ARENA", Map.of()));
        marked.forEach((constant, setup) -> screens.put(constant, screen(setup, constant, Map.of())));
        return ScreenGraph.of(screens);
    }

    private MapScreen screen(Setup setup, String constant, Map<String, Input> ways) {
        Map<String, Input> inputs = new LinkedHashMap<>(ways);
        Map<String, Do> actions = placed.getOrDefault(constant, Map.of());
        actions.forEach((field, action) -> inputs.put(field, action.input()));
        return new MapScreen(setup, inputs, Map.of(), Map.of(), actions);
    }

    private DoneRecords records() {
        return DoneStores.at(dir.resolve("done.json"), clock);
    }

    private PlanRun run(Plan plan, FakeGame game, DoneRecords records) {
        Function<Goal, String> names = goal -> "GOAL";
        return new PlanRun(plan, map(), records, game, names);
    }

    @Test
    void pressesTheChosenAction() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.effects.put("SHOP.sell", () -> rich.set(true));
        DoneRecords records = records();

        End end = run(Plan.of(Plan.tier(gold)), game, records).run();

        assertEquals(End.MET, end);
        assertEquals(List.of("walk SHOP", "press SHOP.sell"), game.did, "walked there, pressed once, nothing else");
        assertTrue(records.last("SHOP.sell").orElseThrow().held(), "its record kept, as worked");
        assertTrue(game.said.getFirst().startsWith("GOAL → SHOP.sell (plain, 1 screen"), game.said.getFirst());
    }

    /** An action on a window a button opens is reached and done, then the next on the page the window was over. */
    @Test
    void anActionOnAWindowIsDoneThenOneOnThePageBelow() {
        AtomicBoolean used = new AtomicBoolean();
        AtomicBoolean rich = new AtomicBoolean();
        Goal item = metWhen(used);
        Goal gold = metWhen(rich);
        marked.put("ITEM_INFO", Setup.named("Item info").overlay().from(ref("SHOP", "item")).back(click("close")));
        on("SHOP", "sell", Do.press(click("sell")).serves(gold).needs(item));
        on("ITEM_INFO", "use", Do.press(click("use")).serves(item));
        FakeGame game = new FakeGame();
        game.effects.put("ITEM_INFO.use", () -> used.set(true));
        game.effects.put("SHOP.sell", () -> rich.set(true));

        End end = run(Plan.of(Plan.tier(item), Plan.tier(gold)), game, records()).run();

        assertEquals(End.MET, end);
        assertEquals(List.of("walk ITEM_INFO", "press ITEM_INFO.use", "walk SHOP", "press SHOP.sell"),
                game.did.stream().filter(did -> !did.startsWith("read")).toList());
    }

    @Test
    void absentOnArrivalReplans() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold).first());
        on("ARENA", "fight", Do.press(click("fight")).serves(gold));
        FakeGame game = new FakeGame();
        game.results.put("SHOP.sell", Pressed.Result.ABSENT);
        game.effects.put("ARENA.fight", () -> rich.set(true));
        DoneRecords records = records();

        End end = run(Plan.of(Plan.tier(gold)), game, records).run();

        assertEquals(End.MET, end);
        assertEquals(List.of("walk SHOP", "press SHOP.sell", "walk ARENA", "press ARENA.fight"), game.did,
                "the first choice not there, the next one taken; neither throws");
        assertTrue(records.last("SHOP.sell").isEmpty(), "nothing was pressed: no record");
        assertTrue(game.said.stream().anyMatch(line -> line.startsWith("SHOP.sell was not on its screen on arrival")),
                String.join("\n", game.said));
    }

    /** A met plan ends only once its screen has nothing left to do on sight: Google services after a sign-in. */
    @Test
    void aMetPlanFinishesWhatItsScreenDoesOnSight() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame() {
            @Override
            public boolean look() {
                super.look();
                return looks <= 2;
            }
        };
        game.effects.put("SHOP.sell", () -> rich.set(true));

        assertEquals(End.MET, run(Plan.of(Plan.tier(gold)), game, records()).run());

        assertEquals(3, game.looks, "two looks pressed something, the third found nothing left");
        assertEquals(1, game.said.stream().filter(line -> line.startsWith("Every goal of the plan is met")).count());
    }

    /**
     * A run stuck asks whether the plan is met before its recovery restarts the game: Google's sign-in flow ends on the
     * home screen, which the watchdog took for the game gone (2026-12-16).
     */
    @Test
    void aPlanIsMetNowOnlyWhenEveryGoalReadsMet() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        PlanRun run = run(Plan.of(Plan.tier(gold)), new FakeGame(), records());

        assertFalse(run.metNow(), "gold not read met");
        rich.set(true);
        assertTrue(run.metNow());

        // A plan idling toward an action's due time is not met: its recovery goes on with it.
        AtomicBoolean claimed = new AtomicBoolean();
        Goal chest = metWhen(claimed);
        on("HOME", "chest", Do.press(click("chest")).serves(chest).every(Duration.ofHours(2)));
        DoneRecords records = records();
        records.done("HOME.chest", true);
        assertFalse(run(Plan.of(Plan.tier(chest)), new FakeGame(), records).metNow());
    }

    /** A window the map lacks ends the run wherever a goal or a press meets it: no catch of the plan keeps it. */
    @Test
    void theRunsFailedEndGoesThroughThePlan() {
        AtomicBoolean ends = new AtomicBoolean();
        Goal gold = Goal.of(() -> {
            if (ends.get()) throw Ending.fail("An unmapped window covers Home.");
            return false;
        });
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.effects.put("SHOP.sell", () -> ends.set(true));
        PlanRun run = run(Plan.of(Plan.tier(gold)), game, records());

        assertEquals("An unmapped window covers Home.", assertThrows(Ending.Failed.class, run::run).why());
        assertThrows(Ending.Failed.class, run::metNow);

        FakeGame pressed = new FakeGame();
        pressed.effects.put("SHOP.sell", () -> {
            throw Ending.fail("An unmapped window covers Shop.");
        });
        ends.set(false);
        assertThrows(Ending.Failed.class, run(Plan.of(Plan.tier(gold)), pressed, records())::run);
    }

    @Test
    void aMetPlanStopsLookingOnAScreenThatNeverLetsGo() {
        FakeGame game = new FakeGame() {
            @Override
            public boolean look() {
                super.look();
                return true;
            }
        };

        assertEquals(End.MET, run(Plan.of(Plan.tier(metWhen(new AtomicBoolean(true)))), game, records()).run());

        assertEquals(PlanRun.END_LOOKS, game.looks, "bounded, not a loop");
    }

    @Test
    void idlesUntilDue() {
        AtomicBoolean claimed = new AtomicBoolean();
        Goal chest = metWhen(claimed);
        on("HOME", "chest", Do.press(click("chest")).serves(chest).every(Duration.ofHours(2)));
        FakeGame game = new FakeGame();
        DoneRecords records = records();
        records.done("HOME.chest", true);
        game.effects.put("HOME.chest", () -> claimed.set(true));
        PlanRun run = run(Plan.of(Plan.tier(chest)), game, records);

        assertEquals(Optional.empty(), run.round());

        assertEquals(List.of(PlanRun.IDLE_LOOK), game.idled, "a slice of the wait, then a look at the game");
        assertEquals(1, game.looks);
        assertTrue(game.did.isEmpty(), "nothing walked or pressed while waiting");
        assertEquals(End.MET, run.run());
        assertEquals(List.of("press HOME.chest"), game.did);
        assertEquals(List.of(Duration.ofHours(2)), game.idled, "one wait in all, until the chest comes due");
        assertEquals(Duration.ofHours(2).dividedBy(PlanRun.IDLE_LOOK) + 1, game.looks,
                "looked again every slice, and once more as the plan was met");
        assertEquals(1, game.said.stream().filter(line -> line.startsWith("Every goal is met or waiting")).count(),
                "the idle said once, not each slice: " + game.said);
    }

    @Test
    void anIdleLookSeesAGoalFallBackUnmet() {
        AtomicBoolean full = new AtomicBoolean(true);
        Goal energy = metWhen(full);
        AtomicBoolean claimed = new AtomicBoolean();
        Goal chest = metWhen(claimed);
        on("HOME", "chest", Do.press(click("chest")).serves(chest).every(Duration.ofHours(2)));
        on("HOME", "refill", Do.press(click("refill")).serves(energy));
        FakeGame game = new FakeGame() {
            @Override
            public boolean look() {
                super.look();
                // What the look reads: the energy spent meanwhile.
                if (looks == 2) full.set(false);
                return false;
            }
        };
        game.effects.put("HOME.refill", () -> full.set(true));
        DoneRecords records = records();
        records.done("HOME.chest", true);
        PlanRun run = run(Plan.of(Plan.tier(energy), Plan.tier(chest)), game, records);

        run.round();
        run.round();
        run.round();

        assertEquals(List.of("press HOME.refill"), game.did, "seen by the second look, long before the chest is due");
        assertEquals(List.of(PlanRun.IDLE_LOOK.multipliedBy(2)), game.idled);
    }

    @Test
    void aCallThatDoesNotEndDoneFailsItsPress() {
        AtomicBoolean signedIn = new AtomicBoolean();
        Goal in = metWhen(signedIn);
        // No BotMaker run serves this JVM's calls: the call ends failed, as the run's host would say.
        on("HOME", "signIn", Do.press(click("signIn")).serves(in).then(CalledBot.from("com.github.x:picker:1.0"))
                .onFail(Retry.later(Duration.ofMinutes(10))));
        FakeGame game = new FakeGame();
        DoneRecords records = records();

        run(Plan.of(Plan.tier(in)), game, records).round();

        assertEquals(List.of("press HOME.signIn"), game.did, "pressed, then nothing read: the press failed");
        assertTrue(records.last("HOME.signIn").map(done -> !done.held()).orElse(false), "kept as failed");
        assertTrue(game.said.stream().anyMatch(line -> line.startsWith("HOME.signIn did not work: picker failed: calls"
                + " are served only in a BotMaker run; tried again at 2026-11-06 12:10")), String.join("\n", game.said));
    }

    @Test
    void aCallThatEndsDoneKeepsItsPress() {
        AtomicBoolean signedIn = new AtomicBoolean();
        Goal in = metWhen(signedIn);
        on("HOME", "signIn", Do.press(click("signIn")).serves(in).then(CalledBot.from("com.github.x:picker:1.0")));
        List<String> called = new ArrayList<>();
        FakeGame game = new FakeGame() {
            @Override
            public Optional<ThenCall.Failure> call(Step step) {
                called.add(step.action().then().artifactId());
                signedIn.set(true);
                return Optional.empty();
            }
        };
        DoneRecords records = records();

        assertEquals(End.MET, run(Plan.of(Plan.tier(in)), game, records).run());

        assertEquals(List.of("picker"), called, "called once, after its press");
        assertTrue(records.last("HOME.signIn").orElseThrow().held(), "kept as worked");
    }

    @Test
    void aSpentWayKeepsNoFailedRecordAndTheNextWayIsPressedAtOnce() {
        AtomicBoolean signedIn = new AtomicBoolean();
        Goal in = metWhen(signedIn);
        on("HOME", "chooseWay", Do.press(click("sms")).serves(in));
        FakeGame game = new FakeGame() {
            int calls;

            @Override
            public Optional<ThenCall.Failure> call(Step step) {
                if (++calls == 1) return Optional.of(new ThenCall.Failure("SMS_CODE is spent", true));
                signedIn.set(true);
                return Optional.empty();
            }
        };
        DoneRecords records = records();
        PlanRun run = run(Plan.of(Plan.tier(in)), game, records);

        run.round();
        assertTrue(records.last("HOME.chooseWay").isEmpty(), "a way spent is no failed press");
        assertTrue(game.said.getLast().startsWith("HOME.chooseWay did not work: SMS_CODE is spent; tried again now"),
                game.said.getLast());

        assertEquals(End.MET, run.run());
        assertEquals(List.of("press HOME.chooseWay", "press HOME.chooseWay"), game.did);
        assertTrue(game.idled.stream().allMatch(idle -> idle.compareTo(PlanRun.PRESS_GAP) <= 0),
                "no wait but the gap between two presses: " + game.idled);
    }

    @Test
    void anActionWithNoCallCallsNothing() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.effects.put("HOME.sell", () -> rich.set(true));

        assertEquals(End.MET, run(Plan.of(Plan.tier(gold)), game, records()).run());
        ThenCall.Answering none = ThenCall.Answering.of(Optional::empty, () -> false);
        assertTrue(ThenCall.failed(Do.press(click("sell")), none).isEmpty(), "no call, nothing failed");
    }

    @Test
    void failedCheckRetriesLater() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("HOME", "sell", Do.press(click("sell")).serves(gold).checks(Condition.of(rich::get))
                .onFail(Retry.later(Duration.ofMinutes(10))));
        FakeGame game = new FakeGame();
        DoneRecords records = records();
        PlanRun run = run(Plan.of(Plan.tier(gold)), game, records);

        run.round();
        assertTrue(records.last("HOME.sell").map(done -> !done.held()).orElse(false), "kept as failed");
        assertTrue(game.said.stream().anyMatch(line -> line.startsWith("HOME.sell did not work: its check said no;"
                + " tried again at 2026-11-06 12:10")), String.join("\n", game.said));

        game.effects.put("HOME.sell", () -> rich.set(true));
        run.round();
        assertEquals(List.of(PlanRun.IDLE_LOOK), game.idled, "waits for its retry, nothing pressed meanwhile");
        assertEquals(End.MET, run.run());
        assertEquals(List.of("press HOME.sell", "press HOME.sell"), game.did, "a bot method's check reads no fact");
        assertEquals(List.of(Duration.ofMinutes(10).minusSeconds(1)), game.idled,
                "one wait in all, until its retry, timed from the press's start, a second before it ended");
    }

    @Test
    void unknownFactReadFirst() throws ReflectiveOperationException {
        // Unknown whatever the level reads; the level is what it reads.
        Goal hero = Goal.of(Condition.any(() -> Answer.UNKNOWN, Need.atLeast(Hero::level, 1_000_000)));
        on("ARENA", "fight", Do.press(click("fight")).serves(hero).once());
        FakeGame game = new FakeGame();
        Method level = Hero.class.getMethod("level");
        game.feeds.put(level, List.of("SHOP"));
        PlanRun run = run(Plan.of(Plan.tier(hero)), game, records());

        run.round();
        assertEquals(List.of("walk SHOP"), game.did, "SHOP is one step off the way to ARENA: read there first");
        assertTrue(game.said.getFirst().startsWith("level is unknown: read it on SHOP first"), game.said.getFirst());

        run.round();
        run.round();
        assertEquals(List.of("walk SHOP", "walk ARENA", "press ARENA.fight", "read ARENA"), game.did,
                "gone to read once, then the action, unknown still counting as possible");
    }

    @Test
    void aFactNoReadoutFeedsIsNeverGoneToRead() {
        Goal hero = Goal.of(Condition.any(() -> Answer.UNKNOWN, Need.atLeast(Hero::level, 1_000_000)));
        on("ARENA", "fight", Do.press(click("fight")).serves(hero).once());
        FakeGame game = new FakeGame();

        run(Plan.of(Plan.tier(hero)), game, records()).round();

        assertEquals(List.of("walk ARENA", "press ARENA.fight", "read ARENA"), game.did,
                "the goal's fact read again where the press left it, never gone to");
    }

    @Test
    void aGoalNothingCanEverDoStopsThePlan() {
        AtomicBoolean never = new AtomicBoolean();
        Goal stuck = metWhen(never);
        on("HOME", "once", Do.press(click("once")).serves(stuck).once());
        FakeGame game = new FakeGame();
        DoneRecords records = records();
        records.done("HOME.once", true);

        End end = run(Plan.of(Plan.tier(stuck)), game, records).run();

        assertEquals(End.STUCK, end);
        assertTrue(game.did.isEmpty());
        assertTrue(game.said.getLast().startsWith("Nothing can be done for GOAL (HOME.once blocked: done for good)"),
                game.said.getLast());
    }

    @Test
    void aPressLeftOnAnotherScreenWorksWhenItsCheckHolds() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("HOME", "sell", Do.press(click("sell")).serves(gold).checks(Condition.of(rich::get)));
        FakeGame game = new FakeGame();
        game.results.put("HOME.sell", Pressed.Result.LEFT);
        game.effects.put("HOME.sell", () -> rich.set(true));
        DoneRecords records = records();

        assertEquals(End.MET, run(Plan.of(Plan.tier(gold)), game, records).run());

        assertTrue(records.last("HOME.sell").orElseThrow().held(), "a check that holds wins over the screen left on");
    }

    @Test
    void aStuckWalkLeavesTheActionBe() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                did.add("walk " + screen);
                throw new IllegalStateException("stuck");
            }
        };
        PlanRun run = run(Plan.of(Plan.tier(gold)), game, records());

        assertThrows(IllegalStateException.class, run::round, "the throw goes on to the run's recovery");
        run.round();

        assertEquals(List.of("walk SHOP"), game.did, "not walked into again at once");
        assertEquals(List.of(PlanRun.IDLE_LOOK), game.idled, "it waits out the hold, looking again meanwhile");
    }

    /**
     * A walk that got stuck says nothing of the way from a screen the run had not reached when it held the action off:
     * the game loading at the start (2026-12-06, Google's sign-in on a copy still booting) must not keep the run off
     * its first choice once it stands somewhere new.
     */
    @Test
    void aStuckWalksHoldEndsOnAScreenNewSinceIt() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        AtomicBoolean stuckOnce = new AtomicBoolean(true);
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                if (stuckOnce.getAndSet(false)) {
                    did.add("stuck " + screen);
                    throw new IllegalStateException("stuck");
                }
                return super.walk(screen);
            }
        };
        PlanRun run = run(Plan.of(Plan.tier(gold)), game, records());

        assertThrows(IllegalStateException.class, run::round);
        game.at = "ARENA";
        run.round();

        assertEquals(List.of("stuck SHOP", "walk SHOP"), game.did.subList(0, 2), "walked to again from a new screen");
    }

    @Test
    void aStuckWalksHoldStaysOnTheScreenItGotStuckOn() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                did.add("stuck " + screen);
                at = "ARENA";
                throw new IllegalStateException("stuck on the way");
            }
        };
        PlanRun run = run(Plan.of(Plan.tier(gold)), game, records());

        assertThrows(IllegalStateException.class, run::round);
        run.round();

        assertEquals(List.of("stuck SHOP"), game.did, "the screen it got stuck on lifts nothing");
    }

    @Test
    void aReadingNotReachedIsNoDetour() {
        Goal hero = Goal.of(Condition.any(() -> Answer.UNKNOWN, Need.atLeast(Hero::level, 1_000_000)));
        on("ARENA", "fight", Do.press(click("fight")).serves(hero).once());
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                if (screen.equals("SHOP")) {
                    did.add("refused SHOP");
                    return false;
                }
                return super.walk(screen);
            }
        };
        game.feeds.put(levelMethod(), List.of("SHOP"));

        run(Plan.of(Plan.tier(hero)), game, records()).round();

        assertEquals(List.of("refused SHOP", "walk ARENA", "press ARENA.fight", "read ARENA"), game.did,
                "the way to the reading shut: the action is done this round");
    }

    private static Method levelMethod() {
        try {
            return Hero.class.getMethod("level");
        } catch (NoSuchMethodException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void anActionNotReachedIsLeftBe() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                did.add("walk " + screen);
                return false;
            }
        };
        PlanRun run = run(Plan.of(Plan.tier(gold)), game, records());

        run.round();
        run.round();

        assertEquals(List.of("walk SHOP"), game.did, "not walked to again at once");
        assertEquals(List.of(PlanRun.IDLE_LOOK), game.idled, "it waits out the hold instead, looking again meanwhile");
    }

    /** A walk handed back on a screen only the user answers holds nothing off: the next round asks them. */
    @Test
    void aWalkStoppedByAScreenThatNeedsTheUserHoldsNothingOff() {
        marked.put("PHONE", Setup.named("Check your phone").needsYou(NeedsYou.ELSEWHERE));
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        AtomicBoolean answered = new AtomicBoolean();
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                if (answered.get()) return super.walk(screen);
                did.add("walk " + screen);
                at = "PHONE";
                return false;
            }
        };
        PlanRun run = run(Plan.of(Plan.tier(gold)), game, records());

        run.round();
        run.round();

        assertEquals(List.of("needs-you elsewhere"), game.told, "asked on the round after the walk");

        answered.set(true);
        game.at = "HOME";
        run.round();

        assertEquals(List.of("walk SHOP", "walk SHOP", "press SHOP.sell"), game.did.subList(0, 3),
                "walked to again at once, not held off");
    }

    /**
     * A walk stopped on a screen only the user answers, who answered before the run looked again: the game shows
     * another screen now, and still nothing is held off (Check your phone answered within the second, 2026-12-07).
     */
    @Test
    void aWalkHandedToTheUserWhoAnsweredAtOnceHoldsNothingOff() {
        marked.put("PHONE", Setup.named("Check your phone").needsYou(NeedsYou.ELSEWHERE));
        Goal gold = metWhen(new AtomicBoolean());
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        AtomicBoolean walked = new AtomicBoolean();
        AtomicBoolean stoppedOnUser = new AtomicBoolean();
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                stoppedOnUser.set(false);
                if (walked.getAndSet(true)) return super.walk(screen);
                did.add("walk " + screen);
                // The walk stopped on PHONE; the user answered at once, and the game is past it by the next look.
                stoppedOnUser.set(true);
                at = "HOME";
                return false;
            }

            @Override
            public boolean walkNeedsYou() {
                return stoppedOnUser.get();
            }
        };
        PlanRun run = run(Plan.of(Plan.tier(gold)), game, records());

        run.round();
        run.round();

        assertTrue(game.said.stream().noneMatch(line -> line.contains("cannot be reached now")),
                String.join("\n", game.said));
        assertEquals(List.of("walk SHOP", "walk SHOP", "press SHOP.sell"), game.did.subList(0, 3),
                "walked to again at once, not held off");
    }

    /** The user moved the game on while the run waited out a hold: the hold was about a page no longer up. */
    @Test
    void whatWasLeftBeIsChosenAgainOnceTheGameMovesWhileTheRunWaits() {
        Goal never = metWhen(new AtomicBoolean());
        on("HOME", "tap", Do.press(click("tap")).serves(never));
        // A screen with nothing to do, and no way from it to HOME.
        on("OTHER", "look", Do.press(click("look")).serves(metWhen(new AtomicBoolean(true))));
        FakeGame game = new FakeGame();
        PlanRun run = run(Plan.of(Plan.tier(never)), game, records());
        for (int i = 0; i < PlanRun.REPEATS; i++) run.round();
        run.round();
        run.round();
        assertEquals(PlanRun.REPEATS, game.did.size(), "left be: it waits");
        assertTrue(game.said.stream().noneMatch(line -> line.contains("while the run waited")), String.join("\n", game.said));

        game.at = "OTHER";
        run.round();
        assertTrue(game.said.contains("The game went to OTHER while the run waited: what was left be is chosen again."),
                String.join("\n", game.said));
        assertEquals("press HOME.tap", game.did.getLast(), "chosen again at once, not once the hold is over");
        assertEquals(PlanRun.REPEATS + 1, game.did.stream().filter("press HOME.tap"::equals).count(), game.did.toString());
    }

    @Test
    void aPressThatMeetsNothingIsLeftBeAfterThreeInARow() {
        Goal never = metWhen(new AtomicBoolean());
        on("HOME", "tap", Do.press(click("tap")).serves(never));
        FakeGame game = new FakeGame();
        PlanRun run = run(Plan.of(Plan.tier(never)), game, records());

        for (int i = 0; i < PlanRun.REPEATS; i++) run.round();
        assertEquals(List.of("press HOME.tap", "press HOME.tap", "press HOME.tap"), game.did);
        assertTrue(game.said.getLast().startsWith("HOME.tap was pressed 3 times in a row and GOAL is still not met"),
                game.said.getLast());
        assertTrue(game.idled.stream().allMatch(PlanRun.PRESS_GAP::equals) && game.idled.size() == 2,
                "a second between presses, none before the first: " + game.idled);

        run.round();
        assertEquals(3, game.did.size(), "left be: nothing pressed");
        assertEquals(PlanRun.IDLE_LOOK, game.idled.getLast());
    }

    @Test
    void aNeedSayingNoWaitsInsteadOfStopping() {
        AtomicInteger gems = new AtomicInteger(10);
        AtomicBoolean full = new AtomicBoolean();
        Goal energy = metWhen(full);
        on("HOME", "buyEnergy", Do.press(click("buyEnergy")).serves(energy)
                .needs(Condition.of(() -> gems.get() >= 50)));
        FakeGame game = new FakeGame();
        game.effects.put("HOME.buyEnergy", () -> full.set(true));
        PlanRun run = run(Plan.of(Plan.tier(energy)), game, records());

        assertEquals(Optional.empty(), run.round(), "too few gems for now: no end");
        assertEquals(List.of(PlanRun.IDLE_LOOK), game.idled, "waits, then looks again");
        assertTrue(game.did.isEmpty());

        gems.set(60);
        assertEquals(End.MET, run.run());
        assertEquals(List.of("press HOME.buyEnergy"), game.did);
    }

    @Test
    void aTooDeepGoalBelowDoesNotStopTheTierAbove() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        Goal[] deep = new Goal[6];
        for (int i = 0; i < deep.length; i++) deep[i] = metWhen(new AtomicBoolean());
        on("HOME", "last", Do.press(click("last")).serves(deep[5]));
        for (int i = 0; i < 5; i++) on("HOME", "a" + i, Do.press(click("a" + i)).serves(deep[i]).needs(deep[i + 1]));
        FakeGame game = new FakeGame();
        game.effects.put("HOME.sell", () -> rich.set(true));
        PlanRun run = run(Plan.of(Plan.tier(gold), Plan.tier(deep[0])), game, records());

        assertEquals(Optional.empty(), run.round(), "the tier above acts");
        assertEquals(List.of("press HOME.sell"), game.did);
        assertEquals(Optional.of(End.TOO_DEEP), run.round(), "then the tier that is too deep stops the plan");
    }

    @Test
    void aPressThatLeavesTheMapIsUnprovenUntilItsCheckIsRead() {
        Goal strong = Goal.of(Need.atLeast(Hero::level, 5));
        on("ARENA", "train", Do.press(click("train")).serves(strong).checks(Need.atLeast(Hero::level, 5)).once());
        FakeGame game = new FakeGame();
        game.feeds.put(levelMethod(), List.of("HOME"));
        // The press leaves the game on no screen of the map.
        game.effects.put("ARENA.train", () -> game.at = null);
        DoneRecords records = records();
        PlanRun run = run(Plan.of(Plan.tier(strong)), game, records);

        run.round();
        assertEquals(List.of("walk ARENA", "press ARENA.train"), game.did, "nothing read off no screen");
        assertTrue(records.last("ARENA.train").isEmpty(), "no success kept on a reading older than the press");
        assertTrue(game.said.getLast().startsWith("ARENA.train pressed, unproven: its check reads level"),
                game.said.getLast());

        run.round();
        assertEquals(List.of("walk ARENA", "press ARENA.train", "walk HOME", "read HOME"), game.did,
                "the next round reads the check's fact where it is fed before it plans");
        assertTrue(records.last("ARENA.train").orElseThrow().held(), "kept once read after the press");
        assertEquals(NOON.plusSeconds(1), records.last("ARENA.train").orElseThrow().at(),
                "timed by the press, not by the proof");
    }

    @Test
    void anUnprovenPressNothingCanReadKeepsNoRecordAndStopsAtTheCap() {
        Goal strong = Goal.of(Need.atLeast(Hero::level, 5));
        on("HOME", "train", Do.press(click("train")).serves(strong).checks(Need.atLeast(Hero::level, 5)));
        FakeGame game = new FakeGame();
        DoneRecords records = records();
        PlanRun run = run(Plan.of(Plan.tier(strong)), game, records);

        for (int i = 0; i < PlanRun.REPEATS + 1; i++) run.round();

        assertEquals(PlanRun.REPEATS, game.did.stream().filter("press HOME.train"::equals).count(), game.did.toString());
        assertTrue(records.last("HOME.train").isEmpty(), "never proven, never kept");
        assertTrue(game.said.stream().anyMatch(line -> line.startsWith("HOME.train's check reads level, which could"
                + " not be read again since its press: no record kept")), String.join("\n", game.said));
        assertTrue(game.said.stream().anyMatch(line -> line.startsWith("HOME.train was pressed 3 times in a row and"
                + " its check could not be read after any")), String.join("\n", game.said));
    }

    /** The level is read off HOME; the gold it is compared with is a stored value, which no screen feeds. */
    @Test
    void aCheckAgainstAStoredValueIsRecordedAfterOnePress() throws ReflectiveOperationException {
        AtomicBoolean trained = new AtomicBoolean();
        Goal strong = metWhen(trained);
        on("HOME", "train", Do.press(click("train")).serves(strong)
                .checks(Need.when(Hero::level).sameAs(Hero::gold)).once());
        FakeGame game = new FakeGame();
        game.feeds.put(levelMethod(), List.of("HOME"));
        game.readAt.put(Hero.class.getMethod("gold"), NOON.minus(Duration.ofDays(1)));
        game.effects.put("HOME.train", () -> trained.set(true));
        DoneRecords records = records();
        PlanRun run = run(Plan.of(Plan.tier(strong)), game, records);

        run.round();

        assertEquals(List.of("press HOME.train", "read HOME"), game.did);
        assertTrue(records.last("HOME.train").isPresent(), "proven by the level read since: " + game.said);
        assertTrue(game.said.stream().noneMatch(line -> line.contains("unproven")), String.join("\n", game.said));
    }

    /** The fact a screen feeds is still waited for, the stored one never named. */
    @Test
    void aCheckAgainstAStoredValueWaitsForTheFactAScreenFeeds() {
        Goal strong = Goal.of(Need.atLeast(Hero::level, 5));
        on("ARENA", "train", Do.press(click("train")).serves(strong)
                .checks(Need.when(Hero::level).sameAs(Hero::gold)).once());
        FakeGame game = new FakeGame();
        game.feeds.put(levelMethod(), List.of("HOME"));
        DoneRecords records = records();
        PlanRun run = run(Plan.of(Plan.tier(strong)), game, records);

        run.round();
        assertTrue(records.last("ARENA.train").isEmpty(), "the level was not read since the press");
        assertTrue(game.said.getLast().startsWith("ARENA.train pressed, unproven: its check reads level, not read"),
                game.said.getLast());

        run.round();
        assertTrue(records.last("ARENA.train").isPresent(), "kept once the level is read");
    }

    /** HOME.train, whose check reads a fact no screen feeds: pressed, never proven, never progress. */
    private PlanRun trainingNothingProves(FakeGame game, Duration stuckAfter) {
        Goal strong = Goal.of(Need.atLeast(Hero::level, 5));
        on("HOME", "train", Do.press(click("train")).serves(strong).checks(Need.atLeast(Hero::level, 5)));
        return new PlanRun(Plan.of(Plan.tier(strong)), map(), records(), game, goal -> "GOAL", stuckAfter);
    }

    @Test
    void actingWithNoProgressIsStuckAtStuckAfterAndHoldsTheActionOff() {
        FakeGame game = new FakeGame();
        PlanRun run = trainingNothingProves(game, Duration.ofSeconds(3));

        assertEquals(Optional.empty(), run.round(), "one second of pressing: not yet");
        BotStuckException stuck = assertThrows(BotStuckException.class, run::round);

        assertTrue(stuck.getMessage().startsWith("No progress for 0 min"), stuck.getMessage());
        assertEquals(2, game.did.stream().filter("press HOME.train"::equals).count(), game.did.toString());
        assertEquals(2, game.checkpoints, "the watchdog looked once a round that acted");
        run.round();
        assertEquals(2, game.did.stream().filter("press HOME.train"::equals).count(),
                "held off: the recovered run does not go straight back to it");
    }

    @Test
    void aScreenChangeIsProgress() {
        FakeGame game = new FakeGame();
        PlanRun run = trainingNothingProves(game, Duration.ofSeconds(3));

        run.round();
        game.at = "SHOP";

        assertDoesNotThrow(run::round, "another screen than last round's: the clock starts over");
        assertTrue(game.did.contains("walk HOME"), game.did.toString());
    }

    @Test
    void goingBackAndForthBetweenTwoScreensIsNoProgress() {
        FakeGame game = new FakeGame();
        PlanRun run = trainingNothingProves(game, Duration.ofSeconds(3));

        run.round();
        game.at = "SHOP";
        run.round();
        game.at = "SHOP";

        assertThrows(BotStuckException.class, run::round, "SHOP again: a screen seen since the last progress");
    }

    @Test
    void walkingARoundOfScreensAlreadySeenIsNoProgress() {
        FakeGame game = new FakeGame();
        PlanRun run = trainingNothingProves(game, Duration.ofSeconds(3));

        assertThrows(BotStuckException.class, () -> {
            for (int round = 0; round < 8; round++) {
                game.at = round % 2 == 0 ? "HOME" : "SHOP";
                run.round();
            }
        }, "HOME, SHOP, HOME, SHOP…: each screen seen since the last progress, so the clock runs on");
    }

    @Test
    void aRestartOwedWhileIdlingIsTakenAtOnce() {
        AtomicBoolean claimed = new AtomicBoolean();
        Goal chest = metWhen(claimed);
        on("HOME", "chest", Do.press(click("chest")).serves(chest).every(Duration.ofHours(2)));
        FakeGame game = new FakeGame();
        DoneRecords records = records();
        records.done("HOME.chest", true);
        PlanRun run = run(Plan.of(Plan.tier(chest)), game, records);
        game.owed = new BotStuckException("The game crashed");

        assertThrows(BotStuckException.class, run::round, "not two hours later, at the next press");
        assertEquals(List.of(PlanRun.IDLE_LOOK), game.idled);
    }

    @Test
    void aRestartTheGameOwesIsTakenInAPlanRun() {
        FakeGame game = new FakeGame();
        PlanRun run = trainingNothingProves(game, Duration.ofMinutes(10));
        BotStuckException owed = new BotStuckException("The game stopped answering");
        game.owed = owed;

        assertSame(owed, assertThrows(BotStuckException.class, run::round), "to the run's recovery, which restarts");
        assertEquals(List.of("press HOME.train", "read HOME"), game.did, "after the round's press and its reading");
    }

    @Test
    void aPressWhoseCheckIsReadWhereItLeftIsKeptAtOnce() {
        Goal strong = Goal.of(Need.atLeast(Hero::level, 5));
        on("ARENA", "train", Do.press(click("train")).serves(strong).checks(Need.atLeast(Hero::level, 5)).once());
        FakeGame game = new FakeGame();
        game.feeds.put(levelMethod(), List.of("ARENA"));
        DoneRecords records = records();

        run(Plan.of(Plan.tier(strong)), game, records).round();

        assertTrue(records.last("ARENA.train").orElseThrow().held(), "read again on ARENA after the press: proven");
    }

    @Test
    void anActionOnTheWayFirstOnArrivalLeavesTheActionAChoice() {
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        AtomicBoolean open = new AtomicBoolean();
        AtomicBoolean got = new AtomicBoolean();
        Goal bonus = metWhen(got);
        on("SHOP", "sell", Do.press(click("sell")).serves(gold));
        // Only arriving shows the bonus can be taken.
        on("SHOP", "bonus", Do.press(click("bonus")).serves(bonus).needs(Condition.of(open::get)).first());
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                open.set(true);
                return super.walk(screen);
            }
        };
        game.effects.put("SHOP.sell", () -> rich.set(true));
        game.effects.put("SHOP.bonus", () -> got.set(true));

        End end = run(Plan.of(Plan.tier(gold), Plan.tier(bonus)), game, records()).run();

        assertEquals(End.MET, end);
        assertEquals(List.of("walk SHOP", "press SHOP.bonus", "press SHOP.sell"), game.did,
                "the bonus first, then the action the walk came for, never left be");
        assertTrue(game.said.stream().noneMatch(line -> line.contains("left be")), String.join("\n", game.said));
        assertTrue(game.said.contains("SHOP.bonus goes first once there; SHOP.sell after it."),
                String.join("\n", game.said));
    }

    /** A press that held counts its goal of facts met until one is read: the tier below goes on, nothing pressed twice. */
    @Test
    void aGoalOfFactsCountsAsMetAfterAPressUntilItsFactIsRead() throws ReflectiveOperationException {
        Goal hero = Goal.of(Need.atLeast(Hero::level, 1_000_000));
        AtomicBoolean tapped = new AtomicBoolean();
        Goal below = metWhen(tapped);
        on("ARENA", "fight", Do.press(click("fight")).serves(hero));
        // A last resort, so it is not done on the way to the fight.
        on("HOME", "tap", Do.press(click("tap")).serves(below).last());
        FakeGame game = new FakeGame();
        game.effects.put("HOME.tap", () -> tapped.set(true));
        PlanRun run = run(Plan.of(Plan.tier(hero), Plan.tier(below)), game, records());

        run.round();
        run.round();
        assertEquals(List.of("walk ARENA", "press ARENA.fight", "read ARENA", "walk HOME", "press HOME.tap"), game.did,
                "the fight assumed to have done its work: the tier below next, the fight not pressed again");

        run.round();
        assertTrue(game.said.getLast().startsWith("Every goal is met or waiting, GOAL only as assumed after a press"),
                game.said.getLast());
        run.round();
        assertEquals(List.of("press ARENA.fight", "read ARENA"), game.did.subList(game.did.size() - 2, game.did.size()),
                "planned again from what the game says: not met");

        // Its fact read after the press: what was read rules at once.
        game.readAt.put(Hero.class.getMethod("level"), clock.now.plusSeconds(1));
        clock.now = clock.now.plusSeconds(2);
        long presses = game.did.stream().filter("press ARENA.fight"::equals).count();
        run.round();
        assertEquals(presses + 1, game.did.stream().filter("press ARENA.fight"::equals).count(),
                "the reading says no: pressed again");
    }

    /** A reading taken while the action still takes its time shows the game before its effect: the goal stays met. */
    @Test
    void aReadingWhileTheActionTakesItsTimeEndsNoAssumption() throws ReflectiveOperationException {
        Goal hero = Goal.of(Need.atLeast(Hero::level, 1_000_000));
        AtomicBoolean tapped = new AtomicBoolean();
        Goal below = metWhen(tapped);
        on("ARENA", "fight", Do.press(click("fight")).serves(hero).takes(Duration.ofSeconds(40)));
        on("HOME", "tap", Do.press(click("tap")).serves(below).last());
        FakeGame game = new FakeGame();
        game.readOn.put(Hero.class.getMethod("level"), List.of("ARENA"));
        game.effects.put("HOME.tap", () -> tapped.set(true));
        PlanRun run = run(Plan.of(Plan.tier(hero), Plan.tier(below)), game, records());

        run.round();
        assertTrue(game.readAt.containsKey(Hero.class.getMethod("level")), "read where the fight left the game");
        run.round();
        assertEquals(List.of("walk ARENA", "press ARENA.fight", "read ARENA", "walk HOME", "press HOME.tap"), game.did,
                "read mid-fight: the fight not pressed again");
    }

    /** An action done for good leaves a goal no fact tells as its check says: nothing assumed for the rest of the run. */
    @Test
    void anActionDoneForGoodAssumesNothingOfAGoalOfNoFact() {
        Goal never = metWhen(new AtomicBoolean());
        on("HOME", "tap", Do.press(click("tap")).serves(never).once());
        FakeGame game = new FakeGame();
        PlanRun run = run(Plan.of(Plan.tier(never)), game, records());

        run.round();

        assertEquals(Optional.of(End.STUCK), run.round(), "unmet, its action done: stuck at once, not hours later");
        assertTrue(game.said.stream().noneMatch(line -> line.contains("only as assumed")), String.join("\n", game.said));
    }

    /** A goal no fact tells, served by an action with a cadence, counts as met until the action comes due again. */
    @Test
    void aGoalOfNoFactCountsAsMetUntilItsActionIsDue() {
        Goal never = metWhen(new AtomicBoolean());
        on("HOME", "tap", Do.press(click("tap")).serves(never).every(Duration.ofHours(1)));
        FakeGame game = new FakeGame();
        PlanRun run = run(Plan.of(Plan.tier(never)), game, records());

        run.round();
        run.round();
        assertTrue(game.said.getLast().startsWith("Every goal is met or waiting, GOAL only as assumed after a press"),
                "the plan does not end on an assumption: " + game.said.getLast());
        assertEquals(Optional.empty(), run.round(), "planned again: the tap waits for its hour");
        assertEquals(List.of("press HOME.tap"), game.did);
        assertEquals(List.of(PlanRun.IDLE_LOOK), game.idled);
    }

    /** A screen that refuses stops the run with its words, told once, before any goal is weighed. */
    @Test
    void aRefusingScreenStopsTheRunWithItsWords() {
        marked.put("WRONG", Setup.named("Wrong password").refuses(Refusal.WRONG_PASSWORD));
        AtomicBoolean rich = new AtomicBoolean();
        on("HOME", "sell", Do.press(click("sell")).serves(metWhen(rich)));
        FakeGame game = new FakeGame();
        game.at = "WRONG";

        assertThrows(RuntimeException.class, () -> run(Plan.of(Plan.tier(metWhen(rich))), game, records()).round());
        assertEquals(List.of("refused wrong-password"), game.told);
        assertEquals(List.of(), game.did, "nothing walked or pressed");
        assertTrue(game.said.getFirst().endsWith(Refusal.WRONG_PASSWORD.displayName()), game.said.getFirst());
    }

    /** An end screen that rests rests the run's identity, its refusal's words the reason, before it tells BotMaker. */
    @Test
    void aRestingEndScreenRestsTheIdentityThenStops() {
        marked.put("LOCKED", Setup.named("Too many attempts").refuses(Refusal.REFUSED).rests(Duration.ofHours(3)));
        AtomicBoolean rich = new AtomicBoolean();
        on("HOME", "sell", Do.press(click("sell")).serves(metWhen(rich)));
        FakeGame game = new FakeGame();
        game.at = "LOCKED";

        assertThrows(RuntimeException.class, () -> run(Plan.of(Plan.tier(metWhen(rich))), game, records()).round());
        assertEquals(List.of("rest PT3H " + Refusal.REFUSED.displayName(), "refused refused"), game.told);
        assertEquals("rested.", game.said.get(1));
        assertEquals(Duration.ofHours(3), Setup.named("x").rests(Duration.ofHours(3)).rests());
        assertNull(Setup.named("x").rests(Duration.ZERO).rests(), "a time not positive rests nothing");
    }

    /** The game's forced-update screen has the game updated, by the bot's mark, and stops the run with what was done. */
    @Test
    void aForcedUpdateScreenUpdatesAndStops() {
        marked.put("UPDATE", Setup.named("Update required").forcedUpdate());
        AtomicBoolean rich = new AtomicBoolean();
        on("HOME", "sell", Do.press(click("sell")).serves(metWhen(rich)));
        FakeGame game = new FakeGame();
        game.at = "UPDATE";

        assertThrows(RuntimeException.class, () -> run(Plan.of(Plan.tier(metWhen(rich))), game, records()).round());
        assertEquals(List.of("update"), game.told);
        assertEquals(List.of(), game.did, "nothing walked or pressed");
        assertTrue(game.said.getFirst().endsWith("forced update: updated."), game.said.getFirst());
    }

    /**
     * A screen that needs the user is told once per arrival and waited on, pressing nothing and never stuck, however
     * long it stays; once another screen shows, the run goes on.
     */
    @Test
    void aScreenThatNeedsYouIsToldOnceAndWaitedOn() {
        marked.put("PHONE", Setup.named("Check your phone").needsYou(NeedsYou.ELSEWHERE).says("Tap yes on your phone"));
        AtomicBoolean rich = new AtomicBoolean();
        Goal gold = metWhen(rich);
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.at = "PHONE";
        PlanRun run = new PlanRun(Plan.of(Plan.tier(gold)), map(), records(), game, goal -> "GOAL",
                Duration.ofMinutes(1));

        for (int i = 0; i < 100; i++) assertEquals(Optional.empty(), run.round(), "waits on the screen");
        assertEquals(List.of(), game.did, "nothing pressed while it shows");
        game.at = null;
        run.round();
        game.at = "PHONE";
        game.did.clear();
        run.round();
        assertEquals(List.of("needs-you elsewhere"), game.told, "told once, not once a look nor after a blank frame");
        assertTrue(game.statuses.getLast().isWaiting(), "the card waits again after the blank frame's round");

        game.at = "HOME";
        run.round();
        assertEquals(List.of("press HOME.sell"), game.did, "goes on once another screen shows");
        assertFalse(game.statuses.getLast().isWaiting(), "the working status takes the wait's place");

        game.at = "PHONE";
        run.round();
        assertEquals(List.of("needs-you elsewhere", "needs-you elsewhere"), game.told, "told again on a new arrival");
    }

    /**
     * A wait whose screen resends presses its input once the screen showed its time unanswered, then each such time
     * again, at most its times on one arrival; a new arrival counts afresh.
     */
    @Test
    void aWaitThatResendsPressesItsInputAtMostItsTimes() {
        marked.put("PHONE", Setup.named("Check your phone").needsYou(NeedsYou.ELSEWHERE)
                .resends(Resend.of(click("resend"), Duration.ofSeconds(10), 2)));
        Goal gold = metWhen(new AtomicBoolean());
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.at = "PHONE";
        PlanRun run = new PlanRun(Plan.of(Plan.tier(gold)), map(), records(), game, goal -> "GOAL",
                Duration.ofMinutes(1));

        for (int i = 0; i < 4; i++) run.round();
        assertEquals(List.of(), game.did, "nothing pressed before its time");
        for (int i = 0; i < 40; i++) run.round();
        assertEquals(List.of("resend PHONE", "resend PHONE"), game.did, "pressed at most its times");
        assertTrue(game.said.stream().anyMatch(line -> line.endsWith("asked again (1 of 2)")), game.said.toString());

        game.at = "HOME";
        run.round();
        game.at = "PHONE";
        game.did.clear();
        for (int i = 0; i < 8; i++) run.round();
        assertEquals(List.of("resend PHONE"), game.did, "a new arrival counts afresh");
    }

    /** A screen the resend's press showed for a moment is no answer: back on the wait, the count goes on. */
    @Test
    void aBounceAfterAResendKeepsTheCount() {
        marked.put("PHONE", Setup.named("Check your phone").needsYou(NeedsYou.ELSEWHERE)
                .resends(Resend.of(click("resend"), Duration.ofSeconds(10), 1)));
        marked.put("SENT", Setup.named("Code sent").needsYou(NeedsYou.ELSEWHERE));
        Goal gold = metWhen(new AtomicBoolean());
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.at = "PHONE";
        PlanRun run = new PlanRun(Plan.of(Plan.tier(gold)), map(), records(), game, goal -> "GOAL",
                Duration.ofMinutes(1));

        for (int i = 0; i < 6; i++) run.round();
        assertEquals(List.of("resend PHONE"), game.did);
        game.at = "SENT";
        run.round();
        game.at = "PHONE";
        for (int i = 0; i < 20; i++) run.round();
        assertEquals(List.of("resend PHONE"), game.did, "the bounce back is no new arrival: still at most once");
    }

    /**
     * A wait tells a waiting status: the author's sentence, the screen and the place, and the readout element cut off
     * the frame at full size, captioned with its words; a cut that fails gives the still and the sentence still holds.
     */
    @Test
    void aWaitTellsItsSentenceWithTheReadoutsCut() {
        Element number = Element.byId("number");
        marked.put("PHONE", Setup.named("Check your phone").needsYou(NeedsYou.ELSEWHERE).says("Tap the number on your phone")
                .shows(number));
        Goal gold = metWhen(new AtomicBoolean());
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.at = "PHONE";
        game.place = "waydroid";
        game.words.put(number, "64");
        game.crops.put(number, png(1));
        game.still = png(2);
        PlanRun run = new PlanRun(Plan.of(Plan.tier(gold)), map(), records(), game, goal -> "GOAL",
                Duration.ofMinutes(1));

        run.round();
        RunCard waiting = game.statuses.getLast();
        assertTrue(waiting.isWaiting());
        assertEquals("Tap the number on your phone", waiting.headline());
        assertEquals("waydroid", fact(waiting, "Place"));
        assertNotNull(fact(waiting, "Screen"));
        assertArrayEquals(png(1), waiting.pictures().getFirst().bytes(), "the readout's cut, not the still");
        assertEquals("64", waiting.pictures().getFirst().caption());

        game.crops.clear();
        game.words.put(number, "17");
        run.round();
        RunCard uncut = game.statuses.getLast();
        assertEquals("Tap the number on your phone", uncut.headline(), "the sentence holds without the cut");
        assertArrayEquals(png(2), uncut.pictures().getFirst().bytes(), "the still stands in for the cut");

        byte[] huge = Arrays.copyOf(png(3), 600_000);
        game.crops.put(number, huge);
        game.words.put(number, "23");
        run.round();
        assertArrayEquals(png(2), game.statuses.getLast().pictures().getFirst().bytes(),
                "a cut too big for the status: the still stands in");
    }

    /**
     * A working round tells the goal at work, the goals met of all, the screen and the place, with a still taken on a
     * screen change at most once each five seconds; an equal status is told once.
     */
    @Test
    void aWorkingRoundTellsItsGoalAndAThrottledStill() {
        Goal gold = metWhen(new AtomicBoolean());
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        on("SHOP", "buy", Do.press(click("buy")).serves(gold));
        FakeGame game = new FakeGame();
        game.at = "HOME";
        game.place = "waydroid";
        game.still = png(1);
        PlanRun run = new PlanRun(Plan.of(Plan.tier(gold)), map(), records(), game, goal -> "GOAL",
                Duration.ofMinutes(1));

        run.round();
        RunCard working = game.statuses.getLast();
        assertFalse(working.isWaiting());
        assertEquals("Working on GOAL", working.headline());
        assertEquals(0, working.done());
        assertEquals(1, working.total());
        assertEquals("waydroid", fact(working, "Place"));
        assertEquals(1, working.pictures().size());
        assertEquals(1, game.stills);

        game.at = "SHOP";
        run.round();
        assertEquals(1, game.stills, "a screen change within five seconds keeps the last still");
        clock.now = clock.now.plusSeconds(10);
        run.round();
        assertEquals(2, game.stills, "the screen it moved to is taken once five seconds have passed");
        int told = game.statuses.size();
        run.round();
        assertEquals(told, game.statuses.size(), "the same status is told once");
    }

    /** A game on no screen of the map for twenty seconds asks its user to look, with the frame. */
    @Test
    void aGameOnNoScreenLongEnoughWaitsOnItsUser() {
        Goal gold = metWhen(new AtomicBoolean());
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.at = null;
        game.still = png(1);
        PlanRun run = new PlanRun(Plan.of(Plan.tier(gold)), map(), records(), game, goal -> "GOAL",
                Duration.ofMinutes(1));

        run.round();
        assertTrue(game.statuses.stream().noneMatch(RunCard::isWaiting), "not at once");
        clock.now = clock.now.plusSeconds(21);
        run.round();
        RunCard unknown = game.statuses.getLast();
        assertEquals(PlanRun.UNKNOWN_PAGE, unknown.headline());
        assertTrue(unknown.isWaiting());
        assertEquals(1, unknown.pictures().size());
        int stills = game.stills;
        run.round();
        run.round();
        assertEquals(stills, game.stills, "the unknown page's still is taken once, not each round");
    }

    private static String fact(RunCard status, String name) {
        return status.facts().stream().filter(fact -> fact.name().equals(name)).map(RunCard.Fact::value).findFirst()
                .orElse(null);
    }

    /** A PNG's signature and one byte of its own: enough for a status's picture. */
    private static byte[] png(int mark) {
        return new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, (byte) mark};
    }

    /**
     * A screen that needs the user tells what its element shows (Google's number to tap) with the kind's words, and
     * tells again only when the words change while it waits: a resent prompt's new number.
     */
    @Test
    void aScreenThatNeedsYouTellsWhatItShowsAndANewReading() {
        Element number = Element.byId("com.google.android.gms:id/number");
        marked.put("PHONE", Setup.named("Check your phone").needsYou(NeedsYou.ELSEWHERE).shows(number));
        Goal gold = metWhen(new AtomicBoolean());
        on("HOME", "sell", Do.press(click("sell")).serves(gold));
        FakeGame game = new FakeGame();
        game.at = "PHONE";
        game.words.put(number, "64");
        PlanRun run = new PlanRun(Plan.of(Plan.tier(gold)), map(), records(), game, goal -> "GOAL",
                Duration.ofMinutes(1));

        run.round();
        run.round();
        assertEquals(List.of("needs-you elsewhere 64"), game.told, "told once while the words hold");
        assertTrue(game.said.getFirst().endsWith(marked.get("PHONE").waitWords() + ": 64"), game.said.getFirst());

        game.words.put(number, "17");
        run.round();
        assertEquals(List.of("needs-you elsewhere 64", "needs-you elsewhere 17"), game.told,
                "a new number told again");

        game.at = "HOME";
        run.round();
        assertFalse(game.statuses.getLast().isWaiting(), "leaving the screen takes the wait back");
    }

    @Test
    void aGoalKeepsItsFactTheFirstTimeItHolds() {
        ParamsMemory.startOver();
        try {
            Goal linked = Goal.of(Need.when(Link::gameId).isSet()).keeps(Keep.into(Link::boundGameId, Link::gameId));
            FakeGame game = new FakeGame();
            PlanRun run = run(Plan.of(Plan.tier(linked)), game, records());

            run.round();
            assertEquals(Optional.empty(), Params.known(Link::boundGameId), "not held yet: nothing kept");

            Params.set(Link::gameId, "ID: 8md6fubf");
            run.round();
            assertEquals(Optional.of("ID: 8md6fubf"), Params.known(Link::boundGameId));
            assertTrue(game.said.contains("Kept boundGameId ← gameId: its goal holds."), game.said.toString());

            Params.set(Link::gameId, "ID: w05kl5ge");
            run.round();
            assertEquals(Optional.of("ID: 8md6fubf"), Params.known(Link::boundGameId), "kept once, never written over");
        } finally {
            ParamsMemory.startOver();
        }
    }

    @Test
    void aGoalOnlyTheUserCanOpenWaitsForThem() {
        ParamsMemory.startOver();
        try {
            Goal linked = metWhen(new AtomicBoolean());
            on("HOME", "link", Do.press(click("link")).serves(linked).needs(Need.when(Link::boundGameId).isUnset()));
            Params.set(Link::boundGameId, "ID: 8md6fubf");
            FakeGame game = new FakeGame();
            PlanRun run = run(Plan.of(Plan.tier(linked)), game, records());

            run.round();
            run.round();

            assertTrue(game.did.isEmpty(), "never linked again: " + game.did);
            String words = "GOAL waits for you: HOME.link is held back by what boundGameId holds, and no screen reads it.";
            assertEquals(1, game.said.stream().filter(words::equals).count(), "said once: " + game.said);
            assertTrue(game.statuses.getLast().isWaiting(), "the run's card waits on its user");
        } finally {
            ParamsMemory.startOver();
        }
    }

    @Test
    void aNeedAScreenReadsIsNoWaitForTheUser() throws ReflectiveOperationException {
        ParamsMemory.startOver();
        try {
            Goal linked = metWhen(new AtomicBoolean());
            on("HOME", "link", Do.press(click("link")).serves(linked).needs(Need.when(Link::boundGameId).isUnset()));
            Params.set(Link::boundGameId, "ID: 8md6fubf");
            FakeGame game = new FakeGame();
            game.feeds.put(Link.class.getMethod("boundGameId"), List.of("SHOP"));

            run(Plan.of(Plan.tier(linked)), game, records()).round();

            assertTrue(game.said.stream().noneMatch(line -> line.contains("waits for you")), game.said.toString());
            assertFalse(game.statuses.getLast().isWaiting(), "a reading may open it: the run waits as before");
        } finally {
            ParamsMemory.startOver();
        }
    }
}
