// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Pick;

import java.awt.image.BufferedImage;

/**
 * Asked by a {@link ScreenWalk} right before each press it chose by itself: a step of its way, what closes a popup.
 * A press it was told to make is asked once a list scrolled to it, on the frame that shows it. A bot's own walks are {@link #OPEN}; an unattended explore run's refuse what nobody watching may press. A refused
 * step is planned round, and a popup nothing may close is left as it is.
 */
@FunctionalInterface
public interface PressGate {

    /** Every press goes through: a run's walks, the assistant's. */
    PressGate OPEN = asked -> true;

    /** Whether the walk may press {@code asked} now. */
    boolean opens(Asked asked);

    /** {@code popup} stays on the game: this gate refused what would have closed it, and nothing else did. */
    default void left(String popup) {}

    /**
     * A press a walk is about to make on {@code frame}.
     *
     * @param screen  the screen or the popup it is on; null for an overlay the map lacks
     * @param edge    the way of the map it takes; null for the game's usual close button, for the platform's Back and
     *                for an input that is no way
     * @param input   what is pressed, the usual close button for a way back with no input; null for the platform's Back
     * @param pick    the copy pressed; null for the first
     * @param place   where it was found on {@code frame}; null when it is still to be found there
     * @param closing whether it closes a popup or an overlay, rather than walks on
     */
    record Asked(String screen, ScreenGraph.Edge edge, Input input, Pick pick, Rect place, BufferedImage frame,
                 boolean closing) {

        /** A step of a walk: {@code edge} pressed on its {@code pick} copy. */
        static Asked step(ScreenGraph.Edge edge, Pick pick, Rect place, BufferedImage frame) {
            return new Asked(edge.from(), edge, edge.via(), pick, place, frame, false);
        }

        /** A press the walk was told to make, of {@code input} on {@code screen}: by {@code edge}, null for no way. */
        static Asked told(String screen, ScreenGraph.Edge edge, Input input, Pick pick, Rect place,
                          BufferedImage frame) {
            return new Asked(screen, edge, input, pick, place, frame, false);
        }

        /** What closes {@code popup}: its own way back {@code edge}, else {@code input} with no way of the map. */
        static Asked close(String popup, ScreenGraph.Edge edge, Input input, Rect place, BufferedImage frame) {
            return new Asked(popup, edge, input, edge == null ? null : edge.pick(), place, frame, true);
        }
    }
}
