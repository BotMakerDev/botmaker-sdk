// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.shared.emulator.reference.ThisPc;

/**
 * This PC's settings for every reference device (spec {@code 2026-12-06-reference-pc-settings-design.md}), one of the
 * SDK's values of this PC ({@code SdkRunValues.REFERENCE_PC}): the Emulators window changes them, and every boot and
 * build of a reference device reads them through shared's {@link ThisPc}, which the host points at its values and a
 * run at {@code RunHost.referencePc()}.
 */
public final class ReferencePc {

    private ReferencePc() {}

    /**
     * Points {@link ThisPc} at the run's values of this PC: a run's boots read what the user set. A run cannot tell
     * "none kept" from "not served", so an empty read is unknown: its boots then rebuild nothing for the settings (the
     * host's boots do, which read them for certain).
     */
    public static void forRun() {
        ThisPc.readFrom(() -> SdkRun.channel().referencePc().read().map(HostReferencePc::settings));
    }
}
