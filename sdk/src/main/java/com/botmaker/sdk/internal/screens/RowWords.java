// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.text.TextResult;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** The words of a list's rows, read by OCR, and the row a {@link Do#pressFirstSaying ranked press by text} takes. */
public final class RowWords {

    private RowWords() {}

    /**
     * Each row's words: the lines of {@code lines} whose middle lies within the row's height and right of its left
     * edge, from the left, joined by a space; blank for a row no line is beside. A device's row is its icon and its
     * name beside it.
     */
    public static List<String> of(List<Rect> rows, List<TextResult> lines) {
        return rows.stream().map(row -> lines.stream()
                .filter(line -> beside(row, line.bounds()))
                .sorted(Comparator.comparingInt(line -> line.bounds().x()))
                .map(line -> line.text().strip()).filter(text -> !text.isEmpty())
                .collect(Collectors.joining(" "))).toList();
    }

    /**
     * The index of the row that says the first entry of {@code order} any row says; empty when none does. An entry
     * that is no string, or blank, matches nothing.
     */
    public static OptionalInt first(List<?> order, List<String> rows) {
        for (Object entry : order) {
            if (!(entry instanceof String words) || words.isBlank()) continue;
            String wanted = same(words);
            OptionalInt row = IntStream.range(0, rows.size()).filter(i -> same(rows.get(i)).equals(wanted)).findFirst();
            if (row.isPresent()) return row;
        }
        return OptionalInt.empty();
    }

    /** {@code rows}' words that are not blank, each once, in their order: what the run's user ranks. */
    public static List<String> choices(List<String> rows) {
        return rows.stream().map(String::strip).filter(words -> !words.isEmpty()).distinct().toList();
    }

    /** Words as two readings of them compare: case and runs of spaces aside. */
    static String same(String words) {
        return words.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static boolean beside(Rect row, Rect line) {
        int middle = line.y() + line.height() / 2;
        return middle >= row.y() && middle <= row.y() + row.height() && line.x() + line.width() > row.x();
    }
}
