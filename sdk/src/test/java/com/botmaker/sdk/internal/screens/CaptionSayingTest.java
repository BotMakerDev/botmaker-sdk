// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.botmaker.bot.params.Param;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.text.TextResult;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Words that are a parameter's value as the run reads it (2026-12-09): the list row showing the dealt account. */
class CaptionSayingTest {

    /** The test's choice: the account the run was dealt. */
    @Param
    public static class Dealt {
        static String login;

        public String login() {
            return login;
        }
    }

    private static final BufferedImage FRAME = new BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB);
    private static final Caption ACCOUNT = Caption.saying(Dealt::login, MapFixtures.area("title", 0, 1, 10, 10));

    /** Two rows of a chooser, read inside the area: the first at y 10, the second at y 40. */
    private static List<TextResult> rows(BufferedImage image) {
        return List.of(new TextResult("first@example.com", new Rect(2, 10, 80, 12), 90f, TextResult.Level.LINE),
                new TextResult("second@example.com", new Rect(2, 40, 80, 12), 90f, TextResult.Level.LINE));
    }

    private static Optional<Rect> found() {
        return Reach.findText(ACCOUNT, FRAME, CaptionSayingTest::rows,
                (picture, frame) -> Optional.of(new Rect(0, 0, 10, 10)));
    }

    @Test
    void theLineOfTheDealtValueIsFound() {
        ParamsMemory.groups(List.of(Dealt.class));
        try {
            Dealt.login = "second@example.com";
            assertEquals(40 + 10, found().orElseThrow().y(), "the second row, measured on the frame");
            Dealt.login = "Second@Example.com ";
            assertTrue(found().isPresent(), "matched as fixed words are, whatever the case and the ends");
            Dealt.login = "third@example.com";
            assertEquals(Optional.empty(), found(), "no row shows it");
            Dealt.login = null;
            assertEquals(Optional.empty(), found(), "no value dealt, nothing is found");
            Dealt.login = " ";
            assertEquals(Optional.empty(), found(), "a blank value finds no line");
        } finally {
            Dealt.login = null;
            ParamsMemory.groups(List.of());
        }
    }

    @Test
    void wordsSayingAParameterTellNoScreen() {
        assertTrue(ACCOUNT.isSaying());
        assertEquals("the value of Dealt::login", ACCOUNT.said());
        assertThrows(IllegalArgumentException.class, () -> Mark.of(ACCOUNT));
        assertThrows(IllegalArgumentException.class, () -> Button.of(ACCOUNT).marking());
        assertThrows(IllegalArgumentException.class, () -> Button.of(ACCOUNT).absent());
        assertThrows(IllegalArgumentException.class, () -> Caption.saying(null, ACCOUNT.in()));
    }
}
