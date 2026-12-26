// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.host;

import com.botmaker.sdk.plugin.emulator.AccountPool;
import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.config.EmulatorConfig;
import com.botmaker.shared.emulator.config.Layer;
import com.botmaker.shared.emulator.google.AuthenticatorKeys;
import com.botmaker.shared.emulator.google.PasswordStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A rename, a removal and a merge over the account book and the stores: what each leaves when a store refuses. */
class AccountChangesTest {

    /** A store in memory, which can refuse to keep and refuse to forget. */
    private static final class Store implements PasswordStore {
        final Map<String, String> kept = new HashMap<>();
        boolean refuses;
        boolean holds;

        private static String key(String name) {
            return name.strip().toLowerCase(Locale.ROOT);
        }

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public Optional<char[]> read(String name) {
            return Optional.ofNullable(kept.get(key(name))).map(String::toCharArray);
        }

        @Override
        public boolean remember(String name, char[] value) {
            if (!refuses) kept.put(key(name), new String(value));
            return !refuses;
        }

        @Override
        public void forget(String name) {
            if (!holds) kept.remove(key(name));
        }
    }

    private static final AccountRecord MAIN = new AccountRecord(AccountRecord.Kind.GOOGLE, "main@example.com");
    private static final AccountRecord ALT = new AccountRecord(AccountRecord.Kind.GOOGLE, "alt@example.com");
    private static final AccountRecord PLAYER = AccountRecord.ofLaunchTarget("emu-app:com.game", "player", "");
    private static final AccountRecord RENAMED = AccountRecord.ofLaunchTarget("emu-app:com.game", "renamed", "");
    private static final String KEY = "JBSWY3DPEHPK3PXP";

    @TempDir
    Path state;

    private final MemoryHost host = new MemoryHost();
    private final Store secrets = new Store();
    private final Store passwords = new Store();
    private final Store keys = new Store();

    private HostBook book() {
        return new HostBook(host.services(), state, Optional::empty);
    }

    private AccountChanges changes() {
        return new AccountChanges(book(), KeptSecrets.index(host.services()), secrets, passwords,
                new AuthenticatorKeys(keys));
    }

    private static String secret(AccountRecord account) {
        return AccountPool.account(account).password().key();
    }

    private void keepSecret(AccountRecord account, String value) throws IOException {
        KeptSecrets.add(KeptSecrets.index(host.services()), secrets, new KeptSecrets.Form(
                AccountPool.account(account).password().name(), SecretKind.PASSWORD, value.toCharArray()));
    }

    @Test
    void aStoreThatKeepsThePasswordLeavesTheBookAsItWas() throws IOException {
        book().addAll(List.of(MAIN, PLAYER));
        List<AccountRecord> before = book().kept();
        passwords.kept.put(MAIN.name(), "one");
        passwords.holds = true;
        assertThrows(IOException.class, () -> changes().remove(MAIN, EmulatorConfig.EMPTY, true));
        assertEquals(before, book().kept());

        keepSecret(PLAYER, "two");
        secrets.holds = true;
        assertThrows(IOException.class, () -> changes().remove(PLAYER, EmulatorConfig.EMPTY, true));
        assertEquals(before, book().kept());
    }

    @Test
    void aStoreThatKeepsTheAuthenticatorKeyLeavesTheBookAsItWas() throws IOException {
        book().add(MAIN);
        keys.kept.put(MAIN.name(), KEY);
        keys.holds = true;
        assertThrows(IOException.class, () -> changes().remove(MAIN, EmulatorConfig.EMPTY, false));
        assertEquals(List.of(MAIN), book().kept());
    }

    @Test
    void aRemovalEmptiesTheStoresUnlessAConfigurationListsTheAccount() throws IOException {
        book().add(MAIN);
        passwords.kept.put(MAIN.name(), "one");
        keys.kept.put(MAIN.name(), KEY);
        EmulatorConfig lists = EmulatorConfig.EMPTY.withEmulator(PlatformId.LDPLAYER, Layer.EMPTY.withAccount(MAIN));
        assertFalse(changes().remove(MAIN, lists, true));
        assertEquals(List.of(MAIN), book().kept());
        assertEquals(1, passwords.kept.size());

        assertTrue(changes().remove(MAIN, EmulatorConfig.EMPTY, true));
        assertTrue(book().kept().isEmpty());
        assertTrue(passwords.kept.isEmpty() && keys.kept.isEmpty());
    }

    @Test
    void aRenamedAccountTakesItsPasswordAlongOrSaysItStayed() throws IOException {
        book().add(PLAYER);
        keepSecret(PLAYER, "one");
        secrets.refuses = true;
        assertFalse(changes().keep(PLAYER.key(), RENAMED), "saved, its password under the old name");
        assertEquals(List.of(RENAMED), book().kept());
        assertEquals(Map.of(secret(PLAYER), "one"), secrets.kept);

        secrets.refuses = false;
        assertFalse(secrets.kept.isEmpty());
        assertTrue(changes().keep(RENAMED.key(), PLAYER), "no password under the name left: nothing to move");
        assertTrue(changes().keep(PLAYER.key(), RENAMED));
        assertEquals(Map.of(secret(RENAMED), "one"), secrets.kept);
    }

    @Test
    void anAccountTheBookRefusesMovesNoPassword() throws IOException {
        book().addAll(List.of(PLAYER, RENAMED));
        keepSecret(PLAYER, "one");
        assertThrows(IOException.class, () -> changes().keep(PLAYER.key(), RENAMED));
        assertEquals(Map.of(secret(PLAYER), "one"), secrets.kept);
    }

    @Test
    void aMergeKeepsThePasswordPickedAndMovesTheKey() throws IOException {
        merging();
        AccountChanges.Passwords found = changes().compare(MAIN.withAlias(ALT.name()), ALT);
        assertEquals(new AccountChanges.Passwords(true, true, true), found);

        assertEquals("", changes().merge(MAIN.withAlias(ALT.name()), ALT, found, true));
        assertEquals(1, book().kept().size());
        assertEquals("two", passwords.kept.get(MAIN.name()));
        assertEquals(Map.of(MAIN.name(), KEY), keys.kept);
    }

    @Test
    void aMergeSaysWhatAStoreLeftBehind() throws IOException {
        merging();
        AccountChanges.Passwords found = changes().compare(MAIN, ALT);
        passwords.refuses = true;
        keys.refuses = true;
        String left = changes().merge(MAIN.withAlias(ALT.name()), ALT, found, true);
        assertTrue(left.contains("authenticator key of alt@example.com"), left);
        assertTrue(left.contains("refused the password picked"), left);
        assertEquals("one", passwords.kept.get(MAIN.name()));
        assertEquals("two", passwords.kept.get(ALT.name()));
        assertEquals(Map.of(ALT.name(), KEY), keys.kept);
    }

    @Test
    void twoPasswordsDifferOnlyWhenBothAreKept() {
        assertEquals(new AccountChanges.Passwords(false, false, false), changes().compare(MAIN, ALT));
        passwords.kept.put(MAIN.name(), "one");
        assertEquals(new AccountChanges.Passwords(true, false, false), changes().compare(MAIN, ALT));
        passwords.kept.put(ALT.name(), "one");
        assertEquals(new AccountChanges.Passwords(true, true, false), changes().compare(MAIN, ALT));
    }

    /** Two entries of the book, a password under each, and an authenticator key under the one merged away. */
    private void merging() throws IOException {
        book().addAll(List.of(MAIN, ALT));
        passwords.kept.put(MAIN.name(), "one");
        passwords.kept.put(ALT.name(), "two");
        keys.kept.put(ALT.name(), KEY);
    }
}
