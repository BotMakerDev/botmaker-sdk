// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.internal.plan.DoneKey;
import com.botmaker.sdk.internal.plan.DoneRecords;
import com.botmaker.sdk.internal.plan.HostDone;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Mark;
import com.botmaker.sdk.plugin.values.SdkRunValues;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import static com.botmaker.sdk.plugin.assist.ScreenEdits.NOT_WRITTEN;

/**
 * The Goals tab's writes (2026-11-06), each one step of Studio's history through the contract: an action's
 * {@code .over}, {@code .first()} or {@code .last()}, a goal moved between a plan's tiers, a new goal or plan. Each
 * answers what it did, or {@link ScreenEdits#NOT_WRITTEN} and why not. Each value is edited as the bot wrote it
 * ({@link Expr}), by {@link PlanEdits}.
 */
public final class PlanWrites {

    private PlanWrites() {}

    /**
     * Has the action {@code constant}.{@code field} tried before the action {@code aboveScreen}.{@code aboveField}: one
     * {@code .over(() -> Screens.<aboveScreen>.<aboveField>)} more. Refused with the planner's sentence when the two
     * would then each come before the other, through any chain of {@code .over}s.
     */
    public static String setOver(StudioServices services, String constant, String field, String aboveScreen,
                                 String aboveField) {
        Optional<Expr<Do>> above = SdkExprs.action(services, aboveScreen, aboveField);
        if (above.isEmpty()) return NOT_WRITTEN + aboveScreen + "." + aboveField + " is no action of the bot.";
        PluginValues values = services.pluginValues();
        Member named = Member.of(aboveScreen, aboveField);
        return writeAction(services, constant, field,
                map -> PlanEdits.refusedOver(values, map, Member.of(constant, field), named),
                was -> PlanEdits.over(values, was, named, above.get()),
                field + " is tried before " + aboveScreen + "." + aboveField + ".");
    }

    /** Puts the action {@code constant}.{@code field} first among those serving its goals, or last, or neither. */
    public static String setMark(StudioServices services, String constant, String field, Mark mark) {
        return writeAction(services, constant, field, map -> Optional.empty(),
                was -> PlanEdits.marked(was, mark), switch (mark) {
                    case FIRST -> field + " is tried first.";
                    case LAST -> field + " is tried last, when nothing else can be.";
                    case NONE -> field + " is tried in its turn.";
                });
    }

    /**
     * The action {@code constant}.{@code field} edited by {@code edit}, as the bot wrote it, unless {@code refusal} says
     * why not of the map before anything is written.
     */
    private static String writeAction(StudioServices services, String constant, String field,
                                      Function<MapShape, Optional<String>> refusal, UnaryOperator<Expr<Do>> edit,
                                      String done) {
        PluginValues values = services.pluginValues();
        if (values == null) return NOT_WRITTEN + "Studio has no source tree open.";
        MapShape map = ScreenMapRead.written(services);
        if (map.screen(constant).filter(screen -> screen.holds(field, Do.class)).isEmpty()) {
            return NOT_WRITTEN + constant + "." + field + " is no action of the map.";
        }
        Optional<String> refused = refusal.apply(map);
        if (refused.isPresent()) return NOT_WRITTEN + refused.get();
        return said(ScreenEdits.historyStep(services, "Edit " + constant + "." + field,
                () -> ScreenMapRead.editAction(values, constant, field, edit)), done);
    }

    /**
     * Moves the goal {@code goal} of the plan {@code plan} into its tier {@code to}, or, when {@code newTier}, into a
     * tier of its own put there ({@link PlanEdits#moved}).
     */
    public static String setTier(StudioServices services, String plan, String goal, int to, boolean newTier) {
        PluginValues values = services.pluginValues();
        if (values == null) return NOT_WRITTEN + "Studio has no source tree open.";
        Optional<ValueContext> context = values.open(SdkValues.PLANS, Member.of(plan));
        if (context.isEmpty()) {
            return NOT_WRITTEN + (values.members(SdkValues.PLANS).contains(Member.of(plan))
                    ? "Plans." + plan + " is written by hand, so it is left as it is."
                    : "No plan Plans." + plan + ".");
        }
        // Its tiers as written, each goal by its name: no plan is evaluated to move one.
        Optional<List<List<String>>> now = PlanEdits.tiers(values, context.get().expression(Plan.class));
        if (now.isEmpty()) {
            return NOT_WRITTEN + "Plans." + plan + " is not written Plan.of(Plan.tier(Goals.A, …), …): move "
                    + goal + " in Plans.java.";
        }
        List<List<String>> next;
        try {
            next = PlanEdits.moved(now.get(), goal, to, newTier);
        } catch (IllegalArgumentException noTier) {
            return NOT_WRITTEN + noTier.getMessage();
        }
        if (next.equals(now.get())) return goal + " is in that tier already.";
        Map<String, Expr<Goal>> goals = new HashMap<>();
        for (String name : next.stream().flatMap(List::stream).toList()) {
            Optional<Expr<Goal>> named = SdkExprs.goal(services, name);
            if (named.isEmpty()) return NOT_WRITTEN + "No goal Goals." + name + ".";
            goals.put(name, named.get());
        }
        Expr<Plan> written = PlanEdits.written(next, goals::get);
        int tier = PlanEdits.tierOf(next, goal) + 1;
        return said(ScreenEdits.historyStep(services, "Edit Plans." + plan, () -> context.get().set(written)),
                goal + (newTier ? " has a tier of its own, tier " : " is in tier ") + tier + " of " + plan + ".");
    }

    /** Adds the goal {@code name} to the bot's {@code Goals}, its check {@code goal}. */
    public static String addGoal(StudioServices services, String name, Expr<Goal> goal) {
        PluginValues values = services.pluginValues();
        if (values == null) return NOT_WRITTEN + "Studio has no source tree open.";
        return said(ScreenEdits.historyStep(services, "Add Goals." + name,
                () -> values.add(SdkValues.GOALS, Member.of(name), goal)), "Goals." + name + " is added.");
    }

    /** Adds the plan {@code name} to the bot's {@code Plans}: one tier, the goal {@code goal} alone. */
    public static String addPlan(StudioServices services, String name, String goal) {
        PluginValues values = services.pluginValues();
        if (values == null) return NOT_WRITTEN + "Studio has no source tree open.";
        Optional<Expr<Goal>> first = SdkExprs.goal(services, goal);
        if (first.isEmpty()) return NOT_WRITTEN + "No goal Goals." + goal + ".";
        return said(ScreenEdits.historyStep(services, "Add Plans." + name,
                () -> values.add(SdkValues.PLANS, Member.of(name), PlanEdits.startedWith(first.get()))),
                "Plans." + name + " is added, " + goal + " its one tier.");
    }

    private static String said(Optional<String> failed, String done) {
        return failed.map(why -> NOT_WRITTEN + why).orElse(done);
    }

    /**
     * Keeps that {@code whose} account never did {@code action}, {@code SCREEN.field}, which an older record of its
     * device counted for it: the other accounts' stays. Empty when written, else why not. It writes a file of this PC:
     * call it off the JavaFX thread.
     */
    static Optional<String> notDone(StudioServices services, DoneKey whose, String action) {
        Optional<ValueContext> kept = services.hostValues().open(SdkRunValues.DONE);
        Optional<HostDone> done = kept.flatMap(ctx -> ctx.value(HostDone.class));
        if (done.isEmpty()) return Optional.of("What the runs did could not be read, so nothing was written over it.");
        return kept.get().set(DoneRecords.notDone(done.get(), whose, action));
    }
}
