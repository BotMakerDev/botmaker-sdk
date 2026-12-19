// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A model's hit looked for near a picture's place counts only near it, as colour's does (2026-12-09). */
class ToolReachNearTest {

    private static final BufferedImage FRAME = new BufferedImage(1080, 1920, BufferedImage.TYPE_INT_RGB);

    @Test
    void aModelHitCountsNearItsPlaceOnly() {
        ImageTemplate gate = new ImageTemplate("images/gate.png").at(new Rect(500, 1200, 150, 100));
        assertTrue(ToolReach.nearPlace(gate, new Rect(520, 1210, 150, 100), FRAME), "at its place");
        assertFalse(ToolReach.nearPlace(gate, new Rect(100, 300, 150, 100), FRAME), "a look-alike far off");
        assertTrue(ToolReach.nearPlace(new ImageTemplate("images/gate.png"), new Rect(100, 300, 150, 100), FRAME),
                "a place unknown: anywhere, as colour looks");
        ImageTemplate halfSize = new ImageTemplate("images/gate.png").at(new Rect(250, 600, 75, 50))
                .in(new Size(540, 960));
        assertTrue(ToolReach.nearPlace(halfSize, new Rect(500, 1200, 150, 100), FRAME), "scaled from its frame");
    }
}
