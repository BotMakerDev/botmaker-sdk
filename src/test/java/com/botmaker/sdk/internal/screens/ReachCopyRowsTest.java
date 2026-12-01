// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.bot.params.Param;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A picture game's rows: each copy of a picture one row of a shape, its fields read from that copy alone. */
class ReachCopyRowsTest {

    private static final ImageTemplate CARD = new ImageTemplate("images/friend_card.png");
    private static final ImageTemplate CROWN = new ImageTemplate("images/crown.png");
    private static final int BRAVE = 0x0000FF;
    private static final int CHROME = 0xFF0000;
    private static final int UNREADABLE = 0x00FF00;

    /** A friend's card: the name under it, read by OCR, and the level right of it, read by digits. */
    record Friend(String name, int level) {}

    private static final Readout FRIENDS = Readout.each(CARD).fields(
            ShapeField.of(Friend::name, Readout.text(Area.of(CARD, 0, 1, 1, 0.5))),
            ShapeField.of(Friend::level, Readout.digits(Area.of(CARD, 1, 0, 0.5, 1), new DigitSet("digits/level"))));

    /** The test's choice: the friend the person running the bot names. */
    @Param
    public static class Chosen {
        static String friend;

        public String friend() {
            return friend;
        }
    }

    /**
     * Two friend cards, found bottom first: Brave's at the top, Chrome's under it. Each name is painted its own colour,
     * which OCR reads as the name; the digits right of a card read 7 at the top, 12 below.
     */
    private static final class Game implements Reach {
        final BufferedImage frame = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB);
        final List<Rect> copies = List.of(new Rect(10, 200, 100, 40), new Rect(10, 20, 100, 40));
        final List<String> done = new ArrayList<>();
        long now;

        Game(int top, int bottom) {
            paint(new Rect(10, 60, 100, 20), top);
            paint(new Rect(10, 240, 100, 20), bottom);
        }

        private void paint(Rect box, int rgb) {
            for (int x = box.x(); x < box.x() + box.width(); x++) {
                for (int y = box.y(); y < box.y() + box.height(); y++) frame.setRGB(x, y, rgb);
            }
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(frame);
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage on) {
            return findAll(picture, on).stream().findFirst();
        }

        @Override
        public List<Rect> findAll(ImageTemplate picture, BufferedImage on) {
            return picture.id().equals(CARD.id()) ? copies : List.of();
        }

        @Override
        public List<TextResult> read(BufferedImage image) {
            int rgb = image.getRGB(0, 0) & 0xFFFFFF;
            if (rgb == UNREADABLE) throw new TextUnread(new IllegalStateException("no OCR"));
            String text = rgb == BRAVE ? "Brave" : rgb == CHROME ? "Chrome" : "";
            return text.isEmpty() ? List.of()
                    : List.of(new TextResult(text, new Rect(0, 0, 1, 1), 90, TextResult.Level.LINE));
        }

        @Override
        public OptionalLong number(DigitSet digits, Rect area, BufferedImage on) {
            return OptionalLong.of(area.y() < 100 ? 7 : 12);
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            done.add("tap " + at.x() + "," + at.y());
        }

        @Override
        public void keys(Combo combo) {
            done.add("keys");
        }

        @Override
        public void type(String text, boolean clears, boolean submits) {
            done.add("type " + text);
        }

        @Override
        public void scroll(Point at, int notches) {
            done.add("wheel");
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            done.add("drag");
        }

        @Override
        public long nowMs() {
            return now;
        }

        @Override
        public void pause(long ms) {
            now += ms;
        }
    }

    @Test
    void eachCopyIsARowReadInItsOwnPlace() {
        Game game = new Game(BRAVE, CHROME);
        assertEquals(List.of(new Friend("Brave", 7), new Friend("Chrome", 12)), game.rows(FRIENDS, game.frame),
                "the top copy first, each field read from its own copy");
        assertEquals(game.rows(FRIENDS, game.frame), game.readings(FRIENDS, game.frame), "a fact takes every row");
        assertEquals(Optional.empty(), game.readout(FRIENDS, game.frame), "a row is never read as text");
        Game blurred = new Game(UNREADABLE, CHROME);
        assertEquals(List.of(new Friend("", 7), new Friend("Chrome", 12)), blurred.rows(FRIENDS, blurred.frame),
                "a name OCR could not read is blank, its row kept");
    }

    /** A number of another kind than int reads as its zero when unread, a long as the digits it shows. */
    record Score(long points, double ratio, String name) {}

    @Test
    void aRowOfAnyNumberIsBuilt() {
        assertEquals(new Score(1200, 0, "Brave"), RowShapes.build(Score.class,
                Map.of("points", Optional.of("1,200"), "name", Optional.of("Brave"))));
        assertEquals(new Score(0, 0, ""), RowShapes.build(Score.class, Map.of()));
    }

    @Test
    void aFieldOfEachCopyIsAnAreaOfItsPicture() {
        assertThrows(IllegalArgumentException.class, () -> Readout.each(CARD)
                .fields(ShapeField.of(Friend::name, Readout.text(Area.of(CROWN, 0, 1, 1, 1)))), "another picture's area");
        assertThrows(IllegalArgumentException.class, () -> Readout.each(CARD)
                .fields(ShapeField.of(Friend::name, Readout.element(Element.byId("name")))), "a tree's element");
        assertThrows(IllegalArgumentException.class, () -> Readout.each(null));
        assertEquals("each " + CARD.id() + ", each row in 2 fields", FRIENDS.label());
    }

    /** The test's dealt account, whose login names the row. */
    @Param
    public static class Dealt {
        static Account account = Account.none();

        public Account account() {
            return account;
        }
    }

    /** A part of a record parameter picks a row, Account::login the dealt account's (2026-12-01). */
    @Test
    void aPartOfTheDealtAccountPicksItsRow() {
        Game game = new Game(BRAVE, CHROME);
        Pick named = Pick.where(Friend::name, Account::login);
        ParamsMemory.groups(List.of(Dealt.class));
        try {
            Dealt.account = Account.of("", "Chrome");
            assertEquals(Optional.of(Pick.nth(2, Order.NORTH)), game.where(named, FRIENDS, game.frame));
        } finally {
            Dealt.account = Account.none();
            ParamsMemory.groups(List.of());
        }
    }

    @Test
    void aCopyIsPressedByAFieldsValue() {
        Game game = new Game(BRAVE, CHROME);
        Button card = Button.of(CARD).repeated();
        ScreenGraph graph = ScreenGraph.of(Map.of("FRIENDS", new MapScreen(Setup.named("Friends"),
                Map.of("friend", card), Map.of("friends", FRIENDS))));
        Pick named = Pick.where(Friend::name, Chosen::friend);
        ParamsMemory.groups(List.of(Chosen.class));
        try {
            Chosen.friend = "Chrome";
            assertEquals(Optional.of(Pick.nth(2, Order.NORTH)), game.where(named, FRIENDS, game.frame));
            ScreenWalk.Press pressed = new ScreenWalk(graph, game, 100, null).press("FRIENDS", "friend", named);
            assertEquals(List.of("tap 60,220"), game.done, "Chrome's card is pressed: " + pressed);

            game.done.clear();
            Chosen.friend = "Safari";
            ScreenWalk.Press absent = new ScreenWalk(graph, game, 100, null).press("FRIENDS", "friend", named);
            assertEquals(Pressed.Result.ABSENT, absent.result(), absent.toString());
            assertEquals(List.of(), game.done, "no card holds Safari: nothing is pressed");

            Chosen.friend = "Chrome";
            Button greyed = Button.of(CARD).repeated().looks(List.of(Look.of(CROWN, State.DISABLED)));
            ScreenGraph twoLooks = ScreenGraph.of(Map.of("FRIENDS", new MapScreen(Setup.named("Friends"),
                    Map.of("friend", greyed), Map.of("friends", FRIENDS))));
            assertEquals(Pressed.Result.NOT_NOW, new ScreenWalk(twoLooks, game, 100, null)
                    .press("FRIENDS", "friend", named).result(), "its other look's copies are no rows");
        } finally {
            Chosen.friend = null;
            ParamsMemory.groups(List.of());
        }
    }
}
