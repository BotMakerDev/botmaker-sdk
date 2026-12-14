// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.plugin.pictures.FxThread;
import javafx.application.Platform;

import java.util.function.Supplier;

/**
 * Runs a write on the JavaFX application thread and waits for it, for an assistant tool's handler, which the
 * host calls off that thread. The bot's Java is only written on the FX thread. The one class of this package
 * that links JavaFX, so declaring the tools links none.
 */
public final class FxCall {

    private FxCall() {}

    /**
     * {@code work}'s answer, computed on the FX thread, as {@link FxThread#call} gives it, timed as the call's
     * Studio part.
     */
    public static <T> T call(Supplier<T> work) {
        if (Platform.isFxApplicationThread()) return work.get();
        // Reading and writing the bot through Studio is a call's part of its own (2026-10-15).
        // The explore writer's frame goes with the work: the FX thread would otherwise see the assistant's screenshot.
        Supplier<T> carried = Frames.carried(work);
        return ToolTiming.timed(ToolTiming.Phase.STUDIO, () -> FxThread.call(carried));
    }
}
