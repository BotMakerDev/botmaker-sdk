// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.internal.host.RunLine;
import com.botmaker.sdk.internal.trace.RecordingChannel;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.FakeAdb;
import com.botmaker.shared.emulator.PlatformId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The run's log says how much was typed on an emulator, never the text, a refused one's characters included. */
class EmulatorTextLogTest {

    private final FakeAdb adb = new FakeAdb("");
    private final Emulator emulator = new Emulator(adb.device(),
            new EmulatorInstance(PlatformId.LDPLAYER, "LDPlayer", "127.0.0.1", 5555));
    private RecordingChannel log;

    @BeforeEach
    void start() {
        log = RecordingChannel.start(true);
    }

    @AfterEach
    void stop() {
        RecordingChannel.stop();
    }

    @Test
    void textIsLoggedAsACount() {
        for (String text : List.of("Hello", "me@example.com", "x")) {
            // The fake has no shell to type through: the text got as far as the device, and its failure names no text.
            String failed = assertThrows(RuntimeException.class, () -> adb.during(() -> emulator.text(text))).getMessage();
            assertEquals("input text failed on 127.0.0.1:5555", failed);
        }

        assertEquals(List.of("input text (5 characters)", "input text (14 characters)", "input text (1 characters)"),
                adb.sent);
        assertEquals(List.of("type 5 characters", "type 14 characters", "type 1 character"), logged());
    }

    @Test
    void aTextAndroidCannotTypeIsRefusedWithACount() {
        String message = assertThrows(IllegalArgumentException.class, () -> emulator.text("été 😀")).getMessage();

        assertEquals("Android's text input cannot type 3 of this text's 5 characters: it types plain letters, digits "
                + "and signs (ASCII) only.", message);
        assertEquals(List.of(), adb.sent);
        assertTrue(logged().stream().noneMatch(line -> line.contains("é")), logged()::toString);
    }

    @Test
    void noTextTypesNothing() {
        emulator.text("");
        emulator.text(null);

        assertEquals(List.of(), adb.sent);
    }

    private List<String> logged() {
        return log.lines.stream().map(RunLine::text).toList();
    }
}
