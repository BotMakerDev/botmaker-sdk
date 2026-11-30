// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.internal.params.RecordPartTest;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** read_map's live view of one screen, on a fake finder. */
class ScreenLiveTest {

    private static MapScreen screen() {
        return new MapScreen(Setup.named("Enter password"), Map.of(
                "showButton", Button.of(MapFixtures.picture("show")),
                "passwordField", TextField.of(MapFixtures.picture("field")).typesSecret(RecordPartTest.Login::password)))
                .withMark("title", Mark.of(MapFixtures.picture("title")))
                .withMark("ad", Mark.of(MapFixtures.picture("ad")).absent());
    }

    private static List<String> lines(String shown) {
        BufferedImage frame = new BufferedImage(100, 50, BufferedImage.TYPE_INT_RGB);
        return ScreenLive.lines(screen(), frame,
                (picture, shot) -> picture.id().endsWith(shown) ? Optional.of(new Rect(1, 2, 3, 4)) : Optional.empty(),
                readout -> Optional.empty(), area -> "");
    }

    @Test
    void liveListsFoundMarks() {
        List<String> lines = lines("title");
        assertEquals("live, on a 100×50 frame:", lines.get(0));
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("  mark title: found at")), lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l.equals("  mark ad: not found, as it should be")), lines.toString());
    }

    @Test
    void anInputThatIsNotShownSaysSo() {
        assertTrue(lines("title").contains("  input showButton: not found"));
    }

    @Test
    void aTextFieldIsLookedForNeverRead() {
        List<String> lines = lines("field");
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("  input passwordField: found at")), lines.toString());
        assertFalse(lines.toString().contains("password\""), "no typed value is named");
    }
}
