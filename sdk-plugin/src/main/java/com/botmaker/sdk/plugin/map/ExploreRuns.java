// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.plugin.run.SdkRuns;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Supplier;

/**
 * The bot's explore runs, as the pages that show them start, stop and read them: one rule for whether the journal's
 * run is the one going, and one reading of it.
 */
final class ExploreRuns {

    private final StudioServices services;
    /** The latest run's journal, asked again each read. */
    private final Supplier<Optional<Journal>> journals;
    /** Where what was last asked to map is kept for this bot. */
    private final ExploreAim kept;
    /** Reads the latest run's journal on from where it left off; the reading thread's, one read at a time. */
    private JournalView.Reader reader;
    /** The journal as last read, with its files' sizes and times then; the reading thread's, one at a time. */
    private Read lastRead = new Read("", null);

    /** A read of the journal and the stamp of its files it was made at, kept together. */
    private record Read(String stamp, JournalView view) {}

    ExploreRuns(StudioServices services, Supplier<Optional<Journal>> journals) {
        this.services = services;
        this.journals = journals;
        kept = ExploreAim.in(services.stateDir());
    }

    /** The runs of the bot open in {@code services}; with none open, there is no journal. */
    static ExploreRuns of(StudioServices services) {
        Path project = services.projectDir();
        return new ExploreRuns(services, () -> project == null ? Optional.empty() : Journal.latest(project));
    }

    /** What the last run was asked to map, for the field to open on; empty for the whole map. */
    String lastAsked() {
        return kept.read();
    }

    /**
     * Starts <em>Keep exploring</em> toward {@code whatToMap}, in plain words, kept for the next time a page opens;
     * blank, it maps everything. While another run goes nothing starts, and the status line says so.
     */
    void start(String whatToMap) {
        entry(SdkRuns.KEEP_EXPLORING).ifPresent(entry -> {
            if (!kept.keep(whatToMap)) {
                services.status("What to map could not be kept for next time: the run starts all the same.");
            }
            services.runs().start(entry, ExploreAim.arguments(whatToMap));
        });
    }

    /** Starts a single pass over the map. */
    void startPass() {
        entry(SdkRuns.EXPLORE_MAP).ifPresent(entry -> services.runs().start(entry));
    }

    /** The run entry called {@code title}; empty while another run goes, which the status line then says. */
    private Optional<RunEntry> entry(String title) {
        if (services.runs().isRunning()) {
            services.status("A run is going: stop it first.");
            return Optional.empty();
        }
        return new SdkRuns().runs().stream().filter(run -> run.title().equals(title)).findFirst();
    }

    /** Stops the run going. */
    void stop() {
        services.runs().stop();
    }

    /** Whether any run of the bot goes, its own or an explore run. */
    boolean running() {
        return services.runs().isRunning();
    }

    /**
     * Whether {@code read}'s run is the one the host runs now. The journal says a run goes until it writes its end,
     * which a killed run never does; and a bot's own run started after it is not it: its process began later.
     */
    boolean live(JournalView read) {
        if (!read.running() || !running()) return false;
        OptionalLong pid = services.runs().pid();
        Optional<Instant> started = pid.isEmpty() ? Optional.empty()
                : ProcessHandle.of(pid.getAsLong()).flatMap(process -> process.info().startInstant());
        // A second's slack: a process's start is kept to the clock tick.
        return started.isEmpty() || read.playingSince() >= started.get().toEpochMilli() - 1_000;
    }

    /** The latest run's journal; empty when the bot never explored. Off the FX thread. */
    Optional<Journal> journal() {
        return journals.get();
    }

    /**
     * {@code journal} read: again only when its files changed, and then only the lines added since (a run of hours
     * writes thousands); a newer run's journal is read from its start. Off the FX thread, one read at a time.
     */
    JournalView read(Journal journal) {
        String stamp = journal.folder() + " " + stamp(journal);
        JournalView read = lastRead.view();
        if (read == null || !stamp.equals(lastRead.stamp())) {
            if (reader == null || !reader.journal().folder().equals(journal.folder())) {
                reader = new JournalView.Reader(journal);
            }
            read = reader.view();
        }
        lastRead = new Read(stamp, read);
        return read;
    }

    /** The journal's files as their sizes and last changes: equal while neither was written. */
    private static String stamp(Journal journal) {
        StringBuilder stamp = new StringBuilder();
        for (String name : List.of(Journal.EVENTS, Journal.QUEUE)) {
            Path file = journal.folder().resolve(name);
            try {
                stamp.append(Files.size(file)).append('@').append(Files.getLastModifiedTime(file).toMillis());
            } catch (IOException missing) {
                stamp.append('-');
            }
            stamp.append(' ');
        }
        return stamp.toString();
    }
}
