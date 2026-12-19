// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.view;

import com.botmaker.plugin.api.StatusViewHolder;
import com.botmaker.plugin.api.run.StatusView;

/** The SDK's view of its runs' status, named by {@code statusViews}: a new {@link SdkStatusView} for each run shown. */
public final class SdkStatusViews implements StatusViewHolder {

    @Override
    public StatusView view() {
        return new SdkStatusView();
    }
}
