// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.explore.Agent;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopRole;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.UnaryOperator;

/**
 * What the Map page says of an explore run, as text: its bar's line, and in the <em>Run</em> tab ({@link RunPanel}) who
 * works on what, the feed's lines, the user's queue's and the stop pinned. Pure functions of a {@link JournalView}, so
 * the page only draws them.
 */
final class ExploreLines {

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private ExploreLines() {
    }

    /** Who works on what and for how long: "Reader reads a screen not on the map · 13 s". */
    static String nowLine(RunNow now, long nowMs) {
        return (now.who() == Agent.UNKNOWN ? "The run" : now.who().displayName()) + " " + now.what() + " · "
                + AgentCards.took(Duration.ofMillis(Math.max(0, nowMs - now.sinceMs())));
    }

    /**
     * The last explore run, with none going: how long it ran, how many screens it added of the {@code screensKnown},
     * how many stops were fixed and how it ended. A run killed before it wrote its end ran until its last event.
     */
    static String lastRunLine(JournalView read, int screensKnown) {
        if (!read.began()) return "No explore run yet · " + screensKnown + " screens known";
        long fresh = read.events().stream()
                .filter(e -> e instanceof ExploreEvent.NewScreen(String s, String from, String by, long at) && from != null)
                .count();
        return "Last explore run: " + clockOf(read.ranFor(read.events().getLast().at())) + " · " + screensKnown
                + " screens known (+" + fresh + " new) · " + read.count(ExploreEvent.Fixed.class) + " stops fixed"
                + " · ended" + read.ended().map(end -> ": " + end.displayName()).orElse("");
    }

    private static String clockOf(Duration ran) {
        return String.format("%d:%02d:%02d", ran.toHours(), ran.toMinutesPart(), ran.toSecondsPart());
    }

    /**
     * The Map page's line of the run going: how long it has run, how many screens of the map it added, how many
     * screens wait on the user, where it is, {@code shown} naming a screen, and what it waits on.
     */
    static String runLine(JournalView read, RunStates states, long nowMs, UnaryOperator<String> shown) {
        int added = states.added().size();
        long asking = states.of().values().stream().filter(RunState.NEEDS_YOU::equals).count();
        String where = states.unmapped().filter(RunStates.Unmapped::open).map(found -> "on a screen not on the map yet")
                .or(() -> states.here().map(here -> "on " + shown.apply(here.screen()))).orElse("");
        String state = read.open().map(stop -> waiting(read, stop, nowMs)).orElse("");
        return clockOf(read.ranFor(nowMs)) + " · " + added + (added == 1 ? " new screen" : " new screens")
                + (asking == 0 ? "" : " · " + asking + (asking == 1 ? " needs you" : " need you"))
                + (where.isEmpty() ? "" : " · " + where) + (state.isEmpty() ? "" : " · " + state);
    }

    /** "last press N s ago · ⏸ waiting on <who>" for the stop the live run waits on. */
    private static String waiting(JournalView read, Stop stop, long nowMs) {
        OptionalLong press = read.lastPress();
        String ago = press.isPresent() ? "last press " + Math.max(0, (nowMs - press.getAsLong()) / 1000) + " s ago · " : "";
        if (read.crewed() && nowMs < read.limitedUntil()) {
            return ago + "⏳ usage limit until " + clock(read.limitedUntil());
        }
        return ago + "⏸ waiting on " + waitingOn(read, stop);
    }

    /**
     * Who a stop waits on: the worker leased it, else the user for one of theirs, else Claude for a run without a crew
     * (Claude drives it by its tools), else the worker its role names.
     */
    static String waitingOn(JournalView read, Stop stop) {
        Agent leased = read.leaseOf(stop.id()).map(l -> Agent.of(l.role())).orElse(Agent.UNKNOWN);
        if (leased != Agent.UNKNOWN) return leased.displayName();
        StopRole role = read.roleOf(stop);
        if (role == StopRole.USER) return "you";
        Agent agent = Agent.of(role);
        return !read.crewed() || agent == Agent.UNKNOWN ? "Claude" : agent.displayName();
    }

    /**
     * One row of the feed: its line with its clock, the agent whose record it is (its chip, none for
     * {@link Agent#UNKNOWN}) and the frame the record names ({@code ""} for none), drawn as a thumbnail.
     */
    record FeedRow(String text, Agent agent, String frame) {}

    /** The latest run's events as feed rows, newest first; Claude's calls are the pinned stop's, not the feed's. */
    static List<FeedRow> feedRows(JournalView read) {
        List<FeedRow> rows = new ArrayList<>();
        for (ExploreEvent event : read.events()) {
            String line = line(event);
            if (line != null) {
                rows.add(new FeedRow(clock(event.at()) + "  " + line, JournalView.author(event),
                        JournalView.frameOf(event)));
            }
        }
        return rows.reversed();
    }

    /**
     * What the run maps, or that it maps everything, then the way it came to where it is and how deep that is;
     * {@code ""} before any run.
     */
    static String mappingLine(JournalView read) {
        if (!read.began()) return "";
        List<String> path = new ArrayList<>(read.path());
        // Off the map now: one step past where it left it.
        if (!path.isEmpty() && read.where().isEmpty()) path.add("?");
        String way = path.isEmpty() ? "on no screen of the map yet"
                : String.join(" › ", path) + " (depth " + (path.size() - 1) + ")";
        return (read.crewed() ? "Maps " + read.goal() : "Maps everything: Claude works the stops") + " · " + way;
    }

    /** The worker of {@code role} by the name its chip has; a role no worker has, by its own. */
    private static String worker(StopRole role) {
        Agent agent = Agent.of(role);
        return agent == Agent.UNKNOWN ? role.displayName() : agent.displayName();
    }

    /** {@code event} as a feed line, without its clock; null for one the feed does not show. */
    static String line(ExploreEvent event) {
        return switch (event) {
            case ExploreEvent.Began e -> "▶ Began";
            case ExploreEvent.Ended e -> "■ Ended: " + (e.end() == null ? "unknown" : e.end().displayName());
            case ExploreEvent.Claude e -> null;
            case ExploreEvent.Pictured e -> "📷 " + e.screen() + " pictured";
            case ExploreEvent.Settled e -> "✎ " + e.stopId() + ": the page settles " + e.answers().size()
                    + (e.answers().size() == 1 ? " change" : " changes");
            case ExploreEvent.NewScreen e -> "✚ " + e.screen()
                    + (e.from() == null ? ", where it began" : ", from " + e.from() + " by " + e.by());
            case ExploreEvent.Tried e -> "→ " + e.screen() + "." + e.by()
                    + (e.mode() == null ? "" : " (" + e.mode().displayName() + ")")
                    + (e.arrival() == null ? "" : ": " + e.arrival().name().toLowerCase().replace('_', ' '));
            case ExploreEvent.Refused e -> "🛡 " + e.screen() + "." + e.by() + " refused"
                    + (e.guard() == null ? "" : " by " + e.guard().name().toLowerCase().replace('_', ' '))
                    + (e.why() == null || e.why().isBlank() ? "" : ": " + e.why());
            case ExploreEvent.Built e -> "✅ " + e.screen() + " built in " + JournalView.took(e.ms());
            case ExploreEvent.Building e -> "… " + e.screen() + " left after " + JournalView.took(e.ms()) + ": "
                    + String.join(", ", e.open());
            case ExploreEvent.SetAside e -> "⏭ " + e.screen() + " set aside after " + JournalView.took(e.ms()) + ": "
                    + String.join(", ", e.open());
            case ExploreEvent.Stopped e -> "⏸ " + e.stop().id() + (e.again() ? " again" : "") + " — "
                    + e.stop().kind().displayName() + ": " + e.stop().missing();
            case ExploreEvent.Fixed e -> "✔ " + e.stopId() + " fixed" + (e.why() == null ? "" : ": " + e.why());
            case ExploreEvent.Parked e -> "⏸ " + e.stopId() + " parked: the run goes on elsewhere";
            case ExploreEvent.Asked e -> "❓ " + e.stopId() + " for you: " + e.question();
            case ExploreEvent.Faulted e -> "🛠 " + e.stopId() + " Discover fault: " + e.why();
            case ExploreEvent.ReplayLost e -> "⚠ " + e.faultId() + " not replayed: " + e.why();
            case ExploreEvent.Restarted e -> "↻ Restarted on the rebuilt SDK, replaying " + e.faultId();
            case ExploreEvent.Leased e -> "⇢ " + e.stopId() + " to " + worker(e.role())
                    + (e.attempt() > 1 ? " (try " + e.attempt() + ")" : "");
            case ExploreEvent.Released e -> e.ok() ? null : "↺ " + e.stopId() + " taken back: " + e.why();
            case ExploreEvent.Limited e -> e.lifts() ? "⏳ Another account is active: the crew goes on"
                    : "⏳ Usage limit: the crew waits until " + clock(e.until());
            case ExploreEvent.Heartbeat e -> null;
            case ExploreEvent.Finding e -> "⚑ " + e.kind().displayName() + ": " + e.why();
            // Its finding is said just before it; the Reader's lease on it is the line that follows.
            case ExploreEvent.MapFlagged e -> null;
            case ExploreEvent.Witnessed e -> "🎯 Goal reached: " + e.goal() + " (" + e.check().displayName()
                    + (e.mark().isBlank() ? "" : ": " + e.mark()) + ")";
            case ExploreEvent.Ranked e -> null;
            case ExploreEvent.ListNoted e -> "≡ a list on " + e.screen() + " is to be scrolled";
            case ExploreEvent.EditQueued e -> null;
            case ExploreEvent.EditApplied e -> e.ok() ? null : "⚠ " + e.editId() + " not written: " + e.said().lines().findFirst().orElse("");
            case ExploreEvent.Branched e -> "🔧 " + e.stopId() + ": " + (e.branch().isBlank() ? "no change" : e.branch())
                    + e.note().lines().findFirst().map(line -> " — " + line).orElse("");
            case ExploreEvent.Summary e -> e.unresolved().isEmpty() ? "📋 No finding left open"
                    : "📋 " + e.unresolved().size() + " finding(s) left open";
            case ExploreEvent.Reloaded e -> e.refused()
                    ? "⏸ " + e.stopId() + (e.errors().getFirst().equals(ExploreLoop.FAULT_RESUMES)
                    ? ": resume refused, " : ": the bot did not compile, ") + e.errors().getFirst()
                    : "✔ " + e.stopId() + ": the bot reloaded, generation " + e.generation();
        };
    }

    /** One stop of the user's queue as its line. */
    static String yourLine(JournalView.ForUser item) {
        Stop stop = item.stop();
        return "❓ " + stop.id() + " — " + stop.kind().displayName() + " on "
                + (stop.screen() == null ? "an unknown screen" : stop.screen()) + ": " + item.question();
    }

    /** The stop the run waits on, as the line pinned above the feed. */
    static String pinnedLine(Stop waiting) {
        return "⏸ " + waiting.id() + " — " + waiting.kind().displayName() + " on "
                + (waiting.screen() == null ? "an unknown screen" : waiting.screen()) + ": " + waiting.missing();
    }

    /**
     * The Summary tab's lines: how the run ended or that it goes on, the findings nothing acted on with their evidence,
     * then the goal's witness and the Mechanic's branches, oldest first; none before any run. {@code live}: the run
     * still goes, which a killed run's journal alone would say for ever.
     */
    static List<String> summaryLines(JournalView read, boolean live) {
        if (read.events().isEmpty()) return List.of();
        List<ExploreEvent.Finding> open = read.unresolved();
        List<String> lines = new ArrayList<>();
        if (read.summed()) {
            lines.add(open.isEmpty() ? "📋 The run ended with no finding left open"
                    : "📋 The run ended with " + open.size() + (open.size() == 1 ? " finding" : " findings")
                            + " left open");
        } else {
            lines.add(live ? "The run goes on: its summary is written at its end"
                    : "The run ended without its summary");
        }
        for (ExploreEvent.Finding finding : open) {
            lines.add("⚑ " + finding.kind().displayName() + ": " + finding.why()
                    + (finding.evidence().isBlank() ? "" : " (" + finding.evidence() + ")"));
        }
        for (ExploreEvent event : read.events()) {
            if (event instanceof ExploreEvent.Witnessed || event instanceof ExploreEvent.Branched) lines.add(line(event));
        }
        return lines;
    }

    /** The last tool Claude called since the run last stopped on {@code open}; empty when none since. */
    static Optional<String> claudeSince(JournalView read, Stop open) {
        String call = null;
        for (ExploreEvent event : read.events()) {
            if (event instanceof ExploreEvent.Stopped stopped && stopped.stop().id().equals(open.id())) call = null;
            else if (event instanceof ExploreEvent.Claude claude) call = claude.call();
        }
        return Optional.ofNullable(call);
    }

    static String clock(long atMs) {
        return LocalTime.ofInstant(Instant.ofEpochMilli(atMs), ZoneId.systemDefault()).format(CLOCK);
    }
}
