// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.plugin.api.assist.Describe;

/**
 * What <em>Set up the game</em> takes (2026-12-07, spec {@code 2026-12-07-game-setup-layer-design.md}): the writable
 * reference device it walks on, which the run reads and presses instead of the place it would be dealt.
 *
 * @param instance the emulator instance, as BotMaker names it (the reference device's AVD)
 */
public record SetupArgs(@Describe("the writable reference device to set the game up on, by its instance name")
                        String instance) {

    public SetupArgs {
        if (instance == null || instance.isBlank()) throw new IllegalArgumentException("instance names an emulator");
        instance = instance.strip();
    }
}
