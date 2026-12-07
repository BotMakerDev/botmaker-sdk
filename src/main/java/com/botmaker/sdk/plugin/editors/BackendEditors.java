// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.Pills;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.internal.bot.SdkValues;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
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

    public static Node gameUpdates(ValueContext ctx) {
        return pick(ctx, GameUpdates.class, GameUpdates::displayName);
    }

    /** A game version the map was made on, said as it is: BotMaker writes it, the author does not (2026-12-06). */
    public static Node gameVersion(ValueContext ctx) {
        return new Label(ctx.value(GameVersion.class).map(GameVersion::toString).orElse("no version"));
    }

    /** The renderer pill, and below it, while {@code FAST} is held, what that costs ({@link Renderer#FAST_WARNING}). */
    public static Node renderer(ValueContext ctx) {
        Label warning = new Label(Renderer.FAST_WARNING);
        warning.setWrapText(true);
        warning.getStyleClass().add("dialog-hint-text");
        Consumer<Renderer> shown = held -> {
            warning.setVisible(held == Renderer.FAST);
            warning.setManaged(held == Renderer.FAST);
        };
        shown.accept(ctx.value(Renderer.class).orElse(SdkValues.RENDERER.initial()));
        Node pill = pick(ctx, Renderer.class, Renderer::displayName, shown);
        return new VBox(4, pill, warning);
    }

    public static Node displayBackend(ValueContext ctx) {
        return pick(ctx, BotSettings.DisplayBackend.class, BotSettings.DisplayBackend::displayName);
    }

    public static Node inputBackend(ValueContext ctx) {
        return pick(ctx, BotSettings.InputBackend.class, BotSettings.InputBackend::displayName);
    }

    /** A pill naming the held constant, its menu every constant of {@code type}; a pick writes it. */
    private static <E extends Enum<E>> Node pick(ValueContext ctx, Class<E> type, Function<E, String> said) {
        return pick(ctx, type, said, written -> {});
    }

    /** {@link #pick(ValueContext, Class, Function)}, telling {@code picked} each constant written. */
    private static <E extends Enum<E>> Node pick(ValueContext ctx, Class<E> type, Function<E, String> said,
                                                 Consumer<E> picked) {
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
                    picked.accept(constant);
                }));
            }
            return items;
        });
        return pill;
    }
}
