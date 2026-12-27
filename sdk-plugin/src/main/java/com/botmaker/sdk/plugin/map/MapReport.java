// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.internal.screens.MapLaws;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.RestTime;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.assist.FxCall;
import com.botmaker.sdk.plugin.assist.MapAudit;
import com.botmaker.sdk.plugin.assist.MapAudit.Audit;
import com.botmaker.sdk.plugin.assist.MapAudit.Spot;
import com.botmaker.sdk.plugin.assist.MapAudit.Where;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.assist.ScreenLive;
import com.botmaker.sdk.plugin.assist.ScreenShots;
import com.botmaker.sdk.plugin.assist.ServesProposal;
import com.botmaker.sdk.plugin.assist.ShapeSaves;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.pictures.ConditionWords;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.InputShape;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.GroupShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenLook;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.MapShape.WayIn;
import com.botmaker.sdk.plugin.pictures.PartLooks;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.plugin.pictures.ShapeChecks;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.pictures.TreeExprs;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * read_map: the map as 🗺 Screens shows it, for the assistant, which cannot see the user's window (the user's call,
 * 2026-10-15): the same cards and rows the window draws, in text, then what the map cannot do. {@code show} adds the
 * drawing itself, made off screen the way the window makes it.
 */
public final class MapReport {

    record Ask(@Describe(value = "a screen, as the map names it: only it, with every input; left out, the whole map",
                       optional = true) String screen,
               @Describe(value = "true adds a picture of the map as 🗺 Screens draws it", optional = true)
               Boolean show,
               @Describe(value = "true, with screen: which of its marks and inputs the game shows now, and what its "
                       + "readouts read", optional = true) Boolean live) {
    }

    public static final List<AssistantTool<?>> TOOLS = List.of(
            AssistantTool.named("read_map")
                    .describedAs("The bot's Screens in text: each under the one it opens from, its stage, marker, way "
                            + "back and shot, what each input does, its marks and actions; then what the map cannot "
                            + "do (a screen no way reaches, an input never seen, a picture with no file or off its "
                            + "place or shot). show adds the drawing; live, with screen, what the game shows of it")
                    .takes(Ask.class).handledBy(MapReport::read));

    private MapReport() {}

    static AgentReply read(Ask ask, AgentContext context) {
        StudioServices services = context.services();
        record Read(ScreenGraph graph, MapRules rules, String only, Map<String, String> stages, List<String> checks,
                    List<String> plan, List<String> grouped, List<String> trees, List<String> picturesOnly,
                    List<String> proposed, String next) {}
        Optional<String> live = Journal.liveAt(services.projectDir());
        String asked = ask.screen() == null || ask.screen().isBlank() ? null : ask.screen().strip();
        Path resources = services.resourcesDir();
        Predicate<String> file = id -> resources != null && Files.isRegularFile(TemplateLibrary.fileForName(resources,
                id));
        Read read = FxCall.call(() -> {
            ScreenGraph map = ScreenDesk.read(services);
            // Its way back of no input presses the usual close button: without it the screen may be a trap.
            Set<String> names = Set.copyOf(ScreenEdits.pictures(services));
            ScreenGraph graph = names.contains(ScreenGraph.CLOSE)
                    ? map.withClose(Button.of(ScreenEdits.picture(services, ScreenGraph.CLOSE))) : map;
            String one = asked == null ? null : graph.screens().keySet().stream()
                    .filter(c -> c.equalsIgnoreCase(asked) || graph.shown(c).equalsIgnoreCase(asked))
                    .findFirst().orElse(null);
            // The checks that read the bot's Java as written evaluate its parts: on the FX thread, as the host's are.
            MapShape shape = ScreenMapRead.shape(services);
            MapRules rules = MapRules.of(shape, names.contains(ScreenGraph.CLOSE));
            List<String> checks = new ArrayList<>(problems(rules, names::contains, file, one));
            checks.addAll(places(rules, one));
            // An app's tree survives a density change; its pictures do not. Any emulator gives a tree, a game's an
            // empty one, so the app is one whose map already finds something by an element.
            List<String> picturesOnly = usesTree(rules) ? MapAudit.picturesOnly(rules, one) : List.of();
            return new Read(graph, rules, one, ScreenDesk.stages(graph), checks, MapAudit.planWarnings(services, graph),
                    MapAudit.groupClashes(shape, one), MapAudit.treeFinders(shape, one), picturesOnly,
                    ServesProposal.open(services.projectDir(), shape, services.pluginValues()), next(rules, live));
        });
        if (read.graph().screens().isEmpty()) return AgentReply.text("The bot has no Screens yet.");
        String only = read.only();
        if (asked != null && only == null) {
            return AgentReply.refused("No screen of the map is called " + ask.screen() + ".");
        }
        if (Boolean.TRUE.equals(ask.live()) && only == null) {
            return AgentReply.refused("live needs a screen: name one in screen.");
        }
        Predicate<String> shot = c -> ScreenShots.has(resources, read.rules().map(), c);
        Map<String, FrameCut> cuts = MapAudit.cuts(services);
        double confidence = FxCall.call(() -> MapAudit.confidence(services));
        Map<String, Audit> audits = new HashMap<>();
        for (String c : read.graph().screens().keySet()) {
            if (only != null && !only.equals(c)) continue;
            MapAudit.of(resources, confidence, cuts, c, read.graph().screens().get(c)).ifPresent(a -> audits.put(c, a));
        }
        List<String> problems = new ArrayList<>(read.checks());
        problems.addAll(misfits(read.graph(), audits, only));
        problems.addAll(windows(read.graph(), MapAudit.overOpeners(resources, confidence, cuts, read.graph(), only)));
        problems.addAll(read.grouped());
        problems.addAll(MapAudit.clashes(resources, confidence, cuts, read.graph(), only));
        // A shot taken while the game showed another size than the bot's is no frame a run sees.
        Optional<Size> bot = FxCall.call(() -> ScreenSize.read(services));
        String one = only;
        bot.ifPresent(size -> problems.addAll(ScreenShots.offSize(resources, read.rules().map(), one, size)));
        problems.addAll(read.trees());
        problems.addAll(read.picturesOnly());
        // The goals and plans are the whole bot's: said with the whole map, never with one screen.
        if (only == null) {
            problems.addAll(read.plan());
            problems.addAll(read.proposed());
        }
        // Kept for Studio's next start, which matches only the shots and pictures changed since.
        MapAudit.keep(resources);
        String map = text(read.rules(), read.stages(), shot, problems, only, read.next());
        // The game's frame now, by the map's own finders: asked, never on every read.
        AgentReply said = AgentReply.text(Boolean.TRUE.equals(ask.live())
                ? map + "\n" + String.join("\n", ScreenLive.of(context, read.graph(), only)) : map);
        if (!Boolean.TRUE.equals(ask.show())) return said;
        BufferedImage drawn = FxCall.call(() -> MapDrawing.of(services, read.graph(), read.stages()));
        return said.and(AgentReply.image(drawn));
    }

    /**
     * Whether any screen of the map {@code rules} read is told by an element, or finds a button or a readout by one:
     * the bot's app has a tree worth reading. A picture-only game on an emulator has none, and its pictures are kept
     * at the density they were cut at.
     */
    static boolean usesTree(MapRules rules) {
        return rules.map().screens().values().stream()
                .anyMatch(screen -> ShapeChecks.usesElements(screen, rules.markers(screen.constant())));
    }

    /**
     * The screen exploring works on next, in words ({@link MapRules#nextWorkSaid}), from {@code live}, the screen a
     * live run stands on ({@link Journal#liveAt}), read off the bot's Java as written.
     */
    static String next(MapRules rules, Optional<String> live) {
        return rules.nextWorkSaid(live);
    }

    /**
     * The map in text: the tree from its first screen, then the overlays that open by themselves and screens off the
     * tree, then what it cannot do, none here. {@code only} narrows it to one screen; {@code shot} says whether a
     * screen has its shot.
     */
    static String text(MapRules rules, Map<String, String> stages, Predicate<String> shot, String only) {
        return text(rules, stages, shot, List.of(), only, rules.nextWorkSaid(Optional.empty()));
    }

    /**
     * {@link #text}, with {@code problems}, what the map cannot do ({@link #problems}, {@link #places}, {@link
     * #misfits}, the clashes), the whole map's naming {@code next}, the screen to explore next in words ({@link #next}).
     * Read off the bot's Java as written ({@code rules}).
     */
    static String text(MapRules rules, Map<String, String> stages, Predicate<String> shot, List<String> problems,
                       String only, String next) {
        MapShape map = rules.map();
        StringBuilder out = new StringBuilder();
        Set<String> written = new LinkedHashSet<>();
        if (only != null) {
            screen(out, rules, stages, shot, only, "");
            // Its groups' parts, which its own lines leave out.
            for (String g : map.screen(only).map(ScreenShape::groups).orElse(List.of())) {
                if (map.groups().containsKey(g)) group(out, rules, g);
            }
        } else {
            List<Card> cards = ScreenCards.cards(rules, stages);
            long overlays = map.screens().values().stream().filter(ScreenShape::overlay).count();
            out.append("The map: ").append(cards.size()).append(" screens").append(overlays > 0 ? ", " + overlays
                    + " overlay" + (overlays > 1 ? "s" : "") : "").append(".\n");
            if (!next.isEmpty()) out.append(next).append('\n');
            rules.root().ifPresent(r -> tree(out, rules, stages, shot, r, "", written));
            List<String> alone = map.screens().keySet().stream().filter(rules.laws()::onlyByItself).toList();
            if (!alone.isEmpty()) {
                out.append("\nOverlays that open by themselves:\n");
                for (String c : alone) {
                    screen(out, rules, stages, shot, c, "");
                    written.add(c);
                }
            }
            List<String> off = map.screens().keySet().stream().filter(c -> !written.contains(c)).toList();
            if (!off.isEmpty()) {
                out.append("\nOff the tree (no screen opens them):\n");
                for (String c : off) screen(out, rules, stages, shot, c, "");
            }
            if (!map.groups().isEmpty()) {
                out.append("\nGroups (what many screens show alike):\n");
                for (String g : map.groups().keySet()) group(out, rules, g);
            }
        }
        out.append(problems.isEmpty() ? "\nNothing the map cannot do.\n" : "\nWhat the map cannot do:\n");
        for (String problem : problems) out.append("- ").append(problem).append('\n');
        return out.toString().stripTrailing();
    }

    private static void tree(StringBuilder out, MapRules rules, Map<String, String> stages, Predicate<String> shot,
                             String constant, String indent, Set<String> written) {
        if (!written.add(constant)) return;
        screen(out, rules, stages, shot, constant, indent);
        for (String child : rules.children(constant)) tree(out, rules, stages, shot, child, indent + "    ", written);
    }

    /** One screen: its card, its marker, way back and shot, how it is reached, then a line per input. */
    private static void screen(StringBuilder out, MapRules rules, Map<String, String> stages,
                               Predicate<String> shot, String constant, String indent) {
        MapShape map = rules.map();
        ScreenShape screen = map.screen(constant).orElseThrow();
        Card card = ScreenCards.card(rules, constant, stages.getOrDefault(constant, ""));
        // Its own inputs with a value here, for the words only a part's value says yet: each evaluated alone.
        Map<String, Input> inputs = new LinkedHashMap<>();
        screen.own().forEach((field, part) -> {
            if (part.is(Input.class)) SdkExprs.value(part.as(Input.class)).ifPresent(input -> inputs.put(field, input));
        });
        // The card's pills, in the card's words.
        out.append(indent).append(card.name()).append(" [").append(constant).append("] ")
                .append(String.join(", ", ScreenCards.pills(card).stream().map(ScreenCards.Pill::text).toList()))
                .append('\n');
        // What tells it: its setup's lists and its parts that mark, merged as a run reads them.
        Markers told = rules.markers(constant);
        out.append(indent).append("  ").append(markers(told))
                .append(told.texts().isEmpty() ? "" : " · reads " + String.join(" + ",
                        told.texts().stream().map(Caption::said).toList()))
                .append(" · back ").append(back(rules, constant))
                .append(rules.backLandsOn(constant).map(to -> " → " + map.shown(to)).orElse(""))
                .append(" · shot ").append(shot.test(constant) ? "yes" : "none").append('\n');
        // The tree's way in, then every other: a first screen has no tree's way in and may have others.
        List<String> ins = new ArrayList<>();
        if (screen.start()) ins.add("the game opens on it");
        rules.tabParent(constant).ifPresent(p -> ins.add("a tab of " + map.shown(p) + ", told by its tab picked"
                + (ShapeChecks.tabTold(map, constant) ? ""
                : ": its button has no Selected look yet, so nothing tells it")));
        List<String> next = rules.results(constant);
        if (!next.isEmpty()) {
            ins.add(String.join(" or ", next.stream().map(map::shown).toList()) + " follows it on its own, given "
                    + rules.loadMs(constant) / 1000 + " s to show");
        }
        Optional<WayIn> from = screen.from();
        from.filter(way -> way.onItsOwn() || way.input().isPresent())
                .ifPresent(way -> ins.add("in " + wayIn(map, way, rules.parent(constant))));
        screen.ways().stream().skip(from.isPresent() ? 1 : 0)
                .forEach(way -> ins.add("also " + wayIn(map, way, rules.onScreen(way))));
        screen.said(SetupExprs.TAKES)
                .ifPresent(t -> ins.add("shows within " + t.toMillis() / 1000.0 + " s of its way in"));
        if (!ins.isEmpty()) out.append(indent).append("  ").append(String.join("; ", ins)).append('\n');
        List<String> has = screen.groups().stream().filter(map.groups()::containsKey).toList();
        if (!has.isEmpty()) {
            out.append(indent).append("  has ").append(String.join(", ", has.stream()
                            .map(g -> map.groups().get(g).shown() + " [" + g + "]").toList()))
                    .append(screen.selected().map(at -> ", selected " + at.part().field()).orElse(""))
                    .append('\n');
        }
        Optional<NeedsYou> needsYou = screen.said(SetupExprs.NEEDS_YOU);
        if (needsYou.isPresent()) {
            out.append(indent).append("  needs you ").append(needsYou.get().id()).append(": \"")
                    .append(screen.said(SetupExprs.SAYS)
                            .orElseGet(() -> Setup.named(constant).needsYou(needsYou.get()).waitWords())).append('"')
                    .append(screen.said(SetupExprs.SHOWS).map(shows -> ", showing " + ElementMatch.named(shows))
                            .orElse("")).append('\n');
        }
        screen.said(SetupExprs.RESENDS).ifPresent(resend -> out.append(indent).append("  resends ")
                .append(screen.resends().map(at -> at.part().field()).orElse(resend.input().label()))
                .append(" after ").append(resend.after().toSeconds()).append(" s unanswered, at most ")
                .append(resend.times()).append(resend.times() == 1 ? " time" : " times").append('\n'));
        screen.said(SetupExprs.REFUSES).ifPresent(refusal -> out.append(indent).append("  ends the run")
                .append(screen.said(SetupExprs.RESTS).map(rests -> " and rests its account " + RestTime.words(rests))
                        .orElse(""))
                .append(": ").append(refusal.displayName()).append('\n'));
        if (screen.forcedUpdate()) {
            out.append(indent).append("  the game's forced update: ends the run, the game updated when it follows the"
                    + " latest\n");
        }
        for (ScreenLook look : screen.looks()) {
            String when = ConditionWords.of(look.when());
            out.append(indent).append("  look ").append(look.name()).append(": ")
                    .append(markers(look.markers(), look.absent()))
                    .append(when.isEmpty() ? "" : ", while " + when).append('\n');
        }
        for (Row row : ScreenCards.rows(rules, constant)) {
            // Its status for exploring, as the run and the window read it (linked, stays, not_pressed, failed, untried).
            out.append(indent).append("  - ").append(row.label()).append(" [")
                    .append(rules.status(constant, row.field()).id()).append("]: ").append(row.result());
            // Its verdict for a run exploring alone; a never is said in its result already, a read-only one needs none.
            // Free and spends said here; never is the row's own word, and none is listed in the problems.
            rules.part(constant, row.key()).flatMap(InputShape::pressWords)
                    .ifPresent(words -> out.append(" · ").append(words));
            if (!row.kind().isEmpty()) out.append(" (").append(row.kind()).append(')');
            if (!row.traits().isEmpty()) out.append(" {").append(row.traits()).append('}');
            Input input = inputs.get(row.field());
            if (input instanceof Button b && b.isBeside()) out.append(" ").append(b.label());
            if (input instanceof Button b && b.place() != null) out.append(" ").append(b.place().label());
            if (!row.look().isEmpty()) out.append(" [look ").append(row.look()).append(']');
            if (!row.when().isEmpty()) out.append(" while ").append(row.when());
            if (row.looks().size() > 1) {
                out.append("; looks ").append(String.join(", ", row.looks().stream().map(l -> l.state().id() + " "
                        + l.picture() + (l.leads().isEmpty() ? "" : " → " + l.leads())).toList()));
            }
            out.append('\n');
        }
        // A shaped readout is said as the JSON save_element takes, its rows the user's and never a clue.
        screen.own().forEach((field, part) -> {
            if (!part.is(Readout.class)) return;
            SdkExprs.value(part.as(Readout.class)).ifPresent(readout -> out.append(indent).append("  reads ")
                    .append(field).append(": ").append(readout.isShaped() ? "rows " + ShapeSaves.json(readout)
                            : readout.label() + " in " + (readout.area() == null ? "nowhere" : readout.area().said()))
                    .append('\n'));
        });
        for (String line : ScreenDetail.lines(screen.own(), inputs)) {
            out.append(indent).append("  ").append(line).append('\n');
        }
        screen.own().forEach((field, part) -> {
            if (part.is(Tree.class)) TreeExprs.read(part).ifPresent(tree -> nodes(out, indent + "  ", inputs, field, tree));
        });
        for (String what : screen.said(SetupExprs.OWES).orElse(List.of())) {
            out.append(indent).append("  owes: ").append(what).append('\n');
        }
        // The bot's words, a stranger's in a gallery bot: said as data, as read_notes says them.
        screen.notes().ifPresent(notes -> {
            for (String line : notes.strip().split("\n")) out.append(indent).append("  | ").append(line).append('\n');
        });
    }

    /** The way back a walk takes from {@code constant}, by its input's field; the default when it names none. */
    private static String back(MapRules rules, String constant) {
        MapLaws.Edge<Expr<?>, WayIn> back = rules.laws().back(constant, null);
        if (back.via().isEmpty()) return "the default (the usual close button)";
        return back.input().map(PartKey::toString).orElseGet(() -> SdkExprs.value(back.via().get())
                .filter(Input.class::isInstance).map(input -> ((Input) input).label()).orElse("?"));
    }

    /**
     * One group: its name, the screens that show it and its way back, then a line per part, each input with what it
     * does from the first of those screens.
     */
    private static void group(StringBuilder out, MapRules rules, String constant) {
        MapShape map = rules.map();
        GroupShape group = map.groups().get(constant);
        List<String> on = map.showing(constant);
        out.append(group.shown()).append(" [").append(constant).append("] on ")
                .append(on.isEmpty() ? "no screen" : String.join(", ", on.stream().map(map::shown).toList()))
                .append(group.back().map(field -> " · back " + field)
                        .or(() -> group.setup().filter(s -> s.has(SetupExprs.GROUP_BACK)).map(s -> " · back ?"))
                        .orElse(""))
                .append('\n');
        group.parts().forEach((field, part) -> {
            if (!part.is(Input.class)) return;
            PartKey.OfGroup key = PartKey.of(constant, field);
            // What it does from a screen where it is not the selected tab, which opens nothing there.
            String result = on.stream().filter(c -> !rules.selects(c, key)).findFirst()
                    .or(() -> on.stream().findFirst()).map(c -> {
                        List<String> to = rules.leads(c, key).stream().map(lead -> map.shown(lead.to()))
                                .distinct().toList();
                        return !to.isEmpty() ? "→ " + String.join(" / ", to) : rules.isBack(c, key) ? "way back" : "";
                    }).orElse("");
            out.append("  - ").append(field).append(result.isEmpty() ? "" : ": " + result).append('\n');
        });
        group.parts().forEach((field, part) -> {
            if (part.is(Mark.class)) out.append("  - ").append(field).append(" (mark)\n");
        });
        group.parts().forEach((field, part) -> {
            if (!part.is(Readout.class)) return;
            SdkExprs.value(part.as(Readout.class)).ifPresent(readout -> out.append("  reads ").append(field)
                    .append(": ").append(readout.label()).append('\n'));
        });
        group.notes().ifPresent(notes -> {
            for (String line : notes.strip().split("\n")) out.append("  | ").append(line).append('\n');
        });
    }

    /**
     * A tree's nodes as a list indented by its unlock lines, each under its first parent: where it sits from the nodes
     * it is placed by, its other parents, and its looks ({@code inputs}' buttons on its nodes).
     */
    private static void nodes(StringBuilder out, String indent, Map<String, Input> inputs, String field, Tree tree) {
        out.append(indent).append(field).append(" nodes:\n");
        Map<String, Button> buttons = new LinkedHashMap<>();
        for (Input input : inputs.values()) {
            if (input instanceof Button button && button.picture() != null && tree.has(button.picture())) {
                buttons.putIfAbsent(button.picture().id(), button);
            }
        }
        Set<String> written = new HashSet<>();
        for (Node node : tree.nodes()) {
            if (node.picture() != null && node.after().stream().noneMatch(tree::has)) {
                node(out, indent + "  ", tree, buttons, node, written);
            }
        }
        // A node whose lines only loop back is listed at the top.
        for (Node node : tree.nodes()) if (node.picture() != null) node(out, indent + "  ", tree, buttons, node, written);
    }

    private static void node(StringBuilder out, String indent, Tree tree, Map<String, Button> buttons, Node node,
                             Set<String> written) {
        String id = node.picture().id();
        if (!written.add(id)) return;
        List<String> parts = new ArrayList<>();
        if (node.after().size() > 1) {
            parts.add("after " + String.join(" + ", node.after().stream().map(ImageTemplate::id).toList()));
        }
        for (Beside b : node.beside()) {
            if (b.other() != null) parts.add("from " + b.other().id() + " (" + b.across() + ", " + b.down() + ")");
        }
        Button button = buttons.get(id);
        if (button != null) for (Look look : button.looks()) parts.add(look.state().id() + " " + look.picture().id());
        out.append(indent).append(id).append(parts.isEmpty() ? "" : ": " + String.join("; ", parts)).append('\n');
        for (Node child : tree.nodes()) {
            if (child.picture() != null && !child.after().isEmpty() && child.after().getFirst().id().equals(id)) {
                node(out, indent + "  ", tree, buttons, child, written);
            }
        }
    }

    /** What tells a screen or a look: {@code markers shop_title + shop_tab, not close_x}, or {@code marker none}. */
    static String markers(List<ImageTemplate> markers, List<ImageTemplate> absent) {
        return markers(markers, absent, List.of());
    }

    /**
     * {@code set} as {@link #markers(List, List, List)} says it, a group any of whose looks marks written {@code a|b}
     * and words read or elements absent after {@code not}.
     */
    static String markers(Markers set) {
        List<String> told = new ArrayList<>(set.shown().stream().map(ImageTemplate::id).toList());
        set.either().forEach(group -> told.add(String.join("|", group.stream().map(ImageTemplate::id).toList())));
        set.elements().forEach(element -> told.add("element " + element.shown()));
        if (told.isEmpty()) return set.texts().isEmpty() ? "marker none" : "marker words";
        List<String> not = new ArrayList<>(set.absent().stream().map(ImageTemplate::id).toList());
        set.absentTexts().forEach(words -> not.add("\"" + words.said() + "\""));
        set.absentElements().forEach(element -> not.add("element " + element.shown()));
        return (told.size() == 1 ? "marker " : "markers ") + String.join(" + ", told)
                + (not.isEmpty() ? "" : ", not " + String.join(", ", not));
    }

    /** {@link #markers(List, List)}, with the app's elements that tell it too: {@code marker element "Battery"}. */
    static String markers(List<ImageTemplate> markers, List<ImageTemplate> absent, List<Element> elements) {
        if (markers.isEmpty() && elements.isEmpty()) return "marker none";
        List<String> told = new ArrayList<>(markers.stream().map(ImageTemplate::id).toList());
        elements.forEach(element -> told.add("element " + element.shown()));
        String shown = String.join(" + ", told);
        return (told.size() == 1 ? "marker " : "markers ") + shown
                + (absent.isEmpty() ? "" : ", not " + String.join(", ", absent.stream().map(ImageTemplate::id).toList()));
    }

    /**
     * A way into {@code constant}, after {@code from} that it leaves: a group's part leaves every screen showing the
     * group, which the group's own line lists, so it is named by its group rather than by one of them.
     */
    private static String wayIn(MapShape map, WayIn way, Optional<String> from) {
        Optional<PartKey> group = way.via().filter(at -> at.screen().isEmpty()).map(InputAt::part)
                .filter(part -> part.group().isPresent());
        if (group.isPresent()) {
            String g = group.get().group().orElseThrow();
            return way(way, Optional.ofNullable(map.groups().get(g)).map(GroupShape::shown).orElse(g) + "'s "
                    + group.get().field());
        }
        return (way.onItsOwn() ? "after " : "from ") + from.map(map::shown).orElse("?") + " " + way(way);
    }

    private static String way(WayIn way) {
        return way(way, way.via().map(at -> at.part().field()).orElseGet(() -> way.input()
                .flatMap(SdkExprs::value).map(Input::label).orElse("?")));
    }

    /** {@code way}, pressing {@code via}, with what else it needs. */
    private static String way(WayIn way, String via) {
        if (way.onItsOwn()) {
            String when = ConditionWords.of(way.when());
            return "on its own" + (when.isEmpty() ? "" : " (while " + when + ")");
        }
        List<String> needs = new ArrayList<>();
        way.pick().ifPresent(pick -> needs.add(pick.label()));
        way.looks().ifPresent(state -> needs.add(state.id()));
        String when = ConditionWords.of(way.when());
        if (!when.isEmpty()) needs.add("while " + when);
        return "by " + via + (needs.isEmpty() ? "" : " (" + String.join(", ", needs) + ")");
    }

    /**
     * What the map cannot do, one line each, read off the bot's Java as written ({@code rules}): a screen no way
     * reaches, a way in through a way back, a trap, an overlay with no way out or with a backTo, an input with no
     * verdict, one that comes and goes unseen with no method saying when, a tree's node no offset places, a picture
     * inline or with no file ({@code named} says whether a picture is one of the bot's constants, {@code file} whether
     * it has a file), two screens their markers cannot tell apart.
     */
    static List<String> problems(MapRules rules, Predicate<String> named, Predicate<String> file, String only) {
        List<String> problems = new ArrayList<>();
        MapShape map = rules.map();
        Optional<String> root = rules.root();
        List<InputAt> unjudged = rules.untagged();
        Set<String> reached = root.map(r -> rules.costsFrom(r).keySet()).orElse(Set.of());
        Optional<String> home = rules.home();
        Set<String> traps = Set.copyOf(rules.traps());
        for (ScreenShape screen : map.screens().values()) {
            String c = screen.constant();
            if (only != null && !only.equals(c)) continue;
            String name = screen.shown();
            if (!screen.overlay() && root.isPresent() && !reached.contains(c)) {
                problems.add(name + ": no way from " + map.shown(root.get()) + " reaches it, so a run cannot go "
                        + "there.");
            }
            for (InputAt via : rules.backWaysInto(c)) {
                problems.add(name + ": its way in " + said(via) + " is a way back, which opens nothing: say back_to "
                        + name + " on the screen it closes.");
            }
            if (traps.contains(c) && home.isPresent()) {
                problems.add(name + ": no way leads back to " + map.shown(home.get()) + " from it, so a run that "
                        + "goes there is stuck: map its way back.");
            }
            // A walk closes an overlay by its way out, else the usual close button, and stops where neither shows
            // (Logging in, a loading popup, 2026-11-09). A key or the bot's own code is never pressed to close one.
            if (screen.overlay() && rules.laws().back(c, null).via()
                    .filter(via -> !(via.is(Hotkey.class) || via.is(Custom.class))).isEmpty()) {
                problems.add(name + ": an overlay with no way out mapped, so a walk that meets it stops unless the "
                        + "usual close button shows: map its close button, or set_kind screen when it goes by itself.");
            }
            if (screen.overlay() && screen.backTo().isPresent()) {
                problems.add(name + ": an overlay with a backTo: closed, it shows what it covered, so the backTo says "
                        + "nothing. Clear it: edit_map back_to with no to.");
            }
            // A group's unjudged input is said on each screen showing it, by its group's name.
            List<String> untagged = unjudged.stream()
                    .filter(at -> at.screen().map(c::equals).orElseGet(() -> rules.shows(c, at.part())))
                    .map(at -> at.screen().isPresent() ? at.part().field() : said(at)).toList();
            if (!untagged.isEmpty()) {
                problems.add(name + ": " + String.join(", ", untagged) + (untagged.size() == 1 ? " has" : " have")
                        + " no verdict, so a run exploring alone will not press " + (untagged.size() == 1 ? "it" : "them")
                        + ": set_verdict free, spends:<fact> or never:<why>.");
            }
            for (String field : rules.unseen(c)) {
                // Its method says when to look.
                if (rules.part(c, PartKey.own(field)).flatMap(part -> InputShape.of(part).when()).isPresent()) continue;
                problems.add(name + ": " + field + " comes and goes and was never seen, and no method says "
                        + "when it is there (a crop_pictures box's when).");
            }
            screen.own().forEach((field, part) -> {
                if (!part.is(Tree.class)) return;
                Optional<Tree> tree = TreeExprs.read(part);
                List<String> unplaced = tree.map(Tree::unplaced).orElse(List.of());
                if (unplaced.isEmpty()) return;
                problems.add(name + ": " + field + "'s " + String.join(", ", unplaced) + (unplaced.size() == 1
                        ? " has" : " have") + " no offsets joining " + (unplaced.size() == 1 ? "it" : "them") + " to "
                        + tree.get().members().getFirst().id() + ", so a run cannot bring " + (unplaced.size() == 1
                        ? "it" : "them") + " into view: survey_area with axes BOTH places every button of it.");
            });
            // An element's shot is only drawn on 🗺 Screens: it lives beside Elements, never in Pictures.
            Set<String> told = new HashSet<>();
            screen.own().values().stream().filter(part -> part.is(Button.class)
                            && PartLooks.finder(part).orElse(null) instanceof Finder.Query)
                    .forEach(part -> MapShape.pictures(part).forEach(p -> MapShape.id(p).ifPresent(told::add)));
            for (String id : screen.pictures()) {
                if (!told.add(id)) continue;
                if (!named.test(id)) {
                    problems.add(name + ": the picture " + id + " is written inline in Screens.java, not as one of "
                            + "the bot's Pictures.");
                }
                if (!file.test(id)) problems.add(name + ": the picture " + id + " has no file.");
            }
        }
        problems.addAll(rules.markerProblems(only));
        return problems;
    }

    /**
     * The pages that may be windows, {@code over} naming each one's opener ({@link MapAudit#overOpeners}), one line
     * each, then that the list is not the whole of them.
     */
    static List<String> windows(ScreenGraph graph, Map<String, String> over) {
        List<String> lines = new ArrayList<>();
        over.forEach((c, opener) -> lines.add(graph.shown(c) + ": its shot still shows " + graph.shown(opener)
                + "'s markers, so it looks like a window over " + graph.shown(opener) + ": make it one? edit_map "
                + "set_kind overlay."));
        if (!lines.isEmpty()) {
            lines.add("Only windows with their page in view behind them are found so: one that blurs or covers it is "
                    + "not listed.");
        }
        return lines;
    }

    /** {@code at} as the bot names it, {@code BACK.close}: its screen's or its group's constant, then its field. */
    private static String said(InputAt at) {
        return at.screen().or(() -> at.part().group()).orElse("?") + "." + at.part().field();
    }

    /**
     * Each area's places no part of its screen is found by ({@link ShapeChecks#unusedPlaces}), one line each, read off
     * the bot's Java with or without a shot.
     */
    static List<String> places(MapRules rules, String only) {
        List<String> lines = new ArrayList<>();
        for (ScreenShape screen : rules.map().screens().values()) {
            if (only != null && !only.equals(screen.constant())) continue;
            String name = screen.shown();
            ShapeChecks.unusedPlaces(screen).forEach((area, places) -> lines.add(name + ": " + area
                    + " places " + places.stream().map(p -> p.element() != null ? "element " + p.element().shown()
                    : "picture " + p.picture().id()).collect(Collectors.joining(", ")) + ", which no part of " + name
                    + " is found by: remove " + (places.size() == 1 ? "it" : "them") + " from " + area + "'s places."));
        }
        return lines;
    }

    /**
     * What each screen's shot does not show as the screen says, one line each: a shot without its marker (and nothing
     * else said of it: a shot of another moment misses everything), a picture away from its place, one not on it.
     * A picture that comes and goes, a look's or a lock missing is one note for the screen.
     */
    static List<String> misfits(ScreenGraph graph, Map<String, Audit> audits, String only) {
        List<String> lines = new ArrayList<>();
        for (String c : graph.screens().keySet()) {
            if (only != null && !only.equals(c)) continue;
            String name = graph.shown(c);
            Audit audit = audits.get(c);
            if (audit == null) continue;
            if (!audit.showsMarker()) {
                List<String> lost = audit.spots().stream().filter(s -> s.marker() && s.where() == Where.MISSING)
                        .map(Spot::picture).toList();
                List<String> there = audit.spots().stream().filter(s -> s.absent() && s.where() != Where.MISSING)
                        .map(Spot::picture).toList();
                lines.add(name + ": its shot " + (lost.isEmpty() ? "" : "does not show its marker "
                        + String.join(" + ", lost)) + (lost.isEmpty() || there.isEmpty() ? "" : " and ")
                        + (there.isEmpty() ? "" : "shows " + String.join(", ", there) + ", which " + name
                        + " never shows") + ": take the shot again while the game shows " + name + ", or cut its "
                        + "markers again.");
                continue;
            }
            List<String> noted = new ArrayList<>();
            List<String> scrolled = new ArrayList<>();
            for (Spot spot : audit.spots()) {
                // Missing is what an absent picture should be; one shown is said above.
                if (spot.absent()) continue;
                if (spot.where() == Where.ELSEWHERE) {
                    lines.add(name + ": " + spot.picture() + " sits " + offset(spot) + " from its place on its shot"
                            + (spot.marker() ? "." : ": placed again while the game shows " + name + ", it gets a "
                            + "copy of its own there."));
                } else if (spot.where() == Where.MISSING) {
                    if (spot.area() != null) scrolled.add(spot.picture());
                    else if (spot.sure()) lines.add(name + ": " + spot.picture() + " is not on its shot.");
                    else noted.add(spot.picture());
                }
            }
            if (!scrolled.isEmpty()) {
                lines.add(name + ": " + String.join(", ", scrolled) + (scrolled.size() == 1 ? " is" : " are")
                        + " scrolled out of its shot's list (a note).");
            }
            if (!noted.isEmpty()) {
                lines.add(name + ": its shot does not show " + String.join(", ", noted) + (noted.size() == 1
                        ? ", which comes and goes or is another look (a note)."
                        : ", which come and go or are other looks (a note)."));
            }
        }
        return lines;
    }

    /** {@code (+48,0)}; {@code elsewhere} for a picture with no place to be away from. */
    private static String offset(Spot spot) {
        if (spot.place() == null) return "elsewhere";
        return "(" + signed(spot.dx()) + "," + signed(spot.dy()) + ")";
    }

    private static String signed(int n) {
        return n > 0 ? "+" + n : String.valueOf(n);
    }
}
