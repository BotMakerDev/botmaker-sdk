// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.text;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Text is compared without its case on every computer, one in Turkish too, where a capital I has no dot to lose. */
class TextCaseTest {

    private Locale was;

    @BeforeEach
    void turkish() {
        was = Locale.getDefault();
        Locale.setDefault(Locale.of("tr", "TR"));
    }

    @AfterEach
    void putBack() {
        Locale.setDefault(was);
    }

    @Test
    void theCaseOfALetterIsTheSameWhateverTheComputersLanguage() {
        assertTrue(Text.containsIgnoreCase("CLAIM ALL", "claim"));
        assertTrue(Text.fuzzyContains("CLAIM ALL", "claim", 0));
    }
}
