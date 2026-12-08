// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import java.util.List;

/**
 * How a {@link Setup}'s screen is reached and left.
 *
 * @param from     the way in that made it known; null for the first screen and for a popup
 * @param alsoFrom other ways in
 * @param back     the way out to where it was opened from; null for the game's usual close button
 * @param backTo   where its way out lands when that is not the screen it was opened from; null for its opener
 */
public record Ways(Way from, List<Way> alsoFrom, Input back, Screen backTo) {

    /** No way known. */
    public static final Ways NONE = new Ways(null, List.of(), null, null);

    public Ways {
        alsoFrom = alsoFrom == null ? List.of() : List.copyOf(alsoFrom);
    }

    /** These ways, made known by {@code from}. */
    public Ways from(Way from) {
        return new Ways(from, alsoFrom, back, backTo);
    }

    /** These ways, reached by {@code alsoFrom} too. */
    public Ways alsoFrom(List<Way> alsoFrom) {
        return new Ways(from, alsoFrom, back, backTo);
    }

    /** These ways, left by {@code back}. */
    public Ways back(Input back) {
        return new Ways(from, alsoFrom, back, backTo);
    }

    /** These ways, their way out landing on {@code backTo}. */
    public Ways backTo(Screen backTo) {
        return new Ways(from, alsoFrom, back, backTo);
    }
}
