// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.ReopenHolder;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.plugin.map.ScreenMap;

/** The SDK's windows a rebind closed, opened again: the 🗺 Screens window on its view and screen (2026-11-28). */
public final class SdkWindows implements ReopenHolder {

    @Override
    public boolean reopen(String key, StudioServices services) {
        return ScreenMap.reopen(key, services);
    }
}
