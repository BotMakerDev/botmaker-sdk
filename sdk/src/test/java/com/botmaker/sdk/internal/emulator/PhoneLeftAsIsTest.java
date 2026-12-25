// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.internal.emulator.DeviceLook.Look;
import com.botmaker.sdk.internal.host.RunLine;
import com.botmaker.sdk.internal.trace.RecordingChannel;
import com.botmaker.shared.emulator.AdbEndpoint;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.FakeAdb;
import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.emulator.tree.UiTree;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A run on a real phone presses no Allow and leaves its screen as its owner set it; an emulator is the bot's. */
class PhoneLeftAsIsTest {

    private static final EmulatorInstance EMULATOR =
            new EmulatorInstance(PlatformId.LDPLAYER, "LDPlayer", "127.0.0.1", 5555);
    private static final Size BOT = new Size(720, 1280);
    private static final Look LOOK = new Look("", 1, false, 0, 0, true, List.of());

    private static final String FOCUS = "  mFocusedApp=ActivityRecord{b5c6c54 u0 com.a/com.a.Main} t116}\n"
            + "  mCurrentFocus=Window{%s}\n";
    private static final String PERMISSION = FOCUS.formatted("3c u0 com.android.permissioncontroller/"
            + "com.android.permissioncontroller.permission.ui.GrantPermissionsActivity");
    private static final String HUNG = FOCUS.formatted("f1 u0 Application Not Responding: com.b");
    private static final Optional<UiTree> TREE = Optional.of(UiTree.parse("<hierarchy rotation=\"0\">"
            + button("com.android.permissioncontroller:id/permission_allow_button", "[330,390][950,450]")
            + button("android:id/aerr_wait", "[330,490][950,550]") + "</hierarchy>"));

    private RecordingChannel log;

    @BeforeEach
    void start() {
        log = RecordingChannel.start(false);
        SystemDialogs.clear();
    }

    @AfterEach
    void stop() {
        RecordingChannel.stop();
    }

    @Test
    void aPhonesScreenKeepsItsSizeAndItsLook() {
        for (EmulatorInstance phone : phones("size")) {
            FakeAdb adb = new FakeAdb("");
            Emulator source = new Emulator(adb.device(), phone);
            adb.during(() -> {
                assertFalse(EmulatorSize.showAt(source, BOT, 0));
                assertFalse(EmulatorSize.showAt(source, null, 320));
                assertFalse(DeviceLook.showAt(source, LOOK));
            });
            assertEquals(List.of(), adb.sent, phone.endpoint());
        }
    }

    @Test
    void anEmulatorIsStillSizedAndGivenTheLook() {
        FakeAdb adb = new FakeAdb("");
        Emulator source = new Emulator(adb.device(), EMULATOR);
        adb.during(() -> EmulatorSize.showAt(source, BOT, 0));
        assertFalse(adb.sent.isEmpty(), "sized");
        adb.sent.clear();
        adb.during(() -> DeviceLook.showAt(source, LOOK));
        assertFalse(adb.sent.isEmpty(), "given the look");
    }

    /** Neither Allow nor Back, which would answer it as well: the dialog waits for the phone's owner. */
    @Test
    void aPermissionAskedOnAPhoneIsLeftToItsOwner() {
        for (EmulatorInstance phone : phones("permission")) {
            FakeAdb adb = new FakeAdb(PERMISSION);
            assertTrue(SystemDialogs.answer(new Emulator(adb.device(), phone), () -> TREE), "a dialog is up");
            assertEquals(List.of(), inputs(adb), phone.endpoint());
        }
    }

    @Test
    void aPermissionAskedOnAnEmulatorIsStillAllowed() {
        FakeAdb adb = new FakeAdb(PERMISSION);
        assertTrue(SystemDialogs.answer(new Emulator(adb.device(), EMULATOR), () -> TREE));
        assertEquals(List.of("input tap 640 420"), inputs(adb));
    }

    @Test
    void aPhonesOtherDialogsAreStillAnswered() {
        FakeAdb adb = new FakeAdb(HUNG);
        assertTrue(SystemDialogs.answer(new Emulator(adb.device(), phones("hung").getFirst()), () -> TREE));
        assertEquals(List.of("input tap 640 520"), inputs(adb));
    }

    /** One line for the phone, whichever comes first, with debugging off; none for an emulator. */
    @Test
    void theRunsLogSaysItOnce() {
        Emulator phone = new Emulator(new FakeAdb(PERMISSION).device(), phones("once").getFirst());
        EmulatorSize.showAt(phone, BOT, 0);
        DeviceLook.showAt(phone, LOOK);
        SystemDialogs.answer(phone, () -> TREE);
        SystemDialogs.answer(phone, () -> TREE);
        List<RunLine> said = log.lines.stream().filter(line -> line.level() == RunLine.Level.INFO).toList();
        assertEquals(1, said.size(), said::toString);
        assertTrue(said.getFirst().text().contains("Pixel 7"), said::toString);

        log.lines.clear();
        SystemDialogs.answer(new Emulator(new FakeAdb(PERMISSION).device(), EMULATOR), () -> TREE);
        assertTrue(log.lines.stream().noneMatch(line -> line.level() == RunLine.Level.INFO));
    }

    /** A phone on a cable and one on the network, of their own for {@code test}: a phone is told of once a process. */
    private static List<EmulatorInstance> phones(String test) {
        return List.of(new EmulatorInstance(PlatformId.PHYSICAL, "Pixel 7", new AdbEndpoint.Server("R58M-" + test)),
                new EmulatorInstance(PlatformId.PHYSICAL, "Pixel 7", test + ".example", 5555));
    }

    private static List<String> inputs(FakeAdb adb) {
        return adb.sent.stream().filter(command -> command.startsWith("input ")).toList();
    }

    private static String button(String id, String bounds) {
        return "<node resource-id=\"" + id + "\" class=\"android.widget.Button\" package=\"android\" bounds=\"" + bounds
                + "\"/>";
    }
}
