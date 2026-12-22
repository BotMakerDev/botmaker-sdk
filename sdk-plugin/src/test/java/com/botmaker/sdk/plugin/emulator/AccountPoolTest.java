// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.run.PluginPool;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.internal.place.PlaceKeys;
import com.botmaker.sdk.plugin.emulator.host.MemoryHost;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The SDK's account pool, dealt after the place (claimed accounts spec § Dealing, run-places phase 7c). */
class AccountPoolTest {

    private static final String GAME = "emu-app:com.game";
    private static final Place ONE = Place.android("MEmu_1");
    private static final Place TWO = Place.android("MEmu_2");
    /** Two instances, each holding one Google account when last read. */
    private static final AccountPool.Pc PC = new AccountPool.Pc(Set.of("MEmu_1", "MEmu_2"),
            Map.of("MEmu_1", Set.of("One@gmail.com"), "MEmu_2", Set.of("two@gmail.com")));

    private static final Account AT_ONE = Account.of(GAME, "first").playsAt(ONE);
    private static final Account WITH_TWO = Account.of(GAME, "second").signsInWith(Account.google("two@gmail.com"));
    private static final Account UNLINKED = Account.of(GAME, "third");

    /**
     * The Google sign-in bot is dealt a Google account its instance does not hold yet, one it holds last (2026-11-28,
     * the user's call): signing in one Android holds already does nothing.
     */
    @Test
    void aGoogleAccountTheInstanceHoldsIsDealtLast() {
        Account held = Account.google("one@gmail.com");
        Account fresh = Account.google("new@gmail.com");
        assertEquals(List.of(fresh, held, Account.none()),
                AccountPool.left(List.of(held, fresh, Account.none()), Optional.of(ONE), PC));
        assertEquals(List.of(fresh, held), AccountPool.left(List.of(held, fresh), Optional.of(TWO), PC),
                "held by another instance: left for it, after the rest");
    }

    /**
     * A bot's own {@code GoogleAccount} parameter is dealt after the place: the Google account a launch target's account
     * playing at the row's place signs in with comes first, then as the book's Google accounts are dealt.
     */
    @Test
    void theGoogleAccountPoolDealsAfterThePlace() {
        GoogleAccount held = GoogleAccount.of("one@gmail.com");
        GoogleAccount fresh = GoogleAccount.of("new@gmail.com");
        GoogleAccount linked = GoogleAccount.of("linked@gmail.com");
        List<Account> book = List.of(Account.google("one@gmail.com"), Account.google("new@gmail.com"),
                Account.google("linked@gmail.com"),
                Account.of(GAME, "first").signsInWith(Account.google("Linked@gmail.com")).playsAt(ONE));
        assertEquals(List.of(held, fresh, linked), AccountPool.googleCandidates(book));
        assertEquals(List.of(GoogleAccount.none()), AccountPool.googleCandidates(List.of(Account.of(GAME, "x"))));

        assertEquals(List.of(linked, fresh, held, GoogleAccount.none()),
                AccountPool.googleLeft(List.of(held, fresh, linked, GoogleAccount.none()), Optional.of(ONE), PC,
                        book));
        assertEquals(List.of(fresh, linked, held),
                AccountPool.googleLeft(List.of(held, fresh, linked), Optional.of(TWO), PC, book),
                "linked to another place: dealt as any other");
        assertEquals(PluginPool.Sharing.ANY, SdkPools.GOOGLE_ACCOUNTS.sharedBy(GoogleAccount.none()));
        assertEquals(1, SdkPools.GOOGLE_ACCOUNTS.sharedBy(fresh));
        assertEquals(GoogleAccount.class, SdkPools.GOOGLE_ACCOUNTS.type());
    }

    /**
     * The dealer's walk over this one pool: each place in order, dealt the first account left for it that no row before
     * it holds, no account shared by all; a place with none left is no row.
     */
    private static Map<Place, Account> dealt(List<Place> places, List<Account> candidates, AccountPool.Pc pc) {
        Map<Place, Account> rows = new LinkedHashMap<>();
        List<Account> free = new ArrayList<>(candidates);
        for (Place place : places) {
            List<Account> left = AccountPool.left(free, Optional.of(place), pc);
            if (left.isEmpty()) continue;
            Account pick = left.getFirst();
            rows.put(place, pick);
            if (AccountPool.runsOf(pick) == 1) free.remove(pick);
        }
        return rows;
    }

    @Test
    void eachPlaceIsDealtTheAccountLinkedToItAndTheRowsAreThoseComplete() {
        // the unlinked account first in the book: still the linked ones go where they are linked
        List<Account> book = List.of(UNLINKED, WITH_TWO, AT_ONE);
        assertEquals(Map.of(ONE, AT_ONE, TWO, WITH_TWO), dealt(List.of(ONE, TWO), book, PC));
        assertEquals(Map.of(TWO, WITH_TWO, ONE, AT_ONE), dealt(List.of(TWO, ONE), book, PC));

        Place three = Place.android("MEmu_3");
        AccountPool.Pc more = new AccountPool.Pc(Set.of("MEmu_1", "MEmu_2", "MEmu_3"), PC.reads());
        Map<Place, Account> rows = dealt(List.of(ONE, TWO, three, Place.android("MEmu_4")), book, more);
        assertEquals(3, rows.size(), "three accounts, three rows: the fourth place has none left");
        assertEquals(UNLINKED, rows.get(three));
    }

    @Test
    void anAccountThatPlaysAtAnotherPlaceIsLeftOutAndOneOfNoPlaceGoesAnywhere() {
        assertEquals(List.of(WITH_TWO, UNLINKED), AccountPool.left(List.of(AT_ONE, WITH_TWO, UNLINKED),
                Optional.of(TWO), PC));
        assertEquals(List.of(AT_ONE, UNLINKED, WITH_TWO), AccountPool.left(List.of(AT_ONE, WITH_TWO, UNLINKED),
                Optional.of(ONE), PC), "the account another instance signed in is left for it, last");
        assertEquals(List.of(UNLINKED), AccountPool.left(List.of(AT_ONE, UNLINKED), Optional.of(Place.desktop()), PC));
        assertEquals(List.of(UNLINKED, AT_ONE), AccountPool.left(List.of(AT_ONE, UNLINKED), Optional.empty(), PC),
                "no place dealt: those of no place first");
    }

    @Test
    void linksThatDisagreeAreDealtAsPlaysAtSaysWithTheNoteWhy() {
        Account main = Account.of(GAME, "main").signsInWith(Account.google("main@gmail.com")).playsAt(ONE);
        AccountPool.Pc other = new AccountPool.Pc(Set.of("MEmu_1"), Map.of("MEmu_1", Set.of("other@gmail.com")));

        assertEquals(Map.of(ONE, main), dealt(List.of(ONE), List.of(UNLINKED, main), other));
        assertEquals(Optional.of("MEmu_1 last read other@gmail.com; main signs in with main@gmail.com"),
                AccountPool.note(main, Optional.of(ONE), other));
        AccountPool.Pc empty = new AccountPool.Pc(Set.of("MEmu_1"), Map.of("MEmu_1", Set.of()));
        assertEquals(Optional.of("MEmu_1 last read no Google account; main signs in with main@gmail.com"),
                AccountPool.note(main, Optional.of(ONE), empty));
        AccountPool.Pc agreed = new AccountPool.Pc(Set.of("MEmu_1"), Map.of("MEmu_1", Set.of("Main@gmail.com")));
        assertEquals(Optional.empty(), AccountPool.note(main, Optional.of(ONE), agreed));
        assertEquals(Optional.empty(), AccountPool.note(main, Optional.of(ONE),
                new AccountPool.Pc(Set.of("MEmu_1"), Map.of())), "never read: nothing to disagree with");
        assertEquals(Optional.empty(), AccountPool.note(UNLINKED, Optional.of(ONE), other));
    }

    @Test
    void aPlaysAtNamingAnInstanceGoneIsDealtAsUnlinkedAndSaysSo() {
        Account lost = Account.of(GAME, "lost").playsAt(Place.android("MEmu_9"));

        assertEquals(List.of(lost), AccountPool.left(List.of(lost), Optional.of(ONE), PC));
        assertEquals(Optional.of("lost plays at MEmu_9, which is gone"), AccountPool.note(lost, Optional.of(ONE), PC));
    }

    /**
     * Every account of the book is a candidate, in its order, whatever the bot plays (2026-12-01, the user's call:
     * GoogleSignOut, which launches Android Settings, was offered none); no account when the book is empty.
     */
    @Test
    void theCandidatesAreEveryAccountOfTheBookElseNoAccountWhichEveryRunShares() {
        AccountRecord kept = AccountRecord.ofLaunchTarget(GAME, "main", "farm")
                .withSignsInWith(Optional.of(new AccountRecord.Key(AccountRecord.Kind.GOOGLE, "Main@gmail.com")))
                .withPlaysAt("this-pc/android/MEmu_1");
        List<AccountRecord> book = List.of(new AccountRecord(AccountRecord.Kind.GOOGLE, "main@gmail.com"), kept,
                AccountRecord.ofLaunchTarget("steam:1", "alt", ""));

        assertEquals(List.of(Account.google("main@gmail.com"), Account.of(GAME, "main").note("farm")
                        .signsInWith(Account.google("main@gmail.com")).playsAt(ONE), Account.of("steam:1", "alt")),
                AccountPool.candidates(book));
        assertEquals(List.of(Account.none()), AccountPool.candidates(List.of()));
        assertEquals(PluginPool.Sharing.ANY, SdkPools.ACCOUNTS.sharedBy(Account.none()));
        assertEquals(1, SdkPools.ACCOUNTS.sharedBy(Account.of(GAME, "main")));
        assertTrue(AccountPool.left(List.of(Account.none()), Optional.of(ONE), PC).contains(Account.none()));
    }

    /**
     * A book that is there but cannot be read is never dealt as an empty one (2026-12-22: GoogleSignIn started with no
     * account and failed on its first field); the dealing fails with the reason instead.
     */
    @Test
    void aBookThatCannotBeReadIsSaidNotDealtAsNoAccount() {
        StudioServices services = MemoryHost.withUnreadableBook();
        String why = "This PC's account book could not be read";

        for (Executable deal : List.<Executable>of(() -> AccountPool.candidates(services),
                () -> AccountPool.googleCandidates(services),
                () -> AccountPool.googleLeft(List.of(GoogleAccount.none()), null, services),
                () -> SdkPools.accounts(services))) {
            String said = assertThrows(UncheckedIOException.class, deal).getMessage();
            assertTrue(said.startsWith(why), said);
        }
    }

    /** The user's own account stays in the book, dealt to no run, nor is a game's account that signs in with it. */
    @Test
    void anAccountKeptFromDealsIsNoCandidateNorIsOneThatSignsInWithIt() {
        AccountRecord.Key own = new AccountRecord.Key(AccountRecord.Kind.GOOGLE, "own@gmail.com");
        List<AccountRecord> book = List.of(new AccountRecord(AccountRecord.Kind.GOOGLE, "Own@gmail.com")
                        .withNeverDealt(true),
                AccountRecord.ofLaunchTarget(GAME, "mine", "").withSignsInWith(Optional.of(own)),
                new AccountRecord(AccountRecord.Kind.GOOGLE, "farm@gmail.com"));

        assertEquals(List.of(Account.google("farm@gmail.com")), AccountPool.candidates(book));
        assertEquals(List.of(GoogleAccount.of("farm@gmail.com")),
                AccountPool.googleCandidates(AccountPool.candidates(book)));
        assertEquals(List.of(Account.none()), AccountPool.candidates(List.of(book.getFirst())),
                "a book of the user's own only deals no account");
        List<AccountRecord> merged = List.of(book.getFirst().withAlias("own.old@gmail.com"),
                AccountRecord.ofLaunchTarget(GAME, "mine", "").withSignsInWith(Optional.of(
                        new AccountRecord.Key(AccountRecord.Kind.GOOGLE, "own.old@gmail.com"))));
        assertEquals(List.of(Account.none()), AccountPool.candidates(merged), "a link left on the user's alias");
    }

    @Test
    void aPlaysAtThatDoesNotReadIsNone() {
        AccountRecord odd = AccountRecord.ofLaunchTarget(GAME, "main", "").withPlaysAt("elsewhere/android/x");
        assertEquals(Optional.empty(), AccountPool.account(odd).playsAt());
        AccountRecord blank = AccountRecord.ofLaunchTarget(GAME, "main", "").withPlaysAt("this-pc/android/");
        assertEquals(Optional.empty(), AccountPool.account(blank).playsAt());
    }

    @Test
    void aPlaysAtNamingAGameVmGoneIsDealtAsUnlinkedAndSaysSo() {
        Account onVm = Account.of(GAME, "vm").playsAt(Place.vm("Win11"));
        AccountPool.Pc withVm = new AccountPool.Pc(Set.of("MEmu_1"), Set.of("Win11"), Map.of());
        AccountPool.Pc noVm = new AccountPool.Pc(Set.of("MEmu_1"), Map.of());

        assertEquals(List.of(onVm), AccountPool.left(List.of(onVm), Optional.of(Place.vm("Win11")), withVm));
        assertEquals(List.of(), AccountPool.left(List.of(onVm), Optional.of(ONE), withVm));
        assertEquals(List.of(onVm), AccountPool.left(List.of(onVm), Optional.of(ONE), noVm));
        assertEquals(Optional.of("vm plays at " + PlaceKeys.said(Place.vm("Win11")) + ", which is gone"),
                AccountPool.note(onVm, Optional.of(ONE), noVm));
    }

    /** A state-keeping bot dealt a kept device gets the account that plays there, its guest, and no other. */
    @Test
    void itsAccountIsTheOneThatPlaysAtTheDealtDevice() {
        KeptDevice device = new KeptDevice("BotMaker_android-34_v1_fast_kept1", 1, "android-34", 1, Gpu.HOST,
                Instant.EPOCH, 1);
        Place kept = Place.android(device.avd());
        Account guest = KeptAccounts.guestFor(device, GAME, " Sword x Staff ");
        assertEquals("Sword x Staff on kept 1 (android-34 v1 fast)", guest.login());
        assertEquals(Optional.of(kept), guest.playsAt());
        AccountPool.Pc pc = new AccountPool.Pc(Set.of("MEmu_1", device.avd()), Map.of());

        assertEquals(List.of(guest), AccountPool.left(List.of(UNLINKED, AT_ONE, guest), Optional.of(kept), pc, true));
        assertEquals(List.of(guest, UNLINKED), AccountPool.left(List.of(UNLINKED, AT_ONE, guest), Optional.of(kept), pc,
                false), "a bot that keeps no state takes an account of no place too");
        assertEquals(List.of(Account.none()), AccountPool.left(List.of(UNLINKED, Account.none()), Optional.of(kept), pc,
                true), "no account plays there: none, never one of another device");
    }
}
