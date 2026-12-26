// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What an action did, in a line or two for the user. An action answers as the assistant's tool does, its next calls
 * and its picture's scale included; the board says this, taken from what changed on the map, and keeps the whole
 * answer under Details.
 */
final class PlainAnswer {

    /** The longest answer said whole, and about how much of a longer one is. */
    static final int LONGEST = 200;
    /** How a save ends when a cut of it was refused ({@link LiveBoard}). */
    static final String KEPT = "kept: fix and ✓ Save again.";

    private PlainAnswer() {}

    /** What {@code said}, an action's answer on {@code constant} (null: none), comes to, the map going from {@code before} to {@code after}. */
    static String of(ScreenGraph before, ScreenGraph after, String constant, String said) {
        if (said == null || said.isBlank()) return "";
        String all = said.strip();
        if (ScreenBoard.refused(all) || all.endsWith(KEPT)) return refusal(all);
        // Renamed, a screen is no new one: the answer says it.
        if (ScreenTabs.renamed(before, after).isPresent()) return brief(all);
        List<String> changed = new ArrayList<>();
        after.screens().forEach((screen, now) -> {
            if (!before.screens().containsKey(screen)) changed.add(added(after, screen, now));
        });
        if (constant != null && before.screens().containsKey(constant) && after.screens().containsKey(constant)) {
            changed.addAll(on(before, after, constant));
        }
        return changed.isEmpty() ? brief(all) : String.join("\n", changed);
    }

    private static String added(ScreenGraph map, String constant, MapScreen screen) {
        String from = map.parent(constant).map(on -> ", opened from " + map.shown(on)).orElse("");
        return map.shown(constant) + " is on the map" + from + "." + (screen.hasMarker() ? "" : " Cut its marker next.");
    }

    /** What changed on {@code constant}: its marker, its inputs added, and what a try of one found. */
    private static List<String> on(ScreenGraph before, ScreenGraph after, String constant) {
        List<String> changed = new ArrayList<>();
        String name = after.shown(constant);
        MapScreen now = after.screens().get(constant);
        if (now.hasMarker() && !before.screens().get(constant).hasMarker()) changed.add(name + " has its marker.");
        Map<String, Row> had = ScreenCards.rows(before, constant).stream()
                .collect(Collectors.toMap(Row::field, Function.identity()));
        // An input gone and another come is one renamed.
        boolean adds = after.screens().get(constant).inputs().keySet().containsAll(before.screens().get(constant)
                .inputs().keySet());
        if (!adds) return changed;
        List<String> added = new ArrayList<>();
        for (Row row : ScreenCards.rows(after, constant)) {
            Row was = had.get(row.field());
            if (was == null) added.add(row.label());
            // A screen it added is said already, with where it opens from.
            if (after.screens().keySet().stream().anyMatch(on -> !before.screens().containsKey(on)
                    && row.result().equals("→ " + after.shown(on)))) continue;
            if (was == null ? row.state() == ScreenCards.RowState.TRIED : !was.result().equals(row.result())) {
                changed.add(found(row));
            }
        }
        if (!added.isEmpty()) changed.addFirst(String.join(", ", added)
                + (added.size() == 1 ? " is on " : " are on ") + name + ".");
        return changed;
    }

    private static String found(Row row) {
        String did = row.result();
        return row.label() + switch (row.state()) {
            case TRIED -> did.startsWith("→ ") ? " opens " + did.substring(2) : did.equals("way back") ? " goes back"
                    : did.equals("leaves") ? " leaves the game" : " is tried: it opens no screen";
            case LOCKED -> " is locked";
            case NEVER -> " is never pressed" + did.substring("never".length());
            case UNSEEN -> " was not seen yet";
            case UNTRIED -> " is to try";
        } + ".";
    }

    /** Why nothing, or not all, was written, never what was: that one is under Details. */
    private static String refusal(String all) {
        List<String> lines = all.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        String why = lines.stream().filter(ScreenBoard::refused).findFirst().map(PlainAnswer::brief)
                .orElseGet(() -> brief(all));
        return lines.size() > 1 && lines.getLast().endsWith(KEPT) && !why.endsWith(KEPT)
                ? why + "\n" + lines.getLast() : why;
    }

    /** {@code said} when it is short, else its first sentences, one at least. */
    static String brief(String said) {
        if (said.length() <= LONGEST && said.lines().count() <= 2) return said;
        StringBuilder brief = new StringBuilder();
        for (String sentence : said.lines().findFirst().orElse("").split("(?<=[.!?]) +")) {
            if (!brief.isEmpty() && brief.length() + sentence.length() > LONGEST) break;
            brief.append(brief.isEmpty() ? "" : " ").append(sentence);
        }
        return brief.toString();
    }
}
