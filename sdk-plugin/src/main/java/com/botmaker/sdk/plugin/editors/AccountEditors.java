// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.Pills;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.internal.place.PlaceKeys;
import com.botmaker.sdk.plugin.emulator.AccountPool;
import com.botmaker.sdk.plugin.emulator.SdkPools;
import com.botmaker.sdk.plugin.emulator.accounts.AccountsWindow;
import com.botmaker.sdk.plugin.exprs.ValueExprs;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;

import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The editor of the bot's {@code Account account()} (2026-11-27): a pill offering no account and every account of this
 * PC's book (2026-12-01, {@link SdkPools#accounts}), and
 * last <i>Accounts…</i>, the book's window, where they are kept. Several runs at once are each dealt one instead of
 * this value.
 */
public final class AccountEditors {

    private static final String NONE = "No account";
    /** The pill's last item: the book itself, where an account and its password are kept (2026-11-28). */
    static final String ACCOUNTS = "Accounts…";

    private AccountEditors() {}

    public static Node account(ValueContext ctx) {
        MenuButton pill = Pills.bare(label(ctx.value(Account.class).orElse(null)));
        Pills.onOpen(pill, () -> {
            List<MenuItem> items = new ArrayList<>();
            items.add(Pills.item(NONE, () -> choose(ctx, pill, Account.none())));
            items.addAll(offered(() -> SdkPools.accounts(ctx.services()),
                    each -> Pills.item(label(each), () -> choose(ctx, pill, each))));
            StudioServices services = ctx.services();
            if (services != null && services.hasUi()) {
                items.add(new SeparatorMenuItem());
                items.add(Pills.item(ACCOUNTS, () -> AccountsWindow.open(services)));
            }
            return items;
        });
        return pill;
    }

    /**
     * The editor of a bot's own {@code GoogleAccount} parameter (2026-11-30): a pill offering no account and the book's
     * Google accounts only, then <i>Accounts…</i>.
     */
    public static Node googleAccount(ValueContext ctx) {
        MenuButton pill = Pills.bare(googleLabel(ctx.value(GoogleAccount.class).orElse(null)));
        Pills.onOpen(pill, () -> {
            List<MenuItem> items = new ArrayList<>();
            items.add(Pills.item(NONE, () -> chooseGoogle(ctx, pill, GoogleAccount.none())));
            items.addAll(offered(() -> googleOffered(ctx.services()),
                    each -> Pills.item(googleLabel(each), () -> chooseGoogle(ctx, pill, each))));
            StudioServices services = ctx.services();
            if (services != null && services.hasUi()) {
                items.add(new SeparatorMenuItem());
                items.add(Pills.item(ACCOUNTS, () -> AccountsWindow.open(services)));
            }
            return items;
        });
        return pill;
    }

    /** An item per account of {@code accounts}; one nobody can pick, saying why, when the book cannot be read. */
    static <A> List<MenuItem> offered(Supplier<List<A>> accounts, Function<A, MenuItem> item) {
        try {
            return accounts.get().stream().map(item).toList();
        } catch (UncheckedIOException unread) {
            MenuItem why = new MenuItem(unread.getMessage());
            why.setDisable(true);
            return List.of(why);
        }
    }

    /** A Google account beside a declared value, as the pill says it. */
    public static Node googlePreview(ValueContext ctx) {
        return ctx.value(GoogleAccount.class).map(account -> (Node) new Label(googleLabel(account))).orElse(null);
    }

    /** What the Google account pill offers besides none: the book's Google accounts, in its order. */
    static List<GoogleAccount> googleOffered(StudioServices services) {
        return AccountPool.googleCandidates(services).stream().filter(account -> !account.isNone()).toList();
    }

    private static void chooseGoogle(ValueContext ctx, MenuButton pill, GoogleAccount picked) {
        Optional<String> refused = ctx.set(ValueExprs.googleAccount(picked));
        if (refused.isPresent()) {
            if (ctx.services() != null) ctx.services().status(refused.get());
            return;
        }
        pill.setText(googleLabel(picked));
    }

    private static String googleLabel(GoogleAccount account) {
        return account == null || account.isNone() ? NONE : account.login();
    }

    /** The account beside a declared value, as the pill says it. */
    public static Node preview(ValueContext ctx) {
        return ctx.value(Account.class).map(account -> (Node) new Label(label(account))).orElse(null);
    }

    private static void choose(ValueContext ctx, MenuButton pill, Account picked) {
        Optional<String> refused = ctx.set(ValueExprs.account(picked));
        if (refused.isPresent()) {
            if (ctx.services() != null) ctx.services().status(refused.get());
            return;
        }
        pill.setText(label(picked));
    }

    /** An account for a person: its login, and where it plays when it is kept for one place. */
    static String label(Account account) {
        if (account == null || account.isNone()) return NONE;
        return account.playsAt().map(place -> account.login() + " at " + PlaceKeys.said(place))
                .orElse(account.login());
    }
}
