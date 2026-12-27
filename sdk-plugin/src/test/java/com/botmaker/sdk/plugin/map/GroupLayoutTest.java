// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.toolkit.graph.GraphLayout.Box;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Pt;
import com.botmaker.sdk.plugin.map.GroupLayout.Between;
import com.botmaker.sdk.plugin.map.GroupLayout.Laid;
import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import com.botmaker.sdk.plugin.map.ScreenClusters.Group;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupLayoutTest {

    private static final double W = GroupLayout.CARD_WIDTH;
    private static final double H = GroupLayout.CARD_HEIGHT;

    private static Link way(String from, String to) {
        return new Link(from, to, "x", null, true, false, "", "");
    }

    /** A map with the groups its links make, laid out for a window. */
    private record Drawn(List<Group> groups, Map<String, Link> main, Laid laid) {

        static Drawn of(List<String> screens, List<Link> links, double viewWidth, double viewHeight) {
            Map<String, Link> main = MainWays.of(links, screens, screens.getFirst());
            GroupLayout.Arranged arranged = GroupLayout.arranged(
                    ScreenClusters.all(screens, links, Set.of(), main, screens.getFirst()), main, screens.getFirst(),
                    viewWidth, viewHeight);
            return new Drawn(arranged.groups(), main, GroupLayout.place(arranged.groups(), main, arranged.width()));
        }
    }

    /** {@code count} screens, each opened from one of the screens just before it, as a game's menus are, and back. */
    private static Drawn game(int count, long seed, double viewWidth, double viewHeight) {
        Random random = new Random(seed);
        List<String> screens = new ArrayList<>(List.of("HOME"));
        List<Link> links = new ArrayList<>();
        for (int i = 1; i < count; i++) {
            String from = screens.get(Math.max(0, i - 1 - random.nextInt(12)));
            screens.add("S" + i);
            links.add(way(from, "S" + i));
            links.add(new Link("S" + i, from, null, null, false, true, "", ""));
            if (i % 5 == 0) links.add(new Link("S" + i, screens.get(random.nextInt(i)), "y", null, false, false, "", ""));
        }
        return Drawn.of(screens, links, viewWidth, viewHeight);
    }

    @Test
    void aMapOf150ScreensHasNoCardOnAnotherAndNoLineOverAnother() {
        for (long seed = 0; seed < 6; seed++) checked(game(150, seed, 1440, 860), 150);
    }

    @Test
    void aMapOfThreeScreensIsOneGroupWithNoBox() {
        Drawn drawn = game(3, 1, 1440, 860);
        checked(drawn, 3);
        assertEquals(Map.of(), drawn.laid().boxes());
        assertEquals(Map.of(), drawn.laid().between());
    }

    @Test
    void oneScreenAloneIsPlaced() {
        Drawn drawn = Drawn.of(List.of("HOME"), List.of(), 1440, 860);
        assertEquals(1, drawn.laid().at().size());
        assertTrue(drawn.laid().width() > W && drawn.laid().height() > H);
        assertEquals(new Laid(Map.of(), Map.of(), Map.of(), Map.of(), 0, 0), GroupLayout.place(List.of(), Map.of(), 900));
    }

    @Test
    void theSameMapGivesTheSamePlaces() {
        assertEquals(game(90, 3, 1440, 860).laid(), game(90, 3, 1440, 860).laid());
    }

    @Test
    void theFirstScreensGroupIsAtTheTopLeft() {
        Drawn drawn = game(150, 2, 1440, 860);
        assertTrue(drawn.groups().getFirst().screens().contains("HOME"));
        Box first = drawn.laid().boxes().get(drawn.groups().getFirst().name());
        assertEquals(0, first.minX());
        assertEquals(0, first.minY());
    }

    /** Whatever the window, fitting the map's width leaves its names at 11 px or more. */
    @Test
    void namesStayReadableAtTheMapsWidth() {
        for (double view : new double[]{420, 900, 1440, 2500}) {
            for (int count : new int[]{3, 30, 150}) {
                Drawn drawn = game(count, 4, view, 700);
                checked(drawn, count);
                Laid laid = drawn.laid();
                assertTrue(view / (laid.width() + GroupLayout.MARGINS) >= GroupLayout.LEAST_ZOOM - 1e-9,
                        count + " screens in " + view + " are " + laid.width() + " wide");
            }
        }
        List<String> chain = new ArrayList<>();
        List<Link> links = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            chain.add("S" + i);
            if (i > 0) links.add(way("S" + (i - 1), "S" + i));
        }
        Map<String, Link> main = MainWays.of(links, chain, "S0");
        Laid laid = GroupLayout.place(List.of(new Group("S0", chain)), main, 420);
        assertTrue(laid.width() <= 420, "a chain goes on below when it has no room beside: " + laid.width());
    }

    @Test
    void twoGroupsAreJoinedByOneArrowWithTheScreensItOpens() {
        List<Group> groups = List.of(new Group("HOME", List.of("HOME", "BAG")),
                new Group("SHOP", List.of("SHOP", "OFFER", "SALE")));
        Map<String, Link> main = Map.of("BAG", way("HOME", "BAG"), "SHOP", way("HOME", "SHOP"),
                "OFFER", way("HOME", "OFFER"), "SALE", way("OFFER", "SALE"));
        Laid laid = GroupLayout.place(groups, main, 900);
        assertEquals(List.of(new Between("HOME", "SHOP", 2)), List.copyOf(laid.between().keySet()));
        assertEquals(Set.of("BAG", "SALE"), laid.lines().keySet(), "a line is inside a group");
        List<Pt> arrow = laid.between().values().iterator().next();
        Box home = laid.boxes().get("HOME");
        Box shop = laid.boxes().get("SHOP");
        assertEquals(home.maxX(), arrow.getFirst().x(), "from the edge of one box");
        assertEquals(shop.minX(), arrow.getLast().x(), "to the edge of the other");
    }

    @Test
    void arrowsBothWaysBetweenTwoGroupsRunApart() {
        List<Group> groups = List.of(new Group("A", List.of("A", "B")), new Group("C", List.of("C", "D")));
        Map<String, Link> main = Map.of("C", way("A", "C"), "B", way("D", "B"));
        List<List<Pt>> arrows = List.copyOf(GroupLayout.place(groups, main, 900).between().values());
        assertEquals(2, arrows.size());
        assertTrue(Math.abs(arrows.get(0).getFirst().y() - arrows.get(1).getFirst().y()) > 15, arrows.toString());
    }

    /** A screen a run adds joins its group: the boxes keep their order, and those before its own their places. */
    @Test
    void aScreenAddedMovesNoBoxBeforeItsOwn() {
        Drawn drawn = game(60, 5, 1440, 860);
        List<Group> before = drawn.groups();
        Group last = before.getLast();
        List<String> screens = new ArrayList<>();
        before.forEach(g -> screens.addAll(g.screens()));
        screens.add("NEW");
        Map<String, Link> main = new LinkedHashMap<>(drawn.main());
        main.put("NEW", way(last.screens().getFirst(), "NEW"));
        List<Group> after = ScreenClusters.kept(before, screens, main, "HOME");
        assertEquals("NEW", after.getLast().screens().getLast());
        double width = 1300;
        Laid was = GroupLayout.place(before, drawn.main(), width);
        Laid now = GroupLayout.place(after, main, width);
        for (Group group : before.subList(0, before.size() - 1)) {
            for (String screen : group.screens()) assertEquals(was.at().get(screen), now.at().get(screen));
        }
    }

    @Test
    void aSmallResizeKeepsTheWidth() {
        Drawn drawn = game(80, 6, 1440, 860);
        double width = GroupLayout.width(drawn.groups(), drawn.main(), 0, 1440, 860);
        assertEquals(width, GroupLayout.width(drawn.groups(), drawn.main(), width, 1420, 840));
        assertTrue(GroupLayout.width(drawn.groups(), drawn.main(), width, 600, 1400) < width, "a window made tall");
    }

    private static void checked(Drawn drawn, int count) {
        Laid laid = drawn.laid();
        assertEquals(count, laid.at().size());
        List<Map.Entry<String, Pt>> cards = List.copyOf(laid.at().entrySet());
        for (int i = 0; i < cards.size(); i++) {
            Pt a = cards.get(i).getValue();
            for (int j = i + 1; j < cards.size(); j++) {
                Pt b = cards.get(j).getValue();
                assertFalse(Math.abs(a.x() - b.x()) < W && Math.abs(a.y() - b.y()) < H,
                        cards.get(i).getKey() + " is on " + cards.get(j).getKey());
            }
        }
        List<Box> boxes = List.copyOf(laid.boxes().values());
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                Box a = boxes.get(i);
                Box b = boxes.get(j);
                assertFalse(a.minX() < b.maxX() && b.minX() < a.maxX() && a.minY() < b.maxY() && b.minY() < a.maxY());
            }
        }
        Set<String> cross = new HashSet<>();
        List<String> ends = List.copyOf(laid.lines().keySet());
        for (int i = 0; i < ends.size(); i++) {
            for (int j = i + 1; j < ends.size(); j++) {
                // Two lines from one screen share their start.
                if (drawn.main().get(ends.get(i)).from().equals(drawn.main().get(ends.get(j)).from())) continue;
                if (touch(laid.lines().get(ends.get(i)), laid.lines().get(ends.get(j)))) {
                    cross.add(ends.get(i) + " and " + ends.get(j));
                }
            }
        }
        assertEquals(Set.of(), cross);
        laid.lines().forEach((end, line) -> cards.forEach(card -> {
            if (card.getKey().equals(end) || card.getKey().equals(drawn.main().get(end).from())) return;
            Pt at = card.getValue();
            assertFalse(touch(line, List.of(at, new Pt(at.x() + W, at.y()), new Pt(at.x() + W, at.y() + H),
                    new Pt(at.x(), at.y() + H), at)), "the line to " + end + " runs over " + card.getKey());
        }));
    }

    /** Whether two paths of level and upright runs cross or run along each other. */
    private static boolean touch(List<Pt> a, List<Pt> b) {
        for (int i = 1; i < a.size(); i++) {
            for (int j = 1; j < b.size(); j++) {
                if (meets(a.get(i - 1).x(), a.get(i).x(), b.get(j - 1).x(), b.get(j).x())
                        && meets(a.get(i - 1).y(), a.get(i).y(), b.get(j - 1).y(), b.get(j).y())) return true;
            }
        }
        return false;
    }

    private static boolean meets(double a0, double a1, double b0, double b1) {
        return Math.min(a0, a1) <= Math.max(b0, b1) && Math.min(b0, b1) <= Math.max(a0, a1);
    }
}
