// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.screens.MapForm.GroupForm;
import com.botmaker.sdk.internal.screens.MapForm.Kind;
import com.botmaker.sdk.internal.screens.MapForm.PartForm;
import com.botmaker.sdk.internal.screens.MapForm.ScreenForm;
import com.botmaker.sdk.internal.screens.MapForm.WayForm;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A run's map as {@link MapLaws} reads it: each part the evaluated input, as its strip or its tree leaves it
 * ({@link MapScreen#effective}), so no part names members of its own; each way the bot's {@link Way}. Built once per
 * {@link ScreenGraph}, which never changes.
 */
final class RunMapForm {

    private RunMapForm() {
    }

    /** {@code graph}'s screens and groups as {@link MapLaws} reads them. */
    static MapForm<Input, Way> of(ScreenGraph graph) {
        Map<String, ScreenForm<Input, Way>> screens = new LinkedHashMap<>();
        graph.screens().forEach((c, s) -> screens.put(c, screen(graph, c, s)));
        Map<String, GroupForm<Input>> groups = new LinkedHashMap<>();
        graph.groups().forEach((c, g) -> groups.put(c, group(graph, c, g)));
        return new MapForm<>(screens, groups, graph.close() != null);
    }

    private static ScreenForm<Input, Way> screen(ScreenGraph graph, String constant, MapScreen s) {
        Map<PartKey, PartForm<Input>> parts = new LinkedHashMap<>();
        s.parts().forEach((field, part) -> parts.put(PartKey.own(field),
                part(graph, part instanceof Input ? s.effective(field).orElseThrow() : part)));
        for (String g : s.groupConstants()) {
            MapGroup group = graph.groups().get(g);
            if (group == null) continue;
            group.parts().keySet().forEach(field -> {
                PartKey key = PartKey.of(g, field);
                s.part(key).ifPresent(part -> parts.put(key, part(graph, part)));
            });
        }
        List<WayForm<Way>> ways = s.ways().stream().map(way -> way(graph, way)).toList();
        Input back = s.back();
        Optional<InputAt> named = at(graph, constant, back);
        // A back no input of the map names is held as written, as the editor holds it: it is a way back all the same.
        Optional<Input> inPlace = back != null && named.isEmpty() ? Optional.of(back) : Optional.empty();
        return new ScreenForm<>(constant, s.isPopup(), s.isStart(), s.isTab(), s.setup().isAllCut(), parts,
                s.groupConstants(), ways, s.from() != null, named, inPlace,
                graph.constantOf(s.setup().backTo()), graph.constantOf(s.setup().panelOf()),
                at(graph, constant, s.setup().selected()), s.setup().loadTime(),
                Optional.ofNullable(s.setup().takes()));
    }

    private static GroupForm<Input> group(ScreenGraph graph, String constant, MapGroup g) {
        Map<String, PartForm<Input>> parts = new LinkedHashMap<>();
        g.parts().forEach((field, part) -> parts.put(field, part(graph, part)));
        Optional<String> back = graph.groupKey(g.setup().back()).filter(k -> k.constant().equals(constant))
                .map(PartKey.OfGroup::field);
        return new GroupForm<>(constant, parts, back);
    }

    /** {@code way} as the laws read it: what it presses, the screen it follows on its own, whether it holds a condition. */
    static WayForm<Way> way(ScreenGraph graph, Way way) {
        Optional<String> after = way.isOnItsOwn() ? graph.constantOf(way.after()) : Optional.empty();
        boolean conditioned = way.when() != null || way.state() != null || way.pick() != null;
        return new WayForm<>(at(graph, null, way.via()), after, conditioned, way);
    }

    /**
     * Where {@code input} is: a part of {@code on}'s (this very input, or a reference naming it), else a group's part,
     * else a screen's own field; empty for an input of none.
     */
    private static Optional<InputAt> at(ScreenGraph graph, String on, Input input) {
        if (input == null) return Optional.empty();
        Optional<PartKey> held = graph.screen(on).flatMap(s -> s.keyOf(input));
        if (held.isPresent()) return Optional.of(at(on, held.get()));
        Optional<PartKey.OfGroup> group = graph.groupKey(input);
        if (group.isPresent()) return Optional.of(InputAt.ofGroup(group.get().constant(), group.get().field()));
        return graph.nameOf(input).map(n -> InputAt.of(n.screen(), n.field()));
    }

    private static InputAt at(String on, PartKey key) {
        return key instanceof PartKey.OfGroup(String group, String field) ? InputAt.ofGroup(group, field)
                : InputAt.of(on, key.field());
    }

    private static PartForm<Input> part(ScreenGraph graph, ScreenPart part) {
        if (!(part instanceof Input input)) return new PartForm<>(null, Kind.OTHER, PartTraits.NONE, List.of(), false);
        return new PartForm<>(input, kind(input), traits(graph, input), List.of(),
                input instanceof Hotkey key && key.key() == Key.ESCAPE);
    }

    private static Kind kind(Input input) {
        return switch (input) {
            case Button b -> Kind.BUTTON;
            case TextField f -> Kind.FIELD;
            case Strip s -> Kind.STRIP;
            case Tree t -> Kind.TREE;
            case Scrolling s -> Kind.AREA;
            case Custom c -> Kind.CUSTOM;
            case Hotkey k -> Kind.KEY;
            default -> Kind.INPUT;
        };
    }

    private static PartTraits traits(ScreenGraph graph, Input input) {
        Verdict verdict = graph.verdict(input);
        Optional<String> never = verdict instanceof Verdict.Never(String why) ? Optional.of(why) : Optional.empty();
        return new PartTraits(never, input.locked() != null, input.isTried(),
                input.isLeaving(), Optional.ofNullable(input.failed()), input.spends() != null,
                !(verdict instanceof Verdict.None), input.isInfo(), input.isOccasional(),
                MapScreen.pictureId(input));
    }
}
