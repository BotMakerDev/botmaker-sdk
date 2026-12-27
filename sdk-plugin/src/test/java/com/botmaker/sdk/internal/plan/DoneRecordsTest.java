// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.plugin.api.managed.RunHostValues;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Do;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DoneRecordsTest {

    private static final Instant NOON = Instant.parse("2026-11-06T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOON, ZoneOffset.UTC);
    private static final String GAME = "emulator-app:com.example.game";

    @AfterEach
    void unserve() {
        RunHostValues.serve(null);
    }

    @Test
    void keepsAndReads(@TempDir Path dir) {
        DoneRecords records = DoneStores.at(dir, CLOCK);

        records.done(DoneRecords.key("MARKET", "claim"), true);
        records.done(DoneRecords.key("ARENA", "fight"), false);
        records.done(DoneRecords.key("ARENA", "fight"), false);

        assertEquals(new DoneRecords.Done(NOON, false, 2), records.last("ARENA.fight").orElseThrow(), "counted in a row");
        DoneRecords again = DoneStores.at(dir, CLOCK);
        assertEquals(new DoneRecords.Done(NOON, true, 0), again.last("MARKET.claim").orElseThrow());
        assertEquals(Optional.empty(), again.last("ARENA.fight"),
                "the next run tries it afresh, waiting for no retry");

        records.done("ARENA.fight", true);
        assertEquals(0, DoneStores.at(dir, CLOCK).last("ARENA.fight").orElseThrow().fails(), "a hold ends the count");
    }

    @Test
    void aPressIsKeptWithWhatItsCheckSays(@TempDir Path dir) {
        DoneRecords records = DoneStores.at(dir, CLOCK);
        Do plain = Do.press(click("claim"));

        records.pressed("A.plain", plain, true);
        records.pressed("A.lost", plain, false);
        records.pressed("A.no", plain.checks(() -> Answer.NO), true);
        records.pressed("A.unknown", plain.checks(() -> Answer.UNKNOWN), false);

        assertTrue(records.last("A.plain").orElseThrow().held());
        assertFalse(records.last("A.lost").orElseThrow().held(), "it led elsewhere than the map says");
        assertFalse(records.last("A.no").orElseThrow().held());
        assertTrue(records.last("A.unknown").orElseThrow().held(), "a check says more than where the game went");
    }

    @Test
    void anInstanceReadsOnlyItsOwnRowsOfItsGame() {
        HostDone kept = HostDone.of(
                new HostDone.Row("ld/1", GAME, "HOME.claim", NOON.toString(), true, 0),
                new HostDone.Row("ld/2", GAME, "HOME.claim", NOON.minusSeconds(60).toString(), false, 3),
                new HostDone.Row("ld/1", "steam:570", "HOME.claim", NOON.toString(), false, 1),
                new HostDone.Row("ld/1", GAME, "HOME.fight", "yesterday", true, 0));

        DoneRecords one = DoneRecords.shown(kept, on("ld/1"), CLOCK);

        assertEquals(new DoneRecords.Done(NOON, true, 0), one.last("HOME.claim").orElseThrow());
        assertTrue(one.last("HOME.fight").isEmpty(), "a time that does not read is no record");
        assertEquals(3, DoneRecords.shown(kept, on("ld/2"), CLOCK).last("HOME.claim").orElseThrow().fails());
    }

    @Test
    void twoRunsOnTwoInstancesKeepEachOthersRows() {
        Kept service = new Kept();
        RunHostValues.serve(service);
        DoneRecords first = new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK);
        DoneRecords second = new DoneRecords(new DoneRecords.HostStore(on("ld/2")), CLOCK);

        first.done("HOME.claim", true);
        second.done("HOME.claim", false);
        first.done("ARENA.fight", true);

        assertEquals(3, service.value.list().size(), "neither run's write took the other's rows");
        assertEquals(Map.of("HOME.claim", new DoneRecords.Done(NOON, false, 1)),
                DoneRecords.known(service.value, on("ld/2")).done());
        DoneRecords again = new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK);
        assertTrue(again.last("ARENA.fight").orElseThrow().held(), "the next run on the instance reads it");
    }

    /** Two runs live at once on one instance and game: what each did since the other started is kept (audit A2). */
    @Test
    void twoRunsLiveOnOneKeyKeepEachOthersRows() {
        Kept service = new Kept();
        RunHostValues.serve(service);
        DoneRecords first = new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK);
        DoneRecords second = new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK);

        first.done("HOME.claim", true);
        second.done("ARENA.fight", true);

        assertEquals(Map.of("HOME.claim", new DoneRecords.Done(NOON, true, 0),
                        "ARENA.fight", new DoneRecords.Done(NOON, true, 0)),
                DoneRecords.known(service.value, on("ld/1")).done());
    }

    /** A run on a second account has its own daily to do, though the first account's did its own there (audit A2). */
    @Test
    void aSecondAccountsRunHasItsOwnDailies() {
        Kept service = new Kept();
        RunHostValues.serve(service);
        run("a", "ld/1").done("HOME.claim", true);

        assertEquals(Optional.empty(), run("b", "ld/1").last("HOME.claim"), "the other account never claimed");
        assertTrue(run("a", "ld/2").last("HOME.claim").isPresent(), "an account's records follow it to another instance");
        assertEquals(Optional.empty(), new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK).last("HOME.claim"),
                "a run told no account reads the instance's");
    }

    /** What an instance kept before counts for each of its accounts, until the user says one did not do it. */
    @Test
    void anOldRecordCountsForEveryAccountUntilItHasItsOwn() {
        HostDone.Row old = new HostDone.Row("ld/1", GAME, "HOME.claim", NOON.minusSeconds(60).toString(), true, 0);
        Kept service = new Kept();
        service.value = HostDone.of(old);
        RunHostValues.serve(service);

        for (String account : List.of("a", "b")) {
            assertTrue(run(account, "ld/1").last("HOME.claim").orElseThrow().held(), account);
            assertTrue(run(account, "ld/1").beforeAccounts("HOME.claim"), account);
        }
        assertEquals(Optional.empty(), run("a", "ld/2").last("HOME.claim"), "another instance's says nothing here");

        service.value = DoneRecords.notDone(service.value, as("a", "ld/1"), "HOME.claim");

        assertEquals(Optional.empty(), run("a", "ld/1").last("HOME.claim"));
        assertFalse(run("a", "ld/1").beforeAccounts("HOME.claim"));
        assertTrue(run("b", "ld/1").last("HOME.claim").isPresent(), "only the one the user named");

        DoneRecords doing = run("a", "ld/1");
        doing.done("HOME.claim", true);

        assertEquals(NOON, run("a", "ld/1").last("HOME.claim").orElseThrow().at());
        assertEquals(2, service.value.list().size(), "one row for it, and the instance's: " + service.value);
        assertTrue(service.value.list().contains(old), service.value.toString());
    }

    @Test
    void doingItEndsWhatWasBeforeAccounts() {
        Kept service = new Kept();
        service.value = HostDone.of(new HostDone.Row("ld/1", GAME, "HOME.claim", NOON.toString(), true, 0));
        RunHostValues.serve(service);
        DoneRecords records = run("a", "ld/1");

        records.done("HOME.claim", true);

        assertFalse(records.beforeAccounts("HOME.claim"));
        assertFalse(run("a", "ld/1").beforeAccounts("HOME.claim"));
    }

    /** A row this version cannot time stays as it is, until its action is done again. */
    @Test
    void aRowWhoseTimeDoesNotReadIsKeptUntilItsActionIsDone() {
        HostDone.Row unread = new HostDone.Row("ld/1", GAME, "HOME.fight", "yesterday", true, 0);
        Kept service = new Kept();
        service.value = HostDone.of(unread);
        RunHostValues.serve(service);
        DoneRecords records = new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK);

        records.done("HOME.claim", true);

        assertEquals(2, service.value.list().size(), service.value.toString());
        assertTrue(service.value.list().contains(unread), service.value.toString());

        records.done("HOME.fight", true);

        assertEquals(2, service.value.list().size(), "one row an action: " + service.value);
        assertFalse(service.value.list().contains(unread), service.value.toString());
    }

    /** The fails an earlier run counted give nothing up in the next one; Studio still shows them. */
    @Test
    void aRunStartsEveryActionsTriesAfresh() {
        Kept service = new Kept();
        RunHostValues.serve(service);
        DoneRecords first = new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK);
        first.done("REMOVE.removeIt", false);
        first.done("REMOVE.removeIt", false);
        assertEquals(2, first.last("REMOVE.removeIt").orElseThrow().fails(), "counted within the run");

        DoneRecords next = new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK);
        assertEquals(Optional.empty(), next.last("REMOVE.removeIt"), "an earlier run's failure holds nothing back");
        next.done("HOME.claim", true);
        assertEquals(2, DoneRecords.shown(service.value, on("ld/1"), CLOCK).last("REMOVE.removeIt").orElseThrow()
                .fails());
    }

    @Test
    void withNoHostARunKeepsItsOwnMemory() {
        DoneRecords records = new DoneRecords(new DoneRecords.HostStore(on("ld/1")), CLOCK);

        records.done("MARKET.claim", true);

        assertTrue(records.last("MARKET.claim").isPresent(), "the run keeps its own memory of it");
    }

    @Test
    void theStudioReadingWritesNothing() {
        DoneRecords shown = DoneRecords.shown(null, on(""), CLOCK);
        shown.done("A.a", true);
        assertEquals(Optional.of(new DoneRecords.Done(NOON, true, 0)), shown.last("A.a"));
    }

    /** What a run told no account reads on {@code instance}. */
    private static DoneKey on(String instance) {
        return new DoneKey("", instance, GAME);
    }

    private static DoneKey as(String account, String instance) {
        return new DoneKey(DoneKey.account(Optional.of(account)), instance, GAME);
    }

    /** A new run's records, played as {@code account} on {@code instance}. */
    private static DoneRecords run(String account, String instance) {
        return new DoneRecords(new DoneRecords.HostStore(as(account, instance)), CLOCK);
    }

    /** A host keeping one value in memory, as the run's agent would in a folder. */
    private static final class Kept implements RunHostValues.Service {
        HostDone value = HostDone.none();

        @Override
        public <T> Optional<T> read(Class<?> caller, ManagedValue<T> value) {
            return Optional.of(value.cast(this.value));
        }

        @Override
        public synchronized <T> Optional<String> update(Class<?> caller, ManagedValue<T> value, UnaryOperator<T> change) {
            this.value = (HostDone) change.apply(value.cast(this.value));
            return Optional.empty();
        }
    }
}
