// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore.tree;

import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import com.botmaker.shared.web.Role;
import com.botmaker.shared.web.WebTree;

import java.awt.Rectangle;
import java.util.List;

/**
 * Whether a screen's tree says which screen it is. A game drawn on one view reads a tree too, the same on every
 * screen (a Unity game's "Game view"): it tells nothing, and the screen is found by its picture. Asked of each screen,
 * since a game also opens pages of Android's own, whose trees do tell.
 */
public final class TreeTells {

    /** The part of the frame a view covers for the app to draw on it: black bars or an ad banner may take the rest. */
    private static final double FILLS = 0.5;
    private static final String WEB_VIEW = "android.webkit.WebView";

    private TreeTells() {}

    /**
     * Whether {@code tree} holds a heading or a named part to know the screen by, other than a view the app draws on.
     * An input tells too, but over such a view: one lone button there (an ad's close, a floating one) is on any screen.
     */
    public static boolean tells(UiTree tree) {
        return tells(tree.all());
    }

    /** As {@link #tells(UiTree)}, of a tree's {@code nodes}. */
    public static boolean tells(List<UiNode> nodes) {
        Rectangle frame = frame(nodes);
        boolean surface = nodes.stream().anyMatch(node -> node.children().isEmpty() && drawn(node, frame));
        return nodes.stream().anyMatch(node -> !drawn(node, frame) && (heading(node)
                || (Locator.acted(node) ? !surface : !node.text().isBlank() || !node.label().isBlank())));
    }

    /**
     * Whether {@code node} is a view the app draws its screens on: it covers most of {@code frame} and holds no text of
     * its own, whatever a screen reader calls it; a web view's text is its page's title. A website's parts are none.
     */
    static boolean drawn(UiNode node, Rectangle frame) {
        if (WebTree.roleOf(node.className()).isPresent() || frame.isEmpty()
                || !node.text().isBlank() && !node.className().equals(WEB_VIEW)) return false;
        Rectangle shown = node.bounds().intersection(frame);
        return !shown.isEmpty()
                && (double) shown.width * shown.height >= FILLS * ((double) frame.width * frame.height);
    }

    /** The box holding every one of {@code nodes}; empty when none has a place. */
    static Rectangle frame(List<UiNode> nodes) {
        Rectangle frame = new Rectangle();
        for (UiNode node : nodes) {
            Rectangle bounds = node.bounds();
            if (!bounds.isEmpty()) frame = frame.isEmpty() ? bounds : frame.union(bounds);
        }
        return frame;
    }

    private static boolean heading(UiNode node) {
        return WebTree.roleOf(node.className()).filter(role -> role == Role.HEADING).isPresent();
    }
}
