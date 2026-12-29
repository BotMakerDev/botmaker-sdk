// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.signin.Typed;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.bot.params.Params;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.internal.params.LearnedChoices;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Drag;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.Text;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.host.RunHost;
import com.botmaker.sdk.internal.ocr.CloseRead;
import com.botmaker.sdk.internal.ocr.LineMatch;
import com.botmaker.sdk.internal.ocr.OcrEngine;
import com.botmaker.sdk.internal.vision.DigitReader;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.sdk.internal.vision.TemplateCache;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;
import org.opencv.core.Mat;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.function.ToLongFunction;

/**
 * What acts on the game, for whoever acts: a run ({@code RunReach}) or the assistant's tools ({@code ToolReach}).
 * Points are in the frame's pixels, its top-left (0, 0). {@link #perform} is the one place an {@link Input} is done,
 * so a picture the assistant tries is found and clicked as a run would find and click it.
 */
public interface Reach {

    /**
     * The longest a list is let settle after a scroll before it is looked at again, and between two looks after: a
     * list that settles fast is looked at sooner, a sixth of its {@link Scroll#settle}, down to {@link #MEASURE_MS}.
     */
    long SCROLL_SETTLE_MS = 400;

    /** How often a list is looked at while {@link #measure} times it: the shortest settle it can tell. */
    long MEASURE_MS = 100;

    /** Scrolls in a row the first way with no member showing before the list is scrolled the other way. */
    int BLIND_SCROLLS = 3;

    /**
     * How long a press that changed nothing is waited on before the game is taken to have settled ({@link Wait#settled}):
     * between two copies of a button {@link Pick#each} presses, and after a press with nowhere to lead.
     */
    long CLICK_SETTLE_MS = 600;

    /** How long a text field is given to take its click before its text is typed. */
    long FIELD_FOCUS_MS = 200;

    /** How far a member may shift between two looks and still count as not moved: a match is found to a pixel or two. */
    int STILL_PX = 4;

    /** The game's screen now; empty when it could not be captured. */
    Optional<BufferedImage> look();

    /** Where {@code picture} is on {@code frame} when it clears this reach's confidence; empty otherwise. */
    Optional<Rect> find(ImageTemplate picture, BufferedImage frame);

    /** {@link #find} for each of {@code pictures} on one frame, in their order. */
    default List<Optional<Rect>> findEach(List<ImageTemplate> pictures, BufferedImage frame) {
        return pictures.stream().map(picture -> find(picture, frame)).toList();
    }

    /** A picture found: where, and how well it matched, from 0 to 1. */
    record Found(Rect place, double score) {}

    /**
     * Each of {@code pictures} found on {@code frame} by the picture model, for those a relit screen shows ({@link
     * ShadeFit#relit}), in their order: what a re-lit screen still shows when colour misses it. By default none, as a
     * reach with no model sees.
     */
    default List<Optional<Found>> relitEach(List<ImageTemplate> pictures, BufferedImage frame) {
        return pictures.stream().map(picture -> Optional.<Found>empty()).toList();
    }

    /**
     * The view of {@code views} the area's {@code box} shows on {@code frame}, by the picture model, when the area holds
     * {@code of}, a picture a relit screen shows; by default none.
     */
    default Optional<AreaSurvey.View> relitView(ImageTemplate of, BufferedImage frame, Rect box,
                                                Map<AreaSurvey.View, BufferedImage> views) {
        return Optional.empty();
    }

    /**
     * The learned {@link Shade} {@code picture} shows where it matched {@code frame} at {@code found} ({@link
     * ShadeFit}): a button the game dims matches as its usual picture. By default none; a reach that reads the
     * pictures' files and knows the bot's shades tells it.
     */
    default Optional<Shade> shade(ImageTemplate picture, Rect found, BufferedImage frame) {
        return Optional.empty();
    }

    /**
     * {@code look}'s state where it matched at {@code found}: its usual look in a learned shade means that shade's
     * state, so a run never presses a button the game shows dimmed without a look cut for it (2026-11-02).
     */
    private ButtonState stateOf(Look look, Rect found, BufferedImage frame) {
        if (look.state() != State.NORMAL) return look.state();
        return shade(look.picture(), found, frame).map(Shade::state).orElse(look.state());
    }

    /** {@link #findAll} with each match's score; by default each scores 1. */
    default List<Found> findAllScored(ImageTemplate picture, BufferedImage frame) {
        return findAll(picture, frame).stream().map(place -> new Found(place, 1)).toList();
    }

    /**
     * {@link #findEach} with each match's score: of a button's looks that all clear the confidence, the one that
     * matches best is the one shown. By default each scores 1, so the first found wins.
     */
    default List<Optional<Found>> findEachScored(List<ImageTemplate> pictures, BufferedImage frame) {
        return findEach(pictures, frame).stream().map(at -> at.map(place -> new Found(place, 1))).toList();
    }

    /**
     * Each picture's best score on {@code frame}, whether or not it clears the confidence: what a stuck walk's
     * warning shows, a near miss included. By default 1 for a picture found, 0 for one not.
     */
    default List<Double> bestScores(List<ImageTemplate> pictures, BufferedImage frame) {
        return findEachScored(pictures, frame).stream().map(at -> at.map(Found::score).orElse(0.0)).toList();
    }

    /**
     * How far under the run's confidence a picture still may show: a screen told apart by a picture it never shows is
     * not told while that picture scores this close. A tutorial's shade over the whole screen dims Home's nav to 0.76,
     * and Home read as the house view it never shows on (2026-12-07, Sword x Staff).
     */
    double ABSENT_SLACK = 0.15;

    /**
     * For each of {@code pictures}, whether it may show on {@code frame}: found, or scored within {@link #ABSENT_SLACK}
     * of the confidence. An absent marker is away only when it is not. By default, whether it is found.
     */
    default List<Boolean> mayShowEach(List<ImageTemplate> pictures, BufferedImage frame) {
        return findEach(pictures, frame).stream().map(Optional::isPresent).toList();
    }

    /**
     * How far from its cut place a marker is looked for, in the pixels of the frame it was cut from, scaled with the
     * frame: a title moves a few pixels at most.
     */
    int MARKER_MARGIN = 60;

    /**
     * {@link #findEach}, each picture looked for only within {@link #MARKER_MARGIN} of its place (anywhere when it has
     * none): what tells a screen sits where it was cut. A look for every marker over the whole frame took Firestone's
     * walk 11 s at each poll (2026-10-16).
     */
    default List<Optional<Rect>> findEachNear(List<ImageTemplate> pictures, BufferedImage frame) {
        return findEach(pictures, frame);
    }

    /**
     * A read of words that failed: what the image shows is not known, never "no words". Natives that cannot load throw
     * their own error, as they do for {@code Text}.
     */
    final class TextUnread extends RuntimeException {
        public TextUnread(RuntimeException cause) {
            super("The words could not be read: " + cause.getMessage(), cause);
        }
    }

    /**
     * The lines of text {@code image} shows, each with its place in it, read by OCR as {@code Text} reads them.
     *
     * @throws TextUnread when the read fails, so a failed read never passes for a screen with no words
     */
    default List<TextResult> read(BufferedImage image) {
        return ocr(image);
    }

    /** {@link #read} by the SDK's OCR, for whoever reads with no reach: the audit of a shot. */
    static List<TextResult> ocr(BufferedImage image) {
        try {
            return OcrEngine.recognize(image, Text.DEFAULT_OPTIONS);
        } catch (RuntimeException e) {
            throw new TextUnread(e);
        }
    }

    /**
     * The lines of text on {@code place} of {@code frame} and beside it, each where it is on the frame, read closer than
     * {@link #read} does ({@link CloseRead}): for a press, where a price missed is a press that may spend.
     *
     * @throws TextUnread when the read fails
     */
    default List<TextResult> readClose(BufferedImage frame, Rect place) {
        try {
            return CloseRead.around(frame, place);
        } catch (RuntimeException e) {
            throw new TextUnread(e);
        }
    }

    /**
     * Where {@code caption}'s words are on {@code frame}: the first line read inside its area, placed from its anchor
     * found there, that is the words ({@link LineMatch#same}). Empty when no line there is, or its anchor is not shown.
     *
     * @throws TextUnread when the read failed
     */
    default Optional<Rect> findText(Caption caption, BufferedImage frame) {
        Optional<Rect> at = located(caption, frame, this::read, this::find);
        at.ifPresent(this::told);
        return at;
    }

    /** {@link #findText(Caption, BufferedImage)}, empty when the read failed: a press or an anchor finds nothing. */
    default Optional<Rect> textOrNone(Caption caption, BufferedImage frame) {
        try {
            return findText(caption, frame);
        } catch (TextUnread unread) {
            return Optional.empty();
        }
    }

    /**
     * Whether {@code frame} shows {@code caption}'s words: {@link Answer#UNKNOWN} when the read failed, so a marker
     * or an absent marker read by words never decides on a read that did not happen.
     */
    default Answer shows(Caption caption, BufferedImage frame) {
        try {
            return Answer.of(findText(caption, frame).isPresent());
        } catch (TextUnread unread) {
            return Answer.UNKNOWN;
        }
    }

    /**
     * {@link #findText(Caption, BufferedImage)}, the area read by {@code read} once its anchor is found by {@code find};
     * empty when the read failed.
     */
    static Optional<Rect> findText(Caption caption, BufferedImage frame, Function<BufferedImage, List<TextResult>> read,
                                   BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find) {
        try {
            return located(caption, frame, read, find);
        } catch (TextUnread unread) {
            return Optional.empty();
        }
    }

    /** {@link #findText(Caption, BufferedImage, Function, BiFunction)}, a failed read thrown. */
    private static Optional<Rect> located(Caption caption, BufferedImage frame,
                                          Function<BufferedImage, List<TextResult>> read,
                                          BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find) {
        if (caption == null || caption.in() == null) return Optional.empty();
        Optional<String> words = wordsOf(caption);
        if (words.isEmpty()) return Optional.empty();
        Optional<Rect> area = onFrame(caption.in(), frame, find);
        if (area.isEmpty()) return Optional.empty();
        Rect z = area.get();
        for (TextResult line : read.apply(frame.getSubimage(z.x(), z.y(), z.width(), z.height()))) {
            if (!LineMatch.same(line.text(), words.get())) continue;
            Rect b = line.bounds();
            return Optional.of(new Rect(b.x() + z.x(), b.y() + z.y(), b.width(), b.height()));
        }
        return Optional.empty();
    }

    /**
     * The words {@code caption} is found by: its own, or its parameter's value as this run reads it (2026-12-09); empty
     * when it has none, its parameter holds nothing or cannot be read here.
     */
    static Optional<String> wordsOf(Caption caption) {
        if (!caption.isSaying()) return Optional.ofNullable(caption.words()).map(Words::text);
        @SuppressWarnings("unchecked")
        Params.Of<Object, Object> parameter = (Params.Of<Object, Object>) caption.says();
        try {
            return Optional.ofNullable(Params.get(parameter)).map(String::valueOf).filter(value -> !value.isBlank());
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    /** Where {@code area} is on {@code frame}, its anchor found there by this reach; empty when it is not shown. */
    default Optional<Rect> onFrame(Area area, BufferedImage frame) {
        return onFrame(area, frame, this::find);
    }

    /**
     * {@code area} placed from its anchor, which {@code find} looks for on {@code frame}, cut to the frame; empty when
     * the anchor is not shown or the box falls off the frame.
     */
    static Optional<Rect> onFrame(Area area, BufferedImage frame,
                                  BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find) {
        if (area == null) return Optional.empty();
        Optional<Rect> found = area.isOfFrame() ? Optional.of(new Rect(0, 0, frame.getWidth(), frame.getHeight()))
                : find.apply(area.anchor(), frame);
        return found.isEmpty() ? Optional.empty() : cut(area.place(found.get()), frame);
    }

    /** {@code placed} cut to {@code frame}; empty when it falls off the frame. */
    private static Optional<Rect> cut(Rect placed, BufferedImage frame) {
        int x = Math.max(0, placed.x());
        int y = Math.max(0, placed.y());
        int w = Math.min(frame.getWidth(), placed.x() + placed.width()) - x;
        int h = Math.min(frame.getHeight(), placed.y() + placed.height()) - y;
        return w <= 0 || h <= 0 ? Optional.empty() : Optional.of(new Rect(x, y, w, h));
    }

    /** {@link #readout}, empty when its words could not be read: for a reader to whom unread and none are alike. */
    default Optional<String> readoutOrNone(Readout readout, BufferedImage frame) {
        try {
            return readout(readout, frame);
        } catch (TextUnread unread) {
            return Optional.empty();
        }
    }

    /**
     * What {@code readout} shows on {@code frame}: the lines read in its area, joined by a space, or the number its
     * digits spell there. Empty when nothing is read.
     *
     * @throws TextUnread when its words could not be read: what it shows is not known, never "nothing shows"
     */
    default Optional<String> readout(Readout readout, BufferedImage frame) {
        // A row is read whole, as a shape: rows gives it, never as text.
        if (readout != null && readout.isShaped()) return Optional.empty();
        if (readout != null && readout.isSwitch()) {
            // A switch reads as shown while on: a boolean fact holds its state (2026-11-28).
            return switchOn(readout, frame).filter(on -> on).map(on -> "on");
        }
        if (readout != null && readout.element() != null) {
            return onlyOne(readout.element(), elements(readout.element(), frame)).map(Reach::said)
                    .filter(text -> !text.isEmpty());
        }
        if (readout == null || readout.area() == null) return Optional.empty();
        Optional<Rect> area = onFrame(readout.area(), frame);
        return area.isEmpty() ? Optional.empty() : readIn(readout, area.get(), frame);
    }

    /**
     * What {@code readout} reads in {@code z}, a box of {@code frame} its area was placed at: the number its digits
     * spell, or the lines OCR reads joined by a space; empty when nothing is read.
     *
     * @throws TextUnread as {@link #readout}
     */
    private Optional<String> readIn(Readout readout, Rect z, BufferedImage frame) {
        toldRead(z);
        if (readout.isNumber()) {
            OptionalLong number = number(readout.digits(), z, frame);
            return number.isPresent() ? Optional.of(Long.toString(number.getAsLong())) : Optional.empty();
        }
        String text = read(frame.getSubimage(z.x(), z.y(), z.width(), z.height())).stream()
                .map(line -> line.text().strip()).filter(line -> !line.isEmpty()).collect(Collectors.joining(" "));
        return text.isEmpty() ? Optional.empty() : Optional.of(text);
    }

    /**
     * What {@code readout} shows on {@code frame}, as a fact takes it: a shaped readout's rows ({@link #rows}), else
     * its one reading, or none.
     *
     * @throws TextUnread as {@link #readout}
     */
    default List<Object> readings(Readout readout, BufferedImage frame) {
        if (readout != null && readout.isShaped()) return rows(readout, frame);
        return readout(readout, frame).<List<Object>>map(List::of).orElse(List.of());
    }

    /**
     * Each row a shaped readout's element finds on {@code frame}, read whole into its shape ({@link Readout#fields}),
     * the rows from the top as a repeated button's copies are ordered. A field's node is looked for inside the row,
     * else inside the row a person taps around it; a component no field reads, or whose node the row lacks, takes its
     * blank. A field read as a shape of its own reads its rows inside each row the same way, to any depth
     * (2026-11-27: a recent app's badges). No row when the tree could not be read. On a game drawn as pictures
     * ({@link Readout#each}) a row is each copy of its picture, ordered as the copies are, every field read in its
     * area placed on that copy; a field it could not read takes its blank.
     */
    default List<Object> rows(Readout readout, BufferedImage frame) {
        Function<Map<String, ?>, Object> shape = RowShapes.builder(readout, this::component);
        if (readout.picture() != null) return copyRows(shape, readout, frame);
        if (!readsTrees()) {
            stop(ElementMatch.named(readout.element()) + ": this target shows no tree; an element is found only in an"
                    + " app's");
            return List.of();
        }
        Optional<ElementMatch.Matcher> tree = treeOn(frame);
        if (tree.isEmpty()) return List.of();
        Size size = new Size(frame.getWidth(), frame.getHeight());
        return shapes(tree.get(), readout, ordered(tree.get().matches(readout.element()), ElementMatch::place,
                Order.NORTH, size), null, size);
    }

    /**
     * The words of each copy of {@code rows} on {@code frame}, from the top, as {@link RowWords#of} reads them from one
     * OCR read of the frame: what a {@link com.botmaker.sdk.api.screens.Do#pressFirstSaying ranked press by text}
     * compares. None when no copy shows.
     *
     * @throws TextUnread when the read fails
     */
    default List<String> rowWords(Button rows, BufferedImage frame) {
        if (rows.linesIn() != null) {
            // A row is one line: its own words, never a line beside it.
            List<TextResult> lines = linesInside(rows.linesIn(), frame);
            return ordered(lines, TextResult::bounds, Order.NORTH, new Size(frame.getWidth(), frame.getHeight()))
                    .stream().map(line -> line.text().strip()).toList();
        }
        List<Rect> copies = copies(rows, null, Order.NORTH, frame).stream().map(Seen::place).toList();
        return copies.isEmpty() ? List.of() : RowWords.of(copies, read(frame));
    }

    /**
     * The run's user's ranking of {@code rows}, first first, asked with {@code prompt} through the run's host ({@link RunHost#ordered}).
     *
     * @throws java.util.concurrent.CancellationException when the user cancels: the run ends
     */
    default List<String> askOrder(String prompt, List<String> rows) {
        return SdkRun.channel().ordered(prompt, rows);
    }

    /** Keeps {@code ranked} as {@code order}'s value for the rest of the run and the next ({@link Params#set}). */
    @SuppressWarnings("unchecked")
    default void keepOrder(Params.Of<?, ? extends List<String>> order, List<String> ranked) {
        Params.set((Params.Of<Object, List<String>>) order, List.copyOf(ranked));
    }

    /**
     * Adds {@code rows}, read off the app for {@code order}, to the fact a {@code @Choices} class names for it
     * ({@link LearnedChoices}): what the Parameters window offers to rank next time.
     */
    default void learnRows(Params.Of<?, ? extends List<String>> order, List<String> rows) {
        LearnedChoices.learn(ParamsMemory.parameterOf(order), rows);
    }

    /** Each copy of {@code readout}'s picture on {@code frame}, from the top, read whole into {@code shape}. */
    private List<Object> copyRows(Function<Map<String, ?>, Object> shape, Readout readout, BufferedImage frame) {
        List<Rect> copies = ordered(findAll(readout.picture(), frame), Function.identity(), Order.NORTH,
                new Size(frame.getWidth(), frame.getHeight()));
        List<Object> rows = new ArrayList<>();
        for (Rect copy : copies) {
            Map<String, Object> read = new LinkedHashMap<>();
            for (ShapeField field : readout.fields()) {
                Readout part = field.readout();
                Optional<String> value;
                try {
                    value = cut(part.area().place(copy), frame).flatMap(z -> readIn(part, z, frame));
                } catch (TextUnread unread) {
                    value = Optional.empty();
                }
                read.put(component(field.component()).name(), value);
            }
            rows.add(shape.apply(read));
        }
        return rows;
    }

    /**
     * The value parameter {@code parameter} holds now: in a run, the bot's own; the assistant's walk overrides it, the
     * parameter there only its name.
     */
    @SuppressWarnings("unchecked")
    default Object valueOf(Params.Of<?, ?> parameter) {
        return Params.get((Params.Of<Object, Object>) parameter);
    }

    /**
     * The record component {@code accessor} names: in a run, the bot's record itself; the assistant's reach names it
     * as the bot's Java writes it, its records no classes the plugin holds.
     *
     * @throws IllegalArgumentException when it is no accessor of a record's component
     */
    default RowShapes.Component component(ShapeField.Accessor<?, ?> accessor) {
        return RowShapes.componentOf(accessor);
    }

    /**
     * Whether a {@link Custom} input's method, the bot's own code, runs here: in a run, yes; the assistant's reach holds
     * the map as the editor reads it and runs none of the bot.
     */
    default boolean runsBotCode() {
        return true;
    }

    /**
     * The parameter the field {@code input} of {@code screen} types, as a message names it, when only a run of the bot could type it (spec {@code 2026-12-06-tool-walks-and-rests-design.md}, the walk
     * entry): empty in a run, which is dealt its values; the assistant's reach reads it off the bot's Java.
     */
    default Optional<String> onlyARunTypes(String screen, PartKey input) {
        return Optional.empty();
    }

    /**
     * The copy {@code pick} names by a field's value ({@link Pick#where}) as the nth copy along the north, on
     * {@code frame}: the first row {@code rows} reads, from the top as the copies are ordered, whose component equals
     * the parameter's value, its text stripped. Empty when no row does, or the parameter holds no value.
     */
    default Optional<Pick> where(Pick pick, Readout rows, BufferedImage frame) {
        Object wanted = valueOf(pick.value());
        if (wanted == null || String.valueOf(wanted).isBlank()) return Optional.empty();
        RowShapes.Component component = component(pick.component());
        List<Object> read = rows(rows, frame);
        for (int i = 0; i < read.size(); i++) {
            if (String.valueOf(RowShapes.valueOf(read.get(i), component)).strip()
                    .equals(String.valueOf(wanted).strip())) {
                return Optional.of(Pick.nth(i + 1, Order.NORTH));
            }
        }
        return Optional.empty();
    }

    /**
     * {@code rows}, each read whole into {@code readout}'s shape on {@code tree}, every field looked for inside
     * {@code ceiling}: the outer row they are rows of, the screen when null.
     */
    private List<Object> shapes(ElementMatch.Matcher tree, Readout readout, List<UiNode> rows, UiNode ceiling,
            Size size) {
        List<Map<String, Object>> read = new ArrayList<>();
        rows.forEach(row -> read.add(new LinkedHashMap<>()));
        for (ShapeField field : readout.fields()) {
            String component = component(field.component()).name();
            Readout part = field.readout();
            // An area field is a picture game's (a later phase): it reads blank for now.
            if (part.element() == null) continue;
            if (part.isShaped()) {
                List<ElementMatch.Matcher.Found> inner = tree.allIn(rows, part.element(), ceiling);
                for (int i = 0; i < rows.size(); i++) {
                    ElementMatch.Matcher.Found found = inner.get(i);
                    read.get(i).put(component, shapes(tree, part,
                            ordered(found.nodes(), ElementMatch::place, Order.NORTH, size), found.scope(), size));
                }
                continue;
            }
            List<Optional<UiNode>> parts = tree.partIn(rows, part.element(), ceiling);
            for (int i = 0; i < rows.size(); i++) {
                read.get(i).put(component, parts.get(i).map(Reach::said).filter(text -> !text.isEmpty()));
            }
        }
        Function<Map<String, ?>, Object> shape = RowShapes.builder(readout, this::component);
        return read.stream().map(shape).toList();
    }

    /**
     * Whether the switch {@code readout} reads is on, on {@code frame}; empty when its element is not found once, or it
     * reads no switch: unknown, never off.
     */
    default Optional<Boolean> switchOn(Readout readout, BufferedImage frame) {
        if (readout == null || !readout.isSwitch()) return Optional.empty();
        if (!readsTrees()) {
            stop(ElementMatch.named(readout.element()) + ": this target shows no tree; a switch is read only in an app's");
            return Optional.empty();
        }
        return treeOn(frame).flatMap(tree -> onlyOne(readout.element(), tree.matches(readout.element()))
                .flatMap(node -> switchOf(tree, node))).map(widget -> widget.has(Trait.CHECKED));
    }

    /**
     * The switch {@code node} stands for: it, a node inside it, or one inside the row a person taps around it (a
     * settings row's title and its switch widget side by side, 2026-11-28); empty when that row holds none.
     */
    static Optional<UiNode> switchOf(ElementMatch.Matcher tree, UiNode node) {
        Optional<UiNode> inside = checkable(node);
        if (inside.isPresent() || node.has(Trait.CLICKABLE)) return inside;
        // Only the row a person taps: a list or a page around it holds other rows' switches.
        for (UiNode at = tree.parentOf(node); at != null; at = tree.parentOf(at)) {
            if (at.has(Trait.CLICKABLE)) return checkable(at);
        }
        return Optional.empty();
    }

    private static Optional<UiNode> checkable(UiNode node) {
        if (node.has(Trait.CHECKABLE)) return Optional.of(node);
        return node.children().stream().map(Reach::checkable).flatMap(Optional::stream).findFirst();
    }

    /** What an app's node says: its text, else its label, stripped. */
    private static String said(UiNode node) {
        return node.text().isBlank() ? node.label().strip() : node.text().strip();
    }

    /** The number {@code digits}' pictures read in {@code area} of {@code frame}, at a run's confidence; empty for none. */
    default OptionalLong number(DigitSet digits, Rect area, BufferedImage frame) {
        return digitsIn(digits, area, frame, BotSettings.current().confidence());
    }

    /** {@link #number} at {@code confidence}; a read that fails reads none. */
    static OptionalLong digitsIn(DigitSet digits, Rect area, BufferedImage frame, double confidence) {
        try {
            return DigitReader.read(frame, area, digits, confidence);
        } catch (RuntimeException | LinkageError unreadable) {
            return OptionalLong.empty();
        }
    }

    /** Presses at {@code at} by {@code gesture}, a {@link Gesture#HOLD} held {@code hold}; anything unknown clicked. */
    void press(Point at, Gesture gesture, Duration hold);

    /** Presses {@code combo}'s keys together, held as it says, else a game's tap. */
    void keys(Combo combo);

    /** One left click at {@code at}. */
    default void click(Point at) {
        press(at, Gesture.CLICK, null);
    }

    /** {@code key} pressed. */
    default void key(Key key) {
        keys(Combo.of(key));
    }

    /**
     * Whether Android's own Back closes a window now: a popup or a dialog has the focus over the page
     * ({@link #windowOverPage}). A way back with no input presses it then, when the map has no close button. On a page
     * it is never pressed: Back on an app's first page sends the whole app behind the launcher, and a two-pane app
     * (Waydroid's Settings) gives no way to tell that page beforehand (2026-11-25). A desktop game and a website have
     * no such key (Escape quit games, 2026-11-03).
     */
    default boolean backClosesWindow() {
        return false;
    }

    /** Presses the platform's own Back; false, and nothing pressed, where there is none. */
    default boolean systemBack() {
        return false;
    }

    /**
     * Whether the platform has its own Back ({@link #systemBack}): Android's. A walk presses it on a page only when no
     * way without a key leads on (2026-11-28).
     */
    default boolean hasSystemBack() {
        return false;
    }

    /** The app in front, Android's package of the window in focus; {@code ""} where it cannot be read. */
    default String inFront() {
        return "";
    }

    /** Whether the app in front is the game's own; false where that cannot be told. */
    default boolean gameInFront() {
        return false;
    }

    /** When the game was last sent an input, on {@link #nowMs}'s clock; the epoch when that is not known. */
    default Instant lastPress() {
        return Instant.EPOCH;
    }

    /** Keeps {@code frame} with the run as what {@code what} looked like, where there is a run to keep it with. */
    default void keep(String what, BufferedImage frame) {}

    /**
     * The window in focus over the app's page, Android's popup or dialog ({@code PopupWindow:3d4a864}), or {@code ""}:
     * the tree then holds only that window, since a tap outside it only closes it.
     */
    default String windowOverPage() {
        return "";
    }

    /**
     * Types {@code text} into the field just clicked: what it holds selected first when {@code clears}, so the text
     * takes its place, and Enter pressed after when {@code submits}.
     */
    void type(String text, boolean clears, boolean submits);

    /**
     * {@code button} pressed at {@code place}, where it was found on {@code frame}, by its gesture; a text field's text
     * typed after, once the field has taken the click; a drag moved from there to its drop on {@code frame}. A field
     * whose body gives its text types nothing here: {@code ScreenWalk.press} hands it the body's text as {@link
     * Button#types}. A field typing a parameter is pressed by {@link ParamTyping}. False when a drag's drop is not on
     * {@code frame}, or a field's parameter was not typed.
     */
    default boolean press(Button button, Rect place, BufferedImage frame) {
        if (ParamTyping.typesParameter(button)) {
            Typed typed = ParamTyping.press(this, button, place, ParamTyping.door());
            // The walk says only that the way was not found: why the field was not typed is said here (2026-11-29).
            if (!typed.isTyped()) Debug.log("A field was not typed: " + typed.why() + ".");
            return typed.isTyped();
        }
        if (button.isDrag()) {
            Optional<Point> drop = dropOn(button, frame);
            if (drop.isEmpty()) return false;
            drag(pointOn(place), drop.get(), button.dragTime());
            return true;
        }
        press(pointOn(place), button.gesture(), button.holdTime());
        if (button.types() == null) return true;
        pause(FIELD_FOCUS_MS);
        type(button.types().text(), button.isClearing(), button.isSubmitting());
        return true;
    }

    /**
     * Where {@code button}'s drag lets go on {@code frame}: on its picture, found as any picture is, or at the centre
     * of its area, placed from its anchor found there. Empty when it is no drag, or its picture or anchor is not there.
     */
    default Optional<Point> dropOn(Button button, BufferedImage frame) {
        Drag drag = button.drag();
        if (drag == null) return Optional.empty();
        if (drag.onto() != null) return find(drag.onto(), frame).map(this::pointOn);
        return onFrame(drag.into(), frame).map(Rect::center);
    }

    void scroll(Point at, int notches);

    /** Presses at {@code from}, moves to {@code to} over {@code time}, and lets go. */
    void drag(Point from, Point to, Duration time);

    /**
     * Drags from {@code from} to {@code to} at once and holds still there before letting go, so nothing flings on. False,
     * with nothing done, where what is played has no such touch: by default.
     */
    default boolean dragHeld(Point from, Point to) {
        return false;
    }

    /**
     * Whether what is played takes a mouse's wheel: a PC game's window does, a phone's screen takes a finger. By default
     * it is not known, so no wheel is turned on a guess.
     */
    default boolean wheels() {
        return false;
    }

    /** {@code scroll} done once over {@code over}: the wheel turned there, or the pointer dragged from there. */
    default void scroll(Point over, Scroll scroll) {
        if (scroll.drag() == null) {
            scroll(over, scroll.notches());
            return;
        }
        drag(over, dragEnd(over, scroll), scroll.time());
    }

    /** Where {@code scroll}'s drag begun at {@code over} lets go. */
    static Point dragEnd(Point over, Scroll scroll) {
        double side = scroll.px() / Math.sqrt(2);
        int px = scroll.px();
        int d = (int) Math.round(side);
        return switch (scroll.drag()) {
            case NORTH -> new Point(over.x(), over.y() - px);
            case SOUTH -> new Point(over.x(), over.y() + px);
            case EAST -> new Point(over.x() + px, over.y());
            case WEST -> new Point(over.x() - px, over.y());
            case NORTH_EAST -> new Point(over.x() + d, over.y() - d);
            case NORTH_WEST -> new Point(over.x() - d, over.y() - d);
            case SOUTH_EAST -> new Point(over.x() + d, over.y() + d);
            case SOUTH_WEST -> new Point(over.x() - d, over.y() + d);
            case CENTER -> over;
        };
    }

    /**
     * How far the view moved from {@code before} to {@code after}, in pixels, right and down positive: read off the
     * pixels, for a tree no node of which shows on both. Empty when it cannot tell.
     */
    default Optional<Point> shift(BufferedImage before, BufferedImage after) {
        return FrameShift.of(before, after);
    }

    /**
     * Why the game looks frozen: its picture stayed still for a while although input was sent to it. Empty while it
     * answers, or when this reach cannot tell (by default).
     */
    default Optional<String> frozen() {
        return Optional.empty();
    }

    /** Milliseconds on a clock that only goes forward. */
    long nowMs();

    /** Waits {@code ms}; a stop or an interrupt ends it early, and the caller reads the thread's interrupt. */
    void pause(long ms);

    /** Where on {@code place} a click lands: its centre unless this reach spreads its clicks. */
    default Point pointOn(Rect place) {
        return place.center();
    }

    /** A button as {@code frame} shows it: which of its looks (what it means, and its picture), and where. */
    record Seen(ButtonState state, Rect place, ImageTemplate picture) {}

    /**
     * Where {@code picture} is anywhere in {@code area} on {@code frame}, {@code area} in the frame the picture was cut
     * from, when it clears this reach's confidence: a member of a {@link HeldList}. By default it is found anywhere and
     * kept only when its centre is in {@code area}; a reach that matches through the SDK's matcher looks only there,
     * scaled as the picture is.
     */
    default Optional<Rect> findWithin(ImageTemplate picture, Rect area, BufferedImage frame) {
        return find(picture, frame).filter(at -> area.contains(at.center()));
    }

    /** How much better a button must match than a look-alike it is {@link Button#unlike} at its spot: the bot's. */
    default double compareMargin() {
        return BotSettings.current().compareMargin();
    }

    /**
     * Whether a look-alike {@code button} is {@link Button#unlike} holds the spot {@code at}, where the button matched
     * with {@code score}: it matches there within {@link #compareMargin} of that, so the spot is the other button's
     * (Google's Accept passed for Try again at 0.82, 2026-12-02).
     */
    private boolean twinHolds(Button button, Rect at, double score, BufferedImage frame) {
        double margin = compareMargin();
        for (ImageTemplate other : button.unlike()) {
            if (findWithinScored(other, at, frame).filter(f -> f.score() >= score - margin).isPresent()) return true;
        }
        return false;
    }

    /** {@link #findWithin} with the match's score; by default it scores 1. */
    default Optional<Found> findWithinScored(ImageTemplate picture, Rect area, BufferedImage frame) {
        return findWithin(picture, area, frame).map(place -> new Found(place, 1));
    }

    /** Whether the target tells what its screen holds, an app's tree: an emulator does, a game window does not. */
    default boolean readsTrees() {
        return false;
    }

    /**
     * The path a website's page is at now, {@code "/case-studies/alpha"}, what a screen's route is matched against;
     * empty for a target that is no website.
     */
    default Optional<String> path() {
        return Optional.empty();
    }

    /**
     * Opens {@code path} on the website, a screen's example: how a walk reaches a page of a route with no way in it
     * knows. False, opening nothing, for a target that is no website.
     */
    default boolean openPath(String path) {
        return false;
    }

    /** Whether the target is a website, whose pages a walk may open by address ({@link #openPath}). */
    default boolean isWeb() {
        return false;
    }

    /**
     * The tree of the app as {@code frame} shows it, ready to find elements in: read once for that frame, so every
     * element a look names is found in one read, and never in a tree read for another frame. Empty when it could not
     * be read, and for a target that {@link #readsTrees reads none}.
     */
    default Optional<ElementMatch.Matcher> treeOn(BufferedImage frame) {
        return Optional.empty();
    }

    /**
     * Stops whatever acts, saying {@code why}: what only the bot's author can change, an element the tree finds twice.
     * A run ends with it as its error; the assistant's tool answers it.
     */
    default void stop(String why) {
        throw new IllegalStateException(why);
    }

    /**
     * The nodes {@code element} finds in the tree read for {@code frame}, in the tree's order; none when it could not
     * be read. A target with no tree {@link #stop stops}: the bot names an element on a game window.
     */
    default List<UiNode> elements(Element element, BufferedImage frame) {
        if (!readsTrees()) {
            stop(ElementMatch.named(element) + ": this target shows no tree; an element is found only in an app's");
            return List.of();
        }
        return treeOn(frame).map(tree -> tree.matches(element)).orElse(List.of());
    }

    /** {@link #seen(Button, HeldList, Pick, BufferedImage)} of a button at its place, in no list, its first copy. */
    default Optional<Seen> seen(Button button, BufferedImage frame) {
        return seen(button, null, null, frame);
    }

    /**
     * How {@code button} looks on {@code frame}: its looks looked for before its usual picture, since a badge or a
     * grey copy of a button also passes for the button itself; a member of {@code list}, anywhere along it. A
     * repeated button is the copy {@code pick} names (null: the first), and every copy for {@link Pick.Mode#EACH}
     * starts at the first. A button {@link Button#place placed}, or a pick {@link Pick#at at} a place, is the copy
     * nearest the place's anchor that meets it; a grid's {@link Pick#cell cell} is that cell. Empty for a button not
     * there.
     */
    default Optional<Seen> seen(Button button, HeldList list, Pick pick, BufferedImage frame) {
        Pick p = pick == null ? Pick.first() : pick;
        if (p.mode() == Pick.Mode.CELL) return cell(button, p, frame);
        // A row named by a value is the nth copy only once its rows were read (where): never the first unasked.
        if (p.mode() == Pick.Mode.WHERE) return Optional.empty();
        if (button.isElement() && !button.repeats() && button.place() == null && p.place() == null) {
            return onlyOne(button.element(), elements(button.element(), frame))
                    .map(node -> seenAs(button, node));
        }
        if (button.repeats() || button.place() != null || p.place() != null) {
            List<Seen> all = copies(button, list, p.order(), frame);
            List<Seen> copies = p.place() == null ? all : placed(all, p.place(), frame);
            if (p.mode() == Pick.Mode.UNTIL_NONE) {
                // The first copy still to press; every one greyed out, the first: a Claim under grey ones (Firestone's
                // Quests, 2026-10-17).
                return copies.stream().filter(copy -> !copy.state().blocks()).findFirst()
                        .or(() -> copies.stream().findFirst());
            }
            int at = p.mode() == Pick.Mode.NTH ? p.nth() - 1 : 0;
            return at < copies.size() ? Optional.of(copies.get(at)) : Optional.empty();
        }
        List<Look> order = lookOrder(button);
        if (order.isEmpty()) return Optional.empty();
        Rect band = band(list);
        List<Optional<Found>> found = band == null
                ? findEachScored(order.stream().map(Look::picture).toList(), frame)
                : order.stream().map(look -> findWithinScored(look.picture(), band, frame)).toList();
        // The best match wins, the first in order on a tie: a green Play passed for its grey look too, 0.82 to its
        // own 0.91 (Firestone's Tavern, 2026-10-17); the usual look only by more than LOOK_TIE.
        int best = -1;
        for (int i = 0; i < order.size(); i++) {
            if (found.get(i).isPresent() && (best < 0 || found.get(i).get().score()
                    > found.get(best).get().score() + tie(order.get(i)))) {
                best = i;
            }
        }
        if (best < 0) return Optional.empty();
        best = byColour(order, found, best, frame);
        Found match = found.get(best).get();
        Rect at = placeOf(button, order.get(best), match.place());
        if (twinHolds(button, at, match.score(), frame)) return Optional.empty();
        return Optional.of(new Seen(stateOf(order.get(best), match.place(), frame), button.spots(at).getFirst(),
                order.get(best).picture()));
    }

    /**
     * The one node of {@code nodes}, what {@code element} found; empty for none. More than one {@link #stop stops}:
     * an input the bot does not say is repeated must be one, or the run would press whichever came first.
     */
    private Optional<UiNode> onlyOne(Element element, List<UiNode> nodes) {
        if (nodes.size() > 1) {
            stop(ElementMatch.named(element) + ": " + nodes.size() + " elements match; pick it again in 🗺 Screens,"
                    + " or mark its button repeated");
            return Optional.empty();
        }
        return nodes.stream().findFirst();
    }

    /**
     * {@code button} as the tree shows it at {@code node}: its state and place read from the node, and as its picture
     * its look of that state when it has one, so {@link Pick#until} a picked look is met as on a picture button.
     */
    private static Seen seenAs(Button button, UiNode node) {
        State state = ElementMatch.state(node);
        ImageTemplate picture = button.looks().stream().filter(look -> look.state() == state).map(Look::picture)
                .findFirst().orElse(button.picture());
        return new Seen(state, ElementMatch.place(node), picture);
    }

    /**
     * {@code pick}'s cell of {@code button}'s grid, its anchor found at its best match; empty for a button of no grid,
     * a cell past its rows or columns, or an anchor not there.
     */
    private Optional<Seen> cell(Button button, Pick pick, BufferedImage frame) {
        if (button.grid() == null || button.picture() == null || pick.column() > button.grid().columns()
                || pick.nth() > button.grid().rows()) {
            return Optional.empty();
        }
        int at = (pick.nth() - 1) * button.grid().columns() + pick.column() - 1;
        return find(button.picture(), frame).map(anchor -> new Seen(State.NORMAL, button.spots(anchor).get(at),
                button.picture()));
    }

    /** {@code copies} that meet {@code place} on {@code frame}, nearest its anchor first; none when it is not there. */
    private List<Seen> placed(List<Seen> copies, Place place, BufferedImage frame) {
        Optional<Rect> anchor = anchorOf(place.picture(), place.words(), frame);
        if (anchor.isEmpty()) return List.of();
        Rect other = null;
        if (place.side() == Place.Side.BETWEEN) {
            Optional<Rect> second = anchorOf(place.otherPicture(), place.otherWords(), frame);
            if (second.isEmpty()) return List.of();
            other = second.get();
        }
        return Placed.meeting(copies, Seen::place, place.side(), anchor.get(), other);
    }

    /** Where an anchor shows on {@code frame}: its picture found, or its words read in their area. */
    private Optional<Rect> anchorOf(ImageTemplate picture, Caption words, BufferedImage frame) {
        if (picture != null) return find(picture, frame);
        return words == null ? Optional.empty() : textOrNone(words, frame);
    }

    /**
     * How much better than another look the usual one must match to be taken: a button's usual picture cut in some
     * state matches that state as well as the look cut for it does, and the state is told by what differs. A tree
     * node seen only maxed has its usual picture cut on the maxed card; both scored 1.00 and the node was pressed
     * (Firestone's Tree I, 2026-10-17).
     */
    double LOOK_TIE = 0.02;

    private static double tie(Look look) {
        return look.state() == State.NORMAL ? LOOK_TIE : 0;
    }

    /**
     * Of looks in other states that score within {@link #LOOK_TIE} of {@code best}, the one whose colours the shown
     * pixels are nearest: a match scores shapes, not brightness, so Google's greyed "Tap Yes" row scored 0.99 on the
     * row shown normal and won the tie (GoogleSignIn, 2026-12-15). {@code best} when the colours cannot be read.
     */
    private int byColour(List<Look> order, List<Optional<Found>> found, int best, BufferedImage frame) {
        double top = found.get(best).get().score();
        int nearest = best;
        double least = Double.MAX_VALUE;
        boolean other = false;
        for (int i = 0; i < order.size(); i++) {
            if (found.get(i).isEmpty() || found.get(i).get().score() < top - LOOK_TIE) continue;
            if (order.get(i).state() != order.get(best).state()) other = true;
            OptionalDouble off = colourOff(order.get(i).picture(), found.get(i).get().place(), frame);
            if (off.isEmpty()) return best;
            if (off.getAsDouble() < least) {
                least = off.getAsDouble();
                nearest = i;
            }
        }
        return other ? nearest : best;
    }

    /**
     * How far the pixels {@code frame} shows at {@code found} are from {@code picture}'s own, 0 to 1 averaged over
     * the channels; empty when either cannot be read.
     */
    default OptionalDouble colourOff(ImageTemplate picture, Rect found, BufferedImage frame) {
        return OptionalDouble.empty();
    }

    /**
     * Where {@code button} itself sits when its {@code look} is found at {@code found}: a look cut at another place
     * than the button's picture, a node's whole card that says Max level, is moved back by where each was cut, scaled
     * as it was found, so a click lands on the button whatever look it shows (Firestone's Tree I,
     * 2026-10-17). The place found when either place is unknown.
     */
    private static Rect placeOf(Button button, Look look, Rect found) {
        Rect own = button.picture() == null ? null : button.picture().place();
        Rect cut = look.picture().place();
        if (own == null || cut == null || cut.equals(own) || cut.width() <= 0 || cut.height() <= 0) return found;
        double sx = (double) found.width() / cut.width();
        double sy = (double) found.height() / cut.height();
        return new Rect(found.x() + (int) Math.round((own.x() - cut.x()) * sx),
                found.y() + (int) Math.round((own.y() - cut.y()) * sy),
                (int) Math.round(own.width() * sx), (int) Math.round(own.height() * sy));
    }

    /**
     * Every place {@code picture} clears this reach's confidence on {@code frame}, in no order: the copies of a
     * repeated button. By default only its best match; a reach that matches through the SDK's matcher finds them all.
     */
    default List<Rect> findAll(ImageTemplate picture, BufferedImage frame) {
        return find(picture, frame).map(List::of).orElse(List.of());
    }

    /**
     * Every copy of {@code button} on {@code frame}, along {@code order}, each in the look it shows: a copy is found by
     * any of its looks, its other looks before its usual picture, and a place another look already holds is that
     * copy. Only those along {@code list}, for a member of one. A button pressed {@link Button#beside} its picture is
     * each spot, or cell, of each copy of the picture; a {@link Button#place placed} one only the copies that meet its
     * place, nearest the anchor first.
     */
    default List<Seen> copies(Button button, HeldList list, Order order, BufferedImage frame) {
        List<Seen> found = button.isElement()
                ? elements(button.element(), frame).stream().map(node -> seenAs(button, node)).toList()
                : button.linesIn() != null ? lineCopies(button.linesIn(), frame)
                : pictureCopies(button, list, frame);
        if (button.isBeside()) {
            found = found.stream().flatMap(copy -> button.spots(copy.place()).stream()
                    .map(spot -> new Seen(copy.state(), spot, copy.picture()))).toList();
        }
        if (button.place() != null) return placed(found, button.place(), frame);
        return ordered(found, Seen::place, order, new Size(frame.getWidth(), frame.getHeight()));
    }

    /**
     * Each line of text whose middle lies inside {@code area} on {@code frame}, a copy of a {@link Button#lines} button
     * at the line's place; none while the area's anchor is not shown.
     */
    private List<Seen> lineCopies(Area area, BufferedImage frame) {
        try {
            return linesInside(area, frame).stream().map(line -> new Seen(State.NORMAL, line.bounds(), null))
                    .toList();
        } catch (TextUnread unread) {
            // A failed read is a list not seen, as a picture not matched: never an error out of a press.
            return List.of();
        }
    }

    /** The lines of text on {@code frame} whose middle lies inside {@code area}; none while its anchor is not shown. */
    private List<TextResult> linesInside(Area area, BufferedImage frame) {
        Optional<Rect> in = onFrame(area, frame);
        if (in.isEmpty()) return List.of();
        return read(frame).stream().filter(line -> !line.text().isBlank())
                .filter(line -> in.get().contains(line.bounds().center())).toList();
    }

    /** Every copy of {@code button}'s picture on {@code frame}, in no order, as {@link #copies} finds them. */
    private List<Seen> pictureCopies(Button button, HeldList list, BufferedImage frame) {
        Rect band = band(list);
        List<Seen> all = new ArrayList<>();
        List<Double> scores = new ArrayList<>();
        for (Look look : lookOrder(button)) {
            for (Found found : findAllScored(look.picture(), frame)) {
                Rect at = placeOf(button, look, found.place());
                if (band != null && !band.contains(at.center())) continue;
                int same = -1;
                for (int i = 0; i < all.size() && same < 0; i++) {
                    if (all.get(i).place().contains(at.center())) same = i;
                }
                // A place two looks match is the look that matches it best: a green Claim passed for a grey one too.
                if (same < 0) {
                    all.add(new Seen(stateOf(look, found.place(), frame), at, look.picture()));
                    scores.add(found.score());
                } else if (found.score() > scores.get(same) + tie(look)) {
                    all.set(same, new Seen(stateOf(look, found.place(), frame), at, look.picture()));
                    scores.set(same, found.score());
                }
            }
        }
        if (button.unlike().isEmpty()) return all;
        List<Seen> kept = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            if (!twinHolds(button, all.get(i).place(), scores.get(i), frame)) kept.add(all.get(i));
        }
        return kept;
    }

    /** {@code button}'s looks in the order they are looked for: a badge or a grey copy also passes for the button. */
    private static List<Look> lookOrder(Button button) {
        List<Look> looks = button.allLooks();
        if (looks.isEmpty()) return List.of();
        List<Look> order = new ArrayList<>(looks.subList(1, looks.size()));
        order.add(looks.getFirst());
        return order;
    }

    /** {@code items} in reading order by their {@code place}: {@link Order#NORTH}. */
    static <T> List<T> readingOrder(List<T> items, Function<T, Rect> place) {
        return ordered(items, place, Order.NORTH, null);
    }

    /**
     * {@code items} along {@code order} by their {@code place}, on a frame of {@code frame}'s size (needed for
     * {@link Order#CENTER} only). A side goes row by row, or column by column: two whose centres are less than half
     * the first one's height (its width, for a column) apart are on one row.
     */
    static <T> List<T> ordered(List<T> items, Function<T, Rect> place, Order order, Size frame) {
        Function<T, Point> at = item -> place.apply(item).center();
        return switch (order) {
            case NORTH -> lines(items, place, Comparator.comparingInt(i -> at.apply(i).y()), true,
                    Comparator.comparingInt(i -> at.apply(i).x()));
            case SOUTH -> lines(items, place, Comparator.comparingInt(i -> -at.apply(i).y()), true,
                    Comparator.comparingInt(i -> at.apply(i).x()));
            case WEST -> lines(items, place, Comparator.comparingInt(i -> at.apply(i).x()), false,
                    Comparator.comparingInt(i -> at.apply(i).y()));
            case EAST -> lines(items, place, Comparator.comparingInt(i -> -at.apply(i).x()), false,
                    Comparator.comparingInt(i -> at.apply(i).y()));
            case NORTH_EAST -> sorted(items, i -> at.apply(i).y() - at.apply(i).x(), at);
            case NORTH_WEST -> sorted(items, i -> at.apply(i).x() + at.apply(i).y(), at);
            case SOUTH_EAST -> sorted(items, i -> -(at.apply(i).x() + at.apply(i).y()), at);
            case SOUTH_WEST -> sorted(items, i -> at.apply(i).x() - at.apply(i).y(), at);
            case CENTER -> sorted(items, i -> distance(at.apply(i), frame), at);
        };
    }

    private static <T> List<T> sorted(List<T> items, ToLongFunction<T> key, Function<T, Point> at) {
        List<T> all = new ArrayList<>(items);
        all.sort(Comparator.comparingLong(key).thenComparingInt(i -> at.apply(i).y())
                .thenComparingInt(i -> at.apply(i).x()));
        return all;
    }

    private static long distance(Point at, Size frame) {
        if (frame == null) return 0;
        long dx = at.x() - frame.width() / 2;
        long dy = at.y() - frame.height() / 2;
        return dx * dx + dy * dy;
    }

    /**
     * {@code items} in lines along {@code across} (rows when {@code rows}, else columns), each line along
     * {@code along}.
     */
    private static <T> List<T> lines(List<T> items, Function<T, Rect> place, Comparator<T> across, boolean rows,
                                     Comparator<T> along) {
        List<T> sorted = new ArrayList<>(items);
        sorted.sort(across);
        List<T> ordered = new ArrayList<>();
        List<T> line = new ArrayList<>();
        for (T item : sorted) {
            if (!line.isEmpty()) {
                Rect first = place.apply(line.getFirst());
                Rect now = place.apply(item);
                int apart = rows ? Math.abs(now.center().y() - first.center().y())
                        : Math.abs(now.center().x() - first.center().x());
                if (apart * 2 >= (rows ? first.height() : first.width())) {
                    line.sort(along);
                    ordered.addAll(line);
                    line.clear();
                }
            }
            line.add(item);
        }
        line.sort(along);
        ordered.addAll(line);
        return ordered;
    }

    /** {@link #perform(Input, HeldList, Pick, BufferedImage)} of an input at its place, in no list, its first copy. */
    default boolean perform(Input input, BufferedImage frame) {
        return perform(input, null, null, frame);
    }

    /**
     * Does {@code input} on {@code frame}: a key pressed; an area scrolled once over a member that shows (the middle
     * of its band when none does); a button found, in any look but a disabled one, and pressed by its gesture, or
     * dragged to its drop when that is on the frame too. A member of
     * {@code list} not showing is scrolled to first: the list's scroll is done over a member that shows, up to its
     * {@link Scroll#most} times each way, the game looked at again once the list holds still. A scroll after which
     * no member moved a quarter of the list's step met its end, and the scroll turns the other way once: the
     * members' places say it, never the pixels,
     * since a list may sit over a moving fight. False when the button is not there or greyed out, and nothing but
     * those scrolls was done.
     *
     * <p>A repeated button is pressed on the copy {@code pick} names; {@link Pick#each} presses every copy the frame
     * shows but a disabled one, the game let settle between them ({@link Wait#settled}), last to first along its
     * order: a card claimed and gone shifts the ones after it, never one still to press. False for that one when no
     * copy was pressed.
     *
     * <p>A {@link Custom} runs its method here, on this thread. A reach that runs none of the bot
     * ({@link #runsBotCode}) answers false, nothing done.
     */
    default boolean perform(Input input, HeldList list, Pick pick, BufferedImage frame) {
        return perform(input, list, null, pick, frame);
    }

    /**
     * {@link #perform(Input, HeldList, Pick, BufferedImage)}, a button that {@code area} places in its content walked
     * to its place first when it does not show ({@link #inArea}); {@code area} null for a button no area places.
     */
    default boolean perform(Input input, HeldList list, Scrolling area, Pick pick, BufferedImage frame) {
        return switch (input) {
            case Custom custom -> {
                if (custom.method() == null || !runsBotCode()) yield false;
                custom.method().run();
                yield true;
            }
            case Hotkey hotkey -> {
                keys(hotkey.combo());
                yield true;
            }
            case Button words when words.by() instanceof Finder.Words(Caption caption) -> {
                Optional<Rect> place = textOrNone(caption, frame);
                place.ifPresent(at -> press(pointOn(at), words.gesture(), words.holdTime()));
                yield place.isPresent();
            }
            // A text field is pressed as its button, typing kept.
            case TextField field -> perform(field.button(), list, area, pick, frame);
            // An area is scrolled to one of its parts by the walk; as a way of its own (a page swiped to the next), it
            // is scrolled over a picture it holds.
            case Scrolling scrolled -> {
                if (scrolled.members().isEmpty() || !scrolled.scroll().moves()) yield false;
                HeldList held = HeldList.of(scrolled);
                Point over = over(held, members(held, frame), null, frame);
                if (over == null) yield false;
                scroll(over, scrolled.scroll());
                yield true;
            }
            case Button button -> {
                if (button.repeats() && pick != null && pick.mode() == Pick.Mode.EACH) {
                    yield performEach(button, list, pick, frame);
                }
                BufferedImage on = inArea(button, area, list, pick, frame);
                Optional<Seen> seen = inView(button, list, pick, on);
                if (seen.isEmpty() || seen.get().state().blocks()) yield false;
                yield press(button, seen.get().place(), on);
            }
        };
    }

    /**
     * {@code frame}, or the frame once the surveyed {@code area} that places {@code button} ({@link Scrolling#places})
     * is walked to its place when it does not show yet (2026-11-28): jumped to its view in an area of views
     * ({@link AreaViews}, 2026-12-08), scrolled over the stitched content otherwise ({@link AreaWalk}); {@code frame}
     * when it shows, {@code area} is null or places it nowhere, or the walk could not bring it. {@code list} and
     * {@code pick} are how it is seen, null for none.
     */
    default BufferedImage inArea(Button button, Scrolling area, HeldList list, Pick pick, BufferedImage frame) {
        // A pick chooses among copies the walk cannot tell apart: its one place is the surveyed copy's. The first copy,
        // which a way through an edge picks when it names none, is the button itself.
        if (area == null || pick != null && !pick.equals(Pick.first()) || !area.isViewed() && !area.isMapped()) {
            return frame;
        }
        Optional<Inside> in = area.placeOf(button.element(), button.picture());
        if (in.isEmpty() || seen(button, list, pick, frame).isPresent()) return frame;
        if (in.get().inView()) {
            Map<AreaSurvey.View, BufferedImage> views = views(area);
            return AreaViews.to(this, area, in.get(), frame, views, button.picture()).orElse(frame);
        }
        return content(area).flatMap(whole -> AreaWalk.to(this, area, in.get(), frame, whole)).orElse(frame);
    }

    /**
     * Every view a survey saved of {@code area}, by its column and row, read as a run reads a picture; a view whose
     * picture is missing or does not read is left out, and none when the area has no views.
     */
    default Map<AreaSurvey.View, BufferedImage> views(Scrolling area) {
        Map<AreaSurvey.View, BufferedImage> views = new LinkedHashMap<>();
        if (!area.isViewed()) return views;
        for (int c = 0; c < area.columns(); c++) {
            for (int r = 0; r < area.rows(); r++) {
                try {
                    Mat mat = TemplateCache.load(area.viewFile(c, r));
                    try {
                        views.put(new AreaSurvey.View(c, r), TemplateCache.image(mat));
                    } finally {
                        mat.release();
                    }
                } catch (RuntimeException missing) {
                    // A short last row has no picture for its empty cells.
                }
            }
        }
        return views;
    }

    /**
     * The whole content a survey saved of {@code area}, read as a run reads a picture; empty when it was not surveyed
     * or the picture does not read.
     */
    default Optional<BufferedImage> content(Scrolling area) {
        if (!area.isMapped()) return Optional.empty();
        try {
            Mat mat = TemplateCache.load(area.content());
            try {
                return Optional.of(TemplateCache.image(mat));
            } finally {
                mat.release();
            }
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    /** {@link #perform} of a repeated button on every copy. */
    private boolean performEach(Button button, HeldList list, Pick pick, BufferedImage frame) {
        BufferedImage on = frame;
        if (seen(button, list, pick, frame).isEmpty()) {
            // Scrolled to, the copies are read off the list as it now stands.
            if (inView(button, list, pick, frame).isEmpty()) return false;
            Optional<BufferedImage> now = look();
            if (now.isEmpty()) return false;
            on = now.get();
        }
        boolean any = false;
        BufferedImage last = on;    // the game before the last press, then once it settled after it
        for (Seen copy : copies(button, list, pick.order(), on).reversed()) {
            if (copy.state().blocks()) continue;
            if (any) {
                Optional<BufferedImage> settled = Wait.settled(this, last, CLICK_SETTLE_MS, nowMs() + Wait.SETTLE_MS);
                if (Thread.currentThread().isInterrupted()) return true;
                // No look in the wait: a fresh one, never the frame from before the last press.
                last = settled.isPresent() ? settled.get() : look().orElse(on);
            }
            // A drag after the first is let go where its drop is now: the last one may have filled the slot it found.
            BufferedImage drops = any && button.isDrag() ? last : on;
            any |= press(button, copy.place(), drops);
        }
        return any;
    }

    /**
     * {@code button} on {@code frame}, or once {@code list} is scrolled to it, as {@link #perform} scrolls; empty when
     * neither way brought it. Nothing but scrolls is done: the assistant's try_input brings a member into view by it
     * before clicking it as a run would.
     */
    default Optional<Seen> inView(Button button, HeldList list, Pick pick, BufferedImage frame) {
        Optional<Seen> seen = seen(button, list, pick, frame);
        Optional<Seen> in = seen.isPresent() || list == null || !list.scroll().moves()
                ? seen : scrolledTo(button, list, pick, frame);
        in.ifPresent(at -> told(at.place()));
        return in;
    }

    /**
     * Tells the run's watchers that a button the walk is about to press shows at {@code place} on the frame it read:
     * a text field, a node or a copy is found by no picture search that tells its finds. Nothing by default.
     */
    default void told(Rect place) {}

    /** Tells the run's watchers that {@code at} was pressed by something other than {@link #press}. Nothing by default. */
    default void toldPressed(Point at) {}

    /** Tells the run's watchers that the area {@code place} of the frame was read for its text or number. Nothing by default. */
    default void toldRead(Rect place) {}

    /**
     * {@code button} once {@code list} is scrolled to it; empty when neither way brought it. The way back gets the
     * scrolls the first way took on top of its own, so it searches as far past the start as the first did.
     */
    private Optional<Seen> scrolledTo(Button button, HeldList list, Pick pick, BufferedImage frame) {
        Map<String, Rect> members = members(list, frame);
        // Scrolled past every member, the wheel stays where the last one showed: a point in the list. With none
        // showing yet (scrolled to an end of icons the list does not name), it turns over the middle of the band.
        Point over = null;
        BufferedImage on = frame;
        Scroll scroll = list.scroll();
        int done = 0;
        boolean first = true;
        boolean shown = !members.isEmpty();
        for (Scroll way : List.of(scroll, scroll.back())) {
            int most = scroll.most() + done;
            done = 0;
            int blind = 0;
            for (int i = 0; i < most; i++) {
                over = over(list, members, over, on);
                if (over == null) return Optional.empty();
                scroll(over, way);
                done++;
                Optional<Settled> next = settled(list, members);
                if (next.isEmpty()) return Optional.empty();
                on = next.get().frame();
                Optional<Seen> seen = seen(button, list, pick, on);
                if (seen.isPresent()) return seen;
                Map<String, Rect> now = next.get().members();
                boolean end = !now.isEmpty() && still(members, now, endPx(scroll));
                // No member shown yet, the first way: an end of icons the list does not name, scrolled further in.
                shown |= !now.isEmpty();
                blind = shown ? 0 : blind + 1;
                members = now;
                if (end || first && blind >= BLIND_SCROLLS) break;
            }
            first = false;
        }
        return Optional.empty();
    }

    /** A frame of a list that held still, and where its members show on it. */
    record Settled(BufferedImage frame, Map<String, Rect> members) {
    }

    /**
     * {@code list} once it holds still after a scroll: looked at every {@link #poll} until two looks in a row show its
     * members at the same places, for up to its scroll's {@link Scroll#settle}. Members still where they were
     * {@code before} the scroll are looked at to the end of that time: a game may start gliding late, and only then
     * is the list at its end. Empty when the game could not be captured or the wait was stopped.
     */
    private Optional<Settled> settled(HeldList list, Map<String, Rect> before) {
        Scroll scroll = list.scroll();
        long until = nowMs() + scroll.settle().toMillis();
        long poll = poll(scroll);
        Settled last = null;
        while (true) {
            pause(poll);
            Optional<BufferedImage> frame = look();
            if (frame.isEmpty() || Thread.currentThread().isInterrupted()) return Optional.empty();
            Settled now = new Settled(frame.get(), members(list, frame.get()));
            boolean held = last != null && still(last.members(), now.members())
                    && (before.isEmpty() || !still(before, now.members(), endPx(scroll)));
            if (held || nowMs() >= until) return Optional.of(now);
            last = now;
        }
    }

    /** How long between two looks at a list settling: a sixth of its settle, within {@link #MEASURE_MS} and 400 ms. */
    static long poll(Scroll scroll) {
        return Math.clamp(scroll.settle().toMillis() / 6, MEASURE_MS, SCROLL_SETTLE_MS);
    }

    /**
     * How little a member may move on a scroll for the list to be at its end: a quarter of its measured
     * {@link Scroll#step}, so a game that bounces a few pixels at its end is not taken for one still scrolling;
     * {@link #STILL_PX} for a list not measured yet.
     */
    static int endPx(Scroll scroll) {
        return Math.max(STILL_PX, scroll.step() / 4);
    }

    /**
     * {@code list} scrolled once by its own scroll, over a member {@code frame} shows, and timed: how far its members
     * moved and how long they took to hold still (two calm looks in a row), looked at every {@link #MEASURE_MS} for
     * up to its {@link Scroll#settle} or {@link Scroll#SETTLE}, the longer. The scroll answered has that
     * {@link Scroll#step} and a settle of half as long again plus 200 ms, rounded up to 100 ms: a list is judged by
     * its own speed, with room for a slow frame. Empty when no member shows, none shows both before and after, nothing
     * moved (an end), or the game could not be captured; the list stays scrolled either way. Discovery measures a
     * list by it.
     */
    default Optional<Scroll> measure(HeldList list, BufferedImage frame) {
        Scroll scroll = list.scroll();
        if (!scroll.moves()) return Optional.empty();
        Map<String, Rect> before = members(list, frame);
        if (before.isEmpty()) return Optional.empty();
        long start = nowMs();
        long until = start + Math.max(scroll.settle().toMillis(), Scroll.SETTLE.toMillis());
        scroll(before.values().iterator().next().center(), scroll);
        Map<String, Rect> last = null;
        long movedAt = start;
        int calm = 0;
        while (true) {
            pause(MEASURE_MS);
            Optional<BufferedImage> look = look();
            if (look.isEmpty() || Thread.currentThread().isInterrupted()) return Optional.empty();
            Map<String, Rect> now = members(list, look.get());
            long at = nowMs();
            // Two calm looks in a row: an eased glide moves under STILL_PX in one look near its end.
            if (last != null && still(last, now) && !still(before, now)) {
                if (++calm >= 2) break;
            } else {
                calm = 0;
                movedAt = at;
            }
            if (at >= until) return Optional.empty();
            last = now;
        }
        List<Integer> moved = new ArrayList<>();
        for (Map.Entry<String, Rect> was : before.entrySet()) {
            Rect to = last.get(was.getKey());
            if (to == null) continue;
            Point a = was.getValue().center();
            Point b = to.center();
            moved.add(Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y())));
        }
        // No member seen both before and after (a scroll that carries them all out of view): how far is not known.
        if (moved.isEmpty()) return Optional.empty();
        int step = moved.stream().sorted().toList().get(moved.size() / 2);
        long took = movedAt - start;
        long settle = (took * 3 / 2 + 200 + 99) / 100 * 100;
        return Optional.of(scroll.step(step).settle(Duration.ofMillis(settle)));
    }

    /**
     * Where {@code list} is scrolled over on {@code frame}: the middle of its app's list, found in the tree; else a
     * member of {@code shown}, else {@code last}, where the last one showed, else the middle of its band. Null when
     * there is none of these.
     */
    private Point over(HeldList list, Map<String, Rect> shown, Point last, BufferedImage frame) {
        if (list.scroll().in() != null) {
            Element in = list.scroll().in();
            return onlyOne(in, elements(in, frame)).map(node -> ElementMatch.place(node).center()).orElse(null);
        }
        if (!shown.isEmpty()) return shown.values().iterator().next().center();
        if (last != null) return last;
        Rect band = band(list);
        return band == null ? null : band.center();
    }

    /**
     * Where each member of {@code list} that shows is on {@code frame}, by its id, in the list's order. A list
     * scrolled {@link Scroll#in in} an app's list has what that list holds as its members, read from the tree: each
     * node in it with an id or words, keyed by them (a copy by its count too), so a scroll that showed nothing new
     * met the list's end.
     */
    private Map<String, Rect> members(HeldList list, BufferedImage frame) {
        if (list.scroll().in() != null) return listed(list.scroll().in(), frame);
        Rect band = band(list);
        Map<String, Rect> found = new LinkedHashMap<>();
        for (ImageTemplate member : list.members()) {
            (band == null ? find(member, frame) : findWithin(member, band, frame))
                    .ifPresent(at -> found.put(member.id(), at));
        }
        return found;
    }

    /**
     * What the node {@code list} finds holds on {@code frame}, as {@link #members} keys a list's members; a list it
     * finds more than once {@link #stop stops}, as an input does.
     */
    private Map<String, Rect> listed(Element list, BufferedImage frame) {
        Map<String, Rect> found = new LinkedHashMap<>();
        Optional<UiNode> one = onlyOne(list, elements(list, frame));
        if (one.isEmpty()) return found;
        Map<String, Integer> copies = new HashMap<>();
        Deque<UiNode> left = new ArrayDeque<>(one.get().children().reversed());
        while (!left.isEmpty()) {
            UiNode node = left.pop();
            node.children().reversed().forEach(left::push);
            if (node.id().isEmpty() && node.text().isEmpty() && node.label().isEmpty()) continue;
            String key = node.id() + "|" + node.text() + "|" + node.label();
            int n = copies.merge(key, 1, Integer::sum);
            found.put(n == 1 ? key : key + "#" + n, ElementMatch.place(node));
        }
        return found;
    }

    /**
     * Whether a member seen both {@code before} and {@code after} moved more than {@link #STILL_PX}: one gone behind a
     * popup or a tooltip is no move.
     */
    static boolean moved(Map<String, Rect> before, Map<String, Rect> after) {
        for (Map.Entry<String, Rect> was : before.entrySet()) {
            Rect now = after.get(was.getKey());
            if (now == null) continue;
            Point a = was.getValue().center();
            Point b = now.center();
            if (Math.abs(a.x() - b.x()) > STILL_PX || Math.abs(a.y() - b.y()) > STILL_PX) return true;
        }
        return false;
    }

    /** Whether the same members show at the same places, to {@link #STILL_PX}: the list did not move. */
    static boolean still(Map<String, Rect> before, Map<String, Rect> after) {
        return still(before, after, STILL_PX);
    }

    /** Whether the same members show, none moved more than {@code px}. */
    static boolean still(Map<String, Rect> before, Map<String, Rect> after, int px) {
        if (!before.keySet().equals(after.keySet())) return false;
        for (Map.Entry<String, Rect> was : before.entrySet()) {
            Point a = was.getValue().center();
            Point b = after.get(was.getKey()).center();
            if (Math.abs(a.x() - b.x()) > px || Math.abs(a.y() - b.y()) > px) return false;
        }
        return true;
    }

    /**
     * Where {@code list}'s members are looked for: the box around their places where they were cut, grown by the
     * largest of them, so a member shifted a slot or two is still in it. Null for no list, or members with no place:
     * anywhere.
     */
    static Rect band(HeldList list) {
        if (list == null) return null;
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        int bottom = Integer.MIN_VALUE;
        int grow = 0;
        for (ImageTemplate member : list.members()) {
            Rect at = member.place();
            if (at == null) continue;
            left = Math.min(left, at.x());
            top = Math.min(top, at.y());
            right = Math.max(right, at.x() + at.width());
            bottom = Math.max(bottom, at.y() + at.height());
            grow = Math.max(grow, Math.max(at.width(), at.height()));
        }
        if (grow == 0) return null;
        return new Rect(left, top, right - left, bottom - top).expand(grow);
    }
}
