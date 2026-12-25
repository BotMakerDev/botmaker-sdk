// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.capture;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.input.Combo;

import java.util.Optional;

/**
 * A {@link CaptureSource} with an input of its own, an emulator's or a website's: nothing sent to it may reach the
 * desktop's pointer or keyboard. Its clicks, drags and scrolls are {@code CaptureSource}'s; its keys are here.
 * {@code Mouse} and {@code Keyboard} refuse, by the call's name, what such a source cannot do.
 */
public interface OwnInput {

    /** Presses {@code combo} and lets it go; false, with nothing pressed, when the source has no such key. */
    boolean press(Combo combo);

    /** Types {@code text} where the source's focus is. */
    void text(String text);

    /** Whether it takes a finger's gestures, a drag and a double tap; a website is pressed once at a time, paced. */
    default boolean gestures() {
        return true;
    }

    /** The input behind {@code source}, through a region and the ambient source; empty when it is the desktop's. */
    static Optional<OwnInput> of(CaptureSource source) {
        return switch (source) {
            case null -> Optional.empty();
            case OwnInput own -> Optional.of(own);
            case RegionSource region -> of(region.parent());
            case AmbientSource ambient -> of(Source.current());
            default -> Optional.empty();
        };
    }

    /** What {@code call} throws on {@code source}, which cannot do it. */
    static UnsupportedOperationException refused(String call, CaptureSource source) {
        return new UnsupportedOperationException(call + " cannot be done on " + source + ".");
    }
}
