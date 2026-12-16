// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import java.util.Optional;

/**
 * What an input says of itself for the map's rules ({@link MapLaws}), however it is held: read off a run's evaluated
 * input or off the bot's Java as written. Its condition is not here: the rules never ask one.
 *
 * @param never      why it is never pressed; empty when it may be
 * @param locked     whether it is proved locked on this account
 * @param tried      whether Discovery tried it, opening no screen; custom code always counts tried
 * @param leaving    whether it goes to a screen mapped already that it is no way into
 * @param failed     why its last press did not take; empty when none did
 * @param spends     whether a press spends one of the bot's facts
 * @param judged     whether a verdict is written, never, free or spends: one with none takes its holder's
 * @param info       whether it only tells
 * @param occasional whether it shows only at times, as it does whenever a condition is given
 * @param picture    the picture it acts on: a button's or a field's, a strip's or a tree's first, an area's anchor;
 *                   empty for a key, custom code, words and an area of the frame
 */
public record PartTraits(Optional<String> never, boolean locked, boolean tried, boolean leaving,
                         Optional<String> failed, boolean spends, boolean judged, boolean info, boolean occasional,
                         Optional<String> picture) {

    /** A part that is no input: it says nothing. */
    public static final PartTraits NONE = new PartTraits(Optional.empty(), false, false, false, Optional.empty(), false,
            false, false, false, Optional.empty());

    /**
     * This member of a strip, an area or a tree with what {@code holder} says of its members put on it where it says
     * nothing itself, as {@code MapScreen.effective} does at run time: a strip that comes and goes makes each member
     * come and go, and a strip never pressed holds every member back.
     */
    public PartTraits within(PartTraits holder) {
        boolean takes = !judged || holder.never.isPresent() && never.isEmpty();
        return new PartTraits(takes ? holder.never : never, locked || holder.locked, tried, leaving || holder.leaving,
                failed, takes ? holder.spends : spends, takes ? holder.judged : judged, info || holder.info,
                occasional || holder.occasional, picture);
    }

    /** Whether Discovery is done with it: tried, leaving, never pressed or locked ({@code Input.settled}). */
    public boolean settled() {
        return tried || leaving || never.isPresent() || locked;
    }
}
