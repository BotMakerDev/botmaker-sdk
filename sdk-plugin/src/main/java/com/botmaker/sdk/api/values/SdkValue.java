// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.values;

import com.botmaker.plugin.api.managed.ManagedId;
import com.botmaker.plugin.api.managed.ManagedMarker;
import com.botmaker.plugin.api.meta.Migrate;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.bot.GameVm;
import com.botmaker.sdk.api.bot.LaunchChoice;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.bot.Run;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks one of the SDK's values in your bot: a method whose returned expression BotMaker Studio's windows
 * rewrite, a class of constants they add to, rename in and remove from, or a method of a {@code @Param} group the
 * SDK declared, whose value the person running the bot sets.
 *
 * <pre>{@code
 * public final class Sdk {
 *
 *     @SdkValue(SdkValue.Id.RUN)
 *     public static Run run() {
 *         return Run.of().notes("Gold is the yellow coin.");
 *     }
 * }
 *
 * @Param
 * public class Running {
 *
 *     @SdkValue(SdkValue.Id.PLAN)
 *     @Param.Shown(description = "What the bot runs: one of its plans")
 *     public Plan plan() {
 *         return Plans.DAILY;
 *     }
 * }
 *
 * @SdkValue(SdkValue.Id.PICTURES)
 * public final class Pictures {
 *     public static final ImageTemplate COLLECT = new ImageTemplate("images/collect.png");
 * }
 * }</pre>
 *
 * <p>{@code Bot.run(Sdk.class)} reads each marked member off the class it is given and applies the value
 * before the first click. Everywhere else a marked member is ordinary Java: a misspelt {@link Id} is a
 * compile error, and a developer with no BotMaker installed reads the whole bot by opening its files.
 */
@Documented
@ManagedMarker
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
public @interface SdkValue {

    /** Which of the SDK's values this is. */
    Id value();

    /** The SDK's values, one constant each. */
    enum Id implements ManagedId<Holder> {
        /**
         * The bot's plans, what matters most as tiers of goals — a class of {@code Plan} constants, {@code Plans.java}
         * beside {@code Goals.java}.
         */
        PLANS,
        /**
         * The bot's goals, each what is wanted as a check or as an action done — a class of {@code Goal} constants,
         * {@code Goals.java}, named by the actions that serve them and the plans that order them.
         */
        GOALS,
        /**
         * The game's notes, what holds across its screens — a {@link Run} method.
         */
        RUN,
        /** Where pixels are read from: the game's window — the {@code CaptureSource} parameter {@code captureSource}. */
        CAPTURE,
        /**
         * Where a run plays — the {@code Place} parameter {@code place}, which several runs at once are each dealt one
         * of (2026-11-26).
         */
        PLACE,
        /**
         * The game account a run plays — the {@code Account} parameter {@code account}, which several runs at once are
         * each dealt one of this PC's account book's, following their place (2026-11-27). Deprecated since 2026-11-30:
         * a bot declares its own {@code GoogleAccount} parameter in {@code params/bot/}, which the SDK deals into and a
         * caller may link; the value stays declared until the bots move off it, and the release after deletes it.
         */
        @Deprecated(forRemoval = true)
        @Migrate.Dropped("Declare a GoogleAccount parameter of the bot")
        ACCOUNT,
        /**
         * The emulator instance a run played on, before places — the {@code Instance} parameter {@code instance}. No
         * value is declared on it since 2026-11-26: {@link #PLACE} replaced it, and Studio's upgrade removes a bot's
         * old method, or keeps it unmarked while the bot names it. The next release deletes it.
         */
        @Deprecated(forRemoval = true)
        @Migrate.Dropped("PLACE replaced it: a run is dealt its place, an instance or this PC")
        INSTANCE,
        /** The pictures the bot looks for — a class of {@code ImageTemplate} constants. */
        PICTURES,
        /** The groups 🗺 Screens ▸ 🖼 Pictures files pictures under — a class of {@code PictureTag} constants. */
        TAGS,
        /** A game font's digits as pictures, for {@code Text.readDigits} — a class of {@code DigitSet} constants. */
        DIGITS,
        /** The texts the bot types, one a text field of its map names — a class of {@code Words} constants. */
        TEXTS,
        /** An app's inputs found in the screen's tree, not by picture — a class of {@code Element} constants. */
        ELEMENTS,
        /**
         * The shapes of the user's own data a screen shows, which a readout reads row by row — {@code Shapes}, a
         * class of records, data only.
         */
        SHAPES,
        /**
         * What a button's looks mean beyond normal, selected and disabled — a class of two enums of
         * {@code ButtonState} constants, {@code Blocks} never pressed and {@code Presses} pressed.
         */
        STATES,
        /**
         * How this game shows a button changed by colour alone — dimmed, greyed, tinted — learned on one button and
         * applied to all: a {@code Shades} method, none for a bot that learned none.
         */
        SHADES,
        /**
         * The game's screens and the inputs between them, as Discovery found them — {@code Screens}, a class of
         * {@code Screen} classes each with its constant, that a run walks to reach a screen.
         */
        SCREEN_MAP,
        /**
         * What many screens show alike — {@code Groups}, a class of {@code Group} classes each with its constant: a
         * nav bar, a popup's frame, a confirm dialog, which a screen shows by {@code .has(List.of(Groups.NAV_BAR))}.
         */
        GROUPS,
        /**
         * The bot's screen size: the frame its pictures were cut from, which its private display is made and its
         * game window is sized to — a {@code Size} method.
         */
        SCREEN,
        /**
         * The reference device the bot's map was made on — a {@link ReferenceVersion} method (2026-12-06). Its recipe
         * holds the emulator's size, density, language, theme, font scale, turn, animations and clock, which the bot
         * named one by one before; a run of a bot naming one is refused on any other device.
         */
        REFERENCE_DEVICE,
        /**
         * How the reference device draws — a {@link Renderer} method (2026-12-06): {@code EXACT}, the same pixels on
         * every PC, or {@code FAST}, on the graphics card for 3D games; each its own reference device on a PC.
         */
        RENDERER,
        /**
         * Whether the game keeps its progress on the device — a {@code boolean} method (2026-12-08): {@code true} and
         * each run plays on a kept device of the bot's reference device, a writable copy whose saves stay between
         * runs, dealt with the account that plays there; {@code false}, the default, on a read-only copy.
         */
        KEEPS_STATE,
        /**
         * The game versions the bot's map was made on, one per Android app it launches — a {@code List} of
         * {@link GameVersion} (2026-12-06), written by BotMaker as pictures are cut on a reference device. A run on
         * another version warns and goes on.
         */
        MAPPED_ON,
        /**
         * Whether BotMaker updates the bot's Android games — a {@link GameUpdates} method (2026-12-06):
         * {@code FOLLOWS_LATEST} when the game's forced-update screen shows, {@code PINNED} never.
         */
        GAME_UPDATES,
        /**
         * What a run runs, one of the {@code Plans} — the {@code Plan} parameter {@code plan}, set in the Runner;
         * {@code Plan.NONE} runs nothing.
         */
        PLAN,
        /**
         * What sets the game up on the reference device's game layer — a {@code Plan} method (2026-12-07) of the author's
         * own goals, {@code Plan.NONE} at first. BotMaker runs it once per game version, never in a bot's run, and the
         * walk always ends on {@code SetupGoal.READY}.
         */
        SETUP_PLAN,
        /**
         * The launchers the bot supports, preferred first — the {@code List<Launcher>} parameter {@code launchTargets}
         * ({@code Launcher.of("steam:1145350")}), which its author lists. A run takes {@link #LAUNCH_TARGET}'s pick
         * when it is one of them, else the first one its computer's system can launch.
         */
        LAUNCH_TARGETS,
        /**
         * Which of {@link #LAUNCH_TARGETS} this run starts — the {@link LaunchChoice} parameter {@code launchTarget},
         * picked by the person running the bot; {@code LaunchChoice.of("")} for the first one this computer can launch.
         */
        LAUNCH_TARGET,
        /** The game VM the game runs in, by name — the {@link GameVm} {@code vm()}; blank for the one there is. */
        VM,
        /**
         * The game server's time zone, which a daily's reset is read in — the {@code ZoneId} parameter
         * {@code gameZone}, such as {@code ZoneId.of("Europe/Paris")}.
         */
        GAME_ZONE,
        /**
         * Words that stop a run exploring on its own from pressing what they are written beside, unless the input
         * spends — the {@code List<String>} {@code guardWords()} in {@code Sdk.java}, matched case-blind as whole words.
         * Currency signs stop it without being listed.
         */
        GUARD_WORDS,
        /*
         * How the bot clicks, looks and recovers (FOUND_DELAY to RESTARTS_WITHIN) is one static method each of the
         * bot's Sdk.java (2026-12-03, the user's call); where its game runs (GAME_RUNS_IN to INPUT_BACKEND) is one
         * parameter each in the Settings group (2026-11-09; was one BotSettings method, SETTINGS). Bot.run reads
         * them into BotSettings.current(); a bot that marks none runs on BotSettings.DEFAULTS.
         */
        /** The pause after a match is found, in ms — the {@code int} method {@code Sdk.foundDelay()}. */
        FOUND_DELAY,
        /** The pause after a match is not found, in ms — the {@code int} method {@code Sdk.notFoundDelay()}. */
        NOT_FOUND_DELAY,
        /** Whether a click lands on a random point of the match — the {@code boolean} method {@code Sdk.randomClicks()}. */
        RANDOM_CLICKS,
        /** How sure a match has to be, 0..1 — the {@code double} method {@code Sdk.confidence()}. */
        CONFIDENCE,
        /** How far a good picture must beat a look-alike, 0..1 — the {@code double} method {@code Sdk.compareMargin()}. */
        COMPARE_MARGIN,
        /** The rounds a vision loop runs before the bot is stuck — the {@code int} method {@code Sdk.maxRounds()}. */
        MAX_ROUNDS,
        /** How long, in ms, a loop's round gives its action to show — the {@code int} method {@code Sdk.patience()}. */
        PATIENCE,
        /** How long, in ms, the screen may stay still while the bot acts — the {@code int} method {@code Sdk.frozenAfter()}. */
        FROZEN_AFTER,
        /** How long a plan run may act with no progress — the {@code Duration} method {@code Sdk.stuckAfter()}. */
        STUCK_AFTER,
        /** The game restarts allowed within {@link #RESTARTS_WITHIN} — the {@code int} method {@code Sdk.restartCap()}. */
        RESTART_CAP,
        /** The time {@link #RESTART_CAP} counts over — the {@code Duration} method {@code Sdk.restartsWithin()}. */
        RESTARTS_WITHIN,
        /** Where the game runs — the {@link BotSettings.Where} parameter {@code gameRunsIn}. */
        GAME_RUNS_IN,
        /** On the desktop, drive the real mouse and keyboard — the {@code boolean} parameter {@code takeOver}. */
        TAKE_OVER,
        /** Which private display hosts the game — the {@link BotSettings.DisplayBackend} parameter {@code displayBackend}. */
        DISPLAY_BACKEND,
        /** Which Linux backend delivers a take-over — the {@link BotSettings.InputBackend} parameter {@code inputBackend}. */
        INPUT_BACKEND
    }

    /**
     * The bot's classes the SDK's values live in, one constant each, named by its parts: {@code SDK} is
     * {@code Sdk.java}, {@code SCREENS} is {@code Screens.java}. Studio writes the class when a bot lacks it; a bot
     * never names this enum. {@code RUNNING}, {@code GAME} and {@code SETTINGS} are the SDK's parameter groups,
     * {@code Running.java}, {@code Game.java} and {@code Settings.java} in the bot's private {@code params/}, each a
     * category of the Parameters window.
     */
    enum Holder {
        SDK,
        RUNNING,
        GAME,
        SETTINGS,
        PLANS,
        GOALS,
        PICTURES,
        TAGS,
        DIGITS,
        TEXTS,
        ELEMENTS,
        SHAPES,
        STATES,
        SCREENS,
        GROUPS
    }
}
