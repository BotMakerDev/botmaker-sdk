// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.shared.launch.GameInstall;
import com.botmaker.shared.launch.LaunchSpec;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.function.Supplier;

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

    /**
     * Before a run: only a bot following the latest updates, an emulator app whose version was read, and only to a
     * newer build; nothing is asked that the answer does not need.
     */
    @Test
    void aRunUpdatesItsGameFirstOnlyWhenPlayServesANewerOne() {
        GameUpdate.Installed at42 = new GameUpdate.Installed(OptionalLong.of(42), List.of("arm64-v8a"));
        Supplier<GameUpdate.Installed> unasked = () -> {
            throw new AssertionError("the device is not asked");
        };
        Function<List<String>, OptionalLong> notPlay = abis -> {
            throw new AssertionError("Play is not asked");
        };

        assertEquals(GameUpdate.BeforeRun.PINNED, GameUpdate.decide(GameUpdates.PINNED, GAME, unasked, notPlay));
        assertEquals(GameUpdate.BeforeRun.PINNED, GameUpdate.decide(GameUpdates.UNKNOWN, GAME, unasked, notPlay));
        assertEquals(GameUpdate.BeforeRun.NOT_AN_APP, GameUpdate.decide(GameUpdates.FOLLOWS_LATEST,
                LaunchSpec.parse("steam:1234"), unasked, notPlay));
        assertEquals(GameUpdate.BeforeRun.NOT_READ, GameUpdate.decide(GameUpdates.FOLLOWS_LATEST, GAME,
                () -> GameUpdate.Installed.UNREAD, notPlay));

        List<List<String>> askedFor = new ArrayList<>();
        Function<List<String>, OptionalLong> play43 = abis -> {
            askedFor.add(abis);
            return OptionalLong.of(43);
        };
        assertEquals(GameUpdate.BeforeRun.UPDATE, GameUpdate.decide(GameUpdates.FOLLOWS_LATEST, GAME, () -> at42,
                play43));
        assertEquals(List.of(List.of("arm64-v8a")), askedFor, "Play is asked for the device's processors");
        assertEquals(GameUpdate.BeforeRun.UP_TO_DATE, GameUpdate.decide(GameUpdates.FOLLOWS_LATEST, GAME, () -> at42,
                abis -> OptionalLong.of(42)));
        assertEquals(GameUpdate.BeforeRun.UP_TO_DATE, GameUpdate.decide(GameUpdates.FOLLOWS_LATEST, GAME, () -> at42,
                abis -> OptionalLong.of(41)), "an older Play build is no update");
        assertEquals(GameUpdate.BeforeRun.PLAY_SILENT, GameUpdate.decide(GameUpdates.FOLLOWS_LATEST, GAME,
                () -> at42, abis -> OptionalLong.empty()));
    }

    /** An update before the run is said in one line whatever happens, and the run goes on. */
    @Test
    void anUpdateBeforeTheRunIsSaidInOneLine() {
        GameUpdate.Installed at42 = new GameUpdate.Installed(OptionalLong.of(42), List.of());
        Function<List<String>, OptionalLong> play43 = abis -> OptionalLong.of(43);

        assertTrue(GameUpdate.beforeRun(GameUpdates.FOLLOWS_LATEST, GAME, () -> at42, abis -> OptionalLong.of(42),
                (spec, progress) -> {
                    throw new AssertionError("up to date: nothing installed");
                }).isEmpty());
        assertEquals("The game was updated before the run: Updated.", GameUpdate.beforeRun(GameUpdates.FOLLOWS_LATEST,
                GAME, () -> at42, play43, (spec, progress) -> new GameInstall.Result(GameInstall.Outcome.UPDATED,
                        "Updated.")).orElseThrow());
        assertEquals("The game was not updated before the run, which goes on with the installed one: adb is gone",
                GameUpdate.beforeRun(GameUpdates.FOLLOWS_LATEST, GAME, () -> at42, play43, (spec, progress) -> {
                    throw new IllegalStateException("adb is gone");
                }).orElseThrow());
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
