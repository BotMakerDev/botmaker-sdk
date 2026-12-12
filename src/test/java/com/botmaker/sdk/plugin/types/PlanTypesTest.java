// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.bot.calls.CalledBot;
import com.botmaker.bot.chains.Call;
import com.botmaker.bot.chains.Chains;
import com.botmaker.java.grammar.BotNames;
import com.botmaker.plugin.basics.values.BasicsTypes;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Retry;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.params.ParamCheck;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A plan, its goals and a screen's actions read out of the bot's Java and written back the same. */
class PlanTypesTest {

    private static final String SCREENS = "com.botmaker.sdk.api.screens.";
    private static final String PLAN = "com.botmaker.sdk.api.plan.";

    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of(PlanTypes.PLAN_SHAPE,
            PlanTypes.TIER_SHAPE, PlanTypes.GOAL_OF_SHAPE, PlanTypes.GOAL_DONE_SHAPE, PlanTypes.KEEP_SHAPE,
            PlanTypes.DO_SHAPE,
            PlanTypes.RETRY_AGAIN_SHAPE, PlanTypes.RETRY_LATER_SHAPE, PlanTypes.RETRY_NEVER_SHAPE,
            PlanTypes.NEED_AT_LEAST_SHAPE, PlanTypes.NEED_AT_MOST_SHAPE, PlanTypes.NEED_EQUAL_TO_SHAPE,
            PlanTypes.NEED_IS_SHAPE, PlanTypes.NEED_ABOVE_SHAPE, PlanTypes.NEED_BELOW_SHAPE, PlanTypes.NEED_NOT_SHAPE,
            ScreenTypes.WHEN_SHAPE, ScreenTypes.AT_LEAST_SHAPE, ScreenTypes.AT_MOST_SHAPE, ScreenTypes.IS_SHAPE,
            ScreenTypes.IS_TRUE_SHAPE));

    private static final CalledBot CHOOSER = CalledBot.from("com.github.x:GoogleChooseAccount:0.0.1-SNAPSHOT");
    private static final Words NO_CREDENTIALS = Words.of("No credentials available");

    /**
     * The bot's goals, screens' fields and called bots, as the core's lookup names them: {@code Goals.X},
     * {@code Screens.S.f}, {@code Bots.X}.
     */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            String[] parts = written.getFullyQualifiedName().split("\\.");
            if (parts.length == 2 && parts[0].equals("Goals")) return Optional.of(BotConstants.goal(parts[1]));
            if (written.getFullyQualifiedName().equals("Bots.GOOGLE_CHOOSE_ACCOUNT")) return Optional.of(CHOOSER);
            if (written.getFullyQualifiedName().equals("Texts.NO_CREDENTIALS")) return Optional.of(NO_CREDENTIALS);
            if (parts.length == 3 && parts[0].equals("Screens")) {
                return Optional.of(BotConstants.input(parts[1], parts[2]));
            }
            return Optional.empty();
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            if (CHOOSER.equals(value)) return JavaValue.parse("Bots.GOOGLE_CHOOSE_ACCOUNT");
            if (NO_CREDENTIALS.equals(value)) return JavaValue.parse("Texts.NO_CREDENTIALS");
            if (value instanceof Goal goal) {
                return BotConstants.goalName(goal).flatMap(name -> JavaValue.parse("Goals." + name));
            }
            BotConstants.InputName input = value instanceof Input in ? BotConstants.inputName(in) : null;
            return input == null ? Optional.empty() : JavaValue.parse("Screens." + input.screen() + "." + input.field());
        }
    };

    /**
     * The bot's constant {@code action} stands for, {@code Screens.ARENA.fight}: a lambda's body read as a
     * {@code Do} is its {@code $named} reference.
     */
    private static String named(Object action) {
        assertInstanceOf(Do.class, action);
        return Chains.of(action).orElseThrow().getFirst() instanceof Call.Invoked invoked
                && invoked.method().getName().equals("$named") ? (String) invoked.args().getFirst() : "";
    }

    private static Object read(Class<?> type, String java) {
        return GRAMMAR.read(type, SourceNode.parse(java).orElseThrow(), NAMES)
                .orElseThrow(() -> new AssertionError("read nothing of " + java));
    }

    /** An interface nothing builds itself reads by the calls that build its kinds. */
    @Test
    void aRetryReadsAsTheKindItsCallBuilds() {
        assertEquals(Retry.never(), read(Retry.class, SCREENS + "Retry.never()"));
        assertEquals(Retry.again(3), read(Retry.class, SCREENS + "Retry.again(3)"));
    }

    /** {@code value} written, then read again: what the editor keeps of it. */
    private static Object again(Class<?> type, Object value) {
        String java = GRAMMAR.write(type, value, NAMES).orElseThrow(() -> new AssertionError("wrote nothing of " + value))
                .source();
        return read(type, qualified(java));
    }

    /** {@code java} with the SDK's classes named in full, as a file names them by its imports. */
    private static String qualified(String java) {
        return java.replaceAll("(?<![.\\w])(Do|Retry)\\.", SCREENS + "$1.")
                .replaceAll("(?<![.\\w])(Goal|Need|Plan|Keep)\\.", PLAN + "$1.");
    }

    @Test
    void aGoalOfANeedIsReadAsTheTestWrittenByNeed() {
        Goal.Of goal = (Goal.Of) read(Goal.class, PLAN + "Goal.of(" + PLAN + "Need.atLeast(Progress::gold, 100))");
        ParamCheck check = assertInstanceOf(ParamCheck.class, goal.check());
        assertEquals(ParamCheck.Test.AT_LEAST, check.test());
        assertEquals(100, check.value());
        assertTrue(check.byNeed(), "written by Need, so written back by Need");
        assertEquals("Progress::gold", ScreenTypes.factOf(check));
        assertEquals(goal, again(Goal.class, goal));
        String java = GRAMMAR.write(Goal.class, goal, NAMES).orElseThrow().source();
        assertTrue(java.contains("Need.atLeast(Progress::gold, 100)"), java);
    }

    /** {@code .keeps(Keep.into(…, …))} is read off a goal and written back after its check (2026-12-09). */
    @Test
    void aGoalKeepingAFactIsReadAndWrittenBack() {
        String java = PLAN + "Goal.of(" + PLAN + "Need.equalTo(Progress::googleBound, \"Account Bound\")).keeps("
                + PLAN + "Keep.into(Progress::boundGameId, Progress::gameId))";
        Goal.Of goal = (Goal.Of) read(Goal.class, java);
        assertEquals("Progress::boundGameId", ScreenTypes.referenceOf(goal.keeps().into()));
        assertEquals("Progress::gameId", ScreenTypes.referenceOf(goal.keeps().from()));
        assertEquals(goal, again(Goal.class, goal));
        String written = GRAMMAR.write(Goal.class, goal, NAMES).orElseThrow().source();
        assertTrue(written.endsWith(".keeps(Keep.into(Progress::boundGameId, Progress::gameId))"), written);
    }

    @Test
    void theNegatedNeedsReadAsWhatTheyNegate() {
        for (String need : List.of("above(Progress::gold, 5)", "below(Progress::gold, 5)", "not(Progress::full)")) {
            Goal.Of goal = (Goal.Of) read(Goal.class, PLAN + "Goal.of(" + PLAN + "Need." + need + ")");
            Condition.Not not = assertInstanceOf(Condition.Not.class, goal.check(), need);
            assertTrue(((ParamCheck) not.condition()).byNeed(), need);
            assertEquals(goal, again(Goal.class, goal), need);
            assertTrue(GRAMMAR.write(Goal.class, goal, NAMES).orElseThrow().source().contains("Need." + need), need);
        }
    }

    @Test
    void anActionReadsEachLinkAndIsWrittenBackTheSame() {
        String java = SCREENS + "Do.press(Screens.SHOP.chest).serves(Goals.ENOUGH_GOLD, Goals.RICH)"
                + ".needs(Goals.GUILD).needs(Firestone::eventOn, " + PLAN + "Need.is(Progress::open)).first()"
                + ".over(() -> Screens.ARENA.fight).until(Progress::full).onSight()";
        Do action = (Do) read(Do.class, java);
        assertEquals(BotConstants.input("SHOP", "chest"), action.input());
        assertEquals(List.of(BotConstants.goal("ENOUGH_GOLD"), BotConstants.goal("RICH")), action.serves());
        assertEquals(List.of(BotConstants.goal("GUILD")), action.goalNeeds());
        assertEquals(2, action.conditionNeeds().size());
        assertEquals("Firestone::eventOn", ScreenTypes.sourceOf(action.conditionNeeds().getFirst()));
        assertTrue(action.isFirst() && action.isOnSight());
        Supplier<Do> over = action.over().getFirst();
        assertEquals("Screens.ARENA.fight", named(over.get()));
        assertEquals("Progress::full", ScreenTypes.sourceOf(action.until()));
        assertEquals(action, again(Do.class, action));
    }

    /** {@code .then(Bots.X)}: the bot's own constant, read as its CalledBot and written back as the constant. */
    @Test
    void aPressCallingABotReadsAndWritesItsBotsConstant() {
        Do action = (Do) read(Do.class, SCREENS + "Do.press(Screens.LINK.google).then(Bots.GOOGLE_CHOOSE_ACCOUNT)");
        assertEquals(CHOOSER, action.then());
        String java = GRAMMAR.write(Do.class, action, NAMES).orElseThrow().source();
        assertTrue(java.contains(".then(Bots.GOOGLE_CHOOSE_ACCOUNT)"), java);
        assertEquals(action, again(Do.class, action));
    }

    /** {@code .ifShown(words).answeredBy(Bots.X)}: both links read, and written back after {@code then}'s. */
    @Test
    void aPressAnsweringWordsReadsAndWritesThemAndTheirBot() {
        Do action = (Do) read(Do.class, SCREENS + "Do.press(Screens.LINK.google).then(Bots.GOOGLE_CHOOSE_ACCOUNT)"
                + ".ifShown(Texts.NO_CREDENTIALS).answeredBy(Bots.GOOGLE_CHOOSE_ACCOUNT)");
        assertEquals(NO_CREDENTIALS, action.ifShown());
        assertEquals(CHOOSER, action.answeredBy());
        String java = GRAMMAR.write(Do.class, action, NAMES).orElseThrow().source();
        assertTrue(java.contains(".ifShown(Texts.NO_CREDENTIALS).answeredBy(Bots.GOOGLE_CHOOSE_ACCOUNT)"), java);
        assertTrue(java.indexOf(".then(") < java.indexOf(".ifShown("), java);
        assertEquals(action, again(Do.class, action));
    }

    @Test
    void aPlanReadsItsTiersOfGoalReferences() {
        Plan plan = (Plan) read(Plan.class, PLAN + "Plan.of(" + PLAN + "Plan.tier(Goals.A, Goals.B), " + PLAN
                + "Plan.tier(Goals.C))");
        assertEquals(List.of(BotConstants.goal("A"), BotConstants.goal("B")), plan.tiers().getFirst().goals());
        assertEquals(plan, again(Plan.class, plan));
    }

    @Test
    void aGoalsWhenIsReadAndWrittenBackTheSame() {
        Goal.Of of = (Goal.Of) read(Goal.class, PLAN + "Goal.of(Progress::rich).when(Firestone::eventOn)");
        assertEquals("Firestone::eventOn", ScreenTypes.sourceOf(of.when()));
        assertEquals(of, again(Goal.class, of));
        Goal.Done done = (Goal.Done) read(Goal.class, PLAN + "Goal.done(() -> Screens.ARENA.fight)"
                + ".when(Firestone::eventOn)");
        assertEquals("Firestone::eventOn", ScreenTypes.sourceOf(done.when()));
        assertEquals(done.when(), ((Goal.Done) again(Goal.class, done)).when());
    }

    @Test
    void aDoneGoalReadsItsActionLazily() {
        Goal.Done goal = (Goal.Done) read(Goal.class, PLAN + "Goal.done(() -> Screens.ARENA.fight)");
        assertEquals("Screens.ARENA.fight", named(goal.action().get()));
        assertEquals(goal, again(Goal.class, goal));
    }

    /** A daily by the game's reset, its zone the game's or its own, read off the bot and written back the same. */
    @Test
    void aResetReadsWithItsZoneAndIsWrittenBackTheSame() {
        ValueGrammar grammar = ValueGrammar.of(List.of(BasicsTypes.TIME, PlanTypes.ZONE_ID),
                List.of(PlanTypes.GOAL_DONE_SHAPE, PlanTypes.DO_SHAPE, PlanTypes.RESET));
        String time = "java.time.LocalTime.of(5, 0, 0)";
        Goal.Done goal = (Goal.Done) grammar.read(Goal.class, SourceNode.parse(PLAN + "Goal.done(() -> Screens.ARENA.fight)"
                + ".since(" + PLAN + "Reset.daily(" + time + ").in(java.time.ZoneId.of(\"Europe/Paris\")))").orElseThrow(),
                NAMES).orElseThrow();
        assertEquals(Reset.daily(LocalTime.of(5, 0)).in(ZoneId.of("Europe/Paris")), goal.since());
        String java = grammar.write(Goal.class, goal, NAMES).orElseThrow().source();
        assertTrue(java.contains("Reset.daily(LocalTime.of(5, 0, 0)).in(ZoneId.of(\"Europe/Paris\"))"), java);

        Do action = (Do) grammar.read(Do.class, SourceNode.parse(SCREENS + "Do.press(Screens.SHOP.chest).daily(" + PLAN
                + "Reset.daily(" + time + "))").orElseThrow(), NAMES).orElseThrow();
        assertEquals(Reset.daily(LocalTime.of(5, 0)), action.daily(), "no zone of its own: the game's");
        String written = grammar.write(Do.class, action, NAMES).orElseThrow().source();
        assertTrue(written.endsWith(".daily(Reset.daily(LocalTime.of(5, 0, 0)))"), written);
    }

    /**
     * The game zone parameter's first value, this computer's zone, written as bind writes it (2026-11-09):
     * {@code ZoneId.of("…")}, which reads back the same zone.
     */
    @Test
    void theGameZonesFirstValueIsWrittenAsTheZoneItIs() {
        ValueGrammar grammar = ValueGrammar.of(List.of(PlanTypes.ZONE_ID), List.of());
        ZoneId first = SdkValues.GAME_ZONE.initial();
        assertEquals(ZoneId.systemDefault(), first);
        JavaValue java = grammar.spell(ZoneId.class, first).orElseThrow();
        assertEquals("ZoneId.of(\"" + first.getId() + "\")", java.source());
        assertEquals(Optional.of(first), grammar.read(ZoneId.class, "java.time." + java.source()));
    }

    /** What an action takes, as its author writes it by hand, read as the duration it is and written back the same. */
    @Test
    void anActionsTimeReadsAsWrittenByHand() {
        ValueGrammar grammar = ValueGrammar.of(List.of(BasicsTypes.DURATION), List.of(PlanTypes.DO_SHAPE,
                BasicsTypes.DURATION_SECONDS, BasicsTypes.DURATION_MINUTES, BasicsTypes.DURATION_HOURS));
        Do action = (Do) grammar.read(Do.class, SourceNode.parse(SCREENS + "Do.press(Screens.SHOP.chest)"
                + ".every(java.time.Duration.ofHours(4)).takes(java.time.Duration.ofSeconds(40))").orElseThrow(),
                NAMES).orElseThrow();
        assertEquals(Duration.ofSeconds(40), action.takes());
        assertEquals(Duration.ofHours(4), action.every());
        Do again = (Do) grammar.read(Do.class, SourceNode.parse(grammar.write(Do.class, action, NAMES).orElseThrow()
                .source()).orElseThrow(), NAMES).orElseThrow();
        assertEquals(action, again);
    }
}
