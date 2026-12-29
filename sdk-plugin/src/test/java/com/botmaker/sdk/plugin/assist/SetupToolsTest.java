// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.shared.emulator.checks.CheckAnswers;
import com.botmaker.shared.emulator.checks.CheckResult;
import com.botmaker.shared.emulator.checks.CheckState;
import com.botmaker.shared.emulator.checks.EmulatorCheck;
import com.botmaker.shared.emulator.checks.Fix;
import com.botmaker.shared.emulator.checks.FixRunner;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.plugin.emulator.KeptRow;
import com.botmaker.sdk.plugin.emulator.SetupLayers;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.PcSettings.WindowScale;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import com.botmaker.shared.launch.GameInstall;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** setup's {@code emulator_checks} and {@code fix}, over rows and fixes the tests give: nothing asks for a password. */
class SetupToolsTest {

    private static final CheckResult TRANSLATOR = new CheckResult(EmulatorCheck.ARM_TRANSLATOR, CheckState.FAILED,
            "libhoudini on an AMD processor.", "Fix installs libndk.", true, false, List.of(), null);
    private static final CheckResult INSTALLED = new CheckResult(EmulatorCheck.WAYDROID_INSTALLED, CheckState.OK,
            "Waydroid is installed.", "", false, false, List.of(), null);
    private static final CheckResult BY_HAND = new CheckResult(EmulatorCheck.WAYDROID_RUNNING, CheckState.FAILED,
            "The service can't start.", "Restore the labels.", false, false, List.of("sudo restorecon"), null);

    private static String text(AgentReply reply) {
        return reply.parts().stream().filter(p -> p.kind() == AgentReply.Kind.TEXT).map(AgentReply.Part::text)
                .collect(Collectors.joining("\n"));
    }

    private static AgentReply fix(String check, boolean undo, CheckResult result, Optional<Fix> fix) {
        return ChecksTools.fix(check, undo, List.of(INSTALLED, result), r -> fix, c -> fix,
                FixRunner.of("setup-tools-test-refused"));
    }

    @Test
    void theAnswerSaysOfEachCheckWhetherItIsOkAndWhetherFixRepairsIt() {
        String answer = CheckAnswers.answer(List.of(INSTALLED, TRANSLATOR), CheckResult::fixable, FixRunner.of("none"));
        assertTrue(answer.contains("arm_translator ok=false fix=yes: libhoudini"), answer);
        assertTrue(answer.contains("waydroid_installed ok=true fix=no"), answer);
        assertTrue(answer.contains("Fix installs libndk."), answer);
    }

    /** A reference not named, not built, or with copies running: refused with why, and nothing is made. */
    @Test
    void newKeptDeviceAnswersWhyWhenRefused() {
        Function<ReferenceDevice, KeptTools.Maker> never = recipe -> say -> {
            throw new AssertionError("made " + recipe.avdName());
        };
        AgentReply unknown = KeptTools.make("android-99 v9", recipe -> true, recipe -> 0, never);
        assertTrue(unknown.isRefused() && text(unknown).contains("android-34 v1 fast"), text(unknown));
        AgentReply unbuilt = KeptTools.make("android-34 v1 fast", recipe -> false, recipe -> 0, never);
        assertTrue(unbuilt.isRefused() && text(unbuilt).contains("not built"), text(unbuilt));
        String avd = ReferenceDevices.ANDROID_34_V1.recipe().drawnBy(Gpu.HOST).avdName();
        AgentReply running = KeptTools.make(avd, recipe -> true, recipe -> 2, never);
        assertTrue(running.isRefused() && text(running).contains("at rest"), text(running));
    }

    /** reference_copies says the count, refuses one out of bounds, and keeps a new one with the other settings. */
    @Test
    void referenceCopiesSaysAndSetsTheCount() {
        PcSettings two = new PcSettings(0, 0, WindowScale.P75, false, 2);
        List<PcSettings> written = new ArrayList<>();
        Function<PcSettings, Optional<String>> write = settings -> {
            written.add(settings);
            return Optional.empty();
        };
        AgentReply said = KeptTools.copies(null, () -> Optional.of(two), write);
        assertTrue(!said.isRefused() && text(said).startsWith("2 copies"), text(said));
        AgentReply nine = KeptTools.copies(PcSettings.MAX_COPIES + 1, () -> Optional.of(two), write);
        assertTrue(nine.isRefused(), text(nine));
        AgentReply three = KeptTools.copies(3, () -> Optional.of(two), write);
        assertTrue(!three.isRefused() && text(three).contains("is 3 now"), text(three));
        assertEquals(List.of(new PcSettings(0, 0, WindowScale.P75, false, 3)), written);
        AgentReply unread = KeptTools.copies(3, Optional::empty, write);
        assertTrue(unread.isRefused(), text(unread));
    }

    /** Each reference with kept devices heads its rows; an address is masked. */
    @Test
    void keptDevicesListsEachUnderItsReference() {
        ReferenceDevice fast = ReferenceDevices.ANDROID_34_V1.recipe().drawnBy(Gpu.HOST);
        ReferenceDevice exact = ReferenceDevices.ANDROID_34_V1.recipe().drawnBy(Gpu.SOFTWARE);
        KeptDevice one = new KeptDevice(fast.avdName() + "_kept1", 1, "android-34", 1, Gpu.HOST, Instant.EPOCH, 1);
        KeptDevice two = new KeptDevice(exact.avdName() + "_kept1", 1, "android-34", 1, Gpu.SOFTWARE, Instant.EPOCH,
                1);
        Account signedIn = Account.of("emu-app:com.game", "main").signsInWith(Account.google("bob@gmail.com"))
                .playsAt(Place.android(one.avd()));
        Map<ReferenceDevice, List<KeptRow>> rows = new LinkedHashMap<>();
        rows.put(fast, List.of(KeptRow.of(one, List.of(signedIn), 0, new KeptRow.Status.Free())));
        rows.put(exact, List.of(KeptRow.of(two, List.of(), 0, new KeptRow.Status.Free())));

        String listed = KeptTools.listed(rows);

        assertTrue(listed.indexOf(fast.displayName() + " (") < listed.indexOf(one.avd())
                && listed.indexOf(one.avd()) < listed.indexOf(exact.displayName() + " ("), listed);
        assertTrue(listed.contains("Google b•••@gmail.com; games com.game"), listed);
        assertFalse(listed.contains("bob@"), listed);
        assertTrue(KeptTools.listed(Map.of()).contains("new_kept_device"));
    }

    /** A version this BotMaker builds no recipe of is refused, naming the ones it does; nothing is written. */
    @Test
    void setReferenceDeviceRefusesAVersionWithNoRecipe() {
        AgentReply reply = SetupTools.setReferenceDevice(ReferenceVersion.UNKNOWN, null);
        assertTrue(reply.isRefused());
        assertTrue(text(reply).contains("android_34_v1") && text(reply).contains("android_34_v2"), text(reply));
    }

    /** A guard word is added once, in any case, and none is taken out. */
    @Test
    void guardWordsAreOnlyAdded() {
        assertEquals(List.of("Buy", "Big Bang"), SetupTools.withWords(List.of("Buy"), List.of("buy", "Big Bang", "big bang")));
        assertTrue(SetupTools.addGuardWords(List.of(" "), null).isRefused());
    }

    @Test
    void aFailureNoFixRepairsSaysWhatTheUserRuns() {
        String answer = CheckAnswers.answer(List.of(BY_HAND), CheckResult::fixable, FixRunner.of("none"));
        assertTrue(answer.contains("waydroid_running ok=false fix=no"), answer);
        assertTrue(answer.contains("The user runs: sudo restorecon"), answer);
    }

    @Test
    void anUnknownCheckIsRefusedNamingTheValidOnes() {
        AgentReply reply = fix("unknown", false, TRANSLATOR, Optional.empty());
        assertTrue(reply.isRefused());
        assertTrue(text(reply).contains("waydroid_installed, arm_translator"), text(reply));
    }

    @Test
    void whatCannotBeFixedIsRefusedAndStartsNothing() {
        assertTrue(fix("waydroid_installed", false, TRANSLATOR, Optional.empty()).isRefused(), "it does not fail");
        AgentReply byHand = fix("waydroid_running", false, BY_HAND, Optional.empty());
        assertTrue(byHand.isRefused());
        assertTrue(text(byHand).contains("sudo restorecon"), text(byHand));
        AgentReply noUndo = fix("arm_translator", true, TRANSLATOR, Optional.empty());
        assertTrue(noUndo.isRefused());
        assertTrue(text(noUndo).contains("no fix to undo"), text(noUndo));
    }

    @Test
    void aFixStartsInTheBackgroundAndEmulatorChecksSaysHowItWent() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        Fix fix = new Fix(EmulatorCheck.ARM_TRANSLATOR, List.of(new Fix.AsUser("Waiting", words -> {
            release.await();
            return null;
        })), null);
        FixRunner runner = FixRunner.of("setup-tools-test-started");

        AgentReply started = ChecksTools.fix("arm_translator", false, List.of(TRANSLATOR), r -> Optional.of(fix),
                c -> Optional.empty(), runner);
        assertFalse(started.isRefused());
        assertTrue(text(started).contains("emulator_checks says how it went"), text(started));
        assertTrue(runner.running(), "it answered while the fix still runs");

        AgentReply second = ChecksTools.fix("arm_translator", false, List.of(TRANSLATOR), r -> Optional.of(fix),
                c -> Optional.empty(), runner);
        assertTrue(text(second).contains("already running"), text(second));

        release.countDown();
        for (int i = 0; i < 200 && runner.running(); i++) Thread.sleep(25);
        assertFalse(runner.running());
        // The last report arrives just after running() turns false.
        String answer = "";
        for (int i = 0; i < 200 && !answer.startsWith("Last fix: ARM translator: done."); i++) {
            answer = CheckAnswers.answer(List.of(TRANSLATOR), CheckResult::fixable, runner);
            Thread.sleep(25);
        }
        assertTrue(answer.startsWith("Last fix: ARM translator: done."), answer);
        assertFalse(CheckAnswers.answer(List.of(TRANSLATOR), CheckResult::fixable, FixRunner.of("another emulator"))
                .contains("Last fix"), "another emulator's fix is not this one's");
    }

    @Test
    void aRefusedLaunchNamesTheCheckAndItsFix() {
        CheckResult down = new CheckResult(EmulatorCheck.WAYDROID_RUNNING, CheckState.FAILED,
                "The service is not running.", "Fix starts it.", true, false, List.of(), null);
        assertTrue(ChecksTools.stopping(down).equals("Container and session running fails: The service is not "
                + "running. setup's fix runs its fix."), ChecksTools.stopping(down));
        assertTrue(ChecksTools.stopping(BY_HAND).contains("sudo restorecon"), ChecksTools.stopping(BY_HAND));
    }

    /** A launch that fails as it starts is over: the next one is made, and not told a display is coming up. */
    @Test
    void aLaunchThatThrowsLeavesNoDisplayComingUp() {
        CompletableFuture<String> failed = SetupTools.bringUp(answer -> {
            throw new IllegalStateException("no display server");
        }).orElseThrow();
        ExecutionException why = assertThrows(ExecutionException.class, failed::get);
        assertEquals("no display server", why.getCause().getMessage());

        List<BiConsumer<Boolean, String>> answers = new ArrayList<>();
        CompletableFuture<String> second = SetupTools.bringUp(answers::add).orElseThrow();
        assertEquals(Optional.empty(), SetupTools.bringUp(answers::add), "one is coming up now");
        answers.getFirst().accept(true, "up");
        assertEquals("up", second.join());
        assertEquals(1, answers.size());
    }

    /** A rebuild that throws says so where readiness reads it, not the step it was at. */
    @Test
    void aRebuildThatThrowsSaysItFailed() {
        List<String> line = new ArrayList<>();

        assertThrows(IllegalStateException.class, () -> SetupTools.rebuilt("The game", line::add, () -> {
            throw new IllegalStateException("the device is gone");
        }));

        assertEquals(List.of("Setting The game up on the reference device failed: "
                + "java.lang.IllegalStateException: the device is gone"), line);
        assertEquals(GameInstall.Outcome.FAILED, SetupTools.rebuilt("The game", line::add,
                () -> new SetupLayers.Failed("no room")).outcome());
    }

    /** list_windows with no bot open (2026-11-10): the services refuse a bot's folder, and the desktop is listed. */
    @Test
    void withNoBotOpenThereIsNoPrivateDisplayToList() {
        StudioServices noBot = (StudioServices) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{StudioServices.class}, (self, method, args) -> {
                    throw new IllegalStateException("That needs a bot open");
                });

        assertNull(SetupTools.liveDisplay(noBot));
        assertEquals(Optional.of("That needs a bot open"), SetupTools.noBot(noBot),
                "set_capture_source refuses with the services' own sentence, not a window it did not find");
    }
}
