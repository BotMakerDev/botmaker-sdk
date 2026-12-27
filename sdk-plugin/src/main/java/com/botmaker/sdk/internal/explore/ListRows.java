// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Rect;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The scrolling lists the Reader noted ({@link ExploreEvent.ListNoted}), one a screen, and how far the run read each:
 * the run scrolls a list on by one part at a time and stops for the Reader where new rows show. It knows a row by its
 * words, read on the frame. A list ends when a scroll moves nothing or after {@link #MOST} parts, so a long one never
 * holds the run. It only finds rows: the map holds no list.
 */
final class ListRows {

    /** How many times a list is scrolled on one visit of its screen, and of how many parts the Reader is asked. */
    static final int MOST = 8;
    /** How many times a list is scrolled in a whole run, its rows looked for again included. */
    static final int MOST_A_RUN = 3 * MOST;

    /** What the place of a stop on new rows holds after its screen, before the part's number. */
    private static final String PLACE = "#rows ";

    private static final class Noted {
        private Rect box;
        private boolean across;
        private final Set<String> said = new HashSet<>();
        /** How many parts the Reader was asked of. */
        private int parts;
        private int scrolls;
        private int thisVisit;
        private boolean moved;
        /** At its end, on this visit. */
        private boolean atEnd;
        /** Read to its end, or as far as the run reads one. */
        private boolean read;
    }

    private final Map<String, Noted> lists = new LinkedHashMap<>();
    private String on;

    /** Takes in {@code event}: a list noted, or the rows a stop asked of, on a restarted run's journal too. */
    void take(ExploreEvent event) {
        if (event instanceof ExploreEvent.ListNoted(String screen, Rect box, boolean across, long ignored)) {
            Noted list = lists.computeIfAbsent(screen, key -> new Noted());
            // Noted again elsewhere once nothing moved: the first box was no list.
            if (!list.moved && !box.equals(list.box)) {
                list.atEnd = false;
                list.read = false;
            }
            list.box = box;
            list.across = across;
        } else if (event instanceof ExploreEvent.Stopped stopped
                && stopped.stop().kind() == StopKind.UNMAPPED_INPUT && stopped.stop().screen() != null) {
            Noted list = lists.get(stopped.stop().screen());
            if (list == null || !stopped.stop().place().startsWith(stopped.stop().screen() + PLACE)) return;
            list.parts++;
            list.said.addAll(rows(list, stopped.stop().texts()));
            if (list.parts >= MOST) list.read = true;
        }
    }

    /** The run is on {@code screen} (null: on none of the map): a list left and met again may be back at its start. */
    void visit(String screen) {
        if (screen == null || screen.equals(on)) return;
        on = screen;
        Noted list = lists.get(screen);
        if (list == null) return;
        list.thisVisit = 0;
        list.atEnd = false;
    }

    /** Whether {@code screen}'s list is scrolled on now: not read to its end, or {@code hidden} inputs looked for. */
    boolean goesOn(String screen, boolean hidden) {
        Noted list = lists.get(screen);
        return list != null && !list.atEnd && list.thisVisit < MOST && list.scrolls < MOST_A_RUN
                && (!list.read || hidden);
    }

    /** The screens whose list is not read to its end yet. */
    List<String> unread() {
        return lists.entrySet().stream().filter(e -> !e.getValue().read && e.getValue().scrolls < MOST_A_RUN)
                .map(Map.Entry::getKey).toList();
    }

    Rect box(String screen) {
        return lists.get(screen).box;
    }

    boolean across(String screen) {
        return lists.get(screen).across;
    }

    /** The rows {@code texts} show of {@code screen}'s list are known: the Reader saw them, or was asked of them. */
    void known(String screen, List<Stop.Text> texts) {
        Noted list = lists.get(screen);
        list.said.addAll(rows(list, texts));
    }

    /** {@code screen}'s list was scrolled on, and {@code moved} or not: one that did not is at its end. */
    void scrolled(String screen, boolean moved) {
        Noted list = lists.get(screen);
        list.scrolls++;
        list.thisVisit++;
        list.moved |= moved;
        if (!moved) end(screen);
        else if (list.thisVisit >= MOST) list.read = true;
    }

    /** {@code screen}'s list is scrolled no further on this visit, and is read. */
    void end(String screen) {
        Noted list = lists.get(screen);
        list.atEnd = true;
        list.read = true;
    }

    /** The place of a stop on the rows {@code texts} show; empty when each was read before. No words read is new. */
    Optional<String> fresh(String screen, List<Stop.Text> texts) {
        Noted list = lists.get(screen);
        if (list.read && list.parts >= MOST) return Optional.empty();
        Set<String> rows = rows(list, texts);
        return !rows.isEmpty() && list.said.containsAll(rows) ? Optional.empty()
                : Optional.of(screen + PLACE + (list.parts + 1));
    }

    /** The words read inside {@code list}, digits left out: a count or a timer that moved on makes no new row. */
    private static Set<String> rows(Noted list, List<Stop.Text> texts) {
        Set<String> rows = new HashSet<>();
        for (Stop.Text text : texts) {
            if (text.box() == null || !inside(list.box, text.box())) continue;
            String words = text.text().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}]+", " ").strip();
            if (!words.isEmpty()) rows.add(words);
        }
        return rows;
    }

    /** Whether the middle of {@code text} is in {@code box}. */
    private static boolean inside(Rect box, Rect text) {
        int x = text.x() + text.width() / 2;
        int y = text.y() + text.height() / 2;
        return x >= box.x() && x < box.x() + box.width() && y >= box.y() && y < box.y() + box.height();
    }
}
