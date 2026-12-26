// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.sdk.internal.place.PlaceKeys;
import com.botmaker.sdk.plugin.emulator.host.HostBook;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.config.AccountRecord.Kind;
import com.botmaker.shared.emulator.config.AccountRecord.Verification;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * This PC's account book for the assistant (2026-12-03, the user's call): what the Accounts window does but a secret,
 * each change one step of this PC's undo, through {@link HostBook} as the window's are, and off the FX thread as the
 * window's are. The book never holds a password, and neither does this tool: a secret is set in the window and kept by
 * this PC's credential store, so removing an account that may have one (a Google or a launch target's) is the window's,
 * which forgets it too. An account is named by the ref list gives it ({@code google:main@gmail.com},
 * {@code launch-target:<target>/<name>}), or by a name or address only one account answers to.
 */
final class AccountTools {

    /** One act on the book. */
    sealed interface Action {
    }

    private static final String ACCOUNT = "the account: its ref as list names it, or an address only it has";

    @Describe("the book's accounts in its order, which a deal follows, each by its ref; never a secret")
    record List() implements Action {
    }

    @Describe("add an account; a google, facebook or mail one the book has gets the note")
    record Add(@Describe("google, facebook, mail or launch-target") String kind,
               @Describe("its email, or a launch target's account's name") String name,
               @Describe(value = "the user's words", optional = true) String note,
               @Describe(value = "a launch-target account's launch target: emu-app:com.game", optional = true)
               String target) implements Action {
    }

    @Describe("take a facebook or mail account no configuration lists and no account signs in with out of the book")
    record Remove(@Describe(ACCOUNT) String account) implements Action {
    }

    @Describe("move an account to the top: a run is dealt the book's accounts in order")
    record First(@Describe(ACCOUNT) String account) implements Action {
    }

    @Describe("keep an account from every run's deal (the user's own), or deal it again")
    record Deal(@Describe(ACCOUNT) String account,
                @Describe("false: no run is ever dealt it, nor a game's account that signs in with it; true: dealt")
                Boolean dealt) implements Action {
    }

    @Describe("set a launch-target account's links; each left out is cleared")
    record Link(@Describe(ACCOUNT) String account,
                @Describe(value = "the account it signs in with", optional = true) String signsInWith,
                @Describe(value = "the place it plays at: this-pc/android/MEmu_1", optional = true) String playsAt)
            implements Action {
    }

    @Describe("record another address of a Google account")
    record Alias(@Describe(ACCOUNT) String account, @Describe("the address") String address) implements Action {
    }

    @Describe("take an alias off a Google account")
    record Unalias(@Describe(ACCOUNT) String account, @Describe("the alias") String address) implements Action {
    }

    @Describe("set the second step a Google account's sign-in follows")
    record Verify(@Describe(ACCOUNT) String account,
                  @Describe("default, phone, code, authenticator, backup-code or ask") String method)
            implements Action {
    }

    static final java.util.List<AssistantTool<?>> TOOLS = java.util.List.of(ToolTiming.actions("accounts",
            "This PC's account book, as the Accounts window keeps it; never a password", Action.class,
            AccountTools::handle));

    private AccountTools() {}

    static AgentReply handle(Action action, AgentContext context) {
        StudioServices services = context == null ? null : context.services();
        if (services == null || services.hostValues() == null) {
            return AgentReply.refused("BotMaker keeps no values of this PC here.");
        }
        Set<AccountRecord.Key> held = action instanceof Remove ? HostBook.held(HostConfig.load(services).config())
                : Set.of();
        return act(action, HostConfig.accounts(services), held);
    }

    /** {@code action} on {@code book}; {@code held} the accounts an emulator's or instance's configuration lists. */
    static AgentReply act(Action action, HostBook book, Set<AccountRecord.Key> held) {
        try {
            if (action instanceof Add add) return add(add, book);
            java.util.List<AccountRecord> kept = book.kept();
            if (action instanceof List) return AgentReply.text(listed(kept, book.defaultVerification()));
            String typed = switch (action) {
                case Remove remove -> remove.account();
                case First first -> first.account();
                case Deal deal -> deal.account();
                case Link link -> link.account();
                case Alias alias -> alias.account();
                case Unalias unalias -> unalias.account();
                case Verify verify -> verify.account();
                case List list -> throw new IllegalStateException();
                case Add add -> throw new IllegalStateException();
            };
            Found found = find(kept, typed);
            if (found.refusal() != null) return AgentReply.refused(found.refusal());
            AccountRecord account = found.account();
            return switch (action) {
                case Remove remove -> remove(account, held, kept, book);
                case First first -> {
                    book.first(account.key());
                    yield AgentReply.text(ref(account) + " is first.");
                }
                case Deal deal -> {
                    if (deal.dealt() == null) yield AgentReply.refused("Say dealt: true or false.");
                    book.neverDealt(account.key(), !deal.dealt());
                    yield AgentReply.text(ref(account) + (deal.dealt() ? " is dealt to runs again."
                            : " is kept from every run's deal."));
                }
                case Link link -> link(link, account, kept, book);
                case Alias alias -> alias(alias.address(), account, book, true);
                case Unalias unalias -> alias(unalias.address(), account, book, false);
                case Verify verify -> verify(verify, account, book);
                case List list -> throw new IllegalStateException();
                case Add add -> throw new IllegalStateException();
            };
        } catch (IOException e) {
            return AgentReply.refused(e.getMessage());
        }
    }

    private static AgentReply add(Add add, HostBook book) throws IOException {
        Kind kind = Kind.fromId(add.kind() == null ? "" : add.kind().strip().toLowerCase(Locale.ROOT));
        if (kind == Kind.UNKNOWN) {
            return AgentReply.refused("No kind \"" + add.kind() + "\": google, facebook, mail or launch-target.");
        }
        if (add.name() == null || add.name().isBlank()) return AgentReply.refused("Name the account.");
        String note = add.note() == null ? "" : add.note();
        if (kind == Kind.LAUNCH_TARGET) {
            if (add.target() == null || add.target().isBlank()) {
                return AgentReply.refused("A launch-target account names its target: emu-app:com.game.");
            }
            AccountRecord account = AccountRecord.ofLaunchTarget(add.target(), add.name(), note);
            book.keep(null, account);
            return AgentReply.text("Added " + ref(account) + ".");
        }
        AccountRecord account = new AccountRecord(kind, add.name(), note);
        book.add(account);
        return AgentReply.text("Added " + ref(account) + ".");
    }

    /**
     * As the window's Remove: only one no configuration lists, and a secret's owner only there, which forgets it. One
     * another account signs in with is refused, where the window asks.
     */
    private static AgentReply remove(AccountRecord account, Set<AccountRecord.Key> held,
                                     java.util.List<AccountRecord> kept, HostBook book) throws IOException {
        if (account.keys().stream().anyMatch(held::contains)) {
            return AgentReply.refused(ref(account) + " is listed by an emulator's or instance's configuration; take "
                    + "it off there first.");
        }
        if (account.kind() == Kind.GOOGLE || account.kind() == Kind.LAUNCH_TARGET) {
            return AgentReply.refused(ref(account) + " may have a remembered password: remove it in the Accounts "
                    + "window, which forgets that too.");
        }
        java.util.List<AccountRecord> signingIn = HostBook.signingInWith(account, kept);
        if (!signingIn.isEmpty()) {
            return AgentReply.refused(signingIn.stream().map(AccountTools::ref).collect(Collectors.joining(", "))
                    + (signingIn.size() == 1 ? " signs" : " sign") + " in with " + ref(account)
                    + ": link another account there, or none, first.");
        }
        book.remove(account.key());
        return AgentReply.text("Removed " + ref(account) + ".");
    }

    private static AgentReply link(Link link, AccountRecord account, java.util.List<AccountRecord> kept,
                                   HostBook book) throws IOException {
        Optional<AccountRecord.Key> with = Optional.empty();
        if (link.signsInWith() != null && !link.signsInWith().isBlank()) {
            Found found = find(kept, link.signsInWith());
            if (found.refusal() != null) return AgentReply.refused(found.refusal());
            with = Optional.of(found.account().key());
        }
        String playsAt = link.playsAt() == null ? "" : link.playsAt().strip();
        if (!playsAt.isEmpty() && PlaceKeys.parse(playsAt).isEmpty()) {
            return AgentReply.refused("No place \"" + playsAt + "\": this-pc/android/<instance>, this-pc/desktop, "
                    + "this-pc/vm/<name> or this-pc/private-display/<n>.");
        }
        book.link(account.key(), with, playsAt);
        return AgentReply.text(ref(account) + " signs in with " + with.map(AccountRecord.Key::text).orElse("nothing")
                + " and plays at " + (playsAt.isEmpty() ? "any free place" : playsAt) + ".");
    }

    private static AgentReply alias(String typed, AccountRecord account, HostBook book, boolean add)
            throws IOException {
        if (account.kind() != Kind.GOOGLE) return AgentReply.refused("Only a Google account has aliases.");
        String address = typed == null ? "" : typed.strip().toLowerCase(Locale.ROOT);
        if (address.isEmpty()) return AgentReply.refused("An alias is an address.");
        if (add && account.answersTo(address)) {
            return AgentReply.refused(ref(account) + " answers to " + address + " already.");
        }
        if (!add && !account.aliases().contains(address)) {
            return AgentReply.refused(address + " is not one of " + ref(account) + "'s aliases.");
        }
        if (add) book.addAlias(account.key(), address);
        else book.removeAlias(account.key(), address);
        return AgentReply.text(add ? "Recorded " + address + " as " + ref(account) + "'s."
                : "Took " + address + " off " + ref(account) + ".");
    }

    private static AgentReply verify(Verify verify, AccountRecord account, HostBook book) throws IOException {
        if (account.kind() != Kind.GOOGLE) return AgentReply.refused("Only a Google account's sign-in verifies.");
        String id = verify.method() == null ? "" : verify.method().strip().toLowerCase(Locale.ROOT);
        Verification method = Verification.fromId(id);
        boolean known = method == Verification.DEFAULT ? id.equals(Verification.DEFAULT.id())
                : Verification.methods().contains(method);
        if (!known) {
            return AgentReply.refused("No method \"" + verify.method() + "\": default, "
                    + Verification.methods().stream().map(Verification::id).collect(Collectors.joining(", ")) + ".");
        }
        book.verify(account.key(), method);
        return AgentReply.text(ref(account) + " follows " + method.displayName() + "."
                + (method == Verification.AUTHENTICATOR ? " Its setup key is given in the Accounts window." : ""));
    }

    /** The book, one account a line: its ref, then what the window shows beside it. */
    static String listed(java.util.List<AccountRecord> kept, Verification byDefault) {
        if (kept.isEmpty()) return "The book is empty: add puts an account in it.";
        java.util.List<String> lines = new ArrayList<>();
        lines.add("Verification by default: " + byDefault.displayName() + ".");
        for (AccountRecord account : kept) {
            java.util.List<String> said = new ArrayList<>();
            if (account.neverDealt()) said.add("never dealt");
            if (!account.note().isEmpty()) said.add(account.note());
            if (!account.aliases().isEmpty()) said.add("aliases " + String.join(" ", account.aliases()));
            if (account.kind() == Kind.GOOGLE && account.verify() != Verification.DEFAULT) {
                said.add("verifies by " + account.verify().id());
            }
            account.signsInWith().ifPresent(key -> said.add("signs in with " + key.text()));
            if (account.kind() == Kind.LAUNCH_TARGET) {
                said.add("plays at " + (account.playsAt().isEmpty() ? "any free place" : account.playsAt()));
            }
            lines.add(ref(account) + (said.isEmpty() ? "" : " — " + String.join("; ", said)));
        }
        return String.join("\n", lines);
    }

    /** The account's ref, which {@link #find} takes back. */
    static String ref(AccountRecord account) {
        AccountRecord.Key key = account.key();
        return key.kind() == Kind.LAUNCH_TARGET ? key.kind().id() + ":" + key.target() + "/" + key.name() : key.text();
    }

    /** The one account {@code typed} names, or why none. */
    private record Found(AccountRecord account, String refusal) {
    }

    private static Found find(java.util.List<AccountRecord> kept, String typed) {
        String wanted = typed == null ? "" : typed.strip();
        if (wanted.isEmpty()) return new Found(null, "Name an account: list names each.");
        for (AccountRecord account : kept) {
            if (ref(account).equalsIgnoreCase(wanted)) return new Found(account, null);
        }
        java.util.List<AccountRecord> answering = kept.stream()
                .filter(account -> account.name().equalsIgnoreCase(wanted) || account.answersTo(wanted)).toList();
        if (answering.size() == 1) return new Found(answering.getFirst(), null);
        if (answering.isEmpty()) return new Found(null, "No account \"" + wanted + "\" in this PC's account book.");
        return new Found(null, "Several accounts answer to \"" + wanted + "\": "
                + answering.stream().map(AccountTools::ref).collect(Collectors.joining(", ")) + ".");
    }
}
