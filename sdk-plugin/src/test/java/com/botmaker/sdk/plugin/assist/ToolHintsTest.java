// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a refusal adds so the next call is right: the name meant, the pixels a box is in (2026-11-28). */
class ToolHintsTest {

    @Test
    void aMistypedNameGetsTheNamesItLikelyMeant() {
        List<String> names = List.of("back_2", "back", "clear_history", "title", "settings_gear", "wifi");
        assertEquals("back_2, back", Frames.nearest("back2", names));
        assertEquals("clear_history", Frames.nearest("clearHistory", names));
        assertEquals("title", Frames.nearest("TITLE", names));
        assertEquals("settings_gear", Frames.nearest("gear", names), "a name held whole");
        assertEquals("", Frames.nearest("battery", names), "nothing close");
        assertEquals("", Frames.nearest(" ", names));
    }

    @Test
    void aBoxReadOffTheShrunkShotSaysToMultiply() {
        BufferedImage shown = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB);
        double scale = Frames.fit(1920, 1080, Frames.LOOK_EDGE);
        assertTrue(scale < 1, "the look shrinks a 1920×1080 game");
        String hint = PictureTools.shrunkHint(shown, new Rect(10, 10, 40, 40));
        assertTrue(hint.contains("game's 1920×1080 pixels") && hint.contains(Frames.undo(scale)), hint);
        assertEquals("", PictureTools.shrunkHint(shown, new Rect(1500, 900, 100, 100)), "outside the shrunk shot");
        assertEquals("", PictureTools.shrunkHint(new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB),
                new Rect(10, 10, 40, 40)), "a small game is never shrunk");
    }

    /** Play Protect's ← opened the Play Store: another app, no screen of Settings; its own search is Settings'. */
    @Test
    void anotherPackageInFrontIsAnotherApp() {
        assertTrue(MapTools.sameApp("com.android.settings", "com.android.settings"));
        assertTrue(MapTools.sameApp("com.android.settings", "com.android.settings.intelligence"));
        assertFalse(MapTools.sameApp("com.android.settings", "com.android.vending"));
        assertFalse(MapTools.sameApp("com.android.settings", "com.android.settingsx"));
    }
}
