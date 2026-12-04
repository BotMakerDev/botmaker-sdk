// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.config;

import com.botmaker.plugin.api.run.ScopeAxis;

/**
 * The SDK's axes of a game's data (spec {@code 2026-12-04-params-variants-design.md} § Worlds, locks and fact scopes):
 * a run's scope and its session lock are a value on these, then the keys the bot's author made. The core counts locks
 * by these names, so a renamed constant is a new axis.
 */
public enum GameAxis implements ScopeAxis {
    /** The world a run plays in, by its id in this PC's account book: launch targets that share accounts and data. */
    WORLD
}
