// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.screens.PartKey;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * The bot's screen map as the editor reads it (2026-12-14, plan {@code 2026-12-14-tools-read-expr-parts.md} phase 1):
 * which screens and groups there are, each one's parts, its ways in and its way out, read off the {@link Expr}s the bot
 * wrote ({@link MapShapes#read}), never evaluated. A run walks its own {@code ScreenGraph} of real screens; an editor
 * reads this one, so a way written by a lambda or a method of the bot is a part like any other.
 *
 * @param screens the screens by constant, {@code HOME}, in the order the bot declares them
 * @param groups  the groups by constant, {@code NAV_BAR}, in the order the bot declares them
 */
public record MapShape(Map<String, ScreenShape> screens, Map<String, GroupShape> groups) {

    public MapShape {
        screens = Collections.unmodifiableMap(new LinkedHashMap<>(screens));
        groups = Collections.unmodifiableMap(new LinkedHashMap<>(groups));
    }

    /** No screen and no group: a bot whose map the host cannot read. */
    public static final MapShape EMPTY = new MapShape(Map.of(), Map.of());

    /** Screen {@code constant}; empty when the bot declares none of that name. */
    public Optional<ScreenShape> screen(String constant) {
        return Optional.ofNullable(screens.get(constant));
    }

    /** The screens showing group {@code group}, in the map's order. */
    public List<String> showing(String group) {
        return screens.values().stream().filter(screen -> screen.groups().contains(group))
                .map(ScreenShape::constant).toList();
    }

    /**
     * The screens {@code way} leads from: the screen its input is on or the one it follows, else every screen showing
     * its input's group; none for an input the bot builds in place.
     */
    public List<String> from(WayIn way) {
        Optional<String> screen = way.from();
        if (screen.isPresent()) return List.of(screen.get());
        return way.via().flatMap(input -> input.part().group()).map(this::showing).orElse(List.of());
    }

    /**
     * An input as the bot names it: a screen's own field, {@code Screens.HOME.market}, or a group's part,
     * {@code Groups.NAV_BAR.home}, which every screen showing the group holds.
     *
     * @param screen the screen whose field it is; empty for a group's part
     * @param part   the field, its group's when it is one
     */
    public record InputAt(Optional<String> screen, PartKey part) {

        /** Screen {@code screen}'s own field {@code field}. */
        public static InputAt of(String screen, String field) {
            return new InputAt(Optional.of(screen), PartKey.own(field));
        }

        /** Group {@code group}'s part {@code field}. */
        public static InputAt ofGroup(String group, String field) {
            return new InputAt(Optional.empty(), PartKey.of(group, field));
        }
    }

    /**
     * One way into a screen, as its setup writes it: {@code from(HOME.market)}, {@code after(LOADING)}, a
     * {@code fromWay(…)} or one of {@code alsoFrom(…)}, with the pick, looks and condition its calls give it.
     *
     * @param via     the input it goes through; empty for a way on its own, or an input the bot builds in place
     * @param after   the screen it follows by itself, with no input; empty for a way through an input
     * @param written the way as one expression, {@code Way.of(HOME.market).when(Bot::eventOn)}
     */
    public record WayIn(Optional<InputAt> via, Optional<String> after, Expr<Way> written) {

        /** The screen it leads from, when one says it: its input's screen, or the screen it follows. */
        public Optional<String> from() {
            return via.flatMap(InputAt::screen).or(() -> after);
        }

        /** Whether it has no input: the screen follows {@link #after} by itself. */
        public boolean onItsOwn() {
            return after.isPresent();
        }

        /** The method answering whether it leads here now, as written ({@code Bot::eventOn}, a lambda); empty for always. */
        public Optional<Expr<BooleanSupplier>> when() {
            return written.arg(SetupExprs.WAY_WHEN);
        }
    }

    /**
     * A screen of the map.
     *
     * @param constant its constant, {@code HOME}
     * @param setup    its setup as written; empty when the host reads none
     * @param parts    its own fields, then the parts of each group it shows, by {@link PartKey}
     * @param groups   the groups it shows, {@code .has(List.of(NAV_BAR))}, in order
     * @param ways     its ways in, {@code from} or {@code after} first, then {@code alsoFrom}'s
     * @param back     the input that leaves it, its own or a group's; empty when none is written
     * @param backTo   the screen its way out lands on; empty for the screen that opened it
     * @param panelOf  the screen it is a panel of; empty for a screen of its own
     */
    public record ScreenShape(String constant, Optional<Expr<Setup>> setup, Map<PartKey, Expr<?>> parts,
                              List<String> groups, List<WayIn> ways, Optional<InputAt> back, Optional<String> backTo,
                              Optional<String> panelOf) {

        public ScreenShape {
            parts = Collections.unmodifiableMap(new LinkedHashMap<>(parts));
            groups = List.copyOf(groups);
            ways = List.copyOf(ways);
        }

        /** Whether its setup calls {@code popup()}. */
        public boolean popup() {
            return setup.map(s -> s.has(Setup::popup)).orElse(false);
        }

        /** Whether its setup calls {@code start()}: the screen the game opens on. */
        public boolean start() {
            return setup.map(s -> s.has(Setup::start)).orElse(false);
        }

        /** Whether its setup calls {@code tab()}. */
        public boolean tab() {
            return setup.map(s -> s.has(Setup::tab)).orElse(false);
        }
    }

    /**
     * A group of the map.
     *
     * @param constant its constant, {@code NAV_BAR}
     * @param setup    its setup as written; empty when the host reads none
     * @param parts    its fields by name
     * @param back     its part that leaves every screen showing it and naming no way out of its own; empty for none
     */
    public record GroupShape(String constant, Optional<Expr<GroupSetup>> setup, Map<String, Expr<?>> parts,
                             Optional<String> back) {

        public GroupShape {
            parts = Collections.unmodifiableMap(new LinkedHashMap<>(parts));
        }
    }
}
