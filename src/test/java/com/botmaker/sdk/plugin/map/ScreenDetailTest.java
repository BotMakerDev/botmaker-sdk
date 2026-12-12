// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.params.RecordPartTest;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** read_map's one-screen view: what a screen declares beside its inputs. */
class ScreenDetailTest {

    private static MapScreen password() {
        Button show = MapFixtures.click("show_password");
        TextField field = TextField.of(MapFixtures.picture("password_field"))
                .typesSecret(RecordPartTest.Login::password);
        return new MapScreen(Setup.named("Enter password"), Map.of("showPasswordButton", show,
                "passwordField", field))
                .withMark("passwordTitle", Mark.of(MapFixtures.picture("password_title")))
                .withAction("showPassword", Do.press(show).takes(Duration.ofSeconds(2)))
                .withAction("typePassword", Do.press(field.button()).needs((Condition) () -> Answer.YES));
    }

    @Test
    void listsTheMarkAndTheActionsByName() {
        List<String> lines = ScreenDetail.lines(password());
        assertEquals(3, lines.size(), lines.toString());
        assertTrue(lines.get(0).startsWith("mark passwordTitle: "), lines.get(0));
        assertTrue(lines.get(1).startsWith("do showPassword: presses showPasswordButton"), lines.get(1));
        assertTrue(lines.get(2).startsWith("do typePassword: presses passwordField"), lines.get(2));
    }

    /** The bot's ways, as Google's two-step list's (2026-12-11). */
    enum TwoStepWay { TAP_YES, SMS_CODE }

    @Test
    void aPressOfTheFirstShownSaysItsWaysAndTheirOrder() {
        Button yes = MapFixtures.click("yes");
        Button sms = MapFixtures.click("sms");
        Params.Of<?, ?> order = ScreenTypes.parameterReference("Running::twoStepWays");
        @SuppressWarnings({"unchecked", "rawtypes"})
        Do first = Do.pressFirst((Params.Of) order, TwoStepWay.TAP_YES, yes).or(TwoStepWay.SMS_CODE, sms);

        String said = ScreenDetail.action(Map.of("tapYes", yes, "smsCode", sms), "pickWay", first);

        assertTrue(said.startsWith("do pickWay: presses the first shown of tapYes (TAP_YES), smsCode (SMS_CODE),"
                + " in Running::twoStepWays's order"), said);
    }

    @Test
    void aGoalAndATimeAreSaidNotLost() {
        Button fight = MapFixtures.click("fight");
        String said = ScreenDetail.action(Map.of("fight", fight), "go", Do.press(fight)
                .serves(new Goal.Of(() -> Answer.YES, null, null)).every(Duration.ofSeconds(30)));
        assertTrue(said.contains("serves a goal"), said);
        assertTrue(said.contains("every 30 s"), said);
    }

    @Test
    void showsTheDoAndItsGoal() {
        String said = ScreenDetail.lines(password()).get(1);
        assertTrue(said.contains("takes 2 s"), said);
        assertTrue(ScreenDetail.lines(password()).get(2).contains("needs a check"));
    }

    @Test
    void anAbsentMarkSaysSo() {
        assertTrue(ScreenDetail.mark("ad", Mark.of(MapFixtures.picture("ad")).absent()).endsWith(", absent"));
    }

    @Test
    void typedFieldPrintsTargetNameNeverAValue() {
        String trait = ScreenCards.fieldTrait(TextField.of(MapFixtures.picture("f"))
                .typesSecret(RecordPartTest.Login::password).button());
        assertEquals("types a secret", trait, "a reference the map cannot name is not made up");
        assertEquals("types \"Dragons\", then Enter", ScreenCards.fieldTrait(TextField.of(MapFixtures.picture("f"))
                .types(Words.of("Dragons")).submitting().button()));
    }

    @Test
    void aFieldTypingASecretDoesNotSayItTypesTheBodysText() {
        String trait = ScreenCards.fieldTrait(TextField.of(MapFixtures.picture("f"))
                .typesSecret(RecordPartTest.Login::password).button());
        assertFalse(trait.contains("body"), trait);
    }
}
