// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.MapShape.WayIn;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The editor's map read off the bot's Java as written, nothing evaluated (plan 2026-12-14 phase 1). */
class MapShapesTest {

    private static final Map<String, String> SCREENS = new LinkedHashMap<>();
    private static final Map<String, String> GROUPS = new LinkedHashMap<>();

    static {
        SCREENS.put("HOME", "Setup.named(\"Home\").start().has(List.of(Groups.NAV_BAR))");
        SCREENS.put("HOME.market", "Button.of(Pictures.MARKET)");
        SCREENS.put("HOME.shop", "Button.of(Pictures.SHOP)");
        SCREENS.put("HOME.event", "Button.of(Pictures.EVENT)");
        SCREENS.put("MARKET", "Setup.named(\"Market\").from(Screens.HOME.market).back(Screens.MARKET.close)");
        SCREENS.put("MARKET.close", "Button.of(Pictures.CLOSE)");
        SCREENS.put("MARKET.shop", "Button.of(Pictures.SHOP)");
        SCREENS.put("MARKET.sell", "Do.press(Screens.MARKET.shop).until(Bot::eventOn)");
        SCREENS.put("OFFER", "Setup.named(\"Offer\").popup().ready()");
        SCREENS.put("SHOP", "Setup.named(\"Shop\").ready().from(Screens.MARKET.shop)"
                + ".alsoFrom(List.of(Way.of(Screens.HOME.shop).when(Bot::eventOn)))");
        SCREENS.put("CHARACTER", "Setup.named(\"Character\").from(Groups.NAV_BAR.character)"
                + ".has(List.of(Groups.NAV_BAR))");
        SCREENS.put("BAG", "Setup.named(\"Bag\").panelOf(Screens.HOME).backTo(Screens.HOME)");
        SCREENS.put("EVENT", "Setup.named(\"Event\").fromWay(Way.of(Screens.HOME.event).when(() -> true))");
        SCREENS.put("LOGIN", "Setup.named(\"Login\")");
        SCREENS.put("LOGIN.gone", "Mark.of(Pictures.CLOSE).absent()");
        SCREENS.put("LOGIN.sometimes", "Button.of(Pictures.EVENT).marking().occasional()");
        SCREENS.put("LOGIN.logo", "Mark.of(Pictures.LOGO)");
        SCREENS.put("LOGIN.email", "TextField.of(Pictures.SEARCH).typesParameter(Login::email)");
        GROUPS.put("NAV_BAR","GroupSetup.named(\"Nav bar\").back(Groups.NAV_BAR.home)");
        GROUPS.put("NAV_BAR.home", "Button.of(Pictures.NAV_HOME)");
        GROUPS.put("NAV_BAR.character", "Button.of(Pictures.NAV_CHARACTER)");
    }

    private final MapShape map = MapSeeds.shape(SCREENS, GROUPS);

    @Test
    void aScreenReachedFromTwoScreensHasBothWaysIn() {
        ScreenShape shop = map.screen("SHOP").orElseThrow();
        assertEquals(List.of("MARKET", "HOME"), shop.ways().stream().map(map::from).flatMap(List::stream).toList());
        assertEquals(Optional.of(InputAt.of("MARKET", "shop")), shop.ways().getFirst().via());
        assertEquals(Optional.of(InputAt.of("HOME", "shop")), shop.ways().get(1).via());
    }

    @Test
    void aWayOutIsTheScreensOwnInput() {
        ScreenShape market = map.screen("MARKET").orElseThrow();
        assertEquals(Optional.of(InputAt.of("MARKET", "close")), market.back());
        assertEquals(List.of("HOME"), map.from(market.ways().getFirst()));
    }

    @Test
    void aGroupsPortalLeadsFromEveryScreenShowingIt() {
        WayIn portal = map.screen("CHARACTER").orElseThrow().ways().getFirst();
        assertEquals(Optional.of(InputAt.ofGroup("NAV_BAR", "character")), portal.via());
        assertEquals(List.of("HOME", "CHARACTER"), map.from(portal));
        assertTrue(map.screen("HOME").orElseThrow().parts().containsKey(PartKey.of("NAV_BAR", "home")),
                "a screen holds its groups' parts");
        assertEquals(Optional.of("home"), map.groups().get("NAV_BAR").back());
    }

    @Test
    void theSetupEndsOnTheFirstReadyScreenThatIsNoPopup() {
        assertEquals(Optional.of("SHOP"), map.ready());
        assertEquals(Optional.empty(), MapShape.EMPTY.ready());
    }

    @Test
    void aFieldsKindIsToldByTheCallsThatBuildIt() {
        ScreenShape market = map.screen("MARKET").orElseThrow();
        assertTrue(market.holds("shop", Input.class) && !market.holds("shop", Do.class));
        assertTrue(market.holds("sell", Do.class) && !market.holds("sell", Input.class),
                "an action whose condition is a method of the bot is one all the same");
        assertFalse(market.holds("gone", Input.class) || market.holds(null, Input.class));
        assertFalse(map.screen("HOME").orElseThrow().holds("home", Input.class), "a group's part is the group's");
    }

    @Test
    void aPanelIsAnOverlay() {
        ScreenShape bag = map.screen("BAG").orElseThrow();
        assertTrue(bag.overlay(), "its old word, in a bot not upgraded yet");
        assertEquals(Optional.of("HOME"), bag.backTo());
        assertTrue(map.screen("HOME").orElseThrow().start());
        assertFalse(bag.start());
    }

    @Test
    void aWayWrittenByAMethodOrALambdaIsAPartLikeAnyOther() {
        WayIn byMethod = map.screen("SHOP").orElseThrow().ways().get(1);
        assertTrue(byMethod.when().isPresent(), "Bot::eventOn is the way's condition");
        WayIn byLambda = map.screen("EVENT").orElseThrow().ways().getFirst();
        assertEquals(Optional.of(InputAt.of("HOME", "event")), byLambda.via());
        Expr<BooleanSupplier> when = byLambda.when().orElseThrow();
        assertTrue(when.kept(), "a lambda is kept as written, never read for a value");
    }

    @Test
    void aScreenIsShownByTheNameItsSetupGives() {
        assertEquals("Market", map.shown("MARKET"));
        assertEquals("NOWHERE", map.shown("NOWHERE"));
        assertEquals(Optional.of("MARKET"), map.named("market"));
        assertEquals(Optional.of("CHARACTER"), map.named("Character"));
    }

    @Test
    void aCardsMarkerIsTheFirstMarkThatTellsTheScreen() {
        assertEquals(Optional.of("logo"), map.markerId("LOGIN"),
                "a mark away or a button shown at times tells nothing");
        assertEquals(Optional.empty(), map.markerId("HOME"));
        assertEquals(Optional.empty(), map.markerId("NOWHERE"));
    }

    @Test
    void aButtonMarksByWhatItsLastCallSays() {
        assertEquals(Optional.of("shop"), marker("Button.of(Pictures.SHOP).absent().marking()"));
        assertEquals(Optional.empty(), marker("Button.of(Pictures.SHOP).marking().absent()"));
        assertEquals(Optional.empty(), marker("Button.of(Pictures.SHOP).marking().unmarked()"));
        assertEquals(Optional.empty(), marker("Button.beside(Pictures.SHOP, 1, 2).marking()"));
        assertEquals(Optional.of("shop"), marker("Button.cycling(List.of(Pictures.SHOP, Pictures.CLOSE)).marking()"));
    }

    @Test
    void aMarkOfOnePictureStandsBeforeAButtonOfSeveralLooks() {
        String close = "Mark.of(Pictures.CLOSE)";
        assertEquals(Optional.of("close"), marker("Button.of(Pictures.SHOP).marking()"
                + ".looks(List.of(Look.of(Pictures.SHOP_ON, State.SELECTED)))", close));
        assertEquals(Optional.of("close"), marker("Button.of(Pictures.SHOP).marking().keeps(Pictures.SHOP_ON)", close));
        assertEquals(Optional.of("shop"), marker("Button.of(Pictures.SHOP).marking().looks(List.of())", close));
    }

    @Test
    void aTabIsToldByItsButtonPicked() {
        String looks = ".looks(List.of(Look.of(Pictures.NAV_BAG_ON, State.SELECTED)))";
        Map<String, String> screens = Map.of("BAG", "Setup.named(\"Bag\").selected(Groups.BAR.bag)",
                "GEAR", "Setup.named(\"Gear\").tab().from(Groups.BAR.gear)",
                "ALSO", "Setup.named(\"Also\").tab().alsoFrom(List.of(Way.of(Groups.BAR.gear)))");
        MapShape tabs = MapSeeds.shape(screens, Map.of("BAR", "GroupSetup.named(\"Bar\")",
                "BAR.bag", "Button.of(Pictures.NAV_BAG)" + looks, "BAR.gear", "Button.of(Pictures.NAV_GEAR)"
                        + looks.replace("BAG", "GEAR")));

        assertEquals(Optional.of(InputAt.ofGroup("BAR", "bag")), tabs.screen("BAG").orElseThrow().selected());
        assertEquals(Optional.of("nav_bag_on"), tabs.markerId("BAG"));
        assertEquals(Optional.of("nav_gear_on"), tabs.markerId("GEAR"));
        assertEquals(Optional.empty(), tabs.markerId("ALSO"), "only its own way in is its tab");
    }

    /** What tells a screen holding {@code parts}. */
    private static Optional<String> marker(String... parts) {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("SHOP", "Setup.named(\"Shop\")");
        for (int i = 0; i < parts.length; i++) screens.put("SHOP.part" + i, parts[i]);
        return MapSeeds.shape(screens, Map.of()).markerId("SHOP");
    }

    @Test
    void aPartsPicturesAreFoundPastAMethodReference() {
        Expr<?> email = map.screen("LOGIN").orElseThrow().parts().get(PartKey.own("email"));
        assertEquals(List.of(Optional.of("search")),
                MapShape.pictures(email).stream().map(MapShape::id).toList());
    }
}
