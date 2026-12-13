// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.bot.chains.Call;
import com.botmaker.bot.chains.Chains;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * The editor's changes of a screen's values that no single link says, made of public links only, so each value keeps
 * the calls the bot's Java is written by (spec {@code 2026-12-11-recorded-chains-design.md} § 5): a public method of an
 * {@code api} type that answers its type is a link, written into the bot as called, so these helpers live here.
 */
public final class LinkEdits {

    private LinkEdits() {}

    /**
     * {@code input} as it was cut, untried: its links saying tried, leaving, failed, never and locked taken out, the
     * rest kept. The object path, for the map tools phases 6 and 7 of plan {@code 2026-12-13-plugin-expressions.md}
     * move to {@code InputExprs.untried}; deleted with this class in phase 8.
     */
    public static Input untried(Input input) {
        Predicate<Call.Invoked> said = named("tried", "leaving", "failed", "never", "locked");
        return without(input, said.or(call -> call.method().getName().equals("verdict")
                && call.args().getFirst() instanceof Verdict.Never));
    }

    /** {@code input} shown only at times, or always; the object path, as {@link #untried} is. */
    public static Input sometimes(Input input, boolean sometimes) {
        return sometimes ? input.occasional() : without(input, named("occasional", "when"));
    }

    /** {@code input} only telling, or not; the object path, as {@link #untried} is. */
    public static Input info(Input input, boolean info) {
        return info ? input.info() : without(input, named("info"));
    }

    /**
     * {@code value} without each call it was built by that {@code drop} accepts, the latest first; the factory and a
     * call held as its text stay. {@code value} itself when it has no calls or drops none.
     */
    public static <T> T without(T value, Predicate<Call.Invoked> drop) {
        List<Call> calls = Chains.of(value).orElse(List.of());
        T at = value;
        for (int i = calls.size() - 1; i > 0; i--) {
            if (calls.get(i) instanceof Call.Invoked invoked && drop.test(invoked)) at = Chains.without(at, i);
        }
        return at;
    }

    /** A call of one of {@code names}: what {@link #without} drops to undo those links. */
    public static Predicate<Call.Invoked> named(String... names) {
        List<String> each = List.of(names);
        return call -> each.contains(call.method().getName());
    }

    /** A call of one of {@link Input}'s own links, what it says of itself ({@code .tried()}, {@code .when(…)}). */
    public static Predicate<Call.Invoked> traits() {
        return call -> {
            try {
                return Input.class.getMethod(call.method().getName(), call.method().getParameterTypes())
                        .getReturnType() == Input.class;
            } catch (NoSuchMethodException notOne) {
                return false;
            }
        };
    }

    /**
     * {@code start} with each call {@code from} was built by after its factory that {@code keep} accepts, called again
     * in order, and each call held as its text kept: a value given another factory, or another value's calls. A refusal
     * carries the failing link's own message.
     */
    @SuppressWarnings("unchecked")
    public static <T> T onto(T start, Object from, Predicate<Call.Invoked> keep) {
        List<Call> calls = Chains.of(from).orElse(List.of());
        Object at = start;
        for (int i = 1; i < calls.size(); i++) {
            switch (calls.get(i)) {
                case Call.Invoked invoked when keep.test(invoked) -> at = invoke(at, invoked);
                case Call.Opaque opaque -> Chains.splice(at, Chains.of(at).map(List::size).orElse(0), opaque);
                default -> {}
            }
        }
        return (T) at;
    }

    private static Object invoke(Object target, Call.Invoked call) {
        try {
            return ((Method) call.method()).invoke(target, call.args().toArray());
        } catch (InvocationTargetException failed) {
            throw new IllegalArgumentException(failed.getCause().getMessage(), failed.getCause());
        } catch (ReflectiveOperationException | ClassCastException notALink) {
            throw new IllegalArgumentException(call.method() + " cannot be called again: " + notALink.getMessage(),
                    notALink);
        }
    }

    /**
     * {@code value} with each argument of its calls, the factory's too, given as {@code map} answers it: an argument
     * {@code map} answers as it is leaves its call alone. {@code value} itself when it has no calls.
     */
    public static <T> T mappingArgs(T value, UnaryOperator<Object> map) {
        List<Call> calls = Chains.of(value).orElse(List.of());
        T at = value;
        for (int i = 0; i < calls.size(); i++) {
            if (!(calls.get(i) instanceof Call.Invoked invoked)) continue;
            List<Object> args = new ArrayList<>(invoked.args().size());
            boolean changed = false;
            for (Object arg : invoked.args()) {
                Object mapped = map.apply(arg);
                changed |= mapped != arg;
                args.add(mapped);
            }
            if (changed) at = Chains.withArgs(at, i, args);
        }
        return at;
    }

    /**
     * {@code area} with {@code place} for its part, in place of the one it had: a part placed again moves. A picture
     * it held unplaced for that part it lets go.
     */
    public static Scrolling placing(Scrolling area, Inside place) {
        List<Inside> placed = new ArrayList<>(area.places());
        int had = indexOf(placed, place.element(), place.picture());
        if (had < 0) placed.add(place);
        else placed.set(had, place);
        Scrolling out = area.places(placed);
        if (place.picture() == null) return out;
        List<ImageTemplate> held = area.members().stream()
                .filter(member -> !member.id().equals(place.picture().id())).toList();
        return held.size() == area.members().size() ? out : out.members(held);
    }

    /** {@code area} without the place of the part {@code element} or {@code picture} finds; unchanged when it has none. */
    public static Scrolling unplacing(Scrolling area, Element element, ImageTemplate picture) {
        List<Inside> placed = new ArrayList<>(area.places());
        int had = indexOf(placed, element, picture);
        if (had < 0) return area;
        placed.remove(had);
        return area.places(placed);
    }

    private static int indexOf(List<Inside> places, Element element, ImageTemplate picture) {
        for (int i = 0; i < places.size(); i++) if (places.get(i).finds(element, picture)) return i;
        return -1;
    }

    /** {@code button} with {@code look} put in place of the one of the same picture, or added last. */
    public static Button withLook(Button button, Look look) {
        List<Look> now = new ArrayList<>(button.looks());
        int at = now.stream().map(v -> v.picture().id()).toList().indexOf(look.picture().id());
        if (at >= 0) now.set(at, look);
        else now.add(look);
        return button.looks(now);
    }

    /** {@code way} through {@code via} instead, its pick, look and condition kept. */
    public static Way through(Way way, Input via) {
        if (Chains.of(way).map(List::getFirst).orElse(null) instanceof Call.Invoked factory
                && factory.method().getName().equals("of")) {
            return Chains.withArgs(way, 0, List.of(via));
        }
        return new Way(via, way.pick(), way.state(), way.when(), way.after());
    }

    /** {@code setup} with {@code variant} put in place of the one of the same name, or added last. */
    public static Setup withVariant(Setup setup, ScreenVariant variant) {
        List<ScreenVariant> now = new ArrayList<>(setup.variants());
        int at = now.stream().map(ScreenVariant::name).toList().indexOf(variant.name());
        if (at >= 0) now.set(at, variant);
        else now.add(variant);
        return setup.variants(now);
    }
}
