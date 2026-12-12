// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.bot.chains.Call;
import com.botmaker.bot.chains.Chains;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.Reached;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Resend;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.plugin.SdkPlugin;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.Shades;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.java.grammar.chains.StandIns;
import com.botmaker.bot.params.Params;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.signin.Accounts;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.signin.Refusal;
import com.botmaker.sdk.internal.signin.SignedInCheck;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A screen's parts taken apart and put back together: {@code build(components(v))} equals {@code v}, as
 * {@link FlowTypesTest} asserts for a flow, over a setup with every link and each kind of input.
 */
class ScreenTypesTest {

    /** A state of the bot's own, as Studio holds {@code States.Presses.BADGE} read from the bot. */
    private static final ButtonState BADGE = BotConstants.state(ButtonState.PRESSES, "BADGE");

    private static ImageTemplate picture(String id) {
        return new ImageTemplate("images/" + id + ".png");
    }

    /** A screen's markers: the pictures {@code ids}. */
    private static List<ImageTemplate> marks(String... ids) {
        return Arrays.stream(ids).map(ScreenTypesTest::picture).toList();
    }

    private static <T> T roundTrip(ComponentType<T> shape, T value) {
        return RoundTrips.of(shape, value);
    }

    /**
     * The argument of the last call {@code method} the woven build recorded on {@code value}, {@code true} for a call
     * that takes none; null when the chain never called it, so the host writes no such link.
     */
    private static Object link(Object value, String method) {
        Object found = null;
        for (Call call : Chains.of(value).orElseThrow()) {
            if (call instanceof Call.Invoked invoked && invoked.method().getName().equals(method)) {
                found = invoked.args().isEmpty() ? Boolean.TRUE : invoked.args().getFirst();
            }
        }
        return found;
    }

    private static Setup campaign() {
        return Setup.named("Campaign")
                .from(BotConstants.input("HOME", "campaign"))
                .alsoFrom(List.of(Way.of(BotConstants.input("MAP", "keyEscape"))))
                .back(BotConstants.input("CAMPAIGN", "close"));
    }

    @Test
    void aSetupComesApartAndGoesBackTogetherWhole() {
        assertEquals(campaign(), roundTrip(ScreenTypes.SETUP_SHAPE, campaign()));
        Setup offer = Setup.named("Offer").popup();
        assertEquals(offer, roundTrip(ScreenTypes.SETUP_SHAPE, offer));
        Setup noted = campaign().notes("Loot fills over 8 h.\nIts badge shows on Home.")
                .reached(Reached.SURVEYED).owes(List.of("marker — every icon here animates"));
        assertEquals(noted, roundTrip(ScreenTypes.SETUP_SHAPE, noted), "its notes, stage and debts go with it");
        Setup moved = campaign().at(new Point(420, -36));
        assertEquals(moved, roundTrip(ScreenTypes.SETUP_SHAPE, moved), "where its card was moved to goes with it");
        assertNull(roundTrip(ScreenTypes.SETUP_SHAPE, campaign()).at(), "a card never moved has no corner");
        Setup phone = campaign().needsYou(NeedsYou.ELSEWHERE).says("Tap yes on your phone");
        assertEquals(phone, roundTrip(ScreenTypes.SETUP_SHAPE, phone), "a screen that needs the user says so");
        Setup unsaid = campaign().needsYou(NeedsYou.ON_SCREEN);
        assertEquals(unsaid, roundTrip(ScreenTypes.SETUP_SHAPE, unsaid), "with or without its sentence");
        Setup resends = phone.resends(Resend.of(BotConstants.input("CAMPAIGN", "resend"), Duration.ofSeconds(45), 2));
        assertEquals(resends, roundTrip(ScreenTypes.SETUP_SHAPE, resends), "what its wait presses goes with it");
        Setup wrong = campaign().refuses(Refusal.WRONG_PASSWORD);
        assertEquals(wrong, roundTrip(ScreenTypes.SETUP_SHAPE, wrong), "a screen that ends the run says why");
    }

    /** The tree's way in is its input, then the copy, the look and the method it needs, each written after it. */
    @Test
    void theTreesWayInCarriesItsCopyItsLookAndItsMethod() {
        Setup copy = campaign().fromPick(Pick.nth(2, Order.NORTH)).fromLooks(BADGE)
                .fromWhen(ScreenTypes.condition("Firestone::eventOn"));
        assertEquals(copy, roundTrip(ScreenTypes.SETUP_SHAPE, copy));
        assertEquals(Pick.nth(2, Order.NORTH), copy.from().pick());
        assertEquals("Firestone::eventOn", ScreenTypes.sourceOf(copy.from().when()));
        assertEquals(Setup.named("Home"), Setup.named("Home").fromPick(Pick.first()), "no way in, nothing to pick");
    }

    /** The start screen and its load time, and a way on its own naming the screen it follows, go back together. */
    @Test
    void aStartScreenAndAWayOnItsOwnComeApartAndGoBackTogether() {
        Setup loading = Setup.named("Loading").start().loads(Duration.ofSeconds(90));
        assertEquals(loading, roundTrip(ScreenTypes.SETUP_SHAPE, loading));
        Setup home = Setup.named("Home").after(BotConstants.screen("LOADING"))
                .alsoFrom(List.of(Way.onItsOwn(BotConstants.screen("SPLASH"))));
        assertEquals(home, roundTrip(ScreenTypes.SETUP_SHAPE, home));
        Way own = Way.onItsOwn(BotConstants.screen("LOADING")).when(ScreenTypes.condition("Firestone::eventOn"));
        assertEquals(own, roundTrip(ScreenTypes.WAY_ON_ITS_OWN_SHAPE, own));
        assertFalse(ScreenTypes.WAY_SHAPE.rebuilds(own));
        // A shape rebuilds what its factory alone makes; the links are the recorded chain's.
        assertTrue(ScreenTypes.WAY_ON_ITS_OWN_SHAPE.rebuilds(Way.onItsOwn(BotConstants.screen("LOADING"))));
    }

    /** A panel names the screen it is in, before its way in through that screen's input. */
    @Test
    void aPanelNamesTheScreenItIsIn() {
        Setup upgrade = Setup.named("Upgrade").panelOf(BotConstants.screen("HOME"))
                .from(BotConstants.input("HOME", "upgrade"));
        assertEquals(upgrade, roundTrip(ScreenTypes.SETUP_SHAPE, upgrade));
        assertFalse(upgrade.popup().isPanel(), "a popup is in no screen");
        assertFalse(upgrade.panelOf(BotConstants.screen("HOME")).start().isPanel());
        assertTrue(Setup.named("Offer").popup().panelOf(null).isPopup(), "taking no panel off keeps the popup");
    }

    @Test
    void eachInputIsWrittenByItsOwnFactory() {
        Button click = Button.of(picture("claim")).tried().occasional().info();
        Hotkey key = Hotkey.of(Key.ESCAPE).leaving();
        Strip strip = Strip.of(Scroll.wheel(4), marks("list")).locked(picture("padlock")).tried();
        Button never = Button.of(picture("gems")).never("spends gems").repeated();

        assertEquals(click, roundTrip(ScreenTypes.BUTTON_SHAPE, click));
        assertEquals(key, roundTrip(ScreenTypes.HOTKEY_KEY_SHAPE, key));
        assertEquals(strip, roundTrip(ScreenTypes.STRIP_SHAPE, strip));
        assertEquals(never, roundTrip(ScreenTypes.BUTTON_SHAPE, never));
        assertTrue(never.repeats(), "a repeated button says so");

        Button failed = Button.of(picture("chest")).failed("nothing changed");
        Hotkey keyFailed = Hotkey.of(Key.Q).failed("no screen showed");
        assertEquals(failed, roundTrip(ScreenTypes.BUTTON_SHAPE, failed), "a failure is written by its link");
        assertEquals(keyFailed, roundTrip(ScreenTypes.HOTKEY_KEY_SHAPE, keyFailed));
        Setup cut = Setup.named("Shop").allCut();
        assertEquals(cut, roundTrip(ScreenTypes.SETUP_SHAPE, cut), "all cut is written by its link");
    }

    /**
     * A map written before hotkeys took keys together, {@code Hotkey.of(Key.Q)}, still reads as one key, and keys
     * together or held are written by {@code Hotkey.of(Combo)}.
     */
    @Test
    void anOldHotkeyOfOneKeyStillReads() {
        Hotkey q = Hotkey.of(Key.Q).tried();
        assertEquals(ScreenTypes.HOTKEY_KEY_SHAPE, ComponentType.writer(
                List.of(ScreenTypes.HOTKEY_KEY_SHAPE, ScreenTypes.HOTKEY_COMBO_SHAPE), q),
                "both rebuild one key; the first declared writes it");
        assertEquals(ScreenTypes.HOTKEY_COMBO_SHAPE, ComponentType.writer(
                List.of(ScreenTypes.HOTKEY_KEY_SHAPE, ScreenTypes.HOTKEY_COMBO_SHAPE),
                Hotkey.of(Combo.of(Key.CTRL, Key.Q))), "two keys are rebuilt by the combo alone");
        assertEquals(q, roundTrip(ScreenTypes.HOTKEY_KEY_SHAPE, q));
        assertEquals(Hotkey.of(Combo.of(Key.Q)), Hotkey.of(Key.Q), "one key is a combo of it");

        Hotkey save = Hotkey.of(Combo.of(Key.CTRL, Key.S)).info();
        Hotkey held = Hotkey.of(Combo.of(Key.W).held(Duration.ofMillis(500)));
        assertFalse(ScreenTypes.HOTKEY_KEY_SHAPE.rebuilds(save));
        assertFalse(ScreenTypes.HOTKEY_KEY_SHAPE.rebuilds(held), "a held key is no tap");
        assertEquals(save, roundTrip(ScreenTypes.HOTKEY_COMBO_SHAPE, save));
        assertEquals(held, roundTrip(ScreenTypes.HOTKEY_COMBO_SHAPE, held));
    }

    /** A click, every button's gesture until said, writes no {@code .gesture(…)}; a hold writes its time alone. */
    @Test
    void aButtonWithNoGestureWritesNone() {
        Button plain = Button.of(picture("claim"));
        assertEquals(Gesture.CLICK, plain.gesture());
        assertNull(link(plain, "gesture"));
        assertNull(link(plain, "hold"));

        Button twice = Button.of(picture("hero")).gesture(Gesture.DOUBLE).repeated();
        Button held = Button.of(picture("charge")).hold(Duration.ofSeconds(2));
        Button heldLong = Button.of(picture("charge")).gesture(Gesture.HOLD);
        assertEquals(twice, roundTrip(ScreenTypes.BUTTON_SHAPE, twice));
        assertEquals(held, roundTrip(ScreenTypes.BUTTON_SHAPE, held));
        assertEquals(heldLong, roundTrip(ScreenTypes.BUTTON_SHAPE, heldLong));
        assertNull(link(held, "gesture"), "a hold of its own time says it alone");
        assertEquals(Duration.ofSeconds(2), link(held, "hold"));
        assertEquals(Gesture.DOUBLE, link(twice, "gesture"));
        Button cycling = Button.cycling(List.of(picture("x1"), picture("x10"))).gesture(Gesture.RIGHT);
        assertEquals(cycling, roundTrip(ScreenTypes.BUTTON_CYCLING_SHAPE, cycling));
    }

    /**
     * A text field and its typing links: a text of the bot's, or {@code .typed()} for the body's, cleared and
     * submitted when it says. A button of a map written before fields types nothing, and the button's shape never
     * writes a field.
     */
    @Test
    void aTextFieldIsWrittenByItsTextAndItsTraits() {
        TextField search = TextField.of(picture("search")).types(Words.of("Dragons")).clearing().submitting();
        TextField byBody = TextField.of(picture("search")).typed().submitting();
        assertEquals(search, roundTrip(ScreenTypes.TEXT_FIELD_SHAPE, search));
        assertEquals(byBody, roundTrip(ScreenTypes.TEXT_FIELD_SHAPE, byBody));
        assertEquals(Words.of("Dragons"), link(search, "types"));
        assertTrue(byBody.isTyped());
        assertFalse(search.isTyped(), "a text of its own is walked through");
        Button old = Button.of(picture("claim")).tried();
        assertEquals(old, roundTrip(ScreenTypes.BUTTON_SHAPE, old));
        assertFalse(old.isField());
        TextField worded = TextField.of(Caption.of(Words.of("Search"), MapFixtures.area(100, 20, 300, 40)))
                .typed().occasional();
        assertEquals(worded, roundTrip(ScreenTypes.TEXT_FIELD_WORDS_SHAPE, worded));
    }

    /**
     * A field pressed beside a picture is written {@code TextField.beside(picture, across, down)} (2026-12-03): what a
     * deprecated {@code Button.beside(…).clearing()} rebuilds to, so its {@code @Migrate} rule can write it.
     */
    @SuppressWarnings("removal")
    @Test
    void aFieldBesideAPictureIsWrittenByItsAnchorAndItsOffset() {
        TextField email = TextField.beside(picture("title"), 0.0, 7.6).clearing().submitting()
                .typesParameter(ScreenTypes.fact("Login::email"));
        assertEquals(email, roundTrip(ScreenTypes.TEXT_FIELD_BESIDE_SHAPE, email));
        assertEquals(email, Button.beside(picture("title"), 0.0, 7.6).clearing().submitting()
                .typesParameter(ScreenTypes.fact("Login::email")), "the deprecated chain builds the same field");
        assertEquals("title", email.picture().id());
    }

    /**
     * A field typing a parameter is written by its parameter's method reference, a value's or a secret's, its traits
     * in any order; one source, the last given (2026-11-17).
     */
    @Test
    void aFieldTypingAParameterIsWrittenByItsReference() {
        TextField email = TextField.of(picture("email")).typesParameter(ScreenTypes.fact("Login::email")).submitting();
        TextField password = TextField.of(picture("password")).submitting().typesSecret(secret("Login::password"));
        assertEquals(email, roundTrip(ScreenTypes.TEXT_FIELD_SHAPE, email));
        assertEquals(password, roundTrip(ScreenTypes.TEXT_FIELD_SHAPE, password));
        assertEquals("Login::email", StandIns.source(link(email, "typesParameter")).orElseThrow());
        assertNull(link(email, "typesSecret"));
        assertEquals("Login::password", StandIns.source(link(password, "typesSecret")).orElseThrow());
        assertNull(link(password, "typesParameter"));
        assertTrue(email.isSubmitting() && password.isSubmitting(), "submitting kept whichever comes first");
        assertTrue(password.isSecret());
        assertFalse(email.isTyped() || password.isTyped(), "a parameter is walked through, not the body's");

        TextField worded = TextField.of(picture("email")).types(Words.of("a"))
                .typesParameter(ScreenTypes.fact("Login::email"));
        assertNull(worded.types(), "the parameter takes the text's place");
        TextField back = worded.types(Words.of("a"));
        assertNull(back.typedParameter(), "and a text the parameter's");
        assertFalse(back.isSecret());
    }

    @SuppressWarnings("unchecked")
    private static Params.Of<Object, Secret> secret(String reference) {
        return (Params.Of<Object, Secret>) (Params.Of<?, ?>) ScreenTypes.fact(reference);
    }

    /**
     * A drag is written by its drop, a picture or a zone, and its time only when it has one of its own; it takes the
     * place of a gesture and a text. A button of a map written before drags is dragged nowhere.
     */
    @Test
    void aDragIsWrittenByItsDropAndItsTime() {
        Button onto = Button.of(picture("card")).dragsOnto(picture("slot")).dragTime(Duration.ofMillis(900));
        Button into = Button.of(picture("knob")).dragsInto(MapFixtures.area(600, 300, 40, 40));
        assertEquals(onto, roundTrip(ScreenTypes.BUTTON_SHAPE, onto));
        assertEquals(into, roundTrip(ScreenTypes.BUTTON_SHAPE, into));
        assertEquals(MapFixtures.area(600, 300, 40, 40), link(into, "dragsInto"));
        assertNull(link(into, "dragTime"), "the usual time is not written");
        assertNull(Button.of(picture("knob")).dragsInto(MapFixtures.area(0, 0, 1, 1)).dragTime(Button.DRAG_TIME).drag().time());
        Button typed = Button.of(picture("search")).typing(new Typing(Words.of("a"), false, false))
                .dragsOnto(picture("slot"));
        assertNull(typed.typing(), "a drag types nothing");
        assertFalse(Button.of(picture("card")).dragsOnto(picture("slot")).gesture(Gesture.DOUBLE).isDrag(),
                "a gesture presses it again");
        Button old = Button.of(picture("claim")).hold(Duration.ofSeconds(1));
        assertEquals(old, roundTrip(ScreenTypes.BUTTON_SHAPE, old));
        assertFalse(old.isDrag());
        assertFalse(Button.of(picture("card")).dragsOnto(null).isDrag(), "a drag with nowhere to go is none");
        assertTrue(Button.of(picture("card")).dragsOnto(picture("slot")).typing(null).isDrag(),
                "typing nothing keeps the drag");
        Button cycling = Button.cycling(List.of(picture("x1"), picture("x10"))).dragsOnto(picture("slot"));
        assertEquals(cycling, roundTrip(ScreenTypes.BUTTON_CYCLING_SHAPE, cycling));
    }

    /**
     * Words a screen shows are written as a caption of a {@code Texts} constant and an area, on its setup as a
     * marker or as a text button pressed by a gesture; a setup with none writes no {@code .texts}.
     */
    /**
     * A readout is written by its factory, words or digits by what it reads with, then {@code .subject()} when it names
     * which one its screen shows; each shape writes only its own.
     */
    @Test
    void aReadoutFieldIsWrittenByItsFactory() {
        Area gold =MapFixtures.area(10, 10, 80, 20);
        Readout words = Readout.text(gold);
        assertEquals(words, roundTrip(ScreenTypes.READOUT_TEXT_SHAPE, words));
        Readout name = Readout.text(gold).subject();
        assertEquals(name, roundTrip(ScreenTypes.READOUT_TEXT_SHAPE, name));
        Readout number = Readout.digits(gold, new DigitSet("src/main/resources/digits/gold")).subject();
        assertEquals(number, roundTrip(ScreenTypes.READOUT_DIGITS_SHAPE, number));
        assertTrue(ScreenTypes.READOUT_TEXT_SHAPE.rebuilds(words));
        assertFalse(ScreenTypes.READOUT_TEXT_SHAPE.rebuilds(number));
        assertTrue(ScreenTypes.READOUT_DIGITS_SHAPE.rebuilds(
                Readout.digits(gold, new DigitSet("src/main/resources/digits/gold"))));
        assertEquals("digits gold, subject", number.label());
        // A picture game's rows: each copy of the card, its name read under it.
        Readout friends = Readout.each(picture("friend_card")).fields(ShapeField.of(ScreenTypes.component("Shapes.Friend::name"),
                Readout.text(Area.of(picture("friend_card"), 0, 1, 1, 0.5))));
        assertEquals(friends, roundTrip(ScreenTypes.READOUT_EACH_SHAPE, friends));
        assertTrue(ScreenTypes.READOUT_EACH_SHAPE.rebuilds(Readout.each(picture("friend_card"))));
        assertFalse(ScreenTypes.READOUT_TEXT_SHAPE.rebuilds(friends));
    }

    /** An area is written by its anchor picture and its four numbers, a fraction or a negative one kept as it is. */
    @Test
    void anAreaIsWrittenByItsAnchorAndItsNumbers() {
        Area left = Area.of(picture("gold_icon"), -2.5, -0.25, 1.75, 1);
        assertEquals(left, roundTrip(SdkTypes.AREA, left));
        Area right = Area.of(picture("gold_icon"), 1.2, 0, 3, 1);
        assertEquals(right, roundTrip(SdkTypes.AREA, right));
    }

    @Test
    void wordsAreWrittenAsTheirTextAndTheirArea() {
        Caption settings = Caption.of(Words.of("Settings"), MapFixtures.area(100, 20, 300, 40));
        assertEquals(settings, roundTrip(ScreenTypes.CAPTION_SHAPE, settings));
        Button claim = Button.of(settings).hold(Duration.ofSeconds(2)).occasional();
        assertEquals(claim, roundTrip(ScreenTypes.BUTTON_WORDS_SHAPE, claim));
        Button twice = Button.of(settings).gesture(Gesture.DOUBLE).tried();
        assertEquals(twice, roundTrip(ScreenTypes.BUTTON_WORDS_SHAPE, twice));
        assertNull(Button.of(settings).gesture(Gesture.RIGHT).hold(), "only a hold lasts a time");
        // Words that are a parameter's value as the run reads it (2026-12-09).
        Caption account = Caption.saying(param("Choice::login"),
                MapFixtures.area(0, 1, 10, 6));
        assertEquals(account, roundTrip(ScreenTypes.CAPTION_SAYING_SHAPE, account));
        assertFalse(ScreenTypes.CAPTION_SHAPE.rebuilds(account), "a saying caption is no caption of fixed words");
        assertFalse(ScreenTypes.CAPTION_SAYING_SHAPE.rebuilds(settings), "nor fixed words one saying a parameter");
        Button pick = Button.of(account);
        assertEquals(pick, roundTrip(ScreenTypes.BUTTON_WORDS_SHAPE, pick));
    }

    @Test
    void aStripIsWrittenByItsScrollAndItsMembers() {
        Strip column = Strip.of(Scroll.wheel(-5), marks("tavern_home", "campaign_home")).occasional();
        assertEquals(column, roundTrip(ScreenTypes.STRIP_SHAPE, column));
        assertEquals(Scroll.wheel(-5), roundTrip(ScreenTypes.SCROLL_SHAPE, Scroll.wheel(-5)));
        assertTrue(column.has(picture("campaign_home")));
        assertFalse(column.has(picture("town")));
    }

    /** A tree is written by its nodes, each by its picture, its unlock lines and its offsets, and how it scrolls. */
    @Test
    void aTreeIsWrittenByItsNodesAndHowItScrolls() {
        Node health = Node.of(picture("health")).after(marks("damage"))
                .beside(List.of(Beside.of(picture("damage"), 1.2, -0.6)));
        Tree tree = Tree.of(List.of(Node.of(picture("damage")), health)).dragged().occasional();
        assertEquals(tree, roundTrip(ScreenTypes.TREE_SHAPE, tree));
        assertEquals(health, roundTrip(ScreenTypes.NODE_SHAPE, health));
        assertEquals(Node.of(picture("damage")), roundTrip(ScreenTypes.NODE_SHAPE, Node.of(picture("damage"))));
        Tree wheel = Tree.of(List.of(Node.of(picture("damage")))).wheel(-3);
        assertEquals(wheel, roundTrip(ScreenTypes.TREE_SHAPE, wheel));
        assertEquals(Beside.of(picture("damage"), -2, 0.5),
                roundTrip(ScreenTypes.BESIDE_SHAPE, Beside.of(picture("damage"), -2, 0.5)));
    }

    /**
     * A button placed from something else is written with its place, a spot beside an anchor by the offset, a grid by
     * its cells and no {@code .repeated()}; a pick at a place or a cell by its own factory.
     */
    @Test
    void placesSpotsAndGridsAreWrittenByTheirFactories() {
        Caption daily = Caption.of(Words.of("Daily"), MapFixtures.area(100, 200, 300, 40));
        Button claim = Button.of(picture("claim")).repeated().place(Place.rightOf(daily));
        assertEquals(claim, roundTrip(ScreenTypes.BUTTON_SHAPE, claim));
        Button avatar = Button.beside(picture("avatar_frame"), 1.5, -0.25).occasional();
        assertEquals(avatar, roundTrip(ScreenTypes.BUTTON_BESIDE_SHAPE, avatar));
        Button slots = Button.beside(picture("bag"), 0, 2).grid(Grid.of(3, 5, 1.2, 1.1));
        assertTrue(slots.repeats(), "a grid's cells are its copies");
        assertEquals(slots, roundTrip(ScreenTypes.BUTTON_BESIDE_SHAPE, slots));
        Button card = Button.beside(picture("deck"), 1, 0).looks(List.of(Look.of(picture("deck_grey"),
                State.DISABLED))).dragsOnto(picture("slot"));
        assertEquals(card, roundTrip(ScreenTypes.BUTTON_BESIDE_SHAPE, card), "no link lost to a spot");
        assertNull(ScreenEdits.cycles(avatar, true).beside(), "a cycling button is pressed on its picture");
        assertEquals(Place.between(picture("header"), picture("footer")),
                roundTrip(ScreenTypes.PLACE_BETWEEN_SHAPE, Place.between(picture("header"), picture("footer"))));
        assertEquals(Place.below(daily), roundTrip(ScreenTypes.PLACE_BELOW_WORDS_SHAPE, Place.below(daily)));
        assertEquals(Pick.at(Place.nearest(picture("chest"))),
                roundTrip(ScreenTypes.PICK_AT_SHAPE, Pick.at(Place.nearest(picture("chest")))));
        assertEquals(Pick.cell(2, 4), roundTrip(ScreenTypes.PICK_CELL_SHAPE, Pick.cell(2, 4)));
        assertEquals("row 2, column 4", Pick.cell(2, 4).label());
        // A row picked by a field's value, a parameter of the person running the bot (2026-11-27).
        Pick named = Pick.where(accessor("Shapes.RecentApp::name"), param("Choices::app"));
        assertEquals(named, roundTrip(ScreenTypes.PICK_WHERE_SHAPE, named));
        assertFalse(ScreenTypes.PICK_FIRST_SHAPE.rebuilds(named), "a value pick is no first copy");
        ValueGrammar picks = ValueGrammar.of(List.of(), List.of(ScreenTypes.PICK_FIRST_SHAPE,
                ScreenTypes.PICK_NTH_SHAPE, ScreenTypes.PICK_AT_SHAPE, ScreenTypes.PICK_WHERE_SHAPE));
        String written = picks.write(Pick.class, named).orElseThrow().source();
        assertEquals("Pick.where(Shapes.RecentApp::name, Choices::app)", written);
        assertEquals(named, picks.read(Pick.class, written.replace("Pick.", Pick.class.getName() + "."))
                .orElseThrow(() -> new AssertionError(written)));
        assertEquals("the one right of \"Daily\"", Pick.at(Place.rightOf(daily)).label());
        assertEquals(Pick.first(), Pick.at(null), "a pick at no place is the first");
    }

    /** A wheel or a drag, each by its own factory, with what Discovery measured as links. */
    @Test
    void aScrollIsAWheelOrADragWithItsMeasures() {
        Scroll wheel = Scroll.wheel(-5).step(96).settle(Duration.ofMillis(900)).most(12);
        assertEquals(wheel, roundTrip(ScreenTypes.SCROLL_SHAPE, wheel));
        Scroll drag = Scroll.drag(Order.WEST, 300, Duration.ofMillis(400)).step(280);
        assertEquals(drag, roundTrip(ScreenTypes.SCROLL_DRAG_SHAPE, drag));
        assertTrue(ScreenTypes.SCROLL_SHAPE.rebuilds(Scroll.wheel(-5)));
        assertFalse(ScreenTypes.SCROLL_SHAPE.rebuilds(drag));
        assertTrue(ScreenTypes.SCROLL_DRAG_SHAPE.rebuilds(Scroll.drag(Order.WEST, 300, Duration.ofMillis(400))));
        assertEquals(Scroll.drag(Order.EAST, 300, Duration.ofMillis(400)).step(280), drag.back());
        assertEquals(Scroll.SETTLE, Scroll.wheel(-1).settle());
    }

    @Test
    void eachPickIsWrittenByItsOwnFactory() {
        Pick nth = Pick.nth(3, Order.SOUTH_WEST);
        assertEquals(nth, roundTrip(ScreenTypes.PICK_NTH_SHAPE, nth));
        assertEquals(Pick.each(Order.EAST), roundTrip(ScreenTypes.PICK_EACH_SHAPE, Pick.each(Order.EAST)));
        assertEquals(Pick.first(Order.CENTER), roundTrip(ScreenTypes.PICK_FIRST_SHAPE, Pick.first(Order.CENTER)));
        assertEquals(Pick.untilNone(), roundTrip(ScreenTypes.PICK_UNTIL_NONE_SHAPE, Pick.untilNone()));
        assertTrue(ScreenTypes.PICK_NTH_SHAPE.rebuilds(nth));
        assertFalse(ScreenTypes.PICK_EACH_SHAPE.rebuilds(nth));
        Way way = Way.of(BotConstants.input("MISSIONS", "go")).pick(nth);
        assertEquals(way, roundTrip(ScreenTypes.WAY_SHAPE, way));
    }

    @Test
    void aReferenceToAFieldIsWrittenOnlyAsThatField() {
        Button reference = BotConstants.input("HOME", "campaign");
        assertFalse(ScreenTypes.BUTTON_SHAPE.writes(reference));
        assertTrue(ScreenTypes.BUTTON_SHAPE.writes(Button.of(picture("campaign"))));
        assertEquals(new BotConstants.InputName("HOME", "campaign"), BotConstants.inputName(reference));
        assertNull(BotConstants.inputName(Button.of(picture("campaign"))));
        assertNull(BotConstants.inputName(reference.occasional()), "a reference with traits is a button of its own");
        assertEquals("HOME", BotConstants.screenName(BotConstants.screen("HOME")));
        assertEquals(BotConstants.screen("HOME"), BotConstants.screen("HOME"), "a reference equals one to the same");
    }

    /** The bot's own code crosses as the method reference it is written as, in and out of Java, with its links. */
    @Test
    void aCustomInputIsWrittenAndReadAsItsMethodReference() {
        ValueGrammar grammar = ValueGrammar.of(List.of(), List.of(ScreenTypes.CUSTOM_SHAPE));
        Custom solve = Custom.of(ScreenTypes.method("Puzzles::solve"));
        Custom gone = solve.leaving().never("spends gems");

        assertEquals(solve, roundTrip(ScreenTypes.CUSTOM_SHAPE, solve));
        assertEquals("Puzzles::solve", ScreenTypes.methodOf(solve));
        assertEquals("", ScreenTypes.methodOf(Custom.of(() -> { })), "a live method has no name");

        String java = grammar.write(Custom.class, solve).orElseThrow().source();
        assertTrue(java.endsWith("Custom.of(Puzzles::solve)"), java);
        assertEquals(solve, grammar.read(Custom.class, qualified(java)).orElseThrow());

        String links = grammar.write(Custom.class, gone).orElseThrow().source();
        assertTrue(links.endsWith("Custom.of(Puzzles::solve).leaving().never(\"spends gems\")"), links);
        assertEquals(gone, grammar.read(Custom.class, qualified(links)).orElseThrow());
    }

    /** A parameter's method reference as the reader holds it: its stand-in. */
    @SuppressWarnings("unchecked")
    private static Params.Of<Object, Object> param(String source) {
        return (Params.Of<Object, Object>) StandIns.of(Params.Of.class, source);
    }

    /** A shape's accessor as the reader holds it: its stand-in. */
    @SuppressWarnings("unchecked")
    private static ShapeField.Accessor<Object, Object> accessor(String source) {
        return (ShapeField.Accessor<Object, Object>) StandIns.of(ShapeField.Accessor.class, source);
    }

    /** {@code java} with {@code Custom} named in full, as a file names it by its import. */
    private static String qualified(String java) {
        return java.startsWith("Custom.") ? Custom.class.getPackageName() + "." + java : java;
    }

    /** A test of a parameter is a typed chain: written on the When it holds, read back into the value it was. */
    @Test
    void aTestOfAParameterIsWrittenAndReadAsItsChain() {
        ValueGrammar grammar = ValueGrammar.of(List.of(), List.of(ScreenTypes.WHEN_SHAPE, ScreenTypes.AT_LEAST_SHAPE,
                ScreenTypes.AT_MOST_SHAPE, ScreenTypes.IS_SHAPE, ScreenTypes.IS_TRUE_SHAPE, ScreenTypes.IS_SET_SHAPE));
        Map<String, ParamCheck> each = Map.of(
                "Need.when(Login::code).isSet()", ScreenTypes.test("Login::code", ParamCheck.Test.IS_SET, "ignored"),
                "Need.when(Progress::gold).atLeast(5)", ScreenTypes.test("Progress::gold", ParamCheck.Test.AT_LEAST, 5),
                "Need.when(Progress::gold).atMost(-2)", ScreenTypes.test("Progress::gold", ParamCheck.Test.AT_MOST, -2),
                "Need.when(Progress::name).is(\"a \\\"b\\\"\")",
                ScreenTypes.test("Progress::name", ParamCheck.Test.IS, "a \"b\""),
                "Need.when(Progress::open).isTrue()", ScreenTypes.test("Progress::open", ParamCheck.Test.IS_TRUE, null));
        each.forEach((java, check) -> {
            JavaValue written = grammar.write(BooleanSupplier.class, check).orElseThrow(() -> new AssertionError(java));
            assertEquals(java, written.source());
            assertTrue(written.imports().contains(Need.class.getName()), "the host imports Need");
            // Read with no file around it, Need is named in full: a file names it by its import. A .when(…) part
            // reads it as a BooleanSupplier (SdkAssistTest's facts); alone, an interface nothing declares reads nothing.
            String qualified = Need.class.getPackageName() + "." + java;
            assertEquals(check, grammar.read(ParamCheck.class, qualified).orElseThrow(() -> new AssertionError(qualified)));
        });
    }

    /** {@code isUnset()} and {@code sameAs(Progress::boundGameId)} go and come back, and read as a person says them. */
    @Test
    void unsetAndSameAsAreWrittenAndReadAsTheirChains() {
        ValueGrammar grammar = ValueGrammar.of(List.of(), List.of(ScreenTypes.WHEN_SHAPE, ScreenTypes.IS_UNSET_SHAPE,
                ScreenTypes.SAME_AS_SHAPE));
        Map<String, ParamCheck> each = Map.of(
                "Need.when(Progress::boundGameId).isUnset()",
                ScreenTypes.test("Progress::boundGameId", ParamCheck.Test.IS_UNSET, "ignored"),
                "Need.when(Progress::gameId).sameAs(Progress::boundGameId)",
                ScreenTypes.sameAsTest("Progress::gameId", "Progress::boundGameId"));
        each.forEach((java, check) -> {
            assertEquals(java, grammar.write(BooleanSupplier.class, check).orElseThrow(() -> new AssertionError(java))
                    .source());
            String qualified = Need.class.getPackageName() + "." + java;
            assertEquals(check, grammar.read(ParamCheck.class, qualified).orElseThrow(() -> new AssertionError(qualified)));
        });
        assertEquals("Progress::gameId is the same as Progress::boundGameId",
                ScreenTypes.sourceOf(ScreenTypes.sameAsTest("Progress::gameId", "Progress::boundGameId")));
        assertEquals("Progress::boundGameId is unset",
                ScreenTypes.sourceOf(ScreenTypes.test("Progress::boundGameId", ParamCheck.Test.IS_UNSET, null)));
    }

    /** A row test, {@code Need.when(Progress::accounts).has(Shapes.Account::email, Login::email)}, goes and comes back. */
    @Test
    void aRowTestIsWrittenAndReadAsItsChain() {
        ValueGrammar grammar = ValueGrammar.of(List.of(), List.of(ScreenTypes.WHEN_SHAPE, ScreenTypes.HAS_SHAPE));
        ParamCheck check = new ParamCheck(ScreenTypes.test("Progress::accounts", ParamCheck.Test.IS_SET, null).when(),
                ParamCheck.Test.HAS, new ParamCheck.RowMatch(accessor("Shapes.Account::email"),
                param("Login::email")));
        String java = "Need.when(Progress::accounts).has(Shapes.Account::email, Login::email)";
        assertEquals(java, grammar.write(BooleanSupplier.class, check).orElseThrow().source());
        String qualified = Need.class.getPackageName() + "." + java;
        assertEquals(check, grammar.read(ParamCheck.class, qualified).orElseThrow(() -> new AssertionError(qualified)));
        assertEquals("Progress::accounts has a row whose Shapes.Account::email is Login::email",
                ScreenTypes.sourceOf(check));
    }

    /** {@code Accounts.signedIn(Login::email)} is written by its parameter's method reference and read back equal. */
    @Test
    void aSignedInCheckIsWrittenAndRead() {
        ValueGrammar grammar = ValueGrammar.of(List.of(), List.of(ScreenTypes.SIGNED_IN_SHAPE));
        SignedInCheck check = new SignedInCheck(param("Login::email"));
        assertEquals(check, roundTrip(ScreenTypes.SIGNED_IN_SHAPE, check));
        JavaValue written = grammar.write(BooleanSupplier.class, check).orElseThrow();
        assertEquals("Accounts.signedIn(Login::email)", written.source());
        assertTrue(written.imports().contains(Accounts.class.getName()), "the host imports Accounts");
        String qualified = Accounts.class.getPackageName() + "." + written.source();
        assertEquals(check, grammar.read(SignedInCheck.class, qualified).orElseThrow(() -> new AssertionError(qualified)));
    }

    /** An input's composed condition, a Need or several joined, comes apart and goes back whole, and is written. */
    @Test
    void anInputsComposedConditionIsKept() {
        // Need.above(Progress::level, 4) as Studio holds it: the fact by its name, the test marked as written by Need.
        ParamCheck atMost = ScreenTypes.test("Progress::level", ParamCheck.Test.AT_MOST, 4);
        Condition above = new Condition.Not(new ParamCheck(atMost.when(), atMost.test(), atMost.value(), true));
        Condition eventOn = Condition.of(ScreenTypes.condition("Firestone::eventOn"));
        Condition both = Condition.all(above, Condition.not(eventOn));
        for (Condition condition : List.of(above, both)) {
            Button buy = Button.of(picture("buy")).when(condition);
            assertEquals(buy, roundTrip(ScreenTypes.BUTTON_SHAPE, buy), condition.toString());
        }
        ValueGrammar grammar = ValueGrammar.of(List.of(), List.of(PlanTypes.NEED_AT_LEAST_SHAPE,
                PlanTypes.NEED_AT_MOST_SHAPE, PlanTypes.NEED_ABOVE_SHAPE, PlanTypes.NEED_BELOW_SHAPE,
                PlanTypes.NEED_NOT_SHAPE, ScreenTypes.WHEN_SHAPE, ScreenTypes.AT_LEAST_SHAPE,
                ScreenTypes.AT_MOST_SHAPE, ScreenTypes.IS_SHAPE, ScreenTypes.IS_TRUE_SHAPE,
                ScreenTypes.CONDITION_OF_SHAPE, ScreenTypes.CONDITION_ALL_SHAPE, ScreenTypes.CONDITION_ANY_SHAPE,
                ScreenTypes.CONDITION_XOR_SHAPE, ScreenTypes.CONDITION_NOT_SHAPE));
        assertEquals("Need.above(Progress::level, 4)", grammar.write(BooleanSupplier.class, above).orElseThrow().source());
        String java = "Condition.all(Need.above(Progress::level, 4), Condition.not(Condition.of(Firestone::eventOn)))";
        assertEquals(java, grammar.write(BooleanSupplier.class, both).orElseThrow().source());
        String qualified = java.replace("Condition.", Condition.class.getName() + ".")
                .replace("Need.", Need.class.getName() + ".");
        assertEquals(both, grammar.read(Condition.All.class, qualified).orElseThrow(() -> new AssertionError(qualified)));

        // Need.equalTo has no negation of its own: Condition.not writes it, never a Need of another test.
        ParamCheck is = ScreenTypes.test("Progress::rank", ParamCheck.Test.IS, "gold");
        Condition notGold = Condition.not(new ParamCheck(is.when(), is.test(), is.value(), true));
        assertEquals("Condition.not(Need.equalTo(Progress::rank, \"gold\"))",
                ValueGrammar.of(List.of(), List.of(PlanTypes.NEED_EQUAL_TO_SHAPE, PlanTypes.NEED_ABOVE_SHAPE,
                        PlanTypes.NEED_NOT_SHAPE, ScreenTypes.CONDITION_NOT_SHAPE))
                        .write(BooleanSupplier.class, notGold).orElseThrow().source());
    }

    /** A readout feeding a fact is written as its chain, the fact as its method reference, and read back the same. */
    @Test
    void aReadoutIntoAFactIsWrittenAsItsChain() {
        Area gold =MapFixtures.area(10, 10, 80, 20);
        Readout fed = Readout.text(gold).into(ScreenTypes.fact("Progress::gold")).staleAfter(Duration.ofMinutes(30));
        assertEquals(fed, roundTrip(ScreenTypes.READOUT_TEXT_SHAPE, fed));
        assertEquals("Progress::gold", ScreenTypes.factOf(roundTrip(ScreenTypes.READOUT_TEXT_SHAPE, fed)));
        Readout plain = Readout.text(gold).into(ScreenTypes.fact("Progress::name"));
        assertEquals(plain, roundTrip(ScreenTypes.READOUT_TEXT_SHAPE, plain));
        assertNull(roundTrip(ScreenTypes.READOUT_TEXT_SHAPE, Readout.text(gold)).fact(), "a readout feeding nothing");
        assertEquals(fed, Readout.text(gold).staleAfter(Duration.ofMinutes(30)).into(ScreenTypes.fact("Progress::gold")),
                "either order says the same");
    }

    @Test
    void looksAndConditionsGoBackTogetherAsTheMethodsTheyName() {
        Button shop = Button.of(picture("shop")).looks(List.of(Look.of(picture("shop_badge"), BADGE),
                        Look.of(picture("shop_maxed"), BotConstants.state(ButtonState.BLOCKS, "MAXED"))))
                .when(ScreenTypes.condition("Firestone::shopOpen"));
        assertEquals(shop, roundTrip(ScreenTypes.BUTTON_SHAPE, shop), "a look keeps the bot's own state");
        assertEquals(List.of(false, true), roundTrip(ScreenTypes.BUTTON_SHAPE, shop).looks().stream()
                .map(look -> look.state().blocks()).toList());
        assertEquals("Firestone::shopOpen", ScreenTypes.sourceOf(roundTrip(ScreenTypes.BUTTON_SHAPE, shop).when()));
        ParamCheck gold = ScreenTypes.test("Progress::gold", ParamCheck.Test.AT_LEAST, 5);
        Button guarded = Button.of(picture("shop")).when(gold);
        assertEquals(guarded, roundTrip(ScreenTypes.BUTTON_SHAPE, guarded), "a test goes back as the value it is");
        assertEquals("Progress::gold at least 5", ScreenTypes.sourceOf(gold));
        assertEquals("Progress::gold", ScreenTypes.factOf(gold));
        assertTrue(ScreenTypes.isMethod("Firestone::eventOn"));
        assertFalse(ScreenTypes.isMethod("Need.when(Progress::gold).atLeast(5)"), "a test is no method's name");
        Button quality = Button.of(picture("quality_low")).keeps(picture("quality_high"));
        assertEquals(quality, roundTrip(ScreenTypes.BUTTON_SHAPE, quality), "a setting kept goes back with its look");
        Button speed = Button.cycling(List.of(picture("x1"), picture("x10"))).keeps(picture("x10"));
        assertEquals(speed, roundTrip(ScreenTypes.BUTTON_CYCLING_SHAPE, speed));
        Button beyond = Button.cycling(List.of(picture("x1"), picture("x10"))).keeps(picture("x50"));
        assertEquals(beyond, roundTrip(ScreenTypes.BUTTON_CYCLING_SHAPE, beyond), "a kept look past the cycle");

        Way way = Way.of(BotConstants.input("HOME", "event")).whenLooks(BADGE)
                .when(ScreenTypes.condition("Firestone::eventOn"));
        assertEquals(way, roundTrip(ScreenTypes.WAY_SHAPE, way));

        Setup event = Setup.named("Event")
                .variants(List.of(ScreenVariant.named("Halloween").markers(marks("pumpkin"))
                        .inputs(List.of(BotConstants.input("EVENT", "candy")))
                        .when(ScreenTypes.condition("Firestone::halloween"))));
        assertEquals(event, roundTrip(ScreenTypes.SETUP_SHAPE, event));
        assertEquals("", ScreenTypes.sourceOf(() -> true), "a live method has nothing to be written as");
        assertNull(ScreenTypes.condition(" "));
    }

    @Test
    void anElementsInputMarkerReadoutAndListComeApartAndGoBackTogether() {
        Element list = Element.byId("settings_list");
        Element sound = Element.byId("title").text(Words.of("Sound")).inside(list).shot("elements/sound.png");
        Button tap = Button.of(sound).tried().repeated();
        assertEquals(tap, roundTrip(ScreenTypes.BUTTON_ELEMENT_SHAPE, tap));
        assertTrue(ScreenTypes.BUTTON_ELEMENT_SHAPE.writes(tap));
        assertFalse(ScreenTypes.BUTTON_SHAPE.writes(tap), "a picture button's shape never writes an element");
        Readout volume = Readout.element(Element.byId("volume"));
        assertEquals(volume, roundTrip(ScreenTypes.READOUT_ELEMENT_SHAPE, volume));
        assertFalse(ScreenTypes.READOUT_TEXT_SHAPE.rebuilds(volume));
        // A toggle read as a fact (2026-11-28): whether its switch is on, never its text.
        Readout airplane = Readout.checked(Element.byId("switch_widget")).into(ScreenTypes.fact("Switches::airplane"));
        assertEquals(airplane, roundTrip(ScreenTypes.READOUT_CHECKED_SHAPE, airplane));
        assertFalse(ScreenTypes.READOUT_ELEMENT_SHAPE.rebuilds(airplane), "an element's text is no switch");
        assertFalse(ScreenTypes.READOUT_CHECKED_SHAPE.rebuilds(volume));
        // A row of the user's own read whole into a shape (2026-11-27).
        Readout recent = Readout.element(sound).fields(
                ShapeField.of(ScreenTypes.component("Shapes.RecentApp::name"), Readout.element(Element.byId("title"))),
                ShapeField.of(ScreenTypes.component("Shapes.RecentApp::lastOpened"),
                        Readout.element(Element.byId("summary"))))
                .into(ScreenTypes.fact("Progress::recentApps"));
        assertEquals(recent, roundTrip(ScreenTypes.READOUT_ELEMENT_SHAPE, recent));
        Readout rows = Readout.element(Element.byId("row")).fields(recent.fields().toArray(ShapeField[]::new))
                .into(ScreenTypes.fact("Progress::recentApps"));
        List<ComponentType<?>> parts = new ArrayList<>(SdkTypes.ELEMENT_BY_OTHER_CLUES);
        parts.addAll(List.of(ScreenTypes.READOUT_ELEMENT_SHAPE, ScreenTypes.SHAPE_FIELD_SHAPE));
        ValueGrammar grammar = ValueGrammar.of(List.of(SdkTypes.ELEMENT), parts);
        String java = grammar.write(Readout.class, rows).orElseThrow().source();
        assertEquals("Readout.element(Element.byId(\"row\")).fields(ShapeField.of(Shapes.RecentApp::name,"
                + " Readout.element(Element.byId(\"title\"))), ShapeField.of(Shapes.RecentApp::lastOpened,"
                + " Readout.element(Element.byId(\"summary\")))).into(Progress::recentApps)", java);
        recent = rows;
        assertEquals(recent, grammar.read(Readout.class, java.replace("Readout.", Readout.class.getName() + ".")
                .replace("ShapeField.", ShapeField.class.getName() + ".")
                .replace("Element.", Element.class.getName() + ".")).orElseThrow(() -> new AssertionError(java)));
        assertEquals("Shapes.RecentApp::name", ScreenTypes.componentOf(roundTrip(ScreenTypes.READOUT_ELEMENT_SHAPE,
                recent).fields().getFirst()));
        // A shape inside a shape: a row's badges.
        Readout badged = Readout.element(Element.byId("row")).fields(
                ShapeField.of(ScreenTypes.component("Shapes.RecentApp::name"), Readout.element(Element.byId("title"))),
                ShapeField.of(ScreenTypes.component("Shapes.RecentApp::badges"), Readout.element(Element.byId("badge"))
                        .fields(ShapeField.of(ScreenTypes.component("Shapes.Badge::label"),
                                Readout.element(Element.byId("badge"))))));
        assertEquals(badged, roundTrip(ScreenTypes.READOUT_ELEMENT_SHAPE, badged));
        String nested = grammar.write(Readout.class, badged).orElseThrow().source();
        assertEquals("Readout.element(Element.byId(\"row\")).fields(ShapeField.of(Shapes.RecentApp::name,"
                + " Readout.element(Element.byId(\"title\"))), ShapeField.of(Shapes.RecentApp::badges,"
                + " Readout.element(Element.byId(\"badge\")).fields(ShapeField.of(Shapes.Badge::label,"
                + " Readout.element(Element.byId(\"badge\"))))))", nested);
        assertEquals(badged, grammar.read(Readout.class, nested.replace("Readout.", Readout.class.getName() + ".")
                .replace("ShapeField.", ShapeField.class.getName() + ".")
                .replace("Element.", Element.class.getName() + ".")).orElseThrow(() -> new AssertionError(nested)));
        Scroll drag = Scroll.drag(Order.NORTH, 400, Duration.ofMillis(100)).in(list);
        assertEquals(drag, roundTrip(ScreenTypes.SCROLL_DRAG_SHAPE, drag));
        Setup settings = Setup.named("Settings");
        assertEquals(settings, roundTrip(ScreenTypes.SETUP_SHAPE, settings));
    }

    @Test
    void learnedShadesRoundTrip() {
        Shade dim = new Shade(Shade.Kind.DIM, Shade.Channels.all(0.45), Shade.Channels.all(0), 0.08, Shade.Cause.GAME,
                State.DISABLED, Shade.Geometry.NONE);
        Shade hover = new Shade(Shade.Kind.BRIGHT, new Shade.Channels(1.1, 1.1, 1.2), Shade.Channels.all(0.02), 0.05,
                Shade.Cause.HOVER, State.NORMAL, Shade.Geometry.NONE);
        Shade pulse = new Shade(Shade.Kind.SCALE, Shade.Channels.all(1), Shade.Channels.all(0), 0.04, Shade.Cause.GAME,
                State.SELECTED, new Shade.Geometry(0, 1.05, 1.15, 0, 0));
        assertEquals(dim, roundTrip(ScreenTypes.SHADE_SHAPE, dim));
        assertEquals(pulse, roundTrip(ScreenTypes.SHADE_SHAPE, pulse));
        assertEquals(hover.gain(), roundTrip(ScreenTypes.CHANNELS_SHAPE, hover.gain()));
        assertEquals(new Shade.Geometry(3, 1, 1, -4, 2),
                roundTrip(ScreenTypes.GEOMETRY_SHAPE, new Shade.Geometry(3, 1, 1, -4, 2)));
        Shades both = Shades.of(dim, hover, pulse);
        assertEquals(both, roundTrip(ScreenTypes.SHADES_SHAPE, both));
        assertEquals(Shades.none(), roundTrip(ScreenTypes.SHADES_SHAPE, Shades.none()));
        assertTrue(new SdkPlugin().componentTypes().containsAll(List.of(ScreenTypes.SHADES_SHAPE,
                ScreenTypes.SHADE_SHAPE, ScreenTypes.CHANNELS_SHAPE, ScreenTypes.GEOMETRY_SHAPE)));
    }

    @Test
    void aRelitShadeIsWrittenAsTheScreensItNames() {
        Screen home = new Screen() {
            @Override
            public Setup setup() {
                return Setup.named("Home");
            }
        };
        Shade relit = Shade.relit(home);
        Shade dim = new Shade(Shade.Kind.DIM, Shade.Channels.all(0.45), Shade.Channels.all(0), 0.08, Shade.Cause.GAME,
                State.DISABLED, Shade.Geometry.NONE);
        List<ComponentType<Shade>> both = List.of(ScreenTypes.RELIT_SHAPE, ScreenTypes.SHADE_SHAPE);
        assertSame(ScreenTypes.RELIT_SHAPE, ComponentType.writer(both, relit), "written by its short form");
        assertSame(ScreenTypes.SHADE_SHAPE, ComponentType.writer(both, dim));
        assertEquals(relit, roundTrip(ScreenTypes.RELIT_SHAPE, relit));
        assertEquals(dim, roundTrip(ScreenTypes.SHADE_SHAPE, dim), "a learned shade names no screen");
        assertTrue(new SdkPlugin().componentTypes().contains(ScreenTypes.RELIT_SHAPE));
    }

    @Test
    void aButtonsShadeIsReadAndWrittenWithoutScreens() {
        Shade dim = new Shade(Shade.Kind.DIM, Shade.Channels.all(0.45), Shade.Channels.all(0), 0.08, Shade.Cause.GAME,
                State.DISABLED, Shade.Geometry.NONE);
        List<ComponentType<Shade>> all = List.of(ScreenTypes.RELIT_SHAPE, ScreenTypes.BUTTON_SHADE_SHAPE,
                ScreenTypes.SHADE_SHAPE);
        assertSame(ScreenTypes.BUTTON_SHADE_SHAPE, ComponentType.writer(all, dim), "the form a bot already has");
        assertSame(ScreenTypes.RELIT_SHAPE, ComponentType.writer(all, Shade.relit()));
        assertEquals(dim, roundTrip(ScreenTypes.BUTTON_SHADE_SHAPE, dim));
        // As SwordXStaff's Sdk.java wrote it before relit shades: seven arguments, no screens.
        ValueGrammar grammar = ValueGrammar.of(List.of(), List.of(ScreenTypes.RELIT_SHAPE,
                ScreenTypes.BUTTON_SHADE_SHAPE, ScreenTypes.SHADE_SHAPE, ScreenTypes.CHANNELS_SHAPE,
                ScreenTypes.GEOMETRY_SHAPE));
        // A shade's channels are written as they were built, by their factory.
        assertEquals("new Shade(Shade.Kind.DIM, Shade.Channels.all(0.45), Shade.Channels.all(0.0),"
                        + " 0.08, Shade.Cause.GAME, State.DISABLED, new Shade.Geometry(0, 1.0, 1.0, 0, 0))",
                grammar.write(Shade.class, dim).orElseThrow().source());
        assertTrue(new SdkPlugin().componentTypes().contains(ScreenTypes.BUTTON_SHADE_SHAPE));
    }

    @Test
    void theMapsShapesAreHandedToTheHost() {
        assertTrue(new SdkPlugin().componentTypes().containsAll(List.of(ScreenTypes.SETUP_SHAPE,
                ScreenTypes.WAY_SHAPE, ScreenTypes.BUTTON_SHAPE, ScreenTypes.TREE_SHAPE, ScreenTypes.PICK_UNTIL_SHAPE)));
    }
}
