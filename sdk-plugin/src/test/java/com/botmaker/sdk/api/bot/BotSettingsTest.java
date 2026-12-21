// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.sdk.api.values.SdkValue;
import com.botmaker.sdk.internal.host.Claim;
import com.botmaker.sdk.internal.host.RunHost;
import com.botmaker.sdk.internal.config.PointerClaims;
import com.botmaker.sdk.internal.bot.Session;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.capture.core.RecordingNativeController;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.shared.capture.NativeControllerFactory;
import com.botmaker.shared.platform.Os;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * {@link BotSettings} is the bot's {@code @SdkValue(SETTINGS)} value (2026-09-27): what it declares is in force
 * once {@code Bot.run} installs it, and — the part that fails <em>silently</em> — real input has escalated the
 * input backend by then, before the first click.
 */
class BotSettingsTest {

    /** Records only the one call that matters here; the rest of the surface comes from the shared test double. */
    private static final class RecordingInput extends RecordingNativeController {
        private int escalations;
        private boolean available = true;

        @Override
        public boolean useReliableInput() {
            escalations++;
            return available;
        }
    }

    /** What a bot's Settings group sets, one parameter each (2026-11-09); the rest keep their defaults. */
    public static final class Values {
        @SdkValue(SdkValue.Id.FOUND_DELAY)
        public static int foundDelay() {
            return 750;
        }

        @SdkValue(SdkValue.Id.NOT_FOUND_DELAY)
        public static int notFoundDelay() {
            return 125;
        }

        @SdkValue(SdkValue.Id.RANDOM_CLICKS)
        public static boolean randomClicks() {
            return false;
        }

        @SdkValue(SdkValue.Id.CONFIDENCE)
        public static double confidence() {
            return 0.62;
        }

        @SdkValue(SdkValue.Id.COMPARE_MARGIN)
        public static double compareMargin() {
            return 0.11;
        }

        @SdkValue(SdkValue.Id.GAME_RUNS_IN)
        public static BotSettings.Where gameRunsIn() {
            return BotSettings.Where.MY_DESKTOP;
        }

        @SdkValue(SdkValue.Id.DISPLAY_BACKEND)
        public static BotSettings.DisplayBackend displayBackend() {
            return BotSettings.DisplayBackend.XEPHYR;
        }

        /** Still the old {@code String}: not this parameter's type, so the default stands. */
        @SdkValue(SdkValue.Id.MAX_ROUNDS)
        public static String maxRounds() {
            return "7";
        }
    }

    /** The defaults, on the user's desktop. */
    private static BotSettings onDesktop(boolean takeOver) {
        return BotSettings.defaults().where(BotSettings.Where.MY_DESKTOP).takeOver(takeOver);
    }

    @AfterEach
    void tearDown() {
        NativeControllerFactory.setForTesting(null);
        BotSettings.resetForTesting();
    }

    @Test
    void aBotWithoutSettingsRunsOnTheDefaults() {
        BotSettings current = BotSettings.current();
        assertEquals(BotSettings.DEFAULTS, current);
        assertEquals(BotSettings.DEFAULT_FOUND_DELAY, current.foundDelay());
        assertEquals(BotSettings.DEFAULT_CONFIDENCE, current.confidence());
        assertEquals(BotSettings.Where.PRIVATE_DISPLAY, current.where(), "a bot isolates unless it says otherwise");
        assertFalse(current.takeOver());
    }

    @Test
    void theBotsDeclaredSettingsAreInForceOnceInstalled() {
        InstalledGame.settings(Values.class);

        BotSettings current = BotSettings.current();
        assertEquals(750, current.foundDelay());
        assertEquals(125, current.notFoundDelay());
        assertFalse(current.randomizeClicks());
        assertEquals(0.62, current.confidence());
        assertEquals(0.11, current.compareMargin());
        assertEquals(BotSettings.Where.MY_DESKTOP, current.where());
        assertEquals("xephyr", current.runIn().displayBackend().id());
        assertEquals(BotSettings.DEFAULTS.maxRounds(), current.maxRounds(), "a value of another type is none");
        assertEquals(BotSettings.DEFAULTS.patience(), current.patience(), "one the bot lacks keeps its default");

        InstalledGame.settings();
        assertEquals(BotSettings.DEFAULTS, BotSettings.current(), "a bot that marks none runs on the defaults");
    }

    @Test
    void aTakeOverOnTheDesktopEscalatesWhenItIsUsedAndOnlyOnce() {
        RecordingInput input = new RecordingInput();
        NativeControllerFactory.setForTesting(input);

        BotSettings.use(onDesktop(true));
        assertEquals(1, input.escalations, "a take-over must swap the backend as it is installed");
        BotSettings.use(BotSettings.current().confidence(0.9));
        assertEquals(1, input.escalations, "an unrelated change does not escalate again");
        assertTrue(BotSettings.current().takeOver());
    }

    @Test
    void aTakeOverClaimsTheDesktopPointerAndStopsWithWordsWhenAnotherRunHoldsIt() {
        RecordingInput input = new RecordingInput();
        NativeControllerFactory.setForTesting(input);
        List<Claim> asked = new ArrayList<>();
        BotSettings.claimPointerWithForTesting(lock -> asked.add(lock) && false, lock -> fail("nothing was claimed"));

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> BotSettings.use(onDesktop(true)));
        assertEquals(List.of(PointerClaims.LOCK), asked);
        assertTrue(refused.getMessage().startsWith("This run now needs the mouse and keyboard, which another run"
                + " holds"), refused.getMessage());
        assertTrue(refused.getMessage().endsWith("give it a private display or run it alone"));
        assertEquals(0, input.escalations, "nothing is taken over");
        assertFalse(BotSettings.current().takeOver(), "the settings stay as they were");

        BotSettings.claimPointerWithForTesting(asked::add, lock -> fail("it took over: the pointer is kept"));
        BotSettings.use(onDesktop(true));
        assertEquals(1, input.escalations, "granted, it takes over");
        BotSettings.use(BotSettings.current().confidence(0.9));
        assertEquals(2, asked.size(), "claimed once, before the one swap");
    }

    @Test
    void aSwapThatFindsNoRealInputGivesThePointerBack() {
        RecordingInput input = new RecordingInput();
        input.available = false;
        NativeControllerFactory.setForTesting(input);
        List<Claim> released = new ArrayList<>();
        BotSettings.claimPointerWithForTesting(lock -> true, released::add);

        BotSettings.use(onDesktop(true));

        assertEquals(List.of(PointerClaims.LOCK), released, "it still posts its input: another run may take over");
    }

    @Test
    void aRefusedMoveToTheDesktopLeavesTheBotWhereItWas() {
        NativeControllerFactory.setForTesting(new RecordingInput());
        BotSettings.use(onDesktop(true).where(BotSettings.Where.PRIVATE_DISPLAY));
        Session.set(true);
        BotSettings.claimPointerWithForTesting(key -> false, key -> {});
        try {
            assertThrows(IllegalStateException.class, () -> Session.set(false));
            assertEquals(Boolean.TRUE, Session.override(), "still isolated: it cannot drive this desktop's mouse");
        } finally {
            Session.clearOverrides();
        }
    }

    @Test
    void aBotOnAPrivateDisplayNeverTakesOverTheDesktop() {
        Assumptions.assumeTrue(Os.current() == Os.LINUX, "Windows has no private display");
        RecordingInput input = new RecordingInput();
        NativeControllerFactory.setForTesting(input);

        BotSettings.use(BotSettings.DEFAULTS.takeOver(true));

        assertEquals(0, input.escalations, "the user's desktop is not the bot's to take on a private display");
        BotSettings.use(onDesktop(true));
        assertEquals(1, input.escalations, "moving it to the desktop takes over then");
    }

    @Test
    void turningTakeOverOffCannotUndoTheSwap() {
        NativeControllerFactory.setForTesting(new RecordingInput());
        BotSettings.use(onDesktop(true));

        BotSettings.use(BotSettings.current().takeOver(false));

        assertTrue(BotSettings.current().takeOver(), "the backend it swapped in is still delivering input");
    }

    @Test
    void whereIsReadByIdAndNothingElse() {
        assertEquals(Optional.of(BotSettings.Where.MY_DESKTOP), BotSettings.Where.fromId(" My-Desktop "));
        assertEquals(Optional.empty(), BotSettings.Where.fromId("true"));
        assertEquals(Optional.empty(), BotSettings.Where.fromId(null));
    }

    @Test
    void aValueOutsideItsRangeIsClampedNotThrown() {
        BotSettings clamped = BotSettings.DEFAULTS.confidence(5).foundDelay(-3);
        assertEquals(1.0, clamped.confidence());
        assertEquals(0, clamped.foundDelay());
    }

    @Test
    void theRunsDebugPropertyWinsOverTheBotsSetting() {
        try {
            System.setProperty(RunHost.DEBUG_PROPERTY, "false");
            BotSettings.use(BotSettings.DEFAULTS.debug(true));
            assertFalse(Debug.isEnabled(), "Studio's toggle off silences a bot whose setting is on");

            System.setProperty(RunHost.DEBUG_PROPERTY, "true");
            BotSettings.use(BotSettings.DEFAULTS.debug(false));
            assertTrue(Debug.isEnabled(), "and turns on one whose setting is off");

            System.clearProperty(RunHost.DEBUG_PROPERTY);
            BotSettings.use(BotSettings.DEFAULTS.debug(false));
            assertFalse(Debug.isEnabled(), "with no toggle the bot decides");
        } finally {
            System.clearProperty(RunHost.DEBUG_PROPERTY);
            Debug.enable();
        }
    }
}
