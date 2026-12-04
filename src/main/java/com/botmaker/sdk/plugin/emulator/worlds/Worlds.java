// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.worlds;

import com.botmaker.bot.keys.Key;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.plugin.emulator.host.HostWorlds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The worlds of this PC's launch targets, read from and written to {@link HostWorlds} (plan
 * {@code 2026-12-04-params-variants.md} phase 5d): a world is launch targets that share accounts and data, each target
 * in exactly one, a target with no row its own. Its session rule says what one session of the game is: the key types
 * the bot's author made (by binary name), the run's identity when it names none, and how many live runs one
 * session admits. Pure: every change answers new worlds.
 */
public final class Worlds {

    /**
     * The key a world's session is one of when its rule names none: the run's identity, the bot's first parameter of a
     * {@link Key.Identity} type ({@link Account}, {@code GoogleAccount}).
     */
    public static final String IDENTITY = Key.Identity.class.getName();

    private Worlds() {}

    /**
     * One world.
     *
     * @param id       its id, what a run's scope and session lock name
     * @param targets  its launch targets' specs, one at least
     * @param keys     the key types one session is one of, binary names, one at least
     * @param capacity how many live runs one session admits
     */
    public record World(String id, List<String> targets, List<String> keys, int capacity) {
        public World {
            targets = List.copyOf(targets);
            // each once, and never a name with a space, which no binary name has: a lock refuses either
            List<String> named = keys.stream().filter(key -> !key.isBlank() && key.strip().equals(key)
                    && key.chars().noneMatch(Character::isWhitespace)).distinct().toList();
            keys = named.isEmpty() ? List.of(IDENTITY) : named;
            capacity = Math.max(1, capacity);
        }
    }

    /** The world {@code target} is in: its row's, else its own, under the default rule. */
    public static World of(HostWorlds worlds, String target) {
        String spec = target == null ? "" : target.strip();
        for (HostWorlds.Member member : worlds.list()) {
            if (member.target().equals(spec)) return world(worlds, member.world());
        }
        return new World(spec, List.of(spec), List.of(), 1);
    }

    /** Every world some row names, in the rows' order. */
    public static List<World> all(HostWorlds worlds) {
        List<String> ids = worlds.list().stream().map(HostWorlds.Member::world).distinct().toList();
        return ids.stream().map(id -> world(worlds, id)).toList();
    }

    /**
     * {@code worlds} with {@code to}'s world merged into {@code from}'s: every target of both in one world, under
     * {@code from}'s id and rule. Nothing changes when they are one already.
     */
    public static HostWorlds link(HostWorlds worlds, String from, String to) {
        World kept = of(worlds, from);
        World joined = of(worlds, to);
        if (kept.id().equals(joined.id())) return worlds;
        List<String> targets = new ArrayList<>(kept.targets());
        joined.targets().stream().filter(target -> !targets.contains(target)).forEach(targets::add);
        return with(worlds, new World(kept.id(), targets, kept.keys(), kept.capacity()), joined.id());
    }

    /**
     * {@code worlds} with {@code target} in a world of its own, a copy of its old world's rule; the world it leaves
     * keeps its id, unless that was {@code target}, when it takes its first other target's.
     */
    public static HostWorlds unlink(HostWorlds worlds, String target) {
        World old = of(worlds, target);
        if (old.targets().size() < 2) return worlds;
        List<String> left = old.targets().stream().filter(each -> !each.equals(target)).toList();
        String leftId = old.id().equals(target) ? left.getFirst() : old.id();
        HostWorlds without = with(worlds, new World(leftId, left, old.keys(), old.capacity()), old.id());
        return with(without, new World(target, List.of(target), old.keys(), old.capacity()), null);
    }

    /** {@code worlds} with the session rule of {@code target}'s world set to {@code keys} and {@code capacity}. */
    public static HostWorlds rule(HostWorlds worlds, String target, List<String> keys, int capacity) {
        World world = of(worlds, target);
        List<String> named = keys.stream().map(String::strip).filter(key -> !key.isEmpty()).toList();
        return with(worlds, new World(world.id(), world.targets(), named, capacity), world.id());
    }

    // ---- rows ----

    private static World world(HostWorlds worlds, String id) {
        List<HostWorlds.Member> rows = worlds.list().stream().filter(member -> member.world().equals(id)).toList();
        HostWorlds.Member first = rows.getFirst();
        return new World(id, rows.stream().map(HostWorlds.Member::target).toList(), keys(first.keys()),
                first.capacity());
    }

    private static List<String> keys(String written) {
        return written.isEmpty() ? List.of() : Arrays.asList(written.split(" "));
    }

    /**
     * {@code worlds} with {@code world}'s rows in place of those of {@code replaced} and of any target of it; a world
     * of one target under the default rule needs no row.
     */
    private static HostWorlds with(HostWorlds worlds, World world, String replaced) {
        List<HostWorlds.Member> out = new ArrayList<>();
        boolean placed = false;
        List<HostWorlds.Member> rows = rows(world);
        for (HostWorlds.Member member : worlds.list()) {
            boolean gone = member.world().equals(replaced) || world.targets().contains(member.target());
            if (!gone) {
                out.add(member);
            } else if (!placed) {
                out.addAll(rows);
                placed = true;
            }
        }
        if (!placed) out.addAll(rows);
        return new HostWorlds(out);
    }

    private static List<HostWorlds.Member> rows(World world) {
        boolean plain = world.targets().size() == 1 && world.keys().equals(List.of(IDENTITY)) && world.capacity() == 1;
        if (plain) return List.of();
        String keys = world.keys().equals(List.of(IDENTITY)) ? "" : String.join(" ", world.keys());
        return world.targets().stream()
                .map(target -> new HostWorlds.Member(target, world.id(), keys, world.capacity())).toList();
    }
}
