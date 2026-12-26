// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.plugin.assist.BoardCuts.Cut;
import com.botmaker.sdk.plugin.assist.MapTools.Mark;
import com.botmaker.sdk.plugin.assist.PictureTools.Box;
import com.botmaker.sdk.plugin.screen.CutShape;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A cut drawn by hand is the box crop_pictures would have been given for it. */
class BoardCutsTest {

    private static final Rect BOX = new Rect(10, 20, 30, 40);

    private static Cut cut(BoardCuts.As as) {
        return new Cut("collect", BOX, CutShape.RECT, List.of(), null, as);
    }

    /** A spot cut is measured from its anchor in the anchor's sizes; a grid's cut is shared out in equal cells. */
    @Test
    void aSpotIsMeasuredFromItsAnchorAndAGridSharedOut() {
        Rect anchor = new Rect(100, 100, 40, 20);
        BoardCuts.Offsets one = BoardCuts.offsets(anchor, new Rect(180, 100, 40, 20), 1, 1);
        assertEquals(2.0, one.across());
        assertEquals(0.0, one.down());
        assertNull(one.grid(), "one cell is a spot");
        // Two rows of three 60 by 40 cells, the first centred 0 across, 2 down.
        BoardCuts.Offsets bag = BoardCuts.offsets(anchor, new Rect(90, 130, 180, 80), 2, 3);
        assertEquals(0.0, bag.across());
        assertEquals(2.0, bag.down());
        assertEquals(Grid.of(2, 3, 1.5, 2), bag.grid());
        assertFalse(BoardCuts.picture(cut(new BoardCuts.Spot("avatar_frame", 1, 1))), "a spot saves no picture");
    }

    @Test
    void aMarkerIsTheSetAnOverlayItsFlag() {
        Box box = BoardCuts.box(cut(new BoardCuts.Marker(true)));
        assertEquals(Mark.SET, box.marker());
        assertEquals(Boolean.TRUE, box.overlay());
        assertEquals(10, box.x());
        assertEquals(40, box.height());
        assertEquals(Mark.ADD, BoardCuts.box(cut(new BoardCuts.MoreMarker(false))).marker());
        assertEquals(Mark.ABSENT, BoardCuts.box(cut(new BoardCuts.Absent())).marker());
    }

    @Test
    void aButtonTakesWhenItShowsAndALookWhatItIsOf() {
        Box press = BoardCuts.box(cut(new BoardCuts.Press(true, " Bot::eventOn ", null, " free ")));
        assertNull(press.marker());
        assertEquals(Boolean.TRUE, press.sometimes());
        assertEquals("Bot::eventOn", press.when());
        assertEquals("free", press.verdict());
        assertNull(BoardCuts.box(cut(new BoardCuts.Press(false, null, null, Verdicts.NONE))).verdict());
        Box look = BoardCuts.box(cut(new BoardCuts.LookOf("collect_button", State.DISABLED)));
        assertEquals("collect_button", look.variantOf());
        assertEquals(State.DISABLED.id(), look.state());
        assertEquals(Boolean.TRUE, BoardCuts.box(cut(new BoardCuts.Back())).back());
        Box screenLook = BoardCuts.box(cut(new BoardCuts.ScreenLook("Halloween", true, "")));
        assertEquals(Mark.SET, screenLook.marker());
        assertEquals("Halloween", screenLook.screenLook());
        assertNull(screenLook.when());
    }

    @Test
    void aPolygonGoesByItsCornersAndTheSkippedPartAlong() {
        List<Point> corners = List.of(new Point(10, 20), new Point(40, 20), new Point(25, 60));
        Box box = BoardCuts.box(new Cut("gem", BOX, CutShape.POLYGON, corners, new Rect(12, 22, 4, 4),
                new BoardCuts.Press(false, null, null, null)));
        assertNull(box.x());
        assertNull(box.width());
        assertEquals(3, box.points().size());
        assertEquals(40, box.points().get(1).x());
        assertEquals(12, box.ignore().x());
        assertNull(box.sometimes());
    }

    @Test
    void onlyAScreensPicturesGoToCropPictures() {
        assertTrue(BoardCuts.picture(cut(new BoardCuts.Member(null, false, -3))));
        assertTrue(BoardCuts.picture(cut(new BoardCuts.Back())));
        assertFalse(BoardCuts.picture(cut(new BoardCuts.Place("gold_icon", false))), "a readout's area is no picture");
        assertFalse(BoardCuts.picture(cut(new BoardCuts.Place("gold_icon", true))));
        assertFalse(BoardCuts.picture(cut(new BoardCuts.Digits("12", true, "gold_icon"))));
        assertFalse(BoardCuts.picture(cut(new BoardCuts.Recut("collect"))));
        Box anchor = BoardCuts.box(cut(new BoardCuts.Anchor()));
        assertTrue(BoardCuts.picture(cut(new BoardCuts.Anchor())), "an anchor is a new picture");
        assertNull(anchor.marker(), "an anchor tells no screen");
        assertNull(anchor.back());
        assertNull(anchor.sometimes());
    }

    @Test
    void aRecutIsReplacesBox() {
        PictureTools.Replace replace = BoardCuts.replace(cut(new BoardCuts.Recut("collect")), "collect");
        assertEquals("collect", replace.picture());
        assertEquals(30, replace.width());
        assertEquals(CutShape.RECT, replace.shape());
    }

    @Test
    void aBoxRefusedAmongOthersSavedIsToldByItsName() {
        String said = "Saved collect_button.\nNot saved, Shop Button: shop_button is a picture already.";
        assertTrue(BoardCuts.notSaved(said, "Shop Button"));
        assertTrue(BoardCuts.notSaved("Not saved, shop_button: taken.", "Shop Button"), "by its sanitised name too");
        assertFalse(BoardCuts.notSaved(said, "collect_button"));
        assertFalse(BoardCuts.notSaved(said, null));
    }

    /** The cuts of one save marked a new strip make one strip, in order, and those marked a new tree one tree. */
    @Test
    void theCutsMarkedNewJoinOneNewStripOrTree() {
        List<Cut> cuts = List.of(cut(new BoardCuts.Marker(false)), cut(new BoardCuts.Member(null, false, -3)),
                cut(new BoardCuts.Member(null, true, 0)), cut(new BoardCuts.Member("hero_strip", false, 0)),
                cut(new BoardCuts.Member(null, false, -3)), cut(new BoardCuts.Member(null, true, 0)));
        assertEquals(Map.of(1, List.of(1, 4), 2, List.of(2, 5), 3, List.of(3), 4, List.of(), 5, List.of()),
                BoardCuts.joined(cuts), "the marker is no member; hero_strip is the screen's own");
    }
}
