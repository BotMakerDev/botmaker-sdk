// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.text.Text;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.internal.ocr.OcrEngine;

import java.awt.image.BufferedImage;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The title a game writes on one of its screens, read off a frame: what the board offers as the screen's name. Offered
 * only, never written: the user keeps it or types another.
 */
final class FrameTitle {

    /** How much of a frame, from its top, its title is looked for in. */
    private static final double TOP = 0.35;
    /** Under this, out of 100, OCR guessed. */
    private static final float SURE = 70;
    private static final int LEAST_LETTERS = 3;
    /** Past it, a sentence. */
    private static final int LONGEST = 32;

    private FrameTitle() {}

    /** {@code frame}'s title. Blocking: OCR reads it, on the one thread that keeps an engine ({@link CutForm#WORDS}). */
    static Optional<String> read(BufferedImage frame) {
        int height = Math.max(1, (int) Math.round(frame.getHeight() * TOP));
        return of(OcrEngine.recognize(frame.getSubimage(0, 0, frame.getWidth(), height), Text.DEFAULT_OPTIONS));
    }

    /** The biggest of {@code lines} that reads as a name; empty for none. */
    static Optional<String> of(List<TextResult> lines) {
        return lines.stream().filter(line -> line.confidence() >= SURE && !name(line).isEmpty())
                .max(Comparator.comparingInt(line -> line.bounds().height())).map(FrameTitle::name);
    }

    /** {@code line} on one line, the marks OCR makes of icons off its ends; empty when it is no name. */
    private static String name(TextResult line) {
        String said = line.text().replaceAll("\\s+", " ").replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}!?)]+$", "");
        return said.length() <= LONGEST && said.chars().filter(Character::isLetter).count() >= LEAST_LETTERS
                ? said : "";
    }
}
