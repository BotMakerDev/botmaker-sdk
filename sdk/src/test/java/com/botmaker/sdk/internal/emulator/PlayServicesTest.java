// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Whether a device's Play services is new enough for its game, and what a run that stops on it says. */
class PlayServicesTest {

    private static final long NEEDED = 261200000, FOUND = 231818047;

    @Test
    void theGamesOwnLogSaysWhatItNeedsWhenItsManifestDoesNot() {
        String log = """
                12-09 23:33:01.123  4242  4242 W GooglePlayServicesUtil: Google Play services out of date for \
                com.zjcs.android.us.  Requires 261200000 but found 231818047
                12-09 23:33:02.000  4242  4260 I Unity: loading
                """;
        assertEquals(OptionalLong.of(NEEDED), PlayServices.neededFromLog(log));
        assertEquals(OptionalLong.empty(), PlayServices.neededFromLog("I Unity: loading\n"));
        assertEquals(OptionalLong.empty(), PlayServices.neededFromLog(null));
    }

    @Test
    void olderIsComparedByThousandsAsGooglesLibraryDoes() {
        assertTrue(PlayServices.tooOld(NEEDED, FOUND));
        assertFalse(PlayServices.tooOld(NEEDED, 264832047), "26.48 is newer");
        assertFalse(PlayServices.tooOld(261200000, 261200999), "the last three digits are the build's variant");
        assertFalse(PlayServices.tooOld(0, FOUND), "nothing needed");
        assertEquals("26.12", PlayServices.version(NEEDED));
        assertEquals("23.18", PlayServices.version(FOUND));
    }

    @Test
    void theManifestComesFirstTheLogOnlyWhenItSaysNothingAndADeviceWithoutPlayServicesIsLeftAlone() {
        assertEquals(Optional.of(new PlayServices.Versions(NEEDED, FOUND)),
                PlayServices.check(FOUND, OptionalLong.of(NEEDED), () -> fail("the log is not read")));
        assertEquals(Optional.of(new PlayServices.Versions(NEEDED, FOUND)),
                PlayServices.check(FOUND, OptionalLong.empty(), () -> "Requires 261200000 but found 231818047"));
        assertEquals(Optional.empty(), PlayServices.check(264832047, OptionalLong.of(NEEDED), () -> ""));
        assertEquals(Optional.empty(), PlayServices.check(FOUND, OptionalLong.empty(), () -> ""), "nothing says");
        assertEquals(Optional.empty(), PlayServices.check(-1, OptionalLong.of(NEEDED), () -> ""),
                "an image without Google's apps: no update fixes it");
    }

    @Test
    void aKeptDeviceIsUpdatedFromThePlayStoreAndAReferenceCopyIsNeverSignedIn() {
        PlayServices.Versions versions = new PlayServices.Versions(NEEDED, FOUND);
        String kept = PlayServices.message("Sword x Staff", "Kept 1", versions, false);
        assertEquals("Google Play services on Kept 1 is 23.18; Sword x Staff needs 26.12 or newer, and doesn't work"
                + " without it. Open the Play Store on Kept 1, signed in to a Google account, update Google Play"
                + " services, then run again.", kept);

        String copy = PlayServices.message("Sword x Staff", "ref-copy-2", versions, true);
        assertTrue(copy.contains("never signed in"), copy);
        assertTrue(copy.contains("needs a newer system image"), copy);
        assertFalse(copy.contains("Open the Play Store"), copy);
    }
}
