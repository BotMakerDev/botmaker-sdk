// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.capture;

import com.botmaker.sdk.internal.capture.core.RecordingNativeController;
import com.botmaker.shared.capture.GenericWindow;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a window source says of a window whose pixels cannot be read. */
class NamedWindowTest {

    /** A desktop whose one window is minimized: listed only when the hidden ones are asked for. */
    private static final class Minimized extends RecordingNativeController {
        private final GenericWindow game =
                new GenericWindow(1L, "Balatro", new Rectangle(0, 0, 1280, 720), 0, "steam_app_2379780");

        @Override
        public List<GenericWindow> getAllWindows() {
            return List.of();
        }

        @Override
        public List<GenericWindow> getAllWindows(boolean includeMinimized) {
            return includeMinimized ? List.of(game) : getAllWindows();
        }
    }

    @Test
    void aMinimizedWindowIsStillListed() {
        assertTrue(new NamedWindow("steam_app_2379780", "").isListed(new Minimized()));
        assertFalse(new NamedWindow("steam_app_440", "").isListed(new Minimized()), "another game's");
    }
}
