// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.bot.calls.CalledBot;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.bot.params.Facts;
import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.source.ParameterWrite;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.signin.SignedInCheck;
import com.botmaker.sdk.plugin.assist.FxCall;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Mark;
import com.botmaker.sdk.plugin.plan.PlanEdits.Shortcut;
import com.botmaker.sdk.plugin.plan.PlanEdits.TwoWay;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.botmaker.sdk.plugin.assist.ScreenEdits.NOT_WRITTEN;

/**
 * The assistant's goals and plans (2026-11-28, here since 2026-11-29 so {@code assist} names no {@code plan}): the
 * bot's {@code Goals} listed; a goal made a sign-in check ({@code Goal.of(Accounts.signedIn(Account::login))}), done
 * once an action went through ({@code Goal.done(() -> Screens.X.field)}) or a test of a fact of the bot
 * ({@code Goal.of(Need.is(Progress::guildJoined))}), or deleted; and what serves them: a screen's action pressing one
 * of its inputs, a plan, a goal's tier, an action tried first. Each write is one step of Studio's history, as the 🎯
 * Goals window's are ({@link PlanWrites}). A goal written by hand the editor cannot read is listed as such and left
 * alone.
 */
public final class PlanTools {

    /** One edit of the bot's goals. */
    sealed interface Edit {
    }

    @Describe("make the goal hold while Android holds the parameter's account")
    record SignedIn(@Describe("UPPER_SNAKE") String goal,
                    @Describe("the address's parameter, a method reference: Account::login") String parameter)
            implements Edit {
    }

    @Describe("make the goal done once a screen's action went through")
    record Done(String goal, String screen, @Describe("the action's field") String field)
            implements Edit {
    }

    @Describe("make the goal a test of a fact the bot reads")
    record Fact(String goal,@Describe("method reference: Progress::gold") String fact,
                @Describe("at_least, at_most, above, below, equal_to, is, not, is_unset, same_as; has or lacks a row")
                String test,
                @Describe("none for is, not and is_unset; same_as another fact: Progress::boundGameId; has, lacks (a list"
                        + " fact): Shapes.Account::email=Login::email")
                String limit)
            implements Edit {
    }

    @Describe("make the goal keep a fact's value in another the first time it holds; the kept fact is added when missing")
    record Keep(String goal, @Describe("the fact kept, no screen reads it: Progress::boundGameId") String fact,
                @Describe("the fact whose value is kept: Progress::gameId") String from)
            implements Edit {
    }

    @Describe("delete a goal; refused while anything uses it")
    record Delete(String goal) implements Edit {
    }

    /** One edit of what serves the goals. */
    sealed interface PlanEdit {
    }

    @Describe("a screen's action pressing one of its inputs, serving a goal, and calling a linked bot after it")
    record Press(String screen,
                 @Describe(value = "the input's field; with firstOf, left out or its first way's", optional = true)
                 String input,
                 @Describe("the action's new field") String name,
                 @Describe("UPPER_SNAKE: a plan presses only what serves a goal") String goal,
                 @Describe(value = "a bot this one links, its constant in calls/Bots.java: GOOGLE_CHOOSE_ACCOUNT; run"
                         + " once the press went, on the values this bot keeps for it", optional = true) String then,
                 @Describe(value = "words the game may show just after the press when it cannot go on, as it shows"
                         + " them: No credentials available; with ifShownCalls", optional = true) String ifShown,
                 @Describe(value = "a bot this one links, called when ifShown's words show; the input is then pressed"
                         + " once more: BOTMAKER_GOOGLE_SIGN_IN", optional = true) String ifShownCalls,
                 @Describe(value = "a bot this one links, called when the press leaves the goal unmet, read again on"
                         + " the screen; the input is then pressed once more; instead of ifShown: BOTMAKER_GOOGLE_SIGN_IN",
                         optional = true) String ifUnmetCalls,
                 @Describe(value = "several inputs of the screen, each named by a constant of the bot's enum: the run"
                         + " presses the first the screen shows in the order a parameter's list gives; ways the"
                         + " account lacks are skipped", optional = true) FirstOf firstOf)
            implements PlanEdit {
    }

    @Describe("the ways of a press that takes the first shown, and the parameter ranking them")
    record FirstOf(@Describe("the parameter whose list ranks the ways, a method reference: Running::twoStepWays")
                   String parameter,
                   @Describe("each way, in any order: the parameter's list ranks them") List<RankedWay> ways,
                   @Describe(value = "constants whose way is the screen itself: ranked above every way shown, nothing"
                           + " is pressed and the screen is left to its user: TwoStepWay.TAP_YES", optional = true)
                   List<String> stays,
                   @Describe(value = "pressed whenever its screen shows, before the run waits on a screen that needs"
                           + " its user", optional = true) Boolean onSight,
                   @Describe(value = "words the game shows after a way's press when that way cannot be used now, as it"
                           + " shows them: the way is spent for the run and the next one taken: Too many failed"
                           + " attempts", optional = true) String spentIf) {
    }

    @Describe("one way of a press that takes the first shown")
    record RankedWay(@Describe("a constant of the bot's enum the parameter lists: TwoStepWay.SMS_CODE") String constant,
                     @Describe("the input's field pressed for it") String input) {
    }

    @Describe("a new plan, its one tier the goal")
    record NewPlan(String plan, String goal) implements PlanEdit {
    }

    @Describe("move a plan's goal into a tier, from 1, or a new tier there")
    record Tier(String plan, String goal, int tier, boolean newTier) implements PlanEdit {
    }

    @Describe("try a screen's action first among those serving its goals")
    record First(String screen, @Describe("the action's field") String field) implements PlanEdit {
    }

    @Describe("hold a screen's action back until a fact's test holds; a need on that fact already is replaced")
    record Needs(String screen, @Describe("the action's field") String field,
                 @Describe("method reference: Progress::boundGameId") String fact,
                 @Describe("is_set, is_unset, same_as") String test,
                 @Describe(value = "same_as another fact: Progress::gameId", optional = true) String limit)
            implements PlanEdit {
    }

    public static final List<AssistantTool<?>> TOOLS = List.of(
            AssistantTool.named("list_goals")
                    .describedAs("The bot's goals, each with what it checks")
                    .takesNothing().handledBy(PlanTools::list),
            AssistantTool.named("edit_goals")
                    .describedAs("Writes a goal: signed in, done after an action, a fact's test; or deletes one")
                    .takesOneOf(Edit.class).handledBy(PlanTools::edit),
            AssistantTool.named("edit_plan")
                    .describedAs("Writes what serves the goals: a screen's action, a plan, a tier")
                    .takesOneOf(PlanEdit.class).handledBy(PlanTools::plan));

    private static final Pattern NAME = Pattern.compile("[A-Z][A-Z0-9_]*");

    private PlanTools() {}

    static AgentReply list(AssistantTool.None none, AgentContext context) {
        return FxCall.call(() -> {
            PluginValues values = context.services().pluginValues();
            if (values == null) return AgentReply.refused("Studio has no source tree open.");
            List<String> lines = new ArrayList<>();
            for (Member member : values.members(SdkValues.GOALS)) {
                Optional<Goal> goal = values.open(SdkValues.GOALS, member).flatMap(ctx -> ctx.value(Goal.class));
                lines.add(member.name() + ": " + goal.map(PlanTools::said).orElse("written by hand"));
            }
            return AgentReply.text(lines.isEmpty() ? "No goals yet." : String.join("\n", lines));
        });
    }

    static AgentReply edit(Edit edit, AgentContext context) {
        StudioServices services = context.services();
        String said = FxCall.call(() -> {
            if (services.pluginValues() == null) return NOT_WRITTEN + "Studio has no source tree open.";
            return switch (edit) {
                case SignedIn in -> referenced(services, Params.Of.class, in.parameter())
                        .map(email -> write(services, in.goal(), PlanEdits.signedIn(email),
                                "while " + in.parameter().strip() + "'s account is signed in"))
                        .orElse(NOT_WRITTEN + "The parameter is a method reference to one of the bot's parameters:"
                                + " Account::login.");
                case Done done -> done(services, done);
                case Fact fact -> fact(services, fact);
                case Keep keep -> keep(services, keep);
                case Delete delete -> delete(services, delete.goal() == null ? "" : delete.goal().strip());
            };
        });
        return answer(said);
    }

    static AgentReply plan(PlanEdit edit, AgentContext context) {
        StudioServices services = context.services();
        String said = FxCall.call(() -> switch (edit) {
            case Press press -> press(services, press);
            case NewPlan plan -> !named(plan.plan()) || !named(plan.goal())
                    ? NOT_WRITTEN + "A plan's and a goal's names are UPPER_SNAKE: SIGN_OUT."
                    : goal(services, plan.goal()).isEmpty() ? NOT_WRITTEN + "No goal Goals." + plan.goal() + "."
                    : PlanWrites.addPlan(services, plan.plan(), plan.goal());
            case Tier tier -> tier.tier() < 1 ? NOT_WRITTEN + "A tier is counted from 1."
                    : !named(tier.plan()) || !named(tier.goal())
                    ? NOT_WRITTEN + "A plan's and a goal's names are UPPER_SNAKE: SIGN_OUT."
                    : goal(services, tier.goal()).isEmpty() ? NOT_WRITTEN + "No goal Goals." + tier.goal() + "."
                    : PlanWrites.setTier(services, tier.plan(), tier.goal(), tier.tier() - 1, tier.newTier());
            case First first -> find(ScreenMapRead.read(services), first.screen())
                    .map(constant -> PlanWrites.setMark(services, constant, first.field(), Mark.FIRST))
                    .orElse(NOT_WRITTEN + "No screen " + first.screen() + " on the map.");
            case Needs needs -> needs(services, needs);
        });
        return answer(said);
    }

    private static AgentReply answer(String said) {
        return said.startsWith(NOT_WRITTEN) ? AgentReply.refused(said) : AgentReply.text(said);
    }

    /** {@code Goal.done(() -> Screens.<screen>.<field>)}, the action one of the map's. */
    private static String done(StudioServices services, Done done) {
        ScreenGraph graph = ScreenMapRead.read(services);
        Optional<String> constant = find(graph, done.screen());
        if (constant.isEmpty()) return NOT_WRITTEN + "No screen " + done.screen() + " on the map.";
        boolean action = graph.screen(constant.get()).map(s -> s.actions().containsKey(done.field())).orElse(false);
        if (!action) return NOT_WRITTEN + done.screen() + " has no action " + done.field() + ".";
        Optional<Expr<Do>> named = SdkExprs.action(services, constant.get(), done.field());
        if (named.isEmpty()) return NOT_WRITTEN + "Screens." + constant.get() + "." + done.field() + " is no field yet.";
        return write(services, done.goal(), PlanEdits.done(named.get()),
                "once " + constant.get() + "." + done.field() + " went through");
    }

    /** {@code Goal.of(Need.…(fact, limit))}, as the 🎯 Goals window's need writes it. */
    private static String fact(StudioServices services, Fact fact) {
        if (!ScreenTypes.isMethod(fact.fact())) return NOT_WRITTEN + "A fact is a method reference: Progress::gold.";
        String word = fact.test() == null ? "" : fact.test().strip().toLowerCase(Locale.ROOT);
        if (word.equals("has") || word.equals("lacks")) return row(services, fact, word.equals("lacks"));
        if (word.equals("is_unset") || word.equals("same_as")) return twoWay(services, fact, word.equals("same_as"));
        Shortcut shortcut;
        try {
            shortcut = Shortcut.valueOf(word.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException none) {
            return NOT_WRITTEN + "The test is at_least, at_most, above, below, equal_to, is, not, is_unset, same_as,"
                    + " has or lacks.";
        }
        Optional<RunParameter> parameter = runParameter(services, fact.fact().strip());
        Optional<Expr<Object>> named = parameter.flatMap(p -> services.parameter(Object.class, p));
        if (named.isEmpty()) {
            return NOT_WRITTEN + "No fact " + fact.fact().strip() + ": a fact is a method of a @Facts group.";
        }
        Object limit = null;
        if (shortcut.takesLimit()) {
            if (fact.limit() == null || fact.limit().isBlank()) return NOT_WRITTEN + "That test takes a limit.";
            Optional<Object> typed = PlanEdits.limit(parameter.get().type(), fact.limit().strip());
            if (typed.isEmpty()) {
                return NOT_WRITTEN + fact.limit().strip() + " is no limit of " + fact.fact().strip() + ", a "
                        + parameter.get().type() + ".";
            }
            limit = typed.get();
        }
        Expr<Goal> goal;
        try {
            goal = PlanEdits.fromNeed(named.get(), shortcut, limit);
        } catch (IllegalArgumentException refused) {
            return NOT_WRITTEN + refused.getMessage();
        }
        return write(services, fact.goal(), goal,
                "while " + fact.fact().strip() + " " + shortcut.label() + (limit == null ? "" : " " + limit));
    }

    /**
     * {@code Goal.of(Need.when(fact).has(Shapes.X::field, Group::value))}, or its {@code Condition.not} for
     * {@code lacks}: a row of the list fact whose field is the parameter's value, listed or no longer listed.
     */
    private static String row(StudioServices services, Fact fact, boolean lacks) {
        String[] parts = fact.limit() == null ? new String[0] : fact.limit().split("=", -1);
        if (parts.length != 2 || !ScreenTypes.isMethod(parts[0].strip()) || !ScreenTypes.isMethod(parts[1].strip())) {
            return NOT_WRITTEN + "A row test's limit is a row field and a parameter: Shapes.Account::email=Login::email.";
        }
        String named = fact.fact().strip();
        String component = parts[0].strip();
        String parameter = parts[1].strip();
        Optional<Expr<Object>> list = factOf(services, named);
        if (list.isEmpty()) return NOT_WRITTEN + "No fact " + named + ": a fact is a method of a @Facts group.";
        Optional<Expr<ShapeField.Accessor>> field = referenced(services, ShapeField.Accessor.class, component);
        if (field.isEmpty()) return NOT_WRITTEN + "No row field " + component + " in the bot.";
        Optional<Expr<Params.Of>> value = referenced(services, Params.Of.class, parameter);
        if (value.isEmpty()) return NOT_WRITTEN + "No parameter " + parameter + " in the bot.";
        Expr<Goal> goal;
        try {
            goal = PlanEdits.goalOf(PlanEdits.row(list.get(), field.get(), value.get(), lacks));
        } catch (IllegalArgumentException refused) {
            return NOT_WRITTEN + refused.getMessage();
        }
        return write(services, fact.goal(), goal, "while " + named + (lacks ? " lacks" : " has") + " a row whose "
                + component + " is " + parameter);
    }

    /**
     * {@code Goal.of(Need.when(fact).isUnset())}, or {@code .sameAs(limit)} with {@code limit} another fact of the same
     * type (2026-12-09).
     */
    private static String twoWay(StudioServices services, Fact fact, boolean sameAs) {
        String named = fact.fact().strip();
        Optional<RunParameter> parameter = runParameter(services, named);
        Optional<Expr<Object>> tested = parameter.flatMap(p -> services.parameter(Object.class, p));
        if (tested.isEmpty()) return NOT_WRITTEN + "No fact " + named + "; add it first (add_fact).";
        if (!sameAs) {
            return write(services, fact.goal(), PlanEdits.goalOf(PlanEdits.test(tested.get(), TwoWay.IS_UNSET)),
                    "while " + named + " is unset");
        }
        Optional<String> refused = ScreenEdits.otherFact(services, named, parameter.get().type(), fact.limit());
        if (refused.isPresent()) return NOT_WRITTEN + refused.get();
        String other = fact.limit().strip();
        Optional<Expr<Object>> otherFact = factOf(services, other);
        if (otherFact.isEmpty()) return NOT_WRITTEN + "No fact " + other + "; add it first (add_fact).";
        return write(services, fact.goal(), PlanEdits.goalOf(PlanEdits.sameAs(tested.get(), otherFact.get())),
                "while " + named + " is the same as " + other);
    }

    /** The fact {@code reference} names ({@code Progress::gold}) as the host writes it; empty when the bot has none. */
    private static Optional<Expr<Object>> factOf(StudioServices services, String reference) {
        return runParameter(services, reference).flatMap(p -> services.parameter(Object.class, p));
    }

    /** The bot's method {@code typed} names ({@code Login::email}) as a {@code type}, found by the host. */
    private static <F> Optional<Expr<F>> referenced(StudioServices services, Class<F> type, String typed) {
        return typed == null || typed.isBlank() ? Optional.empty() : services.reference(type, typed.strip());
    }

    /**
     * The goal {@code keep.goal()} keeping {@code keep.from()}'s value in {@code keep.fact()} the first time it holds,
     * the kept fact added to its {@code @Facts} group, of the other's type, when the bot has none (2026-12-09).
     */
    private static String keep(StudioServices services, Keep keep) {
        if (!named(keep.goal())) return NOT_WRITTEN + "A goal's name is UPPER_SNAKE: GOOGLE_LINKED.";
        Optional<Goal> goal = goal(services, keep.goal());
        if (goal.isEmpty()) return NOT_WRITTEN + "No goal Goals." + keep.goal() + "; write it first.";
        if (!ScreenTypes.isMethod(keep.fact()) || !ScreenTypes.isMethod(keep.from())) {
            return NOT_WRITTEN + "fact and from are method references: Progress::boundGameId, Progress::gameId.";
        }
        String into = keep.fact().strip();
        String from = keep.from().strip();
        if (into.equals(from)) return NOT_WRITTEN + "A goal keeps a fact into another one, not into itself.";
        Optional<RunParameter> source = runParameter(services, from);
        if (source.isEmpty()) return NOT_WRITTEN + "No fact " + from + "; add it first (add_fact).";
        String type = source.get().type();
        Optional<RunParameter> target = runParameter(services, into);
        if (target.isPresent() && !target.get().type().equals(type)) {
            return NOT_WRITTEN + into + " is a " + target.get().type() + " and " + from + " a " + type
                    + ": a goal keeps a fact into one of its type.";
        }
        String added = "";
        if (target.isEmpty()) {
            ParameterWrite write = switch (type) {
                case "String" -> ParameterWrite.of(group(into), name(into), "");
                case "int" -> ParameterWrite.of(group(into), name(into), 0);
                case "boolean" -> ParameterWrite.of(group(into), name(into), false);
                default -> null;
            };
            if (write == null) return NOT_WRITTEN + from + " is a " + type + ": add " + into + " by hand first.";
            Optional<String> refused = services.pluginValues()
                    .addRunParameter(write.groupMarked(ParameterWrite.Mark.of(Facts.class)));
            if (refused.isPresent()) return NOT_WRITTEN + refused.get();
            added = " " + into + " is added, a " + type + " no screen reads.";
        }
        Optional<Expr<Object>> intoFact = factOf(services, into);
        Optional<Expr<Object>> fromFact = factOf(services, from);
        if (intoFact.isEmpty() || fromFact.isEmpty()) {
            return NOT_WRITTEN + "The host names no fact " + (intoFact.isEmpty() ? into : from) + "." + added;
        }
        // The goal as the bot wrote it, its keep the one call rewritten.
        Member member = Member.of(keep.goal().strip());
        String said = said(ScreenEdits.historyStep(services, "Edit Goals." + member.name(),
                        () -> services.pluginValues().open(SdkValues.GOALS, member)
                                .map(ctx -> ctx.set(PlanEdits.keeping(ctx.expression(Goal.class), intoFact.get(),
                                        fromFact.get())))
                                .orElse(Optional.of("Goals." + member.name() + " is written by hand."))),
                "Goals." + member.name() + " holds its check, and keeps " + from + " into " + into
                        + " the first time it holds.");
        return said.startsWith(NOT_WRITTEN) ? said : said + added;
    }

    private static Optional<RunParameter> runParameter(StudioServices services, String reference) {
        return services.pluginValues().runParameters().stream()
                .filter(p -> p.group().equals(group(reference)) && p.name().equals(name(reference))).findFirst();
    }

    private static String group(String reference) {
        return reference.substring(0, reference.indexOf("::"));
    }

    private static String name(String reference) {
        return reference.substring(reference.indexOf("::") + 2);
    }

    /** {@code goal} as the constant {@code name} of {@code Goals}, new or rewritten. */
    private static String write(StudioServices services, String name, Expr<Goal> goal, String holds) {
        String constant = name == null ? "" : name.strip();
        if (!named(constant)) return NOT_WRITTEN + "A goal's name is UPPER_SNAKE: SIGNED_IN.";
        PluginValues values = services.pluginValues();
        Member member = Member.of(constant);
        boolean had = values.members(SdkValues.GOALS).contains(member);
        // The holder first: a Goals class written by hand without its mark is marked, and none at all is written.
        return said(ScreenEdits.historyStep(services, "Edit Goals." + constant, () -> values.create(SdkValues.GOALS)
                        .or(() -> values.open(SdkValues.GOALS, member).map(ctx -> ctx.set(goal))
                                .orElseGet(() -> values.add(SdkValues.GOALS, member, goal)))),
                "Goals." + constant + (had ? " holds " : " is written, holding ") + holds + ".");
    }

    /** {@code Do.press(<input>).serves(Goals.<goal>)} as the field {@code name} of the screen. */
    private static String press(StudioServices services, Press press) {
        PluginValues values = services.pluginValues();
        if (values == null) return NOT_WRITTEN + "Studio has no source tree open.";
        if (press.name() == null || !press.name().matches("[a-z][A-Za-z0-9]*")) {
            return NOT_WRITTEN + "An action's name is a field's: remove.";
        }
        // A plan presses only what serves a goal, so a press calling a bot still names the goal it serves.
        Optional<Goal> goal = named(press.goal()) ? goal(services, press.goal()) : Optional.empty();
        if (goal.isEmpty()) return NOT_WRITTEN + "No goal Goals." + press.goal() + ".";
        boolean calls = given(press.then());
        String bot = calls ? botName(press.then()) : null;
        Map<String, CalledBot> linked = values.calledBots();
        CalledBot called = calls ? linked.get(bot) : null;
        if (calls && called == null) return unlinked(bot, linked);
        boolean answers = given(press.ifShown()) || given(press.ifShownCalls());
        if (answers && !(given(press.ifShown()) && given(press.ifShownCalls()))) {
            return NOT_WRITTEN + "ifShown and ifShownCalls go together: the words the game shows, and the linked bot"
                    + " that answers them.";
        }
        String words = answers ? press.ifShown().strip() : null;
        if (answers && (words.length() > ScreenEdits.LONGEST_WORDS || words.contains("\n"))) {
            return NOT_WRITTEN + "give ifShown on one line, as the game shows it, up to " + ScreenEdits.LONGEST_WORDS
                    + " letters.";
        }
        boolean unmet = given(press.ifUnmetCalls());
        if (answers && unmet) {
            return NOT_WRITTEN + "ifShown and ifUnmetCalls do not go together: the game's words, or its goal unmet.";
        }
        String answerBot = answers ? botName(press.ifShownCalls()) : unmet ? botName(press.ifUnmetCalls()) : null;
        CalledBot answering = answerBot == null ? null : linked.get(answerBot);
        if (answerBot != null && answering == null) return unlinked(answerBot, linked);
        ScreenGraph graph = ScreenMapRead.read(services);
        Optional<String> found = find(graph, press.screen());
        Optional<MapScreen> screen = found.flatMap(graph::screen);
        if (screen.isEmpty()) return NOT_WRITTEN + "No screen " + press.screen() + " on the map.";
        boolean ranks = press.firstOf() != null;
        if (ranks) {
            Optional<String> refused = refusedWays(press, screen.get());
            if (refused.isPresent()) return NOT_WRITTEN + refused.get();
        } else {
            if (!given(press.input())) return NOT_WRITTEN + "give the input's field, or firstOf's ways.";
            if (!screen.get().inputs().containsKey(press.input())) {
                return NOT_WRITTEN + press.screen() + " has no input " + press.input() + ".";
            }
        }
        String presses = ranks ? "the first shown of " + String.join(", ", press.firstOf().ways().stream()
                .map(way -> way.input().strip()).toList()) + " in " + press.firstOf().parameter().strip() + "'s order"
                + (given(press.firstOf().spentIf()) ? ", a way spent for the run when \""
                + press.firstOf().spentIf().strip() + "\" shows" : "")
                : press.input();
        if (screen.get().inputs().containsKey(press.name())) {
            return NOT_WRITTEN + press.screen() + " has an input " + press.name() + " already.";
        }
        boolean replaces = screen.get().actions().containsKey(press.name());
        if (ScreenMapRead.setup(values, found.get()).isEmpty()) {
            return NOT_WRITTEN + "Screens." + found.get() + " is written by hand, so it is left as it is.";
        }
        // By reference, Screens.X.field and Goals.Y: a run serves the goal only by its constant, and a value written out
        // in full is another goal (2026-11-29, GoogleSignIn's finishSignIn served nothing).
        Optional<Expr<Goal>> served = SdkExprs.goal(services, press.goal().strip());
        if (served.isEmpty()) return NOT_WRITTEN + "No goal Goals." + press.goal() + ".";
        Head head;
        try {
            head = ranks ? ranked(services, found.get(), press.firstOf())
                    : new Head(PRESS, List.of(SdkExprs.input(services, found.get(), press.input())
                    .orElseThrow(() -> new IllegalArgumentException("Screens." + found.get() + "." + press.input()
                            + " is no field yet."))), Function.identity());
        } catch (IllegalArgumentException refused) {
            return NOT_WRITTEN + refused.getMessage();
        }
        String spentIf = ranks && given(press.firstOf().spentIf()) ? press.firstOf().spentIf().strip() : null;
        boolean onSight = ranks && Boolean.TRUE.equals(press.firstOf().onSight());
        // The press's own calls after its factory, built once its words are Texts constants the action names.
        UnaryOperator<Expr<Do>> says = x -> {
            Expr<Do> at = head.steps().apply(x);
            if (spentIf != null) at = at.add(PlanEdits.SPENT_IF, SdkExprs.text(services, Words.of(spentIf)));
            if (onSight && !at.has(Do::onSight)) at = at.add(Do::onSight);
            at = at.add(PlanEdits.SERVES, List.of(served.get()));
            // The bot's own CalledBot, which the host writes as its Bots constant.
            if (calls) at = at.add(PlanEdits.THEN, Expr.of(called));
            if (answers) at = at.add(PlanEdits.IF_SHOWN, SdkExprs.text(services, Words.of(words)));
            if (unmet) at = at.add(Do::ifUnmet);
            if (answers || unmet) at = at.add(PlanEdits.ANSWERED_BY, Expr.of(answering));
            return at;
        };
        // An action rewritten keeps what press does not say (its needs, order, timing, checks), as written; its input,
        // goal and calls are the press's. A new field is declared, last in the screen's class.
        String answer = said(ScreenEdits.historyStep(services, (replaces ? "Change " : "Add ") + found.get() + "."
                        + press.name(),
                        () -> (answers ? ScreenEdits.keptText(services, Words.of(words)) : Optional.<String>empty())
                                .or(() -> spentIf != null
                                        ? ScreenEdits.keptText(services, Words.of(spentIf)) : Optional.empty())
                                .or(() -> replaces ? ScreenMapRead.editAction(values, found.get(), press.name(),
                                        was -> says.apply(PlanEdits.unpressed(was).made(head.factory(), head.args())))
                                        : ScreenMapRead.addAction(values, found.get(), press.name(),
                                        says.apply(Expr.call(head.factory(), head.args()))))),
                press.screen() + "." + press.name() + " presses " + presses + ", serving Goals."
                        + press.goal().strip() + (answers ? "; if \"" + words + "\" shows, calling Bots." + answerBot
                        + " and pressing again" : "") + (unmet ? "; if the goal stays unmet, calling Bots." + answerBot
                        + " and pressing again" : "") + (calls ? ", then calling Bots." + bot : "") + ".");
        if (!(calls || answers || unmet) || answer.startsWith(NOT_WRITTEN)) return answer;
        // The host writes a bot only as a constant of calls/Bots.java: one that file lacks yet drops the call unsaid.
        Optional<Do> written = ScreenMapRead.read(services).screen(found.get())
                .map(screenNow -> screenNow.actions().get(press.name()));
        boolean held = written.filter(w -> !calls || called.equals(w.then()))
                .filter(w -> answerBot == null || answering.equals(w.answeredBy())).isPresent();
        return held ? answer : NOT_WRITTEN + press.screen() + "." + press.name() + " was written without its call:"
                + " calls/Bots.java has no Bots." + (calls ? bot : answerBot)
                + " yet. Compile the bot once, then press again.";
    }

    /** Why {@code press}'s {@code firstOf} cannot be written on {@code screen}; empty when it can. */
    private static Optional<String> refusedWays(Press press, MapScreen screen) {
        FirstOf firstOf = press.firstOf();
        if (!ScreenTypes.isMethod(firstOf.parameter())) {
            return Optional.of("firstOf's parameter is a method reference: Running::twoStepWays.");
        }
        List<RankedWay> ways = firstOf.ways() == null ? List.of() : firstOf.ways();
        if (ways.isEmpty()) return Optional.of("firstOf names no way.");
        for (RankedWay way : ways) {
            if (way == null || !given(way.constant())) {
                return Optional.of("firstOf's ways each give a constant and an input.");
            }
            if (way.input() == null || !screen.inputs().containsKey(way.input().strip())) {
                return Optional.of(press.screen() + " has no input " + way.input() + ".");
            }
        }
        List<String> named = named(firstOf);
        Optional<String> twice = named.stream().filter(n -> named.indexOf(n) != named.lastIndexOf(n)).findFirst();
        if (twice.isPresent()) return Optional.of("firstOf names " + twice.get() + " twice.");
        if (given(firstOf.spentIf()) && (firstOf.spentIf().strip().length() > ScreenEdits.LONGEST_WORDS
                || firstOf.spentIf().contains("\n"))) {
            return Optional.of("give spentIf on one line, as the game shows it, up to " + ScreenEdits.LONGEST_WORDS
                    + " letters.");
        }
        if (given(press.input()) && !press.input().strip().equals(ways.getFirst().input().strip())) {
            return Optional.of("with firstOf, input is left out or its first way's.");
        }
        return Optional.empty();
    }

    /** An action's factory and its arguments, and the calls that follow it there: a press, or a ranked one's ways. */
    private record Head(Ref factory, List<Expr<?>> args, Function<Expr<Do>, Expr<Do>> steps) {
    }

    private static final Ref.Of1<Input, Do> PRESS = Do::press;
    /** {@link Do#pressFirst}, its enum the bot's own, which the plugin cannot name. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Ref.Of3<Params.Of, Enum, Input, Do> PRESS_FIRST = Do::pressFirst;

    /**
     * {@code Do.pressFirst(<parameter>, <first constant>, Screens.<screen>.<input>).or(…)….staysFor(…)}: the parameter
     * and each constant the bot's own, found by the host as typed (2026-12-14). Throws with why when one is not found.
     */
    private static Head ranked(StudioServices services, String screen, FirstOf firstOf) {
        String parameter = firstOf.parameter().strip();
        Expr<Params.Of> order = referenced(services, Params.Of.class, parameter)
                .orElseThrow(() -> new IllegalArgumentException("No parameter " + parameter + " in the bot."));
        List<Expr<?>> first = null;
        Function<Expr<Do>, Expr<Do>> steps = Function.identity();
        for (RankedWay way : firstOf.ways()) {
            Expr<Enum> constant = constant(services, way.constant());
            Expr<Input> input = SdkExprs.input(services, screen, way.input().strip())
                    .orElseThrow(() -> new IllegalArgumentException("Screens." + screen + "." + way.input().strip()
                            + " is no field yet."));
            if (first == null) first = List.of(order, constant, input);
            else steps = steps.andThen(x -> x.add(PlanEdits.OR, List.of(constant, input)));
        }
        for (String stay : stays(firstOf)) {
            Expr<Enum> constant = constant(services, stay);
            steps = steps.andThen(x -> x.add(PlanEdits.STAYS_FOR, List.of(constant)));
        }
        return new Head(PRESS_FIRST, first, steps);
    }

    /** The bot's enum constant {@code typed} names ({@code TwoStepWay.SMS_CODE}); throws when the bot has none. */
    private static Expr<Enum> constant(StudioServices services, String typed) {
        return referenced(services, Enum.class, typed).orElseThrow(() -> new IllegalArgumentException(
                "No constant " + typed.strip() + " of the bot's enums: TwoStepWay.SMS_CODE."));
    }

    /** {@code firstOf}'s stays, none when it names none. */
    private static List<String> stays(FirstOf firstOf) {
        return firstOf.stays() == null ? List.of() : firstOf.stays();
    }

    /** Every constant {@code firstOf} names, as typed: its ways' then its stays'. */
    private static List<String> named(FirstOf firstOf) {
        return Stream.concat(firstOf.ways().stream().map(RankedWay::constant), stays(firstOf).stream())
                .map(String::strip).toList();
    }

    private static boolean given(String text) {
        return text != null && !text.isBlank();
    }

    /** A linked bot's constant as written: {@code google choose-account} is {@code GOOGLE_CHOOSE_ACCOUNT}. */
    private static String botName(String text) {
        return text.strip().replaceAll("[\\s-]+", "_").toUpperCase(Locale.ROOT);
    }

    private static String unlinked(String bot, Map<String, CalledBot> linked) {
        return NOT_WRITTEN + "This bot links no bot Bots." + bot + (linked.isEmpty()
                ? "; link one first (bot_calls)." : "; it links " + String.join(", ", linked.keySet()) + ".");
    }

    /**
     * {@code Screens.<screen>.<field>.needs(Need.when(fact).isUnset())}, {@code .isSet()} or {@code .sameAs(other)}: the
     * action held back while the test says no (2026-12-09). A need of the action on the same fact is replaced, the rest
     * kept.
     */
    private static String needs(StudioServices services, Needs needs) {
        PluginValues values = services.pluginValues();
        if (values == null) return NOT_WRITTEN + "Studio has no source tree open.";
        if (!ScreenTypes.isMethod(needs.fact())) return NOT_WRITTEN + "A fact is a method reference: Progress::gold.";
        String named = needs.fact().strip();
        Optional<RunParameter> parameter = runParameter(services, named);
        Optional<Expr<Object>> tested = parameter.flatMap(p -> services.parameter(Object.class, p));
        if (tested.isEmpty()) return NOT_WRITTEN + "No fact " + named + "; add it first (add_fact).";
        String word = needs.test() == null ? "" : needs.test().strip().toLowerCase(Locale.ROOT);
        Expr<Condition> need;
        String says;
        switch (word) {
            case "is_set" -> {
                need = PlanEdits.test(tested.get(), TwoWay.IS_SET);
                says = named + " is set";
            }
            case "is_unset" -> {
                need = PlanEdits.test(tested.get(), TwoWay.IS_UNSET);
                says = named + " is unset";
            }
            case "same_as" -> {
                Optional<String> refused = ScreenEdits.otherFact(services, named, parameter.get().type(), needs.limit());
                if (refused.isPresent()) return NOT_WRITTEN + refused.get();
                Optional<Expr<Object>> other = factOf(services, needs.limit().strip());
                if (other.isEmpty()) return NOT_WRITTEN + "No fact " + needs.limit().strip() + ".";
                need = PlanEdits.sameAs(tested.get(), other.get());
                says = named + " is the same as " + needs.limit().strip();
            }
            default -> {
                return NOT_WRITTEN + "An action's need is is_set, is_unset or same_as.";
            }
        }
        ScreenGraph graph = ScreenMapRead.read(services);
        Optional<String> found = find(graph, needs.screen());
        if (found.isEmpty()) return NOT_WRITTEN + "No screen " + needs.screen() + " on the map.";
        String field = needs.field() == null ? "" : needs.field().strip();
        Optional<Do> written = ScreenMapRead.action(values, Member.of(found.get(), field));
        if (written.isEmpty()) return NOT_WRITTEN + needs.screen() + " has no action " + field + " the map reads.";
        Expr<Condition> added = need;
        // Its conditions said again in its one .needs(…), as written, but one on the same fact.
        return said(ScreenEdits.historyStep(services, "Change " + found.get() + "." + field,
                        () -> ScreenMapRead.editAction(values, found.get(), field, was -> {
                            List<Expr<? extends Condition>> kept = new ArrayList<>();
                            for (Expr<?> condition : was.args(PlanEdits.NEEDS)) {
                                if (!onFact(condition, named)) kept.add(condition.as(Condition.class));
                            }
                            kept.add(added);
                            return was.set(PlanEdits.NEEDS, kept);
                        })),
                found.get() + "." + field + " waits until " + says + ".");
    }

    /** Whether {@code condition} as written tests the fact {@code named}; false when it cannot be read. */
    private static boolean onFact(Expr<?> condition, String named) {
        try {
            return condition.value() instanceof ParamCheck check
                    && named.equals(ScreenTypes.referenceOf(check.when().parameter()));
        } catch (RuntimeException unreadable) {
            return false;
        }
    }

    /** The constant {@code typed} names: the constant itself, or the name the game shows, in any case. */
    private static Optional<String> find(ScreenGraph graph, String typed) {
        if (typed == null || typed.isBlank()) return Optional.empty();
        String wanted = typed.strip();
        return graph.screens().keySet().stream().filter(c -> c.equalsIgnoreCase(wanted)).findFirst()
                .or(() -> graph.screens().keySet().stream().filter(c -> graph.shown(c).equalsIgnoreCase(wanted))
                        .findFirst());
    }

    private static Optional<Goal> goal(StudioServices services, String name) {
        return services.pluginValues().open(SdkValues.GOALS, Member.of(name)).flatMap(ctx -> ctx.value(Goal.class));
    }

    private static boolean named(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    private static String delete(StudioServices services, String name) {
        PluginValues values = services.pluginValues();
        Member member = Member.of(name);
        if (!values.members(SdkValues.GOALS).contains(member)) return NOT_WRITTEN + "No goal Goals." + name + ".";
        return said(ScreenEdits.historyStep(services, "Delete Goals." + name,
                () -> values.remove(SdkValues.GOALS, member)), "Goals." + name + " is deleted.");
    }

    /** A goal as the list says it: a sign-in check by its parameter, a done goal, a fact's test, else its type. */
    private static String said(Goal goal) {
        if (goal instanceof Goal.Done) return "done once its action went through" + kept(goal.keeps());
        if (!(goal instanceof Goal.Of(var check, var when, var keeps))) return goal.getClass().getSimpleName();
        String what = check instanceof Condition.Not(Condition inner) ? "not (" + checked(inner) + ")" : checked(check);
        return (when == null ? what : what + ", while " + when.getClass().getSimpleName()) + kept(keeps);
    }

    /** What a goal keeps when it first holds, as the list says it; {@code ""} for nothing. */
    private static String kept(com.botmaker.sdk.api.plan.Keep keep) {
        return keep == null ? "" : "; keeps " + ScreenTypes.referenceOf(keep.from()) + " into "
                + ScreenTypes.referenceOf(keep.into());
    }

    /** A sign-in check by its parameter, a fact's test as Need names it ({@code Progress::gold at_least 100}). */
    private static String checked(Condition check) {
        if (check instanceof SignedInCheck signedIn) return "signed in to " + ScreenTypes.referenceOf(signedIn.email());
        if (!(check instanceof ParamCheck need)) return check.getClass().getSimpleName();
        String fact = ScreenTypes.referenceOf(need.when().parameter());
        if (need.test() == ParamCheck.Test.HAS) {
            String row = ScreenTypes.rowOf(need);
            return fact + (row.isEmpty() ? " has a row" : " has a row whose " + row);
        }
        String test = need.test() == ParamCheck.Test.IS_TRUE ? "is" : need.test().name().toLowerCase(Locale.ROOT);
        Object value = need.other() != null ? ScreenTypes.referenceOf(need.other()) : need.value();
        return fact + " " + test + (value == null ? "" : " " + value);
    }

    private static String said(Optional<String> failed, String done) {
        return failed.map(why -> NOT_WRITTEN + why).orElse(done);
    }
}
