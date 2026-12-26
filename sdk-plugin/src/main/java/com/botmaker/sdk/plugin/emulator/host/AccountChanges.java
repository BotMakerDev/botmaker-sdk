// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.host;

import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.plugin.emulator.AccountPool;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.config.EmulatorConfig;
import com.botmaker.shared.emulator.google.AuthenticatorKeys;
import com.botmaker.shared.emulator.google.PasswordStore;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The changes to an account that touch both this PC's account book and what its credential store keeps for the account.
 * The two cannot change as one, so each change orders them for what a store that refuses leaves behind: a removal
 * empties the stores first, or the book would lose the row that offers to forget; a rename and a merge write the book
 * first and say what stayed under the old name. Every call reads the stores: never on FX.
 *
 * @param index         the list of secrets kept
 * @param secrets       the store of those secrets, which keeps a launch target's account's password
 * @param passwords     the store of every other account's password, by address
 * @param authenticator the Google accounts' authenticator keys
 */
public record AccountChanges(HostBook book, KeptSecrets.Index index, PasswordStore secrets, PasswordStore passwords,
                             AuthenticatorKeys authenticator) {

    /** What {@link #compare} found: whether each side has a password, and whether the two differ. No password. */
    public record Passwords(boolean kept, boolean absorbed, boolean differ) {}

    /**
     * A launch target's account added, or saved in place of the one {@code was} keys, its password moved with it when
     * its name changed, so {@code Account.password()} still names it. False when the account is saved but its password
     * stayed under its old name; throws when the account is not saved.
     */
    public boolean keep(AccountRecord.Key was, AccountRecord next) throws IOException {
        book.keep(was, next);
        if (was == null || was.equals(next.key())) return true;
        Secret from = secret(AccountRecord.ofLaunchTarget(was.target(), was.name(), ""));
        if (!secrets.available() || !secrets.remembered(from.key())) return true;
        // the account is saved already: a move that fails says so, never "not saved"
        try {
            return KeptSecrets.move(index, secrets, from, secret(next)).kept();
        } catch (IOException | RuntimeException moveFailed) {
            return false;
        }
    }

    /**
     * Takes the account out of the book, unless {@code config} lists it, which answers false. Its password, when
     * {@code forgetPassword}, and its authenticator key go first: a store that keeps one throws, and the account stays
     * in the book, whose row still offers to forget it.
     */
    public boolean remove(AccountRecord account, EmulatorConfig config, boolean forgetPassword) throws IOException {
        Set<AccountRecord.Key> held = HostBook.held(config);
        if (account.keys().stream().anyMatch(held::contains)) return false;
        if (forgetPassword && account.kind() == AccountRecord.Kind.LAUNCH_TARGET) {
            KeptSecrets.forget(index, secrets, secret(account));
        } else if (forgetPassword) {
            account.addresses().forEach(passwords::forget);
            if (account.addresses().stream().anyMatch(passwords::remembered)) {
                throw new IOException("this PC's credential store kept its password");
            }
        }
        if (account.kind() == AccountRecord.Kind.GOOGLE) {
            authenticator.forget(account.name());
            if (authenticator.has(account.name())) {
                throw new IOException("this PC's credential store kept its authenticator key");
            }
        }
        book.remove(account.key());
        return true;
    }

    /** The passwords kept for a merge of {@code from} into {@code into}, compared here, in BotMaker's process. */
    public Passwords compare(AccountRecord into, AccountRecord from) {
        char[] kept = password(into.addresses());
        char[] absorbed = password(from.addresses());
        try {
            return new Passwords(kept != null, absorbed != null,
                    kept != null && absorbed != null && !Arrays.equals(kept, absorbed));
        } finally {
            if (kept != null) Arrays.fill(kept, '\0');
            if (absorbed != null) Arrays.fill(absorbed, '\0');
        }
    }

    /**
     * Merges {@code from} into {@code into} in the book, then moves its authenticator key, unless {@code into} holds
     * one, and keeps one password under every address when {@code found} differ: {@code from}'s when
     * {@code keepAbsorbed}. Answers what to say of a key or a password that stayed where it was, else nothing; throws
     * when the book did not merge them, and nothing was moved.
     */
    public String merge(AccountRecord into, AccountRecord from, Passwords found, boolean keepAbsorbed)
            throws IOException {
        book.merge(into.key(), from.key());
        StringBuilder left = new StringBuilder();
        // a key is kept under the account's main address
        if (from.kind() == AccountRecord.Kind.GOOGLE && !authenticator.move(from.name(), into.name())) {
            left.append(" This PC's credential store refused to move the authenticator key of ").append(from.name())
                    .append(": forget it there, or set ").append(into.name()).append("'s again.");
        }
        if (!found.differ()) return left.toString();
        char[] chosen = password(keepAbsorbed ? from.addresses() : into.addresses());
        if (chosen == null) {
            return left.append(" The password picked was no longer in this PC's credential store: the two addresses"
                    + " keep their own.").toString();
        }
        try {
            boolean refused = false;
            for (String address : keepAbsorbed ? into.addresses() : from.addresses()) {
                if (passwords.remembered(address) && !passwords.remember(address, chosen)) refused = true;
            }
            if (refused) {
                left.append(" This PC's credential store refused the password picked: the two addresses keep their"
                        + " own.");
            }
        } finally {
            Arrays.fill(chosen, '\0');
        }
        return left.toString();
    }

    /** The first password kept under one of {@code addresses}, a fresh array the caller clears; or null. */
    private char[] password(List<String> addresses) {
        return addresses.stream().map(passwords::read).flatMap(Optional::stream).findFirst()
                .orElse(null);
    }

    private static Secret secret(AccountRecord account) {
        return AccountPool.account(account).password();
    }
}
