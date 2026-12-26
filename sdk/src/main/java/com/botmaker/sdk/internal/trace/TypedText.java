// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.trace;

/** How a run's log says a text a bot typed: by its length, since any of them may be a login or a password. */
public final class TypedText {

    private TypedText() {}

    /** {@code type 12 characters}. */
    public static String said(String text) {
        return "type " + counted(text == null ? 0 : text.codePointCount(0, text.length()));
    }

    /** {@code 1 character}, {@code 12 characters}. */
    public static String counted(long characters) {
        return characters + (characters == 1 ? " character" : " characters");
    }
}
