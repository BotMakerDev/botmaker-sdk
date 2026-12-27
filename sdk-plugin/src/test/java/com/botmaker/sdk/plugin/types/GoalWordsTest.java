// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.params.ParamCheck;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What a goal asks, in words, among them the goals of the bots people run, as their Goals.java writes them. */
class GoalWordsTest {

    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of(PlanTypes.GOAL_OF_SHAPE,
            PlanTypes.KEEP_SHAPE, PlanTypes.NEED_EQUAL_TO_SHAPE, ScreenTypes.WHEN_SHAPE, ScreenTypes.SAME_AS_SHAPE,
            ScreenTypes.HAS_SHAPE, ScreenTypes.SIGNED_IN_SHAPE, ScreenTypes.CONDITION_NOT_SHAPE));

    /** {@code java}, a goal of a bot that has no constant to look up, by its value. */
    private static String read(String java) {
        String full = java.replace("Goal.of", "com.botmaker.sdk.api.plan.Goal.of")
                .replace("Need.", "com.botmaker.sdk.api.plan.Need.").replace("Keep.", "com.botmaker.sdk.api.plan.Keep.")
                .replace("Accounts.", "com.botmaker.sdk.api.signin.Accounts.")
                .replace("Condition.", "com.botmaker.sdk.api.screens.Condition.");
        Goal goal = (Goal) GRAMMAR.read(Goal.class, SourceNode.parse(full).orElseThrow(), BotNames.NONE)
                .orElseThrow(() -> new AssertionError("no value of " + java));
        return said(goal);
    }

    private static String said(Goal goal) {
        return GoalWords.said(goal, action -> Optional.empty(), ZoneOffset.UTC);
    }

    @Test
    void theGoalsOfRealBotsReadAsValuesAndAreSaid() {
        assertEquals("Progress › googleBound is \"Account Bound\"; keeps Progress › gameId into Progress › boundGameId",
                read("Goal.of(Need.equalTo(Progress::googleBound, \"Account Bound\"))"
                        + ".keeps(Keep.into(Progress::boundGameId, Progress::gameId))"), "SwordXStaff, GOOGLE_LINKED");
        assertEquals("Progress › gameId is the same as Progress › boundGameId",
                read("Goal.of(Need.when(Progress::gameId).sameAs(Progress::boundGameId))"),
                "SwordXStaff, GOOGLE_SIGNED_IN");
        assertEquals("signed in to GoogleAccount › login",
                read("Goal.of(Accounts.signedIn(GoogleAccount::login))"), "GoogleSignIn, SIGNED_IN");
        assertEquals("not (Progress › googleAccounts has a row whose Shapes.GoogleAccount::email is"
                        + " GoogleAccount › login)",
                read("Goal.of(Condition.not(Need.when(Progress::googleAccounts)"
                        + ".has(Shapes.GoogleAccount::email, GoogleAccount::login)))"), "GoogleSignOut, SIGNED_OUT");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aDoneGoalNamesItsActionAndWhenItHolds() {
        // As Studio reads () -> Screens.ARENA.fight: the reference to the field, wherever a Do is asked for.
        Supplier<Do> fight = (Supplier<Do>) (Supplier<?>) () -> BotConstants.input("ARENA", "fight");
        Reset five = Reset.daily(LocalTime.of(5, 0));

        assertEquals("ARENA.fight done", said(Goal.done(fight)));
        assertEquals("ARENA.fight done within 1h", said(Goal.done(fight).within(Duration.ofHours(1))));
        assertEquals("an action done since 05:00 (Europe/Paris)",
                said(Goal.done(() -> null).since(five.in(ZoneId.of("Europe/Paris")))));
        assertEquals("an action done since 05:00 (Z)", said(Goal.done(() -> null).since(five)),
                "no zone of its own: the game's");
    }

    @Test
    void joinedChecksAndACheckThatNamesNothing() {
        Condition gold = ScreenTypes.test("Progress::gold", ParamCheck.Test.AT_LEAST, 100);
        Condition open = ScreenTypes.test("Progress::open", ParamCheck.Test.IS_TRUE, null);

        assertEquals("(Progress › gold at least 100 and Progress › open is true)",
                GoalWords.condition(new Condition.All(List.of(gold, open))));
        assertEquals("(Progress › gold at least 100 or Progress › open is true)",
                GoalWords.condition(new Condition.Any(List.of(gold, open))));
        assertEquals("Progress › gold at least 100, while Progress › open is true", said(Goal.of(gold).when(open)));
        assertEquals("its own check", GoalWords.condition(() -> true));
    }

    @Test
    void agesReadAsAPersonSaysThem() {
        Instant now = Instant.parse("2026-11-06T12:00:00Z");
        assertEquals("just now", GoalWords.ago(now.minusSeconds(20), now));
        assertEquals("5 min ago", GoalWords.ago(now.minus(Duration.ofMinutes(5)), now));
        assertEquals("3 h ago", GoalWords.ago(now.minus(Duration.ofMinutes(200)), now));
        assertEquals("4 days ago", GoalWords.ago(now.minus(Duration.ofDays(4)), now));
    }
}
