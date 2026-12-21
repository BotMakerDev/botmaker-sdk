// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.TypeRef;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShapes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The bot's {@code Screens} and {@code Groups} as Java seeds, each read as a host reads it and never evaluated: what the
 * editor's map readers are tested on (plan 2026-12-14). A key is a constant, {@code HOME}, or a field,
 * {@code HOME.market}; its value the Java the bot writes there, in the map's order.
 */
public final class MapSeeds extends SpelledValues {

    private final Map<String, String> screens;
    private final Map<String, String> groups;
    private final Set<String> goals;

    public MapSeeds(Map<String, String> screens, Map<String, String> groups) {
        this(screens, groups, Set.of());
    }

    /** The map, and the constants of the bot's {@code Goals} a part may name, {@code Goals.GOLD}. */
    public MapSeeds(Map<String, String> screens, Map<String, String> groups, Set<String> goals) {
        this.screens = new LinkedHashMap<>(screens);
        this.groups = new LinkedHashMap<>(groups);
        this.goals = Set.copyOf(goals);
    }

    @Override
    public Optional<String> member(String id, Expr<?> named) {
        if (!id.equals(SdkValues.GOALS.id())) return super.member(id, named);
        return named.label().filter(label -> label.startsWith("Goals.")).map(label -> label.substring(6))
                .filter(goals::contains);
    }

    /** The map {@code screens} and {@code groups} write. */
    public static MapShape shape(Map<String, String> screens, Map<String, String> groups) {
        return MapShapes.read(new MapSeeds(screens, groups));
    }

    @Override
    public List<String> ids() {
        return List.of(SdkValues.SCREEN_MAP.id(), SdkValues.GROUPS.id());
    }

    @Override
    public Optional<ValueContext> open(String id) {
        return Optional.empty();
    }

    @Override
    public List<String> groups(String id) {
        return seeds(id).keySet().stream().filter(key -> !key.contains(".")).toList();
    }

    @Override
    public List<String> members(String id) {
        return seeds(id).keySet().stream().filter(key -> key.contains(".")).toList();
    }

    @Override
    public Optional<ValueContext> open(String id, String member) {
        String java = seeds(id).get(member);
        return java == null ? Optional.empty() : Optional.of(new Written(java));
    }

    private Map<String, String> seeds(String id) {
        return id.equals(SdkValues.SCREEN_MAP.id()) ? screens : id.equals(SdkValues.GROUPS.id()) ? groups : Map.of();
    }

    /** A value as the bot's Java holds it, read only as an expression: nothing here evaluates it whole. */
    private record Written(String java) implements ValueContext {

        @Override
        public TypeRef type() {
            return TypeRef.of(Object.class);
        }

        @Override
        public <T> Optional<T> value(Class<T> type) {
            throw new AssertionError("the map shape evaluated " + java);
        }

        @Override
        public Optional<String> set(Object value) {
            throw new AssertionError("the map shape wrote " + java);
        }

        @Override
        public <T> Expr<T> expression(Class<T> type) {
            return ObjectRow.read(type, java);
        }

        @Override
        public StudioServices services() {
            return null;
        }
    }
}
