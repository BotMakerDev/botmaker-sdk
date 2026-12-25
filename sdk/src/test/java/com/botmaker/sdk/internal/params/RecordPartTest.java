// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Param;
import com.botmaker.bot.params.Params;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.internal.params.fixture.Screens;
import com.botmaker.sdk.internal.params.fixture.Shapes;
import com.botmaker.sdk.internal.params.fixture.params.bot.Wallet;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code Login::email} reads the part of the bot's one {@code Login} parameter; none or two are refused with words. */
public class RecordPartTest {

    /** A pooled login, as the sign-in bot keeps one. */
    public record Login(String email, Secret password, Secret code) {}

    /** The bot's one login; what a pool dealt this run. */
    @Param
    public static class SignInParams {
        public static Login dealt;

        public Login login() {
            return dealt;
        }
    }

    /** A second group with a login of its own: a part cannot say which. */
    @Param
    public static class Other {
        public Login spare() {
            return null;
        }
    }

    @AfterEach
    void forget() {
        SignInParams.dealt = null;
        ParamsMemory.groups(List.of());
    }

    @Test
    void aPartReadsTheBotsOneParameterOfItsRecord() {
        ParamsMemory.groups(List.of(SignInParams.class));
        SignInParams.dealt = new Login("farm@example.com", Secret.of("farm password"), Secret.of(""));
        assertEquals("farm@example.com", Params.get(Login::email));
        assertEquals(Secret.of("farm password"), Params.get(Login::password));
        assertEquals("farm@example.com", Params.known(Login::email).orElseThrow());
        SignInParams.dealt = null;
        assertNull(Params.get(Login::email), "no login dealt: no part");
    }

    @Test
    void noneOrTwoParametersOfTheRecordAreRefusedWithWords() {
        IllegalArgumentException none = assertThrows(IllegalArgumentException.class, () -> Params.get(Login::email));
        assertTrue(none.getMessage().contains("no parameter of that type"), none.getMessage());
        assertTrue(none.getMessage().contains("Login login()"), none.getMessage());

        ParamsMemory.groups(List.of(SignInParams.class, Other.class));
        IllegalArgumentException two = assertThrows(IllegalArgumentException.class, () -> Params.get(Login::email));
        assertTrue(two.getMessage().contains("2 parameters"), two.getMessage());
        assertTrue(two.getMessage().contains("SignInParams.login"), two.getMessage());
    }

    @Test
    void aPartIsNeverSetAlone() {
        ParamsMemory.groups(List.of(SignInParams.class));
        IllegalArgumentException set = assertThrows(IllegalArgumentException.class,
                () -> Params.set(Login::email, "x@example.com"));
        assertTrue(set.getMessage().contains("set or forget the whole parameter"), set.getMessage());
    }

    @Test
    void aPartOfAFactIsKnownWhileTheFactIs() {
        AtomicLong now = new AtomicLong(1_000);
        ParamsMemory.startOver();
        ParamsMemory.clock(now::get);
        ParamsMemory.groups(List.of(Wallet.class));
        ScreenMaps.use(ScreenGraph.ofScreens(Map.of("SHOP", new Screens.Shop())));
        RunFacts.use(List.of(Wallet.class), (constant, fields) -> Optional.empty());
        try {
            assertEquals(Optional.empty(), Params.known(Shapes.Visit::app), "never read");
            assertEquals(Answer.UNKNOWN, Need.when(Shapes.Visit::app).is("Mail").answer());

            Params.set(Wallet::last, new Shapes.Visit("Mail", "today"));
            assertEquals(Optional.of("Mail"), Params.known(Shapes.Visit::app));
            assertEquals(Answer.YES, Need.when(Shapes.Visit::app).is("Mail").answer());

            now.addAndGet(Readout.READING_HOLDS.toMillis() + 1);
            assertEquals(Optional.empty(), Params.known(Shapes.Visit::app), "stale");

            Params.set(Wallet::last, new Shapes.Visit("Mail", "today"));
            Params.forget(Wallet::last);
            assertEquals(Optional.empty(), Params.known(Shapes.Visit::app), "forgotten");
        } finally {
            RunFacts.use(List.of(), (constant, fields) -> Optional.empty());
            ScreenMaps.use(null);
            ParamsMemory.startOver();
        }
    }

    @Test
    void refreshingAPartRefreshesItsParameter() {
        ParamsMemory.startOver();
        ParamsMemory.groups(List.of(Wallet.class));
        assertEquals(Optional.empty(), Params.refresh(Shapes.Visit::app), "no screen feeds it, and it was never set");

        Params.set(Wallet::last, new Shapes.Visit("Mail", "today"));
        assertEquals(Optional.of("Mail"), Params.refresh(Shapes.Visit::app));
        ParamsMemory.startOver();
    }

    @Test
    void isSetHoldsOnlyForAValueNotBlank() {
        ParamsMemory.groups(List.of(SignInParams.class));
        SignInParams.dealt = new Login("farm@example.com", Secret.of("farm password"), Secret.of(""));
        assertEquals(Answer.YES, Need.when(Login::password).isSet().answer());
        assertEquals(Answer.NO, Need.when(Login::code).isSet().answer(), "a blank secret is no code");
        SignInParams.dealt = null;
        assertEquals(Answer.NO, Need.when(Login::email).isSet().answer(), "no login dealt");
    }
}
