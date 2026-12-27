// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.toolkit.graph.GraphLayout.Box;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Pt;
import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import com.botmaker.sdk.plugin.map.ScreenClusters.Group;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Where the map's cards go: each group a box, inside it each screen beside the one that opens it, the boxes packed to
 * the shape of the window. Pure arithmetic on cards of one size: the same map always gives the same places.
 *
 * <p>{@link #arranged} picks the order of the boxes and of the screens in each, which takes tens of milliseconds;
 * {@link #place} keeps the order it is given, so a screen a run adds moves no box past another.
 */
final class GroupLayout {

    /** A card: its picture, and its name on two lines below. */
    static final double CARD_WIDTH = 74;
    static final double PICTURE_HEIGHT = 72;
    static final double CARD_HEIGHT = 104;
    /** The canvas draws a frame this far round its cards, its title above them ({@code GraphCanvas.Frame}). */
    static final double PAD = 14;
    static final double TITLE = 22;
    /** The least a name may be shrunk to when the whole map is fitted: 13.5 px drawn at 11. */
    static final double LEAST_ZOOM = 11 / 13.5;
    /** The canvas's own margin round what it draws, both sides together. */
    static final double MARGINS = 120;

    private static final double GAP_X = 20;
    private static final double GAP_Y = 20;
    /** Between two boxes: room for an arrow and its count. */
    private static final double BETWEEN = 38;
    /** How far a line leaves a card's side below its top: the middle of its picture. */
    private static final double OUT = PICTURE_HEIGHT / 2;
    /** Two arrows between the same two boxes, one each way, run this far apart. */
    private static final double APART = 22;
    /** The width over height a group's box is best at. */
    private static final double SHAPE = 1.3;
    private static final int STARTS = 10;
    private static final int SWAPS = 250;
    /** How much better another width must show the map before the boxes move to it. */
    private static final double TURN = 1.15;

    private GroupLayout() {}

    /** The one arrow from a group to another: how many screens of {@code to} open first from {@code from}. */
    record Between(String from, String to, int screens) {}

    /**
     * A map laid out: each card's top left corner; the box of each group that has one, by the group's name; the line
     * into each screen its own group opens, by that screen; each arrow between two groups; and the size of it all.
     */
    record Laid(Map<String, Pt> at, Map<String, Box> boxes, Map<String, List<Pt>> lines,
                Map<Between, List<Pt>> between, double width, double height) {}

    /** The groups in the order they are packed, and the width they are packed to. */
    record Arranged(List<Group> groups, double width) {}

    /** One group laid out from (0, 0), its lines by the screen each opens. */
    private record Block(Map<String, Pt> at, Map<String, List<Pt>> lines, double width, double height) {}

    // --- the whole map ---

    /**
     * {@code groups} packed in their order into {@code width}, a group wider than it alone on its row. A group alone
     * on the map has no box, and neither has a group of one screen.
     */
    static Laid place(List<Group> groups, Map<String, Link> mainWays, double width) {
        List<Group> shown = groups.stream().filter(g -> !g.screens().isEmpty()).toList();
        List<Block> blocks = blocks(shown, mainWays, width);
        return laid(shown, blocks, corners(blocks, width), between(shown, mainWays));
    }

    /** The arrows between {@code groups}: one for each pair a main way joins, in the order of the screens opened. */
    static List<Between> between(List<Group> groups, Map<String, Link> mainWays) {
        Map<String, String> groupOf = groupOf(groups);
        Map<List<String>, Integer> pairs = new LinkedHashMap<>();
        mainWays.forEach((screen, way) -> {
            String from = groupOf.get(way.from());
            String to = groupOf.get(screen);
            if (from != null && to != null && !from.equals(to)) pairs.merge(List.of(from, to), 1, Integer::sum);
        });
        return pairs.entrySet().stream()
                .map(p -> new Between(p.getKey().getFirst(), p.getKey().getLast(), p.getValue())).toList();
    }

    /** Each screen's group, by the group's name. */
    static Map<String, String> groupOf(List<Group> groups) {
        Map<String, String> groupOf = new HashMap<>();
        for (Group group : groups) for (String screen : group.screens()) groupOf.put(screen, group.name());
        return groupOf;
    }

    /**
     * {@code groups} in the order that shows the map biggest in a {@code viewWidth} × {@code viewHeight} window with
     * the shortest arrows, {@code root}'s first; in each, the main screen and those that open the most first. An order
     * is found by trying swaps from a fixed seed.
     */
    static Arranged arranged(List<Group> groups, Map<String, Link> mainWays, String root, double viewWidth,
                             double viewHeight) {
        List<Group> order = new ArrayList<>(groups.stream().map(g -> sorted(g, mainWays)).toList());
        order.sort(Comparator.comparing((Group g) -> !g.screens().contains(root)));
        double most = mostWidth(viewWidth);
        List<Block> blocks = blocks(order, mainWays, most);
        List<Between> pairs = between(order, mainWays);
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < order.size(); i++) index.put(order.get(i).name(), i);
        Random random = new Random(7);
        List<Integer> best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        // The root's group stays first: the map is read from its top left corner.
        int firstFree = root != null && !order.isEmpty() && order.getFirst().screens().contains(root) ? 1 : 0;
        for (int start = 0; start < STARTS; start++) {
            List<Integer> now = new ArrayList<>();
            for (int i = 0; i < order.size(); i++) now.add(i);
            if (start > 0) Collections.shuffle(now.subList(firstFree, now.size()), random);
            double score = score(blocks, now, pairs, index, most, viewWidth, viewHeight);
            for (int swap = 0; swap < SWAPS && now.size() - firstFree > 1; swap++) {
                int i = firstFree + random.nextInt(now.size() - firstFree);
                int j = firstFree + random.nextInt(now.size() - firstFree);
                if (i == j) continue;
                Collections.swap(now, i, j);
                double swapped = score(blocks, now, pairs, index, most, viewWidth, viewHeight);
                if (swapped >= score) score = swapped;
                else Collections.swap(now, i, j);
            }
            if (score > bestScore) {
                bestScore = score;
                best = List.copyOf(now);
            }
        }
        List<Group> picked = best == null ? order : best.stream().map(order::get).toList();
        return new Arranged(picked, width(picked, mainWays, 0, viewWidth, viewHeight));
    }

    /**
     * The width to pack {@code groups} to in a {@code viewWidth} × {@code viewHeight} window: {@code now} (0 for none
     * yet) unless another shows the map clearly bigger, so a small resize or one more screen moves nothing.
     */
    static double width(List<Group> groups, Map<String, Link> mainWays, double now, double viewWidth,
                        double viewHeight) {
        double most = mostWidth(viewWidth);
        double best = 0;
        double bestZoom = -1;
        for (double width : widths(most)) {
            double zoom = zoom(place(groups, mainWays, width), viewWidth, viewHeight);
            if (zoom > bestZoom + 1e-9) {
                best = width;
                bestZoom = zoom;
            }
        }
        if (now <= 0) return best;
        Laid kept = place(groups, mainWays, now);
        // A window a little narrower takes it out of the margins, names as big as before.
        return kept.width() <= most + MARGINS / 2 && bestZoom <= TURN * zoom(kept, viewWidth, viewHeight) ? now : best;
    }

    /** The zoom a {@code viewWidth} × {@code viewHeight} window shows the whole of {@code laid} at. */
    static double zoom(Laid laid, double viewWidth, double viewHeight) {
        return Math.min(viewWidth / (laid.width() + MARGINS), viewHeight / (laid.height() + MARGINS));
    }

    /** The widest a map may be for a window of {@code viewWidth} to show its names readable: past it, it scrolls down. */
    private static double mostWidth(double viewWidth) {
        return Math.max(CARD_WIDTH * 2 + GAP_X + 2 * PAD, viewWidth / LEAST_ZOOM - MARGINS);
    }

    /** The widths tried, the widest {@code most}. */
    private static List<Double> widths(double most) {
        List<Double> widths = new ArrayList<>();
        for (int i = 0; i < 12; i++) widths.add(most * (1 - i * 0.06));
        return widths;
    }

    /** How good an order is: how big the map shows, less what its arrows run and pass over. */
    private static double score(List<Block> blocks, List<Integer> order, List<Between> pairs,
                                Map<String, Integer> index, double most, double viewWidth, double viewHeight) {
        double best = Double.NEGATIVE_INFINITY;
        List<Block> ordered = order.stream().map(blocks::get).toList();
        for (double width = most; width > most * 0.6; width -= most * 0.13) {
            List<Pt> corners = corners(ordered, width);
            Box[] box = new Box[blocks.size()];
            double right = 0;
            double bottom = 0;
            for (int i = 0; i < ordered.size(); i++) {
                Pt at = corners.get(i);
                Block block = ordered.get(i);
                Box here = new Box(at.x(), at.y(), at.x() + block.width() + 2 * PAD,
                        at.y() + block.height() + 2 * PAD + TITLE);
                box[order.get(i)] = here;
                right = Math.max(right, here.maxX());
                bottom = Math.max(bottom, here.maxY());
            }
            double cost = 0;
            for (Between pair : pairs) {
                int from = index.get(pair.from());
                int to = index.get(pair.to());
                List<Pt> arrow = facing(box[from], box[to], 0);
                Pt a = arrow.getFirst();
                Pt b = arrow.getLast();
                cost += Math.hypot(a.x() - b.x(), a.y() - b.y()) / 900;
                for (int k = 0; k < box.length; k++) if (k != from && k != to) cost += inside(a, b, box[k]) / 10.0;
            }
            double zoom = Math.min(viewWidth / (right + MARGINS), viewHeight / (bottom + MARGINS));
            best = Math.max(best, zoom - 0.09 * cost);
        }
        return best;
    }

    /** How many of 23 points along {@code a}–{@code b} are in {@code box}. */
    private static int inside(Pt a, Pt b, Box box) {
        int count = 0;
        for (int i = 1; i < 24; i++) {
            double x = a.x() + (b.x() - a.x()) * i / 24;
            double y = a.y() + (b.y() - a.y()) * i / 24;
            if (x > box.minX() && x < box.maxX() && y > box.minY() && y < box.maxY()) count++;
        }
        return count;
    }

    /** The map drawn from its blocks: each at its corner, and the arrows between them. */
    private static Laid laid(List<Group> groups, List<Block> blocks, List<Pt> corners, List<Between> pairs) {
        Map<String, Pt> at = new LinkedHashMap<>();
        Map<String, List<Pt>> lines = new LinkedHashMap<>();
        Map<String, Box> boxes = new LinkedHashMap<>();
        Map<String, Box> edges = new HashMap<>();
        double width = 0;
        double height = 0;
        for (int i = 0; i < groups.size(); i++) {
            Block block = blocks.get(i);
            double x = corners.get(i).x() + PAD;
            double y = corners.get(i).y() + PAD + TITLE;
            block.at().forEach((screen, p) -> at.put(screen, new Pt(p.x() + x, p.y() + y)));
            block.lines().forEach((screen, path) -> lines.put(screen, moved(path, x, y)));
            Box around = new Box(x - PAD, y - PAD - TITLE, x + block.width() + PAD, y + block.height() + PAD);
            boolean boxed = groups.size() > 1 && groups.get(i).screens().size() > 1;
            if (boxed) boxes.put(groups.get(i).name(), around);
            // An arrow to a screen with no box runs to its card.
            edges.put(groups.get(i).name(), boxed ? around
                    : new Box(x, y, x + block.width(), y + block.height()));
            width = Math.max(width, around.maxX());
            height = Math.max(height, around.maxY());
        }
        Map<Between, List<Pt>> between = new LinkedHashMap<>();
        for (Between pair : pairs) {
            boolean both = pairs.stream().anyMatch(o -> o.from().equals(pair.to()) && o.to().equals(pair.from()));
            double aside = !both ? 0 : pair.from().compareTo(pair.to()) < 0 ? -APART / 2 : APART / 2;
            between.put(pair, facing(edges.get(pair.from()), edges.get(pair.to()), aside));
        }
        return new Laid(at, boxes, lines, between, width, height);
    }

    private static List<Pt> moved(List<Pt> path, double dx, double dy) {
        return path.stream().map(p -> new Pt(p.x() + dx, p.y() + dy)).toList();
    }

    /** The shortest line from {@code from} to {@code to}, {@code aside} of the middle where they face each other. */
    private static List<Pt> facing(Box from, Box to, double aside) {
        double[] x = nearest(from.minX(), from.maxX(), to.minX(), to.maxX(), aside);
        double[] y = nearest(from.minY(), from.maxY(), to.minY(), to.maxY(), aside);
        return List.of(new Pt(x[0], y[0]), new Pt(x[1], y[1]));
    }

    /** Where two spans are nearest, on each: their ends when apart, the middle of what they share when not. */
    private static double[] nearest(double a0, double a1, double b0, double b1, double aside) {
        if (a1 <= b0) return new double[]{a1, b0};
        if (b1 <= a0) return new double[]{a0, b1};
        double middle = (Math.max(a0, b0) + Math.min(a1, b1)) / 2 + aside;
        return new double[]{middle, middle};
    }

    /** Each block's box's corner: as high as it goes, then as far left, over the blocks before it. */
    private static List<Pt> corners(List<Block> blocks, double width) {
        List<Pt> corners = new ArrayList<>();
        List<double[]> tops = new ArrayList<>(List.of(new double[]{0, 0, Double.MAX_VALUE}));
        for (Block block : blocks) {
            double w = block.width() + 2 * PAD + BETWEEN;
            double h = block.height() + 2 * PAD + TITLE + BETWEEN;
            double x = 0;
            double y = Double.MAX_VALUE;
            for (double[] top : tops) {
                if (top[0] > 0 && top[0] + w > width + BETWEEN) continue;
                double lowest = 0;
                for (double[] over : tops) {
                    if (over[0] < top[0] + w && over[0] + over[2] > top[0]) lowest = Math.max(lowest, over[1]);
                }
                if (lowest < y) {
                    x = top[0];
                    y = lowest;
                }
            }
            corners.add(new Pt(x, y));
            tops = raised(tops, x, w, y + h);
        }
        return corners;
    }

    /** The outline {@code tops} (each a left edge, a height and a width) with {@code w} from {@code x} at {@code y}. */
    private static List<double[]> raised(List<double[]> tops, double x, double w, double y) {
        List<double[]> next = new ArrayList<>();
        for (double[] top : tops) {
            double end = top[0] + top[2];
            if (end <= x || top[0] >= x + w) {
                next.add(top);
                continue;
            }
            if (top[0] < x) next.add(new double[]{top[0], top[1], x - top[0]});
            if (end > x + w) next.add(new double[]{x + w, top[1], end - x - w});
        }
        next.add(new double[]{x, y, w});
        next.sort(Comparator.comparingDouble(t -> t[0]));
        return next;
    }

    // --- one group ---

    /** {@code group}'s screens with the main one first, then those that open the most of the group, then as given. */
    private static Group sorted(Group group, Map<String, Link> mainWays) {
        Map<String, List<String>> kids = kids(group, mainWays);
        List<String> screens = new ArrayList<>(group.screens());
        screens.sort(Comparator.comparing((String s) -> !s.equals(group.name()))
                .thenComparing(s -> -kids.getOrDefault(s, List.of()).size()));
        return new Group(group.name(), screens);
    }

    /** The screens of {@code group} each opens first, in the group's order. */
    private static Map<String, List<String>> kids(Group group, Map<String, Link> mainWays) {
        Map<String, List<String>> kids = new HashMap<>();
        for (String screen : group.screens()) {
            Link way = mainWays.get(screen);
            if (way != null && group.screens().contains(way.from())) {
                kids.computeIfAbsent(way.from(), k -> new ArrayList<>()).add(screen);
            }
        }
        return kids;
    }

    private static List<Block> blocks(List<Group> groups, Map<String, Link> mainWays, double width) {
        return groups.stream().map(g -> block(g, mainWays, width - 2 * PAD)).toList();
    }

    /** {@code group} in the tightest shape near {@link #SHAPE} that {@code most} leaves room for. */
    private static Block block(Group group, Map<String, Link> mainWays, double most) {
        Map<String, List<String>> kids = kids(group, mainWays);
        List<String> roots = group.screens().stream().filter(s -> {
            Link way = mainWays.get(s);
            return way == null || !group.screens().contains(way.from());
        }).toList();
        Block best = null;
        double bestCost = Double.MAX_VALUE;
        for (int columns = 1; columns <= Math.max(1, group.screens().size()); columns++) {
            double limit = columns * (CARD_WIDTH + GAP_X) - GAP_X;
            if (columns > 1 && limit > most) break;
            Block block = rows(roots, kids, limit);
            boolean fits = block.width() <= most;
            double shape = Math.abs(Math.log(block.width() / block.height() / SHAPE));
            double cost = block.width() * block.height() * (1 + 0.35 * shape) * (fits ? 1 : 1000);
            if (cost < bestCost - 1e-9) {
                best = block;
                bestCost = cost;
            }
        }
        return best;
    }

    /** {@code screens}, each with what it opens, side by side in rows no wider than {@code limit}. */
    private static Block rows(List<String> screens, Map<String, List<String>> kids, double limit) {
        Map<String, Pt> at = new LinkedHashMap<>();
        Map<String, List<Pt>> lines = new LinkedHashMap<>();
        double x = 0, y = 0, row = 0, width = 0;
        for (String screen : screens) {
            Block tree = tree(screen, kids, limit);
            if (x > 0 && x + tree.width() > limit) {
                x = 0;
                y += row + GAP_Y;
                row = 0;
            }
            add(tree, x, y, at, lines);
            width = Math.max(width, x + tree.width());
            row = Math.max(row, tree.height());
            x += tree.width() + GAP_X;
        }
        return new Block(at, lines, width, y + row);
    }

    /**
     * {@code screen} at the top left, what it opens in rows at its right, no wider than {@code limit} where it can be.
     * A row ends with a screen that opens others: their lines run above it, where a line to a screen further along
     * would be drawn over them. With no room for a card at its right, they go {@link #below} it instead.
     */
    private static Block tree(String screen, Map<String, List<String>> kids, double limit) {
        if (limit < 2 * CARD_WIDTH + GAP_X) return below(screen, kids, limit);
        Map<String, Pt> at = new LinkedHashMap<>();
        at.put(screen, new Pt(0, 0));
        Map<String, List<Pt>> lines = new LinkedHashMap<>();
        double left = CARD_WIDTH + GAP_X;
        double trunk = CARD_WIDTH + GAP_X / 2;
        double x = left, y = 0, row = 0, width = CARD_WIDTH;
        boolean ended = false;
        List<String> opened = new ArrayList<>(kids.getOrDefault(screen, List.of()));
        // The screens that open nothing first: they fill the rows, and the last of them shares its row.
        opened.sort(Comparator.comparing(kids::containsKey));
        for (String kid : opened) {
            Block block = tree(kid, kids, limit - left);
            if (x > left && (ended || x + block.width() > limit)) {
                x = left;
                y += row + GAP_Y;
                row = 0;
            }
            add(block, x, y, at, lines);
            double above = y - GAP_Y / 2;
            double middle = x + CARD_WIDTH / 2;
            lines.put(kid, x == left && y == 0 ? List.of(new Pt(CARD_WIDTH, OUT), new Pt(x, OUT))
                    : List.of(new Pt(CARD_WIDTH, OUT), new Pt(trunk, OUT), new Pt(trunk, above),
                    new Pt(middle, above), new Pt(middle, y)));
            width = Math.max(width, x + block.width());
            row = Math.max(row, block.height());
            x += block.width() + GAP_X;
            ended = kids.containsKey(kid);
        }
        return new Block(at, lines, width, Math.max(CARD_HEIGHT, y + row));
    }

    /**
     * {@code screen} with what it opens in one column under it. Its lines go down at the right of all but the last of
     * them, clear of the lines those draw at their own right.
     */
    private static Block below(String screen, Map<String, List<String>> kids, double limit) {
        Map<String, Pt> at = new LinkedHashMap<>();
        at.put(screen, new Pt(0, 0));
        Map<String, List<Pt>> lines = new LinkedHashMap<>();
        Map<String, Block> opened = new LinkedHashMap<>();
        for (String kid : kids.getOrDefault(screen, List.of())) opened.put(kid, tree(kid, kids, limit));
        // The widest last, which no line passes.
        List<String> order = new ArrayList<>(opened.keySet());
        order.sort(Comparator.comparingDouble(kid -> opened.get(kid).width()));
        double passed = CARD_WIDTH;
        for (int i = 0; i + 1 < order.size(); i++) passed = Math.max(passed, opened.get(order.get(i)).width());
        double trunk = passed + GAP_X / 2;
        double width = order.isEmpty() ? CARD_WIDTH : trunk;
        double y = CARD_HEIGHT;
        for (String kid : order) {
            y += GAP_Y;
            Block block = opened.get(kid);
            add(block, 0, y, at, lines);
            double above = y - GAP_Y / 2;
            lines.put(kid, List.of(new Pt(CARD_WIDTH, OUT), new Pt(trunk, OUT), new Pt(trunk, above),
                    new Pt(CARD_WIDTH / 2, above), new Pt(CARD_WIDTH / 2, y)));
            width = Math.max(width, block.width());
            y += block.height();
        }
        return new Block(at, lines, width, y);
    }

    private static void add(Block block, double x, double y, Map<String, Pt> at, Map<String, List<Pt>> lines) {
        block.at().forEach((screen, p) -> at.put(screen, new Pt(p.x() + x, p.y() + y)));
        block.lines().forEach((screen, path) -> lines.put(screen, moved(path, x, y)));
    }
}
