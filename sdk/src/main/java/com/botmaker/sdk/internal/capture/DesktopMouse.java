// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.capture;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.MouseButton;
import com.botmaker.sdk.api.time.Wait;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.observe.Bots;
import com.botmaker.sdk.internal.observe.Surface;
import com.botmaker.sdk.internal.observe.SwipeEvent;
import com.botmaker.sdk.internal.session.BotSession;
import com.botmaker.session.DesktopSession;
import com.botmaker.session.PointerPolicy;
import com.botmaker.shared.capture.NativeController;
import com.botmaker.shared.capture.NativeControllerFactory;

import java.time.Duration;

/**
 * The desktop's own pointer, whatever the bot's capture source is: what {@code CaptureSource}'s gestures do by
 * default, and what {@code Mouse} does when its source has no input of its own ({@code OwnInput}). {@code Mouse}
 * asks the source first, so a source's default gesture must come here and never back to {@code Mouse}.
 */
public final class DesktopMouse {

    private DesktopMouse() {}

    /**
     * The controller every method below drives through. When a {@link BotSession} is registered (an
     * isolated bot on its private {@code :N} display) this is the session's {@code :N}-bound controller, so
     * the same click/move/type code targets the nested display; otherwise it is the process-wide {@code :0}
     * singleton — today's behaviour, unchanged whenever no session is active.
     */
    private static NativeController controller() {
        DesktopSession session = session();
        return session != null ? session.controller() : NativeControllerFactory.get();
    }

    /**
     * The session every gesture below asks about before deciding whether to hand the cursor back — see
     * {@link PointerPolicy}. {@code null} means the user's own desktop, where the courtesy warp is the point.
     */
    private static DesktopSession session() {
        return BotSession.get();
    }

    /** One click of {@code button} at {@code p}, the cursor handed back as {@link PointerPolicy} says. */
    public static void click(Point p, MouseButton button) {
        if (p == null) return;
        Watchdog.acted();
        PointerPolicy.click(controller(), session(), p.x(), p.y(), button.code());
    }

    public static void move(Point p) {
        if (p == null) return;
        controller().mouseMove(p.x(), p.y());
    }

    /** Holds {@code button} down where the cursor is. */
    public static void down(MouseButton button) {
        Watchdog.acted();
        controller().mouseButton(button.code(), true);
    }

    public static void up(MouseButton button) {
        controller().mouseButton(button.code(), false);
    }

    /** Holds {@code button} at {@code p} for {@code duration}; released even when the run stops during the hold. */
    public static void hold(MouseButton button, Point p, Duration duration) {
        move(p);
        down(button);
        try {
            Wait.time(duration);
        } finally {
            up(button);
        }
    }

    /** Two quick left presses at {@code p}, the cursor put back once, after both. */
    public static void doubleClick(Point p) {
        if (p == null) return;
        Watchdog.acted();
        NativeController controller = controller();
        java.awt.Point origin = controller.cursorPosition();
        move(p);
        pressAndRelease(controller, MouseButton.LEFT);
        pressAndRelease(controller, MouseButton.LEFT);
        PointerPolicy.restoreTo(controller, session(), origin);
    }

    /**
     * One press/release pair with the controller's own hold in between. Issued back to back they span less than a
     * frame at 60 fps, and a target sampling input once per frame can miss the press entirely — which is why
     * {@link NativeController#click} holds and why the double-click's two pairs are not bare
     * {@link #down(MouseButton)}/{@link #up(MouseButton)} calls.
     */
    private static void pressAndRelease(NativeController controller, MouseButton button) {
        controller.mouseButton(button.code(), true);
        pause(controller.pressHoldMs());
        controller.mouseButton(button.code(), false);
    }

    /** Sleep that keeps the interrupt flag — a gesture's pauses are not worth throwing over. */
    private static void pause(long ms) {
        if (ms <= 0) return;
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Press-and-hold at {@code start}, glide to {@code end} over {@code durationMs}, then release: the button comes up
     * even when a move on the way fails.
     */
    public static void drag(Point start, Point end, long durationMs) {
        if (start == null || end == null) return;
        // Read the origin before the gesture; the cursor must stay with the drag until the button is
        // released, so this is restored once at the end rather than per-step.
        java.awt.Point origin = controller().cursorPosition();
        move(start);
        down(MouseButton.LEFT);
        try {
            glide(start, end, durationMs);
        } finally {
            up(MouseButton.LEFT);
        }
        PointerPolicy.restoreTo(controller(), session(), origin);
        // After the release, not before the press: an observer drawing this is drawing something that
        // happened, and a gesture that threw part-way through is not one.
        if (Bots.hasObservers()) {
            Bots.fireSwipe(new SwipeEvent(Surface.ofScreen(), start, end, durationMs));
        }
    }

    private static void glide(Point start, Point end, long durationMs) {
        if (durationMs <= 0) {
            move(end);
            return;
        }
        int steps = Math.max(1, (int) (durationMs / 15));
        long perStep = durationMs / steps;
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            // Interpolate in double and round per step: the cursor lands on whole pixels either way,
            // and truncating instead would bias every step of the glide towards the start.
            move(new Point(
                    (int) Math.round(start.x() + (end.x() - start.x()) * t),
                    (int) Math.round(start.y() + (end.y() - start.y()) * t)));
            pause(perStep);
            if (Thread.currentThread().isInterrupted()) return;
        }
    }

    /** Turns the wheel where the cursor is: positive up or away from you. */
    public static void scroll(int notches) {
        Watchdog.acted();
        controller().scroll(notches);
    }
}
