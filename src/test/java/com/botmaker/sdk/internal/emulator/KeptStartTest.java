// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.KeptUpgrade.Upgrade;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeptStartTest {

    private static final KeptDevice KEPT = new KeptDevice("BotMaker_android-34_v1_fast_kept1", 1, "android-34", 1,
            Gpu.HOST, Instant.EPOCH, 1);
    private static final Optional<ReferenceDevice> WANTED =
            Optional.of(ReferenceDevices.ANDROID_34_V1.recipe().drawnBy(Gpu.HOST));

    /** Booted, its repair waited for, then upgraded: in that order, before the game starts. */
    @Test
    void aKeptDeviceIsUpRepairedThenUpgradedBeforeTheGame() {
        Steps steps = new Steps(Optional.empty(), new Upgrade.Done(KEPT));

        assertEquals(Optional.empty(), KeptStart.ready(KEPT.avd(), WANTED, steps, line -> { }));
        assertEquals(List.of("up", "repair", "upgrade"), steps.done);
    }

    @Test
    void aRefusedUpgradeStopsTheRunSayingWhy() {
        Steps steps = new Steps(Optional.empty(), new Upgrade.Refused("kept 1 is on v2, never goes down a version"));

        assertEquals(Optional.of("kept 1 is on v2, never goes down a version"),
                KeptStart.ready(KEPT.avd(), WANTED, steps, line -> { }));
    }

    @Test
    void aDeviceThatDoesNotComeUpIsNeitherRepairedNorUpgraded() {
        Steps steps = new Steps(Optional.of("kept 1 did not come up"), new Upgrade.Same());

        assertEquals(Optional.of("kept 1 did not come up"), KeptStart.ready(KEPT.avd(), WANTED, steps, line -> { }));
        assertEquals(List.of("up"), steps.done);
    }

    @Test
    void anotherInstanceOrNoReferenceIsLeftAlone() {
        Steps steps = new Steps(Optional.empty(), new Upgrade.Same());

        assertEquals(Optional.empty(), KeptStart.ready("Phone_33", WANTED, steps, line -> { }));
        assertEquals(Optional.empty(), KeptStart.ready("", WANTED, steps, line -> { }));
        assertTrue(steps.done.isEmpty());
        assertEquals(Optional.empty(), KeptStart.ready(KEPT.avd(), Optional.empty(), steps, line -> { }));
        assertEquals(List.of("up", "repair"), steps.done, "a bot naming no reference upgrades nothing");
    }

    /** Steps over {@link #KEPT} alone, recording what ran. */
    private static final class Steps implements KeptStart.Steps {
        private final Optional<String> down;
        private final Upgrade upgrade;
        final List<String> done = new ArrayList<>();

        Steps(Optional<String> down, Upgrade upgrade) {
            this.down = down;
            this.upgrade = upgrade;
        }

        @Override
        public Optional<KeptDevice> keptOf(String instance) {
            return instance.equals(KEPT.avd()) ? Optional.of(KEPT) : Optional.empty();
        }

        @Override
        public Optional<String> up(KeptDevice device, Consumer<String> say) {
            done.add("up");
            return down;
        }

        @Override
        public void awaitRepair(KeptDevice device) {
            done.add("repair");
        }

        @Override
        public Upgrade upgrade(KeptDevice device, ReferenceDevice wanted, Consumer<String> say) {
            done.add("upgrade");
            return upgrade;
        }
    }
}
