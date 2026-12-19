// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.CatalogHolder;
import com.botmaker.plugin.api.catalog.PaletteCatalog;
import com.botmaker.plugin.host.Palettes;
import com.botmaker.sdk.api.bot.Bot;

/**
 * The SDK's palette: the {@code @Palette} classes of the library's jar, where the host would not look (it scans the
 * plugin's own jar), and those still in this jar (decision 7 of the library-to-plugin design: the annotations stay on
 * the library, and the plugin's catalog reads them). Each jar is discovered as the host discovers one, and the two
 * are merged as the host merges plugins' palettes.
 */
public final class SdkCatalog implements CatalogHolder {

    @Override
    public PaletteCatalog catalog() {
        return Palettes.discover(Bot.class).mergedWith(Palettes.discover(SdkCatalog.class));
    }
}
