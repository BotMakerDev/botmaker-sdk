// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Resend;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.RestTime;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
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
import com.botmaker.sdk.plugin.assist.Verdicts;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.InputShape;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.PartLooks;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.pictures.ShapeChecks;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.pictures.TreeExprs;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
        record Read(ScreenGraph graph, String only, Map<String, String> stages, List<String> checks,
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
            return new Read(graph, one, ScreenDesk.stages(graph), checks, MapAudit.planWarnings(services, graph),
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
        Predicate<String> shot = c -> ScreenShots.has(resources, read.graph(), c);
        Map<String, FrameCut> cuts = MapAudit.cuts(services);
        double confidence = FxCall.call(() -> MapAudit.confidence(services));
        Map<String, Audit> audits = new HashMap<>();
        for (String c : read.graph().screens().keySet()) {
            if (only != null && !only.equals(c)) continue;
            MapAudit.of(resources, confidence, cuts, c, read.graph().screens().get(c)).ifPresent(a -> audits.put(c, a));
        }
        List<String> problems = new ArrayList<>(read.checks());
        problems.addAll(misfits(read.graph(), audits, only));
        problems.addAll(read.grouped());
        problems.addAll(MapAudit.clashes(resources, confidence, cuts, read.graph(), only));
        // A shot taken while the game showed another size than the bot's is no frame a run sees.
        Optional<Size> bot = FxCall.call(() -> ScreenSize.read(services));
        String one = only;
        bot.ifPresent(size -> problems.addAll(ScreenShots.offSize(resources, read.graph(), one, size)));
        problems.addAll(read.trees());
        problems.addAll(read.picturesOnly());
        // The goals and plans are the whole bot's: said with the whole map, never with one screen.
        if (only == null) {
            problems.addAll(read.plan());
            problems.addAll(read.proposed());
        }
        // Kept for Studio's next start, which matches only the shots and pictures changed since.
        MapAudit.keep(resources);
        String map = text(read.graph(), read.stages(), shot, problems, only, read.next());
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
     * The map in text: the tree from its first screen, then popups and screens off the tree, then what it cannot do,
     * none here. {@code only} narrows it to one screen; {@code shot} says whether a screen has its shot.
     */
    static String text(ScreenGraph graph, Map<String, String> stages, Predicate<String> shot, String only) {
        return text(graph, stages, shot, List.of(), only, graph.nextWorkSaid(Optional.empty()));
    }

    /**
     * {@link #text}, with {@code problems}, what the map cannot do ({@link #problems}, {@link #places}, {@link
     * #misfits}, the clashes), the whole map's naming {@code next}, the screen to explore next in words ({@link #next}).
     */
    static String text(ScreenGraph graph, Map<String, String> stages, Predicate<String> shot, List<String> problems,
                       String only, String next) {
        StringBuilder out = new StringBuilder();
        Set<String> written = new LinkedHashSet<>();
        if (only != null) {
            screen(out, graph, stages, shot, only, "");
            // Its groups' parts, which its own lines leave out.
            MapScreen asked = graph.screens().get(only);
            for (String g : asked == null ? List.<String>of() : asked.groupConstants()) {
                if (graph.groups().containsKey(g)) group(out, graph, g);
            }
        } else {
            List<Card> cards = ScreenCards.cards(graph, stages);
            long popups = cards.stream().filter(Card::popup).count();
            out.append("The map: ").append(cards.size()).append(" screens").append(popups > 0 ? ", " + popups
                    + " popup" + (popups > 1 ? "s" : "") : "").append(".\n");
            if (!next.isEmpty()) out.append(next).append('\n');
            Optional<String> root = ScreenCards.root(graph);
            root.ifPresent(r -> tree(out, graph, stages, shot, r, "", written));
            List<String> popupList = graph.screens().keySet().stream()
                    .filter(c -> graph.screens().get(c).isPopup()).toList();
            if (!popupList.isEmpty()) {
                out.append("\nPopups (opened by the game itself):\n");
                for (String c : popupList) {
                    screen(out, graph, stages, shot, c, "");
                    written.add(c);
                }
            }
            List<String> off = graph.screens().keySet().stream().filter(c -> !written.contains(c)).toList();
            if (!off.isEmpty()) {
                out.append("\nOff the tree (no screen opens them):\n");
                for (String c : off) screen(out, graph, stages, shot, c, "");
            }
            if (!graph.groups().isEmpty()) {
                out.append("\nGroups (what many screens show alike):\n");
                for (String g : graph.groups().keySet()) group(out, graph, g);
            }
        }
        out.append(problems.isEmpty() ? "\nNothing the map cannot do.\n" : "\nWhat the map cannot do:\n");
        for (String problem : problems) out.append("- ").append(problem).append('\n');
        return out.toString().stripTrailing();
    }

    private static void tree(StringBuilder out, ScreenGraph graph, Map<String, String> stages, Predicate<String> shot,
                             String constant, String indent, Set<String> written) {
        if (!written.add(constant)) return;
        screen(out, graph, stages, shot, constant, indent);
        for (String child : graph.children(constant)) tree(out, graph, stages, shot, child, indent + "    ", written);
    }

    /** One screen: its card, its marker, way back and shot, how it is reached, then a line per input. */
    private static void screen(StringBuilder out, ScreenGraph graph, Map<String, String> stages,
                               Predicate<String> shot, String constant, String indent) {
        Card card = ScreenCards.card(graph, constant, stages.getOrDefault(constant, ""));
        MapScreen screen = graph.screens().get(constant);
        // The card's pills, in the card's words.
        out.append(indent).append(card.name()).append(" [").append(constant).append("] ")
                .append(String.join(", ", ScreenCards.pills(card).stream().map(ScreenCards.Pill::text).toList()))
                .append('\n');
        // What tells it: its setup's lists and its parts that mark, merged as a run reads them.
        Markers told = graph.markers(constant);
        out.append(indent).append("  ").append(markers(told))
                .append(told.texts().isEmpty() ? "" : " · reads " + String.join(" + ",
                        told.texts().stream().map(Caption::said).toList()))
                .append(" · back ").append(graph.backOf(constant).filter(b -> b.via() != null)
                        .map(ScreenGraph.Edge::label).orElse("the default (the usual close button)"))
                .append(graph.backLandsOn(constant).map(to -> " → " + graph.shown(to)).orElse(""))
                .append(" · shot ").append(shot.test(constant) ? "yes" : "none").append('\n');
        // The tree's way in, then every other: a first screen has no tree's way in and may have others.
        List<String> ins = new ArrayList<>();
        if (screen.isStart()) ins.add("the game opens on it");
        graph.panelOf(constant).filter(p -> !graph.parent(constant).equals(Optional.of(p))).ifPresent(p -> ins.add(
                "a panel of " + graph.shown(p) + ", though its way in is not an input of it"));
        graph.tabParent(constant).ifPresent(p -> ins.add("a tab of " + graph.shown(p) + ", told by its tab picked"
                + (graph.markers(constant).size() > Markers.of(screen, null).size() ? ""
                : ": its button has no Selected look yet, so nothing tells it")));
        List<String> next = graph.results(constant);
        if (!next.isEmpty()) {
            ins.add(String.join(" or ", next.stream().map(graph::shown).toList()) + " follows it on its own, given "
                    + graph.loadMs(constant) / 1000 + " s to show");
        }
        if (screen.from() != null && (screen.from().via() != null || screen.from().isOnItsOwn())) {
            ins.add("in " + wayIn(graph, constant, screen.from(), graph.parent(constant)));
        }
        screen.alsoFrom().forEach(way -> ins.add("also " + wayIn(graph, constant, way, graph.onScreen(way))));
        graph.takes(constant).ifPresent(t -> ins.add("shows within " + t.toMillis() / 1000.0 + " s of its way in"));
        if (!ins.isEmpty()) out.append(indent).append("  ").append(String.join("; ", ins)).append('\n');
        List<String> has = screen.groupConstants().stream().filter(graph.groups()::containsKey).toList();
        if (!has.isEmpty()) {
            out.append(indent).append("  has ").append(String.join(", ", has.stream()
                            .map(g -> graph.groupShown(g) + " [" + g + "]").toList()))
                    .append(Optional.ofNullable(screen.setup().selected()).flatMap(screen::keyOf)
                            .map(key -> ", selected " + key.field()).orElse(""))
                    .append('\n');
        }
        Setup setup = screen.setup();
        if (setup.needsYou() != null) {
            out.append(indent).append("  needs you ").append(setup.needsYou().id()).append(": \"")
                    .append(setup.waitWords()).append('"')
                    .append(setup.shows() == null ? "" : ", showing " + ElementMatch.named(setup.shows())).append('\n');
        }
        if (setup.resends() != null) {
            Resend resend = setup.resends();
            out.append(indent).append("  resends ")
                    .append(graph.nameOf(resend.input()).map(n -> n.field()).orElse(resend.input().label()))
                    .append(" after ").append(resend.after().toSeconds()).append(" s unanswered, at most ")
                    .append(resend.times()).append(resend.times() == 1 ? " time" : " times").append('\n');
        }
        if (setup.refuses() != null) {
            out.append(indent).append("  ends the run").append(setup.rests() == null ? ""
                    : " and rests its account " + RestTime.words(setup.rests()))
                    .append(": ").append(setup.refuses().displayName()).append('\n');
        }
        if (setup.isForcedUpdate()) {
            out.append(indent).append("  the game's forced update: ends the run, the game updated when it follows the"
                    + " latest\n");
        }
        for (ScreenVariant look : screen.variants()) {
            String when = ScreenTypes.sourceOf(look.when());
            out.append(indent).append("  look ").append(look.name()).append(": ")
                    .append(markers(look.markers(), look.absent()))
                    .append(when.isEmpty() ? "" : ", while " + when).append('\n');
        }
        for (Row row : ScreenCards.rows(graph, constant)) {
            // Its status for exploring, as the run and the window read it (linked, stays, not_pressed, failed, untried).
            out.append(indent).append("  - ").append(row.label()).append(" [")
                    .append(graph.status(constant, row.field()).id()).append("]: ").append(row.result());
            // Its verdict for a run exploring alone; a never is said in its result already, a read-only one needs none.
            // Free and spends said here; never is the row's own word, and none is listed in the problems.
            Input input = graph.input(constant, row.key()).orElseThrow();
            if (input.verdict() instanceof Verdict.Free || input.verdict() instanceof Verdict.Spends) {
                out.append(" · ").append(Verdicts.said(input));
            }
            if (!row.kind().isEmpty()) out.append(" (").append(row.kind()).append(')');
            if (!row.traits().isEmpty()) out.append(" {").append(row.traits()).append('}');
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
        screen.readouts().forEach((field, readout) -> out.append(indent).append("  reads ").append(field).append(": ")
                .append(readout.isShaped() ? "rows " + ShapeSaves.json(readout) : readout.label() + " in "
                        + (readout.area() == null ? "nowhere" : readout.area().said())).append('\n'));
        for (String line : ScreenDetail.lines(screen)) out.append(indent).append("  ").append(line).append('\n');
        screen.trees().forEach((field, tree) -> nodes(out, indent + "  ", screen, field, tree));
        for (String what : screen.owes()) out.append(indent).append("  owes: ").append(what).append('\n');
        if (screen.notes() != null) {
            // The bot's words, a stranger's in a gallery bot: said as data, as read_notes says them.
            for (String line : screen.notes().strip().split("\n")) {
                out.append(indent).append("  | ").append(line).append('\n');
            }
        }
    }

    /**
     * One group: its name, the screens that show it and its way back, then a line per part, each input with what it
     * does from the first of those screens.
     */
    private static void group(StringBuilder out, ScreenGraph graph, String constant) {
        MapGroup group = graph.groups().get(constant);
        List<String> on = graph.screens().keySet().stream()
                .filter(c -> graph.screens().get(c).groupConstants().contains(constant)).toList();
        out.append(graph.groupShown(constant)).append(" [").append(constant).append("] on ")
                .append(on.isEmpty() ? "no screen" : String.join(", ", on.stream().map(graph::shown).toList()))
                .append(group.setup().back() == null ? "" : " · back " + on.stream().findFirst()
                        .flatMap(c -> graph.screens().get(c).keyOf(group.setup().back()))
                        .map(PartKey::field).orElse("?"))
                .append('\n');
        group.inputs().keySet().forEach(field -> {
            PartKey.OfGroup key = PartKey.of(constant, field);
            // What it does from a screen where it is not the selected tab, which opens nothing there.
            String result = on.stream().filter(c -> !graph.selects(c, key)).findFirst()
                    .or(() -> on.stream().findFirst()).map(c -> {
                        List<String> to = graph.leads(c, key).stream().map(lead -> graph.shown(lead.to()))
                                .distinct().toList();
                        return !to.isEmpty() ? "→ " + String.join(" / ", to) : graph.isBack(c, key) ? "way back" : "";
                    }).orElse("");
            out.append("  - ").append(field).append(result.isEmpty() ? "" : ": " + result).append('\n');
        });
        group.marks().forEach((field, mark) -> out.append("  - ").append(field).append(" (mark)\n"));
        group.readouts().forEach((field, readout) -> out.append("  reads ").append(field).append(": ")
                .append(readout.label()).append('\n'));
        if (group.setup().notes() != null) {
            for (String line : group.setup().notes().strip().split("\n")) out.append("  | ").append(line).append('\n');
        }
    }

    /**
     * A tree's nodes as a list indented by its unlock lines, each under its first parent: where it sits from the nodes
     * it is placed by, its other parents, and its looks.
     */
    private static void nodes(StringBuilder out, String indent, MapScreen screen, String field, Tree tree) {
        out.append(indent).append(field).append(" nodes:\n");
        Map<String, Button> buttons = screen.nodeButtons(tree);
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
     * How a way in reads: by its input's field, and the copy, the look and the method it needs: {@code by shop (badge,
     * while F::on)}; {@code on its own} for one with no input.
     */
    /**
     * A way into {@code constant}, after {@code from} that it leaves: a group's part leaves every screen showing the
     * group, which the group's own line lists, so it is named by its group rather than by one of them.
     */
    private static String wayIn(ScreenGraph graph, String constant, Way way, Optional<String> from) {
        Optional<PartKey.OfGroup> group = way.isOnItsOwn() ? Optional.empty() : graph.groupKey(way.via());
        if (group.isPresent()) {
            return way(graph, way, graph.groupShown(group.get().constant()) + "'s " + group.get().field());
        }
        return (way.isOnItsOwn() ? "after " : "from ") + from.map(graph::shown).orElse("?") + " " + way(graph, way);
    }

    private static String way(ScreenGraph graph, Way way) {
        return way(graph, way, graph.nameOf(way.via()).map(n -> n.field())
                .orElse(way.via() == null ? "?" : way.via().label()));
    }

    /** {@code way}, pressing {@code via}, with what else it needs. */
    private static String way(ScreenGraph graph, Way way, String via) {
        if (way.isOnItsOwn()) {
            String when = ScreenTypes.sourceOf(way.when());
            return "on its own" + (when.isEmpty() ? "" : " (while " + when + ")");
        }
        List<String> needs = new ArrayList<>();
        if (way.pick() != null) needs.add(way.pick().label());
        if (way.state() != null) needs.add(way.state().id());
        String when = ScreenTypes.sourceOf(way.when());
        if (!when.isEmpty()) needs.add("while " + when);
        return "by " + via + (needs.isEmpty() ? "" : " (" + String.join(", ", needs) + ")");
    }

    /**
     * What the map cannot do, one line each, read off the bot's Java as written ({@code rules}): a screen no way
     * reaches, a way in through a way back, a trap, a popup with no way out, an input with no verdict, one that comes
     * and goes unseen with no method saying when, a tree's node no offset places, a picture inline or with no file
     * ({@code named} says whether a picture is one of the bot's constants, {@code file} whether it has a file), two
     * screens their markers cannot tell apart.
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
            if (!screen.popup() && root.isPresent() && !reached.contains(c)) {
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
            // A walk closes a popup by its way out, else the usual close button, and stops where neither shows
            // (Logging in, a loading popup, 2026-11-09). A key or the bot's own code is never pressed to close one.
            if (screen.popup() && rules.laws().back(c, null).via()
                    .filter(via -> !(via.is(Hotkey.class) || via.is(Custom.class))).isEmpty()) {
                problems.add(name + ": a popup with no way out mapped, so a walk that meets it stops unless the usual "
                        + "close button shows: map its close button, or set_kind screen when it goes by itself.");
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
                        ? "it" : "them") + " into view: link them, then try_input scroll over a node.");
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
