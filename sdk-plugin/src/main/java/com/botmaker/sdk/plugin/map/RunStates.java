// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.explore.EditTool;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What the map shows of the explore run going, read off its journal: each screen's {@link RunState}, the screens the
 * run added, where it is and the way it came, and the screen it found that the map lacks.
 *
 * <p>The journal says a run goes until it writes its end, which a killed one never does: whether it is still going is
 * {@link ExploreRuns#live}'s to say, asked before this.
 *
 * @param of       every screen of the map, by its constant
 * @param added    the screens of the map the run found, the one it began on aside
 * @param here     the screen it is on; empty while its journal cannot say
 * @param taken    the last press that brought it {@link #here} from another screen
 * @param unmapped the latest screen it found that is not on the map yet
 * @param going    whether a run goes: on a map with no screen, one just begun has nothing else to say
 */
record RunStates(Map<String, RunState> of, Set<String> added, Optional<Here> here, Optional<Taken> taken,
                 Optional<Unmapped> unmapped, boolean going) {

    /** With no run: the cards keep the words they have. */
    static final RunStates NONE = new RunStates(Map.of(), Set.of(), Optional.empty(), Optional.empty(),
            Optional.empty(), false);

    /** The run is on {@code screen}, as the journal said at {@code at}, epoch milliseconds. */
    record Here(String screen, long at) {}

    /** The button {@code by} of {@code from}, as {@link ScreenGraph.Edge#label} names it, led to {@code to}. */
    record Taken(String from, String by, String to) {}

    /**
     * A screen the map lacks, found from {@code from} (empty: not known); {@code open} while the run waits on it, false
     * once it went on and only the edits are left to write.
     */
    record Unmapped(Stop stop, String from, boolean open) {}

    RunStates {
        of = Map.copyOf(of);
        added = Set.copyOf(added);
    }

    /** The states {@code read}'s run gives {@code map}'s screens; {@link #NONE} when it began none or ended. */
    static RunStates at(JournalView read, ScreenGraph map) {
        if (!read.running()) return NONE;
        Optional<Stop> open = read.open();
        Set<String> asking = new HashSet<>();
        for (JournalView.ForUser mine : read.forUser()) {
            if (mine.stop().screen() != null) asking.add(mine.stop().screen());
        }
        Set<String> unjudged = new HashSet<>();
        for (Stop stop : read.queue()) if (stop.kind() == StopKind.NO_VERDICT) unjudged.add(stop.screen());
        open.filter(stop -> stop.kind() == StopKind.NO_VERDICT).ifPresent(stop -> unjudged.add(stop.screen()));
        Map<String, RunState> of = new LinkedHashMap<>();
        for (String constant : map.screens().keySet()) {
            of.put(constant, asking.contains(constant) ? RunState.NEEDS_YOU
                    : unjudged.contains(constant) || !map.left(constant).isEmpty() ? RunState.IN_PROGRESS
                    : RunState.DONE);
        }
        Set<String> added = new LinkedHashSet<>();
        for (ExploreEvent event : read.events()) {
            if (event instanceof ExploreEvent.NewScreen found && found.from() != null
                    && of.containsKey(found.screen())) {
                added.add(found.screen());
            }
        }
        Optional<Here> here = here(read, map);
        return new RunStates(of, added, here, here.flatMap(at -> taken(read, map, at.screen())),
                unmapped(read, map, open), true);
    }

    /** Where the latest event that names a screen leaves the run: on the screen its press opened, when it arrived. */
    private static Optional<Here> here(JournalView read, ScreenGraph map) {
        for (ExploreEvent event : read.events().reversed()) {
            String screen;
            switch (event) {
                case ExploreEvent.NewScreen found -> screen = found.screen();
                case ExploreEvent.Refused refused -> screen = refused.screen();
                case ExploreEvent.Stopped stopped -> screen = stopped.stop().screen();
                case ExploreEvent.Tried tried when tried.arrival() == null -> screen = null;
                case ExploreEvent.Tried tried -> screen = switch (tried.arrival()) {
                    case AT_TARGET -> target(map, tried).orElse(null);
                    case UNCHANGED, NOT_NOW -> tried.screen();
                    // It went somewhere its own event does not name: the next one does.
                    case ELSEWHERE, UNKNOWN, TIMED_OUT -> null;
                };
                default -> {
                    continue;
                }
            }
            return Optional.ofNullable(screen).filter(map.screens()::containsKey).map(at -> new Here(at, event.at()));
        }
        return Optional.empty();
    }

    /** The screen of {@code map} the button {@code tried} opens; empty once the map has no such button. */
    private static Optional<String> target(ScreenGraph map, ExploreEvent.Tried tried) {
        return map.edges().stream().filter(e -> e.from().equals(tried.screen()) && e.label().equals(tried.by()))
                .map(ScreenGraph.Edge::to).findFirst();
    }

    /** The last press that arrived on {@code here}, wherever the run pressed on it since. */
    private static Optional<Taken> taken(JournalView read, ScreenGraph map, String here) {
        for (ExploreEvent event : read.events().reversed()) {
            if (!(event instanceof ExploreEvent.Tried tried) || here.equals(tried.screen())) continue;
            return target(map, tried).filter(here::equals).map(to -> new Taken(tried.screen(), tried.by(), to));
        }
        return Optional.empty();
    }

    /** The screen the run waits on, else the latest whose edits are still being written. */
    private static Optional<Unmapped> unmapped(JournalView read, ScreenGraph map, Optional<Stop> open) {
        Optional<Stop> waiting = open.filter(stop -> lacks(stop) && !drawn(read, stop));
        if (waiting.isPresent()) return waiting.map(stop -> new Unmapped(stop, cameFrom(read, map, stop), true));
        for (ExploreEvent.EditQueued edit : read.unapplied().reversed()) {
            Optional<Stop> written = read.stopOf(edit.stopId()).filter(RunStates::lacks);
            if (written.isPresent()) return written.map(stop -> new Unmapped(stop, cameFrom(read, map, stop), false));
        }
        return Optional.empty();
    }

    private static boolean lacks(Stop stop) {
        return stop.kind() == StopKind.UNKNOWN_SCREEN && (stop.screen() == null || stop.screen().isBlank());
    }

    /** Whether every edit of {@code stop} was carried out and one that draws a screen was taken. */
    private static boolean drawn(JournalView read, Stop stop) {
        if (read.unapplied().stream().anyMatch(edit -> edit.stopId().equals(stop.id()))) return false;
        return read.events().stream().anyMatch(event -> event instanceof ExploreEvent.EditQueued edit
                && edit.stopId().equals(stop.id()) && EditTool.fromId(edit.tool()).draws()
                && read.appliedOf(edit.editId()).filter(ExploreEvent.EditApplied::ok).isPresent());
    }

    /**
     * The screen of {@code map} whose press led to {@code stop}: its place is {@code HOME.bag}, or a page or nothing
     * when no press did, and then the last screen the run was on before it. Empty when neither is on the map.
     */
    private static String cameFrom(JournalView read, ScreenGraph map, Stop stop) {
        Optional<String> placed = map.screens().keySet().stream().filter(c -> stop.place().startsWith(c + "."))
                .max(Comparator.comparingInt(String::length));
        if (placed.isPresent()) return placed.get();
        List<ExploreEvent> events = read.events();
        boolean before = false;
        for (ExploreEvent event : events.reversed()) {
            if (event instanceof ExploreEvent.Stopped stopped && stopped.stop().id().equals(stop.id())) before = true;
            if (!before) continue;
            String screen = switch (event) {
                case ExploreEvent.NewScreen found -> found.screen();
                case ExploreEvent.Tried tried -> tried.screen();
                case ExploreEvent.Refused refused -> refused.screen();
                case ExploreEvent.Stopped stopped -> stopped.stop().screen();
                default -> null;
            };
            if (screen != null && map.screens().containsKey(screen)) return screen;
        }
        return "";
    }
}
