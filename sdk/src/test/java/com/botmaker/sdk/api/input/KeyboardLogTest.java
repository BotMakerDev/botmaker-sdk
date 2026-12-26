// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.input;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.internal.capture.core.RecordingNativeController;
import com.botmaker.sdk.internal.trace.RecordingChannel;
import com.botmaker.shared.capture.NativeControllerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The run's log says how much {@link Keyboard} typed on the desktop, never the text. */
class KeyboardLogTest {

    private static final String TEXT = "Hello there";

    private final RecordingNativeController desktop = new RecordingNativeController();
    private RecordingChannel log;

    @BeforeEach
    void setUp() {
        NativeControllerFactory.setForTesting(desktop);
        log = RecordingChannel.start(true);
    }

    @AfterEach
    void tearDown() {
        RecordingChannel.stop();
        Source.set(null);
        NativeControllerFactory.setForTesting(null);
    }

    @Test
    void textIsLoggedAsACount() {
        Source.set(CaptureSource.desktop());

        Keyboard.type(TEXT);
        Keyboard.type(CaptureSource.desktop(), TEXT);

        assertEquals(List.of("typeText(" + TEXT + ")", "typeText(" + TEXT + ")"), desktop.events);
        assertEquals(2, log.lines.stream().filter(line -> line.text().contains("type 11 characters")).count(),
                log.lines::toString);
        assertTrue(log.lines.stream().noneMatch(line -> line.toString().contains(TEXT)), log.lines::toString);
    }
}
