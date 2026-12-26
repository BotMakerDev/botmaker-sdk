// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;

import java.util.Optional;
import java.util.function.Supplier;

/** Several writes of the bot made as one step of Studio's undo, or none of them. */
public final class Together {

    private Together() {}

    /**
     * {@code writes} sent to Studio together: all made as one step named {@code label}, or none. The refusal of one when
     * one was refused, Studio's or one {@code writes} answered; empty when all were made. Studio makes them in order at
     * the end, so a read inside {@code writes} sees the bot as it was before them all. On the FX thread.
     */
    public static Optional<String> write(StudioServices services, String label, Supplier<Optional<String>> writes) {
        try {
            return services.history().together(label, () -> writes.get().ifPresent(why -> {
                // Studio makes none of the writes only when it is told: an ordinary return sends those before this one.
                throw new Refused(why);
            }));
        } catch (Refused refused) {
            return Optional.of(refused.getMessage());
        } finally {
            ScreenMapRead.forget();
        }
    }

    /** Thrown out of a together to take its writes back: the message is why. */
    private static final class Refused extends RuntimeException {
        Refused(String why) {
            super(why, null, false, false);
        }
    }
}
