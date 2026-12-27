// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.BotIdentity;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.plan.DoneKey;
import com.botmaker.sdk.internal.plan.DoneRecords;
import com.botmaker.sdk.internal.plan.HostDone;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.plan.view.StudioPlan;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.assist.MapAudit;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.BotGoals;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Card;
import com.botmaker.sdk.plugin.screen.CaptureValue;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;
import com.botmaker.sdk.plugin.types.KeptFacts;
import com.botmaker.sdk.plugin.values.SdkRunValues;

import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The goals and plans of a bot as one read of its Java found them, with its done-records and the values the last runs
 * kept: nothing here runs the game.
 *
 * @param sections  the goals to show, in order: a section per plan that reads, then the goals no plan names
 * @param refused   why there is nothing to show, or only part of it; null when all is well
 * @param goals     the name of every constant of the bot's {@code Goals}, read or not, which a new goal must not take
 * @param planNames the same of {@code Plans}
 * @param facts     what a run reads that a new goal can test
 * @param warnings  what the goals and plans ask that a run cannot do ({@link MapAudit#planWarnings})
 * @param readGoals the goals whose value reads, which a new plan can start with
 * @param planWaits why no plan can be started now; null when one can
 * @param account   the account whose done-records are shown; null for a bot set to none, whose device's are
 */
record GoalsRead(List<Section> sections, String refused, List<String> goals, List<String> planNames,
                 List<RunParameter> facts, List<String> warnings, List<String> readGoals, String planWaits,
                 Account account) {

    /** Some goals under one heading: those of the plan {@code plan}, or, when it is null, those no plan names. */
    record Section(String plan, GoalsViewModel view, List<Card> cards) {}

    /**
     * The account the bot is set to.
     *
     * @param whose  whose records are shown: its own, then those of the device the bot reads
     * @param who    the account; its words are for the window alone, and no part of this one's text
     * @param before the actions done on the device before accounts were told apart, which only the bot's user can say this
     *               one did not do
     */
    record Account(DoneKey whose, BotIdentity who, List<Step> before) {}

    static GoalsRead none(String why) {
        return new GoalsRead(List.of(), why, List.of(), List.of(), List.of(), List.of(), List.of(), why, null);
    }

    /** Reads the bot: call it off the JavaFX thread. */
    static GoalsRead of(StudioServices services) {
        PluginValues values = services.pluginValues();
        if (values == null) return none("Studio has no source tree open.");
        Map<String, Plan> plans = new LinkedHashMap<>();
        List<String> planNames = new ArrayList<>();
        for (Member member : values.members(SdkValues.PLANS)) {
            planNames.add(member.name());
            values.open(SdkValues.PLANS, member).flatMap(ctx -> ctx.value(Plan.class))
                    .ifPresent(plan -> plans.put(member.name(), plan));
        }
        Map<String, Goal> goals = new LinkedHashMap<>();
        Map<String, String> asked = new HashMap<>();
        List<String> goalNames = new ArrayList<>();
        for (Member member : values.members(SdkValues.GOALS)) {
            goalNames.add(member.name());
            var opened = values.open(SdkValues.GOALS, member);
            opened.flatMap(ctx -> ctx.value(Goal.class)).ifPresentOrElse(goal -> goals.put(member.name(), goal),
                    () -> asked.put(member.name(), opened.map(ctx -> PlanEdits.asWritten(ctx.expression(Goal.class)))
                            .orElse(PlanEdits.BY_HAND)));
        }
        List<RunParameter> facts = values.runParameters().stream()
                .filter(fact -> !PlanEdits.shortcuts(fact.type()).isEmpty()).toList();
        ScreenGraph map = ScreenMapRead.read(services);
        List<String> readGoals = List.copyOf(goals.keySet());
        Optional<String> circle = PlanModel.overCycle(StudioPlan.of(PlanModel.NO_PLAN, goals, map).map());
        ScreenGraph drawn = circle.isPresent() ? StudioPlan.unordered(map) : map;
        // Timed in the game server's zone, as a run is, so a daily's reset reads the same here.
        Clock clock = Clock.system(gameZone(values));
        // What the runs did as the account the bot is set to, on the instance it reads, in the game it launches: the rows
        // a run would read.
        Optional<BotIdentity> identity = values.identity();
        DoneKey whose = new DoneKey(DoneKey.account(identity.map(BotIdentity::code)),
                CaptureValue.followed(services).orElse(""), DoneKey.game(LaunchTargetValue.current(services)));
        HostDone kept = services.hostValues().open(SdkRunValues.DONE).flatMap(ctx -> ctx.value(HostDone.class))
                .orElse(null);
        DoneRecords records = DoneRecords.shown(kept, whose, clock);
        StudioPlan every = StudioPlan.of(PlanModel.NO_PLAN, goals, drawn);
        Account account = identity.map(who -> new Account(whose, who,
                new PlanModel(every.plan(), every.map(), records, null).toTellApart(every.names().keySet())))
                .orElse(null);
        Map<String, List<String>> naming = new HashMap<>();
        plans.forEach((name, each) -> each.tiers().stream().flatMap(tier -> tier.goals().stream())
                .flatMap(goal -> BotConstants.goalName(goal).stream()).distinct()
                .forEach(goal -> naming.computeIfAbsent(goal, g -> new ArrayList<>()).add(name)));

        Map<String, Plan> shown = new LinkedHashMap<>(plans);
        shown.put(null, PlanModel.NO_PLAN);
        List<Section> sections = new ArrayList<>();
        shown.forEach((name, plan) -> {
            StudioPlan read = StudioPlan.of(plan, goals, drawn);
            BotGoals bot = new BotGoals(name, goalNames, asked, naming,
                    KeptFacts.of(values.runParameters(), read.map()), circle.isEmpty());
            GoalsViewModel view = GoalsViewModel.of(new PlanModel(read.plan(), read.map(), records, null), read, bot);
            List<Card> cards = view.cards().stream()
                    .filter(card -> name == null ? !naming.containsKey(card.name()) : card.tier() >= 0).toList();
            if (name != null || !cards.isEmpty()) sections.add(new Section(name, view, cards));
        });
        // A circle is the refusal: said once, not again among the warnings, which found it on their own read.
        String refused = circle.orElseGet(() -> !plans.isEmpty() ? null
                : PlanEdits.noPlanYet(planNames, !readGoals.isEmpty(), !facts.isEmpty()));
        return new GoalsRead(List.copyOf(sections), refused, List.copyOf(goalNames), List.copyOf(planNames), facts,
                MapAudit.planWarnings(plans, goals, map).stream()
                        .filter(warning -> !circle.map(warning::equals).orElse(false)).toList(),
                readGoals, PlanEdits.planWaits(readGoals, !facts.isEmpty()).orElse(null), account);
    }

    /** The zone of the game's server, which a reset naming none is in. */
    static ZoneId gameZone(PluginValues values) {
        return InstalledGame.zone(values.open(SdkValues.GAME_ZONE).flatMap(ctx -> ctx.value(ZoneId.class))
                .orElse(null));
    }
}
