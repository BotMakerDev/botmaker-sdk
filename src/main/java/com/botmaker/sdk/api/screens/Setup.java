// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.meta.Migrate;
import com.botmaker.plugin.api.value.Link;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.signin.Refusal;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Everything about a {@link Screen} but its inputs, as its {@link Screen#setup} returns it: its {@link #markers},
 * the {@link #from way in} that made it known, any {@link #alsoFrom other way}, its {@link #back way out}, its
 * {@link #variants looks}, and what automating it taught: its {@link #notes}, how far it got ({@link #reached}) and
 * what it still {@link #owes}.
 *
 * <pre>{@code
 * return Setup.named("Campaign").markers(List.of(Pictures.CAMPAIGN_TITLE)).from(HOME.campaign)
 *         .back(CAMPAIGN.close).notes("Loot fills over 8 h; Claim takes it.").reached(Reached.SURVEYED);
 * }</pre>
 *
 * <p>The game shows a screen when every one of its {@link #markers} shows and none of its {@link #absent} pictures
 * does. One picture is enough when only this screen shows it; a screen that shares its title or its frame with
 * another (a window's tabs, a dialog of one style) is told by a set, or by a button that is missing (the user's call,
 * 2026-10-16). Words it shows tell it too ({@link #texts}), read only once its pictures say it may be this screen:
 * reading text costs many times a picture's look (2026-10-22).
 *
 * <p>The screens are a graph, and its tree is the {@code from} of each: a screen names the input it is reached
 * through, never the screens it leads to. A {@link #popup} opens on its own (a reward, a level up) and is in no tree:
 * it has markers and a way out only. The {@link #start start screen} is the one the game opens on, its loading
 * screen: it has no way in, and the screen after it follows {@link #after on its own} (the user's call, 2026-10-18).
 * So does the screen after a transition, Battle {@code .after(ENTERING_BATTLE)}: a splash, a loading screen between
 * two others, each a screen of its own that the next follows, given its {@link #loads} to show.
 *
 * <p>A {@link #panelOf panel} is a screen shown inside another, over part of it, opened by one of its inputs:
 * {@code Setup.named("Upgrade").panelOf(HOME).from(HOME.upgrade)}. It walks as any screen opened from Home does; the
 * mark says, in the code and on 🗺 Screens, which screen it is in (the user's call, 2026-10-18).
 *
 * <p>A {@link #tab tab} is a screen shown inside the screen its tab button is on, told by that button in its
 * {@link State#SELECTED} look: {@code Setup.named("Gear").from(HERO.gearTab).tab()}, with {@code Look.of(GEAR_TAB_ON,
 * State.SELECTED)} on the button. It needs no marker of its own, and the screen's other inputs and its way out work
 * from it, so a walk presses a sibling tab directly (2026-10-22).
 *
 * <p>Discovery fills it in (the assistant's try_input, or ▶ Try in 🗺 Screens); a run walks it to reach a screen.
 * The notes live here, with the screen, rather than in a file of their own (the user's call, 2026-10-15): a rename or
 * a delete takes them along. So does where its card was moved to on 🗺 Screens' map ({@link #at}), which a run never
 * reads.
 *
 * @param name     the name the game shows for it, in plain words
 * @param markers  pictures that all show while the game shows this screen; empty until one is cut
 * @param absent   pictures none of which shows while the game shows this screen
 * @param texts    words that all show while the game shows this screen, each read in its area: what tells apart
 *                 screens whose pictures are alike, or one with no picture of its own (2026-10-22)
 * @param elements the app's elements that all show in the screen's tree while it shows this screen (2026-10-31)
 * @param from    the way in that made it known, through an input of another screen ({@code .from(HOME.market)},
 *                 then {@code .fromPick}, {@code .fromLooks} or {@code .fromWhen} when it needs them), or on its own
 *                 after another ({@code .after(LOADING)}); null for the first screen and for a popup
 * @param alsoFrom other ways in
 * @param back     the way out to where it was opened from, usually one of its own inputs; null for the default: the
 *                 game's usual close button (a walk presses no key)
 * @param variants its looks, each with its own markers: the event screen dressed for an event
 * @param isPopup  whether it opens on its own rather than from an input
 * @param isStart  whether the game opens on it: its loading screen, with no way in
 * @param loads    how long the screen that follows it on its own may take to show, for a start screen or a
 *                 transition; null for {@link #LOADS}
 * @param panelOf  the screen it is a panel of, shown inside it; null for a screen of its own
 * @param notes    what automating it taught, in plain lines; null for none
 * @param reached  how far automating it got; null while it is not surveyed
 * @param owes     what is still to cut or find on it, one thing each: {@code marker — every icon here animates}
 * @param at       the top-left corner of its card on 🗺 Screens' map, in the map's own units; null for wherever the
 *                 map's layout puts it
 * @param isTab    whether it is a {@link #tab tab} of the screen its way in is on, told by that button picked
 * @param takes    how long it takes to show once its way in is done, as ▶ Try measured it; null while not measured
 * @param shot     its picture of the whole screen for 🗺 Screens, a path in the bot's resources
 *                 ({@code "screens/HOME.png"}); null while it has none. Named here rather than by the screen's
 *                 constant, so a rename, by any tool, leaves the file where it is (the user's call, 2026-10-22)
 * @param needsYou where the user acts on a screen only they answer, a run telling its status waiting on them until
 *                 another screen shows ({@link #needsYou(NeedsYou)}); null for a screen the bot answers itself
 * @param says     the sentence a run shows its user while it waits here ({@link #says(String)}); null for BotMaker's own ({@link #waitWords})
 * @param refuses  why reaching this screen ends the run short of its goal ({@link #refuses(Refusal)}); null for none
 * @param route    a website's page: the path pattern it is at, {@code "/case-studies/{slug}"}; null for a screen of
 *                 no website (2026-11-18, spec {@code 2026-11-18-web-discovery-design.md})
 * @param examples paths its route was seen at, at most {@value #EXAMPLES}; a walk opens the first to reach it
 * @param isAllCut whether every input it shows is in the map ({@link #allCut()}): the opposite of {@code owes}; a
 *                 screen is done only once it is (2026-11-20, spec {@code 2026-11-20-explore-screen-done-design.md})
 * @param shows    the element a {@code needsYou} screen shows its user, cut off the frame as the status's picture and
 *                 read as its caption ({@link #shows}); null for none
 */
public record Setup(String name, List<ImageTemplate> markers, List<ImageTemplate> absent, List<Caption> texts,
                    List<Element> elements, Way from, List<Way> alsoFrom, Input back, List<ScreenVariant> variants,
                    boolean isPopup, boolean isStart, Duration loads, Screen panelOf, String notes, Reached reached,
                    List<String> owes, Point at, boolean isTab, Duration takes, String shot, NeedsYou needsYou,
                    String says, Refusal refuses, String route, List<String> examples, boolean isAllCut, Element shows) {

    /** How many of its route's pages a screen keeps ({@link #examples}). */
    public static final int EXAMPLES = 3;

    /**
     * How long a start screen or a transition is given to load the screen after it, unless it says: past it, the game
     * is stuck.
     */
    public static final Duration LOADS = Duration.ofSeconds(60);

    /** Why the old markers have no rule: a rule cannot add a field to the screen's class (2026-11-02). */
    private static final String MOVED = "markers are parts: a Mark field, or an input's .marking()/.absent(); "
            + "Studio moves them when it saves a screen, or all at once with edit_map move_markers";

    public Setup {
        markers = markers == null ? List.of() : List.copyOf(markers);
        absent = absent == null ? List.of() : List.copyOf(absent);
        texts = texts == null ? List.of() : List.copyOf(texts);
        elements = elements == null ? List.of() : List.copyOf(elements);
        alsoFrom = alsoFrom == null ? List.of() : List.copyOf(alsoFrom);
        variants = variants == null ? List.of() : List.copyOf(variants);
        notes = notes == null || notes.isBlank() ? null : notes;
        owes = owes == null ? List.of() : List.copyOf(owes);
        shot = shot == null || shot.isBlank() ? null : shot;
        route = route == null || route.isBlank() ? null : route.strip();
        says = says == null || says.isBlank() ? null : says.strip();
        examples = examples == null ? List.of() : List.copyOf(examples.subList(0, Math.min(EXAMPLES, examples.size())));
    }

    /** A screen of a game or an app: no route nor example page, which only a website's screen has. */
    public Setup(String name, List<ImageTemplate> markers, List<ImageTemplate> absent, List<Caption> texts,
                 List<Element> elements, Way from, List<Way> alsoFrom, Input back, List<ScreenVariant> variants,
                 boolean isPopup, boolean isStart, Duration loads, Screen panelOf, String notes, Reached reached,
                 List<String> owes, Point at, boolean isTab, Duration takes, String shot, NeedsYou needsYou,
                 Refusal refuses) {
        this(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart, loads, panelOf,
                notes, reached, owes, at, isTab, takes, shot, needsYou, null, refuses, null, List.of(), false, null);
    }

    /** A screen called {@code name}, nothing known of it yet. */
    public static Setup named(String name) {
        return new Setup(name, List.of(), List.of(), List.of(), List.of(), null, List.of(), null, List.of(), false,
                false, null, null, null, null, List.of(), null, false, null, null, null, null, null, null, List.of(),
                false, null);
    }

    /** This screen, the game showing it as {@code name}. */
    public Setup name(String name) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /**
     * This screen, told by {@code markers}: all of them show while the game shows it. Was how a screen was told: its
     * parts that mark tell it now, a {@link Mark} or an input that is {@code .marking()}.
     */
    @Link
    @Deprecated(forRemoval = true)
    @Migrate.Dropped(MOVED)
    public Setup markers(List<ImageTemplate> markers) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, told apart by {@code absent}: none of them shows while the game shows it. Parts are {@code .absent()} now. */
    @Link
    @Deprecated(forRemoval = true)
    @Migrate.Dropped(MOVED)
    public Setup absent(List<ImageTemplate> absent) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /**
     * This screen, told by {@code texts} too: all of them show, each in its area, while the game shows it. A
     * {@code Mark.of(Caption)} or a text button that is {@code .marking()} tells it now.
     */
    @Link
    @Deprecated(forRemoval = true)
    @Migrate.Dropped(MOVED)
    public Setup texts(List<Caption> texts) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /**
     * This screen, told by {@code elements} too: each found in the screen's tree, once or more, while the app shows
     * it. A tree is read once per look, so they cost little beside a picture. A {@code Mark.of(Element)}, or a button or
     * readout of an element that is {@code .marking()}, tells it now.
     */
    @Link
    @Deprecated(forRemoval = true)
    @Migrate.Dropped(MOVED)
    public Setup elements(List<Element> elements) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, made known through {@code via}, an input of another screen: {@code HOME.market}. */
    public Setup from(Input via) {
        return fromWay(via == null ? null : Way.of(via));
    }

    /** This screen, following {@code screen} on its own, with no input: Home {@code .after(LOADING)}. */
    public Setup after(Screen screen) {
        return fromWay(screen == null ? null : Way.onItsOwn(screen));
    }

    /** This screen, made known by {@code way}; null for none. */
    public Setup fromWay(Way way) {
        return new Setup(name, markers, absent, texts, elements, way, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, its way in going through the copy of a repeated button {@code pick} names. */
    public Setup fromPick(Pick pick) {
        return from == null ? this : fromWay(from.pick(pick));
    }

    /** This screen, its way in taken only while its button looks as {@code state} says. */
    public Setup fromLooks(ButtonState state) {
        return from == null ? this : fromWay(from.whenLooks(state));
    }

    /** This screen, its way in taken only while {@code condition} answers true: {@code Firestone::eventOn}. */
    public Setup fromWhen(BooleanSupplier condition) {
        return from == null ? this : fromWay(from.when(condition));
    }

    /** The input its way in goes through; null for none, and for a way on its own. */
    public Input fromInput() {
        return from == null ? null : from.via();
    }

    /** The screen it follows on its own ({@link #after}); null when its way in is an input, or it has none. */
    public Screen fromAfter() {
        return from == null ? null : from.after();
    }

    /** This screen, reached by {@code ways} too. */
    @Link
    public Setup alsoFrom(List<Way> ways) {
        return new Setup(name, markers, absent, texts, elements, from, ways, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, left by {@code back}: {@code MARKET.close}. */
    @Link
    public Setup back(Input back) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, looking as each of {@code variants} at times. */
    @Link
    public Setup variants(List<ScreenVariant> variants) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, opening on its own: a reward, a level up, an offer. It is no start screen or panel then. */
    @Link
    public Setup popup() {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, true, false, loads,
                null, notes, reached, owes, at, false, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, a screen of the tree again: opened by an input, not on its own. */
    public Setup notPopup() {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, false, isStart, loads,
                panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, the one the game opens on: its loading screen, with no way in. It is no popup or panel then. */
    @Link
    public Setup start() {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, false, true, loads,
                null, notes, reached, owes, at, false, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, no start screen any more. */
    public Setup notStart() {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, false, loads,
                panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, giving the screen after it {@code loads} to show; null for {@link #LOADS}. */
    @Link
    public Setup loads(Duration loads) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** How long the screen after it may take to show: its {@link #loads}, else {@link #LOADS}. */
    public Duration loadTime() {
        return loads == null ? LOADS : loads;
    }

    /**
     * This screen, a panel shown inside {@code screen}: {@code .panelOf(HOME)}; null for a screen of its own. It is no
     * popup or start screen then.
     */
    @Link
    public Setup panelOf(Screen screen) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants,
                screen == null && isPopup, screen == null && isStart, loads, screen, notes, reached, owes, at, isTab,
                takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** Whether it is a panel of another screen ({@link #panelOf}). */
    public boolean isPanel() {
        return panelOf != null;
    }

    /** This screen, with {@code notes} on it; blank for none. */
    @Link
    public Setup notes(String notes) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, automated as far as {@code reached}; null while it is not surveyed. */
    @Link
    public Setup reached(Reached reached) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, still owing {@code owes}. */
    @Link
    public Setup owes(List<String> owes) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /**
     * This screen, every input it shows in the map: a run marks a screen read off a tree so when it writes its
     * elements, the Cartographer a picture screen once it cut them all. Until then the screen is not done.
     */
    @Link
    public Setup allCut() {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, true, shows);
    }

    /** This screen, its card on 🗺 Screens' map with its top-left corner at {@code at}; null: where the layout puts it. */
    @Link
    public Setup at(Point at) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /**
     * This screen, a tab of the screen its way in is on: told by the tab button its way in presses, in that button's
     * {@link State#SELECTED} look. It is no popup or start screen then.
     */
    @Link
    public Setup tab() {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, false, false, loads,
                panelOf, notes, reached, owes, at, true, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /** This screen, no tab any more: told by its own markers only. */
    public Setup notTab() {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, false, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /**
     * This screen, showing within {@code takes} once its way in is done: what a walk plans its path by and waits
     * twice of for each step into it; null while not measured.
     */
    @Link
    public Setup takes(Duration takes) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /**
     * This screen, its picture of the whole screen at {@code shot} in the bot's resources: {@code "screens/HOME.png"};
     * null for none. A run never reads it.
     */
    @Link
    public Setup shot(String shot) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut, shows);
    }

    /**
     * This screen, only its user answering it, {@code where} they act: a run that reaches it tells its status waiting
     * on its user with its {@link #says} sentence, and waits, pressing nothing, until the game shows another screen
     * (2026-11-17, spec {@code 2026-11-17-google-sign-in-map-design.md}; where 2026-11-29). Only the plan's own end
     * limits the wait. A null {@code where} makes it a screen the bot answers itself.
     */
    @Link
    public Setup needsYou(NeedsYou where) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, where, says, refuses, route, examples,
                isAllCut, shows);
    }

    /**
     * This screen, its {@link #needsYou} wait showing its user {@code sentence}, in the author's words ("Tap the
     * number on your phone", 2026-11-29); null for BotMaker's own ({@link #waitWords}).
     */
    @Link
    public Setup says(String sentence) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, sentence, refuses, route,
                examples, isAllCut, shows);
    }

    /** The sentence its user is shown while a run waits on them here: its {@link #says}, else one of BotMaker's. */
    public String waitWords() {
        if (says != null) return says;
        return needsYou == NeedsYou.ELSEWHERE ? "Answer the prompt the game sent you elsewhere, then the run goes on."
                : "Answer this screen on the game, then the run goes on.";
    }

    /**
     * This screen, its {@link #needsYou} naming what the user needs off it: {@code element}'s words, read when a run
     * reaches it and again while it waits, so a resent prompt's new number reaches the user too: Google's "Tap 64 on
     * your phone" (2026-11-28, the user's call); null for none.
     */
    @Link
    public Setup shows(Element element) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, examples, isAllCut,
                element);
    }

    /**
     * This screen, ending the run for {@code why}: a run that reaches it tells BotMaker once and stops with
     * {@code why}'s words, which name no account.
     */
    @Link
    public Setup refuses(Refusal why) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, why, route, examples, isAllCut, shows);
    }

    /**
     * This screen, a website's page whose path is {@code pattern}: {@code "/case-studies/{slug}"}, each {@code {name}}
     * one segment of any text. On a website a screen is told by its route and its marking parts together; elsewhere a
     * route tells nothing. A trailing {@code /} and the query are ignored.
     */
    @Link
    public Setup route(String pattern) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, pattern, examples, isAllCut, shows);
    }

    /**
     * This screen, its route's pages seen: {@code List.of("/case-studies/alpha")}, at most {@value #EXAMPLES}, the
     * first the one a walk opens to reach it.
     */
    @Link
    public Setup examples(List<String> paths) {
        return new Setup(name, markers, absent, texts, elements, from, alsoFrom, back, variants, isPopup, isStart,
                loads, panelOf, notes, reached, owes, at, isTab, takes, shot, needsYou, says, refuses, route, paths, isAllCut, shows);
    }

    /** Whether it has a marker to tell it by: a picture, words, or, for a tab, its button picked. */
    public boolean hasMarker() {
        return !markers.isEmpty() || !texts.isEmpty() || !elements.isEmpty() || isTab || route != null;
    }

    /** Its first marker, the picture that stands for it on a card or a button; null when it has none. */
    public ImageTemplate firstMarker() {
        return markers.isEmpty() ? null : markers.getFirst();
    }

    /** Its ways in: its {@code from}, then each {@code alsoFrom}. */
    public List<Way> ways() {
        List<Way> ways = new ArrayList<>();
        if (from != null) ways.add(from);
        ways.addAll(alsoFrom);
        return ways;
    }

    /** This screen with {@code variant} put in place of the one of the same name, or added last. */
    public Setup withVariant(ScreenVariant variant) {
        List<ScreenVariant> now = new ArrayList<>(variants);
        int at = now.stream().map(ScreenVariant::name).toList().indexOf(variant.name());
        if (at >= 0) now.set(at, variant);
        else now.add(variant);
        return variants(now);
    }
}
