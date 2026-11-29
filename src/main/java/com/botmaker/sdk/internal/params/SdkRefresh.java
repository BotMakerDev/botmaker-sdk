// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Refresh;

import java.lang.reflect.Method;
import java.util.OptionalLong;

/**
 * Answers bot-api's {@link Refresh} over {@link RunFacts}: which groups are {@code @Facts}, how long their readings
 * hold, and reading one again on its screen (2026-11-29). Found by {@code ServiceLoader} ({@code META-INF/services}),
 * so a run, a test and a plain {@code java} with the SDK on the classpath know the facts alike.
 */
public final class SdkRefresh implements Refresh {

    @Override
    public boolean isFacts(Class<?> group) {
        return RunFacts.isFactsGroup(group);
    }

    @Override
    public OptionalLong holdsMs(Method parameter) {
        return RunFacts.holdsMs(parameter);
    }

    @Override
    public boolean refresh(Method parameter) {
        return RunFacts.refresh(parameter);
    }
}
