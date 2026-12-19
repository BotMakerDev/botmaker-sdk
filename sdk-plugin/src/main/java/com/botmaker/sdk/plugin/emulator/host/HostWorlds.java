// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.host;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * The worlds of this PC's launch targets (plan {@code 2026-12-04-params-variants.md} phase 5d): the
 * {@link SdkHostValues#WORLDS} value, one row per launch target that is in a world of several or has a rule of its own.
 * A target with no row is its own world, under the default rule. Read and changed through
 * {@code plugin.emulator.worlds.Worlds}.
 *
 * @param list the rows, each target once
 */
public record HostWorlds(List<Member> list) {

    public HostWorlds {
        list = list == null ? List.of() : list.stream().filter(Objects::nonNull).toList();
    }

    public static HostWorlds of(Member... members) {
        return new HostWorlds(members == null ? List.of() : Arrays.asList(members));
    }

    public static HostWorlds none() {
        return new HostWorlds(List.of());
    }

    /**
     * One launch target's world and that world's session rule, which every row of the world repeats.
     *
     * @param target   the launch target's spec, {@code emu-app:com.game}
     * @param world    the world's id, a target of it at first
     * @param keys     the key types a session is one of, binary names separated by spaces; empty for the run's identity
     * @param capacity how many live runs one session admits, one at least
     */
    public record Member(String target, String world, String keys, int capacity) {
        public Member {
            target = target == null ? "" : target.strip();
            world = world == null || world.isBlank() ? target : world.strip();
            keys = keys == null ? "" : String.join(" ", keys.strip().split("\\s+")).strip();
            capacity = Math.max(1, capacity);
        }
    }
}
