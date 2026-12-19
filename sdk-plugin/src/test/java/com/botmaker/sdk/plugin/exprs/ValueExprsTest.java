// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.exprs;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.bot.GameVm;
import com.botmaker.sdk.api.bot.LaunchChoice;
import com.botmaker.sdk.api.bot.Launcher;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.PictureTag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ValueExprs}: each builder's expression written whole through the host's real grammar and read back as the
 * value it was built from. A kind no factory builds fails here: the switches below name every kind, so a new one does
 * not compile until it has a sample.
 */
class ValueExprsTest {

    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of());
    private static final BotNames NAMES = new BotNames() {
    };

    /** {@code expr} written as new Java, then read back: the Java and the value it reads as. */
    private static <T> T roundTrip(Expr<T> expr, Class<T> type) {
        String java = GRAMMAR.write(expr, null, NAMES).orElseThrow().source();
        Expr<T> read = GRAMMAR.expression(type, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
        assertEquals(java, GRAMMAR.write(read, null, NAMES).orElseThrow().source(), "written again differently");
        return read.value();
    }

    private static Place place(Place.Kind kind) {
        return switch (kind) {
            case ANDROID -> Place.android("Pixel");
            case DESKTOP -> Place.desktop();
            case PRIVATE_DISPLAY -> Place.privateDisplay(2);
            case VM -> Place.vm("win11");
            case UNKNOWN -> null;
        };
    }

    private static Account account(Account.Kind kind) {
        return switch (kind) {
            case GOOGLE -> Account.google("someone@example.com");
            case FACEBOOK -> Account.facebook("someone");
            case MAIL -> Account.mail("someone@example.com");
            case LAUNCH_TARGET -> Account.of("emu-app:com.game", "main");
            case UNKNOWN -> null;
        };
    }

    @Test
    void everyKindOfPlaceReadsBackAsItself() {
        Arrays.stream(Place.Kind.values()).map(ValueExprsTest::place).filter(Objects::nonNull)
                .forEach(place -> assertEquals(place, roundTrip(ValueExprs.place(place), Place.class)));
    }

    @Test
    void everyKindOfAccountReadsBackAsItselfWithEachOfItsCalls() {
        Arrays.stream(Account.Kind.values()).map(ValueExprsTest::account).filter(Objects::nonNull)
                .forEach(account -> assertEquals(account, roundTrip(ValueExprs.account(account), Account.class)));
        Account full = Account.of("emu-app:com.game", "main").signsInWith(Account.google("someone@example.com"))
                .playsAt(Place.android("Pixel")).note("the farm");
        assertEquals(full, roundTrip(ValueExprs.account(full), Account.class));
        assertEquals(Account.none(), roundTrip(ValueExprs.account(Account.none()), Account.class));
    }

    @Test
    void googleAccountsReadBack() {
        for (GoogleAccount account : List.of(GoogleAccount.of("someone@example.com"), GoogleAccount.none()))
            assertEquals(account, roundTrip(ValueExprs.googleAccount(account), GoogleAccount.class));
    }

    @Test
    void aGameVersionReadsBackWithItsRangeAndSigner() {
        for (GameVersion version : List.of(GameVersion.of("com.game", 12, "1.2"),
                GameVersion.of("com.game", 12, "1.2").upTo(20).upToName("2.0").signedBy("ab12")))
            assertEquals(version, roundTrip(ValueExprs.gameVersion(version), GameVersion.class));
    }

    @Test
    void aDigitSetReadsBackWithItsFrame() {
        for (DigitSet set : List.of(new DigitSet("digits/gold"), new DigitSet("digits/gold").in(new Size(1280, 720))))
            assertEquals(set, roundTrip(ValueExprs.digitSet(set), DigitSet.class));
    }

    @Test
    void theNamedValuesReadBack() {
        assertEquals(Launcher.of("steam:570"), roundTrip(ValueExprs.launcher("steam:570"), Launcher.class));
        assertEquals(LaunchChoice.of(""), roundTrip(ValueExprs.launchChoice(""), LaunchChoice.class));
        assertEquals(GameVm.of("win11"), roundTrip(ValueExprs.gameVm("win11"), GameVm.class));
        assertEquals(Words.of("Play"), roundTrip(ValueExprs.words("Play"), Words.class));
        assertEquals(PictureTag.named("menu"), roundTrip(ValueExprs.pictureTag("menu"), PictureTag.class));
    }

    /** A capture source compares by the Java it is written as: the sources have no value equality. */
    @Test
    void everyCaptureSourceAFactoryBuildsIsWrittenAndReadBack() {
        for (CaptureSource source : List.of(CaptureSource.emulator("Pixel"), CaptureSource.window("game.exe", "Game"),
                CaptureSource.monitor(1), CaptureSource.desktop(), CaptureSource.automatic(),
                CaptureSource.window("game.exe", "").region(0, 0, 100, 40)))
            assertTrue(roundTrip(ValueExprs.captureSource(source), CaptureSource.class) != null, source::toString);
    }
}
