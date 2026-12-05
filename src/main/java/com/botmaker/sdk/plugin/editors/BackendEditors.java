// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.Pills;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import javafx.scene.Node;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The picks of where and how the game runs (2026-11-30): {@code gameRunsIn()}, {@code displayBackend()} and
 * {@code inputBackend()}, each a pill of its enum's constants said by their display names, where the Parameters window
 * showed {@code BotSettings.Where.PRIVATE_DISPLAY} as Java because nothing declared the enums.
 */
public final class BackendEditors {

    private BackendEditors() {}

    public static Node where(ValueContext ctx) {
        return pick(ctx, BotSettings.Where.class, BotSettings.Where::displayName);
    }

    public static Node referenceVersion(ValueContext ctx) {
        return pick(ctx, ReferenceVersion.class, ReferenceVersion::displayName);
    }

    public static Node displayBackend(ValueContext ctx) {
        return pick(ctx, BotSettings.DisplayBackend.class, BotSettings.DisplayBackend::displayName);
    }

    public static Node inputBackend(ValueContext ctx) {
        return pick(ctx, BotSettings.InputBackend.class, BotSettings.InputBackend::displayName);
    }

    /** A pill naming the held constant, its menu every constant of {@code type}; a pick writes it. */
    private static <E extends Enum<E>> Node pick(ValueContext ctx, Class<E> type, Function<E, String> said) {
        E held = ctx.value(type).orElse(type.getEnumConstants()[0]);
        MenuButton pill = Pills.bare(said.apply(held));
        Pills.onOpen(pill, () -> {
            List<MenuItem> items = new ArrayList<>();
            for (E constant : type.getEnumConstants()) {
                items.add(Pills.item(said.apply(constant), () -> {
                    Optional<String> refused = ctx.write(constant);
                    if (refused.isPresent()) {
                        if (ctx.services() != null) ctx.services().status(refused.get());
                        return;
                    }
                    pill.setText(said.apply(constant));
                }));
            }
            return items;
        });
        return pill;
    }
}
