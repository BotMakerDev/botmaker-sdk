// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.plugin.api.TypeHolder;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.plugin.api.value.DeclaredCall;
import com.botmaker.plugin.api.value.DeclaredCallType;
import com.botmaker.plugin.api.value.DeclaredType;
import com.botmaker.plugin.api.value.PluginType;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.bot.GameVm;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.bot.LaunchChoice;
import com.botmaker.sdk.api.bot.Launcher;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Instance;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.input.KeySequence;
import com.botmaker.sdk.api.input.MouseButton;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Role;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.text.OcrOptions;
import com.botmaker.sdk.api.text.Text;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.ImageTemplateGroup;
import com.botmaker.sdk.api.vision.PictureTag;
import com.botmaker.sdk.api.vision.Precision;
import com.botmaker.sdk.internal.capture.CurrentSource;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.vision.TemplateNames;
import com.botmaker.sdk.plugin.editors.AccountEditors;
import com.botmaker.sdk.plugin.editors.BackendEditors;
import com.botmaker.sdk.plugin.editors.CaptureSourceEditors;
import com.botmaker.sdk.plugin.editors.GeometryEditors;
import com.botmaker.sdk.plugin.editors.InputEditors;
import com.botmaker.sdk.plugin.editors.PlaceEditors;
import com.botmaker.sdk.plugin.editors.LauncherEditors;
import com.botmaker.sdk.plugin.editors.OcrEditors;
import com.botmaker.sdk.plugin.editors.PrecisionEditors;
import com.botmaker.sdk.plugin.editors.ScreenEditors;
import com.botmaker.sdk.plugin.editors.SecretEditors;
import com.botmaker.sdk.plugin.editors.TemplateEditors;
import com.botmaker.sdk.plugin.settings.VmEditors;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * The types the SDK declares and the calls inside its values that are not types of their own: a picture and a
 * group of them, how exactly to match one, how to read text, three geometry shapes, three enums, a key
 * combination and a key sequence, and the capture source. The vision results a bot holds but nobody edits are
 * not here: each is its {@code api} method marked {@code @Fills} ({@code Vision.lastMatch()}), and the host
 * declares them.
 *
 * <p>{@code SdkPlugin} names this class and the other holders ({@code .types(SdkTypes.class, …)}); the host
 * takes what {@link #types()} and {@link #components()} list, in their order. So the types are listed in the
 * order a menu offers them: the vision types, the geometry ones, the input types, the capture source and the
 * picture group. A host offers plugin-basics' types before them. Two shapes of one class are tried in list
 * order too.
 *
 * <p>Each type is one {@link PluginType#value} declaration, whose steps ask in order for what a fresh one is,
 * how a person edits it and how its Java is written. A factory is a method reference and each part an
 * accessor, so there is no method name to misspell and no build to write: the host invokes the factory on
 * the parts. A record's call is its canonical constructor, so the geometry types and {@link Precision} state
 * nothing about their parts at all.
 *
 * <p>The JDK's own values — text, a flag, numbers, a colour, a date, a duration — are plugin-basics'
 * ({@code com.botmaker.plugin.basics.values.BasicsTypes}). What is here is what a bot's own API names.
 *
 * <h2>The identity is the class, so a rename in {@code api.*} breaks this file</h2>
 *
 * <p>Every one of these names a real {@link Class}, which is the whole of what the host indexes on: a
 * project's file says {@code com.botmaker.sdk.api.geometry.Point} because that is what the field is declared
 * as. A renamed factory or accessor is a compile error here rather than a call written into a bot's file.
 *
 * @see CaptureTypes the calls a {@code CaptureSource} is written as
 * @see SettingsTypes the calls a {@code BotSettings} is written as
 */
public final class SdkTypes implements TypeHolder {

    private SdkTypes() {
    }

    @Override
    public List<PluginType<?>> types() {
        return List.of(IMAGE_TEMPLATE, PRECISION, OCR_OPTIONS, DIGIT_SET, WORDS, ELEMENT, POINT, RECT, SIZE, AREA,
                KEY, MOUSE_BUTTON, COMBO, KEY_SEQUENCE, CAPTURE_SOURCE, IMAGE_TEMPLATE_GROUP, LAUNCHER, LAUNCH_CHOICE,
                GAME_VM, INSTANCE, PLACE, ACCOUNT, GOOGLE_ACCOUNT, SECRET, STATE, WHERE, REFERENCE_VERSION, RENDERER, GAME_UPDATES, GAME_VERSION, DISPLAY_BACKEND,
                INPUT_BACKEND);
    }

    @Override
    public List<ComponentType<?>> components() {
        List<ComponentType<?>> all = new ArrayList<>(List.of(PICTURE_TAG, COMBO_HELD, STEP));
        all.addAll(PRECISION_WITHERS);
        all.addAll(ELEMENT_BY_OTHER_CLUES);
        all.addAll(PLACE_ELSEWHERE);
        all.addAll(ACCOUNT_OTHERS);
        all.add(OCR_CHAIN);
        return all;
    }

    private static ImageTemplate placeholder() {
        return new ImageTemplate(TemplateNames.pathFor(TemplateNames.DEFAULT_TEMPLATE_NAME));
    }

    /**
     * A named picture, {@code new ImageTemplate("images/ore.png")}.
     *
     * <p><b>The one type whose fresh value is a choice rather than a fallback.</b> A new picture value
     * points at the placeholder every project ships, because an empty chip is a value the bot cannot run
     * on and no amount of reasoning about an empty {@code ImageTemplate} discovers that.
     */
    public static final DeclaredCallType<ImageTemplate> IMAGE_TEMPLATE = PluginType.value(ImageTemplate.class)
            .fresh(SdkTypes::placeholder)
            .editor(() -> TemplateEditors::template)
            .preview(() -> TemplateEditors::preview)
            .writtenAs(ImageTemplate::new)
            .with(ImageTemplate::at, ImageTemplate::place)
            .with(ImageTemplate::in, ImageTemplate::frame)
            .with(ImageTemplate::tags, ImageTemplate::tags)
            .with(ImageTemplate::frames, ImageTemplate::frames);

    /**
     * A tag spelled out, {@code PictureTag.named("UI")}: what a {@code Tags} constant holds. A tag inside a picture is
     * a reference to that constant ({@link BotConstants#tag}) and is written only as the constant.
     */
    public static final DeclaredCall<PictureTag> PICTURE_TAG = ComponentType.part(PictureTag.class)
            .<String, PictureTag>writtenAs(PictureTag::named, PictureTag::name)
            .when(tag -> BotConstants.tagName(tag) == null);

    /**
     * How exact a pixel match has to be.
     *
     * <p>{@code Precision.DEFAULT} rather than {@code new Precision(0, 0, 0)}: a zero tolerance matches
     * nothing and a zero minimum area matches everything, so neither end of the range is a sensible start.
     * Built through the record's own canonical constructor, which is where the clamping to what a match can
     * actually use lives — so a hand-edited number is clamped exactly as a picked one is.
     */
    public static final DeclaredCallType<Precision> PRECISION = PluginType.value(Precision.class)
            .fresh(() -> Precision.DEFAULT)
            .editor(() -> PrecisionEditors::precision)
            .writtenAsRecord();

    /**
     * How {@code Text} reads the screen: languages, lines or words, a character whitelist, the upscale and the
     * clean-up. A fresh one is what {@code Text} reads with when handed none, except that "any character" is
     * {@code ""}: the value is written as the record's constructor, and the host writes no {@code null} part.
     * A chain a person writes — {@code OcrOptions.defaults().upscale(3.0)} — is read through
     * {@link #OCR_CHAIN}.
     */
    public static final DeclaredCallType<OcrOptions> OCR_OPTIONS = PluginType.value(OcrOptions.class)
            .fresh(() -> Text.DEFAULT_OPTIONS.charWhitelist(""))
            .editor(() -> OcrEditors::options)
            .writtenAsRecord();

    /**
     * A game font's digits as pictures: {@code new DigitSet("digits/gold")}, and {@code .in(…)}
     * only when they were cut from a frame of another size than the bot's (2026-10-11).
     */
    public static final DeclaredCallType<DigitSet> DIGIT_SET = PluginType.value(DigitSet.class)
            .fresh(() -> new DigitSet("digits/digits"))
            .editor(() -> OcrEditors::digits)
            .writtenAs(DigitSet::new)
            .with(DigitSet::in, DigitSet::frame);

    /** A text of the bot's, {@code Words.of("Dragons")}: what a text field of the map types (2026-10-22). */
    public static final DeclaredCallType<Words> WORDS = PluginType.value(Words.class)
            .fresh(() -> Words.of(""))
            .editor(() -> OcrEditors::words)
            .writtenAs(Words::of);

    /**
     * An app's input found in the screen's tree, {@code Element.byId("title").text(Texts.BATTERY)}, and each other clue
     * only when it has it (2026-10-31). Written by its first clue's factory, id, label, text then holding:
     * {@code byText} here, the others in {@link #ELEMENT_BY_OTHER_CLUES}. An element it is inside or below is written
     * as its constant. A fresh one is found by no words; picking it on a frozen frame in 🗺 Screens names it.
     */
    public static final DeclaredCallType<Element> ELEMENT = PluginType.value(Element.class)
            .fresh(() -> Element.byText(Words.of("")))
            .editor(() -> ScreenEditors::element)
            .writtenAs(Element::byText)
            .when(element -> element.id() == null && element.label() == null && element.text() != null);

    /**
     * {@link #ELEMENT} by another first clue: {@code Element.byId(…)}, a website's {@code byRole(…)}, {@code byLabel(…)},
     * {@code byHolding(…)},
     * {@code byContaining(…)}, {@code textField()}, {@code passwordField()} or, a website's part nothing names,
     * {@code ofRole(…)}.
     * Every factory rebuilds an element with every clue, so a {@code when} says which first clue it is written by.
     */
    public static final List<DeclaredCall<Element>> ELEMENT_BY_OTHER_CLUES = List.of(
            ComponentType.part(Element.class).<String, Element>writtenAs(Element::byId)
                    .when(element -> element.id() != null),
            ComponentType.part(Element.class).<Role, Words, Element>writtenAs(Element::byRole)
                    .when(element -> element.id() == null && element.label() != null && element.role() != null),
            ComponentType.part(Element.class).<Words, Element>writtenAs(Element::byLabel)
                    .when(element -> element.id() == null && element.label() != null && element.role() == null),
            ComponentType.part(Element.class).<Words, Element>writtenAs(Element::byHolding)
                    .when(element -> element.id() == null && element.label() == null && element.text() == null
                            && element.holding() != null),
            ComponentType.part(Element.class).<Words, Element>writtenAs(Element::byContaining)
                    .when(element -> noWords(element) && element.containing() != null),
            ComponentType.part(Element.class).<Element>writtenAs(Element::textField)
                    .when(element -> noWords(element) && element.containing() == null && element.isField()),
            ComponentType.part(Element.class).<Element>writtenAs(Element::passwordField)
                    .when(element -> noWords(element) && element.containing() == null && element.isPassword()),
            ComponentType.part(Element.class).<Role, Element>writtenAs(Element::ofRole)
                    .when(element -> noWords(element) && element.containing() == null && !element.isField()
                            && !element.isPassword() && element.role() != null));

    /** Whether {@code element} has no id, label, text or holding: a first clue past those writes it. */
    private static boolean noWords(Element element) {
        return element.id() == null && element.label() == null && element.text() == null && element.holding() == null;
    }

    /**
     * A point on the screen. Its editor asks the host for this declaration ({@code ValueContext.declared}),
     * which is where the arity, the parts and the way back from a row of numbers to a value come from — so "a
     * Point has two numbers" is stated once, by the record. The same holds for {@link #RECT} and {@link #SIZE}.
     */
    public static final DeclaredCallType<Point> POINT = PluginType.value(Point.class)
            .fresh(() -> new Point(0, 0))
            .editor(() -> GeometryEditors::point)
            .writtenAsRecord();

    /** A rectangle on the screen: where it is, then how big it is. */
    public static final DeclaredCallType<Rect> RECT = PluginType.value(Rect.class)
            .fresh(() -> new Rect(0, 0, 0, 0))
            .editor(() -> GeometryEditors::rect)
            .writtenAsRecord();

    /**
     * {@code Area.of(ImageTemplate, double, double, double, double)}: a box measured from a picture, in its widths and
     * heights (2026-11-09), where a readout reads, a caption's words are read and a drag lets go. Drawn as a pill
     * showing the anchor and the box ({@link GeometryEditors#area}), never four numbers to type: they are computed
     * from two cuts. A fresh one is a box the placeholder picture's size, right beside it.
     */
    public static final DeclaredCallType<Area> AREA = PluginType.value(Area.class)
            .fresh(() -> Area.of(placeholder(), 1, 0, 1, 1))
            .editor(() -> GeometryEditors::area)
            .preview(() -> GeometryEditors::areaPreview)
            .writtenAs(Area::of);

    /** A width and a height, with no position. */
    public static final DeclaredCallType<Size> SIZE = PluginType.value(Size.class)
            .fresh(() -> new Size(0, 0))
            .editor(() -> GeometryEditors::size)
            .writtenAsRecord();

    /**
     * One of the SDK's meanings of a button's look, {@code State.DISABLED}. A look's slot takes any
     * {@link ButtonState}, the bot's own {@code States.Blocks.MAXED} too, which its open set writes; this keeps the
     * SDK's enum read and written as its constant.
     */
    public static final PluginType<State> STATE = PluginType.value(State.class)
            .firstConstant()
            .editor(() -> ScreenEditors::state)
            .writtenAsConstant();

    /** A key on the keyboard. An enum's Java is its constant, so it needs no call. */
    public static final PluginType<Key> KEY = PluginType.value(Key.class)
            .firstConstant()
            .editor(() -> InputEditors::key)
            .writtenAsConstant();

    /** A mouse button. */
    public static final PluginType<MouseButton> MOUSE_BUTTON = PluginType.value(MouseButton.class)
            .firstConstant()
            .editor(() -> InputEditors::mouseButton)
            .writtenAsConstant();

    /**
     * Where the game runs, {@code gameRunsIn()}: declared so the host knows its class and the Parameters window picks a
     * constant on the card, rather than showing it as read-only Java (2026-11-30).
     */
    public static final PluginType<BotSettings.Where> WHERE = PluginType.value(BotSettings.Where.class)
            .firstConstant()
            .editor(() -> BackendEditors::where)
            .writtenAsConstant();

    /** The reference device a bot's map was made on, {@code Sdk.referenceDevice()}; declared as {@link #WHERE} is (2026-12-06). */
    public static final PluginType<ReferenceVersion> REFERENCE_VERSION = PluginType.value(ReferenceVersion.class)
            .firstConstant()
            .editor(() -> BackendEditors::referenceVersion)
            .writtenAsConstant();

    /** How the reference device draws, {@code Sdk.renderer()}; declared as {@link #WHERE} is, warning on FAST (2026-12-06). */
    public static final PluginType<Renderer> RENDERER = PluginType.value(Renderer.class)
            .firstConstant()
            .editor(() -> BackendEditors::renderer)
            .writtenAsConstant();

    /** Whether BotMaker updates the bot's games, {@code Sdk.gameUpdates()}; declared as {@link #WHERE} is (2026-12-06). */
    public static final PluginType<GameUpdates> GAME_UPDATES = PluginType.value(GameUpdates.class)
            .firstConstant()
            .editor(() -> BackendEditors::gameUpdates)
            .writtenAsConstant();

    /**
     * One game version the map was made on, {@code GameVersion.of("com.example.game", 41, "1.4.1")} in
     * {@code Sdk.mappedOn()}: BotMaker writes it, so its editor only says it (2026-12-06).
     */
    public static final DeclaredCallType<GameVersion> GAME_VERSION = PluginType.value(GameVersion.class)
            .fresh(() -> GameVersion.of("", 0, ""))
            .editor(() -> BackendEditors::gameVersion)
            .writtenAs(GameVersion::of);

    /** Which private display hosts the game, {@code displayBackend()}; declared as {@link #WHERE} is. */
    public static final PluginType<BotSettings.DisplayBackend> DISPLAY_BACKEND =
            PluginType.value(BotSettings.DisplayBackend.class)
                    .firstConstant()
                    .editor(() -> BackendEditors::displayBackend)
                    .writtenAsConstant();

    /** How input reaches the game, {@code inputBackend()}; declared as {@link #WHERE} is. */
    public static final PluginType<BotSettings.InputBackend> INPUT_BACKEND =
            PluginType.value(BotSettings.InputBackend.class)
                    .firstConstant()
                    .editor(() -> BackendEditors::inputBackend)
                    .writtenAsConstant();

    /**
     * Keys pressed together, written {@code Combo.of(Key.CTRL, Key.S)}: a run of keys, as
     * {@link #IMAGE_TEMPLATE_GROUP} is a run of pictures. A fresh one is Ctrl+S, the combination a recorded
     * bot most often starts with. A held combo is written through {@link #COMBO_HELD}.
     */
    public static final DeclaredCallType<Combo> COMBO = PluginType.value(Combo.class)
            .fresh(() -> Combo.of(Key.CTRL, Key.S))
            .editor(() -> InputEditors::combo)
            .writtenAsEach(Combo::of, Combo::keys);

    /**
     * {@code combo.held(d)}: a held combo, written on the combo without its hold. {@link #COMBO}'s factory
     * has no hold, so a held combo does not survive it, and that is when the host writes this chain instead.
     */
    public static final DeclaredCall<Combo> COMBO_HELD = ComponentType.part(Combo.class)
            .writtenAs(Combo::held, combo -> combo.held(Duration.ZERO), Combo::hold);

    /** {@code KeySequence.step(combo, after)}: one step of a sequence, never declared or picked on its own. */
    public static final DeclaredCall<KeySequence.Press> STEP = ComponentType.part(KeySequence.Press.class)
            .writtenAs(KeySequence::step);

    /**
     * Combos one after another, written {@code KeySequence.of(step(…), step(…))}: a run of {@link #STEP}s. A
     * fresh one is select all, wait 100 ms, copy — two steps, so the editor opens on what a sequence is for.
     */
    public static final DeclaredCallType<KeySequence> KEY_SEQUENCE = PluginType.value(KeySequence.class)
            .fresh(() -> KeySequence.of(KeySequence.step(Combo.of(Key.CTRL, Key.A), Duration.ofMillis(100)),
                    KeySequence.step(Combo.of(Key.CTRL, Key.C), Duration.ZERO)))
            .editor(() -> InputEditors::sequence)
            .writtenAsEach(KeySequence::of, KeySequence::steps);

    /**
     * Where a bot reads pixels from. An interface, so it is written as whichever of {@link CaptureTypes}' calls
     * builds it. A fresh one is the ambient source, which keeps following the project's source when that
     * changes later; a concrete source would freeze the declaration into what was true when it was made.
     *
     * <p>Drawn as a pill opening the source tiles ({@link CaptureSourceEditors}).
     */
    public static final DeclaredType<CaptureSource> CAPTURE_SOURCE = PluginType.value(CaptureSource.class)
            .fresh(CurrentSource::new)
            .editor(() -> CaptureSourceEditors::source)
            .preview(() -> CaptureSourceEditors::preview)
            .writtenAsParts();

    /**
     * Several pictures, written {@code ImageTemplateGroup.of(a, b)}. A fresh one holds the placeholder
     * picture, for the reason a fresh {@code ImageTemplate} is it: an empty group is a value the bot cannot
     * match anything with. Drawn by the same picture row as a run of picture arguments.
     */
    public static final DeclaredCallType<ImageTemplateGroup> IMAGE_TEMPLATE_GROUP =
            PluginType.value(ImageTemplateGroup.class)
                    .fresh(() -> ImageTemplateGroup.of(placeholder()))
                    .editor(() -> TemplateEditors::group)
                    .writtenAsEach(ImageTemplateGroup::of, ImageTemplateGroup::templates);

    /**
     * One launcher the bot starts its game from, {@code Launcher.of("heroic:43d4…")}: drawn as a pill naming the
     * game that opens 🎮 Game ({@link LauncherEditors}). A fresh one names no game.
     */
    public static final DeclaredCallType<Launcher> LAUNCHER = PluginType.value(Launcher.class)
            .fresh(() -> Launcher.of(""))
            .editor(() -> LauncherEditors::launcher)
            .preview(() -> LauncherEditors::preview)
            .writtenAs(Launcher::of);

    /**
     * Which of the bot's launchers a run starts, {@code LaunchChoice.of("steam:570")}: drawn as a pill offering only
     * the author's games this computer can start ({@link LauncherEditors#choice}). A fresh one picks none, so a
     * run starts the first available.
     */
    public static final DeclaredCallType<LaunchChoice> LAUNCH_CHOICE = PluginType.value(LaunchChoice.class)
            .fresh(() -> LaunchChoice.of(""))
            .editor(() -> LauncherEditors::choice)
            .preview(() -> LauncherEditors::choicePreview)
            .writtenAs(LaunchChoice::of);

    /**
     * The game VM the game runs in, {@code GameVm.of("win11")}: drawn as this computer's VMs with their setup, screen
     * and power ({@link VmEditors}, 2026-11-09). A fresh one names none, so a run takes the one VM there is.
     */
    public static final DeclaredCallType<GameVm> GAME_VM = PluginType.value(GameVm.class)
            .fresh(() -> GameVm.of(""))
            .editor(() -> VmEditors::vm)
            .preview(() -> VmEditors::preview)
            .writtenAs(GameVm::of);

    /**
     * The emulator instance a run played on before places, {@code Instance.named("LDPlayer-3")}: still read, so the
     * SDK's {@code @Migrate} rule can rewrite a bot's leftover value into a {@link #PLACE}. Drawn as its name, read
     * only: nothing picks an instance any more.
     */
    @Deprecated(forRemoval = true)
    public static final DeclaredCallType<Instance> INSTANCE = PluginType.value(Instance.class)
            .fresh(() -> Instance.named(""))
            .editor(() -> PlaceEditors::oldInstance)
            .writtenAs(Instance::named);

    /**
     * Where a run plays (2026-11-26): {@code Place.android("Pixel 10")} here, the other kinds in
     * {@link #PLACE_ELSEWHERE}. A fresh one is the Android place naming none, so the capture source's own instance is
     * used.
     */
    public static final DeclaredCallType<Place> PLACE = PluginType.value(Place.class)
            .fresh(() -> Place.android(""))
            .editor(() -> PlaceEditors::place)
            .preview(() -> PlaceEditors::preview)
            .writtenAs(Place::android);

    /**
     * {@link #PLACE} on this PC: {@code Place.desktop()}, {@code Place.privateDisplay(2)} or {@code Place.vm("win11")}.
     * Equality picks the factory; only the private display's says when, as it refuses display 0.
     */
    public static final List<DeclaredCall<Place>> PLACE_ELSEWHERE = List.of(
            ComponentType.part(Place.class).<Place>writtenAs(Place::desktop),
            ComponentType.part(Place.class).<Integer, Place>writtenAs(Place::privateDisplay)
                    .when(place -> place.kind() == Place.Kind.PRIVATE_DISPLAY),
            ComponentType.part(Place.class).<String, Place>writtenAs(Place::vm));

    /**
     * A game account of this PC's book (2026-11-27): {@code Account.of("emu-app:com.game", "main")}, then
     * {@code .signsInWith(Account.google(…))} and {@code .playsAt(Place.android(…))} when it has those links, and
     * {@code .note(…)}. The Google, Facebook and mail accounts it signs in with are {@link #ACCOUNT_OTHERS}. A fresh one
     * names none.
     */
    public static final DeclaredCallType<Account> ACCOUNT = PluginType.value(Account.class)
            .fresh(Account::none)
            .editor(() -> AccountEditors::account)
            .preview(() -> AccountEditors::preview)
            .<String, String, Account>writtenAs(Account::of)
            .with(Account::signsInWith, account -> account.signsInWith().orElse(null))
            .with(Account::playsAt, account -> account.playsAt().orElse(null))
            .when(account -> account.kind() == Account.Kind.LAUNCH_TARGET);

    /**
     * A Google account of this PC's book as a bot's own parameter holds it (2026-11-30):
     * {@code GoogleAccount.of("a@gmail.com")}. A fresh one names none; its editor offers the book's Google accounts.
     */
    public static final DeclaredCallType<GoogleAccount> GOOGLE_ACCOUNT = PluginType.value(GoogleAccount.class)
            .fresh(GoogleAccount::none)
            .editor(() -> AccountEditors::googleAccount)
            .preview(() -> AccountEditors::googlePreview)
            .writtenAs(GoogleAccount::of);

    /** {@link #ACCOUNT} of another kind: {@code Account.google("a@gmail.com")}, {@code .facebook(…)}, {@code .mail(…)}. */
    public static final List<DeclaredCall<Account>> ACCOUNT_OTHERS = List.of(
            ComponentType.part(Account.class).<String, Account>writtenAs(Account::google)
                    .when(account -> account.kind() == Account.Kind.GOOGLE),
            ComponentType.part(Account.class).<String, Account>writtenAs(Account::facebook)
                    .when(account -> account.kind() == Account.Kind.FACEBOOK),
            ComponentType.part(Account.class).<String, Account>writtenAs(Account::mail)
                    .when(account -> account.kind() == Account.Kind.MAIL));

    /**
     * A secret this PC keeps, {@code Secret.of("farm password")} (2026-11-17): picked from those kept, or added. A
     * fresh one names none.
     */
    public static final DeclaredCallType<Secret> SECRET = PluginType.value(Secret.class)
            .fresh(() -> Secret.of(""))
            .editor(() -> SecretEditors::secret)
            .preview(() -> SecretEditors::preview)
            .writtenAs(Secret::of);

    /**
     * {@code precision.tolerance(d)}, {@code .minArea(n)} and {@code .minCount(n)}: the chains a person
     * writes on a named precision ({@code Precision.TIGHT.minArea(400)}), read as the value they build.
     * Instance factories, so the host never writes them: an edited precision is written as
     * {@link #PRECISION} writes it.
     */
    public static final List<DeclaredCall<Precision>> PRECISION_WITHERS = List.of(
            ComponentType.part(Precision.class).writtenAs(Precision::tolerance, p -> p, Precision::deltaE),
            ComponentType.part(Precision.class).writtenAs(Precision::minArea, p -> p, Precision::minArea),
            ComponentType.part(Precision.class).writtenAs(Precision::minCount, p -> p, Precision::minCount));

    /**
     * {@code OcrOptions.defaults()} and its {@code @Link}s, the chain a person writes
     * ({@code OcrOptions.defaults().level(TextResult.Level.LINE).charWhitelist("0123456789")}), read as
     * the value it builds, its links in any order. Never what an edited value is written as: {@link #OCR_OPTIONS}
     * is declared first and its record constructor writes every value. {@code languages(OcrLanguage...)} is
     * not among the links; its {@code String} twin is.
     */
    public static final DeclaredCall<OcrOptions> OCR_CHAIN = ComponentType.part(OcrOptions.class)
            .writtenAs(OcrOptions::defaults);
}
