// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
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
        String why = BotReference.refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, "Waydroid").orElseThrow();
        assertTrue(why.contains("Android 14 reference, v1") && why.contains(AVD) && why.contains("Waydroid"), why);
        String none = BotReference.refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, "").orElseThrow();
        assertTrue(none.contains("no emulator runs") && none.contains(AVD), none);
    }

    /** A copy of its reference is where it plays. */
    @Test
    void aCopyOfTheReferenceIsAccepted() {
        assertTrue(BotReference.refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, AVD).isEmpty());
        assertTrue(BotReference.refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, AVD + " (2)").isEmpty());
    }

    /** A FAST bot plays on the graphics card's AVD only: the software one draws other pixels, and the reverse. */
    @Test
    void eachRendererPlaysOnItsOwnAvd() {
        String fast = AVD + "_fast";
        assertTrue(BotReference.refusal(ReferenceVersion.ANDROID_34_V1, Renderer.FAST, fast).isEmpty());
        String why = BotReference.refusal(ReferenceVersion.ANDROID_34_V1, Renderer.FAST, AVD).orElseThrow();
        assertTrue(why.contains(fast) && why.contains("graphics card"), why);
        assertTrue(BotReference.refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, fast).isPresent());
    }

    /** A bot naming no reference plays anywhere; one naming a version this SDK lacks is refused, not run bare. */
    @Test
    void noReferencePlaysAnywhereAndAnUnknownOneNowhere() {
        assertTrue(BotReference.refusal(ReferenceVersion.NONE, Renderer.EXACT, "Waydroid").isEmpty());
        assertTrue(BotReference.refusal(ReferenceVersion.UNKNOWN, Renderer.EXACT, AVD).orElseThrow()
                .contains("update BotMaker"));
        assertTrue(BotReference.refusal(ReferenceVersion.ANDROID_34_V1, Renderer.UNKNOWN, AVD).orElseThrow()
                .contains("renderer this BotMaker does not know"));
    }

    /** A run hands over only what the bot holds: the last run's FAST is not kept by a bot naming no renderer. */
    @Test
    void aRunStartsDrawnExact() {
        BotReference.drawnBy(Renderer.FAST);

        BotReference.reset();

        assertEquals(Renderer.EXACT, BotReference.renderer());
        assertEquals(ReferenceVersion.NONE, BotReference.version());
    }

    /**
     * "Try on v2": a run inside the scope plays on the version tried, whatever the bot names, through every run's reset;
     * closed, the bot's own again. The newest offered version is the one a new bot is given.
     */
    @Test
    void aTriedVersionPlaysInPlaceOfTheBots() {
        BotReference.reset();
        BotReference.use(ReferenceVersion.NONE);
        try (BotReference.Trying ignored = BotReference.tryOn(ReferenceVersion.ANDROID_34_V1)) {
            BotReference.reset();
            BotReference.use(ReferenceVersion.NONE);
            assertEquals(ReferenceVersion.ANDROID_34_V1, BotReference.version());
            assertEquals(ReferenceVersion.NONE, BotReference.named());
            assertTrue(BotReference.recipe().isPresent());
            assertTrue(BotReference.refusal(BotReference.version(), Renderer.EXACT, "Phone_33").isPresent());
        }
        assertEquals(ReferenceVersion.NONE, BotReference.version());
        assertEquals(ReferenceVersion.ANDROID_34_V1, BotReference.newest());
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
