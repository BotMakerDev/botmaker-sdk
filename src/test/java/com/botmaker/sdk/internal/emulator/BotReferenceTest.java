// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotReferenceTest {

    private static final String AVD = ReferenceDevices.ANDROID_34_V1.recipe().avdName();

    /** A mapped bot dealt a Waydroid place, or the desktop, is refused, naming the reference it needs (spec § What the bot records). */
    @Test
    void mappedBotRefusesOtherPlace() {
        String why = BotReference.refusal(ReferenceVersion.ANDROID_34_V1, "Waydroid").orElseThrow();
        assertTrue(why.contains("Android 14 reference, v1") && why.contains(AVD) && why.contains("Waydroid"), why);
        String none = BotReference.refusal(ReferenceVersion.ANDROID_34_V1, "").orElseThrow();
        assertTrue(none.contains("no emulator runs") && none.contains(AVD), none);
    }

    /** A copy of its reference is where it plays. */
    @Test
    void aCopyOfTheReferenceIsAccepted() {
        assertTrue(BotReference.refusal(ReferenceVersion.ANDROID_34_V1, AVD).isEmpty());
    }

    /** A bot naming no reference plays anywhere; one naming a version this SDK lacks is refused, not run bare. */
    @Test
    void noReferencePlaysAnywhereAndAnUnknownOneNowhere() {
        assertTrue(BotReference.refusal(ReferenceVersion.NONE, "Waydroid").isEmpty());
        assertTrue(BotReference.refusal(ReferenceVersion.UNKNOWN, AVD).orElseThrow().contains("update BotMaker"));
    }

    /** Each SDK version mirrors a shared recipe by id, so the api names no shared type. */
    @Test
    void everyVersionHasItsRecipe() {
        Arrays.stream(ReferenceVersion.values())
                .filter(version -> version != ReferenceVersion.NONE && version != ReferenceVersion.UNKNOWN)
                .forEach(version -> assertTrue(BotReference.recipeOf(version).isPresent(), version.id()));
        assertEquals(ReferenceVersion.ANDROID_34_V1, ReferenceVersion.fromId("android-34-v1"));
        assertEquals(ReferenceVersion.UNKNOWN, ReferenceVersion.fromId("android-99-v9"));
    }
}
