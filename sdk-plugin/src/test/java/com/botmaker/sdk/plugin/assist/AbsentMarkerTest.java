// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.botmaker.sdk.internal.screens.MapFixtures.marks;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An absent marker is what tells Enter password from Wrong password, whose markers are Enter password's and the error:
 * add_marker refused it while the game showed Wrong password, since Enter password's markers fit there too
 * (2026-12-02). It is refused only when no other screen marked by the picture shows.
 */
class AbsentMarkerTest {

    private static ScreenGraph signIn() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("ENTER_PASSWORD", screen(marks("password_title"), Setup.named("Enter password")));
        screens.put("WRONG_PASSWORD", screen(marks("password_title", "wrong_password_error"),
                Setup.named("Wrong password")));
        screens.put("HOME", screen(marks("home_logo"), Setup.named("Home")));
        screens.put("ERROR", screen(marks("error_box"), Setup.named("Error").popup()));
        return ScreenGraph.of(screens);
    }

    @Test
    void absentAllowedWhenAnotherScreenIsShown() {
        Set<String> shown = Set.of("ENTER_PASSWORD", "WRONG_PASSWORD");
        assertEquals(Optional.of("WRONG_PASSWORD"),
                ScreenFit.twinShown(signIn(), "ENTER_PASSWORD", "wrong_password_error", shown::contains));
    }

    @Test
    void absentRefusedOnTheScreenItself() {
        Set<String> shown = Set.of("ENTER_PASSWORD");
        assertTrue(ScreenFit.twinShown(signIn(), "ENTER_PASSWORD", "wrong_password_error", shown::contains).isEmpty());
    }

    @Test
    void aPopupOverTheScreenIsNoTwin() {
        Set<String> shown = Set.of("HOME", "ERROR");
        assertTrue(ScreenFit.twinShown(signIn(), "HOME", "error_box", shown::contains).isEmpty(),
                "Home still shows under it: error_box absent would hide Home");
    }

    @Test
    void aPictureMarkingTheScreenItselfHasNoTwin() {
        Set<String> shown = Set.of("ENTER_PASSWORD", "WRONG_PASSWORD");
        assertTrue(ScreenFit.twinShown(signIn(), "ENTER_PASSWORD", "password_title", shown::contains).isEmpty());
    }

    @Test
    void aShownScreenNotMarkedByThePictureTellsNothing() {
        Set<String> shown = Set.of("ENTER_PASSWORD", "HOME");
        assertTrue(ScreenFit.twinShown(signIn(), "ENTER_PASSWORD", "wrong_password_error", shown::contains).isEmpty());
    }
}
