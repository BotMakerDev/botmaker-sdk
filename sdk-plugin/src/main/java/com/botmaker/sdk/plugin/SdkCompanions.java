// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.CompanionHolder;
import com.botmaker.plugin.api.run.RunCompanion;
import com.botmaker.sdk.plugin.assist.CoordinatorHost;

/**
 * The companion of Keep exploring's and Discover's runs: their explore crew's Coordinator ({@link CoordinatorHost}),
 * given the plugin's tools, which {@code assist} cannot name all of ({@link SdkAssistant}).
 */
final class SdkCompanions implements CompanionHolder {

    @Override
    public RunCompanion companion() {
        return new CoordinatorHost(new SdkAssistant().tools());
    }
}
