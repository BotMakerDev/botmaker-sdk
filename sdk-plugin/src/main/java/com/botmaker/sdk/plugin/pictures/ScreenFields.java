// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.values.SdkValues;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * One screen's class edited field by field as the bot wrote it (2026-12-13, plan
 * {@code 2026-12-13-plugin-expressions.md} phase 4): each field read as an {@link Expr}, changed by method reference,
 * and written back so only what changed is rewritten, its other calls, the constants it names and its comments kept.
 *
 * <p>The edits are queued and {@link #write} makes them in the order {@link ScreenMapRead#write} keeps: changed fields,
 * then new ones, then the setup, then the fields gone, so a setup names only fields that are there. A field set to
 * another kind (a Button's field now a Strip) is removed and declared again, as its field type changes.
 */
public final class ScreenFields {

    private static final String HOLDER = "Screens";

    private final PluginValues values;
    private final String constant;
    private final Map<String, Expr<?>> changed = new LinkedHashMap<>();
    private final Map<String, Expr<?>> added = new LinkedHashMap<>();
    private final Set<String> removed = new LinkedHashSet<>();
    private Expr<Setup> setup;

    public ScreenFields(PluginValues values, String constant) {
        this.values = values;
        this.constant = constant;
    }

    /** The screen's constant, {@code HOME}. */
    public String constant() {
        return constant;
    }

    /**
     * Field {@code name} as it stands, with this edit's changes: empty when there is none, it is not a {@code type},
     * or it is written by hand in a way the grammar does not read.
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<Expr<T>> field(String name, Class<T> type) {
        Expr<?> queued = changed.containsKey(name) ? changed.get(name) : added.get(name);
        if (queued != null) return type.isAssignableFrom(queued.type()) ? Optional.of((Expr<T>) queued) : Optional.empty();
        if (removed.contains(name)) return Optional.empty();
        return values.open(SdkValues.SCREEN_MAP, Member.of(constant, name)).flatMap(ctx -> read(ctx, type));
    }

    /** The screen's setup as it stands, with this edit's change; empty when it is written by hand. */
    public Optional<Expr<Setup>> setup() {
        if (setup != null) return Optional.of(setup);
        return values.open(SdkValues.SCREEN_MAP, Member.of(constant)).flatMap(ctx -> read(ctx, Setup.class));
    }

    /** Field {@code name} written as {@code now}: in place when the screen has it, else declared last. */
    public ScreenFields set(String name, Expr<?> now) {
        removed.remove(name);
        if (has(name)) changed.put(name, now);
        else added.put(name, now);
        return this;
    }

    /** {@code part} declared as the screen's new field {@code name}, last in its class; one it has is changed. */
    public ScreenFields add(String name, Expr<?> part) {
        return set(name, part);
    }

    /** Field {@code name} taken off the screen; one it never had is only dropped from this edit. */
    public ScreenFields remove(String name) {
        changed.remove(name);
        added.remove(name);
        if (has(name)) removed.add(name);
        return this;
    }

    /** The screen's setup written as {@code now}, after every field it may name. */
    public ScreenFields setup(Expr<Setup> now) {
        setup = now;
        return this;
    }

    /** Whether nothing was queued. */
    public boolean unchanged() {
        return changed.isEmpty() && added.isEmpty() && removed.isEmpty() && setup == null;
    }

    /** Every queued edit made, in order. Empty when written, else the first why not. On the FX thread. */
    public Optional<String> write() {
        try {
            for (Map.Entry<String, Expr<?>> e : changed.entrySet()) {
                Optional<String> refused = writeField(e.getKey(), e.getValue());
                if (refused.isPresent()) return refused;
            }
            for (Map.Entry<String, Expr<?>> e : added.entrySet()) {
                Optional<String> refused = declare(e.getKey(), e.getValue());
                if (refused.isPresent()) return refused;
            }
            if (setup != null) {
                Optional<String> refused = values.open(SdkValues.SCREEN_MAP, Member.of(constant))
                        .map(ctx -> ctx.set(setup))
                        .orElse(Optional.of(HOLDER + "." + constant + "'s setup is written by hand, so it is left as "
                                + "it is."));
                if (refused.isPresent()) return refused;
            }
            for (String field : removed) {
                Optional<String> refused = values.remove(SdkValues.SCREEN_MAP, Member.of(constant, field));
                if (refused.isPresent()) return refused;
            }
            return Optional.empty();
        } finally {
            ScreenMapRead.forget();
        }
    }

    private Optional<String> writeField(String name, Expr<?> now) {
        Member member = Member.of(constant, name);
        Optional<Class<?>> kind = ScreenMapRead.part(values, member).map(Object::getClass);
        if (kind.isPresent() && !kind.get().isAssignableFrom(now.type()) && !now.type().isAssignableFrom(kind.get())) {
            // Another kind is another field type: declared again, by its name, at once.
            return values.remove(SdkValues.SCREEN_MAP, member).or(() -> declare(name, now));
        }
        return values.open(SdkValues.SCREEN_MAP, member)
                .map(ctx -> ctx.set(now))
                .orElse(Optional.of(HOLDER + "." + constant + "." + name + " is written by hand, so it is left as it"
                        + " is."));
    }

    @SuppressWarnings("unchecked")
    private Optional<String> declare(String name, Expr<?> part) {
        return declare((ManagedValue<Object>) (ManagedValue<?>) SdkValues.SCREEN_MAP, Member.of(constant, name), part);
    }

    /** {@code member = part;}: through a type variable, so the call is the {@link Expr} form, never the value's. */
    private <E> Optional<String> declare(ManagedValue<E> set, Member member, Expr<? extends E> part) {
        return values.add(set, member, part);
    }

    private boolean has(String name) {
        return values.open(SdkValues.SCREEN_MAP, Member.of(constant, name)).isPresent();
    }

    /** Whether the screen declares field {@code name} in a way the map does not read as a part: written by hand. */
    public boolean unread(String name) {
        return has(name) && field(name, ScreenPart.class).isEmpty();
    }

    /** {@code ctx}'s expression as a {@code type}; empty when it is another or the host reads none. */
    private static <T> Optional<Expr<T>> read(ValueContext ctx, Class<T> type) {
        try {
            Expr<T> expr = ctx.expression(type);
            return type.isAssignableFrom(expr.type()) ? Optional.of(expr) : Optional.empty();
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }
}
