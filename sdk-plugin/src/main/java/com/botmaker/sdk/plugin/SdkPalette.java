// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.PaletteHolder;
import com.botmaker.plugin.api.catalog.Category;
import com.botmaker.plugin.api.palette.PaletteSteps;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.bot.Bot;
import com.botmaker.sdk.api.explore.Discover;
import com.botmaker.sdk.api.explore.ExploreMap;
import com.botmaker.sdk.api.explore.KeepExploring;
import com.botmaker.sdk.api.bot.PopupGuard;
import com.botmaker.sdk.api.explore.SetupWalk;
import com.botmaker.sdk.api.explore.WalkToScreen;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.ask.Ask;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.input.Keyboard;
import com.botmaker.sdk.api.input.Mouse;
import com.botmaker.sdk.api.input.MouseButton;
import com.botmaker.sdk.api.random.Chance;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Navigate;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.signin.Accounts;
import com.botmaker.sdk.api.signin.SignIn;
import com.botmaker.sdk.api.sound.Sound;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.OcrOptions;
import com.botmaker.sdk.api.text.Text;
import com.botmaker.sdk.api.text.TextMatch;
import com.botmaker.sdk.api.time.Time;
import com.botmaker.sdk.api.time.Wait;
import com.botmaker.sdk.api.vision.ImageClicker;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageScroller;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.ImageWaiter;
import com.botmaker.sdk.api.vision.MatchBranch;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.api.vision.Matches;
import com.botmaker.sdk.api.vision.Pixel;
import com.botmaker.sdk.api.vision.ScreenWait;
import com.botmaker.sdk.api.vision.Vision;
import com.botmaker.sdk.internal.capture.Window;
import com.botmaker.sdk.internal.emulator.Emulator;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.internal.launch.Game;
import com.botmaker.sdk.internal.launch.LaunchTarget;
import com.botmaker.sdk.internal.launch.Target;
import com.botmaker.shared.emulator.tree.UiTree;
import com.botmaker.shared.launch.LaunchSpec;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

/**
 * The SDK's palette, as steps: the classes a bot is offered, and what Studio's menus and a run's trace say of their
 * members. The library carries no mark of it: every fact of the palette is here, beside the plugin that offers it.
 *
 * <p>A hidden member's reason says why a menu leaves it out; a bot may still write it in Java. An override hides
 * nothing of the member it overrides, so each {@code capture()} a bot could reach is hidden on its own class.
 */
public final class SdkPalette implements PaletteHolder {

    private static final Category BOT = Category.of("bot", "Bot");
    private static final Category CAPTURE = Category.of("capture", "Capture");
    private static final Category CONSOLE = Category.of("console", "Console");
    private static final Category INTERACTION = Category.of("interaction", "Interaction");
    private static final Category SIGN_IN = Category.of("signin", "Sign-in");
    private static final Category SOUND = Category.of("sound", "Sound");
    private static final Category UTILITIES = Category.of("util", "Utilities");
    private static final Category VISION = Category.of("vision", "Vision");

    private static final String CAPTURE_HALF = "the CaptureSource half of this type; hidden there and hidden here, "
            + "since an override carries none of the interface's palette";
    private static final String NO_READOUT = "as read: no block can pick a readout yet";

    @Override
    @SuppressWarnings("deprecation") // ask.Ask stays offered until it is removed
    public PaletteSteps palette() {
        return PaletteSteps.of()
                .offer(Bot.class, BOT, "🤖", "")
                .offer(Source.class, CAPTURE, "🎯", "")
                .offer(Keyboard.class, INTERACTION, "⌨", "")
                .offer(Mouse.class, INTERACTION, "🖱", "")
                .offer(Chance.class, UTILITIES, "🎲", "")
                .offer(Navigate.class, INTERACTION, "🗺", "")
                .offer(Accounts.class, SIGN_IN, "🔑", "")
                .offer(SignIn.class, SIGN_IN, "🔑", "")
                .offer(Sound.class, SOUND, "🔊", "")
                .offer(Text.class, VISION, "🔤", "")
                .offer(Time.class, UTILITIES)
                .offer(Wait.class, INTERACTION, "⏱", "")
                .offer(ImageClicker.class, VISION, "👆", "")
                .offer(ImageFinder.class, VISION, "🔍", "")
                .offer(ImageScroller.class, VISION, "👆", "")
                .offer(ImageWaiter.class, VISION, "⏳", "")
                .offer(Pixel.class, VISION, "🎨", "")
                .offer(ScreenWait.class, VISION, "🖥", "")
                .offer(Vision.class, VISION, "👁", "")
                .offer(Ask.class, CONSOLE, "❓", "")

                .entryPoint((Ref.Void1<Class<?>[]>) Bot::run)
                .label((Ref.Void1<Class<?>[]>) Bot::run, "Run the bot's plan")
                .label((Ref.Void1<String>) Bot::stop, "Stop, saying why")
                .untraced((Ref.Void1<Class<?>[]>) Bot::run, (Ref.Void2<Runnable, Class<?>[]>) Bot::trial)
                // What a bot types can be a password, and a run's trace writes a call's arguments down.
                .untraced((Ref.Void1<String>) Keyboard::type, (Ref.Void2<CaptureSource, String>) Keyboard::type,
                        (Ref.Of2<Button, String, Pressed>) Navigate::type)

                .fills(Text::lastMatch, "Text found")
                .fills(Matches::none, "Pictures found")
                .fills(Vision::lastColorMatch, "Colour match")
                .fills(Vision::lastMatch, "Picture match")

                .byDefault((Ref.Void1<Combo>) Keyboard::combo)
                .byDefault((Ref.Void1<Double>) Wait::seconds)
                .byDefault((Ref.Of1<Duration, Boolean>) Game::waitForDefaultSource)
                .byDefault((Ref.Of2<CaptureSource, Duration, Boolean>) Game::waitForLaunch)
                .byDefault((Ref.Of1<Duration, Boolean>) Target::waitForLaunch)

                .readsScreen(
                        (Ref.Of2<Readout, Class<Object>, List<Object>>) Navigate::reads,
                        (Ref.Of1<Readout, Optional<String>>) Navigate::read,
                        (Ref.Of1<Readout, OptionalLong>) Navigate::number,
                        (Ref.Of0<TextMatch>) Text::lastMatch,
                        (Ref.Of0<String>) Text::read,
                        (Ref.Of1<CaptureSource, String>) Text::read,
                        (Ref.Of2<CaptureSource, OcrOptions, String>) Text::read,
                        (Ref.Of0<List<TextMatch>>) Text::lastMatchList,
                        (Ref.Of2<CaptureSource, DigitSet, OptionalLong>) Text::readDigits,
                        (Ref.Of1<DigitSet, OptionalLong>) Text::readDigits,
                        (Ref.Of1<TextMatch, String>) TextMatch::text)

                .hidden((Ref.Void2<Runnable, Class<?>[]>) Bot::trial,
                        "the entry Studio's Try calls; a bot runs through run()")
                .hidden((Ref.Void0) Bot::startGame, "the start BotMaker's own runs call; run() starts the game itself")
                .hidden((Ref.Void1<Integer>) Bot::restartGame,
                        "the restart BotMaker's own runs call; run() recovers the game itself")
                .hidden((Ref.Void1<String[]>) Discover::main, "Studio's Discover run")
                .hidden((Ref.Void1<String[]>) ExploreMap::main, "Studio's Explore map run")
                .hidden((Ref.Void1<String[]>) KeepExploring::main, "Studio's Keep exploring run")
                .hidden((Ref.Void1<String[]>) SetupWalk::main, "the SDK's Set up the game run")
                .hidden((Ref.Void1<String[]>) WalkToScreen::main, "Studio's Walk to screen run")
                .hidden((Ref.Void0) PopupGuard::uncover,
                        "called by the waits when they time out; a bot never calls it")
                .hidden((Ref.Of1<CaptureSource, BufferedImage>) CaptureSource::capture,
                        "raw pixels are what Vision, Pixel and Text consume on the bot's behalf; a bot holding a "
                                + "BufferedImage has left the API and has nothing in it to call")
                .hidden((Ref.Of1<CaptureSource, Boolean>) CaptureSource::hasWindowIdentity,
                        "how the launch stack decides whether a source can be focused; not a question a bot asks")
                .hidden((Ref.Of1<CaptureSource, CaptureSource>) CaptureSource::base,
                        "the other half of region()'s bookkeeping — see subRegion()")
                .hidden((Ref.Of1<CaptureSource, Rect>) CaptureSource::subRegion,
                        "how a region source reports the crop it applies, so coordinates can be shifted back; a "
                                + "bot names the region it wants with region(), it does not read one back")
                .hidden((Ref.Of1<Key, Integer>) Key::nativeCode,
                        "the platform translation this enum exists to spare a bot from doing; a menu offering it "
                                + "invites a bot to reason about key codes, which is exactly what Key removes")
                .hidden((Ref.Of1<Key, String>) Key::label,
                        "display text for an editor; a bot compares keys, never their labels")
                .hidden((Ref.Of1<String, Optional<Key>>) Key::named,
                        "reads a key a person typed, for an assistant or an editor; a bot names the constant")
                .hidden((Ref.Void1<Integer>) Mouse::scroll,
                        "a signed notches is the ambiguity scrollUp/scrollDown remove; this method's own javadoc "
                                + "already prefers them, and the menu offering all three as equals contradicted it")
                .hidden((Ref.Of1<MouseButton, Integer>) MouseButton::code,
                        "the native button number is the detail this enum exists to name; a bot picks a constant")
                .hidden((Ref.Of2<Readout, Class<Object>, List<Object>>) Navigate::reads, NO_READOUT)
                .hidden((Ref.Of1<Do, Pressed>) Navigate::press, "no block can pick an action yet: written in Java")
                .hidden((Ref.Of1<Readout, Optional<String>>) Navigate::read,
                        "no block can pick a readout yet: Studio reads Screens.HOME.gold as an input; written in Java")
                .hidden((Ref.Of1<Readout, OptionalLong>) Navigate::number, NO_READOUT)
                .hidden((Ref.Of2<ImageTemplate, CaptureSource, MatchResult>) ImageFinder::bestMatch,
                        "the overlay editor's probe; a bot asks find(), which applies its confidence")
                .hidden((Ref.Of3<ImageTemplate, CaptureSource, Double, List<MatchResult>>) ImageFinder::allMatches,
                        "a screen map's copies of one button; a bot asks findAll()")
                .hidden((Ref.Of2<List<ImageTemplate>, CaptureSource, List<MatchResult>>) ImageFinder::bestMatches,
                        "the assistant's look at a whole screen; a bot asks find() or a group's whileFind")
                .hidden((Ref.Of3<List<ImageTemplate>, Integer, CaptureSource, List<MatchResult>>)
                                ImageFinder::bestMatchesNear,
                        "the assistant's look at what an action left on screen; a bot asks find() or a group's "
                                + "whileFind")
                .hidden((Ref.Of2<String, BufferedImage, ImageTemplate>) ImageTemplate::of,
                        "the assistant's check of a picture it has not saved yet; a bot names its pictures by file")
                .hidden((Ref.Void1<ImageTemplate>) ImageTemplate::unload,
                        "memory management the runtime does on its own; a bot that unloads a template mid-run "
                                + "pays a reload on the next find and gains nothing")
                .hidden((Ref.Void1<ImageTemplate>) ImageTemplate::close,
                        "the AutoCloseable half of unload(), and hidden for the same reason")
                .hidden((Ref.Of1<MatchBranch, Boolean>) MatchBranch::settled,
                        "plumbing: a bot reads the chain by writing branches, not by inspecting it")
                .hidden((Ref.Of1<Window, BufferedImage>) Window::capture, CAPTURE_HALF)
                .hidden((Ref.Of1<Emulator, BufferedImage>) Emulator::capture, CAPTURE_HALF)
                .hidden((Ref.Of1<EmulatorSource, BufferedImage>) EmulatorSource::capture, CAPTURE_HALF)
                .hidden((Ref.Of1<EmulatorSource, Optional<UiTree>>) EmulatorSource::tree,
                        "what Screens finds a bot's Elements in; a bot names an element, never a tree")
                .hidden((Ref.Of1<EmulatorSource, Optional<Set<String>>>) EmulatorSource::googleAccounts,
                        "what a run notes of its instance; a bot never reads the accounts")
                .hidden((Ref.Of1<LaunchTarget, LaunchSpec>) LaunchTarget::launchSpec,
                        "names a botmaker-shared type, which an api signature must never put in a bot's hands; "
                                + "spec() is the same answer as a String")
                .hidden((Ref.Of1<LaunchTarget, String>) LaunchTarget::runningToken,
                        "what isRunning() matches on internally; a bot asks isRunning(), not what it looked for")
                .hidden((Ref.Of0<LaunchTarget>) Target::current,
                        "hands back a LaunchTarget, which a bot cannot declare, store or pass on in Studio")
                .hidden((Ref.Void1<String>) Target::set,
                        "both overloads take what an editor cannot build: a LaunchTarget, or the launch.target "
                                + "spec grammar");
    }
}
