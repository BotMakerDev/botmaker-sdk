// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.host;

import com.botmaker.sdk.api.secrets.Secret;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.shared.emulator.google.PasswordStore;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Google account's password is the secret {@code google:<email>}, which the sign-in door types (2026-11-28, the
 * user's call: one store); one the old {@code BotMaker Google} store kept moves there when first read.
 */
class GoogleSecretsTest {

    private static final class Store implements PasswordStore {
        final Map<String, char[]> kept = new HashMap<>();
        boolean refuses;

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public Optional<char[]> read(String name) {
            char[] value = kept.get(name.strip().toLowerCase(Locale.ROOT));
            return value == null ? Optional.empty() : Optional.of(value.clone());
        }

        @Override
        public boolean remember(String name, char[] value) {
            if (refuses) return false;
            kept.put(name.strip().toLowerCase(Locale.ROOT), value.clone());
            return true;
        }

        @Override
        public void forget(String name) {
            kept.remove(name.strip().toLowerCase(Locale.ROOT));
        }
    }

    private static final class Index implements KeptSecrets.Index {
        HostSecrets rows = HostSecrets.none();

        @Override
        public HostSecrets read() {
            return rows;
        }

        @Override
        public void change(String label, UnaryOperator<HostSecrets> edit) {
            rows = edit.apply(rows);
        }
    }

    private final Store secrets = new Store();
    private final Store old = new Store();
    private final Index index = new Index();
    private final GoogleSecrets google = new GoogleSecrets(index, secrets, old);

    @Test
    void aRememberedPasswordIsTheAccountsSecret() throws IOException {
        assertTrue(google.remember("A.B@gmail.com", "pw".toCharArray()));
        String name = Account.google("a.b@gmail.com").password().name();
        assertEquals("google:a.b@gmail.com", name);
        assertArrayEquals("pw".toCharArray(), secrets.read(name).orElseThrow());
        assertEquals(List.of(new HostSecrets.Kept(name, SecretKind.PASSWORD.id())), index.read().list());
        assertTrue(google.remembered("a.b@gmail.com"));
    }

    @Test
    void anOldEntryMovesWhenRead() throws IOException {
        old.remember("a.b@gmail.com", "pw".toCharArray());
        assertArrayEquals("pw".toCharArray(), google.read("a.b@gmail.com").orElseThrow());
        assertTrue(old.kept.isEmpty(), "the old entry is gone once copied");
        assertArrayEquals("pw".toCharArray(), secrets.read("google:a.b@gmail.com").orElseThrow());
        assertEquals(1, index.read().list().size());
    }

    @Test
    void anOldEntryStaysWhenItsCopyIsRefused() {
        old.remember("a.b@gmail.com", "pw".toCharArray());
        secrets.refuses = true;
        assertArrayEquals("pw".toCharArray(), google.read("a.b@gmail.com").orElseThrow(), "still typed");
        assertFalse(old.kept.isEmpty(), "never deleted before its copy is kept");
    }

    /** What the sign-in door does before it looks a secret up: an old Google password becomes the secret it names. */
    @Test
    void moveOldMovesOnlyAGoogleAccountsPassword() {
        old.remember("a.b@gmail.com", "pw".toCharArray());
        old.remember("farm", "other".toCharArray());
        google.moveOld(Secret.of("farm"));
        assertTrue(secrets.kept.isEmpty(), "not a Google account's secret");
        google.moveOld(Account.google("A.B@gmail.com").password());
        assertArrayEquals("pw".toCharArray(), secrets.read("google:a.b@gmail.com").orElseThrow());
        assertEquals(1, index.read().list().size());
        assertEquals(1, old.kept.size(), "only the Google entry left the old store");
    }

    @Test
    void forgetClearsBothStores() throws IOException {
        google.remember("a.b@gmail.com", "pw".toCharArray());
        old.remember("a.b@gmail.com", "older".toCharArray());
        google.forget("a.b@gmail.com");
        assertFalse(google.remembered("a.b@gmail.com"));
        assertTrue(old.kept.isEmpty() && secrets.kept.isEmpty());
        assertTrue(index.read().list().isEmpty());
    }
}
