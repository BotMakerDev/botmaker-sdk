// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import java.util.Optional;

/**
 * An input as the bot names it: a screen's own field, {@code Screens.HOME.market}, or a group's part,
 * {@code Groups.NAV_BAR.home}, which every screen showing the group holds.
 *
 * @param screen the screen whose field it is; empty for a group's part
 * @param part   the field, its group's when it is one
 */
public record InputAt(Optional<String> screen, PartKey part) {

    /** Screen {@code screen}'s own field {@code field}. */
    public static InputAt of(String screen, String field) {
        return new InputAt(Optional.of(screen), PartKey.own(field));
    }

    /** Group {@code group}'s part {@code field}. */
    public static InputAt ofGroup(String group, String field) {
        return new InputAt(Optional.empty(), PartKey.of(group, field));
    }

    /** The group part it is; empty for a screen's own field. */
    public Optional<PartKey> groupPart() {
        return screen.isEmpty() ? Optional.of(part) : Optional.empty();
    }
}
