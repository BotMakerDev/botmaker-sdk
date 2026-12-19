// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.plugin.api.TypeHolder;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.plugin.api.value.DeclaredCall;
import com.botmaker.plugin.api.value.PluginType;
import com.botmaker.sdk.api.bot.Run;

import java.util.List;

/**
 * The shape of the {@code RUN} value, {@code Sdk.run()}: the game's notes, which no plan owns. It was the flow
 * declarations' until 2026-11-09, when flows were deleted, and held the game's home and setup until 2026-12-07; a
 * part, never picked on its own.
 */
public final class RunTypes implements TypeHolder {

    private RunTypes() {
    }

    @Override
    public List<PluginType<?>> types() {
        return List.of();
    }

    @Override
    public List<ComponentType<?>> components() {
        return List.of(RUN_SHAPE);
    }

    /** {@code Run.of()} and its {@code .notes(…)} link, written only when the run has notes. */
    public static final DeclaredCall<Run> RUN_SHAPE = ComponentType.part(Run.class)
            .writtenAs(Run::of)
            .constants(Run.NONE);
}
