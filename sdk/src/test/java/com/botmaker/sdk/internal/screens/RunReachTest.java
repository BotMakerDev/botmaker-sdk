// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.signin.Typed;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.capture.core.RecordingNativeController;
import com.botmaker.sdk.internal.params.RecordPartTest.Login;
import com.botmaker.sdk.internal.params.RecordPartTest.SignInParams;
import com.botmaker.sdk.internal.trace.RecordingChannel;
import com.botmaker.shared.capture.NativeControllerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A field typed on the desktop through a run's own reach. */
class RunReachTest {

    private static final String LOGIN = "farm@example.com";

    private final RecordingNativeController desktop = new RecordingNativeController();
    private RecordingChannel log;

    @BeforeEach
    void setUp() {
        NativeControllerFactory.setForTesting(desktop);
        Source.set(CaptureSource.desktop());
        ParamsMemory.groups(List.of(SignInParams.class));
        SignInParams.dealt = new Login(LOGIN, Secret.of("farm password"), Secret.of(""));
        log = RecordingChannel.start(true);
    }

    @AfterEach
    void tearDown() {
        RecordingChannel.stop();
        SignInParams.dealt = null;
        ParamsMemory.groups(List.of());
        Source.set(null);
        NativeControllerFactory.setForTesting(null);
    }

    @Test
    void aTypedParametersValueIsNotInTheRunsLog() {
        Button email = TextField.of(new ImageTemplate("images/email.png")).typesParameter(Login::email).button();

        Typed typed = ParamTyping.press(new RunReach(Optional::empty), email, new Rect(10, 10, 40, 10),
                (secret, place) -> Typed.typed());

        assertTrue(typed.isTyped());
        assertTrue(desktop.events.contains("typeText(" + LOGIN + ")"), desktop.events::toString);
        assertFalse(log.lines.isEmpty());
        assertTrue(log.lines.stream().noneMatch(line -> line.toString().contains(LOGIN)), log.lines::toString);
    }
}
