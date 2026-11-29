// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Params;

import java.util.Optional;

/**
 * Answers bot-api's {@link Params} over {@link RunParams} and {@link RunFacts}, as {@code Params} did itself while it
 * was the SDK's (until 2026-11-29). Found by {@code ServiceLoader} ({@code META-INF/services}), so a run, a test and a
 * plain {@code java} with the SDK on the classpath read and write parameters alike, with no agent to install it.
 */
public final class SdkParams implements Params.Service {

    @Override
    public <G, T> void set(Params.Of<G, T> parameter, T value) {
        RunParams.set(parameter, value);
    }

    @Override
    public <G, T> T get(Params.Of<G, T> parameter) {
        return RunParams.get(parameter, parameter);
    }

    @Override
    public <G, T> Optional<T> known(Params.Of<G, T> parameter) {
        return RunParams.known(parameter, parameter);
    }

    @Override
    public <G, T> void forget(Params.Of<G, T> parameter) {
        RunParams.forget(parameter);
    }

    @Override
    public <G, T> Optional<T> refresh(Params.Of<G, T> parameter) {
        return RunFacts.refresh(parameter, parameter);
    }
}
