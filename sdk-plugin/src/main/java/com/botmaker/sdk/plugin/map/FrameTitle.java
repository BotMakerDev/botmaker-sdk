// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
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

    /** A title read: the name it says, and where it stands on the frame, which may be the screen's marker. */
    record Title(String name, Rect box) {}

    private FrameTitle() {}

    /** {@code frame}'s title. Blocking: OCR reads it, on the one thread that keeps an engine ({@link CutForm#WORDS}). */
    static Optional<String> read(BufferedImage frame) {
        return find(frame).map(Title::name);
    }

    /** {@link #read}, with its place: the part read starts at the frame's corner, so a line's box is the frame's. */
    static Optional<Title> find(BufferedImage frame) {
        int height = Math.max(1, (int) Math.round(frame.getHeight() * TOP));
        return title(OcrEngine.recognize(frame.getSubimage(0, 0, frame.getWidth(), height), Text.DEFAULT_OPTIONS))
                .map(title -> new Title(title.name(), room(title.box(), frame)));
    }

    /** {@code box} with a little room around it: the reader's shaves the letters' edges. */
    private static Rect room(Rect box, BufferedImage frame) {
        int by = Math.max(2, box.height() / 8);
        int x = Math.max(0, box.x() - by);
        int y = Math.max(0, box.y() - by);
        return new Rect(x, y, Math.min(frame.getWidth(), box.x() + box.width() + by) - x,
                Math.min(frame.getHeight(), box.y() + box.height() + by) - y);
    }

    /** The biggest of {@code lines} that reads as a name; empty for none. */
    static Optional<String> of(List<TextResult> lines) {
        return title(lines).map(Title::name);
    }

    private static Optional<Title> title(List<TextResult> lines) {
        return lines.stream().filter(line -> line.confidence() >= SURE && !name(line).isEmpty())
                .max(Comparator.comparingInt(line -> line.bounds().height()))
                .map(line -> new Title(name(line), line.bounds()));
    }

    /** {@code line} on one line, the marks OCR makes of icons off its ends; empty when it is no name. */
    private static String name(TextResult line) {
        String said = line.text().replaceAll("\\s+", " ").replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}!?)]+$", "");
        return said.length() <= LONGEST && said.chars().filter(Character::isLetter).count() >= LEAST_LETTERS
                ? said : "";
    }
}
