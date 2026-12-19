// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import java.util.Arrays;
import java.util.Locale;

/**
 * Whether BotMaker updates the bot's Android games, {@code Sdk.gameUpdates()} (2026-12-06): the bot author's mark. An
 * online game forces its updates, so its map follows the latest version; an offline one can stay on the version its map
 * was made on.
 */
public enum GameUpdates {
    /**
     * When the game's forced-update screen shows ({@code Setup.forcedUpdate()}), the run stops and BotMaker updates the
     * game; on a reference device the update is kept as a new game layer.
     */
    FOLLOWS_LATEST("follows-latest", "Follows the latest version"),
    /** This PC never updates the game: runs play the version it has. */
    PINNED("pinned", "Pinned to the version it has"),
    /** A mark this SDK does not know, a bot made with a newer one: read as {@link #PINNED}, so nothing is updated. */
    UNKNOWN("unknown", "Unknown");

    private final String id;
    private final String displayName;

    GameUpdates(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether BotMaker updates the game when it asks: only {@link #FOLLOWS_LATEST}. */
    public boolean updates() {
        return this == FOLLOWS_LATEST;
    }

    /** The mark named {@code id}; {@link #UNKNOWN} for any other. */
    public static GameUpdates fromId(String id) {
        String wanted = id == null ? "" : id.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(mark -> mark.id.equals(wanted)).findFirst().orElse(UNKNOWN);
    }
}
