// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.host;

import com.botmaker.sdk.internal.capture.HostWindows;
import com.botmaker.sdk.internal.config.HostGoogleReads;
import com.botmaker.sdk.internal.emulator.HostReferencePc;
import com.botmaker.sdk.internal.plan.HostDone;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.concurrent.CancellationException;

/**
 * What the SDK's run asks of whoever hosts it (plan {@code 2026-12-19-sdk-split.md}, phase 2): where its lines,
 * details, frames and status card go, whether it debugs, the locks it takes on this PC, and the run's user it asks.
 * The library names no type of the plugin contract, so the plugin fills this with the contract's run channel, locks
 * and asking: once a host starts the run ({@code SdkRun.started}), and, found by {@link ServiceLoader}, for a run
 * nobody hosts. With no plugin at all the run writes on the console, takes every lock and cannot ask.
 *
 * <p>Every member has a default, so a test fills only what it reads.
 */
public interface RunHost {

    /** The run property a host sets to switch debug output on or off ({@code -Dbotmaker.debug=true}). */
    String DEBUG_PROPERTY = "botmaker.debug";

    /** The plugin's host for a run nobody started, else the console, also when the plugin's host cannot load. */
    static RunHost found() {
        try {
            return ServiceLoader.load(RunHost.class, RunHost.class.getClassLoader()).findFirst()
                    .orElseGet(RunHost::console);
        } catch (ServiceConfigurationError | LinkageError e) {
            return console();
        }
    }

    /**
     * Lines on the console, debug output unless {@value #DEBUG_PROPERTY} says {@code false} (as the contract's console
     * channel), every lock granted, nobody to ask.
     */
    static RunHost console() {
        return new ConsoleHost(debugAsked().orElse(true));
    }

    /** What {@value #DEBUG_PROPERTY} says: empty when unset or neither {@code true} nor {@code false}. */
    static Optional<Boolean> debugAsked() {
        String text = System.getProperty(DEBUG_PROPERTY);
        if (text == null) return Optional.empty();
        return switch (text.strip().toLowerCase(java.util.Locale.ROOT)) {
            case "true" -> Optional.of(true);
            case "false" -> Optional.of(false);
            default -> Optional.empty();
        };
    }

    /** Writes {@code line}; {@code cause} may be null. A debug line goes only where one is recorded. */
    default void line(RunLine line, Throwable cause) {
        if (line == null) return;
        if (line.level() == RunLine.Level.DEBUG && !recorded()) return;
        String printed = line.source().isEmpty() ? line.text() : "[" + line.source() + "] " + line.text();
        if (line.count() > 1) printed = printed + "  (×" + line.count() + ")";
        boolean error = line.level() == RunLine.Level.ERROR;
        (error ? System.err : System.out).println(printed);
        if (cause != null) cause.printStackTrace(System.err);
    }

    /** The run's details, shown beside its lines: what it plays, where. */
    default void details(Map<String, String> details) {
    }

    /** One frame of the run's telemetry, for a host that shows it live. */
    default void frame(byte[] frame) {
    }

    /** Whether debug output is on. */
    default boolean debug() {
        return false;
    }

    /** Switches debug output on or off for the rest of the run. */
    default void debug(boolean on) {
    }

    /** Whether a debug line is kept somewhere: on the console while debugging, in a host's log always. */
    default boolean recorded() {
        return debug();
    }

    /** The folder the host keeps this run's files in, empty when none. */
    default Optional<Path> folder() {
        return Optional.empty();
    }

    /** Tells the host how the run goes: the card its user sees. */
    default void status(RunCard card) {
    }

    /**
     * Takes {@code claim} for this run, or answers no: another run holds it, or the live runs cannot be read. Granted
     * when nobody hosts the run.
     */
    default boolean take(Claim claim) {
        return true;
    }

    /** Gives {@code claim} back before the run ends. */
    default void release(Claim claim) {
    }

    /**
     * The run's user's ranking of {@code rows}, first first, asked with {@code prompt}.
     *
     * @throws CancellationException when the user cancels, or nobody can be asked: the run ends
     */
    default List<String> ordered(String prompt, List<String> rows) {
        throw new CancellationException("Nobody to ask \"" + prompt + "\": this run has no plugin to ask through");
    }

    /**
     * Hands the bot's marked values in {@code values} to whoever takes them (phase 3): the plugin owns the marks, so
     * it reads them; nothing when no plugin does.
     */
    default void install(Class<?>... values) {
    }

    /** What the marked values in {@code values}, and the parameter groups beside them, say: none when no plugin reads them. */
    default BotMarks marks(Class<?>... values) {
        return BotMarks.NONE;
    }

    /** What the runs of this PC did, per game and instance. */
    default Kept<HostDone> done() {
        return Kept.none(NOT_KEPT);
    }

    /** The windows the runs of this PC picked for their games. */
    default Kept<HostWindows> windows() {
        return Kept.none(NOT_KEPT);
    }

    /** The Google accounts each instance last said it holds. */
    default Kept<HostGoogleReads> googleReads() {
        return Kept.none(NOT_KEPT);
    }

    /** This PC's settings for every reference device. */
    default Kept<HostReferencePc> referencePc() {
        return Kept.none(NOT_KEPT);
    }

    /** The folder the SDK keeps its state in inside the bot at {@code project}; nothing is created. */
    default Path stateFolder(Path project) {
        return project.resolve(".botmaker");
    }

    /** Why a value of this PC is not kept when no plugin keeps it. */
    String NOT_KEPT = "no plugin keeps this PC's values for this run";
}
