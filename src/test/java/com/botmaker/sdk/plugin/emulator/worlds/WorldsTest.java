// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.worlds;

import com.botmaker.sdk.plugin.emulator.host.HostWorlds;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The worlds of this PC's launch targets (plan {@code 2026-12-04-params-variants.md} phase 5d). */
class WorldsTest {

    private static final String ANDROID = "emu-app:com.game";
    private static final String PC = "pc-app:game.exe";
    private static final String WEB = "web:game.example";
    private static final String SERVER = "com.game.Shapes$Server";

    @Test
    void targetInNoneIsItsOwnWorld() {
        Worlds.World world = Worlds.of(HostWorlds.none(), ANDROID);

        assertEquals(new Worlds.World(ANDROID, List.of(ANDROID), List.of(Worlds.IDENTITY), 1), world);
        assertEquals(List.of(), Worlds.all(HostWorlds.none()));
    }

    @Test
    void linkMerges() {
        HostWorlds ruled = Worlds.rule(HostWorlds.none(), ANDROID, List.of(SERVER), 2);
        HostWorlds linked = Worlds.link(ruled, ANDROID, PC);

        Worlds.World world = Worlds.of(linked, PC);
        assertEquals(new Worlds.World(ANDROID, List.of(ANDROID, PC), List.of(SERVER), 2), world,
                "the first's id and rule are kept");
        assertEquals(world, Worlds.of(linked, ANDROID));
        assertEquals(List.of(ANDROID, PC, WEB), Worlds.of(Worlds.link(linked, PC, WEB), WEB).targets(),
                "a third joins the same world");
        assertSame(linked, Worlds.link(linked, PC, ANDROID), "linking one world to itself changes nothing");
    }

    @Test
    void unlinkSplits() {
        HostWorlds three = Worlds.link(Worlds.link(Worlds.rule(HostWorlds.none(), ANDROID, List.of(SERVER), 2),
                ANDROID, PC), ANDROID, WEB);

        HostWorlds split = Worlds.unlink(three, ANDROID);

        assertEquals(new Worlds.World(ANDROID, List.of(ANDROID), List.of(SERVER), 2), Worlds.of(split, ANDROID),
                "the target leaving keeps a copy of the rule");
        assertEquals(new Worlds.World(PC, List.of(PC, WEB), List.of(SERVER), 2), Worlds.of(split, WEB),
                "the world left takes its first other target's id");
        assertEquals(Worlds.of(split, PC), Worlds.of(split, WEB));
    }

    @Test
    void sessionRuleIsData() {
        HostWorlds ruled = Worlds.rule(HostWorlds.none(), ANDROID, List.of(SERVER, Worlds.IDENTITY), 3);

        assertEquals(List.of(new HostWorlds.Member(ANDROID, ANDROID, SERVER + " " + Worlds.IDENTITY, 3)), ruled.list());
        assertEquals(List.of(SERVER, Worlds.IDENTITY),
                Worlds.of(Worlds.rule(ruled, ANDROID, List.of(SERVER, SERVER, "a b", Worlds.IDENTITY), 3), ANDROID)
                        .keys(), "each key once, and no name a lock refuses");
        assertEquals(HostWorlds.none(), Worlds.rule(ruled, ANDROID, List.of(), 1),
                "back to the default rule, a world of one target needs no row");
    }
}
