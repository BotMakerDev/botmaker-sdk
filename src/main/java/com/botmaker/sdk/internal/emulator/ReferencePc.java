// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.plugin.api.managed.RunHostValues;
import com.botmaker.plugin.api.source.ManagedMethod;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.sdk.internal.plan.SdkRunValue;
import com.botmaker.shared.emulator.reference.ThisPc;

/**
 * This PC's settings for every reference device (spec {@code 2026-12-06-reference-pc-settings-design.md}), one of the
 * SDK's values of this PC: the Emulators window changes them, and every boot and build of a reference device reads them
 * through shared's {@link ThisPc}, which the host points at its values and a run at {@link RunHostValues}.
 */
public final class ReferencePc {

    /** This PC's settings, in {@code Runs.java} of the SDK's folder of this PC: a run reads them to boot its device. */
    public static final ManagedMethod<HostReferencePc> VALUE = ManagedValue.method(SdkRunValue.Id.REFERENCE_PC)
            .in(SdkRunValue.Holder.RUNS)
            .holds(HostReferencePc.class, HostReferencePc.none())
            .because("These are this PC's memory, cores, window scale and sound for every reference device; a"
                    + " memory or cores change rebuilds the devices. Change them in the Emulators window.");

    private ReferencePc() {}

    /**
     * Points {@link ThisPc} at the run's values of this PC: a run's boots read what the user set. A run cannot tell
     * "none kept" from "not served", so an empty read is unknown: its boots then rebuild nothing for the settings (the
     * host's boots do, which read them for certain).
     */
    public static void forRun() {
        ThisPc.readFrom(() -> RunHostValues.read(VALUE).map(HostReferencePc::settings));
    }
}
