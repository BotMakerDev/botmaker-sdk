// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.plugin.api.value.Link;

/**
 * What automating the game taught that holds across its screens (2026-10-11; in {@code api.bot} since flows were
 * deleted, 2026-11-09).
 *
 * <p>A run gets the game back to a known screen by walking its map to the root screen, and the game is set up once per
 * version on the reference device by {@code Sdk.setupPlan()}: the home and setup methods this record held went on
 * 2026-12-07 (the user's call: they came before the screen map).
 *
 * <pre>{@code
 * @SdkValue(SdkValue.Id.RUN)
 * public static Run run() {
 *     return Run.of().notes("Gold is the yellow coin; never press Reset.");
 * }
 * }</pre>
 *
 * @param notes what automating the game taught that holds across its screens, in plain lines; {@code null} for none.
 *              A run ignores it: the assistant reads it (read_notes) and keeps it (write_notes)
 */
public record Run(String notes) {

    public Run {
        notes = notes == null || notes.isBlank() ? null : notes;
    }

    /** No notes: what a project with nothing written has. */
    public static final Run NONE = new Run(null);

    /** A run with no notes yet. */
    public static Run of() {
        return NONE;
    }

    /**
     * This run, with {@code notes} on the game as a whole: what holds across its screens (hotkeys, currencies, what
     * never to press). A screen's own notes are in its {@code Setup}. Blank for none.
     */
    @Link
    public Run notes(String notes) {
        return new Run(notes);
    }
}
