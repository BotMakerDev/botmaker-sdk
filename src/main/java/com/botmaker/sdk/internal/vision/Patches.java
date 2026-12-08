// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.sdk.internal.vision.Features.Tokens;

import java.awt.image.BufferedImage;

/** What gives an image's patch vectors: the model ({@link Features}), or a test's stand-in for it. */
@FunctionalInterface
public interface Patches {

    /** {@code image} resized to {@code width} by {@code height}, both multiples of {@link Features#PATCH}, and run. */
    Tokens tokens(BufferedImage image, int width, int height);
}
