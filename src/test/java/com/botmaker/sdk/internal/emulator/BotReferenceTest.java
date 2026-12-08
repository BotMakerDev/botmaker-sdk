// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotReferenceTest {

    private static final String AVD = ReferenceDevices.ANDROID_34_V1.recipe().avdName();

    /** A mapped bot dealt a Waydroid place, or the desktop, is refused, naming the reference it needs (spec § What the bot records). */
    @Test
    void mappedBotRefusesOtherPlace() {
        String why = refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, "Waydroid").orElseThrow();
        assertTrue(why.contains("Android 14 reference, v1") && why.contains(AVD) && why.contains("Waydroid"), why);
        String none = refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, "").orElseThrow();
        assertTrue(none.contains("no emulator runs") && none.contains(AVD), none);
    }

    /** A copy of its reference is where it plays. */
    @Test
    void aCopyOfTheReferenceIsAccepted() {
        assertTrue(refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, AVD).isEmpty());
        assertTrue(refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, AVD + " (2)").isEmpty());
    }

    /** A FAST bot plays on the graphics card's AVD only: the software one draws other pixels, and the reverse. */
    @Test
    void eachRendererPlaysOnItsOwnAvd() {
        String fast = AVD + "_fast";
        assertTrue(refusal(ReferenceVersion.ANDROID_34_V1, Renderer.FAST, fast).isEmpty());
        String why = refusal(ReferenceVersion.ANDROID_34_V1, Renderer.FAST, AVD).orElseThrow();
        assertTrue(why.contains(fast) && why.contains("graphics card"), why);
        assertTrue(refusal(ReferenceVersion.ANDROID_34_V1, Renderer.EXACT, fast).isPresent());
    }

    /** A bot naming no reference plays anywhere; one naming a version this SDK lacks is refused, not run bare. */
    @Test
    void noReferencePlaysAnywhereAndAnUnknownOneNowhere() {
        assertTrue(refusal(ReferenceVersion.NONE, Renderer.EXACT, "Waydroid").isEmpty());
        assertTrue(refusal(ReferenceVersion.UNKNOWN, Renderer.EXACT, AVD).orElseThrow()
                .contains("update BotMaker"));
        assertTrue(refusal(ReferenceVersion.ANDROID_34_V1, Renderer.UNKNOWN, AVD).orElseThrow()
                .contains("renderer this BotMaker does not know"));
    }

    /** A run hands over only what the bot holds: the last run's EXACT is not kept by a bot naming no renderer. */
    @Test
    void aRunStartsDrawnFast() {
        BotReference.drawnBy(Renderer.EXACT);

        BotReference.reset();

        assertEquals(Renderer.FAST, BotReference.renderer());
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
            assertTrue(refusal(BotReference.version(), Renderer.EXACT, "Phone_33").isPresent());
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

    /** A kept device of the reference plays at any version; a state-keeping bot plays on one alone, naming the tab. */
    @Test
    void aStateKeepingBotPlaysOnlyOnAKeptDeviceOfItsReference() {
        String fast = ReferenceDevices.ANDROID_34_V1.recipe().drawnBy(Gpu.HOST).avdName();
        Optional<KeptDevice> kept = Optional.of(new KeptDevice(fast + "_kept1", 1, "android-34", 1, Gpu.HOST,
                Instant.EPOCH, 1));
        Optional<KeptDevice> exact = Optional.of(new KeptDevice(AVD + "_kept1", 1, "android-34", 1, Gpu.SOFTWARE,
                Instant.EPOCH, 1));
        ReferenceVersion v1 = ReferenceVersion.ANDROID_34_V1;

        assertTrue(refusal(v1, Renderer.FAST, true, fast + "_kept1", kept).isEmpty());
        assertTrue(refusal(v1, Renderer.FAST, false, fast + "_kept1", kept).isEmpty(),
                "a bot that keeps no state may play there too");
        String copy = refusal(v1, Renderer.FAST, true, fast, Optional.empty()).orElseThrow();
        assertTrue(copy.contains("Reference devices tab") && copy.contains("it was given " + fast), copy);
        assertTrue(refusal(v1, Renderer.FAST, true, "", Optional.empty()).orElseThrow()
                .contains("Reference devices tab"));
        assertTrue(refusal(v1, Renderer.FAST, true, AVD + "_kept1", exact).isPresent(),
                "drawn by another renderer: another reference");
        Optional<KeptDevice> newer = Optional.of(new KeptDevice(fast + "_kept2", 2, "android-34", 1, Gpu.HOST,
                Instant.EPOCH, 2));
        assertTrue(refusal(v1, Renderer.FAST, true, fast + "_kept2", newer).isPresent(),
                "on a newer version than the bot's: never taken down, refused before its boot");
        assertTrue(refusal(ReferenceVersion.NONE, Renderer.FAST, true, "Phone_33", Optional.empty()).isEmpty(),
                "a bot naming no reference plays anywhere");
    }

    /**
     * A state-keeping bot is seen on a kept device of its reference, never on the reference its place may name: the
     * reference's game starts afresh, so mapping there would map a game no run plays.
     */
    @Test
    void aStateKeepingBotIsSeenOnItsKeptDevice() {
        ReferenceDevice fast = ReferenceDevices.ANDROID_34_V1.recipe().drawnBy(Gpu.HOST);
        KeptDevice one = new KeptDevice(fast.avdName() + "_kept1", 1, "android-34", 1, Gpu.HOST, Instant.EPOCH, 1);
        KeptDevice two = new KeptDevice(fast.avdName() + "_kept2", 2, "android-34", 1, Gpu.HOST, Instant.EPOCH, 1);
        KeptDevice exact = new KeptDevice(AVD + "_kept1", 1, "android-34", 1, Gpu.SOFTWARE, Instant.EPOCH, 1);
        List<KeptDevice> kept = List.of(exact, one, two);

        assertEquals(Optional.of(Place.android(one.avd())),
                BotReference.keptPlace(kept, fast, Place.android(fast.avdName())));
        assertEquals(Optional.of(Place.android(one.avd())), BotReference.keptPlace(kept, fast, null));
        assertEquals(Optional.of(Place.android(two.avd())),
                BotReference.keptPlace(kept, fast, Place.android(two.avd())));
        assertEquals(Optional.of(Place.android(one.avd())),
                BotReference.keptPlace(kept, fast, Place.android(exact.avd())), "another renderer's is not its");
        assertEquals(Optional.empty(), BotReference.keptPlace(List.of(exact), fast, null));
    }

    /** A bot that keeps no state, on no kept device. */
    private static Optional<String> refusal(ReferenceVersion named, Renderer drawnBy, String playsOn) {
        return refusal(named, drawnBy, false, playsOn, Optional.empty());
    }

    private static Optional<String> refusal(ReferenceVersion named, Renderer drawnBy, boolean keeps, String playsOn,
                                            Optional<KeptDevice> kept) {
        return BotReference.refusal(named, drawnBy, keeps, playsOn, kept);
    }
}
