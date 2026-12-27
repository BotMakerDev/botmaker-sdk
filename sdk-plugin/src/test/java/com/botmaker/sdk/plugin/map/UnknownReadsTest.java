// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.screens.PageUnknown;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.trace.MissFrames;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The unknown screens read off a bot's folder, and one ignored there. */
class UnknownReadsTest {

    @TempDir
    Path bot;

    private void met(String run, long at) throws IOException {
        PageUnknown.Node node = new PageUnknown.Node("next", "Button", "Next", "", false, new Rect(1, 2, 3, 4),
                List.of());
        new PageUnknown(at, List.of(node)).writeTo(bot.resolve(MissFrames.FOLDER).resolve(run));
    }

    @Test
    void anIgnoredScreenStaysIgnoredOnceItsRunIsGone() throws IOException {
        ScreenGraph map = NeighboursTest.map();
        UnknownReads reads = new UnknownReads(services());
        assertEquals(List.of(), reads.at(map));
        met("20261227-100000", 10);
        List<UnknownScreen> read = reads.at(map);
        assertEquals(1, read.size());
        assertSame(read, reads.at(map), "nothing came or went: nothing is read again");

        reads.ignore(read.getFirst());
        assertEquals(List.of(), reads.at(map));
        Files.delete(bot.resolve(MissFrames.FOLDER).resolve("20261227-100000").resolve(read.getFirst().file()));
        met("20261227-110000", 20);
        assertEquals(List.of(), reads.at(map), "met again, looking the same");
    }

    private StudioServices services() {
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return bot;
            }

            @Override
            public Optional<Path> stateDir() {
                return Optional.of(bot.resolve(".botmaker"));
            }

            @Override
            public Path resourcesDir() {
                return bot;
            }

            @Override
            public Theme theme() {
                return null;
            }

            @Override
            public Dialogs dialogs() {
                return null;
            }

            @Override
            public PluginValues pluginValues() {
                return null;
            }

            @Override
            public History history() {
                return History.NONE;
            }
        };
    }
}
