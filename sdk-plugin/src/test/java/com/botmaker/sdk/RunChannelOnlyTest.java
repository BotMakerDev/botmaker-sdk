// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The bot half reaches its host through the contract's run channel only (spec {@code
 * docs/superpowers/specs/2026-11-03-run-reports-design.md} §7): no class under {@code api} or {@code internal} names
 * shared's log, run files or telemetry wire.
 */
class RunChannelOnlyTest {

    /** The library's sources and this module's: both hold {@code api} and {@code internal} classes since the split. */
    private static final List<Path> ROOTS =
            List.of(Path.of("../sdk/src/main/java/com/botmaker/sdk"), Path.of("src/main/java/com/botmaker/sdk"));

    private static final List<String> FORBIDDEN =
            List.of("com.botmaker.shared.Diag", "com.botmaker.shared.runlog", "com.botmaker.shared.ipc");

    @Test
    void theBotHalfNamesNoneOfSharedsRunPlumbing() throws IOException {
        List<String> found = new ArrayList<>();
        for (Path root : ROOTS) {
            for (String half : List.of("api", "internal")) {
                if (!Files.isDirectory(root.resolve(half))) continue;
                try (Stream<Path> files = Files.walk(root.resolve(half))) {
                    files.filter(f -> f.toString().endsWith(".java")).forEach(f -> {
                        try {
                            String text = Files.readString(f);
                            FORBIDDEN.stream().filter(text::contains).forEach(name -> found.add(f + ": " + name));
                        } catch (IOException unreadable) {
                            found.add(f + ": unreadable");
                        }
                    });
                }
            }
        }
        assertEquals(List.of(), found);
    }
}
