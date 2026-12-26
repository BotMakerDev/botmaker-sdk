// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.capture.AutomaticSource;
import com.botmaker.sdk.internal.capture.CurrentSource;
import com.botmaker.sdk.internal.capture.RegionSource;
import com.botmaker.sdk.plugin.screen.CaptureLabels;
import com.botmaker.sdk.plugin.source.SourcePicker;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What each pick in the capture-source picker writes, and how the pill names a value. */
class CaptureSourceEditorsTest {

    @Test
    void theAutomaticTabWritesTheAutomaticSource() {
        assertInstanceOf(AutomaticSource.class,
                CaptureSourceEditors.valueOf(new SourcePicker.Selection.Concrete(CaptureSource.automatic())));
        assertEquals("Automatic", CaptureSourceEditors.label(CaptureSource.automatic()));
    }

    @Test
    void aWholeSourceIsWrittenAsItself() {
        CaptureSource window = CaptureSource.window("steam_app_0", "Game");
        assertSame(window, CaptureSourceEditors.valueOf(new SourcePicker.Selection.Concrete(window)));
    }

    @Test
    void aRegionSourceIsTheParentPlusItsRectangle() {
        CaptureSource window = CaptureSource.window("steam_app_0", "Game");
        CaptureSource value = CaptureSourceEditors.valueOf(
                new SourcePicker.Selection.Concrete(window, new Rectangle(10, 20, 300, 40)));
        RegionSource region = assertInstanceOf(RegionSource.class, value);
        assertSame(window, region.parent());
        assertEquals(new Rect(10, 20, 300, 40), region.sub());
    }

    @Test
    void theProjectDefaultIsLabelledAsSuch() {
        assertEquals("Project default", CaptureSourceEditors.label(new CurrentSource()));
    }

    @Test
    void aRegionIsLabelledByWhatItNarrows() {
        assertEquals("Game (region)",
                CaptureSourceEditors.label(CaptureSource.window("steam_app_0", "Game").region(new Rect(0, 0, 5, 5))));
        assertEquals("Monitor 2", CaptureSourceEditors.label(CaptureSource.monitor(1)));
    }

    @Test
    void twoSourcesAreTheSameWhenTheyNameTheSameThing() {
        assertTrue(CaptureLabels.same(CaptureSource.window("steam_app_0", "Game"), CaptureSource.window("steam_app_0", "Game")));
        assertFalse(CaptureLabels.same(CaptureSource.window("steam_app_0", "Game"),
                CaptureSource.window("steam_app_0", "Other")));
        assertFalse(CaptureLabels.same(CaptureSource.window("steam_app_0", "Game"), CaptureSource.window("Game", "")),
                "a class named like the other's title is another window");
        assertFalse(CaptureLabels.same(CaptureSource.monitor(0), CaptureSource.desktop()));
        assertFalse(CaptureLabels.same(null, CaptureSource.desktop()));
    }
}
