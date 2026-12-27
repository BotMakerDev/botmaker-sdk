// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.sdk.internal.observe.RunEvent;

import java.util.List;

/**
 * The marks a watched run leaves on a picture of it, in the map's Run tab and in a recorded video (plan
 * 2026-12-15-explore-live-runs, phase 5): a box where it found a picture, held while its screen shows, a ring where it
 * clicked, fading at once ({@link RunMarks}), as the desktop overlay draws them. A run's events are in its target's pixels; the
 * frame the host captured may be smaller, so each box is scaled by the frame's size over the target's. No JavaFX: a
 * window draws what {@link #at} answers, {@link MarkPainter} paints it on a picture. Not thread-safe: one thread, or
 * the caller's lock.
 */
public final class RunBoxes {

    /** One mark in the frame's pixels at a moment: which one, where, how opaque, and its label. */
    public record Box(long id, RunMarks.Kind kind, double x, double y, double width, double height, double opacity,
                      String label) {}

    private RunMarks marks = new RunMarks();
    /** The last drawn event's target with a size, which every mark of the run is in; none yet: frame pixels. */
    private RunEvent.Target target = RunEvent.NO_SURFACE;

    /** Adds the mark {@code event} leaves, if it leaves one; a screen reached fades the marks of the one left. */
    public void add(RunEvent event, long now) {
        RunEvent.Target in = event.drawn() ? event.target() : null;
        if (in != null && in.width() > 0 && in.height() > 0) target = in;
        marks.add(event, now);
    }

    /** The marks still showing at {@code now}, scaled onto a {@code frameWidth}×{@code frameHeight} frame. */
    public List<Box> at(long now, double frameWidth, double frameHeight) {
        double sx = target.width() > 0 && frameWidth > 0 ? frameWidth / target.width() : 1;
        double sy = target.height() > 0 && frameHeight > 0 ? frameHeight / target.height() : 1;
        return marks.at(now).stream().map(m -> new Box(m.id(), m.kind(), m.x() * sx, m.y() * sy, m.width() * sx,
                m.height() * sy, m.opacity(), m.label())).toList();
    }

    /** Forgets every mark: another run is shown. */
    public void clear() {
        marks = new RunMarks();
        target = RunEvent.NO_SURFACE;
    }
}
