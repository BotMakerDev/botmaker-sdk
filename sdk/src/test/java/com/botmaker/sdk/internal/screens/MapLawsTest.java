// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapForm.Kind;
import com.botmaker.sdk.internal.screens.MapForm.PartForm;
import com.botmaker.sdk.internal.screens.MapForm.ScreenForm;
import com.botmaker.sdk.internal.screens.MapForm.WayForm;
import com.botmaker.sdk.internal.screens.ScreenGraph.Presence;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The map's rules alone, over a form built by hand: no reader, no evaluated input, no Java. */
class MapLawsTest {

    private static PartTraits traits(boolean tried, boolean occasional, Optional<String> picture) {
        return new PartTraits(Optional.empty(), false, tried, false, Optional.empty(), false, false, false,
                occasional, picture);
    }

    private static PartForm<String> button(String picture, boolean tried) {
        return new PartForm<>(picture, Kind.BUTTON, traits(tried, false, Optional.of(picture)), List.of(), false);
    }

    private static ScreenForm<String, String> screen(String constant, boolean start, Map<PartKey, PartForm<String>> parts,
                                                     List<WayForm<String>> ways, Optional<InputAt> back) {
        return new ScreenForm<>(constant, false, start, false, true, parts, List.of(), ways, !ways.isEmpty(), back,
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Setup.LOADS, Optional.empty());
    }

    private static final MapLaws<String, String> LAWS;

    static {
        Map<PartKey, PartForm<String>> home = new LinkedHashMap<>();
        home.put(PartKey.own("market"), button("market", false));
        home.put(PartKey.own("stalls"), new PartForm<>("stalls", Kind.STRIP,
                traits(false, true, Optional.of("stall_a")), List.of("stall_a"), false));
        home.put(PartKey.own("stallA"), button("stall_a", false));
        home.put(PartKey.own("help"), button("help", false));
        home.put(PartKey.own("gold"), new PartForm<>("gold", Kind.OTHER, PartTraits.NONE, List.of(), false));
        Map<PartKey, PartForm<String>> market = new LinkedHashMap<>();
        market.put(PartKey.own("close"), button("close_x", false));
        market.put(PartKey.own("claim"), button("claim", true));
        Map<String, ScreenForm<String, String>> screens = new LinkedHashMap<>();
        screens.put("HOME", screen("HOME", true, home, List.of(), Optional.empty()));
        screens.put("MARKET", screen("MARKET", false, market,
                List.of(new WayForm<>(Optional.of(InputAt.of("HOME", "market")), Optional.empty(), false, "via market")),
                Optional.of(InputAt.of("MARKET", "close"))));
        LAWS = MapLaws.of(new MapForm<>(screens, Map.of(), true));
    }

    @Test
    void theTreeAndTheLeadsComeFromTheWaysIn() {
        assertEquals(Optional.of("HOME"), LAWS.root());
        assertEquals(Optional.of("HOME"), LAWS.parent("MARKET"));
        assertEquals(Optional.of("MARKET"), LAWS.opens("HOME", PartKey.own("market")));
        assertEquals("via market", LAWS.leads("HOME", PartKey.own("market")).getFirst().way().held(),
                "the way carried as its reader holds it");
    }

    @Test
    void aMemberComesAndGoesAsItsStripDoes() {
        assertFalse(LAWS.fields("HOME").contains("gold"), "a part that is no input is no field");
        assertTrue(LAWS.input("HOME", "stallA").orElseThrow().occasional());
        assertEquals(List.of("stalls", "stallA"), LAWS.unseen("HOME"));
        assertEquals(List.of("help"), LAWS.untried("HOME"));
        assertTrue(LAWS.isInfo("HOME", "help"));
        assertEquals(InputStatus.LINKED, LAWS.status("HOME", "market"));
    }

    @Test
    void theWayBackIsAnEdgeAndDoneFollows() {
        assertTrue(LAWS.isBack("MARKET", PartKey.own("close")));
        assertEquals(Optional.of("close_x"), LAWS.wayOut("MARKET"));
        assertTrue(LAWS.edges().stream().anyMatch(e -> e.back() && e.from().equals("MARKET") && e.to().equals("HOME")
                && e.field().equals(Optional.of("close"))));
        assertTrue(LAWS.done("MARKET"));
        assertFalse(LAWS.done("HOME"));
        assertEquals(Presence.ALWAYS, LAWS.presence("MARKET"));
    }
}
