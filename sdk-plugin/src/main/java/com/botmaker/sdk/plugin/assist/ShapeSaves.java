// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.plugin.assist.ScreenBook.Part;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Component;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.source.PluginValues.RecordOf;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Role;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import com.botmaker.shared.web.WebTree;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A list's rows of the user's own saved as a shape (spec 2026-11-27, § The tools): the JSON {@code save_element}
 * takes, {@code {"shape": "RecentApp", "fields": {"name": "Chrome", "badges": {"each": "New", "shape": "Badge",
 * "fields": {"label": "New"}}}}}, each field given by the words it shows in the row picked; and what it saves, as Java:
 * the records in the bot's {@code Shapes} (one of the same name whose components hold these is reused), the
 * constants of {@code Elements} that find the rows and their fields, and the readout on the screen. The words only
 * point at the nodes: what is saved finds them by the app's own clues (an id, a web role), never by the words, which
 * are the user's. {@link #json} says a shaped readout back the same way, for {@code read_map}.
 */
public final class ShapeSaves {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final ManagedSet<Element> ELEMENTS = ManagedSet.of(SdkValues.ELEMENTS);
    private static final Pattern SHAPE = Pattern.compile("[A-Z][A-Za-z0-9]*");
    private static final Pattern COMPONENT = Pattern.compile("[a-z][A-Za-z0-9]*");
    // Only what javac cannot take inline: overloaded factories, and a varargs call.
    private static final Ref.Of1<Element, Button> BUTTON_OF = Button::of;
    private static final Ref.Of1<Element, Readout> READOUT_OF = Readout::element;
    private static final Ref.Of2<Readout, ShapeField[], Readout> FIELDS = Readout::fields;

    private ShapeSaves() {}

    /**
     * A shape as given: its record's name, the words of one of its rows ({@code each}, null for the row picked), and
     * each component's words in that row, or a nested shape read inside it.
     */
    record Spec(String shape, String each, Map<String, Object> fields) {}

    /** {@code json} read as a {@link Spec}, or why it is not one. */
    record Parsed(Spec spec, String refusal) {}

    static Parsed parse(String json) {
        JsonNode node;
        try {
            node = JSON.readTree(json);
        } catch (JsonProcessingException bad) {
            return new Parsed(null, "shape is no JSON: " + bad.getOriginalMessage() + ". " + FORM);
        }
        try {
            return new Parsed(spec(node, false), null);
        } catch (IllegalArgumentException refused) {
            return new Parsed(null, refused.getMessage() + " " + FORM);
        }
    }

    private static Spec spec(JsonNode node, boolean nested) {
        if (node == null || !node.isObject()) throw new IllegalArgumentException("A shape is a JSON object.");
        String shape = node.path("shape").asText("").strip();
        if (!SHAPE.matcher(shape).matches()) {
            throw new IllegalArgumentException("Give each shape its record's name, RecentApp, not \"" + shape + "\".");
        }
        String each = nested ? node.path("each").asText("").strip() : null;
        if (nested && each.isEmpty()) {
            throw new IllegalArgumentException(shape + " inside a row needs each, the words one of its rows shows.");
        }
        JsonNode fields = node.path("fields");
        if (!fields.isObject() || fields.isEmpty()) {
            throw new IllegalArgumentException(shape + " needs fields, each component and the words it shows.");
        }
        Map<String, Object> read = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> field : (Iterable<Map.Entry<String, JsonNode>>) fields::fields) {
            if (!COMPONENT.matcher(field.getKey()).matches()) {
                throw new IllegalArgumentException(shape + "." + field.getKey() + " is no component name: lastOpened.");
            }
            JsonNode value = field.getValue();
            if (value.isTextual() && !value.asText().isBlank()) {
                read.put(field.getKey(), value.asText().strip());
            } else if (value.isObject()) {
                read.put(field.getKey(), spec(value, true));
            } else {
                throw new IllegalArgumentException(shape + "." + field.getKey() + " takes the words it shows, or "
                        + "{each, shape, fields}.");
            }
        }
        return new Spec(shape, each, read);
    }

    /** A constant added to {@code Elements}. */
    record Constant(String name, Element element) {}

    /**
     * What a save writes: the constants added, the records declared (a record before one naming it), the records
     * reused, and the readout; or why nothing is.
     */
    record Planned(List<Constant> constants, List<RecordOf> records, List<String> reused, Readout readout,
                   String refusal) {

        static Planned refused(String why) {
            return new Planned(List.of(), List.of(), List.of(), null, why + " Nothing was saved.");
        }
    }

    /**
     * A record's component as the readout's field reads it: the accessor the host finds in the bot for the record
     * {@code shape} declares (2026-12-14), never built from its name. Throws {@link IllegalArgumentException} when the
     * bot has none.
     */
    @FunctionalInterface
    interface Accessors {
        ShapeField.Accessor<?, ?> of(String shape, Component component);
    }

    /** Stands for each accessor while a save is only planned: its records are not in the bot yet. */
    private static final ShapeField.Accessor<Object, Object> PLANNED = row -> null;

    /**
     * {@code spec} read in {@code row}, a node of {@code tree} a person sees as one row of the list, beside the bot's
     * {@code elements} by name and its {@code records}, each field's accessor from {@code accessors}.
     */
    static Planned plan(UiTree tree, UiNode row, Spec spec, Map<String, Element> elements, List<RecordOf> records,
                        Accessors accessors) {
        Planner planner = new Planner(ElementMatch.in(tree), elements, records, accessors);
        try {
            Optional<Clued> rowClue = planner.rowClue(row, spec.shape());
            if (rowClue.isEmpty()) {
                return Planned.refused(spec.shape() + "'s row has only its words to find it by, and they are the "
                        + "user's: no id or role of the app's own tells it. Cut pictures instead (crop_pictures).");
            }
            Readout readout = planner.readout(spec, row, rowClue.get(), null);
            return new Planned(List.copyOf(planner.added), List.copyOf(planner.declared), List.copyOf(planner.reused),
                    readout, null);
        } catch (IllegalArgumentException refused) {
            return Planned.refused(refused.getMessage());
        }
    }

    /** A clue and the node of the tree it was found for. */
    private record Clued(Element element, UiNode node) {}

    private static final class Planner {
        private final ElementMatch.Matcher matcher;
        private final Map<String, Element> known;
        private final Map<String, RecordOf> records = new LinkedHashMap<>();
        private final List<Constant> added = new ArrayList<>();
        private final List<RecordOf> declared = new ArrayList<>();
        private final List<String> reused = new ArrayList<>();
        private final Accessors accessors;

        Planner(ElementMatch.Matcher matcher, Map<String, Element> elements, List<RecordOf> held, Accessors accessors) {
            this.matcher = matcher;
            this.accessors = accessors;
            this.known = new LinkedHashMap<>(elements);
            held.forEach(r -> records.put(r.name(), r));
        }

        /**
         * The first of {@code row} and the nodes inside it whose own clue finds it among others like it; a clue only
         * it holds (a list of one row, an id of its place) when no node's clue finds several.
         */
        Optional<Clued> rowClue(UiNode row, String shape) {
            for (boolean several : new boolean[] {true, false}) {
                for (UiNode node : selfAndInside(row)) {
                    for (Element clue : clues(node)) {
                        List<UiNode> found = matcher.matches(clue);
                        if (found.contains(node) && (!several || found.size() > 1)) {
                            return Optional.of(new Clued(clue, node));
                        }
                    }
                }
            }
            return Optional.empty();
        }

        /** {@code spec}'s readout of rows found by {@code rowClue}, the row seen being {@code row}, inside {@code ceiling}. */
        Readout readout(Spec spec, UiNode row, Clued rowClue, UiNode ceiling) {
            List<ShapeField> fields = new ArrayList<>();
            List<Component> components = new ArrayList<>();
            List<Element> parts = new ArrayList<>();
            for (Map.Entry<String, Object> field : spec.fields().entrySet()) {
                String component = field.getKey();
                String label = spec.shape() + "." + component;
                if (field.getValue() instanceof Spec inner) {
                    UiNode shown = shown(row, inner.each(), label);
                    Clued innerClue = innerClue(shown, row, rowClue.node(), ceiling)
                            .orElseThrow(() -> new IllegalArgumentException(label + ": \"" + inner.each() + "\" has "
                                    + "no id or role of the app's own inside its row; only its words tell it, and "
                                    + "they are the user's."));
                    UiNode scope = matcher.allIn(List.of(rowClue.node()), innerClue.element(), ceiling).getFirst()
                            .scope();
                    Component declared = Component.ofRecord(component, inner.shape()).listed();
                    Readout rows = readout(inner, ownRow(innerClue, row), innerClue, scope);
                    fields.add(new ShapeField(accessors.of(spec.shape(), declared), rows));
                    components.add(declared);
                } else {
                    String said = (String) field.getValue();
                    UiNode shown = shown(row, said, label);
                    Element clue = clues(shown).stream().filter(c -> matcher.partIn(List.of(rowClue.node()), c,
                            ceiling).getFirst().filter(found -> found == shown).isPresent()).findFirst()
                            .orElseThrow(() -> new IllegalArgumentException(label + ": \"" + said + "\" has no id or "
                                    + "role of the app's own inside its row; only its words tell it, and they are "
                                    + "the user's."));
                    Element part = constant(clue, words(spec.shape()) + " " + words(component));
                    parts.add(part);
                    Component declared = Component.of(component, String.class);
                    fields.add(new ShapeField(accessors.of(spec.shape(), declared), Readout.element(part)));
                    components.add(declared);
                }
            }
            declare(spec.shape(), components);
            // Declared after its parts, which having() names.
            Element rowElement = constant(ceiling == null ? narrowed(rowClue.element(), parts) : rowClue.element(),
                    words(spec.shape()));
            return Readout.element(rowElement).fields(fields.toArray(ShapeField[]::new));
        }

        /**
         * {@code row}, made to hold the first of {@code parts} some of its copies lack (2026-11-27): a recent app's
         * frame, which a row with a summary holds, not <i>See all</i>'s, which shares its id and has none.
         */
        private Element narrowed(Element row, List<Element> parts) {
            if (row.having() != null) return row;
            List<UiNode> copies = matcher.matches(row);
            for (Element part : parts) {
                if (matcher.partIn(copies, part, null).stream().anyMatch(Optional::isEmpty)) return row.having(part);
            }
            return row;
        }

        /**
         * The row of {@code clued} inside {@code outer}: the widest node around it, below {@code outer}, that holds no
         * other node its clue finds; where an inner row's other fields sit beside the one it was found by.
         */
        private UiNode ownRow(Clued clued, UiNode outer) {
            List<UiNode> copies = matcher.matches(clued.element());
            UiNode own = clued.node();
            for (UiNode up = matcher.parentOf(own); up != null && up != outer; up = matcher.parentOf(up)) {
                if (selfAndInside(up).stream().filter(copies::contains).count() > 1) break;
                own = up;
            }
            return own;
        }

        /** The node of {@code scope} showing {@code said}, depth first; refused when none does. */
        private UiNode shown(UiNode scope, String said, String label) {
            return selfAndInside(scope).stream().filter(n -> said(n).equalsIgnoreCase(said)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(label + ": nothing in the row picked shows \""
                            + said + "\". Give the words it shows now, as list_elements says them."));
        }

        /**
         * A clue that finds {@code shown}, or a node around it up to {@code outer}, as one of the rows inside the
         * outer row {@code outerClued} finds.
         */
        private Optional<Clued> innerClue(UiNode shown, UiNode outer, UiNode outerClued, UiNode ceiling) {
            for (UiNode node = shown; node != null && node != outer; node = matcher.parentOf(node)) {
                for (Element clue : clues(node)) {
                    if (matcher.allIn(List.of(outerClued), clue, ceiling).getFirst().nodes().contains(node)) {
                        return Optional.of(new Clued(clue, node));
                    }
                }
            }
            return Optional.empty();
        }

        /** {@code shape} declared with {@code components}, or reused when the bot's record of that name holds them. */
        private void declare(String shape, List<Component> components) {
            RecordOf held = records.get(shape);
            if (held == null) {
                RecordOf added = RecordOf.of(shape, components);
                records.put(shape, added);
                declared.add(added);
                return;
            }
            if (!held.components().containsAll(components)) {
                throw new IllegalArgumentException("Shapes." + shape + " holds " + held.components().stream()
                        .map(ShapeSaves::said).collect(Collectors.joining(", ")) + ": give those components, or "
                        + "another shape's name.");
            }
            if (!declared.contains(held) && !reused.contains(shape)) reused.add(shape);
        }

        /** {@code clue} as a constant of {@code Elements}: the bot's own with the same clues, else a new one. */
        private Element constant(Element clue, String named) {
            for (Element held : known.values()) if (ElementSaves.sameClues(held, clue)) return held;
            String name = ScreenEdits.textName(named, known.keySet());
            known.put(name, clue);
            added.add(new Constant(name, clue));
            return clue;
        }

        /** {@code node} and every node inside it, depth first. */
        private static List<UiNode> selfAndInside(UiNode node) {
            List<UiNode> all = new ArrayList<>();
            all.add(node);
            for (UiNode child : node.children()) all.addAll(selfAndInside(child));
            return all;
        }
    }

    /** {@code node}'s clues of the app's own, never its words: its id, else its web role. */
    private static List<Element> clues(UiNode node) {
        List<Element> clues = new ArrayList<>();
        String id = ElementMatch.idClue(node);
        if (id != null) clues.add(Element.byId(id));
        if (node.className().startsWith(WebTree.CLASS_PREFIX)) {
            Role role = Role.fromId(node.className().substring(WebTree.CLASS_PREFIX.length()));
            if (role != Role.UNKNOWN) clues.add(Element.ofRole(role));
        }
        return clues;
    }

    /** What a node says: its text, else its label, stripped. */
    private static String said(UiNode node) {
        return node.text().isBlank() ? node.label().strip() : node.text().strip();
    }

    /** {@code RecentApp} as words, {@code recent app}. */
    static String words(String camel) {
        return camel.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ").toLowerCase(Locale.ROOT);
    }

    private static String said(Component component) {
        String type = component.type().substring(component.type().lastIndexOf('.') + 1);
        return component.name() + (component.isList() ? " (a list of " + type + ")" : "");
    }

    /**
     * {@code spec} read in {@code row} of {@code tree}, saved on {@code screen}: the records, the constants, then the
     * readout. What was done in sentences, or why nothing was ({@link ScreenEdits#NOT_WRITTEN}) or only some of it
     * ({@link ScreenEdits#WRITTEN_IN_PART}): each names what the one before declared, so they go in order.
     */
    static String save(AgentContext context, String screen, UiTree tree, UiNode row, Spec spec, boolean pressed) {
        StudioServices services = context.services();
        PluginValues values = services.pluginValues();
        if (values == null) return ScreenEdits.NOT_WRITTEN + "Studio has no project open.";
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
        Map<String, Element> elements = FxCall.call(() -> ElementSaves.elements(values));
        List<RecordOf> records = FxCall.call(() -> values.records(SdkValues.SHAPES));
        // Planned once to know what to declare, then again once it is declared, each accessor as the host finds it.
        Planned planned = plan(tree, row, spec, elements, records, (shape, component) -> PLANNED);
        if (planned.refusal() != null) return ScreenEdits.NOT_WRITTEN + planned.refusal();
        // A shape saved again on its screen replaces its readout there, a field added or a clue changed.
        MapScreen on = graph.screens().get(screen);
        String field = on.readouts().entrySet().stream().filter(e -> spec.shape().equals(shapeOf(e.getValue())))
                .map(Map.Entry::getKey).findFirst()
                .orElseGet(() -> FxCall.call(() -> on.fieldFor(words(spec.shape()) + " rows")));
        Element before = on.readouts().containsKey(field) ? on.readouts().get(field).element() : null;
        // The shape and its button, one step: one undo takes both back.
        List<String> button = new ArrayList<>();
        List<Readout> written = new ArrayList<>();
        List<Part> writes = new ArrayList<>(declared(services, planned));
        writes.add(new Part(graph.shown(screen) + "'s " + field, () -> {
            Planned found = plan(tree, row, spec, elements, records, accessors(services));
            if (found.refusal() != null) return Optional.of(found.refusal());
            written.add(found.readout());
            return ScreenBook.edit(services, screen, fields -> {
                fields.set(field, shaped(services, fields.field(field, Readout.class), found.readout()));
                return Optional.empty();
            });
        }));
        if (pressed) {
            writes.add(new Part("its rows' button", () -> {
                String pressing = rowButton(services, screen, spec.shape(), before, written.getFirst());
                if (pressing == null) return Optional.of("Its rows' button could not be written.");
                button.add(pressing);
                return Optional.empty();
            }));
        }
        Optional<String> failed = FxCall.call(() -> ScreenBook.inOrder(services, "Save the shape " + spec.shape(),
                writes));
        if (failed.isPresent()) return failed.get();
        List<String> said = new ArrayList<>();
        if (!planned.records().isEmpty()) {
            said.add("Declared " + planned.records().stream().map(r -> "Shapes." + r.name())
                    .collect(Collectors.joining(", ")) + ".");
        }
        if (!planned.reused().isEmpty()) {
            said.add("Reused " + planned.reused().stream().map(r -> "Shapes." + r).collect(Collectors.joining(", "))
                    + ".");
        }
        if (!planned.constants().isEmpty()) {
            said.add("Saved " + planned.constants().stream().map(c -> "Elements." + c.name())
                    .collect(Collectors.joining(", ")) + ".");
        }
        said.add(graph.shown(screen) + " reads " + field + ", each row a Shapes." + spec.shape() + ": "
                + json(written.getFirst()));
        Element told = written.getFirst().element().having();
        if (told != null && (before == null || before.having() == null)) {
            said.add("A row is told by holding " + told + ", which some copies of its element lack: a row without it "
                    + "is not read.");
        }
        if (!button.isEmpty()) {
            said.add("Its rows are pressed by " + button.getFirst() + ", a repeated button: try_input it, then "
                    + "edit_map way_pick names the row a run presses by a parameter.");
        }
        return String.join("\n", said);
    }

    /**
     * Each record component's accessor as the host finds it in the bot, the record as the bot now declares it. On the FX
     * thread.
     */
    private static Accessors accessors(StudioServices services) {
        return (shape, component) -> services.pluginValues().records(SdkValues.SHAPES).stream()
                .filter(record -> record.name().equals(shape)).findFirst()
                .flatMap(record -> services.component(ShapeField.Accessor.class, SdkValues.SHAPES, record, component))
                .flatMap(SdkExprs::value)
                .orElseThrow(() -> new IllegalArgumentException("BotMaker finds no " + component.name() + " of Shapes."
                        + shape + " in the bot."));
    }

    /**
     * The writes that declare {@code planned}'s records, then its constants: the records all or none, each constant on
     * its own, since it may hold one before it. Run on the FX thread.
     */
    private static List<Part> declared(StudioServices services, Planned planned) {
        PluginValues values = services.pluginValues();
        List<Part> writes = new ArrayList<>();
        if (!planned.records().isEmpty()) {
            String names = planned.records().stream().map(r -> "Shapes." + r.name()).collect(Collectors.joining(", "));
            writes.add(new Part(names, () -> ScreenBook.together(services, "Declare " + names, () -> {
                Optional<String> refused = values.create(SdkValues.SHAPES);
                for (RecordOf record : planned.records()) {
                    refused = refused.or(() -> values.addRecord(SdkValues.SHAPES, record.name(), record.components()));
                }
                return refused;
            })));
        }
        for (Constant constant : planned.constants()) {
            writes.add(new Part("Elements." + constant.name(), () -> values.create(ELEMENTS.value())
                    .or(() -> ELEMENTS.add(values, Member.of(constant.name()), constant.element()))));
        }
        return writes;
    }

    /**
     * {@code screen} with a repeated button on {@code readout}'s rows (2026-11-27): a row pressed, which a way's
     * {@code Pick.where} names by a component's value (edit_map way_pick); kept when a button presses them already,
     * and moved onto the new row element when it pressed {@code before}, the rows' element as last saved. The field
     * the button is, or null when it could not be written. On the FX thread.
     */
    static String rowButton(StudioServices services, String screen, String shape, Element before, Readout readout) {
        MapScreen on = ScreenBook.read(services).screens().get(screen);
        Optional<String> held = on.inputs().entrySet().stream().filter(e -> e.getValue() instanceof Button b
                && b.isElement() && b.element().equals(readout.element())).map(Map.Entry::getKey).findFirst();
        if (held.isPresent()) return held.get();
        Optional<String> stale = before == null ? Optional.empty() : on.inputs().entrySet().stream()
                .filter(e -> e.getValue() instanceof Button b && b.isElement() && b.element().equals(before))
                .map(Map.Entry::getKey).findFirst();
        String field = stale.orElseGet(() -> on.fieldFor(words(shape)));
        Expr<Element> element = SdkExprs.element(services, readout.element());
        Optional<String> failed = ScreenBook.edit(services, screen, fields -> {
            // A stale row button moved onto the new row element, its other calls kept.
            Expr<Button> made = fields.field(field, Button.class).filter(x -> x.has(BUTTON_OF))
                    .map(x -> x.made(BUTTON_OF, element)).orElseGet(() -> Expr.call(BUTTON_OF, element));
            fields.set(field, made.ensure(Button::repeated));
            return Optional.empty();
        });
        return failed.isPresent() ? null : field;
    }

    /** The readout {@code was} (empty: a new one) reading {@code readout}'s rows and fields, its other calls kept. */
    private static Expr<Readout> shaped(StudioServices services, Optional<Expr<Readout>> was, Readout readout) {
        Expr<Element> element = SdkExprs.element(services, readout.element());
        Expr<Readout> made = was.filter(x -> x.has(READOUT_OF)).map(x -> x.made(READOUT_OF, element).remove(FIELDS))
                .orElseGet(() -> Expr.call(READOUT_OF, element));
        return readout.fields().isEmpty() ? made : made.add(FIELDS, readout.fields().stream().map(Expr::of).toList());
    }

    /** The record {@code readout}'s rows are read into, {@code RecentApp}; null when it reads no shape. */
    static String shapeOf(Readout readout) {
        if (!readout.isShaped()) return null;
        String reference = ScreenTypes.componentOf(readout.fields().getFirst());
        int at = reference.indexOf("::");
        return at > 0 ? reference.substring(reference.lastIndexOf('.', at) + 1, at) : null;
    }

    /**
     * A shaped readout said as JSON in the form {@code save_element} takes, each element said by its clues rather
     * than by the words a row shows: {@code {"shape": "RecentApp", "each": "its id", "fields": {"name": "its id",
     * …}}}. A description, not a call to send back.
     */
    public static String json(Readout readout) {
        try {
            return JSON.writeValueAsString(node(readout));
        } catch (JsonProcessingException unwritten) {
            throw new IllegalStateException(unwritten);
        }
    }

    private static ObjectNode node(Readout readout) {
        ObjectNode node = JSON.createObjectNode();
        String shape = "";
        ObjectNode fields = JSON.createObjectNode();
        for (ShapeField field : readout.fields()) {
            String reference = ScreenTypes.componentOf(field);
            int at = reference.indexOf("::");
            if (at > 0) shape = reference.substring(reference.lastIndexOf('.', at) + 1, at);
            String component = at > 0 ? reference.substring(at + 2) : reference;
            Readout part = field.readout();
            if (part.isShaped()) fields.set(component, node(part));
            else fields.put(component, part.element() != null ? ElementRows.clues(part.element())
                    : part.area() == null ? part.label() : part.label() + " in " + part.area().said());
        }
        node.put("shape", shape);
        // A picture game's row is each copy of its picture: no clue of a tree.
        node.put("each", readout.element() == null ? "picture " + readout.picture().id()
                : ElementRows.clues(readout.element()));
        node.set("fields", fields);
        return node;
    }

    /**
     * The words {@code screen}'s shaped readouts read on {@code tree} now, each row's and its fields', any case: the
     * user's, which no marker, way or button may be found by.
     */
    public static Set<String> dataWords(MapScreen screen, UiTree tree) {
        ElementMatch.Matcher matcher = ElementMatch.in(tree);
        Set<String> words = new HashSet<>();
        for (Readout readout : screen.readouts().values()) {
            // A picture game's rows are on no tree.
            if (readout.isShaped() && readout.element() != null) {
                collect(matcher, readout, matcher.matches(readout.element()), null, words);
            }
        }
        return words;
    }

    private static void collect(ElementMatch.Matcher matcher, Readout readout, List<UiNode> rows, UiNode ceiling,
                                Set<String> words) {
        for (ShapeField field : readout.fields()) {
            Readout part = field.readout();
            if (part.element() == null) continue;
            if (part.isShaped()) {
                for (ElementMatch.Matcher.Found found : matcher.allIn(rows, part.element(), ceiling)) {
                    collect(matcher, part, found.nodes(), found.scope(), words);
                }
                continue;
            }
            for (Optional<UiNode> found : matcher.partIn(rows, part.element(), ceiling)) {
                found.map(ShapeSaves::said).filter(s -> !s.isEmpty()).ifPresent(s -> words.add(s.toLowerCase(Locale.ROOT)));
            }
        }
    }

    /** The first of {@code element}'s words, or its anchors', that is one of {@code data}; empty for none. */
    public static Optional<String> clash(Element element, Set<String> data) {
        if (element == null || data.isEmpty()) return Optional.empty();
        Set<Words> own = new LinkedHashSet<>();
        for (Words said : new Words[] {element.label(), element.text(), element.holding(), element.containing()}) {
            if (said != null) own.add(said);
        }
        for (Words said : own) {
            if (data.contains(said.text().strip().toLowerCase(Locale.ROOT))) return Optional.of(said.text().strip());
        }
        for (Element anchor : new Element[] {element.inside(), element.below(), element.after(), element.before(),
                element.having()}) {
            Optional<String> found = clash(anchor, data);
            if (found.isPresent()) return found;
        }
        return Optional.empty();
    }

    /** The refusal of a clue that is the user's words, {@code words}. */
    public static String dataRefusal(String words) {
        return "\"" + words + "\" is the user's, read as a row of a shape: it tells no screen and finds no input. Use "
                + "the app's own words or an element found by its id. Nothing was written.";
    }

    static final String FORM = "Give shape as {\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Chrome\", "
            + "\"badges\": {\"each\": \"New\", \"shape\": \"Badge\", \"fields\": {\"label\": \"New\"}}}}.";
}
