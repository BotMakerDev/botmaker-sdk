// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.plugin.api.source.ParameterWrite;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.bot.params.Facts;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.signin.Refusal;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.emulator.ReadableSource;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.RowShapes;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.pictures.InputExprs;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.MapShape.WayIn;
import com.botmaker.sdk.plugin.pictures.ScreenFields;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.plugin.pictures.ShapeFields;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * edit_map: the map fixed by hand, as 🗺 Screens' menus fix it, by the same {@link ScreenEdits} methods (the user's
 * call, 2026-10-15). What try_input recorded wrong (a panel taken for a way back, a result, a way in) or what the game
 * changed since is set here, nothing clicked. An input is named as try_input names it: by its picture (a strip by its
 * first member, with scroll) or its hotkey.
 */
final class MapEdits {

    private static final String SCREEN = "Home or HOME; new_screen: the one opening it";
    private static final String PICTURE = "the input: its field (beerBuy) or picture";
    private static final String SCROLL = "with picture: a strip's notches to it";
    private static final String KEY = "the input, by its hotkey: Q";
    private static final String FROM = "the screen the way in leaves";
    private static final String METHOD = "Firestone::eventOn; blank, no fact: always";
    private static final String FACT = "or a fact: Progress::gold";
    private static final String TEST = "the fact's: at_least, at_most, is, is_true, is_set, is_unset, same_as";
    private static final String VALUE = "what test compares to: 5; for same_as another fact";

    /**
     * What set_input records an input did, opening nothing: tried, or leaves for a screen reached otherwise; untried
     * forgets it.
     */
    enum Result {
        TRIED, LEAVES, UNTRIED
    }

    /** One edit of the bot's Screens; {@link #screen} is the screen it edits. */
    sealed interface Edit {
        String screen();
    }

    /** An edit of one input of the screen, named as try_input names it: by its picture, or its hotkey. */
    interface OfInput {
        String picture();

        Integer scroll();

        String key();
    }

    /** An edit that acts on the game to learn what it writes: the assistant's alone, never a run's worker's. */
    interface OnGame {
    }

    /** What a fact is and how a run learns it: read off a readout, or set by a step of the bot. */
    enum FactKind {
        TEXT, NUMBER, SHOWN, FLAG, ROWS
    }

    @Describe("a run-kept value in params/, read off screen's readout field (flag: a step sets it)")
    record AddFact(@Describe(value = "", optional = true) String screen,
                   String name,
                   FactKind holds,
                   @Describe(value = "", optional = true) String field,
                   @Describe(value = "blank: Progress", optional = true) String group,
                   @Describe(value = "stale after; blank: an hour", optional = true) Integer minutes)
            implements Edit {
    }

    @Describe("rename the screen")
    record Rename(@Describe(SCREEN) String screen,
                  @Describe("the new name, or new_screen's, as shown") String name) implements Edit {
    }

    @Describe("delete the screen")
    record Delete(String screen) implements Edit {
    }

    /** What kind of screen set_kind makes it: one of the tree, a popup, the start screen, a panel, or a tab. */
    enum Kind {
        SCREEN, POPUP, START, PANEL, TAB
    }

    @Describe("screen; popup, opens by itself; start, game opens on it (new if none); panel, in its opener; "
            + "tab, its button looks selected")
    record SetKind(String screen, Kind as) implements Edit {
    }

    @Describe("user answers it; no where clears")
    record SetNeedsYou(String screen, @Describe(value = "", optional = true) NeedsYou where,
                       @Describe(value = "", optional = true) String says,
                       @Describe(value = "", optional = true) String element,
                       @Describe(value = "input pressed if unanswered; blank clears", optional = true) String resend,
                       @Describe(value = "", optional = true) Integer seconds,
                       @Describe(value = "", optional = true) Integer times) implements Edit {
    }

    @Describe("reaching it ends the run, resting its account hours; no refusal clears")
    record SetEnd(String screen, @Describe(value = "", optional = true) Refusal refusal,
                  @Describe(value = "rests the run's account; 0 clears", optional = true) Integer hours) implements Edit {
    }

    /** What set_setup makes a screen for the game's setup: where it is ready to play, shown only after an install, or neither. */
    enum SetupRole {
        READY, SETUP_ONLY, NEITHER
    }

    @Describe("ready: playable here, the setup walk's end (one per map); setup_only: only after an install "
            + "(download, update); neither clears")
    record SetSetup(String screen, SetupRole role) implements Edit {
    }

    @Describe("an input's result, info, never, lock, sometimes, repeated, gesture, field, drag")
    record SetInput(String screen,
                    @Describe(value = PICTURE, optional = true) String picture,
                    @Describe(value = SCROLL, optional = true) Integer scroll,
                    @Describe(value = KEY, optional = true) String key,
                    @Describe(value = "if it opens nothing", optional = true) Result did,
                    @Describe(value = "true: only tells, tried last", optional = true) Boolean info,
                    @Describe(value = "why never clicked; blank clears", optional = true) String never,
                    @Describe(value = "picture proving the lock; blank clears", optional = true) String locked,
                    @Describe(value = "true: shown at times", optional = true) Boolean sometimes,
                    @Describe(value = "true: shown more than once", optional = true) Boolean repeated,
                    @Describe(value = "how a button is pressed", optional = true) Gesture gesture,
                    @Describe(value = "hold time; a hotkey's held keys", optional = true) Integer holdMs,
                    @Describe(value = "a field's text; blank: the body's", optional = true) String types,
                    @Describe(value = "types a parameter: Login::email", optional = true)
                    String typesParameter,
                    @Describe(value = "a Secret BotMaker types", optional = true) Boolean secret,
                    @Describe(value = "a field: Enter after", optional = true) Boolean submits,
                    @Describe(value = "a field: Ctrl+A first", optional = true) Boolean clears,
                    @Describe(value = "dropped on this picture", optional = true) String dragOnto,
                    @Describe(value = "dropped in dragBox by this picture", optional = true) String dragInto,
                    @Describe(value = "dragInto's drop area", optional = true) AreaBox dragBox,
                    @Describe(value = "a drag's time", optional = true) Integer dragMs,
                    @Describe(value = "this side of anchor; unknown: anywhere", optional = true)
                    Place.Side side,
                    @Describe(value = "a picture", optional = true) String anchor,
                    @Describe(value = "between's second", optional = true) String other,
                    @Describe(value = "twins it is not; [] clears", optional = true) List<String> unlike)
            implements Edit, OfInput {
    }

    @Describe("an input untried again")
    record ResetInput(String screen, @Describe(value = "", optional = true) String picture,
                      @Describe(value = "", optional = true) Integer scroll,
                      @Describe(value = "", optional = true) String key) implements Edit, OfInput {
    }

    @Describe("remove an input")
    record RemoveInput(String screen, @Describe(value = "", optional = true) String picture,
                       @Describe(value = "", optional = true) Integer scroll,
                       @Describe(value = "", optional = true) String key) implements Edit, OfInput {
    }

    @Describe("an input as its way back")
    record UseAsBack(String screen, @Describe(value = "", optional = true) String picture,
                     @Describe(value = "", optional = true) Integer scroll,
                     @Describe(value = "", optional = true) String key) implements Edit, OfInput {
    }

    @Describe("its way back untried again")
    record RemoveBack(String screen) implements Edit {
    }

    @Describe("its shot off, its file deleted; the next time the game shows it takes one")
    record DropShot(String screen) implements Edit {
    }

    @Describe("where its way back lands when not its opener; none clears")
    record BackTo(String screen, @Describe(value = "", optional = true) String to) implements Edit {
    }

    @Describe("remove a way in: from, its input")
    record RemoveWay(String screen, @Describe(FROM) String from,
                     @Describe(value = "", optional = true) String picture,
                     @Describe(value = "", optional = true) Integer scroll,
                     @Describe(value = "", optional = true) String key) implements Edit, OfInput {
    }

    @Describe("a way in by from's input, + seconds: from's load (0: 60); or none + seconds: shows by itself after from")
    record AddWay(String screen, String from,
                  @Describe(value = "", optional = true) String picture,
                  @Describe(value = "", optional = true) Integer scroll,
                  @Describe(value = "", optional = true) String key,
                  @Describe(value = "", optional = true) Integer seconds) implements Edit, OfInput {
    }

    @Describe("a way in (from, its row button) pressing the row whose component is parameter's value")
    record WayPick(String screen, String from,
                   @Describe(value = "", optional = true) String picture,
                   @Describe(value = "", optional = true) Integer scroll,
                   @Describe(value = "", optional = true) String key,
                   @Describe(value = "RecentApp::name", optional = true) String component,
                   @Describe(value = "Choices::app", optional = true) String parameter)
            implements Edit, OfInput {
    }

    @Describe("a way in (from, its input) open only while method, or fact's test, holds")
    record WayWhen(String screen, String from,
                   @Describe(value = "", optional = true) String picture,
                   @Describe(value = "", optional = true) Integer scroll,
                   @Describe(value = "", optional = true) String key,
                   @Describe(value = METHOD, optional = true) String method,
                   @Describe(value = FACT, optional = true) String fact,
                   @Describe(value = TEST, optional = true) ParamCheck.Test test,
                   @Describe(value = VALUE, optional = true) String value) implements Edit, OfInput {
    }

    @Describe("an input there only while method, or fact's test, holds")
    record InputWhen(String screen, @Describe(value = "", optional = true) String picture,
                     @Describe(value = "", optional = true) Integer scroll,
                     @Describe(value = "", optional = true) String key,
                     @Describe(value = "", optional = true) String method,
                     @Describe(value = "", optional = true) String fact,
                     @Describe(value = "", optional = true) ParamCheck.Test test,
                     @Describe(value = "", optional = true) String value) implements Edit, OfInput {
    }

    /** What a group of a screen's buttons is: a strip along one line, or a tree of linked nodes. */
    enum GroupKind {
        STRIP, TREE
    }

    /** How a group scrolls. */
    enum GroupScroll {
        WHEEL, DRAG, NONE
    }

    @Describe("buttons scrolled together, an area holding them till survey_area places each; by none: "
            + "a strip off, a tree that fits")
    record Group(String screen, @Describe(value = "", optional = true) GroupKind kind,
                 @Describe(value = "its buttons' pictures, in order", optional = true) List<String> members,
                 @Describe(value = "drag: a tree only", optional = true) GroupScroll by,
                 @Describe(value = "wheel notches a scroll, - down", optional = true) Integer notches)
            implements Edit {
    }

    @Describe("a tree node's parents (lines lead to it)")
    record Link(String screen, String picture,
                @Describe(value = "their pictures; none clears them", optional = true) List<String> after)
            implements Edit {
    }

    @Describe("a look shown only while method, or fact's test, holds")
    record LookWhen(String screen, @Describe("the look's name") String look,
                    @Describe(value = "", optional = true) String method,
                    @Describe(value = "", optional = true) String fact,
                    @Describe(value = "", optional = true) ParamCheck.Test test,
                    @Describe(value = "", optional = true) String value,
                    @Describe(value = "true: its markers alone tell the screen", optional = true)
                    Boolean standalone) implements Edit {
    }

    @Describe("a marker (all show), or absent (never shows); refused if another shot shows the set; an app "
            + "with a tree is marked by element")
    record AddMarker(String screen,
                     @Describe(value = "a picture; or element", optional = true) String picture,
                     @Describe(value = "saved Elements.X", optional = true) String element,
                     @Describe(value = "", optional = true) Boolean absent) implements Edit {
    }

    @Describe("a marker, or one it never shows, off")
    record RemoveMarker(String screen, String picture) implements Edit {
    }

    @Describe("an element found by text it contains, less the user's part")
    record SetClue(@Describe(value = "", optional = true) String screen,
                   @Describe(value = "", optional = true) String element,
                   @Describe(value = "", optional = true) String text) implements Edit {
    }

    @Describe("learn a fit which_screen proposes")
    record LearnShade(@Describe(value = "", optional = true) String screen, String fit,
                      @Describe(value = "", optional = true) String state)
            implements Edit {
    }

    @Describe("forget the learned shades meaning state; a run takes them for a version again")
    record ForgetShade(@Describe(value = "", optional = true) String screen, String state) implements Edit {
    }

    @Describe("hover, hold, Tab 2 shown buttons; proposes")
    record LearnInteractions(String screen) implements Edit, OnGame {
    }

    /** A box of the last screenshot, the second cut of an area measured from its anchor picture (2026-11-09). */
    @Describe("a box of your last screenshot, in its pixels")
    record AreaBox(int x, int y, int width, int height) {
        Rect rect() {
            return new Rect(x, y, width, height);
        }
    }

    @Describe("words in box from the picture anchor: a marker, or with field a text button")
    record AddText(String screen, @Describe(value = "as the screen shows them", optional = true) String text,
                   @Describe("a picture beside the words") String anchor,
                   @Describe("around the words") AreaBox box,
                   @Describe(value = "", optional = true) String field,
                   @Describe(value = "instead of text: the line showing a parameter's value, Choice::login; with field",
                           optional = true) String saysParameter) implements Edit {
    }

    @Describe("a text marker off")
    record RemoveText(String screen, String text) implements Edit {
    }

    @Describe("a readout in box, measured from picture anchor: words by OCR or a number by digits; add_fact reads it")
    record AddReadout(String screen, String name,
                      @Describe("a picture beside it, shown on the screenshot: its icon") String anchor,
                      @Describe("around what it reads") AreaBox box,
                      @Describe(value = "Digits reading the number", optional = true) String digits,
                      @Describe(value = "each anchor copy a row of this Shapes record",
                              optional = true) String shape,
                      @Describe(value = "email", optional = true) String component)
            implements Edit {
    }

    @Describe("a pictureless button: across widths, down heights from anchor's centre; rows×columns a step apart")
    record AddSpot(String screen, String field, String anchor, Double across, Double down,
                   @Describe(value = "", optional = true) Integer rows,
                   @Describe(value = "", optional = true) Integer columns,
                   @Describe(value = "", optional = true) Double stepAcross,
                   @Describe(value = "", optional = true) Double stepDown) implements Edit {
    }


    @Describe("a screen an input of screen opens; no input: by itself")
    record NewScreen(String screen, String name,
                     @Describe(value = "", optional = true) String picture,
                     @Describe(value = "", optional = true) Integer scroll,
                     @Describe(value = "", optional = true) String key) implements Edit, OfInput {
    }

    /** One input set_verdict judges: named as try_input names it, on its own screen or the call's. */
    record Judged(@Describe(value = "its screen; blank: the call's", optional = true) String screen,
                  @Describe(value = PICTURE, optional = true) String picture,
                  @Describe(value = SCROLL, optional = true) Integer scroll,
                  @Describe(value = KEY, optional = true) String key,
                  @Describe(Verdicts.SAY) String verdict) implements OfInput {
    }

    @Describe("may a run exploring alone press each input; read_map lists untagged")
    record SetVerdict(@Describe(value = "screen of inputs naming none", optional = true) String screen,
                      @Describe("each input, its verdict") List<Judged> inputs)
            implements Edit {
    }

    @Describe("a group of what many screens show alike, as Groups.X")
    record NewGroup(@Describe("Nav bar") String name) implements Edit {
        @Override
        public String screen() {
            return null;
        }
    }

    @Describe("picture, each screen's own field, made group's field; refs follow")
    record Lift(String picture, String group, @Describe(value = "home", optional = true) String field) implements Edit {
        @Override
        public String screen() {
            return null;
        }
    }

    @Describe("screen shows group")
    record HasGroup(String screen, String group) implements Edit {
    }

    @Describe("screen shows group no more")
    record DropGroup(String screen, String group) implements Edit {
    }

    @Describe("screen's selected tab, a group part telling it; none clears")
    record Selected(String screen, @Describe(value = "", optional = true) String picture) implements Edit {
    }

    @Describe("group's way back, for screens without one; none clears")
    record GroupBack(String group, @Describe(value = "", optional = true) String picture) implements Edit {
        @Override
        public String screen() {
            return null;
        }
    }

    @Describe("delete an unused group")
    record DeleteGroup(String group) implements Edit {
        @Override
        public String screen() {
            return null;
        }
    }

    static final List<AssistantTool<?>> TOOLS = List.of(
            ToolTiming.actions("edit_map", "Fixes the bot's Screens", Edit.class,
                    MapEdits::edit));

    /** The ids of the edits that act on the game ({@link OnGame}). */
    private static final Set<String> ON_GAME = Arrays.stream(Edit.class.getPermittedSubclasses())
            .filter(OnGame.class::isAssignableFrom).map(ToolTiming::actionId).collect(Collectors.toUnmodifiableSet());

    private MapEdits() {}

    /**
     * Why a run's worker may not write the edit {@code arguments}, edit_map's, ask for: it acts on the game, which the
     * run plays meanwhile. Empty for every other edit, and for an action the tool itself refuses.
     */
    static Optional<String> notAWorkers(Map<String, Object> arguments) {
        // Read as the tool reads it: any case, blanks around it left out.
        String action = String.valueOf(arguments.get(AssistantTool.ACTION)).trim().toLowerCase(Locale.ROOT);
        return ON_GAME.contains(action) ? Optional.of(action + " acts on the game, which the run is playing")
                : Optional.empty();
    }

    static AgentReply edit(Edit edit, AgentContext context) {
        if (context.services().projectDir() == null) return AgentReply.refused(Frames.noProject());
        try {
            // Off the FX thread: what tells a screen apart is matched over every other screen's shot first.
            if (edit instanceof AddMarker || edit instanceof RemoveMarker || edit instanceof RemoveText) {
                return marker(edit, context);
            }
            if (edit instanceof SetClue clue) return FxCall.call(() -> said(ElementClues.containing(context.services(),
                    clue.element(), clue.text())));
            if (edit instanceof LearnInteractions on) {
                // Acts on the game and waits for it: off the FX thread, never on the user's own desktop.
                Interactions.Tried tried = Interactions.tryOn(context, on.screen(), false);
                return tried.answers().isEmpty() ? AgentReply.refused(tried.stopped())
                        : AgentReply.text(Interactions.said(tried));
            }
            if (edit instanceof LearnShade learn) {
                // The sightings' file is read here, not on the FX thread.
                Versions.warm(context.services().resourcesDir());
                boolean stated = learn.state() != null && !learn.state().isBlank();
                Optional<ButtonState> state = stated ? BotStates.parse(learn.state()) : Optional.empty();
                if (stated && state.isEmpty()) {
                    return AgentReply.refused("No state " + learn.state().strip() + ": disabled, selected, "
                            + "Blocks.NAME or Presses.NAME. Nothing was written.");
                }
                return FxCall.call(() -> said(Versions.learn(context.services(), learn.fit(), state.orElse(null))));
            }
            if (edit instanceof ForgetShade forget) {
                Optional<ButtonState> state = BotStates.parse(forget.state() == null ? "" : forget.state());
                if (state.isEmpty()) {
                    return AgentReply.refused("No state " + forget.state() + ": disabled, selected, "
                            + "Blocks.NAME or Presses.NAME. Nothing was written.");
                }
                return FxCall.call(() -> said(Versions.unlearn(context.services(), state.get())));
            }
            if (edit instanceof AddFact fact) return FxCall.call(() -> addFact(fact, context.services()));
            // A group's write may change no screen (new_group, group_back): answered as said.
            if (edit instanceof NewGroup || edit instanceof Lift || edit instanceof HasGroup
                    || edit instanceof DropGroup || edit instanceof Selected || edit instanceof GroupBack
                    || edit instanceof DeleteGroup) {
                return FxCall.call(() -> ofGroups(edit, context.services()));
            }
            return FxCall.call(() -> {
                // Compared by value: a write may respell what it keeps (calls reordered), which the Java's shape
                // would count as a change. Evaluated until each part is written alone and a kept one is not (Phase 3).
                ScreenGraph before = ScreenBook.read(context.services());
                AgentReply reply = edited(edit, context);
                // What ScreenEdits would not write (a name taken, no such way) is refused already. A write that
                // left the map as it was asked for what it already said: said plainly, not as an error.
                return reply.isRefused() || !before.screens().equals(ScreenBook.read(context.services()).screens())
                        ? reply : AgentReply.text("Nothing to change: the map already says so.");
            });
        } catch (IllegalStateException busy) {
            return AgentReply.refused("Studio did not answer while editing the bot's Screens: " + busy.getMessage()
                    + " Read the map (read_map) before trying again.");
        }
    }

    /**
     * The method of a {@code @Facts} group a run keeps {@code fact} in, and, for a fact read off the app, the screen's
     * readout made to feed it: {@code .into(Group::name)}, then {@code .staleAfter(…)} (2026-11-06).
     */
    static AgentReply addFact(AddFact fact, StudioServices services) {
        String group = has(fact.group()) ? fact.group().strip() : "Progress";
        String name = has(fact.name()) ? fact.name().strip() : "";
        if (fact.holds() == null) return AgentReply.refused("A fact holds text, number, shown or flag.");
        ParameterWrite write = switch (fact.holds()) {
            case TEXT -> ParameterWrite.of(group, name, "");
            case NUMBER -> ParameterWrite.of(group, name, 0);
            case SHOWN, FLAG -> ParameterWrite.of(group, name, false);
            case ROWS -> null;
        };
        String read = "a step sets it; until one does it is unknown, and a way or input under it stays open";
        String readScreen = null;
        String readField = null;
        Readout feeding = null;
        if (fact.holds() == FactKind.FLAG) {
            if (has(fact.screen()) || has(fact.field()) || fact.minutes() != null) {
                return AgentReply.refused("A flag is set by a step of the bot: it takes no screen, field or minutes.");
            }
        } else {
            MapShape map = ScreenMapRead.written(services);
            Optional<String> screen = has(fact.screen()) ? map.named(fact.screen()) : Optional.empty();
            if (screen.isEmpty()) {
                return AgentReply.refused("A fact read off the game needs a screen of the bot's Screens. Nothing was written.");
            }
            Map<String, Readout> readouts = own(map.screens().get(screen.get()), Readout.class);
            if (!has(fact.field()) || !readouts.containsKey(fact.field().strip())) {
                return AgentReply.refused(screen.get() + " has no readout " + fact.field() + ": it has "
                        + readouts.keySet() + ". Save one first: add_readout, beside its icon. Nothing was written.");
            }
            String field = fact.field().strip();
            if (fact.minutes() != null && fact.minutes() <= 0) return AgentReply.refused("minutes is above 0.");
            // Rows are the list a shaped readout reads, each a record of the bot's Shapes (2026-12-01).
            String shape = ShapeSaves.shapeOf(readouts.get(field));
            if ((fact.holds() == FactKind.ROWS) != (shape != null)) {
                return AgentReply.refused(screen.get() + "." + field + (shape == null ? " reads no rows: rows come"
                        + " from a shaped readout (add_readout shape)." : " reads rows of Shapes." + shape
                        + ": its fact holds rows.") + " Nothing was written.");
            }
            if (shape != null) write = ParameterWrite.rows(group, name, SdkValues.SHAPES, shape);
            // A readout feeds one fact: the one it reads into now, compared as the host reads both, never by name.
            Params.Of<?, ?> reads = readouts.get(field).fact();
            Optional<Params.Of> same = services.parameter(Params.Of.class, write).flatMap(SdkExprs::value);
            if (reads != null && !same.map(reads::equals).orElse(false)) {
                String feeds = ScreenTypes.factOf(readouts.get(field));
                return AgentReply.refused(screen.get() + "." + field + " already reads into " + feeds
                        + ": a readout feeds one fact. Save another readout first. Nothing was written.");
            }
            feeding = readouts.get(field);
            readScreen = screen.get();
            readField = field;
            read = "read off " + readScreen + "." + readField;
        }
        write = write.groupMarked(ParameterWrite.Mark.of(Facts.class));
        // A fact that is already there only needs its readout: an earlier add that stopped halfway.
        boolean there = feeding != null && services.parameter(Params.Of.class, write).isPresent();
        if (!there) {
            Optional<String> refused = services.pluginValues().addRunParameter(write);
            if (refused.isPresent()) return AgentReply.refused(refused.get() + " Nothing was written.");
        }
        if (feeding != null) {
            // The fact as the host finds it in the bot, by the write that declares it: its method reference written.
            Optional<Expr<Params.Of>> fed = services.parameter(Params.Of.class, write);
            if (fed.isEmpty()) {
                return AgentReply.refused(group + "." + name + " is there, but " + readScreen + "." + readField
                        + " was not made to read into it: BotMaker finds no such fact in the bot. Give add_fact again"
                        + " to finish it.");
            }
            Expr<Params.Of<Object, Object>> into = cast(fed.get());
            Integer minutes = fact.minutes();
            Optional<String> unfed = ScreenBook.edit(services, readScreen, ScreenEdits.inputOf(readScreen, readField,
                    Readout.class, x -> {
                        Expr<Readout> made = x.setOrRemove(Readout::into, into);
                        return minutes == null ? made
                                : made.setOrRemove(Readout::staleAfter, SetupExprs.plain(Duration.ofMinutes(minutes)));
                    }));
            if (unfed.isPresent()) {
                return AgentReply.refused(group + "." + name + " is there, but " + readScreen + "." + readField
                        + " was not made to read into it: " + unfed.get() + " Give add_fact again to finish it.");
            }
        }
        String test = switch (fact.holds()) {
            case TEXT -> "test is, value the text";
            case NUMBER -> "test at_least or at_most, value 5";
            case SHOWN, FLAG -> "test is_true";
            case ROWS -> "edit_goals fact test has or lacks";
        };
        return AgentReply.text(group + "." + name + " added, " + read + ". Test it in way_when, input_when or look_when: "
                + "fact " + group + "::" + name + ", " + test + ".");
    }

    /** {@code edit} done on the FX thread. */
    private static AgentReply edited(Edit edit, AgentContext context) {
        StudioServices services = context.services();
        // Read as written: a class that will not read throws why, for the tool to say.
        MapRules rules = ScreenMapRead.writtenRules(services);
        // Many screens' inputs in one call: each names its own screen, or the call's.
        if (edit instanceof SetVerdict set) return verdicts(set, rules, services);
        Optional<String> found = rules.map().named(edit.screen());
        // A start screen the map lacks is added.
        if (found.isEmpty() && edit instanceof SetKind set && set.as() == Kind.START) {
            return said(ScreenEdits.newStartScreen(services, set.screen()));
        }
        if (found.isEmpty()) {
            return AgentReply.refused("No screen " + edit.screen() + " in the bot's Screens. Nothing was written.");
        }
        String screen = found.get();
        ScreenShape on = rules.map().screens().get(screen);
        return switch (edit) {
            case AddFact fact -> addFact(fact, services);
            case Rename rename -> said(ScreenEdits.rename(services, screen, rename.name()));
            case Delete ignored -> said(ScreenEdits.delete(services, screen));
            case SetKind set -> said(kind(services, screen, set.as()));
            case SetNeedsYou set -> needsYou(set, services, screen);
            case SetEnd set -> said(ScreenEdits.setEnd(services, screen, set.refusal(), set.hours()));
            case SetSetup set -> said(ScreenEdits.setSetup(services, screen, set.role()));
            case RemoveBack ignored -> said(ScreenEdits.removeBack(services, screen));
            case DropShot ignored -> said(ScreenEdits.dropShot(services, screen));
            case BackTo back -> said(ScreenEdits.backTo(services, screen, back.to()));
            case LookWhen look when look.standalone() != null && look.method() == null && look.fact() == null ->
                    said(ScreenEdits.setLookStandalone(services, screen, look.look(), look.standalone()));
            case LookWhen look when look.standalone() != null ->
                    AgentReply.refused("Give standalone alone, or a method or fact alone. Nothing was written.");
            case LookWhen look -> {
                ScreenEdits.Given given = ScreenEdits.condition(services, look.method(), look.fact(), look.test(),
                        look.value());
                yield given.refused() != null ? AgentReply.refused(given.refused() + " Nothing was written.")
                        : said(ScreenEdits.setLookWhen(services, screen, look.look(), given));
            }
            case AddWay way -> addWay(way, rules, screen, context);
            case RemoveWay way -> way(way, way.from(), null, rules, screen, services);
            case WayWhen way -> way(way, way.from(), ScreenEdits.condition(services, way.method(), way.fact(),
                    way.test(), way.value()), rules, screen, services);
            case WayPick way -> wayPick(way, rules, screen, services);
            case NewScreen opened -> newScreen(opened, rules, screen, context);
            case AddMarker ignored -> marker(edit, context);
            case RemoveMarker ignored -> marker(edit, context);
            case SetClue ignored -> AgentReply.refused("set_clue changes an element, on every screen.");
            case LearnShade ignored -> AgentReply.refused("learn_shade runs on the whole bot.");
            case ForgetShade ignored -> AgentReply.refused("forget_shade runs on the whole bot.");
            case LearnInteractions ignored -> AgentReply.refused("learn_interactions acts on the game.");
            case AddText add when has(add.saysParameter()) -> said(beside(services, add.anchor(), add.box(),
                    in -> ScreenEdits.addSaying(services, screen, in, add.text(), add.saysParameter(), add.field())));
            case AddText add -> said(beside(services, add.anchor(), add.box(),
                    in -> ScreenEdits.addText(services, screen, in, add.text(), add.field())));
            case RemoveText ignored -> marker(edit, context);
            case AddReadout readout when has(readout.shape()) || has(readout.component()) ->
                    said(beside(services, readout.anchor(), readout.box(),
                            in -> ScreenEdits.addRowReadout(services, screen, readout.name(), in, readout.shape(),
                                    readout.component())));
            case AddReadout readout -> said(beside(services, readout.anchor(), readout.box(),
                    in -> ScreenEdits.addReadout(services, screen, readout.name(), in,
                            has(readout.digits()) ? readout.digits() : null, false)));
            case AddSpot spot -> said(ScreenEdits.addSpot(services, screen, spot.field(), spot.anchor(),
                    spot.across() == null ? 0 : spot.across(), spot.down() == null ? 0 : spot.down(), grid(spot)));
            case SetInput set -> onInput(set, rules, screen, on, field -> setInput(context, screen, on, field, set));
            case ResetInput reset -> onInput(reset, rules, screen, on, field -> said(ScreenEdits.editInput(services,
                    screen, field, InputExprs::untried)));
            case RemoveInput remove -> onInput(remove, rules, screen, on,
                    field -> said(ScreenEdits.removeInput(services, screen, field)));
            // A key the screen has no field for yet (Android's Back, Escape) is made its way back as a new one.
            case UseAsBack back when has(back.key()) && !has(back.picture()) && field(on, back).isEmpty() ->
                    Combo.named(back.key().strip())
                            .map(combo -> said(ScreenEdits.useKeyAsBack(services, screen, combo)))
                            .orElseGet(() -> AgentReply.refused("\"" + back.key().strip() + "\" is no key: Escape, "
                                    + "which is Android's Back on an emulator. Nothing was written."));
            case UseAsBack back -> onInput(back, rules, screen, on,
                    field -> said(ScreenEdits.useAsBack(services, screen, field)));
            case InputWhen when -> onInput(when, rules, screen, on, field -> {
                ScreenEdits.Given given = ScreenEdits.condition(services, when.method(), when.fact(), when.test(),
                        when.value());
                return given.refused() != null ? AgentReply.refused(given.refused() + " Nothing was written.")
                        : said(ScreenEdits.setInputWhen(services, screen, field, given));
            });
            case SetVerdict set -> verdicts(set, rules, services);
            case Group group -> said(grouped(context, screen, on, group));
            case Link link -> said(ScreenEdits.link(services, screen, link.picture(),
                    link.after() == null ? List.of() : link.after()));
            case NewGroup ignored -> ofGroups(edit, services);
            case Lift ignored -> ofGroups(edit, services);
            case HasGroup ignored -> ofGroups(edit, services);
            case DropGroup ignored -> ofGroups(edit, services);
            case Selected ignored -> ofGroups(edit, services);
            case GroupBack ignored -> ofGroups(edit, services);
            case DeleteGroup ignored -> ofGroups(edit, services);
        };
    }

    /** An edit of the bot's groups ({@link GroupEdits}), its screen found first when it names one. On the FX thread. */
    private static AgentReply ofGroups(Edit edit, StudioServices services) {
        Optional<String> screen = Optional.empty();
        if (edit instanceof HasGroup || edit instanceof DropGroup || edit instanceof Selected) {
            screen = ScreenMapRead.written(services).named(edit.screen());
            if (screen.isEmpty()) {
                return AgentReply.refused("No screen " + edit.screen() + " in the bot's Screens. Nothing was written.");
            }
        }
        return said(switch (edit) {
            case NewGroup made -> GroupEdits.newGroup(services, made.name());
            case Lift lift -> GroupEdits.lift(services, lift.picture(), lift.group(), lift.field());
            case HasGroup has -> GroupEdits.hasGroup(services, screen.orElseThrow(), has.group(), true);
            case DropGroup drop -> GroupEdits.hasGroup(services, screen.orElseThrow(), drop.group(), false);
            case Selected tab -> GroupEdits.selected(services, screen.orElseThrow(), tab.picture());
            case GroupBack back -> GroupEdits.groupBack(services, back.group(), back.picture());
            case DeleteGroup delete -> GroupEdits.deleteGroup(services, delete.group());
            default -> throw new IllegalArgumentException("no group edit: " + edit);
        });
    }

    /**
     * set_verdict: each input of {@code set} given its verdict, every one checked before any is written, all in one
     * step of Studio's undo. Refused whole when one names no input or no verdict.
     */
    private static AgentReply verdicts(SetVerdict set, MapRules rules, StudioServices services) {
        MapShape map = rules.map();
        List<Judged> inputs = set.inputs() == null ? List.of() : set.inputs();
        if (inputs.isEmpty()) return AgentReply.refused("Give the inputs to judge. Nothing was written.");
        Map<String, Map<String, Verdicts.Read>> judged = new LinkedHashMap<>();
        // A group's part is judged once, on the group, for every screen showing it.
        Map<PartKey.OfGroup, Verdicts.Read> parts = new LinkedHashMap<>();
        for (Judged one : inputs) {
            String named = has(one.screen()) ? one.screen() : set.screen();
            Optional<String> screen = has(named) ? map.named(named) : Optional.empty();
            if (screen.isEmpty()) {
                return AgentReply.refused("No screen " + (has(named) ? named.strip() : "named") + " in the bot's Screens"
                        + ". Nothing was written.");
            }
            String unnamed = unnamed(one);
            if (unnamed != null) return AgentReply.refused(unnamed);
            ScreenShape on = map.screens().get(screen.get());
            Optional<PartKey> part = field(on, one).<PartKey>map(PartKey::own).or(() -> groupPart(on, one));
            if (part.isEmpty()) return AgentReply.refused(noInput(rules, screen.get(), one));
            Verdicts.Read verdict = Verdicts.read(services, one.verdict());
            if (verdict.refused() != null) {
                return AgentReply.refused(part.get() + " of " + map.shown(screen.get()) + ": " + verdict.refused()
                        + " Nothing was written.");
            }
            if (part.get() instanceof PartKey.OfGroup of) {
                Verdicts.Read before = parts.putIfAbsent(of, verdict);
                if (before != null && !before.verdict().equals(verdict.verdict())) {
                    return AgentReply.refused(of + " is judged twice, differently. Nothing was written.");
                }
            } else {
                judged.computeIfAbsent(screen.get(), s -> new LinkedHashMap<>()).put(part.get().field(), verdict);
            }
        }
        // Each judged field's own calls rewritten, a spent fact by the bot's method reference.
        Map<String, Function<ScreenFields, Optional<String>>> changes = new LinkedHashMap<>();
        judged.forEach((screen, fields) -> changes.put(screen, written -> {
            for (Map.Entry<String, Verdicts.Read> f : fields.entrySet()) {
                Optional<String> refused = ScreenEdits.inputOf(screen, f.getKey(), Input.class, f.getValue()::write)
                        .apply(written);
                if (refused.isPresent()) return refused;
            }
            return Optional.empty();
        }));
        // Every write checked before any is sent: a refusal on this side would leave the others made.
        PluginValues values = services.pluginValues();
        Optional<String> byHand = values == null ? Optional.empty() : Stream.concat(
                judged.keySet().stream().filter(c -> ScreenMapRead.setup(values, c).isEmpty()).map(map::shown),
                parts.keySet().stream().filter(k -> !GroupEdits.writable(values, k)).map(PartKey::toString))
                .reduce((a, b) -> a + ", " + b);
        if (byHand.isPresent()) {
            return AgentReply.refused(byHand.get() + " written by hand: judge those in the Java. Nothing was written.");
        }
        Map<PartKey.OfGroup, UnaryOperator<Expr<Input>>> partWrites = new LinkedHashMap<>();
        parts.forEach((key, read) -> partWrites.put(key, read::write));
        Optional<String> failed = ScreenBook.editAll(services, "Set verdicts", changes,
                () -> GroupEdits.writeParts(values, partWrites));
        if (failed.isPresent()) return AgentReply.refused(ScreenEdits.NOT_WRITTEN + failed.get());
        int count = judged.values().stream().mapToInt(Map::size).sum() + parts.size();
        int left = ScreenMapRead.rules(services).untagged().size();
        return AgentReply.text("Judged " + count + (count == 1 ? " input" : " inputs") + "; "
                + (left == 0 ? "every input has its verdict." : left + " still " + (left == 1 ? "has" : "have")
                + " none (read_map lists them)."));
    }

    /** {@code spot}'s grid: none for one spot, a step of none along a side of one cell. */
    private static Grid grid(AddSpot spot) {
        int rows = spot.rows() == null ? 1 : spot.rows();
        int columns = spot.columns() == null ? 1 : spot.columns();
        if (rows <= 1 && columns <= 1) return null;
        return Grid.of(rows, columns, spot.stepAcross() == null ? 0 : spot.stepAcross(),
                spot.stepDown() == null ? 0 : spot.stepDown());
    }

    /**
     * {@code screen}'s strip or tree of {@code group}'s members, each one of its buttons' pictures, as the screen
     * holds them (with the place each was cut at); a strip by none takes the strips holding them off (a tree goes by
     * remove_input on its field).
     * Said in a sentence, beginning {@link ScreenEdits#NOT_WRITTEN} when nothing was. On the FX thread.
     */
    static String grouped(AgentContext context, String screen, ScreenShape on, Group group) {
        List<String> names = group.members() == null ? List.of()
                : group.members().stream().filter(MapEdits::has).map(String::strip).toList();
        if (names.isEmpty()) return ScreenEdits.NOT_WRITTEN + "name the pictures of the buttons in it (members).";
        List<ImageTemplate> members = new ArrayList<>();
        Map<String, Input> inputs = own(on, Input.class);
        for (String name : names) {
            Optional<ImageTemplate> member = inputs.values().stream()
                    .flatMap(i -> i instanceof Button b && b.picture() != null ? Stream.of(b.picture()) : Stream.empty())
                    .filter(p -> p.id().equalsIgnoreCase(name)).findFirst();
            if (member.isEmpty()) {
                return ScreenEdits.NOT_WRITTEN + name + " is no button of " + on.shown() + ": cut it there with "
                        + "crop_pictures first.";
            }
            members.add(member.get());
        }
        int notches = group.notches() == null ? 0 : group.notches();
        GroupScroll scroll = group.by() != null ? group.by() : notches != 0 ? GroupScroll.WHEEL
                : GroupScroll.NONE;
        if (scroll == GroupScroll.WHEEL && notches == 0) {
            return ScreenEdits.NOT_WRITTEN + "a wheel scroll turns by some notches: give notches.";
        }
        boolean tree = group.kind() == GroupKind.TREE;
        if (scroll == GroupScroll.DRAG && !tree) {
            return ScreenEdits.NOT_WRITTEN + "a strip scrolls by the wheel here; one dragged is tried by its members.";
        }
        if (scroll == GroupScroll.NONE) {
            // Nothing scrolls: the strip is off, or the tree fits on the screen.
            return tree ? ScreenEdits.setTree(context.services(), screen, null,
                    Tree.of(members.stream().map(Node::of).toList()))
                    : ScreenEdits.setStrip(context.services(), screen, null, Strip.of(Scroll.wheel(0), members));
        }
        // A group that scrolls is an area holding its members (2026-11-28): survey_area then places each.
        return ScreenEdits.setHeld(context.services(), screen, null, held(tree, scroll, notches, members));
    }

    /**
     * The area a group that scrolls is, over the whole frame until a survey finds its box: a strip down the wheel, a
     * tree both ways, dragged or by the wheel; holding {@code members}.
     */
    static Scrolling held(boolean tree, GroupScroll scroll, int notches, List<ImageTemplate> members) {
        Scroll by = scroll == GroupScroll.DRAG ? Scroll.drag(Order.NORTH, 300, Duration.ofMillis(400))
                : Scroll.wheel(notches);
        Scrolling area = Scrolling.of(Area.ofFrame(0, 0, 1, 1), by).members(members);
        return tree ? area.axes(Axes.BOTH) : area;
    }

    /**
     * add_marker, remove_marker and remove_text. An absent picture the game shows on the screen now is refused: it would not tell
     * the screen apart, it would hide it. It is kept when another screen it marks shows too: then the game shows that
     * one, and the picture is what tells the two apart.
     */
    private static AgentReply marker(Edit edit, AgentContext context) {
        StudioServices services = context.services();
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
        Optional<String> found = ScreenBook.find(graph, edit.screen());
        if (found.isEmpty()) {
            return AgentReply.refused("No screen " + edit.screen() + " in the bot's Screens. Nothing was written.");
        }
        String screen = found.get();
        if (edit instanceof RemoveMarker remove) return said(ScreenEdits.removeMarker(services, screen, remove.picture()));
        if (edit instanceof RemoveText remove) return said(ScreenEdits.removeText(services, screen, remove.text()));
        AddMarker add = (AddMarker) edit;
        if (has(add.element())) {
            if (has(add.picture())) return AgentReply.refused("Give a picture or an element, not both.");
            String name = elementName(add.element());
            Map<String, Element> saved = FxCall.call(() -> ElementSaves.elements(services.pluginValues()));
            Element element = saved.get(name);
            if (element == null) {
                String near = Frames.nearest(name, saved.keySet());
                return AgentReply.refused("The bot has no Elements." + name + (near.isEmpty() ? "" : " (did you mean "
                        + near + "?)") + ": save_element saves one from the app's tree. Nothing was written.");
            }
            Optional<String> data = dataClash(context, graph.screens().get(screen), element);
            if (data.isPresent()) return AgentReply.refused(ShapeSaves.dataRefusal(data.get()));
            return said(ScreenEdits.addElementMarker(services, screen, name, element,
                    Boolean.TRUE.equals(add.absent())));
        }
        String picture = has(add.picture()) ? add.picture().strip() : "";
        if (!ActTools.exists(context, picture)) return AgentReply.refused(Frames.noPicture(picture, context));
        boolean absent = Boolean.TRUE.equals(add.absent());
        // Shown here, it hides the screen, unless it is what tells it from another screen the game shows now.
        if (absent && !ScreenFit.shownOn(context, screen, List.of(picture)).isEmpty()
                && ScreenFit.twinShown(context, screen, picture).isEmpty()) {
            return AgentReply.refused(picture + " shows on " + graph.shown(screen) + " now, so it is no picture "
                    + graph.shown(screen) + " never shows, and no other screen it marks shows. Nothing was written.");
        }
        return said(ScreenEdits.addMarker(services, screen, FxCall.call(() -> ScreenBook.picture(services, picture)),
                absent));
    }

    /**
     * The words of {@code element} that {@code screen}'s shaped readouts read as the user's on the app's tree now;
     * empty when it reads no shape, or no tree shows.
     */
    static Optional<String> dataClash(AgentContext context, MapScreen screen, Element element) {
        if (screen == null || element == null || screen.readouts().values().stream().noneMatch(Readout::isShaped)) {
            return Optional.empty();
        }
        return ScreenDesk.readable(context).flatMap(ReadableSource::tree)
                .flatMap(tree -> ShapeSaves.clash(element, ShapeSaves.dataWords(screen, tree)));
    }

    /** An element's constant name as typed, {@code Elements.WIFI} or {@code WIFI}. */
    static String elementName(String typed) {
        String name = typed.strip();
        return name.startsWith("Elements.") ? name.substring("Elements.".length()).strip() : name;
    }

    /**
     * add_way with no input: {@code screen} follows {@code after} by itself, a way in added unless it has it, then
     * {@code way.seconds()} as how long {@code after} gives it.
     */
    private static AgentReply onItsOwn(AddWay way, MapRules rules, String screen, String after,
                                       StudioServices services) {
        boolean follows = rules.map().screens().get(screen).ways().stream()
                .anyMatch(w -> w.onItsOwn() && rules.onScreen(w).filter(after::equals).isPresent());
        List<String> said = new ArrayList<>();
        if (!follows) {
            String added = ScreenEdits.addWayOnItsOwn(services, screen, after);
            if (added.startsWith(ScreenEdits.NOT_WRITTEN)) return said(added);
            said.add(added);
        }
        String loads = ScreenEdits.setLoads(services, after, way.seconds());
        if (loads.startsWith(ScreenEdits.NOT_WRITTEN)) return said(loads);
        said.add(loads);
        return said(String.join(" ", said));
    }

    /** {@code then} on the field of {@code on} that {@code named} names; refused when it names none. */
    private static AgentReply onInput(OfInput named, MapRules rules, String screen, ScreenShape on,
                                      Function<String, AgentReply> then) {
        String unnamed = unnamed(named);
        if (unnamed != null) return AgentReply.refused(unnamed);
        return field(on, named).map(then).orElseGet(() -> AgentReply.refused(noInput(rules, screen, named)));
    }

    /**
     * The field of {@code on} that {@code named} names: by its picture or key, else by the field itself; a picture
     * wins, so a call by picture reads as it always did. Each of its own inputs read as written, alone.
     */
    static Optional<String> field(ScreenShape on, OfInput named) {
        return own(on, Input.class).entrySet().stream().filter(e -> named(e.getValue(), named))
                .map(Map.Entry::getKey).findFirst()
                .or(() -> Optional.ofNullable(asField(named)).filter(f -> on.holds(f, Input.class)));
    }

    /**
     * {@code on}'s own fields of {@code kind}, each evaluated alone from its Java, in order: one that will not read is
     * left out, as a field the map does not hold.
     */
    private static <T> Map<String, T> own(ScreenShape on, Class<T> kind) {
        Map<String, T> found = new LinkedHashMap<>();
        on.own().forEach((field, part) -> {
            if (part.is(kind)) SdkExprs.value(part.as(kind)).ifPresent(value -> found.put(field, value));
        });
        return found;
    }

    /** {@code constant}'s part {@code key} as an input, evaluated alone from its Java; empty for none. */
    private static Optional<Input> input(MapRules rules, String constant, PartKey key) {
        return rules.part(constant, key).filter(part -> part.is(Input.class))
                .flatMap(part -> SdkExprs.value(part.as(Input.class)));
    }

    /** The field {@code named} may name by its picture ({@code beerBuy}); null when it names a key or a scroll. */
    private static String asField(OfInput named) {
        return has(named.picture()) && !has(named.key()) && named.scroll() == null ? named.picture().strip() : null;
    }

    /**
     * set_input: the result, never or lock given (one of them, each replacing the others), whether it only tells, the
     * coming and going.
     */
    private static AgentReply setInput(AgentContext context, String screen, ScreenShape on, String field,
                                       SetInput edit) {
        long settles = Stream.of(edit.did(), edit.never(), edit.locked()).filter(v -> v != null).count();
        if (settles > 1) {
            return AgentReply.refused("Give one of did, never and locked: each replaces the others. Nothing was "
                    + "written.");
        }
        boolean typed = edit.types() != null || edit.typesParameter() != null || edit.secret() != null
                || edit.submits() != null || edit.clears() != null;
        boolean drags = edit.dragOnto() != null || edit.dragInto() != null || edit.dragMs() != null
                || edit.dragBox() != null;
        boolean others = settles > 0 || edit.info() != null || edit.sometimes() != null || edit.repeated() != null
                || edit.gesture() != null || edit.holdMs() != null || typed || drags || edit.unlike() != null;
        if (edit.side() != null || edit.anchor() != null || edit.other() != null) {
            if (others) return AgentReply.refused("Give side, anchor and other on their own. Nothing was written.");
            // Only side unknown, alone, clears a place: an anchor with no side, or a side misspelt, writes nothing.
            boolean clears = edit.side() == Place.Side.UNKNOWN && !has(edit.anchor()) && !has(edit.other());
            if (!clears && (edit.side() == null || edit.side() == Place.Side.UNKNOWN)) {
                return AgentReply.refused("Give side (above, below, left_of, right_of, nearest, between) with anchor, "
                        + "or side unknown alone for anywhere. Nothing was written.");
            }
            return said(ScreenEdits.setPlace(context.services(), screen, field, edit.side(), edit.anchor(),
                    edit.other(), null, null));
        }
        if (!others) {
            return AgentReply.refused("Say what to set: did, info, never, locked, sometimes, repeated, gesture, "
                    + "holdMs, types, typesParameter, secret, submits, clears, dragOnto, dragInto, dragMs, unlike or "
                    + "side. Nothing was written.");
        }
        Input in = own(on, Input.class).get(field);
        if (in == null) {
            return AgentReply.refused(field + " is written in a way the map does not read: change it in the Java. "
                    + "Nothing was written.");
        }
        if (edit.repeated() != null && !(in instanceof Button)) {
            return AgentReply.refused(field + " is no button: only a button has copies. Nothing was written.");
        }
        if (edit.unlike() != null && !(in instanceof Button)) {
            return AgentReply.refused(field + " is no button: only a button is told from its look-alikes. Nothing "
                    + "was written.");
        }
        // A text field keeps no look-alikes: made one, the button would lose them unsaid.
        boolean unliked = edit.unlike() != null ? !edit.unlike().isEmpty()
                : in instanceof Button b && !b.unlike().isEmpty();
        if (typed && unliked) {
            return AgentReply.refused("A text field is never told from look-alikes: clear unlike ([]) before it "
                    + "types. Nothing was written.");
        }
        List<ImageTemplate> unlike = new ArrayList<>();
        for (String id : edit.unlike() == null ? List.<String>of() : edit.unlike()) {
            String picture = id == null ? "" : id.strip();
            if (!ActTools.exists(context, picture)) return AgentReply.refused(Frames.noPicture(picture, context));
            unlike.add(ScreenBook.picture(context.services(), picture));
        }
        boolean gestured = edit.gesture() != null || edit.holdMs() != null;
        if (gestured && !(in instanceof Button || in instanceof Hotkey && edit.gesture() == null)) {
            return AgentReply.refused(field + " is no button" + (edit.gesture() == null ? " or hotkey" : "")
                    + ": only a button has a gesture, and a hotkey a hold. Nothing was written.");
        }
        if (edit.gesture() == Gesture.UNKNOWN || edit.holdMs() != null
                && (edit.holdMs() < 0 || edit.holdMs() > ScreenEdits.LONGEST_HOLD.toMillis())) {
            return AgentReply.refused("No such gesture, or a hold outside 0 to "
                    + ScreenEdits.LONGEST_HOLD.toMillis() + " ms. Nothing was written.");
        }
        if (edit.holdMs() != null && edit.gesture() != null && edit.gesture() != Gesture.HOLD) {
            return AgentReply.refused("holdMs goes with gesture hold, or alone. Nothing was written.");
        }
        if (typed && Input.buttonOf(in) == null) {
            return AgentReply.refused(field + " is no button: only a button is a text field. Nothing was written.");
        }
        // Enter and Ctrl+A belong to a field: a plain button made one by them would close every way through it.
        // A blank typesParameter is none given.
        String parameter = has(edit.typesParameter()) ? edit.typesParameter().strip() : null;
        if (edit.types() != null && parameter != null) {
            return AgentReply.refused("A field types one thing: give types or typesParameter, not both. Nothing was "
                    + "written.");
        }
        if (parameter != null && !ScreenTypes.isMethod(parameter)) {
            return AgentReply.refused("typesParameter is a parameter's method reference, Login::email, not \""
                    + parameter + "\". Nothing was written.");
        }
        Params.Of<?, ?> typesOf = parameter == null ? null
                : SdkExprs.referred(context.services(), Params.Of.class, parameter).orElse(null);
        Expr<Params.Of> typesNamed = parameter == null ? null
                : SdkExprs.reference(context.services(), Params.Of.class, parameter).orElse(null);
        if (parameter != null && (typesOf == null || typesNamed == null)) {
            return AgentReply.refused("The bot has no parameter " + parameter + ": add it first. Nothing was written.");
        }
        boolean typesParameter = parameter != null
                || edit.types() == null && Input.buttonOf(in) instanceof Button b && b.typedParameter() != null;
        if (Boolean.TRUE.equals(edit.secret()) && !typesParameter) {
            return AgentReply.refused("secret goes with typesParameter: a Secret is a parameter's, never a text. "
                    + "Nothing was written.");
        }
        if (edit.types() == null && parameter == null && typed && !(Input.buttonOf(in) instanceof Button b && b.isField())) {
            return AgentReply.refused(field + " is no text field yet: give types (blank: the body's text) or "
                    + "typesParameter, with submits or clears. Nothing was written.");
        }
        if (edit.types() != null && edit.types().length() > ScreenEdits.LONGEST_TEXT) {
            return AgentReply.refused("A field types at most " + ScreenEdits.LONGEST_TEXT + " characters. Nothing was"
                    + " written.");
        }
        // Measured once: a match on the frame is the cost, and the check and the write must see one area.
        Optional<Area> drop = has(edit.dragInto()) ? dropArea(context.services(), edit) : Optional.empty();
        Optional<AgentReply> dragRefused = drags ? dragRefused(context, field, in, edit, gestured || typed, drop)
                : Optional.empty();
        if (dragRefused.isPresent()) return dragRefused.get();
        if (in instanceof Custom && edit.did() == Result.UNTRIED) {
            return AgentReply.refused(field + " is the bot's own code, never Discovery's to try. Nothing was written.");
        }
        StudioServices services = context.services();
        String lock = edit.locked() == null ? null : edit.locked().strip();
        if (lock != null && !lock.isEmpty() && !ActTools.exists(context, lock)) {
            return AgentReply.refused(Frames.noPicture(lock, context));
        }
        if (edit.unlike() != null && !unlike.isEmpty()) {
            try {
                ((Button) in).unlike(unlike);
            } catch (IllegalArgumentException e) {
                return AgentReply.refused(e.getMessage() + ". Nothing was written.");
            }
        }
        Duration hold = edit.holdMs() == null ? null : Duration.ofMillis(edit.holdMs());
        Typing typing = typed && Input.buttonOf(in) instanceof Button b ? typing(b, edit, typesOf) : null;
        // Each part said rewritten in the calls that say it, as the bot wrote the input otherwise.
        UnaryOperator<Expr<Input>> change = x -> {
            Expr<Input> now = x;
            if (edit.did() != null) {
                now = switch (edit.did()) {
                    case TRIED -> InputExprs.tried(now);
                    case LEAVES -> InputExprs.leaving(now);
                    case UNTRIED -> InputExprs.untried(now);
                };
            }
            if (edit.never() != null) {
                now = edit.never().isBlank() ? InputExprs.untried(now) : InputExprs.never(now, edit.never().strip());
            }
            if (lock != null) {
                now = lock.isEmpty() ? InputExprs.untried(now)
                        : InputExprs.locked(now, SdkExprs.picture(services, lock));
            }
            if (edit.info() != null) now = InputExprs.info(now, edit.info());
            if (edit.sometimes() != null) now = InputExprs.sometimes(now, edit.sometimes());
            if (edit.repeated() != null) {
                Expr<Button> button = now.as(Button.class);
                now = (edit.repeated() ? button.ensure(Button::repeated) : button.remove(Button::repeated))
                        .as(Input.class);
            }
            if (edit.unlike() != null) {
                now = now.as(Button.class).setOrRemove(Button::unlike, unlike.isEmpty() ? null
                        : Expr.list(unlike.stream().map(p -> SdkExprs.picture(services, p.id())).toList()))
                        .as(Input.class);
            }
            if (gestured && in instanceof Button) {
                now = InputExprs.gestured(now, edit.gesture() == null ? Gesture.HOLD : edit.gesture(), hold);
            }
            if (hold != null && in instanceof Hotkey h) {
                Combo held = h.combo().held(hold);
                now = now.as(Hotkey.class).rewritten(k -> k.combo(held), k -> k.made(Hotkey::of, Expr.of(held)))
                        .as(Input.class);
            }
            if (drags) now = dragged(services, now, edit, drop);
            if (typing != null) {
                now = InputExprs.typing(now, typing, typing.text() == null ? null
                        : SdkExprs.text(services, typing.text()), typesNamed);
            }
            return now;
        };
        return said(typed ? ScreenEdits.editTyped(services, screen, field, change, typing)
                : ScreenEdits.editInput(services, screen, field, change));
    }

    /**
     * What set_input's field types: a parameter given replaces what it typed; a field typing one keeps it unless a
     * text is given in its place.
     */
    private static Typing typing(Button b, SetInput edit, Params.Of<?, ?> parameter) {
        boolean submits = edit.submits() == null ? b.isSubmitting() : edit.submits();
        boolean clears = edit.clears() == null ? b.isClearing() : edit.clears();
        if (parameter != null) {
            return new Typing(null, parameter, Boolean.TRUE.equals(edit.secret()), submits, clears);
        }
        if (edit.types() == null && b.typedParameter() != null) {
            boolean secret = edit.secret() == null ? b.isSecret() : edit.secret();
            return new Typing(null, b.typedParameter(), secret, submits, clears);
        }
        return new Typing(edit.types() == null ? b.types() : edit.types().isBlank() ? null : Words.of(edit.types()),
                submits, clears);
    }

    /**
     * Why set_input's drag may not be written on {@code in}: no button, a gesture or a text with it (a drag is its own
     * press), both drops, a drop the bot lacks, a time out of bounds, or a time alone on a button not dragged.
     */
    private static Optional<AgentReply> dragRefused(AgentContext context, String field, Input in, SetInput edit,
                                                    boolean pressedElse, Optional<Area> drop) {
        if (!(in instanceof Button b)) {
            return Optional.of(AgentReply.refused(field + " is no button: only a button is dragged. Nothing was "
                    + "written."));
        }
        if (pressedElse) {
            return Optional.of(AgentReply.refused("A drag is its own press: give dragOnto, dragInto or dragMs without "
                    + "gesture, holdMs or types. Nothing was written."));
        }
        if (has(edit.dragOnto()) && has(edit.dragInto())) {
            return Optional.of(AgentReply.refused("Give dragOnto or dragInto, not both. Nothing was written."));
        }
        if (edit.dragMs() != null && (edit.dragMs() <= 0 || edit.dragMs() > ScreenEdits.LONGEST_HOLD.toMillis())) {
            return Optional.of(AgentReply.refused("A drag takes 1 to " + ScreenEdits.LONGEST_HOLD.toMillis()
                    + " ms. Nothing was written."));
        }
        boolean dropped = has(edit.dragOnto()) || has(edit.dragInto());
        if (edit.dragMs() != null && !dropped && (edit.dragOnto() != null || edit.dragInto() != null)) {
            return Optional.of(AgentReply.refused("A blank drop presses it again: give dragMs with a drop, or not at "
                    + "all. Nothing was written."));
        }
        if (edit.dragOnto() == null && edit.dragInto() == null && !b.isDrag()) {
            return Optional.of(AgentReply.refused(field + " is no drag yet: give dragOnto or dragInto with dragMs. "
                    + "Nothing was written."));
        }
        if (has(edit.dragOnto()) && !ActTools.exists(context, edit.dragOnto().strip())) {
            return Optional.of(AgentReply.refused(Frames.noPicture(edit.dragOnto().strip(), context)));
        }
        if (edit.dragBox() != null && !has(edit.dragInto())) {
            return Optional.of(AgentReply.refused("dragBox is dragInto's drop area: give dragInto, the picture beside "
                    + "it, too. Nothing was written."));
        }
        if (has(edit.dragInto()) && drop.isEmpty()) {
            String why = edit.dragBox() == null ? ScreenEdits.NOT_WRITTEN + "give dragBox, the drop area on your last "
                    + "screenshot, with dragInto, the picture beside it." : Frames.shown().isEmpty()
                    ? ScreenEdits.NOT_WRITTEN + "take a screenshot first: dragBox is a box of it."
                    : ScreenEdits.noArea(edit.dragInto());
            return Optional.of(AgentReply.refused(why));
        }
        return Optional.empty();
    }

    /** set_input's drop area: {@code dragBox} of the last screenshot, measured from the picture {@code dragInto}. */
    private static Optional<Area> dropArea(StudioServices services, SetInput edit) {
        if (edit.dragBox() == null || Frames.shown().isEmpty()) return Optional.empty();
        return ScreenEdits.areaBeside(services, edit.dragInto(), edit.dragBox().rect(), Frames.shown().get());
    }

    /**
     * {@code write} given the area {@code box} of the last screenshot makes beside the picture {@code anchor}, as
     * add_text and add_readout write it; why not when there is no screenshot, no box, or the anchor is not on it.
     */
    private static String beside(StudioServices services, String anchor, AreaBox box, Function<Area, String> write) {
        if (box == null) return ScreenEdits.NOT_WRITTEN + "give box, the area on your last screenshot.";
        Optional<BufferedImage> frame = Frames.shown();
        if (frame.isEmpty()) return ScreenEdits.NOT_WRITTEN + "take a screenshot first: box is a box of it.";
        return ScreenEdits.areaBeside(services, anchor, box.rect(), frame.get()).map(write)
                .orElseGet(() -> ScreenEdits.noArea(anchor));
    }

    /** {@code button} dragged as set_input says, checked by {@link #dragRefused}: a blank drop presses it again. */
    private static Expr<Input> dragged(StudioServices services, Expr<Input> button, SetInput edit,
                                       Optional<Area> drop) {
        Duration time = edit.dragMs() == null ? null : Duration.ofMillis(edit.dragMs());
        if (has(edit.dragOnto())) {
            String onto = edit.dragOnto().strip();
            return InputExprs.dragged(button, ScreenBook.picture(services, onto), SdkExprs.picture(services, onto),
                    null, time);
        }
        if (has(edit.dragInto())) return InputExprs.dragged(button, null, null, drop.orElseThrow(), time);
        if (edit.dragOnto() != null || edit.dragInto() != null) return InputExprs.undragged(button);
        // A time alone on a drag: dragRefused let it through only when the button drags already.
        return time == null ? button
                : InputExprs.BUTTONS.set(button.as(Button.class), InputExprs.DRAG_TIME, Expr.of(time)).as(Input.class);
    }

    /**
     * remove_way ({@code given} null) and way_when: {@code screen}'s way in from {@code typedFrom} by the input
     * named, as the map holds it.
     */
    private static AgentReply way(OfInput named, String typedFrom, ScreenEdits.Given given, MapRules rules,
                                  String screen, StudioServices services) {
        if (given != null && given.refused() != null) return AgentReply.refused(given.refused() + " Nothing was written.");
        Optional<String> from = rules.map().named(typedFrom);
        if (from.isEmpty()) {
            return AgentReply.refused((has(typedFrom) ? "No screen " + typedFrom.strip() + " in the bot's "
                    + "Screens" : "Give from, the screen the way in leaves") + ". Nothing was written.");
        }
        List<WayIn> ways = rules.map().screens().get(screen).ways();
        // A way on its own is named by its screen alone.
        if (given == null && !has(named.picture()) && !has(named.key()) && ways.stream()
                .anyMatch(w -> w.onItsOwn() && rules.onScreen(w).filter(from.get()::equals).isPresent())) {
            return said(ScreenEdits.removeWay(services, screen, from.get(), null));
        }
        String unnamed = unnamed(named);
        if (unnamed != null) return AgentReply.refused(unnamed);
        Optional<String> via = via(named, ways, rules, from.get());
        if (via.isEmpty()) return noSuchWay(ways, rules.map(), screen);
        return said(given == null ? ScreenEdits.removeWay(services, screen, from.get(), via.get())
                : ScreenEdits.setWayWhen(services, screen, from.get(), via.get(), given));
    }

    /** The field of {@code from}'s input {@code named} that one of {@code ways} goes through. */
    private static Optional<String> via(OfInput named, List<WayIn> ways, MapRules rules, String from) {
        List<String> leaving = ways.stream().flatMap(w -> w.via().stream()).map(at -> rules.keyOn(from, at))
                .flatMap(Optional::stream).filter(PartKey.Own.class::isInstance).map(PartKey::field).toList();
        return leaving.stream().filter(f -> input(rules, from, PartKey.own(f)).filter(i -> named(i, named))
                        .isPresent()).findFirst()
                .or(() -> leaving.stream().filter(f -> f.equals(asField(named))).findFirst());
    }

    private static AgentReply noSuchWay(List<WayIn> ways, MapShape map, String screen) {
        List<String> each = ways.stream().flatMap(w -> w.via().stream())
                .map(at -> "from " + at.screen().map(map::shown).or(() -> at.part().group()).orElse("?") + " by "
                        + at.part().field()).toList();
        return AgentReply.refused(map.shown(screen) + " has no such way in" + (each.isEmpty() ? ""
                : "; its ways in: " + String.join(", ", each)) + ". Nothing was written.");
    }

    /**
     * way_pick: {@code screen}'s way in through {@code from}'s repeated button made to press the row whose
     * {@code component} holds the run parameter's value, {@code Pick.where(Shapes.RecentApp::name, Choices::app)}
     * (2026-11-27); the parameter, the bot's own or a part of the account a run is dealt, found by the host, refused
     * when the bot lacks it.
     */
    private static AgentReply wayPick(WayPick edit, MapRules rules, String screen, StudioServices services) {
        MapShape map = rules.map();
        Optional<String> from = map.named(edit.from());
        if (from.isEmpty()) {
            return AgentReply.refused((has(edit.from()) ? "No screen " + edit.from().strip() + " in the bot's "
                    + "Screens" : "Give from, the screen the way in leaves") + ". Nothing was written.");
        }
        String unnamed = unnamed(edit);
        if (unnamed != null) return AgentReply.refused(unnamed);
        List<WayIn> ways = map.screens().get(screen).ways();
        Optional<String> via = via(edit, ways, rules, from.get());
        if (via.isEmpty()) return noSuchWay(ways, map, screen);
        if (!has(edit.component()) || !ScreenTypes.isMethod(edit.component())) {
            return AgentReply.refused("component is a shape's accessor, RecentApp::name. Nothing was written.");
        }
        if (!has(edit.parameter()) || !ScreenTypes.isMethod(edit.parameter())) {
            return AgentReply.refused("parameter is a run parameter's method reference, Choices::app. Nothing was "
                    + "written.");
        }
        String written = edit.component().strip();
        // By shape and component, however the map writes the accessor; a field with fields of its own reads no text.
        Optional<ShapeField.Accessor> accessor = SdkExprs.referred(services, ShapeField.Accessor.class, written);
        if (accessor.isEmpty()) {
            return AgentReply.refused("The bot has no row field " + written + " (Shapes.Account::email). Nothing was"
                    + " written.");
        }
        RowShapes.Component compared = RowShapes.named(written);
        Input pressed = input(rules, from.get(), PartKey.own(via.get())).orElse(null);
        // A row is found by the element its shaped readout reads rows of, or, without the tree, by the picture each
        // of whose copies it reads as a row (Readout.each, 2026-12-01).
        boolean byPicture = pressed instanceof Button b && !b.isElement() && b.picture() != null && b.repeats();
        if (!(pressed instanceof Button button) || !button.isElement() && !byPicture) {
            return AgentReply.refused(via.get() + " is no row button: a row is pressed by the element, or the repeated"
                    + " picture, its shaped readout reads rows of. Nothing was written.");
        }
        ScreenShape on = map.screens().get(from.get());
        boolean read = own(on, Readout.class).entrySet().stream().anyMatch(row -> {
            Readout r = row.getValue();
            return r.isShaped() && (button.isElement() ? button.element().equals(r.element())
                    : r.picture() != null && r.picture().id().equals(button.picture().id()))
                    && ShapeFields.reads(on.own().get(row.getKey()).as(Readout.class), compared);
        });
        if (!read) {
            return AgentReply.refused(map.shown(from.get()) + " reads no rows of " + via.get() + " with " + written
                    + ": save the list as a shape first (save_element shape, or add_readout shape for a picture's"
                    + " copies). Nothing was written.");
        }
        // The parameter whose value picks the row, found by the host as typed: the bot's own, or a part of the account
        // a run is dealt (Account::login), read in the run as it is.
        Optional<Params.Of> picked = SdkExprs.referred(services, Params.Of.class, edit.parameter());
        if (picked.isEmpty()) {
            return AgentReply.refused("The bot has no parameter " + edit.parameter() + ": add it first, one that changes"
                    + " during a run (Login::email). Nothing was written.");
        }
        return said(ScreenEdits.setWayPick(services, screen, from.get(), via.get(),
                new Pick(Pick.Mode.WHERE, 0, Order.NORTH, null, 0, null, accessor.get(), picked.get())));
    }

    /** add_way: {@code screen} reached from {@code from} by the input of {@code from} named. */
    private static AgentReply addWay(AddWay edit, MapRules rules, String screen, AgentContext context) {
        StudioServices services = context.services();
        Optional<String> from = rules.map().named(edit.from());
        if (from.isEmpty()) {
            return AgentReply.refused((has(edit.from()) ? "No screen " + edit.from().strip() + " in the bot's "
                    + "Screens" : "Give from, the screen the input is on") + ". Nothing was written.");
        }
        // No input, its seconds given: the screen shows by itself after from, a loading screen or a transition. With
        // no seconds either, it is an input left out, refused below.
        boolean input = has(edit.picture()) || has(edit.key()) || edit.scroll() != null;
        if (!input && edit.seconds() != null) return onItsOwn(edit, rules, screen, from.get(), services);
        ScreenShape on = rules.map().screens().get(from.get());
        String unnamed = unnamed(edit);
        if (unnamed != null) return AgentReply.refused(unnamed);
        // The screen's own input first, else a part of one of its groups: the way then goes through the group's.
        Optional<PartKey> part = field(on, edit).<PartKey>map(PartKey::own).or(() -> groupPart(on, edit));
        if (part.isEmpty()) return AgentReply.refused(noInput(rules, from.get(), edit));
        // Matched against the app's tree now, over the evaluated screen: with the live checks (2b-vi).
        Optional<Element> element = input(rules, from.get(), part.get())
                .flatMap(in -> in instanceof Button button ? Optional.ofNullable(button.element()) : Optional.empty());
        // The evaluated screen, for the live tree's check only; a screen that will not evaluate is not checked.
        Optional<MapScreen> evaluated = element.flatMap(e -> evaluated(services, from.get()));
        Optional<String> data = evaluated.flatMap(at -> dataClash(context, at, element.get()));
        if (data.isPresent()) return AgentReply.refused(ShapeSaves.dataRefusal(data.get()));
        // Seconds with an input: how long the screen the press lands on may take to draw (black for over a minute
        // after Sword x Staff's Consent on a first boot drawn by the graphics card, 2026-12-07); a way the map has
        // already only gets its time.
        boolean has = rules.opens(from.get(), part.get()).filter(screen::equals).isPresent();
        if (edit.seconds() != null && has) return said(ScreenEdits.setLoads(services, from.get(), edit.seconds()));
        String added = ScreenEdits.addWay(context.services(), screen, from.get(), part.get());
        if (edit.seconds() == null || added.startsWith(ScreenEdits.NOT_WRITTEN)) return said(added);
        return said(added + " " + ScreenEdits.setLoads(services, from.get(), edit.seconds()));
    }

    /** {@code constant} evaluated with the whole map; empty when the map or the screen will not evaluate. */
    private static Optional<MapScreen> evaluated(StudioServices services, String constant) {
        try {
            return Optional.ofNullable(ScreenBook.read(services).screens().get(constant));
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    /** The part of one of {@code on}'s groups that {@code named} names, by its picture or key, else by its field. */
    private static Optional<PartKey> groupPart(ScreenShape on, OfInput named) {
        // Each group part read as written, alone: one that will not read is named by its field only.
        List<PartKey> keys = on.parts().entrySet().stream()
                .filter(e -> e.getKey() instanceof PartKey.OfGroup && e.getValue().is(Input.class))
                .map(Map.Entry::getKey).toList();
        return keys.stream().filter(k -> SdkExprs.value(on.parts().get(k).as(Input.class))
                        .filter(i -> named(i, named)).isPresent()).findFirst()
                .or(() -> keys.stream().filter(k -> k.field().equals(asField(named))).findFirst());
    }

    /** new_screen: a screen under {@code parent}, opened by the input named, put on {@code parent} when it lacks it. */
    private static AgentReply newScreen(NewScreen edit, MapRules rules, String parent, AgentContext context) {
        // No input at all: it shows by itself after parent (a page after an approval on the user's phone).
        if (!has(edit.picture()) && !has(edit.key()) && edit.scroll() == null) {
            return said(ScreenEdits.newScreenAfter(context.services(), parent, edit.name()));
        }
        String unnamed = unnamed(edit);
        if (unnamed != null) return AgentReply.refused(unnamed);
        Optional<String> held = field(rules.map().screens().get(parent), edit);
        if (held.isPresent()) {
            return said(ScreenEdits.newScreen(context.services(), parent, edit.name(), held.get(), null));
        }
        if (has(edit.key())) {
            return said(ScreenEdits.newScreen(context.services(), parent, edit.name(), null,
                    Hotkey.of(Combo.named(edit.key()).orElseThrow())));
        }
        String picture = edit.picture().strip();
        if (!ActTools.exists(context, picture)) return AgentReply.refused(Frames.noPicture(picture, context));
        ImageTemplate cut = ScreenBook.picture(context.services(), picture);
        return said(ScreenEdits.newScreen(context.services(), parent, edit.name(), null,
                edit.scroll() == null ? Button.of(cut) : Strip.of(Scroll.wheel(edit.scroll()), List.of(cut))));
    }

    /** Why {@code edit} names no input as try_input does, or null when it names one. */
    private static String unnamed(OfInput edit) {
        boolean byPicture = has(edit.picture());
        boolean byKey = has(edit.key());
        if (byPicture == byKey) {
            return "Name the input as try_input does: picture (with scroll for a strip) or key, one of them. "
                    + "Nothing was written.";
        }
        if (byKey && Combo.named(edit.key()).isEmpty()) return "\"" + edit.key() + "\" is no key. Nothing was written.";
        if (edit.scroll() != null && (edit.scroll() == 0 || byKey)) {
            return "A scroll is over a picture, by at least one notch. Nothing was written.";
        }
        return null;
    }

    /**
     * Whether {@code input} is the one {@code edit} names: a hotkey by its key, a button by its picture, a strip by its
     * first member and its notches.
     */
    static boolean named(Input input, OfInput edit) {
        if (has(edit.key())) {
            return input instanceof Hotkey hotkey && Combo.named(edit.key()).filter(hotkey::presses).isPresent();
        }
        String picture = edit.picture().strip();
        return switch (input) {
            case Button button -> edit.scroll() == null && button.picture() != null
                    && button.picture().id().equalsIgnoreCase(picture);
            case TextField typed -> edit.scroll() == null && typed.picture() != null
                    && typed.picture().id().equalsIgnoreCase(picture);
            case Strip strip -> edit.scroll() != null && !strip.members().isEmpty()
                    && strip.members().getFirst().id().equalsIgnoreCase(picture)
                    && strip.scroll() != null && strip.scroll().notches() == edit.scroll();
            // A tree is named by its field, never by a picture and a scroll.
            case Tree ignored -> false;
            case Scrolling ignored -> false;
            case Hotkey ignored -> false;
            case Custom ignored -> false;
        };
    }

    private static String noInput(MapRules rules, String screen, OfInput edit) {
        List<String> all = rules.fields(screen);
        String asked = has(edit.key()) ? "key " + edit.key().strip() : (edit.scroll() == null ? "click " : "scroll ")
                + edit.picture().strip() + (edit.scroll() == null ? "" : " " + edit.scroll());
        return rules.map().shown(screen) + " has no input " + asked + (all.isEmpty() ? "" : "; its inputs: "
                + String.join(", ", all)) + ". Nothing was written.";
    }

    /** {@code screen} made a screen of {@code kind}: a screen of the tree takes off whichever marks it had. */
    private static String kind(StudioServices services, String screen, Kind kind) {
        return switch (kind) {
            case POPUP -> ScreenEdits.setPopup(services, screen, true);
            case START -> ScreenEdits.setStart(services, screen, true);
            case PANEL -> ScreenEdits.setPanel(services, screen, true);
            case TAB -> ScreenEdits.setTab(services, screen, true);
            case SCREEN -> ScreenEdits.ofTheTree(services, screen);
        };
    }

    /**
     * set_needs_you: where the user acts, their sentence, the element they are shown (one the bot has saved), and the
     * input its wait presses when no answer comes, after {@code seconds} (45 if none), at most {@code times} (1 if
     * none). A resend given alone changes only the resend; a blank one clears it.
     */
    private static AgentReply needsYou(SetNeedsYou set, StudioServices services, String screen) {
        if (set.resend() == null) {
            if (set.seconds() != null || set.times() != null) {
                return AgentReply.refused("seconds and times go with resend. Nothing was written.");
            }
            return waitOn(set, services, screen);
        }
        boolean waitAsked = set.where() != null || has(set.says()) || has(set.element());
        if (waitAsked && set.where() == null) {
            return AgentReply.refused("A resend with a sentence or an element needs where too. Nothing was written.");
        }
        String field = set.resend().strip();
        int seconds = set.seconds() == null ? 45 : set.seconds();
        int times = set.times() == null ? 1 : set.times();
        if (!field.isEmpty()) {
            Optional<String> wrong = ScreenEdits.resendProblem(ScreenMapRead.writtenRules(services), screen, field, seconds, times);
            if (wrong.isPresent()) return AgentReply.refused(wrong.get() + " Nothing was written.");
        }
        AgentReply wait = waitAsked ? waitOn(set, services, screen) : null;
        if (wait != null && wait.isRefused()) return wait;
        AgentReply resend = said(ScreenEdits.setResends(services, screen, field.isEmpty() ? null : field, seconds,
                times));
        return wait == null ? resend : wait.and(resend);
    }

    /** {@link #needsYou}'s wait: where, the sentence and the element. */
    private static AgentReply waitOn(SetNeedsYou set, StudioServices services, String screen) {
        if (!has(set.element())) {
            return said(ScreenEdits.setNeedsYou(services, screen, set.where(), set.says(), null, null));
        }
        if (set.where() == null) return AgentReply.refused("An element is shown with a wait: give where too.");
        String name = elementName(set.element());
        Map<String, Element> saved = ElementSaves.elements(services.pluginValues());
        Element element = saved.get(name);
        if (element == null) {
            String near = Frames.nearest(name, saved.keySet());
            return AgentReply.refused("The bot has no Elements." + name + (near.isEmpty() ? "" : " (did you mean "
                    + near + "?)") + ": save_element saves one from the app's tree. Nothing was written.");
        }
        return said(ScreenEdits.setNeedsYou(services, screen, set.where(), set.says(), name, element));
    }

    /** What {@link ScreenEdits} answered: refused when Studio would not write it. */
    private static AgentReply said(String answer) {
        return ScreenEdits.refused(answer) ? AgentReply.refused(answer) : AgentReply.text(answer);
    }

    private static boolean has(String typed) {
        return typed != null && !typed.isBlank();
    }

    /** {@code fact} as {@code Readout.into} takes it. */
    @SuppressWarnings("unchecked")
    private static Expr<Params.Of<Object, Object>> cast(Expr<Params.Of> fact) {
        return (Expr<Params.Of<Object, Object>>) (Expr<?>) fact;
    }
}
