// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.vision.FrameChange;
import com.botmaker.sdk.plugin.assist.ScreenDesk;

import java.awt.image.BufferedImage;
import java.time.Duration;

/**
 * One press of a person playing their game, and what the game did: all the map is written from, once kept.
 *
 * @param from    the screen it was made on; null before the map's first screen
 * @param act     what was sent to the game; null for nothing, the screen changing alone or a button only marked
 * @param pressed the button; null when the screen changed with nothing pressed, or by the Back key
 * @param input   that button's field on {@code from}, when the map has it; null otherwise
 * @param shows   the screen recognised once the game settled; null for none
 * @param title   the title read on it, its words offered as its name and its box as its marker; null when none was read
 * @param changed the share of the picture that changed, 0 to 1
 * @param before  the picture before the press, the button's own is cut from
 * @param after   the picture once settled, the screen's shot
 */
record PressRecord(String from, PlayAct act, PressBox pressed, String input, String shows, FrameTitle.Title title,
                   double changed, BufferedImage before, BufferedImage after) {

    /** What a press did to the map. */
    enum Meaning {
        /** A screen the map has not. */
        NEW_SCREEN,
        /** Another screen of the map. */
        KNOWN_SCREEN,
        /** The screen {@code from} was opened from. */
        WAY_BACK,
        /** Nothing opened. */
        NOTHING,
        /** The map knows it all already: nothing to write. */
        ON_THE_MAP,
        /** The same screen is recognised under a large change, a popup perhaps: only the user can tell. */
        UNCLEAR
    }

    /** From this share changed, a screen still recognised may have opened a popup over itself. */
    static final double LARGE = 0.3;

    Meaning meaning(ScreenGraph map) {
        if (from == null) return shows == null ? Meaning.NEW_SCREEN : Meaning.ON_THE_MAP;
        if (leads(map)) return Meaning.ON_THE_MAP;
        // A screen whose marker is not cut yet is never recognised, so a still picture counts as the same screen.
        if (shows == null) return changed < FrameChange.ANSWER_SHARE ? Meaning.NOTHING : Meaning.NEW_SCREEN;
        if (shows.equals(from)) return changed < LARGE ? Meaning.NOTHING : Meaning.UNCLEAR;
        return map.parent(from).filter(shows::equals).isPresent() ? Meaning.WAY_BACK : Meaning.KNOWN_SCREEN;
    }

    /** Whether the game's Back key did it. */
    boolean byKey() {
        return act instanceof PlayAct.BackKey;
    }

    /** How long the button was held; null for a plain click. */
    Duration held() {
        return act instanceof PlayAct.Hold hold ? hold.held() : null;
    }

    /** Whether {@link #title} is a screen of {@code map} already, so it cannot name another. */
    boolean nameTaken(ScreenGraph map) {
        return title != null && ScreenDesk.find(map, title.name()).isPresent();
    }

    /** The same press made on {@code screen}, which was named again since. */
    PressRecord on(String screen) {
        return new PressRecord(screen, act, pressed, input, shows, title, changed, before, after);
    }

    /** The same press, the screen recognised under the change being none: the user says it is a new one. */
    PressRecord toNewScreen() {
        return new PressRecord(from, act, pressed, input, null, title, changed, before, after);
    }

    /** Whether the map says where {@link #input} leads. */
    private boolean leads(ScreenGraph map) {
        return input != null && map.edges().stream()
                .anyMatch(edge -> from.equals(edge.from()) && edge.field().filter(input::equals).isPresent());
    }
}
