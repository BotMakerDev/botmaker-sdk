// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.view;

import com.botmaker.plugin.api.run.ViewTarget;
import com.botmaker.plugin.api.run.ViewedRun;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.observe.RunEvent;
import com.botmaker.sdk.internal.observe.RunFrames;
import com.botmaker.sdk.plugin.run.RunMarks;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SdkRunViewTest {

    private static final SdkRunView.Probes NOTHING_OPEN = new SdkRunView.Probes(w -> Optional.empty(), n -> Optional.empty());

    private static SdkRunView of(CaptureSource source, SdkRunView.Probes probes) {
        Supplier<CaptureSource> shown = () -> source;
        return new SdkRunView(shown, probes);
    }

    @Test
    void anOpenWindowIsTheTargetWithoutAReason() {
        SdkRunView view = of(CaptureSource.window("", "Firestone"), new SdkRunView.Probes(
                window -> Optional.of(new ViewTarget.Window("77", "Firestone — level 4")), n -> Optional.empty()));

        assertEquals(Optional.of(new ViewTarget.Window("77", "Firestone — level 4")), view.target());
        assertTrue(view.reason().isEmpty());
    }

    @Test
    void aClosedWindowShowsNothingAndSaysSoNeverTheDesktop() {
        SdkRunView view = of(CaptureSource.window("", "Firestone"), NOTHING_OPEN);

        assertTrue(view.target().isEmpty());
        assertEquals(Optional.of("The window “Firestone” is not open on the computer."), view.reason());
    }

    @Test
    void anEmulatorIsItsAdbSerialAndAMissingOneSaysSo() {
        CaptureSource emulator = CaptureSource.emulator("Pixel 10");

        assertEquals(Optional.of(new ViewTarget.Emulator("127.0.0.1:5555")),
                of(emulator, new SdkRunView.Probes(w -> Optional.empty(), n -> Optional.of("127.0.0.1:5555"))).target());
        SdkRunView missing = of(emulator, NOTHING_OPEN);
        assertTrue(missing.target().isEmpty());
        assertEquals(Optional.of("The emulator “Pixel 10” is not running or cannot be reached."), missing.reason());
    }

    @Test
    void aMonitorAndTheDesktopAreTargetsOfTheirOwn() {
        assertEquals(Optional.of(new ViewTarget.Monitor(1)), of(CaptureSource.monitor(1), NOTHING_OPEN).target());
        assertEquals(Optional.of(new ViewTarget.Desktop()), of(CaptureSource.desktop(), NOTHING_OPEN).target());
    }

    @Test
    void aFoundPictureIsPaintedScaledOntoTheRecordedPictureAndFadesAway() {
        long[] now = {1_000};
        SdkRunView view = new SdkRunView(NOTHING_OPEN, () -> now[0]);
        RunEvent.Target phone = new RunEvent.Target("phone", 0, 0, 1000, 2000);
        view.telemetry(RunFrames.encode(new RunEvent.Click(phone, 500, 1000, 1)));
        BufferedImage half = new BufferedImage(500, 1000, BufferedImage.TYPE_INT_RGB);

        Graphics2D g = half.createGraphics();
        view.paint(g, 500, 1000);
        g.dispose();

        // The click at the run's 500,1000 lands at the half-size picture's 250,500, ringed in the click's orange.
        int ring = half.getRGB(250 - 9, 500) & 0xffffff;
        assertTrue(ring != 0, "the click's ring is painted");
        now[0] += RunMarks.PRESS_FADE_MILLIS;
        BufferedImage later = new BufferedImage(500, 1000, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = later.createGraphics();
        view.paint(g2, 500, 1000);
        g2.dispose();
        assertEquals(0, later.getRGB(250 - 9, 500) & 0xffffff, "a faded mark is gone");
    }

    @Test
    void aClickFrameBecomesTheMessageThePhoneDrawsAndAnUnreadableOneNothing() {
        SdkRunView view = of(CaptureSource.desktop(), NOTHING_OPEN);
        RunEvent click = new RunEvent.Click(new RunEvent.Target(null, 0, 0, 100, 100), 10, 20, 1);

        Optional<String> message = view.overlay(RunFrames.encode(click));

        assertTrue(message.isPresent());
        assertTrue(message.get().contains("\"Click\""), message.get());
        assertTrue(view.overlay(new byte[] {9, 9, 9}).isEmpty());
        assertTrue(view.overlay(null).isEmpty());
    }

    @Test
    void aRunStartedForAnInstanceShowsThatInstanceNotTheProjectsCapture() {
        SdkRunView view = new SdkRunView(() -> CaptureSource.desktop(), new SdkRunView.Probes(
                w -> Optional.empty(), name -> Optional.of("serial-of-" + name)));

        view.start(null, new ViewedRun("run-1", "Sign in",
                java.util.Map.of(InstalledGame.CAPTURE_EMULATOR, " Pixel 10 ")), () -> { });

        assertEquals(Optional.of(new ViewTarget.Emulator("serial-of-Pixel 10")), view.target());
    }

    @Test
    void aRunWithNoInstanceShowsWhatTheProjectsCaptureNames() {
        SdkRunView view = new SdkRunView(() -> null, new SdkRunView.Probes(w -> Optional.empty(), n -> Optional.empty()));

        view.start(null, new ViewedRun("run-1", "Farm"), () -> { });

        // Started as the project's own run is: the capture settings decide, whatever the constructor's source was.
        assertTrue(view.target().isPresent() && !(view.target().get() instanceof ViewTarget.Emulator));
    }

    /** One of several runs tells the device it plays on: its view shows it, and the host is told once per change. */
    @Test
    void theDeviceARunTellsIsItsTarget() {
        SdkRunView view = new SdkRunView(() -> CaptureSource.desktop(), new SdkRunView.Probes(
                w -> Optional.empty(), name -> Optional.of("serial-of-" + name)));
        int[] changed = {0};
        view.start(null, new ViewedRun("run-2", "Sign in",
                java.util.Map.of(InstalledGame.CAPTURE_EMULATOR, "Pixel 10")), () -> changed[0]++);

        view.telemetry(RunFrames.encode(new RunEvent.Device("Pixel 10 copy 2")));
        view.telemetry(RunFrames.encode(new RunEvent.Device("Pixel 10 copy 2")));
        view.telemetry(RunFrames.encode(new RunEvent.Click(RunEvent.NO_SURFACE, 1, 2, 1)));
        view.telemetry(new byte[]{9, 9});

        assertEquals(Optional.of(new ViewTarget.Emulator("serial-of-Pixel 10 copy 2")), view.target());
        assertEquals(1, changed[0]);
    }

    @Test
    void aSourceNobodyPickedShowsNothing() {
        SdkRunView view = of(null, NOTHING_OPEN);

        assertTrue(view.target().isEmpty());
        assertTrue(view.reason().isPresent());
    }
}
