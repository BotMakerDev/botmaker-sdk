// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.internal.host.RunLine;
import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.internal.screens.ScreenValues;
import com.botmaker.sdk.internal.trace.RecordingChannel;
import com.botmaker.shared.emulator.ApkSigner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameVersionsTest {

    private static final GameVersion V41 = GameVersion.of("com.example.game", 41, "1.4.1");
    private static final GameVersion V42 = GameVersion.of("com.example.game", 42, "1.4.2");

    private RecordingChannel channel;

    @BeforeEach
    void start() {
        GameVersions.reset();
        channel = RecordingChannel.start(false);
    }

    @AfterEach
    void stop() {
        RecordingChannel.stop();
        GameVersions.reset();
    }

    /** A picture cut on a reference writes its game's version in place of the one kept, other games left as they are. */
    @Test
    void mappingRecordsTheGameVersion() {
        GameVersion other = GameVersion.of("com.example.other", 7, "");

        assertEquals(List.of(V41), GameVersions.recorded(List.of(), V41));
        assertEquals(List.of(V42, other), GameVersions.recorded(List.of(V41, other), V42), "written in its place");
        assertEquals("1.4.2", GameVersions.versionName("Packages:\n  Package [com.example.game]\n    versionCode=42 "
                + "minSdk=24\n    versionName=1.4.2\n  Hidden system packages:\n    versionName=1.0"));
        assertEquals("", GameVersions.versionName("Unable to find package"));
    }

    /**
     * A game newer than the map warns once, carrying both versions, and the run goes on; each screen it then fails is
     * said once, so the report lists what to remap.
     */
    @Test
    void gameNewerThanMapWarns() {
        assertFalse(GameVersions.unmatched("Shop"), "the versions agree: a failed screen is the bot's to handle");
        assertFalse(GameVersions.check(V41, V41));

        assertTrue(GameVersions.check(V41, V42));
        assertTrue(GameVersions.unmatched("Shop"));
        assertFalse(GameVersions.unmatched("Shop"), "said once per run");

        List<RunLine> warned = channel.lines.stream().filter(line -> line.level() == RunLine.Level.WARN).toList();
        assertEquals(2, warned.size(), channel.lines.toString());
        assertEquals("The map was made on v1.4.1, the game is v1.4.2: screens may differ", warned.getFirst().text());
        assertEquals("v1.4.2", warned.getFirst().values().get(ScreenValues.GAME_VERSION));
        assertEquals("v1.4.1", warned.getFirst().values().get(ScreenValues.MAP_VERSION));
        assertEquals("Shop", warned.get(1).values().get(ScreenValues.UPDATED_SCREEN));
    }

    /** A run starts on what the bot holds: the last run's versions and mark are not kept by a bot naming none. */
    @Test
    void aRunStartsWithNoVersion() {
        GameVersions.mappedOn(List.of(V41));
        GameVersions.updates(GameUpdates.PINNED);
        GameVersions.check(V41, V42);

        GameVersions.reset();

        assertTrue(GameVersions.mapped("com.example.game").isEmpty());
        assertEquals(GameUpdates.FOLLOWS_LATEST, GameVersions.updates());
        assertFalse(GameVersions.unmatched("Shop"));
    }

    /** A hot generation resets the reference, never what the run found of the game's version. */
    @Test
    void aHotGenerationKeepsTheVersionFound() {
        GameVersions.check(V41, V42);

        BotReference.reset();

        assertTrue(GameVersions.unmatched("Shop"));
    }

    /**
     * The author's range holds every version within it: no warning there; a cut within it keeps it, a cut outside
     * resets it to the version cut on.
     */
    @Test
    void aRangeHoldsWithoutWarning() {
        GameVersion range = V41.upTo(43).upToName("1.4.3");
        GameVersion v44 = GameVersion.of("com.example.game", 44, "1.4.4");

        assertEquals("v1.4.1 to v1.4.3", range.shown());
        assertFalse(GameVersions.check(range, V42));
        assertTrue(GameVersions.check(range, v44));
        assertEquals(List.of(range), GameVersions.recorded(List.of(range), V42));
        assertEquals(List.of(v44), GameVersions.recorded(List.of(range), v44));
        assertEquals(V41, V41.upTo(41).upToName("ignored"), "no range: nothing to write");
        assertEquals(V41, V41.upTo(40), "an older end is no range");
    }

    /** The key the map was made on is kept through a new reading, and a reading that names one replaces it. */
    @Test
    void theMapKeepsTheKeyItsGameWasSignedBy() {
        GameVersion signed = V41.signedBy(" AB12 ");
        assertEquals("ab12", signed.signedBy(), "written lowercased, stripped");

        assertEquals(List.of(V42.signedBy("ab12")), GameVersions.recorded(List.of(signed), V42),
                "a reading with no signer keeps the kept one");
        assertEquals(List.of(V42.signedBy("cd34")), GameVersions.recorded(List.of(signed), V42.signedBy("cd34")));
        GameVersion range = V41.upTo(43).signedBy("ab12");
        assertEquals(List.of(range), GameVersions.recorded(List.of(range), V42), "a version in range keeps its entry");
        assertEquals(range, V41.signedBy("ab12").upTo(43), "upTo keeps the signer");
    }

    /**
     * A pinned key stops the run on another key and on a copied file that does not verify; no pin, a file not copied or
     * a key rotated from the pin pass.
     */
    @Test
    void anotherKeyStopsTheRun() {
        GameVersion pinned = V41.signedBy("ab12");
        ApkSigner.Installed other = signed(new ApkSigner.Signer("ff00", List.of()));
        ApkSigner.Installed unverified = new ApkSigner.Installed(true, Optional.empty());

        assertTrue(GameVersions.wrongSigner(pinned, other).orElseThrow().contains("Reinstall it from Google"));
        assertTrue(GameVersions.wrongSigner(pinned, unverified).orElseThrow().contains("doesn't verify"));
        assertTrue(GameVersions.wrongSigner(V41, other).isEmpty(), "no pin");
        assertTrue(GameVersions.wrongSigner(V41, unverified).isEmpty(), "no pin, nothing to hold to");
        assertTrue(GameVersions.wrongSigner(pinned, ApkSigner.Installed.UNREAD).isEmpty(), "the file was not copied");
        assertTrue(GameVersions.wrongSigner(pinned, signed(new ApkSigner.Signer("ab12", List.of()))).isEmpty());
        assertTrue(GameVersions.wrongSigner(pinned, signed(new ApkSigner.Signer("ff00", List.of("ab12"))))
                .isEmpty(), "rotated from the pinned key");
    }

    private static ApkSigner.Installed signed(ApkSigner.Signer signer) {
        return new ApkSigner.Installed(true, Optional.of(signer));
    }

    /**
     * A run met on a game newer than the map's range that said no screen suggests widening it; one that said a screen,
     * or played an older game, does not.
     */
    @Test
    void aCleanRunSuggestsWidening() {
        GameVersions.check(V41, V42);
        assertTrue(GameVersions.ended());
        assertTrue(channel.lines.stream().anyMatch(line -> line.text().equals("The map held on v1.4.2: add it to the"
                + " range, .upTo(42).upToName(\"1.4.2\") on com.example.game's version in Sdk.mappedOn()")),
                channel.lines.toString());

        GameVersions.unmatched("Shop");
        assertFalse(GameVersions.ended(), "a screen did not match: the map did not hold");

        GameVersions.reset();
        GameVersions.check(V42, V41);
        assertFalse(GameVersions.ended(), "an older game is no reason to widen");
    }
}
