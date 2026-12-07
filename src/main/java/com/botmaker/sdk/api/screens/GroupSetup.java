// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;

/**
 * Everything about a {@link Group} but its parts, as its {@link Group#setup} returns it:
 * {@code GroupSetup.named("Notice frame").back(NOTICE_FRAME.close)}.
 *
 * @param name  the name it goes by, in plain words
 * @param back  the way out of every screen that has it and names none of its own; null for none
 * @param notes what automating it taught, in plain lines; null for none
 */
public record GroupSetup(String name, Input back, String notes) {

    public GroupSetup {
        name = name == null ? "" : name;
        notes = notes == null || notes.isBlank() ? null : notes;
    }

    /** A group called {@code name}, nothing known of it yet. */
    public static GroupSetup named(String name) {
        return new GroupSetup(name, null, null);
    }

    /** This group, every screen that has it left by {@code back}, unless the screen names its own. */
    @Link
    public GroupSetup back(Input back) {
        return new GroupSetup(name, back, notes);
    }

    /** This group, with {@code notes} on it; blank for none. */
    @Link
    public GroupSetup notes(String notes) {
        return new GroupSetup(name, back, notes);
    }
}
