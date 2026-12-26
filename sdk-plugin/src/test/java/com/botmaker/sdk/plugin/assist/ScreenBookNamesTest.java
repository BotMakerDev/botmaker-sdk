// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.internal.screens.ScreenClassNames;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenBookNamesTest {

    private final ScreenGraph empty = ScreenGraph.of(Map.of());

    @Test
    void aScreenCalledScreenIsNotTheClassItExtends() {
        assertEquals("PAGE", ScreenBook.constantFor(empty, "Screen"));
        assertEquals("PAGE", ScreenBook.constantFor(empty, "screen"));
    }

    @Test
    void aNameNoConstantCanBeFallsBackToAClassThatIsNotTheBase() {
        // "123": no letter, so no constant: the fallback used to be SCREEN, the class Screen.
        assertEquals("PAGE", ScreenBook.constantFor(empty, "123"));
    }

    @Test
    void aNameTheScreensFileImportsKeepsASuffix() {
        assertEquals("MARK_SCREEN", ScreenBook.constantFor(empty, "Mark"));
        assertEquals("GUILD_HALL", ScreenBook.constantFor(empty, "Guild hall"));
    }

    /** The sample bot's Screens, as Studio writes one: a screen named as what it imports, or as a file beside it. */
    @Test
    void noNameTheSampleBotsScreensUseIsLeftToAScreen() throws Exception {
        Path screens;
        try (Stream<Path> files = Files.walk(Path.of(getClass().getResource("/samplebot").toURI()))) {
            screens = files.filter(f -> f.endsWith("Screens.java")).findFirst().orElseThrow();
        }
        // The bot's own classes (samplebot.Login) differ from a bot to the next: the compile of an edit refuses those.
        List<String> used = new ArrayList<>(Files.readAllLines(screens).stream()
                .filter(line -> line.startsWith("import com.botmaker.") || line.startsWith("import java."))
                .map(line -> line.substring(line.lastIndexOf('.') + 1, line.length() - 1)).toList());
        assertTrue(used.contains("State"), used.toString());
        try (Stream<Path> beside = Files.list(screens.getParent())) {
            beside.map(f -> f.getFileName().toString()).filter(f -> f.endsWith(".java"))
                    .map(f -> f.replace(".java", "")).forEach(used::add);
        }

        assertEquals(List.of(), used.stream().filter(name -> !ScreenClassNames.clashes(name)).toList());
    }
}
