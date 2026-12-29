// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.PressTag;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.StopRole;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Reader's half of the explore tool (plan 2026-11-24-explore-agents, phase 5): look, rank_presses, its prompt. */
class ReaderToolsTest {

    @TempDir
    Path folder;

    private Journal journal(String goal) {
        Journal journal = new Journal(folder.resolve("run"));
        journal.append(new ExploreEvent.Began(false, goal, 1));
        return journal;
    }

    private static Stop stop(String id, String screen, String frame) {
        return new Stop(id, StopKind.UNKNOWN_SCREEN, screen, "", frame, List.of(), List.of(), Map.of(), List.of(),
                "a screen the map lacks", 2);
    }

    private static String text(AgentReply reply) {
        return reply.parts().stream().filter(p -> p.kind() == AgentReply.Kind.TEXT).map(AgentReply.Part::text)
                .collect(Collectors.joining("\n"));
    }

    private static List<ExploreEvent.Ranked> ranks(Journal journal) {
        return journal.events().stream().filter(ExploreEvent.Ranked.class::isInstance)
                .map(ExploreEvent.Ranked.class::cast).toList();
    }

    @Test
    void rankPressesWritesOneRankPerPressWithItsTag() {
        Journal journal = journal("sign in to Google");
        journal.append(new ExploreEvent.Stopped(stop("unknown_screen-1", "SETTINGS", ""), false, 2));

        AgentReply reply = ExploreTools.handle(new ExploreTools.RankPresses("unknown_screen-1", "IGNORED", List.of(
                new ExploreTools.Rank("Passwords & accounts", 10, "safe"),
                new ExploreTools.Rank("Google", 8, "safe"),
                new ExploreTools.Rank("Reset options", 0, "destructive"))), journal);

        assertTrue(!reply.isRefused(), text(reply));
        List<ExploreEvent.Ranked> ranks = ranks(journal);
        assertEquals(List.of("Passwords & accounts", "Google", "Reset options"),
                ranks.stream().map(ExploreEvent.Ranked::press).toList());
        assertTrue(ranks.stream().allMatch(r -> r.screen().equals("SETTINGS")));
        assertEquals(List.of(10, 8, 0), ranks.stream().map(ExploreEvent.Ranked::rank).toList());
        assertEquals(List.of(PressTag.SAFE, PressTag.SAFE, PressTag.DESTRUCTIVE),
                ranks.stream().map(ExploreEvent.Ranked::tag).toList());
    }

    @Test
    void aPressNotSaidWholeWritesNoRankAtAll() {
        Journal journal = journal("");
        journal.append(new ExploreEvent.Stopped(stop("unknown_screen-1", "SETTINGS", ""), false, 2));

        AgentReply reply = ExploreTools.handle(new ExploreTools.RankPresses("unknown_screen-1", null, List.of(
                new ExploreTools.Rank("Google", 8, "safe"),
                new ExploreTools.Rank("Ads", 3, "maybe"),
                new ExploreTools.Rank("Shop", 3, "left"),
                new ExploreTools.Rank("Wi-Fi", 11, "safe"))), journal);

        assertTrue(reply.isRefused());
        assertTrue(text(reply).contains("Ads: tag safe, door, risky or destructive"), text(reply));
        assertTrue(text(reply).contains("Shop: tag safe"), "only the run leaves a press to the person");
        assertTrue(text(reply).contains("Wi-Fi: rank 0 to 10"), text(reply));
        assertTrue(ranks(journal).isEmpty());
    }

    @Test
    void aStopOnAScreenTheMapLacksIsNamedBeforeItsPressesAreRanked() {
        Journal journal = journal("");
        journal.append(new ExploreEvent.Stopped(stop("unknown_screen-1", null, ""), false, 2));

        AgentReply reply = ExploreTools.handle(new ExploreTools.RankPresses("unknown_screen-1", null,
                List.of(new ExploreTools.Rank("Google", 8, "safe"))), journal);

        assertTrue(reply.isRefused());
        assertTrue(text(reply).contains("name it with apply_edit first"), text(reply));
        assertTrue(ranks(journal).isEmpty());

        // Named since: its presses are ranked on the name the Reader gave it.
        AgentReply named = ExploreTools.handle(new ExploreTools.RankPresses("unknown_screen-1", " SETTINGS ",
                List.of(new ExploreTools.Rank("Google", 8, "safe"))), journal);
        assertTrue(!named.isRefused(), text(named));
        assertEquals(List.of("SETTINGS"), ranks(journal).stream().map(ExploreEvent.Ranked::screen).toList());
    }

    @Test
    void lookGivesTheStopTheGoalAndItsFrame() throws Exception {
        Path frame = folder.resolve("frame.png");
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", frame.toFile());
        Journal journal = journal("sign in to Google");
        journal.append(new ExploreEvent.Stopped(stop("unknown_screen-1", "SETTINGS", frame.toString()), false, 2));

        AgentReply reply = ExploreTools.handle(new ExploreTools.Look("unknown_screen-1"), journal);

        String said = text(reply);
        assertTrue(said.startsWith("Goal: sign in to Google.\nunknown_screen-1: "), said);
        assertTrue(reply.parts().stream().anyMatch(p -> p.kind() == AgentReply.Kind.IMAGE), "the frame is shown");
        assertTrue(ExploreTools.handle(new ExploreTools.Look("nope-9"), journal).isRefused());
    }

    /** The writer cuts in the saved frame's pixels: a frame shown shrunk says by how much. */
    @Test
    void aFrameShownShrunkSaysHowToTurnItsPixelsBack() throws Exception {
        Path frame = folder.resolve("tall.png");
        ImageIO.write(new BufferedImage(1080, 1920, BufferedImage.TYPE_INT_RGB), "png", frame.toFile());
        Journal journal = journal("");
        journal.append(new ExploreEvent.Stopped(stop("unknown_screen-1", "SETTINGS", frame.toString()), false, 2));

        String said = text(ExploreTools.handle(new ExploreTools.Look("unknown_screen-1"), journal));

        assertTrue(said.contains("The frame is 1080×1920, shown shrunk to 432×768: multiply what you see by 2.5000"),
                said);
    }

    @Test
    void theRunSaysItsGoalInTheJournal() {
        assertEquals("sign in to Google", JournalView.of(journal("sign in to Google")).goal());
        Journal before = new Journal(folder.resolve("old"));
        before.append(new ExploreEvent.Began(false, 1));
        assertEquals("", JournalView.of(before).goal(), "an older line, with no goal, reads as none");
    }

    @Test
    void theReaderIsAskedAboutItsStopTowardTheGoal() {
        String prompt = WorkerRunner.prompt(WorkerRole.READER, stop("unknown_screen-1", "SETTINGS", ""),
                "sign in to Google", false, List.of(), "");

        assertTrue(prompt.contains("stop unknown_screen-1 (" + StopKind.UNKNOWN_SCREEN.displayName() + " on SETTINGS)"),
                prompt);
        assertTrue(prompt.contains("The run's goal: sign in to Google."), prompt);
        assertTrue(prompt.contains("rank_presses") && prompt.contains("apply_edit") && prompt.contains("resume"));
        assertTrue(!Pattern.compile("\\{[a-z]+}").matcher(prompt).find(), "every slot is filled: " + prompt);
        assertTrue(WorkerRunner.prompt(WorkerRole.READER, stop("s-1", null, ""), "", false, List.of(), "")
                .contains("none given; map what the screen is"));
    }

    @Test
    void aWrongMapAsksTheReaderToRedrawItsMarksAndResumeNothing() {
        Stop flagged = new Stop("bad_map-1", StopKind.BAD_MAP, "HOME", "HOME", "frames/7.png", List.of(), List.of(),
                Map.of(), List.of(), "PRIVATE_DNS shows on a sub-page", 3);

        String prompt = WorkerRunner.prompt(WorkerRole.READER, flagged, "sign in to Google", false, List.of(), "");

        assertTrue(prompt.contains("wrong about the screen HOME (stop bad_map-1): PRIVATE_DNS shows on a sub-page"),
                prompt);
        assertTrue(prompt.contains("remove_marker") && prompt.contains("Never rename or delete a screen"), prompt);
        assertTrue(prompt.contains("never\ncall `explore` action `resume`"), prompt);
        assertTrue(!Pattern.compile("\\{[a-z]+}").matcher(prompt).find(), "every slot is filled: " + prompt);
    }

    @Test
    void onlyARunGivenAGoalGetsTheCrew() {
        AgentClient signedIn = new AgentClient() {
            @Override
            public String id() {
                return "fake";
            }

            @Override
            public boolean available() {
                return true;
            }

            @Override
            public List<String> command(String prompt, WorkerRole role, Path mcpConfig, List<String> others) {
                return List.of("true");
            }
        };

        assertEquals(Coordinator.Crew.SETTLER_ONLY,
                CoordinatorHost.crewFor(JournalView.of(journal("")), signedIn, null));
        Journal aimed = new Journal(folder.resolve("aimed"));
        aimed.append(new ExploreEvent.Began(false, "sign in to Google", 1));
        Coordinator.Crew crew = CoordinatorHost.crewFor(JournalView.of(aimed), signedIn, null);
        assertTrue(crew.present().containsAll(Set.of(StopRole.SETTLER, StopRole.CARTOGRAPHER)), crew.toString());
    }

    /** A press that arrived elsewhere stops on the screen it left: the Reader ranks the one it drew off the frame. */
    @Test
    void aRankNamesAnotherScreenOfTheMapThanTheStops() {
        Journal journal = journal("");
        journal.append(new ExploreEvent.Stopped(stop("wrong_arrival-1", "HOME", ""), false, 2));
        ScreenGraph map = ScreenGraph.of(Map.of("HOME", MapFixtures.screen(Setup.named("Home"),
                MapFixtures.click("play").free()), "SHOP", MapFixtures.screen(Setup.named("Shop"),
                MapFixtures.click("deals").free())));

        AgentReply elsewhere = ExploreTools.rank(journal, "wrong_arrival-1", "Shop",
                List.of(new ExploreTools.Rank("deals", 9, "safe")), map);
        AgentReply own = ExploreTools.rank(journal, "wrong_arrival-1", null,
                List.of(new ExploreTools.Rank("play", 9, "safe")), map);

        assertFalse(elsewhere.isRefused(), elsewhere.parts().getFirst().text());
        assertFalse(own.isRefused(), own.parts().getFirst().text());
        assertEquals(List.of("SHOP", "HOME"), journal.events().stream().filter(ExploreEvent.Ranked.class::isInstance)
                .map(e -> ((ExploreEvent.Ranked) e).screen()).toList());
    }

    /** A name the map's screen does not hold would rank nothing: refused, with the names it has. */
    @Test
    void aRankOfAnUnknownNameIsRefusedWithTheRealOnes() {
        Journal journal = journal("");
        journal.append(new ExploreEvent.Stopped(stop("unknown_screen-1", null, ""), false, 2));
        ScreenGraph map = ScreenGraph.of(Map.of("SETTINGS", MapFixtures.screen(Setup.named("Settings"),
                MapFixtures.click("about_row").free(), MapFixtures.click("sound").free())));

        AgentReply refused = ExploreTools.rank(journal, "unknown_screen-1", "Settings",
                List.of(new ExploreTools.Rank("about_row", 9, "safe"), new ExploreTools.Rank("music", 3, "safe")), map);
        AgentReply noScreen = ExploreTools.rank(journal, "unknown_screen-1", "Shop",
                List.of(new ExploreTools.Rank("sound", 9, "safe")), map);

        assertTrue(refused.isRefused());
        String said = refused.parts().getFirst().text();
        assertTrue(said.contains("no input music") && said.contains("about_row, sound"), said);
        assertTrue(noScreen.isRefused());
        assertTrue(journal.events().stream().noneMatch(ExploreEvent.Ranked.class::isInstance));
        assertFalse(ExploreTools.rank(journal, "unknown_screen-1", "Settings",
                List.of(new ExploreTools.Rank("aboutRow", 9, "safe")), map).isRefused(), "spelling set aside");
        assertEquals("SETTINGS", journal.events().stream().filter(ExploreEvent.Ranked.class::isInstance)
                .map(e -> ((ExploreEvent.Ranked) e).screen()).findFirst().orElseThrow());
    }

    /** Benchmark last-3-lookalikes-4: ranked by its picture's name, pressed by its field, about_me stayed listed. */
    @Test
    void aPressRankedByAnotherSpellingLeavesTheListOnceMade() {
        Journal journal = journal("map every screen");
        journal.append(new ExploreEvent.Stopped(stop("unknown_screen-1", null, ""), false, 2));
        ScreenGraph map = ScreenGraph.of(Map.of("TOWN", MapFixtures.screen(Setup.named("Town"),
                MapFixtures.click("aboutMe").free(), MapFixtures.click("signOut").free())));

        assertFalse(ExploreTools.rank(journal, "unknown_screen-1", "Town", List.of(
                new ExploreTools.Rank("about_me", 7, "safe"), new ExploreTools.Rank("sign_out", 6, "safe")), map)
                .isRefused());
        assertEquals(List.of("aboutMe", "signOut"), ranks(journal).stream().map(ExploreEvent.Ranked::press).toList());
        assertEquals(PressTag.DESTRUCTIVE, ranks(journal).getLast().tag(), "a denied label stays denied by its field");
        journal.append(new ExploreEvent.Tried("TOWN", "aboutMe", ExploreLoop.Mode.BEST, null, 3));

        assertEquals(List.of("signOut"), JournalView.of(journal).openRanks().stream()
                .map(ExploreEvent.Ranked::press).toList());
    }

    /** As above: what the run leaves to the user was listed as its next presses, which read as a fault. */
    @Test
    void progressTellsWhatTheRunMayPressFromWhatWaitsOnTheUser() {
        Journal journal = new Journal(folder.resolve("run"));
        journal.append(new ExploreEvent.Began(false, "map every screen", true, 1));
        journal.append(new ExploreEvent.Ranked("TOWN", "smith", 8, PressTag.SAFE, 2));
        journal.append(new ExploreEvent.Ranked("TOWN", "tower", 2, PressTag.RISKY, 2));
        journal.append(new ExploreEvent.Ranked("SHOP", "buyNow", 9, PressTag.SAFE, 2));

        String said = text(ExploreTools.progress(journal));

        String next = said.substring(said.indexOf("May press next"), said.indexOf("Left to the user"));
        String left = said.substring(said.indexOf("Left to the user"), said.indexOf("Findings:"));
        assertTrue(next.contains("TOWN › smith") && !next.contains("tower") && !next.contains("buyNow"), said);
        assertTrue(left.contains("TOWN › tower") && left.contains("SHOP › buyNow"), said);
        assertTrue(next.contains("never: " + ScreenGraph.TEST_ACCOUNT_ONLY), "why the map's never is pressed: " + said);
        assertTrue(next.contains("but not a button whose words confirm, accept or take"), said);
        Journal own = new Journal(folder.resolve("own"));
        own.append(new ExploreEvent.Began(false, "map every screen", 1));
        assertFalse(text(ExploreTools.progress(own)).contains(ScreenGraph.TEST_ACCOUNT_ONLY));
    }

    private static ExploreTools.NoteList list(String screen, Integer height) {
        return new ExploreTools.NoteList("unknown_screen-1", screen, 10, 200, 300, height, null);
    }

    @Test
    void aListIsNotedOnItsScreenWithItsBoxWhole() {
        Journal journal = journal("");
        journal.append(new ExploreEvent.Stopped(stop("unknown_screen-1", null, ""), false, 2));
        ScreenGraph map = ScreenGraph.of(Map.of("ERRANDS", MapFixtures.screen(Setup.named("Errands"),
                MapFixtures.click("mill").free())));

        assertTrue(ExploreTools.noteList(journal, list("Errands", null), map).isRefused(), "no height");
        assertTrue(ExploreTools.noteList(journal, list("Shop", 400), map).isRefused(), "no such screen");
        assertTrue(ExploreTools.noteList(journal, list(null, 400), map).isRefused(), "no screen named");
        assertTrue(journal.events().stream().noneMatch(ExploreEvent.ListNoted.class::isInstance));

        AgentReply noted = ExploreTools.noteList(journal, list("Errands", 400), map);

        assertFalse(noted.isRefused(), text(noted));
        ExploreEvent.ListNoted event = journal.events().stream().filter(ExploreEvent.ListNoted.class::isInstance)
                .map(ExploreEvent.ListNoted.class::cast).findFirst().orElseThrow();
        assertEquals("ERRANDS", event.screen());
        assertEquals(new Rect(10, 200, 300, 400), event.box());
        assertFalse(event.across());
    }
}
