// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EmulatorTextLogTest {

    @Test
    void anAddressTypedIsLoggedMaskedWhole() {
        assertEquals("•••@•••", Emulator.masked("someone.else@example.com"));
        assertEquals("sign in as •••@••• now", Emulator.masked("sign in as a+b@mail.example.org now"));
        assertEquals("•••@•••", Emulator.masked("me@localhost"));
        assertEquals("•••@•••", Emulator.masked("a@b@c.com"));
        assertEquals("•••@•••", Emulator.masked("my@pass.123"));
    }

    @Test
    void textWithNoAtIsLoggedAsTyped() {
        assertEquals("Hello there", Emulator.masked("Hello there"));
        assertEquals("", Emulator.masked(""));
    }
}
