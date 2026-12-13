// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.vision.TemplateNames;

import java.util.Locale;
import java.util.Optional;

/**
 * The bot's own names as the arguments of an SDK edit (2026-12-13, plan {@code 2026-12-13-plugin-expressions.md}
 * phase 4): a picture as its {@code Pictures} constant, a screen's field as {@code Screens.HOME.ok}, so the bot keeps
 * naming them rather than an equal value built in place.
 */
public final class SdkExprs {

    private SdkExprs() {}

    /**
     * The bot's picture {@code name} as its {@code Pictures} constant names it; the file's own picture when the bot
     * declares none.
     */
    public static Expr<ImageTemplate> picture(StudioServices services, String name) {
        String constant = TemplateNames.constantFor(name.toLowerCase(Locale.ROOT));
        return named(services, ImageTemplate.class, "Pictures." + constant)
                .orElseGet(() -> Expr.of(new ImageTemplate(TemplateNames.pathFor(name))));
    }

    /** {@code screen}'s field {@code field} as the bot names it, {@code Screens.HOME.ok}; empty when it has none. */
    public static Optional<Expr<Input>> input(StudioServices services, String screen, String field) {
        return named(services, Input.class, "Screens." + screen + "." + field);
    }

    /** The bot's constant of {@code type} whose label is {@code label}. */
    private static <T> Optional<Expr<T>> named(StudioServices services, Class<T> type, String label) {
        return services.constants(type).stream()
                .filter(expr -> expr.label().filter(label::equals).isPresent())
                .findFirst();
    }
}
