// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Kind;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * What a game layer's setup was, as one short hash (2026-12-07, plan {@code 2026-12-07-game-setup-layer.md} phase 2):
 * the setup plan's tiers in order, each as its goal names sorted, each goal's data parts ({@code .within}, {@code .since}, whether it
 * has a {@code .when}), and the screens the map marks ready or setup-only, each by its name, kind and marker pictures.
 * A layer whose recorded fingerprint differs from the bot's now is rebuilt.
 *
 * <p>Built from the values the run holds, never from source: a goal's check, its condition's body and a {@code Do}'s
 * Java are not followed, so a change inside one changes nothing here (the spec's own coverage). A screen neither ready
 * nor setup-only changes nothing either.
 */
public final class SetupFingerprint {

    /** How many hex digits of the SHA-256 a fingerprint keeps. */
    static final int LENGTH = 16;

    private SetupFingerprint() {}

    /**
     * The fingerprint of {@code setup} run on {@code map}; {@code names} gives each goal's name as the bot declares it
     * ({@code Goals.GRAPHICS_LOW} → {@code "GRAPHICS_LOW"}).
     */
    public static String of(Plan setup, ScreenGraph map, Function<Goal, String> names) {
        return hash(text(setup, map, names));
    }

    /** The canonical text {@link #of} hashes, one fact per line. */
    static String text(Plan setup, ScreenGraph map, Function<Goal, String> names) {
        StringBuilder out = new StringBuilder("setup 1\n");
        List<Plan.Tier> tiers = setup == null ? List.of() : setup.tiers();
        for (int i = 0; i < tiers.size(); i++) {
            out.append("tier ").append(i).append('\n');
            // Sorted: the goals of one tier are met in whatever order the planner finds, so theirs is no change.
            tiers.get(i).goals().stream().map(goal -> goal(goal, names)).sorted()
                    .forEach(goal -> out.append("  goal ").append(goal).append('\n'));
        }
        map.ready().ifPresent(ready -> out.append("ready ").append(screen(map, ready)).append('\n'));
        for (String only : map.setupOnly()) out.append("setup-only ").append(screen(map, only)).append('\n');
        return out.toString();
    }

    private static String goal(Goal goal, Function<Goal, String> names) {
        String name = Objects.requireNonNullElse(names.apply(goal), "?");
        return switch (goal) {
            case Goal.Of of -> name + (of.when() == null ? "" : " when");
            case Goal.Done done -> name + (done.within() == null ? "" : " within " + done.within())
                    + (done.since() == null ? "" : " since " + done.since().at() + " " + done.since().zone())
                    + (done.when() == null ? "" : " when");
        };
    }

    private static String screen(ScreenGraph map, String constant) {
        MapScreen screen = map.screens().get(constant);
        return constant + " " + kind(screen.setup().kind()) + " "
                + String.join(",", screen.markers().stream().map(ImageTemplate::id).toList());
    }

    /** A screen's kind in words; a panel or tab names the screen it is inside by its class. */
    @SuppressWarnings("removal")
    private static String kind(Kind kind) {
        return switch (kind) {
            case Kind.Page p -> "page";
            case Kind.Start s -> "start";
            // An overlay keeps the word it was first written by: a changed text makes every bot redo its setup.
            case Kind.Overlay o -> "popup";
            case Kind.Popup p -> "popup";
            case Kind.Tab t -> "tab";
            case Kind.Inside in -> (in.tab() ? "tab" : "panel")
                    + (in.panelOf() == null ? "" : " of " + in.panelOf().getClass().getSimpleName());
        };
    }

    private static String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, LENGTH);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing from this JVM", e);
        }
    }
}
