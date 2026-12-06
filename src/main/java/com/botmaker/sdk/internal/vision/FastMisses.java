// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.internal.emulator.BotReference;
import com.botmaker.sdk.internal.screens.ScreenValues;
import com.botmaker.sdk.internal.trace.Say;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The pictures a run on a {@code FAST} reference only just failed to match (2026-12-06): the graphics card may draw
 * them otherwise than the card they were cut on. Each is said once per run as a warning carrying its screen, picture
 * and score, so the run's report lists it; the run goes on, the miss is a miss as on any renderer.
 *
 * <p>Only a near miss is said, within {@link #NEAR} of the confidence asked: a picture looked for while it is not on
 * the screen scores far lower, and every {@code while (find(…))} loop would list it.
 */
public final class FastMisses {

    /** How far below the confidence a score still counts as the picture drawn otherwise. */
    static final double NEAR = 0.15;

    private static final Set<String> SAID = ConcurrentHashMap.newKeySet();

    private FastMisses() {}

    /** Forgets which pictures were said: a new run, or a new renderer. */
    public static void reset() {
        SAID.clear();
    }

    /** {@code picture} scored {@code score} where {@code confidence} was asked, on the bot's renderer. */
    public static void missed(String picture, double score, double confidence) {
        missed(BotReference.renderer(), picture, score, confidence);
    }

    /** Whether the miss was said: on {@code FAST}, near enough, and the first of that picture this run. */
    static boolean missed(Renderer renderer, String picture, double score, double confidence) {
        // At or above the confidence it matched, and lost to a look-alike: the map's doing, not the graphics card's.
        if (renderer != Renderer.FAST || picture == null || picture.isBlank() || score < confidence - NEAR
                || score >= confidence || !SAID.add(picture)) {
            return false;
        }
        String scored = String.format(Locale.ROOT, "%.2f", score);
        Say.warn(picture + " only just failed to match (" + scored + ", "
                + String.format(Locale.ROOT, "%.2f", confidence) + " asked): the reference draws on the graphics card,"
                + " which may draw it otherwise", Map.of(ScreenValues.PICTURE, picture, ScreenValues.SCORE, scored));
        return true;
    }
}
