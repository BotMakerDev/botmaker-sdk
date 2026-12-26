// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

/**
 * What kind of screen a {@link Setup} is, stated once: four booleans and a screen could say a popup was a start
 * screen and a tab together (2026-11-30, the user's call). A page is the plain screen of the tree.
 */
public sealed interface Kind {

    /** A screen of the tree: opened by an input of another. */
    record Page() implements Kind {
    }

    /** The one the game opens on: its loading screen, with no way in. */
    record Start() implements Kind {
    }

    /**
     * One shown over another screen, which stays below it: a window an input opens, or one that opens on its own
     * (a reward, a level up).
     */
    record Overlay() implements Kind {
    }

    /** A tab of the screen its way in is on: told by its way in's button picked, in its selected look. */
    record Tab() implements Kind {
    }

    /**
     * An overlay, by its old name.
     *
     * @deprecated since 2026-12-26: {@link Overlay}, which a {@link Setup} holds in its place; the next release
     *     deletes it.
     */
    @Deprecated(forRemoval = true)
    record Popup() implements Kind {
    }

    /**
     * One shown inside another screen, over part of it.
     *
     * @param panelOf the screen it is a panel of; null for a tab alone
     * @param tab     whether it is a tab too, which a {@link Setup} holds as {@link Tab}
     * @deprecated since 2026-12-26: {@link Overlay}, which a {@link Setup} holds in its place, or {@link Tab}; the next
     *     release deletes it.
     */
    @Deprecated(forRemoval = true)
    record Inside(Screen panelOf, boolean tab) implements Kind {

        public Inside {
            if (panelOf == null && !tab) throw new IllegalArgumentException("Inside is a panel or a tab: else it is a page");
        }
    }

    /** The plain screen. */
    Kind PAGE = new Page();
    /** The start screen. */
    Kind START = new Start();
    /** A screen over another. */
    Kind OVERLAY = new Overlay();
    /** A tab. */
    Kind TAB = new Tab();
    /**
     * An overlay, by its old name.
     *
     * @deprecated since 2026-12-26: {@link #OVERLAY}; the next release deletes it.
     */
    @Deprecated(forRemoval = true)
    Kind POPUP = OVERLAY;
}
