// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

/**
 * How the emulator's display is turned while the bot works, {@code Sdk.rotation()} (2026-12-01): auto-rotate off, the
 * display held at this turn, so the app is laid out as its pictures were cut.
 */
public enum Rotation {
    PORTRAIT(0, "Portrait"),
    LANDSCAPE(1, "Landscape"),
    REVERSE_PORTRAIT(2, "Portrait, upside down"),
    REVERSE_LANDSCAPE(3, "Landscape, turned the other way");

    private final int quarterTurns;
    private final String displayName;

    Rotation(int quarterTurns, String displayName) {
        this.quarterTurns = quarterTurns;
        this.displayName = displayName;
    }

    /** Android's {@code user_rotation}: quarter turns from the display's own. */
    public int quarterTurns() {
        return quarterTurns;
    }

    public String displayName() {
        return displayName;
    }
}
