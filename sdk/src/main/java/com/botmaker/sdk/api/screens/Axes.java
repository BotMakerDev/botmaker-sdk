// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

/**
 * Which ways a {@link Scrolling} area moves (2026-11-28): a list up and down, a row of cards sideways, a map or a
 * research tree both ways.
 */
public enum Axes {

    /** Up and down: a list. */
    VERTICAL,

    /** Left and right: a row of cards. */
    HORIZONTAL,

    /** Both ways: a map, a research tree. */
    BOTH;

    /** Whether it moves up and down. */
    public boolean down() {
        return this != HORIZONTAL;
    }

    /** Whether it moves left and right. */
    public boolean across() {
        return this != VERTICAL;
    }
}
