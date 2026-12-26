// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A setup states what kind of screen it is once, and the groups it holds survive every chain method. */
class SetupKindTest {

    private static final Screen HOME = new Screen() {
        @Override
        public Setup setup() {
            return Setup.named("Home");
        }
    };

    private static Setup base() {
        return Setup.named("Gear");
    }

    @Test
    void overlayClearsStartAndTab() {
        Setup overlay = base().start().tab().overlay();

        assertEquals(Kind.OVERLAY, overlay.kind());
        assertTrue(overlay.isOverlay());
        assertFalse(overlay.isStart());
        assertFalse(overlay.isTab());
    }

    @SuppressWarnings("removal")
    @Test
    void aPanelIsAnOverlay() {
        assertEquals(base().overlay(), base().panelOf(HOME));
        assertEquals(base().start(), base().start().panelOf(null));
        assertEquals(Kind.OVERLAY, new Setup("Gear", new Kind.Inside(HOME, false), null, null, null, null, null, null,
                null, null).kind());
        assertEquals(Kind.TAB, new Setup("Gear", new Kind.Inside(HOME, true), null, null, null, null, null, null,
                null, null).kind());
        assertNull(base().panelOf(HOME).panelOf());
        assertFalse(base().panelOf(HOME).isPanel());
    }

    @SuppressWarnings("removal")
    @Test
    void aPopupIsAnOverlay() {
        assertEquals(base().overlay(), base().popup());
        assertEquals(Kind.OVERLAY, new Setup("Gear", Kind.POPUP, null, null, null, null, null, null, null,
                null).kind());
        assertTrue(base().overlay().isPopup());
        assertEquals(Kind.PAGE, base().overlay().notPopup().kind());
        assertEquals(Kind.TAB, new Setup("Gear", new Kind.Inside(null, true), null, null, null, null, null, null, null,
                null).kind());
    }

    @Test
    void startClearsOverlayAndTab() {
        Setup start = base().overlay().start();

        assertEquals(Kind.START, start.kind());
        assertFalse(start.isOverlay());
        assertTrue(base().tab().start().isStart());
        assertFalse(base().tab().start().isTab());
    }

    @Test
    void aTabIsATabUntilItIsNone() {
        Setup tab = base().tab();

        assertEquals(Kind.TAB, tab.kind());
        assertTrue(tab.isTab());
        assertEquals(Kind.PAGE, tab.notTab().kind());
        assertEquals(Kind.OVERLAY, base().overlay().notTab().kind());
    }

    @Test
    void notOverlayAndNotStartOnlyUndoTheirOwnKind() {
        assertEquals(Kind.PAGE, base().overlay().notOverlay().kind());
        assertEquals(Kind.START, base().start().notOverlay().kind());
        assertEquals(Kind.PAGE, base().start().notStart().kind());
        assertEquals(Kind.OVERLAY, base().overlay().notStart().kind());
    }

    @Test
    void eachChainMethodKeepsTheGroups() {
        Setup full = base().notes("n").reached(Reached.SURVEYED).owes(List.of("x")).loads(Duration.ofSeconds(5))
                .says("wait").needsYou(NeedsYou.ELSEWHERE).alsoFrom(List.of());

        Setup named = full.name("Other").overlay().notOverlay().tab().notTab().route("/a").examples(List.of("/a"));

        assertEquals("n", named.notes());
        assertEquals(Reached.SURVEYED, named.reached());
        assertEquals(List.of("x"), named.owes());
        assertEquals(Duration.ofSeconds(5), named.loads());
        assertEquals("wait", named.says());
        assertEquals(NeedsYou.ELSEWHERE, named.needsYou());
        assertEquals("Other", named.name());
        assertEquals(Kind.PAGE, named.kind());
    }

    @Test
    void everyGroupFieldReadsBackWhatWasSet() {
        com.botmaker.sdk.api.geometry.Point card = new com.botmaker.sdk.api.geometry.Point(3, 4);
        Setup s = base().takes(Duration.ofSeconds(2)).shot("screens/G.png").at(card).allCut().alsoFrom(List.of())
                .says("hi").needsYou(NeedsYou.ELSEWHERE);

        assertEquals(Duration.ofSeconds(2), s.takes());
        assertEquals("screens/G.png", s.shot());
        assertEquals(card, s.at());
        assertTrue(s.isAllCut());
        assertEquals("hi", s.says());
        assertEquals(NeedsYou.ELSEWHERE, s.needsYou());
        assertNull(s.refuses());
        assertNull(s.shows());
        assertNull(s.back());
        assertNull(s.from());
        assertTrue(s.alsoFrom().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new Kind.Inside(null, false));
    }

    @Test
    void namingAWayDoesNotResetRunBehaviour() {
        Setup s = base().loads(Duration.ofSeconds(7)).notes("kept").back(null).from((Input) null).start();

        assertEquals(Duration.ofSeconds(7), s.loads());
        assertEquals("kept", s.notes());
    }
}
