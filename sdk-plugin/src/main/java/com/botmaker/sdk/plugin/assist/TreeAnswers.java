// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.tree.TreeAnswer;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.vision.Images;
import com.botmaker.sdk.plugin.SdkLog;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * What a run settled off a screen's tree ({@link TreeAnswer}, web discovery phase 6b), written into the bot as
 * Discovery's own tools would: a new screen with its marking parts and its inputs, a website screen's route widened,
 * a way, a note of what pressing an input did. The elements go into the bot's {@code Elements} and their words into
 * its {@code Texts}, each a constant the bot holds already when one has the same clues. Planned without the host
 * ({@link #plan}), then written in one step of Studio's undo ({@link #apply}).
 */
final class TreeAnswers {

    private static final ManagedSet<Element> ELEMENTS = ManagedSet.of(SdkValues.ELEMENTS);
    private static final ManagedSet<Words> TEXTS = ManagedSet.of(SdkValues.TEXTS);

    private TreeAnswers() {}

    /** A screen to add as {@code constant}. */
    record Added(String constant, MapScreen screen) {}

    /** A change of the screen {@code constant}. */
    record Change(String constant, UnaryOperator<MapScreen> change) {}

    /**
     * What the answers write, in order: the {@code words} kept as {@code Texts}, the new {@code Elements} constants by
     * name, the screens added, then the changes of screens the map has (or has once the added ones are), and the
     * launch specs made the bot's preferred targets, last first. {@code skipped} says each answer that could not be
     * written, and why. {@code pictures} are the files the run rendered, by the shot path in the bot's resources each
     * new element names.
     */
    record Planned(List<Words> words, Map<String, Element> elements, List<Added> added, List<Change> changes,
                   List<String> targets, List<String> skipped, Map<String, String> pictures) {

        boolean empty() {
            return added.isEmpty() && changes.isEmpty() && targets.isEmpty();
        }
    }

    /**
     * What {@link #plan} reads of the map: the bot's Java as written ({@link #known(MapRules)}), or a test's map that
     * has none.
     */
    interface Known {
        Set<String> constants();

        /** The screen {@code typed} names, by constant or by the name it shows; empty for none. */
        Optional<String> named(String typed);

        String shown(String constant);

        boolean hasInput(String constant, String field);

        /** Whether the screen {@code constant} writes a way back of its own. */
        boolean hasBack(String constant);

        /**
         * Whether a link of {@code screen} to {@code known} is its way back ({@link MapTools#goesBack}), the screen
         * taken as {@link ScreenEdits#rooted} hangs it: a page whose every way in is from {@code known} goes back there.
         */
        boolean goesBack(String screen, String known);

        /** The way in, by place, {@code constant} would hang under, the tree giving none ({@link MapRules#hungBy}). */
        OptionalInt hungBy(String constant);

        /** Whether a way into {@code to} from {@code from} may be the tree's ({@link MapRules#hangs}). */
        boolean hangs(String to, String from);

        /** Why {@code from}'s {@code field} may not be a way into {@code to}; empty when it may. */
        Optional<String> wayRefused(String to, String from, String field);

        /** The input each of {@code to}'s ways in goes through, in {@link MapScreen#ways}' order; empty for none named. */
        List<Optional<InputName>> waysIn(String to);

        /** The input {@code to}'s way back is; empty for none named. */
        Optional<InputName> back(String to);
    }

    /** The map as the bot's Java writes it. */
    static Known known(MapRules rules) {
        MapShape map = rules.map();
        return new Known() {
            @Override
            public Set<String> constants() {
                return map.screens().keySet();
            }

            @Override
            public Optional<String> named(String typed) {
                return map.named(typed);
            }

            @Override
            public String shown(String constant) {
                return map.shown(constant);
            }

            @Override
            public boolean hasInput(String constant, String field) {
                return rules.input(constant, field).isPresent();
            }

            @Override
            public boolean hasBack(String constant) {
                return map.screen(constant).flatMap(ScreenShape::setup)
                        .flatMap(setup -> setup.arg(SetupExprs.BACK)).isPresent();
            }

            @Override
            public boolean goesBack(String screen, String known) {
                return MapTools.goesBack(rules.rooted(screen), screen, known);
            }

            @Override
            public OptionalInt hungBy(String constant) {
                return rules.hungBy(constant);
            }

            @Override
            public boolean hangs(String to, String from) {
                return rules.hangs(to, from);
            }

            @Override
            public Optional<String> wayRefused(String to, String from, String field) {
                return ScreenEdits.wayRefused(rules, to, from, PartKey.own(field));
            }

            @Override
            public List<Optional<InputName>> waysIn(String to) {
                return map.screen(to).map(ScreenShape::ways).orElse(List.of()).stream()
                        .map(way -> way.via().flatMap(TreeAnswers::named)).toList();
            }

            @Override
            public Optional<InputName> back(String to) {
                return map.screen(to).flatMap(ScreenShape::back).flatMap(TreeAnswers::named);
            }
        };
    }

    /** {@code at} as a screen's own field; empty for a group's part. */
    private static Optional<InputName> named(InputAt at) {
        return at.screen().filter(s -> at.part() instanceof PartKey.Own)
                .map(s -> new InputName(s, ((PartKey.Own) at.part()).field()));
    }

    /**
     * A screen's ways in and its way back as the answers' merges leave them, each way by its place in the screen as
     * written ({@code at}) and the input it goes through after them ({@code through}, null: as written): every merge
     * of a batch on the screen, written as one change before the others, so no place moves under a later one.
     */
    private static final class Repoint {
        private record Slot(int at, Optional<InputName> name, Input through) {}

        private final int size;
        private List<Slot> slots;
        private Optional<InputName> backName;
        private Input back;

        Repoint(List<Optional<InputName>> ways, Optional<InputName> back) {
            this.size = ways.size();
            this.slots = IntStream.range(0, ways.size()).mapToObj(i -> new Slot(i, ways.get(i), null)).toList();
            this.backName = back;
        }

        boolean names(InputName input) {
            return slots.stream().anyMatch(s -> s.name().filter(input::equals).isPresent())
                    || backName.filter(input::equals).isPresent();
        }

        /** The ways and way back through {@code gone} through {@code kept} instead; a way {@code kept} has goes. */
        void merge(InputName gone, InputName keptName, Input kept) {
            boolean in = slots.stream().anyMatch(s -> s.name().filter(keptName::equals).isPresent());
            List<Slot> now = new ArrayList<>();
            for (Slot slot : slots) {
                if (slot.name().filter(gone::equals).isEmpty()) now.add(slot);
                else if (!in) {
                    now.add(new Slot(slot.at(), Optional.of(keptName), kept));
                    in = true;
                }
            }
            slots = List.copyOf(now);
            if (backName.filter(gone::equals).isPresent()) {
                backName = Optional.of(keptName);
                back = kept;
            }
        }

        /** {@code screen} so; unchanged when its ways are no longer the ones planned on. */
        MapScreen apply(MapScreen screen) {
            return screen.setup(s -> {
                List<Way> all = s.ways();
                if (all.size() != size) return s;
                List<Way> ways = slots.stream().map(slot -> slot.through() == null ? all.get(slot.at())
                        : GroupEdits.through(all.get(slot.at()), slot.through())).toList();
                Setup now = s;
                // The tree's way in is the first, as it was when it stays.
                if (s.from() != null) {
                    now = ways.isEmpty() ? now.fromWay(null).alsoFrom(List.of())
                            : now.fromWay(ways.getFirst()).alsoFrom(ways.subList(1, ways.size()));
                } else {
                    now = now.alsoFrom(ways);
                }
                return back != null ? now.back(back) : now;
            });
        }
    }

    /**
     * {@code answers} planned on {@code map}, the bot's {@code Elements} by name {@code existing}. A screen is named by
     * its constant or the name it shows; a screen added here by its {@link TreeAnswer.NewScreen#name}.
     */
    static Planned plan(Known map, List<TreeAnswer> answers, Map<String, Element> existing) {
        Map<String, Element> known = new LinkedHashMap<>(existing);
        Map<String, Element> made = new LinkedHashMap<>();
        Set<Words> words = new LinkedHashSet<>();
        Map<String, String> pictures = new LinkedHashMap<>();
        List<String> skipped = new ArrayList<>();
        // The new screens' constants, by the name the answers call them.
        Map<String, String> newConstants = new HashMap<>();
        Set<String> takenConstants = new LinkedHashSet<>(map.constants());
        Set<String> wayTargets = new LinkedHashSet<>();
        for (TreeAnswer answer : answers) if (answer instanceof TreeAnswer.NewWay way) wayTargets.add(way.to());

        Map<String, MapScreen> screens = new LinkedHashMap<>();
        boolean empty = map.constants().isEmpty();
        for (TreeAnswer answer : answers) {
            if (!(answer instanceof TreeAnswer.NewScreen screen)) continue;
            if (map.named(screen.name()).isPresent() || newConstants.containsKey(screen.name())) {
                skipped.add(screen.name() + ": the map has it already.");
                continue;
            }
            String constant = ScreenBook.constantFor(takenConstants, screen.name());
            takenConstants.add(constant);
            newConstants.put(screen.name(), constant);
            List<Element> markers = screen.markers().stream()
                    .map(locator -> kept(locator.element(), known, made, words)).toList();
            Setup setup = Setup.named(screen.name());
            if (screen.route() != null) setup = setup.route(screen.route()).examples(screen.examples());
            if (screen.panelOf() != null) {
                Optional<String> holder = constantOf(map, newConstants,screen.panelOf());
                if (holder.isPresent()) setup = setup.panelOf(BotConstants.screen(holder.get()));
                else skipped.add(screen.name() + ": no screen " + screen.panelOf() + " in the map to be a panel of.");
            }
            // Its tree showed every element: the run writes each as an input, so the screen is all cut.
            if (screen.allCut()) setup = setup.allCut();
            // A map's first screen is the one the game opens on; an overlay no press opened is the game's own popup.
            if (empty && screens.isEmpty()) setup = setup.start();
            else if (!screen.overlay().none() && !wayTargets.contains(screen.name())) setup = setup.popup();
            MapScreen drawn = MapScreen.of(setup);
            for (Element marker : markers) drawn = drawn.withMark(drawn.fieldFor(marker.shown()), Mark.of(marker));
            screens.put(constant, drawn);
        }

        List<Change> changes = new ArrayList<>();
        List<String> targets = new ArrayList<>();
        // The screens given a way back by this plan: one each.
        Set<String> backs = new HashSet<>();
        // The screens whose ways a merged input repoints, each one change.
        Map<String, Repoint> repoints = new LinkedHashMap<>();
        for (TreeAnswer answer : answers) {
            switch (answer) {
                case TreeAnswer.NewScreen ignored -> {
                }
                case TreeAnswer.NewTarget target -> {
                    if (target.spec() == null || target.spec().isBlank()) skipped.add("a launch target with no spec.");
                    else targets.add(target.spec().strip());
                }
                case TreeAnswer.NewInput input -> {
                    Optional<String> constant = constantOf(map, newConstants,input.screen());
                    if (constant.isEmpty()) {
                        skipped.add(input.field() + ": no screen " + input.screen() + " in the map.");
                        continue;
                    }
                    Element element = kept(input.locator().element(), known, made, words);
                    // A new constant shows the picture the run rendered of it; one the bot had keeps its own.
                    Optional<String> named = input.picture() == null || element.shot() != null ? Optional.empty()
                            : nameOf(made, element);
                    if (named.isPresent()) {
                        String shot = ElementSaves.FOLDER + "/" + named.get().toLowerCase(Locale.ROOT) + ".png";
                        element = element.shot(shot);
                        made.put(named.get(), element);
                        known.put(named.get(), element);
                        pictures.put(shot, input.picture());
                    }
                    Button button = Button.of(element);
                    // With no verdict the run presses nothing of it until the crew gives one; the guard's own refusal is one.
                    Input pressed = input.never() != null ? button.never(input.never())
                            : input.unjudged() ? button : button.free();
                    UnaryOperator<MapScreen> add = s -> s.withInput(s.fieldFor(input.field()), pressed);
                    if (screens.containsKey(constant.get())) screens.compute(constant.get(), (c, s) -> add.apply(s));
                    else changes.add(new Change(constant.get(), add));
                }
                case TreeAnswer.NewRoute route -> {
                    Optional<String> constant = constantOf(map, newConstants,route.screen());
                    if (constant.isEmpty()) {
                        skipped.add(route.route() + ": no screen " + route.screen() + " in the map.");
                        continue;
                    }
                    changes.add(new Change(constant.get(), s -> s.setup(x -> x.route(route.route())
                            .examples(examples(x.examples(), route.examples())))));
                }
                case TreeAnswer.NewWay way -> {
                    Optional<String> from = constantOf(map, newConstants,way.screen());
                    Optional<String> to = constantOf(map, newConstants,way.to());
                    if (from.isEmpty() || to.isEmpty()) {
                        skipped.add(way.screen() + "'s " + way.field() + ": no screen "
                                + (from.isEmpty() ? way.screen() : way.to()) + " in the map.");
                        continue;
                    }
                    if (screens.containsKey(to.get())) {
                        // Its way in, read once the field it names is written.
                        Way in = Way.of(BotConstants.input(from.get(), way.field()));
                        screens.compute(to.get(), (c, s) -> s.setup(x -> x.fromWay(in)));
                    } else if (map.constants().contains(from.get()) && !map.hasBack(from.get())
                            && map.hasInput(from.get(), way.field()) && map.goesBack(from.get(), to.get())
                            && backs.add(from.get())) {
                        // A link up to the screen it was reached from is its way back, as Discovery makes it; the
                        // first such link of a batch, the rest ways as any.
                        Input back = BotConstants.input(from.get(), way.field());
                        // Kept tried, so no run presses it as new; what an earlier press noted of it is gone.
                        OptionalInt hung = map.hungBy(from.get());
                        changes.add(new Change(from.get(), s -> ScreenEdits.rooted(withoutNote(s, way.field()), hung)
                                .setup(x -> x.back(back))));
                        continue;
                    } else {
                        Optional<String> refused = map.wayRefused(to.get(), from.get(), way.field());
                        if (refused.isPresent()) {
                            // A link to a screen no way may lead into (the start, a popup) is what the page
                            // is, not a mistake: noted and tried, so no run
                            // presses it as new and nothing settled is left unwritten.
                            if (map.hasInput(from.get(), way.field())) {
                                TreeAnswer.InputNote leads = new TreeAnswer.InputNote(way.screen(), way.field(),
                                        "Leads to " + map.shown(to.get()));
                                changes.add(new Change(from.get(), s -> noted(s, leads)));
                            } else {
                                skipped.add(way.screen() + "'s " + way.field() + ": " + refused.get());
                            }
                            continue;
                        }
                        PartKey pressed = PartKey.own(way.field());
                        boolean hangs = map.hangs(to.get(), from.get());
                        OptionalInt hung = map.hungBy(to.get());
                        changes.add(new Change(to.get(), s -> hangs
                                ? ScreenEdits.withWay(s, from.get(), pressed, hung)
                                : ScreenEdits.withOtherWay(s, from.get(), pressed)));
                    }
                    if (!screens.containsKey(from.get())) {
                        // A way now: what an earlier press noted of it is gone with its tried mark.
                        changes.add(new Change(from.get(), s -> {
                            MapScreen clean = withoutNote(s, way.field());
                            return clean.input(way.field())
                                    .map(i -> clean.withInput(way.field(), i.untried())).orElse(clean);
                        }));
                    }
                }
                case TreeAnswer.InputNote note -> {
                    Optional<String> constant = constantOf(map, newConstants,note.screen());
                    if (constant.isEmpty()) {
                        skipped.add(note.field() + ": no screen " + note.screen() + " in the map.");
                        continue;
                    }
                    changes.add(new Change(constant.get(), s -> noted(s, note)));
                }
                case TreeAnswer.SameInput same -> {
                    Optional<String> constant = constantOf(map, newConstants,same.screen());
                    if (constant.isEmpty()) {
                        skipped.add(same.field() + ": no screen " + same.screen() + " in the map.");
                        continue;
                    }
                    // The ways and ways back naming the input that goes name the one kept first: an input still
                    // named is never taken off.
                    InputName gone = new InputName(constant.get(), same.field());
                    Input kept = BotConstants.input(constant.get(), same.kept());
                    InputName keptName = new InputName(constant.get(), same.kept());
                    for (String to : map.constants()) {
                        Repoint repoint = repoints.get(to);
                        if (repoint == null) {
                            Repoint fresh = new Repoint(map.waysIn(to), map.back(to));
                            if (!fresh.names(gone)) continue;
                            repoints.put(to, repoint = fresh);
                        }
                        repoint.merge(gone, keptName, kept);
                    }
                    changes.add(new Change(constant.get(), s -> s.input(same.field()).isEmpty() ? s
                            : withoutNote(s, same.field()).withoutInput(same.field())));
                }
                case TreeAnswer.InputRule rule -> {
                    Optional<String> constant = constantOf(map, newConstants,rule.screen());
                    if (constant.isEmpty()) {
                        skipped.add(rule.field() + "'s rule: no screen " + rule.screen() + " in the map.");
                        continue;
                    }
                    Optional<BooleanSupplier> when = when(constant.get(), rule);
                    if (when.isEmpty()) {
                        skipped.add(rule.field() + "'s rule: a check its parts cannot make.");
                        continue;
                    }
                    UnaryOperator<MapScreen> ruled = s -> ruled(s, rule, when.get());
                    if (screens.containsKey(constant.get())) screens.compute(constant.get(), (c, s) -> ruled.apply(s));
                    else changes.add(new Change(constant.get(), ruled));
                }
            }
        }
        // First, on the screens as written, whose ways they name by place.
        List<Change> repointed = new ArrayList<>();
        repoints.forEach((to, repoint) -> repointed.add(new Change(to, repoint::apply)));
        changes.addAll(0, repointed);
        List<Added> added = new ArrayList<>();
        screens.forEach((constant, screen) -> added.add(new Added(constant, screen)));
        // In the order found, so the same page writes its constants in the same order each time.
        return new Planned(List.copyOf(words), Collections.unmodifiableMap(made), List.copyOf(added), List.copyOf(changes),
                List.copyOf(targets), List.copyOf(skipped), Map.copyOf(pictures));
    }

    /**
     * What {@link #apply} did: {@code failed} says why nothing was written, else empty; {@code skipped} each answer
     * left out, and each value that could not be written, why with it (2026-11-19: never swallowed, the run raises
     * them again).
     */
    record Written(Optional<String> failed, List<String> skipped) {

        Written {
            skipped = List.copyOf(skipped);
        }
    }

    /**
     * Writes {@code answers} into the bot in one step named {@code label}, on the FX thread: the words, the elements,
     * the screens added, then each change. A value that does not write is listed and the rest written.
     */
    static Written apply(StudioServices services, String label, List<TreeAnswer> answers) {
        return FxCall.call(() -> {
            PluginValues values = services.pluginValues();
            if (values == null) return new Written(Optional.of("Studio has no source tree open."), List.of());
            Planned planned = plan(known(ScreenMapRead.writtenRules(services)), answers, elements(values));
            List<String> skipped = new ArrayList<>(planned.skipped());
            if (!planned.empty()) {
                ScreenBook.step(services, label, () -> {
                    skipped.addAll(write(services, values, planned));
                    return Optional.empty();
                });
            }
            for (String line : skipped) SdkLog.warn(label + ": " + line);
            return new Written(Optional.empty(), skipped);
        });
    }

    /** Where {@link #write(Planned, Writes)} puts each value: the bot, or a test's record of it. Empty when written. */
    interface Writes {
        Optional<String> text(Words words);

        /** Makes the bot's {@code Elements} class, before its first constant. */
        Optional<String> elements();

        Optional<String> element(String name, Element element);

        Optional<String> screen(Added added);

        Optional<String> change(Change change);
    }

    private static List<String> write(StudioServices services, PluginValues values, Planned planned) {
        // The launch target first: what the run was started on is the bot's game, whatever else fails to write.
        for (String target : planned.targets()) {
            LaunchTargetValue.set(services, target).ifPresent(why -> SdkLog.warn(target
                    + " was not made the bot's launch target: " + why));
        }
        for (Map.Entry<String, String> picture : planned.pictures().entrySet()) {
            copy(services, picture.getKey(), picture.getValue());
        }
        return write(planned, new Writes() {
            @Override
            public Optional<String> text(Words words) {
                return ScreenEdits.keptText(services, words);
            }

            @Override
            public Optional<String> elements() {
                return values.create(ELEMENTS.value());
            }

            @Override
            public Optional<String> element(String name, Element element) {
                return ELEMENTS.add(values, Member.of(name), element);
            }

            @Override
            public Optional<String> screen(Added added) {
                return ScreenBook.add(services, added.constant(), added.screen());
            }

            @Override
            public Optional<String> change(Change change) {
                return ScreenEdits.editParts(services, change.constant(), change.change());
            }
        });
    }

    /**
     * Writes {@code planned}'s values through {@code writes}: the words, the elements, the screens added, then each
     * change. One that does not write is listed, {@code "could not write <value>: <why>"}, and the rest are written.
     */
    static List<String> write(Planned planned, Writes writes) {
        List<String> unwritten = new ArrayList<>();
        for (Words words : planned.words()) {
            writes.text(words).ifPresent(why -> unwritten.add("could not write the text " + words + ": " + why));
        }
        Optional<String> noElements = planned.elements().isEmpty() ? Optional.empty() : writes.elements();
        for (Map.Entry<String, Element> element : planned.elements().entrySet()) {
            noElements.or(() -> writes.element(element.getKey(), element.getValue())).ifPresent(why ->
                    unwritten.add("could not write the element " + element.getKey() + ": " + why));
        }
        for (Added added : planned.added()) {
            writes.screen(added).ifPresent(why -> unwritten.add("could not write the screen " + added.constant()
                    + ": " + why));
        }
        for (Change change : planned.changes()) {
            writes.change(change).ifPresent(why -> unwritten.add("could not write a change of " + change.constant()
                    + ": " + why));
        }
        return unwritten;
    }

    /**
     * Copies the run's {@code file} into the bot's resources as {@code shot}; false when it could not, which leaves its
     * element showing "?", as before: nothing to fail a write for.
     */
    private static boolean copy(StudioServices services, String shot, String file) {
        Optional<Path> to = ScreenShots.inResources(services.resourcesDir(), shot);
        if (to.isEmpty()) return false;
        try {
            Files.createDirectories(to.get().getParent());
            Files.copy(Path.of(file), to.get(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException | RuntimeException uncopied) {
            SdkLog.warn(shot + " could not be copied: " + uncopied.getMessage());
            return false;
        }
    }

    /** Whether the bot's picture {@code shot} shows no detail ({@link Images#flat}); one unread is not. */
    private static boolean flat(StudioServices services, String shot) {
        Optional<Path> file = ScreenShots.inResources(services.resourcesDir(), shot);
        if (file.isEmpty()) return false;
        try {
            BufferedImage image = ImageIO.read(file.get().toFile());
            return image != null && Images.flat(image);
        } catch (IOException | RuntimeException unread) {
            return false;
        }
    }

    /**
     * Fills in what a screen the map holds lacked, from the pictures the run took as it reached it: the page as the
     * screen's shot when it has none, and each input's picture as its element's shot when that shows none or a flat
     * one, cut before its section showed. One step
     * of Studio's history; what has a picture keeps it, and what fails is said and left.
     */
    static void pictured(StudioServices services, ExploreEvent.Pictured pictured) {
        MapShape map = FxCall.call(() -> ScreenMapRead.shape(services));
        Optional<String> constant = map.named(pictured.screen());
        if (constant.isEmpty()) return;
        if (!pictured.frame().isEmpty()) {
            try {
                BufferedImage frame = ImageIO.read(Path.of(pictured.frame()).toFile());
                if (frame != null) ScreenShots.saveIfShorter(services, constant.get(), frame);
            } catch (IOException | RuntimeException unread) {
                // The screen keeps showing its marker.
            }
        }
        if (pictured.inputs().isEmpty()) return;
        Optional<String> failed = FxCall.call(() -> {
            PluginValues values = services.pluginValues();
            if (values == null) return Optional.of("Studio has no source tree open.");
            // Read again: the shot's path may have been written into the screen's Java just above.
            ScreenShape screen = ScreenMapRead.shape(services).screens().get(constant.get());
            if (screen == null) return Optional.empty();
            return ScreenBook.step(services, "Explore: " + pictured.screen() + " pictured",
                    () -> elementShots(services, values, screen, pictured.inputs()));
        });
        failed.ifPresent(why -> SdkLog.warn(pictured.screen() + "'s pictures were not written: " + why));
    }

    /** Each of {@code screen}'s inputs in {@code pictures} gives its element, when it shows none, its picture. */
    private static Optional<String> elementShots(StudioServices services, PluginValues values, ScreenShape screen,
                                                 Map<String, String> pictures) {
        for (Map.Entry<String, String> picture : pictures.entrySet()) {
            // The button's element as its own field writes it; a group's part, or one that will not read, is skipped.
            Optional<Element> element = Optional.<Expr<?>>ofNullable(screen.parts().get(PartKey.own(picture.getKey())))
                    .filter(part -> part.is(Button.class)).flatMap(part -> SdkExprs.value(part.as(Button.class)))
                    .map(Button::element);
            if (element.isEmpty()) continue;
            for (Member member : ELEMENTS.members(values)) {
                Optional<ValueContext> ctx = ELEMENTS.open(values, member);
                Optional<Element> held = ctx.flatMap(ELEMENTS::read);
                if (held.isEmpty() || !ElementSaves.sameClues(held.get(), element.get())) continue;
                // A flat shot, cut before its section showed, is taken again in its own file.
                if (held.get().shot() != null) {
                    if (flat(services, held.get().shot())) copy(services, held.get().shot(), picture.getValue());
                    break;
                }
                String shot = ElementSaves.FOLDER + "/" + member.name().toLowerCase(Locale.ROOT) + ".png";
                if (!copy(services, shot, picture.getValue())) break;
                Optional<String> refused = ctx.get().set(
                        ctx.get().expression(Element.class).set(Element::shot, Expr.of(shot)));
                if (refused.isPresent()) return refused;
                break;
            }
        }
        return Optional.empty();
    }

    /** The bot's {@code Elements} by name. */
    private static Map<String, Element> elements(PluginValues values) {
        Map<String, Element> elements = new LinkedHashMap<>();
        for (Member member : ELEMENTS.members(values)) {
            ELEMENTS.read(values, member).ifPresent(e -> elements.put(member.name(), e));
        }
        return elements;
    }

    /** {@code element} as a constant: the bot's own with the same clues, else a new one, its words kept. */
    private static Element kept(Element element, Map<String, Element> known, Map<String, Element> made,
                                Set<Words> words) {
        for (Element held : known.values()) if (ElementSaves.sameClues(held, element)) return held;
        for (Words said : new Words[] {element.label(), element.text(), element.holding(), element.containing()}) {
            if (said != null) words.add(said);
        }
        String name = ElementSaves.constantName(element, known.keySet());
        known.put(name, element);
        made.put(name, element);
        return element;
    }

    /** The name {@code made} gives {@code element}, the very one; empty when it is none of them. */
    private static Optional<String> nameOf(Map<String, Element> made, Element element) {
        return made.entrySet().stream().filter(e -> e.getValue() == element).map(Map.Entry::getKey).findFirst();
    }

    /** The constant of the screen {@code name}: one added here, else the map's. */
    private static Optional<String> constantOf(Known map, Map<String, String> added, String name) {
        String constant = added.get(name);
        return constant != null ? Optional.of(constant) : map.named(name);
    }

    /** {@code had} then each of {@code seen} it lacks, at most {@link Setup#EXAMPLES}. */
    private static List<String> examples(List<String> had, List<String> seen) {
        Set<String> all = new LinkedHashSet<>(had == null ? List.of() : had);
        all.addAll(seen);
        return all.stream().limit(Setup.EXAMPLES).toList();
    }

    /**
     * {@code screen} with {@code note} on its notes, over what it said of that input before, the input marked tried,
     * or failed with why when the press did not take: the input's own trait, never read back from the note.
     */
    private static MapScreen noted(MapScreen screen, TreeAnswer.InputNote note) {
        MapScreen now = withNote(withoutNote(screen, note.field()), note.field() + ": " + note.note());
        return now.input(note.field()).map(i -> now.withInput(note.field(),
                note.failed() == null ? i.tried() : i.failed(note.failed()))).orElse(now);
    }


    /** {@code screen} without the lines of its notes that say something of its input {@code field}. */
    private static MapScreen withoutNote(MapScreen screen, String field) {
        String notes = screen.setup().notes();
        if (notes == null || notes.isBlank()) return screen;
        String kept = notes.lines().filter(line -> !line.startsWith(field + ": "))
                .collect(Collectors.joining("\n"));
        return kept.equals(notes) ? screen : screen.setup(s -> s.notes(kept));
    }

    /** {@code screen} with {@code line} on its notes, once. */
    private static MapScreen withNote(MapScreen screen, String line) {
        return screen.setup(s -> s.notes(s.notes() == null || s.notes().isBlank() ? line
                : s.notes().contains(line) ? s.notes() : s.notes() + "\n" + line));
    }

    /**
     * The {@code .when(…)} of {@code rule}'s input on the screen {@code constant}: its one check, or all of them; each
     * field a lazy reference to the screen's own, so the screen names its sibling once they are made. Empty when a
     * check's parts make none.
     */
    static Optional<BooleanSupplier> when(String constant, TreeAnswer.InputRule rule) {
        if (rule.checks().isEmpty()) return Optional.empty();
        List<Condition> checks = new ArrayList<>();
        try {
            for (TreeAnswer.FieldCheck check : rule.checks()) {
                checks.add(check.check(new Sibling(BotConstants.input(constant, check.field()))));
            }
        } catch (IllegalArgumentException unmade) {
            return Optional.empty();
        }
        return Optional.of(checks.size() == 1 ? checks.getFirst() : Condition.all(checks.toArray(Condition[]::new)));
    }

    /**
     * {@code screen} with {@code rule}'s input enabled {@code when}, and the rule in its notes. An input that has a
     * {@code .when(…)} already keeps it, the author's or an earlier run's, and gets the note only.
     */
    private static MapScreen ruled(MapScreen screen, TreeAnswer.InputRule rule, BooleanSupplier when) {
        MapScreen now = withNote(screen, rule.field() + ": " + rule.note());
        return now.input(rule.field()).filter(i -> i.when() == null)
                .map(i -> now.withInput(rule.field(), i.when(when))).orElse(now);
    }

    /** A lazy reference to a screen's input, equal to another naming the same one: what a rule's check names. */
    private record Sibling(Button input) implements Supplier<Button> {
        @Override
        public Button get() {
            return input;
        }
    }
}
