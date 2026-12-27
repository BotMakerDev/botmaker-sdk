// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ButtonList.Group;
import com.botmaker.sdk.plugin.map.ButtonList.Line;
import com.botmaker.sdk.plugin.map.ButtonList.Mark;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A screen's buttons, each once under its part, and how each stands. */
class ButtonListTest {

    private static List<Group> of(ScreenGraph graph, String constant) {
        return ButtonList.of(graph, constant, ScreenParts.of(graph, constant, ScreenPartsTest.boxes()));
    }

    private static List<Line> lines(List<Group> groups) {
        return groups.stream().flatMap(group -> group.lines().stream()).toList();
    }

    private static ScreenGraph shop(MapScreen shop) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("SHOP", shop);
        screens.put("OFFER", screen(Setup.named("Offer").from(ref("SHOP", "offer"))));
        return ScreenGraph.of(screens);
    }

    @Test
    void everyInputIsThereOnce() {
        ScreenGraph map = ScreenPartsTest.map(Setup.named("Home"), ScreenPartsTest.quests());
        List<Group> groups = of(map, "HOME");
        List<PartKey> keys = lines(groups).stream().map(Line::key).toList();
        assertEquals(keys.size(), new HashSet<>(keys).size());
        HashSet<PartKey> all = new HashSet<>(keys);
        groups.forEach(group -> group.part().area().ifPresent(all::add));
        assertEquals(map.screens().get("HOME").allInputs().keySet(), all);
    }

    @Test
    void aSharedPartsButtonsAreUnderItsName() {
        Group bar = of(ScreenPartsTest.map(Setup.named("Home"), ScreenPartsTest.quests()), "HOME").getLast();
        assertEquals("Nav bar", bar.part().name());
        assertEquals(List.of("Home", "Bag"), bar.lines().stream().map(Line::name).toList());
    }

    @Test
    void eachMarkSaysHowItsButtonStands() {
        List<Line> lines = lines(of(shop(screen(Setup.named("Shop"), click("offer"), click("buy"),
                click("vault").locked(picture("padlock")), click("gems").never("spends gems"),
                click("gift").occasional(), click("shut").failed("nothing moved"))), "SHOP"));
        assertEquals(List.of(Mark.WORKS, Mark.UNTRIED, Mark.LOCKED, Mark.NEVER, Mark.COMES_AND_GOES, Mark.BROKEN),
                lines.stream().map(Line::mark).toList());
        assertEquals(Optional.of("OFFER"), lines.getFirst().opens());
        assertFalse(Mark.LOCKED.asks(), "a locked button is nothing to do");
        assertTrue(Mark.UNTRIED.asks() && Mark.BROKEN.asks());
    }

    @Test
    void theOrderStaysWhenAButtonIsAdded() {
        MapScreen shop = screen(Setup.named("Shop"), click("offer"), click("buy"));
        assertEquals(List.of("Offer", "Buy"), lines(of(shop(shop), "SHOP")).stream().map(Line::name).toList());
        assertEquals(List.of("Offer", "Buy", "Arrow"), lines(of(shop(shop.withInput("arrow", click("arrow"))),
                "SHOP")).stream().map(Line::name).toList());
    }
}
