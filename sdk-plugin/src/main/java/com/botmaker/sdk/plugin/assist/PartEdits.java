// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.pictures.PartExprs;

import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The 🗺 inspector's one writer of a part a screen shows (2026-12-08, spec {@code 2026-12-08-board-parts-design.md}):
 * a screen's own input is written into its screen, as {@link ScreenEdits#editInput} does, and a group's part into its
 * group, so every screen showing the group sees the change. Either way one step, which ↶ undoes.
 */
public final class PartEdits {

    private PartEdits() {}

    /**
     * {@code constant}'s part {@code key} as {@code change} makes it, read again first. A group's part written by hand
     * is refused, and so is a change that takes a group's part off (null): the group itself loses it. The answer says
     * what was written, or {@link ScreenEdits#NOT_WRITTEN} and why not.
     */
    public static String set(StudioServices services, String constant, PartKey key, UnaryOperator<Input> change) {
        return switch (key) {
            case PartKey.Own own -> {
                boolean[] off = {false};
                Optional<String> failed = ScreenEdits.editParts(services, constant, s -> {
                    Input now = change.apply(s.inputs().get(own.field()));
                    off[0] = now == null;
                    return off[0] ? s.withoutInput(own.field()) : s.withInput(own.field(), now);
                });
                yield failed.isEmpty() && off[0] ? own.field() + " is off " + constant + "." : said(failed, key);
            }
            case PartKey.OfGroup part -> {
                ScreenGraph graph = ScreenBook.read(services);
                Optional<Input> was = graph.input(constant, key);
                if (was.isEmpty()) yield ScreenEdits.NOT_WRITTEN + graph.shown(constant) + " shows no " + key + ".";
                Input now = change.apply(was.get());
                if (now == null) {
                    yield ScreenEdits.NOT_WRITTEN + key + " is a part of its group: take it off the group instead.";
                }
                if (now.getClass() != was.get().getClass()) {
                    yield ScreenEdits.NOT_WRITTEN + key + " is a part of its group: another kind of part is changed in "
                            + "the group's Java.";
                }
                // Written as the group wrote it, in only the calls saying what changed.
                yield edit(services, constant, part, Input.class,
                        x -> PartExprs.edited(services, x, was.get(), now).as(Input.class));
            }
        };
    }

    /**
     * {@code constant}'s part {@code key}, a {@code type}, as {@code change} edits it as the bot wrote it (2026-12-13):
     * only the calls it changes are rewritten, every other call, constant and comment kept. A screen's own part is
     * written into its screen, a group's into its group, as {@link #set} does. The answer says what was written, or
     * {@link ScreenEdits#NOT_WRITTEN} and why not. A change that cannot edit what it is given throws {@link Expr.Refused}.
     */
    public static <T extends Input> String edit(StudioServices services, String constant, PartKey key, Class<T> type,
                                                UnaryOperator<Expr<T>> change) {
        String none = constant + " shows no " + type.getSimpleName() + " " + key + " the map reads.";
        return switch (key) {
            case PartKey.Own own -> said(ScreenBook.edit(services, constant, fields -> {
                Optional<Expr<T>> was = fields.field(own.field(), type);
                if (was.isEmpty()) return Optional.of(none);
                try {
                    fields.set(own.field(), change.apply(was.get()));
                    return Optional.empty();
                } catch (Expr.Refused | IllegalArgumentException refused) {
                    return Optional.of(refused.getMessage());
                }
            }), key);
            case PartKey.OfGroup part -> {
                PluginValues values = services.pluginValues();
                Optional<String> byHand = byHand(values, key);
                if (byHand.isPresent()) yield ScreenEdits.NOT_WRITTEN + byHand.get();
                yield said(ScreenBook.step(services, "Edit " + key, () -> values
                        .open(SdkValues.GROUPS, Member.of(part.constant(), part.field()))
                        .flatMap(ctx -> expression(ctx, type).map(was -> {
                            try {
                                return ctx.set(change.apply(was));
                            } catch (Expr.Refused | IllegalArgumentException refused) {
                                return Optional.of(refused.getMessage());
                            }
                        }))
                        .orElse(Optional.of(none))), key);
            }
        };
    }

    /** {@code ctx}'s expression as a {@code type}; empty when it is another or the host reads none. */
    private static <T> Optional<Expr<T>> expression(ValueContext ctx, Class<T> type) {
        try {
            Expr<T> expr = ctx.expression(type);
            return type.isAssignableFrom(expr.type()) ? Optional.of(expr) : Optional.empty();
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    /** Why the inspector only reads {@code key}:a group's part written by hand, or no source tree; empty when written. */
    public static Optional<String> byHand(PluginValues values, PartKey key) {
        if (!(key instanceof PartKey.OfGroup part)) return Optional.empty();
        if (values == null) return Optional.of("Studio has no source tree open.");
        return GroupEdits.writable(values, part) ? Optional.empty()
                : Optional.of("It can be looked at here, not changed: it was written by hand in "
                        + "the bot's code. To change it, open the code at Groups." + key + ".");
    }

    private static String said(Optional<String> failed, PartKey key) {
        return failed.map(why -> ScreenEdits.NOT_WRITTEN + why).orElse("Noted: " + key + ".");
    }
}
