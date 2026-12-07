// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One {@link Group} as the map holds it: its setup and its parts by field name, in the order its class declares them.
 * Each screen that has it holds them too, under {@code <GROUP_CONSTANT>.<field>} ({@link #key}).
 *
 * @param setup    everything but its parts
 * @param inputs   its inputs, field name to input
 * @param readouts what it shows to be read, field name to readout
 * @param marks    the signs it shows, field name to mark
 */
public record MapGroup(GroupSetup setup, Map<String, Input> inputs, Map<String, Readout> readouts,
                       Map<String, Mark> marks) {

    public MapGroup {
        setup = setup == null ? GroupSetup.named("") : setup;
        inputs = inputs == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
        readouts = readouts == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(readouts));
        marks = marks == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(marks));
    }

    /** The key a screen holds {@code field} of the group {@code constant} under: {@code NAV_BAR.character}. */
    public static String key(String constant, String field) {
        return constant + "." + field;
    }

    /** The group constant a screen's part key comes from, {@code NAV_BAR} of {@code NAV_BAR.home}; null for its own. */
    public static String constantOf(String key) {
        int dot = key == null ? -1 : key.indexOf('.');
        return dot < 0 ? null : key.substring(0, dot);
    }

    /**
     * {@code group} as the bot's class holds it: its {@code public final} parts, in the order declared, and its setup.
     *
     * @throws IllegalStateException when its setup throws
     */
    public static MapGroup of(Group group) {
        MapScreen.Parts parts = MapScreen.Parts.of(group);
        GroupSetup setup;
        try {
            setup = group.setup();
        } catch (RuntimeException failed) {
            throw new IllegalStateException(group.getClass().getSimpleName() + ".setup() failed: " + failed, failed);
        }
        return new MapGroup(setup, parts.inputs(), parts.readouts(), parts.marks());
    }
}
