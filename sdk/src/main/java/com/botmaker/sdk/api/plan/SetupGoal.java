// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.plan;

import com.botmaker.sdk.api.screens.Navigate;
import com.botmaker.sdk.internal.screens.ScreenMaps;

/**
 * The goal every bot's setup plan shares (2026-12-07, spec {@code 2026-12-07-game-setup-layer-design.md}): the game
 * shows the screen its map marks {@code Setup.ready()}. The setup walk always ends on it, after the goals the bot's
 * author keeps in {@code Sdk.setupPlan()} (graphics low, sound off, the tutorial skipped); no plan holds it.
 */
public final class SetupGoal {

    private SetupGoal() {}

    /** The game is ready to play: it shows the map's ready screen. Unknown while the map marks none. */
    public static final Goal READY = Goal.of(SetupGoal::onReadyScreen);

    /** Whether the game shows the map's ready screen now; throws (unknown) when the map marks none. */
    private static boolean onReadyScreen() {
        return ScreenMaps.installed().isReady(Navigate.where().flatMap(ScreenMaps.installed()::constantOf));
    }
}
