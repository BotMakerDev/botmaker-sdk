// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.bot.params.Params;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.text.Words;
import java.lang.reflect.Method;

/**
 * Words a {@link Screen} shows, read inside an {@link Area} measured from a picture beside them: {@code
 * Caption.of(Texts.SETTINGS, Area.of(Pictures.GEAR, 1.2, 0, 5, 1))}. A screen is told by them as by a picture ({@link
 * Setup#texts}), and a {@link TextButton} is clicked on them (2026-10-22; an area since 2026-11-09).
 *
 * <p>The text read there matches when a line of it is the words, whatever its case and the spaces or marks at its ends,
 * forgiving a misread letter in five to eight and two in longer words: {@code Claim} never matches {@code Claimed}, nor
 * {@code OK} {@code O} (the user's call, 2026-10-22).
 *
 * <p>The words may be a parameter's value as the run reads it ({@link #saying}, 2026-12-09): the line of a list that
 * shows the account the run was dealt, pressed with no picture of its row. Such words tell no screen.
 *
 * @param words the words, one of the bot's {@code Texts}; null: none, or the parameter's ({@code says})
 * @param in    where they are read, measured from a picture; text outside it is never read; null: nowhere
 * @param says  the parameter whose value the words are, read when the run looks; null: the fixed {@code words}
 */
public record Caption(Words words, Area in, Params.Of<?, ?> says) {

    /** {@code words}, read inside {@code in}. */
    public static Caption of(Words words, Area in) {
        return new Caption(words, in, null);
    }

    /**
     * The value of {@code parameter} as the run reads it, read inside {@code in}: {@code
     * Caption.saying(GoogleAccount::login, Area.of(Pictures.CHOOSE_TITLE, 0, 1, 2, 6))}. With no value dealt nothing
     * matches.
     */
    public static <G> Caption saying(Params.Of<G, ?> parameter, Area in) {
        if (parameter == null) throw new IllegalArgumentException("Words saying a parameter need the parameter");
        return new Caption(null, in, parameter);
    }

    /** Whether its words are a parameter's value ({@link #saying}). */
    public boolean isSaying() {
        return says != null;
    }

    /** The words as a window or a tool names them: {@code "Settings"}, or {@code the value of Choice::login}. */
    public String said() {
        if (says != null) return "the value of " + referenceOf(says);
        return words == null ? "?" : "\"" + words.text() + "\"";
    }

    /** {@code parameter} as it is written, {@code Choice::login}; a stand-in of the editor's names itself. */
    private static String referenceOf(Params.Of<?, ?> parameter) {
        try {
            Method method = ParamsMemory.parameterOf(parameter);
            return method.getDeclaringClass().getSimpleName() + "::" + method.getName();
        } catch (RuntimeException notAMethodReference) {
            return parameter.toString();
        }
    }
}
