// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.api.vision.Vision;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.sdk.internal.vision.Places;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A cut's twins on the other screens' shots: where a run, looking near the cut's place, would find it on a screen it
 * is not on. Google's Accept passed for Try again on another page (0.82, 2026-12-02), and the live frame a cut is
 * taken from never shows that other page, so only its shot can tell.
 */
final class ShotTwins {

    private ShotTwins() {
    }

    /**
     * Another screen as its shot shows it.
     *
     * @param screen  its name as the map shows it
     * @param shot    its shot
     * @param buttons each button's picture there, by that picture's name, at its place on a frame of the cut's size
     */
    record Other(String screen, BufferedImage shot, Map<String, Rect> buttons) {
    }

    /**
     * One line per other screen whose shot shows {@code cut} at {@code confidence} or over, within
     * {@link LookTools#NEAR} of {@code place}: the button there, or the spot when no button is, with the ready
     * {@code set_input} call that makes {@code name}, of screen {@code own}, unlike it. A button named {@code name}
     * (the same picture) or in {@code unliked} (already told apart) is no twin.
     */
    static List<String> said(List<Other> others, Set<String> unliked, String own, String name, BufferedImage cut,
                             Rect place, Size frame, double confidence) {
        List<String> lines = new ArrayList<>();
        try (ImageTemplate template = ImageTemplate.of("twin", cut)) {
            for (Other other : others) {
                Size size = new Size(other.shot().getWidth(), other.shot().getHeight());
                Rect near = Places.scaled(place, frame, size).expand(LookTools.NEAR);
                ImageFinder.findAll(template, new StillSource(other.shot()));
                Optional<MatchResult> best = Vision.lastMatchList().stream()
                        .filter(m -> m.confidence() >= confidence && near.contains(m.rect().center()))
                        .max(Comparator.comparingDouble(MatchResult::confidence));
                if (best.isEmpty()) continue;
                Point at = best.get().rect().center();
                List<String> there = other.buttons().entrySet().stream()
                        .filter(b -> Places.scaled(b.getValue(), frame, size).expand(LookTools.NEAR / 4).contains(at))
                        .map(Map.Entry::getKey).sorted().toList();
                // The same picture, or one already told apart, at that spot: whatever else is there is the same.
                if (there.stream().anyMatch(b -> b.equals(name) || unliked.contains(b))) continue;
                Optional<String> button = there.stream().findFirst();
                String score = " (" + Frames.score(best.get().confidence()) + ")";
                Rect found = best.get().rect();
                lines.add(button.map(twin -> twin + " on " + other.screen() + score + " passes for it: a run takes "
                                + "one for the other. edit_map set_input screen " + own + " picture " + name
                                + " unlike [" + twin + "] tells them apart.")
                        .orElse(other.screen() + "'s shot at " + found.x() + "," + found.y() + score + " passes for "
                                + "it, and no button is there: cut that one with screen " + other.screen()
                                + ", then set_input screen " + own + " picture " + name + " unlike [its name]."));
            }
        }
        return lines;
    }

    /**
     * which_screen's flag on the picture {@code name}, found over the run's confidence: the button of {@code owners}
     * (the screens it is a button of) passing for something on {@code shown} (the screen the frame shows and the
     * popup over it), none of which it is a button of. Empty when it is a button of a screen shown, of none, or no
     * screen shows.
     */
    static Optional<String> foreign(String name, Set<String> owners, Set<String> shown) {
        return foreign(name, owners, shown, Set.of());
    }

    /**
     * {@link #foreign(String, Set, Set)}, {@code groups} the names of the map's groups among the owners: a group is no
     * screen a button's {@code unlike} is set on, so the twin is told apart by a picture of the screen shown instead.
     */
    static Optional<String> foreign(String name, Set<String> owners, Set<String> shown, Set<String> groups) {
        if (owners.isEmpty() || shown.isEmpty() || owners.stream().anyMatch(shown::contains)) return Optional.empty();
        Optional<String> there = owners.stream().filter(o -> !groups.contains(o)).sorted().findFirst();
        String here = shown.stream().sorted().findFirst().orElseThrow();
        String whose = " — " + String.join(", ", owners.stream().sorted().toList()) + "'s, not " + here + "'s: a twin. ";
        return Optional.of(there.map(screen -> whose + "Cut what it stands on here, then edit_map set_input screen "
                + screen + " picture " + name + " unlike [that cut].")
                .orElse(whose + "Tell " + here + " by a marker of its own, never by " + name + "."));
    }
}
