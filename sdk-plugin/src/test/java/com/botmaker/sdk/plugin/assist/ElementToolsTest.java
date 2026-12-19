// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.assist.ElementRows.Row;
import com.botmaker.sdk.plugin.assist.ElementSaves.As;
import com.botmaker.shared.emulator.tree.UiTree;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.botmaker.sdk.plugin.assist.ElementRowsTest.DOWNLOADS;
import static com.botmaker.sdk.plugin.assist.ElementRowsTest.SETTINGS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** list_elements and save_element: rows said as the picker says them, one chosen by its words; Discovery tries them. */
class ElementToolsTest {

    @Test
    void listElementsHidesIdsAndBounds() {
        String listed = ElementTools.listed(ElementRows.of(SETTINGS));
        assertTrue(listed.contains("- Button \"Battery\": by its id, its text; as button or marker"),
                listed);
        for (String never : List.of("title", "108", "306", "TextView", "com.example", "android:")) {
            assertFalse(listed.contains(never), listed + " holds " + never);
        }
    }

    /** A row whose words the screen's shot does not show is marked: likely the user's, never a clue. */
    @Test
    void aRowNotOnTheShotIsMarkedChanged() {
        // Every row but Storage, OCR's case and spacing; "Storages" holds Storage only as part of a longer word.
        String shot = "Settings\nNetwork & internet\nBATTERY  \nConnected devices\nApps Notifications\nSound Display\n"
                + "Wallpaper Accessibility\nSecurity Privacy Location\nStorages 13:05";
        String listed = ElementTools.listed(ElementRows.of(SETTINGS), shot);
        List<String> marked = listed.lines().filter(l -> l.contains("changed since the shot")).toList();
        assertEquals(1, marked.size(), listed);
        assertTrue(marked.getFirst().contains("\"Storage\""), listed);
        assertTrue(listed.lines().filter(l -> l.contains("Wi")).noneMatch(l -> l.contains("changed")),
                "a label is never drawn, so never read on a shot: " + listed);
        String misread = ElementTools.listed(ElementRows.of(SETTINGS), "Settings");
        assertFalse(misread.contains("changed since"), misread);
        assertTrue(misread.contains("reads few of these rows"), misread);
        assertFalse(ElementTools.listed(ElementRows.of(SETTINGS)).contains("changed"), "no shot, no mark");
        assertEquals("network internet", ElementTools.plain(" Network & Internet\n"));
    }

    @Test
    void copiesAreListedOnce() {
        String listed = ElementTools.listed(ElementRows.of(DOWNLOADS));
        assertEquals(1, listed.lines().filter(l -> l.startsWith("- Button \"Remove\"")).count(), listed);
        assertTrue(listed.contains("saved repeated"), listed);
    }

    @Test
    void saveElementByWords() {
        ElementTools.Chosen chosen = ElementTools.chosen(ElementRows.of(SETTINGS), " battery ", null, null);
        assertNull(chosen.refusal());
        assertEquals("Button \"Battery\"", chosen.pick().row().said());
        assertEquals(As.BUTTON, chosen.pick().as(), "a tappable row is a button first");
        assertEquals(As.MARKER, ElementTools.chosen(ElementRows.of(SETTINGS), "Battery", null, "marker").pick().as());
        assertTrue(ElementTools.chosen(ElementRows.of(SETTINGS), "Battery", null, "readout").refusal()
                .contains("saved as button or marker, not readout"));
        // Copies of a list's row are one input: the first stands for them, saved repeated.
        ElementTools.Chosen copy = ElementTools.chosen(ElementRows.of(DOWNLOADS), "Remove", null, null);
        assertNull(copy.refusal());
        assertTrue(copy.pick().row().named().repeated());
        assertEquals(ElementKind.LIST, ElementTools.chosen(ElementRows.of(DOWNLOADS), "Remove", "Scrolling list", null)
                .pick().row().kind(), "kind names the list that says its first row's words");
    }

    /** A row the user's words alone find is no clue when said to be data, nor when a shape reads those words. */
    @Test
    void aRowOfTheUsersIsNotSavedByItsWords() {
        var badges = ShapeSavesTest.BADGES;
        Row chrome = new Row(ElementKind.TEXT, "Chrome", badges.all().stream().filter(n -> n.text().equals("Chrome"))
                .findFirst().orElseThrow(), new ElementNames.Named(Element.byText(Words.of("Chrome")), false, true,
                false));
        ElementTools.Saved asData = new ElementTools.Saved("Settings", "Chrome", null, null, true, null);
        ElementTools.Saved plain = new ElementTools.Saved("Settings", "Chrome", null, null, null, null);
        MapScreen bare = MapScreen.of(Setup.named("Settings"));

        assertTrue(ElementTools.refusedAsData(asData, chrome, bare, badges).contains("Save the list it is a row of"));
        assertNull(ElementTools.refusedAsData(plain, chrome, bare, badges), "no shape reads it yet");
        String refused = ElementTools.refusedAsData(plain, chrome, ShapeSavesTest.readingRecentApps(), badges);
        assertTrue(refused != null && refused.startsWith("\"Chrome\" is the user's"), refused);
        Row byId = new Row(ElementKind.TEXT, "Chrome", chrome.node(), new ElementNames.Named(Element.byId("title"),
                false, false, false));
        assertNull(ElementTools.refusedAsData(asData, byId, ShapeSavesTest.readingRecentApps(), badges),
                "its id is the app's own");
    }

    private static String node(String id, String text, boolean clickable, String bounds, String children) {
        return "<node index=\"0\" text=\"" + text + "\" resource-id=\"" + id + "\" class=\"android.widget."
                + (children.isEmpty() ? "TextView" : "LinearLayout") + "\" package=\"com.android.settings\" "
                + "content-desc=\"\" checkable=\"false\" checked=\"false\" clickable=\"" + clickable + "\" "
                + "enabled=\"true\" focusable=\"" + clickable + "\" focused=\"false\" scrollable=\"false\" "
                + "long-clickable=\"false\" password=\"false\" selected=\"false\" bounds=\"" + bounds + "\""
                + (children.isEmpty() ? " />" : ">" + children + "</node>");
    }

    /** Settings' Printing row: its title the app's own, its summary the user's (2026-11-28). */
    private static final UiTree PRINTING = UiTree.parse("<hierarchy rotation=\"0\">"
            + node("", "", true, "[0,300][1080,420]",
            node("android:id/title", "Printing", false, "[40,310][600,360]", "")
                    + node("android:id/summary", "1 print service on", false, "[40,365][700,410]", ""))
            + "</hierarchy>");

    /** Telling the user's data from the app's own is the agent's: a row of several texts not judged is refused. */
    @Test
    void aRowOfSeveralTextsIsSavedOnlyOnceItsTextsAreJudged() {
        Row printing = ElementTools.chosen(ElementRows.of(PRINTING), "Printing", null, null).pick().row();
        assertEquals(List.of("Printing", "1 print service on"),
                ElementTools.texts(printing.node()).stream().map(n -> n.text()).toList());

        ElementTools.Judged unjudged = ElementTools.judged(printing, null, false);
        assertTrue(unjudged.refusal() != null && unjudged.refusal().contains("\"1 print service on\""),
                unjudged.refusal());
        ElementTools.Judged none = ElementTools.judged(printing, List.of(), false);
        assertNull(none.refusal());
        assertEquals(List.of(), none.boxes(), "every text the app's own: nothing masked");
        ElementTools.Judged count = ElementTools.judged(printing, List.of(" 1 Print service on"), false);
        assertNull(count.refusal());
        assertEquals(List.of(new Rectangle(40, 365, 660, 45)), count.boxes(), "the summary's box");
        ElementSaves.Planned planned = ElementSaves.plan(PRINTING, List.of(new ElementSaves.Pick(printing, As.BUTTON,
                count.boxes())), Map.of(), Words::of, new Rectangle(0, 0, 1080, 1920));
        assertEquals(count.boxes(), planned.constants().getFirst().users(), "its shot is written with them masked");
        assertTrue(ElementTools.judged(printing, List.of("2 print services on"), false).refusal()
                .contains("is not one of"));
        assertTrue(ElementTools.judged(printing, List.of("Printing"), false).refusal()
                .contains("the words that find"));

        Row battery = ElementTools.chosen(ElementRows.of(SETTINGS), "Battery", null, null).pick().row();
        assertNull(ElementTools.judged(battery, null, false).refusal(), "a row of one text is judged by data");
    }

    /** Two rows naming one element are one input: Android's permission dialog held its title twice (2026-11-01). */
    @Test
    void rowsOfOneElementAreOneInput() {
        Row battery = ElementTools.chosen(ElementRows.of(SETTINGS), "Battery", null, null).pick().row();
        ElementTools.Chosen chosen = ElementTools.chosen(List.of(battery, battery), "Battery", null, null);
        assertNull(chosen.refusal());
        assertFalse(chosen.pick().row().named().repeated(), "one element, not a list's copies");
    }

    /** A paragraph is said once, on one line and cut; save_element takes it as said. */
    @Test
    void aLongTextIsSaidOnceAndShort() {
        String paragraph = "Please ensure you read and agree to the following agreements and data permission\n"
                + "statement, then tap \"Agree and Continue\" to proceed with the game.";
        UiTree tree = UiTree.parse("<hierarchy rotation=\"0\"><node index=\"0\" text=\"" + paragraph.replace("\"",
                "&quot;") + "\" resource-id=\"\" class=\"android.widget.TextView\" package=\"com.example.game\" "
                + "content-desc=\"\" checkable=\"false\" checked=\"false\" clickable=\"false\" enabled=\"true\" "
                + "focusable=\"false\" focused=\"false\" scrollable=\"false\" long-clickable=\"false\" "
                + "password=\"false\" selected=\"false\" bounds=\"[0,0][1000,200]\" /></hierarchy>");
        String listed = ElementTools.listed(ElementRows.of(tree));
        String shown = ElementRows.shortened(paragraph);
        assertTrue(shown.endsWith("…") && shown.length() == ElementRows.SHOWN + 1 && !shown.contains("\n"), shown);
        assertEquals(1, listed.split("Please ensure", -1).length - 1, listed);
        assertNull(ElementTools.chosen(ElementRows.of(tree), shown, null, null).refusal());
    }

    @Test
    void saveElementAmbiguousListsCandidates() {
        ElementTools.Chosen none = ElementTools.chosen(ElementRows.of(SETTINGS), "Batt", null, null);
        assertTrue(none.refusal().contains("Close: Button \"Battery\""), none.refusal());
        ElementTools.Chosen wrongKind = ElementTools.chosen(ElementRows.of(SETTINGS), "Battery", "Toggle", null);
        assertTrue(wrongKind.refusal().startsWith("No row \"Battery\" of kind Toggle"), wrongKind.refusal());
        assertTrue(wrongKind.refusal().contains("Close: Button \"Battery\""), wrongKind.refusal());
    }

    /** An element the tree finds twice ends the call wherever it was met, said as the bot's, never as Studio busy. */
    @Test
    void anElementFoundTwiceStopsTheCallWithItsReason() {
        assertFalse(IllegalStateException.class.isAssignableFrom(ToolReach.Stopped.class),
                "the catches for Studio busy must never take it");
        AgentReply reply = ToolTiming.time("try_input", null, () -> {
            throw new ToolReach.Stopped("Button \"Battery\" is found twice in the tree");
        });
        assertTrue(reply.isRefused());
        assertTrue(reply.parts().getFirst().text().startsWith("Stopped: Button \"Battery\" is found twice"),
                reply.parts().getFirst().text());
        assertTrue(reply.parts().getFirst().text().contains("may have acted"), "it never says nothing was done");
    }

    /** On an app, Discovery saves the tree's inputs and try_input presses them by field, never as pictures. */
    @Test
    void discoveryTriesTreeInputs() {
        Element battery = Element.byId("title").text(Words.of("Battery")).shot("elements/battery.png");
        MapScreen settings = MapScreen.of(Setup.named("Settings")).withInput("battery", Button.of(battery))
                .withInput("gear", Button.of(new ImageTemplate("gear")));
        assertEquals(Optional.of("battery"), MapTools.elementField(settings, "Battery"));
        assertEquals(Optional.empty(), MapTools.elementField(settings, "gear"), "a picture's button is matched");
        assertEquals("Battery", MapTools.nameOf(Button.of(battery), "battery"), "it opens a screen of its words");
        assertEquals("Wifi toggle", MapTools.nameOf(Button.of(Element.byId("wifi")), "wifi_toggle"));
        assertTrue(Protocol.Stage.DISCOVERY.section().contains("list_elements instead: save_element"));
        assertTrue(LookTools.TREE.contains("list_elements"));
    }

    /**
     * An element found by a frame's id, or by an id another screen is told by, is no screen's only marker; beside a
     * marker of the screen's own, or with words, it is (2026-11-28).
     */
    @Test
    void anIdOfTheAppsFrameIsNoScreensOnlyMarker() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("APPS", MapFixtures.screen(Setup.named("Apps"))
                .withMark("appsHeader", Mark.of(Element.byId("apps_header"))));
        screens.put("GAMES", MapFixtures.screen(Setup.named("Games")));
        ScreenGraph graph = ScreenGraph.of(screens);

        String frame = ElementTools.refusedAsFrame(graph, "GAMES", Element.byId("content_parent"));
        assertTrue(frame != null && frame.contains("an id of the app's frame"), frame);
        String shared = ElementTools.refusedAsFrame(graph, "GAMES", Element.byId("apps_header"));
        assertTrue(shared != null && shared.contains("tells Apps too"), shared);
        assertNull(ElementTools.refusedAsFrame(graph, "GAMES", Element.byId("games_header")), "an id of its own");
        assertNull(ElementTools.refusedAsFrame(graph, "GAMES", Element.byText(Words.of("Games"))), "words");

        screens.put("GAMES", MapFixtures.screen(Setup.named("Games"))
                .withMark("games", Mark.of(Element.byText(Words.of("Games")))));
        assertNull(ElementTools.refusedAsFrame(ScreenGraph.of(screens), "GAMES", Element.byId("content_parent")),
                "beside a marker of its own");
        screens.put("GAMES", MapFixtures.screen(Setup.named("Games"))
                .withMark("gamesHeader", Mark.of(Element.byId("games_header"))));
        assertNull(ElementTools.refusedAsFrame(ScreenGraph.of(screens), "GAMES", Element.byId("content_parent")),
                "beside an id only it holds");
    }
}
