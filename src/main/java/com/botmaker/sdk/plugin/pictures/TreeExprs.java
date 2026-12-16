// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A tree as the bot wrote it, edited in the calls that say what changed (plan {@code 2026-12-14-tools-read-expr-parts.md}
 * phase 3): its nodes, each node it keeps written as it was, its lines and offsets rewritten; whether it is dragged;
 * its wheel.
 */
public final class TreeExprs {

    // Only what javac cannot take inline: the factory's list read, and an overloaded record name taken off.
    private static final Ref.Of1<List<Node>, Tree> TREE_OF = Tree::of;
    private static final Ref.Of2<Tree, Integer, Tree> WHEEL = Tree::wheel;

    private TreeExprs() {}

    /** {@code x} with the nodes {@code now}: each node of a picture it had kept as written, its lines and offsets set. */
    public static Expr<Tree> nodes(StudioServices services, Expr<Tree> x, List<Node> now) {
        List<Expr<?>> args = x.args(TREE_OF);
        List<Expr<?>> had = args.size() == 1 ? args.getFirst().elements() : List.of();
        return x.made(Tree::of, Expr.list(now.stream().map(n -> node(services, had, n)).toList()));
    }

    /**
     * The tree {@code x} writes, of its nodes as written, how it scrolls aside; empty for one made otherwise than by
     * its factory's list. A node that has no value here is left out.
     */
    public static Optional<Tree> read(Expr<?> x) {
        List<Expr<?>> args = x.args(TREE_OF);
        if (args.size() != 1) return Optional.empty();
        Expr<?> list = args.getFirst();
        Stream<?> nodes = !list.elements().isEmpty()
                ? list.elements().stream().flatMap(node -> SdkExprs.value(node).stream())
                : SdkExprs.value(list).orElse(null) instanceof List<?> held ? held.stream() : Stream.empty();
        return Optional.of(Tree.of(nodes.filter(Node.class::isInstance).map(Node.class::cast).toList()));
    }

    /** {@code x} dragged, or scrolled by its wheel. */
    public static Expr<Tree> dragged(Expr<Tree> x, boolean dragged) {
        return dragged ? x.ensure(Tree::dragged) : x.remove(Tree::dragged);
    }

    /** {@code x} scrolled {@code notches} wheel notches a step; 0 takes the call off. */
    public static Expr<Tree> wheel(Expr<Tree> x, int notches) {
        return notches == 0 ? x.remove(WHEEL) : x.set(Tree::wheel, Expr.of(notches));
    }

    /** {@code node} as the bot wrote the node of its picture in {@code had}, its lines and offsets rewritten; else new. */
    private static Expr<Node> node(StudioServices services, List<Expr<?>> had, Node node) {
        if (node.picture() == null) return Expr.of(node);
        for (Expr<?> element : had) {
            if (!(SdkExprs.value(element).orElse(null) instanceof Node was) || was.picture() == null
                    || !was.picture().id().equals(node.picture().id())) {
                continue;
            }
            Expr<Node> written = element.as(Node.class);
            return was.equals(node) ? written : written.edited(v -> node, x -> steps(services, x, was, node), null);
        }
        return steps(services, Expr.call(Node::of, SdkExprs.picture(services, node.picture().id())),
                Node.of(node.picture()), node);
    }

    /** {@code x}, the node {@code was}, with {@code now}'s lines and offsets. */
    private static Expr<Node> steps(StudioServices services, Expr<Node> x, Node was, Node now) {
        Expr<Node> made = x;
        if (!was.after().equals(now.after())) {
            made = made.setOrRemove(Node::after, now.after().isEmpty() ? null : pictures(services, now.after()));
        }
        if (!was.beside().equals(now.beside())) {
            made = made.setOrRemove(Node::beside, now.beside().isEmpty() ? null
                    : Expr.list(now.beside().stream().map(Expr::of).toList()));
        }
        return made;
    }

    /** {@code pictures} as the bot names them, {@code List.of(Pictures.TAVERN, Pictures.ARENA)}. */
    static Expr<List<ImageTemplate>> pictures(StudioServices services, List<ImageTemplate> pictures) {
        return Expr.list(pictures.stream().map(p -> SdkExprs.picture(services, p.id())).toList());
    }
}
