// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.values.SdkValues;

import java.util.List;
import java.util.Optional;

/**
 * A screen's or a group's Java read as the bot wrote it (2026-12-14, plan {@code 2026-12-14-tools-read-expr-parts.md}
 * phase 1): its setup's calls and each field as an {@link Expr}, never evaluated, so a part written by a lambda or a
 * method of the bot reads as well as one built of values.
 */
public final class ScreenExprs {

    /** What a screen's or a group's field is, in the order a field is tried: an input, a readout, a mark, an action. */
    private static final List<Class<?>> PART_KINDS = List.of(Input.class, Readout.class, Mark.class, Do.class);

    private ScreenExprs() {}

    /** Screen {@code constant}'s setup as written; empty when the bot declares no such screen or the host reads none. */
    public static Optional<Expr<Setup>> setup(PluginValues values, String constant) {
        return values.open(SdkValues.SCREEN_MAP, Member.of(constant)).flatMap(ctx -> read(ctx, Setup.class));
    }

    /** Group {@code constant}'s setup as written; empty when the bot declares no such group or the host reads none. */
    public static Optional<Expr<GroupSetup>> groupSetup(PluginValues values, String constant) {
        return values.open(SdkValues.GROUPS, Member.of(constant)).flatMap(ctx -> read(ctx, GroupSetup.class));
    }

    /**
     * Field {@code member} of the screens or groups {@code set} as written: an input, a readout, a mark or an action,
     * as the first of them its factory makes; empty when the host reads none of them there. A field the host keeps
     * as written (a name, a lambda) is none of them, and one written another way than a call of its kind's factory
     * reads as the first kind tried.
     */
    public static Optional<Expr<?>> part(PluginValues values, ManagedValue<?> set, Member member) {
        Optional<ValueContext> ctx = values.open(set, member);
        if (ctx.isEmpty()) return Optional.empty();
        for (Class<?> kind : PART_KINDS) {
            Optional<? extends Expr<?>> read = read(ctx.get(), kind).filter(expr -> !expr.kept());
            if (read.isPresent()) return Optional.of(read.get());
        }
        return Optional.empty();
    }

    /** {@code ctx}'s expression as a {@code type}; empty when it is another or the host reads none. */
    static <T> Optional<Expr<T>> read(ValueContext ctx, Class<T> type) {
        try {
            Expr<T> expr = ctx.expression(type);
            return type.isAssignableFrom(expr.type()) ? Optional.of(expr) : Optional.empty();
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }
}
