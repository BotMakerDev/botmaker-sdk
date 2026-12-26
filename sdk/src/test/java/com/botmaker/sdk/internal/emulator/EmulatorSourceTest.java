// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.FakeAdb;
import com.botmaker.shared.emulator.PlatformId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The one connection an instance's sources share, counted over fake devices. */
class EmulatorSourceTest {

    private static final EmulatorInstance INSTANCE =
            new EmulatorInstance(PlatformId.LDPLAYER, "LDPlayer", "127.0.0.1", 5555);

    private final List<FakeAdb> opened = new ArrayList<>();
    private final Supplier<Emulator> opens = () -> {
        FakeAdb adb = new FakeAdb("");
        adb.up = true;
        opened.add(adb);
        return new Emulator(adb.device(), INSTANCE);
    };

    private long open() {
        return opened.stream().filter(adb -> adb.closed.get() == 0).count();
    }

    @Test
    void theSourcesOfOneInstanceShareItsConnection() {
        assertSame(new EmulatorSource("shared one").connection(), new EmulatorSource(" shared one ").connection());
        assertNotSame(new EmulatorSource("shared one").connection(), new EmulatorSource("another").connection());

        EmulatorSource.Connection connection = new EmulatorSource.Connection();
        assertSame(connection.reach(opens), connection.reach(opens));
        assertEquals(1, opened.size());
    }

    @Test
    void aDroppedConnectionIsClosedOnceReplaced() {
        EmulatorSource.Connection connection = new EmulatorSource.Connection();
        Emulator first = connection.reach(opens);
        opened.getFirst().up = false;

        assertNotSame(first, connection.reach(opens));

        assertEquals(2, opened.size());
        assertEquals(1, opened.getFirst().closed.get());
        assertEquals(1, open(), "one connection is open");
    }

    /** The instance went down: its old connection is closed, and nothing is kept to answer for it. */
    @Test
    void anInstanceThatIsDownKeepsNoConnection() {
        EmulatorSource.Connection connection = new EmulatorSource.Connection();
        connection.reach(opens);
        opened.getFirst().up = false;

        assertNull(connection.reach(() -> null));

        assertNull(connection.last());
        assertEquals(0, open());
    }

    /** One slow answer is no drop: the connection others may be reading through is asked again before it is closed. */
    @Test
    void aConnectionThatAnswersTheSecondTimeIsKept() {
        EmulatorSource.Connection connection = new EmulatorSource.Connection();
        Emulator first = connection.reach(opens);
        opened.getFirst().slow.set(1);

        assertSame(first, connection.reach(opens));

        assertEquals(0, opened.getFirst().closed.get());
    }

    /** An instance now at another address is reached there: what answers at the old one may be another instance. */
    @Test
    void anInstanceThatMovedIsReachedWhereItIsNow() {
        EmulatorSource.Connection connection = new EmulatorSource.Connection();
        Emulator first = connection.reach(opens);

        connection.only(INSTANCE.endpoint());
        assertSame(first, connection.last());

        connection.only("127.0.0.1:5557");
        assertNull(connection.last());
        assertEquals(1, opened.getFirst().closed.get());
    }

    @Test
    void twoCapturesAtOnceOpenOneConnection() throws Exception {
        EmulatorSource.Connection connection = new EmulatorSource.Connection();
        CountDownLatch opening = new CountDownLatch(1);
        CountDownLatch go = new CountDownLatch(1);
        Supplier<Emulator> slow = () -> {
            opening.countDown();
            try {
                go.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            synchronized (opened) {
                return opens.get();
            }
        };
        try (ExecutorService both = Executors.newFixedThreadPool(2)) {
            Future<Emulator> one = both.submit(() -> connection.reach(slow));
            opening.await();
            Future<Emulator> other = both.submit(() -> connection.reach(slow));
            Thread.sleep(50);
            go.countDown();
            assertSame(one.get(), other.get());
        }
        assertEquals(1, opened.size());
    }

    /** What brings the app or the home screen in front changes the picture, so the stream's next frame is waited for. */
    @Test
    void anAppBroughtInFrontIsAnInputToTheStream() {
        List<Consumer<Emulator>> verbs = List.of(Emulator::home,
                emulator -> emulator.startApp("com.game"), emulator -> emulator.bringToFront("com.game", null));
        for (int i = 0; i < verbs.size(); i++) {
            Emulator emulator = opens.get();
            try {
                verbs.get(i).accept(emulator);
            } catch (RuntimeException refused) {
                // the fake device has no held shell
            }
            assertTrue(emulator.inputAt > 0, "verb " + i);
        }
    }
}
