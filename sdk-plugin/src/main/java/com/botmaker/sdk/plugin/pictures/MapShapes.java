// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.plugin.pictures.MapShape.GroupShape;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenLook;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.MapShape.WayIn;

import static com.botmaker.sdk.plugin.pictures.SetupExprs.ALSO_FROM;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.BACK;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.BACK_TO;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.FROM;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.GROUP_BACK;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.INPUTS;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.ON_ITS_OWN;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.PANEL_OF;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.SELECTED;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.VARIANTS;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.WAY_OF;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.WAY_LOOKS;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.WAY_PICK;
import static com.botmaker.sdk.plugin.pictures.SetupExprs.WAY_WHEN;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the bot's {@link MapShape} off its {@code Screens} and {@code Groups} as written (2026-12-14, plan
 * {@code 2026-12-14-tools-read-expr-parts.md} phase 1): each setup's calls found by method reference, each input,
 * screen and group it names found by the host ({@link PluginValues#member}), nothing evaluated.
 */
public final class MapShapes {

    private MapShapes() {}

    /** The bot's map as written; {@link MapShape#EMPTY} with no host. On the FX thread. */
    public static MapShape read(PluginValues values) {
        if (values == null) return MapShape.EMPTY;
        Map<String, GroupShape> groups = new LinkedHashMap<>();
        List<Member> groupMembers = values.members(SdkValues.GROUPS);
        for (String constant : values.groups(SdkValues.GROUPS)) {
            groups.put(constant, group(values, constant, groupMembers));
        }
        Map<String, Map<PartKey, Expr<?>>> parts = new LinkedHashMap<>();
        for (String constant : values.groups(SdkValues.SCREEN_MAP)) parts.put(constant, new LinkedHashMap<>());
        for (Member member : values.members(SdkValues.SCREEN_MAP)) {
            Map<PartKey, Expr<?>> own = member.grouped() ? parts.get(member.group()) : null;
            if (own == null) continue;
            ScreenExprs.part(values, SdkValues.SCREEN_MAP, member)
                    .ifPresent(part -> own.put(PartKey.own(member.name()), part));
        }
        Map<String, ScreenShape> screens = new LinkedHashMap<>();
        parts.forEach((constant, own) -> screens.put(constant, screen(values, constant, own, groups)));
        return new MapShape(screens, groups);
    }

    private static ScreenShape screen(PluginValues values, String constant, Map<PartKey, Expr<?>> own,
                                      Map<String, GroupShape> known) {
        Optional<Expr<Setup>> setup = ScreenExprs.setup(values, constant);
        List<String> groups = setup.flatMap(s -> s.arg(Setup::has)).map(Expr::elements).orElse(List.of()).stream()
                .flatMap(group -> values.member(SdkValues.GROUPS, group).stream())
                .filter(member -> !member.grouped()).map(Member::name).toList();
        // Each screen holds the parts of the groups it shows, after its own, as a run's read folds them.
        Map<PartKey, Expr<?>> parts = new LinkedHashMap<>(own);
        for (String group : groups) {
            GroupShape shape = known.get(group);
            if (shape != null) shape.parts().forEach((field, part) -> parts.put(PartKey.of(group, field), part));
        }
        return new ScreenShape(constant, setup, parts, groups, setup.map(s -> ways(values, s)).orElse(List.of()),
                setup.flatMap(s -> s.arg(BACK)).flatMap(input -> input(values, input)),
                setup.flatMap(s -> s.arg(BACK_TO)).flatMap(screen -> screen(values, screen)),
                setup.flatMap(s -> s.arg(PANEL_OF)).flatMap(screen -> screen(values, screen)),
                setup.flatMap(s -> s.arg(SELECTED)).flatMap(tab -> input(values, tab)),
                setup.flatMap(s -> s.arg(SetupExprs.RESENDS)).flatMap(resend -> resend.arg(SetupExprs.RESEND_OF))
                        .flatMap(input -> input(values, input)),
                setup.flatMap(s -> s.arg(VARIANTS)).map(Expr::elements).orElse(List.of()).stream()
                        .map(look -> look(values, look.as(ScreenVariant.class))).toList());
    }

    private static ScreenLook look(PluginValues values, Expr<ScreenVariant> look) {
        return new ScreenLook(look, look.arg(INPUTS).map(Expr::elements).orElse(List.of()).stream()
                .flatMap(input -> input(values, input).stream()).toList());
    }

    /** {@code setup}'s ways in: {@code from}, {@code after} or {@code fromWay} first, then {@code alsoFrom}'s. */
    @SuppressWarnings("unchecked")
    private static List<WayIn> ways(PluginValues values, Expr<Setup> setup) {
        List<WayIn> ways = new ArrayList<>();
        setup.arg(Setup::fromWay)
                .or(() -> setup.arg(FROM).map(via -> Expr.call(Way::of, via)))
                .or(() -> setup.arg(Setup::after).map(after -> Expr.call(Way::onItsOwn, after)))
                // A way kept as written (a name, a lambda) takes no call: its steps stay with the setup.
                .map(way -> way.kept() ? way : way.set(WAY_PICK, setup.arg(Setup::fromPick))
                        .set(WAY_LOOKS, setup.arg(Setup::fromLooks))
                        .set(WAY_WHEN, setup.arg(Setup::fromWhen)))
                .ifPresent(way -> ways.add(way(values, way)));
        for (Expr<?> also : setup.arg(ALSO_FROM).map(Expr::elements).orElse(List.of())) {
            ways.add(way(values, (Expr<Way>) also));
        }
        return ways;
    }

    private static WayIn way(PluginValues values, Expr<Way> way) {
        return new WayIn(way.arg(WAY_OF).flatMap(input -> input(values, input)),
                way.arg(ON_ITS_OWN).flatMap(screen -> screen(values, screen)), way);
    }

    /** The input {@code named} names, a screen's field or a group's part; empty for one the bot builds in place. */
    public static Optional<InputAt> input(PluginValues values, Expr<?> named) {
        return values.member(SdkValues.SCREEN_MAP, named).filter(Member::grouped)
                .map(member -> InputAt.of(member.group(), member.name()))
                .or(() -> values.member(SdkValues.GROUPS, named).filter(Member::grouped)
                        .map(member -> InputAt.ofGroup(member.group(), member.name())));
    }

    /** The screen constant {@code named} names, {@code HOME}; empty for any other expression. */
    private static Optional<String> screen(PluginValues values, Expr<?> named) {
        return values.member(SdkValues.SCREEN_MAP, named).filter(member -> !member.grouped()).map(Member::name);
    }

    private static GroupShape group(PluginValues values, String constant, List<Member> members) {
        Map<String, Expr<?>> parts = new LinkedHashMap<>();
        for (Member member : members) {
            if (!member.grouped() || !member.group().equals(constant)) continue;
            ScreenExprs.part(values, SdkValues.GROUPS, member).ifPresent(part -> parts.put(member.name(), part));
        }
        Optional<Expr<GroupSetup>> setup = ScreenExprs.groupSetup(values, constant);
        Optional<String> back = setup.flatMap(s -> s.arg(GROUP_BACK))
                .flatMap(input -> values.member(SdkValues.GROUPS, input))
                .filter(member -> member.grouped() && member.group().equals(constant)).map(Member::name);
        return new GroupShape(constant, setup, parts, back);
    }
}
