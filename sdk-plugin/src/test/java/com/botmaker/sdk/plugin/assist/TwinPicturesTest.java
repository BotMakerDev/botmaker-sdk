// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.GroupFixtures;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.Shown;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The pictures of the screen shown, against which a button's unlike tells it is no twin there (2026-12-07). */
class TwinPicturesTest {

    private static ImageTemplate picture(String id) {
        return ImageTemplate.of(id, new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
    }

    @Test
    void theShownScreensMarkersAndButtonsAreItsPictures() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("CART", MapFixtures.screen(List.of(picture("cart_card")), Setup.named("Cart"),
                Button.of(picture("cart_open"))));
        screens.put("DIALOGUE", MapFixtures.screen(List.of(picture("name_tag")), Setup.named("Dialogue").popup()));
        screens.put("HOUSE", MapFixtures.screen(List.of(picture("house")), Setup.named("House"),
                Button.of(picture("parcel"))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(Set.of("cart_card", "cart_open", "name_tag"), LookTools.Twins.pictures(graph,
                LookTools.Twins.on(graph, new Shown("CART", List.of("DIALOGUE")))));
        assertEquals(Set.of("cart_card", "cart_open"), LookTools.Twins.pictures(graph,
                LookTools.Twins.on(graph, new Shown("CART", List.of()))));
    }

    @Test
    void aShownScreensButtonToldApartFromItsSiblingStaysItsOwn() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("RESULT", MapFixtures.screen(List.of(picture("result")), Setup.named("Result"),
                Button.of(picture("accept")).unlike(List.of(picture("try_again"))), Button.of(picture("try_again"))));
        screens.put("SHOP", MapFixtures.screen(List.of(picture("shop")), Setup.named("Shop"),
                Button.of(picture("accept"))));
        ScreenGraph graph = ScreenGraph.of(screens);

        Set<String> owners = LookTools.Twins.owners(graph,
                LookTools.Twins.on(graph, new Shown("RESULT", List.of()))).get("accept");
        assertEquals(true, owners.contains(graph.shown("RESULT")), "Accept on Result is Result's own: " + owners);
    }

    @Test
    void anOverlayAnInputOpensShowsTheScreenItOpensFrom() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("CART", MapFixtures.screen(List.of(picture("cart_card")), Setup.named("Cart"),
                Button.of(picture("claim_all"))));
        screens.put("RECEIVED", MapFixtures.screen(List.of(picture("received")), Setup.named("You received")
                .overlay().from(MapFixtures.ref("CART", "claim_all"))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of("RECEIVED", "CART"), LookTools.Twins.on(graph, new Shown(null, List.of("RECEIVED"))),
                "Cart's Claim All under it is Cart's own, no twin");
    }

    @Test
    void aPopupShowsThePopupThatOpensIt() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOUSE", MapFixtures.screen(List.of(picture("house")), Setup.named("House")));
        screens.put("DIALOGUE", MapFixtures.screen(List.of(picture("name_tag")), Setup.named("Dialogue").popup(),
                Button.of(picture("next"))));
        screens.put("CHOICE", MapFixtures.screen(List.of(picture("choice_bar")), Setup.named("Choice").popup()
                .from(MapFixtures.ref("DIALOGUE", "next"))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of("HOUSE", "CHOICE", "DIALOGUE"),
                LookTools.Twins.on(graph, new Shown("HOUSE", List.of("CHOICE"))),
                "the dialogue stays dimmed under the choice it opened");
    }

    /** A nav bar's picture is the bar's, once: no twin on a screen with the bar, the bar named on one without. */
    @Test
    void aGroupPictureIsOwnedOnceByItsGroup() {
        ScreenGraph graph = ScreenMaps.read(GroupFixtures.Bar.class);

        for (String c : List.of("HOME", "WORLD")) {
            List<String> on = LookTools.Twins.on(graph, new Shown(c, List.of()));
            Set<String> owners = LookTools.Twins.owners(graph, on).get("nav_home");
            assertEquals(Optional.empty(), ShotTwins.foreign("nav_home", owners, Set.of(graph.shown(c))),
                    c + ": " + owners);
        }
        Set<String> away = LookTools.Twins.owners(graph, LookTools.Twins.on(graph, new Shown("GIFT", List.of())))
                .get("nav_home");
        assertEquals(Set.of("Nav bar"), away, "owned by the bar, not by each screen with it");
        assertEquals(Optional.of(" — Nav bar's, not Gift's: a twin. Tell Gift by a marker of its own, never by "
                        + "nav_home."), ShotTwins.foreign("nav_home", away, Set.of("Gift"), Set.of("Nav bar")),
                "a group is no screen to set unlike on");
    }
}
