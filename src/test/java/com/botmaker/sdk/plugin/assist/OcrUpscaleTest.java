// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.text.Text;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The tools read a full-size frame's text as it is, and upscale only a small one's (2026-11-28). */
class OcrUpscaleTest {

    private static BufferedImage frame(int width, int height) {
        return new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    }

    @Test
    void aFullSizeFrameIsReadAsItIsAndASmallOneUpscaled() {
        assertEquals(1.0, LookTools.upscaleFor(frame(1080, 1920)), "a phone's shot, upright");
        assertEquals(1.0, LookTools.upscaleFor(frame(1920, 1080)), "a PC's window, wide");
        assertEquals(Text.DEFAULT_OPTIONS.upscale(), LookTools.upscaleFor(frame(540, 960)), "half size: small text");
        assertEquals(Text.DEFAULT_OPTIONS.upscale(), LookTools.upscaleFor(frame(1280, 720)));
    }
}
