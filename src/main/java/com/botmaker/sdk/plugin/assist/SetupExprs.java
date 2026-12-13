// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Resend;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.signin.Refusal;
import com.botmaker.sdk.plugin.pictures.SdkExprs;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * A screen's setup edited as the bot wrote it (2026-12-13, plan {@code 2026-12-13-plugin-expressions.md} phase 5):
 * each edit names the calls it changes by method reference, so the bot's other calls, its constants and its comments
 * stay. A setup is immutable and each call a step, so a call appended always makes what the edit means; an edit first
 * tries the tidier form, the calls it overrides taken out, and keeps it when it evaluates to the same setup.
 */
final class SetupExprs {

    // Typed: each name is both a reader and a step of Setup.
    static final Ref.Of2<Setup, String, Setup> NAME = Setup::name;
    static final Ref.Of1<Setup, Setup> POPUP = Setup::popup;
    static final Ref.Of1<Setup, Setup> NOT_POPUP = Setup::notPopup;
    static final Ref.Of1<Setup, Setup> START = Setup::start;
    static final Ref.Of1<Setup, Setup> NOT_START = Setup::notStart;
    static final Ref.Of1<Setup, Setup> TAB = Setup::tab;
    static final Ref.Of1<Setup, Setup> NOT_TAB = Setup::notTab;
    static final Ref.Of2<Setup, Screen, Setup> PANEL_OF = Setup::panelOf;
    static final Ref.Of1<Setup, Setup> READY = Setup::ready;
    static final Ref.Of1<Setup, Setup> NOT_READY = Setup::notReady;
    static final Ref.Of1<Setup, Setup> SETUP_ONLY = Setup::setupOnly;
    static final Ref.Of1<Setup, Setup> NOT_SETUP_ONLY = Setup::notSetupOnly;
    static final Ref.Of2<Setup, NeedsYou, Setup> NEEDS_YOU = Setup::needsYou;
    static final Ref.Of2<Setup, String, Setup> SAYS = Setup::says;
    static final Ref.Of2<Setup, Element, Setup> SHOWS = Setup::shows;
    static final Ref.Of2<Setup, Resend, Setup> RESENDS = Setup::resends;
    static final Ref.Of2<Setup, Refusal, Setup> REFUSES = Setup::refuses;
    static final Ref.Of2<Setup, Duration, Setup> RESTS = Setup::rests;
    static final Ref.Of2<Setup, Duration, Setup> LOADS = Setup::loads;
    static final Ref.Of2<Setup, String, Setup> NOTES = Setup::notes;
    static final Ref.Of2<Setup, Point, Setup> AT = Setup::at;
    static final Ref.Of2<Setup, Screen, Setup> BACK_TO = Setup::backTo;
    static final Ref.Of2<Setup, Input, Setup> BACK = Setup::back;
    static final Ref.Of2<Setup, Input, Setup> FROM = Setup::from;
    static final Ref.Of2<Setup, Screen, Setup> AFTER = Setup::after;
    static final Ref.Of2<Setup, Way, Setup> FROM_WAY = Setup::fromWay;
    static final Ref.Of2<Setup, Pick, Setup> FROM_PICK = Setup::fromPick;
    static final Ref.Of2<Setup, ButtonState, Setup> FROM_LOOKS = Setup::fromLooks;
    static final Ref.Of2<Setup, BooleanSupplier, Setup> FROM_WHEN = Setup::fromWhen;
    static final Ref.Of2<Setup, List<Way>, Setup> ALSO_FROM = Setup::alsoFrom;
    static final Ref.Of2<Setup, List<ScreenVariant>, Setup> VARIANTS = Setup::variants;

    static final Ref.Of1<Input, Way> WAY_OF = Way::of;
    static final Ref.Of1<Screen, Way> ON_ITS_OWN = Way::onItsOwn;
    static final Ref.Of2<Way, Pick, Way> WAY_PICK = Way::pick;
    static final Ref.Of2<Way, ButtonState, Way> WAY_LOOKS = Way::whenLooks;
    static final Ref.Of2<Way, BooleanSupplier, Way> WAY_WHEN = Way::when;

    static final Ref.Of2<ScreenVariant, BooleanSupplier, ScreenVariant> VARIANT_WHEN = ScreenVariant::when;
    static final Ref.Of1<ScreenVariant, ScreenVariant> STANDALONE = ScreenVariant::standalone;

    /** What sets a screen's kind: a popup, the start screen, a panel or a tab, or none of them. */
    private static final List<Ref> KINDS = List.of(POPUP, NOT_POPUP, START, NOT_START, TAB, NOT_TAB, PANEL_OF);

    /** What says a screen's ways in. */
    private static final List<Ref> WAYS_IN = List.of(FROM, AFTER, FROM_WAY, FROM_PICK, FROM_LOOKS, FROM_WHEN,
            ALSO_FROM);

    private SetupExprs() {}

    /**
     * {@code was} as {@code change} makes the setup it evaluates to: {@code tidy}'s form when it evaluates to the same,
     * else {@code appended}'s, the change's own calls after the bot's. With no appended form (a call of null cannot be
     * appended), a tidy form that makes another setup is refused.
     *
     * @throws PartEdits.Refused when neither form makes the change
     */
    static Expr<Setup> edited(Expr<Setup> was, UnaryOperator<Setup> change, UnaryOperator<Expr<Setup>> tidy,
                              UnaryOperator<Expr<Setup>> appended) {
        Setup wanted;
        try {
            wanted = change.apply(was.value());
        } catch (Expr.Unreadable unread) {
            return appended != null ? appended.apply(was) : tidy.apply(was);
        }
        Expr<Setup> tidied = tidy.apply(was);
        if (same(tidied, wanted)) return tidied;
        if (appended != null) return appended.apply(was);
        throw new PartEdits.Refused("its setup is written in a way this edit cannot change alone: change it in the "
                + "Java.");
    }

    /** Whether {@code expr} evaluates to {@code wanted}. */
    private static boolean same(Expr<Setup> expr, Setup wanted) {
        try {
            return wanted.equals(expr.value());
        } catch (Expr.Unreadable unread) {
            return false;
        }
    }

    /** {@code expr} without any call of {@code calls}. */
    static <T> Expr<T> without(Expr<T> expr, List<Ref> calls) {
        Expr<T> now = expr;
        for (Ref call : calls) now = now.remove(call);
        return now;
    }

    /** {@code expr} with {@code call(value)}, in place of the first it has; {@code value} null takes every one off. */
    static <T, A> Expr<T> valued(Expr<T> expr, Ref.Of2<T, A, ? extends T> call, Expr<? extends A> value) {
        return value == null ? expr.remove(call) : expr.set(call, value);
    }

    /** {@code value} as a plain expression; null for none. */
    static <A> Expr<A> plain(A value) {
        return value == null ? null : Expr.of(value);
    }

    // ---- what each of ScreenEdits' setup edits writes --------------------------------------------------------

    /** The screen called {@code name}: its factory's argument, or the call that renames it. */
    static Expr<Setup> named(Expr<Setup> was, String name) {
        Expr<String> called = Expr.of(name);
        return edited(was, s -> s.name(name), x -> {
            if (x.has(NAME)) return x.set(NAME, called);
            try {
                return x.made(Setup::named, called);
            } catch (IllegalArgumentException noFactory) {
                return x.add(NAME, called);
            }
        }, x -> x.add(NAME, called));
    }

    /** A popup, or a screen of the tree again. */
    static Expr<Setup> popup(Expr<Setup> was, boolean popup) {
        return popup ? edited(was, Setup::popup, x -> without(x, KINDS).add(POPUP), x -> x.add(POPUP))
                : edited(was, Setup::notPopup, x -> without(x, List.of(POPUP, NOT_POPUP)), x -> x.add(NOT_POPUP));
    }

    /** No popup, start screen, panel or tab. */
    static Expr<Setup> ofTheTree(Expr<Setup> was) {
        return edited(was, s -> s.notPopup().notStart().panelOf(null).notTab(), x -> without(x, KINDS), null);
    }

    /** A tab of the screen its way in is on, or told by its own markers again. */
    static Expr<Setup> tab(Expr<Setup> was, boolean tab) {
        return tab ? edited(was, Setup::tab,
                x -> without(x, List.of(POPUP, NOT_POPUP, START, NOT_START, NOT_TAB)).remove(TAB).add(TAB),
                x -> x.add(TAB))
                : edited(was, Setup::notTab, x -> without(x, List.of(TAB, NOT_TAB)), x -> x.add(NOT_TAB));
    }

    /** The screen the game opens on, no way in; or no start screen any more. */
    static Expr<Setup> start(Expr<Setup> was, boolean start) {
        if (!start) return edited(was, Setup::notStart, x -> without(x, List.of(START, NOT_START)), x -> x.add(NOT_START));
        return edited(was, s -> s.fromWay(null).alsoFrom(List.of()).start(),
                x -> without(without(x, WAYS_IN), KINDS).add(START), null);
    }

    /** A panel of {@code parent}, or a screen of its own again ({@code parent} null). */
    static Expr<Setup> panelOf(Expr<Setup> was, Screen parent, Expr<Screen> named) {
        if (parent == null) return edited(was, s -> s.panelOf(null), x -> x.remove(PANEL_OF), null);
        return edited(was, s -> s.panelOf(parent),
                x -> without(x, List.of(POPUP, NOT_POPUP, START, NOT_START, PANEL_OF)).add(PANEL_OF, named),
                x -> x.add(PANEL_OF, named));
    }

    /** Ready to play on it, only a fresh install shows it, or neither. */
    static Expr<Setup> setupRole(Expr<Setup> was, boolean ready, boolean setupOnly) {
        UnaryOperator<Setup> change = s -> {
            Setup now = ready ? s.ready() : s.notReady();
            return setupOnly ? now.setupOnly() : now.notSetupOnly();
        };
        UnaryOperator<Expr<Setup>> tidy = x -> {
            Expr<Setup> now = without(x, List.of(READY, NOT_READY, SETUP_ONLY, NOT_SETUP_ONLY));
            if (ready) now = now.add(READY);
            return setupOnly ? now.add(SETUP_ONLY) : now;
        };
        return edited(was, change, tidy,
                x -> x.add(ready ? READY : NOT_READY).add(setupOnly ? SETUP_ONLY : NOT_SETUP_ONLY));
    }

    /** No longer the ready screen. */
    static Expr<Setup> notReady(Expr<Setup> was) {
        return edited(was, Setup::notReady, x -> without(x, List.of(READY, NOT_READY)), x -> x.add(NOT_READY));
    }

    /** Waited on by its user {@code where}, saying {@code says} (null: as it said) and showing {@code shows} (null: as it showed). */
    static Expr<Setup> needsYou(Expr<Setup> was, NeedsYou where, String says, Element element, Expr<Element> shows) {
        return edited(was, s -> {
                    Setup now = s.needsYou(where);
                    if (says != null) now = now.says(says);
                    return element == null ? now : now.shows(element);
                }, x -> {
                    Expr<Setup> now = x.set(NEEDS_YOU, Expr.of(where));
                    if (says != null) now = now.set(SAYS, Expr.of(says));
                    return shows == null ? now : now.set(SHOWS, shows);
                }, x -> {
                    Expr<Setup> now = x.add(NEEDS_YOU, Expr.of(where));
                    if (says != null) now = now.add(SAYS, Expr.of(says));
                    return shows == null ? now : now.add(SHOWS, shows);
                });
    }

    /** Answered by the bot: no user waited on, nothing said, shown or pressed again. */
    static Expr<Setup> answeredByTheBot(Expr<Setup> was) {
        return edited(was, s -> s.needsYou(null).says(null).shows(null).resends(null),
                x -> without(x, List.of(NEEDS_YOU, SAYS, SHOWS, RESENDS)), null);
    }

    /** Its wait pressing {@code resend}; null presses nothing. */
    static Expr<Setup> resends(Expr<Setup> was, Resend resend, Expr<Resend> written) {
        return edited(was, s -> s.resends(resend), x -> valued(x, RESENDS, written),
                written == null ? null : x -> x.add(RESENDS, written));
    }

    /** Ending a run for {@code refusal}, resting {@code rests}; null refusal ends none. */
    static Expr<Setup> ends(Expr<Setup> was, Refusal refusal, Duration rests) {
        if (refusal == null) return edited(was, s -> s.refuses(null).rests(null),
                x -> without(x, List.of(REFUSES, RESTS)), null);
        return edited(was, s -> s.refuses(refusal).rests(rests), x -> {
            Expr<Setup> now = x.set(REFUSES, Expr.of(refusal));
            // Its rest kept as written when unchanged; rewritten when the setup cannot be read here.
            boolean same = current(x).map(s -> Objects.equals(rests, s.rests())).orElse(false);
            return same ? now : valued(now, RESTS, plain(rests));
        }, rests == null ? null : x -> x.add(REFUSES, Expr.of(refusal)).add(RESTS, Expr.of(rests)));
    }

    /** {@code call(value)} the setup's, null taking it off: its load time, notes, card corner, landing. */
    static <A> Expr<Setup> value(Expr<Setup> was, Ref.Of2<Setup, A, Setup> call, UnaryOperator<Setup> change,
                                 Expr<? extends A> value) {
        return edited(was, change, x -> valued(x, call, value), value == null ? null : x -> x.add(call, value));
    }

    /**
     * Its ways in as {@code change} makes them: each way it had kept as written, a new one built by its calls, the
     * tree's written {@code from(…)} or {@code after(…)} when it is plain.
     *
     * @throws PartEdits.Refused when the setup cannot be read here
     */
    static Expr<Setup> ways(StudioServices services, Expr<Setup> was, UnaryOperator<Setup> change) {
        Setup now;
        try {
            now = was.value();
        } catch (Expr.Unreadable unread) {
            throw new PartEdits.Refused("its ways in are written in a way BotMaker cannot read here: change them in "
                    + "the Java.");
        }
        Setup wanted = change.apply(now);
        List<Written> had = written(was, now);
        Expr<Setup> made = without(was, WAYS_IN);
        Way from = wanted.from();
        if (from != null) {
            if (plain(from)) {
                made = from.via() != null ? made.add(FROM, SdkExprs.reference(services, from.via()))
                        : made.add(AFTER, SdkExprs.screen(services, from.after()));
            } else {
                made = made.add(FROM_WAY, way(services, had, from));
            }
        }
        if (!wanted.alsoFrom().isEmpty()) {
            List<Expr<Way>> also = new ArrayList<>();
            for (Way way : wanted.alsoFrom()) also.add(way(services, had, way));
            made = made.add(ALSO_FROM, Expr.list(also));
        }
        try {
            if (wanted.equals(made.value())) return made;
        } catch (Expr.Unreadable unread) {
            // A way the host cannot evaluate here: no proof it makes the ways meant.
        }
        throw new PartEdits.Refused("its ways in are written in a way this edit cannot change alone: change them in "
                + "the Java.");
    }

    /** A way the setup had, with how it is written. */
    private record Written(Way way, Expr<Way> expr) {}

    /** {@code setup}'s ways as {@code was} writes them; a way its {@code from(…)} calls make, built as one. */
    @SuppressWarnings("unchecked")
    private static List<Written> written(Expr<Setup> was, Setup setup) {
        List<Written> had = new ArrayList<>();
        Optional<Expr<Way>> from = was.arg(FROM_WAY);
        if (from.isEmpty() && was.has(FROM)) from = was.arg(FROM).map(via -> Expr.call(WAY_OF, via));
        if (from.isEmpty() && was.has(AFTER)) from = was.arg(AFTER).map(after -> Expr.call(ON_ITS_OWN, after));
        Optional<Expr<Way>> base = from;
        // Kept only when it evaluates to the setup's way: calls in another order may make another.
        if (base.isPresent() && setup.from() != null) {
            Expr<Way> way = withSteps(was, base.get());
            if (evaluatesTo(way, setup.from())) had.add(new Written(setup.from(), way));
        }
        List<Expr<?>> also = was.arg(ALSO_FROM).map(Expr::elements).orElse(List.of());
        if (also.size() == setup.alsoFrom().size()) {
            for (int i = 0; i < also.size(); i++) {
                Expr<Way> way = (Expr<Way>) also.get(i);
                if (evaluatesTo(way, setup.alsoFrom().get(i))) had.add(new Written(setup.alsoFrom().get(i), way));
            }
        }
        return had;
    }

    /** {@code way} with the pick, looks and condition {@code was}'s {@code fromPick}, {@code fromLooks}, {@code fromWhen} give it. */
    private static Expr<Way> withSteps(Expr<Setup> was, Expr<Way> way) {
        Expr<Way> now = way;
        Optional<Expr<Pick>> pick = was.arg(FROM_PICK);
        if (pick.isPresent()) now = now.set(WAY_PICK, pick.get());
        Optional<Expr<ButtonState>> looks = was.arg(FROM_LOOKS);
        if (looks.isPresent()) now = now.set(WAY_LOOKS, looks.get());
        Optional<Expr<BooleanSupplier>> when = was.arg(FROM_WHEN);
        if (when.isPresent()) now = now.set(WAY_WHEN, when.get());
        return now;
    }

    /** Whether {@code way} is only where it leads from: no pick, looks or condition. */
    private static boolean plain(Way way) {
        return way.pick() == null && way.state() == null && way.when() == null;
    }

    /**
     * {@code way} as an expression: as it was written when the setup had it, else the one it had from the same input
     * or screen with its pick, looks and condition changed, else built by its calls.
     */
    private static Expr<Way> way(StudioServices services, List<Written> had, Way way) {
        for (Written written : had) if (written.way().equals(way)) return written.expr();
        Optional<Written> same = had.stream()
                .filter(w -> Objects.equals(w.way().via(), way.via()) && Objects.equals(w.way().after(), way.after()))
                .findFirst();
        if (same.isEmpty()) {
            Expr<Way> now = way.via() != null ? Expr.call(WAY_OF, SdkExprs.reference(services, way.via()))
                    : Expr.call(ON_ITS_OWN, SdkExprs.screen(services, way.after()));
            if (way.pick() != null) now = now.add(WAY_PICK, SdkExprs.pick(way.pick()));
            if (way.state() != null) now = now.add(WAY_LOOKS, Expr.of(way.state()));
            return way.when() == null ? now : now.add(WAY_WHEN, Expr.of(way.when()));
        }
        // Only the parts that changed are rewritten: a condition written as a method reference stays one.
        Way was = same.get().way();
        Expr<Way> now = same.get().expr();
        if (!Objects.equals(was.pick(), way.pick())) {
            now = valued(now, WAY_PICK, way.pick() == null ? null : SdkExprs.pick(way.pick()));
        }
        if (!Objects.equals(was.state(), way.state())) now = valued(now, WAY_LOOKS, plain(way.state()));
        if (!Objects.equals(was.when(), way.when())) now = valued(now, WAY_WHEN, plain(way.when()));
        return now;
    }

    /** Whether {@code expr} evaluates to {@code way}. */
    private static boolean evaluatesTo(Expr<Way> expr, Way way) {
        try {
            return way.equals(expr.value());
        } catch (Expr.Unreadable unread) {
            return false;
        }
    }

    /**
     * Its look called {@code name} as {@code edit} writes it and {@code change} makes it.
     *
     * @throws PartEdits.Refused when its looks are not written as a list of looks
     */
    @SuppressWarnings("unchecked")
    static Expr<Setup> variant(Expr<Setup> was, String name, UnaryOperator<Expr<ScreenVariant>> edit,
                               UnaryOperator<ScreenVariant> change) {
        List<Expr<?>> looks = was.arg(VARIANTS).map(Expr::elements).orElse(List.of());
        List<Expr<ScreenVariant>> now = new ArrayList<>();
        boolean found = false;
        for (Expr<?> look : looks) {
            Expr<ScreenVariant> variant = (Expr<ScreenVariant>) look;
            boolean it = !found && isLook(variant, name);
            found |= it;
            now.add(it ? edit.apply(variant) : variant);
        }
        if (!found) {
            throw new PartEdits.Refused("its look " + name + " is not written in a List.of(…) of its looks: change it "
                    + "in the Java.");
        }
        List<Expr<ScreenVariant>> made = List.copyOf(now);
        return edited(was, s -> {
            List<ScreenVariant> variants = new ArrayList<>(s.variants());
            variants.replaceAll(v -> v.name().equalsIgnoreCase(name) ? change.apply(v) : v);
            return s.variants(variants);
        }, x -> x.set(VARIANTS, Expr.list(made)), null);
    }

    private static boolean isLook(Expr<ScreenVariant> variant, String name) {
        try {
            return variant.value().name().equalsIgnoreCase(name);
        } catch (Expr.Unreadable unread) {
            return false;
        }
    }

    /** What {@code x} evaluates to; empty when it cannot be read here. */
    private static Optional<Setup> current(Expr<Setup> x) {
        try {
            return Optional.of(x.value());
        } catch (Expr.Unreadable unread) {
            return Optional.empty();
        }
    }
}
