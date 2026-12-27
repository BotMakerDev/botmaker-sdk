// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AssistantTool;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static java.util.Map.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every map action an assistant's tool can do has a hand path in 🗺 Screens (the user's call, 2026-10-18): each
 * edit_map action, each map tool, and the look, act, picture, notes and setup tools a person needs to build the map.
 * A new action fails here until it is given one.
 */
class HandParityTest {

    /** Where a person does an action by hand. */
    private record Hand(String where) {
        static Hand now(String where) {
            return new Hand(where);
        }
    }

    /** The tools of the look, act, picture, notes and setup lists that act on the map or reach a screen. */
    private static final Set<String> MAP_SIDE = Set.of("which_screen", "missed_frames", "click", "key", "scroll",
            "describe", "crop_pictures", "edit_pictures", "save_digits", "write_notes", "launch_game");

    private static final Map<String, Hand> HANDS = Map.ofEntries(
            // edit_map's actions
            entry("AddFact", Hand.now("the method written by hand in its group's file; 🗺 has no form for one yet")),
            entry("AddReadout", Hand.now("a cut on the board as an area or digits, read on this screen")),
            entry("Rename", Hand.now("⋯ Screen ▸ Rename…")),
            entry("Delete", Hand.now("⋯ Screen ▸ Delete…")),
            entry("SetKind", Hand.now("⋯ Screen ▸ Overlay, Start screen, A tab; a new start screen: New "
                    + "screen… ▸ None: the game opens on it")),
            entry("NewScreen", Hand.now("the picked input's Opens ▸ A new screen…, ⋯ Screen ▸ New screen from here…")),
            entry("SetInput", Hand.now("the picked input's settings: Opens, While exploring (never, "
                    + "locked), and in More settings information only, comes and goes, a button's Pressed by (its gesture and hold time, or its drag), Text field, "
                    + "looks, repeated and cycles, Where (a side of a picture), a "
                    + "hotkey's keys and hold; ⋯ input")),
            entry("SetVerdict", Hand.now("the picked input's Exploring alone: free, spends a fact, never, or not "
                    + "judged yet")),
            entry("ResetInput",Hand.now("the picked input's Opens ▸ not tried yet")),
            entry("RemoveInput", Hand.now("the picked input's Remove")),
            entry("UseAsBack", Hand.now("⋯ input ▸ Use as the way back")),
            entry("RemoveBack", Hand.now("the panel's Way back ✕")),
            entry("DropShot", Hand.now("the screen's Setup's .shot(…) removed by hand in Screens.java, its file "
                    + "deleted; 🗺 has no form for it yet")),
            entry("BackTo",Hand.now("the screen's Setup written by hand in Screens.java, .backTo(Screens.X); 🗺 has "
                    + "no form for it yet")),
            // groups: written by hand in Groups.java and a screen's Setup (.has, .selected); 🗺 has no form yet
            entry("NewGroup", Hand.now("a constant written by hand in Groups.java; 🗺 has no form for one yet")),
            entry("Lift", Hand.now("the group's field written by hand in Groups.java, each screen's own field "
                    + "removed and its refs renamed; 🗺 has no form for it yet")),
            entry("HasGroup", Hand.now("the screen's Setup written by hand in Screens.java, .has(Groups.X); 🗺 has "
                    + "no form for it yet")),
            entry("DropGroup", Hand.now("the screen's Setup's .has(Groups.X) removed by hand in Screens.java; 🗺 "
                    + "has no form for it yet")),
            entry("Selected", Hand.now("the screen's Setup written by hand in Screens.java, .selected(Groups.X.tab); "
                    + "🗺 has no form for it yet")),
            entry("GroupBack", Hand.now("the group's Setup written by hand in Groups.java, .back(…); 🗺 has no form "
                    + "for it yet")),
            entry("DeleteGroup", Hand.now("the constant and the ways through its parts removed by hand in Groups.java "
                    + "and Screens.java; 🗺 has no form for it yet")),
            entry("AddWay", Hand.now("the picked input's Opens, and Opens another screen too… in its More "
                    + "settings; with no input, the panel's Opened from ▸ ＋ After a screen, on its own…, and its seconds the "
                    + "followed screen's ⋯ Screen ▸ The next screen shows within…")),
            entry("RemoveWay", Hand.now("the panel's Opened from ⋯ ▸ Remove this way in, the picked input's Opens")),
            entry("WayWhen", Hand.now("an arrow's menu ▸ Open only while")),
            entry("WayPick", Hand.now("the copy a way goes through, The copy it goes through (first, nth, each); a "
                    + "row picked by a parameter is written by hand in Screens.java, 🗺 has no form for one yet")),
            entry("SetClue", Hand.now("the element's words written by hand in Elements.java; 🧩 Elements has no form "
                    + "for a clue yet")),
            entry("InputWhen", Hand.now("⋯ input ▸ Only there while")),
            entry("SetNeedsYou", Hand.now("the screen's Setup written by hand in Screens.java, .needsYou(NeedsYou…); "
                    + "🗺 has no form for it yet")),
            entry("SetEnd", Hand.now("the screen's Setup written by hand in Screens.java, .refuses(Refusal…)"
                    + ".rests(Duration…); 🗺 has no form for it yet")),
            entry("SetSetup", Hand.now("the screen's Setup written by hand in Screens.java, .ready() or .setupOnly(); "
                    + "🗺 has no form for it yet")),
            entry("Group", Hand.now("⋯ Screen ▸ ＋ Scrolling area…, a button's Scrolling area…, an area's Scroll")),
            entry("Link", Hand.now("a tree node's Unlocked by…")),
            entry("LookWhen", Hand.now("the panel's Looks ⋯ ▸ Shows only while")),
            entry("AddMarker", Hand.now("✂ Cut marker, ＋ Marker from a picture… (shows it or never does)")),
            entry("RemoveMarker", Hand.now("the panel's How the bot knows this screen ✕")),
            entry("AddText", Hand.now("a cut on the board as Words that tell it, or A button known by its words")),
            entry("RemoveText", Hand.now("the panel's How the bot knows this screen: words ✕")),
            entry("AddSpot", Hand.now("a cut on the board as A spot beside a picture, or its grid (beside, cells)")),
            // the map tools
            entry("not_a_screen", Hand.now("⋯ Screen ▸ Not a screen")),
            entry("place_pictures", Hand.now("⋯ Screen ▸ Add pictures the bot has…")),
            entry("LearnShade", Hand.now("the map panel's Shades the game shows ▸ Learn, and How buttons answer the "
                    + "bot ▸ Keep")),
            entry("ForgetShade", Hand.now("the screen panel's kept shades the game shows ✕")),
            entry("LearnInteractions", Hand.now("the screen panel's How buttons answer the bot ▸ Try on this screen")),
            entry("try_input", Hand.now("▶, ▶ Try next, and the picked input's ▶ Try it, or Try in More settings: which copy, what it opens, "
                    + "how long, and whether the game stays")),
            entry("go_to_screen", Hand.now("🧭 Go here")),
            entry("survey_area", Hand.now("⋯ Screen ▸ Survey a scrolling area…")),
            entry("edit_map", Hand.now("its actions, each above")),
            // look, act, picture, notes and setup
            entry("which_screen", Hand.now("❄ Freeze's line: Frozen: <screen>, lit on the graph and in the outline")),
            entry("missed_frames", Hand.now("the board's Missed frames, opened frozen")),
            // The board took input on the game until ● Live went (2026-12-15): by hand, it is the game's own window.
            entry("click", Hand.now("a click on the game's own window")),
            entry("key", Hand.now("a key on the game's own window")),
            entry("scroll", Hand.now("the wheel or a drag on the game's own window")),
            entry("describe", Hand.now("❄ Freeze's frame on the board")),
            entry("crop_pictures", Hand.now("✂ Cut on the frozen board, then the cut form")),
            entry("edit_pictures", Hand.now("🖼 Manage Pictures; a cut on the board as a new image for a picture")),
            entry("save_digits", Hand.now("a cut on the board as digits of a number")),
            entry("write_notes", Hand.now("the panel's Notes, Save notes")),
            entry("launch_game", Hand.now("▶ Launch on the board")));

    /** Every action the parity covers: edit_map's actions by their record, then the tools by name. */
    private static Set<String> actions() {
        Set<String> actions = new TreeSet<>();
        Arrays.stream(MapEdits.Edit.class.getPermittedSubclasses()).map(Class::getSimpleName).forEach(actions::add);
        Stream.of(MapTools.TOOLS, MapEdits.TOOLS, AreaTools.TOOLS).flatMap(List::stream).map(AssistantTool::name)
                .forEach(actions::add);
        actions.addAll(MAP_SIDE);
        return actions;
    }

    @Test
    void everyMapActionHasAHandPath() {
        List<String> missing = new ArrayList<>(actions());
        missing.removeAll(HANDS.keySet());
        assertEquals(List.of(), missing, "give each a hand path in 🗺 Screens");
    }

    @Test
    void theTableNamesNoActionThatIsGone() {
        Set<String> stale = new TreeSet<>(HANDS.keySet());
        stale.removeAll(actions());
        assertEquals(Set.of(), stale);
    }

    @Test
    void theMapSideToolsAreStillTools() {
        Set<String> tools = Stream.of(LookTools.TOOLS, ActTools.TOOLS, PictureTools.TOOLS, NotesTools.TOOLS,
                SetupTools.TOOLS).flatMap(List::stream).map(AssistantTool::name).collect(Collectors.toSet());
        for (String name : MAP_SIDE) assertTrue(tools.contains(name), name);
    }
}
