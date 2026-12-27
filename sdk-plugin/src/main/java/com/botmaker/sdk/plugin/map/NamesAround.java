// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * Where a screen's picture and the names of its buttons go in the wide view, in pixels, apart from JavaFX. The names
 * are around the picture, never on it: at both sides of a tall picture, under a wide one, along a website's page. Each
 * part's names are together under its heading.
 */
final class NamesAround {

    /** Where the names are: at both sides of the picture, under it, or along a page read down. */
    enum Form { SIDES, BELOW, ALONG }

    /** One part of the screen: where each of its buttons is on the picture, in the picture's own pixels. */
    record Block(List<Rect> boxes) {}

    /** The heading of the part {@code block}; one past the last part, that of the buttons not on the picture. */
    record Heading(int block, Rect place) {}

    /**
     * Where everything goes. The picture and {@code seen} are in the panel. The names and headings are in what scrolls
     * in {@code seen}, from its corner.
     *
     * @param picture  the picture; in {@link Form#ALONG} it scrolls with the names
     * @param names    the names, block after block as they were given, then those not on the picture
     * @param numbered whether numbers tie the names to their buttons, for want of room for lines
     * @param seen     the part of the panel the names are seen in
     * @param tall     how tall what scrolls in {@code seen} is
     * @param side     where the settings of the button picked go; in {@link Form#ALONG} only its left and width count
     */
    record Placed(Form form, Rect picture, List<Rect> names, List<Heading> headings, boolean numbered, Rect seen,
                  int tall, Rect side) {}

    static final int MARGIN = 10;
    static final int HEADING = 24;
    /** A name's height on one line, and on two. */
    static final int NAME = 28;
    static final int NAME_ON_TWO = 50;
    /** The free space under a name, under a heading's block, and between the picture and what is under it. */
    private static final int BETWEEN = 4;
    private static final int GAP = 8;
    /** The room for the lines between the names and the picture. */
    private static final int LINES = 50;
    /** The widest a name is, the least it is, and the least room beside a tall picture. */
    private static final int WIDEST = 330;
    private static final int NARROWEST = 40;
    private static final int SIDE = 230;
    private static final int COLUMN = 215;
    /** What the scroller's bar takes of the width. */
    private static final int BAR = 16;
    /** The picture's height when there is none, for the words said in its place. */
    private static final int WORDS = 60;

    private NamesAround() {}

    /** {@link #of(Size, Size, List, int, int, boolean)}, every button on the picture and nothing under it. */
    static Placed of(Size panel, Size picture, List<Block> blocks, boolean page) {
        return of(panel, picture, blocks, 0, 0, page);
    }

    /**
     * Places a {@code picture} and the names of {@code blocks} in {@code panel}.
     *
     * @param picture the picture's own size; an empty one for a screen without a picture
     * @param loose   how many more buttons there are, not on the picture
     * @param under   how tall what goes right under the picture is, the strip of an area's views
     * @param page    whether the picture is a website's page
     */
    static Placed of(Size panel, Size picture, List<Block> blocks, int loose, int under, boolean page) {
        List<Button> buttons = new ArrayList<>();
        for (int block = 0; block < blocks.size(); block++) {
            for (Rect box : blocks.get(block).boxes()) {
                buttons.add(new Button(buttons.size(), block, box.x() + box.width() / 2.0, box.y() + box.height() / 2.0));
            }
        }
        List<Button> away = IntStream.range(0, loose)
                .mapToObj(i -> new Button(buttons.size() + i, blocks.size(), 0, 0)).toList();
        if (picture.empty()) return below(panel, picture, buttons, away, under);
        if (page) return along(panel, picture, buttons, away, under);
        return picture.height() > picture.width() ? sides(panel, picture, buttons, away, under)
                : below(panel, picture, buttons, away, under);
    }

    /** A button by its place in the names, its part, and its centre on the picture. */
    private record Button(int index, int block, double x, double y) {}

    /** What has been placed so far. */
    private static final class Names {
        private final Rect[] names;
        private final List<Heading> headings = new ArrayList<>();

        Names(int count) {
            names = new Rect[count];
        }

        void name(Button button, int x, int y, int width, int height) {
            names[button.index()] = new Rect(x, y, width, height);
        }

        void heading(int block, int x, int y, int width) {
            headings.add(new Heading(block, new Rect(x, y, width, HEADING - 2)));
        }

        List<Rect> placed() {
            return List.of(names);
        }
    }

    // --- at both sides ---

    private static Placed sides(Size panel, Size picture, List<Button> buttons, List<Button> away, int under) {
        double side = Math.min(SIDE, panel.width() * 0.3);
        double scale = scale(picture, panel.width() - 2 * side, panel.height() - 2 * MARGIN - under);
        Rect drawn = drawn(panel, picture, scale);
        int width = Math.clamp(drawn.x() - LINES - MARGIN, NARROWEST, WIDEST);

        List<Button> across = buttons.stream().sorted(Comparator.comparingDouble(Button::x)).toList();
        int half = (across.size() + 1) / 2;
        List<List<Button>> left = byHeight(across.subList(0, half));
        List<List<Button>> right = byHeight(across.subList(half, across.size()));
        // The buttons not on the picture go where there are fewer names.
        if (!away.isEmpty()) (count(left) <= count(right) ? left : right).add(away);

        int room = panel.height() - 2 * MARGIN;
        boolean two = Math.max(tall(left, NAME_ON_TWO), tall(right, NAME_ON_TWO)) <= room;
        int name = two ? NAME_ON_TWO : NAME;
        int most = Math.max(tall(left, name), tall(right, name));
        boolean numbered = most > room;
        Names names = new Names(buttons.size() + away.size());
        column(names, left, MARGIN, width, name, numbered, drawn.y(), scale, panel.height());
        column(names, right, panel.width() - (numbered ? BAR : 0) - MARGIN - width, width, name, numbered, drawn.y(),
                scale, panel.height());
        int beside = drawn.x() + drawn.width() + MARGIN;
        return new Placed(Form.SIDES, drawn, names.placed(), names.headings, numbered,
                new Rect(0, 0, panel.width(), panel.height()), numbered ? most + 2 * MARGIN : panel.height(),
                new Rect(beside, MARGIN, Math.max(NARROWEST, panel.width() - beside - MARGIN),
                        panel.height() - 2 * MARGIN));
    }

    /** One side's names: each part as near its buttons' height as the others leave room, or one after the other. */
    private static void column(Names names, List<List<Button>> groups, int x, int width, int name, boolean packed,
                               int pictureTop, double scale, int panelHeight) {
        int[] tops = new int[groups.size()];
        int next = MARGIN;
        for (int i = 0; i < tops.length; i++) {
            List<Button> group = groups.get(i);
            int tall = tall(group, name);
            double wanted = packed ? next : pictureTop + scale * group.stream().mapToDouble(Button::y).average()
                    .orElse(0) - tall / 2.0;
            tops[i] = (int) Math.max(next, wanted);
            next = tops[i] + tall + GAP;
        }
        int bottom = panelHeight - MARGIN;
        for (int i = tops.length - 1; i >= 0 && !packed; i--) {
            tops[i] = Math.min(tops[i], bottom - tall(groups.get(i), name));
            bottom = tops[i] - GAP;
        }
        for (int i = 0; i < tops.length; i++) {
            names.heading(groups.get(i).getFirst().block(), x, tops[i], width);
            int y = tops[i] + HEADING;
            for (Button button : groups.get(i)) {
                names.name(button, x, y, width, name);
                y += name + BETWEEN;
            }
        }
    }

    /** {@code buttons} by part, the highest part first, and in each the highest button first. */
    private static List<List<Button>> byHeight(Collection<Button> buttons) {
        Map<Integer, List<Button>> byBlock = new TreeMap<>();
        buttons.stream().sorted(Comparator.comparingDouble(Button::y))
                .forEach(button -> byBlock.computeIfAbsent(button.block(), b -> new ArrayList<>()).add(button));
        List<List<Button>> groups = new ArrayList<>(byBlock.values());
        groups.sort(Comparator.comparingDouble(group -> group.stream().mapToDouble(Button::y).average().orElse(0)));
        return groups;
    }

    private static int count(List<List<Button>> groups) {
        return groups.stream().mapToInt(List::size).sum();
    }

    private static int tall(Collection<Button> group, int name) {
        return HEADING + group.size() * (name + BETWEEN);
    }

    private static int tall(List<List<Button>> groups, int name) {
        return groups.stream().mapToInt(group -> tall(group, name)).sum() + Math.max(0, groups.size() - 1) * GAP;
    }

    // --- under the picture ---

    private static Placed below(Size panel, Size picture, List<Button> buttons, List<Button> away, int under) {
        int columns = Math.max(1, (panel.width() - 2 * MARGIN - BAR) / COLUMN);
        int width = (panel.width() - 2 * MARGIN - BAR) / columns;
        Map<Integer, List<Button>> byBlock = new TreeMap<>();
        buttons.forEach(button -> byBlock.computeIfAbsent(button.block(), b -> new ArrayList<>()).add(button));
        List<List<Button>> groups = new ArrayList<>(byBlock.values());
        if (!away.isEmpty()) groups.add(away);
        // A part starts a column of its own while there are enough of them; else the small ones share.
        boolean share = groups.size() > columns;
        int rows = 1;
        while (columnsOf(groups, rows, share) > columns) rows++;

        Names names = new Names(buttons.size() + away.size());
        int tall = 0;
        int column = -1;
        int limit = HEADING + rows * (NAME + BETWEEN);
        int y = limit;    // full: the first part starts the first column
        for (List<Button> group : groups) {
            if (!share || y + HEADING + NAME + BETWEEN > limit) {
                column++;
                y = 0;
            }
            // A part over several columns has its heading over them all, unless another part may be under it.
            int over = share ? 1 : (group.size() + rows - 1) / rows;
            names.heading(group.getFirst().block(), MARGIN + column * width, y, over * width - GAP);
            y += HEADING;
            for (Button button : group) {
                if (y + NAME + BETWEEN > limit) {
                    column++;
                    y = HEADING;
                }
                names.name(button, MARGIN + column * width, y, width - GAP, NAME);
                y += NAME + BETWEEN;
                tall = Math.max(tall, y);
            }
        }

        int free = panel.height() - 2 * MARGIN - GAP - under;
        // The names take what they need, but never more than half: past that they scroll.
        Rect drawn;
        if (picture.empty()) {
            drawn = new Rect(MARGIN, MARGIN, panel.width() - 2 * MARGIN, WORDS);
        } else {
            double height = Math.max(panel.height() / 2.0 - under, free - tall);
            drawn = drawn(panel, picture, scale(picture, panel.width() - 2 * MARGIN, height));
        }
        int top = drawn.y() + drawn.height() + under + GAP;
        Rect seen = new Rect(0, top, panel.width(), Math.max(NAME, panel.height() - MARGIN - top));
        return new Placed(Form.BELOW, drawn, names.placed(), names.headings, true, seen, tall,
                new Rect(MARGIN, top, panel.width() - 2 * MARGIN, seen.height()));
    }

    /** How many columns of {@code rows} names {@code groups} take, laid as {@link #below} lays them. */
    private static int columnsOf(List<List<Button>> groups, int rows, boolean share) {
        if (!share) return groups.stream().mapToInt(group -> (group.size() + rows - 1) / rows).sum();
        int limit = HEADING + rows * (NAME + BETWEEN);
        int columns = 0;
        int y = limit;
        for (List<Button> group : groups) {
            if (y + HEADING + NAME + BETWEEN > limit) {
                columns++;
                y = 0;
            }
            y += HEADING;
            for (int i = 0; i < group.size(); i++) {
                if (y + NAME + BETWEEN > limit) {
                    columns++;
                    y = HEADING;
                }
                y += NAME + BETWEEN;
            }
        }
        return columns;
    }

    // --- along a page ---

    private static Placed along(Size panel, Size picture, List<Button> buttons, List<Button> away, int under) {
        double names = Math.min(WIDEST + LINES, panel.width() * 0.4);
        double scale = Math.max(1, panel.width() - names - BAR - 2 * MARGIN) / picture.width();
        Rect drawn = new Rect(MARGIN, MARGIN, (int) Math.round(picture.width() * scale),
                (int) Math.round(picture.height() * scale));
        int x = drawn.x() + drawn.width() + LINES;
        int width = Math.max(NARROWEST, panel.width() - BAR - MARGIN - x);
        Names placed = new Names(buttons.size() + away.size());
        int next = MARGIN;
        int block = -1;
        List<Button> down = new ArrayList<>(buttons.stream().sorted(Comparator.comparingDouble(Button::y)).toList());
        down.addAll(away);
        for (Button button : down) {
            boolean heads = button.block() != block;
            boolean on = button.index() < buttons.size();
            // At its button's height, or under the name before it.
            int y = Math.max(next + (heads ? HEADING : 0),
                    on ? (int) (drawn.y() + button.y() * scale - NAME / 2.0) : 0);
            if (heads) placed.heading(button.block(), x, y - HEADING, width);
            block = button.block();
            placed.name(button, x, y, width, NAME);
            next = y + NAME + BETWEEN;
        }
        int tall = Math.max(next, drawn.y() + drawn.height() + under) + MARGIN;
        return new Placed(Form.ALONG, drawn, placed.placed(), placed.headings, false,
                new Rect(0, 0, panel.width(), panel.height()), tall, new Rect(x, MARGIN, width,
                panel.height() - 2 * MARGIN));
    }

    /** How much {@code picture} is scaled to be whole in {@code width} by {@code height}. */
    private static double scale(Size picture, double width, double height) {
        return Math.min(Math.max(1, width) / picture.width(), Math.max(1, height) / picture.height());
    }

    /** {@code picture} at {@code scale}, at the panel's top, in its middle. */
    private static Rect drawn(Size panel, Size picture, double scale) {
        int width = Math.max(1, (int) Math.floor(picture.width() * scale));
        return new Rect((panel.width() - width) / 2, MARGIN, width,
                Math.max(1, (int) Math.floor(picture.height() * scale)));
    }
}
