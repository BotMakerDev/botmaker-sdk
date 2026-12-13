// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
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

    /**
     * {@code input} as the bot names it: a screen's field {@code Screens.HOME.ok}, a group's part {@code
     * Groups.NAV_BAR.home}. The reference itself when the bot has no such constant yet (a field declared in the same
     * edit), which the host writes by its name too.
     */
    public static Expr<Input> reference(StudioServices services, Input input) {
        InputName name = BotConstants.inputName(input);
        if (name == null) return Expr.of(input);
        return input(services, name.screen(), name.field())
                .or(() -> named(services, Input.class, "Groups." + name.screen() + "." + name.field()))
                .orElseGet(() -> Expr.of(input));
    }

    /** {@code words} as the bot's {@code Texts} constant holding them; the words themselves when it has none. */
    public static Expr<Words> text(StudioServices services, Words words) {
        return services.constants(Words.class).stream()
                .filter(expr -> expr.label().filter(l -> l.startsWith("Texts.")).isPresent() && holds(expr, words))
                .findFirst().orElseGet(() -> Expr.of(words));
    }

    private static <T> boolean holds(Expr<T> expr, T value) {
        try {
            return value.equals(expr.value());
        } catch (Expr.Unreadable unread) {
            return false;
        }
    }

    /** The bot's element {@code name} as its constant {@code Elements.NAME}; empty when it has none. */
    public static Optional<Expr<Element>> element(StudioServices services, String name) {
        return name == null ? Optional.empty() : named(services, Element.class, "Elements." + name);
    }

    /** {@code element} as the bot's {@code Elements} constant holding it; the element itself when it has none. */
    public static Expr<Element> element(StudioServices services, Element element) {
        return services.constants(Element.class).stream()
                .filter(expr -> expr.label().filter(l -> l.startsWith("Elements.")).isPresent() && holds(expr, element))
                .findFirst().orElseGet(() -> Expr.of(element));
    }

    /** {@code screen} as the bot names it, {@code Screens.HOME}; the reference itself when it has no such constant. */
    public static Expr<Screen> screen(StudioServices services, Screen screen) {
        String name = BotConstants.screenName(screen);
        return name == null ? Expr.of(screen)
                : named(services, Screen.class, "Screens." + name).orElseGet(() -> Expr.of(screen));
    }

    /** The screen constant {@code name}, {@code HOME}, as the bot names it. */
    public static Expr<Screen> screen(StudioServices services, String name) {
        return screen(services, BotConstants.screen(name));
    }

    /** {@code group} as the bot names it, {@code Groups.NAV_BAR}; the reference itself when it has no such constant. */
    public static Expr<Group> group(StudioServices services, Group group) {
        String name = BotConstants.groupName(group);
        return name == null ? Expr.of(group)
                : named(services, Group.class, "Groups." + name).orElseGet(() -> Expr.of(group));
    }

    /**
     * {@code pick}, of a mode the pad sets, as the factory call that builds it: {@code Pick.nth(2, Order.WEST)}. A pick
     * is built by its calls, so the host writes it from them (2026-12-13).
     */
    public static Expr<Pick> pick(Pick pick) {
        return switch (pick.mode()) {
            case NTH -> Expr.call(Pick::nth, Expr.of(pick.nth()), Expr.of(pick.order()));
            case EACH -> Expr.call(Pick::each, Expr.of(pick.order()));
            case UNTIL_NONE -> Expr.call(Pick::untilNone);
            default -> pick.order() == Order.NORTH ? Expr.call(Pick::first)
                    : Expr.call(Pick::first, Expr.of(pick.order()));
        };
    }

    /** The bot's constant of {@code type} whose label is {@code label}. */
    private static <T> Optional<Expr<T>> named(StudioServices services, Class<T> type, String label) {
        return services.constants(type).stream()
                .filter(expr -> expr.label().filter(label::equals).isPresent())
                .findFirst();
    }
}
