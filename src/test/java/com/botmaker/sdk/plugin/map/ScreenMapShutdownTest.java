// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenMapShutdownTest {

    /** Runs in the forked JVM: the plugin closing in a shutdown hook is the first to touch {@code ScreenMap}. */
    public static final class Closing {
        public static void main(String[] args) {
            Runtime.getRuntime().addShutdownHook(new Thread(ScreenMap::letGoAll));
        }
    }

    @Test
    void lettingGoNeverUsedMapsInAShutdownHookIsQuiet() throws IOException, InterruptedException {
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Process fork = new ProcessBuilder(java.toString(), "-Djava.awt.headless=true",
                "--enable-native-access=ALL-UNNAMED", "-cp",
                System.getProperty("java.class.path"), Closing.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(fork.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(fork.waitFor(60, TimeUnit.SECONDS), "the fork ends");
        assertEquals(0, fork.exitValue(), out);
        assertFalse(out.contains("Shutdown in progress"), out);
        assertFalse(out.contains("Exception"), out);
    }
}
