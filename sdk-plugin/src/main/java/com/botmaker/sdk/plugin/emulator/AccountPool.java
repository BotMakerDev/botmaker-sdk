// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.run.PluginPool;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.config.GoogleReads;
import com.botmaker.sdk.internal.config.HostGoogleReads;
import com.botmaker.sdk.internal.place.PlaceKeys;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.KeptDevices;
import com.botmaker.shared.vm.VmInventory;
import com.botmaker.shared.vm.VmRecord;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * The SDK's second pool, {@code SdkPools.ACCOUNTS} (spec {@code 2026-11-27-claimed-accounts-design.md} § Dealing): each
 * of several runs is dealt one of this PC's book's accounts into its {@code account()},
 * after its place, and the account follows the place. It reads the book and each instance's last-read Google accounts,
 * never a device.
 */
public final class AccountPool {

    private AccountPool() {}

    /**
     * What a deal knows of this PC besides the accounts, for {@link #left} and {@link #note}.
     *
     * @param instances the instances this PC knows, by name: a {@code playsAt} naming another counts as none
     * @param vms       the game VMs that are set up, by name: a {@code playsAt} naming another counts as none
     * @param reads     by instance name, the Google accounts Android last said it holds, lower case; an instance never
     *                  read is absent
     */
    public record Pc(Set<String> instances, Set<String> vms, Map<String, Set<String>> reads) {
        public Pc {
            instances = Set.copyOf(instances);
            vms = Set.copyOf(vms);
            Map<String, Set<String>> copy = new HashMap<>();
            reads.forEach((name, read) -> copy.put(name, read.stream().map(AccountPool::folded)
                    .collect(Collectors.toUnmodifiableSet())));
            reads = Map.copyOf(copy);
        }

        /** A PC with no game VM. */
        public Pc(Set<String> instances, Map<String, Set<String>> reads) {
            this(instances, Set.of(), reads);
        }
    }

    // ---- through the host ----

    /**
     * The candidates: every account of the book, else no account, which any run takes.
     *
     * @throws UncheckedIOException when the book is there but cannot be read, its message a sentence for a person: a
     *                              run is never dealt no account for it (2026-12-22), the dealing fails and says so
     */
    public static List<Account> candidates(StudioServices services) {
        try {
            return candidates(HostConfig.accounts(services).kept());
        } catch (IOException unread) {
            throw new UncheckedIOException(unread.getMessage(), unread);
        }
    }

    /** The accounts {@code picks}' place can play, linked first ({@link #left(List, Optional, Pc)}). */
    static List<Account> left(List<Account> free, PluginPool.Picks picks, StudioServices services) {
        return left(free, picks.of(SdkValues.PLACE), pc(services), SdkPools.keepsState(services));
    }

    /**
     * {@link #left(List, Optional, Pc)}, for a bot whose game {@code keeps} its progress on the device: dealt a place,
     * only the accounts that play there, else no account (2026-12-08, spec {@code 2026-12-08-kept-devices-design.md}:
     * the device is the identity, its save one account's).
     */
    static List<Account> left(List<Account> free, Optional<Place> at, Pc pc, boolean keeps) {
        List<Account> left = left(free, at, pc);
        if (!keeps || at.isEmpty()) return left;
        return left.stream().filter(account -> account.isNone() || playsAt(account, pc).equals(at)).toList();
    }

    /** Why the row dealt {@code account} after {@code picks} wants a look ({@link #note(Account, Optional, Pc)}). */
    static String note(Account account, PluginPool.Picks picks, StudioServices services) {
        return note(account, picks.of(SdkValues.PLACE), pc(services)).orElse(null);
    }

    /** As many runs as ask share no account; each other one is one run's. */
    static int runsOf(Account account) {
        return account.isNone() ? PluginPool.Sharing.ANY : 1;
    }

    // ---- a bot's own GoogleAccount parameters (spec 2026-11-30-linked-parameters) ----

    /** The book's Google accounts, else no account: {@code SdkPools.GOOGLE_ACCOUNTS}' candidates. */
    public static List<GoogleAccount> googleCandidates(StudioServices services) {
        return googleCandidates(candidates(services));
    }

    /** The Google accounts {@code picks}' place can play, linked first ({@link #googleLeft}). */
    static List<GoogleAccount> googleLeft(List<GoogleAccount> free, PluginPool.Picks picks, StudioServices services) {
        List<Account> book = candidates(services);
        return googleLeft(free, picks.of(SdkValues.PLACE), pc(services), book);
    }

    /** As many runs as ask share no account; each Google account is one run's. */
    static int runsOf(GoogleAccount account) {
        return account.isNone() ? PluginPool.Sharing.ANY : 1;
    }

    /** {@code book}'s Google accounts in its order; {@link GoogleAccount#none()} alone when it holds none. */
    static List<GoogleAccount> googleCandidates(List<Account> book) {
        List<GoogleAccount> out = book.stream().filter(account -> account.kind() == Account.Kind.GOOGLE)
                .map(account -> GoogleAccount.of(account.login())).toList();
        return out.isEmpty() ? List.of(GoogleAccount.none()) : out;
    }

    /**
     * Those of {@code free} to try for a row dealt {@code at}: first each one a launch target's account of
     * {@code book} that plays at {@code at} signs in with, then in the order {@link #left(List, Optional, Pc)} deals
     * the book's Google accounts (one the instance holds already late, no account last).
     */
    static List<GoogleAccount> googleLeft(List<GoogleAccount> free, Optional<Place> at, Pc pc, List<Account> book) {
        Map<Account, GoogleAccount> back = new HashMap<>();
        List<Account> asBook = new ArrayList<>();
        for (GoogleAccount each : free) {
            Account account = each.isNone() ? Account.none() : Account.google(each.login());
            back.put(account, each);
            asBook.add(account);
        }
        Set<String> linked = at.isEmpty() ? Set.of() : book.stream()
                .filter(account -> account.playsAt().equals(at))
                .flatMap(account -> google(account).stream()).collect(Collectors.toSet());
        List<GoogleAccount> first = new ArrayList<>();
        List<GoogleAccount> rest = new ArrayList<>();
        for (Account account : left(asBook, at, pc)) {
            GoogleAccount each = back.get(account);
            if (linked.contains(folded(each.login()))) first.add(each);
            else rest.add(each);
        }
        first.addAll(rest);
        return first;
    }

    /** This PC as a deal and the Accounts window read it. Reads its values and lists its VMs, so never on FX. */
    public static Pc pc(StudioServices services) {
        // A reference device the bot may be dealt is a place an account plays at too, never one gone.
        Set<String> instances = SdkPools.instances(HostConfig.load(services));
        instances.addAll(SdkPools.references(ScreenSize.playsOn(services)));
        // A kept device is a place an account plays at, whichever bot it was made for.
        KeptDevices.list().stream().map(KeptDevice::avd).forEach(instances::add);
        Set<String> vms = VmInventory.list().stream().filter(vm -> vm.stage() == VmRecord.Stage.READY)
                .map(VmRecord::name).collect(Collectors.toSet());
        HostGoogleReads kept = HostConfig.googleReads(services);
        Map<String, Set<String>> reads = new HashMap<>();
        for (HostGoogleReads.Row row : kept.list()) {
            GoogleReads.last(kept, row.instance()).ifPresent(read -> reads.put(row.instance(), read.accounts()));
        }
        return new Pc(instances, vms, reads);
    }

    // ---- pure ----

    /**
     * Every account of {@code book}, in its order, each as the bot is given it, whatever the bot plays (2026-12-01, the
     * user's call: until then a bot was offered only its games' accounts, and the Google ones only when it launched
     * Google Play services, so GoogleSignOut, which launches Android Settings, was offered none). {@link Account#none()}
     * alone when the book is empty, so a bot with no account kept is dealt as before accounts. An account kept from
     * every deal is none of them, nor a launch target's account that signs in with one (2026-12-03, the user's call:
     * the user's own account stays in the book to sign in with by hand).
     */
    static List<Account> candidates(List<AccountRecord> book) {
        // a link names its account by any of its addresses: one merged away leaves the link on an alias
        List<AccountRecord> kept = book.stream().filter(AccountRecord::neverDealt).toList();
        List<Account> out = book.stream()
                .filter(record -> !record.neverDealt() && record.signsInWith()
                        .filter(with -> kept.stream().anyMatch(own -> own.kind() == with.kind()
                                && own.answersTo(with.name()))).isEmpty())
                .<Account>mapMulti((record, into) -> {
                    switch (record.kind()) {
                        case LAUNCH_TARGET -> into.accept(account(record));
                        case GOOGLE -> into.accept(Account.google(record.name()));
                        case FACEBOOK -> into.accept(Account.facebook(record.name()));
                        case MAIL -> into.accept(Account.mail(record.name()));
                        case UNKNOWN -> { }
                    }
                })
                .toList();
        return out.isEmpty() ? List.of(Account.none()) : out;
    }

    /**
     * {@code record}, a launch target's account, as {@code Account}: a {@code playsAt} that does not read, or an
     * instance naming none, is none.
     */
    public static Account account(AccountRecord record) {
        Account account = Account.of(record.target(), record.name()).note(record.note());
        Optional<Account> with = record.signsInWith().map(key -> switch (key.kind()) {
            case GOOGLE -> Account.google(key.name());
            case FACEBOOK -> Account.facebook(key.name());
            case MAIL -> Account.mail(key.name());
            case LAUNCH_TARGET, UNKNOWN -> null;
        });
        Optional<Place> at = PlaceKeys.parse(record.playsAt())
                .filter(place -> place.kind() != Place.Kind.ANDROID || place.namesAndroid());
        return account.signsInWith(with.orElse(null)).playsAt(at.orElse(null));
    }

    /**
     * Those of {@code free} that can join a row dealt {@code at}, in the order to try them (spec § Dealing):
     *
     * <ol>
     *   <li>the accounts that play at {@code at};</li>
     *   <li>for an instance, the accounts that play anywhere and sign in with a Google account it last read;</li>
     *   <li>the other accounts that play anywhere, those signing in with a Google account another instance last read
     *       after the rest, so each is left for its instance;</li>
     *   <li>a Google account the instance holds already, for the Google sign-in bot, whose candidates they are
     *       (2026-11-28, the user's call): signing it in again does nothing;</li>
     *   <li>no account, when it is a candidate.</li>
     * </ol>
     *
     * A Google account another instance holds goes with the third group's last. An account that plays at another
     * place is left out. A {@code playsAt} naming an instance this PC does not know
     * counts as none. With no place dealt, every account is left, those of no place first.
     */
    static List<Account> left(List<Account> free, Optional<Place> at, Pc pc) {
        List<Account> here = new ArrayList<>();
        List<Account> signedIn = new ArrayList<>();
        List<Account> anywhere = new ArrayList<>();
        List<Account> elsewhere = new ArrayList<>();
        List<Account> placed = new ArrayList<>();
        List<Account> held = new ArrayList<>();
        List<Account> none = new ArrayList<>();
        Set<String> readHere = at.filter(Place::namesAndroid).map(place -> pc.reads().get(place.name()))
                .orElse(Set.of());
        for (Account account : free) {
            if (account.isNone()) {
                none.add(account);
                continue;
            }
            if (account.kind() == Account.Kind.GOOGLE) {
                String self = folded(account.login());
                if (readHere.contains(self)) held.add(account);
                else if (readElsewhere(self, at, pc)) elsewhere.add(account);
                else anywhere.add(account);
                continue;
            }
            Optional<Place> plays = playsAt(account, pc);
            if (plays.isPresent()) {
                if (at.isEmpty()) placed.add(account);
                else if (plays.equals(at)) here.add(account);
                continue;
            }
            Optional<String> google = google(account);
            if (google.isPresent() && readHere.contains(google.get())) signedIn.add(account);
            else if (google.isPresent() && readElsewhere(google.get(), at, pc)) elsewhere.add(account);
            else anywhere.add(account);
        }
        List<Account> out = new ArrayList<>(here);
        out.addAll(signedIn);
        out.addAll(anywhere);
        out.addAll(elsewhere);
        out.addAll(placed);
        out.addAll(held);
        out.addAll(none);
        return out;
    }

    /**
     * What the Runs window says with ⚠ on a row dealt {@code account} at {@code at}, or none (spec § The ⚠ mark): an
     * account that plays at an instance this PC no longer knows, or one that plays at {@code at} and signs in with a
     * Google account the instance did not hold when last read.
     */
    public static Optional<String> note(Account account, Optional<Place> at, Pc pc) {
        if (account.isNone()) return Optional.empty();
        Optional<Place> link = account.playsAt();
        if (link.isPresent() && playsAt(account, pc).isEmpty()) {
            return Optional.of(account.login() + " plays at " + PlaceKeys.said(link.get()) + ", which is gone");
        }
        Optional<String> google = google(account);
        if (link.isEmpty() || !link.equals(at) || google.isEmpty() || !at.get().namesAndroid()) return Optional.empty();
        Set<String> read = pc.reads().get(at.get().name());
        if (read == null || read.contains(google.get())) return Optional.empty();
        String held = read.isEmpty() ? "no Google account" : String.join(", ", new TreeSet<>(read));
        return Optional.of(at.get().name() + " last read " + held + "; " + account.login() + " signs in with "
                + google.get());
    }

    /**
     * Where {@code account} plays as the deal reads it: an instance or a game VM this PC does not know is no place. A
     * private display is never gone: how many there are follows this PC's memory.
     */
    private static Optional<Place> playsAt(Account account, Pc pc) {
        return account.playsAt().filter(place -> switch (place.kind()) {
            case ANDROID -> pc.instances().contains(place.name());
            case VM -> pc.vms().contains(place.name());
            case DESKTOP, PRIVATE_DISPLAY, UNKNOWN -> true;
        });
    }

    /** The Google account {@code account} signs in with, lower case. */
    private static Optional<String> google(Account account) {
        return account.signsInWith().filter(with -> with.kind() == Account.Kind.GOOGLE).map(Account::login)
                .map(AccountPool::folded);
    }

    private static boolean readElsewhere(String google, Optional<Place> at, Pc pc) {
        Set<String> others = new LinkedHashSet<>(pc.reads().keySet());
        at.filter(Place::namesAndroid).ifPresent(place -> others.remove(place.name()));
        return others.stream().anyMatch(name -> pc.reads().get(name).contains(google));
    }

    private static String folded(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
