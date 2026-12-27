// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenParts.Frame;
import com.botmaker.sdk.plugin.map.ScreenParts.Kind;
import com.botmaker.sdk.plugin.map.ScreenParts.Part;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.list;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The parts a screen is made of, and the frame each has on its picture. */
class ScreenPartsTest {

    static final PartKey HOME_TAB = PartKey.of("NAV_BAR", "home");
    static final PartKey BAG_TAB = PartKey.of("NAV_BAR", "bag");
    static final PartKey LIST = PartKey.own("quest1_list");

    /** Home: a bar of two tabs at the bottom, a list of three quests in the middle, a gate at the top. */
    static ScreenGraph map(Setup setup, Scrolling quests) {
        Map<String, Input> tabs = new LinkedHashMap<>();
        tabs.put("home", click("nav_home").tried());
        tabs.put("bag", click("nav_bag"));
        MapGroup bar = ShotLayersTest.group("Nav bar", tabs);
        MapScreen home = screen(setup, click("gate"), quests, click("quest1"), click("quest2"), click("quest3"))
                .withGroup("NAV_BAR", bar);
        return ScreenGraph.of(Map.of("HOME", home), Map.of("NAV_BAR", bar));
    }

    static Scrolling quests() {
        return list(Scroll.wheel(-5), List.of(picture("quest1"), picture("quest2"), picture("quest3")));
    }

    static Map<PartKey, Rect> boxes() {
        Map<PartKey, Rect> boxes = new LinkedHashMap<>();
        boxes.put(HOME_TAB, new Rect(10, 900, 50, 40));
        boxes.put(BAG_TAB, new Rect(100, 890, 50, 40));
        boxes.put(PartKey.own("quest1"), new Rect(20, 300, 200, 60));
        boxes.put(PartKey.own("quest2"), new Rect(20, 400, 200, 60));
        boxes.put(PartKey.own("gate"), new Rect(300, 20, 40, 40));
        boxes.put(LIST, new Rect(0, 0, 400, 1000));
        return boxes;
    }

    private static Part one(List<Part> parts, Kind kind) {
        return parts.stream().filter(part -> part.kind() == kind).findFirst().orElseThrow();
    }

    @Test
    void aSharedBarIsFramedAroundItsButtons() {
        Part bar = one(ScreenParts.of(map(Setup.named("Home"), quests()), "HOME", boxes()), Kind.SHARED);
        assertEquals("Nav bar", bar.name());
        assertEquals(Optional.of(new Frame(new Rect(10, 890, 140, 50), true)), bar.frame());
    }

    @Test
    void aBarWithOneButtonOnThePictureHasNoFrame() {
        Map<PartKey, Rect> boxes = boxes();
        boxes.remove(BAG_TAB);
        Part bar = one(ScreenParts.of(map(Setup.named("Home"), quests()), "HOME", boxes), Kind.SHARED);
        assertEquals(Optional.empty(), bar.frame());
        assertEquals(1, bar.elsewhere());
    }

    @Test
    void aSurveyedAreaHasItsOwnBox() {
        Map<PartKey, Rect> boxes = boxes();
        boxes.put(LIST, new Rect(0, 200, 400, 500));
        Part list = one(ScreenParts.of(map(Setup.named("Home"), quests().content("quests.png")), "HOME", boxes),
                Kind.SCROLLS);
        assertEquals(Optional.of(new Frame(new Rect(0, 200, 400, 500), false)), list.frame());
        assertEquals(Optional.of(LIST), list.area());
    }

    @Test
    void anAreaNotSurveyedIsFramedAroundItsButtons() {
        Part list = one(ScreenParts.of(map(Setup.named("Home"), quests()), "HOME", boxes()), Kind.SCROLLS);
        assertEquals(Optional.of(new Frame(new Rect(20, 300, 200, 160), true)), list.frame());
        assertEquals(1, list.elsewhere(), "quest3 is not on this picture");
    }

    @Test
    void theOpenTabIsSaidOnlyWhenTheMapSaysIt() {
        assertEquals(Optional.empty(), one(ScreenParts.of(map(Setup.named("Home"), quests()), "HOME", boxes()),
                Kind.SHARED).open());
        assertEquals(Optional.of(HOME_TAB), one(ScreenParts.of(map(Setup.named("Home")
                .selected(ref("NAV_BAR", "home")), quests()), "HOME", boxes()), Kind.SHARED).open());
    }

    @Test
    void partsGoDownThePictureAndHoldEachButtonOnce() {
        List<Part> parts = ScreenParts.of(map(Setup.named("Home"), quests()), "HOME", boxes());
        assertEquals(List.of(Kind.ONLY_HERE, Kind.SCROLLS, Kind.SHARED), parts.stream().map(Part::kind).toList());
        List<PartKey> all = new ArrayList<>();
        parts.forEach(part -> all.addAll(part.buttons()));
        assertEquals(List.of(PartKey.own("gate"), PartKey.own("quest1"), PartKey.own("quest2"), PartKey.own("quest3"),
                HOME_TAB, BAG_TAB), all);
    }

    @Test
    void aSharedButtonThatScrollsIsListedUnderItsBarOnly() {
        Scrolling both = list(Scroll.wheel(-5), List.of(picture("quest1"), picture("nav_bag")));
        List<Part> parts = ScreenParts.of(map(Setup.named("Home"), both), "HOME", boxes());
        assertEquals(List.of(PartKey.own("quest1")), one(parts, Kind.SCROLLS).buttons());
        assertEquals(Optional.of(new Frame(new Rect(20, 300, 200, 630), true)), one(parts, Kind.SCROLLS).frame());
        assertEquals(List.of(HOME_TAB, BAG_TAB), one(parts, Kind.SHARED).buttons());
    }

    @Test
    void aScreenWithNoPartHasTheRestOnly() {
        ScreenGraph map = ScreenGraph.of(Map.of("SHOP", screen("Shop"), "BAG", screen("Bag", click("use"))));
        assertEquals(List.of(new Part(Kind.ONLY_HERE, "This screen only", List.of(), Optional.empty(),
                Optional.empty(), 0, Optional.empty())), ScreenParts.of(map, "SHOP", Map.of()));
        assertEquals(List.of(PartKey.own("use")), ScreenParts.of(map, "BAG", Map.of()).getFirst().buttons());
        assertEquals(List.of(), ScreenParts.of(map, "GONE", Map.of()));
    }

    @Test
    void aFieldReadsAsWords() {
        assertEquals("Beer buy", ScreenParts.plain("beerBuy"));
        assertEquals("Link google", ScreenParts.plain("LINK_GOOGLE"));
    }
}
