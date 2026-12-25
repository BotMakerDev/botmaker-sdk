// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** How the digits found on a line spell a number. */
class DigitReaderTest {

    private static DigitReader.Hit hit(int digit, int x, double score) {
        return hit((char) ('0' + digit), x, score);
    }

    private static DigitReader.Hit hit(char symbol, int x, double score) {
        return new DigitReader.Hit(symbol, x, 10, 12, 20, score);
    }

    @Test
    void marksSpellADecimalAMultiplierAndAFraction() {
        // 37.1K: the dot and the K are characters of the set, read in their places.
        assertEquals(OptionalLong.of(37100), DigitReader.assemble(List.of(hit(3, 2, 0.97), hit(7, 14, 0.97),
                hit('.', 26, 0.95), hit(1, 38, 0.96), hit('K', 50, 0.95)), "top_bar"));
        assertEquals(OptionalLong.of(300), DigitReader.number("300/300"), "a count of a most reads the count");
        assertEquals(OptionalLong.of(12500), DigitReader.number("12,500"));
        assertEquals(OptionalLong.of(2_000_000), DigitReader.number("2M"));
        assertEquals(OptionalLong.of(1_250_000_000), DigitReader.number("1.25b"));
        assertEquals(OptionalLong.of(12), DigitReader.number("12.5"), "a decimal with no multiplier is cut");
        assertEquals(OptionalLong.empty(), DigitReader.number("K"));
        assertEquals(OptionalLong.empty(), DigitReader.number("1.2.3"));
    }

    @Test
    void aWordBesideANumberIsNoMultiplier() {
        assertEquals(OptionalLong.of(10), DigitReader.shown("10 min"));
        assertEquals(OptionalLong.of(10), DigitReader.shown("10min"), "a letter follows the m");
        assertEquals(OptionalLong.of(5), DigitReader.shown("5 Keys"));
        assertEquals(OptionalLong.of(3), DigitReader.shown("3 Bags"));
        assertEquals(OptionalLong.of(3), DigitReader.shown("3 B"), "a multiplier stands right after its digits");
        assertEquals(OptionalLong.of(1), DigitReader.shown("1.5 min"), "a decimal with no multiplier is cut");
    }

    @Test
    void aMultiplierRightAfterTheDigitsCountsWhateverStandsAround() {
        assertEquals(OptionalLong.of(5_000), DigitReader.shown("5K"));
        assertEquals(OptionalLong.of(1_200_000), DigitReader.shown("1.2M"));
        assertEquals(OptionalLong.of(5_000), DigitReader.shown("5k HP"));
        assertEquals(OptionalLong.of(5_000), DigitReader.shown("Bank: 5K"), "the word's own B is dropped");
        assertEquals(OptionalLong.of(3_000), DigitReader.shown("3K/5K"));
    }

    @Test
    void anyOtherCharacterOfAReadoutIsDropped() {
        assertEquals(OptionalLong.of(130), DigitReader.shown("- 130"));
        assertEquals(OptionalLong.of(300), DigitReader.shown("300/300"));
        assertEquals(OptionalLong.of(12), DigitReader.shown("Lv.12"));
        assertEquals(OptionalLong.empty(), DigitReader.shown("Bank"));
        assertEquals(OptionalLong.empty(), DigitReader.shown(null));
    }

    @Test
    void digitsAreReadLeftToRightWhateverOrderTheyWereFoundIn() {
        assertEquals(OptionalLong.of(4071), DigitReader.assemble(List.of(hit(7, 26, 0.95), hit(4, 2, 0.97),
                hit(1, 38, 0.93), hit(0, 14, 0.96)), "gold"));
    }

    @Test
    void whereTwoDigitsStandOnOnePlaceTheSurerStays() {
        // A 1 found inside the 4's stroke scores lower than the 4 itself.
        assertEquals(OptionalLong.of(42), DigitReader.assemble(List.of(hit(4, 2, 0.97), hit(1, 5, 0.86),
                hit(2, 14, 0.95)), "gold"));
        // Nearly as sure, the narrow 1 still loses to the whole 4 it is a stroke of.
        DigitReader.Hit stroke = new DigitReader.Hit('1', 7, 10, 5, 20, 0.97);
        assertEquals(OptionalLong.of(4), DigitReader.assemble(List.of(stroke, hit(4, 2, 0.95)), "gold"));
    }

    @Test
    void aGameShowingTwiceTheBotsSizeScalesTheDigitsTwice() {
        assertEquals(2.0, DigitReader.scale(new com.botmaker.sdk.api.geometry.Size(640, 360),
                new com.botmaker.sdk.api.geometry.Size(1280, 720)));
        assertEquals(1.0, DigitReader.scale(null, new com.botmaker.sdk.api.geometry.Size(1280, 720)));
    }

    @Test
    void tinyDigitsAreEnlargedUpToThreeTimes() {
        assertEquals(1, DigitReader.enlargement(20));
        assertEquals(1, DigitReader.enlargement(12));
        assertEquals(2, DigitReader.enlargement(8));
        assertEquals(3, DigitReader.enlargement(5));
        assertEquals(3, DigitReader.enlargement(2), "never more than three times");
        assertEquals(1, DigitReader.enlargement(0), "no digit, nothing to enlarge");
    }

    @Test
    void aGapWiderThanADigitIsACharacterTheSetLacks() {
        // 1 ? 5: the 7 between them is not in the set, so the number is not read as 15.
        assertEquals(OptionalLong.empty(), DigitReader.assemble(List.of(hit(1, 2, 0.95), hit(5, 26, 0.95)), "gold"));
        // A narrow separator is no digit: 1,5 reads 15.
        assertEquals(OptionalLong.of(15), DigitReader.assemble(List.of(hit(1, 2, 0.95), hit(5, 18, 0.95)), "gold"));
    }

    @Test
    void onlyTheSurestDigitsLineIsRead() {
        DigitReader.Hit below = new DigitReader.Hit('9', 2, 60, 12, 20, 0.9);
        assertEquals(OptionalLong.of(3), DigitReader.assemble(List.of(hit(3, 2, 0.97), below), "gold"));
    }

    @Test
    void nothingFoundOrTooLongIsNoNumber() {
        assertEquals(OptionalLong.empty(), DigitReader.assemble(List.of(), "gold"));
        List<DigitReader.Hit> nineteen = java.util.stream.IntStream.range(0, 19).mapToObj(i -> hit(9, i * 12, 0.9))
                .toList();
        assertEquals(OptionalLong.empty(), DigitReader.assemble(nineteen, "gold"));
    }
}
