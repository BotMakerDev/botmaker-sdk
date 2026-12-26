// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeviceLookTest {

    private static final DeviceLook.Look LOOK = new DeviceLook.Look("en-US", 1.0, true, 0, 0.0,
            true, List.of("com.android.settings"));

    @AfterEach
    void noReference() {
        BotReference.use(ReferenceVersion.NONE);
    }

    /** The look comes from the bot's reference recipe, never the bot (2026-12-06): android-34 v1 is light, 12 h, still. */
    @Test
    void theLookIsTheReferenceRecipes() {
        DeviceLook.Look look = DeviceLook.Look.of(ReferenceDevices.ANDROID_34_V1.recipe(), List.of("com.game"));
        assertEquals(new DeviceLook.Look("en-US", 1.0, false, 0, 0.0, false, List.of("com.game")), look);
    }

    /** A bot naming no reference has no look to set: the device keeps its own. */
    @Test
    void aBotNamingNoReferenceSetsNoLook() {
        assertTrue(DeviceLook.current().isEmpty());
        BotReference.use(ReferenceVersion.ANDROID_34_V1);
        assertEquals("en-US", DeviceLook.current().orElseThrow().locale());
    }

    /** Only the emulator apps of the launch targets get the bot's language, each once. */
    @Test
    void theAppsAreTheEmulatorTargetsPackages() {
        assertEquals(List.of("com.android.settings", "com.game"), DeviceLook.appsOf(List.of(
                "emu-app:com.android.settings#accounts", "emu-app:com.android.settings", "steam:1145350",
                "emu-app:com.game@Waydroid")));
    }

    /** A run sets each part of the look, the language on the app alone. */
    @Test
    void theLookIsSetOnTheEmulator() {
        FakeShell display = new FakeShell(Map.of());
        DeviceLook.show(display, LOOK);
        assertTrue(display.said.containsAll(List.of(
                "cmd locale set-app-locales com.android.settings --locales en-US",
                "settings put system font_scale 1.0",
                "cmd uimode night yes",
                "settings put system accelerometer_rotation 0",
                "settings put system user_rotation 0",
                "settings put global window_animation_scale 0.0",
                "settings put global animator_duration_scale 0.0",
                "settings put system time_12_24 24")), display.said.toString());
    }

    /** What goes back is what the emulator had: a setting it lacked is deleted, a value it had put again. */
    @Test
    void theUsersOwnGoesBack() {
        FakeShell display = new FakeShell(Map.of(
                "settings get system font_scale", "1.15",
                "settings get global window_animation_scale", "null",
                "cmd uimode night", "Night mode: no",
                "cmd locale get-app-locales com.android.settings",
                "Locales for com.android.settings for user 0 are [fr-FR]"));
        List<String> back = DeviceLook.show(display, LOOK);
        assertTrue(back.containsAll(List.of(
                "cmd locale set-app-locales com.android.settings --locales fr-FR",
                "settings put system font_scale 1.15",
                "settings delete global window_animation_scale",
                "cmd uimode night no")), back.toString());
    }

    /** A locale or package that is not one never reaches the emulator's shell. */
    @Test
    void shellTextInALocaleOrPackageIsNeverSaid() {
        FakeShell display = new FakeShell(Map.of());
        DeviceLook.show(display, new DeviceLook.Look("en-US; reboot", 1.0, true, 0, 1.0, false,
                List.of("com.android.settings")));
        DeviceLook.show(display, new DeviceLook.Look("en-US", 1.0, true, 0, 1.0, false,
                List.of("com.x;reboot")));
        assertTrue(display.said.stream().noneMatch(said -> said.contains("reboot") || said.contains("locale")),
                display.said.toString());
    }

    /** The tools set a look once, however many looks follow, and the close puts the first one's back. */
    @Test
    void theToolsSetTheLookOnceAndPutItBackOnClose() {
        FakeShell display = new FakeShell(Map.of("settings get system font_scale", "1.15"));
        DeviceLook.hold("fake", display, LOOK);
        int afterFirst = display.said.size();
        DeviceLook.hold("fake", display, LOOK);
        assertEquals(afterFirst, display.said.size());
        display.said.clear();
        DeviceLook.releaseAll();
        assertTrue(display.said.contains("settings put system font_scale 1.15"), display.said.toString());
    }

    /** A look that could not be set whole leaves the emulator as it was. */
    @Test
    void aLookThatFailsHalfwayIsPutBack() {
        FakeShell display = new FakeShell(Map.of("settings get system font_scale", "1.15"));
        display.refuses = "cmd uimode night yes";

        assertThrows(IllegalStateException.class, () -> DeviceLook.show(display, LOOK));

        int refused = display.said.indexOf("cmd uimode night yes");
        assertTrue(display.said.lastIndexOf("settings put system font_scale 1.15") > refused, display.said.toString());
        assertTrue(display.said.stream().skip(refused).noneMatch(said -> said.contains("user_rotation 0")),
                display.said.toString());
    }

    static final class FakeShell implements EmulatorSize.Display {
        final List<String> said = new ArrayList<>();
        /** The command that fails; null: none. */
        String refuses;
        private final Map<String, String> answers;

        FakeShell(Map<String, String> answers) {
            this.answers = answers;
        }

        @Override
        public String shell(String command) {
            said.add(command);
            if (command.equals(refuses)) throw new IllegalStateException("refused");
            return answers.getOrDefault(command, "");
        }

        @Override
        public BufferedImage screencap() {
            return null;
        }

        @Override
        public String endpoint() {
            return "192.0.2.1:5555";
        }
    }
}
