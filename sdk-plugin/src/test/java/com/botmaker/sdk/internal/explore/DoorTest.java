// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.text.TextResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What tells a shop's door from a purchase, one condition at a time. */
class DoorTest {

    private static final Verdict FREE = new Verdict.Free();

    private static Guards.Around read(String... lines) {
        return new Guards.Around(Stream.of(lines)
                .map(line -> new TextResult(line, new Rect(0, 0, 9, 9), 90, TextResult.Level.LINE)).toList(),
                Foreground.UNKNOWN, List.of());
    }

    private static boolean door(String label, Guards.Around around) {
        return Door.refusal(label, FREE, false, around).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"buyOrTrade", "BuyAndSellButton", "sell_or_buy", "Buy & sell", "Buy/Trade", "market"})
    void aNameThatJoinsBuyingToAnotherThingDoneThereIsADoor(String label) {
        assertTrue(door(label, read("Buy or trade", "Harbour")), label);
    }

    @ParameterizedTest
    @ValueSource(strings = {"buy", "buyButton", "Purchase", "buy_icon"})
    void aNameThatIsOnlyTheBuyingWordIsAPurchase(String label) {
        assertTrue(!door(label, read("Buy or trade")), label);
    }

    /** Another word beside buying is not enough: these confirm or make a purchase. */
    @ParameterizedTest
    @ValueSource(strings = {"Buy now", "Confirm purchase", "buyAll", "buyPack", "Buy and equip", "Buy or cancel",
            "Tap to buy", "buyAndSellAll", "purchaseHistory", "Complete purchase"})
    void aNameThatMayConfirmAPurchaseIsNoDoor(String label) {
        assertTrue(!door(label, read("Buy or trade")), label);
        assertTrue(!door("market", read("Buy or trade", label)), label + " read on it");
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf(label, PressTag.DOOR));
    }

    @ParameterizedTest
    @ValueSource(strings = {"buyAndDelete", "buyOrSubscribe", "payAndTrade", "signOut", "checkout"})
    void aNameWithAnyOtherDeniedWordIsNoDoor(String label) {
        assertTrue(!door(label, read("Buy or trade")), label);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Buy", "BUY!", "Purchase", "Buy or trade for 30", "€", "30 gems", "Pay here"})
    void whatIsReadOnOrBesideItMakesItAPurchase(String line) {
        assertTrue(!door("buyOrTrade", read("Buy or trade", line)), line);
    }

    /** The icon of a button is read as a letter before its words. */
    @Test
    void anIconReadAsALetterIsNoOtherWord() {
        assertTrue(door("buyOrTrade", read("A Buy or trade")));
        assertTrue(door("buyOrTrade", read("@ A Buy or trade")));
        assertTrue(!door("buyOrTrade", read("7 Buy or trade")), "a digit may be an amount");
        assertTrue(!door("buyOrTrade", read("Buy or trade", "A Buy")));
        assertTrue(!door("buyOrTrade", read("Buy or trade", "A Buy now")));
    }

    @Test
    void wordsThatWereNotReadRefuseIt() {
        assertTrue(!door("buyOrTrade", read()));
        assertTrue(!door("buyOrTrade", read("Harbour")), "a neighbour's words are not its own");
        assertTrue(!door("buyOrTrade", Guards.Around.unread(Foreground.UNKNOWN, List.of())));
    }

    @Test
    void oneOverAnotherScreenOrNotFreeIsNoDoor() {
        Guards.Around words = read("Buy or trade");
        assertTrue(Door.refusal("buyOrTrade", FREE, true, words).isPresent());
        assertTrue(Door.refusal("buyOrTrade", new Verdict.Never("it buys"), false, words).isPresent());
        assertTrue(Door.refusal("buyOrTrade", null, false, words).isPresent());
    }

    @Test
    void aPaymentSheetIsToldByItsWords() {
        assertEquals("Add payment method", Door.paying(List.of("Harbour", " Add payment method ")).orElseThrow());
        assertTrue(Door.paying(List.of("Buy or trade", "Cards", "Potions")).isEmpty());
    }

    /** A door is judged by both reads alike: a lone sign, which may be an icon, leaves it to the person. */
    @Test
    void aLoneSignOfTheCloserReadIsNoDoor() {
        TextResult name = new TextResult("Buy and sell", new Rect(0, 0, 1, 1), 90, TextResult.Level.LINE);
        TextResult sign = new TextResult("¢", new Rect(0, 0, 1, 1), 90, TextResult.Level.LINE);
        assertTrue(Door.refusal("buyOrTrade", FREE, false, new Guards.Around(List.of(), List.of(name),
                Foreground.UNKNOWN, List.of(), Optional.empty())).isEmpty());
        assertTrue(Door.refusal("buyOrTrade", FREE, false, new Guards.Around(List.of(name), List.of(sign),
                Foreground.UNKNOWN, List.of(), Optional.empty())).isPresent());
    }
}
