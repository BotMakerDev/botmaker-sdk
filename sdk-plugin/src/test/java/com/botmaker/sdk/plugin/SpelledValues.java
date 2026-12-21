// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.internal.values.SdkValues;

import java.util.List;
import java.util.Optional;

/**
 * A test host's {@link PluginValues} kept by spelling — a value's id, a member as {@code "Group.NAME"} — as Studio's
 * own keeps them: each typed operation calls the spelled one a fake overrides, so a fake records and answers in the
 * strings a test asserts on. A spelled operation a fake leaves alone answers what a host with no source tree does.
 */
public abstract class SpelledValues implements PluginValues {

    public abstract Optional<ValueContext> open(String id);

    public Optional<String> create(String id) { return Optional.of(NO_SOURCE_TREE); }

    public List<String> members(String id) { return List.of(); }

    /**
     * The constant of the set {@code id} that {@code named} names, spelled {@code "HOME.market"}: off its label as
     * {@link TestNames} writes the bot's constants, {@code Screens.HOME.market}, the class carrying {@code id} first —
     * a test host's own reading, where a real one resolves the node. Empty for a label naming another set's.
     */
    public Optional<String> member(String id, Expr<?> named) {
        String holder = id.equals(SdkValues.SCREEN_MAP.id()) ? "Screens."
                : id.equals(SdkValues.GROUPS.id()) ? "Groups."
                : id.equals(SdkValues.GOALS.id()) ? "Goals." : null;
        return named.label().filter(label -> holder != null && label.startsWith(holder))
                .map(label -> label.substring(holder.length()))
                .filter(spelled -> members(id).contains(spelled) || groups(id).contains(spelled));
    }

    public Optional<ValueContext> open(String id, String member) { return Optional.empty(); }

    public Optional<String> add(String id, String member, Object value) { return Optional.of(NO_SOURCE_TREE); }

    public List<Use> uses(String id, String member) { return List.of(); }

    public Optional<String> rename(String id, String member, String newName) { return Optional.of(NO_SOURCE_TREE); }

    public Optional<String> repoint(String id, String member, String replacement, String note) {
        return Optional.of(NO_SOURCE_TREE);
    }

    public Optional<String> remove(String id, String member) { return Optional.of(NO_SOURCE_TREE); }

    public Optional<String> moveBefore(String id, String member, String before) { return Optional.of(NO_SOURCE_TREE); }

    public List<String> groups(String id) { return List.of(); }

    public Optional<String> addGroup(String id, String group, List<String> constants) {
        return Optional.of(NO_SOURCE_TREE);
    }

    public Optional<String> renameGroup(String id, String group, String newName) { return Optional.of(NO_SOURCE_TREE); }

    public Optional<String> removeGroup(String id, String group) { return Optional.of(NO_SOURCE_TREE); }

    /** A class of the set {@code id} as its constant {@code member}, its setup {@code setup}. */
    public Optional<String> addClass(String id, String member, Expr<?> setup) { return Optional.of(NO_SOURCE_TREE); }

    /** The methods returning {@code group} of the set {@code id}; both {@code null} for the {@code void} ones. */
    public List<String> methods(String id, String group) { return List.of(); }

    /** As {@link #methods(String, String)}: both {@code null} for a {@code void} method. */
    public MethodWrite createMethod(String id, String group, String className, String method) {
        return new MethodWrite(null, NO_SOURCE_TREE);
    }

    @Override public final Optional<ValueContext> open(ManagedValue<?> value) { return open(value.id()); }

    @Override public final Optional<String> create(ManagedValue<?> value) { return create(value.id()); }

    @Override public final List<Member> members(ManagedValue<?> set) {
        return members(set.id()).stream().flatMap(spelled -> Member.read(spelled).stream()).toList();
    }

    @Override public final Optional<Member> member(ManagedValue<?> set, Expr<?> named) {
        return named == null ? Optional.empty() : member(set.id(), named).flatMap(Member::read);
    }

    @Override public final Optional<ValueContext> open(ManagedValue<?> set, Member member) {
        return open(set.id(), member.toString());
    }

    @Override public final <E> Optional<String> add(ManagedValue<E> set, Member member, E value) {
        return add(set.id(), member.toString(), value);
    }

    /**
     * A constant added as an expression is recorded as the value it evaluates to, as the spelled {@code add} takes;
     * one with no value here (a bot's own enum constant in it) is refused: a fake whose test adds one keeps the
     * expression by overriding this.
     */
    @Override public <E> Optional<String> add(ManagedValue<E> set, Member member, Expr<? extends E> value) {
        try {
            return add(set.id(), member.toString(), value.value());
        } catch (Expr.Unreadable unread) {
            return Optional.of(unread.getMessage());
        }
    }

    @Override public final List<Use> uses(ManagedValue<?> set, Member member) {
        return uses(set.id(), member.toString());
    }

    @Override public final Optional<String> rename(ManagedValue<?> set, Member member, String newName) {
        return rename(set.id(), member.toString(), newName);
    }

    @Override public final Optional<String> repoint(ManagedValue<?> set, Member member, Member replacement,
                                                    String note) {
        return repoint(set.id(), member.toString(), replacement.toString(), note);
    }

    @Override public final Optional<String> remove(ManagedValue<?> set, Member member) {
        return remove(set.id(), member.toString());
    }

    @Override public final Optional<String> moveBefore(ManagedValue<?> set, Member member, Member before) {
        return moveBefore(set.id(), member.toString(), before.toString());
    }

    @Override public final List<String> groups(ManagedValue<?> set) { return groups(set.id()); }

    @Override public final Optional<String> addGroup(ManagedValue<?> set, String group, List<String> constants) {
        return addGroup(set.id(), group, constants);
    }

    @Override public final Optional<String> renameGroup(ManagedValue<?> set, String group, String newName) {
        return renameGroup(set.id(), group, newName);
    }

    @Override public final Optional<String> removeGroup(ManagedValue<?> set, String group) {
        return removeGroup(set.id(), group);
    }

    @Override public final Optional<String> addClass(ManagedValue<?> set, String member, Expr<?> setup) {
        return addClass(set.id(), member, setup);
    }

    @Override public final List<String> methods(ManagedValue<?> set, String group) {
        return methods(set.id(), group);
    }

    @Override public final List<String> methods(MethodShape shape) {
        return shape == MethodShape.VOID ? methods((String) null, null) : List.of();
    }

    @Override public final MethodWrite createMethod(ManagedValue<?> set, String group, String className,
                                                    String method) {
        return createMethod(set.id(), group, className, method);
    }

    @Override public final MethodWrite createMethod(MethodShape shape, String className, String method) {
        return shape == MethodShape.VOID ? createMethod((String) null, null, className, method)
                : new MethodWrite(null, NO_SOURCE_TREE);
    }
}
