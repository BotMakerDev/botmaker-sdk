// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params.fixture;

/** The shapes the fixture's map reads rows into, as a bot's {@code Shapes} holds them. */
public final class Shapes {

    /** A row of the shop's recent visits. */
    public record Visit(String app, String when) {}

    private Shapes() {}
}
