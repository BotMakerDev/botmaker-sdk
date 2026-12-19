// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.api.text.OcrLanguage;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.internal.emulator.ReadableSource;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.assist.ElementRows.Row;
import com.botmaker.sdk.plugin.assist.ElementSaves.As;
import com.botmaker.sdk.plugin.assist.ElementSaves.Pick;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The assistant's half of 🗺 Screens' element picker: on a target that shows its app's tree (an emulator), the inputs,
 * texts and lists the tree holds, said as the picker lists them, kind and words, never an id or a bound; and one of
 * them saved by its words, as the picker saves a ticked row ({@link ElementSaves#save}). Discovery tries these
 * instead of cut pictures there.
 */
final class ElementTools {

    record Saved(@Describe("its screen, as the map says") String screen,
                 @Describe("its words: Battery") String words,
                 @Describe(value = "its kind, when words repeat", optional = true) String kind,
                 @Describe(value = "button, marker or readout", optional = true)
                 String as,
                 @Describe(value = "true: its words are the user's; false: the app's own", optional = true) Boolean data,
                 @Describe(value = "the user's list it is a row of, as JSON {shape:RecentApp,fields:{name:\"Chrome\"}}",
                         optional = true) String shape,
                 @Describe(value = "for a row of several texts, those that are the user's (a count, a name, a date, a "
                         + "state): [\"1 print service on\"]; [] when every one is the app's own", optional = true)
                 List<String> users) {

        Saved(String screen, String words, String kind, String as, Boolean data, String shape) {
            this(screen, words, kind, as, data, shape, null);
        }
    }

    record Listed(@Describe(value = "the screen it shows: rows its shot lacks are marked", optional = true)
                  String screen) {
    }

    static final List<AssistantTool<?>> TOOLS = List.of(
            AssistantTool.named("list_elements")
                    .describedAs("An app's inputs, texts and lists in its tree, by kind and words")
                    .takes(Listed.class).handledBy(ElementTools::listElements),
            AssistantTool.named("save_element")
                    .describedAs("Saves a list_elements row to Elements and its screen; a marker starts a new map")
                    .takes(Saved.class).handledBy(ElementTools::saveElement));

    private ElementTools() {}

    static AgentReply listElements(Listed listed, AgentContext context) {
        StudioServices services = context.services();
        if (services == null || services.projectDir() == null) return AgentReply.refused(Frames.noProject());
        Optional<ReadableSource> readable = ScreenDesk.readable(context);
        if (readable.isEmpty()) return AgentReply.text(NO_TREE);
        Optional<UiTree> tree = readable.get().tree();
        if (tree.isEmpty()) return AgentReply.refused(UNREAD);
        String screen = listed == null || listed.screen() == null ? "" : listed.screen().strip();
        if (screen.isEmpty()) return AgentReply.text(listed(ElementRows.of(tree.get())));
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
        Optional<String> constant = ScreenBook.find(graph, screen);
        if (constant.isEmpty()) {
            return AgentReply.refused("No screen " + screen + " in the bot's Screens: read_map names them.");
        }
        Optional<String> shot = shotText(services, graph, constant.get());
        String said = listed(ElementRows.of(tree.get()), shot.orElse(null));
        return AgentReply.text(shot.isPresent() ? said
                : said + "\n" + screen + "'s shot is missing or reads no text: no row is marked changed.");
    }

    /**
     * The words read on {@code constant}'s shot, the frame its screen was mapped on, and on each of its surveyed areas'
     * whole content (2026-11-28: a row below the fold is on the content, not the shot), for
     * {@link #listed(List, String)}; empty when it names no shot, or neither reads any text.
     */
    private static Optional<String> shotText(StudioServices services, ScreenGraph graph, String constant) {
        Optional<Path> file = ScreenShots.file(services.resourcesDir(), FxCall.call(() -> ScreenMapRead.shape(services)),
                constant).filter(Files::isRegularFile);
        if (file.isEmpty()) return Optional.empty();
        List<Path> pictures = new ArrayList<>(List.of(file.get()));
        MapScreen screen = graph.screens().get(constant);
        if (screen != null) {
            screen.areas().values().stream().filter(Scrolling::isMapped)
                    .map(area -> services.resourcesDir().resolve(area.content())).filter(Files::isRegularFile)
                    .forEach(pictures::add);
        }
        List<String> read = new ArrayList<>();
        for (Path picture : pictures) {
            try {
                BufferedImage image = ImageIO.read(picture.toFile());
                if (image == null) continue;
                LookTools.recognise(image, null, OcrLanguage.ENGLISH).forEach(text -> read.add(text.text()));
            } catch (IOException | RuntimeException unread) {
                // A picture that does not read adds no words.
            }
        }
        String said = String.join("\n", read);
        return said.isBlank() ? Optional.empty() : Optional.of(said);
    }

    static AgentReply saveElement(Saved saved, AgentContext context) {
        StudioServices services = context.services();
        if (services == null || services.projectDir() == null) return AgentReply.refused(Frames.noProject());
        if (saved.words() == null || saved.words().isBlank()) {
            return AgentReply.refused("Give its words, as list_elements gives them. Nothing was saved.");
        }
        if (saved.screen() == null || !MapTools.isName(saved.screen().strip())) {
            return AgentReply.refused("Give the screen it goes on, in plain words. Nothing was saved.");
        }
        Optional<ReadableSource> readable = ScreenDesk.readable(context);
        if (readable.isEmpty()) return AgentReply.refused(NO_TREE);
        // The tree first, then the frame its shot is cut from, as ❄ Freeze reads them.
        Optional<UiTree> tree = readable.get().tree();
        if (tree.isEmpty()) return AgentReply.refused(UNREAD);
        boolean shaped = saved.shape() != null && !saved.shape().isBlank();
        // A shape is a readout; as a button, its rows are pressed too.
        boolean pressed = shaped && saved.as() != null && saved.as().strip().equalsIgnoreCase("button");
        if (shaped && !pressed && saved.as() != null && !saved.as().isBlank()
                && !saved.as().strip().equalsIgnoreCase("readout")) {
            return AgentReply.refused("A shape is saved as a readout, or a button pressing its rows, not "
                    + saved.as().strip() + ". Nothing was saved.");
        }
        ShapeSaves.Parsed parsed = shaped ? ShapeSaves.parse(saved.shape()) : null;
        if (parsed != null && parsed.refusal() != null) return AgentReply.refused(parsed.refusal());
        // A shape is read off the tree alone; a plain save cuts its shot from the frame.
        Optional<BufferedImage> frame = shaped ? Optional.empty() : Frames.look(context);
        if (!shaped && frame.isEmpty()) return AgentReply.refused(Frames.noScreen());
        Chosen chosen = chosen(ElementRows.of(tree.get()), saved.words(), saved.kind(), shaped ? null : saved.as());
        if (chosen.refusal() != null) return AgentReply.refused(chosen.refusal());
        Optional<String> screen = screenFor(services, saved.screen().strip(), shaped ? As.READOUT : chosen.pick().as());
        if (screen.isEmpty()) {
            return AgentReply.refused("No screen " + saved.screen().strip() + " in the bot's Screens: try_input adds "
                    + "one when an input opens it; the first screen is started by its marker. Nothing was saved.");
        }
        Row row = chosen.pick().row();
        String said;
        if (shaped) {
            said = ShapeSaves.save(context, screen.get(), tree.get(), row.node(), parsed.spec(), pressed);
        } else {
            ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
            String refused = refusedAsData(saved, row, graph.screens().get(screen.get()), tree.get());
            if (refused == null) refused = refusedAsCount(saved.data(), row);
            if (refused == null && chosen.pick().as() == As.MARKER && row.named() != null) {
                refused = refusedAsFrame(graph, screen.get(), row.named().element());
            }
            Judged judged = judged(row, saved.users(), Boolean.TRUE.equals(saved.data()));
            if (refused == null) refused = judged.refusal();
            if (refused != null) return AgentReply.refused(refused);
            // The user's words name no field: the readout is called after the element's id, not "brave".
            Pick pick = Boolean.TRUE.equals(saved.data())
                    ? new Pick(new Row(row.kind(), "", row.node(), row.named()), chosen.pick().as(), judged.boxes())
                    : new Pick(row, chosen.pick().as(), judged.boxes());
            said = ElementSaves.save(context, screen.get(), tree.get(), frame.get(), List.of(pick));
            if (!said.startsWith(ScreenEdits.NOT_WRITTEN) && pick.as() == As.BUTTON
                    && Reach.switchOf(ElementMatch.in(tree.get()), row.node()).isPresent()) {
                said = said + " " + FxCall.call(() -> switchFacts(services, screen.get()));
            }
        }
        return said.startsWith(ScreenEdits.NOT_WRITTEN) ? AgentReply.refused(said) : AgentReply.text(said);
    }

    /**
     * The {@code @Facts} booleans of {@code screen}'s switches, one per readout of a switch that feeds none yet, in the
     * group {@link #SWITCHES} and named after its button (2026-11-28, the user's call: a toggle is a game fact).
     */
    static String switchFacts(StudioServices services, String screen) {
        MapScreen on = ScreenBook.read(services).screens().get(screen);
        if (on == null) return "";
        StringBuilder said = new StringBuilder();
        on.readouts().forEach((field, readout) -> {
            if (!readout.isSwitch() || readout.fact() != null || !field.endsWith("On")) return;
            String name = field.substring(0, field.length() - 2);
            AgentReply fact = MapEdits.addFact(new MapEdits.AddFact(screen, name, MapEdits.FactKind.SHOWN, field,
                    SWITCHES, null), services);
            String text = fact.parts().isEmpty() ? "" : fact.parts().getFirst().text();
            said.append(said.isEmpty() ? "" : " ").append(fact.isRefused()
                    ? "Its switch is read by " + screen + "." + field + ", but no fact was made of it: " + text : text);
        });
        return said.toString();
    }

    /** The {@code @Facts} group a switch's state is kept in. */
    static final String SWITCHES = "Switches";

    /**
     * Why {@code row} is not saved while {@code data} is not given: its words, which find it, hold a number, most often
     * the user's count ("See all 29 apps" changes with every app installed, 2026-11-28). Null when they hold none, the
     * row is found by its id, or {@code data} says whose they are.
     */
    static String refusedAsCount(Boolean data, Row row) {
        if (data != null || row.named() == null || !row.named().byText() || row.words() == null
                || !row.words().matches("(?s).*\\d.*")) {
            return null;
        }
        return "\"" + row.words() + "\" holds a number, which finds it: if it is the user's (a count, a name, a date), "
                + "save it with data true; if the app always shows these words, with data false. Nothing was saved.";
    }

    /** The boxes, on the frame, of a row's texts judged the user's; or why the row is not saved. */
    record Judged(List<Rectangle> boxes, String refusal) {}

    /**
     * The texts {@code node} shows, its own and its children's, each once by its words, in the tree's order: a row of
     * Settings shows its title and its summary ("Printing", "1 print service on").
     */
    static List<UiNode> texts(UiNode node) {
        List<UiNode> texts = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        collect(node, texts, seen);
        return List.copyOf(texts);
    }

    private static void collect(UiNode node, List<UiNode> texts, Set<String> seen) {
        String text = node.text().strip();
        if (!text.isEmpty() && seen.add(text.toLowerCase(Locale.ROOT))) texts.add(node);
        for (UiNode child : node.children()) collect(child, texts, seen);
    }

    /**
     * {@code row}'s texts {@code users} names, judged the user's by the agent (2026-11-28, the user's call: telling the
     * user's data from the app's own is the agent's job, not the tool's). A row of several texts is refused until
     * {@code users} judges them, [] for none; a name not among them, or the words that find the row, is refused too.
     * A row of one text is judged by {@code data}, its words' box masked when it is true.
     */
    static Judged judged(Row row, List<String> users, boolean data) {
        List<UiNode> texts = texts(row.node());
        String listed = texts.stream().map(t -> "\"" + t.text().strip() + "\"").collect(Collectors.joining(", "));
        List<Rectangle> boxes = new ArrayList<>();
        if (data) boxes.addAll(boxesOf(row.node(), row.words().strip()));
        if (users == null) {
            return texts.size() < 2 ? new Judged(List.copyOf(boxes), null) : new Judged(List.of(), row.said()
                    + " holds several texts: " + listed + ". Say with users which are the user's (a count, a name, a "
                    + "date, a state), [] when every one is the app's own: theirs are greyed on its shot and never "
                    + "compared. Nothing was saved.");
        }
        for (String user : users) {
            String typed = user == null ? "" : user.strip();
            Optional<UiNode> text = texts.stream().filter(t -> t.text().strip().equalsIgnoreCase(typed)).findFirst();
            if (text.isEmpty()) {
                return new Judged(List.of(), "\"" + typed + "\" is not one of " + row.said() + "'s texts: " + listed
                        + ". Nothing was saved.");
            }
            if (typed.equalsIgnoreCase(row.words().strip())) {
                if (data) continue;   // masked already
                return new Judged(List.of(), "\"" + typed + "\" are the words that find " + row.said() + ": if they "
                        + "are the user's, save it with data true; users names its other texts. Nothing was saved.");
            }
            boxes.addAll(boxesOf(row.node(), typed));
        }
        return new Judged(List.copyOf(boxes), null);
    }

    /**
     * The boxes of every node under {@code row} showing {@code text} (any case): a value shown twice is masked twice.
     * The row itself only when nothing inside it shows the text, so a row whose label repeats its title is not masked
     * whole.
     */
    static List<Rectangle> boxesOf(UiNode row, String text) {
        List<Rectangle> inside = new ArrayList<>();
        for (UiNode child : row.children()) inside.addAll(boxesUnder(child, text));
        if (!inside.isEmpty() || !row.text().strip().equalsIgnoreCase(text)) return List.copyOf(inside);
        return List.of(row.bounds());
    }

    private static List<Rectangle> boxesUnder(UiNode node, String text) {
        List<Rectangle> boxes = new ArrayList<>();
        if (node.text().strip().equalsIgnoreCase(text) && !node.bounds().isEmpty()) boxes.add(node.bounds());
        for (UiNode child : node.children()) boxes.addAll(boxesUnder(child, text));
        return boxes;
    }

    /**
     * Ids of an app's frame, held by most of its pages: alone they tell no page. Android Settings' content_parent, title
     * and main_switch_bar each told several screens apart from none (2026-11-28).
     */
    static final Set<String> FRAME_IDS = Set.of("content_parent", "content_frame", "content", "title", "alertTitle",
            "message", "main_switch_bar", "search_app_list_menu", "action_bar", "toolbar", "recycler_view", "list",
            "settings_main_pane", "collapsing_toolbar", "app_bar");

    /**
     * Why {@code element} is not saved as {@code screen}'s only marker: it is found by an id alone, one of an app's frame
     * ({@link #FRAME_IDS}) or one another screen is told by too, and nothing else tells {@code screen} yet. Null when it
     * may be: with words, or beside a marker of the screen's own.
     */
    static String refusedAsFrame(ScreenGraph graph, String screen, Element element) {
        if (element == null || element.id() == null || element.words() != null || graph.screens().get(screen) == null) {
            return null;
        }
        String id = bareId(element);
        List<String> sharing = sharing(graph, screen, id);
        if (!FRAME_IDS.contains(id) && sharing.isEmpty()) return null;
        Markers set = graph.markers(screen);
        boolean ownMarker = !set.shown().isEmpty() || !set.texts().isEmpty() || !set.absent().isEmpty()
                || !set.absentTexts().isEmpty() || !set.absentElements().isEmpty()
                || set.elements().stream().anyMatch(e -> e.words() != null || e.id() != null
                        && !FRAME_IDS.contains(bareId(e)) && sharing(graph, screen, bareId(e)).isEmpty());
        if (ownMarker) return null;
        return id + " is found by its id alone, " + (sharing.isEmpty() ? "an id of the app's frame most of its pages hold"
                : "and tells " + String.join(", ", sharing) + " too") + ": alone it tells " + graph.shown(screen)
                + " from no other page. Save first a marker only " + graph.shown(screen) + " shows (a row's words, or "
                + "its title read in a box, edit_map add_text), then " + id + " beside it if needed. Nothing was saved.";
    }

    private static String bareId(Element element) {
        return element.id().substring(element.id().lastIndexOf('/') + 1);
    }

    /** The other screens told by an element found by {@code id} alone. */
    private static List<String> sharing(ScreenGraph graph, String screen, String id) {
        return graph.screens().keySet().stream().filter(c -> !c.equals(screen))
                .filter(c -> graph.markers(c).elements().stream().anyMatch(e -> e.words() == null && e.id() != null
                        && bareId(e).equals(id)))
                .map(graph::shown).toList();
    }

    /**
     * Why {@code row} is not saved by its words: {@code data} said they are the user's while they are its clue, or
     * they are words a shaped readout of {@code screen} reads as a row now. Null when it may be.
     */
    static String refusedAsData(Saved saved, Row row, MapScreen screen, UiTree tree) {
        if (Boolean.TRUE.equals(saved.data()) && row.named() != null && row.named().byText()) {
            return row.said() + " is the user's, and only its words find it. Save the list it is a row of with "
                    + "shape, its fields by the app's own clues. Nothing was saved.";
        }
        if (screen == null || row.named() == null) return null;
        return ShapeSaves.clash(row.named().element(), ShapeSaves.dataWords(screen, tree))
                .map(ShapeSaves::dataRefusal).orElse(null);
    }

    /** The screen's constant; on a map with no screen yet, a marker's screen started as the one the game opens on. */
    private static Optional<String> screenFor(StudioServices services, String typed, As as) {
        MapShape map = FxCall.call(() -> ScreenMapRead.written(services));
        Optional<String> found = map.named(typed);
        if (found.isPresent() || as != As.MARKER || !map.screens().isEmpty()) return found;
        FxCall.call(() -> ScreenEdits.newStartScreen(services, typed));
        return FxCall.call(() -> ScreenMapRead.written(services)).named(typed);
    }

    /** One row of {@code rows} chosen, with what it is saved as; or why none is, naming the candidates. */
    record Chosen(Pick pick, String refusal) {}

    /**
     * The one row of {@code rows} whose words are {@code words} (any case), of {@code kind} when given, saved
     * {@code as} (null: the first it offers). Copies of a list's row are one input, saved repeated: the first stands
     * for them. Refused with the candidates when none or several others match.
     */
    static Chosen chosen(List<Row> rows, String words, String kind, String as) {
        String typed = words.strip();
        // Its words as the tree holds them, or as list_elements said them, shortened.
        List<Row> worded = rows.stream().filter(r -> r.words().strip().equalsIgnoreCase(typed)
                || ElementRows.shortened(r.words()).equalsIgnoreCase(typed)).toList();
        // With no kind, an input wins over a text or a list of the same words (a list says its first row's): kind
        // names the others.
        List<Row> inputs = worded.stream().filter(Row::tappable).toList();
        List<Row> matching = kind == null || kind.isBlank() ? (inputs.isEmpty() ? worded : inputs) : worded.stream()
                .filter(r -> r.kind().displayName().equalsIgnoreCase(kind.strip())
                        || r.kind().name().equalsIgnoreCase(kind.strip().replace(' ', '_')))
                .toList();
        if (matching.isEmpty()) {
            List<Row> near = worded.isEmpty() ? rows.stream().filter(r -> r.words().toLowerCase(Locale.ROOT)
                    .contains(typed.toLowerCase(Locale.ROOT))).toList() : worded;
            return new Chosen(null, "No row \"" + typed + "\"" + (kind == null || kind.isBlank() ? "" : " of kind "
                    + kind.strip()) + " in the app's tree." + (near.isEmpty() ? " list_elements gives what it holds."
                    : " Close: " + said(near) + ".") + " Nothing was saved.");
        }
        // Rows that name one element are one input whatever the tree holds twice (a popup's title in its window and
        // in the window's own node, Android's permission dialog, Waydroid 2026-11-01): list_elements says them once.
        boolean copies = matching.size() > 1 && matching.stream().allMatch(r -> r.kind() == matching.getFirst().kind()
                && (r.named().repeated() || r.named().element().equals(matching.getFirst().named().element())));
        if (matching.size() > 1 && !copies) {
            return new Chosen(null, "\"" + typed + "\" is " + matching.size() + " rows: " + said(matching)
                    + ". Give kind to pick one. Nothing was saved.");
        }
        Row row = matching.getFirst();
        List<As> offered = As.offered(row);
        As picked = as == null || as.isBlank() ? offered.getFirst() : offered.stream()
                .filter(a -> a.name().equalsIgnoreCase(as.strip())).findFirst().orElse(null);
        if (picked == null) {
            return new Chosen(null, row.said() + " is saved as " + offered.stream().map(a -> a.name()
                    .toLowerCase(Locale.ROOT)).collect(Collectors.joining(" or ")) + ", not " + as.strip()
                    + ". Nothing was saved.");
        }
        return new Chosen(new Pick(row, picked), null);
    }

    /** One line per row: kind and words, how it is found, what it may be saved as. Never an id's value or a bound. */
    static String listed(List<Row> rows) {
        return listed(rows, null);
    }

    /**
     * {@link #listed(List)}, a row whose words {@code shotText}, the text read on its screen's shot, lacks marked
     * changed since the shot: likely the user's data (a list's items, a count, a time), which the screen's mapping
     * never showed. Null {@code shotText}: nothing marked.
     */
    static String listed(List<Row> rows, String shotText) {
        if (rows.isEmpty()) return NOTHING;
        // Whole words of the shot, padded so a row's words match only as whole words ("3" is not in "13:05").
        String shot = shotText == null ? null : " " + plain(shotText) + " ";
        // Only words the app draws can be read on a shot: a label (an icon's description) never is.
        List<Row> drawn = shot == null ? List.of() : rows.stream()
                .filter(r -> !plain(r.words()).isEmpty() && drawsText(r.node(), r.words())).toList();
        Set<Row> changed = drawn.stream().filter(r -> !shot.contains(" " + plain(r.words()) + " "))
                .collect(Collectors.toSet());
        // A shot that reads few of the rows is another screen's or another script's: it tells nothing.
        boolean misread = changed.size() * 2 > drawn.size();
        List<String> lines = new ArrayList<>();
        for (Row row : rows) {
            StringBuilder line = new StringBuilder("- ").append(row.said()).append(": by ")
                    .append(ElementRows.clues(row.named().element(), row.words()));
            if (!misread && changed.contains(row)) line.append("; changed since the shot, likely the user's");
            if (row.named().repeated()) line.append("; one of a list's copies, saved repeated");
            if (row.named().byIndex()) line.append("; told apart by its place only");
            line.append("; as ").append(As.offered(row).stream().map(a -> a.name().toLowerCase(Locale.ROOT))
                    .collect(Collectors.joining(" or ")));
            lines.add(line.toString());
        }
        // Copies say the same: listed once each.
        List<String> once = lines.stream().distinct().toList();
        return once.size() + (once.size() == 1 ? " row" : " rows") + " in the app's tree; save_element saves one by "
                + "its words:\n" + String.join("\n", once) + (misread && !drawn.isEmpty() ? "\nThe shot reads few of "
                + "these rows (another screen, or another script): no row is marked changed." : "");
    }

    /** Whether {@code node} or a node inside it shows {@code words} as its text, drawn on screen. */
    private static boolean drawsText(UiNode node, String words) {
        if (node.text().equals(words)) return true;
        return node.children().stream().anyMatch(child -> drawsText(child, words));
    }

    /**
     * {@code text} as words compared across a reading: letters and digits only, lower case, one space between, so an
     * OCR's line breaks, stray marks and spacing do not tell a row from its shot.
     */
    static String plain(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    private static String said(List<Row> rows) {
        return rows.stream().map(Row::said).distinct().collect(Collectors.joining(", "));
    }

    static final String NO_TREE = "No tree here: this target shows no app's inputs (a game, a window). Cut pictures "
            + "instead (crop_pictures).";
    static final String UNREAD = "The app's tree could not be read: look again (screenshot), then list_elements.";
    static final String NOTHING = "Nothing in this app's tree to save: cut pictures instead (crop_pictures).";
}
