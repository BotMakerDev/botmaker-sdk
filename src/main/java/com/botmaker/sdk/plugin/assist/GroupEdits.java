// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.source.PluginValues.Use;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.GroupShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.ScreenWrites;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.internal.bot.ConstantNames;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenClassNames;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import javax.lang.model.SourceVersion;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * edit_map's writes of groups ({@code Groups.java}, spec 2026-12-07): a group made, a picture many screens show lifted
 * into one, a group given to a screen or taken off it, a screen's selected tab and a group's way back. Each answers
 * what it did, or {@link ScreenEdits#NOT_WRITTEN} and why. On the FX thread.
 */
final class GroupEdits {

    private static final String HOLDER = "Groups";

    private GroupEdits() {}

    /** A new group the game calls {@code name}, {@code Groups.NAV_BAR}, its class made with no part yet. */
    static String newGroup(StudioServices services, String name) {
        if (name == null || !MapTools.isName(name.strip())) return no("name it in plain words, on one line.");
        String typed = name.strip();
        MapShape map = ScreenMapRead.written(services);
        Optional<String> taken = group(map, typed);
        if (taken.isPresent()) return no(HOLDER + "." + taken.get() + " is called " + typed + " already.");
        String base = ScreenClassNames.constant(Optional.ofNullable(ConstantNames.constantFor(typed)).orElse("GROUP"));
        String constant = base;
        // A constant no screen holds either: Screens.SHOP and Groups.SHOP would read alike.
        for (int n = 2; map.groups().containsKey(constant) || map.screens().containsKey(constant); n++) {
            constant = base + "_" + n;
        }
        PluginValues values = services.pluginValues();
        if (values == null) return no("Studio has no source tree open.");
        String made = constant;
        return said(ScreenBook.step(services, "Add group " + typed, () -> values.create(SdkValues.GROUPS)
                        .or(() -> values.addClass(SdkValues.GROUPS, made,
                                Expr.call(GroupSetup::named, Expr.of(typed))))),
                HOLDER + "." + made + " made: lift a picture its screens show into it.");
    }

    /**
     * The group {@code typedGroup}, its class and constant, deleted with every screen's way in through one of its parts:
     * refused while a screen shows it, while such a screen's setup is written by hand, or while anything else names it
     * or one of its parts (the host lists the uses).
     */
    static String deleteGroup(StudioServices services, String typedGroup) {
        MapShape map = ScreenMapRead.written(services);
        Optional<String> found = group(map, typedGroup);
        if (found.isEmpty()) return noGroup(map, typedGroup);
        String group = found.get();
        List<String> showing = map.showing(group).stream().map(map::shown).toList();
        if (!showing.isEmpty()) {
            return no(String.join(", ", showing) + (showing.size() == 1 ? " shows" : " show") + " " + HOLDER + "."
                    + group + ": drop_group there first.");
        }
        PluginValues values = services.pluginValues();
        if (values == null) return no("Studio has no source tree open.");
        // A group no screen shows leads nowhere: each way in through one of its parts goes with it, the screen's next
        // way in taking the tree's place (Sword x Staff's Notice frame, 2026-12-08). The ways are rewritten over the
        // evaluated screens, as each screen's write is, until a way is written alone (Phase 3).
        ScreenGraph graph = ScreenBook.read(services);
        Map<String, MapScreen> mid = new LinkedHashMap<>();
        graph.screens().forEach((constant, screen) -> {
            List<Way> kept = screen.ways().stream().filter(way -> !throughGroup(graph, way, group)).toList();
            if (kept.size() == screen.ways().size()) return;
            mid.put(constant, screen.setup(s -> kept.isEmpty() ? s.fromWay(null).alsoFrom(List.of())
                    : s.fromWay(kept.getFirst()).alsoFrom(kept.subList(1, kept.size()))));
        });
        // Checked before the batch: a refusal of the plugin's own inside it would leave the writes before it made.
        List<String> byHand = mid.keySet().stream().filter(c -> ScreenMapRead.setup(values, c).isEmpty())
                .map(graph::shown).toList();
        if (!byHand.isEmpty()) {
            return no(String.join(", ", byHand) + " come in through " + HOLDER + "." + group
                    + " in a setup written by hand: take those ways off there first.");
        }
        List<String> stranded = mid.entrySet().stream().filter(e -> e.getValue().setup().ways().isEmpty())
                .map(e -> graph.shown(e.getKey())).toList();
        return said(ScreenBook.together(services, "Delete group " + map.groups().get(group).shown(),
                        () -> writeEach(services, graph, mid).or(() -> values.removeGroup(SdkValues.GROUPS, group))),
                HOLDER + "." + group + " deleted" + (mid.isEmpty() ? "." : ", with the ways in through it of "
                        + mid.keySet().stream().map(graph::shown).collect(Collectors.joining(", ")) + ".")
                        + (stranded.isEmpty() ? "" : " " + String.join(", ", stranded)
                        + " now have no way in: give each one (add_way, or back_to on the screen it closes)."));
    }

    private static boolean throughGroup(ScreenGraph graph, Way way, String group) {
        return way.via() != null && graph.groupKey(way.via()).filter(k -> k.constant().equals(group)).isPresent();
    }

    /**
     * {@code picture}, a field of each screen that shows it, made the group's field {@code field}: taken off every
     * screen, each of them given the group, and every way, way back, selected tab and look naming one of those
     * fields naming the group's instead. Refused, nothing written, while code outside {@code Screens.java} names one
     * of the fields: no write here can rewrite it (Review Focus 5).
     */
    static String lift(StudioServices services, String picture, String typedGroup, String typedField) {
        if (picture == null || picture.isBlank()) return no("give the picture to lift.");
        MapShape map = ScreenMapRead.written(services);
        Optional<String> found = group(map, typedGroup);
        if (found.isEmpty()) return noGroup(map, typedGroup);
        String group = found.get();
        // The screens' inputs compared, and every way, back and look rewritten, evaluated: what the writes below build
        // from, until each part is written alone (Phase 3).
        ScreenGraph graph = ScreenBook.read(services);
        MapGroup into = graph.groups().get(group);
        // Each screen's own field showing the picture: a group's part is lifted already.
        Map<String, String> held = new LinkedHashMap<>();
        Input part = null;
        // The screen field the part is copied from, as the bot wrote it.
        Member partOf = null;
        for (Map.Entry<String, MapScreen> e : graph.screens().entrySet()) {
            for (Map.Entry<String, Input> in : e.getValue().own().inputs().entrySet()) {
                if (!shows(in.getValue(), picture.strip())) continue;
                if (held.containsKey(e.getKey())) {
                    return no(graph.shown(e.getKey()) + " has " + picture.strip() + " twice, " + held.get(e.getKey())
                            + " and " + in.getKey() + ": remove one first.");
                }
                // One part stands for every screen's: a field it would not equal is kept, not overwritten. Tried on
                // one screen is tried for the group.
                if (part != null && !part.tried().equals(in.getValue().tried())) {
                    return no(graph.shown(e.getKey()) + "." + in.getKey() + " differs from the first screen's "
                            + picture.strip() + " (its when, verdict, area or looks): make them alike first.");
                }
                held.put(e.getKey(), in.getKey());
                if (part == null || in.getValue().traits().isTried()) {
                    part = in.getValue();
                    partOf = Member.of(e.getKey(), in.getKey());
                }
            }
        }
        if (held.isEmpty()) return no("no screen has " + picture.strip() + " as a field of its own.");
        String field = typedField == null || typedField.isBlank()
                ? new MapScreen(Setup.named(""), into.inputs(), into.readouts(), into.marks()).fieldFor(picture)
                : typedField.strip();
        if (!SourceVersion.isName(field) || field.contains(".")) return no(field + " is no field name: home.");
        if (into.inputs().containsKey(field) || into.readouts().containsKey(field) || into.marks().containsKey(field)) {
            return no(HOLDER + "." + group + "." + field + " is there already.");
        }
        PluginValues values = services.pluginValues();
        if (values == null) return no("Studio has no source tree open.");
        // A use in the bot's code, a goal or an action, is no value this write reads: it would be left naming a field
        // that is gone.
        for (Map.Entry<String, String> e : held.entrySet()) {
            List<Use> elsewhere = values.uses(SdkValues.SCREEN_MAP, Member.of(e.getKey(), e.getValue())).stream()
                    .filter(use -> use.file() == null || !use.file().endsWith("Screens.java")).toList();
            if (!elsewhere.isEmpty()) {
                Use use = elsewhere.getFirst();
                return no("Screens." + e.getKey() + "." + e.getValue() + " is used at "
                        + (use.file() == null ? "?" : use.file().getFileName()) + ":" + use.line() + " (" + use.text()
                        + "): point that at another input first.");
            }
        }
        Set<InputName> gone = held.entrySet().stream().map(e -> new InputName(e.getKey(), e.getValue()))
                .collect(Collectors.toSet());
        // A screen's action is no setup this rewrites: one pressing a lifted field would be left naming nothing.
        for (Map.Entry<String, MapScreen> e : graph.screens().entrySet()) {
            for (Map.Entry<String, Do> action : e.getValue().actions().entrySet()) {
                Input pressed = action.getValue().input();
                if (pressed != null && named(graph, e.getKey(), pressed).filter(gone::contains).isPresent()) {
                    return no(graph.shown(e.getKey()) + "'s action " + action.getKey() + " presses it: point that at "
                            + "another input first.");
                }
            }
        }
        Input lifted = BotConstants.input(group, field);
        Group named = BotConstants.group(group);
        // A way in through a lifted field that is its screen's way back says where that back lands: once the field
        // is the group's, the way would leave from every screen with the group. It becomes the closed screen's backTo.
        Map<String, String> landing = new LinkedHashMap<>();
        for (Map.Entry<String, MapScreen> e : graph.screens().entrySet()) {
            for (Way way : e.getValue().setup().ways()) {
                Optional<InputName> through = way.via() == null || !graph.throughBack(way) ? Optional.empty()
                        : named(graph, e.getKey(), way.via()).filter(gone::contains)
                                .filter(n -> !n.screen().equals(e.getKey()));
                if (through.isEmpty()) continue;
                String closed = through.get().screen();
                if (way.when() != null || way.pick() != null || way.state() != null) {
                    return no(graph.shown(e.getKey()) + "'s way in through " + graph.shown(closed) + "'s way back holds "
                            + "only at times, and a backTo holds always: remove that way first.");
                }
                Optional<String> said = graph.backLandsOn(closed);
                if (said.filter(to -> !to.equals(e.getKey())).isPresent()) {
                    return no(graph.shown(closed) + "'s way back lands on " + graph.shown(said.get()) + " already, yet "
                            + graph.shown(e.getKey()) + " comes from it: remove one of those first.");
                }
                String was = landing.putIfAbsent(closed, e.getKey());
                if (was != null && !was.equals(e.getKey())) {
                    return no("both " + graph.shown(was) + " and " + graph.shown(e.getKey()) + " come from "
                            + graph.shown(closed) + "'s way back: remove one of those ways first.");
                }
            }
        }
        Map<String, MapScreen> mid = new LinkedHashMap<>();
        for (Map.Entry<String, MapScreen> e : graph.screens().entrySet()) {
            MapScreen was = e.getValue();
            MapScreen next = was.setup(s -> renamed(graph, e.getKey(), s, gone, lifted, landing));
            if (held.containsKey(e.getKey())) next = next.setup(s -> withGroup(s, named));
            if (landing.containsKey(e.getKey())) {
                Screen to = BotConstants.screen(landing.get(e.getKey()));
                next = next.setup(s -> s.backTo(to));
            }
            if (!was.setup().ways().isEmpty() && next.setup().ways().isEmpty()) {
                return no(graph.shown(e.getKey()) + " is reached only through " + graph.shown(
                        landing.entrySet().stream().filter(l -> l.getValue().equals(e.getKey())).map(Map.Entry::getKey)
                                .findFirst().orElse(e.getKey()))
                        + "'s way back: give it another way in first.");
            }
            if (!next.setup().equals(was.setup())) mid.put(e.getKey(), next);
        }
        Optional<ValueContext> copied = values.open(SdkValues.SCREEN_MAP, partOf);
        if (copied.isEmpty() || copied.get().value(Input.class).isEmpty()) {
            return no("Screens." + partOf + " is written by hand: lift it in the Java.");
        }
        Expr<Input> first = copied.get().expression(Input.class);
        String label = "Lift " + picture.strip() + " into " + HOLDER + "." + group;
        // The part is declared before the writes naming it: a together spells each write as the bot was before it,
        // and a way through a field not yet declared was left out unsaid (Sword x Staff, 2026-12-07). Taken back when
        // the rest is refused.
        Optional<String> added = ScreenBook.step(services, label, () -> addPart(values, group, field, first));
        if (added.isPresent()) return no(added.get());
        Optional<String> rest = ScreenBook.together(services, label, () -> writeEach(services, graph, mid)
                        .or(() -> {
                            for (Map.Entry<String, String> e : held.entrySet()) {
                                MapScreen now = mid.getOrDefault(e.getKey(), graph.screens().get(e.getKey()));
                                // The field alone goes: a strip or tree holding the picture is its own and stays.
                                Map<String, Input> kept = new LinkedHashMap<>(now.inputs());
                                kept.remove(e.getValue());
                                Optional<String> why = ScreenWrites.write(services, e.getKey(), now, new MapScreen(
                                        now.setup(), kept, now.readouts(), now.marks(), now.actions(), now.groups()));
                                if (why.isPresent()) return why;
                            }
                            return Optional.empty();
                        }));
        if (rest.isPresent()) {
            ScreenBook.step(services, label, () -> values.remove(SdkValues.GROUPS, Member.of(group, field)));
            return no(rest.get());
        }
        return said(Optional.empty(), "Lifted " + picture.strip() + " into " + HOLDER + "." + group + "." + field + ", off "
                        + held.keySet().stream().map(graph::shown).collect(Collectors.joining(", ")) + ".");
    }

    /** {@code screen} shows {@code typedGroup} ({@code has}), or no longer does, its selected tab of it cleared. */
    static String hasGroup(StudioServices services, String screen, String typedGroup, boolean has) {
        MapShape map = ScreenMapRead.written(services);
        Optional<String> found = group(map, typedGroup);
        if (found.isEmpty()) return noGroup(map, typedGroup);
        String group = found.get();
        ScreenShape on = map.screens().get(screen);
        boolean had = on.groups().contains(group);
        if (had == has) return map.shown(screen) + (has ? " has " : " has no ") + group + " already.";
        if (!has) {
            // A way, back or look through the group's part would name a part the screen no longer holds.
            List<InputAt> through = new ArrayList<>(on.ways().stream().flatMap(w -> w.via().stream()).toList());
            on.back().ifPresent(through::add);
            on.looks().forEach(look -> through.addAll(look.inputs()));
            Optional<PartKey> left = through.stream().map(InputAt::part)
                    .filter(k -> k.group().filter(group::equals).isPresent()).findFirst();
            if (left.isPresent()) {
                return no(map.shown(screen) + " still goes through " + group + "." + left.get().field()
                        + ": point its way, back or look elsewhere first.");
            }
        }
        List<String> kept = new ArrayList<>(on.groups());
        if (has) kept.add(group);
        else kept.remove(group);
        List<Group> groups = kept.stream().map(BotConstants::group).toList();
        boolean unselect = !has && on.selected().flatMap(at -> at.part().group()).filter(group::equals).isPresent();
        return said(ScreenEdits.editSetup(services, screen, x -> {
            Expr<List<Group>> listed = groups.isEmpty() ? null
                    : Expr.list(groups.stream().map(g -> SdkExprs.group(services, g)).toList());
            Expr<Setup> made = SetupExprs.value(x, Setup::has, s -> s.has(groups), listed);
            return unselect ? SetupExprs.value(made, Setup::selected, s -> s.selected(null), (Expr<Input>) null)
                    : made;
        }), map.shown(screen) + (has ? " has " : " no longer has ") + HOLDER + "." + group + ".");
    }

    /** {@code screen}'s selected tab, a part of one of its groups that {@code typed} names; blank: none. */
    static String selected(StudioServices services, String screen, String typed) {
        MapShape map = ScreenMapRead.written(services);
        ScreenShape on = map.screens().get(screen);
        if (typed == null || typed.isBlank()) {
            return said(ScreenEdits.editSetup(services, screen,
                            x -> SetupExprs.value(x, Setup::selected, s -> s.selected(null), (Expr<Input>) null)),
                    map.shown(screen) + " selects no tab.");
        }
        String asked = typed.strip();
        // A group's inputs only: a mark or readout of it is no tab.
        Optional<PartKey> key = on.parts().entrySet().stream()
                .filter(e -> e.getKey() instanceof PartKey.OfGroup && e.getValue().is(Input.class))
                .filter(e -> e.getKey().toString().equalsIgnoreCase(asked) || e.getKey().field().equals(asked)
                        || shows(e.getValue(), asked))
                .map(Map.Entry::getKey).findFirst();
        if (key.isEmpty()) {
            return no(map.shown(screen) + "'s groups have no part " + asked + (on.groups().isEmpty()
                    ? ": it has no group (has_group)." : "."));
        }
        Input tab = key.get().reference(screen);
        return said(ScreenEdits.editSetup(services, screen, x -> SetupExprs.value(x, Setup::selected,
                        s -> s.selected(tab), SdkExprs.reference(services, tab))),
                map.shown(screen) + " selects " + key.get() + ": its selected look tells it.");
    }

    /** {@code typedGroup}'s way back, its part {@code typed} names; blank: none. */
    static String groupBack(StudioServices services, String typedGroup, String typed) {
        MapShape map = ScreenMapRead.written(services);
        Optional<String> found = group(map, typedGroup);
        if (found.isEmpty()) return noGroup(map, typedGroup);
        String group = found.get();
        GroupShape of = map.groups().get(group);
        Input back = null;
        if (typed != null && !typed.isBlank()) {
            // Its inputs only: the way back is pressed.
            List<String> inputs = of.parts().entrySet().stream().filter(e -> e.getValue().is(Input.class))
                    .map(Map.Entry::getKey).toList();
            Optional<String> field = inputs.stream()
                    .filter(f -> f.equals(typed.strip()) || shows(of.parts().get(f), typed.strip())).findFirst();
            if (field.isEmpty()) {
                return no(HOLDER + "." + group + " has no part " + typed.strip() + "; its parts: "
                        + String.join(", ", inputs) + ".");
            }
            back = BotConstants.input(group, field.get());
        }
        PluginValues values = services.pluginValues();
        if (values == null) return no("Studio has no source tree open.");
        Expr<Input> way = back == null ? null : SdkExprs.reference(services, back);
        return said(ScreenBook.step(services, "Edit group " + of.shown(), () -> writeSetup(values, group, way)),
                back == null ? HOLDER + "." + group + " has no way back." : HOLDER + "." + group + "'s way back is "
                        + group + "." + BotConstants.inputName(back).field() + ", for each screen with no own.");
    }

    /** The group constant {@code typed} names: the constant itself, or the name the game shows, in any case. */
    static Optional<String> group(MapShape map, String typed) {
        if (typed == null || typed.isBlank()) return Optional.empty();
        String t = typed.strip();
        String asConstant = ConstantNames.constantFor(t);
        return map.groups().entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(t) || e.getKey().equals(asConstant)
                        || e.getValue().shown().equalsIgnoreCase(t))
                .map(Map.Entry::getKey).findFirst();
    }

    /** Whether {@code part}, read as written alone, is an input found by the picture {@code id}. */
    private static boolean shows(Expr<?> part, String id) {
        return part.is(Input.class) && SdkExprs.value(part.as(Input.class)).filter(i -> shows(i, id)).isPresent();
    }

    /** Whether {@code input} is found by the picture {@code id}: a button or a text field by its own. */
    private static boolean shows(Input input, String id) {
        return switch (input) {
            case Button button -> button.picture() != null && button.picture().id().equalsIgnoreCase(id);
            case TextField typed -> typed.picture() != null && typed.picture().id().equalsIgnoreCase(id);
            default -> false;
        };
    }

    /** {@code way} through {@code via} instead, its pick, look and condition kept. */
    static Way through(Way way, Input via) {
        return new Way(via, way.pick(), way.state(), way.when(), way.after());
    }

    /** {@code setup} showing {@code group} too, after the groups it has. */
    private static Setup withGroup(Setup setup, Group group) {
        List<Group> groups = new ArrayList<>(setup.groups());
        if (!groups.contains(group)) groups.add(group);
        return setup.has(groups);
    }

    /**
     * {@code setup} of {@code constant}, each way, way back, selected tab and look naming one of {@code gone} naming
     * {@code lifted}: a way in through several of them is one way, through the group's part. A way in through another
     * screen's way back that {@code landing} turns into that screen's backTo is left out.
     */
    private static Setup renamed(ScreenGraph graph, String constant, Setup setup, Set<InputName> gone, Input lifted,
                                 Map<String, String> landing) {
        UnaryOperator<Input> to = input -> input != null && named(graph, constant, input)
                .filter(gone::contains).isPresent() ? lifted : input;
        List<Way> ways = new ArrayList<>();
        for (Way way : setup.ways()) {
            boolean aBack = way.via() != null && named(graph, constant, way.via()).filter(gone::contains)
                    .filter(n -> constant.equals(landing.get(n.screen()))).isPresent();
            if (aBack) continue;
            Way now = way.via() == null ? way : through(way, to.apply(way.via()));
            if (!ways.contains(now)) ways.add(now);
        }
        Setup now = setup;
        if (setup.from() != null && !ways.isEmpty()) now = now.fromWay(ways.getFirst()).alsoFrom(ways.subList(1, ways.size()));
        else if (setup.from() != null) now = now.fromWay(null).alsoFrom(ways);
        else now = now.alsoFrom(ways);
        List<ScreenVariant> looks = setup.variants().stream()
                .map(look -> look.inputs(look.inputs().stream().map(to).distinct().toList())).toList();
        return now.back(to.apply(setup.back())).selected(to.apply(setup.selected())).variants(looks);
    }

    /** The screen and field {@code input} is, read on {@code constant}: a reference names its own, an instance is found. */
    private static Optional<InputName> named(ScreenGraph graph, String constant, Input input) {
        InputName reference = BotConstants.inputName(input);
        if (reference != null) return Optional.of(reference);
        return graph.screen(constant).flatMap(s -> s.own().fieldOf(input)).map(f -> new InputName(constant, f))
                .or(() -> graph.nameOf(input));
    }

    /** Declares {@code part}, a screen field's Java as written, as {@code group}'s field {@code field}, last in its class. */
    @SuppressWarnings("unchecked")
    private static Optional<String> addPart(PluginValues values, String group, String field, Expr<Input> part) {
        return values.add((ManagedValue<Input>) (ManagedValue<?>) SdkValues.GROUPS, Member.of(group, field), part);
    }

    /** Each screen of {@code changed} written as it is there, from {@code graph}'s; the first why not. */
    private static Optional<String> writeEach(StudioServices services, ScreenGraph graph,
                                              Map<String, MapScreen> changed) {
        for (Map.Entry<String, MapScreen> e : changed.entrySet()) {
            Optional<String> why = ScreenWrites.write(services, e.getKey(), graph.screens().get(e.getKey()),
                    e.getValue());
            if (why.isPresent()) return why;
        }
        return Optional.empty();
    }

    /** Whether the group part {@code key} is one the host writes: not written by hand. */
    static boolean writable(PluginValues values, PartKey.OfGroup key) {
        return values.open(SdkValues.GROUPS, Member.of(key.constant(), key.field())).isPresent();
    }

    /** Each group part of {@code parts} edited as its change says, its other calls kept as written; the first why not. */
    static Optional<String> writeParts(PluginValues values, Map<PartKey.OfGroup, UnaryOperator<Expr<Input>>> parts) {
        for (Map.Entry<PartKey.OfGroup, UnaryOperator<Expr<Input>>> e : parts.entrySet()) {
            Optional<ValueContext> ctx = values.open(SdkValues.GROUPS, Member.of(e.getKey().constant(),
                    e.getKey().field()));
            if (ctx.isEmpty() || ctx.get().value(Input.class).isEmpty()) {
                return Optional.of(HOLDER + "." + e.getKey() + " is written by hand, so it is left as it is.");
            }
            Optional<String> why;
            try {
                Expr<Input> was = ctx.get().expression(Input.class);
                Expr<Input> now = e.getValue().apply(was);
                why = now.equals(was) ? Optional.empty() : ctx.get().set(now);
            } catch (Expr.Refused | IllegalArgumentException refused) {
                why = Optional.of(refused.getMessage());
            }
            if (why.isPresent()) return why;
        }
        return Optional.empty();
    }

    /** {@code group}'s way back set to {@code back}, or taken off for none, its other calls kept as written. */
    private static Optional<String> writeSetup(PluginValues values, String group, Expr<Input> back) {
        Optional<ValueContext> ctx = values.open(SdkValues.GROUPS, Member.of(group));
        if (ctx.isEmpty() || ctx.get().value(GroupSetup.class).isEmpty()) {
            return Optional.of(HOLDER + "." + group + "'s setup is written by hand, so it is left as it is.");
        }
        Expr<GroupSetup> was = ctx.get().expression(GroupSetup.class);
        return ctx.get().set(back == null ? was.remove(GROUP_BACK) : was.set(GROUP_BACK, back));
    }

    /** {@code GroupSetup.back(Input)}, named apart from its accessor. */
    private static final Ref.Of2<GroupSetup, Input, GroupSetup> GROUP_BACK = GroupSetup::back;

    private static String noGroup(MapShape map, String typed) {
        return no("no group " + (typed == null ? "" : typed.strip()) + (map.groups().isEmpty()
                ? ": make one first (new_group)." : "; the groups: " + String.join(", ", map.groups().keySet()) + "."));
    }

    private static String no(String why) {
        return ScreenEdits.NOT_WRITTEN + why;
    }

    private static String said(Optional<String> failed, String done) {
        return failed.map(GroupEdits::no).orElse(done);
    }
}
