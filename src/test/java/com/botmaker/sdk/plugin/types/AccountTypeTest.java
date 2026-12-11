// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A game account as the grammar writes it (claimed accounts, run-places phase 7c). */
class AccountTypeTest {

    private static final Account MAIN = Account.of("emu-app:com.game", "Main").note("the farm")
            .signsInWith(Account.google("main@gmail.com")).playsAt(Place.android("MEmu_1"));

    private static List<ComponentType<Account>> declared() {
        List<ComponentType<Account>> all = new ArrayList<>(List.of(SdkTypes.ACCOUNT));
        all.addAll(SdkTypes.ACCOUNT_OTHERS);
        return all;
    }

    private static <T> T roundTrip(ComponentType<T> shape, T value) {
        return shape.build(shape.components(value));
    }

    /** The key a game was signed by is written beside its version, and read back (2026-12-11). */
    @Test
    void aGameVersionKeepsItsSignerThroughTheGrammar() {
        GameVersion plain = GameVersion.of("com.example.game", 41, "1.4.1").upTo(43).upToName("1.4.3");
        assertEquals(plain, roundTrip(SdkTypes.GAME_VERSION, plain));
        GameVersion signed = plain.signedBy("0f0eb7c9");
        assertEquals(signed, roundTrip(SdkTypes.GAME_VERSION, signed));
        assertNotEquals(plain, signed);
    }

    @Test
    void aReferenceToTheSdksAccountIsWrittenInFullSoTheBotImportsIt() {
        assertEquals(Account.class.getName() + "::login", ScreenTypes.referenceOf(ScreenTypes.parameterReference(" Account::login ")));
        assertEquals("Login::email", ScreenTypes.referenceOf(ScreenTypes.parameterReference("Login::email")),
                "a class of the bot's own stays as written");
    }

    /** The Google account a bot declares ({@code Google.account()}) is the SDK's too, never a group of the bot's. */
    @Test
    void aReferenceToTheSdksGoogleAccountIsWrittenInFullSoTheBotImportsIt() {
        assertEquals(GoogleAccount.class.getName() + "::login",
                ScreenTypes.referenceOf(ScreenTypes.parameterReference("GoogleAccount::login")));
    }

    @Test
    void aLaunchTargetsAccountIsWrittenWithItsLinksAndReadBackEqual() {
        assertEquals(SdkTypes.ACCOUNT, ComponentType.writer(declared(), MAIN));
        assertEquals(MAIN, roundTrip(SdkTypes.ACCOUNT, MAIN));
        Account bare = Account.of("steam:1145350", "alt");
        assertEquals(bare, roundTrip(SdkTypes.ACCOUNT, bare));
        assertEquals(Account.none(), roundTrip(SdkTypes.ACCOUNT, Account.none()));
    }

    @Test
    void theAccountItSignsInWithIsWrittenByItsKindsFactory() {
        assertEquals(SdkTypes.ACCOUNT_OTHERS.get(0), ComponentType.writer(declared(), Account.google("a@gmail.com")));
        assertEquals(SdkTypes.ACCOUNT_OTHERS.get(1), ComponentType.writer(declared(), Account.facebook("a player")));
        assertEquals(SdkTypes.ACCOUNT_OTHERS.get(2), ComponentType.writer(declared(), Account.mail("a@mail.com")));
        Account noted = Account.google("a@gmail.com").note("work");
        assertEquals(noted, roundTrip(SdkTypes.ACCOUNT_OTHERS.get(0), noted));
    }

    @Test
    void anAccountIsKeyedByKindTargetAndLoginAndItsPasswordIsTheSecretOfThatKey() {
        assertEquals("launch-target:emu-app:com.game:main", MAIN.toString());
        assertEquals("google:main@gmail.com", Account.google(" Main@gmail.com ").toString());
        assertEquals("launch-target:emu-app:com.game:main", MAIN.password().name());
        assertTrue(Account.none().password().isBlank());
        assertTrue(Account.none().isNone());
        assertNotEquals(MAIN, MAIN.playsAt(null), "the links are parts of the value");
        assertEquals("", Account.google("a@gmail.com").target(), "only a launch target's account has one");
    }

    @Test
    void aGoogleAccountNamesTheSameSecretAsTheBooksAccount() {
        assertEquals(Account.google("Main@gmail.com").password(), GoogleAccount.of(" Main@gmail.com ").password());
        assertEquals("google:main@gmail.com", GoogleAccount.of("Main@gmail.com").password().name());
    }

    @Test
    void noneHasAnEmptySecretName() {
        assertTrue(GoogleAccount.none().isNone());
        assertEquals("", GoogleAccount.none().password().name());
        assertEquals(GoogleAccount.none(), GoogleAccount.of(" "));
    }

    @Test
    void aGoogleAccountIsWrittenByItsFactoryAndReadBackEqual() {
        GoogleAccount main = GoogleAccount.of("a@b.c");
        assertEquals(main, roundTrip(SdkTypes.GOOGLE_ACCOUNT, main));
        assertEquals(GoogleAccount.none(), roundTrip(SdkTypes.GOOGLE_ACCOUNT, GoogleAccount.none()));
        assertEquals(List.of("a@b.c"), SdkTypes.GOOGLE_ACCOUNT.components(main));
    }

    @Test
    void onlyALaunchTargetsAccountTakesLinksAndItSignsInWithNoOtherLaunchTargetsAccount() {
        assertThrows(IllegalArgumentException.class,
                () -> Account.of("emu-app:com.game", "main").signsInWith(Account.of("steam:1", "other")));
        assertThrows(IllegalArgumentException.class,
                () -> Account.google("a@gmail.com").playsAt(Place.desktop()));
        assertThrows(IllegalArgumentException.class,
                () -> Account.google("a@gmail.com").signsInWith(Account.mail("b@mail.com")));
    }
}
