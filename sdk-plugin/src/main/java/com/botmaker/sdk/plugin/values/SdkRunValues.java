// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.values;

import com.botmaker.plugin.api.source.ManagedMethod;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.sdk.internal.capture.HostWindows;
import com.botmaker.sdk.internal.config.HostGoogleReads;
import com.botmaker.sdk.internal.emulator.HostReferencePc;
import com.botmaker.sdk.internal.plan.HostDone;
import com.botmaker.sdk.internal.values.SdkRunValue;

/**
 * The SDK's values of this PC that a run writes, each in {@code Runs.java} of the SDK's folder of this PC (2026-11-15,
 * {@code RunHostValues}). Declared here, the plugin's, since phase 3 of the SDK split: the library reads and changes
 * them through {@code RunHost}'s {@code Kept} values, which {@link ChannelHost} fills from these.
 */
public final class SdkRunValues {

    /** When each action was last done in a game by an account, and whether it held ({@code DoneRecords}). */
    public static final ManagedMethod<HostDone> DONE = ManagedValue.method(SdkRunValue.Id.DONE)
            .in(SdkRunValue.Holder.RUNS)
            .holds(HostDone.class, HostDone.none())
            .because("These are when each action was last done in a game by an account, or on an instance by a run"
                    + " told no account, and whether it held."
                    + " The bots' runs write them.");

    /** Every game's window ({@code AutoPicks}). */
    public static final ManagedMethod<HostWindows> WINDOWS = ManagedValue.method(SdkRunValue.Id.WINDOWS)
            .in(SdkRunValue.Holder.RUNS)
            .holds(HostWindows.class, HostWindows.none())
            .because("These are the windows the bots' runs picked for their games on this PC.");

    /** Every instance's last read of its Google accounts ({@code GoogleReads}). */
    public static final ManagedMethod<HostGoogleReads> GOOGLE_READS = ManagedValue.method(SdkRunValue.Id.GOOGLE_READS)
            .in(SdkRunValue.Holder.RUNS)
            .holds(HostGoogleReads.class, HostGoogleReads.none())
            .because("These are the Google accounts each emulator instance last said it holds, and since when."
                    + " BotMaker writes them each time it reads an instance.");

    /** This PC's settings for every reference device ({@code ReferencePc}): a run reads them to boot its device. */
    public static final ManagedMethod<HostReferencePc> REFERENCE_PC = ManagedValue.method(SdkRunValue.Id.REFERENCE_PC)
            .in(SdkRunValue.Holder.RUNS)
            .holds(HostReferencePc.class, HostReferencePc.none())
            .because("These are this PC's memory, cores, window scale and sound for every reference device; a"
                    + " memory or cores change rebuilds the devices. Change them in the Emulators window.");

    private SdkRunValues() {}
}
