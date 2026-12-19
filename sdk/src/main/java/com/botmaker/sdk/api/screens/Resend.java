// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import java.time.Duration;
import java.util.Objects;

/**
 * What a run presses while a screen waits on its user ({@link Setup#needsYou}) and no answer comes: the screen's own
 * input that asks again (Google's "Resend it", a "Resend code", a new captcha), pressed once the screen has shown
 * {@code after} with no change, then each {@code after} again, at most {@code times} times in all; after those it
 * only waits (2026-12-06, the user's call).
 *
 * @param input the screen's input that asks again: {@code CHECK_YOUR_PHONE.resendItLink}
 * @param after how long the screen shows, unanswered, before each press
 * @param times how many presses at most on one arrival
 */
public record Resend(Input input, Duration after, int times) {

    public Resend {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(after, "after");
        if (after.isNegative() || after.isZero()) {
            throw new IllegalArgumentException("Resend waits a time ahead, not " + after + ".");
        }
        if (times < 1) throw new IllegalArgumentException("Resend presses at least once, not " + times + " times.");
    }

    /** {@code input} pressed after {@code after} unanswered, each {@code after} again, at most {@code times} times. */
    public static Resend of(Input input, Duration after, int times) {
        return new Resend(input, after, times);
    }
}
