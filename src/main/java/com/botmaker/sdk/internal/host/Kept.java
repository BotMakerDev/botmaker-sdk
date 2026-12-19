// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.host;

import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * One of the SDK's values of this PC as a run sees it (plan {@code 2026-12-19-sdk-split.md}, phase 3): what the
 * runs of this PC did, the windows they picked, what each instance last said it holds, the reference devices'
 * settings. The plugin keeps them in its values of this PC; the library only reads and changes them through this.
 *
 * @param <T> the value's type
 */
public interface Kept<T> {

    /** The value kept, empty when none is kept or nobody keeps it. */
    Optional<T> read();

    /** Applies {@code change} to what is kept: empty when it was, else why not. */
    Optional<String> update(UnaryOperator<T> change);

    /** A value nobody keeps: read empty, every change refused for {@code why}. */
    static <T> Kept<T> none(String why) {
        return new Kept<>() {
            @Override
            public Optional<T> read() {
                return Optional.empty();
            }

            @Override
            public Optional<String> update(UnaryOperator<T> change) {
                return Optional.of(why);
            }
        };
    }
}
