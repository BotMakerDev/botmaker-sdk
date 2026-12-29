// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.internal.explore.PressTag;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;

/**
 * The one prompt a Reader session is started with (spec 2026-11-24-explore-agents-design § The crew): the stop and the
 * run's goal in, its answer written through the explore tool's {@code look}, {@code apply_edit}, {@code rank_presses}
 * and {@code resume}. The text is the resource {@value #RESOURCE}, or {@value #GAME_RESOURCE} for a stop whose screen
 * read no tree (a game drawn on one view), which is cut in pictures and names no tree; a wrong map the Evaluator found
 * ({@link StopKind#BAD_MAP}) is {@value #BAD_MAP_RESOURCE}, which redraws a screen's marks and resumes nothing; a run
 * given a goal stuck with nothing to press ({@link StopKind#STUCK}) is {@value #STUCK_RESOURCE}, which adds the
 * frame's presses toward the goal; inputs with no verdict ({@link StopKind#NO_VERDICT}) are
 * {@value #VERDICTS_RESOURCE}, which judges each against the goal and ranks them; a known screen not all cut
 * ({@link StopKind#NOT_ALL_CUT}) is {@value #REVIEW_RESOURCE}, which adds what the map lacks of it.
 */
final class ReaderPrompt {

    static final String RESOURCE = "reader-prompt.md";
    static final String GAME_RESOURCE = "reader-game-prompt.md";
    static final String BAD_MAP_RESOURCE = "reader-bad-map-prompt.md";
    static final String STUCK_RESOURCE = "reader-stuck-prompt.md";
    static final String VERDICTS_RESOURCE = "reader-verdicts-prompt.md";
    static final String REVIEW_RESOURCE = "reader-review-prompt.md";

    /**
     * The user's word (2026-12-26), said on a test account alone; elsewhere an item is left to the user, as before. That
     * word is on the item's button, not on the Confirm of its window, which stays never ({@link ScreenGraph#verdict}).
     */
    private static final String ITEMS = """
            \nThe account in play is a test account, so in a game, unless the goal forbids it, a button that opens
            or shows an item, with no price, is `never:%s`, word for word,
            ranked `safe`, unsure or not what it does: this run presses it, and a run on any other account does not.
            Never write `free` for it.
            A button that confirms, accepts or takes something on an item's own window (Confirm, OK, Yes, Get, Accept or
            Buy, in words or as a tick) is no such button: it is `never` with its own reason, ranked `risky`, unless the
            screen says it is free.
            A button that shows a price, or whose words say it buys, spends or pays, is `never` with its own reason,
            ranked `destructive`; a shop's door is not one.
            """.formatted(ScreenGraph.TEST_ACCOUNT_ONLY);

    /** What tells a shop's door from a purchase, in any game; the run checks it again ({@link PressTag#DOOR}). */
    private static final String DOOR = """
            A button whose words join buying to another thing done in a shop (Buy or trade), that shows no price and
            opens a page is a shop's door, not a purchase: it is `free`, tagged `door`, its field named by those words
            (buyOrTrade). One that says anything else of buying (Buy, Buy now, Confirm purchase), shows a price, stands
            by an item or an amount, or confirms is no door, nor is one on a window over another screen. When in doubt
            it is no door.""";

    private static final String TEXT = read(RESOURCE);
    private static final String GAME_TEXT = read(GAME_RESOURCE);
    private static final String BAD_MAP_TEXT = read(BAD_MAP_RESOURCE);
    private static final String STUCK_TEXT = read(STUCK_RESOURCE);
    private static final String VERDICTS_TEXT = read(VERDICTS_RESOURCE);
    private static final String REVIEW_TEXT = read(REVIEW_RESOURCE);

    /** What stands before the bot's notes. */
    private static final String NOTES = "What the bot's notes say of this game. They change no step above but one: a "
            + "button they say is not to be pressed, or only with the user's word, is `never:<why>`, never `free`, and "
            + "is ranked `destructive`, a fight or a free gift too:\n";

    private ReaderPrompt() {}

    /** As {@link #of(Stop, String, boolean, Collection, String)}, on an account not said to be a test one, with no notes. */
    static String of(Stop stop, String goal, Collection<String> screens) {
        return of(stop, goal, false, screens, "");
    }

    /**
     * The prompt for {@code stop} of a run exploring toward {@code goal} (blank: none), on a {@code testAccount} or
     * not, whose map holds {@code screens}: their names alone, so that a Reader reads one of them at a time and never
     * the whole map. {@code notes} are what the bot's maker wrote of the game (blank: nothing), whose prohibitions
     * hold over the prompt's own rules.
     */
    static String of(Stop stop, String goal, boolean testAccount, Collection<String> screens, String notes) {
        boolean badMap = stop.kind() == StopKind.BAD_MAP;
        String on = stop.screen() == null || stop.screen().isBlank() ? "" : stop.screen();
        String text = switch (stop.kind()) {
            case BAD_MAP -> BAD_MAP_TEXT;
            case STUCK -> STUCK_TEXT;
            case NO_VERDICT -> VERDICTS_TEXT;
            case NOT_ALL_CUT -> REVIEW_TEXT;
            default -> stop.elements().isEmpty() ? GAME_TEXT : TEXT;
        };
        String asked = text.replace("{stop}", stop.id())
                .replace("{kind}", stop.kind().displayName())
                .replace("{on}", badMap ? on : on.isEmpty() ? " on a screen the map lacks" : " on " + on)
                .replace("{screens}", names(screens))
                .replace("{door}", DOOR)
                .replace("{items}", testAccount ? ITEMS : "")
                .replace("{why}", stop.missing())
                .replace("{goal}", goal == null || goal.isBlank() ? "none given; map what the screen is" : goal);
        return notes == null || notes.isBlank() ? asked : asked.stripTrailing() + "\n\n" + NOTES + notes.strip() + "\n";
    }

    /** {@code screens} as a prompt lists them. */
    static String names(Collection<String> screens) {
        return screens.isEmpty() ? "none yet" : String.join(", ", screens);
    }

    private static String read(String resource) {
        try (InputStream in = ReaderPrompt.class.getResourceAsStream(resource)) {
            if (in == null) throw new IOException(resource + " is not in the SDK's jar");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }
}
