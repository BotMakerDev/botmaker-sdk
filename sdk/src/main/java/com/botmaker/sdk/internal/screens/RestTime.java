// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import java.time.Duration;

/** How long an end screen rests the run's identity ({@code Setup.rests}), in the user's words: "3 h", "45 min". */
public final class RestTime {

    private RestTime() {}

    /** {@code time} as whole hours when it is some, else as minutes: "3 h", "1 h 30 min", "45 min". */
    public static String words(Duration time) {
        long minutes = time.toMinutes();
        long hours = minutes / 60;
        long left = minutes % 60;
        if (hours == 0) return Math.max(1, left) + " min";
        return hours + " h" + (left == 0 ? "" : " " + left + " min");
    }
}
