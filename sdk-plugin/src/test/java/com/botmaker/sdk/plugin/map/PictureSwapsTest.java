// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The image of a picture cut again follows its cut through ↶ and ↷. */
class PictureSwapsTest {

    @TempDir
    Path folder;
    private Path file;
    /** What the bot's Java says: moved by a cut, and by ↶ and ↷. */
    private FrameCut cut = at(1);
    private final List<String> failed = new ArrayList<>();
    private PictureSwaps swaps;

    @BeforeEach
    void setUp() throws IOException {
        file = folder.resolve("bell.png");
        Files.writeString(file, "one");
        swaps = new PictureSwaps(name -> folder.resolve(name + ".png"), name -> cut);
    }

    private static FrameCut at(int x) {
        return new FrameCut(null, new Rect(x, 0, 10, 10));
    }

    private boolean cutAgain(int x, String image) throws IOException {
        swaps.before("bell");
        Files.writeString(file, image);
        cut = at(x);
        return swaps.after("bell");
    }

    /** ↶ or ↷ moved the cut to {@code x}. */
    private String moved(int x) throws IOException {
        cut = at(x);
        swaps.follow(failed::add);
        return Files.readString(file);
    }

    @Test
    void undoAndRedoBringEachImageBack() throws IOException {
        assertTrue(cutAgain(2, "two"));
        assertTrue(cutAgain(3, "three"));
        assertEquals("two", moved(2));
        assertEquals("one", moved(1));
        assertEquals("two", moved(2));
        assertEquals("three", moved(3));
        assertFalse(swaps.follow(failed::add), "nothing moved: nothing written");
        assertEquals(List.of(), failed);
    }

    @Test
    void aCutAfterAnUndoForgetsWhatWasUndone() throws IOException {
        cutAgain(2, "two");
        moved(1);
        cutAgain(3, "three");
        assertEquals("three", moved(2), "that cut is gone from the history");
        assertEquals("one", moved(1));
    }

    @Test
    void theHistoryToldOfTheCutItselfChangesNothing() throws IOException {
        swaps.before("bell");
        Files.writeString(file, "two");
        assertEquals("two", moved(2));
        assertTrue(swaps.after("bell"));
        assertEquals("one", moved(1));
    }

    @Test
    void anImageWrittenBySomethingElseIsLeft() throws IOException {
        cutAgain(2, "two");
        Files.writeString(file, "the crew's");
        assertEquals("the crew's", moved(1));
    }

    @Test
    void aCutAtTheSamePlaceSaysItHasNoUndo() throws IOException {
        assertFalse(cutAgain(1, "two"));
        assertEquals("two", moved(1));
    }

    @Test
    void aCutRefusedLeavesTheRedo() throws IOException {
        cutAgain(2, "two");
        moved(1);
        swaps.before("bell");
        assertTrue(swaps.after("bell"));
        assertEquals("two", moved(2));
    }

    @Test
    void anImageThatCannotBePutBackIsSaidOnce() throws IOException {
        cutAgain(2, "two");
        Files.delete(file);
        cut = at(1);
        assertFalse(swaps.follow(failed::add));
        assertFalse(swaps.follow(failed::add));
        assertEquals(1, failed.size());
        assertTrue(failed.getFirst().contains("bell"), failed.toString());
    }
}
