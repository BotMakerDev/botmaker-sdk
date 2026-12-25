// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.launch;

import com.botmaker.session.display.SessionBackends;
import com.botmaker.session.DesktopSession;
import com.botmaker.session.PrivateSession;
import com.botmaker.session.SessionBackend;
import com.botmaker.session.SessionStartException;
import com.botmaker.session.Sessions;
import com.botmaker.session.VmOptions;
import com.botmaker.session.launch.BackgroundLauncher;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.toolkit.Async;
import com.botmaker.plugin.toolkit.Modals;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.internal.emulator.Emulators;
import com.botmaker.sdk.internal.session.SessionBootstrap;
import com.botmaker.sdk.plugin.emulator.host.ChooserWatch;
import com.botmaker.sdk.plugin.pictures.ResourceMove;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.settings.BackendInstallPrompt;
import com.botmaker.sdk.plugin.settings.SettingsValue;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;
import com.botmaker.sdk.plugin.settings.VmChoice;
import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.shared.emulator.EmulatorLiveness;
import com.botmaker.shared.emulator.EmulatorState;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;
import com.botmaker.shared.launch.LaunchPreparation;
import com.botmaker.shared.launch.Launcher;
import com.botmaker.sdk.api.geometry.Size;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.stage.Window;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The "▶ Launch now" button: brings the project's configured {@code launch.target} up <em>without</em>
 * compiling and running the bot, so a user can check the target is right — and, in the capture-targets
 * dialog, so the game's window exists to be picked at all.
 *
 * <p>It is one line of real work ({@link Launcher#start}) because <b>shared</b> owns the launch stack. That is
 * the point: an earlier attempt at this button copied the protocol URLs and CLI ladders into the editor, which
 * is documented as explicitly <em>not</em> their owner.
 *
 * <p><b>Background isolation.</b> When the bot's settings say a private display (the default), the button
 * does not launch on the real {@code :0} desktop — it brings the target up in a private nested display via
 * {@link BackgroundLauncher}, on the backend the settings pin or else {@link SessionBackends}' choice, so the
 * real cursor stays free and the Remote Pilot's Stop and status reflect the same live session. My desktop
 * returns to a {@code :0} {@link Launcher#start}.
 *
 * <p>A target that does not run on a desktop at all — an {@code emu-app:}, driven over ADB inside the emulator
 * — takes the direct path whatever the settings say ({@link #usesBackgroundSession}). It has no child process
 * to hand a private {@code DISPLAY} to, so the background path could only ever refuse it.
 *
 * <p>Two things every call site gets by going through here rather than wiring its own button: the launch runs
 * <b>off the FX thread</b> (a protocol hand-off blocks on process spawns, and an {@code emu-app:} target polls
 * an emulator to its boot timeout — seconds of frozen UI otherwise), and a project with no target configured
 * yields a <b>disabled</b> button that says why in its tooltip, rather than an enabled one that silently does
 * nothing.
 *
 * <p><b>Where its two answers come from.</b> The launch target is the first of the bot's {@code launchTargets} this
 * computer's system can launch ({@link LaunchTargetValue}), the isolation flag the bot's own {@code gameRunsIn()} setting.
 */
public final class QuickLaunch {

    private QuickLaunch() {
    }

    /** How a call site shows the outcome — its own status label, in its own dialog's idiom. */
    @FunctionalInterface
    public interface Report {
        void accept(boolean ok, String message);
    }

    /**
     * A button that launches the target this machine has for the open bot, reporting through {@code report}
     * (always on the FX thread). Disabled with an explanatory tooltip when no target is configured.
     */
    public static Button button(StudioServices services, Report report) {
        Button button = new Button("▶ Launch now");
        bind(button, services, report);
        return button;
    }

    /**
     * (Re)points an existing button at whatever this machine currently has as the launch target. A call site
     * that can <em>change</em> the launch target while the button is on screen calls this after a save, so the
     * button and the target cannot disagree.
     */
    public static void bind(Button button, StudioServices services, Report report) {
        bind(button, LaunchTargetValue.spec(services), services, report);
    }

    /**
     * Points {@code button} at {@code spec} itself rather than at the one this machine launches: a launcher
     * editor's ▶ Launch, so the game is up and its window can be picked as the capture source. Disabled with an
     * explanatory tooltip for {@code null}, and while any of the project's launch buttons is starting a game
     * ({@link Starting}).
     */
    public static void bind(Button button, LaunchSpec spec, StudioServices services, Report report) {
        bind(button, spec, services, report, QuickLaunch::launch);
    }

    /** How a press starts a game; a test gives its own. {@code ended} is run once nothing is starting any more. */
    @FunctionalInterface
    interface Start {
        void start(Button button, LaunchSpec spec, Report report, StudioServices services, Runnable ended);
    }

    static void bind(Button button, LaunchSpec spec, StudioServices services, Report report, Start start) {
        button.disableProperty().unbind();
        if (spec == null) {
            button.setDisable(true);
            button.setOnAction(null);
            button.setTooltip(new Tooltip(
                    "No launch target on this computer — start the game from its own launcher, or pick an "
                            + "emulator app in an Emulators block"));
            return;
        }
        Starting starting = Starting.of(services);
        button.disableProperty().bind(starting.underWay());
        button.setTooltip(new Tooltip("Start " + spec.describe() + " now, without running the bot"));
        button.setOnAction(e -> starting.press(ended -> start.start(button, spec, report, services, ended)));
    }

    /**
     * Whether a launch of {@code spec} should go through a private nested display: whether the settings say
     * one, <em>except</em> for a target that does not run on a desktop at all.
     *
     * <p>That exception is the whole point of this predicate. An {@code emu-app:} target on most products is
     * started, captured and clicked over ADB inside the emulator; there is no child process of ours to hand a
     * {@code DISPLAY} to, so isolation refuses it — and with isolation on by default that refusal was the
     * <b>only</b> thing the launch button ever did for such a target. It is not a failure to route around: the
     * target is already off the user's desktop, which is what background mode is for.
     *
     * <p>Waydroid included (2026-11-09, the user's call): its session runs under a headless gamescope and the bot
     * reads it over ADB. Kept static and pure so the routing is unit-testable without an FX button.
     */
    public static boolean usesBackgroundSession(LaunchSpec spec, boolean isolated) {
        return isolated && spec != null && !spec.runsOffDesktop();
    }

    /**
     * The trailing half-sentence explaining why an off-desktop target ignored "Run the game in", or empty for
     * every other kind. Said on success rather than hidden: a private display is the default, so without it
     * the user is left wondering whether the launch respected the setting they can see.
     */
    private static String offDesktopNote(LaunchSpec spec) {
        return spec.runsOffDesktop()
                ? " It runs inside the emulator over ADB, so the private display doesn't apply to it."
                : "";
    }

    private static void launch(Button button, LaunchSpec spec, Report report, StudioServices services,
                               Runnable ended) {
        BotSettings settings = SettingsValue.current(services);
        if (SessionBootstrap.wantsVm(settings)) {
            // The settings say a game VM (Windows): it is started if it is off, then the game on its desktop, where
            // it goes on running for the bot's run to drive.
            inVm(spec, report, VmChoice.current(services), launched -> ended.run());
            return;
        }
        // A game VM's game is the guest's: this computer's launcher files say nothing of it.
        ReadinessPrompt.clearThen(services, button.getScene() == null ? null : button.getScene().getWindow(), spec,
                report, Starting.orEnd(() -> {
                    if (usesBackgroundSession(spec, SessionBootstrap.wantsPrivateDisplay(settings))) {
                        launchInBackground(button, spec, report, services,
                                SessionBootstrap.backendFor(spec, settings.runIn().displayBackend()), ended);
                        return;
                    }
                    onDesktop(spec, services, report, launched -> ended.run());
                }, ended), (ok, why) -> {
                    ended.run();
                    report.accept(ok, why);
                });
    }

    /**
     * Starts {@code spec} on this desktop whatever the settings say — the source picker's ▶ Launch and pick, where
     * the user chose the place. {@code report} hears progress and how it ended, {@code ended} whether it launched,
     * just before; FX thread.
     */
    public static void launchOnDesktop(LaunchSpec spec, StudioServices services, Report report,
                                       Consumer<Boolean> ended) {
        ReadinessPrompt.clearThen(services, Modals.owner(services), spec, report,
                () -> onDesktop(spec, services, report, ended), (ok, why) -> {
                    ended.accept(false);
                    report.accept(ok, why);
                });
    }

    /** As {@link #launchOnDesktop}, then in the game VM the bot's settings name. */
    public static void launchInVm(LaunchSpec spec, StudioServices services, Report report, Consumer<Boolean> ended) {
        inVm(spec, report, VmChoice.current(services), ended);
    }

    private static void onDesktop(LaunchSpec spec, StudioServices services, Report report, Consumer<Boolean> ended) {
        report.accept(true, "Launching " + spec.describe() + "…");
        // On this desktop: a run must not join a private display an earlier launch offered.
        SessionHandoff.offer(services, null, null);
        // The answer is the last thing the launcher said about its own progress. An emulator app narrates
        // ("starting Waydroid…", "waiting for Android…"); every other kind says nothing (null) and falls back to
        // the generic line. Launcher.start throws the underlying failure (Steam not installed, no protocol
        // handler, an emulator that never finished booting) precisely so it can be shown here.
        Optional<Size> screen = ScreenSize.read(services);
        Async.load("quick-launch", () -> {
            // Waydroid renders at the bot's screen size: its props are set, and the container cycled, before the start.
            screen.ifPresent(size -> LaunchPreparation.prepare(spec, size.width(), size.height()));
            String[] note = new String[1];
            startHere(spec, services, message -> {
                note[0] = message;
                Platform.runLater(() -> report.accept(true, message));
            }, chooser -> Platform.runLater(() -> report.accept(true, chooser)));
            return note[0];
        }, last -> {
            ended.accept(true);
            report.accept(true, (last != null ? last : "Launched " + spec.describe() + ".") + offDesktopNote(spec));
        }, why -> {
            ended.accept(false);
            report.accept(false, "Couldn't launch: " + why);
        });
    }

    private static void inVm(LaunchSpec spec, Report report, String vmName, Consumer<Boolean> ended) {
        Optional<String> refused = SessionBootstrap.vmRefusal(spec);
        if (refused.isPresent()) {
            ended.accept(false);
            report.accept(false, refused.get());
            return;
        }
        report.accept(true, "Starting the game VM and " + spec.describe() + " in it…");
        Async.load("quick-launch-vm", () -> {
            String name = SessionBootstrap.vmName(vmName);
            try (DesktopSession session = Sessions.startVm(VmOptions.of(name))) {
                session.launch(spec);
            } catch (SessionStartException e) {
                throw new IllegalStateException(e.getMessage(), e);
            }
            return name;
        }, name -> {
            ended.accept(true);
            report.accept(true, "Launched " + spec.describe() + " in the game VM " + name + ".");
        }, why -> {
            ended.accept(false);
            report.accept(false, "Couldn't launch: " + why);
        });
    }

    /**
     * The background path (the settings say a private display): bring the target up there instead of on the
     * real {@code :0} desktop, on the backend the settings pin or else the kind's. When it isn't installed the
     * user is offered the install, and declining leaves the game where it was: never a Xephyr that would crash
     * it, never the desktop they didn't ask for.
     */
    private static void launchInBackground(Button button, LaunchSpec spec, Report report, StudioServices services,
                                           SessionBackend backend, Runnable ended) {
        if (!SessionBackends.isAvailable(backend)) {
            ended.run();
            report.accept(false, SessionBootstrap.missingBackend(backend));
            BackendInstallPrompt.offer(services, button.getScene() == null ? null : button.getScene().getWindow(),
                    backend, (installed, message) -> report.accept(installed, installed
                            ? message + " Press ▶ Launch again." : message));
            return;
        }
        Window owner = button.getScene() == null ? null : button.getScene().getWindow();
        HostLauncherPrompt.clearThen(services, owner, spec, Starting.orEnd(() -> {
            Path resourcesDir = services.resourcesDir();
            // The session is made at the bot's screen size, not a fixed 1280x720: gamescope's -w/-h *is* the
            // screen the game inside sees, so another size caps the game's own resolution options at it — and
            // makes the capture a scaled copy of what the pictures were cut from.
            SessionBackends.DisplaySize size = ScreenSize.display(services);
            BackgroundLauncher launcher = BackgroundLauncher.forProject(ResourceMove.resourcesRoot(resourcesDir));
            closeIfAndroidStoppedThen(spec, services, launcher, Starting.orEnd(() -> launcher.start(
                    backend, spec,
                    size.width(),
                    size.height(),
                    untilUp(line -> report.accept(true, line), (ok, message) -> {
                        ended.run();
                        report.accept(ok, message);
                        if (ok && launcher.session() != null) {
                            SessionHandoff.offer(services, launcher.session(), spec);
                        }
                    })), ended));
        }, ended), (ok, why) -> {
            ended.run();
            report.accept(ok, why);
        });
    }

    /**
     * What {@link BackgroundLauncher#start} is given to report to. It says "Bringing up…" at once when it starts, long
     * before the game is up: {@code progress} hears that line, {@code outcome} how the bring-up ended, or a refusal,
     * which comes first. Both run on the FX thread, a hop made here since botmaker-session has no JavaFX.
     */
    static BackgroundLauncher.Report untilUp(Consumer<String> progress, BiConsumer<Boolean, String> outcome) {
        // Counted as it is reported, since the session may be held by the time the FX thread reads it.
        boolean[] first = {true};
        return (ok, message) -> {
            boolean starting = ok && first[0];
            first[0] = false;
            Platform.runLater(() -> {
                if (starting) progress.accept(message);
                else outcome.accept(ok, message);
            });
        };
    }

    /**
     * Brings {@code spec} up in a private display for the assistant's launch_game, as ▶ Launch does with the
     * settings saying one, and offers it to the runs ({@link SessionHandoff}). {@code done} hears the outcome: true
     * once the game's window is up there, false and why otherwise. FX thread, and {@code done} runs on it.
     */
    public static void launchPrivately(LaunchSpec spec, StudioServices services, BiConsumer<Boolean, String> done) {
        BotSettings settings = SettingsValue.current(services);
        SessionBackend backend = SessionBootstrap.backendFor(spec, settings.runIn().displayBackend());
        if (!SessionBackends.isAvailable(backend)) {
            Platform.runLater(() -> done.accept(false, SessionBootstrap.missingBackend(backend)));
            return;
        }
        // The assistant's launch reports only its outcome: a wait's progress lines go nowhere.
        ReadinessPrompt.clearThen(services, Modals.owner(services), spec, (ok, line) -> { },
                () -> HostLauncherPrompt.clearThen(services, Modals.owner(services), spec,
                        () -> startPrivately(spec, services, backend, done), done), done);
    }

    /**
     * Starts {@code spec} on this computer, as each of the host's starts of it does, then, for a game on an instance,
     * watches for Google's account picker ({@link ChooserWatch}); {@code chooser} hears what that came to. Blocks: off
     * the FX thread.
     */
    public static void startHere(LaunchSpec spec, StudioServices services, Consumer<String> words,
                                 Consumer<String> chooser) {
        Launcher.start(spec, words);
        ChooserWatch.after(spec, services, chooser);
    }

    /**
     * Starts {@code spec} where ▶ Launch game would, and waits: a Fix's step that needs Waydroid up. Null when it
     * started, else why not. Off the FX thread.
     */
    public static String startAndWait(LaunchSpec spec, StudioServices services, Consumer<String> words) {
        CompletableFuture<String> ended = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                BotSettings settings = SettingsValue.current(services);
                if (usesBackgroundSession(spec, SessionBootstrap.wantsPrivateDisplay(settings))) {
                    words.accept("Starting it in a private display");
                    launchPrivately(spec, services, (ok, why) -> ended.complete(ok ? null : why));
                    return;
                }
                Optional<Size> screen = ScreenSize.read(services);
                Async.load("fix-start", () -> {
                    screen.ifPresent(size -> LaunchPreparation.prepare(spec, size.width(), size.height()));
                    startHere(spec, services, words, services.log()::info);
                    return "";
                }, done -> ended.complete(null), ended::complete);
            } catch (RuntimeException e) {
                // Thrown here it would reach only the FX thread's handler, and the Fix would wait out the ten minutes.
                ended.complete("Couldn't start it: " + e);
            }
        });
        try {
            return ended.get(10, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Stopped while starting it.";
        } catch (ExecutionException | TimeoutException e) {
            return "It did not come up in ten minutes.";
        }
    }

    /**
     * Whether {@code spec}'s emulator has stopped, as a translator's Fix leaves it: a display held for it shows
     * nothing. One still booting, or not found by this scan, has not. Scans and probes: never on the FX thread.
     */
    public static boolean androidStopped(LaunchSpec spec) {
        return spec.kind() == LaunchKind.EMULATOR_APP && spec.emulatorInstance() != null
                && EmulatorInstances.find(spec.emulatorInstance())
                        .map(instance -> EmulatorLiveness.check(instance).state() == EmulatorState.STOPPED)
                        .orElse(false);
    }

    /** Whether a private display held for {@code spec} shows no game: its Android stopped, or its app did. */
    public static boolean gameStopped(LaunchSpec spec) {
        return androidStopped(spec) || appStopped(spec);
    }

    /**
     * Whether {@code spec}'s Android runs but its app does not: stopped (force-stopped, crashed) while the private
     * display stayed up. The display's window went with it, so the bot captures nothing until it is launched again.
     * False when it cannot tell (no adb answer).
     */
    public static boolean appStopped(LaunchSpec spec) {
        if (spec.kind() != LaunchKind.EMULATOR_APP || spec.emulatorInstance() == null
                || spec.emulatorPackage() == null || spec.emulatorPackage().isBlank()) {
            return false;
        }
        try {
            return !Emulators.named(spec.emulatorInstance()).runs(spec.emulatorPackage());
        } catch (RuntimeException unreachable) {
            return false;
        }
    }

    /**
     * Runs {@code next}, first closing a display whose Android stopped: it outlives the session, and a held display
     * would refuse the new one. Holding none, {@code next} runs at once; else on the FX thread after the check. A check
     * that fails closes nothing, and {@code next} hears that the display is held.
     */
    private static void closeIfAndroidStoppedThen(LaunchSpec spec, StudioServices services,
                                                  BackgroundLauncher launcher, Runnable next) {
        if (launcher.session() == null) {
            next.run();
            return;
        }
        Async.load("private-display-check", () -> {
            boolean stopped = gameStopped(spec);
            if (stopped) launcher.stop();
            return stopped;
        }, stopped -> {
            if (stopped) SessionHandoff.offer(services, null, null);
            next.run();
        }, why -> next.run());
    }

    private static void startPrivately(LaunchSpec spec, StudioServices services, SessionBackend backend,
                                       BiConsumer<Boolean, String> done) {
        SessionBackends.DisplaySize size = ScreenSize.display(services);
        BackgroundLauncher launcher = BackgroundLauncher.forProject(ResourceMove.resourcesRoot(services.resourcesDir()));
        closeIfAndroidStoppedThen(spec, services, launcher, () ->
                launcher.start(backend, spec, size.width(), size.height(), untilUp(line -> { }, (ok, message) -> {
                    PrivateSession session = launcher.session();
                    if (ok && session != null) SessionHandoff.offer(services, session, spec);
                    done.accept(ok && session != null, message);
                })));
    }
}
