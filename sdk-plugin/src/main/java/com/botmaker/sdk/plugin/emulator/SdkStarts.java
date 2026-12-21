// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.StartHolder;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.PluginPool;
import com.botmaker.plugin.api.run.RunStart;
import com.botmaker.plugin.api.run.Scope;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.place.GameAxis;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.sdk.plugin.emulator.host.HostWorlds;
import com.botmaker.sdk.plugin.emulator.worlds.Worlds;
import com.botmaker.sdk.plugin.params.LaunchTargets;

import java.util.List;
import java.util.Optional;

/**
 * The SDK's start step (plan {@code 2026-12-04-params-variants.md} phase 5d): a run's scope is the world of the launch
 * target it plays, and it holds that world's session lock, the world and the rule's keys, whose values the host fills
 * from the run's own parameters. A run with no launch target says nothing.
 */
public final class SdkStarts implements StartHolder {

    @Override
    public RunStart start(PluginPool.Picks picks, StudioServices services) {
        Optional<String> target = picks.of(SdkValues.ACCOUNT).map(Account::target).filter(spec -> !spec.isBlank())
                .or(() -> current(services));
        return target.map(spec -> start(HostConfig.worlds(services), spec)).orElse(RunStart.NONE);
    }

    /** The launch target the bot plays on this PC; empty when it names none or its values cannot be read. */
    private static Optional<String> current(StudioServices services) {
        try {
            return Optional.ofNullable(LaunchTargets.current(services)).filter(spec -> !spec.isBlank());
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    /** A run of {@code target}: its world's scope and session lock. */
    static RunStart start(HostWorlds worlds, String target) {
        Worlds.World world = Worlds.of(worlds, target);
        Scope scope = Scope.of(GameAxis.WORLD, world.id());
        Scope session = scope;
        for (String key : world.keys()) session = session.andKey(key);
        return RunStart.of(scope, List.of(Lock.of(session, world.capacity())));
    }
}
