// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.signin;

import com.botmaker.bot.keys.Key;
import com.botmaker.bot.secrets.Secret;

/**
 * A Google account of this PC's account book, as a bot's own parameter holds it (2026-11-30, spec
 * {@code 2026-11-30-linked-parameters-design.md}): {@code public GoogleAccount account() { return
 * GoogleAccount.of("main@gmail.com"); }} in a group of {@code params/bot/}. Several runs at once are each dealt one of
 * the book's Google accounts into every such parameter, the one a launch target's account playing at the run's place
 * signs in with first; a bot that calls another may link its own to the called bot's.
 *
 * <p>Its password is never in it: {@link #password()} names the secret this PC keeps for it, the same one the book's
 * {@code Account.google(login)} names.
 *
 * <p>It is the run's identity ({@link Key.Identity}): a world's session is one identity by default, the bot's first
 * such parameter, and {@link #none()} is none. The host keeps only a hash of the value as written.
 */
public final class GoogleAccount implements Key.Identity {

    private static final GoogleAccount NONE = new GoogleAccount("");

    private final String login;

    private GoogleAccount(String login) {
        this.login = login == null ? "" : login.strip();
    }

    /** The Google account whose email address is {@code login}. */
    public static GoogleAccount of(String login) {
        return new GoogleAccount(login);
    }

    /** No account: what a parameter starts as, and what a run is dealt when the book has no Google account. */
    public static GoogleAccount none() {
        return NONE;
    }

    /** Its email address, stripped; {@code ""} for none. */
    public String login() {
        return login;
    }

    /** Whether this names no account. */
    public boolean isNone() {
        return login.isEmpty();
    }

    /**
     * The secret this PC keeps the account's password as, {@code google:<login lower-cased>}, the book's own: the host
     * types it, and its value never reaches the run. None names an empty secret.
     */
    public Secret password() {
        return Account.google(login).password();
    }

    /** Equal by email address as written. */
    @Override
    public boolean equals(Object other) {
        return other instanceof GoogleAccount that && login.equals(that.login);
    }

    @Override
    public int hashCode() {
        return login.hashCode();
    }

    /** Its email address. */
    @Override
    public String toString() {
        return login;
    }
}
