// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

/** What a run did about a window the map lacks over the game ({@link ScreenWalk#uncover}). */
public sealed interface Cover {

    /** Nothing covers the game, or nothing says so yet: it may be loading, or another app is in front. */
    record Clear() implements Cover {}

    /** The window is gone: the place {@code at} of the map shows, and {@code how} says what closed it. */
    record Uncovered(String at, String how) implements Cover {}

    /** The window is still there, or Back left the game: the run ends with {@code why}. */
    record Left(String why) implements Cover {}
}
