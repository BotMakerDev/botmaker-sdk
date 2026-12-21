// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.screens.Do;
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
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.vision.TemplateNames;

import java.util.Locale;
import java.util.Optional;

/**
 * The bot's own names as the arguments of an SDK edit (2026-12-13, plan {@code 2026-12-13-plugin-expressions.md}
 * phase 4): a picture as its {@code Pictures} constant, a screen's field as {@code Screens.HOME.ok}, so the bot keeps
 * naming them rather than an equal value built in place. Each is found by its set and member, which the host resolves
 * against the bot ({@link StudioServices#constant}); never by the label it shows.
 */
public final class SdkExprs {

    private SdkExprs() {}

    /**
     * The bot's picture {@code name} as its {@code Pictures} constant names it; the file's own picture when the bot
     * declares none.
     */
    /**
     * Whether the bot builds {@code written} by the plugin's own calls, which an edit may rewrite: not a constant, a
     * parameter or other reference ({@code Pictures.OTHER}, which has a label), nor a part kept as written
     * ({@code helper()}). Its kind cannot say it: an expression read as a kind is always one.
     */
    public static boolean built(Expr<?> written) {
        return !written.kept() && written.label().isEmpty();
    }

    public static Expr<ImageTemplate> picture(StudioServices services, String name) {
        String constant = TemplateNames.constantFor(name.toLowerCase(Locale.ROOT));
        Optional<Expr<ImageTemplate>> named = constant == null || services == null ? Optional.empty()
                : services.constant(ImageTemplate.class, SdkValues.PICTURES, Member.of(constant));
        return named.orElseGet(() -> Expr.of(new ImageTemplate(TemplateNames.pathFor(name))));
    }

    /** {@code screen}'s field {@code field} as the bot names it, {@code Screens.HOME.ok}; empty when it has none. */
    public static Optional<Expr<Input>> input(StudioServices services, String screen, String field) {
        return services.constant(Input.class, SdkValues.SCREEN_MAP, Member.of(screen, field));
    }

    /** {@code screen}'s action {@code field} as the bot names it, {@code Screens.ARENA.fight}; empty when it has none. */
    public static Optional<Expr<Do>> action(StudioServices services, String screen, String field) {
        return services.constant(Do.class, SdkValues.SCREEN_MAP, Member.of(screen, field));
    }

    /** The bot's goal {@code name} as its {@code Goals} constant names it; empty when it has none. */
    public static Optional<Expr<Goal>> goal(StudioServices services, String name) {
        return services.constant(Goal.class, SdkValues.GOALS, Member.of(name));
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
                .or(() -> services.constant(Input.class, SdkValues.GROUPS, Member.of(name.screen(), name.field())))
                .orElseGet(() -> Expr.of(input));
    }

    /** {@code words} as the bot's {@code Texts} constant holding them; the words themselves when it has none. */
    public static Expr<Words> text(StudioServices services, Words words) {
        return holding(services, Words.class, SdkValues.TEXTS, words).orElseGet(() -> Expr.of(words));
    }

    /** The bot's element {@code name} as its constant {@code Elements.NAME}; empty when it has none. */
    public static Optional<Expr<Element>> element(StudioServices services, String name) {
        return name == null ? Optional.empty()
                : services.constant(Element.class, SdkValues.ELEMENTS, Member.of(name));
    }

    /** {@code element} as the bot's {@code Elements} constant holding it; the element itself when it has none. */
    public static Expr<Element> element(StudioServices services, Element element) {
        return holding(services, Element.class, SdkValues.ELEMENTS, element).orElseGet(() -> Expr.of(element));
    }

    /** {@code screen} as the bot names it, {@code Screens.HOME}; the reference itself when it has no such constant. */
    public static Expr<Screen> screen(StudioServices services, Screen screen) {
        String name = BotConstants.screenName(screen);
        return name == null ? Expr.of(screen)
                : services.constant(Screen.class, SdkValues.SCREEN_MAP, Member.of(name)).orElseGet(() -> Expr.of(screen));
    }

    /** The screen constant {@code name}, {@code HOME}, as the bot names it. */
    public static Expr<Screen> screen(StudioServices services, String name) {
        return screen(services, BotConstants.screen(name));
    }

    /** {@code group} as the bot names it, {@code Groups.NAV_BAR}; the reference itself when it has no such constant. */
    public static Expr<Group> group(StudioServices services, Group group) {
        String name = BotConstants.groupName(group);
        return name == null ? Expr.of(group)
                : services.constant(Group.class, SdkValues.GROUPS, Member.of(name)).orElseGet(() -> Expr.of(group));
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

    /**
     * The bot's method {@code typed} names, {@code Progress::gold}, as a reference of {@code type} the host found
     * ({@link StudioServices#reference}), the SDK's own {@code Account::login} too. Empty when blank or nothing fits.
     */
    public static <F> Optional<Expr<F>> reference(StudioServices services, Class<F> type, String typed) {
        if (services == null || typed == null || typed.isBlank()) return Optional.empty();
        return services.reference(type, typed.strip());
    }

    /**
     * A during-a-run parameter or fact the user typed ({@code Progress::gold}), found once by the host: the
     * expression it is written as, what the host knows of it (its type, value and age) and, for an edit still made of
     * values, the value it is read as. Nothing after it reads the typed text again.
     */
    public record Fact(Expr<Object> expr, RunParameter parameter, Params.Of<?, ?> held) {

        /** Its type as the bot declares it, {@code int}. */
        public String type() {
            return parameter.type();
        }

        /** Whether it is the same parameter as {@code other}. */
        public boolean same(Fact other) {
            return other != null && expr.equals(other.expr);
        }
    }

    /**
     * The during-a-run parameter or fact {@code typed} names, as {@link Fact}; empty when blank, no method of the bot's,
     * or one that does not change during a run.
     */
    public static Optional<Fact> fact(StudioServices services, String typed) {
        Optional<Expr<Params.Of>> named = reference(services, Params.Of.class, typed);
        if (named.isEmpty() || services.pluginValues() == null) return Optional.empty();
        Optional<Params.Of<?, ?>> held = value(named.get()).map(of -> (Params.Of<?, ?>) of);
        return services.pluginValues().runParameter(named.get())
                .flatMap(parameter -> services.parameter(Object.class, parameter)
                        .map(expr -> new Fact(expr, parameter, held.orElse(null))));
    }

    /** {@code expr}'s value as the host reads it; empty when it cannot be read. */
    public static <F> Optional<F> value(Expr<F> expr) {
        try {
            return Optional.ofNullable(expr.value());
        } catch (Expr.Unreadable unread) {
            return Optional.empty();
        }
    }

    /**
     * {@link #reference}'s value as the host reads it, for an edit still made of values (a readout, a way's pick);
     * empty when nothing fits.
     */
    public static <F> Optional<F> referred(StudioServices services, Class<F> type, String typed) {
        return reference(services, type, typed).flatMap(SdkExprs::value);
    }

    /** The constant of {@code set} whose value is {@code value}, as the bot names it. */
    private static <T> Optional<Expr<T>> holding(StudioServices services, Class<T> type, ManagedValue<?> set, T value) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.empty();
        return values.members(set).stream()
                .flatMap(member -> services.constant(type, set, member).stream())
                .filter(expr -> holds(expr, value))
                .findFirst();
    }

    private static <T> boolean holds(Expr<T> expr, T value) {
        try {
            return value.equals(expr.value());
        } catch (Expr.Unreadable unread) {
            return false;
        }
    }
}
