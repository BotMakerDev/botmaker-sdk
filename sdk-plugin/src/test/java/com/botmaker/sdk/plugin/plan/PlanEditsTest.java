// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShapes;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Mark;
import com.botmaker.sdk.plugin.plan.PlanEdits.Shortcut;
import com.botmaker.sdk.plugin.types.PlanTypes;
import org.eclipse.jdt.core.dom.MethodReference;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Goals tab's edits: an action's {@code .over}, ★ and ⤓, a goal moved between tiers or into one of its own,
 * a goal made from a {@code Need}.
 */
class PlanEditsTest {

    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of(PlanTypes.PLAN_SHAPE,
            PlanTypes.TIER_SHAPE, PlanTypes.GOAL_OF_SHAPE, PlanTypes.NEED_AT_LEAST_SHAPE, PlanTypes.NEED_AT_MOST_SHAPE,
            PlanTypes.NEED_EQUAL_TO_SHAPE, PlanTypes.NEED_IS_SHAPE, PlanTypes.NEED_ABOVE_SHAPE,
            PlanTypes.NEED_BELOW_SHAPE, PlanTypes.NEED_NOT_SHAPE, PlanTypes.DO_SHAPE, PlanTypes.RETRY_AGAIN_SHAPE,
            PlanTypes.RETRY_LATER_SHAPE, PlanTypes.RETRY_NEVER_SHAPE));

    /** The bot's goals and screens' fields as Studio spells them: {@code Goals.X}, {@code Screens.S.f}. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            List<String> parts = List.of(written.getFullyQualifiedName().split("\\."));
            if (parts.size() == 2 && parts.get(0).equals("Goals")) return Optional.of(BotConstants.goal(parts.get(1)));
            if (parts.size() == 3 && parts.get(0).equals("Screens")) {
                // An action is named for what it does (selling), an input for what it is (chest).
                Input input = BotConstants.input(parts.get(1), parts.get(2));
                return Optional.of(parts.get(2).endsWith("ing") ? Do.press(input) : input);
            }
            return Optional.empty();
        }

        @Override
        public boolean parameter(MethodReference written) {
            return written.toString().startsWith("Progress::");
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            if (value instanceof Goal goal) {
                return BotConstants.goalName(goal).flatMap(name -> JavaValue.parse("Goals." + name));
            }
            BotConstants.InputName input = value instanceof Input in ? BotConstants.inputName(in) : null;
            return input == null ? Optional.empty() : JavaValue.parse("Screens." + input.screen() + "." + input.field());
        }
    };

    private static final String DO = "com.botmaker.sdk.api.screens.";

    /** The bot's screens as Java, nothing evaluated; {@code HOME.opening} is tried before {@code SHOP.selling}. */
    private static final MapSeeds MAP = new MapSeeds(screens(), Map.of());
    private static final Member SELLING = Member.of("SHOP", "selling");

    private static Map<String, String> screens() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\").start()");
        screens.put("HOME.chest", "Button.of(Pictures.MARKET)");
        screens.put("HOME.shop", "Button.of(Pictures.SHOP)");
        screens.put("HOME.opening", "Do.press(Screens.HOME.chest).over(() -> Screens.SHOP.selling)");
        screens.put("SHOP", "Setup.named(\"Shop\").from(Screens.HOME.shop)");
        screens.put("SHOP.sell", "Button.of(Pictures.CLOSE)");
        screens.put("SHOP.selling", "Do.press(Screens.SHOP.sell)");
        screens.put("ARENA", "Setup.named(\"Arena\")");
        screens.put("ARENA.fight", "Button.of(Pictures.EVENT)");
        screens.put("ARENA.fighting", "Do.press(Screens.ARENA.fight)");
        return screens;
    }

    /** {@code java}, a value as the bot wrote it, read as an expression. */
    private static <T> Expr<T> read(Class<T> type, String java) {
        return GRAMMAR.expression(type, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
    }

    /** {@code expr} written over {@code old}, or as new when {@code old} is null. */
    private static String java(Expr<?> expr, String old) {
        return GRAMMAR.write(expr, old == null ? null : SourceNode.parse(old).orElseThrow(), NAMES).orElseThrow()
                .source();
    }

    private static <T> String java(Class<T> type, T value) {
        return GRAMMAR.write(type, value, NAMES).orElseThrow().source();
    }

    @Test
    void moveGoalBetweenTiers() {
        List<List<String>> plan = List.of(List.of("ENERGY"), List.of("GOLD", "GUILD"), List.of("LEVEL"));

        List<List<String>> moved = PlanEdits.moved(plan, "GUILD", 0, false);

        assertEquals(List.of(List.of("ENERGY", "GUILD"), List.of("GOLD"), List.of("LEVEL")), moved);
        assertEquals("Plan.of(Plan.tier(Goals.ENERGY, Goals.GUILD), Plan.tier(Goals.GOLD), Plan.tier(Goals.LEVEL))",
                java(PlanEdits.written(moved, name -> read(Goal.class, "Goals." + name)), null).strip());
        assertEquals(List.of(List.of("ENERGY", "GUILD", "LEVEL")),
                PlanEdits.moved(List.of(List.of("ENERGY", "GUILD"), List.of("LEVEL")), "LEVEL", 0, false),
                "the tier it leaves empty goes");
        assertThrows(IllegalArgumentException.class, () -> PlanEdits.moved(plan, "GOLD", 3, false));
        assertEquals(plan, PlanEdits.moved(plan, "GOLD", 1, false), "dropped on its own tier, nothing moves");
        assertEquals(2, PlanEdits.tierOf(PlanEdits.moved(plan, "LEVEL", 3, true), "LEVEL"), "its tier, from 0");
        assertEquals(1, PlanEdits.tierOf(PlanEdits.moved(List.of(List.of("A"), List.of("B")), "A", 2, true),
                "A"), "counted after the tier it left went");
    }

    /**
     * A plan's tiers are its goals' names read off the Java, a tier of constants alone read plain by the grammar; a
     * plan written another way has none.
     */
    @Test
    void tiersAreReadOffTheJava() {
        MapSeeds goals = new MapSeeds(Map.of(), Map.of(), Set.of("ENERGY", "GOLD", "GUILD"));

        assertEquals(Optional.of(List.of(List.of("ENERGY"), List.of("GOLD", "GUILD"))), PlanEdits.tiers(goals,
                read(Plan.class, "Plan.of(Plan.tier(Goals.ENERGY), Plan.tier(Goals.GOLD, Goals.GUILD))")));
        assertEquals(Optional.empty(), PlanEdits.tiers(goals, read(Plan.class, "Plan.NONE")), "no Plan.of");
    }

    /** A goal given another test keeps the rest of it (audit J1); the same edit twice changes nothing. */
    @Test
    void aGoalGivenAnotherTestKeepsTheRest() {
        String end = ".when(Need.is(Progress::guildJoined)).keeps(Keep.into(Progress::bound, Progress::gold))";
        Expr<Goal> five = read(Goal.class, "Goal.of(Need.atLeast(Progress::gold, 5))");
        Expr<Goal> sold = read(Goal.class, "Goal.done(() -> Screens.SHOP.selling)");

        String kept = " Kept as written: when, keeps.";
        String daily = ".since(Reset.daily(LocalTime.of(5, 0)))";

        assertRetested("Goal.of(Need.atLeast(Progress::gold, 5))" + end, kept,
                "Goal.of(Need.atLeast(Progress::gold, 1))" + end, five);
        assertRetested("Goal.done(() -> Screens.SHOP.selling)" + end, kept,
                "Goal.of(Need.atLeast(Progress::gold, 1))" + end, sold);
        assertRetested("Goal.done(() -> Screens.SHOP.selling)" + daily + end, " Kept as written: since, when, keeps.",
                "Goal.done(() -> Screens.HOME.opening)" + daily + end, sold);
        assertRetested("Goal.of(Need.atLeast(Progress::gold, 5))" + end,
                kept + " Gone: since, which only a goal done after an action has.",
                "Goal.done(() -> Screens.HOME.opening)" + daily + end, five);
        assertRetested("Goal.of(Need.atLeast(Progress::gold, 5))", "", "Goal.of(Need.is(Progress::guildJoined))", five);
    }

    private static void assertRetested(String wanted, String rest, String was, Expr<Goal> now) {
        Expr<Goal> before = read(Goal.class, was);
        Expr<Goal> next = PlanEdits.retested(before, now);

        assertEquals(wanted, onOneLine(java(next, was)));
        assertEquals(rest, PlanEdits.rest(before, next));
        assertEquals(wanted, onOneLine(java(PlanEdits.retested(read(Goal.class, wanted), now), wanted)), "a second time");
    }

    /** A chain too long for its line is written one call per line. */
    private static String onOneLine(String java) {
        return java.strip().replaceAll("\\n\\s*", "");
    }

    @Test
    void newTier() {
        List<List<String>> plan = List.of(List.of("ENERGY"), List.of("GOLD", "GUILD"));

        assertEquals(List.of(List.of("ENERGY"), List.of("GUILD"), List.of("GOLD")),
                PlanEdits.moved(plan, "GUILD", 1, true), "a tier of its own above the one it was in");
        assertEquals(List.of(List.of("ENERGY"), List.of("GOLD"), List.of("GUILD")),
                PlanEdits.moved(plan, "GUILD", 2, true), "last");
        assertEquals(List.of(List.of("GOLD", "GUILD"), List.of("ENERGY")),
                PlanEdits.moved(plan, "ENERGY", 2, true), "its old tier, left empty, goes");
        assertTrue(java(PlanEdits.startedWith(read(Goal.class, "Goals.START")), null)
                .endsWith("Plan.of(Plan.tier(Goals.START))"));
    }

    @Test
    void writesOverAsTheBotWroteIt() {
        String written = DO + "Do.press(Screens.HOME.chest)\n        // gold first\n        .serves(Goals.GOLD)";
        Expr<Do> was = read(Do.class, written);

        Expr<Do> over = PlanEdits.over(MAP, was, SELLING, read(Do.class, "Screens.SHOP.selling"));

        String java = java(over, written);
        assertTrue(java.contains(".over(() -> Screens.SHOP.selling)"), java);
        assertTrue(java.contains(".serves(Goals.GOLD)") && java.contains("// gold first"), "the rest is kept: " + java);
        assertSame(over, PlanEdits.over(MAP, over, SELLING, read(Do.class, "Screens.SHOP.selling")), "named once");
    }

    /** A bot may write several {@code .over}s, or one of several actions: each is read, a second call too. */
    @Test
    void everyOverIsRead() {
        Expr<Do> calls = read(Do.class, DO + "Do.press(Screens.HOME.chest).over(() -> Screens.ARENA.fighting)"
                + ".over(() -> Screens.SHOP.selling)");
        Expr<Do> list = read(Do.class, DO + "Do.press(Screens.HOME.chest).over(() -> Screens.ARENA.fighting,"
                + " () -> Screens.SHOP.selling)");

        assertEquals(List.of(Member.of("ARENA", "fighting"), SELLING), PlanEdits.above(MAP, calls));
        assertEquals(List.of(Member.of("ARENA", "fighting"), SELLING), PlanEdits.above(MAP, list));
        assertSame(calls, PlanEdits.over(MAP, calls, SELLING, read(Do.class, "Screens.SHOP.selling")));
    }

    @Test
    void writesFirstAndLast() {
        String written = DO + "Do.press(Screens.HOME.chest).serves(Goals.GOLD)";
        Expr<Do> action = read(Do.class, written);

        Expr<Do> first = PlanEdits.marked(action, Mark.FIRST);
        Expr<Do> last = PlanEdits.marked(first, Mark.LAST);
        Expr<Do> neither = PlanEdits.marked(last, Mark.NONE);

        assertTrue(first.value().isFirst() && !first.value().isLast());
        assertTrue(java(first, written).endsWith(".first()"), java(first, written));
        assertTrue(last.value().isLast() && !last.value().isFirst(), "last is no more first");
        assertTrue(java(last, written).endsWith(".last()") && !java(last, written).contains("first"),
                java(last, written));
        assertFalse(neither.value().isFirst() || neither.value().isLast());
        assertEquals(written, java(neither, written));
    }

    @Test
    void refusesOverCycle() {
        MapShape map = MapShapes.read(MAP);

        assertEquals(Optional.empty(), PlanEdits.refusedOver(MAP, map, Member.of("ARENA", "fighting"), SELLING),
                "two over one is no circle");
        assertEquals(Optional.of("These actions each say to be tried before the next, in a circle: HOME.opening over"
                        + " SHOP.selling over HOME.opening. Take one .over out, so one of them comes first."),
                PlanEdits.refusedOver(MAP, map, SELLING, Member.of("HOME", "opening")));
        assertTrue(PlanEdits.refusedOver(MAP, map, SELLING, SELLING).orElseThrow()
                .contains("SHOP.selling over SHOP.selling"), "before itself");
    }

    @Test
    void newGoalFromNeed() {
        assertEquals("Goal.of(Need.atLeast(Progress::gold, 100))",
                java(PlanEdits.fromNeed(fact("gold"), Shortcut.AT_LEAST, 100), null));
        assertEquals("Goal.of(Need.below(Progress::energy, 5))",
                java(PlanEdits.fromNeed(fact("energy"), Shortcut.BELOW, 5), null));
        assertEquals("Goal.of(Need.is(Progress::guildJoined))",
                java(PlanEdits.fromNeed(fact("guildJoined"), Shortcut.IS, null), null));
        assertEquals("Goal.of(Need.not(Progress::guildJoined))",
                java(PlanEdits.fromNeed(fact("guildJoined"), Shortcut.NOT, null), null));
        assertEquals("Goal.of(Need.equalTo(Progress::rank, \"gold\"))",
                java(PlanEdits.fromNeed(fact("rank"), Shortcut.EQUAL_TO, "gold"), null));

        assertEquals("GOLD_AT_LEAST_100", PlanEdits.goalName("gold", Shortcut.AT_LEAST, 100, Set.of()));
        assertEquals("GOLD_AT_LEAST_MINUS_5", PlanEdits.goalName("gold", Shortcut.AT_LEAST, -5, Set.of()));
        assertEquals("GUILD_JOINED", PlanEdits.goalName("guildJoined", Shortcut.IS, null, Set.of()));
        assertEquals("NOT_GUILD_JOINED_2", PlanEdits.goalName("guildJoined", Shortcut.NOT, null,
                Set.of("NOT_GUILD_JOINED")));

        assertEquals(List.of(Shortcut.IS, Shortcut.NOT), PlanEdits.shortcuts("boolean"));
        assertTrue(PlanEdits.shortcuts("java.lang.Integer").contains(Shortcut.AT_LEAST));
        assertEquals(List.of(), PlanEdits.shortcuts("long"), "a long's limit does not read back yet");
        assertEquals(Optional.of(100), PlanEdits.limit("int", " 100 "));
        assertEquals(Optional.empty(), PlanEdits.limit("int", "lots"));
        assertThrows(IllegalArgumentException.class, () -> PlanEdits.fromNeed(fact("gold"), Shortcut.AT_LEAST, null));
    }

    /** The fact {@code Progress::<name>}, read as the host names a parameter. */
    private static Expr<Object> fact(String name) {
        Expr<Object> fact = read(Object.class, "Progress::" + name);
        assertTrue(fact.parameter(), "read as a parameter");
        return fact;
    }

    /** A plan's first tier needs a goal: with none yet, + Plan waits and both texts say + Goal comes first (2026-11-09). */
    @Test
    void withNoGoalPlusPlanWaitsAndSaysPlusGoalFirst() {
        String waits = PlanEdits.planWaits(List.of(), true).orElseThrow();
        assertTrue(waits.startsWith("Add a goal with + Goal first"), waits);
        assertEquals(Optional.empty(), PlanEdits.planWaits(List.of("GOLD_AT_LEAST_100"), true));
        String noFact = PlanEdits.planWaits(List.of(), false).orElseThrow();
        assertTrue(noFact.indexOf("@Facts") < noFact.indexOf("+ Goal"), noFact);

        String empty = PlanEdits.noPlanYet(List.of(), false, true);
        assertTrue(empty.indexOf("+ Goal") >= 0 && empty.indexOf("+ Goal") < empty.indexOf("+ Plan"), empty);
        String withGoal = PlanEdits.noPlanYet(List.of(), true, true);
        assertTrue(withGoal.contains("+ Plan starts one"), withGoal);
        assertFalse(withGoal.contains("+ Goal"), withGoal);
        String bare = PlanEdits.noPlanYet(List.of(), false, false);
        assertTrue(bare.indexOf("@Facts") < bare.indexOf("+ Goal"), bare);
    }

    /** A plan constant there but unreadable is named, never "no plan yet": + Plan would refuse its name. */
    @Test
    void anUnreadPlanIsNamedNotTakenForNone() {
        String said = PlanEdits.noPlanYet(List.of("FARM"), true, true);
        assertTrue(said.contains("Plans.FARM"), said);
        assertFalse(said.contains("no plan yet"), said);
    }
}
