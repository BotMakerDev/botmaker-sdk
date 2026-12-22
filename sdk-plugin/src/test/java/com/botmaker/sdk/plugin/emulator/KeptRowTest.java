// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.internal.place.PlaceKeys;
import com.botmaker.sdk.plugin.emulator.host.MemoryHost;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeptRowTest {

    private static final String FAST = ReferenceDevices.ANDROID_34_V1.recipe().drawnBy(Gpu.HOST).avdName();
    private static final KeptDevice KEPT = new KeptDevice(FAST + "_kept1", 1, "android-34", 1, Gpu.HOST,
            Instant.EPOCH, 1);

    /** The Google account its accounts sign in with is shown masked; one of another place is not its. */
    @Test
    void aRowMasksTheGoogleAccount() {
        Account there = Account.of("emu-app:com.game", "main").signsInWith(Account.google("bob@gmail.com"))
                .playsAt(Place.android(KEPT.avd()));
        Account elsewhere = Account.of("emu-app:com.other", "alt").signsInWith(Account.google("eve@gmail.com"))
                .playsAt(Place.android("Pixel"));

        KeptRow row = KeptRow.of(KEPT, List.of(there, elsewhere, Account.none()), 3L << 30, new KeptRow.Status.Free());

        assertEquals("kept 1", row.name());
        assertEquals(List.of("b•••@gmail.com"), row.google());
        assertEquals("b•••@gmail.com", row.googleSaid());
        assertEquals(List.of("com.game"), row.games());
        assertEquals("up to 3.0 GB", row.disk());
        assertEquals("Free", row.state());
        assertTrue(row.down());
        assertEquals("—", KeptRow.of(KEPT, List.of(), 0, new KeptRow.Status.Free()).googleSaid());
    }

    /** The devices are listed though the account book cannot be read, no account named on them. */
    @Test
    void aBookThatCannotBeReadNamesNoAccount() {
        assertEquals(List.of(), KeptRow.book(MemoryHost.withUnreadableBook()));
    }

    /**
     * A running device says so and cannot be deleted; one behind names the version it moves to. Which run is on it is
     * not said: asking the live runs would hold the place from a starting run.
     */
    @Test
    void aRunningDeviceCannotBeDeleted() {
        KeptRow running = KeptRow.of(KEPT, List.of(), 0, new KeptRow.Status.Running());
        assertEquals("Running", running.state());
        assertFalse(running.down());
        KeptRow behind = KeptRow.of(KEPT, List.of(), 0, new KeptRow.Status.Behind(2));
        assertEquals("Needs upgrade to v2", behind.state());
        assertTrue(behind.down());
    }

    /** The guest made with a kept device plays on it and signs in with nothing, as the book reads it back. */
    @Test
    void theGuestPlaysOnItsDevice() {
        AccountRecord guest = new KeptAccounts.Guest("emu-app:com.zjcs.android.us", "Sword x Staff").on(KEPT);

        assertEquals("Sword x Staff on kept 1 (android-34 v1 fast)", guest.name());
        KeptDevice exact = new KeptDevice(ReferenceDevices.ANDROID_34_V1.recipe().avdName() + "_kept1", 1,
                "android-34", 1, Gpu.SOFTWARE, Instant.EPOCH, 1);
        assertNotEquals(guest.key(), new KeptAccounts.Guest("emu-app:com.zjcs.android.us", "Sword x Staff").on(exact)
                .key(), "kept 1 of each reference: two accounts, not one the book keeps once");
        assertTrue(guest.signsInWith().isEmpty());
        assertEquals(Optional.of(Place.android(KEPT.avd())), PlaceKeys.parse(guest.playsAt()));
        assertEquals(Optional.of(Place.android(KEPT.avd())), AccountPool.account(guest).playsAt());
    }
}
