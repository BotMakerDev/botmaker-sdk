// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LookedAtTest {

    private static LookedAt at(String... screens) {
        LookedAt looked = new LookedAt();
        List.of(screens).forEach(looked::see);
        return looked;
    }

    @Test
    void backGoesThroughTheScreensLookedAt() {
        LookedAt looked = at("HOME", "TOWN", "TOWN", "GUILD");
        assertEquals(Optional.of("TOWN"), looked.back());
        // What the map answers a pick made by ‹ Back with.
        looked.see("TOWN");
        assertEquals(Optional.of("HOME"), looked.back());
        assertEquals(Optional.empty(), looked.back());
        assertEquals(Optional.of("HOME"), looked.latest(), "the first one is not left");
    }

    @Test
    void aRenamedScreenIsStillGoneBackTo() {
        LookedAt looked = at("SHOP", "HOME");
        looked.rename(new Renamed("SHOP", "STORE"));
        assertEquals(Optional.of("STORE"), looked.before());
    }

    @Test
    void aDeletedScreenIsNeverGoneBackTo() {
        LookedAt looked = at("HOME", "TOWN", "HOME", "GUILD");
        looked.retain(Set.of("HOME", "GUILD"));
        assertEquals(Optional.of("HOME"), looked.back(), "HOME, TOWN, HOME is one HOME once TOWN went");
        assertEquals(Optional.empty(), looked.before());
        looked.retain(Set.of());
        assertEquals(Optional.empty(), looked.latest());
    }
}
