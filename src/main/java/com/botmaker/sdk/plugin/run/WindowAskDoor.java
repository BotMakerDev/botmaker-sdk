// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.plugin.api.ask.Answer;
import com.botmaker.plugin.api.ask.AskDoor;
import com.botmaker.plugin.api.ask.AskWindow;
import com.botmaker.plugin.api.ask.Question;
import com.botmaker.plugin.api.run.RunStatus;
import com.botmaker.plugin.toolkit.Asks;
import com.botmaker.sdk.internal.trace.SdkRun;

import java.util.Locale;
import java.util.Optional;

/**
 * Where the contract's {@code Ask} asks in a run of an SDK bot (2026-12-18, spec
 * {@code 2026-12-12-ask-once-choices-design.md}): the run's channel to its host, which asks in Studio, by tool and on
 * the phone, and the toolkit's window on this PC beside it when the run has a desktop and JavaFX; the first answer
 * wins. Empty with no host, so {@code Ask} asks on the console. Found by {@code ServiceLoader}, so it keeps a public
 * constructor and holds nothing; it lives in {@code plugin/} because only that half may name JavaFX and the toolkit,
 * which it reaches only once a desktop is there.
 */
public final class WindowAskDoor implements AskDoor {

    @Override
    public Optional<Answer> ask(Question question) {
        return SdkRun.channel().ask(RunStatus.none(), question, window().orElse(null));
    }

    /** The window to show the question in, empty when this run has no desktop or no JavaFX. */
    private static Optional<AskWindow> window() {
        if (!desktop()) return Optional.empty();
        try {
            return Optional.of(Asks.window(botName()));
        } catch (LinkageError noJavaFx) {
            return Optional.empty();
        }
    }

    /** Whether a window can show here: Windows and macOS always, Linux with an X or Wayland display. */
    static boolean desktop() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("linux")) return true;
        return !blank(System.getenv("DISPLAY")) || !blank(System.getenv("WAYLAND_DISPLAY"));
    }

    /** The bot's artifact id, from the {@code botmaker.bot} property the host sets ({@code groupId:artifactId}). */
    private static String botName() {
        String bot = System.getProperty("botmaker.bot", "");
        return bot.substring(bot.indexOf(':') + 1);
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }
}
