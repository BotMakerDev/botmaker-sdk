// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.signin.SignedInCheck;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import static com.botmaker.sdk.plugin.assist.ScreenEdits.NOT_WRITTEN;

/**
 * The assistant's goals (2026-11-28): the bot's {@code Goals} listed, a goal made a sign-in check
 * ({@code Goal.of(Accounts.signedIn(Account::login))}), or a goal deleted, each one step of Studio's history as the
 * 🎯 Goals window's writes are. A goal written by hand the editor cannot read is listed as such and left alone.
 */
final class GoalTools {

    /** One edit of the bot's goals. */
    sealed interface Edit {
    }

    @Describe("make the goal (new or existing) hold while Android holds the account a parameter names: "
            + "Goal.of(Accounts.signedIn(parameter))")
    record SignedIn(@Describe("the goal, UPPER_SNAKE: SIGNED_IN") String goal,
                    @Describe("the parameter holding the account's address: Account::login (the account the run is "
                            + "dealt from the book) or a String parameter") String parameter) implements Edit {
    }

    @Describe("delete a goal; refused while a plan or anything else uses it")
    record Delete(String goal) implements Edit {
    }

    static final List<AssistantTool<?>> TOOLS = List.of(
            AssistantTool.named("list_goals")
                    .describedAs("The bot's goals, each with what it checks as the editor reads it")
                    .takesNothing().handledBy(GoalTools::list),
            ToolTiming.actions("edit_goals", "Makes a goal a sign-in check or deletes one, as the 🎯 Goals "
                    + "window writes them", Edit.class, GoalTools::edit));

    /** A method reference and nothing else, since it is written into the bot's Java: {@code Account::login}. */
    private static final Pattern REFERENCE = Pattern.compile(
            "\\p{javaJavaIdentifierStart}[\\p{javaJavaIdentifierPart}.]*::\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*");

    private GoalTools() {}

    static AgentReply list(AssistantTool.None none, AgentContext context) {
        return FxCall.call(() -> {
            PluginValues values = context.services().pluginValues();
            if (values == null) return AgentReply.refused("Studio has no source tree open.");
            List<String> lines = new ArrayList<>();
            for (Member member : values.members(SdkValues.GOALS)) {
                Optional<Goal> goal = values.open(SdkValues.GOALS, member).flatMap(ctx -> ctx.value(Goal.class));
                lines.add(member.name() + ": " + goal.map(GoalTools::said).orElse("written by hand"));
            }
            return AgentReply.text(lines.isEmpty() ? "No goals yet." : String.join("\n", lines));
        });
    }

    static AgentReply edit(Edit edit, AgentContext context) {
        String said = FxCall.call(() -> switch (edit) {
            case SignedIn signedIn -> signedIn(context.services(), signedIn);
            case Delete delete -> delete(context.services(), delete.goal().strip());
        });
        return said.startsWith(NOT_WRITTEN) ? AgentReply.refused(said) : AgentReply.text(said);
    }

    private static String signedIn(StudioServices services, SignedIn edit) {
        PluginValues values = services.pluginValues();
        if (values == null) return NOT_WRITTEN + "Studio has no source tree open.";
        String name = edit.goal() == null ? "" : edit.goal().strip();
        if (!name.matches("[A-Z][A-Z0-9_]*")) return NOT_WRITTEN + "A goal's name is UPPER_SNAKE: SIGNED_IN.";
        if (edit.parameter() == null || !REFERENCE.matcher(edit.parameter().strip()).matches()) {
            return NOT_WRITTEN + "The parameter is a method reference: Account::login.";
        }
        Goal goal = Goal.of(new SignedInCheck(ScreenTypes.parameterReference(edit.parameter())));
        Member member = Member.of(name);
        boolean had = values.members(SdkValues.GOALS).contains(member);
        // The holder first: a Goals class written by hand without its mark is marked, and none at all is written.
        return said(ScreenEdits.historyStep(services, "Edit Goals." + name, () -> values.create(SdkValues.GOALS)
                        .or(() -> values.open(SdkValues.GOALS, member).map(ctx -> ctx.write(goal))
                                .orElseGet(() -> values.add(SdkValues.GOALS, member, goal)))),
                "Goals." + name + (had ? " holds" : " is written, holding") + " while " + edit.parameter().strip()
                        + "'s account is signed in.");
    }

    private static String delete(StudioServices services, String name) {
        PluginValues values = services.pluginValues();
        if (values == null) return NOT_WRITTEN + "Studio has no source tree open.";
        Member member = Member.of(name);
        if (!values.members(SdkValues.GOALS).contains(member)) return NOT_WRITTEN + "No goal Goals." + name + ".";
        return said(ScreenEdits.historyStep(services, "Delete Goals." + name,
                () -> values.remove(SdkValues.GOALS, member)), "Goals." + name + " is deleted.");
    }

    /** A goal as the list says it: a sign-in check by its parameter, else its check's type. */
    private static String said(Goal goal) {
        if (!(goal instanceof Goal.Of(var check, var when))) return goal.getClass().getSimpleName();
        String what = check instanceof SignedInCheck signedIn
                ? "signed in to " + ScreenTypes.referenceOf(signedIn.email())
                : check.getClass().getSimpleName();
        return when == null ? what : what + ", while " + when.getClass().getSimpleName();
    }

    private static String said(Optional<String> failed, String done) {
        return failed.map(why -> NOT_WRITTEN + why).orElse(done);
    }
}
