// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.plugin.map.NamesAround.Block;
import com.botmaker.sdk.plugin.map.NamesAround.Form;
import com.botmaker.sdk.plugin.map.NamesAround.Heading;
import com.botmaker.sdk.plugin.map.NamesAround.Placed;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the names go around a picture: none over another nor over the picture, and each to be seen. */
class NamesAroundTest {

    private static final Size PANEL = new Size(1200, 800);
    private static final Size TALL = new Size(1080, 1920);
    private static final Size WIDE = new Size(1920, 1080);

    /** {@code count} buttons over {@code picture}, dealt to {@code parts} parts; the same ones each time. */
    private static List<Block> blocks(int parts, int count, Size picture) {
        Random random = new Random(7);
        List<List<Rect>> boxes = IntStream.range(0, parts).<List<Rect>>mapToObj(i -> new ArrayList<>()).toList();
        for (int i = 0; i < count; i++) {
            boxes.get(i % parts).add(new Rect(random.nextInt(picture.width() - 80),
                    random.nextInt(picture.height() - 80), 80, 80));
        }
        return boxes.stream().map(Block::new).toList();
    }

    private static boolean overlap(Rect a, Rect b) {
        return a.x() < b.x() + b.width() && b.x() < a.x() + a.width()
                && a.y() < b.y() + b.height() && b.y() < a.y() + a.height();
    }

    /** What holds for every picture: {@code count} names, apart, to be seen, and beside the picture. */
    private static Placed checked(Size panel, Size picture, List<Block> blocks, int loose, boolean page) {
        Placed placed = NamesAround.of(panel, picture, blocks, loose, 0, page);
        int count = blocks.stream().mapToInt(block -> block.boxes().size()).sum() + loose;
        assertEquals(count, placed.names().size());
        List<Rect> all = new ArrayList<>(placed.names());
        placed.headings().forEach(heading -> all.add(heading.place()));
        Rect picked = placed.picture();
        Rect seen = placed.seen();
        for (int i = 0; i < all.size(); i++) {
            Rect one = all.get(i);
            assertTrue(one.x() >= 0 && one.x() + one.width() <= seen.width(), one + " across " + seen);
            assertTrue(one.y() >= 0 && one.y() + one.height() <= placed.tall(), one + " down " + placed.tall());
            Rect inPanel = new Rect(seen.x() + one.x(), seen.y() + one.y(), one.width(), one.height());
            assertFalse(overlap(inPanel, picked) && placed.form() != Form.BELOW, one + " over " + picked);
            for (int j = i + 1; j < all.size(); j++) assertFalse(overlap(one, all.get(j)), one + " and " + all.get(j));
        }
        assertTrue(seen.x() + seen.width() <= panel.width() && seen.y() + seen.height() <= panel.height(),
                seen + " in " + panel);
        if (placed.form() == Form.BELOW) assertTrue(seen.y() >= picked.y() + picked.height(), seen + " under " + picked);
        // Each part with a button has its heading, and a name is under its own.
        int name = 0;
        for (int block = 0; block < blocks.size(); block++) {
            int of = block;
            for (int i = 0; i < blocks.get(block).boxes().size(); i++, name++) {
                Rect one = placed.names().get(name);
                assertTrue(placed.headings().stream().filter(heading -> heading.block() == of).map(Heading::place)
                        .anyMatch(place -> place.y() < one.y() || place.x() < one.x()), one + " has a heading");
            }
        }
        return placed;
    }

    @Test
    void aTallPictureHasItsNamesAtBothSides() {
        for (int parts : List.of(1, 3)) {
            Placed placed = checked(PANEL, TALL, blocks(parts, 15, TALL), 0, false);
            assertEquals(Form.SIDES, placed.form());
            assertFalse(placed.numbered());
            assertEquals(PANEL.height(), placed.tall(), "nothing scrolls");
            assertTrue(placed.names().stream().anyMatch(at -> at.x() < placed.picture().x()));
            assertTrue(placed.names().stream().anyMatch(at -> at.x() > placed.picture().x()));
        }
    }

    @Test
    void fewNamesHaveTwoLinesAndManyHaveOne() {
        assertEquals(NamesAround.NAME_ON_TWO, checked(PANEL, TALL, blocks(1, 15, TALL), 0, false).names().getFirst()
                .height());
        assertEquals(NamesAround.NAME, checked(PANEL, TALL, blocks(3, 30, TALL), 0, false).names().getFirst().height());
    }

    /** Too many for lines: numbers take their place, and the names scroll while the picture stays. */
    @Test
    void sixtyNamesScroll() {
        Placed tall = checked(PANEL, TALL, blocks(3, 60, TALL), 0, false);
        assertTrue(tall.numbered());
        assertTrue(tall.tall() > PANEL.height());
        Placed wide = checked(PANEL, WIDE, blocks(3, 60, WIDE), 0, false);
        assertTrue(wide.tall() > wide.seen().height());
        assertTrue(wide.picture().height() >= PANEL.height() / 2 - 1, "the picture keeps half: " + wide.picture());
    }

    @Test
    void aWidePictureHasItsNamesUnderIt() {
        Placed placed = checked(PANEL, WIDE, blocks(2, 30, WIDE), 0, false);
        assertEquals(Form.BELOW, placed.form());
        assertTrue(placed.numbered());
        assertTrue(placed.tall() <= placed.seen().height(), placed.tall() + " in " + placed.seen());
        // A part starts a column of its own.
        int second = placed.headings().get(1).place().x();
        assertTrue(placed.names().subList(0, 15).stream().allMatch(at -> at.x() < second));
        assertTrue(placed.names().subList(15, 30).stream().allMatch(at -> at.x() >= second));
    }

    @Test
    void morePartsThanColumnsShareThem() {
        Placed placed = checked(PANEL, WIDE, blocks(7, 14, WIDE), 0, false);
        assertEquals(7, placed.headings().size());
        assertTrue(placed.headings().stream().map(heading -> heading.place().x()).distinct().count() < 7);
    }

    @Test
    void aPageHasItsNamesAtItsButtonsHeight() {
        Size page = new Size(1280, 20_000);
        List<Block> blocks = List.of(new Block(List.of(new Rect(100, 9_000, 200, 40), new Rect(100, 400, 200, 40))));
        Placed placed = checked(PANEL, page, blocks, 0, true);
        assertEquals(Form.ALONG, placed.form());
        double scale = placed.picture().width() / 1280.0;
        for (int i = 0; i < 2; i++) {
            Rect box = blocks.getFirst().boxes().get(i);
            Rect at = placed.names().get(i);
            assertEquals(placed.picture().y() + (box.y() + 20) * scale, at.y() + at.height() / 2.0, 2);
        }
        assertTrue(placed.tall() > placed.picture().height());
        checked(PANEL, page, blocks(3, 60, page), 4, true);
    }

    /** The names go down as their buttons do, so no line from one side crosses another to buttons in one column. */
    @Test
    void theLinesOfAColumnDoNotCross() {
        List<Rect> column = IntStream.range(0, 12).mapToObj(i -> new Rect(40, 1_800 - i * 140, 90, 90)).toList();
        Placed placed = checked(PANEL, TALL, List.of(new Block(column)), 0, false);
        for (boolean left : List.of(true, false)) {
            List<Integer> side = IntStream.range(0, 12).boxed()
                    .filter(i -> placed.names().get(i).x() < placed.picture().x() == left)
                    .sorted(Comparator.comparingInt(i -> placed.names().get(i).y())).toList();
            for (int i = 1; i < side.size(); i++) {
                assertTrue(column.get(side.get(i - 1)).y() < column.get(side.get(i)).y(), side.toString());
            }
        }
    }

    @Test
    void theOnesNotOnThePictureHaveAHeadingOfTheirOwn() {
        for (Size picture : List.of(TALL, WIDE)) {
            Placed placed = checked(PANEL, picture, blocks(2, 6, picture), 3, false);
            assertTrue(placed.headings().stream().anyMatch(heading -> heading.block() == 2));
        }
    }

    /** Nothing to place, no picture, or hardly any room: no name is lost and nothing fails. */
    @Test
    void theOddCases() {
        for (Size picture : List.of(TALL, WIDE, new Size())) {
            checked(PANEL, picture, List.of(), 0, false);
            checked(PANEL, picture, List.of(new Block(List.of())), 2, false);
            checked(new Size(460, 420), picture, blocks(3, 30, TALL), 2, false);
        }
        checked(new Size(460, 420), TALL, blocks(3, 30, TALL), 2, true);
        assertEquals(Form.BELOW, checked(PANEL, new Size(), blocks(2, 9, WIDE), 0, true).form());
    }

    @Test
    void whatIsUnderThePictureHasItsRoom() {
        for (Size picture : List.of(TALL, WIDE)) {
            Placed placed = NamesAround.of(PANEL, picture, blocks(2, 10, picture), 0, 70, false);
            Rect at = placed.picture();
            int free = placed.form() == Form.BELOW ? placed.seen().y() : PANEL.height();
            assertTrue(at.y() + at.height() + 70 <= free, at + " over " + free);
        }
    }
}
