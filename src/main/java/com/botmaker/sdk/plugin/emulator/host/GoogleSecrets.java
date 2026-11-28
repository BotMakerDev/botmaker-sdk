// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.host;

import com.botmaker.sdk.api.secrets.Secret;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.shared.emulator.google.KeyringStore;
import com.botmaker.shared.emulator.google.PasswordStore;

import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;

/**
 * The Google passwords remembered on this PC, keyed by email as the Emulators and Accounts windows ask them, each kept
 * as the secret its account's {@link Account#password()} names ({@code google:<email>}) among this PC's secrets: one
 * store, which the sign-in door types from too (2026-11-28, the user's call). A password the old store
 * ({@link KeyringStore#SERVICE}) kept moves into it when first read, and leaves the old store only once kept here.
 */
public final class GoogleSecrets implements PasswordStore {

    /** Where Google passwords were remembered before: read once each, to move it. Opened on first use. */
    public static final PasswordStore OLD = new KeyringStore();

    /** The secret name's prefix of a Google account's password. */
    private static final String PREFIX = Account.Kind.GOOGLE.id() + ":";

    private final KeptSecrets.Index index;
    private final PasswordStore secrets;
    private final PasswordStore old;

    /**
     * @param index   this PC's secrets' names and kinds
     * @param secrets the store their values are in ({@link KeptSecrets#store()})
     * @param old     the store Google passwords were remembered in before
     */
    public GoogleSecrets(KeptSecrets.Index index, PasswordStore secrets, PasswordStore old) {
        this.index = index;
        this.secrets = secrets;
        this.old = old;
    }

    /** This PC's Google passwords, among {@code index}'s secrets, the old ones moved as they are read. */
    public static GoogleSecrets of(KeptSecrets.Index index) {
        return new GoogleSecrets(index, KeptSecrets.store(), OLD);
    }

    /**
     * Moves the password the old store kept for {@code secret}, a Google account's, into this PC's secrets, so a
     * door that types secrets only finds it; nothing for any other secret, or one moved already. The value is cleared.
     */
    public void moveOld(Secret secret) {
        if (!secret.key().startsWith(PREFIX) || secrets.remembered(secret.key())) return;
        read(secret.key().substring(PREFIX.length())).ifPresent(value -> Arrays.fill(value, '\0'));
    }

    /** The secret {@code email}'s password is kept as. */
    static Secret secret(String email) {
        return Account.google(PasswordStore.key(email)).password();
    }

    @Override
    public boolean available() {
        return secrets.available();
    }

    @Override
    public Optional<char[]> read(String email) {
        if (PasswordStore.key(email).isEmpty()) return Optional.empty();
        Optional<char[]> kept = secrets.read(secret(email).key());
        if (kept.isPresent()) return kept;
        Optional<char[]> before = old.read(email);
        before.ifPresent(value -> {
            if (keep(email, value.clone())) old.forget(email);
        });
        return before;
    }

    @Override
    public boolean remember(String email, char[] password) {
        return !PasswordStore.key(email).isEmpty() && keep(email, password.clone());
    }

    @Override
    public void forget(String email) {
        try {
            KeptSecrets.forget(index, secrets, secret(email));
        } catch (IOException kept) {
            // the store kept it: the account still reads as remembered, and its window offers to forget it again
        }
        old.forget(email);
    }

    /** Keeps {@code value}, which this clears, as {@code email}'s secret; false when the store or the index refused. */
    private boolean keep(String email, char[] value) {
        try {
            return KeptSecrets.add(index, secrets, new KeptSecrets.Form(secret(email).name(), SecretKind.PASSWORD,
                    value)).kept();
        } catch (IOException | RuntimeException refused) {
            Arrays.fill(value, '\0');
            return false;
        }
    }
}
