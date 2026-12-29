// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.explore;

import com.botmaker.plugin.api.run.RunArguments;
import com.botmaker.sdk.api.bot.Bot;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.explore.DiscoverArgs;
import com.botmaker.sdk.internal.explore.ExploreBudget;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.FindingKind;
import com.botmaker.sdk.internal.explore.Foreground;
import com.botmaker.sdk.internal.explore.Generation;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.LivePlay;
import com.botmaker.sdk.internal.explore.ResumeFile;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.tree.TreeAnswer;
import com.botmaker.sdk.internal.trace.Say;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;

/**
 * The one main of {@link KeepExploring} and {@link Discover} (N4, 2026-11-21): reads the run's arguments, loads the bot
 * as its first generation, takes a restart's kept arguments, starts the game and explores. What differs is how the
 * arguments start the run.
 */
final class ExploreEntry {

    private ExploreEntry() {}

    /**
     * How a run starts: its budget, what a <em>Discover</em> run was started with (null: none), what its start settled
     * already, handed on with the first stop it settles, and whether that budget is its own, given at this start: the
     * run then has the whole of it, one going on from a restart's kept arguments only what is left.
     */
    record Start(ExploreBudget budget, DiscoverArgs discover, List<TreeAnswer> settled, boolean own) {}

    /**
     * The run's main, {@code name} its name in what it says: {@code args} are the binary names of the bot's value
     * holders, {@code type} its arguments' record, and {@code start} turns them and a restart's kept memory into the
     * run's start, or null, said, when the run cannot start.
     */
    static <A extends Record> void main(String name, String[] args, Class<A> type, BiFunction<A, Optional<ResumeFile>, Start> start) {
        A given;
        try {
            given = RunArguments.read(type);
        } catch (IllegalArgumentException e) {
            Debug.error(name + " cannot read its arguments: " + e.getMessage());
            return;
        }
        Generation first;
        try {
            first = Generation.first(List.of(args));
        } catch (RuntimeException | LinkageError e) {
            Debug.error(name + " cannot load the bot's classes: " + e);
            return;
        }
        Bot.trial(() -> {
            first.install();
            // A restart (a dev reload, a crash) is handed no arguments: it takes those the run kept.
            Optional<ResumeFile> pending = LivePlay.pending(project());
            Start started = start.apply(given, pending);
            if (started == null) return;
            explore(name, first, started, started.own() ? pending.map(ResumeFile::unspent) : pending);
        }, first.holders());
    }

    /** The bot's folder, the run's working directory. */
    static Path project() {
        return Path.of(System.getProperty("user.dir", "."));
    }

    /**
     * Starts the game as a run's cold start does, then explores until stopped or past the start's budget, going on
     * from {@code pending}. {@code first} is installed already.
     */
    private static void explore(String name, Generation first, Start start, Optional<ResumeFile> pending) {
        if (start.budget().keepsGameRunning() && Foreground.now().target().isEmpty()) {
            Debug.error(name + " cannot start: a game that is never closed needs its launch target, or the run cannot "
                    + "tell the game from what comes in front of it. Pick the game in 🎮 Game.");
            return;
        }
        Bot.startGame();
        AtomicInteger restarts = new AtomicInteger();
        // A game the user keeps running is never force-stopped: what a restart would clear stays, and is waited on.
        Runnable restart = start.budget().keepsGameRunning() ? LivePlay::backInFront
                : () -> Bot.restartGame(restarts.incrementAndGet());
        ExploreLoop.End end = LivePlay.explore(first, project(), restart, start.budget(), start.discover(),
                start.settled(), pending);
        List<ExploreEvent> events = Journal.latest(project()).map(Journal::events).orElse(List.of());
        Say.info(name + " ended" + why(end, start.discover() != null && start.discover().explores().given(), events));
    }

    /** What the run's last line says after "ended", for {@code end}, a goal {@code given} or not, and its journal. */
    static String why(ExploreLoop.End end, boolean given, List<ExploreEvent> events) {
        return switch (end) {
            case BUDGET -> ": its budget is spent.";
            case DONE -> given ? ": its goal is reached, a witness checked it."
                    : ": the map is complete, nothing is left to press.";
            case UNREACHABLE -> ": its goal cannot be reached within its caps.";
            case STUCK -> ": " + stuck(events) + ".";
            default -> ".";
        };
    }

    /** Why a run ended stuck: the window it was still stopped on, else what it said it waits on. */
    private static String stuck(List<ExploreEvent> events) {
        Stop open = null;
        ExploreEvent.Finding said = null;
        for (ExploreEvent event : events) {
            if (event instanceof ExploreEvent.Stopped stopped) open = stopped.stop();
            if (event instanceof ExploreEvent.Fixed fixed && open != null && open.id().equals(fixed.stopId())) {
                open = null;
            }
            if (event instanceof ExploreEvent.Finding finding && finding.kind() == FindingKind.STUCK) said = finding;
        }
        if (said == null || open != null && open.kind() == StopKind.GUARD) {
            return "another window stayed in front of the game, nothing could be pressed";
        }
        return said.why() + (said.evidence().isBlank() ? "" : ": " + said.evidence());
    }
}
