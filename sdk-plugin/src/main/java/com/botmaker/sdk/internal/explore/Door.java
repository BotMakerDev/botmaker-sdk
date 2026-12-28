// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.text.TextResult;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Whether a press tagged {@link PressTag#DOOR} is a shop's door, which a run nobody watches may press, or a purchase
 * ({@code Buy and sell} against {@code Buy}). The tag is the Reader's word; this is the check at each press, and it
 * leaves the press to the person whenever it cannot tell. Pure over what it is given.
 */
final class Door {

    /** A number or a currency sign: a price, or an amount bought. */
    private static final Pattern AMOUNT = Pattern.compile("[\\p{N}\\p{Sc}]");

    /** What a payment sheet drawn in the game's own window says. */
    private static final Pattern PAYING = Pattern.compile(
            "\\b(payment|card number|credit card|debit card|cvv|cvc|google play|app store|paypal|billing|"
                    + "(1|one)[ -]tap buy)\\b", Pattern.CASE_INSENSITIVE);

    /**
     * A letter alone before the words: a button's icon, read as one ({@code A Buy and sell}). A digit is no icon: it may
     * be an amount.
     */
    private static final Pattern ICON = Pattern.compile("^[^\\p{L}\\p{N}\\p{Sc}]*\\p{L}\\s+");

    private Door() {}

    /**
     * Why the press {@code label} is no door; empty when it is one. {@code over}: it is on a window over another
     * screen, where a purchase is confirmed.
     */
    static Optional<String> refusal(String label, Verdict verdict, boolean over, Guards.Around around) {
        if (over) return Optional.of("it is on a window over another screen, where a purchase is confirmed");
        if (!(verdict instanceof Verdict.Free)) return Optional.of("it is not said to be free");
        if (Frontier.denied(label) && !Frontier.mayBeDoor(label)) {
            return Optional.of("its name does not say it leads to more than a purchase");
        }
        List<String> read = around.unread() ? List.of()
                : around.lines().stream().map(TextResult::text).filter(text -> text != null && !text.isBlank()).toList();
        if (read.stream().noneMatch(Frontier::buys)) {
            return Optional.of("its words could not be read, so nothing says it shows no price");
        }
        for (String text : read) {
            if (AMOUNT.matcher(text).find()) {
                return Optional.of("\"" + text.strip() + "\" on or beside it is an amount");
            }
            if (Frontier.denied(text) && !Frontier.mayBeDoor(ICON.matcher(text).replaceFirst(""))) {
                return Optional.of("\"" + text.strip() + "\" on or beside it is a purchase, or cannot be undone");
            }
        }
        return Optional.empty();
    }

    /** The one of {@code texts} that says a payment sheet shows; empty when none does. */
    static Optional<String> paying(Collection<String> texts) {
        return texts.stream().filter(text -> PAYING.matcher(text).find()).map(String::strip).findFirst();
    }
}
