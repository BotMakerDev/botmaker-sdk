// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What Manage Pictures says of the templates it forgot. */
class ResourceManagerTest {

    @Test
    void onlyTheTemplatesForgottenAreCounted() {
        assertEquals("Forgot 2 templates whose file was gone.",
                ResourceManagerDialog.forgotten(List.of("ore", "gold"), List.of()));
        assertEquals("Forgot 1 template whose file was gone. Still used, so still declared in Pictures: gold.",
                ResourceManagerDialog.forgotten(List.of("ore", "gold"), List.of("gold")));
        assertEquals("Nothing was forgotten. Still used, so still declared in Pictures: ore, gold.",
                ResourceManagerDialog.forgotten(List.of("ore", "gold"), List.of("ore", "gold")));
    }
}
