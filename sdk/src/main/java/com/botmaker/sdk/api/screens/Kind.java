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

    /** One that opens on its own (a reward, a level up): in no tree. */
    record Popup() implements Kind {
    }

    /**
     * One shown inside another screen, over part of it.
     *
     * @param panelOf the screen it is a panel of; null for a tab of the screen its way in is on
     * @param tab     whether it is a tab: told by its way in's button picked, in its selected look
     */
    record Inside(Screen panelOf, boolean tab) implements Kind {

        public Inside {
            if (panelOf == null && !tab) throw new IllegalArgumentException("Inside is a panel or a tab: else it is a page");
        }
    }

    /** The plain screen. */
    Kind PAGE = new Page();
    /** The start screen. */
    Kind START = new Start();
    /** A popup. */
    Kind POPUP = new Popup();
}
