// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.geometry.Point;

import java.util.List;

/**
 * What automating a {@link Setup}'s screen taught, which a run never reads but 🗺 Screens shows.
 *
 * @param notes    what automating it taught, in plain lines; null for none
 * @param reached  how far automating it got; null while it is not surveyed
 * @param owes     what is still to cut or find on it, one thing each
 * @param at       the top-left corner of its card on the map; null for wherever the layout puts it
 * @param shot     its picture of the whole screen, a path in the bot's resources; null while it has none
 * @param isAllCut whether every input it shows is in the map
 */
public record ExploreNotes(String notes, Reached reached, List<String> owes, Point at, String shot, boolean isAllCut) {

    /** Nothing taught yet. */
    public static final ExploreNotes NONE = new ExploreNotes(null, null, List.of(), null, null, false);

    public ExploreNotes {
        notes = notes == null || notes.isBlank() ? null : notes;
        owes = owes == null ? List.of() : List.copyOf(owes);
        shot = shot == null || shot.isBlank() ? null : shot;
    }

    /** These notes, with {@code notes}. */
    public ExploreNotes notes(String notes) {
        return new ExploreNotes(notes, reached, owes, at, shot, isAllCut);
    }

    /** These notes, reached as far as {@code reached}. */
    public ExploreNotes reached(Reached reached) {
        return new ExploreNotes(notes, reached, owes, at, shot, isAllCut);
    }

    /** These notes, still owing {@code owes}. */
    public ExploreNotes owes(List<String> owes) {
        return new ExploreNotes(notes, reached, owes, at, shot, isAllCut);
    }

    /** These notes, the card at {@code at}. */
    public ExploreNotes at(Point at) {
        return new ExploreNotes(notes, reached, owes, at, shot, isAllCut);
    }

    /** These notes, the whole screen's picture at {@code shot}. */
    public ExploreNotes shot(String shot) {
        return new ExploreNotes(notes, reached, owes, at, shot, isAllCut);
    }

    /** These notes, every input cut. */
    public ExploreNotes allCut() {
        return new ExploreNotes(notes, reached, owes, at, shot, true);
    }
}
