// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.window;

import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.emulator.config.InstanceKey;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Running tab's reader: its connections are its own, whatever else reads the same instances. */
class RunningReaderTest {

    private static final InstanceKey FIRST = new InstanceKey(PlatformId.LDPLAYER, "LDPlayer");
    private static final InstanceKey SECOND = new InstanceKey(PlatformId.LDPLAYER, "LDPlayer-1");

    private static final class Connection implements AutoCloseable {
        final CountDownLatch closed = new CountDownLatch(1);
        volatile String closedOn = "";
        volatile boolean alive = true;

        @Override
        public void close() {
            closedOn = Thread.currentThread().getName() + Thread.currentThread().threadId();
            closed.countDown();
        }

        boolean open() {
            return closed.getCount() == 1;
        }
    }

    private static Connection connection(RunningReader<Connection> reader, InstanceKey key) {
        return reader.connection(key, each -> each.alive, Connection::new);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS), "waited too long");
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void hiddenAndShownAgainDuringASlowReadTheNextReaderHasItsOwnConnection() {
        CountDownLatch reading = new CountDownLatch(1);
        CountDownLatch answers = new CountDownLatch(1);
        List<Connection> opened = new CopyOnWriteArrayList<>();
        List<String> threads = new CopyOnWriteArrayList<>();
        RunningReader<Connection> slow = new RunningReader<>(60_000, reader -> {
            threads.add(Thread.currentThread().getName() + Thread.currentThread().threadId());
            opened.add(connection(reader, FIRST));
            reading.countDown();
            await(answers);
        });
        await(reading);
        slow.end();
        assertTrue(slow.ended());

        CountDownLatch read = new CountDownLatch(1);
        RunningReader<Connection> next = new RunningReader<>(60_000, reader -> {
            opened.add(connection(reader, FIRST));
            read.countDown();
        });
        try {
            await(read);
            Connection old = opened.getFirst();
            Connection now = opened.getLast();
            assertNotSame(old, now);
            assertTrue(old.open(), "still being read from");

            answers.countDown();
            await(old.closed);
            assertEquals(threads.getFirst(), old.closedOn, "its own reader closes it");
            assertTrue(now.open());
        } finally {
            answers.countDown();
            next.end();
        }
        await(opened.getLast().closed);
    }

    @Test
    void aConnectionIsKeptFromPassToPassWhileItIsAliveAndItsInstanceRuns() {
        CountDownLatch done = new CountDownLatch(1);
        List<Throwable> failed = new CopyOnWriteArrayList<>();
        RunningReader<Connection> only = new RunningReader<>(60_000, reader -> {
            try {
                Connection first = connection(reader, FIRST);
                Connection second = connection(reader, SECOND);
                assertSame(first, connection(reader, FIRST));
                reader.keepOnly(Set.of(FIRST));
                assertFalse(second.open());
                assertTrue(first.open());
                first.alive = false;
                assertNotSame(first, connection(reader, FIRST));
                assertFalse(first.open());
            } catch (Throwable e) {
                failed.add(e);
            } finally {
                done.countDown();
            }
        });
        await(done);
        only.end();
        assertEquals(List.of(), failed);
    }

    @Test
    void aPassThatThrowsDoesNotEndTheReadings() {
        CountDownLatch passes = new CountDownLatch(2);
        RunningReader<Connection> only = new RunningReader<>(1, reader -> {
            passes.countDown();
            throw new IllegalStateException("one pass");
        });
        await(passes);
        only.end();
    }
}
