// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.plugin.api.run.RunStatus;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.signin.Refusal;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The setup walk: its plan run until every goal that applies is met, for twenty minutes at most (2026-12-07). */
class SetupRunTest {

    private static final Instant NOON = Instant.parse("2026-12-07T12:00:00Z");

    @TempDir
    Path dir;

    private final Map<String, Do> shop = new LinkedHashMap<>();
    private final MovingClock clock = new MovingClock();
    private final AtomicBoolean ready = new AtomicBoolean(true);
    private final Goal readyGoal = flagGoal(ready);

    private static final class MovingClock extends Clock {
        Instant now = NOON;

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

    /** The game: walks and presses move the clock by {@link #step}; a press runs its effect. */
    private class FakeGame implements PlanRun.Game {
        String at = "HOME";
        Duration step = Duration.ofSeconds(1);
        final Map<String, Runnable> effects = new HashMap<>();

        @Override
        public Optional<String> where() {
            return Optional.of(at);
        }

        @Override
        public boolean walk(String screen) {
            at = screen;
            clock.now = clock.now.plus(step);
            return true;
        }

        @Override
        public Pressed.Result press(Step step) {
            clock.now = clock.now.plus(this.step);
            effects.getOrDefault(step.key(), () -> { }).run();
            return Pressed.Result.DONE;
        }

        @Override
        public void readAgain(String screen, Set<Method> facts) {}

        @Override
        public List<String> screensOf(Method fact) {
            return List.of();
        }

        @Override
        public boolean fresh(Method fact) {
            return false;
        }

        @Override
        public Optional<Instant> readAt(Method fact) {
            return Optional.empty();
        }

        @Override
        public void idle(Duration time) {
            clock.now = clock.now.plus(time);
        }

        @Override
        public boolean look() {
            return false;
        }

        @Override
        public void say(String line, Map<String, String> values) {}

        @Override
        public void checkpoint() {}

        @Override
        public void needsYou(NeedsYou where, String says, String shows) {}

        @Override
        public Pressed.Result resend(String screen, Input input) {
            return Pressed.Result.DONE;
        }

        @Override
        public void tell(RunStatus status) {}

        @Override
        public Optional<byte[]> still() {
            return Optional.empty();
        }

        @Override
        public Optional<byte[]> crop(Element element) {
            return Optional.empty();
        }

        @Override
        public Optional<String> place() {
            return Optional.empty();
        }

        @Override
        public Optional<String> words(Element element) {
            return Optional.empty();
        }

        @Override
        public void refused(Refusal why) {}

        @Override
        public String rest(Duration time, String why) {
            return "";
        }

        @Override
        public String updateGame() {
            return "";
        }
    }

    private static Goal flagGoal(AtomicBoolean flag) {
        return Goal.of(new Condition() {
            @Override
            public Answer answer() {
                return Answer.of(flag.get());
            }
        });
    }

    /** HOME opens SHOP, which holds what {@link #shop} puts there; SHOP is the ready screen when {@code shopReady}. */
    private ScreenGraph map(boolean shopReady) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", new MapScreen(Setup.named("HOME").start(), Map.of("shop", click("shop")), Map.of(),
                Map.of(), Map.of()));
        Map<String, Input> inputs = new LinkedHashMap<>();
        shop.forEach((field, action) -> inputs.put(field, action.input()));
        Setup shopSetup = Setup.named("SHOP").from(ref("HOME", "shop"));
        screens.put("SHOP", new MapScreen(shopReady ? shopSetup.ready() : shopSetup, inputs, Map.of(), Map.of(),
                shop));
        return ScreenGraph.of(screens);
    }

    private ScreenGraph map() {
        return map(false);
    }

    private SetupRun.Verdict walk(Plan authors, FakeGame game, Duration stuckAfter) {
        return SetupRun.walk(authors, readyGoal, map(), DoneStores.at(dir.resolve("done.json"), clock), game,
                goal -> "GRAPHICS", stuckAfter);
    }

    /**
     * No action serves the ready screen: the walk goes there by the map, from wherever the game opened (Sword x Staff's
     * Consent, 2026-12-07), once the author's goals leave nothing else to do.
     */
    @Test
    void theWalkGoesToTheReadyScreenByTheMap() {
        FakeGame game = new FakeGame();
        Goal onShop = Goal.of(Condition.of(() -> game.at.equals("SHOP")));

        SetupRun.Verdict verdict = SetupRun.walk(Plan.NONE, onShop, map(true),
                DoneStores.at(dir.resolve("done.json"), clock), game, goal -> "GRAPHICS", Duration.ofHours(1));

        assertEquals(new SetupRun.Met(), verdict);
        assertEquals("SHOP", game.at);
    }

    @Test
    void aReadyScreenTheWalkCannotReachIsUnmet() {
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                return false;
            }
        };
        Goal onShop = Goal.of(Condition.of(() -> game.at.equals("SHOP")));

        SetupRun.Unmet unmet = assertInstanceOf(SetupRun.Unmet.class, SetupRun.walk(Plan.NONE, onShop, map(true),
                DoneStores.at(dir.resolve("done.json"), clock), game, goal -> "GRAPHICS", Duration.ofHours(1)));

        assertTrue(unmet.why().contains("the ready screen is not met"), unmet.why());
    }

    @Test
    void aWalkThatNeverMeetsTheReadyScreenStopsAfterThreeTries() {
        int[] walks = {0};
        FakeGame game = new FakeGame() {
            @Override
            public boolean walk(String screen) {
                walks[0]++;
                return true;
            }
        };
        Goal never = Goal.of(Condition.of(() -> false));

        SetupRun.Unmet unmet = assertInstanceOf(SetupRun.Unmet.class, SetupRun.walk(Plan.NONE, never, map(true),
                DoneStores.at(dir.resolve("done.json"), clock), game, goal -> "GRAPHICS", Duration.ofHours(1)));

        assertEquals(3, walks[0]);
        assertTrue(unmet.why().contains("the ready screen is not met"), unmet.why());
    }

    @Test
    void everyGoalMetEndsTheWalk() {
        AtomicBoolean low = new AtomicBoolean();
        Goal graphics = flagGoal(low);
        shop.put("low", Do.press(click("low")).serves(graphics));
        FakeGame game = new FakeGame();
        game.effects.put("SHOP.low", () -> low.set(true));

        SetupRun.Verdict verdict = walk(Plan.of(Plan.tier(graphics)), game, Duration.ofHours(1));

        assertEquals(new SetupRun.Met(), verdict);
        assertFalse(SetupRun.walking(), "the walk's mark goes with it");
    }

    @Test
    void anUnknownGoalIsUnmet() {
        Goal unknown = Goal.of(() -> {
            throw new IllegalStateException("no reading");
        });

        SetupRun.Unmet unmet = assertInstanceOf(SetupRun.Unmet.class,
                walk(Plan.of(Plan.tier(unknown)), new FakeGame(), Duration.ofHours(1)));

        assertTrue(unmet.why().contains("GRAPHICS is unknown"), unmet.why());
    }

    @Test
    void aWhenNoGoalIsSkipped() {
        Goal skipped = flagGoal(new AtomicBoolean()).when(Condition.of(() -> false));

        assertEquals(new SetupRun.Met(), walk(Plan.of(Plan.tier(skipped)), new FakeGame(), Duration.ofHours(1)));
    }

    @Test
    void theReadyScreenIsTheLastGoal() {
        ready.set(false);

        SetupRun.Unmet unmet = assertInstanceOf(SetupRun.Unmet.class, walk(Plan.NONE, new FakeGame(),
                Duration.ofHours(1)));

        assertTrue(unmet.why().contains("the ready screen is not met"), unmet.why());
    }

    @Test
    void twentyMinutesEndsItUnmet() {
        Goal never = flagGoal(new AtomicBoolean());
        shop.put("low", Do.press(click("low")).serves(never));
        FakeGame game = new FakeGame();
        game.step = Duration.ofMinutes(6);

        SetupRun.Unmet unmet = assertInstanceOf(SetupRun.Unmet.class,
                walk(Plan.of(Plan.tier(never)), game, Duration.ofHours(2)));

        assertTrue(unmet.why().startsWith("it did not end in 20 minutes"), unmet.why());
        assertTrue(unmet.why().contains("GRAPHICS is not met"), unmet.why());
    }

    @Test
    void anAccountReadFailsTheWalk() {
        AtomicBoolean signedIn = new AtomicBoolean();
        Goal account = flagGoal(signedIn);
        shop.put("signIn", Do.press(click("signIn")).serves(account));
        FakeGame game = new FakeGame();
        game.effects.put("SHOP.signIn", SetupRun::refuseAccount);

        SetupRun.Unmet unmet = assertInstanceOf(SetupRun.Unmet.class,
                walk(Plan.of(Plan.tier(account)), game, Duration.ofHours(1)));

        assertEquals(SetupRun.NEEDS_ACCOUNT, unmet.why());
        assertDoesNotThrow(SetupRun::refuseAccount, "outside a walk an account is no refusal");
    }

    @Test
    void theLastLineReadsBack() {
        String met = SetupRun.said(new SetupRun.Met(), "0123456789abcdef", "com.github.someone:farm");
        assertEquals(new SetupRun.Said(true, "0123456789abcdef", "com.github.someone:farm", ""),
                SetupRun.read(SetupRun.ended("12:00 " + met).orElseThrow()));

        String unmet = SetupRun.said(new SetupRun.Unmet("the ready screen is not met"), null, null);
        assertEquals(new SetupRun.Said(false, SetupRun.NO_FINGERPRINT, "", "the ready screen is not met"),
                SetupRun.read(SetupRun.ended(unmet).orElseThrow()));
        assertTrue(SetupRun.ended("Walk to screen: On Home.").isEmpty());

        String twoLines = SetupRun.said(new SetupRun.Unmet("stuck on HOME\n  for 10 minutes"), "f", null);
        assertEquals("stuck on HOME for 10 minutes", SetupRun.read(SetupRun.ended(twoLines).orElseThrow()).why());
    }
}
