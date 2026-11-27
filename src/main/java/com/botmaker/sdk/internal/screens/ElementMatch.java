// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.ocr.LineMatch;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import com.botmaker.shared.web.WebTree;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Which nodes of a tree an {@link Element} finds: those of which every clue it names holds (after Maestro's
 * {@code Filters}). Words match letter for letter, whatever their case and the spaces or marks at their ends
 * ({@link LineMatch#sameText}). The tree is the app's own windows ({@link UiTree#app}); nodes come back in the tree's
 * order.
 *
 * <ul>
 *   <li>{@code id}: the node's id without its package, when the package is the node's app's or {@code android};
 *       an id naming its package ({@code com.lib:id/chip}) is the node's whole id.</li>
 *   <li>{@code holding}: of nested nodes holding the words, the row a person taps: a holder inside a tappable
 *       holder is the row's wrapper, and of the rest only the innermost, never the list and the window around
 *       them.</li>
 *   <li>{@code containing}: the node's own text or label holds the words, case, any spaces and the typographic
 *       apostrophe aside; of the node, the tappable one just around it when there is one a few levels up and no
 *       taller than a row, and of nested ones the outermost.</li>
 *   <li>{@code field} / {@code password}: a field ({@link #isField}) Android does not mark a password's / any node
 *       it marks one.</li>
 *   <li>{@code inside}: the node sits, at any depth, in a node its container finds.</li>
 *   <li>{@code below}: for each node its neighbour finds, the nearest node under it that overlaps it across; of
 *       two as near, the smaller.</li>
 *   <li>{@code after} / {@code before}: wholly under / above the first node the heading finds: a section's rows.
 *       No heading after, no node; no heading before, the section runs to the end.</li>
 *   <li>{@code having}: the node's row holds a node the part finds, its row being itself or its nearest holder that
 *       holds no other node found.</li>
 *   <li>{@code index}: the one at that place among what the rest found; none past the end.</li>
 * </ul>
 */
public final class ElementMatch {

    private ElementMatch() {}

    /** The nodes of {@code tree} that {@code element} finds, in the tree's order. */
    public static List<UiNode> matches(Element element, UiTree tree) {
        return in(tree).matches(element);
    }

    /** A matcher over {@code tree}, for several elements: the tree is walked once. */
    public static Matcher in(UiTree tree) {
        return new Matcher(tree);
    }

    /**
     * One tree's nodes and parents, and what each element found in it, by identity: an anchor several elements
     * name is matched once. Not thread-safe; one per tree read.
     */
    public static final class Matcher {
        private final List<UiNode> nodes;
        private final Map<UiNode, UiNode> parents = new IdentityHashMap<>();
        private final Map<Element, List<UiNode>> found = new IdentityHashMap<>();

        private Matcher(UiTree tree) {
            nodes = tree.all();
            for (UiNode node : nodes) {
                for (UiNode child : node.children()) parents.put(child, node);
            }
        }

        /** The tree's nodes, depth first. */
        public List<UiNode> nodes() {
            return nodes;
        }

        /** The node {@code node} sits in; null for a root. */
        public UiNode parentOf(UiNode node) {
            return parents.get(node);
        }

        /** The nodes {@code element} finds, in the tree's order. */
        public List<UiNode> matches(Element element) {
            List<UiNode> known = found.get(element);
            if (known != null) return known;
            List<UiNode> hits = new ArrayList<>();
            String wanted = element.containing() == null ? null : loose(element.containing().text());
            for (UiNode node : nodes) {
                if (owns(element, node) && (wanted == null || containsLoose(node, wanted))) hits.add(node);
            }
            if (element.holding() != null) hits = tapped(hits);
            if (element.containing() != null) hits = rows(hits);
            if (element.inside() != null) hits = inside(hits, matches(element.inside()));
            if (element.below() != null) hits = below(hits, matches(element.below()));
            if (element.after() != null) hits = after(hits, matches(element.after()));
            if (element.before() != null) hits = before(hits, matches(element.before()));
            if (element.having() != null) hits = having(hits, matches(element.having()));
            if (element.index() != null) {
                hits = element.index() < hits.size() ? List.of(hits.get(element.index())) : List.of();
            }
            List<UiNode> result = List.copyOf(hits);
            found.put(element, result);
            return result;
        }

        /**
         * Whether the clues about the node itself hold, but the words it contains: role, id, label, text, holding,
         * field. A role holds only of a website's node, whose class is its role ({@link WebTree#asUiTree}).
         */
        private static boolean owns(Element element, UiNode node) {
            return (element.role() == null || node.className().equals(WebTree.CLASS_PREFIX + element.role().id()))
                    && (element.id() == null || idMatches(element.id(), node))
                    && (element.label() == null || same(node.label(), element.label()))
                    && (element.text() == null || same(node.text(), element.text()))
                    && (element.holding() == null || holds(node, element.holding()))
                    && (!element.isField() || isField(node) && !node.has(Trait.PASSWORD))
                    && (!element.isPassword() || node.has(Trait.PASSWORD));
        }

        /** Whether {@code node}'s own text or label holds {@code wanted}, already {@link #loose}. */
        private static boolean containsLoose(UiNode node, String wanted) {
            return !wanted.isEmpty() && (!node.text().isEmpty() && loose(node.text()).contains(wanted)
                    || !node.label().isEmpty() && loose(node.label()).contains(wanted));
        }

        /**
         * Each words' node as a person taps it: the tappable node just around it, a few levels up and no taller than a
         * row, else the words themselves. A tap on a list row's words alone left Google's list where it was
         * (2026-11-14).
         */
        private List<UiNode> rows(List<UiNode> hits) {
            List<UiNode> rows = new ArrayList<>();
            Set<UiNode> kept = identitySet(List.of());
            for (UiNode hit : hits) {
                UiNode row = hit;
                UiNode at = hit;
                for (int up = 0; up < 4 && at != null; up++) {
                    if (at.has(Trait.CLICKABLE)) {
                        if (at.bounds().height <= hit.bounds().height * 4) row = at;
                        break;
                    }
                    at = parents.get(at);
                }
                if (kept.add(row)) rows.add(row);
            }
            // A node and its child that both say the words (a label and its text) are one row: the outermost.
            rows.removeIf(row -> {
                for (UiNode up = parents.get(row); up != null; up = parents.get(up)) if (kept.contains(up)) return true;
                return false;
            });
            return rows;
        }

        private static boolean holds(UiNode node, Words words) {
            for (UiNode child : node.children()) {
                if (same(child.text(), words) || holds(child, words)) return true;
            }
            return false;
        }

        /**
         * Of nested holders, the ones a person taps: a holder inside a tappable holder goes (the row's wrapper),
         * then every holder another one is inside (the list and the window around the row).
         */
        private List<UiNode> tapped(List<UiNode> hits) {
            Set<UiNode> all = identitySet(hits);
            List<UiNode> rows = hits.stream()
                    .filter(hit -> !hasAncestor(hit, all, true))
                    .toList();
            Set<UiNode> outer = identitySet(List.of());
            for (UiNode hit : rows) {
                for (UiNode up = parents.get(hit); up != null; up = parents.get(up)) outer.add(up);
            }
            return rows.stream().filter(hit -> !outer.contains(hit)).toList();
        }

        /** Whether one of {@code among} holds {@code node}, a tappable one when {@code tappable}. */
        private boolean hasAncestor(UiNode node, Set<UiNode> among, boolean tappable) {
            for (UiNode up = parents.get(node); up != null; up = parents.get(up)) {
                if (among.contains(up) && (!tappable || up.has(Trait.CLICKABLE))) return true;
            }
            return false;
        }

        private List<UiNode> inside(List<UiNode> hits, List<UiNode> containers) {
            Set<UiNode> around = identitySet(containers);
            return hits.stream().filter(hit -> hasAncestor(hit, around, false)).toList();
        }

        /** The hits wholly under the first heading found; none when it is not on screen. */
        private static List<UiNode> after(List<UiNode> hits, List<UiNode> headings) {
            if (headings.isEmpty()) return List.of();
            Rectangle heading = headings.getFirst().bounds();
            return hits.stream().filter(hit -> hit.bounds().y >= heading.y + heading.height).toList();
        }

        /** The hits wholly above the first heading found; every hit when it is not on screen, the list's end. */
        private static List<UiNode> before(List<UiNode> hits, List<UiNode> headings) {
            if (headings.isEmpty()) return hits;
            Rectangle heading = headings.getFirst().bounds();
            return hits.stream().filter(hit -> hit.bounds().y + hit.bounds().height <= heading.y).toList();
        }

        /**
         * The hits whose row holds one of {@code parts}. A hit's row is the nearest tappable node from it up, the row
         * a person taps; with none, the hit and its holders up to the last that holds no other hit, so a list around
         * every row never counts as one.
         */
        private List<UiNode> having(List<UiNode> hits, List<UiNode> parts) {
            Set<UiNode> holdingPart = identitySet(parts);
            for (UiNode part : parts) {
                for (UiNode up = parents.get(part); up != null; up = parents.get(up)) holdingPart.add(up);
            }
            Map<UiNode, Integer> hitsUnder = under(hits);
            return hits.stream().filter(hit -> holdingPart.contains(row(hit, hitsUnder))).toList();
        }

        /**
         * For each of {@code copies}, the first node {@code part} finds inside it, else inside its {@link #row row}
         * (2026-11-27: Settings' summary sits beside its title, in the row a person taps); empty for a copy whose row
         * holds none.
         */
        public List<Optional<UiNode>> partIn(List<UiNode> copies, Element part) {
            return partIn(copies, part, null);
        }

        /** {@link #partIn(List, Element)}, every row looked for inside {@code ceiling}, the screen when null. */
        public List<Optional<UiNode>> partIn(List<UiNode> copies, Element part, UiNode ceiling) {
            return allIn(copies, part, ceiling).stream().map(found -> found.nodes().stream().findFirst()).toList();
        }

        /** What a copy holds of a part: the {@code nodes} found, and the {@code scope} they were looked for in. */
        public record Found(UiNode scope, List<UiNode> nodes) {}

        /**
         * For each of {@code copies}, every node {@code part} finds inside it, else inside its {@link #row row}, the rule
         * {@link #partIn} takes: a row's own rows, its badges (2026-11-27). A row is looked for inside {@code ceiling}
         * (the outer row a copy is a row of; the screen when null), and one holding other copies holds none of this
         * copy's: a copy with no part inside it, in a list a person taps whole, finds none.
         */
        public List<Found> allIn(List<UiNode> copies, Element part, UiNode ceiling) {
            List<UiNode> parts = matches(part);
            Map<UiNode, Integer> copiesUnder = under(copies);
            return copies.stream().map(copy -> {
                List<UiNode> inside = allIn(parts, copy);
                if (!inside.isEmpty()) return new Found(copy, inside);
                UiNode row = row(copy, copiesUnder, ceiling);
                return copiesUnder.get(row) > 1 ? new Found(copy, List.of()) : new Found(row, allIn(parts, row));
            }).toList();
        }

        /** How many of {@code hits} each node holds, itself counted. */
        private Map<UiNode, Integer> under(List<UiNode> hits) {
            Map<UiNode, Integer> under = new IdentityHashMap<>();
            for (UiNode hit : hits) {
                for (UiNode at = hit; at != null; at = parents.get(at)) under.merge(at, 1, Integer::sum);
            }
            return under;
        }

        /**
         * The row {@code hit} sits in: the nearest tappable node holding it, else its holders up to the last holding no
         * other of the hits {@code hitsUnder} counts. A tappable hit is not its own row: what sits beside it, a title's
         * summary, is in the row around it (2026-11-27). The screen's root is never a row, since it holds every part.
         */
        private UiNode row(UiNode hit, Map<UiNode, Integer> hitsUnder) {
            return row(hit, hitsUnder, null);
        }

        /** {@link #row(UiNode, Map)} inside {@code ceiling}, never it nor above it: the screen when null. */
        private UiNode row(UiNode hit, Map<UiNode, Integer> hitsUnder, UiNode ceiling) {
            for (UiNode at = parents.get(hit); at != null && at != ceiling; at = parents.get(at)) {
                if (at.has(Trait.CLICKABLE)) return at;
            }
            UiNode row = hit;
            for (UiNode at = parents.get(hit); at != null && at != ceiling && parents.get(at) != null
                    && hitsUnder.get(at) == 1; at = parents.get(at)) {
                row = at;
            }
            return row;
        }

        /** The {@code nodes} inside {@code holder}, itself included. */
        private List<UiNode> allIn(List<UiNode> nodes, UiNode holder) {
            return nodes.stream().filter(node -> {
                for (UiNode at = node; at != null; at = parents.get(at)) {
                    if (at == holder) return true;
                }
                return false;
            }).toList();
        }

        private List<UiNode> below(List<UiNode> hits, List<UiNode> neighbours) {
            Set<UiNode> nearest = identitySet(List.of());
            for (UiNode neighbour : neighbours) {
                Rectangle above = neighbour.bounds();
                UiNode best = null;
                int gap = Integer.MAX_VALUE;
                long area = Long.MAX_VALUE;
                for (UiNode hit : hits) {
                    Rectangle b = hit.bounds();
                    int g = b.y - (above.y + above.height);
                    long a = (long) b.width * b.height;
                    if (hit == neighbour || g < 0 || !overlapsAcross(b, above)) continue;
                    if (g < gap || (g == gap && a < area)) {
                        best = hit;
                        gap = g;
                        area = a;
                    }
                }
                if (best != null) nearest.add(best);
            }
            return hits.stream().filter(nearest::contains).toList();
        }
    }

    private static Set<UiNode> identitySet(List<UiNode> nodes) {
        Set<UiNode> set = Collections.newSetFromMap(new IdentityHashMap<>());
        set.addAll(nodes);
        return set;
    }

    /** Whether {@code a} and {@code b} share some of their width. */
    public static boolean overlapsAcross(Rectangle a, Rectangle b) {
        return a.x < b.x + b.width && b.x < a.x + a.width;
    }

    /**
     * The {@code id} clue that finds {@code node}: its id without the package when that is its app's or
     * {@code android}, else its whole id; null when it has none.
     */
    public static String idClue(UiNode node) {
        if (node.id().isEmpty()) return null;
        String shortId = node.shortId();
        return idMatches(shortId, node) ? shortId : node.id();
    }

    static boolean idMatches(String id, UiNode node) {
        // A WebView's HTML id has no package at all.
        if (id.contains(":id/") || !node.id().contains(":id/")) return node.id().equals(id);
        if (!node.shortId().equals(id)) return false;
        String prefix = node.id().substring(0, node.id().length() - id.length());
        return prefix.equals("android:id/") || prefix.equals(node.packageName() + ":id/");
    }

    private static boolean same(String said, Words words) {
        return !said.isEmpty() && LineMatch.sameText(said, words.text());
    }

    /** Whether {@code said} holds {@code words}, case, inner spaces and the typographic apostrophe aside. */
    static boolean contains(String said, Words words) {
        String wanted = loose(words.text());
        return !said.isEmpty() && !wanted.isEmpty() && loose(said).contains(wanted);
    }

    /**
     * Whether {@code node} is a field one types into, whatever Android or Compose calls it: an {@code EditText}, an
     * {@code AutoCompleteTextView}, a {@code TextField}; a password's too. On a website, a node whose role one types
     * into: a text box, a search box, a combo box or a number field.
     */
    public static boolean isField(UiNode node) {
        String type = node.className();
        return type.endsWith("EditText") || type.endsWith("TextField") || type.endsWith("AutoCompleteTextView")
                || WebTree.roleOf(type).map(WebTree::field).orElse(false);
    }

    /** Spaces of any kind, a web page's no-break ones too. */
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u2007\\u202F]+");

    private static String loose(String text) {
        return SPACES.matcher(text.replace('’', '\'')).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }

    /** Where {@code node} is on the frame its tree was read for: the screen's pixels, as a frame's. */
    public static Rect place(UiNode node) {
        Rectangle b = node.bounds();
        return new Rect(b.x, b.y, b.width, b.height);
    }

    /** What {@code node} says of itself: greyed out when not enabled, picked when selected or checked. */
    public static State state(UiNode node) {
        if (!node.has(Trait.ENABLED)) return State.DISABLED;
        return node.has(Trait.SELECTED) || node.has(Trait.CHECKED) ? State.SELECTED : State.NORMAL;
    }

    /**
     * What a run's error calls {@code element}: the name of its picture's file, which a pick names after its constant
     * ({@code elements/battery.png} → {@code battery}), else its words or its id.
     */
    public static String named(Element element) {
        if (element.shot() != null) {
            String file = element.shot().substring(element.shot().lastIndexOf('/') + 1);
            int dot = file.lastIndexOf('.');
            return dot > 0 ? file.substring(0, dot) : file;
        }
        return "element " + element.shown();
    }
}
