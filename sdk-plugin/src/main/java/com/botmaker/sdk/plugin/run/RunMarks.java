// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.sdk.internal.observe.RunEvent;
import com.botmaker.sdk.internal.screens.ScreenStep;

import java.util.ArrayList;
import java.util.List;

/**
 * The marks drawn over a running bot's game: a box where it found a picture or read an area, a ring where it
 * clicked, a line where it swiped. A box stays whole while its screen shows and fades over {@link #LEAVE_FADE_MILLIS}
 * once the game shows another (the user's call, 2026-12-15), or once the run says what it boxed no longer shows
 * ({@link RunEvent.Gone}), which comes before the next screen is known; a press fades over {@link #PRESS_FADE_MILLIS} at once.
 * Both are in the run's pixels on the wire, which is the layer's own space, so nothing is offset here. Not
 * thread-safe: one thread, or the caller's lock.
 */
public final class RunMarks {

    /** How long a click or a swipe stays, fading from opaque to gone. */
    public static final long PRESS_FADE_MILLIS = 1000;
    /** How long a box fades once the game left its screen. */
    public static final long LEAVE_FADE_MILLIS = 500;
    /** How long before a screen is told its own markers are found: a box older than that is the screen's left. */
    static final long NEW_SCREEN_MILLIS = 1000;
    /** The most marks kept at once: a bot clicking in a tight loop must not grow this without bound. */
    static final int MAX_MARKS = 64;
    /** A box not fading yet. */
    private static final long HELD = Long.MAX_VALUE;

    /**
     * What a mark shows: a picture or words found (a box with its score), a press (a ring), an area read for its
     * text or number (a box with no score), a scroll or a drag (a line from its {@code x}, {@code y} by its
     * {@code width}, {@code height}, which may be negative).
     */
    public enum Kind { FOUND, CLICK, READ, SWIPE }

    /**
     * One mark at {@code now}: which one ({@code id}, the same for as long as it shows, so a drawer keeps one
     * node per mark), where, how opaque, and the label a found box carries.
     */
    public record Mark(long id, Kind kind, int x, int y, int width, int height, double opacity, String label) {}

    /** A mark as placed: when, and from when it fades ({@link #HELD} while its screen shows) over how long. */
    private record Placed(long id, Kind kind, int x, int y, int width, int height, String label, long at,
                          long fadeFrom, long fadeMs) {

        Placed fadingFrom(long now) {
            return new Placed(id, kind, x, y, width, height, label, at, now, LEAVE_FADE_MILLIS);
        }

        boolean sameBox(Kind otherKind, RunEvent.Rect rect) {
            return fadeFrom == HELD && kind == otherKind && x == rect.x() && y == rect.y() && width == rect.width()
                    && height == rect.height();
        }
    }

    private final List<Placed> placed = new ArrayList<>();
    private long nextId;
    /** When the last click or swipe was, which is what leaves a screen; -1 before any. */
    private long lastPress = -1;
    /** When the game last showed another screen; -1 before any. */
    private long lastScreen = -1;

    /** Adds the mark {@code event} leaves, if it leaves one; a screen reached fades the boxes of the one left. */
    public void add(RunEvent event, long now) {
        switch (event) {
            case RunEvent.Match m when m.found() && m.rect() != null ->
                    box(Kind.FOUND, m.rect(), Math.round(m.confidence() * 100) + "%", now);
            case RunEvent.Region r when r.rect() != null -> box(Kind.READ, r.rect(), "", now);
            case RunEvent.Click c -> {
                lastPress = now;
                placed.addLast(new Placed(nextId++, Kind.CLICK, c.x(), c.y(), 0, 0, "", now, now,
                        PRESS_FADE_MILLIS));
            }
            case RunEvent.Swipe s -> {
                lastPress = now;
                placed.addLast(new Placed(nextId++, Kind.SWIPE, s.x1(), s.y1(), s.x2() - s.x1(), s.y2() - s.y1(),
                        "", now, now, PRESS_FADE_MILLIS));
            }
            case RunEvent.Step s when ScreenStep.screen(s.action()).isPresent() -> left(now);
            case RunEvent.Gone g when g.rect() != null -> placed.replaceAll(p -> p.sameBox(Kind.FOUND, g.rect())
                    || p.sameBox(Kind.READ, g.rect()) ? p.fadingFrom(now) : p);
            default -> { }
        }
        while (placed.size() > MAX_MARKS) placed.removeFirst();
    }

    /** A box held while its screen shows; the same box found again is the one already shown, with its new score. */
    private void box(Kind kind, RunEvent.Rect rect, String label, long now) {
        placed.removeIf(p -> p.sameBox(kind, rect));
        placed.addLast(new Placed(nextId++, kind, rect.x(), rect.y(), rect.width(), rect.height(), label, now, HELD,
                LEAVE_FADE_MILLIS));
    }

    /**
     * The game shows another screen: the boxes of the screen it left fade. Those are the ones placed before the press
     * that left it, before the screen change before this one, or over {@link #NEW_SCREEN_MILLIS} before this one (a
     * key, Back, leaves no press); the new screen's own markers, found just before it was told, stay.
     */
    private void left(long now) {
        long before = Math.max(Math.max(lastPress, lastScreen), now - NEW_SCREEN_MILLIS);
        lastScreen = now;
        placed.replaceAll(p -> p.fadeFrom() == HELD && p.at() < before ? p.fadingFrom(now) : p);
    }

    /** The marks still showing at {@code now}, oldest first; the ones that have faded out are dropped. */
    public List<Mark> at(long now) {
        placed.removeIf(p -> p.fadeFrom() != HELD && now - p.fadeFrom() >= p.fadeMs());
        List<Mark> marks = new ArrayList<>(placed.size());
        for (Placed p : placed) {
            double opacity = p.fadeFrom() == HELD ? 1
                    : 1 - (double) Math.max(0, now - p.fadeFrom()) / p.fadeMs();
            marks.add(new Mark(p.id(), p.kind(), p.x(), p.y(), p.width(), p.height(), opacity, p.label()));
        }
        return marks;
    }

    boolean isEmpty() {
        return placed.isEmpty();
    }
}
