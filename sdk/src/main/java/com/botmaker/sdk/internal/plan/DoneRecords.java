// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.screens.Conditions;
import com.botmaker.sdk.internal.trace.SdkRun;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * When each {@code Do} was last done and whether its check held, keyed {@code <Screen constant>.<field>}: what runs
 * learned of a game, kept in the SDK's values of this PC ({@code SdkRunValues.DONE}, 2026-11-15), one set per account
 * and game ({@link DoneKey}), so every bot that plays a game as an account reads the same dailies, and two accounts
 * never mix theirs. A run told no account keeps an instance's. What an instance kept counts for every account played on
 * it until that account did the action itself, or its user said it did not ({@link #notDone}; 2026-12-27, the user's
 * call). Never in a bot, versioned or published. Nothing kept is no record yet, and a value that cannot be written
 * leaves the run's own memory of it: neither ends a run.
 */
public final class DoneRecords {

    /**
     * An action's last time.
     *
     * @param at    when it was done
     * @param held  whether its check held
     * @param fails how many times in a row it has not, up to this one
     */
    public record Done(Instant at, boolean held, int fails) {}

    /**
     * What is kept for a run.
     *
     * @param done   each action's last time
     * @param before the actions of {@code done} an instance's row tells, written by a run told no account, which the
     *               account has none of its own for
     */
    public record Known(Map<String, Done> done, Set<String> before) {
        public Known {
            done = Map.copyOf(done);
            before = Set.copyOf(before);
        }
    }

    /** Where records are kept: read once, then each change written alone, over what other runs wrote since. */
    public interface Store {
        Known read();

        void write(String key, Done done);
    }

    private static final class Run {
        // Read on a run's first walk, after the bot's parameters put its capture on its instance; only a Do done
        // writes it. Timed in the game server's zone, which a reset with none of its own is read in.
        static final DoneRecords RECORDS = new DoneRecords(
                new HostStore(DoneKey.run()), new GameClock());
    }

    /**
     * The system clock in the game server's zone as the bot's parameters say it now ({@link InstalledGame#gameZone}),
     * read on each use: records made before the parameters were installed, or kept across a second run in one JVM,
     * still read the zone that run set.
     */
    private static final class GameClock extends Clock {
        @Override
        public ZoneId getZone() {
            return InstalledGame.gameZone();
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.system(zone);
        }

        @Override
        public Instant instant() {
            return Instant.now();
        }
    }

    private final Store store;
    private final Clock clock;
    private final Map<String, Done> done;
    /**
     * Actions an earlier run counted fails of that this run has not done yet: read as never done when that run's last
     * try failed, else as no fails; kept as stored.
     */
    private final Set<String> untried = new HashSet<>();
    /** {@link Known#before}, less what was done since. */
    private final Set<String> before;
    /** What is being done now, which a walk under it leaves alone. */
    private final Set<Do> doing = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * A run's records: those {@code store} keeps, each new one timed by {@code clock}. A run starts every action's
     * tries afresh (2026-12-07, the user's call): the fails an earlier run counted give nothing up in this one, so an
     * action without a cadence that failed once too often (a map since fixed) is tried again by the next run.
     */
    public DoneRecords(Store store, Clock clock) {
        this(store, clock, true);
    }

    private DoneRecords(Store store, Clock clock, boolean freshTries) {
        this.store = store;
        this.clock = clock;
        Known known = store == null ? new Known(Map.of(), Set.of()) : store.read();
        this.done = new HashMap<>(known.done());
        this.before = new HashSet<>(known.before());
        if (freshTries) done.forEach((key, d) -> {
            if (d.fails() > 0) untried.add(key);
        });
    }

    /** Records {@code store} keeps, read on within the run that wrote them: its fails and retries still count. */
    static DoneRecords sameRun(Store store, Clock clock) {
        return new DoneRecords(store, clock, false);
    }

    /** The running bot's. */
    public static DoneRecords run() {
        return Run.RECORDS;
    }

    /** {@code whose} records in {@code kept}, as Studio reads them; written nowhere. */
    public static DoneRecords shown(HostDone kept, DoneKey whose, Clock clock) {
        Known read = known(kept, whose);
        return new DoneRecords(new Store() {
            @Override
            public Known read() {
                return read;
            }

            @Override
            public void write(String key, Done done) {
                // Studio shows them; only a run records.
            }
        }, clock, false);
    }

    /** No records, kept nowhere: what a check that only reads the map plans with. */
    public static DoneRecords none() {
        return new DoneRecords(null, Clock.systemDefaultZone());
    }

    /** The key of the action {@code field} of the screen {@code constant}. */
    public static String key(String constant, String field) {
        return constant + "." + field;
    }

    /** {@code key}'s last time; empty when it was never done. */
    public synchronized Optional<Done> last(String key) {
        Done d = done.get(key);
        // An earlier run's failure holds nothing back in this one: no wait for its retry (a map fixed in between is
        // tried at once, 2026-12-11), and a success it had still counts its cadence.
        if (d != null && untried.contains(key)) return d.held() ? Optional.of(new Done(d.at(), true, 0)) : Optional.empty();
        return Optional.ofNullable(d);
    }

    /**
     * Whether {@link #last} of {@code key} is from before accounts were told apart: an instance's row, which counts for
     * the account though another may have done it.
     */
    public synchronized boolean beforeAccounts(String key) {
        return before.contains(key);
    }

    /** Records {@code key} done now, its check having {@code held} or not, and keeps it. */
    public void done(String key, boolean held) {
        done(key, held, clock.instant());
    }

    /** Records {@code key} done {@code at}, its check having {@code held} or not, and keeps it. */
    public synchronized void done(String key, boolean held, Instant at) {
        int fails = held ? 0 : last(key).map(Done::fails).orElse(0) + 1;
        Done now = new Done(at, held, fails);
        done.put(key, now);
        untried.remove(key);
        before.remove(key);
        if (store != null) store.write(key, now);
    }

    /**
     * Records {@code key}, the field holding {@code action}, pressed: it held when its check does not say no; with no
     * check, when the game went {@code asTheMapSays}.
     */
    public void pressed(String key, Do action, boolean asTheMapSays) {
        pressed(key, action, asTheMapSays, clock.instant());
    }

    /** {@link #pressed(String, Do, boolean)}, the press made {@code at}: one proven after it is timed by the press. */
    public void pressed(String key, Do action, boolean asTheMapSays, Instant at) {
        done(key, action.checks() == null ? asTheMapSays : Conditions.holds(action.checks()), at);
    }

    /** Takes {@code action} as being done now, this very value; false when it is already. */
    public synchronized boolean start(Do action) {
        return doing.add(action);
    }

    /** {@code action} is no more being done. */
    public synchronized void finish(Do action) {
        doing.remove(action);
    }

    /** The clock these records are timed by, whose zone a time of day is read in. */
    public Clock clock() {
        return clock;
    }

    /**
     * What {@code kept} says for {@code whose}: its own rows, then, for an account, the instance's for the actions it has
     * no row of. A row whose time does not read is no record, as if never done, yet it is the account's own.
     */
    static Known known(HostDone kept, DoneKey whose) {
        Map<String, Done> read = new HashMap<>();
        Set<String> before = new HashSet<>();
        if (kept == null) return new Known(read, before);
        Set<String> own = new HashSet<>();
        for (HostDone.Row row : kept.list()) {
            if (!row.of(whose.whose(), whose.game()) || row.action().isEmpty()) continue;
            own.add(row.action());
            at(row).ifPresent(at -> read.put(row.action(), new Done(at, row.held(), row.fails())));
        }
        if (whose.account().isEmpty()) return new Known(read, before);
        for (HostDone.Row row : kept.list()) {
            if (!row.of(whose.instance(), whose.game()) || row.action().isEmpty() || own.contains(row.action())) continue;
            at(row).ifPresent(at -> {
                read.put(row.action(), new Done(at, row.held(), row.fails()));
                before.add(row.action());
            });
        }
        return new Known(read, before);
    }

    /** When {@code row} was written; empty for a time this version does not read. */
    private static Optional<Instant> at(HostDone.Row row) {
        try {
            return Optional.of(Instant.parse(row.at()));
        } catch (DateTimeException unreadable) {
            return Optional.empty();
        }
    }

    /** {@code kept} with {@code action} last done by {@code whose} as {@code done}; every other row as it was. */
    static HostDone with(HostDone kept, DoneKey whose, String action, Done done) {
        return with(kept, new HostDone.Row(whose.whose(), whose.game(), action, done.at().toString(), done.held(),
                done.fails()));
    }

    /**
     * {@code kept} with {@code action} never done by {@code whose}, an account an instance's older row counted for: the
     * instance's row stays, for the others.
     */
    public static HostDone notDone(HostDone kept, DoneKey whose, String action) {
        return with(kept, HostDone.Row.notDone(whose.whose(), whose.game(), action));
    }

    private static HostDone with(HostDone kept, HostDone.Row now) {
        List<HostDone.Row> rows = new ArrayList<>();
        if (kept != null) {
            kept.list().stream().filter(row -> !row.of(now.whose(), now.game()) || !row.action().equals(now.action()))
                    .forEach(rows::add);
        }
        rows.add(now);
        return new HostDone(rows);
    }

    /**
     * A run's records, in the SDK's values of this PC ({@code RunHost.done()}): read whole, and each write puts back
     * only the row that changed, over what another run may have written since.
     */
    static final class HostStore implements Store {

        private final DoneKey whose;
        /** Whether a refused write was said already, so a run says it once. */
        private final AtomicBoolean said = new AtomicBoolean();

        HostStore(DoneKey whose) {
            this.whose = whose;
        }

        @Override
        public Known read() {
            return known(SdkRun.channel().done().read().orElse(null), whose);
        }

        @Override
        public synchronized void write(String key, Done done) {
            SdkRun.channel().done().update(kept -> with(kept, whose, key, done)).ifPresent(why -> {
                if (!said.getAndSet(true)) System.err.println("What this run did is not kept on this PC: " + why);
            });
        }
    }
}
