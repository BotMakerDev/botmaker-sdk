// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What code checks before a run's goal counts as reached (spec 2026-11-24-explore-agents-design § Goal-directed
 * exploration): never an agent's word alone. The goal's screen, when the run was given one, is the one the frame is
 * on; else a text the Reader gave as its mark is read on the frame again.
 */
final class Witness {

    /** The characters a mark has at least. */
    static final int MIN_MARK = 3;

    /** The scripts that write their words with no space between. */
    private static final Set<Character.UnicodeScript> UNSPACED = Set.of(Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.THAI,
            Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER, Character.UnicodeScript.MYANMAR);

    private Witness() {}

    /** A check of one frame. */
    sealed interface Check {
        /** The frame is on {@code name}, a screen of the map. */
        record ScreenOnMap(String name) implements Check {}

        /** A line of the frame holds {@code mark}, in whole words and any case. */
        record Text(String mark) implements Check {}
    }

    /**
     * A frame as code sees it: {@code id} where it was kept (blank: not kept), {@code screen} the map's screen it is
     * on, {@code onMap} whether a name is a screen of the map, and its {@code texts}.
     */
    record Frame(String id, Optional<String> screen, Predicate<String> onMap, List<String> texts) {
        Frame {
            id = id == null ? "" : id;
            texts = texts == null ? List.of() : List.copyOf(texts);
        }
    }

    /** Whether {@code check} holds on {@code frame}. */
    static boolean holds(Check check, Frame frame) {
        return how(check, frame).isPresent();
    }

    /** How {@code check} held on {@code frame}; empty when it did not. */
    static Optional<WitnessCheck> how(Check check, Frame frame) {
        return switch (check) {
            case Check.ScreenOnMap(String name) -> name != null && !name.isBlank() && frame.onMap().test(name)
                    && frame.screen().filter(name::equals).isPresent()
                    ? Optional.of(WitnessCheck.SCREEN_ON_MAP) : Optional.empty();
            case Check.Text(String mark) -> {
                if (mark == null || tooShort(mark)) yield Optional.empty();
                String wanted = norm(mark);
                yield frame.texts().stream().anyMatch(t -> says(norm(t), wanted))
                        ? Optional.of(WitnessCheck.TEXT) : Optional.empty();
            }
        };
    }

    /** Whether {@code mark} is too short to say anything of a frame: any screen may show one or two characters. */
    static boolean tooShort(String mark) {
        String said = norm(mark);
        return said.codePointCount(0, said.length()) < MIN_MARK;
    }

    /** Whether {@code line} holds {@code mark} in whole words, both as {@link #norm} makes them. */
    private static boolean says(String line, String mark) {
        for (int at = line.indexOf(mark); at >= 0; at = line.indexOf(mark, at + 1)) {
            int end = at + mark.length();
            if ((at == 0 || parted(line.codePointBefore(at), mark.codePointAt(0)))
                    && (end == line.length() || parted(mark.codePointBefore(mark.length()), line.codePointAt(end)))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a word may end between {@code left} and {@code right}, side by side in a line. */
    private static boolean parted(int left, int right) {
        return !inWord(left) || !inWord(right);
    }

    /** Whether {@code c} is a letter, a mark on one or a digit, of a script that puts spaces between its words. */
    private static boolean inWord(int c) {
        int type = Character.getType(c);
        boolean ofWord = Character.isLetterOrDigit(c) || type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK;
        return ofWord && !UNSPACED.contains(Character.UnicodeScript.of(c));
    }

    /** {@code text} lower case, its spaces made one. */
    private static String norm(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }
}
