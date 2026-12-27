// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.plugin.pictures.InputExprs;
import com.botmaker.sdk.plugin.pictures.InputTraits;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.api.screens.Traits;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenWalk;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.internal.screens.WalkWords;
import com.botmaker.sdk.internal.vision.FrameChange;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Discovery's map, kept by a tool rather than by the assistant's memory (the user's call, 2026-10-14: mapping
 * Firestone, the assistant clicked through a dozen screens, cut nothing and wrote nothing until asked; then cut a
 * screen's buttons and left without trying one). The map is the bot's {@code Screens} class ({@link ScreenBook}):
 * every input cut on a screen with crop_pictures is untried until try_input clicks it (or scrolls over it, a list's),
 * and try_input records what it did — opened a screen (a new constant, owing its marker), led to one mapped already
 * (a way into it, or this one's way back), changed this one in place, or nothing. A screen opened is finished before
 * the next input of the one it was opened from: the tool refuses a screen while one reached from it has an untried
 * input, and any screen while one owes its marker ({@link ScreenGraph}). go_to_screen walks the map as a run does.
 */
final class MapTools {

    /** The share of the still screen an input must change to have opened a screen: Firestone's side panels. */
    /** How go_to_screen's answer starts when the walk did not arrive. */
    static final String NOT_THERE = WalkWords.NOT_THERE;

    static final double SCREEN_SHARE = 0.15;
    /** How often the screen is read while waiting for a screen's marker. */
    private static final int POLL_MS = 250;
    /** How many of its buttons' pictures stand for a screen with no marker of its own. */
    private static final int MARKS_BY_BUTTONS = 3;
    /** How long each step of a walk is given for the next screen's marker, as {@code Navigate.to} gives it. */
    private static final long STEP_MS = ScreenWalk.STEP_MS;
    /**
     * How long the screen given as opens is read on for its marker when the settled frame lacks it: a web page held
     * still on "Loading, please wait." (Sword x Staff's Privacy Policy from the menu, 2026-11-03).
     */
    private static final long OPENS_WAIT_MS = 10_000;

    /** What a screen's name cannot hold: a line break, a tab, any control character. */
    private static final Pattern NOT_A_NAME = Pattern.compile("\\p{Cntrl}");

    /** The screen the game was last seen on, by go_to_screen or which_screen: a walk looks near it first. */
    private static volatile String lastSeen;

    /** One input try_input tries: a picture to click or scroll over, or a hotkey. */
    record Step(@Describe(value = "a picture cut on that screen, clicked at its best match, or an input's field "
            + "(beerBuy)", optional = true)
                String picture,
                @Describe(value = "notches to scroll over the picture instead of clicking it: positive up or away, "
                        + "negative down or toward you", optional = true)
                Integer scroll,
                @Describe(value = "which copy of a picture the screen shows more than once, from 1 in reading order: "
                        + "the button is noted as repeated; left out, its best match", optional = true)
                Integer match,
                @Describe(value = "a hotkey instead of a picture, as printed on it: Q", optional = true) String key,
                @Describe(value = "the name the screen it opens shows, when it opens one; left out, the picture's "
                        + "name names it, and a hotkey's is tried again with it when it opened one", optional = true)
                String opens,
                @Describe(value = "why it is never clicked (it spends premium currency or real money): recorded "
                        + "as tried, not clicked", optional = true) String never,
                @Describe(value = "the picture proving it locked on this account (a padlock on it): recorded as "
                        + "tried, not clicked", optional = true) String locked,
                @Describe(value = "true when it only tells (help, rules, a leaderboard): tried last",
                        optional = true) Boolean info,
                @Describe(value = "text typed this once, not saved", optional = true) String types,
                @Describe(value = "a secret's name, typed by BotMaker: google:a@b.c", optional = true)
                String secret) {
    }

    record Try(@Describe("the screen the inputs are on: Home, or its constant HOME") String screen,
               @Describe("one input or more, tried in order; one leading to a mapped screen is walked back by the "
                       + "map; stops at a new screen, a refusal or a failed way back")
               List<Step> inputs,
               @Describe(value = "the longest each is given to answer, in milliseconds; 5000 when left out",
                       optional = true) Integer settleMs,
               @Describe(value = STAY, optional = true) Boolean stay,
               @Describe(value = "true to act on the user's own desktop, taking their mouse; refused there "
                       + "otherwise", optional = true) Boolean desktop,
               @Describe(value = PINS, optional = true) List<String> pins) {

        /** These inputs, pinning nothing more than the place the tools look at. */
        Try(String screen, List<Step> inputs, Integer settleMs, Boolean stay, Boolean desktop) {
            this(screen, inputs, settleMs, stay, desktop, null);
        }
    }

    /** One input of a try_input call, with the call's screen and settings: what {@link #tried} tries. */
    private record One(String screen, String picture, Integer scroll, Integer match, String key, String opens,
                       String never, String locked, Boolean info, ActTools.Typing typing, Integer settleMs,
                       Boolean stay, Boolean desktop) {
        static One of(Try call, Step step, Boolean stay) {
            return new One(call.screen(), step.picture(), step.scroll(), step.match(), step.key(), step.opens(),
                    step.never(), step.locked(), step.info(), ActTools.Typing.of(step.types(), step.secret()),
                    call.settleMs(), stay, call.desktop());
        }

        /** The input that walks the game up from {@code call}'s screen once every input of it was tried. */
        static One after(Try call) {
            return new One(call.screen(), null, null, null, null, null, null, null, null, null, null, call.stay(),
                    call.desktop());
        }

        /** This input, by {@code picture} scrolled {@code scroll} over, or by {@code key}. */
        One named(String picture, Integer scroll, String key) {
            return new One(screen, picture, scroll, match, key, opens, never, locked, info, typing, settleMs, stay,
                    desktop);
        }

        String label() {
            return picture != null && !picture.isBlank() ? picture.strip() + (match == null ? "" : " #" + match)
                    + (scroll == null ? "" : " " + scroll) : key == null ? "?" : key.strip();
        }
    }

    private static final String STAY = "true stays on the screen when this leaves it finished; left out, the game is "
            + "walked to the next screen to explore";

    record Goal(@Describe("the screen to go to: Campaign, or its constant CAMPAIGN") String screen,
                @Describe(value = "true to act on the user's own desktop, taking their mouse; refused there "
                        + "otherwise", optional = true) Boolean desktop,
                @Describe(value = PINS, optional = true) List<String> pins) {

        /** A walk to {@code screen}, pinning nothing more than the place the tools look at. */
        Goal(String screen, Boolean desktop) {
            this(screen, desktop, null);
        }
    }

    private static final String PINS = "when the way types a parameter (a field typing a login or a password), a run "
            + "of the bot walks it, on the instance this looks at; fixed picks of its other pools, pool=value as "
            + "run_bot's dry run writes them, such as the account to sign in with";

    record Places(@Describe("the screen they are on, as the map names it, or a new one its marker starts") String screen,
                  @Describe(value = "pictures the bot has, each noted as an untried input of that screen",
                          optional = true) List<String> pictures,
                  @Describe(value = "a picture the bot has that is that screen's marker, a part no other screen shows",
                          optional = true) String marker,
                  @Describe(value = "a picture the bot has that is that screen's close button, its way back",
                          optional = true) String back,
                  @Describe(value = "true, with marker, when the screen is a window over another",
                          optional = true) Boolean overlay,
                  @Describe(value = "pictures the bot has that show only at times on that screen (a Claim when "
                          + "loot is ready)", optional = true) List<String> sometimes) {
    }

    record Mistake(@Describe("the screen try_input added that is no screen of its own, as the map names it") String screen) {
    }

    static final List<AssistantTool<?>> TOOLS = List.of(
            AssistantTool.named("not_a_screen")
                    .describedAs("Takes back a screen try_input added when the input only redrew its screen (a stage "
                            + "changed): it leaves the map and each way into it becomes a change in place. Refused "
                            + "once anything is reached from it")
                    .takes(Mistake.class).handledBy(MapTools::notAScreen),
            AssistantTool.named("place_pictures")
                    .describedAs("Notes pictures the bot has on a screen as its marker, way back, or untried "
                            + "inputs, without cutting them again; a marker starts the screen as a cut one does")
                    .takes(Places.class).handledBy(MapTools::placePictures),
            AssistantTool.named("try_input")
                    .describedAs("Does a screen's inputs (click, scroll, hotkey) and records what each did: opened "
                            + "a new screen (owing its marker), reached a mapped one, changed this one, or nothing. "
                            + "Breadth first: refused while a screen owes its marker; done here, walks to the "
                            + "shallowest screen with inputs left (stay keeps it)")
                    .takes(Try.class).handledBy(MapTools::tryInput),
            AssistantTool.named("go_to_screen")
                    .describedAs("Walks the game to a map screen as a run does: finds where it is by the "
                            + "markers, does each input on the way, waits for each screen, closes overlays. "
                            + "Says where it ended and why when it did not arrive")
                    .takes(Goal.class).handledBy(MapTools::goToScreen));

    private MapTools() {}

    /**
     * What one try did: its reply, whether the game is still on the screen tried, for the next input, and, when it is
     * not, whether it left for a screen the map has, recorded, so the map's way back reaches the screen tried again.
     */
    private record Tried(AgentReply reply, boolean stays, boolean mapped) {
        Tried(AgentReply reply, boolean stays) {
            this(reply, stays, false);
        }

        static Tried left(AgentReply reply) {
            return new Tried(reply, false);
        }

        /** Left for {@code reply}'s screen the map has, a window over it or a screen elsewhere: recorded. */
        static Tried reached(AgentReply reply) {
            return new Tried(reply, false, !reply.isRefused());
        }

        static Tried refused(String why) {
            return left(AgentReply.refused(why));
        }
    }

    /**
     * try_input; Studio busy at any read or write of the bot (each on its thread) is said, never thrown. One input is
     * tried as it is, walking up when it finished the screen; several each stay on the screen, until one is refused,
     * opens a new screen, or leaves for one mapped already and the map's way back to the screen fails,
     * then the walk up, once, when the screen is finished. A call of eight inputs stopped at the first that led to a
     * screen mapped already, one call each after it (Sword x Staff, 2026-11-02).
     */
    static AgentReply tryInput(Try call, AgentContext context) {
        List<Step> steps = call.inputs() == null ? List.of() : call.inputs();
        if (steps.isEmpty()) return AgentReply.refused("Give the inputs to try, in order. Nothing was done.");
        if (steps.size() == 1) {
            Optional<AgentReply> handed = handedToRun(call, steps.getFirst(), context);
            if (handed.isPresent()) return handed.get();
        }
        if (steps.size() == 1) return attempt(One.of(call, steps.getFirst(), call.stay()), context).reply();
        AgentReply all = null;
        for (int i = 0; i < steps.size(); i++) {
            One one = One.of(call, steps.get(i), true);
            Tried tried = attempt(one, context);
            if (tried.reply().isRefused()) {
                if (all == null) return tried.reply();
                return all.and(AgentReply.text("Stopped before " + one.label() + ": " + tried.reply().parts()
                        .getFirst().text() + " Not tried: " + labels(call, steps.subList(i, steps.size())) + "."));
            }
            all = all == null ? tried.reply() : all.and(tried.reply());
            // Recorded, and the game on a screen the map knows: the next input walks back first, as go_to_screen
            // does, and is refused, stopping the call, when that way fails.
            if (!tried.stays() && !tried.mapped()) {
                return i + 1 == steps.size() ? all : all.and(AgentReply.text("Stopped: " + one.label()
                        + " left the screen, or covered it. Not tried: " + labels(call, steps.subList(i + 1,
                        steps.size())) + "."));
            }
        }
        Optional<String> screen = readScreen(context, call.screen());
        return screen.isEmpty() ? all : up(context, all, screen.get(), One.after(call));
    }

    private static String labels(Try call, List<Step> steps) {
        return String.join(", ", steps.stream().map(s -> One.of(call, s, true).label()).toList());
    }

    /** Whether {@code input} names no picture the bot has, nor a key: it may be a field of its screen. */
    private static boolean namedByField(One input, AgentContext context) {
        return input.picture() != null && !input.picture().isBlank() && (input.key() == null || input.key().isBlank())
                && context.services().projectDir() != null && !ActTools.exists(context, input.picture().strip());
    }

    /** Whether {@code input} names a {@link Custom} of its screen by its field. */
    private static boolean namesCustom(One input, AgentContext context) {
        if (!namedByField(input, context)) return false;
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(context.services()));
        return ScreenBook.find(graph, input.screen() == null ? "" : input.screen().strip())
                .flatMap(screen -> graph.input(screen, input.picture().strip())).filter(Custom.class::isInstance)
                .isPresent();
    }

    private static Tried attempt(One input, AgentContext context) {
        try {
            if (namesCustom(input, context)) {
                return Tried.refused(input.picture().strip() + " is the bot's own code: only a run of the bot runs it, "
                        + "and Discovery leaves it alone. Nothing was done.");
            }
            One named = byField(input, context);
            if (named == null) {
                return Tried.refused(input.picture().strip() + " scrolls by a drag, which try_input "
                        + "cannot do: try its members by their pictures. Nothing was done.");
            }
            return tried(named, context);
        } catch (IllegalStateException busy) {
            return Tried.refused("Studio did not answer while reading or writing the bot's Screens: "
                    + busy.getMessage() + " Look where the game is and read the map (read_guide) before trying again.");
        }
    }

    /**
     * {@code input} named by a field of its screen ({@code beerBuy}), as read_map lists it: made the picture, the strip
     * or the area (a picture it holds, scrolled by its notches) or the key the field holds. As it was when it names no
     * field, or names a picture the bot has: a picture's name wins, so a call by picture reads as it always did. Null
     * for a strip or an area that scrolls by a drag, which try_input cannot do.
     */
    private static One byField(One input, AgentContext context) {
        if (!namedByField(input, context)) return input;
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(context.services()));
        String field = input.picture().strip();
        Optional<Input> held = ScreenBook.find(graph, input.screen() == null ? "" : input.screen().strip())
                .flatMap(screen -> graph.input(screen, field));
        if (held.isEmpty()) return input;
        return switch (held.get()) {
            // An app's element is pressed by its field, found in the tree; its picture is a shot, never matched. A spot
            // by its field too: its picture is its anchor's, whose own button would be pressed instead. Words, by
            // their field, where a fresh look reads them.
            case Button button -> button.picture() == null || button.isElement() || button.isBeside() ? input
                    : input.named(shownLook(button, context), input.scroll(), null);
            case TextField typed -> typed.picture() == null || typed.button().isElement() || typed.button().isBeside()
                    ? input : input.named(shownLook(typed.button(), context), input.scroll(), null);
            case Strip strip -> overMember(strip, input, context);
            case Hotkey hotkey -> hotkey.combo() == null ? input : input.named(null, null, hotkey.combo().caps());
            // Refused before this, by namesCustom.
            case Custom ignored -> input;
            // One holding no picture, or not scrolled, has nothing here to scroll it over: survey_area moves its box.
            case Scrolling area -> !area.scroll().moves() && input.scroll() == null ? input
                    : overMember(MapScreen.held(area), input, context);
            // A tree scrolled over by its field is scrolled over a node that shows.
            case Tree tree -> tree.members().isEmpty() || input.scroll() == null ? input
                    : input.named(shownNode(tree, context), input.scroll(), null);
        };
    }

    /**
     * {@code input}, the field of {@code strip}, as a scroll over a member that shows, by the notches asked else the
     * strip's own; null for one scrolled by a drag when no notches are asked.
     */
    private static One overMember(Strip strip, One input, AgentContext context) {
        Scroll scroll = strip.scroll();
        if (scroll != null && scroll.drag() != null && input.scroll() == null) return null;
        return strip.members().isEmpty() ? input : input.named(shownMember(strip, context),
                input.scroll() != null || scroll == null ? input.scroll() : scroll.notches(), null);
    }

    /** The node of {@code tree} a fresh look shows, else its first. */
    static String shownNode(Tree tree, AgentContext context) {
        Optional<BufferedImage> frame = Frames.look(context);
        return tree.members().stream().map(ImageTemplate::id)
                .filter(id -> frame.isPresent() && ActTools.shows(context, id, frame.get()))
                .findFirst().orElse(tree.members().getFirst().id());
    }

    /**
     * The member of {@code strip} to scroll over: the first one a fresh look shows, wherever the strip carried it,
     * else its first. Home's column scrolled over its first member, out of view, moved nothing (2026-10-17).
     */
    static String shownMember(Strip strip, AgentContext context) {
        Optional<BufferedImage> frame = Frames.look(context);
        return strip.members().stream().map(ImageTemplate::id)
                .filter(id -> frame.isPresent() && ActTools.shows(context, id, frame.get()))
                .findFirst().orElse(strip.members().getFirst().id());
    }

    /**
     * The picture of {@code button} a fresh look shows: its own, else the first of its looks (a toggle pressed once
     * shows its selected look), else its own; a button with no looks is never looked for.
     */
    static String shownLook(Button button, AgentContext context) {
        String own = button.picture().id();
        if (button.looks().isEmpty()) return own;
        Optional<BufferedImage> frame = Frames.look(context);
        if (frame.isEmpty() || ActTools.shows(context, own, frame.get())) return own;
        return button.looks().stream().map(look -> look.picture().id())
                .filter(id -> ActTools.shows(context, id, frame.get())).findFirst().orElse(own);
    }

    /**
     * Whether an input of {@code screen} that led to {@code known} is its way back: any way out of an overlay that
     * opens by itself, else one to the screen above it, when no other screen opens it. A screen opened from several
     * (Gear details, from Replace gear and Character) goes back where it came from, so a button leading to one of them
     * is a way in there, not back: Sword x Staff's Replace, whose screen's Escape returns to Gear details, looped a
     * walk (2026-11-02).
     */
    static boolean goesBack(MapRules rules, String screen, String known) {
        if (rules.laws().onlyByItself(screen)) return true;
        if (rules.backLandsOn(screen).filter(known::equals).isPresent()) return true;
        return rules.parent(screen).filter(known::equals).isPresent() && rules.opensFrom(screen).size() <= 1;
    }

    /**
     * {@link #goesBack(MapRules, String, String)} over the evaluated map, for what still reads it: try_input's
     * {@link #reached} (2b-vi).
     */
    static boolean goesBack(ScreenGraph graph, String screen, String known) {
        if (graph.onlyByItself(screen)) return true;
        if (graph.backLandsOn(screen).filter(known::equals).isPresent()) return true;
        return graph.parent(screen).filter(known::equals).isPresent() && graph.opensFrom(screen).size() <= 1;
    }

    /**
     * {@link #goesBack(ScreenGraph, String, String)}, told by what {@code before}, the look before the input, showed:
     * an overlay's way back shows what it lay on, wherever it was opened from. One that opens by itself is in no tree,
     * so any page its way out uncovers will do (a result over the fight, closed onto the map), but not another overlay
     * it opens.
     */
    static boolean goesBack(ScreenGraph graph, String screen, String known, Shown before) {
        Optional<String> below = before.below(screen);
        if (below.filter(known::equals).isPresent()) return true;
        if (graph.onlyByItself(screen)) return !graph.screens().get(known).isOverlay();
        return below.isEmpty() && goesBack(graph, screen, known);
    }

    /** The constant {@code typed} names in the map; empty when none or Studio is busy. */
    private static Optional<String> readScreen(AgentContext context, String typed) {
        try {
            return FxCall.call(() -> ScreenMapRead.shape(context.services())).named(typed);
        } catch (IllegalStateException busy) {
            return Optional.empty();
        }
    }

    private static Tried tried(One input, AgentContext context) {
        StudioServices services = context.services();
        if (services.projectDir() == null) return Tried.refused(Frames.noProject());
        boolean byPicture = input.picture() != null && !input.picture().isBlank();
        boolean byKey = input.key() != null && !input.key().isBlank();
        if (byPicture == byKey) {
            return Tried.refused("An input is a picture to click or a hotkey, one of them: the bot can take no "
                    + "other. A button with no picture yet: screenshot, crop_pictures it with its screen, then "
                    + "try_input it. Nothing was done.");
        }
        Optional<Combo> key = byKey ? Combo.named(input.key()) : Optional.empty();
        if (byKey && key.isEmpty()) return Tried.refused("\"" + input.key() + "\" is no key.");
        String opens = input.opens() == null || input.opens().isBlank() ? null : input.opens().strip();
        String asked = input.screen() == null ? "" : input.screen().strip();
        if (!isName(asked) || opens != null && !isName(opens)) return Tried.refused(plainName());
        boolean never = input.never() != null;
        if (never && input.never().isBlank()) {
            return Tried.refused("Say why it is never clicked (it spends gems). Nothing was done.");
        }
        boolean locked = input.locked() != null && !input.locked().isBlank();
        if (never && locked) return Tried.refused("An input is never done or locked, not both. Nothing was done.");
        boolean info = Boolean.TRUE.equals(input.info());
        int notches = input.scroll() == null ? 0 : input.scroll();
        if (input.scroll() != null && (notches == 0 || !byPicture || never || locked)) {
            return Tried.refused(notches == 0 ? "Scroll by at least one notch." : !byPicture ? "A scroll is over "
                    + "a picture: the list or panel, cut with its screen." : "A scroll spends nothing and opens "
                    + "nothing: leave never and locked out.");
        }
        int match = input.match() == null ? 0 : input.match();
        if (input.match() != null && (match < 1 || !byPicture)) {
            return Tried.refused(!byPicture ? "A hotkey has no copies: leave match out." : "match counts the "
                    + "picture's copies from 1, the first in reading order. Nothing was done.");
        }
        int settle = input.settleMs() == null ? ActTools.SETTLE_MS : input.settleMs();
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
        Optional<String> found = ScreenBook.find(graph, asked);
        if (found.isEmpty()) {
            return Tried.refused("No screen " + asked + " in the bot's Screens" + (graph.screens().isEmpty()
                    ? ": crop_pictures the first screen's marker with screen " + asked + ", its box marker set; that "
                    + "starts the map." : ": try_input adds a screen when an input opens it.") + " Nothing was done.");
        }
        String screen = found.get();
        String name = graph.shown(screen);
        MapRules rules = FxCall.call(() -> ScreenMapRead.rules(services));
        Optional<String> owing = rules.owingMarker();
        if (owing.isPresent()) return Tried.refused(owes(rules.map().shown(owing.get())));
        MapScreen on = graph.screens().get(screen);
        String typed = byPicture ? input.picture().strip() : null;
        // A spot is pressed by its field beside its anchor, which is the picture looked for.
        Optional<String> spot = spotField(on, typed);
        String what = spotPicture(on, typed).orElse(typed);
        Optional<String> element = elementField(on, what);
        boolean byElement = element.isPresent();
        Optional<String> held = element.or(() -> spot).or(() -> held(on, what, key.orElse(null), notches, graph,
                screen));
        boolean untried = held.filter(f -> !graph.tried(screen, f)).isPresent();
        // An input the map marks never is no more pressed here than in a run (2026-11-30): "Show password" on a
        // filled field would show a typed secret to whoever reads the screen next.
        Optional<String> forbidden = held.flatMap(on::effective).map(Input::never);
        if (!never && forbidden.isPresent()) {
            return Tried.refused(held.get() + " is never clicked: " + forbidden.get() + ". Nothing was done.");
        }
        boolean byWords = held.map(on.inputs()::get).filter(i -> i instanceof Button b && b.isWords()).isPresent();
        if (byWords && (notches != 0 || match > 0)) {
            return Tried.refused("Words are clicked where they are read: leave scroll and match out. Nothing was done.");
        }
        if (byElement && (notches != 0 || match > 0)) {
            return Tried.refused("An app's element is pressed where its tree finds it: leave scroll and match out. "
                    + "Nothing was done.");
        }
        if (byPicture && !byWords && !byElement && !ActTools.exists(context, what)) {
            if (!untried) {
                String fields = Frames.nearest(what, on.inputs().keySet());
                return Tried.refused(Frames.noPicture(what, context) + (fields.isEmpty() ? ""
                        : " " + name + "'s inputs closest to it: " + fields + "."));
            }
            Optional<String> failed = write(() -> ScreenEdits.editParts(services, screen, s -> s.withoutInput(held.get())));
            // Nothing clicked: the game is where it was.
            return new Tried(failed.map(AgentReply::refused).orElseGet(() -> AgentReply.text(what + " is no "
                    + "picture any more (deleted or renamed): taken off " + name + "'s untried inputs. Nothing was "
                    + "clicked.")), true);
        }
        if ((never || locked) && byPicture && !untried) {
            return Tried.refused(what + " is not an untried input of " + name + ": crop_pictures it with screen "
                    + name + " first. Nothing was done.");
        }
        if (locked && !ActTools.exists(context, input.locked().strip())) {
            return Tried.refused(Frames.noPicture(input.locked().strip(), context));
        }
        // A hotkey names nothing: when it opens a screen, it is tried again with opens.
        String child = opens != null ? opens : byElement ? nameOf((Button) on.inputs().get(element.get()), what)
                : byPicture ? nameFrom(typed, name) : null;
        if (byPicture && !never && !locked && notches == 0 && opens == null
                && (!isName(child) || ScreenBook.find(graph, child).isPresent())) {
            return Tried.refused(typed + " would name the screen it opens \"" + child + "\"" + (isName(child)
                    ? ", a screen the map has" : "") + ": give opens, the name that screen shows. Nothing was done.");
        }
        Optional<AgentReply> away = notOn(context, graph, screen);
        // Left on a screen below it, finished with nothing to try (a rules panel): walked back to it first.
        Optional<String> notWalked = away.isEmpty() ? Optional.empty()
                : walkedTo(context, graph, screen, input.desktop());
        if (notWalked.isPresent()) {
            return Tried.left(notWalked.get().isEmpty() ? away.get() : AgentReply.refused(away.get().parts()
                    .getFirst().text() + notWalked.get()));
        }
        // A scroll over a node of a tree measures where its nodes sit, and moves its view once.
        Optional<Map.Entry<String, Tree>> tree = notches == 0 ? Optional.empty() : on.trees().entrySet().stream()
                .filter(e -> e.getValue().members().stream().anyMatch(p -> p != null && p.id().equalsIgnoreCase(what)))
                .findFirst();
        if (tree.isPresent()) {
            Tree measured = tree.get().getValue();
            return new Tried(TreeMeasure.tried(context, screen, name, tree.get().getKey(), measured,
                    on.nodeButtons(measured), notches, input.desktop()), true);
        }
        // The field the input is, or a new one named from what it acts on.
        String field = held.orElseGet(() -> on.fieldFor(byPicture ? what : "key " + key.get().caps()));
        Input made = made(services, held.map(on.inputs()::get), what, key.orElse(null), notches);
        if (info) made = made.info();
        // A copy tried by its place among the picture's copies: the button is repeated, and a way it opens goes
        // through that copy.
        Pick pick = match > 0 ? Pick.nth(match, Order.NORTH) : null;
        Input base = match > 0 && made instanceof Button once && !once.repeats() ? once.repeated() : made;
        // A new field for a member of a strip marked never takes the strip's verdict, so it is not clicked either.
        String banned = on.effective(base).never();
        if (!never && banned != null) {
            return Tried.refused(field + " is never clicked: " + banned + ". Nothing was clicked.");
        }
        // A button with looks leads where the look clicked says: the way it opens names that look, and its usual
        // look none (a way taken whatever the button looks).
        ButtonState look = what == null || !(base instanceof Button looked) ? null : looked.looks().stream()
                .filter(v -> v.picture().id().equalsIgnoreCase(what)).map(com.botmaker.sdk.api.screens.Look::state)
                .findFirst().orElse(null);
        boolean ask = !graph.untried(screen).isEmpty();
        if (never || locked) {
            Input settled = never ? base.never(input.never().strip())
                    : base.locked(FxCall.call(() -> ScreenBook.picture(services, input.locked().strip())));
            return new Tried(up(context, noted(services, screen, field, settled, never ? "never, " + input.never()
                    .strip() : "locked by " + input.locked().strip(), ask), screen, input), true);
        }
        // A field typed into is pressed as its button, which carries its typing: a secret field takes its secret.
        Button button = asButton(base);
        Optional<Strip> strip = notches == 0 ? on.stripOf(base) : Optional.empty();
        if (strip.isPresent() && button != null) {
            // A member of a strip out of view is scrolled to first, as a run scrolls to it.
            ToolReach.of(context).ifPresent(reach -> reach.look()
                    .ifPresent(frame -> reach.inView(button, strip.get(), pick, frame)));
        } else if (notches == 0 && button != null && on.areaOf(button).isPresent()) {
            // A part placed in a surveyed area and out of view is walked to first, as a run walks to it.
            Scrolling area = on.areaOf(button).get();
            ToolReach.of(context).ifPresent(reach -> reach.look()
                    .ifPresent(frame -> reach.inArea(button, area, null, pick, frame)));
        }
        // A hotkey of the map is pressed as it is written, held when it is.
        Combo keys = base instanceof Hotkey hotkey ? hotkey.combo() : key.orElse(null);
        Optional<Predicate<BufferedImage>> marks = notches == 0 ? marks(context, on) : Optional.empty();
        if (notches == 0 && marks.isEmpty()) {
            return Tried.refused(name + " has no marker of its own and none of its buttons shows, so nothing would "
                    + "tell whether " + field + " leaves it. Cut its marker first (crop_pictures, marker true, with "
                    + "screen " + name + "). Nothing was done.");
        }
        String appBefore = inFront(context);
        // A switch is a fact: it is read before, flipped by the press, and set back (2026-11-28, the user's call).
        Readout toggle = button == null || notches != 0 ? null : on.readouts().get(ElementSaves.switchField(field));
        Optional<Boolean> wasOn = toggle == null ? Optional.empty() : switchOn(context, toggle);
        ActTools.Entered first = base instanceof Button words && words.by() instanceof Finder.Words(Caption said)
                ? ActTools.enterText(context, screen, words, said, input.desktop(), settle, FrameChange.ANSWER_SHARE)
                : ActTools.enter(context, screen, byPicture ? what : null, notches, button, pick, strip.orElse(null),
                keys, input.typing(), input.desktop(), settle, FrameChange.ANSWER_SHARE);
        Markers onMarkers = graph.markers(screen);
        // Left or not, told by what marks the screen going and staying gone, never by how much changed.
        long watchStart = System.nanoTime();
        Departure departure = notches == 0 && first.after() != null && !first.reply().isRefused()
                ? departure(context, first, marks.orElseThrow()) : null;
        ActTools.Entered shown = departure == null || departure.frame() == first.after() ? first
                : ActTools.again(context, first, departure.frame(), (System.nanoTime() - watchStart) / 1_000_000);
        // Its markers hidden a moment, then back: this screen, redrawn.
        boolean flashed = departure != null && departure.way() == Departure.Way.FLASHED;
        boolean left = departure != null && departure.way() == Departure.Way.LEFT;
        // A button pressed while it showed a version of its usual look tells what the version means; a part it
        // showed that blocks is cut as its Disabled look, which the input is written with. A spot is pressed beside
        // its anchor: what it opened is no answer of the anchor's look.
        boolean pressedPlain = notches == 0 && shown.after() != null && !shown.reply().isRefused() && byPicture
                && base instanceof Button && !button.isBeside() && pick == null && (look == null || look == State.NORMAL);
        Versions.Pressing pressing = !pressedPlain ? Versions.Pressing.NONE : foundOn(context, what, shown.before())
                .map(at -> Versions.pressed(context, new Versions.Pressed(screen, held.orElse(null), button, what, at,
                        shown.before(), shown.after(), shown.motion(),
                        !flashed && (left || shown.share() >= SCREEN_SHARE))))
                .orElse(Versions.Pressing.NONE);
        ActTools.Entered told = pressing.said().isEmpty() ? shown : shown.and(pressing.said());
        // Discovery's guess at a goal the press served, from the facts the screen shows: proposed, never written.
        ActTools.Entered entered = told.reply().isRefused() || notches != 0 ? told
                : ServesProposal.after(context, screen, on, field, departure != null && !left, told.before(),
                told.after()).map(told::and)
                .orElse(told);
        // A lambda: a method reference on button would read it, null for a hotkey, before any look is there.
        Input written = pressing.look().<Input>map(l -> MapScreen.withLook(button, l)).orElse(base);
        if (entered.after() == null && notches != 0 && !entered.reply().isRefused() && onMarkers.any()
                && Frames.look(context).filter(f -> ActTools.shows(context, onMarkers, f)).isPresent()) {
            // The screen is still there: what scrolled is the picture itself, carried off by the list it was on.
            return Tried.refused("The scrolled picture " + what + " moved off its place (the list carried it), so "
                    + "nothing was scrolled. Scroll over a picture that stays put while the list moves (its frame, "
                    + "its title), cut with screen " + name + ".");
        }
        if (entered.after() == null) {
            return Tried.left(entered.reply().isRefused() ? entered.reply() : entered.reply().and(AgentReply.text(
                    "Nothing was written. Look where the game is before trying it again from " + name + ".")));
        }
        if (notches != 0) {
            // A list scrolled moves much of the screen and opens nothing: the end shows when nothing moves.
            boolean moved = FrameChange.box(entered.before(), entered.after(), entered.motion()).isPresent();
            // What moved is scrolled once more and timed: how far its members go and how long they glide, written as
            // its own scroll so a run judges it by its speed.
            Strip timed = switch (base) {
                case Strip scrolled -> scrolled;
                case Scrolling area -> MapScreen.held(area);
                default -> null;
            };
            Optional<Scroll> measured = moved && timed != null ? ToolReach.of(context)
                    .flatMap(reach -> reach.look().flatMap(frame -> reach.measure(timed, frame)))
                    : Optional.empty();
            Input tried = measured.isEmpty() ? base : switch (base) {
                case Strip scrolled -> scrolled.scroll(measured.get());
                case Scrolling area when !AreaPlaces.surveyed(area) -> area.scroll(measured.get());
                default -> base;
            };
            AgentReply said = entered.reply().and(noted(services, screen, field, tried.tried(),
                    moved ? "changes this screen in place" : "no visible effect", ask && !moved));
            if (measured.isPresent()) {
                said = said.and(AgentReply.text("Scrolled once more and timed: its members move "
                        + measured.get().step() + " px a scroll and hold still within "
                        + measured.get().settle().toMillis() + " ms, written as its scroll."));
            }
            if (moved) {
                return new Tried(said.and(AgentReply.text("Scroll it again the same way until nothing moves (its "
                        + "end), then the other way to its other end; cut, with screen " + name + ", each input it "
                        + "brings into view: they are untried in turn.")), true);
            }
            // An end reached may be the screen's last input: then it is finished, as a click's would be.
            return new Tried(up(context, said.and(AgentReply.text("Nothing moved: that end is reached. Its other end "
                    + "too, when not scrolled to yet.")), screen, input), true);
        }
        // Markers gone left the screen, however little changed (a tab whose title and rows change: World chest's
        // Explore, 2026-11-03); a change over much of it with them still there is a window over it, or the screen
        // changed in place, which landed and stayed tell apart.
        if (!flashed && (left || entered.share() >= SCREEN_SHARE)) {
            // Another app in front is no screen of this one: Play Protect's ← opened the Play Store, and its page was
            // recorded as a screen named after the arrow (2026-11-28). Named by opens, it is mapped as the flow's.
            String app = opens == null ? inFront(context) : "";
            if (!appBefore.isEmpty() && !app.isEmpty() && !sameApp(appBefore, app)) {
                return Tried.left(entered.reply().and(AgentReply.text(leftApp(context, field, appBefore, app, name))));
            }
            // The screen opens names first, when the map has it and its marker shows.
            Optional<String> named = opens == null ? Optional.empty() : ScreenBook.find(graph, opens)
                    .filter(c -> !c.equals(screen));
            if (named.isPresent()) {
                MapScreen to = graph.screens().get(named.get());
                if (to.hasMarker() && !showsWithin(context, graph.markers(named.get()), entered.after())) {
                    // Taken at its word, a fight's start panel was recorded as the fight (2026-10-15).
                    return Tried.left(entered.reply().and(AgentReply.text("Nothing was written: "
                            + graph.shown(named.get()) + "'s marker " + graph.markers(named.get()).ids() + " does not show, so this "
                            + "is not " + graph.shown(named.get()) + ". Look at it (describe); give opens the name it "
                            + "shows, and try " + field + " again from " + name + ".")));
                }
            }
            // A name the map lacks, given as opens, is a screen opened; else where the markers say the game is.
            boolean anew = opens != null && ScreenBook.find(graph, opens).isEmpty();
            Optional<String> known = anew ? Optional.empty() : named.or(() -> landed(context, graph, screen, entered));
            if (known.isPresent()) {
                Shown before = !on.isOverlay() || entered.before() == null ? Shown.NONE : ToolReach.of(context)
                        .map(reach -> new ScreenWalk(graph, reach, STEP_MS, null).shown(entered.before(), screen))
                        .orElse(Shown.NONE);
                AgentReply said = entered.reply().and(reached(services, graph, screen, field, written, look, pick,
                        known.get(), before, entered.took()));
                // A window reached is a place as any: the next input walks back, closing it. One tried that opens by
                // itself is no screen the map walks to: what it led to ends the call.
                AgentReply reply = up(context, said, screen, input);
                return graph.onlyByItself(screen) ? Tried.left(reply) : Tried.reached(reply);
            }
            // No screen the map has: one whose markers and buttons stayed put under a change over the rest changed in
            // place (Photo's zoom), and is no new screen.
            boolean inPlace = opens == null && stayed(onMarkers, id -> foundOn(context, id, entered.after()),
                    entered.before(), entered.after(),
                    FrameChange.box(entered.before(), entered.after(), entered.motion()).orElse(null));
            if (!inPlace) {
                if (child == null) {
                    return Tried.left(entered.reply().and(AgentReply.text("Nothing was written: " + base.label()
                            + " opened a screen the map does not have, and a hotkey names none. Look at it "
                            + "(describe), go back to " + name + " and try it again with opens, the name it shows.")));
                }
                return Tried.left(entered.reply().and(opened(context, graph, screen, field, written, look, pick, child,
                        entered.after(), entered.took())));
            }
        }
        if (wasOn.isPresent()) {
            Switched switched = switched(context, button, toggle, wasOn.get(), field);
            if (switched.unrestored() != null) {
                return Tried.left(entered.reply().and(AgentReply.refused(switched.unrestored())));
            }
            AgentReply said = noted(services, screen, field, written.tried(), switched.note(), ask);
            return new Tried(up(context, entered.reply().and(said), screen, input), true);
        }
        boolean changed = FrameChange.box(entered.before(), entered.after(), entered.motion()).isPresent();
        AgentReply said = noted(services, screen, field, written.tried(),
                changed ? "changes this screen in place" : "no visible effect", ask);
        return new Tried(up(context, entered.reply().and(changed ? said.and(AgentReply.text("Cut, with screen " + name
                + ", each new input it shows (another state of a toggle, a tab's buttons): they are untried in turn."))
                : said), screen, input), true);
    }

    /**
     * What a switch's press did: {@code note} what try_input writes of it, or {@code unrestored} why it stops, the
     * switch left otherwise than it was.
     */
    record Switched(String note, String unrestored) {
    }

    /** {@code button}'s switch, read by {@code toggle} and {@code was} before its press, flipped and set back. */
    private static Switched switched(AgentContext context, Button button, Readout toggle, boolean was, String field) {
        return switched(() -> switchOn(context, toggle), () -> ToolReach.of(context)
                .flatMap(reach -> reach.look().map(frame -> reach.perform(button, frame))).orElse(false),
                was, field, OPENS_WAIT_MS);
    }

    /**
     * A switch {@code reading} gives, {@code was} before its press: waited on until it flips, then pressed again by
     * {@code pressAgain} and waited on until it reads {@code was}, each wait up to {@code waitMs}. The device ends as
     * it started, or the answer says how it is now.
     */
    static Switched switched(Supplier<Optional<Boolean>> reading, BooleanSupplier pressAgain, boolean was,
                             String field, long waitMs) {
        Optional<Boolean> flipped = switchUntil(reading, !was, waitMs);
        if (flipped.isEmpty()) {
            // Unknown is no "did not flip": a flip that lands later would leave it changed.
            return new Switched(null, field + " was pressed, and its switch is no longer found, so whether it "
                    + "turned " + onOff(!was) + " is not known. Nothing was written. Look, and set it back to "
                    + onOff(was) + " before going on.");
        }
        if (!flipped.equals(Optional.of(!was))) {
            return new Switched("pressed, but its switch did not flip: it reads " + reading(flipped), null);
        }
        Optional<Boolean> back = pressAgain.getAsBoolean() ? switchUntil(reading, was, waitMs) : flipped;
        if (!back.equals(Optional.of(was))) {
            return new Switched(null, field + " turned its switch " + onOff(!was) + ", but pressing it again did not "
                    + "turn it back: it now reads " + reading(back) + ". Nothing was written. Set it back to "
                    + onOff(was) + " before going on.");
        }
        return new Switched("flips its switch " + onOff(!was) + ", pressed again and back " + onOff(was), null);
    }

    /** {@code reading} once it reads {@code want}, or its last within {@code waitMs}. */
    private static Optional<Boolean> switchUntil(Supplier<Optional<Boolean>> reading, boolean want, long waitMs) {
        long deadline = System.nanoTime() + waitMs * 1_000_000;
        Optional<Boolean> now = reading.get();
        while (!now.equals(Optional.of(want)) && System.nanoTime() < deadline) {
            try {
                Thread.sleep(POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            now = reading.get();
        }
        return now;
    }

    /** Whether {@code toggle}'s switch is on now; empty when it is not found. */
    private static Optional<Boolean> switchOn(AgentContext context, Readout toggle) {
        return ToolReach.of(context).flatMap(reach -> reach.look().flatMap(frame -> reach.switchOn(toggle, frame)));
    }

    private static String onOff(boolean on) {
        return on ? "on" : "off";
    }

    private static String reading(Optional<Boolean> on) {
        return on.map(MapTools::onOff).orElse("nothing, its switch not found");
    }

    /** The app in front of the game the tools reach, Android's package; {@code ""} where none is read. */
    private static String inFront(AgentContext context) {
        return ToolReach.of(context).map(ToolReach::inFront).orElse("");
    }

    /** Whether {@code now} is {@code was}'s app: the same package, or one under it (Settings' own search). */
    static boolean sameApp(String was, String now) {
        return now.equals(was) || now.startsWith(was + ".");
    }

    /**
     * What a press that brought {@code app} in front of {@code was} says, nothing written: Android's Back pressed to
     * come back, and whether it did within {@link #OPENS_WAIT_MS}; then never, or opens to map that app's screen.
     */
    private static String leftApp(AgentContext context, String field, String was, String app, String name) {
        boolean back = ToolReach.of(context).map(ToolReach::systemBack).orElse(false);
        long deadline = System.nanoTime() + OPENS_WAIT_MS * 1_000_000;
        boolean home = false;
        while (back && !home && System.nanoTime() < deadline) {
            try {
                Thread.sleep(POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            home = sameApp(was, inFront(context));
        }
        return "Nothing was written: " + field + " left " + was + " for " + app + ". " + (home
                ? "Android's Back brought it back; look that it is on " + name + "."
                : back ? "Android's Back did not bring it back: look where it is." : "Go back to " + name + ".")
                + " Give never (why) when it is never to be pressed, or opens, the name that app's page shows, to map "
                + "it as a screen of the flow.";
    }

    /**
     * Why the game is not on {@code screen}, read on a fresh look: its marker does not show, or a screen opened from
     * it covers it (Info luck over Tavern, both markers in view, is not Tavern). Empty when it is, and for a screen
     * with no marker yet.
     */
    private static Optional<AgentReply> notOn(AgentContext context, ScreenGraph graph, String screen) {
        MapScreen on = graph.screens().get(screen);
        if (!on.hasMarker()) return Optional.empty();
        String name = graph.shown(screen);
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) {
            // No reach to read the whole set by: each marker looked for alone, the first missing one said.
            return on.markers().stream().map(m -> ActTools.notOn(context, m.id(), name)).flatMap(Optional::stream)
                    .findFirst();
        }
        Optional<BufferedImage> frame = reach.get().look();
        if (frame.isEmpty()) return Optional.of(AgentReply.refused(Frames.noScreen()));
        if (!ActTools.shows(context, graph.markers(screen), frame.get())) {
            return Optional.of(AgentReply.refused("The game is not on " + name + ": its marker " + graph.markers(screen).ids()
                    + (on.absent().isEmpty() ? "" : ", without " + String.join(", ", on.absent().stream()
                    .map(ImageTemplate::id).toList())) + ", is not on the screen. Go back to " + name + " first."));
        }
        // An overlay that opens by itself is no place the game is on: its own marker is the proof.
        if (graph.onlyByItself(screen)) return Optional.empty();
        ScreenWalk walk = new ScreenWalk(graph, reach.get(), STEP_MS, null);
        Optional<String> here = walk.place(walk.shown(frame.get(), screen));
        if (here.isEmpty() || here.get().equals(screen)) return Optional.empty();
        return Optional.of(AgentReply.refused("The game is not on " + name + ": " + graph.shown(here.get())
                + " shows over it. Go back to " + name + " first."));
    }

    /** Whether {@code markers} show on {@code settled}, or on the game within {@link #OPENS_WAIT_MS} after it. */
    private static boolean showsWithin(AgentContext context, Markers markers, BufferedImage settled) {
        if (ActTools.shows(context, markers, settled)) return true;
        long deadline = System.nanoTime() + OPENS_WAIT_MS * 1_000_000;
        while (System.nanoTime() < deadline) {
            try {
                Thread.sleep(POLL_MS * 2L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
            Optional<BufferedImage> now = Frames.look(context);
            if (now.isPresent() && ActTools.shows(context, markers, now.get())) return true;
        }
        return false;
    }

    /**
     * The screen of the map other than {@code screen} that {@code entered} left the game on: a window that came into
     * view, else the one the markers say ({@link ScreenWalk#place}), so a panel closed to the screen under it, whose
     * marker showed under the panel too, is that screen and no new one. Empty while the markers still say
     * {@code screen}, or none shows.
     */
    private static Optional<String> landed(AgentContext context, ScreenGraph graph, String screen,
                                           ActTools.Entered entered) {
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) return Optional.empty();
        ScreenWalk walk = new ScreenWalk(graph, reach.get(), STEP_MS, null);
        Optional<String> window = walk.popupOn(entered.after()).filter(c -> !c.equals(screen)
                && !ActTools.shows(context, graph.markers(c), entered.before()));
        if (window.isPresent()) return window;
        return walk.place(walk.shown(entered.after(), screen)).filter(c -> !c.equals(screen));
    }

    /**
     * Walks the game to {@code screen} by the map, as go_to_screen does: empty once there, else why not, as the walk
     * says it (a walk back that failed in silence left only "not on the screen", 2026-11-03).
     */
    private static Optional<String> walkedTo(AgentContext context, ScreenGraph graph, String screen, Boolean desktop) {
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty() || ActTools.desktopRefusal(context, reach.get().hands(), desktop).isPresent()) {
            return Optional.of("");
        }
        ScreenWalk.Result walked = closing(context, graph, reach.get()).go(screen, null);
        seen(graph, walked.at());
        return walked.arrived() ? Optional.empty() : Optional.of(" Walking back: " + walked.why());
    }

    /**
     * {@code said}, and when the try left {@code screen} {@link ScreenGraph#done done}, the game walked to the screen
     * Discovery explores next ({@link ScreenGraph#nextToExplore(Optional)}: the nearest not done), checked by that screen's marker;
     * {@code input}'s {@code stay} keeps it. An overlay's inputs are tried while it shows, so it walks nowhere.
     */
    private static AgentReply up(AgentContext context, AgentReply said, String screen, One input) {
        if (said.isRefused() || Boolean.TRUE.equals(input.stay())) return said;
        MapRules rules;
        try {
            rules = FxCall.call(() -> ScreenMapRead.rules(context.services()));
        } catch (IllegalStateException busy) {
            return said;
        }
        boolean stays = !rules.done(screen) || rules.map().screen(screen).filter(ScreenShape::overlay).isPresent();
        Optional<String> to = stays ? Optional.empty()
                : rules.nextToExplore(Optional.of(screen)).filter(c -> !c.equals(screen));
        Optional<ToolReach> reach = ToolReach.of(context);
        if (to.isEmpty() || reach.isEmpty()
                || ActTools.desktopRefusal(context, reach.get().hands(), input.desktop()).isPresent()) {
            return said;
        }
        // The walk itself is a run's, over the map as a run evaluates it.
        ScreenGraph graph;
        try {
            graph = FxCall.call(() -> ScreenBook.read(context.services()));
        } catch (IllegalStateException busy) {
            return said;
        }
        ScreenWalk.Result walked = closing(context, graph, reach.get()).go(to.get(),
                screen);
        seen(graph, walked.at());
        if (walked.arrived()) retakeShot(context, reach.get(), graph, walked.at());
        String back = rules.map().shown(to.get());
        String left = rules.map().shown(screen);
        return said.and(AgentReply.text(walked.arrived()
                ? "Nothing left to try on " + left + ": went to " + back + ", the next screen to explore (the "
                + "shallowest with inputs left). Anything on " + left + " not cut yet (a tab's buttons, a list's far "
                + "end): go_to_screen " + left + ", cut it with screen " + left + " and try it."
                : "Nothing left to try on " + left + ", but the way to " + back + ", the next screen to explore, "
                + "failed: " + walked.why() + " Look where the game is (which_screen)."));
    }

    /** The most a marker's pixels may differ on average, out of 255, for it to have stayed put. */
    private static final int STILL = 8;

    /** The share of the frame a change spans for the screen under it to have stayed: all over, as a zoom moves it. */
    private static final double ALL_OVER = 0.8;

    /**
     * Whether a screen stayed through a change {@code changed} spanning all of it: each of its picture
     * {@code markers} {@code found} on {@code after} over pixels {@code before} had too, and none it never shows found.
     * Photo's zoom moved the whole island under its shutter, and try_input recorded a new screen (2026-11-02). A window
     * over the screen dims its markers, a panel opened beside them spans only a part, and a full screen hides them.
     * Its buttons are not compared: Photo's slider knob ran from its + to its - on each zoom. False when words or
     * elements tell it, which are read, not compared.
     */
    static boolean stayed(Markers markers, Function<String, Optional<Rect>> found, BufferedImage before,
                          BufferedImage after, Rect changed) {
        if (markers.shown().isEmpty() || !markers.texts().isEmpty() || !markers.elements().isEmpty()
                || !markers.picked().isEmpty() || before == null || after == null || changed == null
                || before.getWidth() != after.getWidth() || before.getHeight() != after.getHeight()
                || (double) changed.width() * changed.height() < ALL_OVER * after.getWidth() * after.getHeight()) {
            return false;
        }
        if (markers.absent().stream().anyMatch(p -> found.apply(p.id()).isPresent())) return false;
        for (ImageTemplate marker : markers.shown()) {
            Optional<Rect> at = found.apply(marker.id());
            if (at.isEmpty() || !samePixels(before, after, middle(at.get()))) return false;
        }
        return true;
    }

    /**
     * The middle half of {@code box}, a quarter off each side: what a marker shows of itself. Photo's round shutter
     * showed the island at its box's corners and through its ring, and the zoom moved it (2026-11-02).
     */
    private static Rect middle(Rect box) {
        return new Rect(box.x() + box.width() / 4, box.y() + box.height() / 4, Math.max(1, box.width() / 2),
                Math.max(1, box.height() / 2));
    }

    /** Whether {@code box} differs between the two frames by at most {@link #STILL} a channel on average. */
    private static boolean samePixels(BufferedImage before, BufferedImage after, Rect box) {
        int x0 = Math.max(0, box.x());
        int y0 = Math.max(0, box.y());
        int x1 = Math.min(before.getWidth(), box.x() + box.width());
        int y1 = Math.min(before.getHeight(), box.y() + box.height());
        if (x1 <= x0 || y1 <= y0) return false;
        long diff = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int a = before.getRGB(x, y);
                int b = after.getRGB(x, y);
                diff += Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) + Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF))
                        + Math.abs((a & 0xFF) - (b & 0xFF));
            }
        }
        return diff <= (long) STILL * 3 * (x1 - x0) * (y1 - y0);
    }

    /** Where a run would find {@code picture} on {@code frame}; empty when it would not. */
    private static Optional<Rect> foundOn(AgentContext context, String picture, BufferedImage frame) {
        Optional<Path> resources = Frames.resources(context);
        Optional<String> base = resources.flatMap(r -> Frames.picture(r, picture));
        if (base.isEmpty()) return Optional.empty();
        MatchResult match = LookTools.best(context, resources.get(), base.get(), frame);
        return match.isFound() && match.confidence() >= Frames.confidence(context.services())
                ? Optional.of(match.rect()) : Optional.empty();
    }

    /** A walk over {@code graph} that goes, its ways back with no input clicking the bot's close button. */
    private static ScreenWalk closing(AgentContext context, ScreenGraph graph, ToolReach reach) {
        return new ScreenWalk(graph.withClose(close(context)), reach, STEP_MS, null);
    }

    /**
     * The game's usual close button, the bot's picture {@value ScreenGraph#CLOSE}, as a way back with none tries it
     * first.
     */
    private static Button close(AgentContext context) {
        if (!ActTools.exists(context, ScreenGraph.CLOSE)) return null;
        try {
            return FxCall.call(() -> Button.of(ScreenBook.picture(context.services(), ScreenGraph.CLOSE)));
        } catch (IllegalStateException busy) {
            return null;
        }
    }

    /**
     * {@code screen}'s field {@code field} as a way in, through the copy {@code pick} names (null: the first), needing
     * the look {@code look} of its button (null: any).
     */
    private static Way way(String screen, String field, ButtonState look, Pick pick) {
        Way way = Way.of(BotConstants.input(screen, field)).pick(pick);
        return look == null ? way : way.whenLooks(look);
    }

    /** {@code took} as a screen's {@code takes}: null for no time measured. */
    private static Duration measured(Duration took) {
        return took.isZero() ? null : took;
    }

    /**
     * {@code base}, which opened a screen the map has not: added below the others, owing its marker, and showing
     * within {@code took}, the time it took to settle.
     */
    private static AgentReply opened(AgentContext context, ScreenGraph graph, String screen, String field, Input base,
                                     ButtonState look, Pick pick, String child, BufferedImage frame, Duration took) {
        StudioServices services = context.services();
        String constant = ScreenBook.constantFor(graph, child);
        String shot = ScreenShots.fresh(FxCall.call(() -> ScreenMapRead.shape(services)), constant, null);
        MapScreen made = MapScreen.of(Setup.named(child).fromWay(way(screen, field, look, pick)).takes(measured(took))
                .shot(shot));
        // Tried again, what it did before goes: the way it opens is what it does now.
        Optional<String> failed = write(() -> ScreenEdits.editParts(services, screen, s -> s.withInput(field,
                base.untried())));
        if (failed.isPresent()) return unwritten(failed.get());
        // After it, never with it: the way in names the field, which may be new.
        failed = write(() -> ScreenBook.add(services, constant, made));
        if (failed.isPresent()) return inPart(graph, screen, field, child + " could not be added", failed.get());
        // A draft: the frame right after the click may be the way there (Firestone's Arena replay kept its VS
        // splash, 2026-10-16). The marker's cut replaces it with the frame the marker was cut from.
        ScreenShots.inResources(services.resourcesDir(), shot).ifPresent(file -> ScreenShots.write(file, frame));
        String from = graph.shown(screen);
        return AgentReply.text("Opened " + child + ", added to the map as Screens." + constant + ", reached from "
                        + from + " by " + field + (pick == null ? "" : " " + pick.label()) + "; it owes its marker. Screens' 🧩 Elements groups the "
                        + "pictures it names under it. Before leaving it, "
                        + "from the screenshot below: crop_pictures with screen " + child + " and marker set a part "
                        + "only this screen shows, then with screen " + child + " every input on it (each button, "
                        + "icon, tab, toggle, arrow and list, and its close button); what cannot be cut now, "
                        + "write_notes with screen " + child + " and owes. Then go_to_screen " + from + " and try its "
                        + "next input: Discovery is breadth first, so " + child + "'s inputs are tried once the "
                        + "screens above it are finished (read_guide names the next screen to explore).")
                .and(LookTools.screenshot(new LookTools.Shot(null, null, null, null, null, null), context));
    }

    /**
     * {@code base}, the field {@code field} of {@code screen}, led to {@code known}, mapped already:
     * its way back, told by what {@code before} showed, or another way into {@code known}; a screen above
     * {@code screen} in the tree is no screen it opens, so the input says it leaves. A way into {@code known} gives it
     * {@code took}, the time it took to settle, while it says no time of its own.
     */
    private static AgentReply reached(StudioServices services, ScreenGraph graph, String screen, String field,
                                      Input base, ButtonState look, Pick pick, String known, Shown before,
                                      Duration took) {
        String to = graph.shown(known);
        MapScreen target = graph.screens().get(known);
        boolean up = goesBack(graph, screen, known, before);
        Optional<ScreenGraph.Edge> back = graph.backOf(screen).filter(edge -> edge.via() != null);
        if (up && back.isPresent() && !graph.isBack(screen, field)) {
            // A Confirm that also goes back is an input of its own: the close button stays the way back (Rooms,
            // 2026-10-15).
            return noted(services, screen, field, base.leaving(), "leaves for " + to + "; the way back stays "
                    + back.get().label(), false);
        }
        if (up) {
            Optional<String> failed = write(() -> ScreenEdits.editParts(services, screen,
                    s -> s.withInput(field, base.untried())
                            .setup(x -> x.back(BotConstants.input(screen, field)))));
            return failed.map(MapTools::unwritten).orElseGet(() -> noted(services, screen, field, null,
                    "its way back to " + to, false));
        }
        if (graph.above(screen).contains(known)) {
            return noted(services, screen, field, base.leaving(), "leaves for " + to + ", which this screen is "
                    + "reached through", false);
        }
        // A way taken whatever the button looks covers each look; one needing a look covers only that look.
        boolean already = graph.leads(screen, field).stream().anyMatch(lead -> lead.to().equals(known)
                && (lead.state() == null || lead.state().equals(look)) && Objects.equals(lead.pick(), pick));
        Optional<String> failed = write(() -> ScreenEdits.editParts(services, screen, s -> s.withInput(field,
                base.untried())));
        if (failed.isPresent()) return unwritten(failed.get());
        // After it, never with it: the way in names the field, which may be new.
        failed = write(() -> already && target.setup().takes() != null ? Optional.empty()
                : ScreenEdits.editSetup(services, known, x -> {
                    Duration takes = measured(took);
                    Expr<Setup> timed = target.setup().takes() != null || takes == null ? x
                            : SetupExprs.value(x, Setup::takes,SetupExprs.plain(takes));
                    if (already) return timed;
                    return SetupExprs.ways(services, timed, s -> {
                        // An overlay no way reached yet hangs from the screen that opened it now.
                        if (target.isOverlay() && s.ways().isEmpty()) return s.fromWay(way(screen, field, look, pick));
                        List<Way> ways = new ArrayList<>(s.alsoFrom());
                        ways.add(way(screen, field, look, pick));
                        return s.alsoFrom(ways);
                    });
                }));
        if (failed.isPresent()) {
            return inPart(graph, screen, field, (already ? "the time " + to + " takes to show"
                    : "the way into " + to) + " could not be written", failed.get());
        }
        return noted(services, screen, field, null, "opens " + to + ", mapped already: a way into it", false);
    }

    /**
     * Writes {@code now} as {@code screen}'s field {@code field} (none: nothing written), then says what the screen
     * still holds; {@code ask} asks, as its last input goes, about inputs never cut.
     */
    private static AgentReply noted(StudioServices services, String screen, String field, Input now, String did,
                                    boolean ask) {
        if (now != null) {
            Optional<String> failed = write(() -> ScreenEdits.editParts(services, screen, s -> s.withInput(field, now)));
            if (failed.isPresent()) return unwritten(failed.get());
        }
        String what = field;
        MapRules rules;
        try {
            rules = FxCall.call(() -> ScreenMapRead.rules(services));
        } catch (IllegalStateException busy) {
            return AgentReply.text("Noted: tried " + what + ", " + did + ". Studio did not answer when the map was "
                    + "read again: read_guide says what is left.");
        }
        String name = rules.map().shown(screen);
        List<String> left = rules.left(screen);
        return AgentReply.text("Noted in " + name + ": tried " + what + ", " + did + "." + (left.isEmpty()
                ? " Every input cut on it is tried" + rules.shape(screen).map(s -> s == ScreenGraph.Shape.MENU
                ? ": a menu." : ": an activity.").orElse(".")
                + (rules.done(screen) ? "" : " " + name + " is not done until it is all cut: once every input on "
                + "it is cut, write_notes with screen " + name + " and allCut true.")
                + (ask ? " Before leaving " + name + ": was every list and panel on it scrolled to both ends "
                + "(try_input with scroll), every tab opened, every toggle flipped, every arrow paged? Each one "
                + "that was not: crop_pictures it with screen " + name + " and try it." : "")
                : " Untried: " + String.join(", ", left) + "."));
    }

    /** Where crop_pictures notes a cut: a screen of the map, or the one it starts; else why it cannot. */
    record Placing(String constant, String name, boolean starts, boolean overlay, String refusal) {
        static Placing refused(String why) {
            return new Placing(null, null, false, false, why);
        }
    }

    /**
     * The screen {@code typed} names for a cut. A marker cut for a screen the map lacks starts it when the map has no
     * screen yet (the first, Home) or when it is an {@code overlay}; any other screen is added by try_input. A
     * marker cut as an {@code overlay}'s for a screen the map has makes it one.
     */
    static Placing placing(StudioServices services, String typed, boolean marker, boolean overlay) {
        if (!isName(typed)) return Placing.refused(plainName());
        // Read as written, and a class that will not read refused: a screen added to it would write blind.
        MapRules rules = FxCall.call(() -> ScreenMapRead.writtenRules(services));
        MapShape map = rules.map();
        Optional<String> found = map.named(typed);
        if (found.isPresent()) {
            boolean becomes = marker && overlay && !map.screens().get(found.get()).overlay();
            Optional<String> refused = becomes ? ScreenEdits.overlayRefused(rules, found.get()) : Optional.empty();
            if (refused.isPresent()) return Placing.refused(refused.get() + " Nothing was saved.");
            return new Placing(found.get(), map.shown(found.get()), false, becomes, null);
        }
        boolean first = map.screens().values().stream().allMatch(ScreenShape::overlay);
        if (marker && (overlay || first)) {
            return new Placing(ScreenBook.constantFor(map, typed), typed, true, overlay, null);
        }
        return Placing.refused("No screen " + typed + " in the bot's Screens: " + (first ? "the first screen starts "
                + "the map with its marker, marker set." : "try_input adds a screen when an input opens it; a window "
                + "that opens by itself starts with its marker cut with overlay true.") + " Nothing was saved.");
    }

    /**
     * Notes the picture {@code picture}, just cut, on the screen {@code at} names: the screen it starts, its marker,
     * its way back, or an input untried until try_input tries it ({@code sometimes}: one that comes and goes). Says
     * where.
     */
    static String noteCut(StudioServices services, Placing at, String picture, Mark marker, boolean back,
                          boolean sometimes) {
        return noteCut(services, at, picture, marker, back, sometimes, Look.NONE);
    }

    /**
     * What a picture cut is to what tells its screen apart. A screen shows where all its markers are found and none of
     * its absent pictures is: one picture is not always unique (Rarity's title scored 0.80 on Upgrade, tabs share
     * their window, 2026-10-16).
     */
    enum Mark {
        /** One of the markers this call cuts, which together replace the screen's set. */
        SET,
        /** A marker added to the set the screen has. */
        ADD,
        /** A picture the screen never shows, where another screen like it does. */
        ABSENT;

        /** Whether it is a marker, shown, not an absent picture. */
        boolean shown() {
            return this != ABSENT;
        }
    }

    /** {@code list} with {@code cut}, which it holds once. */
    private static List<ImageTemplate> with(List<ImageTemplate> list, ImageTemplate cut) {
        if (list.stream().anyMatch(p -> p.id().equals(cut.id()))) return list;
        List<ImageTemplate> more = new ArrayList<>(list);
        more.add(cut);
        return more;
    }

    /** {@code set} as {@code mark} changes it by {@code cut}: replaced, added to, or given an absent picture. */
    private static Markers marked(Markers set, Mark mark, ImageTemplate cut) {
        return switch (mark) {
            // In place of every picture telling it, a button found by its looks too.
            case SET -> new Markers(List.of(cut), set.absent(), set.texts(), set.elements(), set.picked(), List.of(),
                    set.absentTexts(), set.absentElements());
            case ADD -> set.withPictures(with(set.shown(), cut), set.absent());
            case ABSENT -> set.withPictures(set.shown(), with(set.absent(), cut));
        };
    }

    /** {@code screen}'s markers and absent pictures, read from the map; empty while the map lacks it. */
    static Optional<Markers> markers(StudioServices services, String typed) {
        try {
            MapRules rules = FxCall.call(() -> ScreenMapRead.rules(services));
            return rules.map().named(typed).map(rules::markers);
        } catch (IllegalStateException busy) {
            // FxCall's: Studio did not answer.
            return Optional.empty();
        }
    }

    /**
     * After {@code typed}'s markers were written: when another screen's shot shows them too, they are put back as
     * {@code before} and said so, with what would tell the two apart; blank when they tell it alone. Checked once the
     * whole set is written: two pictures that each show elsewhere may show together nowhere else.
     */
    static String unique(StudioServices services, String typed, Markers before) {
        ScreenGraph graph;
        try {
            graph = FxCall.call(() -> ScreenBook.read(services));
        } catch (IllegalStateException busy) {
            return "";
        }
        Optional<String> constant = ScreenBook.find(graph, typed);
        if (constant.isEmpty()) return "";
        // Read as before was ({@link #markers}), off the Java, so the two compare alike.
        Optional<Markers> written = markers(services, constant.get());
        if (written.isEmpty() || written.get().same(before)) return "";
        Markers now = written.get();
        Optional<MapAudit.Clash> clash = MapAudit.newClash(services.resourcesDir(), MapAudit.confidence(services),
                MapAudit.cuts(services, graph), graph, constant.get(), now, before);
        if (clash.isEmpty()) return "";
        Optional<String> failed = FxCall.call(() -> ScreenEdits.editParts(services, constant.get(),
                s -> graph.toldBy(constant.get(), s, before)));
        String name = graph.shown(constant.get());
        return " But " + clashSaid(graph, constant.get(), now, clash.get()) + (failed.isPresent() ? " Putting " + name
                + "'s markers back failed: " + failed.get() : " " + name + " keeps " + before.said() + "; the "
                + "pictures stay saved.");
    }

    /** That {@code set} of {@code constant} shows on {@code clash}'s screen too, and what would tell the two apart. */
    static String clashSaid(ScreenGraph graph, String constant, Markers set, MapAudit.Clash clash) {
        String other = graph.shown(clash.screen());
        String name = graph.shown(constant);
        return set.said() + " shows on " + other + "'s shot too, so a run would take " + other + " for " + name
                + ". Add a marker only " + name + " shows (marker add), or " + (clash.apart().isEmpty() ? "one of "
                + other + "'s that " + name + " never shows" : String.join(" or ", clash.apart()) + ", which " + name
                + "'s shot does not show,") + " as absent (marker absent).";
    }

    /**
     * How a cut is noted beyond marker, back and sometimes: another look of the input {@code variantOf} names, and
     * for one that comes and goes, the bot's method saying when it is there, {@code Firestone::eventOn}; and the look
     * of the screen it belongs to, {@code Halloween}, as that look's marker or an input only it has. {@code condition}
     * is that method as the host found it, null with no {@code when}.
     */
    record Look(String variantOf, ButtonState state, String when, BooleanSupplier condition, String screenLook) {
        static final Look NONE = new Look(null, null, null, null, null);
    }

    /** As above, the cut also noted as {@code look} says. */
    static String noteCut(StudioServices services, Placing at, String picture, Mark mark, boolean back,
                          boolean sometimes, Look look) {
        if (look.variantOf() != null) return noteVariant(services, at, picture, look);
        if (look.screenLook() != null) return noteScreenLook(services, at, picture, mark, sometimes, look);
        boolean marker = mark != null;
        try {
            return FxCall.call(() -> {
                ImageTemplate cut = ScreenBook.picture(services, picture);
                if (at.starts()) {
                    Setup setup = Setup.named(at.name());
                    MapScreen added = MapScreen.of(at.overlay() ? setup.overlay() : setup);
                    Optional<String> failed = ScreenBook.add(services, at.constant(),
                            added.withMark(added.fieldFor(cut.id()),
                            com.botmaker.sdk.api.screens.Mark.of(cut)));
                    return failed.map(why -> " It could not be added to the map: " + why).orElse(" Added "
                            + at.name() + " to the map as Screens." + at.constant() + ", this its marker"
                            + (at.overlay()
                            ? "; an overlay: cut its close button with back true, as a walk presses a key last."
                            : ": the map's first screen. Cut every input on it with screen " + at.name() + "."));
                }
                ScreenGraph graph = ScreenBook.read(services);
                MapScreen screen = graph.screens().get(at.constant());
                if (screen == null) return " " + at.name() + " is no longer in the map, so it was not noted.";
                Markers set = Markers.of(screen);
                if (mark == Mark.ABSENT && set.shown().stream().anyMatch(p -> p.id().equals(cut.id()))) {
                    return " " + at.name() + " has " + cut.id() + " as a marker: it cannot be one it never shows too.";
                }
                if (mark == Mark.ADD && set.absent().stream().anyMatch(p -> p.id().equals(cut.id()))) {
                    return " " + at.name() + " has " + cut.id() + " as a picture it never shows: edit_map remove_marker "
                            + "it first.";
                }
                Markers now = marker ? marked(set, mark, cut) : set;
                if (marker && now.same(set)) {
                    return " " + at.name() + " is told by " + ScreenEdits.toldSaid(screen, set) + " already.";
                }
                // A set replaced by one picture is said: it loses what told the screen apart. Its selected tab's looks
                // stay the tab's, so they are none of what it loses.
                Markers own = ScreenEdits.ownMarkers(screen, set);
                String was = mark == Mark.SET && own.any() ? own.ids() : null;
                Optional<String> lookOf = screen.inputs().entrySet().stream()
                        .filter(e -> e.getValue() instanceof Button b && b.looks().stream()
                                .anyMatch(v -> v.picture().id().equals(cut.id())))
                        .map(Map.Entry::getKey).findFirst();
                if (lookOf.isPresent()) return " " + at.name() + " has it as a look of " + lookOf.get() + ".";
                Optional<String> had = buttonOf(screen, cut);
                boolean says = look.when() != null;
                if (!marker && !back && had.isPresent()
                        && (!sometimes || screen.inputs().get(had.get()).isOccasional() && !says)) {
                    return " " + at.name() + " has it as an input already.";
                }
                // An input seen to come and go is marked so in place.
                Optional<String> failed = ScreenEdits.editParts(services, at.constant(), s -> marker
                        ? at.overlay() ? graph.toldBy(at.constant(), s, now).setup(x -> x.overlay().backTo(null))
                        : graph.toldBy(at.constant(), s, now)
                        : back ? asBack(s, at.constant(), had.orElse(null), cut)
                        : had.isPresent() ? s.withInput(had.get(), brought(s.inputs().get(had.get()).occasional(), look))
                        : s.withInput(s.fieldFor(cut.id()), sometimes ? brought(Button.of(cut).occasional(), look)
                        : Button.of(cut)));
                if (failed.isPresent()) return " It could not be noted in " + at.name() + ": " + failed.get();
                String window = at.overlay() ? "; an overlay now, a window over a screen" : "";
                String off = at.overlay() && screen.setup().backTo() != null ? ScreenEdits.BACK_TO_OFF : "";
                return " Noted in " + at.name() + (mark == Mark.SET ? " as its marker" + (was == null || was.equals(
                        cut.id()) ? "" : ", in place of " + was + " (marker add adds to the set instead)")
                        + window + "."
                        + off
                        : mark == Mark.ADD ? " as one of its markers, told by " + ScreenEdits.toldSaid(screen, now)
                        + window + "." + off
                        : mark == Mark.ABSENT ? " as a picture it never shows, told by "
                        + ScreenEdits.toldSaid(screen, now) + "."
                        : back ? " as its way back." : sometimes ? " as an input that comes and goes: "
                        + "try_input it while it shows." : " as untried: try_input it before leaving " + at.name() + ".");
            });
        } catch (IllegalStateException busy) {
            return " It could not be noted in " + at.name() + ": " + busy.getMessage();
        }
    }

    /**
     * {@code screen} with {@code cut}, its button {@code field} (null: a new one), as its way back: a field of its own,
     * untried, that its setup names.
     */
    private static MapScreen asBack(MapScreen screen, String constant, String field, ImageTemplate cut) {
        String name = field != null ? field : screen.fieldFor(cut.id());
        Input button = field != null ? screen.inputs().get(field).untried() : Button.of(cut);
        return screen.withInput(name, button).setup(x -> x.back(BotConstants.input(constant, name)));
    }

    /** The field of {@code screen}'s button clicking {@code picture}; empty when it has none. */
    static Optional<String> buttonOf(MapScreen screen, ImageTemplate picture) {
        return screen.inputs().entrySet().stream()
                .filter(e -> e.getValue() instanceof Button b && b.picture() != null
                        && b.picture().id().equals(picture.id()))
                .map(Map.Entry::getKey).findFirst();
    }

    /** {@code input} with the method saying when it is there, as {@code look} names it; none keeps what it had. */
    private static Input brought(Input input, Look look) {
        return look.condition() == null ? input : input.when(look.condition());
    }

    /** {@code picture}, just cut, noted as another look of the input {@code look} names on the screen {@code at}. */
    private static String noteVariant(StudioServices services, Placing at, String picture, Look look) {
        if (at.starts()) return " " + at.name() + " is not in the map yet, so it has no input to give a look to.";
        try {
            return FxCall.call(() -> {
                ImageTemplate cut = ScreenBook.picture(services, picture);
                MapScreen screen = ScreenBook.read(services).screens().get(at.constant());
                if (screen == null) return " " + at.name() + " is no longer in the map, so it was not noted.";
                Optional<String> of = screen.inputs().entrySet().stream()
                        .filter(e -> e.getValue() instanceof Button b && b.allLooks().stream()
                                .anyMatch(v -> v.picture().id().equalsIgnoreCase(look.variantOf().strip())))
                        .map(Map.Entry::getKey).findFirst();
                if (of.isEmpty()) {
                    List<String> pictures = screen.inputs().values().stream()
                            .flatMap(input -> input instanceof Button b ? b.allLooks().stream() : Stream.empty())
                            .map(v -> v.picture().id()).toList();
                    return " " + at.name() + " has no input " + look.variantOf() + ": cut that button with screen "
                            + at.name() + " first, then this as its look. Its buttons' pictures: "
                            + (pictures.isEmpty() ? "none" : String.join(", ", pictures)) + ".";
                }
                Optional<String> undeclared = BotStates.declare(services.pluginValues(), look.state());
                if (undeclared.isPresent()) {
                    return " " + look.state().id() + " could not be added to States: " + undeclared.get();
                }
                Button was = (Button) screen.inputs().get(of.get());
                if (was.unlike().stream().anyMatch(t -> t.id().equals(cut.id()))) {
                    return " " + of.get() + " is unlike " + cut.id() + ": a look-alike is no look of it. Clear it "
                            + "from unlike (set_input) first.";
                }
                Expr<com.botmaker.sdk.api.screens.Look> added = Expr.call(com.botmaker.sdk.api.screens.Look::of,
                        SdkExprs.picture(services, cut.id()), Expr.of(look.state()));
                Optional<String> failed = ScreenBook.edit(services, at.constant(), ScreenEdits.inputOf(at.constant(),
                        of.get(), Button.class, x -> InputExprs.withLook(x, added)));
                if (failed.isPresent()) return " It could not be noted in " + at.name() + ": " + failed.get();
                String label = look.state().id();
                return " Noted in " + at.name() + " as the " + label + " look of " + of.get() + ": one input, "
                        + "found by any of its looks" + (look.state().blocks() ? ", never pressed while it "
                        + "looks so." : ". When this look leads elsewhere, try_input it by this picture: the way it "
                        + "opens names the look.");
            });
        } catch (IllegalStateException busy) {
            return " It could not be noted in " + at.name() + ": " + busy.getMessage();
        }
    }

    /**
     * {@code picture}, just cut, noted on the look {@code look} names of the screen {@code at}: that look's marker, or
     * an input only it has (one that comes and goes as {@code sometimes} says). The look is added when new. With a
     * marker, the method {@code look} names says when the screen looks so: {@code Firestone::halloween}.
     */
    private static String noteScreenLook(StudioServices services, Placing at, String picture, Mark mark,
                                         boolean sometimes, Look look) {
        boolean marker = mark != null;
        if (at.starts()) return " " + at.name() + " is not in the map yet: cut its own marker first, then its looks.";
        String name = look.screenLook().strip();
        try {
            return FxCall.call(() -> {
                ImageTemplate cut = ScreenBook.picture(services, picture);
                MapScreen screen = ScreenBook.read(services).screens().get(at.constant());
                if (screen == null) return " " + at.name() + " is no longer in the map, so it was not noted.";
                ScreenVariant was = screen.variants().stream().filter(v -> v.name().equalsIgnoreCase(name)).findFirst()
                        .orElse(ScreenVariant.named(name));
                // An input only the look shows is a field of the screen, the look naming it.
                Input input = sometimes ? brought(Button.of(cut).occasional(), look) : Button.of(cut);
                String field = buttonOf(screen, cut).orElseGet(() -> screen.fieldFor(cut.id()));
                Markers set = marker ? marked(Markers.of(was), mark, cut) : Markers.of(was);
                ScreenVariant told = was.markers(set.shown()).absent(set.absent());
                ScreenVariant marked = look.condition() == null ? told : told.when(look.condition());
                List<Input> named = new ArrayList<>(was.inputs());
                if (!named.contains(BotConstants.input(at.constant(), field))) {
                    named.add(BotConstants.input(at.constant(), field));
                }
                ScreenVariant now = marker ? marked : was.inputs(named);
                boolean declared = marker || screen.input(field).isPresent();
                Optional<String> failed = ScreenBook.edit(services, at.constant(), fields -> ScreenEdits
                        .setupOf(at.constant(), x -> SetupExprs.look(x, now)).apply(fields)
                        .or(() -> declared ? Optional.empty()
                                : ScreenEdits.partsOf(services, at.constant(), Map.of(field, input)).apply(fields)));
                if (failed.isPresent()) return " It could not be noted in " + at.name() + ": " + failed.get();
                return " Noted in " + at.name() + "'s look " + was.name() + (marker ? " as what tells it apart, "
                        + set.said() + (look.when() == null ? "." : ", shown while " + look.when() + " answers true.")
                        : " as an input only it has, untried: try_input it while " + was.name() + " shows.");
            });
        } catch (IllegalStateException busy) {
            return " It could not be noted in " + at.name() + ": " + busy.getMessage();
        }
    }

    /**
     * not_a_screen: the screen removed, and each way into it ({@code from} and {@code alsoFrom}) recorded on the screen
     * it leaves as {@link Input#tried}: one left as a way would bring the screen back as soon as it is tried again.
     */
    static AgentReply notAScreen(Mistake mistake, AgentContext context) {
        StudioServices services = context.services();
        if (services == null || services.projectDir() == null) return AgentReply.refused(Frames.noProject());
        try {
            // Read as written, and a class that will not read refused: the screen is taken out of it.
            MapRules rules = FxCall.call(() -> ScreenMapRead.writtenRules(services));
            MapShape map = rules.map();
            Optional<String> found = mistake.screen() == null ? Optional.empty() : map.named(mistake.screen().strip());
            if (found.isEmpty()) return AgentReply.refused("No screen " + mistake.screen() + " in the bot's Screens.");
            String constant = found.get();
            ScreenShape screen = map.screens().get(constant);
            List<BotConstants.InputName> entrances = screen.ways().stream().flatMap(way -> way.via().stream())
                    // A group's input is the group's: nothing of a screen's is set tried for it.
                    .flatMap(at -> at.screen().map(s -> new BotConstants.InputName(s, at.part().field())).stream())
                    .filter(n -> !n.screen().equals(constant) && map.screens().containsKey(n.screen())).toList();
            if (screen.overlay() || entrances.isEmpty()) {
                return AgentReply.refused(map.shown(constant) + " was not opened by an input: nothing to take back.");
            }
            List<String> after = map.screens().keySet().stream()
                    .filter(c -> !c.equals(constant) && rules.opensFrom(c).contains(constant)).toList();
            if (!after.isEmpty()) {
                return AgentReply.refused(String.join(", ", after.stream().map(map::shown).toList())
                        + " is reached from " + map.shown(constant) + ": it stays.");
            }
            // Its ways in noted first: one refused leaves the screen on the map, not gone with half its ways tried.
            Optional<String> failed = FxCall.call(() -> ScreenBook.step(services, "Take " + map.shown(constant)
                    + " off the map", () -> {
                for (BotConstants.InputName in : entrances) {
                    Optional<String> refused = ScreenBook.edit(services, in.screen(), ScreenEdits.inputOf(in.screen(),
                            in.field(), Input.class, InputExprs::tried));
                    if (refused.isPresent()) return refused;
                }
                return ScreenEdits.dropWaysUp(services, rules, constant)
                        .or(() -> ScreenBook.remove(services, constant));
            }));
            if (failed.isPresent()) return unwritten(failed.get());
            ScreenShots.remove(services.resourcesDir(), screen);
            return AgentReply.text(map.shown(constant) + " is off the map; " + String.join(", ", entrances.stream()
                    .map(in -> in.field() + " is noted in " + map.shown(in.screen())).toList())
                    + " as changing it in place.");
        } catch (IllegalStateException busy) {
            return AgentReply.refused("Studio did not hand over the bot's Screens: " + busy.getMessage());
        }
    }

    /**
     * Notes {@code back}, {@code inputs} and {@code sometimes}, pictures the bot has, on the screen {@code at} names, in
     * one write of it: a write per picture took 11 s for 25 (2026-10-15). Each one noted is said in {@code noted}.
     * Empty, or why the screen could not be written.
     */
    static Optional<String> noteAll(StudioServices services, Placing at, String back, List<String> inputs,
                                    List<String> sometimes, List<String> noted) {
        if (back == null && inputs.isEmpty() && sometimes.isEmpty()) return Optional.empty();
        return FxCall.call(() -> ScreenEdits.editParts(services, at.constant(), s -> {
            MapScreen now = s;
            if (back != null) {
                ImageTemplate cut = ScreenBook.picture(services, back);
                now = asBack(now, at.constant(), buttonOf(now, cut).orElse(null), cut);
                noted.add(back + ": its way back");
            }
            for (String picture : inputs) {
                ImageTemplate cut = ScreenBook.picture(services, picture);
                if (buttonOf(now, cut).isPresent()) noted.add(picture + ": an input already");
                else {
                    now = now.withInput(now.fieldFor(cut.id()), Button.of(cut));
                    noted.add(picture + ": untried");
                }
            }
            for (String picture : sometimes) {
                ImageTemplate cut = ScreenBook.picture(services, picture);
                Optional<String> had = buttonOf(now, cut);
                now = had.isPresent() ? now.withInput(had.get(), now.inputs().get(had.get()).occasional())
                        : now.withInput(now.fieldFor(cut.id()), Button.of(cut).occasional());
                noted.add(picture + ": comes and goes");
            }
            return now;
        }));
    }

    /**
     * Gives each button of {@code constant} whose picture {@code verdicts} names that verdict, in one write of it; the
     * pictures with no button there are said in {@code missed}. Empty, or why the screen could not be written.
     */
    static Optional<String> judgeAll(StudioServices services, String constant, Map<String, Verdicts.Read> verdicts,
                                     List<String> missed) {
        if (verdicts.isEmpty()) return Optional.empty();
        return FxCall.call(() -> {
            MapScreen on = ScreenBook.read(services).screens().get(constant);
            if (on == null) return Optional.of("Screens." + constant + " is gone, so it is left as it is.");
            // Each judged button's own calls rewritten, a spent fact by the bot's method reference.
            return ScreenBook.edit(services, constant, written -> {
                for (Map.Entry<String, Verdicts.Read> one : verdicts.entrySet()) {
                    Optional<String> field = buttonOf(on, ScreenBook.picture(services, one.getKey()));
                    if (field.isEmpty()) {
                        missed.add(one.getKey());
                        continue;
                    }
                    Optional<String> refused = ScreenEdits.inputOf(constant, field.get(), Input.class,
                            one.getValue()::write).apply(written);
                    if (refused.isPresent()) return refused;
                }
                return Optional.empty();
            });
        });
    }

    /** What {@link #noteAll} noted on {@code name}, said on a line of its own; empty when nothing was. */
    static String noted(String name, List<String> noted, boolean inputs) {
        return noted.isEmpty() ? "" : "\nNoted in " + name + ": " + String.join("; ", noted) + "."
                + (inputs ? " try_input each untried one before leaving " + name + "; one that comes and goes while it "
                + "shows." : "");
    }

    /** place_pictures: the marker first, which may start the screen, then the way back, then the inputs. */
    static AgentReply placePictures(Places places, AgentContext context) {
        StudioServices services = context.services();
        if (services == null || services.projectDir() == null) return AgentReply.refused(Frames.noProject());
        if (places.screen() == null || places.screen().isBlank()) return AgentReply.refused("Give the screen.");
        String screen = places.screen().strip();
        boolean overlay = Boolean.TRUE.equals(places.overlay());
        if (overlay && places.marker() == null) return AgentReply.refused("overlay goes with marker.");
        List<String> inputs = places.pictures() == null ? List.of() : places.pictures();
        List<String> sometimes = places.sometimes() == null ? List.of() : places.sometimes();
        List<String> all = new ArrayList<>(inputs);
        all.addAll(sometimes);
        if (places.marker() != null) all.add(places.marker());
        if (places.back() != null) all.add(places.back());
        if (all.isEmpty()) return AgentReply.refused("Give a marker, a way back, pictures or sometimes.");
        try {
            List<String> missing = FxCall.call(() -> all.stream().filter(p -> !ScreenBook.exists(services, p)).toList());
            if (!missing.isEmpty()) {
                return AgentReply.refused("The bot has no picture " + String.join(", ", missing) + "; crop_pictures "
                        + "cuts a new one. Nothing was noted.");
            }
            // Each checked on the game first: one found away from its place goes on as a copy cut where it sits.
            ScreenFit.Fitted fitted = ScreenFit.fit(context, screen, all,
                    places.marker() == null ? Set.of() : Set.of(places.marker()), Set.copyOf(sometimes));
            if (!fitted.missing().isEmpty()) {
                return AgentReply.refused(String.join(", ", fitted.missing()) + (fitted.missing().size() == 1
                        ? " is" : " are") + " not on " + screen + " now: go there, or cut what it shows with "
                        + "crop_pictures. Nothing was noted.");
            }
            Optional<String> uncut = fitted.save(context);
            if (uncut.isPresent()) return AgentReply.refused("A copy was not cut: " + uncut.get() + " Nothing was noted.");
            Map<String, String> as = new HashMap<>();
            for (int i = 0; i < all.size(); i++) as.put(all.get(i), fitted.pictures().get(i));
            String marker = places.marker() == null ? null : as.get(places.marker());
            String back = places.back() == null ? null : as.get(places.back());
            List<String> plain = inputs.stream().map(as::get).toList();
            List<String> comes = sometimes.stream().map(as::get).toList();
            StringBuilder said = new StringBuilder();
            if (marker != null) {
                Placing at = placing(services, screen, true, overlay);
                if (at.refusal() != null) return AgentReply.refused(at.refusal());
                Optional<Markers> before = markers(services, screen);
                said.append(marker).append(':').append(noteCut(services, at, marker, Mark.SET, false, false));
                String clash = before.map(b -> unique(services, screen, b)).orElse("");
                said.append(clash);
                if (clash.isEmpty()) {
                    said.append(markerShot(context, screen, fitted.frame() != null ? fitted.frame()
                            : Frames.look(context).orElse(null)));
                }
            }
            Placing at = placing(services, screen, false, false);
            if (at.refusal() != null) return said.isEmpty() ? AgentReply.refused(at.refusal())
                    : AgentReply.text(said + " Nothing else was noted: " + at.refusal());
            List<String> noted = new ArrayList<>();
            Optional<String> failed = noteAll(services, at, back, plain, comes, noted);
            if (failed.isPresent()) {
                return said.isEmpty() ? unwritten(failed.get())
                        : AgentReply.text(said + " Nothing else was noted: " + failed.get());
            }
            return AgentReply.text((said + noted(at.name(), noted, !plain.isEmpty() || !comes.isEmpty())
                    + fitted.said()).strip());
        } catch (IllegalStateException busy) {
            return AgentReply.refused("Studio did not hand over the bot's Screens: " + busy.getMessage());
        }
    }

    static AgentReply goToScreen(Goal goal, AgentContext context) {
        StudioServices services = context.services();
        if (services.projectDir() == null) return AgentReply.refused(Frames.noProject());
        ScreenGraph graph;
        try {
            graph = FxCall.call(() -> ScreenBook.read(services));
        } catch (IllegalStateException busy) {
            return AgentReply.refused("Studio did not hand over the bot's Screens: " + busy.getMessage());
        }
        Optional<String> target = ScreenBook.find(graph, goal.screen());
        if (target.isEmpty()) {
            return AgentReply.refused("No screen " + goal.screen() + " in the bot's Screens. Nothing was done.");
        }
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) return AgentReply.refused(Frames.noProject());
        Optional<AgentReply> desktop = ActTools.desktopRefusal(context, reach.get().hands(), goal.desktop());
        if (desktop.isPresent()) return desktop.get();
        ScreenWalk.Result walked = closing(context, graph, reach.get()).go(target.get(),
                lastSeen);
        seen(graph, walked.at());
        if (walked.arrived()) retakeShot(context, reach.get(), graph, walked.at());
        // A way only a run types: the rest of the walk is a run's, from where this one stopped.
        if (walked.outcome() == ScreenWalk.Outcome.RUN_TYPES) {
            // The run moved the game: the next look reads where it is, with no hint of where it was.
            lastSeen = null;
            return RunWalks.walk(context, target.get(), goal.pins(), walked.why());
        }
        return AgentReply.text(WalkWords.said(graph, walked));
    }

    /**
     * The single input of {@code call} handed to a run of the bot: a field typing a parameter, given nothing to type,
     * whose way is mapped, walked by the run to the screen it opens. Empty for any other input, which the tool tries.
     */
    private static Optional<AgentReply> handedToRun(Try call, Step step, AgentContext context) {
        if (step.picture() == null || step.picture().isBlank() || ActTools.Typing.of(step.types(), step.secret()) != null
                || context.services().projectDir() == null) {
            return Optional.empty();
        }
        ScreenGraph graph;
        try {
            graph = FxCall.call(() -> ScreenBook.read(context.services()));
        } catch (IllegalStateException busy) {
            return Optional.empty();
        }
        Optional<String> screen = ScreenBook.find(graph, call.screen());
        String field = step.picture().strip();
        Optional<String> parameter = screen
                .flatMap(FxCall.call(() -> ScreenMapRead.shape(context.services()))::screen)
                .map(on -> on.parts().get(PartKey.own(field))).flatMap(InputTraits::typedParameter);
        if (parameter.isEmpty()) return Optional.empty();
        Optional<ScreenGraph.Edge> way = graph.edges().stream()
                .filter(edge -> edge.from().equals(screen.get()) && PartKey.own(field).equals(edge.input()))
                .findFirst();
        String why = graph.shown(screen.get()) + "'s " + field + " types " + parameter.get() + ", which only a run of "
                + "the bot is dealt.";
        if (way.isEmpty()) {
            return Optional.of(AgentReply.refused(why + " Give types or secret to try it now; once it leads to a "
                    + "mapped screen, go_to_screen walks through it in a run. Nothing was done."));
        }
        String to = way.get().to();
        if (to.equals(screen.get()) || graph.screen(to).filter(MapScreen::isOverlay).isPresent()) {
            return Optional.of(AgentReply.refused(why + " Its way leads to " + graph.shown(to) + ", which opens over "
                    + graph.shown(screen.get()) + ": a run walks to a screen, not through a field to the screen it "
                    + "stands on. Give types or secret to try it now. Nothing was done."));
        }
        lastSeen = null;
        return Optional.of(RunWalks.walk(context, to, call.pins(), why));
    }

    /** Which screen of the map {@code frame} shows, as which_screen says it first; empty with no map. */
    static Optional<String> where(AgentContext context, BufferedImage frame) {
        return read(context, frame).map(seen -> said(seen.graph(), seen.shown()) + seen.shown().top()
                .map(c -> looks(seen.graph(), c, seen.walk(), frame) + readings(seen.graph(), c, r -> r.isShaped()
                                ? Optional.of(rowsSaid(seen.reach().rows(r, frame))) : seen.reach().readout(r, frame),
                        area -> whyNothing(area, frame, seen.reach()::find))).orElse(""));
    }

    /**
     * What {@code shown} is, in words: {@code On Mailbox (Screens.MAILBOX); over it Reward (Screens.MAIL_CLAIM).}, each
     * window over the screen from the lowest up.
     */
    static String said(ScreenGraph graph, Shown shown) {
        String over = String.join(", then ", shown.over().stream().map(c -> named(graph, c)).toList());
        if (shown.base() == null) {
            return over.isEmpty() ? "No screen of the bot's Screens shows: none of their markers is found."
                    : over + (shown.over().size() == 1 ? " shows" : " show") + " over a screen that is not recognised.";
        }
        return "On " + named(graph, shown.base())
                + (over.isEmpty() ? ": its marker shows." : "; over it " + over + ".");
    }

    private static String named(ScreenGraph graph, String constant) {
        return graph.shown(constant) + " (Screens." + constant + ")";
    }

    /**
     * Which screen of the map {@code frame} shows and the windows over it, as {@link #where} reads them;
     * {@link Shown#NONE} with no map.
     */
    static Shown shown(AgentContext context, BufferedImage frame) {
        return read(context, frame).map(Seen::shown).orElse(Shown.NONE);
    }

    /** {@link ScreenDesk#watched}: {@code frame} read against {@code graph}, nothing of the game or the bot touched. */
    static ScreenDesk.Watched watched(AgentContext context, ScreenGraph graph, BufferedImage frame) {
        Optional<ToolReach> reach = graph.screens().isEmpty() ? Optional.empty() : ToolReach.watching(context);
        Optional<String> here = reach.flatMap(r -> new ScreenWalk(graph, r, STEP_MS, null).whereOn(frame, lastSeen));
        Map<String, Rect> areas = here
                .map(c -> areasOn(graph.screens().get(c).readouts(), frame, reach.orElseThrow()::find))
                .orElse(Map.of());
        return new ScreenDesk.Watched(here.orElse(null), areas);
    }

    /** A frame read against the map: the screen it shows and the windows over it. */
    private record Seen(ScreenGraph graph, ScreenWalk walk, Reach reach, Shown shown) {}

    /**
     * A shaped readout's rows as which_screen says them, top first, each record as Java prints it: {@code 2 rows:
     * RecentApp[name=Brave, lastOpened=0 min. ago]; …}, or {@code 0 rows}.
     */
    static String rowsSaid(List<Object> rows) {
        String said = rows.size() + (rows.size() == 1 ? " row" : " rows");
        return rows.isEmpty() ? said
                : said + ": " + rows.stream().map(String::valueOf).collect(Collectors.joining("; "));
    }

    /**
     * What each of {@code constant}'s readouts shows, {@code read} as a run reads it: {@code " Its readouts read:
     * gems \"130\", energy \"300/300\"."}, so a wrong area or digit set shows before a fact is fed from it (2026-11-09).
     * A readout of an area that reads nothing adds what {@code whyNothing} says of the area ({@link #whyNothing}):
     * {@code "coins nothing (coin_icon is not shown)"}. It is asked only then, so a readout that reads costs no
     * second match. Blank for a screen with none.
     */
    static String readings(ScreenGraph graph, String constant, Function<Readout, Optional<String>> read,
                           Function<Area, String> whyNothing) {
        Map<String, Readout> readouts = graph.screens().get(constant).readouts();
        if (readouts.isEmpty()) return "";
        List<String> each = new ArrayList<>();
        readouts.forEach((name, readout) -> {
            String shows;
            try {
                shows = read.apply(readout).map(text -> "\"" + text + "\"").orElse(null);
            } catch (RuntimeException unread) {
                shows = "unreadable (" + unread.getMessage() + ")";
            }
            if (shows == null) shows = "nothing" + (readout.area() == null ? "" : whyNothing.apply(readout.area()));
            each.add(name + " " + shows);
        });
        return " Its readouts read: " + String.join(", ", each) + ".";
    }

    /**
     * Where each of {@code readouts} reads on {@code frame}, by name: its area placed from where {@code find} finds its
     * anchor there, clipped to the frame ({@link Reach#onFrame}). Each anchor is looked for once however many areas
     * measure from it; a readout with no area, whose anchor is not shown or whose box is off the frame, is left out, and
     * so is one whose anchor could not be looked for.
     */
    static Map<String, Rect> areasOn(Map<String, Readout> readouts, BufferedImage frame,
                                     BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find) {
        Map<String, Optional<Rect>> found = new HashMap<>();
        BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> once =
                (anchor, shown) -> found.computeIfAbsent(anchor.id(), id -> find.apply(anchor, shown));
        Map<String, Rect> areas = new LinkedHashMap<>();
        readouts.forEach((name, readout) -> {
            try {
                Reach.onFrame(readout.area(), frame, once).ifPresent(box -> areas.put(name, box));
            } catch (RuntimeException unlooked) {
                // Left out, as an anchor not shown is.
            }
        });
        return areas;
    }

    /**
     * Why {@code area} read nothing on {@code frame}, its anchor looked for with {@code find}: {@code " (coin_icon is
     * not shown)"}, {@code " (its box, placed from coin_icon, is off the screen)"}, or blank when the box is on the
     * screen and simply shows nothing, or when the anchor could not be looked for.
     */
    static String whyNothing(Area area, BufferedImage frame,
                             BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find) {
        try {
            if (area.isOfFrame()) return "";
            Optional<Rect> found = find.apply(area.anchor(), frame);
            if (found.isEmpty()) return " (" + area.anchor().id() + " is not shown)";
            Rect box = area.place(found.get());
            boolean off = box.x() >= frame.getWidth() || box.y() >= frame.getHeight()
                    || box.x() + box.width() <= 0 || box.y() + box.height() <= 0;
            return off ? " (its box, placed from " + area.anchor().id() + ", is off the screen)" : "";
        } catch (RuntimeException unlooked) {
            return "";
        }
    }

    private static Optional<Seen> read(AgentContext context, BufferedImage frame) {
        ScreenGraph graph;
        try {
            graph = FxCall.call(() -> ScreenBook.read(context.services()));
        } catch (IllegalStateException busy) {
            return Optional.empty();
        }
        Optional<ToolReach> reach = ToolReach.of(context);
        if (graph.screens().isEmpty() || reach.isEmpty()) return Optional.empty();
        ScreenWalk walk = new ScreenWalk(graph, reach.get(), STEP_MS, null);
        Shown shown = walk.shown(frame, lastSeen);
        Optional<String> here = Optional.ofNullable(shown.base());
        here.ifPresent(c -> seen(graph, c));
        // A screen mapped before shots were kept gets one the first time it is seen with nothing over it.
        if (shown.over().isEmpty()) here.ifPresent(c -> ScreenShots.saveIfMissing(context.services(), c, frame));
        return Optional.of(new Seen(graph, walk, reach.get(), shown));
    }

    /**
     * Which of {@code constant}'s looks {@code frame} shows, as a sentence: the look whose marker matches, or, when the
     * screen has looks and none matches, that this may be a new one to cut. Blank for a screen with no looks.
     */
    private static String looks(ScreenGraph graph, String constant, ScreenWalk walk, BufferedImage frame) {
        MapScreen screen = graph.screens().get(constant);
        if (screen.variants().isEmpty()) return "";
        return walk.lookOn(constant, frame).map(v -> " It looks as " + v.name() + ".")
                .orElse(" None of its looks' markers shows (" + String.join(", ", screen.variants().stream()
                        .map(ScreenVariant::name).toList()) + "): a new look is cut with screenLook and marker set.");
    }

    /**
     * {@code constant}'s shot taken again, over the one it had: a walk that arrived closed what was over it, while a shot
     * kept only when missing may show a panel opened over the screen before that panel was mapped (Market over Tavern,
     * 2026-10-15).
     */
    private static void retakeShot(AgentContext context, ToolReach reach, ScreenGraph graph, String constant) {
        Path resources = context.services().resourcesDir();
        if (resources == null || RETAKEN.contains(resources.resolve(constant))) return;
        if (graph.screen(constant).filter(MapScreen::hasMarker).isEmpty()) return;
        // Only a frame its markers show on: the walk's last frame may still be the way there.
        Optional<BufferedImage> frame = reach.look().filter(f -> ScreenFit.shows(reach, graph, constant, f));
        // Once a session: each arrival wrote a 1–3 MB shot of an animated game, a new file the next Project History
        // snapshot hashed, compressed and kept, 2–3 s of every write and most of a 63 MB history (2026-10-16).
        if (frame.isPresent() && RETAKEN.add(resources.resolve(constant))) {
            ScreenShots.save(context.services(), constant, ScreenFit.lookShown(reach, graph, constant, frame.get()),
                    frame.get());
        }
    }

    /**
     * After {@code typed}'s markers are written, the whole set: {@code frame} becomes its shot when it shows them, said
     * as a sentence; blank otherwise (no frame, the screen is not in the map). The shot a screen got when it opened was
     * the frame right after the click, a draft; and a recut marker means the screen changed.
     */
    static String markerShot(AgentContext context, String typed, BufferedImage frame) {
        Optional<ToolReach> reach = ToolReach.of(context);
        Path resources = context.services().resourcesDir();
        if (frame == null || reach.isEmpty() || resources == null) return "";
        ScreenGraph graph;
        try {
            graph = FxCall.call(() -> ScreenBook.read(context.services()));
        } catch (IllegalStateException busy) {
            return "";
        }
        Optional<String> constant = ScreenBook.find(graph, typed);
        if (constant.isEmpty() || !graph.screens().get(constant.get()).hasMarker()
                || !ScreenFit.shows(reach.get(), graph, constant.get(), frame)) {
            return "";
        }
        String look = ScreenFit.lookShown(reach.get(), graph, constant.get(), frame);
        ScreenShots.save(context.services(), constant.get(), look, frame);
        RETAKEN.add(resources.resolve(constant.get()));
        return " " + graph.shown(constant.get()) + (look == null ? "" : "'s look " + look) + "'s shot is this frame now.";
    }

    /** The shots a walk has taken again since the plugin loaded, by file. */
    private static final Set<Path> RETAKEN = ConcurrentHashMap.newKeySet();

    private static void seen(ScreenGraph graph, String constant) {
        if (constant != null && graph.screen(constant).filter(s -> !s.isOverlay()).isPresent()) lastSeen = constant;
    }

    /**
     * What tells that the game is still on {@code on}: its own markers (a tab's shared bar left out), else the
     * pictures of its buttons that show now, up to {@link #MARKS_BY_BUTTONS}; empty when neither does.
     */
    private static Optional<Predicate<BufferedImage>> marks(AgentContext context, MapScreen on) {
        Markers own = Markers.of(on);
        if (own.any()) return Optional.of(frame -> ActTools.shows(context, own, frame));
        Optional<BufferedImage> now = Frames.look(context);
        if (now.isEmpty()) return Optional.empty();
        List<String> shown = on.inputs().values().stream()
                .map(i -> i instanceof Button b && b.picture() != null ? b.picture().id() : null)
                .filter(Objects::nonNull).distinct()
                .filter(id -> foundOn(context, id, now.get()).isPresent())
                .limit(MARKS_BY_BUTTONS).toList();
        if (shown.isEmpty()) return Optional.empty();
        return Optional.of(frame -> shown.stream().anyMatch(id -> foundOn(context, id, frame).isPresent()));
    }

    /** What {@code entered} did to its screen, watched by {@code marks} on fresh reads of the game. */
    private static Departure departure(AgentContext context, ActTools.Entered entered,
                                       Predicate<BufferedImage> marks) {
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) {
            return new Departure(marks.test(entered.after()) ? Departure.Way.STAYED : Departure.Way.LEFT,
                    entered.after());
        }
        FrameChange.Clock clock = new FrameChange.Clock() {
            @Override
            public long nowMs() {
                return reach.get().nowMs();
            }

            @Override
            public void sleep(long ms) {
                reach.get().pause(ms);
            }
        };
        return ToolTiming.timed(ToolTiming.Phase.SETTLE, () -> Departure.watch(entered.after(), marks,
                (a, b) -> FrameChange.changed(a, b, entered.motion()), reach.get()::look, clock,
                Departure.Timing.TRY));
    }

    /**
     * The field of {@code on} this try is: the key's, the picture's button (by any of its looks), or for a scroll the
     * strip or area holding that picture, else the picture's untried button, which the scroll then stands for.
     */
    static Optional<String> held(MapScreen on, String picture, Combo key, int notches, ScreenGraph graph,
                                         String screen) {
        Map<String, Input> all = on.inputs();
        if (key != null) {
            return all.entrySet().stream().filter(e -> e.getValue() instanceof Hotkey h && h.presses(key))
                    .map(Map.Entry::getKey).findFirst();
        }
        // A text field is clicked by its picture too: missed here, a second, plain button was recorded beside it
        // (2026-12-07, Sword x Staff's name field).
        Optional<String> button = all.entrySet().stream()
                .filter(e -> switch (e.getValue()) {
                    case Button b -> b.picture() != null && b.picture().id().equalsIgnoreCase(picture);
                    case TextField t -> t.picture() != null && t.picture().id().equalsIgnoreCase(picture);
                    default -> false;
                })
                .map(Map.Entry::getKey).findFirst();
        if (notches == 0) {
            // A button's other look is that button: clicking its badge copy tries the same input. Words, which have no
            // picture, by their field last: a picture's name wins, as byField lets it.
            return button.or(() -> all.entrySet().stream()
                    .filter(e -> e.getValue() instanceof Button b && b.looks().stream()
                            .anyMatch(v -> v.picture().id().equalsIgnoreCase(picture)))
                    .map(Map.Entry::getKey).findFirst())
                    .or(() -> all.entrySet().stream()
                            .filter(e -> e.getValue() instanceof Button b && b.isWords() && e.getKey().equalsIgnoreCase(picture))
                            .map(Map.Entry::getKey).findFirst());
        }
        // Over any member it shows, either way and by any notches: a list is scrolled over the member in view, to
        // both its ends. Its member's own button field is never made a list.
        return all.entrySet().stream()
                .filter(e -> switch (e.getValue()) {
                    case Strip s -> s.members().stream().anyMatch(m -> m.id().equalsIgnoreCase(picture));
                    case Scrolling a -> a.members().stream().anyMatch(m -> m.id().equalsIgnoreCase(picture));
                    default -> false;
                })
                .map(Map.Entry::getKey).findFirst()
                .or(() -> button.filter(f -> all.get(f) instanceof Button && !graph.tried(screen, f)));
    }

    /**
     * The input to record: {@code held} as it is, a button it stood for made an area holding its picture (what was said
     * of the button kept: whether it only tells, its coming and going), or a new one.
     */
    private static Input made(StudioServices services, Optional<Input> held, String picture, Combo key, int notches) {
        if (held.isPresent() && (notches == 0 || held.get() instanceof Strip
                || held.get() instanceof Scrolling)) return held.get();
        if (key != null) return Hotkey.of(key);
        ImageTemplate cut = FxCall.call(() -> ScreenBook.picture(services, picture));
        if (notches == 0) return Button.of(cut);
        Scrolling area = ScreenEdits.holding(Scroll.wheel(notches), List.of(cut));
        return held.map(button -> ScreenEdits.with(area, new Traits(false, false, button.isInfo(), null,
                button.isOccasional(), null, button.when(), null))).orElse(area);
    }

    /** A write's failure, Studio's own refusal or its being busy; empty when written. */
    private static Optional<String> write(Supplier<Optional<String>> write) {
        try {
            return FxCall.call(write);
        } catch (IllegalStateException busy) {
            return Optional.of(busy.getMessage());
        }
    }

    private static AgentReply unwritten(String why) {
        return AgentReply.refused("The input was used, but the bot's Screens could not be written: " + why);
    }

    /** The input was noted and what it opened was not: {@code missing} says which, {@code why} what refused it. */
    private static AgentReply inPart(ScreenGraph graph, String screen, String field, String missing, String why) {
        return AgentReply.refused("The input was used and is on the map as " + graph.shown(screen) + "'s " + field
                + ", untried, but " + missing + ": " + why);
    }

    private static String plainName() {
        return "Name screens in plain words on one line, as the game shows them.";
    }

    static String owes(String screen) {
        return screen + " still owes its marker: screenshot it, then crop_pictures with screen " + screen + " and "
                + "marker set a part only that screen shows; or, when none can be cut, write_notes with screen "
                + screen + " and owes \"marker — <why>\". Nothing was done.";
    }

    /** Whether {@code name} can name a screen: one line of words. */
    static boolean isName(String name) {
        return name != null && !name.isEmpty() && !NOT_A_NAME.matcher(name).find();
    }

    /**
     * Whether try_input wants {@code opens} to try {@code input} of {@code screen}: a hotkey, whose name names nothing,
     * or a click whose picture names no new screen ({@code close_x}, or a screen the map has).
     */
    static boolean asksWhatItOpens(ScreenGraph graph, String screen, Input input) {
        if (input instanceof Strip || input instanceof Tree || input instanceof Scrolling || input.never() != null
                || input.locked() != null) {
            return false;
        }
        if (!(input instanceof Button button) || button.picture() == null && !button.isElement()) return true;
        // Named from its field, as try_input names it: an element found by its id alone has no words.
        String child = button.isElement() ? nameOf(button, graph.screens().get(screen).inputs().entrySet().stream()
                .filter(e -> e.getValue().equals(input)).map(Map.Entry::getKey).findFirst().orElse(button.label()))
                : nameFrom(button.picture().id(), graph.shown(screen));
        return !isName(child) || ScreenBook.find(graph, child).isPresent();
    }

    /**
     * The field of {@code on} a spot named {@code typed} is: a button pressed beside its anchor, which a call by the
     * anchor's picture would take for the anchor's own button. Empty for anything else.
     */
    static Optional<String> spotField(MapScreen on, String typed) {
        if (typed == null || typed.isBlank()) return Optional.empty();
        return on.inputs().entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(typed.strip()) && asButton(e.getValue()) instanceof Button b
                        && b.isBeside() && b.picture() != null)
                .map(Map.Entry::getKey).findFirst();
    }

    /** The anchor's picture of the spot {@link #spotField} finds for {@code typed}: the picture a run looks for. */
    static Optional<String> spotPicture(MapScreen on, String typed) {
        return spotField(on, typed).map(f -> asButton(on.inputs().get(f)).picture().id());
    }

    /** {@code input} as the button it presses: a field typed into is pressed as one; null for any other input. */
    private static Button asButton(Input input) {
        return switch (input) {
            case Button b -> b;
            case TextField t -> t.button();
            default -> null;
        };
    }

    /**
     * The field of {@code on} that {@code typed} names when it holds an app's element ({@code Button.of(Elements.X)}):
     * try_input presses it by its field, found in the tree. Empty for any other input, and for none.
     */
    static Optional<String> elementField(MapScreen on, String typed) {
        if (typed == null || typed.isBlank()) return Optional.empty();
        return on.inputs().entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(typed.strip()) && e.getValue() instanceof Button b
                        && b.isElement())
                .map(Map.Entry::getKey).findFirst();
    }

    /** The screen an element opens, named from its words ({@code "Battery"}), else from its field. */
    static String nameOf(Button element, String field) {
        Words words = element.element().words();
        String said = words == null ? "" : words.text().strip();
        return said.isEmpty() || !isName(said) ? nameFrom(field, "") : Character.toUpperCase(said.charAt(0))
                + said.substring(1);
    }

    /** The screen a picture opens, named from the picture: {@code engineer_home} on Home is {@code Engineer}. */
    static String nameFrom(String picture, String from) {
        String suffix = "_" + from.toLowerCase(Locale.ROOT).replace(' ', '_');
        String base = picture.toLowerCase(Locale.ROOT).endsWith(suffix) && picture.length() > suffix.length()
                ? picture.substring(0, picture.length() - suffix.length()) : picture;
        String words = base.replace('_', ' ').strip();
        return words.isEmpty() ? picture : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
