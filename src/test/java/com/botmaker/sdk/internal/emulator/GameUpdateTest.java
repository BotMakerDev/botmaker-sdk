// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.shared.launch.GameInstall;
import com.botmaker.shared.launch.LaunchSpec;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameUpdateTest {

    private static final LaunchSpec GAME = LaunchSpec.parse("emu-app:com.example.game@BotMaker_android-34_v1");

    /** A pinned game, or one marked by a newer SDK, is never updated: the run stops saying so. */
    @Test
    void pinnedGameIsNeverUpdated() {
        GameUpdate.Updater never = (spec, progress) -> {
            throw new AssertionError("a pinned game is never updated");
        };

        assertTrue(GameUpdate.forced(GameUpdates.PINNED, GAME, never).contains("never updates it"));
        assertTrue(GameUpdate.forced(GameUpdates.UNKNOWN, GAME, never).contains("never updates it"));
    }

    /** Following the latest, the game is updated, on a reference as a new game layer, and the words say so. */
    @Test
    void followsLatestSavesANewLayer() {
        List<LaunchSpec> updated = new ArrayList<>();
        GameUpdate.Updater play = (spec, progress) -> {
            updated.add(spec);
            return new GameInstall.Result(GameInstall.Outcome.UPDATED,
                    "Updated. The reference device keeps it as game-com.example.game-42.");
        };

        String said = GameUpdate.forced(GameUpdates.FOLLOWS_LATEST, GAME, play);

        assertEquals(List.of(GAME), updated);
        assertTrue(said.contains("game-com.example.game-42") && said.endsWith("Run the bot again."), said);
        String failed = GameUpdate.forced(GameUpdates.FOLLOWS_LATEST, GAME,
                (spec, progress) -> new GameInstall.Result(GameInstall.Outcome.FAILED, "BotMaker_android-34_v1 runs."));
        assertEquals("the game was not updated: BotMaker_android-34_v1 runs.", failed);
    }

    /** An update that throws still answers words, so the run stops rather than restarting into the same screen. */
    @Test
    void aFailedUpdateStillStops() {
        String said = GameUpdate.forced(GameUpdates.FOLLOWS_LATEST, GAME, (spec, progress) -> {
            throw new IllegalStateException("adb is gone");
        });

        assertEquals("the game was not updated: adb is gone", said);
    }
}
