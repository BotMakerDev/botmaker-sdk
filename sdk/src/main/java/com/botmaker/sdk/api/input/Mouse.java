// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.input;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.time.Wait;
import com.botmaker.sdk.internal.capture.DesktopMouse;
import com.botmaker.sdk.internal.capture.NamedWindow;
import com.botmaker.sdk.internal.capture.OwnInput;
import com.botmaker.session.PointerPolicy;

import java.awt.image.BufferedImage;
import java.time.Duration;

/**
 * Real pointer input — clicks, moves, drags and the wheel.
 *
 * <p><b>It goes to the source the bot captures.</b> A call that takes a {@link CaptureSource} acts on that one, the
 * others on {@link Source#current()}. An emulator is tapped and swiped and a website's page is pressed, through their
 * own channel: the desktop's pointer does not move. There a point is one of the source's own picture, as a match
 * gives it. What such a source has no way to do — a right or middle click, a bare move, a button held with no end, a
 * website's drag or double click — throws {@link UnsupportedOperationException} with the name of the call.
 *
 * <p><b>Curated for the palette</b> (see the SDK plugin's {@code SdkPalette}): all but one are offered, {@code hold} (2026-10-11)
 * included. There is no named spot to click (gone 2026-10-15): a bot clicks pictures, never places. The one hidden is
 * {@link #scroll(int)}, and the reason was already written down before this sweep existed — its own javadoc ends
 * <em>"Prefer the clearer {@link #scrollUp(int)} / {@link #scrollDown(int)}"</em>. Until now the menu offered all
 * three as equals and quietly contradicted that sentence; the annotation is what makes the author's preference
 * the thing the editor actually proposes. A signed {@code notches} is exactly the ambiguity the named pair
 * removes, and hiding it costs nothing, since it stays public for the bot that computes its direction.
 *
 * <p>Nothing else here is a duplicate spelling. {@code click(Point)} and {@code click(int, int)} differ in what
 * the user is holding — a {@link Point} out of a match, or two literals — and the {@code CaptureSource} form
 * asks a genuinely different question (coordinates within a source, not on the screen). {@code drag}'s
 * {@code durationMs} has no property home, unlike {@code ImageClicker}'s {@code delayMs}, so both drag shapes
 * stay.
 */
public class Mouse {

    /** Between the two taps of a double click on a source with an input of its own. */
    private static final int DOUBLE_TAP_MS = 80;

    /**
     * Left-clicks at absolute screen coordinates. On the user's desktop the cursor is put back where it started;
     * in a private session it stays on the target — see {@link PointerPolicy}, and note that warping away there
     * is what made a game render a hover highlight instead of registering the click.
     *
     * <p>This drives real pointer input rather than posting a synthetic event to the window under the point.
     * Synthetic events are silently dropped by games (and by anything else reading raw input), which is why
     * clicks used to do nothing in-game; the cost is that the pointer visibly moves (and, on {@code :0}, comes
     * back), and that the click lands on whatever is <em>topmost</em> at that coordinate.
     */
    public static void click(Point p) {
        if (p != null) Source.current().click(p);
    }

    public static void click(int x, int y) {
        click(new Point(x, y));
    }

    /**
     * Left-clicks at {@code (x, y)} relative to a {@link CaptureSource}'s {@link CaptureSource#origin() origin}
     * — a fixed point inside a window (or a monitor / region), independent of where that surface currently
     * sits on the desktop. Equivalent to clicking {@code source.origin() + (x, y)} in absolute coordinates.
     *
     * @throws IllegalStateException when {@code source} is a window that is not open
     */
    public static void click(CaptureSource source, int x, int y) {
        if (source != null) source.click(relative(source, x, y));
    }

    // --- Movement ---

    /** Move the cursor to an absolute screen coordinate. */
    public static void move(Point p) {
        if (p == null) return;
        onDesktop("Mouse.move", Source.current());
        DesktopMouse.move(p);
    }

    /** Move the cursor to absolute screen coordinates {@code (x, y)}. */
    public static void move(int x, int y) {
        move(new Point(x, y));
    }

    // --- Button actions ---

    /** Hold a mouse button down at the current cursor position. */
    public static void down(MouseButton button) {
        onDesktop("Mouse.down", Source.current());
        DesktopMouse.down(button);
    }

    /** Move to {@code p}, then hold {@code button} down there. */
    public static void down(MouseButton button, Point p) {
        onDesktop("Mouse.down", Source.current());
        DesktopMouse.move(p);
        DesktopMouse.down(button);
    }

    /** Release a held mouse button. */
    public static void up(MouseButton button) {
        onDesktop("Mouse.up", Source.current());
        DesktopMouse.up(button);
    }

    /**
     * Move to {@code p}, hold {@code button} down there for {@code duration}, then release it — e.g. charging
     * an attack. The button is released even when the run stops during the hold. An emulator is long-pressed with
     * the left button; a website's page is only pressed.
     */
    public static void hold(MouseButton button, Point p, Duration duration) {
        CaptureSource source = Source.current();
        if (OwnInput.of(source).isEmpty()) {
            DesktopMouse.hold(button, p, duration);
            return;
        }
        if (button != MouseButton.LEFT || p == null) throw OwnInput.refused("Mouse.hold", source);
        source.drag(p, p, duration == null ? 0 : Math.max(0, duration.toMillis()));
    }

    public static void rightClick(Point p) {
        otherClick("Mouse.rightClick", Source.current(), p, MouseButton.RIGHT);
    }

    public static void middleClick(Point p) {
        otherClick("Mouse.middleClick", Source.current(), p, MouseButton.MIDDLE);
    }

    /**
     * Two quick left presses at the given point, with the cursor put back afterwards. Both presses happen at
     * the target before restoring — restoring between them would register as two separate clicks rather than
     * a double-click.
     */
    public static void doubleClick(Point p) {
        doubleClickOn(Source.current(), p);
    }

    /** Double-clicks at {@code (x, y)} relative to {@code source}'s top-left corner. */
    public static void doubleClick(CaptureSource source, int x, int y) {
        if (source != null) doubleClickOn(source, relative(source, x, y));
    }

    /** Right-clicks at {@code (x, y)} relative to {@code source}'s top-left corner. */
    public static void rightClick(CaptureSource source, int x, int y) {
        if (source != null) otherClick("Mouse.rightClick", source, relative(source, x, y), MouseButton.RIGHT);
    }

    /** Middle-clicks at {@code (x, y)} relative to {@code source}'s top-left corner. */
    public static void middleClick(CaptureSource source, int x, int y) {
        if (source != null) otherClick("Mouse.middleClick", source, relative(source, x, y), MouseButton.MIDDLE);
    }

    /**
     * Drags from {@code start} to {@code end}, both relative to {@code source}'s top-left corner, over
     * {@code durationMs} milliseconds.
     */
    public static void drag(CaptureSource source, Point start, Point end, long durationMs) {
        if (source == null || start == null || end == null) return;
        dragOn(source, relative(source, start.x(), start.y()), relative(source, end.x(), end.y()), durationMs);
    }

    /** Press-and-hold at {@code start}, move straight to {@code end}, then release (an instant drag). */
    public static void drag(Point start, Point end) {
        drag(start, end, 0);
    }

    /**
     * Press-and-hold at {@code start}, glide to {@code end} over {@code durationMs} milliseconds, then
     * release. A non-zero duration interpolates the move in small steps so games that track drag
     * velocity (map panning, slingshots, drawing) see a smooth gesture instead of a teleport.
     */
    public static void drag(Point start, Point end, long durationMs) {
        dragOn(Source.current(), start, end, durationMs);
    }

    /**
     * Scroll the wheel by {@code notches}. Positive scrolls up / away from you, negative scrolls
     * down / toward you. An emulator and a website, which have no cursor, are scrolled at their middle.
     * Prefer the clearer {@link #scrollUp(int)} / {@link #scrollDown(int)}.
     */
    public static void scroll(int notches) {
        CaptureSource source = Source.current();
        if (OwnInput.of(source).isEmpty()) {
            DesktopMouse.scroll(notches);
            return;
        }
        BufferedImage frame = source.capture();
        if (frame == null) {
            Debug.error("not scrolled: " + source + " shows nothing yet");
            return;
        }
        source.scroll(relative(source, frame.getWidth() / 2, frame.getHeight() / 2), notches);
    }

    /** Scroll up / away from you by {@code notches} (always a positive amount). */
    public static void scrollUp(int notches) {
        scroll(Math.abs(notches));
    }

    /** Scroll down / toward you by {@code notches} (always a positive amount). */
    public static void scrollDown(int notches) {
        scroll(-Math.abs(notches));
    }

    // --- Where a call goes ---

    private static void otherClick(String call, CaptureSource source, Point p, MouseButton button) {
        if (p == null) return;
        onDesktop(call, source);
        DesktopMouse.click(p, button);
    }

    private static void doubleClickOn(CaptureSource source, Point p) {
        if (p == null) return;
        if (OwnInput.of(source).isEmpty()) {
            DesktopMouse.doubleClick(p);
            return;
        }
        gesture("Mouse.doubleClick", source);
        source.click(p);
        Wait.milliseconds(DOUBLE_TAP_MS);
        source.click(p);
    }

    private static void dragOn(CaptureSource source, Point start, Point end, long durationMs) {
        if (start == null || end == null) return;
        gesture("Mouse.drag", source);
        source.drag(start, end, durationMs);
    }

    /** Refuses {@code call} on a source that takes single presses only, a website. */
    private static void gesture(String call, CaptureSource source) {
        if (!OwnInput.of(source).map(OwnInput::gestures).orElse(true)) throw OwnInput.refused(call, source);
    }

    /** Refuses {@code call} on a source with an input of its own, which has no way to do it. */
    private static void onDesktop(String call, CaptureSource source) {
        if (OwnInput.of(source).isPresent()) throw OwnInput.refused(call, source);
    }

    /**
     * {@code (x, y)} in {@code source}'s pixels, on screen. A window that is not open is nowhere, so it throws: an open
     * one's base is the live window, a closed one's the name alone. Asked after the origin, which a window closing
     * just before it would answer with the desktop's.
     */
    private static Point relative(CaptureSource source, int x, int y) {
        Point o = source.origin();
        if (source.base() instanceof NamedWindow) {
            throw new IllegalStateException("The window is not open.");
        }
        return new Point(o.x() + x, o.y() + y);
    }
}
