// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.toolkit.Modals;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.List;

/**
 * What each sign of 🗺 Screens means: the toolbar's ? opens it as a short legend. The tooltips it repeats are kept
 * here too, so a tooltip and the legend never say two things of one button.
 */
final class MapGuide {

    // --- the toolbar ---
    static final String FIT = "Zoom to show the whole map; one too big to read whole is shown as wide as the "
            + "window, and scrolls down";
    static final String ZOOM_OUT = "Zoom out (the wheel zooms about the pointer; a right drag pans)";
    static final String ZOOM_IN = "Zoom in";
    static final String TIDY = "Work the groups out again from the map as it is now, and put every card you moved "
            + "back in its group. Until then a screen keeps its group, and a new one joins the group that opens it";
    static final String OPEN = "Open 🗺 Screens, with each screen's inputs and actions";
    static final String GUIDE = "What each sign on the map means";
    static final String PANEL = "Show or hide the panel on the right: the screen picked, and the run";
    static final String FULL_SCREEN = "The window full screen, or back (F11; Esc leaves it too)";
    static final String MORE = "The map's other actions: tidy, full screen, undo and redo, and the frames the latest "
            + "run missed";
    static final String NOT_DRAWN = "Ways back, and other ways into a screen that has its line already: a screen's "
            + "panel lists where each of its inputs leads";

    // --- the explore run ---
    static final String WHAT_TO_MAP = "What the run maps, in plain words (\"the shop and its offers\"): a crew of "
            + "workers then goes toward it. Empty, it maps everything";
    static final String EXPLORE = "Starts a run that explores the game and maps it until stopped; this page fills in as "
            + "it goes. ▾ for a single pass over the map";
    static final String STOP_EXPLORING = "Stops the run; what it mapped stays";
    static final String RUN_TAB = "The game live, who works on what and why, the run's events, the crew's logs and the "
            + "summary; a run that starts opens it, and a click on a screen goes back to that screen's tab. The bot's "
            + "other live runs are chips above the game: a click watches one";
    static final String ADDED = "This run put it on the map";
    static final String UNMAPPED = "The run found this screen, and it is not on the map yet";
    static final String UNKNOWN = "The bot's runs met this screen, and it is not on the map. Click it to map it, or to "
            + "ignore it";
    static final String MAP_UNKNOWN = "Puts this screen on the map: its button is pressed when that is free, and the "
            + "marker cut starts on what opens. A button that is not free is left for you to press";
    static final String IGNORE_UNKNOWN = "Takes the card off the map; it comes back when the screen looks different";
    static final String RING = "A thick ring: the run is on this screen now. Thin: it was there just before";
    static final String TAKEN = "The yellow link: the button the run pressed to get where it is";

    // --- a card's badges ---
    static final String LOCKED = "Every way in is locked on this account";
    static final String FOLDED = "Folded: Unfold in its right-click menu, or double-click it in the overlay's pane";

    // --- the screen tabs and their jump bar ---
    static final String SCREEN_TAB = "A screen opened shows in the italic tab, which the next one opened replaces; "
            + "editing the screen or double-clicking its tab keeps it. × closes it";
    static final String JUMP_BACK = "Back to the screen looked at before";
    static final String JUMP_FORWARD = "Forward again";
    static final String JUMP_ANY = "Open any screen of the map by its name";
    static final String JUMP_CHIPS = "Open a screen this one's ways lead to, the one it opens from (↩), or one looked "
            + "at lately, in the map; the game is not moved";

    // --- the toolbar's ▶▶ ---
    static final String NEXT_UNTRIED = "Pick the next input to try, on the screen Discovery explores next, and show "
            + "it big: ▶ Try then tries it";

    /**
     * A part of the side panel or of the picked input's editors, each with a line always shown under its title saying
     * what it is for. A part folds; those the input's kind needs open at first, the rest folded, and each then stays
     * as it was last left on this computer ({@link PanelParts}).
     */
    enum Part {
        MARKERS("Markers", "What tells this screen apart: pictures that all show on it, pictures it never shows, "
                + "words it reads."),
        INPUTS("Inputs", "Everything pressed on it: buttons, hotkeys, areas. A click on one, or on its box on "
                + "the board, goes to the screen it opens; a right-click picks it. ▶ tries one, ⋯ edits it."),
        GOES_TO("Goes to", "The screens it opens, each with the button pressed: the blue lines on the map. A click on "
                + "one picks it there."),
        COMES_FROM("Comes from", "The screens that open it, each with the button pressed: the orange lines on the map. "
                + "A click on one picks it there."),
        WAYS_IN("Ways in", "Each input of another screen that opens this one, to edit; the first is how it was found."),
        SCREEN_LOOKS("Looks", "Other looks of the whole screen, an event's skin: each shows only while its method "
                + "says so."),
        WAY_BACK("Way back", "What a walk presses to leave it: its own input, else the usual close button, never a key."),
        OWES("Owes", "What is left to cut or try here, as Discovery noted it."),
        NOTES("Notes", "Your notes on it: what it spends and earns, its timers, its quirks."),
        ANSWERS("How buttons answer the bot", "How a button looks while the bot hovers, holds or focuses it, so a "
                + "run never takes that for a version: tried on two of this screen's buttons, kept by hand."),
        PRESSED_BY("Pressed by", "How the run presses it: a click, a double or right click, a hold, a hover."),
        TEXT_FIELD("Text field", "A field the run types into: the words typed, the field cleared first, Enter "
                + "after."),
        DRAG("Drag", "Dragged rather than clicked: onto a picture or into an area, over a time."),
        BUTTON_LOOKS("Looks", "Other pictures of this button and what each means: Disabled is never pressed, "
                + "Selected tells a tab."),
        COPIES("Copies", "When its picture shows more than once: which copy is pressed, and in what order."),
        WHERE("Where", "Where it is found: at its own place, or beside another picture, or a grid of spots there."),
        GROUP("Scrolling area", "The list or view that scrolls it is one button of, if any."),
        KEYS("Keys", "The key or combination pressed, and how long it is held."),
        WORDS("Words", "The words it is known by, read in its area."),
        CODE("Code", "The bot's own method a run runs as its press. Discovery never tries it."),
        MEMBERS("Members", "The strip's buttons, in their order along it."),
        STRIP_SCROLL("Scroll", "How it moves to bring one of its buttons into view: wheel notches or a drag, measured "
                + "once."),
        NODES("Nodes", "The tree's nodes, how they link and where their offsets place them."),
        TREE_SCROLL("Scroll", "How the tree's view moves to reach a node out of view."),
        TRY("Try", "Presses it on the game now and records what it did.");

        private final String title;
        private final String caption;

        Part(String title, String caption) {
            this.title = title;
            this.caption = caption;
        }

        String title() {
            return title;
        }

        String caption() {
            return caption;
        }

        /**
         * Whether it opens at first for {@code input} (null: a part of the screen's panel): a screen's markers and
         * inputs; a button's press and looks, its field or drag when it is one; every part of a hotkey, words, an area,
         * a strip, a tree or custom code, which shows only for its own kind; and Try.
         */
        boolean opensFor(Input input) {
            return switch (this) {
                case GOES_TO, COMES_FROM, MARKERS, INPUTS, PRESSED_BY, BUTTON_LOOKS, KEYS, WORDS, CODE, MEMBERS,
                     STRIP_SCROLL, NODES, TREE_SCROLL, TRY -> true;
                case TEXT_FIELD -> input instanceof Button button && button.isField();
                case DRAG -> input instanceof Button button && button.isDrag();
                case WAYS_IN, SCREEN_LOOKS, WAY_BACK, OWES, NOTES, ANSWERS, COPIES, WHERE, GROUP -> false;
            };
        }

        /** Whether it opens by what the button is, never as it was last left: its field, its drag. */
        boolean followsKind() {
            return this == TEXT_FIELD || this == DRAG;
        }
    }

    // --- the side panel ---
    static final String TRY_NEXT = "Try the next untried input, as the assistant's try_input does";
    static final String UNTRIED = "How many of its inputs were never pressed";
    static final String TURN = "⇄ Other way round shows the way back from the second to the first";
    static final String GO_THERE = "Walks the game there from the screen it is on now, as a run would";
    static final String CUT_INPUTS = "Draw boxes around more of its buttons: each is noted untried";
    static final String CUT_MARKER = "Draw a box around a part only this screen shows; on a screen with markers, one "
            + "more of them: it shows where all of them are found";
    static final String NAME_SCREEN = "Calls the screen as the game does, then its marker is cut: a part only it shows";
    static final String ALL_CUT = "Every button this screen shows is on the map: the screen is then done. One missing is "
            + "cut with ✂ Cut inputs first";
    static final String GO_HERE = "Walk the game here by the map, as Navigate.to does in a run";
    static final String ADD_MARKER = "One more marker from a picture the bot has, or a picture this screen never "
            + "shows where a look-alike does";
    static final String LEADS_TO = "Pick the screen of the map this input opens: one more way into it";
    static final String ON_ITS_OWN = "Pick the screen this one follows by itself, nothing pressed: Home after the "
            + "loading screen, Battle after Entering battle. A walk waits for it, up to the time that screen loads in";
    static final String REMOVE_BACK ="Take its own way back off: a walk then closes it by the usual close button, "
            + "never a key";

    // --- the board, live ---
    static final String FREEZE = "Grab the game's frame now, lossless, to take a screen's shot or make a new screen "
            + "of it; ▶ Play shows the game live";
    static final String PLAY = "Play the game here: each click on its picture goes to the game, and the screens and "
            + "buttons it opens are put on the map as you go";
    static final String PLAY_STOP = "Stops playing; what was kept stays on the map";
    static final String PLAY_UNDO = "Takes back the last thing kept, and asks it again";
    static final String PLAY_MARK = "The next click only marks a button as never pressed, such as one that spends gems: "
            + "nothing is sent to the game";
    static final String PLAY_BACK = "Presses the game's own back: Escape in a window, Back on a phone. When it leads back "
            + "it is noted as the screen's way back";
    static final String PLAY_TYPE = "What you type goes to the game, after a click on its picture. It is never noted. "
            + "Some games take no key while another window is in front";
    static final String PLAY_LIST = "Stops playing, then scrolls the area to its end and back and puts it on the map";
    static final String PLAY_KEEP = "Puts this on the map; pressing the next button does too";
    static final String PLAY_BOX = "Draw the button's box yourself, on the picture taken before the press";
    static final String PLAY_NOT = "An animation, or a small change in place: nothing is put on the map";
    static final String PLAY_LEAVE = "Puts nothing on the map";
    static final String PLAY_NEW = "It gets its own name on the map";
    static final String PLAY_OVER = "Ticked: a window that leaves the screen behind it in view. Closed, it shows that "
            + "screen again; with no button pressed, it is noted as opening by itself";
    static final String PLAY_SAME = "Something moved in it: nothing is put on the map";
    static final String PLAY_SHOTS = "For checking how well BotMaker reads your game. Kept on this PC only, outside your "
            + "bot, until you delete them";
    static final String PLAY_MOUSE = "Presses use your own pointer until you stop playing";
    static final String MISSED = "A frame the latest run saved when a wait timed out, opened frozen";
    static final String RETAKE_FROZEN = "This frame as the screen's shot, while its markers show on it; a frame showing "
            + "one of its looks is that look's shot";
    static final String LOOK_PICK = "Which look of this screen the shot and the inputs show: a look's own inputs only "
            + "on it, its own shot once one was taken while the game showed it";
    static final String NEW_FROM_FROZEN = "A new screen with this frame as its shot; cutting then starts on it, its "
            + "marker first";
    static final String CUT_FROZEN = "Draw pictures on this frame, then say what each is: a marker, a button, its way "
            + "back, a look, a scrolling area's button, a readout, digits or a new image for a picture";
    static final String CUT_IGNORE = "A drag inside a cut is the part of it a run skips: a timer, a count";
    static final String CUT_SAVE = "Name each cut and say what it is; saved as crop_pictures saves it";
    static final String CUT_WATCH = "For a thing that moves: watches it on the live game until its loop repeats and "
            + "keeps its frames";
    static final String CUT_WATCH_LONGER = "Watches it again, keeping the frames it has: for a pose it missed";
    static final String CUT_AS_FRAME = "Saves the cut as one more frame of that picture, for a pose its watch missed";
    static final String ADD_HOTKEY = "A key this screen answers, noted untried";
    static final String ADD_AREA = "A new scrolling area holding the screen's buttons in none yet, ticked in order, "
            + "which ways it moves and how it is scrolled; Survey a scrolling area… then places each on it";
    static final String REPEATED = "The screen shows it more than once: a way and a run pick the copy they press";
    static final String STATES = "What this look means. Or type one of the bot's own: Blocks.MAXED is never pressed, "
            + "Presses.BADGE is; a new one is added to States.java";
    static final String CYCLES = "Each press shows its next look, the usual one first again after the last";
    static final String GESTURE = "How a run presses it: a click, a double or right click, a hold of the time beside "
            + "it, or the pointer only moved onto it for what opens on hover";
    static final String VERDICT = "Whether a run exploring alone presses it: free (nothing spent), spends a fact (only "
            + "while it may spend what the fact counts), never with why (premium currency, real money), or none: not "
            + "judged yet, so it is not pressed";
    static final String KEY_HOLD = "How long the keys stay down; 0 taps them";
    static final String FIELD = "A text box: clicked, then its text typed, one of the bot's Texts. Blank, a body gives "
            + "the text (Navigate.type), and no walk goes through it";
    static final String DRAG = "Pressed, moved onto a picture or into an area beside one, and let go: a card "
            + "onto its slot, a slider, a swipe. A picture not on the screen leaves it unpressed";
    static final String TEXT_MARKER = "Words read inside an area beside a picture that tell the screen too, read only once its pictures "
            + "say it may be this one: a line that is the words, whatever its case, a misread letter forgiven in longer "
            + "words";
    static final String TEXT_BUTTON ="Clicked where its words are read inside its area: a line that is the words, "
            + "whatever its case, a misread letter forgiven in longer words. Cut around the words, beside a picture, to "
            + "make one";
    static final String SPOT = "A spot with no picture of its own, an avatar or a custom upload: pressed beside a "
            + "picture that always shows near it, at the same distance in that picture's sizes, and only when it is "
            + "found. Cells: the cut is a grid of that many equal cells, an inventory's slots";
    static final String READOUT = "Read on the screen picked, as a readout of the cut's name: a body reads it by "
            + "Navigate.read or Navigate.number while the game shows that screen. Names which one it shows: the "
            + "hero's name on a hero's page, read by Navigate.subject";
    static final String PLACE = "Found only where it sits from a picture: the Claim right of a row's title. The copy "
            + "nearest the picture that meets the side is pressed; none, and nothing is";
    static final String WAY_COPY ="The copy of this repeated button the way goes through";
    static final String TRY_HOW = "Tries it as try_input does: which copy, the name of the screen it opens, how long it "
            + "is given, and whether the game stays here after";
    static final String STRIP_MEMBERS = "Its buttons in the strip's order, each looked for anywhere along it and "
            + "scrolled to over another that shows";
    static final String STRIP_SCROLL = "How it is scrolled: the wheel turned some notches, or the pointer dragged; "
            + "none takes the strip off, its buttons looked for at their places";
    static final String MEASURE = "Scrolls it once as try_input does, and writes how far its buttons move and how "
            + "long they glide";
    static final String IN_AREA = "Puts this button in a scrolling area of the screen, or in a new one";
    static final String AREA_SCROLL = "How it is scrolled: the wheel turned some notches, the pointer dragged, or none "
            + "when everything it holds fits";
    static final String TREE_NODES = "Its nodes where their offsets place them: drag one beside a node it is linked "
            + "to to place it there, click one to edit its button";
    static final String UNLOCKED_BY = "The nodes whose line leads to it: they unlock it";
    static final String PLACE_NODE = "Where it sits from a node it is linked to, in that node's widths and heights";
    static final String TREE_SCROLL = "How it is scrolled: its view dragged, the wheel turned some notches, or none "
            + "when it fits on the screen";
    static final String MEASURE_TREE = "Measures where each linked pair in view sits, moves the view once and "
            + "measures again, as try_input does over a node";

    /** One sign and what it means; {@code style} draws the sign as a pill of that class, null as plain text. */
    record Entry(String sign, String style, String meaning) {}

    /** A heading and its signs. */
    record Section(String title, List<Entry> entries) {}

    private static final List<Section> SECTIONS = List.of(
            new Section("The toolbar", List.of(
                    new Entry("Find a screen…", null, "Lists the screens whose name, constant, inputs, pictures or "
                            + "notes have the words; ↑ ↓ and Enter or a click zooms to one, Esc fits the map again."),
                    new Entry("▶▶ Next untried", null, NEXT_UNTRIED + "."),
                    new Entry("− Fit +", null, FIT + "; the wheel zooms about the pointer, a right drag pans."),
                    new Entry("▤ Panel", null, PANEL + "; this computer remembers which."),
                    new Entry("⋯", null, MORE + "; each is below. ▶▶, ▤ and ⋯ are in the 🗺 Screens window, not "
                            + "the overlay's tab."),
                    new Entry("N links not drawn", null, NOT_DRAWN + "."),
                    new Entry("⋯ Tidy", null, TIDY + "."),
                    new Entry("⋯ ⛶ Full screen", null, FULL_SCREEN + "."),
                    new Entry("⋯ ↶ Undo ↷ Redo", null, "Undo and redo, in Studio's own history (Ctrl+Z, Ctrl+Y), "
                            + "each named for its step: a map edit and a code edit are undone in the order they were "
                            + "made."),
                    new Entry("⋯ Missed frames ▸", null, MISSED + ", to make it a screen's shot or a new screen; "
                            + "there only when the latest run saved one."))),
            new Section("While a run explores", List.of(
                    new Entry("What to map", null, WHAT_TO_MAP + "."),
                    new Entry("▶ Keep exploring", null, EXPLORE + ". ■: " + STOP_EXPLORING + "."),
                    new Entry("Run, beside the map", null, RUN_TAB + "."),
                    new Entry(RunState.DONE.sign(), null, RunState.DONE.meaning() + "."),
                    new Entry(RunState.IN_PROGRESS.sign(), null, RunState.IN_PROGRESS.meaning() + "."),
                    new Entry(RunState.UNKNOWN_YET.sign() + " (dashed)", null, RunState.UNKNOWN_YET.meaning() + "."),
                    new Entry(RunState.NEEDS_YOU.sign(), null, RunState.NEEDS_YOU.meaning() + "."),
                    new Entry("new", null, ADDED + "."),
                    new Entry("a ring", null, RING + "."),
                    new Entry("a yellow link", null, TAKEN + "."))),
            new Section("Screen tabs", List.of(
                    new Entry("GUILD (italic)", null, SCREEN_TAB + "."),
                    new Entry("◀ ▶", null, JUMP_BACK + "; " + JUMP_FORWARD + "."),
                    new Entry("GUILD ▾", null, JUMP_ANY + "."),
                    new Entry("ways out · back · recent", null, JUMP_CHIPS + "."))),
            new Section("The Screen tab", List.of(
                    new Entry("Graph | Screen", null, "The map, or the picked screen's shot as big as the tab."),
                    new Entry("a box", null, "Picks its input: the panel shows it first, with the screens it leads "
                            + "to (→ picks one) and Leads to…; ✕ picks none. Under it, what it does (information "
                            + "only, comes and goes, never, locked), a button's looks and copies, a hotkey's key, "
                            + "and ▶ Try: " + TRY_HOW + "."),
                    new Entry("Repeated", null, REPEATED + "; each way it leads by says its copy: " + WAY_COPY
                            + "."),
                    new Entry("Cycles", null, CYCLES + "."),
                    new Entry("Scrolling area…", null, IN_AREA + "."),
                    new Entry("Members", null, "A strip's: " + STRIP_MEMBERS + "."),
                    new Entry("Scroll", null, "An area's: " + AREA_SCROLL + ". A strip's: " + STRIP_SCROLL
                            + ". ▶ Scroll and measure: " + MEASURE
                            + ". A tree's: " + TREE_SCROLL + ". ▶ Scroll and measure: " + MEASURE_TREE + "."),
                    new Entry("Nodes", null, "A tree's: " + TREE_NODES + ". Unlocked by…: " + UNLOCKED_BY
                            + ". Place…: " + PLACE_NODE + "."),
                    new Entry("Leads to…", null, LEADS_TO + ", as try_input records an input that led to a screen "
                            + "mapped already."),
                    new Entry("Fit", null, "Draws the shot as wide as the tab; the wheel zooms, a drag moves it."),
                    new Entry("▶ Play", null, PLAY + ". Beside the picture it asks what a new screen is called and "
                            + "what was pressed, both filled in when the game says them; going on playing keeps them. "
                            + "Undo: " + PLAY_UNDO + ". Mark without pressing: " + PLAY_MARK + ". A press held down is "
                            + "noted as a hold as long; a drag and the wheel only move the game. ◁ Back key: "
                            + PLAY_BACK + ". Type into the game: " + PLAY_TYPE + ". " + PlayShots.KEEP + ": "
                            + PLAY_SHOTS + "."),
                    new Entry("❄ Freeze", null, FREEZE + ". The line under the bar names the screen it shows, by its "
                            + "markers, which the graph lights; ❄ Again grabs a new one. Retake its shot — " + RETAKE_FROZEN + " — or New "
                            + "screen: " + NEW_FROM_FROZEN + ". A frame of no screen of the map offers New screen "
                            + "first: name it, then cut; with a screen picked that owes its marker, that marker's "
                            + "cut. Another screen picked puts the frame away, unless it holds cuts."),
                    new Entry("✂ Cut", null, CUT_FROZEN + ". ▢ ⬭ ✎ pick the shape (✎: click its corners, then "
                            + "its first corner again or ✓ Close shape); ▨ Skip a part: " + CUT_IGNORE + "; a click "
                            + "on a cut (its number, for a free shape) picks it: a drag moves it, its corners resize "
                            + "it, Delete takes it off; ✓ Save: " + CUT_SAVE + ". A refused cut stays to fix. "
                            + "◉ Watch, with one cut drawn or picked: " + CUT_WATCH + "; the form shows them, each "
                            + "ticked, and ◉ Watch longer: " + CUT_WATCH_LONGER + ". A cut named as a picture the bot "
                            + "has, of its size: " + CUT_AS_FRAME + "."),
                    new Entry("▶ Launch", null, "Starts the game the bot launches, when it is not up."))),
            new Section("A card", List.of(
                    new Entry("under the picture", null, "The bar in its state's colour. The pointer held on a card says its "
                            + "state in the words below, and how many of its inputs were tried."),
                    new Entry("owes its marker", "screen-pill-owes", "Nothing tells this screen yet: cut its marker, "
                            + "a part only it shows. \"nothing cut\": it has a marker but no input."),
                    new Entry("2 left", "screen-pill-untried", "Inputs are left to press, untried or failed, as a run "
                            + "exploring reads them. \"not all cut\": every input cut is done, but the screen does not "
                            + "say all its inputs are cut: ✂ Cut the ones missing, then press ✓ Every input is cut in its "
                            + "panel."),
                    new Entry("✓ done", "screen-pill-finished", "All cut, and no input left; \"not seen\" counts inputs "
                            + "that come and go and were not there."),
                    new Entry("list", "screen-pill-plain", "Its shape once finished, a window over another "
                            + "screen, or a screen reached only at times or locked; such a card is drawn dashed."),
                    new Entry("Build", "screen-pill-stage", "The stage its notes say it reached."),
                    new Entry("🔒", null, LOCKED + "."),
                    new Entry("⊕", null, FOLDED + "."),
                    new Entry("3?", null, UNTRIED + "."),
                    new Entry("no way back", null, "No way known leads home from it: cut its way back, or a button "
                            + "that leaves it."),
                    new Entry("a pulsing card", null, "It is being tried."),
                    new Entry("click", null, "Picks the screen and shows it big in the Screen tab, its panel on the "
                            + "right."),
                    new Entry("drag", null, "Moves a card; it keeps that place in the bot's Screens. Its right-click "
                            + "menu folds what is below it (in the overlay's pane, a double-click)."))),
            new Section("Groups and lines", List.of(
                    new Entry("a box", null, "Screens that mostly open each other, named after the first of them, "
                            + "with how many it holds. The screens no button opens are in the box No way in."),
                    new Entry("a line", null, "The first way into a screen, from the screen that opens it, in the "
                            + "same box. Each screen has one at most."),
                    new Entry("an arrow between boxes", null, "One of the first box's screens opens one of the "
                            + "other's. Its number says how many screens it opens there, when more than one; the "
                            + "pointer held on it names them."),
                    new Entry("click", null, "A line shows the picture it is clicked by; a right-click says when "
                            + "its way is open."),
                    new Entry("a red line", null, "Its button did not take when last pressed; its right-click says "
                            + "why."),
                    new Entry("a screen picked", null, "Its ways out are blue and its ways in orange, a dashed one "
                            + "open only while a method of the bot says so. Each screen at the other end shows the "
                            + "button pressed, one both ways has both colours, and the rest is dimmed. A click on an "
                            + "empty place brings the map back."),
                    new Entry("Shift-click", null, "Picks a second screen: the way from the first to it is drawn "
                            + "yellow and numbered, one number a step, and the panel lists the steps. " + TURN + "."))),
            new Section("The panel", List.of(
                    new Entry("▶ Try", null, "Clicks one input on the game and records what it did."),
                    new Entry("▶ Try next", null, TRY_NEXT + "."),
                    new Entry("✂ Cut inputs", null, CUT_INPUTS + ", on the board: the frame frozen there, the game "
                            + "frozen now, or the screen's shot. Its ▾ cuts over the game window instead."),
                    new Entry("✂ Cut marker", null, CUT_MARKER + ". Markers lists them, and the pictures it never "
                            + "shows; ✕ takes one off."),
                    new Entry("＋ Marker from a picture…", null, ADD_MARKER + "."),
                    new Entry("parts", null, "Each part says under its title what it is for, and folds by its "
                            + "title; the parts an input's kind needs open at first, and each stays as you left it."),
                    new Entry("＋ Hotkey…", null, "In ⋯ Screen: " + ADD_HOTKEY + "."),
                    new Entry("＋ Scrolling area…", null, "In ⋯ Screen: " + ADD_AREA + "."),
                    new Entry("Ways in", null, "Each screen and input it is reached from; its ⋯ says when the way is "
                            + "open, or takes it off. The first is how it was found. ＋ After a screen, on its "
                            + "own…: " + ON_ITS_OWN + "."),
                    new Entry("Looks", null, "The looks the screen has; each one's ⋯ names the method it shows only "
                            + "while."),
                    new Entry("Way back ✕", null, REMOVE_BACK + "; the input it was stays, untried."),
                    new Entry("🧭 Go here", null, GO_HERE + "."),
                    new Entry("⋯ Screen", null, "Rename; A window over a screen, for one that leaves the screen "
                            + "behind it in view, opened by a button or by the game itself; Start screen, the one the "
                            + "game opens on (its loading screen); A tab of the screen it opens from; "
                            + "The next screen shows within…, how long a walk waits on it for the screen after it; "
                            + "retake the shot; add pictures the bot has; a new screen from here; not a screen, "
                            + "when its way in only changes the screen above; delete; ＋ Hotkey, ＋ Scrolling area. "
                            + "A card's right-click opens the same menu, with Fold."),
                    new Entry("the shot", null, "On the Screen tab, big: click a box to pick its "
                            + "input. A picture shows ← to go back to its screen. Each box is where its "
                            + "picture is on the shot; a dashed one is away from its picture's place (placed again "
                            + "while the game shows the screen, it gets a copy of its own there); one not on the shot "
                            + "is listed under it, and its row says not on shot."))),
            new Section("An input's ⋯", List.of(
                    new Entry("Result", null, "What it did: untried, tried (opening nothing), leaves for a screen "
                            + "reached otherwise, or opens a new one."),
                    new Entry("Information only", null, "It only tells: Discovery tries it last."),
                    new Entry("Comes and goes", null, "It is not always there: a try that does not see it is not a "
                            + "failure."),
                    new Entry("Only there while", null, "A method of the bot that says when it is there."),
                    new Entry("Never…", null, "Never clicked, and why: it spends gems or real money."),
                    new Entry("Locked by…", null, "A picture proving it locked, a padlock on it."),
                    new Entry("Use as the way back", null, "A walk leaves the screen by this input."),
                    new Entry("Remove from this screen", null, "Takes the input off the screen; its picture "
                            + "stays."))));

    private MapGuide() {}

    /** The legend's sections, in the order it shows them. */
    static List<Section> sections() {
        return SECTIONS;
    }

    /** Opens the legend beside {@code owner}. */
    static Stage open(StudioServices services, Window owner) {
        VBox all = new VBox(14);
        all.setPadding(new Insets(14));
        for (Section section : SECTIONS) {
            Label heading = new Label(section.title());
            heading.getStyleClass().add("screen-panel-heading");
            VBox lines = new VBox(6);
            for (Entry entry : section.entries()) {
                Label sign = new Label(entry.sign());
                if (entry.style() != null) sign.getStyleClass().addAll("screen-pill", entry.style());
                else sign.getStyleClass().add("screen-guide-sign");
                HBox signBox = new HBox(sign);
                signBox.setMinWidth(130);
                signBox.setPrefWidth(130);
                signBox.setAlignment(Pos.TOP_LEFT);
                Label meaning = new Label(entry.meaning());
                meaning.setWrapText(true);
                meaning.setMinHeight(Region.USE_PREF_SIZE);
                HBox.setHgrow(meaning, Priority.ALWAYS);
                lines.getChildren().add(new HBox(10, signBox, meaning));
            }
            all.getChildren().addAll(heading, lines);
        }
        ScrollPane scroller = new ScrollPane(all);
        scroller.setFitToWidth(true);
        scroller.getStyleClass().addAll("screen-map", "screen-panel-scroller");
        scroller.getStylesheets().add(ScreenCanvas.SHEET);
        return Modals.window(services, owner, Modals.Frame.modeless("🗺 Screens guide", 560, 640, 380, 300),
                scroller);
    }
}
