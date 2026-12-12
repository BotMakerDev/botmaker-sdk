// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.bot.chains.Chains;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.LinkEdits;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.vision.ShotMask;
import com.botmaker.sdk.plugin.assist.ElementNames.Named;
import com.botmaker.sdk.plugin.assist.ElementRows.Row;
import com.botmaker.shared.emulator.tree.UiTree;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The rows ticked in the picker, saved together (spec § The picker, step 5): each a constant of the bot's
 * {@code Elements}, named again on the frozen tree with the bot's {@code Texts} for its words, with a shot cut from
 * the frozen frame at its node; the containers and neighbours its name says it is inside or below saved before it, as
 * constants of their own with no shot; then each written on the screen picked as a button, a marker or a readout. A
 * constant the bot holds already with the same clues is used, never saved twice. Nothing saved holds a bound or a
 * class name.
 */
public final class ElementSaves {

    /** Where the shots go, under the bot's resources: {@code elements/battery.png}. */
    public static final String FOLDER = "elements";

    private static final ManagedSet<Element> ELEMENTS = ManagedSet.of(SdkValues.ELEMENTS);
    private static final ManagedSet<Words> TEXTS = ManagedSet.of(SdkValues.TEXTS);

    private ElementSaves() {}

    /** What a row is saved as on its screen. */
    public enum As {
        BUTTON("A button"),
        MARKER("Tells the screen"),
        READOUT("Read on the screen");

        private final String displayName;

        As(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }

        /** What {@code row} may be saved as, the first the one it is offered as. */
        public static List<As> offered(Row row) {
            if (row.tappable()) return List.of(BUTTON, MARKER);
            if (row.kind() == ElementKind.TEXT) return List.of(MARKER, READOUT);
            return List.of(MARKER);
        }
    }

    /**
     * A ticked row and what it is saved as; {@code users} the boxes, on the frame, of its texts that are the user's,
     * greyed on its shot and masked out of every match of it ({@link ShotMask}, 2026-11-28).
     */
    public record Pick(Row row, As as, List<Rectangle> users) {

        public Pick {
            users = users == null ? List.of() : users.stream().map(Rectangle::new).toList();
        }

        /** A pick holding none of the user's data. */
        public Pick(Row row, As as) {
            this(row, as, List.of());
        }
    }

    /**
     * A constant added to {@code Elements}; {@code cut} where its shot is cut on the frame, null for none, and
     * {@code users} the boxes on the frame masked out of it.
     */
    record Constant(String name, Element element, Rectangle cut, List<Rectangle> users) {}

    /**
     * What one pick writes on the screen: its element, read by {@code words} for a field's name; {@code bounds} where it
     * shows on the frame (null: off it), {@code in} its place in one of the screen's scrolling areas (null: none).
     */
    record Part(As as, String words, Element element, boolean repeated, Rectangle bounds, AreaPlaces.Placed in,
                boolean isSwitch) {

        Part(As as, String words, Element element, boolean repeated) {
            this(as, words, element, repeated, null, null, false);
        }

        /** A part that holds no switch. */
        Part(As as, String words, Element element, boolean repeated, Rectangle bounds, AreaPlaces.Placed in) {
            this(as, words, element, repeated, bounds, in, false);
        }

        /** This part, placed in an area's content. */
        Part in(AreaPlaces.Placed placed) {
            return new Part(as, words, element, repeated, bounds, placed, isSwitch);
        }
    }

    /** The name of the readout a switch saved as a button is read by: its button's field, then "On". */
    static String switchField(String button) {
        return button + "On";
    }

    /**
     * What a save writes: the constants added, in order (an anchor before what names it), the screen's parts, the
     * words the names hold (each a {@code Texts} constant), and what to mind.
     */
    record Planned(List<Constant> constants, List<Part> parts, List<Words> words, List<String> warnings) {}

    /**
     * {@code picks} as saved on {@code tree} beside {@code existing}, the bot's {@code Elements} by name, in a frame of
     * {@code frame}'s bounds. {@code texts} gives the bot's {@code Texts} value for a text, a new one when it has none.
     */
    static Planned plan(UiTree tree, List<Pick> picks, Map<String, Element> existing, Function<String, Words> texts,
                        Rectangle frame) {
        Map<String, Element> known = new LinkedHashMap<>(existing);
        List<Constant> added = new ArrayList<>();
        List<Part> parts = new ArrayList<>();
        Set<Words> words = new LinkedHashSet<>();
        List<String> warnings = new ArrayList<>();
        ElementMatch.Matcher nodes = ElementMatch.in(tree);
        List<Optional<Named>> names = picks.stream().map(p -> ElementNames.name(p.row().node(), tree, texts)).toList();
        // A row ticked is cut a shot even when another ticked row names it as an anchor first.
        Map<Element, Rectangle> shots = new HashMap<>();
        Map<Element, List<Rectangle>> users = new HashMap<>();
        for (int i = 0; i < picks.size(); i++) {
            Rectangle cut = picks.get(i).row().node().bounds().intersection(frame);
            if (names.get(i).isPresent() && !cut.isEmpty()) {
                shots.put(names.get(i).get().element(), cut);
                // Two picks naming one element mask what either judged the user's.
                users.merge(names.get(i).get().element(), picks.get(i).users(),
                        (a, b) -> Stream.concat(a.stream(), b.stream()).distinct().toList());
            }
        }
        for (int i = 0; i < picks.size(); i++) {
            Pick pick = picks.get(i);
            Optional<Named> named = names.get(i);
            if (named.isEmpty()) {
                warnings.add(pick.row().said() + ": no name finds it on this frame; ✂ Cut it as a picture.");
                continue;
            }
            Element element = resolve(named.get().element(), shots, users, known, added, words);
            Rectangle shown = pick.row().node().bounds().intersection(frame);
            parts.add(new Part(pick.as(), pick.row().words(), element, named.get().repeated(),
                    shown.isEmpty() ? null : shown, null, Reach.switchOf(nodes, pick.row().node()).isPresent()));
            if (named.get().byText()) warnings.add(pick.row().said() + ": " + ElementRows.byTextWarning());
            if (named.get().byIndex()) {
                warnings.add(pick.row().said() + ": told apart by its place only, it breaks when the list changes.");
            }
        }
        return new Planned(List.copyOf(added), List.copyOf(parts), List.copyOf(words), List.copyOf(warnings));
    }

    /**
     * {@code element} as a constant: its anchors first, each the bot's constant with the same clues or a new one; then
     * itself, the bot's own, or a new one with its shot where {@code shots} cuts it (none: an anchor not ticked, or
     * a row off the frame).
     */
    /** {@code element}'s calls with each anchor given as resolved and its shot left out: its clues alone. */
    private static Element anchoredAgain(Element element, Element inside, Element below, Element after, Element before,
                                         Element having) {
        Map<Element, Element> resolved = new IdentityHashMap<>();
        Element[][] pairs = {{element.inside(), inside}, {element.below(), below}, {element.after(), after},
                {element.before(), before}, {element.having(), having}};
        for (Element[] pair : pairs) if (pair[0] != null) resolved.put(pair[0], pair[1]);
        Element anchored = LinkEdits.mappingArgs(element,
                arg -> arg instanceof Element anchor && resolved.containsKey(anchor) ? resolved.get(anchor) : arg);
        return LinkEdits.without(anchored, LinkEdits.named("shot"));
    }

    private static Element resolve(Element element, Map<Element, Rectangle> shots, Map<Element, List<Rectangle>> users,
                                   Map<String, Element> known, List<Constant> added, Set<Words> words) {
        Rectangle cut = shots.get(element);
        Element inside = element.inside() == null ? null
                : resolve(element.inside(), shots, users, known, added, words);
        Element below = element.below() == null ? null : resolve(element.below(), shots, users, known, added, words);
        Element after = element.after() == null ? null : resolve(element.after(), shots, users, known, added, words);
        Element before = element.before() == null ? null
                : resolve(element.before(), shots, users, known, added, words);
        Element having = element.having() == null ? null
                : resolve(element.having(), shots, users, known, added, words);
        Element clues = Chains.of(element).isPresent()
                ? anchoredAgain(element, inside, below, after, before, having)
                : new Element(element.id(), element.label(), element.text(), element.holding(), element.containing(),
                        element.isField(), element.isPassword(), inside, below, element.index(), null, element.role(),
                        after, before, having);
        for (Element held : known.values()) if (sameClues(held, clues)) return held;
        for (Words said : new Words[] {clues.label(), clues.text(), clues.holding(), clues.containing()}) {
            if (said != null) words.add(said);
        }
        String name = constantName(clues, known.keySet());
        Element saved = cut == null ? clues : clues.shot(FOLDER + "/" + name.toLowerCase(Locale.ROOT) + ".png");
        known.put(name, saved);
        added.add(new Constant(name, saved, cut, cut == null ? List.of() : users.getOrDefault(element, List.of())));
        return saved;
    }

    /** Whether {@code a} and {@code b} find the same: every clue alike, the shot aside. */
    static boolean sameClues(Element a, Element b) {
        return a.shot(null).equals(b.shot(null));
    }

    /** A constant's name for {@code element}, none of {@code taken}: from its words, else its id. */
    static String constantName(Element element, Set<String> taken) {
        Words words = element.words();
        String base = words != null ? words.text() : element.id() != null ? element.id()
                : element.isPassword() ? "password" : element.isField() ? "field" : "element";
        String name = ScreenEdits.textName(base, taken);
        // textName's own fallback, for words of no letters or starting with a digit, is a text's: an element's is
        // named the same way, its taken names checked again.
        boolean fallback = name.startsWith("TEXT") && !base.strip().toUpperCase(Locale.ROOT).startsWith("TEXT");
        return fallback ? ScreenEdits.textName("element " + base, taken) : name;
    }

    /**
     * {@code picks}, rows of {@code tree} frozen with {@code frame}, saved: their constants and shots, then each on
     * {@code screen} (null: on none) as its pick says. What was done in sentences, or why nothing was. Off the FX
     * thread: it writes the shots.
     */
    public static String save(AgentContext context, String screen, UiTree tree, BufferedImage frame,
                              List<Pick> picks) {
        StudioServices services = context.services();
        if (picks.isEmpty()) return ScreenEdits.NOT_WRITTEN + "tick the rows to save first.";
        Path resources = services == null ? null : services.resourcesDir();
        if (resources == null || services.pluginValues() == null) {
            return ScreenEdits.NOT_WRITTEN + "Studio has no project open.";
        }
        Held held = FxCall.call(() -> held(services.pluginValues()));
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
        if (screen != null && !graph.screens().containsKey(screen)) {
            return ScreenEdits.NOT_WRITTEN + "no screen " + screen + " in the map: make it first.";
        }
        Planned onFrame = plan(tree, picks, held.elements(), text -> held.texts().getOrDefault(text, Words.of(text)),
                new Rectangle(0, 0, frame.getWidth(), frame.getHeight()));
        if (onFrame.parts().isEmpty()) return ScreenEdits.NOT_WRITTEN + String.join("\n", onFrame.warnings());
        Planned planned = screen == null ? onFrame
                : placed(context, resources, screen, graph.screens().get(screen), frame, onFrame);
        // The shots written new, taken off again when nothing is saved: none is left without its constant.
        List<Path> written = new ArrayList<>();
        Optional<String> failed = Optional.empty();
        for (Constant constant : planned.constants()) {
            if (constant.cut() == null) continue;
            Rectangle at = constant.cut();
            Path file = resources.resolve(constant.element().shot());
            Path maskFile = resources.resolve(ShotMask.maskOf(constant.element().shot()));
            try {
                Files.createDirectories(file.getParent());
                if (!Files.exists(file)) written.add(file);
                // The user's texts greyed on the shot, and masked beside it out of every match (2026-11-28); a row
                // saved again with none drops the mask an earlier save left.
                // A mask leaving too little to compare is none: the element is found by its tree there, and a shot
                // all grey would match anywhere. The mask goes first, so a shot read meanwhile is never the new
                // one with the old mask.
                List<Rectangle> users = ShotMask.inShot(at, constant.users());
                if (!ShotMask.leaves(at.width, at.height, users)) users = List.of();
                BufferedImage shot = frame.getSubimage(at.x, at.y, at.width, at.height);
                if (users.isEmpty()) {
                    Files.deleteIfExists(maskFile);
                } else {
                    if (!Files.exists(maskFile)) written.add(maskFile);
                    ImageIO.write(ShotMask.mask(at.width, at.height, users), "png", maskFile.toFile());
                }
                ImageIO.write(users.isEmpty() ? shot : ShotMask.greyed(shot, users), "png", file.toFile());
            } catch (IOException | RuntimeException unwritten) {
                failed = Optional.of(constant.name() + "'s shot could not be written: " + unwritten.getMessage());
                break;
            }
        }
        if (failed.isEmpty()) {
            failed = FxCall.call(() -> ScreenBook.step(services, "Save " + count(planned.parts().size()),
                    () -> write(services, screen, planned)));
        }
        if (failed.isPresent()) {
            for (Path file : written) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException kept) {
                    // A shot left behind is a picture no constant names: harmless, and overwritten by the next save.
                }
            }
            return ScreenEdits.NOT_WRITTEN + failed.get();
        }
        List<String> said = new ArrayList<>();
        said.add(planned.constants().isEmpty() ? "The bot's Elements had them already."
                : "Saved " + planned.constants().stream().map(c -> "Elements." + c.name())
                .collect(Collectors.joining(", ")) + ".");
        if (screen != null) {
            said.add(graph.shown(screen) + ": " + planned.parts().stream().map(ElementSaves::described)
                    .collect(Collectors.joining(", ")) + ".");
        }
        said.addAll(planned.warnings());
        return String.join("\n", said);
    }

    /**
     * {@code planned} with each button and readout shown inside one of {@code on}'s surveyed areas placed in that
     * area's content (2026-11-28); a marker is the fixed part's, never placed. Unchanged when the screen has no
     * surveyed area or no project reach.
     */
    private static Planned placed(AgentContext context, Path resources, String constant, MapScreen on,
                                  BufferedImage frame, Planned planned) {
        if (on.areas().values().stream().noneMatch(AreaPlaces::surveyed)) return planned;
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) return planned;
        double confidence = Frames.confidence(context.services());
        List<Part> parts = new ArrayList<>();
        for (Part part : planned.parts()) {
            Rectangle at = part.bounds();
            parts.add(at == null || part.as() == As.MARKER ? part
                    : AreaPlaces.of(reach.get(), resources, confidence, on, frame, new Rect(at.x, at.y, at.width,
                    at.height)).map(part::in).orElse(part));
        }
        return new Planned(planned.constants(), List.copyOf(parts), planned.words(), planned.warnings());
    }

    /** The bot's {@code Elements} by constant name, in the class's order; read on the FX thread. */
    public static Map<String, Element> elements(PluginValues values) {
        return values == null ? Map.of() : held(values).elements();
    }

    /** The bot's {@code Elements} by name and its {@code Texts} by their text, read on the FX thread. */
    private record Held(Map<String, Element> elements, Map<String, Words> texts) {}

    private static Held held(PluginValues values) {
        Map<String, Element> elements = new LinkedHashMap<>();
        for (Member member : ELEMENTS.members(values)) {
            ELEMENTS.read(values, member).ifPresent(e -> elements.put(member.name(), e));
        }
        Map<String, Words> texts = new LinkedHashMap<>();
        for (Member member : TEXTS.members(values)) {
            TEXTS.read(values, member).ifPresent(w -> texts.putIfAbsent(w.text(), w));
        }
        return new Held(elements, texts);
    }

    /** Writes {@code planned}: its words, its constants, then its parts on {@code screen}. On the FX thread. */
    private static Optional<String> write(StudioServices services, String screen, Planned planned) {
        PluginValues values = services.pluginValues();
        for (Words words : planned.words()) {
            Optional<String> failed = ScreenEdits.keptText(services, words);
            if (failed.isPresent()) return failed;
        }
        if (!planned.constants().isEmpty()) {
            Optional<String> missing = values.create(ELEMENTS.value());
            if (missing.isPresent()) return missing;
        }
        for (Constant constant : planned.constants()) {
            Optional<String> failed = ELEMENTS.add(values, Member.of(constant.name()), constant.element());
            if (failed.isPresent()) return failed;
        }
        if (screen == null) return Optional.empty();
        return ScreenBook.update(services, screen, s -> withParts(s, planned.parts()));
    }

    /**
     * {@code screen} with {@code parts} on it: a button and a readout under a field named from their words, a part
     * placed in an area held by that area, by its element.
     */
    static MapScreen withParts(MapScreen screen, List<Part> parts) {
        MapScreen now = screen;
        for (Part part : parts) {
            Element element = part.element();
            Button button = part.repeated() ? Button.of(element).repeated() : Button.of(element);
            now = switch (part.as()) {
                // A button the screen has already for this element is kept, its traits too, when the save places it:
                // saved again once its area was surveyed, it is the same part, never a second one.
                case BUTTON -> part.in() != null && buttonOf(now, element).isPresent() ? now
                        : switched(now.withInput(now.fieldFor(field(part)), button), part);
                case READOUT -> now.withReadout(now.fieldFor(field(part)), Readout.element(element));
                case MARKER -> now.marks().values().stream().anyMatch(m -> element.equals(m.element())) ? now
                        : now.withMark(now.fieldFor(element.shown()), Mark.of(element));
            };
            if (part.in() != null && part.as() != As.MARKER) {
                now = now.placing(part.in().field(), part.in().of(element, null));
            }
        }
        return now;
    }

    /**
     * {@code screen} with, for a button that holds a switch, the readout of whether it is on: a toggle is a game fact
     * (2026-11-28, the user's call), which save_element then keeps in a {@code @Facts} group.
     */
    private static MapScreen switched(MapScreen screen, Part part) {
        if (!part.isSwitch()) return screen;
        String button = buttonOf(screen, part.element()).orElseThrow();
        String field = switchField(button);
        return screen.readouts().containsKey(field) ? screen
                : screen.withReadout(field, Readout.checked(part.element()));
    }

    /** The field of {@code screen}'s button found by {@code element}, if it has one. */
    private static Optional<String> buttonOf(MapScreen screen, Element element) {
        return screen.inputs().entrySet().stream()
                .filter(e -> e.getValue() instanceof Button b && element.equals(b.element()))
                .map(Map.Entry::getKey).findFirst();
    }

    private static String field(Part part) {
        return part.words().isBlank() ? part.element().id() : part.words();
    }

    private static List<Element> plus(List<Element> elements, Element element) {
        List<Element> more = new ArrayList<>(elements);
        more.add(element);
        return more;
    }

    private static String described(Part part) {
        String what = part.words().isBlank() ? "an element" : "\"" + part.words() + "\"";
        return what + switch (part.as()) {
            case BUTTON -> part.repeated() ? " as a repeated button"
                    : part.isSwitch() ? " as a switch, read whether it is on" : " as a button";
            case MARKER -> " tells it";
            case READOUT -> " is read on it";
        } + (part.in() == null ? "" : ", placed in its scrolling area");
    }

    private static String count(int n) {
        return n == 1 ? "an element" : n + " elements";
    }
}
