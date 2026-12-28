// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.PluginPool;
import com.botmaker.plugin.api.run.Scope;
import com.botmaker.sdk.internal.place.HostAxis;
import com.botmaker.sdk.internal.config.PlaceClaims;
import com.botmaker.plugin.api.run.PoolOffer;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.internal.config.PointerClaims;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.sdk.plugin.run.ChannelHost;
import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.emulator.config.EmulatorConfig;
import com.botmaker.shared.emulator.config.InstanceKey;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import com.botmaker.shared.platform.Os;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SdkPoolsTest {

    private static final List<String> ANDROID = List.of("emu-app:com.game");
    private static final List<String> STEAM = List.of("steam:1145350");
    private static final SdkPools.Pc LINUX = new SdkPools.Pc(Os.LINUX, Optional.empty(), 2, List.of(), Optional.empty());

    /** What a person picks by, on the phone too: never the Java of the value. */
    @Test
    void thePoolsSayTheirCandidates() {
        assertEquals(Optional.of("MEmu_1"), SdkPools.PLACES.said(Place.android("MEmu_1")));
        assertEquals(Optional.of("Where it plays alone"), SdkPools.PLACES.said(Place.android("")));
        assertEquals(Optional.of("No account"), SdkPools.ACCOUNTS.said(Account.none()));
        assertEquals(Optional.of("No account"), SdkPools.GOOGLE_ACCOUNTS.said(GoogleAccount.none()));
        assertEquals(Optional.of("farmer"), SdkPools.GOOGLE_ACCOUNTS.said(GoogleAccount.of("farmer")));
    }

    /** Two copies at once: each reference is two places, the copy right after its AVD, each dealt to one run. */
    @Test
    void eachCopyOfAReferenceIsAPlaceOfItsOwn() {
        String ref = "BotMaker_android-34_v1";
        assertEquals(List.of(ref, ref + " (2)", "Other", "Other (2)"), SdkPools.copies(List.of(ref, "Other"), 2));
        assertEquals(List.of(ref), SdkPools.copies(List.of(ref), 1));
        assertEquals(1, SdkPools.runsAt(Place.android(ref + " (2)")));
    }

    @Test
    void theAndroidCandidatesAreThisPcsInstancesByNameEachOnce() {
        Map<InstanceKey, List<String>> usedBy = new LinkedHashMap<>();
        usedBy.put(new InstanceKey(PlatformId.LDPLAYER, "LDPlayer-2"), List.of("farm"));
        usedBy.put(new InstanceKey(PlatformId.LDPLAYER, "LDPlayer-1"), List.of("farm"));
        usedBy.put(new InstanceKey(PlatformId.MUMU, "LDPlayer-1"), List.of("arena"));

        assertEquals(List.of(Place.android("LDPlayer-1"), Place.android("LDPlayer-2")),
                SdkPools.candidates(new HostConfig.State(EmulatorConfig.EMPTY, usedBy), ANDROID, LINUX).places());
        assertEquals(List.of(), SdkPools.candidates(HostConfig.State.EMPTY, ANDROID, LINUX).places());
    }

    @Test
    void theBotsOwnReferenceIsDealtFirstAndOnceAnyOtherAfterTheInstances() {
        SdkPools.Pc built = new SdkPools.Pc(Os.LINUX, Optional.empty(), 2, List.of(), Optional.empty(),
                BotSettings.Where.PRIVATE_DISPLAY, List.of("BotMaker_android-34_v1"), true);
        SdkPools.Pc unnamed = new SdkPools.Pc(Os.LINUX, Optional.empty(), 2, List.of(), Optional.empty(),
                BotSettings.Where.PRIVATE_DISPLAY, List.of("BotMaker_android-34_v1"), false);
        Map<InstanceKey, List<String>> usedBy = new LinkedHashMap<>();
        usedBy.put(new InstanceKey(PlatformId.AVD, "BotMaker_android-34_v1"), List.of("farm"));
        usedBy.put(new InstanceKey(PlatformId.AVD, "Phone_33"), List.of("farm"));
        HostConfig.State state = new HostConfig.State(EmulatorConfig.EMPTY, usedBy);

        assertEquals(List.of(Place.android("BotMaker_android-34_v1"), Place.android("Phone_33")),
                SdkPools.candidates(state, ANDROID, built).places());
        assertEquals(List.of(Place.android("Phone_33"), Place.android("BotMaker_android-34_v1")),
                SdkPools.candidates(state, ANDROID, unnamed).places(), "a bot naming no reference prefers its own");
        assertEquals(List.of(), SdkPools.candidates(HostConfig.State.EMPTY, STEAM, built).places().stream()
                .filter(place -> place.kind() == Place.Kind.ANDROID).toList(), "a PC game gets no reference");
    }

    @Test
    void theGoogleAccountsAreDealtAfterThePlace() {
        assertEquals(List.of(SdkPools.PLACES, SdkPools.ACCOUNTS, SdkPools.GOOGLE_ACCOUNTS), new SdkPools().pools(),
                "the Google accounts are dealt after the place, which narrows them");
    }

    @Test
    void anyNumberOfRunsPlayOnThisDesktopAndOneOnEveryOtherPlace() {
        assertEquals(PluginPool.Sharing.ANY, SdkPools.PLACES.sharedBy(Place.desktop()));
        assertEquals(1, SdkPools.PLACES.sharedBy(Place.privateDisplay(1)));
        assertEquals(1, SdkPools.PLACES.sharedBy(Place.android("Pixel 9")));
        assertEquals(1, SdkPools.PLACES.sharedBy(Place.vm("Win11")));
    }

    @Test
    void aSteamOnlyBotGetsItsDisplaysThenThisDesktopAndNoAndroidPlace() {
        SdkPools.Candidates got = SdkPools.candidates(twoInstances(), STEAM, LINUX);

        assertEquals(List.of(Place.privateDisplay(1), Place.privateDisplay(2), Place.desktop()), got.places());
        assertTrue(got.leftOut().isEmpty(), got.leftOut().toString());
    }

    @Test
    void aBotWithBothKindsGetsBoth() {
        List<String> both = List.of("emu-app:com.game", "steam:1145350");
        SdkPools.Pc vms = new SdkPools.Pc(Os.WINDOWS, Optional.of("A private display is Linux's"), 4,
                List.of("Win11"), Optional.empty());

        assertEquals(List.of(Place.android("Pixel 10"), Place.android("Pixel 9"), Place.vm("Win11"), Place.desktop()),
                SdkPools.candidates(twoInstances(), both, vms).places());
    }

    @Test
    void aGameAVmCannotPlayGetsNoVmAndSaysWhy() {
        SdkPools.Pc refused = new SdkPools.Pc(Os.WINDOWS, Optional.of("A private display is Linux's"), 4,
                List.of("Win11"), Optional.of("This game cannot run in a game VM."));

        SdkPools.Candidates got = SdkPools.candidates(HostConfig.State.EMPTY, STEAM, refused);

        assertEquals(List.of(Place.desktop()), got.places());
        assertEquals(List.of("Game VMs: This game cannot run in a game VM."), got.leftOut());
    }

    @Test
    void aRefusedPrivateDisplayIsNoCandidateAndSaysWhy() {
        SdkPools.Pc refused = new SdkPools.Pc(Os.LINUX, Optional.of("Steam would open on your desktop."), 4,
                List.of(), Optional.empty());

        SdkPools.Candidates got = SdkPools.candidates(twoInstances(), STEAM, refused);

        assertEquals(List.of(Place.desktop()), got.places());
        assertEquals(List.of("Private displays: Steam would open on your desktop."), got.leftOut());
    }

    @Test
    void theDisplaysStopAtWhatMemoryHoldsAndAtTheMost() {
        SdkPools.Pc none = new SdkPools.Pc(Os.LINUX, Optional.empty(), 0, List.of(), Optional.empty());
        SdkPools.Pc plenty = new SdkPools.Pc(Os.LINUX, Optional.empty(), 40, List.of(), Optional.empty());

        assertEquals(List.of(Place.desktop()), SdkPools.candidates(HostConfig.State.EMPTY, STEAM, none).places());
        assertEquals(1 + SdkPools.MOST_DISPLAYS,
                SdkPools.candidates(HostConfig.State.EMPTY, STEAM, plenty).places().size());
    }

    @Test
    void aBotThatListsNoTargetIsDealtTheAndroidPlacesAsBefore() {
        assertEquals(List.of(Place.android("Pixel 10"), Place.android("Pixel 9")),
                SdkPools.candidates(twoInstances(), List.of(), LINUX).places());
    }

    @Test
    void aGameThisSystemCannotRunGetsNoPcPlaceAndIsDealtTheAndroidPlacesAsBefore() {
        SdkPools.Pc windows = new SdkPools.Pc(Os.WINDOWS, Optional.empty(), 2, List.of(), Optional.empty());

        assertEquals(List.of(Place.android("Pixel 10"), Place.android("Pixel 9")),
                SdkPools.candidates(twoInstances(), List.of("lutris:game"), windows).places());
    }

    @Test
    void theFirstTargetThisSystemRunsIsTheOneThePcPlacesAreAskedAbout() {
        assertEquals(List.of(Place.privateDisplay(1), Place.privateDisplay(2), Place.desktop()),
                SdkPools.candidates(HostConfig.State.EMPTY, List.of("lutris:game", "steam:1145350"), LINUX).places());
    }

    @Test
    void aRunThatTakesOverThisDesktopHoldsItsPointerAndAnInstanceRunHoldsItsInstance() {
        assertEquals(List.of(Lock.alone(Scope.of(HostAxis.POINTER, "this-pc"))),
                PointerClaims.heldWith(Place.desktop(), true).stream().map(ChannelHost::lock).toList());
        assertEquals(PointerClaims.LOCK, PointerClaims.heldWith(Place.desktop(), true).getFirst());
        assertEquals(List.of(), PointerClaims.heldWith(Place.desktop(), false), "posted input shares this desktop");
        assertEquals(List.of(), PointerClaims.heldWith(Place.privateDisplay(1), true),
                "a display's pointer is its own");
        assertEquals(List.of(), PointerClaims.heldWith(Place.vm("Win11"), true));
        assertEquals(List.of(PlaceClaims.lock("Pixel 9")), PointerClaims.heldWith(Place.android("Pixel 9"), true),
                "a lone run on it is refused");
    }

    @Test
    void theOfferCreatesWhatIsMissingAsFarAsMemoryHoldsAndSaysWhatWasLeftOut() {
        SdkPools.Candidates android = new SdkPools.Candidates(List.of(), List.of(), true);
        SdkPools.Candidates without = new SdkPools.Candidates(List.of(), List.of("Private displays: no gamescope"),
                true);

        assertEquals(List.of("Create 2 instances"), titles(SdkPools.offers(2, 5, android)));
        assertEquals(List.of("Create 1 instance (this PC's memory holds no more)"),
                titles(SdkPools.offers(3, 1, android)));
        assertEquals(List.of("Create 2 instances; left out: Private displays: no gamescope"),
                titles(SdkPools.offers(2, 5, without)));
        assertTrue(SdkPools.offers(2, 0, android).isEmpty(), "no room: no offer, and the host says how many are missing");
        assertTrue(SdkPools.offers(2, 5, new SdkPools.Candidates(List.of(), List.of(), false)).isEmpty(),
                "a game of this PC is offered no instances");
    }

    @Test
    void thePcsPlacesAreDealtWithTheRunnersKindFirst() {
        List<String> vm = List.of("Win11");
        assertEquals(List.of(Place.privateDisplay(1), Place.vm("Win11"), Place.desktop()),
                SdkPools.candidates(HostConfig.State.EMPTY, STEAM, pc(BotSettings.Where.PRIVATE_DISPLAY, vm)).places());
        assertEquals(List.of(Place.vm("Win11"), Place.privateDisplay(1), Place.desktop()),
                SdkPools.candidates(HostConfig.State.EMPTY, STEAM, pc(BotSettings.Where.VM, vm)).places());
        assertEquals(List.of(Place.desktop(), Place.privateDisplay(1), Place.vm("Win11")),
                SdkPools.candidates(HostConfig.State.EMPTY, STEAM, pc(BotSettings.Where.MY_DESKTOP, vm)).places(),
                "this desktop first: shared by any number of runs, it takes every one");
    }

    private static final String REF = "BotMaker_android-34_v1_fast";

    /** A PC whose bot names {@code REF} and keeps its state, or not, with {@code kept} made. */
    private static SdkPools.Pc keeping(boolean keeps, List<String> kept) {
        return new SdkPools.Pc(Os.LINUX, Optional.empty(), 2, List.of(), Optional.empty(),
                BotSettings.Where.PRIVATE_DISPLAY, List.of(REF, REF + " (2)"), true, keeps, kept);
    }

    /** Its reference's copies, a phone and every other kept device stay out: one save, one device. */
    @Test
    void aStateKeepingBotIsDealtOnlyKeptDevicesOfItsReference() {
        Optional<ReferenceDevice> fast = Optional.of(ReferenceDevices.ANDROID_34_V1.recipe().drawnBy(Gpu.HOST));
        List<KeptDevice> made = List.of(kept(REF + "_kept1", "android-34", Gpu.HOST),
                kept("BotMaker_android-34_v1_kept1", "android-34", Gpu.SOFTWARE),
                kept("BotMaker_android-35_v1_fast_kept1", "android-35", Gpu.HOST),
                kept(REF + "_kept2", "android-34", Gpu.HOST),
                new KeptDevice(REF + "_kept3", 3, "android-34", 1, Gpu.HOST, Instant.EPOCH, 2));
        List<String> ours = SdkPools.keptOf(made, fast);
        assertEquals(List.of(REF + "_kept1", REF + "_kept2"), ours,
                "same recipe and renderer, a version the run can upgrade from: never a newer one");
        assertEquals(List.of(), SdkPools.keptOf(made, Optional.empty()), "a bot naming no reference has none");

        Map<InstanceKey, List<String>> usedBy = new LinkedHashMap<>();
        usedBy.put(new InstanceKey(PlatformId.AVD, "Phone_33"), List.of("farm"));
        usedBy.put(new InstanceKey(PlatformId.AVD, REF + "_kept1"), List.of("farm"));
        SdkPools.Candidates dealt = SdkPools.candidates(new HostConfig.State(EmulatorConfig.EMPTY, usedBy), ANDROID,
                keeping(true, ours));
        assertEquals(List.of(Place.android(REF + "_kept1"), Place.android(REF + "_kept2")), dealt.places());
        assertTrue(dealt.keepsState());
    }

    @Test
    void noKeptDeviceRefusesWithTheTabNamed() {
        SdkPools.Candidates none = SdkPools.candidates(HostConfig.State.EMPTY, ANDROID, keeping(true, List.of()));

        assertEquals(List.of(), none.places());
        assertTrue(none.leftOut().getFirst().contains("Reference devices tab"), none.leftOut().toString());
        assertEquals(List.of("Make a kept device in the Emulators window's Reference devices tab"),
                titles(SdkPools.offers(1, 0, none)), "offered whatever memory holds: a kept device is disk");
    }

    @Test
    void aBotThatKeepsNoStateKeepsReadOnlyCopies() {
        SdkPools.Candidates copies = SdkPools.candidates(HostConfig.State.EMPTY, ANDROID,
                keeping(false, List.of(REF + "_kept1")));

        assertEquals(List.of(Place.android(REF), Place.android(REF + " (2)")), copies.places());
        assertEquals(List.of("Create 1 instance"), titles(SdkPools.offers(1, 3, copies)));
    }

    private static KeptDevice kept(String avd, String reference, Gpu renderer) {
        return new KeptDevice(avd, 1, reference, 1, renderer, Instant.EPOCH, 1);
    }

    /** A PC with one private display and {@code vms} set up, preferring {@code where}. */
    private static SdkPools.Pc pc(BotSettings.Where where, List<String> vms) {
        return new SdkPools.Pc(Os.LINUX, Optional.empty(), 1, vms, Optional.empty(), where);
    }

    private static HostConfig.State twoInstances() {
        Map<InstanceKey, List<String>> usedBy = new LinkedHashMap<>();
        usedBy.put(new InstanceKey(PlatformId.LDPLAYER, "Pixel 9"), List.of("farm"));
        usedBy.put(new InstanceKey(PlatformId.LDPLAYER, "Pixel 10"), List.of("farm"));
        return new HostConfig.State(EmulatorConfig.EMPTY, usedBy);
    }

    private static HostConfig.State threeInstances() {
        Map<InstanceKey, List<String>> usedBy = new LinkedHashMap<>(twoInstances().usedBy());
        usedBy.put(new InstanceKey(PlatformId.MUMU, "Pixel 8"), List.of("arena"));
        return new HostConfig.State(EmulatorConfig.EMPTY, usedBy);
    }

    private static List<String> titles(List<PoolOffer> offers) {
        return offers.stream().map(PoolOffer::title).toList();
    }
}
