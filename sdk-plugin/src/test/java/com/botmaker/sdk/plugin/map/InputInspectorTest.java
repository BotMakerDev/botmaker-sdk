// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.params.RecordPartTest;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.plugin.pictures.InputExprs;
import com.botmaker.sdk.plugin.map.InputInspector.Result;
import com.botmaker.sdk.plugin.map.InputInspector.ScrollKind;
import com.botmaker.sdk.plugin.map.InputInspector.TreeScroll;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the picked input's editors write, as plain values. */
class InputInspectorTest {

    private static final Look OFF = Look.of(MapFixtures.picture("buy_off"), State.DISABLED);
    private static final Look BADGE = Look.of(MapFixtures.picture("buy_badge"), MapFixtures.BADGE);
    private static final Look PICKED = Look.of(MapFixtures.picture("buy_on"), State.SELECTED);

    @Test
    void aLookMovesTakesAnotherStateOrGoes() {
        List<Look> looks = List.of(OFF, BADGE, PICKED);
        assertEquals(List.of(BADGE, OFF, PICKED), InputInspector.moved(looks, 0, 1));
        assertEquals(List.of(PICKED, OFF, BADGE), InputInspector.moved(looks, 2, 0));
        assertEquals(looks, InputInspector.moved(looks, 0, -1), "nothing above the first");
        assertEquals(looks, InputInspector.moved(looks, 2, 3), "nothing below the last");
        assertEquals(List.of(OFF, PICKED), InputInspector.without(looks, 1));
        assertEquals(List.of(OFF, Look.of(BADGE.picture(), MapFixtures.MAXED), PICKED),
                InputInspector.restated(looks, 1, MapFixtures.MAXED));
    }

    @Test
    void theResultShownIsWhatTheInputDid() {
        Button buy = MapFixtures.click("buy");
        assertEquals(Result.UNTRIED, Result.of(buy, false));
        assertEquals(Result.NOTHING, Result.of(buy.tried(), false));
        assertEquals(Result.LEAVES, Result.of(buy.leaving(), false));
        assertEquals(Result.OPENS, Result.of(buy, true), "a way it opens says it first");
    }

    @Test
    void aWayPickIsWrittenAsItsFactoryWritesIt() {
        assertEquals(Pick.untilNone(), InputInspector.wayPick(Pick.Mode.UNTIL_NONE, 3, Order.WEST),
                "until none counts from the north, of no copy");
        assertEquals(Pick.each(Order.EAST), InputInspector.wayPick(Pick.Mode.EACH, 3, Order.EAST));
        assertEquals(Pick.nth(3, Order.EAST), InputInspector.wayPick(Pick.Mode.NTH, 3, Order.EAST));
        assertEquals(Pick.first(Order.SOUTH), InputInspector.wayPick(Pick.Mode.FIRST, 3, Order.SOUTH));
    }

    @Test
    void aStripsScrollIsTheWheelADragOrNone() {
        assertEquals(Scroll.wheel(-5), InputInspector.scrollOf(ScrollKind.WHEEL, -5, Order.EAST, 300, 500));
        assertEquals(Scroll.drag(Order.WEST, 300, Duration.ofMillis(500)),
                InputInspector.scrollOf(ScrollKind.DRAG, -5, Order.WEST, 300, 500));
        assertEquals(Order.NORTH, InputInspector.scrollOf(ScrollKind.DRAG, 0, Order.CENTER, 300, 500).drag(),
                "a drag goes toward a side");
        assertFalse(InputInspector.scrollOf(ScrollKind.NONE, -5, Order.EAST, 300, 500).moves(), "none: the strip off");
        assertEquals(ScrollKind.WHEEL, ScrollKind.of(Scroll.wheel(3).step(120)));
        assertEquals(ScrollKind.DRAG, ScrollKind.of(Scroll.drag(Order.NORTH, 200, Duration.ZERO)));
        assertEquals(ScrollKind.NONE, ScrollKind.of(Scroll.wheel(0)));
        assertEquals(ScrollKind.NONE, ScrollKind.of(null));
    }

    @Test
    void aNewAreaTakesOnlyAButtonInNoneNorInAStripOrTree() {
        Button tavern = MapFixtures.click("tavern");
        Button arena = MapFixtures.click("arena");
        Button guild = MapFixtures.click("guild");
        Button rune = MapFixtures.click("rune");
        MapScreen home = MapFixtures.screen("Home", tavern, arena, guild, rune, Hotkey.of(Key.Q),
                Strip.of(Scroll.wheel(-5), List.of(tavern.picture(), arena.picture())),
                Tree.of(List.of(Node.of(rune.picture()))));
        assertEquals(List.of(guild.picture()), InputInspector.joinable(home));
        assertEquals(List.of(), InputInspector.joinable(null));
        MapScreen held = MapFixtures.screen("Home", tavern, arena, guild,
                Scrolling.of(Area.ofFrame(0, 0, 1, 1), Scroll.wheel(-5)).members(List.of(tavern.picture()))
                        .places(List.of(Inside.of(arena.picture(), 0.5, 0.5))));
        assertEquals(List.of(guild.picture()), InputInspector.joinable(held), "held by the area, or placed in it");
        assertEquals(List.of("b", "a", "c"), InputInspector.moved(List.of("a", "b", "c"), 0, 1), "members move too");
    }

    @Test
    void aTreesScrollIsADragTheWheelOrNoneAndKeepsItsTraits() {
        Tree tree = Tree.of(List.of(Node.of(MapFixtures.picture("a")))).dragged().occasional();
        assertEquals(TreeScroll.DRAG, TreeScroll.of(tree));
        Tree wheel = InputInspector.scrolled(tree, TreeScroll.WHEEL, -3);
        assertEquals(TreeScroll.WHEEL, TreeScroll.of(wheel));
        assertEquals(-3, wheel.wheel());
        assertFalse(wheel.isDragged());
        assertTrue(wheel.isOccasional(), "its traits stay");
        Tree fits = InputInspector.scrolled(wheel, TreeScroll.NONE, -3);
        assertEquals(TreeScroll.NONE, TreeScroll.of(fits));
        assertFalse(fits.scrolls(), "a tree that fits is still a tree, scrolled by nothing");
        assertEquals(0, InputInspector.scrolled(tree, TreeScroll.DRAG, -3).wheel(), "notches are the wheel's");
    }

    @Test
    void aNodeSaysWhatUnlocksItAndWhereItSits() {
        ImageTemplate a = MapFixtures.picture("a");
        assertEquals("No line leads to it; no offset written on it.", InputInspector.nodeSaid(Node.of(a)));
        assertEquals("Unlocked by a; placed (1.2, -0.6) from a.", InputInspector.nodeSaid(Node.of(
                MapFixtures.picture("b")).after(List.of(a)).beside(List.of(Beside.of(a, 1.2, -0.6)))));
    }

    @Test
    void aKeyAnotherHotkeyOfTheScreenHasIsTaken() {
        MapScreen home = MapFixtures.screen("Home", Hotkey.of(Key.Q), MapFixtures.click("buy"));
        String q = MapFixtures.fieldOf(Hotkey.of(Key.Q));
        assertEquals(Optional.of(q), InputInspector.keyTaken(home, null, Combo.of(Key.Q)));
        assertEquals(Optional.of(q), InputInspector.keyTaken(home, null, Combo.of(Key.Q).held(Duration.ofMillis(300))),
                "held or not, they are the same keys");
        assertEquals(Optional.empty(), InputInspector.keyTaken(home, q, Combo.of(Key.Q)), "its own key is its own");
        assertEquals(Optional.empty(), InputInspector.keyTaken(home, null, Combo.of(Key.W)));
        assertEquals(Optional.empty(), InputInspector.keyTaken(home, null, Combo.of(Key.CTRL, Key.Q)));
    }

    /** The text field editor writes no typing when unticked, and the body's text when its box is blank. */
    @Test
    void aFieldsTextIsItsOwnOrTheBodys() {
        assertNull(InputInspector.typingOf(null, false, "Dragons", true, true), "unticked: only clicked");
        assertEquals(new Typing(Words.of("Dragons"), true, false),
                InputInspector.typingOf(null, true, "Dragons", true, false));
        assertEquals(new Typing(null, false, true), InputInspector.typingOf(null, true, "  ", false, true));
        Typing secret = TextField.of(new ImageTemplate("images/password.png"))
                .typesSecret(RecordPartTest.Login::password).typing();
        assertEquals(secret.with(true, true), InputInspector.typingOf(secret, true, "", true, true),
                "a field typing a parameter keeps it while no text is given");
        assertEquals(new Typing(Words.of("x"), false, false), InputInspector.typingOf(secret, true, "x", false, false));
        assertEquals("types \"Dragons\", then Enter",
                ScreenCards.fieldTrait(TextField.of(MapFixtures.picture("search")).types(Words.of("Dragons"))
                        .submitting().button()));
        assertEquals("types the body's text",
                ScreenCards.fieldTrait(TextField.of(MapFixtures.picture("search")).typed().button()));
    }

    /**
     * The drag editor writes no drag when unticked or with nothing picked, else its drop by kind and its time; an
     * area is the one the drag has, never picked here.
     */
    @Test
    void aDragIsLetGoOnAPictureOrInAnArea() {
        Area end = MapFixtures.area("slider", 4, 0, 1, 1);
        assertNull(InputInspector.dropOf(false, InputInspector.DropKind.PICTURE, "slot", 400, null), "unticked: pressed");
        assertNull(InputInspector.dropOf(true, InputInspector.DropKind.AREA, " ", 400, end), "nothing picked yet");
        assertEquals(new InputInspector.Drop("slot", null, Duration.ofMillis(900)),
                InputInspector.dropOf(true, InputInspector.DropKind.PICTURE, " slot ", 900, null));
        assertEquals(new InputInspector.Drop(null, end, Duration.ofMillis(400)),
                InputInspector.dropOf(true, InputInspector.DropKind.AREA, end.said(), 400, end));
        assertNull(InputInspector.dropOf(true, InputInspector.DropKind.AREA, "x", 400, null),
                "no area to keep: none is made here");
        assertEquals("dragged onto slot", ScreenCards.dragTrait(MapFixtures.click("card")
                .dragsOnto(MapFixtures.picture("slot"))));
        assertEquals("dragged onto slot, 900 ms", ScreenCards.dragTrait(MapFixtures.click("card")
                .dragsOnto(MapFixtures.picture("slot")).dragTime(Duration.ofMillis(900))));
    }

    /** The hotkey editor changes only what it was told: the keys' order and the keys it shows no tick for stay. */
    @Test
    void aHotkeysKeysKeepTheirOrderWhenEdited() {
        List<Key> ctrl = List.of(Key.CTRL);
        assertEquals(List.of(Key.S, Key.CTRL), InputInspector.retyped(List.of(Key.S, Key.CTRL), Key.S, ctrl));
        assertEquals(List.of(Key.A, Key.B), InputInspector.retyped(List.of(Key.A, Key.B), Key.B, List.of()));
        assertEquals(List.of(Key.CTRL, Key.Q), InputInspector.retyped(List.of(Key.Q), Key.Q, ctrl), "a tick goes first");
        assertEquals(List.of(Key.S), InputInspector.retyped(List.of(Key.CTRL, Key.S), Key.S, List.of()));
        assertEquals(List.of(Key.CTRL, Key.W), InputInspector.retyped(List.of(Key.CTRL, Key.S), Key.W, ctrl));
        assertEquals(ctrl, InputInspector.retyped(ctrl, Key.CTRL, List.of()), "a modifier alone is its key");
        assertEquals(List.of(Key.Q), InputInspector.retyped(List.of(), Key.Q, List.of()));
    }

    /** A new look never writes over looks the bot wrote as something other than {@code List.of(Look.of…)}. */
    @Test
    void aNewLookNeverWritesOverLooksWrittenByHand() {
        ImageTemplate ok = new ImageTemplate("images/ok.png");
        BotNames names = new BotNames() {
            @Override
            public Optional<Object> named(QualifiedName written) {
                return written.getFullyQualifiedName().equals("Pictures.OK") ? Optional.of(ok) : Optional.empty();
            }

            @Override
            public Optional<JavaValue> spell(Object value) {
                return ok.equals(value) ? JavaValue.parse("Pictures.OK") : Optional.empty();
            }
        };
        String screens = "com.botmaker.sdk.api.screens.";
        String written = screens + "Button.of(Pictures.OK).looks(java.util.List.copyOf(java.util.List.of(" + screens
                + "Look.of(Pictures.OK, " + screens + "State.DISABLED))))";
        Expr<Button> was = ValueGrammar.of(List.of(), List.of())
                .expression(Button.class, SourceNode.parse(written).orElseThrow(), names).orElseThrow();
        Expr<Look> look = Expr.call(Look::of, Expr.of(ok), Expr.of(State.SELECTED));

        assertThrows(Expr.Refused.class, () -> InputExprs.withLook(was, look));
    }
}
