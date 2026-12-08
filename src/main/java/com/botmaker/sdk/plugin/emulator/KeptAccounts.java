// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.shared.emulator.reference.KeptDevice;

/**
 * The accounts of kept devices (2026-12-08, spec {@code 2026-12-08-kept-devices-design.md} § Places, pools and the
 * account book): a guest save lives on one device, so a kept device made for a state-keeping bot with no account yet
 * gets a guest account of the bot's game, which plays there and signs in with nothing.
 */
public final class KeptAccounts {

    private KeptAccounts() {}

    /**
     * The guest account of {@code game}, launched by {@code launchTarget}, on {@code device}:
     * {@code "Sword x Staff on kept 1"}, playing at the device.
     */
    public static Account guestFor(KeptDevice device, String launchTarget, String game) {
        return Account.of(launchTarget, game.strip() + " on " + device.shownName()).playsAt(Place.android(device.avd()));
    }
}
