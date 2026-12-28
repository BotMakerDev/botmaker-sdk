// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.internal.place.PlaceKeys;

/**
 * The words a person reads for what the SDK's pools deal: the pills in Studio and a parameter on the phone say the same.
 * No JavaFX here, since the core asks them with no window.
 */
public final class PoolWords {

    /** {@code Place.android("")}, no place picked: the capture source's instance, or where {@code RunIn.where} says. */
    public static final String OWN_PLACE = "Where it plays alone";

    /** The choice of playing with no account. */
    public static final String NO_ACCOUNT = "No account";

    private PoolWords() {}

    /** An instance by its name, the desktop, a private display by its number, a VM by its name. */
    public static String place(Place place) {
        if (place == null || place.kind() == Place.Kind.ANDROID && place.name().isEmpty()) return OWN_PLACE;
        return PlaceKeys.said(place);
    }

    /** An account's login, and where it plays when it is kept for one place. */
    public static String account(Account account) {
        if (account == null || account.isNone()) return NO_ACCOUNT;
        return account.playsAt().map(place -> account.login() + " at " + PlaceKeys.said(place))
                .orElse(account.login());
    }

    /** A Google account's login. */
    public static String google(GoogleAccount account) {
        return account == null || account.isNone() ? NO_ACCOUNT : account.login();
    }
}
