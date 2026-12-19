// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.config;

import com.botmaker.plugin.api.run.ScopeAxis;

/**
 * The SDK's axes of what a run holds on this PC (spec {@code 2026-12-04-params-variants-design.md} § Worlds, locks and
 * fact scopes): a lock's scope is a value on one or more of them. The core counts locks by these names, so a renamed
 * constant is a new axis.
 */
public enum HostAxis implements ScopeAxis {
    /** A PC, by {@code Place.pc()}: what a window id belongs to. */
    PC,
    /** A PC's mouse and keyboard, by the PC: one run takes it over at a time. */
    POINTER,
    /** An emulator instance, by its name: one run plays there at a time. */
    INSTANCE,
    /** A window of a PC's desktop, by its id, beside {@link #PC}: one run plays in it at a time. */
    WINDOW
}
