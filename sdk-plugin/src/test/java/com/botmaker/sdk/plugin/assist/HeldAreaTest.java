// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.MapScreen;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An area holding its members unplaced (2026-11-28): a strip or a tree become one, a survey places each. */
@SuppressWarnings("removal")
class HeldAreaTest {

    private static final ImageTemplate TAVERN = picture("tavern");
    private static final ImageTemplate ARENA = picture("arena");

    private static ImageTemplate picture(String id) {
        return ImageTemplate.of(id, new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
    }

    private static MapScreen home(Scrolling list) {
        return MapScreen.of(Setup.named("Home")).withInput("tavern", Button.of(TAVERN))
                .withInput("arena", Button.of(ARENA)).withInput("list", list);
    }

    @Test
    void aHeldMemberIsScrolledToAsAStripMemberWithTheAreasTraits() {
        Scrolling list = Scrolling.of(Area.ofFrame(0, 0, 1, 1), Scroll.wheel(-5)).members(List.of(TAVERN, ARENA))
                .occasional();
        MapScreen home = home(list);
        Strip strip = home.stripOf(Button.of(TAVERN)).orElseThrow();
        assertEquals(Scroll.wheel(-5), strip.scroll());
        assertEquals(List.of(TAVERN, ARENA), strip.members());
        assertEquals("list", home.stripFieldOf(Button.of(ARENA)).orElseThrow());
        assertTrue(home.effective("tavern").orElseThrow().isOccasional(), "the area's traits are its members'");
        assertTrue(home.stripOf(Button.of(picture("other"))).isEmpty());

        MapScreen without = home.withoutInput("tavern");
        assertEquals(List.of(ARENA), ((Scrolling) without.input("list").orElseThrow()).members());
        MapScreen none = without.withoutInput("arena");
        assertTrue(none.input("list").orElseThrow() instanceof Scrolling area && area.members().isEmpty(),
                "the area stays when its last member goes");
    }

    @Test
    void aSurveyPlacesEachHeldMemberItFoundAndLetsItGo() {
        MapScreen home = home(Scrolling.of(Area.ofFrame(0, 0.2, 1, 0.8), Scroll.wheel(-3))
                .members(List.of(TAVERN, ARENA)));
        // The tavern shows on view 0,2 at (40,50)-(120,90); the box is 400 x 100.
        MapScreen placed = AreaTools.placeHeld(home, "list", List.of(TAVERN, ARENA), Map.of("tavern",
                new AreaTools.Seen(new AreaSurvey.View(0, 2), new Rect(40, 50, 80, 40))), new Rect(0, 80, 400, 100));
        Inside in = placed.insideOf((Button) placed.input("tavern").orElseThrow());
        assertEquals(Optional.of("list"), placed.areaFieldOf((Button) placed.input("tavern").orElseThrow()));
        assertEquals(0.2, in.across());
        assertEquals(0.7, in.down());
        assertEquals(0, in.column());
        assertEquals(2, in.row(), "placed in the view it showed on");
        assertEquals(List.of(ARENA), ((Scrolling) placed.input("list").orElseThrow()).members(),
                "what the content did not show stays held");
        assertNull(placed.insideOf((Button) placed.input("arena").orElseThrow()));
    }

    /**
     * Home's chest (2026-12-08): a button of the screen cut on a view of its island before the island was an area, so no
     * area holds it and its shot does not show it. The survey looks for it on the views as for a held member; a button
     * its shot shows stays on what stays.
     */
    @Test
    void aSurveyPlacesAButtonItsShotDoesNotShow() {
        ImageTemplate chest = picture("chest");
        ImageTemplate energy = picture("energy");
        MapScreen home = MapScreen.of(Setup.named("Home")).withInput("chest", Button.of(chest))
                .withInput("energy", Button.of(energy)).withInput("tavern", Button.of(TAVERN))
                .withInput("list", Scrolling.of(Area.ofFrame(0, 0.2, 1, 0.8), Scroll.wheel(-3))
                        .members(List.of(TAVERN)));
        assertEquals(List.of(chest), AreaTools.strays(home, "list", p -> p.id().equals("energy")),
                "a held member is no stray, and a button its shot shows stays");

        MapScreen placed = AreaTools.placeHeld(home, "list", List.of(chest), Map.of("chest",
                new AreaTools.Seen(new AreaSurvey.View(0, 1), new Rect(40, 50, 80, 40))), new Rect(0, 80, 400, 100));
        assertEquals(Optional.of("list"), placed.areaFieldOf((Button) placed.input("chest").orElseThrow()));
        assertEquals(1, placed.insideOf((Button) placed.input("chest").orElseThrow()).row());
        assertTrue(AreaTools.strays(placed, "other", p -> false).stream().noneMatch(chest::equals),
                "placed by another area: not this one's to look for");
        assertEquals(List.of(chest), AreaTools.strays(placed, "list", p -> p.id().equals("energy")),
                "placed by the area surveyed: looked for again, its views may be numbered otherwise now");
    }

    @Test
    void aPartPlacedInItsAreaAnotherWayIsLetGoToo() {
        Scrolling list = Scrolling.of(Area.ofFrame(0, 0.2, 1, 0.8), Scroll.wheel(-3)).members(List.of(TAVERN, ARENA));
        MapScreen home = MapScreen.of(Setup.named("Home")).withInput("list", list).withInput("tavern", Button.of(TAVERN));
        // As a cut inside the area places it: no more held.
        MapScreen placed = home.placing("list", Inside.of(TAVERN, 0.5, 1.5));
        assertEquals(List.of(ARENA), ((Scrolling) placed.input("list").orElseThrow()).members());
        // A strip written over a held member takes it from the area.
        MapScreen stripped = ScreenEdits.withStrip(home(list), null, Strip.of(Scroll.wheel(-5), List.of(ARENA)),
                false);
        assertEquals(List.of(TAVERN), ((Scrolling) stripped.input("list").orElseThrow()).members());
    }

    @Test
    void aGroupIsWrittenAsAnAreaInPlaceOfItsStrip() {
        MapScreen withStrip = MapScreen.of(Setup.named("Home")).withInput("tavern", Button.of(TAVERN))
                .withInput("arena", Button.of(ARENA))
                .withInput("tavernStrip", Strip.of(Scroll.wheel(-5), List.of(TAVERN, ARENA)).occasional());
        Scrolling area = MapEdits.held(null, MapEdits.GroupScroll.WHEEL, -5, List.of(TAVERN, ARENA));
        assertEquals(Axes.VERTICAL, area.axes());
        assertTrue(area.box().isOfFrame());
        MapScreen now = ScreenEdits.withHeld(withStrip, null, area);
        assertTrue(now.strips().isEmpty(), "the strip goes");
        assertEquals(List.of(TAVERN, ARENA), now.areas().values().iterator().next().members());
        assertTrue(now.areas().values().iterator().next().isOccasional(), "what the strip said of them stays said");

        Scrolling fits = MapEdits.held(null, MapEdits.GroupScroll.NONE, 0, List.of(TAVERN));
        assertFalse(fits.scroll().moves());
        assertTrue(fits.isTried(), "nothing scrolls, so nothing is owed a try");

        Scrolling tree = MapEdits.held(Axes.BOTH, MapEdits.GroupScroll.DRAG, 0, List.of(TAVERN));
        assertEquals(Axes.BOTH, tree.axes());
        assertFalse(tree.scroll().drag() == null, "a view dragged both ways is an area dragged");
        // An area that held one of them already keeps its field and box.
        MapScreen again = ScreenEdits.withHeld(now, null, MapEdits.held(null, MapEdits.GroupScroll.WHEEL, -3,
                List.of(TAVERN)));
        assertEquals(1, again.areas().size());
        assertEquals(List.of(TAVERN), again.areas().values().iterator().next().members());
    }

    /** One that does not scroll is owed no try, which would be refused; one that scrolls from now on is owed one. */
    @Test
    void anAreaIsOwedATryOnlyWhenItScrolls() {
        Scrolling wheel = ScreenEdits.holding(Scroll.wheel(-5), List.of(TAVERN, ARENA));
        assertFalse(wheel.isTried());
        Scrolling still = ScreenEdits.scrolledBy(wheel, Scroll.wheel(0));
        assertTrue(still.isTried());
        assertFalse(ScreenEdits.scrolledBy(still, Scroll.wheel(-3)).isTried());
        assertTrue(ScreenEdits.scrolledBy(wheel.tried(), Scroll.wheel(-3)).isTried(), "it scrolled before too");
        MapScreen regrouped = ScreenEdits.withHeld(home(wheel), null, MapEdits.held(null, MapEdits.GroupScroll.NONE,
                0, List.of(TAVERN, ARENA)));
        assertTrue(((Scrolling) regrouped.input("list").orElseThrow()).isTried());
    }

    @Test
    void theLastButtonOutOfAnAreaTakesItOff() {
        MapScreen two = home(ScreenEdits.holding(Scroll.wheel(-5), List.of(TAVERN, ARENA)));
        MapScreen one = ScreenEdits.withoutHeld(two, TAVERN);
        assertEquals(List.of(ARENA), ((Scrolling) one.input("list").orElseThrow()).members());
        assertTrue(ScreenEdits.withoutHeld(one, ARENA).areas().isEmpty(), "over the frame, holding nothing");
        MapScreen drawn = home(Scrolling.of(Area.ofFrame(0, 0.2, 1, 0.8), Scroll.wheel(-3)).members(List.of(ARENA)));
        assertEquals(1, ScreenEdits.withoutHeld(drawn, ARENA).areas().size(), "its box was given: it stays");
    }
}
