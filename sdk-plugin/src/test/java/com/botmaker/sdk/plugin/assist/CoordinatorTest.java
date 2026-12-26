// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.FindingKind;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.StopRole;
import com.botmaker.sdk.internal.explore.tree.TreeAnswer;
import com.botmaker.sdk.plugin.run.SdkRuns;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The explore crew's Coordinator (spec 2026-11-24-explore-agents-design): a fake clock, journals written by hand. */
class CoordinatorTest {

    /** Lease 100 ms, 3 tries, heartbeat T 40 ms (a beat every 10), quiet 1 s. */
    private static final Coordinator.Settings SETTINGS = new Coordinator.Settings(Duration.ofMillis(100), 3,
            Duration.ofMillis(40), Duration.ofSeconds(1));
    private static final Coordinator.Crew CARTOGRAPHERS = new Coordinator.Crew(Set.of(StopRole.CARTOGRAPHER), Set.of());

    @Test
    void aStopOfAPresentRoleIsLeased(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));

        List<Coordinator.Action> actions = coordinator(CARTOGRAPHERS).step(JournalView.of(journal), 50, false);

        assertEquals(List.of(new Coordinator.Action.Beat(),
                new Coordinator.Action.Lease("unknown-1", StopRole.CARTOGRAPHER, 1, 150)), actions);
    }

    @Test
    void anExpiredLeaseIsTakenBackAndTriedAgain(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        journal.append(new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, 1, 150, 50));
        Coordinator coordinator = coordinator(CARTOGRAPHERS);

        assertEquals(List.of(), leasesAndMore(coordinator.step(JournalView.of(journal), 149, false)), "still held");
        List<Coordinator.Action> late = coordinator.step(JournalView.of(journal), 150, false);
        assertEquals(List.of(new Coordinator.Action.Requeue("unknown-1", 1)), leasesAndMore(late));
        CoordinatorHost.carryOut(journal, JournalView.of(journal), late, () -> 150, refusingWriter(), Runnable::run);

        assertEquals(new ExploreEvent.Released("unknown-1", 1, false, "timeout", 150),
                journal.events().stream().filter(ExploreEvent.Released.class::isInstance).findFirst().orElseThrow());
        assertEquals(List.of(new Coordinator.Action.Lease("unknown-1", StopRole.CARTOGRAPHER, 2, 251)),
                leasesAndMore(coordinator.step(JournalView.of(journal), 151, false)));
    }

    @Test
    void aStopTriedTooOftenIsParked(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        for (int attempt = 1; attempt <= 3; attempt++) {
            journal.append(new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, attempt, 10L * attempt, 5));
            journal.append(new ExploreEvent.Released("unknown-1", attempt, false, "timeout", 10L * attempt));
        }

        assertEquals(List.of(new Coordinator.Action.Park("unknown-1", "tried 3 times")),
                leasesAndMore(coordinator(CARTOGRAPHERS).step(JournalView.of(journal), 50, false)));
    }

    /**
     * Drive 2026-11-24 23:19: a usage limit burnt a stop's three tries in ten seconds. A refused try spends nothing, and
     * nothing is leased, nor the run ended as quiet, until the limit resets.
     */
    @Test
    void aUsageLimitIsWaitedOutWithoutSpendingTries(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        for (int attempt = 1; attempt <= 3; attempt++) {
            journal.append(new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, attempt, 10L * attempt, 5));
            journal.append(new ExploreEvent.Limited("unknown-1", 10_000, 10L * attempt));
            journal.append(new ExploreEvent.Released("unknown-1", attempt, false, "usage limit", 10L * attempt));
        }
        Coordinator coordinator = coordinator(CARTOGRAPHERS);

        assertEquals(List.of(), leasesAndMore(coordinator.step(JournalView.of(journal), 9_999, false)),
                "nothing leased, parked or ended before it resets");
        assertEquals(List.of(new Coordinator.Action.Lease("unknown-1", StopRole.CARTOGRAPHER, 4, 10_100)),
                leasesAndMore(coordinator.step(JournalView.of(journal), 10_000, false)), "three tries left");
    }

    /** Device drive 2026-11-24, F3: a wrong map is leased to the Reader once, beside the run, and never parked. */
    @Test
    void aWrongMapIsLeasedToTheReaderOnce(@TempDir Path folder) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, "sign in", 1));
        journal.append(new ExploreEvent.MapFlagged("HOME", "its marker shows on a sub-page", "frames/7.png", 2));
        Coordinator coordinator = coordinator(CARTOGRAPHERS);

        assertEquals(List.of(new Coordinator.Action.Lease("bad_map-1", StopRole.CARTOGRAPHER, 1, 150)),
                leasesAndMore(coordinator.step(JournalView.of(journal), 50, false)));
        journal.append(new ExploreEvent.Leased("bad_map-1", StopRole.CARTOGRAPHER, 1, 150, 50));
        journal.append(new ExploreEvent.Released("bad_map-1", 1, false, "exit 1", 60));

        assertEquals(List.of(), leasesAndMore(coordinator.step(JournalView.of(journal), 70, false)),
                "one try, and no park: the run never stopped on it");
    }

    @Test
    void aSecondFlagOfAScreenWhileOneIsOpenAddsNone(@TempDir Path folder) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, "sign in", 1));
        journal.append(new ExploreEvent.MapFlagged("HOME", "first", "", 2));
        journal.append(new ExploreEvent.MapFlagged("HOME", "again", "", 3));
        journal.append(new ExploreEvent.MapFlagged("WIFI", "other", "", 4));

        assertEquals(List.of("bad_map-1 HOME first", "bad_map-2 WIFI other"), said(JournalView.of(journal)));

        journal.append(new ExploreEvent.Released("bad_map-1", 1, true, "", 5));
        journal.append(new ExploreEvent.MapFlagged("HOME", "still", "", 6));

        assertEquals(List.of("bad_map-1 HOME first", "bad_map-2 WIFI other", "bad_map-3 HOME still"),
                said(JournalView.of(journal)), "one said after the try is a new stop; the ids never move");
    }

    private static List<String> said(JournalView view) {
        return view.foundBadMaps().stream().map(s -> s.id() + " " + s.screen() + " " + s.missing()).toList();
    }

    /** Audit S2: a role with nobody to take its stops parks them at once, and the run goes on to what code can do. */
    @Test
    void anAbsentRoleParksItsOpenStopAtOnce(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        Coordinator coordinator = coordinator(new Coordinator.Crew(Set.of(), Set.of(StopRole.CARTOGRAPHER)));

        assertEquals(List.of(new Coordinator.Action.Park("unknown-1", "no Cartographer available")),
                leasesAndMore(coordinator.step(JournalView.of(journal), 50, false)));
        assertEquals(List.of(), leasesAndMore(coordinator.step(JournalView.of(journal), 50, true)),
                "one command at a time");
    }

    @Test
    void aStopOfARoleNobodyCoordinatesIsLeftAlone(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));

        assertEquals(List.of(), leasesAndMore(coordinator(Coordinator.Crew.SETTLER_ONLY)
                .step(JournalView.of(journal), 50, false)));
    }

    @Test
    void aJournalThatSaysNothingForTooLongEndsStuck(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        journal.append(new ExploreEvent.Heartbeat(900));
        Coordinator coordinator = coordinator(Coordinator.Crew.SETTLER_ONLY);

        assertEquals(List.of(), leasesAndMore(coordinator.step(JournalView.of(journal), 1001, false)));
        assertEquals(List.of(new Coordinator.Action.End(ExploreLoop.End.STUCK, "no progress for "
                        + JournalView.took(1000))),
                leasesAndMore(coordinator.step(JournalView.of(journal), 1002, false)), "heartbeats are no progress");
    }

    @Test
    void aLeaseBeingWorkedIsProgress(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        journal.append(new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, 1, 5_000, 2));

        assertEquals(List.of(), leasesAndMore(coordinator(CARTOGRAPHERS).step(JournalView.of(journal), 1500, false)));
    }

    @Test
    void aHeartbeatIsWrittenAFewTimesPerT(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        Coordinator coordinator = coordinator(Coordinator.Crew.SETTLER_ONLY);

        assertEquals(List.of(new Coordinator.Action.Beat()), coordinator.step(JournalView.of(journal), 3, false));
        journal.append(new ExploreEvent.Heartbeat(3));
        assertEquals(List.of(), coordinator.step(JournalView.of(journal), 12, false));
        assertEquals(List.of(new Coordinator.Action.Beat()), coordinator.step(JournalView.of(journal), 13, false));
    }

    @Test
    void aRunThatEndedIsNotCoordinated(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        journal.append(new ExploreEvent.Ended(ExploreLoop.End.DONE, 5));

        assertEquals(List.of(), coordinator(CARTOGRAPHERS).step(JournalView.of(journal), 5_000, false));
    }

    /** The watchdog: a running journal whose heartbeat is older than T ends {@code STUCK: coordinator silent}. */
    @Test
    void aSilentCoordinatorEndsTheRunStuck(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        assertFalse(CoordinatorHost.watch(journal, SETTINGS, 500), "never coordinated: not silent");
        journal.append(new ExploreEvent.Heartbeat(10));

        assertFalse(CoordinatorHost.watch(journal, SETTINGS, 50));
        assertTrue(CoordinatorHost.watch(journal, SETTINGS, 51));

        List<ExploreEvent> events = journal.events();
        assertEquals(new ExploreEvent.Finding(FindingKind.STUCK, "", "coordinator silent", 51),
                events.get(events.size() - 2));
        assertEquals(new ExploreEvent.Ended(ExploreLoop.End.STUCK, 51), events.getLast());
        assertTrue(journal.commandWaiting(), "asked to stop, in case it still listens");
        assertFalse(CoordinatorHost.watch(journal, SETTINGS, 99), "ended once");
    }

    /** The Settler's lease: written, resumed and released in one round, never written again (it is in the journal). */
    @Test
    void aSettledStopIsLeasedToTheSettlerWrittenOnceAndResumed(@TempDir Path folder) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, 1));
        journal.append(new ExploreEvent.Settled("settled-1", List.of(new TreeAnswer.InputNote("A", "x", "y")), 2));
        journal.append(new ExploreEvent.Stopped(stop("settled-1", StopKind.SETTLED), false, 2));
        Coordinator coordinator = coordinator(Coordinator.Crew.SETTLER_ONLY);
        List<String> written = new ArrayList<>();
        TreeAnswerWatch.Writer writer = (j, id, answers) -> {
            written.add(id);
            return new TreeAnswers.Written(Optional.empty(), List.of());
        };

        CoordinatorHost.round(journal, JournalView.of(journal), coordinator, () -> 20, writer, Runnable::run);
        assertEquals(Optional.of(new Journal.Command.Resume("settled-1", false)), journal.takeCommand());
        CoordinatorHost.round(journal, JournalView.of(journal), coordinator, () -> 30, writer, Runnable::run);

        assertEquals(List.of("settled-1"), written);
        assertTrue(journal.events().contains(new ExploreEvent.Leased("settled-1", StopRole.SETTLER, 1, 120, 20)));
        assertTrue(journal.events().contains(new ExploreEvent.Released("settled-1", 1, true, "", 20)));
        assertFalse(journal.commandWaiting());
    }

    /** A write that throws, or outlives its lease, may have partly landed: the stop is parked, never written twice. */
    @Test
    void aSettlerThatFailsIsNotTriedAgain(@TempDir Path folder) {
        Journal journal = settledAndOpen(folder);
        Coordinator coordinator = coordinator(Coordinator.Crew.SETTLER_ONLY);
        TreeAnswerWatch.Writer throwing = (j, id, answers) -> {
            throw new IllegalStateException("the core went away");
        };

        CoordinatorHost.round(journal, JournalView.of(journal), coordinator, () -> 20, throwing, Runnable::run);

        assertTrue(journal.events().contains(new ExploreEvent.Released("settled-1", 1, false, "the core went away", 20)));
        assertEquals(List.of(new Coordinator.Action.Park("settled-1", "tried 1 time")),
                leasesAndMore(coordinator.step(JournalView.of(journal), 30, false)));
    }

    /** The bot has the answers but the run was not told to go on: the stop is parked, and nothing is written twice. */
    @Test
    void aSettledStopWhoseRunWasNotToldIsNotDone(@TempDir Path folder) throws IOException {
        Journal journal = settledAndOpen(folder);
        Coordinator coordinator = coordinator(Coordinator.Crew.SETTLER_ONLY);
        List<String> written = new ArrayList<>();
        TreeAnswerWatch.Writer writer = (j, id, answers) -> {
            written.add(id);
            return new TreeAnswers.Written(Optional.empty(), List.of());
        };
        Path commands = Files.createDirectory(folder.resolve("commands.jsonl"));

        CoordinatorHost.round(journal, JournalView.of(journal), coordinator, () -> 20, writer, Runnable::run);

        assertTrue(journal.events().contains(new ExploreEvent.Released("settled-1", 1, false,
                "its answers were handled, but the run was not told to go on", 20)));
        assertThrows(IllegalStateException.class, () -> CoordinatorHost.round(journal, JournalView.of(journal),
                coordinator, () -> 30, writer, Runnable::run), "the park is not written either");
        Files.delete(commands);
        CoordinatorHost.round(journal, JournalView.of(journal), coordinator, () -> 40, writer, Runnable::run);

        assertEquals(Optional.of(new Journal.Command.Park("settled-1")), journal.takeCommand());
        assertEquals(List.of("settled-1"), written);
    }

    /** What else the round had to do is done before the park that was not written is said. */
    @Test
    void aParkThatCouldNotBeWrittenIsSaidAfterTheRoundsOtherWork(@TempDir Path folder) throws IOException {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        Files.createDirectory(folder.resolve("commands.jsonl"));

        IllegalStateException said = assertThrows(IllegalStateException.class, () -> CoordinatorHost.carryOut(journal,
                JournalView.of(journal), List.of(new Coordinator.Action.Park("unknown-1", "tried 3 times"),
                        new Coordinator.Action.Beat()), () -> 60, refusingWriter(), Runnable::run));

        assertTrue(said.getMessage().contains("unknown-1") && said.getMessage().contains(folder.toString()),
                said.getMessage());
        assertEquals(new ExploreEvent.Heartbeat(60), journal.events().getLast());
    }

    /** A run that was not told to stop still runs: it is not written as ended, and the next look ends it. */
    @Test
    void aRunThatWasNotToldToStopIsNotEnded(@TempDir Path folder) throws IOException {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        journal.append(new ExploreEvent.Heartbeat(10));
        Path commands = Files.createDirectory(folder.resolve("commands.jsonl"));

        assertFalse(CoordinatorHost.watch(journal, SETTINGS, 51));
        assertEquals(new ExploreEvent.Heartbeat(10), journal.events().getLast());
        Files.delete(commands);

        assertTrue(CoordinatorHost.watch(journal, SETTINGS, 60));
        assertEquals(new ExploreEvent.Ended(ExploreLoop.End.STUCK, 60), journal.events().getLast());
    }

    @Test
    void anExpiredSettlerLeaseIsTakenBackThenParked(@TempDir Path folder) {
        Journal journal = settledAndOpen(folder);
        journal.append(new ExploreEvent.Leased("settled-1", StopRole.SETTLER, 1, 120, 20));
        Coordinator coordinator = coordinator(Coordinator.Crew.SETTLER_ONLY);

        List<Coordinator.Action> late = coordinator.step(JournalView.of(journal), 120, false);
        assertEquals(List.of(new Coordinator.Action.Requeue("settled-1", 1)), leasesAndMore(late));
        CoordinatorHost.carryOut(journal, JournalView.of(journal), late, () -> 120, refusingWriter(), Runnable::run);

        assertEquals(List.of(new Coordinator.Action.Park("settled-1", "tried 1 time")),
                leasesAndMore(coordinator.step(JournalView.of(journal), 121, false)));
    }

    /** While a Settler holds a lease its resume is not written yet: no second one is leased beside it. */
    @Test
    void oneSettlerLeaseAtATime(@TempDir Path folder) {
        Journal journal = settledAndOpen(folder);
        journal.append(new ExploreEvent.Leased("settled-1", StopRole.SETTLER, 1, 5_000, 20));
        journal.append(new ExploreEvent.Settled("settled-2", List.of(new TreeAnswer.InputNote("B", "x", "y")), 21));
        journal.append(new ExploreEvent.Parked("settled-1", 22));
        journal.append(new ExploreEvent.Stopped(stop("settled-2", StopKind.SETTLED), false, 23));

        assertEquals(List.of(), leasesAndMore(coordinator(Coordinator.Crew.SETTLER_ONLY)
                .step(JournalView.of(journal), 30, false)));
    }

    @Test
    void aRestartedRunHasNoHeartbeatYet(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        journal.append(new ExploreEvent.Heartbeat(10));
        journal.append(new ExploreEvent.Restarted("fault-1", true, 20));

        assertEquals(Optional.empty(), JournalView.of(journal).lastHeartbeat());
        assertFalse(CoordinatorHost.watch(journal, SETTINGS, 5_000));
    }

    @Test
    void theSettlerWaitsForTheRunToTakeTheLastCommand(@TempDir Path folder) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, 1));
        journal.append(new ExploreEvent.Settled("settled-1", List.of(new TreeAnswer.InputNote("A", "x", "y")), 2));
        journal.append(new ExploreEvent.Stopped(stop("settled-1", StopKind.SETTLED), false, 2));

        assertEquals(List.of(), leasesAndMore(coordinator(Coordinator.Crew.SETTLER_ONLY)
                .step(JournalView.of(journal), 5, true)));
    }

    @Test
    void itServesKeepExploringAndDiscover() {
        assertEquals(List.of(SdkRuns.KEEP_EXPLORING, SdkRuns.DISCOVER),
                new CoordinatorHost(List.of()).serves().stream().map(RunEntry::title).toList());
    }

    /** A worker's lease starts it on the stop until the lease runs out, and its end releases the stop. */
    @Test
    void aWorkersLeaseRunsItAndItsEndReleasesTheStop(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        List<Object> ran = new ArrayList<>();
        CoordinatorHost.Worker worker = (on, role, stop, limit) -> {
            ran.addAll(List.of(role, stop.id(), limit));
            on.append(new ExploreEvent.Reloaded(stop.id(), 1, List.of(), 60));
            return WorkerRunner.Result.done();
        };

        CoordinatorHost.round(journal, JournalView.of(journal), coordinator(CARTOGRAPHERS), () -> 50, refusingWriter(),
                Runnable::run, worker);

        assertEquals(List.of(StopRole.CARTOGRAPHER, "unknown-1", Duration.ofMillis(100)), ran);
        List<ExploreEvent.Released> released = JournalView.of(journal).events().stream()
                .filter(ExploreEvent.Released.class::isInstance).map(ExploreEvent.Released.class::cast).toList();
        assertEquals(1, released.size());
        assertTrue(released.getFirst().ok());
    }

    /**
     * Audit 2026-12-25: a Reader that looked, said it would leave the stop and exited 0 left the run waiting for good.
     * Its try failed: the stop is given again, parked at the third, and the run is told to go on.
     */
    @Test
    void aWorkerThatExitsCleanlyWithItsStopOpenSettledNothing(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));

        assertEquals(3, roundsUntilParked(journal, "unknown-1"));

        assertEquals(List.of("settled nothing", "settled nothing", "settled nothing"), released(journal).stream()
                .map(ExploreEvent.Released::why).toList());
        assertTrue(released(journal).stream().noneMatch(ExploreEvent.Released::ok));
    }

    /**
     * The stops three real runs waited on after a clean exit: SwordXStaff 20261125-151738, GoogleSignIn 20261124-235510
     * and GoogleSignOut 20261125-141209. None waits: each is tried to its cap, then parked.
     */
    @ParameterizedTest
    @CsvSource({"no_verdict-1,NO_VERDICT,", "stuck-1,STUCK,SEARCH_PAGE", "stuck-7,STUCK,SEARCH"})
    void theStopsRealRunsWaitedOnAreParked(String id, StopKind kind, String screen, @TempDir Path folder) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(true, "map the settings", 1));
        journal.append(new ExploreEvent.Stopped(new Stop(id, kind, screen, screen == null ? "map" : screen, null,
                List.of(), List.of(), Map.of(), List.of(), "why", 2), false, 2));

        assertEquals(3, roundsUntilParked(journal, id));
    }

    /** A journal that already says such a try was done is not waited on either: the stop is still open. */
    @Test
    void aDoneTryWhoseStopIsStillOpenIsTriedAgain(@TempDir Path folder) {
        Journal journal = running(folder, stop("no_verdict-1", StopKind.NO_VERDICT));
        journal.append(new ExploreEvent.Leased("no_verdict-1", StopRole.CARTOGRAPHER, 1, 150, 50));
        journal.append(new ExploreEvent.Released("no_verdict-1", 1, true, "", 60));

        assertEquals(List.of(new Coordinator.Action.Lease("no_verdict-1", StopRole.CARTOGRAPHER, 2, 170)),
                leasesAndMore(coordinator(CARTOGRAPHERS).step(JournalView.of(journal), 70, false)));
    }

    /** A resume the run has not answered yet is no failed try; one it never answers is, once its time is up. */
    @Test
    void aResumeUnderWayHoldsItsStopUntilItsTimeIsUp(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        Coordinator coordinator = coordinator(CARTOGRAPHERS);
        CoordinatorHost.round(journal, JournalView.of(journal), coordinator, () -> 50, refusingWriter(),
                Runnable::run, (on, role, stop, limit) -> {
                    on.append(new ExploreEvent.Claude("resume " + stop.id(), 55));
                    return WorkerRunner.Result.done();
                });

        assertTrue(released(journal).getFirst().ok());
        assertEquals(List.of(), leasesAndMore(coordinator.step(JournalView.of(journal), 60, false)));
        long late = 55 + ExploreTools.RESUME_WITHIN.toMillis();
        journal.append(new ExploreEvent.Heartbeat(late));
        assertTrue(Coordinator.unsettled(JournalView.of(journal), "unknown-1", late));
        journal.append(new ExploreEvent.Reloaded("unknown-1", 1, List.of("does not compile"), 58));
        assertEquals(List.of(new Coordinator.Action.Lease("unknown-1", StopRole.CARTOGRAPHER, 2, 170)),
                leasesAndMore(coordinator.step(JournalView.of(journal), 70, false)), "its resume was refused");
    }

    /** A Reader that leaves its stop to the user is done: the run is told to park it, with the Reader's reason. */
    @Test
    void aStopLeftToTheUserIsParkedWithTheWorkersReason(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));

        CoordinatorHost.round(journal, JournalView.of(journal), coordinator(CARTOGRAPHERS), () -> 50, refusingWriter(),
                Runnable::run, (on, role, stop, limit) -> {
                    assertFalse(ExploreTools.ask(on, stop.id(), "the frame is black").isRefused());
                    return WorkerRunner.Result.done();
                });

        assertTrue(released(journal).getFirst().ok());
        assertEquals(new Journal.Command.Park("unknown-1"), journal.takeCommand().orElseThrow());
        JournalView view = JournalView.of(journal);
        assertEquals(Optional.of("the frame is black"), view.asked("unknown-1"));
        assertEquals(List.of(), leasesAndMore(coordinator(CARTOGRAPHERS).step(view, 60, false)));
    }

    /** The user switched accounts during the wait: the limit was the other's, and no try was spent. */
    @Test
    void aUsageLimitEndsWhenAnotherAccountIsActive(@TempDir Path folder) {
        Journal journal = limited(folder);
        String[] active = {"first"};
        AccountWatch accounts = new AccountWatch(() -> Optional.of(active[0]));
        accounts.during(() -> WorkerRunner.Result.limited(100_000));
        active[0] = "second";

        accounts.look(journal, JournalView.of(journal), 60);

        assertEquals(0, JournalView.of(journal).limitedUntil());
        assertEquals(List.of(new Coordinator.Action.Lease("unknown-1", StopRole.CARTOGRAPHER, 2, 161)),
                leasesAndMore(coordinator(CARTOGRAPHERS).step(JournalView.of(journal), 61, false)));
        assertEquals(1, JournalView.of(journal).limitedTries("unknown-1"));
        journal.append(new ExploreEvent.Limited("unknown-1", 90_000, 70));
        assertEquals(90_000, JournalView.of(journal).limitedUntil(), "the second account's own limit holds");
    }

    /** The same account, or none while a switch is halfway: the limit is waited out. */
    @Test
    void aUsageLimitHoldsWhileTheAccountIsTheSame(@TempDir Path folder) {
        Journal journal = limited(folder);
        List<Optional<String>> answers = new ArrayList<>(List.of(Optional.of("first"), Optional.of("first"),
                Optional.empty()));
        AccountWatch accounts = new AccountWatch(answers::removeFirst);
        accounts.during(() -> WorkerRunner.Result.limited(100_000));

        accounts.look(journal, JournalView.of(journal), 60);
        accounts.look(journal, JournalView.of(journal), 61);
        assertEquals(1, answers.size(), "asked once in a while, not each round");
        accounts.look(journal, JournalView.of(journal), 60 + AccountWatch.EVERY.toMillis());

        assertTrue(answers.isEmpty());
        assertEquals(100_000, JournalView.of(journal).limitedUntil());
        assertEquals(List.of(), leasesAndMore(coordinator(CARTOGRAPHERS).step(JournalView.of(journal), 99_999, false)));
    }

    /** Refused on an account that could not be read: the earlier refused one no longer says who is limited. */
    @Test
    void aRefusalOnAnUnknownAccountLiftsNothing(@TempDir Path folder) {
        Journal journal = limited(folder);
        List<Optional<String>> answers = new ArrayList<>(List.of(Optional.of("first"), Optional.empty(),
                Optional.of("second")));
        AccountWatch accounts = new AccountWatch(answers::removeFirst);
        accounts.during(() -> WorkerRunner.Result.limited(90_000));
        accounts.during(() -> WorkerRunner.Result.limited(100_000));

        accounts.look(journal, JournalView.of(journal), 60);

        assertEquals(100_000, JournalView.of(journal).limitedUntil());
    }

    /** {@code unknown-1} open, its first try refused by the usage limit until 100 000. */
    private static Journal limited(Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        journal.append(new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, 1, 150, 50));
        journal.append(new ExploreEvent.Limited("unknown-1", 100_000, 55));
        journal.append(new ExploreEvent.Released("unknown-1", 1, false, "usage limit", 55));
        return journal;
    }

    /** How many tries by a worker that exits 0 having done nothing it takes until the run is told to park {@code id}. */
    private static int roundsUntilParked(Journal journal, String id) {
        int[] tries = {0};
        for (int round = 0; round < 10; round++) {
            long now = 50 + round;
            CoordinatorHost.round(journal, JournalView.of(journal), coordinator(CARTOGRAPHERS), () -> now,
                    refusingWriter(), Runnable::run, (on, role, stop, limit) -> {
                        tries[0]++;
                        on.append(new ExploreEvent.Claude("look " + stop.id(), now));
                        return WorkerRunner.Result.done();
                    });
            Optional<Journal.Command> told = journal.takeCommand();
            if (told.isPresent()) {
                assertEquals(new Journal.Command.Park(id), told.get());
                return tries[0];
            }
        }
        throw new AssertionError(id + " is waited on: " + journal.events());
    }

    private static List<ExploreEvent.Released> released(Journal journal) {
        return journal.events().stream().filter(ExploreEvent.Released.class::isInstance)
                .map(ExploreEvent.Released.class::cast).toList();
    }

    /** A worker killed at its lease's end writes nothing: the Coordinator's requeue releases it. */
    @Test
    void aWorkerThatRanOutIsReleasedOnlyByTheRequeue(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));

        CoordinatorHost.round(journal, JournalView.of(journal), coordinator(CARTOGRAPHERS), () -> 50, refusingWriter(),
                Runnable::run, (on, role, stop, limit) -> WorkerRunner.Result.timeout());

        assertTrue(JournalView.of(journal).events().stream().noneMatch(ExploreEvent.Released.class::isInstance));
    }

    /** A worker that ends past its lease writes nothing: the requeue released that try already. */
    @Test
    void aWorkerEndingPastItsLeaseWritesNoSecondRelease(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        long[] now = {50};

        CoordinatorHost.round(journal, JournalView.of(journal), coordinator(CARTOGRAPHERS), () -> now[0],
                refusingWriter(), Runnable::run, (on, role, stop, limit) -> {
                    now[0] = 151;
                    return WorkerRunner.Result.done();
                });

        assertTrue(JournalView.of(journal).events().stream().noneMatch(ExploreEvent.Released.class::isInstance));
    }

    /** A lease on a stop the view no longer holds is given back at once, not held with nobody on it. */
    @Test
    void aLeaseOnAStopGoneIsReleasedAtOnce(@TempDir Path folder) {
        Journal journal = running(folder, stop("unknown-1", StopKind.UNKNOWN_SCREEN));
        List<Coordinator.Action> lease = List.of(new Coordinator.Action.Lease("gone-1", StopRole.CARTOGRAPHER, 1, 150));

        CoordinatorHost.carryOut(journal, JournalView.of(journal), lease, () -> 50, refusingWriter(), Runnable::run,
                (on, role, stop, limit) -> {
                    throw new AssertionError("no worker for a stop that is gone");
                });

        assertTrue(JournalView.of(journal).events().stream().anyMatch(e -> e instanceof ExploreEvent.Released r
                && r.stopId().equals("gone-1") && !r.ok() && r.why().equals("stop not found")));
    }

    /** Signed in, the workers' roles are present; signed out, their stops are parked; no client, the Settler alone. */
    @Test
    void theCrewFollowsTheUsersSignIn() {
        assertEquals(Coordinator.Crew.SETTLER_ONLY, CoordinatorHost.crewOf(null, true));
        assertEquals(Set.of(StopRole.SETTLER, StopRole.CARTOGRAPHER, StopRole.MECHANIC, StopRole.EVALUATOR),
                CoordinatorHost.crewOf(client(true), true).present());
        assertEquals(new Coordinator.Crew(Set.of(StopRole.SETTLER, StopRole.CARTOGRAPHER, StopRole.EVALUATOR),
                Set.of(StopRole.MECHANIC)), CoordinatorHost.crewOf(client(true), false), "no lane, no Mechanic");
        Coordinator.Crew out = CoordinatorHost.crewOf(client(false), true);
        assertEquals(Set.of(StopRole.SETTLER), out.present());
        assertEquals(Set.of(StopRole.CARTOGRAPHER, StopRole.MECHANIC, StopRole.EVALUATOR), out.absent());
    }

    private static AgentClient client(boolean signedIn) {
        return new AgentClient() {
            @Override
            public String id() {
                return "fake";
            }

            @Override
            public boolean available() {
                return signedIn;
            }

            @Override
            public List<String> command(String prompt, WorkerRole role, Path mcpConfig, List<String> others) {
                return List.of("true");
            }
        };
    }

    private static Coordinator coordinator(Coordinator.Crew crew) {
        return new Coordinator(SETTINGS, crew);
    }

    /** {@code actions} but its heartbeat, which most tests do not look at. */
    private static List<Coordinator.Action> leasesAndMore(List<Coordinator.Action> actions) {
        return actions.stream().filter(a -> !(a instanceof Coordinator.Action.Beat)).toList();
    }

    private static TreeAnswerWatch.Writer refusingWriter() {
        return (journal, id, answers) -> {
            throw new AssertionError("nothing is settled here");
        };
    }

    private static Journal settledAndOpen(Path folder) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, 1));
        journal.append(new ExploreEvent.Settled("settled-1", List.of(new TreeAnswer.InputNote("A", "x", "y")), 2));
        journal.append(new ExploreEvent.Stopped(stop("settled-1", StopKind.SETTLED), false, 2));
        return journal;
    }

    private static Journal running(Path folder, Stop open) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, 1));
        journal.append(new ExploreEvent.Stopped(open, false, 2));
        return journal;
    }

    private static Stop stop(String id, StopKind kind) {
        return new Stop(id, kind, "A", "A.x", null, List.of(), List.of(), Map.of(), List.of(), "notes", 2);
    }
}
