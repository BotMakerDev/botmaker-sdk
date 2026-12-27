// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.List;

/**
 * The pictures a {@link Scrolling} area {@link Scrolling#holding holds} and has placed nowhere yet, as a run looks for
 * one of them: scrolled by the area's scroll until it shows.
 *
 * @param scroll  how the area is scrolled
 * @param members the pictures of its buttons, in the area's order
 */
public record HeldList(Scroll scroll, List<ImageTemplate> members) {

    public HeldList {
        members = List.copyOf(members);
    }

    /** What {@code area} holds. */
    public static HeldList of(Scrolling area) {
        return new HeldList(area.scroll(), area.members());
    }
}
