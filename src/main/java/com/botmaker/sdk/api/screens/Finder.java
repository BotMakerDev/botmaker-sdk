// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.vision.ImageTemplate;

/**
 * How a part of a {@link Screen} is found on what the game shows: by a picture, by words read in their area, from
 * another finder, at a spot, or by a node of the app's UI tree (2026-11-30).
 *
 * <p>{@link Mark}, {@link Button}, {@link TextButton}, {@link Readout} and {@link Scrolling} each say how they are
 * found with {@code by()}, whichever of their fields holds the answer, so a reader asks one question and matches one
 * type. A {@link Query} is the app's UI tree; no screen is mapped with it ({@code MapAudit} reports one).
 */
public sealed interface Finder {

    /** A cut picture, looked for near where it was cut. */
    record Picture(ImageTemplate picture) implements Finder {
    }

    /** Words read in their area. */
    record Words(Caption caption) implements Finder {
    }

    /** A node the app's UI tree holds. */
    record Query(Element element) implements Finder {
    }

    /** A spot {@code across} and {@code down} of what {@code of} finds, in its own widths and heights. */
    record Beside(Finder of, double across, double down) implements Finder {
    }

    /** An area measured from a picture the screen shows. */
    record Spot(Area area) implements Finder {
    }
}
