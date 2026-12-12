// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.bot.chains.Chains;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.sdk.api.vision.ImageTemplate;

/**
 * A value taken apart and put back the way the host writes it (spec {@code 2026-12-11-recorded-chains-design.md}): by
 * the calls it was built by, replayed, when it has them; else by its declared factory's parts alone, which say no link.
 */
public final class RoundTrips {

    private RoundTrips() {}

    /** {@code value} built again: its chain replayed, or {@code shape}'s factory called with its parts. */
    @SuppressWarnings("unchecked")
    public static <T> T of(ComponentType<T> shape, T value) {
        return Chains.of(value)
                .map(calls -> (T) Chains.replay(calls).orElseThrow(() -> new AssertionError("no replay of " + value)))
                .orElseGet(() -> shape.build(shape.components(value)));
    }

    /**
     * {@code new ImageTemplate(path)} with its constructor recorded, as a bot's woven {@code new} is; test classes are
     * not woven, so a picture built here by {@code new} would keep no calls and its links would be lost.
     */
    public static ImageTemplate picture(String path) {
        ImageTemplate picture = new ImageTemplate(path);
        try {
            Chains.built(picture, ImageTemplate.class.getConstructor(String.class), new Object[] {path});
        } catch (NoSuchMethodException e) {
            throw new AssertionError(e);
        }
        return picture;
    }
}
