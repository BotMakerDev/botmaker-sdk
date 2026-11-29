// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

/**
 * Any field of a {@link Screen}'s class: a {@link ScreenPart}, what the screen shows, or a {@link Do}, what is done
 * there (2026-11-29). The bot's Screens set takes either, so a tool can add an action as it adds a button.
 */
public sealed interface ScreenField permits ScreenPart, Do {}
