// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Reader's prompt for each kind of stop it takes. */
class ReaderPromptTest {

    private static final List<String> SCREENS = List.of("HOME", "SHOP");

    /** A goal run's stuck: the Reader adds the frame's presses toward the goal, or leaves it to the user. */
    @Test
    void aStuckStopsPromptAsksForThePressesTowardTheGoal() {
        Stop stuck = new Stop("stuck-1", StopKind.STUCK, "HOME", "HOME", "", List.of(), List.of(), Map.of(), List.of(),
                "nothing is left the run can press itself", 2);

        String prompt = ReaderPrompt.of(stuck, "open the accounts settings", SCREENS);

        assertTrue(prompt.contains("stuck-1"), prompt);
        assertTrue(prompt.contains("open the accounts settings"), prompt);
        assertTrue(prompt.contains("HOME"), prompt);
        assertTrue(prompt.contains("crop_pictures") && prompt.contains("read_map"), prompt);
        assertFalse(prompt.matches("(?s).*\\{(stop|kind|on|why|goal|screens)}.*"),
                "every placeholder filled: " + prompt);
        assertFalse(prompt.equals(ReaderPrompt.of(new Stop("unknown_screen-1", StopKind.UNKNOWN_SCREEN, null, "", "",
                List.of(), List.of(), Map.of(), List.of(), "a screen the map lacks", 2), "open the accounts settings",
                SCREENS)));
    }

    /**
     * A screen the map lacks is marked by an element of the stop's tree whenever it has one, by a picture only when
     * it has none: an app's density change loses a picture (2026-11-27). The bad map and stuck prompts say so too.
     */
    @Test
    void theReaderMarksByAnElementWhenTheStopHasElements() {
        String prompt = ReaderPrompt.of(new Stop("unknown_screen-1", StopKind.UNKNOWN_SCREEN, null, "", "", List.of(),
                List.of("\"Network & internet\" tappable (0,80 540x60)"), Map.of(), List.of(), "a screen the map lacks",
                2), "", SCREENS);

        assertTrue(prompt.contains("`save_element`") && prompt.contains("\"as\":\"marker\""), prompt);
        assertTrue(prompt.indexOf("save_element") < prompt.indexOf("crop_pictures"), "the element first: " + prompt);
        assertTrue(prompt.contains("by a picture only when the stop has no elements"), prompt);
        for (StopKind kind : List.of(StopKind.BAD_MAP, StopKind.STUCK)) {
            String other = ReaderPrompt.of(new Stop(kind.name().toLowerCase() + "-1", kind, "HOME", "HOME", "",
                    List.of(), List.of(), Map.of(), List.of(), "why", 2), "", SCREENS);
            assertTrue(other.contains("save_element"), kind + ": " + other);
        }
    }

    /** A game's screen reads no tree: it is cut in pictures, in the order the map takes them, and no tree is named. */
    @Test
    void aStopWithNoElementsIsDrawnInPictures() {
        String prompt = ReaderPrompt.of(new Stop("unknown_screen-1", StopKind.UNKNOWN_SCREEN, null, "ISLAND.bag", "",
                List.of(), List.of(), Map.of(), List.of(), "a screen the map lacks", 2), "", SCREENS);

        assertFalse(prompt.contains("save_element"), prompt);
        assertFalse(prompt.toLowerCase().matches("(?s).*\\b(tree|elements?)\\b.*"), prompt);
        assertTrue(prompt.indexOf("new_screen") < prompt.indexOf("\"marker\":\"set\""), prompt);
        assertTrue(prompt.indexOf("\"marker\":\"set\"") < prompt.indexOf("\"verdict\":\"free\""), prompt);
        assertTrue(prompt.indexOf("\"verdict\":\"free\"") < prompt.indexOf("rank_presses"), prompt);
        assertTrue(prompt.contains("\"back\":true,\"verdict\":\"free\""),
                "no second worker asked to judge it: " + prompt);
        assertFalse(prompt.matches("(?s).*\\{(stop|kind|on|why|goal|screens)}.*"),
                "every placeholder filled: " + prompt);
    }

    /**
     * One word and one test for a window, whatever opened it: it leaves the screen behind it in view. The Reader marks
     * it as it adds it, and one no press opened gets no way in.
     */
    @Test
    void aWindowOverAScreenIsDrawnAsAnOverlay() {
        for (List<String> elements : List.of(List.<String>of(), List.of("\"Wi-Fi\" tappable (0,80 540x60)"))) {
            String prompt = ReaderPrompt.of(new Stop("s-1", StopKind.UNKNOWN_SCREEN, null, "HOME.gift", "", List.of(),
                    elements, Map.of(), List.of(), "a screen the map lacks", 2), "", SCREENS).replaceAll("\\s+", " ");

            assertTrue(prompt.contains("A window that leaves the screen behind it in view is an overlay"), prompt);
            assertTrue(prompt.contains(elements.isEmpty() ? "`\"overlay\":true`"
                    : "{\"action\":\"set_kind\",\"screen\":\"<NEW_NAME>\",\"as\":\"overlay\"}"), prompt);
        }
    }

    /** The crew's prompts know one kind of window, by one name. */
    @Test
    void noPromptOfTheCrewNamesAnotherKindOfWindow() throws Exception {
        for (String name : List.of(ReaderPrompt.RESOURCE, ReaderPrompt.GAME_RESOURCE, ReaderPrompt.BAD_MAP_RESOURCE,
                ReaderPrompt.STUCK_RESOURCE, ReaderPrompt.VERDICTS_RESOURCE, ReaderPrompt.REVIEW_RESOURCE, EvaluatorPrompt.RESOURCE,
                "evaluator-end.md", MechanicLane.RESOURCE)) {
            try (InputStream in = Objects.requireNonNull(ReaderPrompt.class.getResourceAsStream(name), name)) {
                String prompt = new String(in.readAllBytes(), StandardCharsets.UTF_8).toLowerCase();
                assertFalse(prompt.contains("popup") || prompt.contains("panel"), name);
            }
        }
    }

    /** A session that ends with its stop open has failed: a Reader that gives up says so through the tool. */
    @ParameterizedTest
    @EnumSource(value = StopKind.class, names = {"UNKNOWN_SCREEN", "STUCK", "NO_VERDICT"})
    void aReaderThatGivesUpLeavesItsStopToTheUserThroughTheTool(StopKind kind) {
        for (List<String> elements : List.of(List.<String>of(), List.of("\"Wi-Fi\" tappable (0,80 540x60)"))) {
            String prompt = ReaderPrompt.of(new Stop("s-1", kind, "HOME", "HOME", "", List.of(), elements, Map.of(),
                    List.of(), "why", 2), "", SCREENS);
            assertTrue(prompt.contains("`explore` action `ask`") || prompt.contains("`explore`\n   action `ask`"), prompt);
            assertFalse(prompt.contains("without resuming"), prompt);
        }
    }

    /** Inputs with no verdict are judged against the goal, all of them, in one kind of edit. */
    @Test
    void aNoVerdictStopsPromptAsksToJudgeAgainstTheGoal() {
        String prompt = ReaderPrompt.of(new Stop("no_verdict-1", StopKind.NO_VERDICT, null, "map", "", List.of(),
                List.of(), Map.of(), List.of(), "1 inputs have no verdict: HOME.airplaneMode", 2),
                "map the settings, changing no setting", SCREENS);

        assertTrue(prompt.contains("set_verdict") && prompt.contains("HOME.airplaneMode"), prompt);
        assertTrue(prompt.contains("changing no setting") && prompt.contains("rank_presses"), prompt);
        assertFalse(prompt.matches("(?s).*\\{(stop|kind|on|why|goal|screens)}.*"),
                "every placeholder filled: " + prompt);
    }

    /**
     * The user's word (2026-12-26): the crew may start a fight and claim a free gift, so each prompt that judges or ranks
     * a game's press says so; one that costs something stays never.
     */
    @ParameterizedTest
    @EnumSource(value = StopKind.class, names = {"UNKNOWN_SCREEN", "STUCK", "NO_VERDICT"})
    void aFightAndAFreeGiftAreTheRunsToPress(StopKind kind) {
        String prompt = ReaderPrompt.of(new Stop("s-1", kind, "HOME", "HOME", "", List.of(), List.of(), Map.of(),
                List.of(), "why", 2), "", SCREENS).replaceAll("\\s+", " ");

        assertTrue(prompt.matches(".*starts a fight or claims a free gift.*"), prompt);
        assertFalse(prompt.contains("starts a fight, claims"), prompt);
        assertTrue(prompt.contains("costs something"), prompt);
        assertTrue(kind == StopKind.STUCK || prompt.contains("`safe` for every other `free` one"), prompt);
    }

    /**
     * The user's word (2026-12-26): on a test account, and there alone, a button that shows an item and no price is
     * pressed; one that shows a price, or says it buys, is not.
     */
    @ParameterizedTest
    @EnumSource(value = StopKind.class, names = {"UNKNOWN_SCREEN", "STUCK", "NO_VERDICT"})
    void anItemWithNoPriceIsTheRunsToPressOnATestAccountOnly(StopKind kind) {
        Stop stop = new Stop("s-1", kind, "HOME", "HOME", "", List.of(), List.of(), Map.of(), List.of(), "why", 2);

        String own = ReaderPrompt.of(stop, "", SCREENS);
        String test = ReaderPrompt.of(stop, "", true, SCREENS, "").replaceAll("\\s+", " ");

        assertFalse(own.contains("test account"), own);
        assertFalse(own.contains("{items}") || test.contains("{items}"), test);
        assertTrue(test.contains("The account in play is a test account"), test);
        assertTrue(test.contains("a button that opens or shows an item, with no price, is `never:"
                + ScreenGraph.TEST_ACCOUNT_ONLY + "`, word for word, ranked `safe`"), test);
        assertTrue(test.contains("shows a price, or whose words say it buys, spends or pays, is `never` with its own"),
                test);
    }

    /** Benchmark last-3-lookalikes-4: the item's mark went to its window's Confirm, which took the item. */
    @ParameterizedTest
    @EnumSource(value = StopKind.class, names = {"UNKNOWN_SCREEN", "STUCK", "NO_VERDICT"})
    void aButtonThatConfirmsOnAnItemsWindowStaysNeverOnATestAccount(StopKind kind) {
        Stop stop = new Stop("s-1", kind, "HOME", "HOME", "", List.of(), List.of(), Map.of(), List.of(), "why", 2);

        String test = ReaderPrompt.of(stop, "", true, SCREENS, "").replaceAll("\\s+", " ");

        assertTrue(test.contains("on an item's own window (Confirm, OK, Yes, Get, Accept or Buy, in words or as a tick)"
                + " is no such button: it is `never` with its own reason, ranked `risky`, unless the screen says it is"
                + " free."), test);
    }

    /**
     * Benchmark ten-5-lists-4: the rows of a list were left out unsaid, and the screens behind them with them. Rows of
     * one kind are cut once, rows that open screens of their own each, never every row of a long list.
     */
    @Test
    void aListsRowsAreCutAsTheScreensTheyOpen() {
        String prompt = said(StopKind.UNKNOWN_SCREEN, false);

        assertFalse(prompt.contains("cut none"), prompt);
        assertTrue(prompt.contains("Rows of one kind (players, items, days) open one screen between them: cut one"),
                prompt);
        assertTrue(prompt.contains("may each open a screen of their own"), prompt);
        assertTrue(prompt.contains("of more than six, the six likeliest"), prompt);
        assertTrue(prompt.contains("`note_list`, stop `s-1`"), prompt);
        assertTrue(prompt.contains("Never note a list of rows of one kind"), prompt);
    }

    /**
     * Benchmark ten-4-moving: a shop's door was never opened, its words saying it buys. With no price it is a door; one
     * that shows a price or confirms, or that is in doubt, stays never, on a test account too.
     */
    @ParameterizedTest
    @EnumSource(value = StopKind.class, names = {"UNKNOWN_SCREEN", "STUCK", "NO_VERDICT"})
    void aShopsDoorIsNoPurchase(StopKind kind) {
        for (boolean testAccount : List.of(false, true)) {
            String prompt = said(kind, testAccount);

            assertFalse(prompt.contains("{door}"), prompt);
            assertTrue(prompt.contains("shows no price and opens a page is a shop's door, not a purchase"), prompt);
            assertTrue(prompt.contains("(Buy, Buy now, Confirm purchase), shows a price, stands by an item or "
                    + "an amount, or confirms is no door"), prompt);
            assertTrue(prompt.contains("in doubt it is no door"), prompt);
        }
    }

    /** What a Reader is told of a stop of {@code kind} on a game, on one line. */
    private static String said(StopKind kind, boolean testAccount) {
        return ReaderPrompt.of(new Stop("s-1", kind, "HOME", "HOME", "", List.of(), List.of(), Map.of(), List.of(),
                "why", 2), "", testAccount, SCREENS, "").replaceAll("\\s+", " ");
    }

    /** A whole map's text was cut to a preview the Reader could not read on from (2026-11-25): it reads one screen. */
    @ParameterizedTest
    @EnumSource(value = StopKind.class, names = {"UNKNOWN_SCREEN", "STUCK", "NO_VERDICT", "BAD_MAP"})
    void aReaderReadsOneScreenOfTheMapByItsName(StopKind kind) {
        for (List<String> elements : List.of(List.<String>of(), List.of("\"Wi-Fi\" tappable (0,80 540x60)"))) {
            String prompt = ReaderPrompt.of(new Stop("s-1", kind, "HOME", "HOME", "", List.of(), elements, Map.of(),
                    List.of(), "why", 2), "", SCREENS);

            assertTrue(prompt.contains("HOME, SHOP"), prompt);
            assertTrue(prompt.matches("(?s).*`read_map`,? (with (that )?)?`screen`.*"), prompt);
        }
    }

    /** The bot's notes reach the Reader whole, with what they forbid put above the prompt's own verdicts; none adds nothing. */
    @Test
    void theBotsNotesHoldOverThePromptsVerdicts() {
        Stop stop = new Stop("unknown_screen-1", StopKind.UNKNOWN_SCREEN, null, "", "", List.of(), List.of(), Map.of(),
                List.of(), "a screen the map lacks", 2);

        String noted = ReaderPrompt.of(stop, "", false, SCREENS, "NEVER PRESS without the user's word: Merge {goal}.");

        assertTrue(noted.endsWith("NEVER PRESS without the user's word: Merge {goal}.\n"), noted);
        assertTrue(noted.contains("is `never:<why>`, never `free`"), noted);
        assertEquals(ReaderPrompt.of(stop, "", SCREENS), ReaderPrompt.of(stop, "", false, SCREENS, " "));
    }
}
