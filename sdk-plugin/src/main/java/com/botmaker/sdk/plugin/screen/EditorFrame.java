// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.screen;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.toolkit.Async;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.internal.capture.NamedWindow;
import com.botmaker.sdk.plugin.SdkLog;
import com.botmaker.shared.capture.GenericWindow;
import com.botmaker.shared.capture.NativeController;
import com.botmaker.shared.capture.NativeControllerFactory;
import com.botmaker.shared.capture.ScreenCapture;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.shared.emulator.EmulatorProbe;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * One frozen frame of what the bot will actually look at, plus the name of the target it came from.
 *
 * <p>This is what the {@code Pixel} editors were missing. A ΔE number and a blob on a grid are abstractions
 * because there is no real frame behind them; with one in hand every knob becomes answerable by looking.
 *
 * <p><b>The plugin grabs it, and that is the whole reason this class is here rather than on the contract.</b>
 * Which project is open is the one thing only the host knows, and {@link StudioServices#resourcesDir()}
 * answers it; everything after that — which source the project chose, and what that source's pixels are — is
 * this plugin's own vocabulary read out of the bot's own Java through {@link CaptureValue}, and
 * {@code botmaker-shared} grabbing it. The contract's {@code Capture.grabFrame} did the same from the host side
 * and is deleted: it reported a failed or blank grab by never calling back, and an editor that cannot tell
 * "failed" from "still working" cannot say anything useful to the person waiting.
 *
 * <p><b>Never a silent desktop fallback.</b> What is sampled has to be a pixel of the thing the bot will look
 * at. Quietly grabbing the whole desktop instead hands back a colour from the wrong image with no sign that
 * it happened — on Waydroid the two are a scale factor apart and nothing the bot matches ever fires.
 *
 * <p>The frame is re-grabbed on every open rather than cached: it should show the game as it is now, and the
 * grab is off-thread anyway.
 *
 * <h2>Two components the capture overlay needs</h2>
 *
 * <p>{@code bounds} is where on the virtual desktop these pixels are — what a rubber-band surface has to be
 * placed over, and what a drawn selection is mapped back through. A pixel editor ignores it; an overlay
 * cannot work without it.
 *
 * <p>{@code onScreen} says whether the pixels are <em>actually there</em> at those bounds. It is false for
 * exactly one target kind: an emulator, whose frame comes over ADB and is nowhere on the display. That
 * distinction is load-bearing rather than informational — a transparent surface shows the user whatever is
 * behind it, so over an emulator it would show the host window while the crop is taken from the ADB frame.
 * A caller that draws must paint the frame itself when this is false; see {@code CaptureSurface}'s backdrop.
 *
 * @param image    the pixels
 * @param label    the target's short name, for a header or a warning
 * @param bounds   where those pixels are on the virtual desktop; for an off-screen frame this is a
 *                 <em>placement</em> rather than a location — the frame centred on the primary screen at its
 *                 own aspect ratio, which is all a crop's width/height ratio needs
 * @param onScreen whether the pixels are really on the desktop at {@code bounds}
 */
public record EditorFrame(BufferedImage image, String label, Rectangle bounds, boolean onScreen) {

    /**
     * Why there is no frame — the two states worth telling apart, because they send the user to different
     * places. {@link #NO_TARGET} means the project never chose what to look at; {@link #BLANK} means it did
     * and the grab came back empty, which on a Wayland session is an ordinary outcome for a target that is
     * configured perfectly well.
     */
    public enum Failure {
        NO_TARGET("This project has no capture source.",
                "Picking off the screen needs a frame of the thing the bot will look at. Choose the game "
                        + "window, or a screen, in Parameters ▸ Game ▸ captureSource and try again."),
        BLANK("The capture source produced a blank frame.",
                "The source is set, but grabbing it returned nothing. This usually means the window is "
                        + "closed, minimised or on another workspace — or, on a Wayland session, that no "
                        + "screenshot program could reach it. Bring the game to the front and try again, or "
                        + "choose a different source.");

        private final String headline;
        private final String detail;

        Failure(String headline, String detail) {
            this.headline = headline;
            this.detail = detail;
        }

        /** The one-line reason, for a dialog header. */
        public String headline() {
            return headline;
        }

        /** What to do about it, in the user's own terms. */
        public String detail() {
            return detail;
        }
    }

    /**
     * Where a stage showing this frame goes, in the logical pixels JavaFX places stages in.
     *
     * <p>An on-screen frame's {@code bounds} are the grab's device pixels, which on a scaled screen are the
     * logical ones times the output scale — so a surface placed at them landed off to the right and too big.
     * An off-screen frame's bounds were computed in logical pixels to begin with ({@link #fitToPrimaryScreen}).
     * Every surface drawn over a frame is placed here; a pick still maps back through the image, never through
     * this.
     */
    public javafx.geometry.Rectangle2D placement() {
        if (covered()) return FrameShotSource.logical(bounds);
        Rectangle at = onScreen ? fitToPrimaryScreen(image.getWidth(), image.getHeight()) : bounds;
        return new javafx.geometry.Rectangle2D(at.x, at.y, at.width, at.height);
    }

    /**
     * Whether a surface can sit over these pixels where they are: on the desktop, and on one monitor. A frame
     * across several (the whole desktop on two screens) is shown fitted on the primary screen with its picture
     * drawn, as an off-screen one is: one stage cannot span outputs, and on Wayland the compositor moved it to
     * one monitor's corner, so the picture lay shifted off what it showed (2026-12-14). {@link #bounds} stays
     * where the pixels are, which is what a pick's numbers are counted from.
     */
    public boolean covered() {
        if (!onScreen) return false;
        List<Rectangle> monitors = IntStream.range(0, ScreenCapture.screens().size())
                .mapToObj(ScreenCapture::monitorBounds).toList();
        return monitors.isEmpty() || withinOneMonitor(bounds, monitors);
    }

    static boolean withinOneMonitor(Rectangle frame, List<Rectangle> monitors) {
        return monitors.stream().anyMatch(m -> m.contains(frame));
    }

    /**
     * Grabs the project's default capture target off the calling thread and delivers the result on the
     * JavaFX thread: a frame, or the {@link Failure} that says why there is none.
     *
     * <p>Exactly one of the two consumers is invoked, exactly once. An editor therefore never has to guard
     * against being told nothing, which is the failure mode this replaces.
     */
    public static void grabAsync(StudioServices services, Consumer<EditorFrame> onFrame,
                                 Consumer<Failure> onFailure) {
        grabAsync(services, null, false, onFrame, onFailure);
    }

    /**
     * The grab a <b>capture session</b> takes: the source's window brought to the front before its pixels
     * are read, and a source the <b>caller</b> may name instead of the project's own.
     *
     * <p>Separate from {@link #grabAsync(StudioServices, Consumer, Consumer)} rather than a flag on it,
     * because the difference is a real one and belongs at the call site. A pixel editor samples the source
     * <em>as it is</em> — raising the game to read one colour would rearrange the user's screen for no
     * reason. A capture must do the opposite: what it writes to disk becomes a picture the bot matches
     * against, so the window has to be visible.
     *
     * <p>Raising is a no-op for a source that is not a window: a monitor has nothing to raise and an
     * emulator's frame arrives over ADB.
     *
     * <p>A {@code null} source falls back to the project's, so one call site serves both. The override is
     * per grab and is <b>never written down</b> — the overlay editor is already drawn over a window, so
     * <i>this</i> window is what "a picture of this" means whatever the project points at, and pointing the
     * project at it is a separate, explicit action ({@link CaptureValue#point}). A button that takes a
     * picture must not silently re-point the bot.
     *
     * <p>The window is captured at whatever size it is: a picture cut from it records that size on its
     * constant ({@code .in(Size)}) when it is not the bot's, and the matcher rescales against it.
     */
    public static void grabAsync(StudioServices services, CaptureSource source,
                                 Consumer<EditorFrame> onFrame, Consumer<Failure> onFailure) {
        grabAsync(services, source, true, onFrame, onFailure);
    }

    private static void grabAsync(StudioServices services, CaptureSource chosen, boolean raise,
                                  Consumer<EditorFrame> onFrame, Consumer<Failure> onFailure) {
        Async.load("sdk-editor-frame", () -> {
            CaptureSource source = chosen != null ? chosen : defaultSource(services);
            EditorFrame frame = source == null ? null : grab(source, raise);
            return new Grabbed(frame, frame != null ? null : source == null ? Failure.NO_TARGET : Failure.BLANK);
        }, grabbed -> {
            if (grabbed.frame() != null) onFrame.accept(grabbed.frame());
            else onFailure.accept(grabbed.failure());
        }, why -> onFailure.accept(Failure.BLANK));
    }

    /** One grab's answer: the frame, or why there is none. */
    private record Grabbed(EditorFrame frame, Failure failure) {}

    /**
     * The project's capture source, or {@code null} when its Java names none this can read.
     *
     * <p>{@link CaptureValue#current}: an absent {@code Sdk.java}, a body the host will not read and an
     * expression the host cannot read all answer "no source", which keeps a mid-save project from throwing
     * at an editor.
     */
    public static CaptureSource defaultSource(StudioServices services) {
        return CaptureValue.current(services);
    }

    /**
     * The pixels of {@code source}, or {@code null} when the grab failed or came back blank.
     *
     * <p>A region is its surface's frame cropped, as the bot reads it: the surface is grabbed whole and cut to
     * {@link CaptureLabels#region}, and an on-screen frame's bounds move with the cut.
     */
    private static EditorFrame grab(CaptureSource source, boolean raise) {
        EditorFrame whole = grabWhole(CaptureLabels.whole(source), raise);
        com.botmaker.sdk.api.geometry.Rect region = CaptureLabels.region(source);
        if (whole == null || region == null) return whole;
        BufferedImage image = whole.image();
        int x = Math.min(region.x(), image.getWidth() - 1);
        int y = Math.min(region.y(), image.getHeight() - 1);
        int w = Math.max(1, Math.min(region.width(), image.getWidth() - x));
        int h = Math.max(1, Math.min(region.height(), image.getHeight() - y));
        BufferedImage cut = image.getSubimage(x, y, w, h);
        if (!usable(cut)) return null;
        Rectangle bounds = whole.onScreen()
                ? new Rectangle(whole.bounds().x + x, whole.bounds().y + y, w, h)
                : fitToPrimaryScreen(w, h);
        return new EditorFrame(cut, CaptureLabels.shortLabel(source), bounds, whole.onScreen());
    }

    private static EditorFrame grabWhole(CaptureSource source, boolean raise) {
        try {
            String label = CaptureLabels.shortLabel(source);
            if (CaptureLabels.emulatorName(source) != null) return emulatorFrame(source, label);
            if (CaptureLabels.window(source) != null) return windowFrame(source, label, raise);
            boolean monitor = !CaptureLabels.isDesktop(source);
            int index = CaptureLabels.monitorIndex(source);
            Rectangle bounds = monitor
                    ? ScreenCapture.monitorBounds(index)
                    : ScreenCapture.getVirtualScreenBounds();
            BufferedImage image = monitor
                    ? ScreenCapture.captureMonitor(index)
                    : ScreenCapture.captureDesktop();
            return usable(image) ? new EditorFrame(image, label, bounds, true) : null;
        } catch (Throwable anything) {
            // A native capture path can throw as well as fail, and neither is worth more than "no frame".
            return null;
        }
    }

    /**
     * The emulator's own frame, pulled over ADB rather than grabbed off the host window it is drawn in.
     *
     * <p>Without this the pictures would be cropped out of the host window while the bot matches them
     * against the ADB frame. On Waydroid those two are a scale factor apart, so nothing the bot matched ever
     * fired — and the crop looked perfectly accurate, because it <em>was</em> accurate in the space it was
     * taken in. Capturing the way the bot captures makes the two spaces one by construction.
     */
    private static EditorFrame emulatorFrame(CaptureSource source, String label) {
        EmulatorInstance instance =
                EmulatorInstances.find(CaptureLabels.emulatorName(source)).orElse(null);
        BufferedImage image = instance == null ? null : EmulatorProbe.screencap(instance);
        if (!usable(image)) return null;
        return new EditorFrame(image, label,
                fitToPrimaryScreen(image.getWidth(), image.getHeight()), false);
    }

    /**
     * The window's pixels, optionally after raising it.
     *
     * <p>The window is re-resolved after the raise, because restoring a minimised window changes its bounds
     * and the surface has to be placed over where it ended up rather than where it was.
     *
     * <p><b>A blank native grab falls through to a desktop crop.</b> Per-window capture returns black on a
     * native Wayland session; the whole-desktop path has a working backend there, so cropping it to the
     * window's bounds recovers the frame. Without the fallback a Wayland user's every capture reads as "the
     * source produced a blank frame" while the window is plainly on screen.
     */
    private static EditorFrame windowFrame(CaptureSource source, String label, boolean raise) {
        NamedWindow named = CaptureLabels.window(source);
        GenericWindow window = findWindow(named);
        if (window == null) return null;
        NativeController controller = NativeControllerFactory.get();
        if (raise) {
            try {
                controller.restoreWindow(window);
                settle();
            } catch (Throwable notRaised) {
                SdkLog.warn("Could not focus window: " + notRaised.getMessage());
            }
            GenericWindow refreshed = findWindow(named);
            if (refreshed != null) window = refreshed;
        }
        Rectangle bounds = window.getRect();

        BufferedImage image = null;
        try {
            image = controller.captureWindow(window);
        } catch (Throwable notCaptured) {
            SdkLog.warn("Native window capture failed: " + notCaptured.getMessage());
        }
        if (!usable(image)) image = cropped(ScreenCapture.captureDesktop(), bounds);
        return usable(image) ? new EditorFrame(image, label, bounds, true) : null;
    }

    /** Lets the compositor finish moving or raising a window before its pixels are read. */
    private static void settle() {
        try {
            Thread.sleep(180);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * {@code desktop} cropped to {@code bounds}, clamped to the image, or {@code null}.
     *
     * <p>Public for the source picker's thumbnails, which need the same desktop-crop, the same blank test and
     * the same "is this worth showing" answer this class already has; a second copy of them beside it would be
     * three heuristics to keep in step.
     */
    public static BufferedImage cropped(BufferedImage desktop, Rectangle bounds) {
        if (desktop == null || bounds == null || bounds.width <= 0 || bounds.height <= 0) return null;
        return ScreenCapture.crop(desktop, bounds);
    }

    /**
     * A {@code w}×{@code h}-shaped rectangle centred on the primary screen, at most 80% of its visual area —
     * where a frame that is nowhere on the desktop is <em>placed</em> so the user can draw on it.
     */
    private static Rectangle fitToPrimaryScreen(int w, int h) {
        javafx.geometry.Rectangle2D visual = javafx.stage.Screen.getPrimary().getVisualBounds();
        double scale = Math.min(1.0, Math.min(visual.getWidth() * 0.8 / w, visual.getHeight() * 0.8 / h));
        int width = Math.max(1, (int) Math.round(w * scale));
        int height = Math.max(1, (int) Math.round(h * scale));
        return new Rectangle(
                (int) Math.round(visual.getMinX() + (visual.getWidth() - width) / 2),
                (int) Math.round(visual.getMinY() + (visual.getHeight() - height) / 2),
                width, height);
    }

    /** A grab worth returning: real pixels, and not the uniform frame a failed capture produces. */
    static boolean usable(BufferedImage image) {
        return image != null && image.getWidth() > 0 && image.getHeight() > 0 && !looksBlank(image);
    }

    /** The open window {@code named} names, by its class (and title when the class is generic), or {@code null}. */
    static GenericWindow findWindow(NamedWindow named) {
        return named.find(NativeControllerFactory.get().getAllWindows(true)).orElse(null);
    }

    /**
     * Whether a grab came back with nothing on it — every sampled pixel the same colour.
     *
     * <p>Sampled on a grid rather than read whole: this runs on every open, and a frame that is genuinely
     * blank is uniform everywhere, so a hundred points answer as well as two million. The test is deliberately
     * "all identical" rather than "all black": a Wayland grab that fails returns black, and a window captured
     * before it has painted returns its background colour, and both are equally useless to sample from.
     */
    static boolean looksBlank(BufferedImage image) {
        int first = image.getRGB(0, 0);
        int stepX = Math.max(1, image.getWidth() / 10);
        int stepY = Math.max(1, image.getHeight() / 10);
        for (int y = 0; y < image.getHeight(); y += stepY) {
            for (int x = 0; x < image.getWidth(); x += stepX) {
                if (image.getRGB(x, y) != first) return false;
            }
        }
        return true;
    }
}
