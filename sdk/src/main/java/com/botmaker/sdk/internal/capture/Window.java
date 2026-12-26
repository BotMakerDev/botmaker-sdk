// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.capture;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.session.BotSession;
import com.botmaker.session.DesktopSession;
import com.botmaker.shared.capture.GenericWindow;
import com.botmaker.shared.capture.NativeController;
import com.botmaker.shared.capture.NativeControllerFactory;
import com.botmaker.shared.launch.GameWindows;
import com.botmaker.shared.launch.WindowIdentity;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A specific application window the bot can target — capture it, click inside it, and manage it
 * (focus / move / resize). Because {@code Window} is a {@link CaptureSource}, it can be passed
 * straight into the vision layer (e.g. {@code ImageFinder.find(template, window)}) so templates are
 * matched and clicked in the window's own
 * coordinate space — surviving window moves, focus changes and multi-monitor layouts.
 *
 * <p>The underlying native handle is kept opaque; obtain a {@code Window} via the static factories.
 *
 * <p><b>No raw pixels, no native handle.</b> {@link #capture()} is hidden from the palette: it is the
 * {@link CaptureSource} contract the vision layer calls, and a {@code BufferedImage} is nothing a bot block can
 * name, store or pass on — passing a {@code Window} straight into {@code ImageFinder.find} <em>is</em> how a bot
 * uses it. The native handle has no public method at all, since it is botmaker-shared's
 * {@code GenericWindow}; keyboard routing reads it through {@code internal.capture}.
 */
public class Window implements CaptureSource {

    static {
        WindowHandles.grant(window -> window.handle);
    }

    private final GenericWindow handle;

    Window(GenericWindow handle) {
        this.handle = handle;
    }

    /**
     * Where windows are found, as {@code Mouse} clicks: the {@link BotSession}'s when the bot drives one whose
     * pixels can be read (a game VM's guest windows, a private display's), otherwise this computer's. A session
     * whose pixels aren't on X11 (Waydroid's) has no window to find, as {@code Source.current()} knows.
     */
    static NativeController controller() {
        DesktopSession session = BotSession.get();
        return session != null && session.x11Capturable() ? session.controller() : NativeControllerFactory.get();
    }

    // --- Factories ---

    /** The window that currently has focus, or empty if none could be resolved. */
    public static Optional<Window> foreground() {
        GenericWindow gw = controller().getForegroundWindow();
        Debug.log("foreground -> " + (gw == null ? "none" : gw.getTitle()));
        return gw == null ? Optional.empty() : Optional.of(new Window(gw));
    }

    /** Every top-level window the window manager reports (titled + viewable). */
    public static List<Window> all() {
        List<Window> windows = new ArrayList<>();
        for (GenericWindow gw : controller().getAllWindows()) {
            if (gw != null) {
                windows.add(new Window(gw));
            }
        }
        return windows;
    }

    /**
     * The open window {@code game} names — its class, and its exact title when the class is generic — or empty.
     * BotMaker's own windows never answer ({@link GameWindows#named}).
     */
    public static Optional<Window> named(WindowIdentity game) {
        DesktopSession session = BotSession.get();
        boolean ownDisplay = session != null && session.x11Capturable();
        List<GenericWindow> windows = controller().getAllWindows();
        // This desktop's windows are shared by the runs on it, so each claims its own; a display's are the run's.
        Optional<Window> hit = (ownDisplay || game == null ? GameWindows.named(game, windows)
                : WindowClaims.pick(game, windows)).map(Window::new);
        String found = hit.map(Window::title).orElse("not open");
        // Resolved on every capture: said when the answer changes, not once per look. Remembered only while it is
        // said, so turning debug output on says the current answer.
        if (Debug.isEnabled() && (game == null || !found.equals(LAST_RESOLVED.put(game, found)))) {
            Debug.log("window " + game + " -> " + found);
        }
        return hit;
    }

    /** What {@link #named} last found for each game window, so a resolve that changes nothing says nothing. */
    private static final Map<WindowIdentity, String> LAST_RESOLVED = new ConcurrentHashMap<>();

    // --- CaptureSource ---

    @Override
    public BufferedImage capture() {
        return Watchdog.saw(controller().captureWindow(handle));
    }

    @Override
    public Point origin() {
        Rectangle r = handle.getRect();
        return new Point(r.x, r.y);
    }

    // --- Accessors ---

    public String title() {
        String t = handle.getTitle();
        return t == null ? "" : t;
    }

    /** Absolute screen bounds of the window. */
    public Rect bounds() {
        Rectangle r = handle.getRect();
        return new Rect(r.x, r.y, r.width, r.height);
    }

    public int width() {
        return handle.getRect().width;
    }

    public int height() {
        return handle.getRect().height;
    }

    // --- Interaction ---

    /** Click at coordinates relative to this window's top-left (converted to absolute internally). */
    public void click(int relativeX, int relativeY) {
        Debug.log("click " + relativeX + "," + relativeY + " in " + title());
        Watchdog.acted();
        controller().postLeftClick(handle, relativeX, relativeY);
    }

    /** What a press at a point of this window, relative to its top-left, would land on now. */
    public NativeController.Landing landing(int relativeX, int relativeY) {
        Rectangle at = handle.getRect();
        return controller().landing(handle, at.x + relativeX, at.y + relativeY);
    }

    /** {@code key} pressed down or let go in this window, whichever window has the focus. */
    public void key(Key key, boolean down) {
        Debug.log("key " + key + (down ? " down in " : " up in ") + title());
        Watchdog.acted();
        if (down) controller().keyDown(handle, key.nativeCode());
        else controller().keyUp(handle, key.nativeCode());
    }

    /** {@code text} typed into this window; what it says is never logged. */
    public void text(String text) {
        Debug.log("text in " + title());
        Watchdog.acted();
        controller().typeText(handle, text);
    }

    /** Bring this window to the foreground and give it input focus. */
    public void focus() {
        Debug.log("focus " + title());
        controller().focusWindow(handle);
    }

    /** Move this window's top-left corner to the given absolute screen coordinate. */
    public void move(int x, int y) {
        Debug.log("move " + title() + " -> " + x + "," + y);
        controller().moveWindow(handle, x, y);
    }

    /**
     * Resize this window. Useful to force a game into the exact resolution its templates were
     * cropped at, since template matching breaks when the window is a different size.
     */
    public void resize(int width, int height) {
        Debug.log("resize " + title() + " -> " + width + "x" + height);
        controller().resizeWindow(handle, width, height);
    }

    @Override
    public String toString() {
        return "Window[title=" + title() + ", bounds=" + bounds() + "]";
    }
}
