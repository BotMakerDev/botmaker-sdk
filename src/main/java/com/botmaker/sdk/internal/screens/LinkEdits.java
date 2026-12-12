// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.bot.chains.Call;
import com.botmaker.bot.chains.Chains;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The editor's changes of a screen's values that no single link says, made of public links only, so each value keeps
 * the calls the bot's Java is written by (spec {@code 2026-12-11-recorded-chains-design.md} § 5): a public method of an
 * {@code api} type that answers its type is a link, written into the bot as called, so these helpers live here.
 */
public final class LinkEdits {

    private LinkEdits() {}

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

    /** {@code setup} with {@code variant} put in place of the one of the same name, or added last. */
    public static Setup withVariant(Setup setup, ScreenVariant variant) {
        List<ScreenVariant> now = new ArrayList<>(setup.variants());
        int at = now.stream().map(ScreenVariant::name).toList().indexOf(variant.name());
        if (at >= 0) now.set(at, variant);
        else now.add(variant);
        return setup.variants(now);
    }
}
