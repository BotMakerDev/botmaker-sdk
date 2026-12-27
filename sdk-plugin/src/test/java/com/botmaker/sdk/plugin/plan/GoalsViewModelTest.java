// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.internal.plan.DoneRecords;
import com.botmaker.sdk.internal.plan.DoneStores;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.internal.plan.Round;
import com.botmaker.sdk.internal.plan.view.StudioPlan;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.BotGoals;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Card;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Met;
import com.botmaker.sdk.plugin.types.KeptFacts;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Goals tab's cards, rows and ways, from a plan and a map as Studio reads them: references, no run. */
class GoalsViewModelTest {

    private static final Instant NOON = Instant.parse("2026-11-06T12:00:00Z");

    @TempDir
    Path dir;

    /** A goal nothing meets yet. */
    private static Goal unmet() {
        return Goal.of(new Condition() {
            @Override
            public Answer answer() {
                return Answer.NO;
            }
        });
    }

    /** As Studio reads {@code Do.press(Screens.<screen>.<button>)}. */
    private static Do press(String screen, String button) {
        return Do.press(BotConstants.input(screen, button));
    }

    /**
     * As Studio reads {@code () -> Screens.<screen>.<field>}: the grammar's supplier gives the field's reference, a
     * {@code Button}, wherever a {@code Do} is asked for.
     */
    @SuppressWarnings("unchecked")
    private static Supplier<Do> named(String screen, String field) {
        Supplier<?> reference = () -> BotConstants.input(screen, field);
        return (Supplier<Do>) reference;
    }

    /**
     * HOME opens SHOP and ARENA, SHOP opens VAULT, VAULT opens CRYPT; each screen holds its buttons and the actions
     * {@code actions} puts there, as {@code Screens.java} declares them.
     */
    private static ScreenGraph map(Map<String, Map<String, Do>> actions) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("HOME").start(), Map.of("shop", click("shop"), "arena", click("arena"),
                "chest", click("chest")), actions.get("HOME")));
        screens.put("SHOP", screen(Setup.named("SHOP").from(ref("HOME", "shop")), Map.of("vault", click("vault"),
                "sell", click("sell")), actions.get("SHOP")));
        screens.put("ARENA", screen(Setup.named("ARENA").from(ref("HOME", "arena")), Map.of("go", click("go")),
                actions.get("ARENA")));
        screens.put("VAULT", screen(Setup.named("VAULT").from(ref("SHOP", "vault")), Map.of("crypt", click("crypt")),
                actions.get("VAULT")));
        screens.put("CRYPT", screen(Setup.named("CRYPT").from(ref("VAULT", "crypt")), Map.of("dig", click("dig")),
                actions.get("CRYPT")));
        return ScreenGraph.of(screens);
    }

    private static MapScreen screen(Setup setup, Map<String, Input> inputs, Map<String, Do> actions) {
        return new MapScreen(setup, inputs, Map.of(), Map.of(), actions == null ? Map.of() : actions);
    }

    private GoalsViewModel view(Plan plan, Map<String, Goal> goals, Map<String, Map<String, Do>> actions) {
        StudioPlan studio = StudioPlan.of(plan, goals, map(actions));
        DoneRecords records = DoneStores.at(dir.resolve("done.json"), Clock.fixed(NOON, ZoneOffset.UTC));
        return GoalsViewModel.of(new PlanModel(studio.plan(), studio.map(), records, "HOME"), studio);
    }

    @Test
    void rowsFollowThePlanner() {
        Goal gold = unmet();
        Goal guild = unmet();
        Map<String, Goal> goals = new LinkedHashMap<>();
        goals.put("GOLD", gold);
        goals.put("GUILD", guild);
        // SELL is nearest, FIGHT is put first, CHEST is tried before SELL, LOOT is the last resort.
        Map<String, Map<String, Do>> actions = Map.of(
                "SHOP", Map.of("selling", press("SHOP", "sell").serves(BotConstants.goal("GOLD"))),
                "ARENA", Map.of("fighting", press("ARENA", "go").serves(BotConstants.goal("GOLD")).first()),
                "HOME", Map.of("opening", press("HOME", "chest").serves(BotConstants.goal("GOLD"))
                        .over(named("SHOP", "selling"))),
                "CRYPT", Map.of("digging", press("CRYPT", "dig").serves(BotConstants.goal("GOLD"))
                        .serves(BotConstants.goal("GUILD")).last()));
        Plan plan = Plan.of(Plan.tier(BotConstants.goal("GOLD")), Plan.tier(BotConstants.goal("GUILD")));

        GoalsViewModel view = view(plan, goals, actions);

        List<GoalsViewModel.Card> cards = view.cards();
        assertEquals(List.of("GOLD", "GUILD"), cards.stream().map(GoalsViewModel.Card::name).toList());
        assertSame(gold, cards.getFirst().goal(), "a reference is read as the bot's goal");
        List<String> expected = view.round().considered().stream().filter(c -> c.goal() == gold)
                .map(c -> c.step().key()).toList();
        assertEquals(expected, cards.getFirst().rows().stream().map(GoalsViewModel.Row::name).toList(),
                "a card's rows are in the planner's order");
        assertEquals(List.of("ARENA.fighting", "HOME.opening", "SHOP.selling", "CRYPT.digging"), expected,
                "first, then nearest with .over kept, then the last resort");
        GoalsViewModel.Row fight = cards.getFirst().rows().getFirst();
        assertEquals(GoalsViewModel.Mark.FIRST, fight.mark());
        assertEquals("ready", fight.said());
        assertEquals(1, view.way(fight, null).presses(), "HOME, then ARENA");
        assertEquals(GoalsViewModel.Mark.LAST, cards.getFirst().rows().getLast().mark());
        assertEquals(List.of("CRYPT.digging"), cards.get(1).rows().stream().map(GoalsViewModel.Row::name).toList());
        assertEquals(List.of("ARENA.fighting"), view.round().route().stream().map(Round.Step::key).toList());
    }

    private static final Goal RICH = Goal.of(ScreenTypes.test("Progress::gold", ParamCheck.Test.AT_LEAST, 100));

    /** Three goals: GOLD in the plan, GUILD needed by the action serving it, SPARE in no plan. */
    private GoalsViewModel three(Map<String, Goal> goals, Map<String, String> asked, String shown, boolean ranked,
                                 Duration ago) {
        Map<String, Map<String, Do>> actions = Map.of("SHOP", Map.of("selling", press("SHOP", "sell")
                .serves(BotConstants.goal("GOLD")).needs(BotConstants.goal("GUILD"))));
        Plan plan = shown == null ? PlanModel.NO_PLAN : Plan.of(Plan.tier(BotConstants.goal("GOLD")));
        StudioPlan studio = StudioPlan.of(plan, goals, map(actions));
        DoneRecords records = DoneStores.at(dir.resolve("done.json"), Clock.fixed(NOON, ZoneOffset.UTC));
        KeptFacts facts = KeptFacts.of(List.of(new RunParameter("Progress", "gold", "int", "250",
                Optional.ofNullable(ago).map(NOON::minus))), readingGold());
        return GoalsViewModel.of(new PlanModel(studio.plan(), studio.map(), records, "HOME"), studio,
                new BotGoals(shown, List.of("GUILD", "GOLD", "SPARE"), asked, Map.of("SPARE", List.of()), facts,
                        ranked));
    }

    /** A map whose HOME reads the gold, a reading that holds an hour. */
    private static ScreenGraph readingGold() {
        return ScreenGraph.of(Map.of("HOME", new MapScreen(Setup.named("HOME").start(), Map.of(),
                Map.of("gold", Readout.text(Area.ofFrame(0, 0, 1, 1)).into(ScreenTypes.fact("Progress::gold"))), Map.of(),
                Map.of())));
    }

    private static Map<String, Goal> threeGoals() {
        Map<String, Goal> goals = new LinkedHashMap<>();
        goals.put("GUILD", unmet());
        goals.put("GOLD", RICH);
        goals.put("SPARE", unmet());
        return goals;
    }

    @Test
    void everyGoalOfTheBotHasACard() {
        GoalsViewModel view = three(threeGoals(), Map.of(), "MAIN", true, null);

        assertEquals(List.of("GOLD", "GUILD", "SPARE"), view.cards().stream().map(Card::name).toList(),
                "the plan's first, then the others as declared");
        assertEquals(List.of("tier 1", "needed by SHOP.selling", "in no plan"),
                view.cards().stream().map(Card::where).toList());
        assertEquals(1, view.cards().getFirst().rows().size());
        assertEquals(List.of("GOLD"), PlanViewModel.of(view, ZoneOffset.UTC).tiers().stream()
                .flatMap(tier -> tier.chips().stream()).map(PlanViewModel.Chip::name).toList(),
                "the tiers hold the plan's goals only");
    }

    @Test
    void aGoalsStateIsToldFromTheLastValuesReadWithTheirAge() {
        assertEquals("not read by a run yet", three(threeGoals(), Map.of(), "MAIN", true, null)
                .cards().getFirst().state());
        Card fresh = three(threeGoals(), Map.of(), "MAIN", true, Duration.ofMinutes(5)).cards().getFirst();
        assertEquals(Met.YES, fresh.met());
        assertEquals("met, read 5 min ago", fresh.state());
        Card old = three(threeGoals(), Map.of(), "MAIN", true, Duration.ofHours(3)).cards().getFirst();
        assertEquals(Met.UNKNOWN, old.met(), "a run would read it again");
        assertEquals("was met, read 3 h ago: too old to count", old.state());
    }

    /** One Studio cannot read keeps its line, with what is written, in its tier or in none. */
    @Test
    void aGoalThatDoesNotReadKeepsItsLine() {
        Map<String, Goal> goals = threeGoals();
        goals.remove("GOLD");
        goals.remove("SPARE");
        GoalsViewModel view = three(goals, Map.of("GOLD", "Goal.of(Bot::rich)", "SPARE", "written by hand"), "MAIN",
                true, null);

        Card gold = view.cards().getFirst();
        assertEquals(List.of("GOLD", "GUILD", "SPARE"), view.cards().stream().map(Card::name).toList());
        assertEquals("tier 1", gold.where());
        assertEquals("Goal.of(Bot::rich)", gold.fill());
        assertEquals("Studio cannot read it", gold.state());
        assertEquals("written by hand", view.cards().getLast().fill());
    }

    @Test
    void withNoPlanOrACircleTheGoalsStillShow() {
        GoalsViewModel none = three(threeGoals(), Map.of(), null, true, Duration.ofMinutes(5));
        assertFalse(none.planned());
        assertEquals(List.of("GUILD", "GOLD", "SPARE"), none.cards().stream().map(Card::name).toList());
        assertEquals("met, read 5 min ago", none.cards().get(1).state());
        assertEquals(1, none.cards().get(1).rows().size(), "what serves it is worked out all the same");

        GoalsViewModel circle = three(threeGoals(), Map.of(), "MAIN", false, null);
        assertFalse(circle.planned());
        assertFalse(circle.ranked());
        assertEquals(List.of(), circle.cards().getFirst().rows());
    }

    /** Two actions each over the other read once their order is dropped. */
    @Test
    void aCircleOfActionsReadsWithoutItsOrder() {
        ScreenGraph map = map(Map.of("SHOP", Map.of("selling", press("SHOP", "sell").over(named("HOME", "opening"))),
                "HOME", Map.of("opening", press("HOME", "chest").over(named("SHOP", "selling")))));
        assertTrue(PlanModel.overCycle(StudioPlan.of(PlanModel.NO_PLAN, Map.of(), map).map()).isPresent());
        assertTrue(PlanModel.overCycle(StudioPlan.of(PlanModel.NO_PLAN, Map.of(), StudioPlan.unordered(map)).map())
                .isEmpty());
    }

    @Test
    void theWayStartsWhereTheGameIs() {
        Map<String, Goal> goals = Map.of("DEEP", unmet());
        Map<String, Map<String, Do>> actions = Map.of(
                "CRYPT", Map.of("digging", press("CRYPT", "dig").serves(BotConstants.goal("DEEP"))));

        GoalsViewModel view = view(Plan.of(Plan.tier(BotConstants.goal("DEEP"))), goals, actions);

        GoalsViewModel.Row dig = view.cards().getFirst().rows().getFirst();
        GoalsViewModel.Way way = view.way(dig, null);
        assertEquals("HOME", way.from(), "nothing known of the game: the map's first screen");
        assertEquals(List.of("SHOP", "VAULT", "CRYPT"), to(way), "ARENA is not crossed");
        assertEquals(3, way.presses());
        assertEquals(List.of("CRYPT"), view.round().crossed().subList(3, 4), "the round crosses the same");
        assertEquals(List.of("CRYPT"), to(view.way(dig, "VAULT")));
        assertEquals(List.of("SHOP", "VAULT", "CRYPT"), to(view.way(dig, "GONE")), "a screen off the map");
        assertEquals(Optional.of(List.of()), view.way(dig, "CRYPT").steps(), "there already");
        assertEquals("dig", view.inputName(dig));
    }

    private static List<String> to(GoalsViewModel.Way way) {
        return way.steps().orElseThrow().stream().map(ScreenGraph.Edge::to).toList();
    }

    /** A goal whose button's screen nothing opens: the way says from where it is missing. */
    @Test
    void aScreenNothingOpensHasNoWay() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("HOME").start(), Map.of(), null));
        screens.put("LOST", screen(Setup.named("LOST"), Map.of("dig", click("dig")),
                Map.of("digging", press("LOST", "dig").serves(BotConstants.goal("DEEP")))));
        StudioPlan studio = StudioPlan.of(Plan.of(Plan.tier(BotConstants.goal("DEEP"))), Map.of("DEEP", unmet()),
                ScreenGraph.of(screens));
        GoalsViewModel view = GoalsViewModel.of(new PlanModel(studio.plan(), studio.map(), DoneRecords.none(), null),
                studio);

        GoalsViewModel.Way way = view.way(view.cards().getFirst().rows().getFirst(), null);
        assertEquals(new GoalsViewModel.Way("HOME", "LOST", Optional.empty(), 0), way);
        assertEquals(0, way.presses());
    }
}
