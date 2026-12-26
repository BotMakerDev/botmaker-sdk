// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Setup;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The screen map as its rules ({@link MapLaws}) read it, whoever read it: a run off its evaluated screens, the editor
 * off the bot's Java as written (plan {@code 2026-12-16-map-laws-split.md}). Each part and each way in is held as its
 * reader holds it, {@code P} and {@code W}, which the rules carry and never look inside.
 *
 * @param screens the screens by constant, in the order the bot declares them
 * @param groups  the groups by constant
 * @param close   whether the game has a usual close button, which a screen with no way back of its own leaves by
 * @param <P>     how a part is held: an {@code Input}, an {@code Expr}
 * @param <W>     how a way in is held: a {@code Way}, the editor's {@code WayIn}
 */
public record MapForm<P, W>(Map<String, ScreenForm<P, W>> screens, Map<String, GroupForm<P>> groups, boolean close) {

    public MapForm {
        screens = Collections.unmodifiableMap(new LinkedHashMap<>(screens));
        groups = Collections.unmodifiableMap(new LinkedHashMap<>(groups));
    }

    public Optional<ScreenForm<P, W>> screen(String constant) {
        return constant == null ? Optional.empty() : Optional.ofNullable(screens.get(constant));
    }

    /** The part {@code at} names; empty when the map holds none. */
    public Optional<PartForm<P>> part(InputAt at) {
        return at.screen().isPresent() ? screen(at.screen().get()).map(s -> s.parts().get(at.part()))
                : at.part().group().map(groups::get).map(g -> g.parts().get(at.part().field()));
    }

    /** What a part is, as far as the rules tell parts apart. */
    public enum Kind {
        BUTTON, FIELD, STRIP, TREE, AREA, CUSTOM, KEY, INPUT,
        /** No input: a mark, a readout, an action. */
        OTHER;

        public boolean input() {
            return this != OTHER;
        }

        /** Whether it holds buttons among its members: a strip, an area or a tree. */
        public boolean holder() {
            return this == STRIP || this == TREE || this == AREA;
        }
    }

    /**
     * One part of a screen or a group.
     *
     * @param held    the part as its reader holds it
     * @param kind    what it is
     * @param traits  what it says of itself; {@link PartTraits#NONE} for no input
     * @param members the ids of the pictures a holder holds, an area's anchor aside; empty for any other part
     * @param escape  whether it is the Escape key alone
     */
    public record PartForm<P>(P held, Kind kind, PartTraits traits, List<String> members, boolean escape) {

        public PartForm {
            members = List.copyOf(members);
        }
    }

    /**
     * One way into a screen.
     *
     * @param via         the input it goes through; empty for a way on its own, or an input built in place
     * @param after       the screen it follows by itself; empty for a way through an input
     * @param conditioned whether it needs a copy, a look or a condition ({@code .pick}, {@code .whenLooks}, {@code .when})
     * @param held        the way as its reader holds it
     */
    public record WayForm<W>(Optional<InputAt> via, Optional<String> after, boolean conditioned, W held) {

        public boolean onItsOwn() {
            return after.isPresent();
        }
    }

    /**
     * A screen.
     *
     * @param said     whether its way in is said by {@code from}, {@code after} or {@code fromWay}: its first way
     * @param back     the input that leaves it, its own or a group's; empty when none is named
     * @param inPlace  its way back built in place, which no {@link InputAt} names, as held; empty for none
     * @param backTo   the screen its way out lands on; empty for the screen that opened it
     * @param panelOf  the screen it is a panel of; empty for one of its own
     * @param selected its selected tab; empty for none
     * @param loads    how long the screen after it may take to show ({@code Setup.loadTime})
     * @param takes    how long it takes to show once its way in is done; empty while not measured
     */
    public record ScreenForm<P, W>(String constant, boolean overlay, boolean start, boolean tab, boolean allCut,
                                   Map<PartKey, PartForm<P>> parts, List<String> groups, List<WayForm<W>> ways,
                                   boolean said, Optional<InputAt> back, Optional<P> inPlace, Optional<String> backTo,
                                   Optional<String> panelOf, Optional<InputAt> selected, Duration loads,
                                   Optional<Duration> takes) {

        public ScreenForm {
            parts = Collections.unmodifiableMap(new LinkedHashMap<>(parts));
            groups = List.copyOf(groups);
            ways = List.copyOf(ways);
            loads = loads == null ? Setup.LOADS : loads;
        }

        /** The way it was made known by; empty for one reached by {@code alsoFrom}'s alone. */
        public Optional<WayForm<W>> from() {
            return said && !ways.isEmpty() ? Optional.of(ways.getFirst()) : Optional.empty();
        }

        /** Its own parts by field, in order, its groups' aside. */
        public Map<String, PartForm<P>> own() {
            Map<String, PartForm<P>> own = new LinkedHashMap<>();
            parts.forEach((key, part) -> {
                if (key.group().isEmpty()) own.put(key.field(), part);
            });
            return own;
        }
    }

    /**
     * A group.
     *
     * @param back its way back's field, one of its own parts; empty for none, and for a button of another group
     */
    public record GroupForm<P>(String constant, Map<String, PartForm<P>> parts, Optional<String> back) {

        public GroupForm {
            parts = Collections.unmodifiableMap(new LinkedHashMap<>(parts));
        }
    }
}
