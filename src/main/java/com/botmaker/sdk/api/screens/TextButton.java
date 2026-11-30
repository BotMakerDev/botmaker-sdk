// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

/**
 * Words on a {@link Screen} that are clicked, once a type of their own: {@code TextButton.of(Caption.of(…))}. A button
 * is found by one {@link Finder} now, and words are one of them, so it is {@code Button.of(Caption.of(…))}
 * (2026-11-30). Studio's upgrade rewrites a bot's {@code TextButton.of} to it.
 *
 * @deprecated use {@link Button#of(Caption)}; deleted in the release after this one, with its {@code @Migrate} rule
 */
@Deprecated(forRemoval = true)
public final class TextButton {

    private TextButton() {
    }

    /** {@code caption}'s words clicked where they are read. */
    public static Button of(Caption caption) {
        return Button.of(caption);
    }
}
