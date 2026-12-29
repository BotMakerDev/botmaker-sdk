// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.capture.OwnInput;
import com.botmaker.sdk.internal.observe.Bots;
import com.botmaker.sdk.internal.observe.Surface;
import com.botmaker.sdk.internal.observe.SwipeEvent;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.sdk.internal.trace.TypedText;
import com.botmaker.shared.device.ScrcpyDevice;
import com.botmaker.shared.emulator.AdbDevice;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorLauncher;
import com.botmaker.shared.emulator.PlatformId;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A connected Android emulator, exposed as a {@link CaptureSource} so the whole vision stack
 * ({@code ImageFinder} / {@code Pixel} / {@code Text} OCR) and {@code ImageClicker} work on it
 * <em>unchanged</em>: {@link #capture()} is an ADB {@code screencap} and {@link #origin()} is {@code (0,0)},
 * so a match's coordinates are already emulator pixels, and {@link #click(Point)} taps them via ADB.
 *
 * <p>Point the whole bot at an emulator once and every no-source call follows it:
 * <pre>{@code
 * Emulator emu = Emulators.first();      // or Emulators.named("Rvc64") / connect(host, port)
 * Source.set(emu);                        // now ImageFinder.find(...), Text.read(), etc. use the emulator
 * emu.startApp("com.some.game");
 * ImageClicker.click(playButton);         // located on the emulator screen, tapped via `adb input tap`
 * }</pre>
 *
 * <p>Also exposes the native input verbs a mobile bot needs directly ({@link #tap}, {@link #swipe},
 * {@link #back}, {@link #home}, {@link #text}, {@link #key}, {@link #startApp}). Obtain instances from
 * {@link Emulators}. One connection serves every source of its instance ({@link EmulatorSource}), from any thread:
 * its shell commands go one at a time.
 */
public final class Emulator implements CaptureSource, OwnInput {

    // Common Android key codes for the two verbs bots reach for most.
    private static final int KEYCODE_HOME = 3;
    private static final int KEYCODE_BACK = 4;

    private final AdbDevice device;
    private final EmulatorInstance instance;

    Emulator(AdbDevice device, EmulatorInstance instance) {
        this.device = device;
        this.instance = instance;
    }

    /** The connection, for {@link EmulatorSize}'s {@code wm} commands. */
    AdbDevice device() {
        return device;
    }

    /** The instance it is connected to, which says whether it is a phone. */
    EmulatorInstance instance() {
        return instance;
    }

    /** The phones a run already said it leaves as they are. */
    private static final Set<String> LEFT = ConcurrentHashMap.newKeySet();

    /**
     * Whether a run leaves its screen's size, density and look as they are, and a permission the game asks to whoever
     * holds it (the user's call, 2026-12-25): a real phone, its owner's. Said once in the run's log.
     */
    boolean leftAsIs() {
        if (!instance.phone()) return false;
        if (LEFT.add(instance.endpoint())) {
            SdkRun.info("Phone", instance.name() + " is a real phone: this run leaves its screen's size, density and"
                    + " look as they are, and presses no Allow. Answer yourself what the game asks permission for.");
        }
        return true;
    }

    // --- CaptureSource: makes the emulator a first-class vision target ---

    @Override
    public BufferedImage capture() {
        BufferedImage frame = grab();
        boolean black = black(frame);
        // MEmu's alone: a fade through black in any game would otherwise wait each time.
        if (black && !lastBlack && instance.platformId() == PlatformId.MEMU) {
            // MEmu's first screencap after its window was minimised or restored was black, the next fine (2026-11-11):
            // a frame that turns black is taken once more before a bot reads it.
            try {
                Thread.sleep(BLACK_AGAIN_MS);
                frame = grab();
                black = black(frame);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        lastBlack = black;
        if (frame != null) frameHeight = frame.getHeight();
        return Watchdog.saw(frame);
    }

    /**
     * A frame of the device: during a bot's run the newest of a scrcpy stream, which costs nothing to take, where a
     * {@code screencap} costs ~200 ms (2026-12-16: a fifth of a sign-in run was screencaps); else, and whenever the
     * stream is not up, a {@code screencap}. A tool's look stays a screencap: lossless, for the pictures cut from it,
     * where the stream's H.264 moves about one pixel in two hundred by more than 8 levels.
     */
    private BufferedImage grab() {
        if (Watchdog.watching()) {
            BufferedImage streamed = streamed();
            if (streamed != null) {
                // The stream's newest frame lags the screen by its encode and decode: one asked right after an input
                // waits that out, so it never shows the screen from before the input, as a screencap never did.
                long lag = STREAM_LAG_MS - (System.currentTimeMillis() - inputAt);
                if (lag <= 0) return streamed;
                try {
                    Thread.sleep(lag);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return streamed;
                }
                BufferedImage after = streamed();
                if (after != null) return after;
            }
        }
        return device.screencap();
    }

    /** The longest a stream's frame lags the screen: a frame asked sooner after an input waits the rest. */
    static final long STREAM_LAG_MS = 200;

    /** When this device was last given an input, on the wall clock. */
    volatile long inputAt;

    /** A bot's input to the game: the watchdog told, and the stream's next frame made to come after it. */
    private void acted() {
        Watchdog.acted();
        changing();
    }

    /** What is sent next changes the picture: the stream's next frame is made to come after it. */
    private void changing() {
        inputAt = System.currentTimeMillis();
    }

    /**
     * The stream's newest frame, the stream started or tried again once {@link #STREAM_RETRY_MS} passed; null if none.
     * A stream that {@link StreamCheck} finds behind the screen gives the {@code screencap} and is closed.
     */
    private BufferedImage streamed() {
        synchronized (streamLock) {
            if (stream != null && !stream.alive()) {
                stream.close();
                stream = null;
            }
            long now = System.currentTimeMillis();
            if (stream == null && now >= nextStream) {
                nextStream = now + STREAM_RETRY_MS;
                streamCheck = new StreamCheck();
                try {
                    stream = ScrcpyDevice.connect(instance.adb());
                } catch (RuntimeException | LinkageError failed) {
                    stream = null;
                }
                Debug.log(stream == null ? "no scrcpy stream of " + instance.name() + ": frames by screencap"
                        : "frames of " + instance.name() + " from its scrcpy stream");
            }
            if (stream == null) return null;
            BufferedImage picture = streamCheck.picture(stream::grab, device::screencap, now);
            if (streamCheck.behind()) {
                Debug.log("the scrcpy stream of " + instance.name() + " stalled: its screen by screencap");
                stream.close();
                stream = null;
            }
            return picture;
        }
    }

    /** How long after a stream failed to start or died before it is tried again. */
    static final long STREAM_RETRY_MS = 30_000;

    private final Object streamLock = new Object();
    /** The run's scrcpy stream of this device, or null; guarded by {@link #streamLock}. */
    private ScrcpyDevice stream;
    /** Whether {@link #stream} still shows the screen, one per stream; guarded by {@link #streamLock}. */
    private StreamCheck streamCheck;
    private long nextStream;

    /** How long before a frame that turned black is taken again. */
    static final long BLACK_AGAIN_MS = 300;

    /** Whether the last frame captured was black: one that stays so (a loading screen) is not taken twice each time. */
    private volatile boolean lastBlack;

    /** Whether a sparse grid of {@code frame}'s pixels, about 17 a side, is all black; false for no frame. */
    static boolean black(BufferedImage frame) {
        if (frame == null) return false;
        int width = frame.getWidth();
        int height = frame.getHeight();
        int step = Math.max(1, Math.min(width, height) / 17);
        for (int y = 0; y < height; y += step) {
            for (int x = 0; x < width; x += step) {
                if ((frame.getRGB(x, y) & 0x00FFFFFF) != 0) return false;
            }
        }
        return true;
    }

    /** Always {@code (0,0)}: an emulator's captured pixels <em>are</em> its coordinate space. */
    @Override
    public Point origin() {
        return new Point(0, 0);
    }

    @Override
    public boolean isPresent() {
        return device.isConnected();
    }

    /** Taps {@code p} via {@code adb input tap} — the seam that lets {@code ImageClicker} drive the emulator. */
    @Override
    public void click(Point p) {
        if (p == null) {
            return;
        }
        Debug.log("click " + p + " on " + name());
        acted();
        SystemDialogs.during(this, () -> device.tap(p.x(), p.y()));
    }

    // --- Native emulator input verbs ---

    /** Taps ({@code x},{@code y}) in emulator pixels. */
    public void tap(int x, int y) {
        Debug.log("tap " + x + "," + y + " on " + name());
        acted();
        SystemDialogs.during(this, () -> device.tap(x, y));
    }

    /** Swipes/drags from ({@code x1},{@code y1}) to ({@code x2},{@code y2}) over {@code durationMs}. */
    public void swipe(int x1, int y1, int x2, int y2, long durationMs) {
        Debug.log("swipe " + x1 + "," + y1 + " -> " + x2 + "," + y2 + " over " + durationMs + "ms");
        acted();
        SystemDialogs.during(this, () -> device.swipe(x1, y1, x2, y2, durationMs));
        // Emulator pixels are already what the pilot streams for this route (origin (0,0)), so the same
        // coordinates ADB was handed are the ones an overlay draws — no mapping, as with click().
        if (Bots.hasObservers()) {
            Bots.fireSwipe(new SwipeEvent(
                    Surface.of(this), new Point(x1, y1), new Point(x2, y2), durationMs));
        }
    }

    /** How far one wheel notch swipes, in emulator pixels: a touch screen has no wheel. */
    private static final int NOTCH_PX = 120;

    /** How long a wheel's swipe takes: slow enough that a list scrolls rather than flings. */
    private static final long NOTCH_SWIPE_MS = 300;

    @Override
    public void drag(Point from, Point to, long durationMs) {
        if (from == null || to == null) return;
        swipe(from.x(), from.y(), to.x(), to.y(), durationMs);
    }

    /** Android 11, the first whose {@code input} presses, moves and lets go as steps of their own. */
    static final int FIRST_HELD_DRAG_SDK = 30;

    /** The device's API level, read once; negative before, 0 when it does not say. */
    private volatile int apiLevel = -1;

    /**
     * Drags from {@code from} to {@code to} at once and holds still there before letting go, so nothing flings on:
     * Space Clicker's talent tree moved by the drag's very length, 0.6 s a drag (2026-12-29), where a swipe has to go
     * slowly for that. False, with nothing done, on an Android that cannot.
     */
    boolean dragHeld(Point from, Point to) {
        if (from == null || to == null) return false;
        if (apiLevel < 0) apiLevel = levelOf(device.getProp("ro.build.version.sdk"));
        if (apiLevel < FIRST_HELD_DRAG_SDK) return false;
        Debug.log("drag " + from.x() + "," + from.y() + " -> " + to.x() + "," + to.y() + ", held");
        acted();
        long began = System.nanoTime();
        SystemDialogs.during(this, () -> device.shell(heldDrag(from, to)));
        if (Bots.hasObservers()) {
            Bots.fireSwipe(new SwipeEvent(Surface.of(this), from, to, (System.nanoTime() - began) / 1_000_000));
        }
        return true;
    }

    private static int levelOf(String property) {
        try {
            return Integer.parseInt(property.strip());
        } catch (NumberFormatException unsaid) {
            return 0;
        }
    }

    /** One command, so the finger is let go even when the connection drops on the way. */
    static String heldDrag(Point from, Point to) {
        Point half = new Point((from.x() + to.x()) / 2, (from.y() + to.y()) / 2);
        return step("DOWN", from) + step("MOVE", half) + step("MOVE", to) + "sleep 0.05; " + step("MOVE", to)
                + step("UP", to);
    }

    private static String step(String action, Point at) {
        return "input motionevent " + action + " " + at.x() + " " + at.y() + "; ";
    }

    /** The last frame's height; 0 before the first one. */
    private volatile int frameHeight;

    /** Swipes from {@code at}: up the wheel (positive) moves the content down, as the finger does. */
    @Override
    public void scroll(Point at, int notches) {
        if (at == null) return;
        for (int end : swipeEnds(at.y(), notches, frameHeight)) swipe(at.x(), at.y(), at.x(), end, NOTCH_SWIPE_MS);
    }

    /**
     * Where each swipe of {@code notches} from the row {@code y} ends, on a screen {@code height} high: a swipe ending
     * past an edge is dropped or flings, so notches that do not fit in one are made in several. A place with no room
     * for a notch gets one short swipe; a height not known yet (0) bounds nothing below.
     */
    static List<Integer> swipeEnds(int y, int notches, int height) {
        int bottom = height > 0 ? Math.max(y, height - 1) : Integer.MAX_VALUE;
        int fit = (notches < 0 ? y : bottom - y) / NOTCH_PX;
        List<Integer> ends = new ArrayList<>();
        for (int left = notches; left != 0; ) {
            int made = fit == 0 ? left : Math.clamp(left, -fit, fit);
            ends.add(Math.clamp(y + (long) made * NOTCH_PX, 0, bottom));
            left -= made;
        }
        return ends;
    }

    /** Presses the Back button. */
    public void back() {
        Debug.log("back");
        acted();
        SystemDialogs.during(this, () -> device.key(KEYCODE_BACK));
    }

    /** Presses the Home button. */
    public void home() {
        Debug.log("home");
        changing();
        device.key(KEYCODE_HOME);
    }

    /** Empties the focused field, which typing alone would add to. */
    public void clearField() {
        Debug.log("clear field");
        acted();
        device.clearField();
    }

    /**
     * Types {@code text} into the focused field; the run's log says its length only.
     *
     * @throws IllegalArgumentException saying how many characters Android's text input cannot type, not which: the
     *                                  message ends in the run's log; nothing is typed then
     */
    @Override
    public void text(String text) {
        Debug.log(TypedText.said(text));
        requireTypeable(text);
        acted();
        device.text(text);
    }

    private static void requireTypeable(String text) {
        if (text == null) return;
        long refused = text.codePoints().filter(character -> !AdbDevice.types(character)).count();
        if (refused == 0) return;
        throw new IllegalArgumentException("Android's text input cannot type " + refused + " of this text's "
                + TypedText.counted(text.codePointCount(0, text.length()))
                + ": it types plain letters, digits and signs (ASCII) only.");
    }

    /** One key Android has is sent as its key event; keys held together are not. */
    @Override
    public boolean press(Combo combo) {
        OptionalInt code = AndroidKeys.single(combo);
        code.ifPresent(this::key);
        return code.isPresent();
    }

    /** Sends an Android key event by keycode. */
    public void key(int keyCode) {
        Debug.log("key " + keyCode);
        acted();
        SystemDialogs.during(this, () -> device.key(keyCode));
    }

    /** Launches an installed app by package name (its launcher activity). */
    public void startApp(String packageName) {
        Debug.log("startApp " + packageName);
        changing();
        device.bringToFront(packageName);
    }

    /** {@link #startApp}, or {@code page} opened again when the app starts on one; whether Android started it. */
    boolean bringToFront(String packageName, String page) {
        changing();
        return device.bringToFront(packageName, page);
    }

    /** Force-stops an app by package name ({@code am force-stop}) — the "close it" half of a restart. */
    public void stopApp(String packageName) {
        if (packageName == null || packageName.isBlank()) {
            return;
        }
        Debug.log("stopApp " + packageName);
        device.stopApp(packageName);
    }

    // --- App / lifecycle queries ---

    /** The third-party (user-installed) packages on the emulator — the games/apps a bot targets. */
    public List<String> installedApps() {
        return device.installedApps();
    }

    /** Whether {@code packageName} is installed on the emulator. */
    public boolean isInstalled(String packageName) {
        return device.isInstalled(packageName);
    }

    /**
     * Whether {@code packageName} has an activity in Android's task stack, or the stack cannot be read (true: it cannot
     * tell): false once it was stopped. A dialog of another app over it (a permission, a sign-in) keeps it there. Its
     * process alone says nothing: Sword x Staff kept two after {@code am force-stop} (2026-11-02).
     */
    public boolean runs(String packageName) {
        if (packageName == null || packageName.isBlank()) return true;
        String stack;
        try {
            stack = device.shell("dumpsys activity activities");
        } catch (RuntimeException unread) {
            return true;
        }
        return stack == null || stack.isBlank() || hasActivity(stack, packageName.trim());
    }

    /**
     * Whether {@code dumpsys}'s task stack holds an activity of {@code packageName}: a {@code Hist #} line naming
     * {@code u0 <package>/<activity>}. The rest of the dump is not the stack: Android 14's rotation history names an
     * activity long after its task is gone (LDPlayer, 2026-11-12).
     */
    static boolean hasActivity(String dumpsys, String packageName) {
        String activity = " " + packageName + "/";
        return dumpsys.lines().anyMatch(line -> line.contains("Hist ") && line.contains(activity));
    }

    /** The package name of the app currently in the foreground, or {@code ""} if none/unknown. */
    public String currentApp() {
        return device.currentApp();
    }

    /**
     * The package of the window in focus — a dialog's over the app while one is up, where {@link #currentApp()} reads
     * the activity behind it — or {@code ""} when unknown.
     */
    public String focusedPackage() {
        return device.focusedPackage().orElse("");
    }

    /** How Android's own dialog in focus says itself ("isn't responding"), or {@code ""} when none is up. */
    public String systemDialog() {
        return device.systemDialog().map(shown -> shown.dialog().said()).orElse("");
    }

    /** The window in focus over the app's page, a popup or a dialog ({@code PopupWindow:3d4a864}), or {@code ""}. */
    public String windowOverPage() {
        return device.windowOverPage().orElse("");
    }

    /** Reboots the Android guest ({@code adb reboot}); the ADB connection drops until it comes back up. */
    public void reboot() {
        Debug.log("reboot " + name());
        device.shell("reboot");
    }

    /**
     * Stops the whole emulator from the host — the counterpart to {@link Emulators#launch(String)}. Uses the
     * product's console tool when discovery found one (e.g. {@code ldconsole quit}); otherwise best-effort
     * powers off the Android guest. Returns whether a stop was dispatched. After this the connection is dead.
     */
    public boolean stop() {
        Debug.log("stop " + name());
        if (instance.canStop() && EmulatorLauncher.stop(instance)) {
            return true;
        }
        try {
            device.shell("reboot -p"); // power off the guest when there's no host stop command
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Sets this emulator as the bot's ambient {@link Source} — shorthand for {@code Source.set(this)}. */
    public void use() {
        Debug.log("use " + this);
        Source.set(this);
    }

    /** The instance name (as shown in the emulator's multi-instance manager). */
    public String name() {
        return instance.name();
    }

    /** Whether this is the instance a launch target names by {@link EmulatorInstance#reference()}. */
    boolean is(String reference) {
        return instance.reference().equals(reference);
    }

    /** Closes the underlying ADB connection. After this the emulator can no longer be captured or tapped. */
    public void disconnect() {
        Debug.log("disconnect " + name());
        synchronized (streamLock) {
            if (stream != null) stream.close();
            stream = null;
        }
        device.close();
    }

    @Override
    public String toString() {
        return "Emulator[" + instance.platformId().id() + ":" + instance.name() + " @ " + device.endpoint() + "]";
    }
}
