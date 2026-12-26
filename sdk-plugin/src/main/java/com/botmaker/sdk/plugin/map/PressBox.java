// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.shared.opencv.ButtonBox;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The button a press landed on, as the picture before it shows it: its {@code box}, what told it ({@code by}), and the
 * {@code words} read on it, empty for none. Always shown to the user, who may fix it: on a busy picture it may be wrong.
 */
record PressBox(Rect box, By by, String words) {

    /** What told the box, tried in this order. */
    enum By {
        /** A button of the map is there. */
        MAP,
        /** The edges drawn around the point. */
        EDGES,
        /** The words under the point: a button with no edge. */
        WORDS,
        /** Nothing did: a plain square, for the user to fix. */
        SQUARE
    }

    /** The side of the plain square, in pixels. */
    static final int SQUARE_SIDE = 48;
    /** What is left around words, in pixels: cut to their letters, they are hard to find again. */
    static final int AROUND_WORDS = 4;
    /** How much around the point is read for words: reading a whole frame takes many times as long. */
    private static final int READ_WIDTH = 480;
    private static final int READ_HEIGHT = 160;
    /** Under this, out of 100, OCR guessed. */
    private static final float SURE = 70;

    /**
     * The box of the press at {@code at} on {@code before}: the smallest of the map's {@code known} boxes there, else
     * what the picture shows. {@code read} gives the words of a picture, one by one. Blocking: it reads words.
     */
    static PressBox of(List<Rect> known, BufferedImage before, Point at,
                       Function<BufferedImage, List<TextResult>> read) {
        Rect frame = new Rect(0, 0, before.getWidth(), before.getHeight());
        Optional<Rect> mapped = known.stream().filter(box -> box.contains(at))
                .min(Comparator.comparingLong(Rect::area));
        if (mapped.isPresent()) return new PressBox(mapped.get(), By.MAP, "");
        List<TextResult> lines = lines(before, Rect.around(at, READ_WIDTH, READ_HEIGHT).intersection(frame), frame,
                read);
        Optional<TextResult> under = lines.stream().filter(line -> line.bounds().contains(at)).findFirst();
        Optional<Rectangle> edges = under.map(TextResult::bounds).flatMap(held ->
                ButtonBox.around(before, new Rectangle(held.x(), held.y(), held.width(), held.height())))
                .or(() -> under.isPresent() ? Optional.empty() : ButtonBox.around(before, at.x(), at.y()));
        if (edges.isPresent()) {
            Rectangle found = edges.get();
            Rect box = new Rect(found.x, found.y, found.width, found.height);
            // Half of the button beside it, in the part read, can hide a word from the reader: the box alone has none.
            String words = under.or(() -> on(box, lines)).or(() -> on(box, lines(before, box, frame, read)))
                    .map(TextResult::text).orElse("");
            return new PressBox(box, By.EDGES, words);
        }
        return under.map(line -> new PressBox(line.bounds().expand(AROUND_WORDS).intersection(frame), By.WORDS,
                        line.text()))
                .orElseGet(() -> new PressBox(Rect.around(at, SQUARE_SIDE, SQUARE_SIDE).intersection(frame), By.SQUARE,
                        ""));
    }

    private static Optional<TextResult> on(Rect box, List<TextResult> lines) {
        return lines.stream().filter(line -> box.contains(line.bounds().center())).findFirst();
    }

    /** Whether the box and a name for it both came from the game, with nothing left for the user to give. */
    boolean told() {
        return by == By.MAP || by != By.SQUARE && !CutNames.fromWords(words).isEmpty();
    }

    /**
     * The lines {@code read} on {@code part} of {@code before}, placed on the whole of it. A line cut by the part's own
     * side is left out: half a word would be a wrong name. Made here from the words, the reader's own lines running
     * from one button into the next.
     */
    private static List<TextResult> lines(BufferedImage before, Rect part, Rect frame,
                                          Function<BufferedImage, List<TextResult>> read) {
        if (part.empty()) return List.of();
        List<TextResult> words = read.apply(before.getSubimage(part.x(), part.y(), part.width(), part.height()));
        return joined(words).stream()
                .filter(line -> line.confidence() >= SURE && !line.text().isBlank())
                .map(line -> new TextResult(line.text().strip(), line.bounds().translate(part.x(), part.y()),
                        line.confidence(), line.level()))
                .filter(line -> whole(line.bounds(), part, frame))
                .toList();
    }

    /** {@code words} as lines: a word goes on the line it stands close after, no further than its letters are high. */
    private static List<TextResult> joined(List<TextResult> words) {
        List<TextResult> lines = new ArrayList<>();
        words.stream().filter(word -> !word.text().isBlank()).sorted(Comparator.comparingInt(word -> word.bounds().x()))
                .forEach(word -> {
                    int on = 0;
                    while (on < lines.size() && !follows(lines.get(on).bounds(), word.bounds())) on++;
                    if (on == lines.size()) lines.add(word);
                    else lines.set(on, join(lines.get(on), word));
                });
        return lines;
    }

    private static boolean follows(Rect line, Rect word) {
        int shared = Math.min(line.y() + line.height(), word.y() + word.height()) - Math.max(line.y(), word.y());
        return 2 * shared >= Math.min(line.height(), word.height())
                && word.x() - (line.x() + line.width()) <= Math.max(line.height(), word.height());
    }

    /** {@code line} with {@code word} after it, as sure as the least sure of the two. */
    private static TextResult join(TextResult line, TextResult word) {
        Rect a = line.bounds();
        Rect b = word.bounds();
        int y = Math.min(a.y(), b.y());
        Rect both = new Rect(a.x(), y, Math.max(a.x() + a.width(), b.x() + b.width()) - a.x(),
                Math.max(a.y() + a.height(), b.y() + b.height()) - y);
        return new TextResult(line.text().strip() + " " + word.text().strip(), both,
                Math.min(line.confidence(), word.confidence()), TextResult.Level.LINE);
    }

    private static boolean whole(Rect line, Rect part, Rect frame) {
        return (line.x() > part.x() || part.x() == frame.x())
                && (line.x() + line.width() < part.x() + part.width() || part.x() + part.width() == frame.width());
    }
}
