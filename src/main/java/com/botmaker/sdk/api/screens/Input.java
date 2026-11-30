// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.function.BooleanSupplier;

/**
 * One way to act on a {@link Screen}, a field of it: a {@link Button} clicked, on a picture or on its
 * words, a {@link Hotkey} pressed, a {@link Strip} of buttons that scrolls or shifts, a {@link Tree} of linked
 * buttons that scrolls in two dimensions, or the bot's own {@link Custom} Java. The traits here are each kind's.
 *
 * <p>Until it is {@link #tried}, {@link #leaving left by}, {@link #never} done or {@link #locked locked} it is
 * untried: Discovery tries every input of a screen before the screen counts as finished. One whose press did not
 * take is {@link #failed}, and holds its screen back too. An input that opened a
 * screen is tried too, and says so by the screen it opened ({@link Setup#from}). An input that is
 * {@link #occasional occasional} never holds a screen back while it is not on it; {@link #when} says when it is
 * there, as a method of the bot or of a plugin ({@code Firestone::eventOn}), and a run asks it before walking there
 * (the user's call, 2026-10-15).
 *
 * <p>Only what changes a walk or Discovery is written here: what an input did beyond that, or what it is for, is
 * not (the user's call, 2026-10-17).
 *
 * <p>A strip's traits are its members' defaults: an occasional strip is one whose members each may be absent (the
 * user's call, 2026-10-16).
 *
 * <p>Each trait is a {@link Link} written after the input's factory, named as its reader is: {@code .leaving()} is
 * read by {@link #isLeaving()}, {@code .locked(…)} by {@link #locked()} (2026-11-01).
 */
public sealed interface Input extends ScreenPart permits Button, TextField, Hotkey, Strip, Tree, Scrolling, Custom {

    /** {@link #pressed()} of {@code input}, null for none: what {@code instanceof Button} asked of a maybe-null input. */
    static Button buttonOf(Input input) {
        return input == null ? null : input.pressed();
    }

    /**
     * The button a walk presses to act on it: a button itself, a text field as its button with the typing kept; null
     * for a key, an area or the bot's own Java, which no click finds.
     */
    default Button pressed() {
        return switch (this) {
            case Button button -> button;
            case TextField field -> field.button();
            default -> null;
        };
    }

    /** What it says besides how it acts: tried, leaving, info, verdict, occasional, locked, when, failed. */
    Traits traits();

    /** This input, saying {@code traits} instead; how it acts stays. */
    Input with(Traits traits);

    /** Whether Discovery tried it and it opened no screen: it changed this one, or nothing visible. */
    default boolean isTried() {
        return traits().isTried();
    }

    /**
     * Whether it goes to a screen mapped already, one it is no way into since that screen is reached otherwise: a
     * Home button deep down. A screen whose every other input opens one is still a menu.
     */
    default boolean isLeaving() {
        return traits().isLeaving();
    }

    /** Whether it only tells: help, rules, a leaderboard. Discovery tries it last, and what it opens after the rest. */
    default boolean isInfo() {
        return traits().isInfo();
    }

    /** Whether a run exploring on its own may press it: free, spending a fact, never, or none said yet. */
    default Verdict verdict() {
        return traits().verdict();
    }

    /** Why it is never done (it spends premium currency or real money); null when it may be. */
    default String never() {
        return verdict() instanceof Verdict.Never(String why) ? why : null;
    }

    /** Whether it costs nothing the bot counts. */
    default boolean isFree() {
        return verdict() instanceof Verdict.Free;
    }

    /** The fact it spends, a method of a {@code @Facts} group ({@code Progress::gems}); null when it spends none. */
    default Params.Of<?, ?> spends() {
        return verdict() instanceof Verdict.Spends(Params.Of<?, ?> fact) ? fact : null;
    }

    /** Whether it shows only at times: a Claim when loot is ready, an event's icon. */
    default boolean isOccasional() {
        return traits().isOccasional();
    }

    /** The picture proving it locked on this account; null when it is not. */
    default ImageTemplate locked() {
        return traits().locked();
    }

    /** When it is there, for an occasional one: a method answering whether it is; null when not known. */
    default BooleanSupplier when() {
        return traits().when();
    }

    /**
     * Why its last press did not take, a run's words: {@code "the page answered HTTP 404"}; null when none did. An
     * input that failed is pressed once more by the next run, and its screen is not done until it takes (2026-11-20).
     */
    default String failed() {
        return traits().failed();
    }

    /** This input, tried, opening no screen: its press took, so a failure said before is gone. */
    @Link
    Input tried();

    /** This input, its last press not taking because {@code why}. */
    @Link
    Input failed(String why);

    /** This input, going to a screen mapped already that it is no way into. */
    @Link
    Input leaving();

    /** This input, only telling. */
    @Link
    Input info();

    /** This input, never done because {@code why}: it spends premium currency or real money. */
    @Link
    Input never(String why);

    /** This input, costing nothing the bot counts: a run exploring on its own may press it. */
    @Link
    Input free();

    /** This input, spending {@code fact}, a method of a {@code @Facts} group: {@code .spends(Progress::gems)}. */
    <G, T> Input spends(Params.Of<G, T> fact);

    /** This input, judged {@code verdict}. */
    Input verdict(Verdict verdict);

    /** This input, showing only at times. */
    @Link
    Input occasional();

    /** This input, proved locked on this account by {@code proof} at its place. */
    @Link
    Input locked(ImageTemplate proof);

    /** This input, occasional, there while {@code condition} answers true: {@code Firestone::eventOn}. */
    Input when(BooleanSupplier condition);

    /** Whether it was tried, or needs no trying: tried, leaving, never done, or locked. One that opens a screen is too. */
    default boolean settled() {
        return isTried() || isLeaving() || never() != null || locked() != null;
    }

    /** What it acts on, in a sentence when it has no field name: {@code campaign_claim}, {@code key Q}. */
    String label();
}
