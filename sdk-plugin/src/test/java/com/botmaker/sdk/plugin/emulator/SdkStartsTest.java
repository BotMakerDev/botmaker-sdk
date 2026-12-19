// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.RunStart;
import com.botmaker.plugin.api.run.Scope;
import com.botmaker.sdk.internal.config.GameAxis;
import com.botmaker.sdk.plugin.emulator.host.HostWorlds;
import com.botmaker.sdk.plugin.emulator.worlds.Worlds;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The SDK's start step (plan {@code 2026-12-04-params-variants.md} phase 5d). */
class SdkStartsTest {

    private static final String ANDROID = "emu-app:com.game";
    private static final String PC = "pc-app:game.exe";
    private static final String SERVER = "com.game.Shapes$Server";

    @Test
    void sessionLockNamesTheRulesKeys() {
        HostWorlds worlds = Worlds.link(Worlds.rule(HostWorlds.none(), ANDROID, List.of(SERVER, Worlds.IDENTITY), 2),
                ANDROID, PC);

        RunStart start = SdkStarts.start(worlds, PC);

        Scope world = Scope.of(GameAxis.WORLD, ANDROID);
        assertEquals(world, start.scope(), "a run of either target is in the world");
        assertEquals(List.of(Lock.of(world.andKey(SERVER).andKey(Worlds.IDENTITY), 2)), start.locks());

        RunStart plain = SdkStarts.start(HostWorlds.none(), "web:game.example");
        Scope own = Scope.of(GameAxis.WORLD, "web:game.example");
        assertEquals(List.of(Lock.of(own.andKey(Worlds.IDENTITY), 1)), plain.locks(),
                "by default one session is one account, one run");
    }
}
