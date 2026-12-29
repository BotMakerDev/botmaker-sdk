// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.bot.calls.CalledBot;
import com.botmaker.java.grammar.BotNames;
import com.botmaker.plugin.basics.values.BasicsTypes;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Retry;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.values.SdkValues;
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
    /** The screen's action {@code Screens.ARENA.fight}, a {@code Do} field of the bot's, as the core's lookup reads it. */
    private static final Do FIGHT = Do.press(BotConstants.input("ARENA", "fight"));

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
            if (written.getFullyQualifiedName().equals("Screens.ARENA.fight")) return Optional.of(FIGHT);
            if (parts.length == 3 && parts[0].equals("Screens")) {
                return Optional.of(BotConstants.input(parts[1], parts[2]));
            }
            return Optional.empty();
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            if (CHOOSER.equals(value)) return JavaValue.parse("Bots.GOOGLE_CHOOSE_ACCOUNT");
            if (NO_CREDENTIALS.equals(value)) return JavaValue.parse("Texts.NO_CREDENTIALS");
            if (FIGHT.equals(value)) return JavaValue.parse("Screens.ARENA.fight");
            if (value instanceof Goal goal) {
                return BotConstants.goalName(goal).flatMap(name -> JavaValue.parse("Goals." + name));
            }
            BotConstants.InputName input = value instanceof Input in ? BotConstants.inputName(in) : null;
            return input == null ? Optional.empty() : JavaValue.parse("Screens." + input.screen() + "." + input.field());
        }
    };

    /**
     * The bot's constant {@code action} stands for, {@code Screens.ARENA.fight}: a lambda's body read as a
     * {@code Do} is the screen's field the bot's names resolve it to.
     */
    private static String named(Object action) {
        assertInstanceOf(Do.class, action);
        return NAMES.spell(action).map(JavaValue::source).orElse("");
    }

    private static Object read(Class<?> type, String java) {
        return GRAMMAR.read(type, SourceNode.parse(java).orElseThrow(), NAMES)
                .orElseThrow(() -> new AssertionError("read nothing of " + java));
    }

    /** A new {@code Sdk.java} holds the setup plan's starting value: unspelled, no bot could be given the class. */
    @Test
    void noPlanIsWrittenAsItsConstant() {
        assertEquals("Plan.NONE", GRAMMAR.write(Plan.class, Plan.NONE, NAMES).orElseThrow().source()
                .replace(PLAN, ""));
        assertEquals(Plan.NONE, read(Plan.class, PLAN + "Plan.NONE"));
    }

    /** An interface nothing builds itself reads by the calls that build its kinds. */
    @Test
    void aRetryReadsAsTheKindItsCallBuilds() {
        assertEquals(Retry.never(), read(Retry.class, SCREENS + "Retry.never()"));
        assertEquals(Retry.again(3), read(Retry.class, SCREENS + "Retry.again(3)"));
    }

    /** {@code value} written, then read again: what the editor keeps of a value it writes whole. */
    private static Object again(Class<?> type, Object value) {
        String java = GRAMMAR.write(type, value, NAMES).orElseThrow(() -> new AssertionError("wrote nothing of " + value))
                .source();
        return read(type, qualified(java));
    }

    /**
     * {@code java} read as its expression and written back over its own tree, unchanged: a chain the bot wrote is
     * edited so, never written again from the value it made (plan {@code 2026-12-13-plugin-expressions.md} phase 9).
     */
    private static <T> String rewritten(Class<T> type, String java) {
        return rewritten(GRAMMAR, type, java);
    }

    private static <T> String rewritten(ValueGrammar grammar, Class<T> type, String java) {
        SourceNode old = SourceNode.parse(java).orElseThrow();
        Expr<T> expr = grammar.expression(type, old, NAMES)
                .orElseThrow(() -> new AssertionError("read nothing of " + java));
        return grammar.write(expr, old, NAMES).orElseThrow(() -> new AssertionError("wrote nothing of " + java))
                .source();
    }

    /** {@code java} as {@link #rewritten} keeps it, and its value read again equal. */
    private static void keptAsWritten(Class<?> type, String java) {
        String back = rewritten(type, java);
        assertEquals(java, back);
        assertEquals(read(type, java), read(type, back));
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
        keptAsWritten(Goal.class, java);
        assertTrue(GRAMMAR.unwritable(goal).isPresent(), "a run's own goal with a keep is not written without it");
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
        keptAsWritten(Do.class, java);
    }

    /** {@code .then(Bots.X)}: the bot's own constant, read as its CalledBot and written back as the constant. */
    @Test
    void aPressCallingABotReadsAndWritesItsBotsConstant() {
        String java = SCREENS + "Do.press(Screens.LINK.google).then(Bots.GOOGLE_CHOOSE_ACCOUNT)";
        Do action = (Do) read(Do.class, java);
        assertEquals(CHOOSER, action.then());
        keptAsWritten(Do.class, java);
    }

    /** {@code .ifShown(words).answeredBy(Bots.X)}: both links read, and kept as the bot wrote them. */
    @Test
    void aPressAnsweringWordsReadsAndWritesThemAndTheirBot() {
        String java = SCREENS + "Do.press(Screens.LINK.google).then(Bots.GOOGLE_CHOOSE_ACCOUNT)"
                + ".ifShown(Texts.NO_CREDENTIALS).answeredBy(Bots.GOOGLE_CHOOSE_ACCOUNT)";
        Do action = (Do) read(Do.class, java);
        assertEquals(NO_CREDENTIALS, action.ifShown());
        assertEquals(CHOOSER, action.answeredBy());
        keptAsWritten(Do.class, java);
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
        String ofJava = PLAN + "Goal.of(Progress::rich).when(Firestone::eventOn)";
        Goal.Of of = (Goal.Of) read(Goal.class, ofJava);
        assertEquals("Firestone::eventOn", ScreenTypes.sourceOf(of.when()));
        keptAsWritten(Goal.class, ofJava);
        String doneJava = PLAN + "Goal.done(() -> Screens.ARENA.fight).when(Firestone::eventOn)";
        Goal.Done done = (Goal.Done) read(Goal.class, doneJava);
        assertEquals("Firestone::eventOn", ScreenTypes.sourceOf(done.when()));
        assertEquals(doneJava, rewritten(Goal.class, doneJava));
    }

    @Test
    void aDoneGoalReadsItsActionLazily() {
        String java = PLAN + "Goal.done(() -> Screens.ARENA.fight)";
        Goal.Done goal = (Goal.Done) read(Goal.class, java);
        assertEquals("Screens.ARENA.fight", named(goal.action().get()));
        assertEquals(java, rewritten(Goal.class, java));
    }

    /** A daily by the game's reset, its zone the game's or its own, read off the bot and written back the same. */
    @Test
    void aResetReadsWithItsZoneAndIsWrittenBackTheSame() {
        ValueGrammar grammar = ValueGrammar.of(List.of(BasicsTypes.TIME, PlanTypes.ZONE_ID),
                List.of(PlanTypes.GOAL_DONE_SHAPE, PlanTypes.DO_SHAPE, PlanTypes.RESET));
        String time = "java.time.LocalTime.of(5, 0, 0)";
        String java = PLAN + "Goal.done(() -> Screens.ARENA.fight).since(" + PLAN + "Reset.daily(" + time
                + ").in(java.time.ZoneId.of(\"Europe/Paris\")))";
        Goal.Done goal = (Goal.Done) grammar.read(Goal.class, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
        assertEquals(Reset.daily(LocalTime.of(5, 0)).in(ZoneId.of("Europe/Paris")), goal.since());
        assertEquals(java, rewritten(grammar, Goal.class, java));

        String daily = SCREENS + "Do.press(Screens.SHOP.chest).daily(" + PLAN + "Reset.daily(" + time + "))";
        Do action = (Do) grammar.read(Do.class, SourceNode.parse(daily).orElseThrow(), NAMES).orElseThrow();
        assertEquals(Reset.daily(LocalTime.of(5, 0)), action.daily(), "no zone of its own: the game's");
        assertEquals(daily, rewritten(grammar, Do.class, daily));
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
        String java = SCREENS + "Do.press(Screens.SHOP.chest).every(java.time.Duration.ofHours(4))"
                + ".takes(java.time.Duration.ofSeconds(40))";
        Do action = (Do) grammar.read(Do.class, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
        assertEquals(Duration.ofSeconds(40), action.takes());
        assertEquals(Duration.ofHours(4), action.every());
        assertEquals(java, rewritten(grammar, Do.class, java));
    }
}
