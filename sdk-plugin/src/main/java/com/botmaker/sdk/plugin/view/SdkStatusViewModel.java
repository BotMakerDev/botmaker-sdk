// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.view;

import com.botmaker.plugin.api.run.RunStatus;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.sdk.plugin.plan.PlanViewModel;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the SDK's status view shows of a run, worked out with no window (2026-11-29): where it plays (the live
 * capture's instance), the area of the readout to frame on that capture, the plan's tiers with the goal at work, and
 * an ask's pictures as a picker.
 */
public final class SdkStatusViewModel {

    /** The fact a run's status names its place by ({@code PlanRun}). */
    static final String PLACE = "Place";

    /** How sure a match of the readout on the live frame is before it is framed. */
    static final double FRAMED_AT = 0.9;

    /** What a headline says when a goal is at work, before its name. */
    private static final String WORKING = "Working on ";

    /** One goal of the plan's tiers, as the view lists it: its name, how it stands, and whether it is at work. */
    public record Goal(String name, String said, boolean atWork) {}

    private SdkStatusViewModel() {}

    /** The instance the run plays at, as the status names it; empty when it names none. */
    public static Optional<String> place(RunStatus status) {
        return status.facts().stream().filter(fact -> fact.name().equals(PLACE)).map(RunStatus.Fact::value)
                .filter(value -> !value.isBlank()).findFirst();
    }

    /** The picture a waiting status shows its user (the readout's cut), decoded; empty while it waits on nothing. */
    public static Optional<BufferedImage> readout(RunStatus status) {
        if (!status.isWaiting() || status.pictures().isEmpty()) return Optional.empty();
        return decode(status.pictures().getFirst().bytes());
    }

    /** Where {@code readout} shows on the live {@code frame}, to frame it there; empty when it does not show. */
    public static Optional<Rect> framed(BufferedImage frame, BufferedImage readout) {
        if (readout.getWidth() > frame.getWidth() || readout.getHeight() > frame.getHeight()) return Optional.empty();
        MatchResult best = ImageFinder.bestMatch(ImageTemplate.of("readout", readout), new StillSource(frame));
        return best.isFound() && best.confidence() >= FRAMED_AT ? Optional.of(best.rect()) : Optional.empty();
    }

    /** The goals of {@code plan}'s tiers, most important first, the one the headline works on marked at work. */
    public static List<List<Goal>> tiers(PlanViewModel plan, RunStatus status) {
        String working = status.headline().startsWith(WORKING) ? status.headline().substring(WORKING.length()) : "";
        return plan.tiers().stream().map(tier -> tier.chips().stream()
                .map(chip -> new Goal(chip.name(), chip.said(), chip.name().equals(working))).toList()).toList();
    }

    /** Whether an open ask shows its card's pictures to pick from: an ask is open and the card has pictures. */
    public static boolean picks(boolean asked, RunStatus status) {
        return asked && !status.pictures().isEmpty();
    }

    /**
     * The answer the picked pictures give, in picture order: the choices they stand for when the ask has one per
     * picture, else their places from 1, comma-separated ("2,5,7", a captcha's tiles); empty when none is picked.
     */
    public static String answer(Set<Integer> picked, int pictures, List<String> choices) {
        Set<Integer> sorted = new TreeSet<>(picked);
        sorted.removeIf(at -> at < 0 || at >= pictures);
        boolean byChoice = choices.size() == pictures;
        return String.join(",", sorted.stream().map(at -> byChoice ? choices.get(at) : String.valueOf(at + 1))
                .toList());
    }

    static Optional<BufferedImage> decode(byte[] bytes) {
        try {
            return Optional.ofNullable(ImageIO.read(new ByteArrayInputStream(bytes)));
        } catch (IOException unread) {
            return Optional.empty();
        }
    }
}
