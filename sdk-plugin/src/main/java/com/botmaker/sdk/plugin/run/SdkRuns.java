// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.plugin.api.RunEntryHolder;
import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.sdk.api.explore.Discover;
import com.botmaker.sdk.api.explore.ExploreMap;
import com.botmaker.sdk.api.explore.KeepExploring;
import com.botmaker.sdk.api.explore.SetupWalk;
import com.botmaker.sdk.api.explore.WalkToScreen;
import com.botmaker.sdk.internal.explore.DiscoverArgs;
import com.botmaker.sdk.internal.explore.ExploreBudget;
import com.botmaker.sdk.internal.args.SetupArgs;
import com.botmaker.sdk.internal.mapcheck.MapCheckBudget;
import com.botmaker.sdk.internal.args.WalkArgs;

import java.util.List;
import java.util.Optional;

/**
 * The SDK's runs beside the bot's own: <em>Explore map</em>, a walk over the bot's whole screen map
 * ({@link ExploreMap}), and <em>Keep exploring</em>, a long session that stops for Claude ({@link KeepExploring}).
 */
public final class SdkRuns implements RunEntryHolder {

    /** The title Studio shows on the run's button, and the assistant's {@code run_bot entry} names. */
    public static final String EXPLORE_MAP = "Explore map";

    /** The title of the long exploring run, as {@link #EXPLORE_MAP}. */
    public static final String KEEP_EXPLORING = "Keep exploring";

    /**
     * The title of the run that maps a game or website into a bot, a blank one given its {@code url}
     * ({@link Discover}); the shell's {@code botmaker tool sdk discover}.
     */
    public static final String DISCOVER = "Discover";

    /**
     * The title of the run that walks the game to one screen as a run of the bot does ({@link WalkToScreen}): what
     * {@code go_to_screen} hands a way through a field only a run types (spec
     * {@code 2026-12-06-tool-walks-and-rests-design.md}).
     */
    public static final String WALK_TO_SCREEN = "Walk to screen";

    /**
     * The title of the run that sets the game up on a writable reference device and has its layer saved
     * ({@link SetupWalk}, spec {@code 2026-12-07-game-setup-layer-design.md}).
     */
    public static final String SETUP_WALK = "Set up the game";

    /** The entry titled {@code title}; empty for a title this holder declares none of. */
    public static Optional<RunEntry> entry(String title) {
        return new SdkRuns().runs().stream().filter(entry -> entry.title().equals(title)).findFirst();
    }

    @Override
    public List<RunEntry> runs() {
        // Started from 🗺 Screens ▸ 🔭 Explore, not the toolbar (2026-11-09, spec screens-rail goal 9).
        // Each takes its budget, all optional, so the window's start with none still runs (web discovery phase 4).
        return List.of(RunEntry.of(EXPLORE_MAP, ExploreMap::main).takes(MapCheckBudget.class).offBar(),
                RunEntry.of(KEEP_EXPLORING, KeepExploring::main).takes(ExploreBudget.class).offBar(),
                // Started by the map tools, never by a button: a walk to one screen means nothing on its own.
                RunEntry.of(WALK_TO_SCREEN, WalkToScreen::main).takes(WalkArgs.class).offBar(),
                // Started by the reference device's setup layer, which boots the device it walks on.
                RunEntry.of(SETUP_WALK, SetupWalk::main).takes(SetupArgs.class).offBar(),
                // Its button is the toolbar's: a blank bot has no map to open the Explore window on.
                RunEntry.of(DISCOVER, Discover::main).takes(DiscoverArgs.class));
    }
}
