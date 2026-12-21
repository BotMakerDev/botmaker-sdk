// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.config.fixture.params.g.a;

import com.botmaker.bot.params.Param;
import com.botmaker.sdk.api.values.SdkValue;

/** One of the groups beside {@code fixture.plugins.g.a.Sdk}: this computer's run values, one method each. */
@Param
public class Running {

    /** A marked method read by its mark: any {@code @SdkValue} id serves, the test reads it back. */
    @SdkValue(SdkValue.Id.PLANS)
    public int plans() {
        return 2;
    }

    public int attempts() {
        return 3;
    }
}
