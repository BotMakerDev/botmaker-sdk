// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A screen of the map as an edit made it, queued on its {@link ScreenFields} as the bot wrote it (2026-12-16, plan
 * {@code 2026-12-14-tools-read-expr-parts.md} phase 3 part 2b): each own field it changes edited alone by
 * {@link PartExprs}, a field it drops taken off, and its setup only in the calls that say what changed — its ways in,
 * way back, kind, load time, shot, groups, selected tab, notes, route and looks, a look naming a field following that
 * field. What no call can say alone, a group's part (Groups.java holds it) and a field or setup the map does not read
 * are refused, with what to change in the Java.
 */
public final class ScreenWrites {

    private ScreenWrites() {}

    /**
     * {@code constant}, the screen {@code was}, written as {@code now} at once, in no step of its own: for a caller
     * inside its own step, or one that puts the screen back. Empty when written, else why not.
     */
    public static Optional<String> write(StudioServices services, String constant, MapScreen was, MapScreen now) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        ScreenFields fields = new ScreenFields(values, constant);
        Optional<String> refused = screen(services, fields, was, now);
        return refused.isPresent() || fields.unchanged() ? refused : fields.write();
    }

    /**
     * {@code fields}, the screen {@code was}, queued to be {@code now}. Empty when queued, else why not; a refusal may
     * leave some fields queued, so its caller writes nothing then.
     */
    public static Optional<String> screen(StudioServices services, ScreenFields fields, MapScreen was, MapScreen now) {
        Optional<PartKey.OfGroup> group = Stream.of(was.groupParts().keySet(), now.groupParts().keySet())
                .flatMap(Set::stream)
                .filter(key -> !Objects.equals(was.groupParts().get(key), now.groupParts().get(key))).findFirst();
        if (group.isPresent()) {
            return Optional.of(group.get() + " is the group's, kept in Groups.java: edit the group, not "
                    + fields.constant() + ".");
        }
        Optional<String> refused = parts(services, fields, changed(was, now), was.own().parts());
        Setup from = was.own().setup();
        Setup to = now.own().setup();
        if (refused.isPresent() || from.equals(to)) return refused;
        String constant = fields.constant();
        Optional<Expr<Setup>> setup = fields.setup();
        if (setup.isEmpty()) {
            return Optional.of("Screens." + constant + "'s setup is written by hand: change it in the Java.");
        }
        Map<String, ScreenPart> had = was.own().parts();
        Map<String, ScreenPart> want = now.own().parts();
        try {
            Expr<Setup> looked = looks(setup.get(), constant, had, want);
            Expr<Setup> made = setup(services, looked, from, to, constant, want);
            if (!reads(made, constant, want, to)) {
                return Optional.of("Screens." + constant + "'s setup changes in a way this edit cannot write alone: "
                        + "change it in the Java.");
            }
            if (made != setup.get()) fields.setup(made);
            return Optional.empty();
        } catch (Expr.Refused | IllegalArgumentException wrong) {
            return Optional.of(wrong.getMessage());
        }
    }

    /**
     * Each of {@code parts} queued as the field of its name, that field alone: one it has of that kind edited only in
     * the calls saying what differs, else declared anew by its factory and calls; null takes the field off. Refused when
     * a field it has is written in a way the map does not read.
     */
    public static Optional<String> parts(StudioServices services, ScreenFields fields,
                                         Map<String, ? extends ScreenPart> parts) {
        return parts(services, fields, parts, Map.of());
    }

    /**
     * {@link #parts(StudioServices, ScreenFields, Map)}, a field whose Java cannot be read here edited from what the map
     * read it as, {@code had}'s part of its name and kind.
     */
    private static Optional<String> parts(StudioServices services, ScreenFields fields,
                                          Map<String, ? extends ScreenPart> parts, Map<String, ScreenPart> had) {
        String constant = fields.constant();
        try {
            for (Map.Entry<String, ? extends ScreenPart> e : parts.entrySet()) {
                String field = e.getKey();
                ScreenPart now = e.getValue();
                if (now == null) {
                    fields.remove(field);
                    continue;
                }
                Optional<? extends Expr<? extends ScreenPart>> written = fields.field(field, now.getClass());
                if (written.isEmpty() && fields.unread(field)) {
                    return Optional.of("Screens." + constant + "." + field + " is written in a way the map does not "
                            + "read: change it in the Java.");
                }
                if (written.isEmpty()) {
                    fields.set(field, PartExprs.fresh(services, now));
                    continue;
                }
                Optional<ScreenPart> before = SdkExprs.value(written.get()).<ScreenPart>map(p -> p)
                        .or(() -> Optional.ofNullable(had.get(field)).filter(p -> p.getClass() == now.getClass()));
                if (before.isEmpty()) {
                    return Optional.of("Screens." + constant + "." + field + " is written in a way the map does not "
                            + "read: change it in the Java.");
                }
                if (!before.get().equals(now)) {
                    fields.set(field, PartExprs.edited(services, written.get(), before.get(), now));
                }
            }
            return Optional.empty();
        } catch (Expr.Refused | IllegalArgumentException wrong) {
            return Optional.of(wrong.getMessage());
        }
    }

    /**
     * The screen's own fields {@code now} holds otherwise than {@code was}, each its new part, null for one it lost. Its
     * setup and its groups' parts are never among them.
     */
    public static Map<String, ScreenPart> changed(MapScreen was, MapScreen now) {
        Map<String, ScreenPart> had = was.own().parts();
        Map<String, ScreenPart> changed = new LinkedHashMap<>();
        now.own().parts().forEach((field, part) -> {
            if (!part.equals(had.get(field))) changed.put(field, part);
        });
        had.keySet().stream().filter(field -> !now.own().parts().containsKey(field))
                .forEach(field -> changed.put(field, null));
        return changed;
    }

    /**
     * {@code to}, the setup of {@code constant}, new to the map with its fields {@code parts}, as {@code Setup.named(…)}
     * and the calls saying the rest ({@code .start()}, its ways in, its back). Else the value itself.
     */
    public static Expr<Setup> fresh(StudioServices services, String constant, Setup to,
                                    Map<String, ? extends ScreenPart> parts) {
        try {
            Setup bare = Setup.named(to.name());
            Expr<Setup> x = Expr.call(SetupExprs.NAMED, Expr.of(to.name()));
            if (to.isStart()) {
                x = SetupExprs.start(x, true);
                bare = bare.start();
            }
            Map<String, ScreenPart> want = Map.copyOf(parts);
            x = setup(services, x, bare, to, constant, want);
            Setup read = followed(x, constant, want);
            if (to.equals(read)) return x;
        } catch (Expr.Refused | IllegalArgumentException notSaid) {
            // Said by its value below.
        }
        return Expr.of(to);
    }

    /**
     * The setup {@code x}, read as {@code was}, written as {@code to}: its ways in, way back, popup, load time, shot,
     * groups, selected tab, notes, route and looks, each only when it changed. What else differs is left for
     * {@link #reads} to refuse.
     */
    private static Expr<Setup> setup(StudioServices services, Expr<Setup> x, Setup was, Setup to, String constant,
                                     Map<String, ScreenPart> want) {
        Expr<Setup> made = x;
        if (!Objects.equals(was.from(), to.from()) || !was.alsoFrom().equals(to.alsoFrom())) {
            made = SetupExprs.ways(services, made, s -> s.fromWay(to.from()).alsoFrom(to.alsoFrom()));
        }
        if (!Objects.equals(was.back(), to.back())) {
            made = SetupExprs.value(made, SetupExprs.BACK, s -> s.back(to.back()),
                    to.back() == null ? null : SdkExprs.reference(services, to.back()));
        }
        if (!Objects.equals(was.backTo(), to.backTo())) {
            made = SetupExprs.value(made, SetupExprs.BACK_TO, s -> s.backTo(to.backTo()),
                    to.backTo() == null ? null : SdkExprs.screen(services, to.backTo()));
        }
        if (was.isPopup() != to.isPopup()) made = SetupExprs.popup(made, to.isPopup());
        if (!Objects.equals(was.takes(), to.takes())) {
            made = SetupExprs.value(made, Setup::takes, s -> s.takes(to.takes()), SetupExprs.plain(to.takes()));
        }
        if (!Objects.equals(was.shot(), to.shot())) {
            made = SetupExprs.value(made, Setup::shot, s -> s.shot(to.shot()), SetupExprs.plain(to.shot()));
        }
        if (!was.groups().equals(to.groups())) {
            made = SetupExprs.value(made, Setup::has, s -> s.has(to.groups()), to.groups().isEmpty() ? null
                    : Expr.list(to.groups().stream().map(g -> SdkExprs.group(services, g)).toList()));
        }
        if (!Objects.equals(was.selected(), to.selected())) {
            made = SetupExprs.value(made, Setup::selected, s -> s.selected(to.selected()),
                    to.selected() == null ? null : SdkExprs.reference(services, to.selected()));
        }
        if (!Objects.equals(was.notes(), to.notes())) {
            String notes = to.notes() == null || to.notes().isBlank() ? null : to.notes();
            made = SetupExprs.value(made, SetupExprs.NOTES, s -> s.notes(to.notes()), SetupExprs.plain(notes));
        }
        if (!Objects.equals(was.route(), to.route())) {
            made = SetupExprs.value(made, Setup::route, s -> s.route(to.route()), SetupExprs.plain(to.route()));
        }
        if (!Objects.equals(was.examples(), to.examples())) {
            made = SetupExprs.value(made, Setup::examples, s -> s.examples(to.examples()), to.examples().isEmpty()
                    ? null : Expr.list(to.examples().stream().map(Expr::of).toList()));
        }
        // Read with its references following the new fields, as reads checks it: a look naming a changed field is kept.
        Setup at = followed(made, constant, want);
        if (at == null) return made;
        // As the map holds them too: a look naming a field holds the reference, not the field's value.
        List<ScreenVariant> named = made.value().variants();
        if (!at.variants().equals(to.variants()) && !named.equals(to.variants())) {
            made = variants(made, at.variants(), named, to.variants());
        }
        return made;
    }

    /**
     * The setup {@code x}'s looks, read as {@code was} with their fields' values and as {@code named} with the
     * references to them, as {@code to}: each look kept as written, a changed or new one written from its value.
     *
     * @throws Expr.Refused when its looks are not written as a list of looks
     */
    private static Expr<Setup> variants(Expr<Setup> x, List<ScreenVariant> was, List<ScreenVariant> named,
                                        List<ScreenVariant> to) {
        List<Expr<?>> had = x.arg(SetupExprs.VARIANTS).map(Expr::elements).orElse(List.of());
        if (had.size() != was.size()) {
            throw new Expr.Refused("its looks are not written in a List.of(…) of its looks: change them in the Java.");
        }
        List<Expr<ScreenVariant>> now = new ArrayList<>();
        for (ScreenVariant variant : to) {
            int at = was.contains(variant) ? was.indexOf(variant) : named.indexOf(variant);
            now.add(at >= 0 ? had.get(at).as(ScreenVariant.class)
                    : shot(had, was, variant).or(() -> shot(had, named, variant)).orElseGet(() -> Expr.of(variant)));
        }
        return x.setOrRemove(SetupExprs.VARIANTS, now.isEmpty() ? null : Expr.list(now));
    }

    /**
     * {@code variant} as the look of its name in {@code had} (read as {@code was}) wrote it, when only its shot differs:
     * that call rewritten alone. Else empty.
     */
    private static Optional<Expr<ScreenVariant>> shot(List<Expr<?>> had, List<ScreenVariant> was, ScreenVariant variant) {
        for (int i = 0; i < was.size(); i++) {
            if (!was.get(i).name().equals(variant.name())) continue;
            if (!was.get(i).shot(variant.shot()).equals(variant)) break;
            try {
                return Optional.of(had.get(i).as(ScreenVariant.class).edited(v -> variant,
                        x -> x.setOrRemove(ScreenVariant::shot, SetupExprs.plain(variant.shot())), null));
            } catch (Expr.Refused refused) {
                break;
            }
        }
        return Optional.empty();
    }

    /**
     * Whether the setup {@code x} reads as {@code to}: as it evaluates, or with its references to {@code constant}'s
     * fields reading their new values. True when it cannot be read here, so nothing checks it.
     */
    private static boolean reads(Expr<Setup> x, String constant, Map<String, ScreenPart> want, Setup to) {
        try {
            if (to.equals(x.value())) return true;
        } catch (Expr.Unreadable unread) {
            return true;
        }
        Setup followed = followed(x, constant, want);
        return followed == null || followed.equals(to);
    }

    /**
     * The setup {@code x} with its looks' inputs following the fields as {@code MapScreen.looksSwapping} does: a look's
     * reference to a field stays while the field does (it reads the field's new value by itself) and goes with it; an
     * input written inline that equals a field's old value becomes its new one, or goes with it.
     */
    private static Expr<Setup> looks(Expr<Setup> x, String constant, Map<String, ScreenPart> had,
                                     Map<String, ScreenPart> want) {
        Optional<Expr<List<ScreenVariant>>> variants = x.arg(SetupExprs.VARIANTS);
        if (variants.isEmpty()) return x;
        List<Expr<ScreenVariant>> kept = new ArrayList<>();
        boolean changed = false;
        for (Expr<?> element : variants.get().elements()) {
            Expr<ScreenVariant> variant = element.as(ScreenVariant.class);
            List<Expr<?>> inputs = variant.arg(SetupExprs.INPUTS).map(Expr::elements).orElse(List.of());
            List<Expr<Input>> left = new ArrayList<>();
            boolean moved = false;
            for (Expr<?> input : inputs) {
                Optional<String> field = field(input, constant);
                if (field.isPresent()) {
                    if (want.containsKey(field.get())) left.add(input.as(Input.class));
                    else moved = true;
                    continue;
                }
                Input value = readable(input);
                Optional<String> swapped = value == null ? Optional.empty() : had.entrySet().stream()
                        .filter(e -> value.equals(e.getValue()) && !value.equals(want.get(e.getKey())))
                        .map(Map.Entry::getKey).findFirst();
                if (swapped.isEmpty()) {
                    left.add(input.as(Input.class));
                } else {
                    moved = true;
                    if (want.get(swapped.get()) instanceof Input now) left.add(Expr.of(now));
                }
            }
            changed |= moved;
            kept.add(moved ? variant.set(ScreenVariant::inputs, Expr.list(left)) : variant);
        }
        return changed ? x.set(SetupExprs.VARIANTS, Expr.list(kept)) : x;
    }

    /**
     * What the setup {@code x} reads as once the fields are {@code want}: its references to {@code constant}'s fields
     * read their new values. Null when it cannot be read here, so nothing checks it.
     */
    private static Setup followed(Expr<Setup> x, String constant, Map<String, ScreenPart> want) {
        try {
            Setup setup = x.value();
            Optional<Expr<List<ScreenVariant>>> variants = x.arg(SetupExprs.VARIANTS);
            if (variants.isEmpty()) return setup;
            List<ScreenVariant> looks = new ArrayList<>();
            for (Expr<?> element : variants.get().elements()) {
                Expr<ScreenVariant> variant = element.as(ScreenVariant.class);
                List<Input> inputs = new ArrayList<>();
                for (Expr<?> input : variant.arg(SetupExprs.INPUTS).map(Expr::elements).orElse(List.of())) {
                    Optional<String> field = field(input, constant);
                    inputs.add(field.isPresent() && want.get(field.get()) instanceof Input now ? now
                            : (Input) input.value());
                }
                looks.add(variant.value().inputs(inputs));
            }
            return setup.variants(looks);
        } catch (Expr.Unreadable unread) {
            return null;
        }
    }

    /** The field of {@code constant} {@code input} names, {@code Screens.HOME.buy} or {@code HOME.buy}: buy. */
    private static Optional<String> field(Expr<?> input, String constant) {
        return input.label().flatMap(l -> Stream.of("Screens." + constant + ".", constant + ".")
                .filter(p -> l.startsWith(p) && l.indexOf('.', p.length()) < 0)
                .map(p -> l.substring(p.length())).findFirst());
    }

    /** What {@code x} evaluates to as an input; null when it is another or cannot be read here. */
    private static Input readable(Expr<?> x) {
        try {
            return x.value() instanceof Input input ? input : null;
        } catch (Expr.Unreadable unread) {
            return null;
        }
    }
}
