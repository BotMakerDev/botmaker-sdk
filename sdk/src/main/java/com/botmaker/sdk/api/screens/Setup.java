// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.signin.Refusal;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Everything about a {@link Screen} but its inputs and its marks, as its {@link Screen#setup} returns it: the
 * {@link #from way in} that made it known, any {@link #alsoFrom other way}, its {@link #back way out}, its
 * {@link #variants looks}, and what automating it taught: its {@link #notes}, how far it got ({@link #reached}) and
 * what it still {@link #owes}.
 *
 * <pre>{@code
 * return Setup.named("Campaign").from(HOME.campaign)
 *         .back(CAMPAIGN.close).notes("Loot fills over 8 h; Claim takes it.").reached(Reached.SURVEYED);
 * }</pre>
 *
 * <p>It states what kind of screen it is once, as a {@link Kind} ({@link #kind()}), and holds the rest in three groups:
 * {@link Ways} (how it is reached and left), {@link RunBehaviour} (what a run does on it) and {@link ExploreNotes}
 * (what automating it taught). The accessors a flat record had ({@link #from()}, {@link #loads()}, {@link #notes()},
 * {@link #isOverlay()}…) read through them (2026-11-30, the user's call).
 *
 * <p>What tells the game is on a screen is its parts that mark ({@link Mark}, or an input that is {@code .marking()}),
 * not its setup: every one of them shows and none of its absent ones does (2026-10-16, 2026-11-02).
 *
 * <p>The screens are a graph, and its tree is the {@code from} of each: a screen names the input it is reached
 * through, never the screens it leads to. An {@link #overlay} shows over another screen (a reward, a level up) and is in
 * no tree: it has marks and a way out only. The {@link #start start screen} is the one the game opens on, its loading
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
 * @param kind     what kind of screen it is: a page, the start, an overlay, or one inside another ({@link Kind})
 * @param access   how it is reached and left ({@link Ways}): the way in that made it known, other ways in, the way out
 * @param variants its looks, each with its own markers: the event screen dressed for an event
 * @param run      what a run does on it ({@link RunBehaviour}): how long the screen after it may take, how long it
 *                 takes, where the user acts, what it says, shows, or refuses
 * @param explore  what automating it taught ({@link ExploreNotes}): notes, how far it got, what it owes, where its
 *                 card sits, its picture, whether every input is cut
 * @param route    a website's page: the path pattern it is at, {@code "/case-studies/{slug}"}; null for a screen of
 *                 no website (2026-11-18, spec {@code 2026-11-18-web-discovery-design.md})
 * @param examples paths its route was seen at, at most {@value #EXAMPLES}; a walk opens the first to reach it
 * @param groups   the {@link Group}s it shows, in order, whose parts are its parts too (2026-12-07)
 * @param selected the button of one of its groups selected on it, which tells it; null for none
 */
public record Setup(String name, Kind kind, Ways access, List<ScreenVariant> variants, RunBehaviour run,
                    ExploreNotes explore, String route, List<String> examples, List<Group> groups, Input selected) {

    /** How many of its route's pages a screen keeps ({@link #examples}). */
    public static final int EXAMPLES = 3;

    /**
     * How long a start screen or a transition is given to load the screen after it, unless it says: past it, the game
     * is stuck.
     */
    public static final Duration LOADS = Duration.ofSeconds(60);

    public Setup {
        kind = current(kind);
        access = access == null ? Ways.NONE : access;
        variants = variants == null ? List.of() : List.copyOf(variants);
        run = run == null ? RunBehaviour.NONE : run;
        explore = explore == null ? ExploreNotes.NONE : explore;
        route = route == null || route.isBlank() ? null : route.strip();
        examples = examples == null ? List.of() : List.copyOf(examples.subList(0, Math.min(EXAMPLES, examples.size())));
        groups = groups == null ? List.of() : groups.stream().filter(Objects::nonNull).distinct().toList();
    }

    /** {@code kind} as it is said now: a popup is an overlay, a tab of no panel a tab. */
    @SuppressWarnings("removal")
    private static Kind current(Kind kind) {
        return switch (kind) {
            case null -> Kind.PAGE;
            case Kind.Popup popup -> Kind.OVERLAY;
            case Kind.Inside in when in.panelOf() == null -> Kind.TAB;
            default -> kind;
        };
    }

    /** A screen called {@code name}, nothing known of it yet. */
    public static Setup named(String name) {
        return new Setup(name, Kind.PAGE, Ways.NONE, List.of(), RunBehaviour.NONE, ExploreNotes.NONE, null, List.of(),
                List.of(), null);
    }

    // ---- derived readers: what a flat record answered ----

    /** The way in that made it known, through an input of another screen or on its own; null for none. */
    public Way from() {
        return access.from();
    }

    /** Other ways in. */
    public List<Way> alsoFrom() {
        return access.alsoFrom();
    }

    /** The way out to where it was opened from; null for the game's usual close button. */
    public Input back() {
        return access.back();
    }

    /** Where its way out lands when that is not the screen it was opened from; null for its opener. */
    public Screen backTo() {
        return access.backTo();
    }

    /** Whether it shows over another screen ({@link #overlay}). */
    public boolean isOverlay() {
        return kind instanceof Kind.Overlay;
    }

    /**
     * Whether it is an overlay, by its old name.
     *
     * @deprecated since 2026-12-26: {@link #isOverlay}; the next release deletes it.
     */
    @Deprecated(forRemoval = true)
    public boolean isPopup() {
        return isOverlay();
    }

    /** Whether the game opens on it: its loading screen, with no way in. */
    public boolean isStart() {
        return kind instanceof Kind.Start;
    }

    /** The screen it is a panel of, shown inside it; null for a screen of its own and for a tab alone. */
    public Screen panelOf() {
        return kind instanceof Kind.Inside in ? in.panelOf() : null;
    }

    /** Whether it is a tab of the screen its way in is on, told by that button picked. */
    public boolean isTab() {
        return kind instanceof Kind.Tab || kind instanceof Kind.Inside in && in.tab();
    }

    /** How long the screen after it may take to show; null for {@link #LOADS}. */
    public Duration loads() {
        return run.loads();
    }

    /** How long it takes to show once its way in is done; null while not measured. */
    public Duration takes() {
        return run.takes();
    }

    /** Where the user acts on a screen only they answer; null for a screen the bot answers itself. */
    public NeedsYou needsYou() {
        return run.needsYou();
    }

    /** The sentence shown while a run waits here; null for BotMaker's own ({@link #waitWords}). */
    public String says() {
        return run.says();
    }

    /** The element a {@code needsYou} screen shows its user; null for none. */
    public Element shows() {
        return run.shows();
    }

    /** What a {@code needsYou} wait presses here when no answer comes; null for nothing. */
    public Resend resends() {
        return run.resends();
    }

    /** Why reaching this screen ends the run short of its goal; null for none. */
    public Refusal refuses() {
        return run.refuses();
    }

    /** How long a run ending on this screen ({@link #refuses()}) rests its identity; null for none. */
    public Duration rests() {
        return run.rests();
    }

    /** Whether this is the game's own forced-update screen ({@link #forcedUpdate()}). */
    public boolean isForcedUpdate() {
        return run.updatesGame();
    }

    /** Whether the game is ready to play on this screen ({@link #ready()}). */
    public boolean isReady() {
        return run.ready();
    }

    /** Whether only a fresh install shows this screen ({@link #setupOnly()}). */
    public boolean isSetupOnly() {
        return run.setupOnly();
    }

    /** What automating it taught, in plain lines; null for none. */
    public String notes() {
        return explore.notes();
    }

    /** How far automating it got; null while it is not surveyed. */
    public Reached reached() {
        return explore.reached();
    }

    /** What is still to cut or find on it, one thing each. */
    public List<String> owes() {
        return explore.owes();
    }

    /** The top-left corner of its card on 🗺 Screens' map; null for wherever the layout puts it. */
    public Point at() {
        return explore.at();
    }

    /** Its picture of the whole screen, a path in the bot's resources; null while it has none. */
    public String shot() {
        return explore.shot();
    }

    /** Whether every input it shows is in the map ({@link #allCut()}). */
    public boolean isAllCut() {
        return explore.isAllCut();
    }

    // ---- chain ----

    private Setup with(Kind kind) {
        return new Setup(name, kind, access, variants, run, explore, route, examples, groups, selected);
    }

    private Setup with(Ways access) {
        return new Setup(name, kind, access, variants, run, explore, route, examples, groups, selected);
    }

    private Setup with(RunBehaviour run) {
        return new Setup(name, kind, access, variants, run, explore, route, examples, groups, selected);
    }

    private Setup with(ExploreNotes explore) {
        return new Setup(name, kind, access, variants, run, explore, route, examples, groups, selected);
    }

    /** This screen, the game showing it as {@code name}. */
    public Setup name(String name) {
        return new Setup(name, kind, access, variants, run, explore, route, examples, groups, selected);
    }

    /**
     * This screen, showing each of {@code groups}, in order: {@code .has(List.of(NAV_BAR))}. Their parts are its parts
     * too, named {@code NAV_BAR.character}.
     */
    public Setup has(List<Group> groups) {
        return new Setup(name, kind, access, variants, run, explore, route, examples, groups, selected);
    }

    /**
     * This screen, {@code tab} selected on it: a button of one of its groups, whose {@link State#SELECTED} look tells
     * it, {@code .selected(NAV_BAR.home)}; null for none.
     */
    public Setup selected(Input tab) {
        return new Setup(name, kind, access, variants, run, explore, route, examples, groups, tab);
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
        return with(access.from(way));
    }

    /** This screen, its way in going through the copy of a repeated button {@code pick} names. */
    public Setup fromPick(Pick pick) {
        return from() == null ? this : fromWay(from().pick(pick));
    }

    /** This screen, its way in taken only while its button looks as {@code state} says. */
    public Setup fromLooks(ButtonState state) {
        return from() == null ? this : fromWay(from().whenLooks(state));
    }

    /** This screen, its way in taken only while {@code condition} answers true: {@code Firestone::eventOn}. */
    public Setup fromWhen(BooleanSupplier condition) {
        return from() == null ? this : fromWay(from().when(condition));
    }

    /** The input its way in goes through; null for none, and for a way on its own. */
    public Input fromInput() {
        return from() == null ? null : from().via();
    }

    /** The screen it follows on its own ({@link #after}); null when its way in is an input, or it has none. */
    public Screen fromAfter() {
        return from() == null ? null : from().after();
    }

    /** This screen, reached by {@code ways} too. */
    public Setup alsoFrom(List<Way> ways) {
        return with(access.alsoFrom(ways));
    }

    /** This screen, left by {@code back}: {@code MARKET.close}. */
    public Setup back(Input back) {
        return with(access.back(back));
    }

    /**
     * This screen, its way out landing on {@code to} rather than on the screen that opened it: Stage, closed by the
     * shared back button, {@code .backTo(Screens.HOME)}. Said on the screen closed, never as {@code to}'s way in.
     */
    public Setup backTo(Screen to) {
        return with(access.backTo(to));
    }

    /** This screen, looking as each of {@code variants} at times. */
    public Setup variants(List<ScreenVariant> variants) {
        return new Setup(name, kind, access, variants, run, explore, route, examples, groups, selected);
    }

    /**
     * This screen, shown over another, which stays below it: a reward, a level up, an offer. It is no start screen,
     * panel or tab then.
     */
    public Setup overlay() {
        return with(Kind.OVERLAY);
    }

    /** This screen, one of its own again, over no other. */
    public Setup notOverlay() {
        return isOverlay() ? with(Kind.PAGE) : this;
    }

    /**
     * This screen, an overlay, by its old name.
     *
     * @deprecated since 2026-12-26: {@link #overlay}; the next release deletes it.
     */
    @Deprecated(forRemoval = true)
    public Setup popup() {
        return overlay();
    }

    /**
     * This screen, no overlay, by its old name.
     *
     * @deprecated since 2026-12-26: {@link #notOverlay}; the next release deletes it.
     */
    @Deprecated(forRemoval = true)
    public Setup notPopup() {
        return notOverlay();
    }

    /** This screen, the one the game opens on: its loading screen, with no way in. It is no overlay, panel or tab then. */
    public Setup start() {
        return with(Kind.START);
    }

    /** This screen, no start screen any more. */
    public Setup notStart() {
        return isStart() ? with(Kind.PAGE) : this;
    }

    /** This screen, giving the screen after it {@code loads} to show; null for {@link #LOADS}. */
    public Setup loads(Duration loads) {
        return with(run.loads(loads));
    }

    /** How long the screen after it may take to show: its {@link #loads}, else {@link #LOADS}. */
    public Duration loadTime() {
        return loads() == null ? LOADS : loads();
    }

    /**
     * This screen, a panel shown inside {@code screen}: {@code .panelOf(HOME)}; null for a screen of its own. It is no
     * overlay or start screen then; a tab it was stays one.
     */
    public Setup panelOf(Screen screen) {
        if (screen != null) return with(new Kind.Inside(screen, isTab()));
        return isTab() ? with(Kind.TAB) : kind instanceof Kind.Inside ? with(Kind.PAGE) : this;
    }

    /** Whether it is a panel of another screen ({@link #panelOf}). */
    public boolean isPanel() {
        return panelOf() != null;
    }

    /** This screen, with {@code notes} on it; blank for none. */
    public Setup notes(String notes) {
        return with(explore.notes(notes));
    }

    /** This screen, automated as far as {@code reached}; null while it is not surveyed. */
    public Setup reached(Reached reached) {
        return with(explore.reached(reached));
    }

    /** This screen, still owing {@code owes}. */
    public Setup owes(List<String> owes) {
        return with(explore.owes(owes));
    }

    /**
     * This screen, every input it shows in the map: a run marks a screen read off a tree so when it writes its
     * elements, the Cartographer a picture screen once it cut them all. Until then the screen is not done.
     */
    public Setup allCut() {
        return with(explore.allCut());
    }

    /** This screen, its card on 🗺 Screens' map with its top-left corner at {@code at}; null: where the layout puts it. */
    public Setup at(Point at) {
        return with(explore.at(at));
    }

    /**
     * This screen, a tab of the screen its way in is on: told by the tab button its way in presses, in that button's
     * {@link State#SELECTED} look. It is no overlay or start screen then; a panel it was stays one.
     */
    public Setup tab() {
        return with(panelOf() == null ? Kind.TAB : new Kind.Inside(panelOf(), true));
    }

    /** This screen, no tab any more: told by its own markers only. */
    public Setup notTab() {
        if (!isTab()) return this;
        return with(panelOf() == null ? Kind.PAGE : new Kind.Inside(panelOf(), false));
    }

    /**
     * This screen, showing within {@code takes} once its way in is done: what a walk plans its path by and waits
     * twice of for each step into it; null while not measured.
     */
    public Setup takes(Duration takes) {
        return with(run.takes(takes));
    }

    /**
     * This screen, its picture of the whole screen at {@code shot} in the bot's resources: {@code "screens/HOME.png"};
     * null for none. A run never reads it.
     */
    public Setup shot(String shot) {
        return with(explore.shot(shot));
    }

    /**
     * This screen, only its user answering it, {@code where} they act: a run that reaches it tells its status waiting
     * on its user with its {@link #says} sentence, and waits, pressing nothing, until the game shows another screen
     * (2026-11-17, spec {@code 2026-11-17-google-sign-in-map-design.md}; where 2026-11-29). Only the plan's own end
     * limits the wait. A null {@code where} makes it a screen the bot answers itself.
     */
    public Setup needsYou(NeedsYou where) {
        return with(run.needsYou(where));
    }

    /**
     * This screen, its {@link #needsYou} wait showing its user {@code sentence}, in the author's words ("Tap the
     * number on your phone", 2026-11-29); null for BotMaker's own ({@link #waitWords}).
     */
    public Setup says(String sentence) {
        return with(run.says(sentence));
    }

    /** The sentence its user is shown while a run waits on them here: its {@link #says}, else one of BotMaker's. */
    public String waitWords() {
        if (says() != null) return says();
        return needsYou() == NeedsYou.ELSEWHERE ? "Answer the prompt the game sent you elsewhere, then the run goes on."
                : "Answer this screen on the game, then the run goes on.";
    }

    /**
     * This screen, its {@link #needsYou} naming what the user needs off it: {@code element}'s words, read when a run
     * reaches it and again while it waits, so a resent prompt's new number reaches the user too: Google's "Tap 64 on
     * your phone" (2026-11-28, the user's call); null for none.
     */
    public Setup shows(Element element) {
        return with(run.shows(element));
    }

    /**
     * This screen, its {@link #needsYou} wait pressing {@code resend}'s input when no answer comes: after the screen
     * has shown its time unanswered, then each such time again, at most its times on one arrival, the user told each
     * press (2026-12-06, the user's call). Google's "Resend it" when the phone prompt never came. Null for nothing.
     */
    public Setup resends(Resend resend) {
        return with(run.resends(resend));
    }

    /**
     * This screen, ending the run for {@code why}: a run that reaches it tells BotMaker once and stops with
     * {@code why}'s words, which name no account.
     */
    public Setup refuses(Refusal why) {
        return with(run.refuses(why));
    }

    /**
     * This screen, resting the run's identity for {@code time} when it {@link #refuses} (2026-12-06): the account
     * BotMaker dealt the bot's first parameter of a {@code Key.Identity} type is dealt to no run on this computer until then,
     * the refusal's words saying why. Google's "Too many attempts" locks an account for hours. Null or not positive
     * for none.
     */
    public Setup rests(Duration time) {
        return with(run.rests(time));
    }

    /**
     * This screen, the game's own forced-update screen (2026-12-06): a run that reaches it stops, and BotMaker updates
     * the game when the bot follows its latest version ({@code Sdk.gameUpdates()}), never when it pins it.
     */
    public Setup forcedUpdate() {
        return with(run.forcesUpdate());
    }

    /**
     * This screen, the one where the game is ready to play (2026-12-07): a title screen's "tap to start", a home
     * screen. The setup walk that builds a reference device's game layer ends here; a map has one, and a second mark
     * moves it (edit_map set_setup).
     */
    public Setup ready() {
        return with(run.ready(true));
    }

    /** This screen, no longer the one where the game is ready to play. */
    public Setup notReady() {
        return isReady() ? with(run.ready(false)) : this;
    }

    /**
     * This screen, one only a fresh install shows (2026-12-07): the content download, "Game updated, restart". A run
     * that reaches it says the game's setup layer is stale, and BotMaker sets the game up again once no run uses it.
     */
    public Setup setupOnly() {
        return with(run.setupOnly(true));
    }

    /** This screen, shown after a fresh install and later too. */
    public Setup notSetupOnly() {
        return isSetupOnly() ? with(run.setupOnly(false)) : this;
    }

    /**
     * This screen, a website's page whose path is {@code pattern}: {@code "/case-studies/{slug}"}, each {@code {name}}
     * one segment of any text. On a website a screen is told by its route and its marking parts together; elsewhere a
     * route tells nothing. A trailing {@code /} and the query are ignored.
     */
    public Setup route(String pattern) {
        return new Setup(name, kind, access, variants, run, explore, pattern, examples, groups, selected);
    }

    /**
     * This screen, its route's pages seen: {@code List.of("/case-studies/alpha")}, at most {@value #EXAMPLES}, the
     * first the one a walk opens to reach it.
     */
    public Setup examples(List<String> paths) {
        return new Setup(name, kind, access, variants, run, explore, route, paths, groups, selected);
    }

    /** Whether its setup tells it: a tab, by its button picked, or a website's page, by its route. Its parts tell it too. */
    public boolean hasMarker() {
        return isTab() || route != null;
    }

    /** Its ways in: its {@code from}, then each {@code alsoFrom}. */
    public List<Way> ways() {
        List<Way> all = new ArrayList<>();
        if (from() != null) all.add(from());
        all.addAll(alsoFrom());
        return all;
    }
}
