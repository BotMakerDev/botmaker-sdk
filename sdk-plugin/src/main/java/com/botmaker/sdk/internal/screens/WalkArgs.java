// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.plugin.api.assist.Describe;

/**
 * What <em>Walk to screen</em> takes: the screen to walk to, as the map names it (spec
 * {@code 2026-12-06-tool-walks-and-rests-design.md}, the walk entry).
 *
 * @param screen the screen's constant, or the name the game shows
 */
public record WalkArgs(@Describe("the screen to walk to, as the map names it: Campaign, or its constant CAMPAIGN")
                       String screen) {

    public WalkArgs {
        if (screen == null || screen.isBlank()) throw new IllegalArgumentException("screen names a screen of the map");
        screen = screen.strip();
    }
}
