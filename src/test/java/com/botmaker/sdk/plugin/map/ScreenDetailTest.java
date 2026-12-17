// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.params.RecordPartTest;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** read_map's one-screen view: what a screen declares beside its inputs. */
class ScreenDetailTest {

    /** A password screen as the bot writes it: its lines, each part evaluated alone. */
    private static List<String> password() {
        Map<String, String> seeds = new LinkedHashMap<>();
        seeds.put("PASSWORD", "Setup.named(\"Enter password\")");
        seeds.put("PASSWORD.showPasswordButton", "Button.of(Pictures.SHOW_PASSWORD)");
        seeds.put("PASSWORD.passwordField", "Button.of(Pictures.PASSWORD_FIELD)");
        seeds.put("PASSWORD.passwordTitle", "Mark.of(Pictures.PASSWORD_TITLE)");
        seeds.put("PASSWORD.showPassword", "Do.press(Button.of(Pictures.SHOW_PASSWORD)).takes(Duration.ofSeconds(2))");
        seeds.put("PASSWORD.typePassword", "Do.press(Button.of(Pictures.PASSWORD_FIELD)).needs(Bot::ready)");
        Map<String, Expr<?>> own = MapSeeds.shape(seeds, Map.of()).screen("PASSWORD").orElseThrow().own();
        Map<String, Input> inputs = new LinkedHashMap<>();
        own.forEach((field, part) -> {
            if (part.is(Input.class)) SdkExprs.value(part.as(Input.class)).ifPresent(i -> inputs.put(field, i));
        });
        return ScreenDetail.lines(own, inputs);
    }

    @Test
    void listsTheMarkAndTheActionsByName() {
        List<String> lines = password();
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
        String said = password().get(1);
        assertTrue(said.contains("takes 2 s"), said);
        assertTrue(password().get(2).contains("needs Bot::ready"), password().get(2));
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
