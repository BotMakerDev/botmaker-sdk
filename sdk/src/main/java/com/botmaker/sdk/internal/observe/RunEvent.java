// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.observe;

import java.util.List;

/**
 * What the SDK tells its own window about a running bot, in its own words: where it matched, clicked or swiped, and
 * which activity and screen it is in. Crosses the run channel as a frame ({@link RunFrames}) the host relays whole
 * to the SDK's plugin half, which alone reads it (spec {@code docs/superpowers/specs/2026-11-03-run-reports-design.md}
 * §7). Lines and questions are not events: they are the host's, through the channel's own members.
 */
public sealed interface RunEvent
        permits RunEvent.Match, RunEvent.Click, RunEvent.Region, RunEvent.Swipe, RunEvent.Step, RunEvent.WindowDoubt,
                RunEvent.WindowSettled, RunEvent.Device, RunEvent.Gone {

    /** The whole screen: an event about no window. */
    Target NO_SURFACE = new Target(null, 0, 0, 0, 0);

    /** The window an event happened in, in desktop pixels; a null title is the whole screen. */
    record Target(String title, int x, int y, int width, int height) {}

    /** A part of the target, in its pixels. */
    record Rect(int x, int y, int width, int height) {}

    /** Where the event happened. */
    Target target();

    /** The 1-based line of the bot's source that led to it, or {@code -1}. */
    int line();

    /** Whether it is drawn on the screen: a step and a question about the game's window are not. */
    default boolean drawn() {
        return true;
    }

    /** A picture looked for in {@code region}: found at {@code rect} with {@code confidence}, or not. */
    record Match(Target target, Rect region, Rect rect, double confidence, boolean found, int line)
            implements RunEvent {

        /** A match with no bot line. */
        public Match(Target target, Rect region, Rect rect, double confidence, boolean found) {
            this(target, region, rect, confidence, found, -1);
        }
    }

    /** A click at a point. */
    record Click(Target target, int x, int y, int button, int line) implements RunEvent {

        /** A click with no bot line. */
        public Click(Target target, int x, int y, int button) {
            this(target, x, y, button, -1);
        }
    }

    /** A part of the screen shown. */
    record Region(Target target, Rect rect, int line) implements RunEvent {

        /** A region with no bot line. */
        public Region(Target target, Rect rect) {
            this(target, rect, -1);
        }
    }

    /**
     * What a match or a region told at {@code rect} no longer shows there ({@link HeldBoxes}): its box goes. Draws
     * nothing of its own.
     */
    record Gone(Target target, Rect rect) implements RunEvent {

        @Override
        public int line() {
            return -1;
        }

        @Override
        public boolean drawn() {
            return false;
        }
    }

    /** A swipe from one point to another. */
    record Swipe(Target target, int x1, int y1, int x2, int y2, long durationMs, int line) implements RunEvent {

        /** A swipe with no bot line. */
        public Swipe(Target target, int x1, int y1, int x2, int y2, long durationMs) {
            this(target, x1, y1, x2, y2, durationMs, -1);
        }
    }

    /** The activity the flow is in, and the screen a walk reached as its action; drawn nowhere on the screen. */
    record Step(String activity, String action, int line) implements RunEvent {

        public Step {
            activity = activity == null ? "" : activity;
            action = action == null ? "" : action;
        }

        @Override
        public Target target() {
            return NO_SURFACE;
        }

        @Override
        public boolean drawn() {
            return false;
        }
    }

    /**
     * The run cannot tell which of the windows its launch of {@code game} opened is the game's (2026-11-25, spec
     * {@code 2026-11-25-window-doubt-picker-design.md}): the SDK's Studio half shows them, the first the run's guess,
     * and writes the one picked to this PC's windows, which the run reads while it waits.
     *
     * @param seconds how long the run waits for the pick before it takes its guess
     */
    record WindowDoubt(String game, int seconds, List<DoubtfulWindow> windows) implements RunEvent {

        public WindowDoubt {
            game = game == null ? "" : game;
            seconds = Math.max(0, seconds);
            windows = windows == null ? List.of() : List.copyOf(windows);
        }

        @Override
        public Target target() {
            return NO_SURFACE;
        }

        @Override
        public int line() {
            return -1;
        }

        @Override
        public boolean drawn() {
            return false;
        }
    }

    /**
     * One window of a {@link WindowDoubt}: its native handle as text (what finds it again on the same desktop), its
     * title, the identity a pick of it saves ({@code WindowIdentity.spec}) and where it is on the desktop.
     */
    record DoubtfulWindow(String handle, String title, String identity, Target bounds) {

        public DoubtfulWindow {
            handle = handle == null ? "" : handle;
            title = title == null ? "" : title;
            identity = identity == null ? "" : identity;
            bounds = bounds == null ? NO_SURFACE : bounds;
        }
    }

    /**
     * The device the run plays on, told once its capture is decided and again every few seconds while it goes, so a
     * view that joins late learns it too (2026-12-15, the user's call "Run tells it"): the emulator instance's name, or
     * {@code ""} when the run reads what the project's capture settings name. A view of a run started with several
     * others shows that device; drawn nowhere.
     */
    record Device(String instance) implements RunEvent {

        public Device {
            instance = instance == null ? "" : instance.strip();
        }

        @Override
        public Target target() {
            return NO_SURFACE;
        }

        @Override
        public int line() {
            return -1;
        }

        @Override
        public boolean drawn() {
            return false;
        }
    }

    /** The question about {@code game}'s window is over: the run was answered, took its guess, or the doubt went. */
    record WindowSettled(String game) implements RunEvent {

        public WindowSettled {
            game = game == null ? "" : game;
        }

        @Override
        public Target target() {
            return NO_SURFACE;
        }

        @Override
        public int line() {
            return -1;
        }

        @Override
        public boolean drawn() {
            return false;
        }
    }
}
