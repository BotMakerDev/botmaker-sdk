// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.session;

import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.bot.Session;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.vision.BotScreen;
import com.botmaker.session.launch.LaunchIsolation;
import com.botmaker.shared.platform.Os;
import com.botmaker.shared.launch.GameReadiness;
import com.botmaker.shared.launch.LaunchPreparation;
import com.botmaker.shared.launch.LaunchSpec;
import com.botmaker.shared.launch.Launcher;
import com.botmaker.session.DesktopSession;
import com.botmaker.session.PrivateSession;
import com.botmaker.session.SessionBackend;
import com.botmaker.session.SessionHealth;
import com.botmaker.session.SessionOptions;
import com.botmaker.session.SessionStartException;
import com.botmaker.session.Sessions;
import com.botmaker.session.VmOptions;
import com.botmaker.shared.vm.GuestLaunch;
import com.botmaker.shared.vm.Tart;
import com.botmaker.shared.vm.VmInventory;
import com.botmaker.shared.vm.VmRecord;
import com.botmaker.session.display.BackendInstall;
import com.botmaker.session.display.SessionBackends;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The bot-runtime producer: the one place that, for an <em>isolated</em> bot, brings up a private nested
 * {@code :N} display, registers it with {@link BotSession} (so {@code Mouse}/{@code Keyboard}/{@code Source}
 * all follow it), and launches the target into it. The pilot's equivalent is Studio's {@code NestedSessionLauncher};
 * this is its bot-process twin, reached from the generated bot's {@code Target.start()}.
 *
 * <p><b>A session it is handed beats a session it builds.</b> When the process that spawned this bot already owns
 * a private display with the target up — Studio's background launcher does, after "▶ Launch now" — it passes it
 * through {@link Sessions#handoffArguments} and the bot joins it ({@link Sessions#offered()}) instead of bringing up
 * a second one.
 * Without that, the second bring-up would hand its launch to the copy already running (every store launcher is
 * single-instance) and the game would appear on a display nobody is watching.
 *
 * <p><b>On by default, with an opt-out.</b> Where the game runs resolves through one ladder, highest first: an
 * explicit {@link Session} call in bot code → the {@code botmaker.session.where} run property →
 * {@code BOTMAKER_SESSION_WHERE} → the bot's settings ({@code BotSettings.Where}) → a private display. Bot code
 * sits at the top so a bot can force its own behaviour on a machine whose environment disagrees. On the desktop,
 * {@link #launchIsolated} returns {@code false} and the caller runs its normal global {@code :0} launch. The
 * backend is gamescope for everything but an emulator app ({@link SessionBackends#preferredBackend}), with the
 * settings' display backend and {@code botmaker.session.backend} as explicit overrides.
 *
 * <p><b>A missing backend stops the run.</b> It used to log an install hint and run the game on the desktop,
 * which was the opposite of what the user asked for and easy to miss in a log. Studio's ▶ Launch now and
 * the pilot's background mode offer to install it; a bot run says how and stops.
 */
public final class SessionBootstrap {

    /** The run property that says where the game runs: a {@code BotSettings.Where} id. Outranks the settings. */
    public static final String WHERE_PROPERTY = "botmaker.session.where";
    /** The environment form of {@link #WHERE_PROPERTY}, for a bot started from a shell or a service unit. */
    public static final String WHERE_ENV = "BOTMAKER_SESSION_WHERE";
    /** The system property naming the game VM for a bot started by hand; else the bot's {@code vm} parameter. */
    public static final String VM_PROPERTY = "botmaker.session.vm";
    /** The environment form of {@link #VM_PROPERTY}. */
    public static final String VM_ENV = "BOTMAKER_SESSION_VM";
    /**
     * System property that <em>overrides</em> the default backend when isolated: {@code gamescope} for 3D,
     * {@code xephyr} for 2D. When unset the backend is {@link SessionBackends#preferredBackend(LaunchSpec)},
     * which is gamescope for every launch kind.
     */
    public static final String BACKEND_PROPERTY = "botmaker.session.backend";

    /**
     * Nested display size used when the project has no authored resolution — single-sourced in
     * {@link SessionBackends}, which Studio's launcher answers from too.
     */
    public static final int DEFAULT_WIDTH = SessionBackends.DEFAULT_WIDTH;
    public static final int DEFAULT_HEIGHT = SessionBackends.DEFAULT_HEIGHT;

    private SessionBootstrap() {}

    /**
     * Whether this bot's game runs off the desktop: on a private display (Linux) or in a game VM (Windows, Mac), as
     * {@link #where()} resolves it. <b>Default: its settings' {@code BotSettings.Where}, which itself defaults to
     * a private display</b>.
     */
    public static boolean isolationRequested() {
        return isolatedOn(where(), Os.current());
    }

    /**
     * Whether {@code where} keeps the game off the desktop on {@code os}: a private display on Linux, a game VM on
     * Windows and macOS. A place this computer doesn't have puts the game on the desktop.
     */
    static boolean isolatedOn(BotSettings.Where where, Os os) {
        return switch (where) {
            case PRIVATE_DISPLAY -> os == Os.LINUX;
            case VM -> hasGameVms(os);
            case MY_DESKTOP -> false;
        };
    }

    /**
     * Where this bot's game runs, highest first: the PC place the run was dealt ({@link InstalledGame#place()}, spec
     * {@code 2026-11-26-run-places-design.md} §1: a run plays where it was dealt), bot code ({@link Session#override()}:
     * off is the desktop; on is a private display, or on Windows and macOS the settings' VM when they name one), the
     * {@link #WHERE_PROPERTY} run property, {@link #WHERE_ENV}, the settings.
     */
    public static BotSettings.Where where() {
        return where(BotSettings.current().where(), Os.current(), InstalledGame.place());
    }

    static BotSettings.Where where(BotSettings.Where settings, Os os) {
        return where(settings, os, null);
    }

    static BotSettings.Where where(BotSettings.Where settings, Os os, Place place) {
        Optional<BotSettings.Where> dealt = where(place, os);
        if (dealt.isPresent()) return dealt.get();
        Boolean override = Session.override();
        if (override != null) {
            if (!override) return BotSettings.Where.MY_DESKTOP;
            return hasGameVms(os) && settings == BotSettings.Where.VM
                ? BotSettings.Where.VM : BotSettings.Where.PRIVATE_DISPLAY;
        }
        return BotSettings.Where.fromId(System.getProperty(WHERE_PROPERTY))
            .or(() -> BotSettings.Where.fromId(System.getenv(WHERE_ENV)))
            .orElse(settings);
    }

    /**
     * Where a PC place puts the game on {@code os}: this desktop, a private display (Linux) or a game VM (where
     * {@link #hasGameVms} holds). Empty for an Android place, an unknown one, none, or one {@code os} does not have (a
     * place picked on another PC), which leave it to the run's other sources.
     */
    static Optional<BotSettings.Where> where(Place place, Os os) {
        if (place == null) return Optional.empty();
        BotSettings.Where where = switch (place.kind()) {
            case DESKTOP -> BotSettings.Where.MY_DESKTOP;
            case PRIVATE_DISPLAY -> BotSettings.Where.PRIVATE_DISPLAY;
            case VM -> BotSettings.Where.VM;
            case ANDROID, UNKNOWN -> null;
        };
        if (where == null || where != BotSettings.Where.MY_DESKTOP && !isolatedOn(where, os)) return Optional.empty();
        return Optional.of(where);
    }

    /**
     * Whether Studio's launch surfaces put the game on a private display for {@code settings}: Linux, and the
     * settings say one. Read from the bot's Java, so it has none of a run's property or code overrides.
     */
    public static boolean wantsPrivateDisplay(BotSettings settings) {
        return Os.current() == Os.LINUX && settings.where() == BotSettings.Where.PRIVATE_DISPLAY;
    }

    /**
     * Whether Studio's launch surfaces put the game in a game VM for {@code settings}: Windows or a Mac, and they
     * say one.
     */
    public static boolean wantsVm(BotSettings settings) {
        return hasGameVms(Os.current()) && settings.where() == BotSettings.Where.VM;
    }

    /**
     * Why a game VM can't start {@code spec}, or empty when it can: asked before a VM boots, which can take
     * minutes, rather than after.
     */
    public static Optional<String> vmRefusal(LaunchSpec spec) {
        return vmRefusal(spec, Os.current());
    }

    /** {@link #vmRefusal(LaunchSpec)} for a game VM on {@code os}: a Mac's runs macOS, Windows' runs Windows. */
    static Optional<String> vmRefusal(LaunchSpec spec, Os os) {
        if (os == Os.MAC) {
            return GuestLaunch.macCommand(spec).isPresent() ? Optional.empty()
                : Optional.of("A game VM can't start " + spec.describe()
                    + ": it runs a macOS app, a program, a command, or a Steam or Epic game." + OR_THE_DESKTOP);
        }
        return GuestLaunch.command(spec).isPresent() ? Optional.empty()
            : Optional.of("A game VM can't start " + spec.describe()
                + ": it runs a Windows game by path, command, Steam or Epic." + OR_THE_DESKTOP);
    }

    /**
     * Waits until {@code spec}'s game can start on this computer, before a run launches it: through a download its
     * launcher is running (each minute a trace line), past an update the launcher fetches when asked to start it.
     * A game VM's game is the guest's, and is never asked here.
     *
     * @throws IllegalStateException when the game isn't installed, its launcher is signed out, or the download
     *                               outlasts {@link GameReadiness#UPDATE_WAIT}: the run stops with the reason
     */
    public static void requireReady(LaunchSpec spec) {
        GameReadiness.awaitLaunchable(spec, GameReadiness.UPDATE_WAIT, Debug::log);
    }

    /**
     * Why {@code spec} can't start in {@code where} on this computer, or empty when it can: what the pickers grey a
     * game or a place by, with the reason to show. Asks what this computer's system and installed programs allow,
     * never what is open now (a launcher on the desktop is closed when the launch asks) nor which game VM is set up.
     */
    public static Optional<String> placeRefusal(LaunchSpec spec, BotSettings.Where where) {
        return placeRefusal(spec, where, Os.current(), hasGameVms(Os.current()), LaunchIsolation::setupCheck);
    }

    /** {@link #placeRefusal(LaunchSpec, BotSettings.Where)} on {@code os}, with its probes given. Pure, for the tests. */
    static Optional<String> placeRefusal(LaunchSpec spec, BotSettings.Where where, Os os, boolean gameVms,
                                         Function<LaunchSpec, LaunchIsolation.Verdict> isolation) {
        Optional<String> notHere = spec.notHere(os);
        return switch (where) {
            case MY_DESKTOP -> notHere;
            case PRIVATE_DISPLAY -> {
                if (os != Os.LINUX) {
                    yield Optional.of("A private display is Linux's: on " + os.displayName()
                        + " a game VM keeps the game off your desktop.");
                }
                if (notHere.isPresent()) yield notHere;
                // As a run takes them (launchIsolated): nothing to hand a display to runs on :0, as it would anyway.
                LaunchIsolation.Verdict verdict = isolation.apply(spec);
                yield switch (verdict.blocker()) {
                    case NONE, NO_CHILD_COMMAND, HOST_LAUNCHER_OPEN, LAUNCHER_IN_OTHER_SESSION -> Optional.empty();
                    case PORTAL_WOULD_ESCAPE, NOT_INSTALLED -> Optional.of(verdict.reason());
                };
            }
            case VM -> gameVms ? vmRefusal(spec, os)
                : Optional.of("A game VM is for Windows and a Mac: on " + os.displayName()
                    + " a private display keeps the game off your desktop.");
        };
    }

    /**
     * The backend for {@code spec} when the settings pin {@code pinned}: that one, else
     * {@link SessionBackends#preferredBackend}. What Studio's launch surfaces use, which read the bot's settings
     * from its Java rather than from a running bot.
     */
    public static SessionBackend backendFor(LaunchSpec spec, BotSettings.DisplayBackend pinned) {
        return SessionBackend.fromId(backendId(pinned))
            .orElseGet(() -> SessionBackends.preferredBackend(spec));
    }

    /**
     * The backend to isolate {@code spec} on, highest precedence first: a bot's {@link Session#useBackend} pin,
     * the {@link #BACKEND_PROPERTY} system property, the settings' display backend, else
     * {@link SessionBackends#preferredBackend(LaunchSpec)} — gamescope, for every kind. Defaulting to gamescope
     * rather than to Xephyr is what stops a store launcher SIGTRAPping on Xephyr's software GL; the three pins
     * above it exist so a Xephyr run remains possible, never so one can happen by accident.
     *
     * <p>Every rung parses through {@link SessionBackend#fromId}, which is total and empty for anything
     * that isn't a backend id — {@code "auto"} included. That is a fix, not just tidying: the previous
     * {@code "gamescope".equalsIgnoreCase(x) ? GAMESCOPE : XEPHYR} mapped an explicit {@code auto} (and any typo)
     * onto Xephyr, i.e. onto the software GL that crashes the games this whole ladder exists to run.
     */
    public static SessionBackend backend(LaunchSpec spec) {
        return SessionBackend.fromId(Session.pinnedBackend())
            .or(() -> SessionBackend.fromId(System.getProperty(BACKEND_PROPERTY)))
            .or(() -> SessionBackend.fromId(backendId(BotSettings.current().runIn().displayBackend())))
            .orElseGet(() -> SessionBackends.preferredBackend(spec));
    }

    /** {@code backend}'s session id, or {@code null} for {@link BotSettings.DisplayBackend#AUTO}. */
    static String backendId(BotSettings.DisplayBackend backend) {
        return backend == null || backend == BotSettings.DisplayBackend.AUTO ? null : backend.id();
    }

    /** The nested-display options for {@code spec}: its selected backend at the bot's (or the fallback) size. */
    public static SessionOptions options(LaunchSpec spec) {
        SessionBackends.DisplaySize size = size();
        return SessionBackends.optionsFor(spec, backend(spec), size.width(), size.height());
    }

    /** The nested display size: the bot's screen size ({@code Sdk.screen()}), else {@link SessionBackends}' default. */
    static SessionBackends.DisplaySize size() {
        return BotScreen.size().map(s -> SessionBackends.sizeFor(s.width(), s.height()))
                .orElseGet(() -> SessionBackends.sizeFor(0, 0));
    }

    /**
     * If this bot is isolated, bring up its nested display (once), register it, and launch {@code spec} into it —
     * returning {@code true} so the caller skips its normal {@code :0} launch. Returns {@code false} when
     * isolation isn't requested, or the target has no command to give a display (an emulator app): the caller
     * runs its normal launch. Idempotent: once a session is registered, later calls no-op and return {@code true}.
     *
     * @throws IllegalStateException when the game can't start ({@link #requireReady}), or can't run in the private
     *                               display — the backend isn't installed,
     *                               its launcher is open on the desktop, the display didn't come up or the game
     *                               opened no window there: the run stops with the reason rather than putting the
     *                               game on the desktop. For a game VM, when it can't be opened or the game can't
     *                               be started in it
     */
    public static boolean launchIsolated(LaunchSpec spec) {
        return launchIsolated(spec, true);
    }

    /**
     * A recovery's restart of {@code spec} while this run holds a private display: ends the game, and when that
     * took the emulator down with it ({@link Launcher#stop} — Waydroid's session stopped to end a process
     * force-stop left behind) closes the display, whose only client went with the session, and brings up a fresh
     * one, never Studio's offered display again: an adopted display launches nothing. A stop that left the
     * emulator up starts the game again where it was.
     *
     * @return {@code false} when this run holds no private display, so the caller restarts the target itself
     */
    public static boolean relaunchIsolated(LaunchSpec spec) {
        DesktopSession session = BotSession.get();
        if (spec == null || session == null || !isolationRequested() || where() == BotSettings.Where.VM) {
            return false;
        }
        Optional<String> ended = session.endedBecause();
        if (ended.isPresent()) throw new IllegalStateException(ended.get() + " Run the bot again to start it.");
        requireReady(spec);
        if (!Launcher.stop(spec)) {
            Launcher.start(spec);
            return true;
        }
        Debug.log("the Waydroid session was stopped to end " + spec.describe()
            + " — bringing up a fresh private display");
        BotSession.clear();
        try { session.close(); } catch (Exception ignored) { /* best-effort teardown */ }
        if (!launchIsolated(spec, false)) Launcher.start(spec);
        return true;
    }

    private static boolean launchIsolated(LaunchSpec spec, boolean adoptOffered) {
        if (spec != null && spec.runsOffDesktop() && where() != BotSettings.Where.VM) {
            // An emulator app is read and pressed over ADB, never on a display of ours (2026-11-09, the user's call):
            // the caller's Launcher.start runs it. Waydroid renders at the bot's screen size, set before it starts.
            if (isolationRequested()) {
                Debug.log("isolated launch declined — " + spec.describe()
                        + " runs inside its emulator, read and pressed over ADB, on no display of ours");
            }
            BotScreen.size().ifPresent(size -> LaunchPreparation.prepare(spec, size.width(), size.height()));
            return false;
        }
        if (!isolationRequested() || spec == null) {
            return false;
        }
        if (BotSession.isActive()) {
            // Already brought up and launched on a prior call — don't relaunch.
            return true;
        }
        if (where() == BotSettings.Where.VM) {
            return launchInVm(spec);
        }
        // Above every other rung: a live session we were handed is better than any session we could build. Studio
        // passes it when the game is already up in its background session — bringing up a second private display
        // would hand the launch to that first copy (the launcher is single-instance) and the game would end up
        // somewhere nobody is watching. Not on a relaunch after the emulator was stopped: that display's game went
        // with it, and an adopted display launches nothing.
        DesktopSession adopted = adoptOffered ? Sessions.offered().orElse(null) : null;
        if (adopted != null && adopted.attached() == null) {
            // A private display with nothing on it is not the session anyone meant: the target isn't up there, so
            // adopting would give the bot a black frame and no way to fix it (an adopted session never launches).
            Debug.log("the offered display " + adopted.displayName() + " has no window — not adopting it");
            adopted.close();
            adopted = null;
        }
        if (adopted != null) {
            BotSession.set(adopted);
            Debug.log("adopted the live display " + adopted.displayName() + " — not launching "
                + spec.logged() + " again");
            return true;
        }
        // Before the verdict, not after: the probes behind it read a dead session's leftovers as a launcher that is
        // up (measured — a bot refused to isolate because of a Heroic that had been closed for hours), and the only
        // other sweep is inside a successful Sessions.startPrivate, which a refusal never reaches.
        Sessions.reapOrphans();
        requireReady(spec);
        LaunchIsolation.Verdict verdict = LaunchIsolation.check(spec);
        if (!verdict.isolatable()) {
            // Asked before anything is spawned: a target that cannot be confined would otherwise cost the full
            // window budget and then land on :0 anyway, with a guess as the explanation.
            if (verdict.blocker() == LaunchIsolation.Blocker.NO_CHILD_COMMAND) {
                // Nothing to hand a display to (an emulator app runs over ADB): :0 is where it runs anyway.
                Debug.log("isolated launch declined — running on :0. " + verdict.reason());
                return false;
            }
            // The bot's settings say a private display: a game put on the user's desktop instead is the one wrong
            // answer, so the run stops with what to do — close Steam, install the backend (2026-10-19).
            throw new IllegalStateException(verdict.reason());
        }
        SessionBackend chosen = backend(spec);
        if (!SessionBackends.isAvailable(chosen)) {
            throw new IllegalStateException(missingBackend(chosen));
        }
        // A failure stops the run with its reason, never a quiet second launch on the user's desktop: the settings
        // say a private display, and a game on :0 takes the user's mouse (2026-10-19).
        PrivateSession session = null;
        String failure;
        try {
            session = Sessions.startPrivate(options(spec));
            BotSession.set(session);
            session.launch(spec);
            if (session.attached() != null) {
                Debug.log("isolated: running " + spec.logged() + " on nested " + chosen + " display at "
                    + size().describe());
                return true;
            }
            // Display came up but the game never mapped a window on :N. What actually happened is read off the
            // process table rather than guessed at, in the same words Studio uses (shared owns the wording).
            failure = spec.describe() + " opened no window in the private display. "
                + LaunchIsolation.noWindowDiagnosis(spec);
        } catch (Exception e) {
            failure = "The private display for " + spec.describe() + " didn't come up: "
                + (e.getMessage() == null ? e.toString() : e.getMessage());
        }
        BotSession.clear();
        if (session != null) {
            try { session.close(); } catch (Exception ignored) { /* best-effort teardown */ }
        }
        throw new IllegalStateException(failure);
    }

    /**
     * Joins the live display Studio offers, as {@link #launchIsolated} does first, and launches nothing: what a try
     * does, which acts on the game as it is now. Without it a try looked for the game's window on {@code :0} while
     * the game ran in the private display, and found none. Nothing to join, or the bot's settings keep it on
     * {@code :0}: the try stays where it is.
     */
    public static void joinOffered() {
        if (!isolationRequested() || where() == BotSettings.Where.VM || BotSession.isActive()) {
            return;
        }
        DesktopSession offered = Sessions.offered().orElse(null);
        if (offered == null) {
            return;
        }
        if (offered.attached() == null) {
            Debug.log("the offered display " + offered.displayName() + " has no window — not joining it");
            offered.close();
            return;
        }
        BotSession.set(offered);
        Debug.log("joined the live display " + offered.displayName());
    }

    /**
     * Opens the game VM ({@link #vmName()}), registers it and starts {@code spec} in its Windows. A VM that can't
     * be opened stops the run, as a missing backend does: the user asked for the game off their desktop.
     */
    private static boolean launchInVm(LaunchSpec spec) {
        vmRefusal(spec).ifPresent(why -> {
            throw new IllegalStateException(why);
        });
        String name = vmName();
        DesktopSession session;
        try {
            session = Sessions.startVm(VmOptions.of(name));
        } catch (SessionStartException e) {
            throw new IllegalStateException(e.getMessage() + OR_THE_DESKTOP, e);
        }
        BotSession.set(session);
        try {
            session.launch(spec);
        } catch (RuntimeException e) {
            BotSession.clear();
            session.close();
            throw new IllegalStateException(e.getMessage(), e);
        }
        Debug.log("running " + spec.logged() + " in the game VM " + name);
        return true;
    }

    /** Whether this bot's game runs in a game VM: Windows or a Mac, and {@link #where()} says one. */
    public static boolean inVm() {
        return hasGameVms(Os.current()) && where() == BotSettings.Where.VM;
    }

    /**
     * Whether {@code os} runs game VMs here: Windows (VMware or QEMU), and a Mac that can run Tart (Apple Silicon,
     * macOS 14 or later); another Mac runs the game on the desktop. Linux keeps the game off the desktop with a
     * private display instead.
     */
    public static boolean hasGameVms(Os os) {
        return hasGameVms(os, Tart.supported());
    }

    /** {@link #hasGameVms(Os)} with whether this Mac runs Tart given. Pure, for the tests. */
    static boolean hasGameVms(Os os, boolean tartRuns) {
        return os == Os.WINDOWS || os == Os.MAC && tartRuns;
    }

    /** Whether this bot's game VM is open and hasn't been given up on. */
    public static boolean vmAlive() {
        DesktopSession session = BotSession.get();
        return session != null && session.health() != SessionHealth.DEAD;
    }

    /**
     * Whether {@code spec} runs in this bot's game VM, as its guest says; where the guest can't tell (a command
     * line, a guest not answering), whether the VM is open ({@link #vmAlive()}). Not before this run opened the VM.
     */
    public static boolean runningInVm(LaunchSpec spec) {
        DesktopSession session = BotSession.get();
        if (session == null) return false;
        return switch (session.running(spec)) {
            case RUNNING -> true;
            case STOPPED -> false;
            case UNKNOWN -> vmAlive();
        };
    }

    /**
     * Starts {@code spec} again in the game VM, opening the VM first when this run hasn't yet: a recovery's
     * restart, which ends the game's processes in the guest first. A game the guest can't tell apart (a command
     * line) is asked to start again.
     */
    public static void relaunchInVm(LaunchSpec spec) {
        DesktopSession session = BotSession.get();
        // Shut down on purpose: the run ends, rather than start again the VM the user just stopped.
        Optional<String> ended = session == null ? Optional.empty() : session.endedBecause();
        if (ended.isPresent()) throw new IllegalStateException(ended.get() + " Run the bot again to start it.");
        if (session != null && session.health() == SessionHealth.DEAD) {
            // Given up on after restarts in a row: open the VM afresh rather than launch into nothing.
            BotSession.clear();
            session.close();
            session = null;
        }
        if (session == null) {
            launchIsolated(spec);
            return;
        }
        if (session.stop(spec)) Debug.log("stopped " + spec.logged() + " in the game VM");
        session.launch(spec);
    }

    /**
     * The game VM to run in: the VM the run was dealt ({@link InstalledGame#place()}), then {@code -D}{@link
     * #VM_PROPERTY} or {@link #VM_ENV} given by hand, then the bot's {@code vm} parameter ({@link InstalledGame#vm()}),
     * else the one VM set up on this computer.
     *
     * @throws IllegalStateException when none is named and there isn't exactly one
     */
    static String vmName() {
        return vmName(vmNamed(InstalledGame.place(), name -> VmInventory.list().stream()
                .anyMatch(vm -> vm.name().equals(name) && vm.stage() == VmRecord.Stage.READY)));
    }

    /**
     * The VM {@code place} names when it is a game VM that is {@code ready}, then the property, the environment and the
     * bot's parameter: a place picked for a VM since deleted gives way to them.
     */
    static String vmNamed(Place place, Predicate<String> ready) {
        if (place != null && place.kind() == Place.Kind.VM && !place.name().isEmpty() && ready.test(place.name())) {
            return place.name();
        }
        String named = System.getProperty(VM_PROPERTY);
        if (named == null || named.isBlank()) named = System.getenv(VM_ENV);
        if (named == null || named.isBlank()) named = InstalledGame.vm();
        return named;
    }

    /**
     * {@code named} when it names a VM, else the one VM set up on this computer: what Studio, which holds the
     * run property itself, asks.
     *
     * @throws IllegalStateException when none is named and there isn't exactly one
     */
    public static String vmName(String named) {
        if (named != null && !named.isBlank()) return named.trim();
        List<VmRecord> ready = VmInventory.list().stream()
            .filter(vm -> vm.stage() == VmRecord.Stage.READY).toList();
        if (ready.size() == 1) return ready.get(0).name();
        throw new IllegalStateException(ready.isEmpty()
            ? "There's no game VM on this computer. Set one up in Sdk.java's vm()." + OR_THE_DESKTOP
            : "There are " + ready.size() + " game VMs on this computer: pick one in Sdk.java's vm().");
    }

    private static final String OR_THE_DESKTOP = " Or set Parameters ▸ Settings ▸ gameRunsIn to My desktop.";

    /**
     * Why a run on a private display can't start without {@code backend}, and the two ways on: the install
     * command for this distro when one is known, and the desktop.
     */
    public static String missingBackend(SessionBackend backend) {
        String install = BackendInstall.forBackend(backend)
            .map(i -> "Install it with: " + i.describe() + (i.needsReboot() ? ", then restart" : "") + ".")
            .orElse("To fix it, " + SessionBackends.installHint(backend) + ".");
        return backend.binaryName() + " isn't installed, so the game can't run in a private display. " + install
            + OR_THE_DESKTOP;
    }
}
