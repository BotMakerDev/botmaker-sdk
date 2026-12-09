// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.plugin.api.TypeHolder;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.plugin.api.value.DeclaredCall;
import com.botmaker.plugin.api.value.Held;
import com.botmaker.plugin.api.value.PluginType;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Field;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.Shades;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Resend;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.Accounts;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.internal.screens.NamedMethod;
import com.botmaker.sdk.internal.screens.RowShapes;
import com.botmaker.sdk.internal.signin.SignedInCheck;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The shapes of the {@code SCREEN_MAP} value, {@code Screens.java}: a screen's setup, its ways in, and its inputs
 * (each a field of the screen's class), as the calls the host reads and writes. None is picked on its own.
 *
 * <p>An input named inside a setup — the {@code HOME.market} of {@code .from(HOME.market)} — is a reference to that
 * field, held by its screen and field ({@code BotConstants.input}) and written back as the field, never spelled out.
 */
public final class ScreenTypes implements TypeHolder {

    private ScreenTypes() {}

    @Override
    public List<PluginType<?>> types() {
        return List.of();
    }

    @Override
    public List<ComponentType<?>> components() {
        return List.of(SETUP_SHAPE, GROUP_SETUP_SHAPE, WAY_SHAPE, WAY_ON_ITS_OWN_SHAPE, SCREEN_VARIANT_SHAPE, LOOK_SHAPE, RESEND_SHAPE,
                SHADES_SHAPE,
                RELIT_SHAPE, BUTTON_SHADE_SHAPE, SHADE_SHAPE, CHANNELS_SHAPE, GEOMETRY_SHAPE, BUTTON_SHAPE,
                BUTTON_BESIDE_SHAPE, BUTTON_ELEMENT_SHAPE, GRID_SHAPE, PLACE_ABOVE_SHAPE, PLACE_ABOVE_WORDS_SHAPE,
                PLACE_BELOW_SHAPE, PLACE_BELOW_WORDS_SHAPE, PLACE_LEFT_OF_SHAPE, PLACE_LEFT_OF_WORDS_SHAPE, PLACE_RIGHT_OF_SHAPE,
                PLACE_RIGHT_OF_WORDS_SHAPE, PLACE_NEAREST_SHAPE, PLACE_NEAREST_WORDS_SHAPE, PLACE_BETWEEN_SHAPE,
                PLACE_BETWEEN_WORDS_SHAPE, BUTTON_CYCLING_SHAPE, TEXT_FIELD_SHAPE, TEXT_FIELD_WORDS_SHAPE, TEXT_FIELD_BESIDE_SHAPE, HOTKEY_KEY_SHAPE, HOTKEY_COMBO_SHAPE, CUSTOM_SHAPE, CAPTION_SHAPE, CAPTION_SAYING_SHAPE,
                READOUT_TEXT_SHAPE, READOUT_DIGITS_SHAPE, READOUT_ELEMENT_SHAPE, READOUT_CHECKED_SHAPE, READOUT_EACH_SHAPE, SHAPE_FIELD_SHAPE, MARK_PICTURE_SHAPE, MARK_TEXT_SHAPE,
                MARK_ELEMENT_SHAPE, BUTTON_WORDS_SHAPE, STRIP_SHAPE, SCROLLING_SHAPE, INSIDE_ELEMENT_SHAPE,
                INSIDE_PICTURE_SHAPE, INSIDE_ELEMENT_SIZED_SHAPE, INSIDE_PICTURE_SIZED_SHAPE, AREA_FRAME_SHAPE,
                BESIDE_SHAPE, NODE_SHAPE, TREE_SHAPE, SCROLL_SHAPE, SCROLL_DRAG_SHAPE, PICK_FIRST_SHAPE, PICK_NTH_SHAPE, PICK_EACH_SHAPE,
                PICK_UNTIL_NONE_SHAPE, PICK_UNTIL_SHAPE, PICK_AT_SHAPE, PICK_CELL_SHAPE, PICK_WHERE_SHAPE, WHEN_SHAPE,
                AT_LEAST_SHAPE,
                AT_MOST_SHAPE, IS_SHAPE, IS_TRUE_SHAPE, IS_SET_SHAPE, IS_UNSET_SHAPE, SAME_AS_SHAPE, HAS_SHAPE,
                CONDITION_OF_SHAPE, CONDITION_ALL_SHAPE, CONDITION_ANY_SHAPE,
                CONDITION_XOR_SHAPE, CONDITION_NOT_SHAPE, SIGNED_IN_SHAPE, FIELD_FILLED_SHAPE, FIELD_VALID_SHAPE,
                FIELD_HOLDS_SHAPE, FIELD_LACKS_SHAPE, FIELD_AT_LEAST_SHAPE, FIELD_IN_RANGE_SHAPE);
    }

    /**
     * {@code Setup.named(String)} and its links, each written only when the screen has it: {@code .panelOf(…)},
     * {@code .from(…)} (then {@code .fromPick(…)},
     * {@code .fromLooks(…)}, {@code .fromWhen(…)} when its way needs them) or {@code .after(…)} on its own,
     * {@code .alsoFrom(List.of(…))}, {@code .back(…)}, {@code .variants(List.of(…))}, {@code .popup()},
     * {@code .start()}, {@code .loads(…)}, {@code .has(List.of(Groups.NAV_BAR))} and {@code .selected(…)} for the
     * groups it shows, … and {@code .at(new Point(…))} once its card was moved on 🗺 Screens' map.
     */
    public static final DeclaredCall<Setup> SETUP_SHAPE = ComponentType.part(Setup.class)
            .writtenAs(Setup::named)
            .<List<Group>>with(Setup::has, Setup::groups)
            .<Input>with(Setup::from, Setup::fromInput)
            .<Screen>with(Setup::after, Setup::fromAfter)
            .<Pick>with(Setup::fromPick, setup -> setup.from() == null ? null : setup.from().pick())
            .<ButtonState>with(Setup::fromLooks, setup -> setup.from() == null ? null : setup.from().state())
            .<BooleanSupplier>with(Setup::fromWhen, Parts.SETUP_FROM_WHEN.part(ScreenTypes::condition));

    /**
     * The conditions: a method reference crossing as the text it is written as, {@code Firestone::eventOn}, a name the
     * editor holds and never asks (the user's call, 2026-10-15), or a test of a parameter, a typed value
     * ({@link #WHEN_SHAPE}). An expression is a bot method of its own.
     */
    private static final class Parts {
        static final Held<Way, Object> WAY_WHEN = Held.as(Object.class, way -> held(way.when()));
        static final Held<Setup, Object> SETUP_FROM_WHEN = Held.as(Object.class,
                setup -> setup.from() == null ? "" : held(setup.from().when()));
        static final Held<Input, Object> INPUT_WHEN = Held.as(Object.class, input -> held(input.when()));
        static final Held<ScreenVariant, Object> VARIANT_WHEN = Held.as(Object.class, v -> held(v.when()));
        static final Held<Need.When, String> WHEN_PARAMETER = Held.as(String.class,
                when -> when.parameter() instanceof NamedParameter(String source) ? source : "");
        static final Held<SignedInCheck, String> SIGNED_IN_EMAIL = Held.as(String.class,
                check -> check.email() instanceof NamedParameter(String source) ? source : "");
        static final Held<Caption, String> CAPTION_SAYS = Held.as(String.class,
                caption -> caption.says() instanceof NamedParameter(String source) ? source : "");
        static final Held<Readout, String> READOUT_FACT = Held.as(String.class,
                readout -> factOf(readout).isEmpty() ? null : factOf(readout));
        static final Held<ShapeField, String> SHAPE_COMPONENT = Held.as(String.class,
                field -> componentOf(field).isEmpty() ? null : componentOf(field));
        static final Held<Pick, String> PICK_COMPONENT = Held.as(String.class,
                pick -> pick.component() instanceof NamedComponent(String source) ? source : null);
        static final Held<Pick, String> PICK_VALUE = Held.as(String.class,
                pick -> pick.value() instanceof NamedParameter(String source) ? source : null);
        static final Held<ParamCheck, String> ROW_COMPONENT = Held.as(String.class,
                check -> check.rowComponent() instanceof NamedComponent(String source) ? source : null);
        static final Held<ParamCheck, String> ROW_VALUE = Held.as(String.class,
                check -> check.rowValue() instanceof NamedParameter(String source) ? source : null);
        static final Held<ParamCheck, String> SAME_AS_OTHER = Held.as(String.class,
                check -> check.other() instanceof NamedParameter(String source) ? source : null);
        static final Held<Input, String> INPUT_SPENDS = Held.as(String.class,
                input -> spentOf(input).isEmpty() ? null : spentOf(input));
        static final Held<TextField, String> TYPES_PARAMETER = typedOf(false);
        static final Held<TextField, String> TYPES_SECRET = typedOf(true);
        static final Held<Custom, String> CUSTOM_METHOD = Held.as(String.class, ScreenTypes::methodOf);

        /** The parameter a field types, a secret's when {@code secret}, as its method reference's text; else null. */
        private static Held<TextField, String> typedOf(boolean secret) {
            return Held.as(String.class, field -> field.isSecret() == secret
                    && field.typedParameter() instanceof NamedParameter(String source) ? source : null);
        }
        static final Held<Condition.Of, Object> OF_METHOD = Held.as(Object.class, of -> held(of.method()));
    }

    /**
     * {@code Way.of(Input)}, {@code .pick(Pick)} through one copy of a repeated button, {@code .whenLooks(ButtonState)}
     * when it needs one look of the button, and {@code .when(…)} when a method says whether it leads here now.
     */
    public static final DeclaredCall<Way> WAY_SHAPE = ComponentType.part(Way.class)
            .writtenAs(Way::of)
            .<ButtonState>with(Way::whenLooks, Way::state)
            .<BooleanSupplier>with(Way::when, Parts.WAY_WHEN.part(ScreenTypes::condition));

    /** {@code Way.onItsOwn(Screen)}: the screen follows that one by itself, and {@code .when(…)} when it needs it. */
    public static final DeclaredCall<Way> WAY_ON_ITS_OWN_SHAPE = ComponentType.part(Way.class)
            .writtenAs(Way::onItsOwn)
            .<BooleanSupplier>with(Way::when, Parts.WAY_WHEN.part(ScreenTypes::condition));

    /**
     * {@code ScreenVariant.named(String)} and its links: {@code .markers(List.of(…))}, {@code .absent(List.of(…))},
     * {@code .inputs(List.of(…))}, {@code .when(…)}.
     */
    public static final DeclaredCall<ScreenVariant> SCREEN_VARIANT_SHAPE = ComponentType.part(ScreenVariant.class)
            .writtenAs(ScreenVariant::named)
            .<BooleanSupplier>with(ScreenVariant::when, Parts.VARIANT_WHEN.part(ScreenTypes::condition))
            .<String>with(ScreenVariant::shot, ScreenVariant::shot);

    /** {@code Look.of(ImageTemplate, ButtonState)}: another look of a button, the SDK's state or the bot's. */
    public static final DeclaredCall<Look> LOOK_SHAPE = ComponentType.part(Look.class).writtenAs(Look::of);

    /** {@code GroupSetup.named(String)} and its links: {@code .back(…)}, {@code .notes(…)}; the {@code GROUPS} set's. */
    public static final DeclaredCall<GroupSetup> GROUP_SETUP_SHAPE = ComponentType.part(GroupSetup.class)
            .writtenAs(GroupSetup::named);

    /** {@code Resend.of(Input, Duration, int)}: what a wait on the user presses when no answer comes. */
    public static final DeclaredCall<Resend> RESEND_SHAPE = ComponentType.part(Resend.class).writtenAs(Resend::of);

    /** {@code Shades.of(Shade...)}: the {@code SHADES} value, the shades the bot learned. */
    public static final DeclaredCall<Shades> SHADES_SHAPE = ComponentType.part(Shades.class)
            .writtenAsEach(Shades::of, Shades::list);

    /** {@code Shade.relit(Screens.HOME, …)}: the screens the game re-lights. */
    public static final DeclaredCall<Shade> RELIT_SHAPE = ComponentType.part(Shade.class)
            .writtenAsEach(Shade::relit, Shade::screens)
            .when(shade -> shade.kind() == Shade.Kind.RELIT);

    /**
     * {@code new Shade(kind, gain, offset, tolerance, cause, state, geometry)}: one learned shade of a button, which
     * names no screen — how every shade learned before relit ones is written, so a bot's {@code shades()} still reads.
     */
    public static final DeclaredCall<Shade> BUTTON_SHADE_SHAPE = ComponentType.part(Shade.class)
            .writtenAs((Ref.Of7<Shade.Kind, Shade.Channels, Shade.Channels, Double, Shade.Cause, ButtonState,
                    Shade.Geometry, Shade>) Shade::new, Shade::kind, Shade::gain, Shade::offset, Shade::tolerance,
                    Shade::cause, Shade::state, Shade::geometry)
            .when(shade -> shade.kind() != Shade.Kind.RELIT);

    /** {@code new Shade(kind, gain, offset, tolerance, cause, state, geometry, screens)}: one learned shade. */
    public static final DeclaredCall<Shade> SHADE_SHAPE = ComponentType.part(Shade.class).writtenAsRecord();

    /** {@code new Shade.Channels(red, green, blue)}: a shade's gain or offset. */
    public static final DeclaredCall<Shade.Channels> CHANNELS_SHAPE = ComponentType.part(Shade.Channels.class)
            .writtenAsRecord();

    /** {@code new Shade.Geometry(ring, smallest, largest, dx, dy)}: how a glow, a scale or a shift moves a button. */
    public static final DeclaredCall<Shade.Geometry> GEOMETRY_SHAPE = ComponentType.part(Shade.Geometry.class)
            .writtenAsRecord();

    /**
     * {@code Button.of(ImageTemplate)} and its links, in the order they are written. A reference to a field is written
     * only as that field.
     */
    public static final DeclaredCall<Button> BUTTON_SHAPE = pressed(ComponentType.part(Button.class)
            .<ImageTemplate, Button>writtenAs(Button::of))
            .<Grid>with(Button::grid, Button::grid)
            .when(button -> BotConstants.inputName(button) == null && !button.cycles() && button.beside() == null
                    && !button.isElement() && !button.isWords());

    /** {@code Button.of(Caption)} and the same links: words clicked where they are read, pressed by a gesture. */
    public static final DeclaredCall<Button> BUTTON_WORDS_SHAPE = pressed(ComponentType.part(Button.class)
            .<Caption, Button>writtenAs(Button::of))
            .when(Button::isWords);

    /**
     * {@code Button.of(Element)} and the links an element keeps: an app's input found in the screen's tree. Its
     * picture is the element's shot, so it is never written; nor a spot, a grid or a cycle, which an element has none
     * of.
     */
    public static final DeclaredCall<Button> BUTTON_ELEMENT_SHAPE = pressed(ComponentType.part(Button.class)
            .<Element, Button>writtenAs(Button::of))
            .when(Button::isElement);

    /**
     * {@code Button.beside(ImageTemplate, double, double)} and the same links: a spot with no picture of its own, or a
     * grid's cells, pressed at an offset from an anchor.
     */
    public static final DeclaredCall<Button> BUTTON_BESIDE_SHAPE = pressed(ComponentType.part(Button.class)
            .<ImageTemplate, Double, Double, Button>writtenAs(Button::beside, Button::picture,
                    button -> button.beside().across(), button -> button.beside().down()))
            .<Grid>with(Button::grid, Button::grid)
            .when(button -> BotConstants.inputName(button) == null && !button.cycles() && button.beside() != null);

    /**
     * A button's links past its marked ones ({@link Input}'s traits and {@code .looks(…)}): each read under another
     * name than its own, or written only as a button says it.
     */
    private static DeclaredCall<Button> pressed(DeclaredCall<Button> button) {
        return button
                .<BooleanSupplier>with(Button::when, Parts.INPUT_WHEN.part(ScreenTypes::condition))
                .<Params.Of>with(Button::spends, Parts.INPUT_SPENDS.part(ScreenTypes::fact))
                .flag(Button::repeated, ScreenTypes::repeatedWritten)
                .<Gesture>with(Button::gesture, ScreenTypes::gestureWritten)
                .<ImageTemplate>with(Button::dragsOnto, ScreenTypes::dropPicture)
                .<Area>with(Button::dragsInto, ScreenTypes::dropArea)
                .<Duration>with(Button::dragTime, ScreenTypes::dragTimeWritten);
    }

    /**
     * {@code TextField.of(ImageTemplate)} and its links: what it types ({@code .types(Texts.X)}, {@code .typed()},
     * a parameter's or a secret's method reference), cleared and submitted when it says, then its traits.
     */
    public static final DeclaredCall<TextField> TEXT_FIELD_SHAPE = fielded(ComponentType.part(TextField.class)
            .<ImageTemplate, TextField>writtenAs(TextField::of))
            .when(field -> BotConstants.inputName(field) == null && field.by() instanceof Finder.Picture);

    /**
     * {@code TextField.beside(ImageTemplate, double, double)} and the same links: a field with no picture of its own,
     * pressed at an offset from an anchor (2026-12-03).
     */
    public static final DeclaredCall<TextField> TEXT_FIELD_BESIDE_SHAPE = fielded(ComponentType.part(TextField.class)
            .<ImageTemplate, Double, Double, TextField>writtenAs(TextField::beside, TextField::picture,
                    field -> field.button().beside().across(), field -> field.button().beside().down()))
            .when(field -> BotConstants.inputName(field) == null && field.button().beside() != null);

    /** {@code TextField.of(Caption)} and the same links: a field found by the words beside it. */
    public static final DeclaredCall<TextField> TEXT_FIELD_WORDS_SHAPE = fielded(ComponentType.part(TextField.class)
            .<Caption, TextField>writtenAs(TextField::of))
            .when(field -> field.by() instanceof Finder.Words);

    /** A text field's links past its marked ones: a condition, a fact it spends, a parameter it types. */
    private static DeclaredCall<TextField> fielded(DeclaredCall<TextField> field) {
        return field
                .<BooleanSupplier>with(TextField::when, Parts.INPUT_WHEN.part(ScreenTypes::condition))
                .<Params.Of>with(TextField::spends, Parts.INPUT_SPENDS.part(ScreenTypes::fact))
                .<Params.Of>with(TextField::typesParameter, Parts.TYPES_PARAMETER.part(ScreenTypes::fact))
                .<Params.Of>with(TextField::typesSecret, Parts.TYPES_SECRET.part(ScreenTypes::fact))
                .flag(TextField::repeated, TextField::repeats);
    }

    /** Whether a button is written repeated: a grid's cells are its copies, which {@code .grid(…)} says alone. */
    private static boolean repeatedWritten(Button button) {
        return button.repeats() && button.grid() == null;
    }

    /** {@code Grid.of(int, int, double, double)}: a grid button's rows and columns, its steps in the anchor's size. */
    public static final DeclaredCall<Grid> GRID_SHAPE = ComponentType.part(Grid.class).writtenAs(Grid::of);

    /*
     * A place's side and whether it is a picture or words are told apart by which factory rebuilds it equal, so
     * none of these says when it is the one.
     */
    public static final DeclaredCall<Place> PLACE_ABOVE_SHAPE = placeShape(Place::above);
    public static final DeclaredCall<Place> PLACE_ABOVE_WORDS_SHAPE = wordsShape(Place::above);
    public static final DeclaredCall<Place> PLACE_BELOW_SHAPE = placeShape(Place::below);
    public static final DeclaredCall<Place> PLACE_BELOW_WORDS_SHAPE = wordsShape(Place::below);
    public static final DeclaredCall<Place> PLACE_LEFT_OF_SHAPE = placeShape(Place::leftOf);
    public static final DeclaredCall<Place> PLACE_LEFT_OF_WORDS_SHAPE = wordsShape(Place::leftOf);
    public static final DeclaredCall<Place> PLACE_RIGHT_OF_SHAPE = placeShape(Place::rightOf);
    public static final DeclaredCall<Place> PLACE_RIGHT_OF_WORDS_SHAPE = wordsShape(Place::rightOf);
    public static final DeclaredCall<Place> PLACE_NEAREST_SHAPE = placeShape(Place::nearest);
    public static final DeclaredCall<Place> PLACE_NEAREST_WORDS_SHAPE = wordsShape(Place::nearest);

    /** {@code Place.between(ImageTemplate, ImageTemplate)}. */
    public static final DeclaredCall<Place> PLACE_BETWEEN_SHAPE = ComponentType.part(Place.class)
            .<ImageTemplate, ImageTemplate, Place>writtenAs(Place::between, Place::picture, Place::otherPicture);

    /** {@code Place.between(Caption, Caption)}. */
    public static final DeclaredCall<Place> PLACE_BETWEEN_WORDS_SHAPE = ComponentType.part(Place.class)
            .<Caption, Caption, Place>writtenAs(Place::between, Place::words, Place::otherWords);

    /** {@code Place.<side>(ImageTemplate)}: a place from a picture. */
    private static DeclaredCall<Place> placeShape(Ref.Of1<ImageTemplate, Place> factory) {
        return ComponentType.part(Place.class).<ImageTemplate, Place>writtenAs(factory, Place::picture);
    }

    /** {@code Place.<side>(Caption)}: a place from words. */
    private static DeclaredCall<Place> wordsShape(Ref.Of1<Caption, Place> factory) {
        return ComponentType.part(Place.class).<Caption, Place>writtenAs(factory, Place::words);
    }

    /** {@code Button.cycling(List<ImageTemplate>)} and its links: a button showing its looks in turn. */
    public static final DeclaredCall<Button> BUTTON_CYCLING_SHAPE = pressed(ComponentType.part(Button.class)
            .<List<ImageTemplate>, Button>writtenAs(Button::cycling, Button::cycle))
            .when(button -> BotConstants.inputName(button) == null && button.cycles());

    /**
     * A button's gesture as written: none for a click, the default, nor for a hold of its own time, which
     * {@code .hold(…)} says alone.
     */
    private static Gesture gestureWritten(Button button) {
        return button.gesture() == Gesture.CLICK || button.hold() != null ? null : button.gesture();
    }

    /** The picture a button is dragged onto; null when it is not dragged, or dragged into an area. */
    private static ImageTemplate dropPicture(Button button) {
        return button.drag() == null ? null : button.drag().onto();
    }

    /** The area a button is dragged into; null when it is not dragged, or dragged onto a picture. */
    private static Area dropArea(Button button) {
        return button.drag() == null ? null : button.drag().into();
    }

    /** A drag's time as written: none for the default. */
    private static Duration dragTimeWritten(Button button) {
        return button.drag() == null ? null : button.drag().time();
    }

    /** {@code Hotkey.of(Key)} and its links: one key, tapped. */
    public static final DeclaredCall<Hotkey> HOTKEY_KEY_SHAPE = ComponentType.part(Hotkey.class)
            .<Key, Hotkey>writtenAs(Hotkey::of)
            .<BooleanSupplier>with(Hotkey::when, Parts.INPUT_WHEN.part(ScreenTypes::condition))
            .<Params.Of>with(Hotkey::spends, Parts.INPUT_SPENDS.part(ScreenTypes::fact));

    /** {@code Hotkey.of(Combo)} and the same links: keys pressed together, or held. */
    public static final DeclaredCall<Hotkey> HOTKEY_COMBO_SHAPE = ComponentType.part(Hotkey.class)
            .<Combo, Hotkey>writtenAs(Hotkey::of)
            .<BooleanSupplier>with(Hotkey::when, Parts.INPUT_WHEN.part(ScreenTypes::condition))
            .<Params.Of>with(Hotkey::spends, Parts.INPUT_SPENDS.part(ScreenTypes::fact));

    /** {@code Custom.of(Puzzles::solve)} and its links: the bot's own method, crossing as the text it is written as. */
    public static final DeclaredCall<Custom> CUSTOM_SHAPE = ComponentType.part(Custom.class)
            .<Runnable, Custom>writtenAs(Custom::of, Parts.CUSTOM_METHOD.part(ScreenTypes::method))
            .<BooleanSupplier>with(Custom::when, Parts.INPUT_WHEN.part(ScreenTypes::condition))
            .<Params.Of>with(Custom::spends, Parts.INPUT_SPENDS.part(ScreenTypes::fact));

    /** {@code Caption.of(Words, Area)}: words a screen shows, one of the bot's {@code Texts}, read in an area. */
    public static final DeclaredCall<Caption> CAPTION_SHAPE = ComponentType.part(Caption.class).writtenAs(Caption::of)
            .when(caption -> !caption.isSaying());

    /**
     * {@code Caption.saying(GoogleAccount::login, Area)} (2026-12-09): words that are a parameter's value as the run
     * reads it, the parameter crossing as the method reference it is written as.
     */
    public static final DeclaredCall<Caption> CAPTION_SAYING_SHAPE = ComponentType.part(Caption.class)
            .<Params.Of, Area, Caption>writtenAs(Caption::saying, Parts.CAPTION_SAYS.part(ScreenTypes::parameter),
                    Caption::in)
            .when(Caption::isSaying);

    /**
     * {@code Readout.text(Area)}, then {@code .subject()} when it names which one its screen shows, and {@code
     * .into(Progress::gold).staleAfter(…)} when it feeds a fact.
     */
    public static final DeclaredCall<Readout> READOUT_TEXT_SHAPE = feeding(ComponentType.part(Readout.class)
            .writtenAs(Readout::text));

    /** {@code Mark.of(ImageTemplate)}: a picture telling its screen, then {@code .absent()} when it never shows there. */
    public static final DeclaredCall<Mark> MARK_PICTURE_SHAPE = ComponentType.part(Mark.class)
            .<ImageTemplate, Mark>writtenAs(Mark::of);

    /** {@code Mark.of(Caption)}: words telling their screen, and the same link. */
    public static final DeclaredCall<Mark> MARK_TEXT_SHAPE = ComponentType.part(Mark.class)
            .<Caption, Mark>writtenAs(Mark::of);

    /** {@code Mark.of(Element)}: an app's element telling its screen, and the same link. */
    public static final DeclaredCall<Mark> MARK_ELEMENT_SHAPE = ComponentType.part(Mark.class)
            .<Element, Mark>writtenAs(Mark::of);

    /** {@code Readout.element(Element)}: an app's text read from the screen's tree, and the same link. */
    public static final DeclaredCall<Readout> READOUT_ELEMENT_SHAPE = feeding(ComponentType.part(Readout.class)
            .<Element, Readout>writtenAs(Readout::element));

    /** {@code Readout.checked(Element)}: whether an app's switch is on (2026-11-28), and the same link. */
    public static final DeclaredCall<Readout> READOUT_CHECKED_SHAPE = feeding(ComponentType.part(Readout.class)
            .<Element, Readout>writtenAs(Readout::checked));

    /** {@code Readout.digits(Area, DigitSet)}: a number read with one of the bot's {@code Digits}, and the same link. */
    public static final DeclaredCall<Readout> READOUT_DIGITS_SHAPE = feeding(ComponentType.part(Readout.class)
            .<Area, DigitSet, Readout>writtenAs(Readout::digits));

    /**
     * {@code Readout.each(ImageTemplate)}: each copy of a picture one row of a shape, on a game drawn as pictures
     * (2026-11-27), and the same links.
     */
    public static final DeclaredCall<Readout> READOUT_EACH_SHAPE = feeding(ComponentType.part(Readout.class)
            .<ImageTemplate, Readout>writtenAs(Readout::each));

    /**
     * A readout's links to the fact it feeds (2026-11-06): {@code .into(Progress::gold)}, the method reference crossing
     * as its text, then {@code .staleAfter(Duration)} when its reading holds other than an hour.
     */
    private static DeclaredCall<Readout> feeding(DeclaredCall<Readout> readout) {
        return readout
                .<ShapeField>withEach(Readout::fields, Readout::fields)
                .<Params.Of>with(Readout::into, Parts.READOUT_FACT.part(ScreenTypes::fact))
                .<Duration>with(Readout::staleAfter, Readout::staleAfter);
    }

    /**
     * {@code ShapeField.of(Shapes.RecentApp::name, Readout.element(…))}: a shape's component and what reads it in a
     * row (2026-11-27), the accessor crossing as the text it is written as.
     */
    public static final DeclaredCall<ShapeField> SHAPE_FIELD_SHAPE = ComponentType.part(ShapeField.class)
            .<ShapeField.Accessor, Readout, ShapeField>writtenAs(ShapeField::of,
                    Parts.SHAPE_COMPONENT.part(ScreenTypes::component), ShapeField::readout);

    /** {@code reference}, a shape's accessor ({@code Shapes.RecentApp::name}), as the editor holds it. */
    public static ShapeField.Accessor<?, ?> component(String reference) {
        return reference == null || reference.isBlank() ? null : new NamedComponent(reference.strip());
    }

    /** The accessor {@code field} names, {@code Shapes.RecentApp::name}, or {@code ""} for a live one. */
    public static String componentOf(ShapeField field) {
        return field.component() instanceof NamedComponent(String source) ? source : "";
    }

    /** {@code Strip.of(Scroll, List<ImageTemplate>)} and its links: its members' defaults. */
    public static final DeclaredCall<Strip> STRIP_SHAPE = ComponentType.part(Strip.class)
            .writtenAs(Strip::of)
            .<BooleanSupplier>with(Strip::when, Parts.INPUT_WHEN.part(ScreenTypes::condition))
            .<Params.Of>with(Strip::spends, Parts.INPUT_SPENDS.part(ScreenTypes::fact));

    /** {@code Scrolling.of(Area, Scroll)} and its links: a part of the screen that scrolls, and its parts' defaults. */
    public static final DeclaredCall<Scrolling> SCROLLING_SHAPE = ComponentType.part(Scrolling.class)
            .writtenAs(Scrolling::of)
            // Its members read by members(), the link written holding(…): they are the buttons it holds unplaced.
            .<List<ImageTemplate>>with(Scrolling::holding, Scrolling::members)
            // Its parts' places, each naming what finds its part: never a field of the screen (2026-11-28).
            .<List<Inside>>with(Scrolling::places, Scrolling::places)
            .<BooleanSupplier>with(Scrolling::when, Parts.INPUT_WHEN.part(ScreenTypes::condition))
            .<Params.Of>with(Scrolling::spends, Parts.INPUT_SPENDS.part(ScreenTypes::fact));

    /**
     * {@code Inside.of(Element, double, double)}: where the part an element finds sits in its area's content, a place
     * the area holds. Named by the finder, never the part's field: a field naming another of its own screen reads it
     * before the screen is built (2026-11-28).
     */
    public static final DeclaredCall<Inside> INSIDE_ELEMENT_SHAPE = ComponentType.part(Inside.class)
            .<Element, Double, Double, Inside>writtenAs(Inside::of);

    /** {@code Inside.of(ImageTemplate, double, double)}: the same, for a part its picture finds. */
    public static final DeclaredCall<Inside> INSIDE_PICTURE_SHAPE = ComponentType.part(Inside.class)
            .<ImageTemplate, Double, Double, Inside>writtenAs(Inside::of);

    /**
     * {@code Inside.of(Element, double, double, double, double)}: a place with its part's size, in boxes, which the map
     * draws (2026-11-28); the three-number factory above stays the one a place without a size is written by.
     */
    public static final DeclaredCall<Inside> INSIDE_ELEMENT_SIZED_SHAPE = ComponentType.part(Inside.class)
            .<Element, Double, Double, Double, Double, Inside>writtenAs(Inside::of);

    /** {@code Inside.of(ImageTemplate, double, double, double, double)}: the same, for a part its picture finds. */
    public static final DeclaredCall<Inside> INSIDE_PICTURE_SIZED_SHAPE = ComponentType.part(Inside.class)
            .<ImageTemplate, Double, Double, Double, Double, Inside>writtenAs(Inside::of);

    /** {@code Area.ofFrame(double, double, double, double)}: a box of the frame, for a screen that is all one area. */
    public static final DeclaredCall<Area> AREA_FRAME_SHAPE = ComponentType.part(Area.class).writtenAs(Area::ofFrame);

    /** {@code Beside.of(ImageTemplate, double, double)}: a node's offset from a connected one, in that one's size. */
    public static final DeclaredCall<Beside> BESIDE_SHAPE = ComponentType.part(Beside.class).writtenAs(Beside::of);

    /** {@code Node.of(ImageTemplate)} and its links: the nodes that unlock it, and its offsets. */
    public static final DeclaredCall<Node> NODE_SHAPE = ComponentType.part(Node.class).writtenAs(Node::of);

    /** {@code Tree.of(List<Node>)} and its links: how it scrolls, and its nodes' defaults. */
    public static final DeclaredCall<Tree> TREE_SHAPE = ComponentType.part(Tree.class)
            .writtenAs(Tree::of)
            .<BooleanSupplier>with(Tree::when, Parts.INPUT_WHEN.part(ScreenTypes::condition))
            .<Params.Of>with(Tree::spends, Parts.INPUT_SPENDS.part(ScreenTypes::fact));

    /** {@code Scroll.wheel(int)} and its links: how a strip scrolls, and what Discovery measured of it. */
    public static final DeclaredCall<Scroll> SCROLL_SHAPE = ComponentType.part(Scroll.class)
            .writtenAs(Scroll::wheel);

    /** {@code Scroll.drag(Order, int, Duration)} and the same links. */
    public static final DeclaredCall<Scroll> SCROLL_DRAG_SHAPE = ComponentType.part(Scroll.class)
            .<Order, Integer, Duration, Scroll>writtenAs(Scroll::drag);

    /*
     * A pick's mode is told apart by which factory rebuilds it equal. The type arguments pick a factory among the
     * accessors of the same name (Pick::nth is also the reader nth()); a cell's row is read by nth(), so it is given.
     */

    /** {@code Pick.first(Order)}. */
    public static final DeclaredCall<Pick> PICK_FIRST_SHAPE = ComponentType.part(Pick.class)
            .<Order, Pick>writtenAs(Pick::first);

    /** {@code Pick.nth(int, Order)}. */
    public static final DeclaredCall<Pick> PICK_NTH_SHAPE = ComponentType.part(Pick.class)
            .<Integer, Order, Pick>writtenAs(Pick::nth);

    /** {@code Pick.each(Order)}. */
    public static final DeclaredCall<Pick> PICK_EACH_SHAPE = ComponentType.part(Pick.class)
            .<Order, Pick>writtenAs(Pick::each);

    /** {@code Pick.untilNone()}. */
    public static final DeclaredCall<Pick> PICK_UNTIL_NONE_SHAPE = ComponentType.part(Pick.class)
            .<Pick>writtenAs(Pick::untilNone);

    /** {@code Pick.until(ImageTemplate)}. */
    public static final DeclaredCall<Pick> PICK_UNTIL_SHAPE = ComponentType.part(Pick.class)
            .<ImageTemplate, Pick>writtenAs(Pick::until);

    /** {@code Pick.at(Place)}. */
    public static final DeclaredCall<Pick> PICK_AT_SHAPE = ComponentType.part(Pick.class)
            .<Place, Pick>writtenAs(Pick::at);

    /** {@code Pick.cell(int, int)}. */
    public static final DeclaredCall<Pick> PICK_CELL_SHAPE = ComponentType.part(Pick.class)
            .<Integer, Integer, Pick>writtenAs(Pick::cell, Pick::nth, Pick::column);

    /**
     * {@code Pick.where(Shapes.RecentApp::name, Choices::app)} (2026-11-27): the shape's accessor and the parameter,
     * each crossing as the text it is written as.
     */
    public static final DeclaredCall<Pick> PICK_WHERE_SHAPE = ComponentType.part(Pick.class)
            .<ShapeField.Accessor, Params.Of, Pick>writtenAs(Pick::where,
                    Parts.PICK_COMPONENT.part(ScreenTypes::component), Parts.PICK_VALUE.part(ScreenTypes::fact));

    /*
     * A test of a during-a-run parameter, Need.when(Progress::gold).atLeast(5), is a typed chain (2026-11-04): the
     * When is Need::when of the parameter's method reference, and each link of it a ParamCheck of its own shape,
     * written on the When it holds.
     */

    /** {@code Need.when(Progress::gold)}: the parameter, as the method reference it is written as. */
    public static final DeclaredCall<Need.When> WHEN_SHAPE = ComponentType.part(Need.When.class)
            .<Params.Of, Need.When>writtenAs(Need::when, Parts.WHEN_PARAMETER.part(ScreenTypes::parameter));

    /** {@code <when>.atLeast(5)}. */
    public static final DeclaredCall<ParamCheck> AT_LEAST_SHAPE = ComponentType.part(ParamCheck.class)
            .<Need.When, Object, Condition>writtenAs(Need.When::atLeast, ParamCheck::when, ParamCheck::value);

    /** {@code <when>.atMost(5)}. */
    public static final DeclaredCall<ParamCheck> AT_MOST_SHAPE = ComponentType.part(ParamCheck.class)
            .<Need.When, Object, Condition>writtenAs(Need.When::atMost, ParamCheck::when, ParamCheck::value);

    /** {@code <when>.is("gold")}. */
    public static final DeclaredCall<ParamCheck> IS_SHAPE = ComponentType.part(ParamCheck.class)
            .<Need.When, Object, Condition>writtenAs(Need.When::is, ParamCheck::when, ParamCheck::value);

    /** {@code <when>.isTrue()}. */
    public static final DeclaredCall<ParamCheck> IS_TRUE_SHAPE = ComponentType.part(ParamCheck.class)
            .<Need.When, Condition>writtenAs(Need.When::isTrue, ParamCheck::when);

    /** {@code <when>.isSet()}. */
    public static final DeclaredCall<ParamCheck> IS_SET_SHAPE = ComponentType.part(ParamCheck.class)
            .<Need.When, Condition>writtenAs(Need.When::isSet, ParamCheck::when);

    /** {@code <when>.isUnset()} (2026-12-09). */
    public static final DeclaredCall<ParamCheck> IS_UNSET_SHAPE = ComponentType.part(ParamCheck.class)
            .<Need.When, Condition>writtenAs(Need.When::isUnset, ParamCheck::when);

    /**
     * {@code <when>.sameAs(Progress::boundGameId)} (2026-12-09): two facts equal as text, the other crossing as the
     * text it is written as.
     */
    public static final DeclaredCall<ParamCheck> SAME_AS_SHAPE = ComponentType.part(ParamCheck.class)
            .<Need.When, Params.Of, Condition>writtenAs(Need.When::sameAs, ParamCheck::when,
                    Parts.SAME_AS_OTHER.part(ScreenTypes::fact));

    /**
     * {@code <when>.has(Shapes.GoogleAccount::email, Account::login)} (2026-11-29): a row of a list fact holding a
     * parameter's value, the accessor and the parameter each crossing as the text it is written as.
     */
    public static final DeclaredCall<ParamCheck> HAS_SHAPE = ComponentType.part(ParamCheck.class)
            .<Need.When, ShapeField.Accessor, Params.Of, Condition>writtenAs(Need.When::has, ParamCheck::when,
                    Parts.ROW_COMPONENT.part(ScreenTypes::component), Parts.ROW_VALUE.part(ScreenTypes::fact));

    /** {@code Accounts.signedIn(Login::email)}: the parameter, as the method reference it is written as. */
    public static final DeclaredCall<SignedInCheck> SIGNED_IN_SHAPE = ComponentType.part(SignedInCheck.class)
            .<Params.Of, Condition>writtenAs(Accounts::signedIn, Parts.SIGNED_IN_EMAIL.part(ScreenTypes::parameter));

    /*
     * A form's rule, a check of what a text field holds (web discovery phase 7): the field a lazy reference to its
     * screen's input, () -> Screens.SIGN_UP.email, as an action's .over(() -> …) names one.
     */

    /** {@code Field.filled(() -> Screens.SIGN_UP.email)}. */
    public static final DeclaredCall<Field.Filled> FIELD_FILLED_SHAPE = ComponentType.part(Field.Filled.class)
            .<Supplier<Button>, Field>writtenAs(Field::filled, Field.Filled::input);

    /** {@code Field.valid(() -> Screens.SIGN_UP.email, Field.Kind.EMAIL)}. */
    public static final DeclaredCall<Field.Valid> FIELD_VALID_SHAPE = ComponentType.part(Field.Valid.class)
            .<Supplier<Button>, Field.Kind, Field>writtenAs(Field::valid, Field.Valid::input, Field.Valid::kind);

    /** {@code Field.holds(() -> Screens.SIGN_UP.email, "@")}. */
    public static final DeclaredCall<Field.Holds> FIELD_HOLDS_SHAPE = ComponentType.part(Field.Holds.class)
            .<Supplier<Button>, String, Field>writtenAs(Field::holds, Field.Holds::input, Field.Holds::text);

    /** {@code Field.lacks(() -> Screens.SIGN_UP.email, "@")}. */
    public static final DeclaredCall<Field.Lacks> FIELD_LACKS_SHAPE = ComponentType.part(Field.Lacks.class)
            .<Supplier<Button>, String, Field>writtenAs(Field::lacks, Field.Lacks::input, Field.Lacks::text);

    /** {@code Field.atLeast(() -> Screens.SIGN_UP.password, 8)}. */
    public static final DeclaredCall<Field.AtLeast> FIELD_AT_LEAST_SHAPE = ComponentType.part(Field.AtLeast.class)
            .<Supplier<Button>, Integer, Field>writtenAs(Field::atLeast, Field.AtLeast::input,
                    Field.AtLeast::characters);

    /** {@code Field.inRange(() -> Screens.SIGN_UP.age, 18.0, 120.0)}. */
    public static final DeclaredCall<Field.InRange> FIELD_IN_RANGE_SHAPE = ComponentType.part(Field.InRange.class)
            .<Supplier<Button>, Double, Double, Field>writtenAs(Field::inRange, Field.InRange::input,
                    Field.InRange::min, Field.InRange::max);

    /** {@code Condition.of(Firestone::eventOn)}: a bot method asked, its reference crossing as the text it is written as. */
    public static final DeclaredCall<Condition.Of> CONDITION_OF_SHAPE = ComponentType.part(Condition.Of.class)
            .<BooleanSupplier, Condition>writtenAs(Condition::of, Parts.OF_METHOD.part(ScreenTypes::condition));

    /** {@code Condition.all(…)}: every one of its conditions, each written as itself. */
    public static final DeclaredCall<Condition.All> CONDITION_ALL_SHAPE = ComponentType.part(Condition.All.class)
            .writtenAsEach(Condition::all, Condition.All::conditions);

    /** {@code Condition.any(…)}. */
    public static final DeclaredCall<Condition.Any> CONDITION_ANY_SHAPE = ComponentType.part(Condition.Any.class)
            .writtenAsEach(Condition::any, Condition.Any::conditions);

    /** {@code Condition.xor(…)}. */
    public static final DeclaredCall<Condition.Xor> CONDITION_XOR_SHAPE = ComponentType.part(Condition.Xor.class)
            .writtenAsEach(Condition::xor, Condition.Xor::conditions);

    /**
     * {@code Condition.not(…)}; a {@code Need}'s own negation ({@code Need.above}, {@code below}, {@code not}) is
     * written by {@code PlanTypes}. A {@code Need.equalTo} has none, so its negation is written here.
     */
    public static final DeclaredCall<Condition.Not> CONDITION_NOT_SHAPE = ComponentType.part(Condition.Not.class)
            .<Condition, Condition>writtenAs(Condition::not, Condition.Not::condition)
            .when(not -> !(not.condition() instanceof ParamCheck check && check.byNeed()
                    && check.test() != ParamCheck.Test.IS));

    /**
     * The condition a {@code .when(…)} part holds: a method reference, {@code Firestone::eventOn}, as the text it is
     * written as, or {@code null} when blank; a test of a parameter as the value it is.
     */
    public static BooleanSupplier condition(Object held) {
        return switch (held) {
            case BooleanSupplier typed -> typed;
            case String source when !source.isBlank() -> new NamedCondition(source.strip());
            case null, default -> null;
        };
    }

    /**
     * What a condition part gives to be written, here and in {@code PlanTypes}: a method reference's text, any other
     * condition as itself (a test, a {@code Need}, {@code Condition.all(…)}), or {@code ""} for none, which writes no
     * link.
     */
    static Object held(BooleanSupplier condition) {
        return switch (condition) {
            case null -> "";
            case NamedCondition(String source) -> source;
            default -> condition;
        };
    }

    private static final Pattern METHOD = Pattern.compile("[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)*::[A-Za-z_$][\\w$]*");

    /**
     * Whether {@code name} is a method reference, {@code Firestone::eventOn}: what a condition or a tested parameter
     * is named by. A reference crosses as its text, so anything else is refused before it is written.
     */
    public static boolean isMethod(String name) {
        return name != null && METHOD.matcher(name.strip()).matches();
    }

    /** {@code fact}, a parameter's method reference ({@code Progress::gold}), tested by {@code test} against {@code value}. */
    public static ParamCheck test(String fact, ParamCheck.Test test, Object value) {
        boolean takesNone = test == ParamCheck.Test.IS_TRUE || test == ParamCheck.Test.IS_SET
                || test == ParamCheck.Test.IS_UNSET;
        return new ParamCheck(Need.when(parameter(fact)), test, takesNone ? null : value);
    }

    /**
     * {@code fact} ({@code Progress::gameId}) the same as {@code other} ({@code Progress::boundGameId}) as text
     * (2026-12-09).
     */
    public static ParamCheck sameAsTest(String fact, String other) {
        return new ParamCheck(Need.when(parameter(fact)), ParamCheck.Test.SAME_AS, parameter(other));
    }

    /**
     * {@code fact}, a list of rows ({@code Progress::accounts}), tested for a row whose {@code component}
     * ({@code Shapes.GoogleAccount::email}) is {@code parameter}'s value ({@code Account::login}) (2026-11-29).
     */
    public static ParamCheck rowTest(String fact, String component, String parameter) {
        return new ParamCheck(Need.when(parameter(fact)), ParamCheck.Test.HAS,
                new ParamCheck.RowMatch(new NamedComponent(component.strip()), parameter(parameter)));
    }

    /** The parameter a {@code Need.when(…)} names, as its method reference's text. */
    private static Params.Of<?, ?> parameter(String reference) {
        return new NamedParameter(qualified(reference.strip()));
    }

    /**
     * {@code reference} as a parameter a sign-in check or a field reads ({@code Account::login}), an SDK class it names
     * by its simple name written in full, so the bot's file imports it.
     */
    public static Params.Of<?, ?> parameterReference(String reference) {
        return parameter(reference);
    }

    /** The method reference {@code parameter} is written as, {@code Account::login}, or {@code ""}. */
    public static String referenceOf(Params.Of<?, ?> parameter) {
        return parameter instanceof NamedParameter(String source) ? source : "";
    }

    /** The SDK's value classes a parameter's reference may name by simple name, which the bot does not declare. */
    private static final Map<String, String> SDK_OWNERS = Map.of(Account.class.getSimpleName(), Account.class.getName(),
            GoogleAccount.class.getSimpleName(), GoogleAccount.class.getName());

    /** Whether {@code simpleName} is one of the SDK's value classes a parameter's reference may name, not the bot's. */
    public static boolean isSdkOwner(String simpleName) {
        return SDK_OWNERS.containsKey(simpleName);
    }

    private static String qualified(String reference) {
        int colons = reference.indexOf("::");
        if (colons < 0) return reference;
        String owner = SDK_OWNERS.get(reference.substring(0, colons));
        return owner == null ? reference : owner + reference.substring(colons);
    }

    /**
     * {@code reference}, a fact's method reference ({@code Progress::gold}), as the editor holds it in a readout's
     * {@code .into(…)}; null when blank, a readout feeding no fact.
     */
    public static Params.Of<?, ?> fact(String reference) {
        return reference == null || reference.isBlank() ? null : parameter(reference);
    }

    /** The method reference of the fact {@code readout} is read into, {@code Progress::gold}, or {@code ""}. */
    public static String factOf(Readout readout) {
        return readout.fact() instanceof NamedParameter(String source) ? source : "";
    }

    /** The method reference of the fact {@code input} spends, {@code Progress::gems}, or {@code ""}. */
    public static String spentOf(Input input) {
        return input.spends() instanceof NamedParameter(String source) ? source : "";
    }

    /** {@code reference}, a method reference ({@code Puzzles::solve}), as Studio holds it in a {@code Custom.of(…)}. */
    public static Runnable method(String reference) {
        return reference == null || reference.isBlank() ? null : new NamedMethod(reference.strip());
    }

    /** The method reference {@code custom} runs, {@code Puzzles::solve}, or {@code ""} for a live method. */
    public static String methodOf(Custom custom) {
        return custom.method() instanceof NamedMethod(String source) ? source : "";
    }

    /** The method reference of the parameter {@code check} tests, {@code Progress::gold}, or {@code ""}. */
    public static String factOf(BooleanSupplier check) {
        return check instanceof ParamCheck(Need.When<?> when, var test, var value, var byNeed)
                && when.parameter() instanceof NamedParameter(String source) ? source : "";
    }

    /**
     * What a row test looks for, {@code Shapes.GoogleAccount::email is Account::login}, or {@code ""} for another test
     * or a live one.
     */
    public static String rowOf(ParamCheck check) {
        return check.rowComponent() instanceof NamedComponent(String component)
                && check.rowValue() instanceof NamedParameter(String value) ? component + " is " + value : "";
    }

    /**
     * How {@code condition} reads to a person: a method reference as written, {@code Firestone::eventOn}, a test as
     * {@code Progress::gold at least 5}; {@code ""} for none or a live one.
     */
    public static String sourceOf(BooleanSupplier condition) {
        if (condition instanceof NamedCondition(String source)) return source;
        if (!(condition instanceof ParamCheck(var when, ParamCheck.Test test, Object value, var byNeed))) return "";
        String fact = factOf(condition);
        return switch (test) {
            case AT_LEAST -> fact + " at least " + value;
            case AT_MOST -> fact + " at most " + value;
            case IS -> fact + " is " + (value instanceof String text ? "\"" + text + "\"" : value);
            case IS_TRUE -> fact + " is true";
            case IS_SET -> fact + " is set";
            case IS_UNSET -> fact + " is unset";
            case SAME_AS -> fact + " is the same as " + referenceOf(((ParamCheck) condition).other());
            case HAS -> fact + " has a row whose " + rowOf((ParamCheck) condition);
        };
    }

    /**
     * A condition as a name, {@code Firestone::eventOn}: what the editor reads out of {@code Screens.java}, with no
     * classpath to ask it on, so it cannot tell: unknown, which never closes a way.
     */
    record NamedCondition(String source) implements Condition {

        @Override
        public Answer answer() {
            return Answer.UNKNOWN;
        }
    }

    /**
     * A parameter as the method reference it is written as, {@code Progress::gold}: what the editor holds of a
     * {@code Need.when(…)}, with no classpath to call it on.
     */
    record NamedParameter(String source) implements Params.Of<Object, Object>, RowShapes.Named {

        @Override
        public Object apply(Object group) {
            throw new UnsupportedOperationException(source + " is only its name here");
        }

        /** The method reference as it is written, {@code Choice::login}. */
        @Override
        public String toString() {
            return source;
        }
    }

    /** A shape's accessor as the method reference it is written as, {@code Shapes.RecentApp::name}. */
    record NamedComponent(String source) implements ShapeField.Accessor<Object, Object>, RowShapes.Named {

        @Override
        public Object apply(Object shape) {
            throw new UnsupportedOperationException(source + " is only its name here");
        }
    }
}
