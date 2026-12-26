// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.BotStuckException;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.observe.Bots;
import com.botmaker.sdk.internal.plan.DoneRecords;
import com.botmaker.sdk.internal.plan.ThenCall;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.RunReach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.ScreenValues;
import com.botmaker.sdk.internal.screens.ScreenWalk;
import com.botmaker.sdk.internal.screens.UnknownPages;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.sdk.internal.vision.DigitReader;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * Goes from screen to screen by the bot's map, its {@code Screens} class: {@code Navigate.to(Screens.CAMPAIGN)}
 * finds where the game is, then does each input on the way and waits for each screen's marker. An overlay that opens
 * by itself is closed on the way; one a button opens is a place like any other: {@code Navigate.to(Screens.ITEM_INFO)}
 * opens it, and the run stays on it until a later step leaves it.
 *
 * <p>A bot method run on a screen (a {@code Custom} input) does its chores by pressing the screen's own inputs,
 * {@code Navigate.press(Screens.MARKET.beerBuy, Pick.untilNone())}, never by picture chains (2026-10-17). A press walks
 * to its input's screen first, so a chore that leaves the screen walks back by the map, never by hand. When a step gets
 * stuck, the run goes home and its plan picks again.
 *
 * <p>A block's screen is picked from the map ({@code ScreenEditors}); one dropped and not picked yet is {@code null},
 * which every method here reads as no screen.
 */
public final class Navigate {

    private Navigate() {}

    /**
     * Goes to {@code screen}. False when the way there is not open now (through an input that comes and goes, one
     * that is locked, or a way or input whose method says no), when a screen on the way needs the user
     * ({@link Setup#needsYou}), when {@code screen} is an overlay no input opens or not in the map, or when the run
     * was stopped.
     *
     * @throws BotStuckException when the game is on no screen of the map, steps keep landing elsewhere, or the map's
     *                           way is no longer on the game: the run's recovery takes over
     */
    public static boolean to(Screen screen) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<String> target = map.constantOf(screen);
        if (target.isEmpty()) {
            Debug.log((screen == null ? "No screen" : screen.getClass().getSimpleName())
                    + " is not in the bot's screen map.");
            return false;
        }
        String from = ScreenMaps.lastSeen();
        ScreenWalk walk = new ScreenWalk(map, new RunReach(), ScreenWalk.STEP_MS, constant -> tell(map, constant))
                .holding(ScreenMaps.held());
        ScreenWalk.Result walked = walk.uncovering().doing(DoneRecords.run()).go(target.get(), from);
        ScreenMaps.walked(walked.outcome());
        if (walked.at() == null) ScreenMaps.lost();
        else ScreenMaps.seen(walked.at());
        if (walked.arrived()) return true;
        // Said here, at the bot's line that walked, at its outcome's level; the recovery from a throw says only itself.
        Map<String, String> move = move(map, from, target.get(), walked.at());
        switch (walked.outcome().level()) {
            case INFO -> Say.info(walked.why(), move);
            case WARN -> Say.warn(stuck(map, walk, target.get(), walked), move);
            case ERROR -> Say.error(walked.why(), move);
            default -> Debug.log(walked.why());
        }
        return switch (walked.outcome()) {
            case MISSING, STUCK -> throw Say.told(new BotStuckException(walked.why()));
            default -> false;
        };
    }

    /**
     * A walk that did not arrive, as its line's values say it for the SDK's reports: {@code from} and {@code to}; and,
     * when it ended on no screen of the map, {@code screen=none} with the {@code target} it was going to.
     */
    private static Map<String, String> move(ScreenGraph map, String from, String target, String at) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(ScreenValues.FROM, from == null ? ScreenValues.NONE : map.shown(from));
        values.put(ScreenValues.TO, map.shown(target));
        if (at == null) {
            values.put(ScreenValues.SCREEN, ScreenValues.NONE);
            values.put(ScreenValues.TARGET, map.shown(target));
        }
        return values;
    }

    /**
     * A stuck walk as its warning says it: where to, the last screen known, the steps it took, why it stopped, and how
     * well the last screen's markers match what the game shows now.
     */
    private static String stuck(ScreenGraph map, ScreenWalk walk, String target, ScreenWalk.Result walked) {
        String seen = walk.markersSeen(walked.at());
        return "Stuck going to " + map.shown(target) + ": " + walked.why()
                + " Last known screen: " + (walked.at() == null ? "none" : map.shown(walked.at())) + "."
                + (walked.walked().isEmpty() ? "" : " Walked: " + walked.walked().stream().map(map::shown)
                        .collect(Collectors.joining(" → ")) + ".")
                + (seen.isEmpty() ? "" : " Its markers now: " + seen + ".");
    }

    /** {@link #press(Button, Pick)} of its first copy. */
    public static Pressed press(Button button) {
        return pressed(button, null);
    }

    /**
     * Presses {@code button}, an input of a screen of the map ({@code Screens.MARKET.beerBuy}): walks to its screen
     * when the game is elsewhere, as {@link #to} does, scrolls its strip to it or moves its {@link Tree tree}'s view
     * to it along the tree's offsets from a node in view, clicks the copy {@code pick} names
     * (null: the first), and waits for where the map says it leads. {@link Pick#untilNone} presses it again while the
     * game stays there, until it is gone or looks disabled: Buy until the money runs out (2026-10-17), {@link
     * Pressed.Result#NOT_NOW} when something else ended it first; {@link Pick#until} presses a {@link Button#cycling
     * cycling} button until it shows a look. A button not in view yet is waited for a step's time first, so a press
     * follows the one that brings it up. An
     * input of an overlay no input opens is {@link Pressed.Result#NOT_NOW}: nothing walks to one, and the run closes
     * it.
     *
     * @throws BotStuckException as {@link #to} does, when the walk to its screen gets stuck
     */
    public static Pressed press(Button button, Pick pick) {
        return pressed(button, pick);
    }

    /** Presses {@code hotkey} on its screen, walking there first, as {@link #press(Button, Pick)} does. */
    public static Pressed press(Hotkey hotkey) {
        return pressed(hotkey, null);
    }

    /**
     * Runs {@code custom}'s method on its screen, walking there first, as {@link #press(Button, Pick)} does; it is never
     * run a second time, though the map says it leads away and the game stayed.
     */
    public static Pressed press(Custom custom) {
        return pressed(custom, null);
    }

    /**
     * Presses {@code action}'s input, as its own {@code press} does, and keeps the action's done-record. A flow says
     * when: nothing here asks whether the action is due or what it needs. {@link Pressed.Result#ABSENT} for one no
     * screen of the map holds; a press that pressed nothing keeps no record. Its call ({@link Do#then}) runs after a
     * press that went as the map says; one that did not end done answers {@link Pressed.Result#LEFT}, kept as not
     * worked. One that only spent its way ({@link Do#spentIf}) answers the same and keeps no record, so the next press
     * takes the next way.
     *
     * @throws BotStuckException as {@link #to} does, when the walk to its screen gets stuck
     */
    public static Pressed press(Do action) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<BotConstants.InputName> name = map.nameOf(action);
        if (name.isEmpty()) {
            Debug.log((action == null ? "No action" : action.input().label()) + " is no action of the bot's screen map.");
            return new Pressed(Pressed.Result.ABSENT, null, 0);
        }
        DoneRecords records = DoneRecords.run();
        // The walk there leaves it alone though it is done on sight: one press, this one.
        boolean mine = records.start(action);
        try {
            Pressed first = pressedAction(action, name.get().screen());
            String key = DoneRecords.key(name.get().screen(), name.get().field());
            // Its words answered, the input is pressed once more as this press was, and that press is the one answered.
            AtomicReference<Pressed> last = new AtomicReference<>(first);
            ThenCall.Answering answering = ThenCall.Answering.of(new RunReach()::look, () -> {
                last.set(pressedAction(action, name.get().screen()));
                return last.get().result() == Pressed.Result.DONE;
            }, name.get().screen());
            boolean answerable = first.result() == Pressed.Result.DONE
                    || first.result() == Pressed.Result.LEFT && action.answersUnmet();
            Optional<ThenCall.Failure> failed = answerable ? ThenCall.failed(action, answering) : Optional.empty();
            Pressed pressed = last.get();
            if (failed.isPresent()) {
                if (!failed.get().waySpent()) records.done(key, false);
                return new Pressed(Pressed.Result.LEFT, pressed.landed(), pressed.times(), pressed.state());
            }
            if (pressed.result() == Pressed.Result.DONE || pressed.result() == Pressed.Result.LEFT) {
                records.pressed(key, action, pressed.result() == Pressed.Result.DONE);
            }
            return pressed;
        } finally {
            if (mine) records.finish(action);
        }
    }

    /**
     * Types {@code text} in {@code field}, a text field of the map ({@code Screens.GUILD.search}), in place of its
     * own text: walks to its screen, clicks it, clears it when it {@link Button#clears clears}, types, presses Enter
     * when it {@link Button#submits submits}, and waits for where the map says it leads, as {@link #press(Button,
     * Pick)} does. Its text is usually a {@code @Param} the person running the bot picks. {@link
     * Pressed.Result#NOT_NOW} for a button that is no text field.
     *
     * @throws BotStuckException as {@link #to} does, when the walk to its screen gets stuck
     */
    public static Pressed type(Button field, String text) {
        if (field == null) return pressed(null, null);
        return pressed(field, null, Words.of(text == null ? "" : text));
    }

    /**
     * How {@code button} looks on the game now, by its looks ({@link State#DISABLED} for a greyed-out Buy); empty when
     * it is not in view. Nothing is walked or scrolled to: it is a look at the screen as it stands.
     */
    public static Optional<ButtonState> state(Button button) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<Strip> strip = map.nameOf(button).flatMap(name -> map.screen(name.screen()))
                .flatMap(screen -> screen.stripOf(button));
        RunReach reach = new RunReach();
        return reach.look().flatMap(frame -> reach.seen(button, strip.orElse(null), Pick.first(), frame))
                .map(Reach.Seen::state);
    }

    private static Pressed pressed(Input input, Pick pick) {
        return pressed(input, pick, null);
    }

    /**
     * {@code action}'s press on {@code constant}, its screen: a {@link Do#pressFirst ranked} one presses, once there,
     * the first of its ways the screen shows, in its parameter's order.
     */
    private static Pressed pressedAction(Do action, String constant) {
        if (action.ranked() == null && action.saying() == null) return pressed(action.input(), null);
        ScreenGraph map = ScreenMaps.installed();
        if (!to(map.instance(constant).orElse(null))) return new Pressed(Pressed.Result.NOT_NOW, null, 0);
        ScreenWalk walk = walk(map, new RunReach());
        ScreenWalk.Press press = action.ranked() != null ? walk.pressFirst(constant, action)
                : walk.pressFirstSaying(constant, action);
        if (press.at() != null) tell(map, press.at());
        if (press.result() != Pressed.Result.DONE) Debug.log(press.why());
        return new Pressed(press.result(), press.at() == null ? null : map.instance(press.at()).orElse(null),
                press.times(), press.state());
    }

    private static Pressed pressed(Input input, Pick pick, Words typed) {
        // Refused before any walk: a field with no text to type, or text for a button that is no field.
        boolean field = input instanceof TextField || input instanceof Button button && button.isField();
        if (typed == null ? field && Input.buttonOf(input).isTyped() : !field) {
            Debug.log(input.label() + (field ? " types the text its body gives: Navigate.type it."
                    : " is no text field: nothing is typed in it."));
            return new Pressed(Pressed.Result.NOT_NOW, null, 0);
        }
        ScreenGraph map = ScreenMaps.installed();
        Optional<PartKey> key = map.groupKey(input).<PartKey>map(k -> k)
                .or(() -> map.nameOf(input).map(n -> PartKey.own(n.field())));
        // A group's input is pressed on the screen shown when it shows the group, else on the first that does.
        Optional<String> on = key.flatMap(k -> k instanceof PartKey.OfGroup ? where().flatMap(map::constantOf)
                .filter(at -> map.shows(at, k)).or(() -> map.screens().keySet().stream()
                        .filter(c -> map.shows(c, k)).findFirst()) : map.nameOf(input).map(n -> n.screen()));
        if (on.isEmpty()) {
            Debug.log((input == null ? "No input" : input.label()) + " is not in the bot's screen map.");
            return new Pressed(Pressed.Result.ABSENT, null, 0);
        }
        String constant = on.get();
        if (!to(map.instance(constant).orElse(null))) return new Pressed(Pressed.Result.NOT_NOW, null, 0);
        ScreenWalk.Press press = walk(map, new RunReach()).press(constant, key.orElseThrow(), pick, typed);
        if (press.at() != null) tell(map, press.at());
        if (press.result() != Pressed.Result.DONE) Debug.log(press.why());
        return new Pressed(press.result(), press.at() == null ? null : map.instance(press.at()).orElse(null),
                press.times(), press.state());
    }

    /**
     * Whether the game shows {@code screen} now: its markers are on the screen, none of its absent pictures, and no
     * {@link Setup#overlay overlay} a button opens over it. Under one its markers may stay in view, but the game is on
     * the overlay: false, and the overlay is where the run is. One that opens by itself changes nothing here.
     */
    public static boolean isOn(Screen screen) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<String> constant = map.constantOf(screen);
        Optional<Markers> markers = constant.flatMap(map::screen).map(Markers::of).filter(Markers::any);
        if (markers.isEmpty()) return false;
        RunReach reach = new RunReach();
        Optional<BufferedImage> frame = reach.look().filter(f -> markers.get().on(reach, f));
        if (frame.isEmpty()) return false;
        Optional<String> over = walk(map, reach).overlayOver(constant.get(), frame.get());
        ScreenMaps.seen(over.orElse(constant.get()));
        return over.isEmpty();
    }

    /**
     * What {@code readout} shows now, a readout of a screen of the map ({@code Screens.HOME.gold}): the words read in
     * its area, or the number its digits spell. Nothing is walked to: empty when the game does not show its screen, an
     * {@link Setup#overlay overlay} a button opens is over it, or nothing is read there.
     */
    public static Optional<String> read(Readout readout) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<BotConstants.InputName> name = map.nameOf(readout);
        if (name.isEmpty()) {
            Debug.log("That readout is not in the bot's screen map.");
            return Optional.empty();
        }
        return walk(map, new RunReach()).read(name.get().screen(), name.get().field());
    }

    /**
     * Each row {@code readout} finds now, read whole into {@code shape} ({@link Readout#fields}), the rows from the
     * top: {@code Navigate.reads(Screens.SETTINGS.recent, Shapes.RecentApp.class)}, each recent app. None when
     * {@link #read} would read nothing; a readout of no shape gives its one reading, a {@code String}. What it gives is
     * the user's own: the bot handles it, the map never keeps it.
     */
    public static <T> List<T> reads(Readout readout, Class<T> shape) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<BotConstants.InputName> name = map.nameOf(readout);
        if (name.isEmpty()) {
            Debug.log("That readout is not in the bot's screen map.");
            return List.of();
        }
        return walk(map, new RunReach()).reads(name.get().screen(), name.get().field()).stream()
                .filter(shape::isInstance).map(shape::cast).toList();
    }

    /**
     * {@link #read} as a number, as the game writes one: {@code 1,250} is 1250, {@code 37.1K} 37100 and
     * {@code 350/500} 350, the count before the most (2026-11-09); empty as for {@link #read}, or when it shows no
     * digit.
     */
    public static OptionalLong number(Readout readout) {
        return read(readout).map(DigitReader::shown).orElse(OptionalLong.empty());
    }

    /**
     * Which one {@code screen} shows, read off its {@link Readout#subject() subject} readout: the hero's name on a
     * hero's page. Empty when it has none, the game does not show it, an overlay a button opens is over it, or nothing
     * is read.
     */
    public static Optional<String> subject(Screen screen) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<String> constant = map.constantOf(screen);
        Optional<String> field = constant.flatMap(map::screen).flatMap(MapScreen::subjectField);
        if (field.isEmpty()) return Optional.empty();
        return walk(map, new RunReach()).read(constant.get(), field.get());
    }

    /**
     * The screen that follows {@code from} on its own, once one shows: how a fight ends, its Victory and Defeat each a
     * screen {@code .after(FIGHT)} (2026-10-22). Waits up to {@code from}'s {@link Setup#loads}; overlays that show are
     * closed. Empty when none showed by then, or the map has no screen after it: {@code switch} on what it returns.
     */
    public static Optional<Screen> next(Screen from) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<String> constant = map.constantOf(from);
        if (constant.isEmpty()) {
            Debug.log((from == null ? "No screen" : from.getClass().getSimpleName())
                    + " is not in the bot's screen map.");
            return Optional.empty();
        }
        Optional<String> next = walk(map, new RunReach()).next(constant.get());
        if (next.isEmpty()) Debug.log("No screen after " + map.shown(constant.get()) + " showed.");
        next.ifPresent(c -> tell(map, c));
        return next.flatMap(map::instance);
    }

    /**
     * Where the game is on the bot's map: the overlay a button opens that it shows, else the screen; empty when it
     * shows
     * none. An overlay that opens by itself is no answer: what is under it is.
     */
    public static Optional<Screen> where() {
        ScreenGraph map = ScreenMaps.installed();
        Optional<String> here = walk(map, new RunReach()).where(ScreenMaps.lastSeen());
        here.ifPresent(constant -> tell(map, constant));
        UnknownPages.seen(here.isPresent());
        return here.flatMap(map::instance);
    }

    /** A walk of {@code map} from where the run is: the overlay it is on stays open. */
    private static ScreenWalk walk(ScreenGraph map, Reach reach) {
        return new ScreenWalk(map, reach, ScreenWalk.STEP_MS, null).holding(ScreenMaps.held());
    }

    /** Remembers the game is on {@code constant}, and tells whoever watches the run (the run bar, 🗺 Screens). */
    private static void tell(ScreenGraph map, String constant) {
        if (!constant.equals(ScreenMaps.at())) Bots.fireScreen(constant, map.shown(constant));
        ScreenMaps.seen(constant);
    }
}
