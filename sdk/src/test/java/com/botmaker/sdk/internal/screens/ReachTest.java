// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.stream.Collectors;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A member of a list: found anywhere along it, and scrolled to over a sibling while it is not there; the copies of a
 * repeated button, picked along an order.
 */
class ReachTest {

    /** A picture cut at {@code slot} of the column: 100 px apart down from y 100. */
    private static ImageTemplate member(String id, int slot) {
        return new ImageTemplate("images/" + id + ".png").at(new Rect(10, 100 + 100 * slot, 80, 80));
    }

    private static final ImageTemplate TAVERN = member("tavern", 0);
    private static final ImageTemplate ARENA = member("arena", 1);
    private static final ImageTemplate CAMPAIGN = member("campaign", 2);
    private static final ImageTemplate MACHINES = member("war_machines", 5);
    private static final HeldList COLUMN = new HeldList(Scroll.wheel(-1), List.of(TAVERN, ARENA, CAMPAIGN, MACHINES));

    /**
     * A column of icons, six slots in view: each icon at its slot less how far the column is scrolled, a notch down
     * scrolling it one slot, never past its ends. Time is counted, not waited.
     */
    private static class Column implements Reach {
        final Map<String, Integer> slots;
        final int end;
        final List<String> done = new ArrayList<>();
        final List<Point> wheel = new ArrayList<>();
        int scrolled;
        long now;

        Column(Map<String, Integer> slots, int end) {
            this.slots = slots;
            this.end = end;
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            Integer slot = slots.get(picture.id());
            if (slot == null || slot - scrolled < 0 || slot - scrolled > 5) return Optional.empty();
            return Optional.of(new Rect(10, 100 + 100 * (slot - scrolled) + bounce, 80, 80));
        }

        /** How far the icons sit off their slots: a column that bounces at its end. */
        int bounce;

        /** A drag up by a slot's height scrolls it one slot on, as a notch down does. */
        @Override
        public void drag(Point from, Point to, Duration time) {
            done.add("drag " + (to.y() - from.y()));
            wheel.add(from);
            scrolled = Math.clamp(scrolled - (to.y() - from.y()) / 100, 0, end);
        }

        /** A click as {@code click <y>}, another gesture by its id, a hold with its time. */
        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            done.add((gesture == Gesture.CLICK ? "click" : gesture.id()) + " " + at.y()
                    + (gesture == Gesture.HOLD ? " " + hold.toMillis() : ""));
        }

        /** Keys together as {@code key CTRL+S}, a hold with its time. */
        @Override
        public void keys(Combo combo) {
            done.add("key " + combo.keys().stream().map(Key::name).collect(Collectors.joining("+"))
                    + (combo.hold().isZero() ? "" : " " + combo.hold().toMillis()));
        }

        /** Typing as {@code type "text"}, after {@code clear} and before {@code enter} when they are asked. */
        @Override
        public void type(String text, boolean clears, boolean submits) {
            if (clears) done.add("clear");
            done.add("type \"" + text + "\"");
            if (submits) done.add("enter");
        }

        @Override
        public void scroll(Point at, int notches) {
            done.add("scroll " + notches);
            wheel.add(at);
            scrolled = Math.clamp(scrolled - notches, 0, end);
        }

        @Override
        public long nowMs() {
            return now;
        }

        @Override
        public void pause(long ms) {
            now += ms;
        }

        boolean press(ImageTemplate picture, HeldList list) {
            return perform(Button.of(picture), list, null, look().orElseThrow());
        }
    }

    /** {@link #COLUMN}, scrolled by {@code scroll}. */
    private static HeldList scrolled(Scroll scroll) {
        return new HeldList(scroll, COLUMN.members());
    }

    @Test
    void aMemberIsFoundAtAnotherSlotOfItsList() {
        // Cut at the third slot; an icon above it came, so it shows at the fourth.
        Column column = new Column(Map.of("tavern", 0, "campaign", 3), 0);
        assertTrue(column.press(CAMPAIGN, COLUMN));
        assertEquals(List.of("click 440"), column.done);
    }

    @Test
    void aMemberOutOfViewIsScrolledToOverASiblingThatShows() {
        Column column = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 8), 4);
        assertTrue(column.press(MACHINES, COLUMN));
        // Slot 8 is the sixth in view after three notches down: 100 + 100 * 5, centred.
        assertEquals(List.of("scroll -1", "scroll -1", "scroll -1", "click 640"), column.done);
        assertTrue(column.wheel.stream().allMatch(at -> at.x() == 50), "the wheel turns over a member");
        assertEquals(3 * 2 * Reach.SCROLL_SETTLE_MS, column.now, "each scroll is looked at until it holds still");
    }

    /** A column that glides on for a while after each notch is judged once it stops, never mid-way (Firestone). */
    @Test
    void aListIsJudgedOnceItHoldsStill() {
        Column gliding = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 8), 4) {
            int owed;

            @Override
            public void scroll(Point at, int notches) {
                done.add("scroll " + notches);
                owed -= notches;
            }

            @Override
            public void pause(long ms) {
                super.pause(ms);
                // Each look after the first moves it one slot more, until it has moved as far as it was scrolled.
                if (owed != 0) {
                    int step = Integer.signum(owed);
                    int next = Math.clamp(scrolled + step, 0, end);
                    owed = next == scrolled ? 0 : owed - step;
                    scrolled = next;
                }
            }
        };
        gliding.scrolled = 4;
        assertTrue(gliding.press(TAVERN, scrolled(Scroll.wheel(-3))), gliding.done.toString());
        assertEquals(List.of("scroll -3", "scroll 3", "scroll 3", "click 140"), gliding.done);
    }

    /** A column that starts moving only a second after the wheel turns is not taken for one at its end. */
    @Test
    void aListThatMovesLateIsNotTakenForItsEnd() {
        Column late = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 8), 4) {
            int owed;
            long at;

            @Override
            public void scroll(Point at, int notches) {
                done.add("scroll " + notches);
                owed -= notches;
                this.at = now;
            }

            @Override
            public void pause(long ms) {
                super.pause(ms);
                if (owed != 0 && now - at > 1000) {
                    scrolled = Math.clamp(scrolled + owed, 0, end);
                    owed = 0;
                }
            }
        };
        late.scrolled = 2;
        assertTrue(late.press(TAVERN, COLUMN), late.done.toString());
        // Down to the end (two slots), then up four to the top: no scroll is judged before the column moved.
        assertEquals(List.of("scroll -1", "scroll -1", "scroll -1", "scroll 1", "scroll 1", "scroll 1", "scroll 1",
                "click 140"), late.done);
    }

    /** Scrolled to its end before the run looked: no member moved, so the scroll turns back up (Home's column). */
    @Test
    void aListAtItsEndIsScrolledTheOtherWay() {
        Column column = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 8), 4);
        column.scrolled = 4;
        assertTrue(column.press(TAVERN, COLUMN));
        assertEquals(List.of("scroll -1", "scroll 1", "scroll 1", "scroll 1", "scroll 1", "click 140"),
                column.done);
    }

    /** Scrolled to an end of icons the list does not name: no member shows, so the wheel turns over its band. */
    @Test
    void aListShowingNoMemberIsScrolledOverItsBand() {
        Column column = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2), 8);
        column.scrolled = 8;
        assertTrue(column.press(TAVERN, COLUMN), column.done.toString());
        // Three blind scrolls down turn it back; eight up bring the tavern.
        assertEquals(Reach.BLIND_SCROLLS + 8 + 1, column.done.size(), column.done.toString());
        assertEquals(new Point(50, 390), column.wheel.getFirst(), "the middle of the band the members were cut in");
        assertEquals("click 140", column.done.getLast());
    }

    @Test
    void aMemberNeitherWayBringsIsGivenUpOn() {
        Column column = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2), 4);
        assertFalse(column.press(MACHINES, COLUMN));
        // Down all its scrolls: past every member no end shows. Then up: four and the one that met the top.
        assertEquals(Scroll.MOST + 5, column.done.size(), column.done.toString());
        assertTrue(column.done.stream().allMatch(d -> d.startsWith("scroll")));

        // Past every member, the wheel stays where the last one showed; a list with no end below is given up on:
        // all its scrolls down, as many back up, and the one that met the top.
        Column endless = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2), 100);
        assertFalse(endless.press(MACHINES, COLUMN));
        assertEquals(2 * Scroll.MOST + 1, endless.done.size(), endless.done.toString());
    }

    /** The way back searches as far past the start as the first way went: back to the start, then on past it. */
    @Test
    void theWayBackGoesPastWhereTheSearchBegan() {
        ImageTemplate far = member("far", 5);
        HeldList list = new HeldList(Scroll.wheel(-1), List.of(TAVERN, ARENA, CAMPAIGN, far));
        Column column = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "far", 8), 100);
        column.scrolled = 6;
        assertTrue(column.press(TAVERN, list), column.done.toString());
        // Eight down, no end met; then fourteen up, from 14 to 0, eight of them past the start.
        assertEquals(Scroll.MOST + 14 + 1, column.done.size());
        assertEquals("click 140", column.done.getLast());
    }

    /** A list measured fast is looked at sooner after each scroll: a sixth of its settle, from 100 ms. */
    @Test
    void aFastListIsLookedAtSooner() {
        Column column = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 8), 4);
        HeldList fast = scrolled(Scroll.wheel(-1).settle(Duration.ofMillis(300)));
        assertTrue(column.press(MACHINES, fast));
        assertEquals(List.of("scroll -1", "scroll -1", "scroll -1", "click 640"), column.done);
        assertEquals(3 * 2 * Reach.MEASURE_MS, column.now);
    }

    /**
     * A list measured slow is let start late: one that moves only 3.5 s after the wheel is taken for at its end
     * at the SDK's 3 s, and found at its own 5 s.
     */
    @Test
    void aSlowStripIsWaitedForByItsOwnSettle() {
        class Late extends Column {
            int owed;
            long at;

            Late() {
                super(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 8), 4);
            }

            @Override
            public void scroll(Point at, int notches) {
                done.add("scroll " + notches);
                owed -= notches;
                this.at = now;
            }

            @Override
            public void pause(long ms) {
                super.pause(ms);
                if (owed != 0 && now - at > 3500) {
                    scrolled = Math.clamp(scrolled + owed, 0, end);
                    owed = 0;
                }
            }
        }
        Late slow = new Late();
        assertTrue(slow.press(MACHINES, scrolled(Scroll.wheel(-1).settle(Duration.ofSeconds(5)))),
                slow.done.toString());
        assertEquals(List.of("scroll -1", "scroll -1", "scroll -1", "click 640"), slow.done);

        Late hurried = new Late();
        hurried.press(MACHINES, COLUMN);
        assertEquals("scroll 1", hurried.done.get(1), "judged at its end before it moved: turned the other way");
    }

    /** A drag list is dragged from a member the way its members go, and the other way back. */
    @Test
    void aDragListIsDraggedFromAMember() {
        Column column = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 8), 4);
        HeldList dragged = scrolled(Scroll.drag(Order.NORTH, 100, Duration.ofMillis(300)));
        assertTrue(column.press(MACHINES, dragged));
        assertEquals(List.of("drag -100", "drag -100", "drag -100", "click 640"), column.done);
        assertTrue(column.wheel.stream().allMatch(at -> at.x() == 50), "dragged from a member");

        column.done.clear();
        assertTrue(column.press(TAVERN, dragged));
        // One drag on to its end, one that met it, then back four to the top.
        assertEquals(List.of("drag -100", "drag -100", "drag 100", "drag 100", "drag 100", "drag 100", "click 140"),
                column.done);
    }

    /** At its end a column bouncing 10 px is at its end by its step; by the SDK's 4 px it seems to move on. */
    @Test
    void anEndIsJudgedByTheStripsStep() {
        class Bouncing extends Column {
            Bouncing() {
                super(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 8), 4);
                scrolled = 4;
            }

            @Override
            public void scroll(Point at, int notches) {
                int was = scrolled;
                super.scroll(at, notches);
                bounce = scrolled == was ? 10 - bounce : 0;
            }
        }
        Bouncing measured = new Bouncing();
        assertTrue(measured.press(TAVERN, scrolled(Scroll.wheel(-1).step(100))), measured.done.toString());
        assertEquals(List.of("scroll -1", "scroll 1", "scroll 1", "scroll 1", "scroll 1", "click 140"),
                measured.done);

        Bouncing unmeasured = new Bouncing();
        assertTrue(unmeasured.press(TAVERN, COLUMN));
        assertEquals(Scroll.MOST + 4 + 1, unmeasured.done.size(), "every scroll down seemed to move it");
    }

    /** Discovery scrolls a list once and times it: how far its members went, how long they glided. */
    @Test
    void aListIsMeasured() {
        Column column = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 5), 4);
        BufferedImage frame = column.look().orElseThrow();
        // At once: one slot, held still at the first look. 100 ms, half again plus 200, rounded up.
        assertEquals(Optional.of(Scroll.wheel(-1).step(100).settle(Duration.ofMillis(400))),
                column.measure(COLUMN, frame));

        Column gliding = new Column(Map.of("tavern", 0, "arena", 1, "campaign", 2, "war_machines", 5), 4) {
            int owed;

            @Override
            public void scroll(Point at, int notches) {
                owed -= notches;
            }

            @Override
            public void pause(long ms) {
                super.pause(ms);
                if (owed != 0) {
                    scrolled++;
                    owed--;
                }
            }
        };
        // Two slots, one at each look: still from 200 ms; the campaign and the war machines moved 200 px.
        assertEquals(Optional.of(Scroll.wheel(-2).step(200).settle(Duration.ofMillis(500))),
                gliding.measure(scrolled(Scroll.wheel(-2)), frame));

        Column atEnd = new Column(Map.of("tavern", 0, "arena", 1), 0);
        assertEquals(Optional.empty(), atEnd.measure(COLUMN, frame), "nothing moved: no measure");
    }

    /** A scroll that carries every member shown out of view tells nothing of how far it goes: no measure. */
    @Test
    void aListWhoseMembersAllLeaveTheViewIsNotMeasured() {
        Column column = new Column(Map.of("tavern", 0, "arena", 1), 10);
        BufferedImage frame = column.look().orElseThrow();

        assertEquals(Optional.empty(), column.measure(scrolled(Scroll.wheel(-8)), frame),
                "measured 0 px would read as a list at its end");
    }

    @Test
    void aListOfNoNotchesScrollsNothing() {
        Column column = new Column(Map.of("tavern", 0, "war_machines", 8), 4);
        assertFalse(column.press(MACHINES, scrolled(Scroll.wheel(0))));
        assertEquals(List.of(), column.done);
    }

    /** A list tried as an input scrolls once over a member that shows; a hotkey is pressed. */
    @Test
    void aListScrollsOnceOverAMemberAndAHotkeyIsPressed() {
        Column column = new Column(Map.of("arena", 1), 4);
        assertTrue(column.perform(MapFixtures.list(COLUMN.scroll(), COLUMN.members()), column.look().orElseThrow()));
        assertEquals(List.of("scroll -1"), column.done);
        assertEquals(new Point(50, 240), column.wheel.getFirst());
        assertTrue(column.perform(Hotkey.of(Key.ESCAPE), column.look().orElseThrow()));
        assertEquals("key ESCAPE", column.done.getLast());
    }

    /** An area as a way of its own scrolls once over a picture it holds, as a list does; one holding none, never. */
    @Test
    void anAreaScrollsOnceOverAPictureItHolds() {
        Column column = new Column(Map.of("arena", 1), 4);
        Scrolling area = Scrolling.of(Area.ofFrame(0, 0, 1, 1), COLUMN.scroll());
        assertFalse(column.perform(area, column.look().orElseThrow()));
        assertEquals(List.of(), column.done);
        assertTrue(column.perform(area.members(COLUMN.members()), column.look().orElseThrow()));
        assertEquals(List.of("scroll -1"), column.done);
    }

    /** A button whose gesture is a double click is double-clicked at the centre of where it was found. */
    @Test
    void aDoubleButtonIsDoubleClickedAtItsCentre() {
        Column column = new Column(Map.of("arena", 1), 4);
        assertTrue(column.perform(Button.of(ARENA).gesture(Gesture.DOUBLE), column.look().orElseThrow()));
        assertEquals(List.of("double 240"), column.done);
    }

    /** A held button is held its own time, or the default time when it has none. */
    @Test
    void aHoldButtonIsHeldItsDuration() {
        Column column = new Column(Map.of("arena", 1), 4);
        assertTrue(column.perform(Button.of(ARENA).hold(Duration.ofSeconds(2)), column.look().orElseThrow()));
        assertTrue(column.perform(Button.of(ARENA).gesture(Gesture.HOLD), column.look().orElseThrow()));
        assertEquals(List.of("hold 240 2000", "hold 240 " + Button.HOLD_TIME.toMillis()), column.done);
        assertEquals(Button.of(ARENA), Button.of(ARENA).hold(Duration.ofSeconds(2)).gesture(Gesture.CLICK),
                "a click keeps no hold time");
    }

    /** A hotkey of keys together presses them together, held as its combo says. */
    @Test
    void aComboHotkeyPressesItsKeysTogether() {
        Column column = new Column(Map.of(), 4);
        assertTrue(column.perform(Hotkey.of(Combo.of(Key.CTRL, Key.S)), column.look().orElseThrow()));
        assertTrue(column.perform(Hotkey.of(Combo.of(Key.W).held(Duration.ofMillis(500))),
                column.look().orElseThrow()));
        assertEquals(List.of("key CTRL+S", "key W 500"), column.done);
    }

    /**
     * A text field is clicked, given time to take the click, cleared, typed and submitted; one whose body gives its
     * text is only clicked here, where nothing hands it one.
     */
    @Test
    void aFieldIsClickedClearedTypedAndSubmitted() {
        Column column = new Column(Map.of("arena", 1), 4);
        assertTrue(column.perform(Button.of(ARENA).types(Words.of("Dragons")).clearing().submitting(),
                column.look().orElseThrow()));
        assertEquals(List.of("click 240", "clear", "type \"Dragons\"", "enter"), column.done);
        assertEquals(Reach.FIELD_FOCUS_MS, column.now, "the field took the click before the typing");
        column.done.clear();
        assertTrue(column.perform(Button.of(ARENA).types(Words.of("x")), column.look().orElseThrow()));
        assertTrue(column.perform(Button.of(ARENA).typed().submitting(), column.look().orElseThrow()));
        assertEquals(List.of("click 240", "type \"x\"", "click 240"), column.done);
    }

    /** A column on an 800x600 frame whose drags are told by where they go: {@code drag 50,240 to 50,340 in 400}. */
    private static final class Dropping extends Column {
        Dropping(Map<String, Integer> slots) {
            super(slots, 0);
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            done.add("drag " + from.x() + "," + from.y() + " to " + to.x() + "," + to.y() + " in " + time.toMillis());
        }
    }

    /**
     * A drag is pressed on its button and let go on its picture, found on the same frame, or at the centre of its area
     * beside its anchor, in its time; nothing is clicked, and an area whose anchor is not shown drags nowhere.
     */
    @Test
    void aDragGoesFromItsPictureToItsTarget() {
        Dropping column = new Dropping(Map.of("arena", 1, "campaign", 2));
        BufferedImage frame = column.look().orElseThrow();
        assertTrue(column.perform(Button.of(ARENA).dragsOnto(CAMPAIGN), frame));
        // campaign sits at 10,300 (80x80): five of its widths right and half its height down, 100x50.
        assertTrue(column.perform(Button.of(ARENA).dragsInto(MapFixtures.area("campaign", 5, 0.5, 1.25, 0.625))
                .dragTime(Duration.ofMillis(900)), frame));
        assertEquals(List.of("drag 50,240 to 50,340 in 400", "drag 50,240 to 460,365 in 900"), column.done);
        assertFalse(column.perform(Button.of(ARENA).dragsInto(MapFixtures.area("gone", 5, 0, 1, 1)), frame),
                "its anchor not shown: nowhere to let go");
        assertEquals(2, column.done.size());
    }

    /** A drag whose picture is not on the frame is no press: nothing is dragged or clicked. */
    @Test
    void aDragWhoseTargetIsMissingDoesNothing() {
        Dropping column = new Dropping(Map.of("arena", 1));
        assertFalse(column.perform(Button.of(ARENA).dragsOnto(CAMPAIGN), column.look().orElseThrow()));
        assertEquals(List.of(), column.done);
        assertTrue(column.dropOn(Button.of(ARENA), column.look().orElseThrow()).isEmpty(), "a button drags nowhere");
    }

    /**
     * A screen of 800x600 whose areas each read {@code lines}, placed inside the part read; each read's size kept. Its
     * one picture, {@code quests_icon}, shows at 10,200 (80x80).
     */
    private static class Reading extends Column {
        final List<TextResult> lines;
        final List<String> read = new ArrayList<>();

        Reading(List<TextResult> lines) {
            super(Map.of("quests_icon", 1), 0);
            this.lines = lines;
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public List<TextResult> read(BufferedImage image) {
            read.add(image.getWidth() + "x" + image.getHeight());
            return lines;
        }
    }

    /**
     * A text button is pressed by its gesture at the centre of the line that is its words, read only in its area; a
     * line one state on ({@code Claimed}) is not it, and words not read press nothing.
     */
    @Test
    void aTextButtonIsClickedOnItsWords() {
        Reading screen = new Reading(List.of(
                new TextResult("Claimed", new Rect(10, 0, 60, 20), 90f, TextResult.Level.LINE),
                new TextResult(" CLAIM! ", new Rect(10, 30, 60, 20), 90f, TextResult.Level.LINE)));
        BufferedImage frame = screen.look().orElseThrow();
        Area quests = QUESTS;
        Button claim = Button.of(Caption.of(Words.of("Claim"), quests));
        assertTrue(screen.perform(claim, frame));
        assertTrue(screen.perform(claim.hold(Duration.ofMillis(900)), frame));
        assertEquals(List.of("click 240", "hold 240 900"), screen.done);
        assertEquals(List.of("200x100", "200x100"), screen.read, "only the area is read");
        assertFalse(screen.perform(Button.of(Caption.of(Words.of("Collect"), quests)), frame));
        assertFalse(screen.perform(Button.of(Caption.of(Words.of("Claim"), OFF_FRAME)), frame),
                "an area off the frame reads nothing");
        assertFalse(screen.perform(Button.of(Caption.of(Words.of("Claim"), MapFixtures.area("gone", 1, 0, 2, 1))),
                frame), "an area whose anchor is not shown reads nothing");
        assertEquals(2, screen.done.size(), "words not read are not pressed");
    }

    /**
     * A readout of words reads its area alone, every line joined by a space; one of digits reads the number its digit
     * pictures spell in that area; an area off the frame, or beside a picture not shown, reads nothing.
     */
    @Test
    void aReadoutReadsItsAreaOnlyAsWordsOrAsANumber() {
        List<Rect> areas = new ArrayList<>();
        Reading screen = new Reading(List.of(
                new TextResult(" Gold ", new Rect(0, 0, 40, 20), 90f, TextResult.Level.LINE),
                new TextResult("1,250", new Rect(50, 0, 40, 20), 90f, TextResult.Level.LINE))) {
            @Override
            public OptionalLong number(DigitSet digits, Rect area, BufferedImage frame) {
                areas.add(area);
                return OptionalLong.of(1250);
            }
        };
        BufferedImage frame = screen.look().orElseThrow();
        Area gold = QUESTS;
        assertEquals(Optional.of("Gold 1,250"), screen.readout(Readout.text(gold), frame));
        assertEquals(List.of("200x100"), screen.read, "only the area is read");
        assertEquals(Optional.of("1250"), screen.readout(Readout.digits(gold, new DigitSet("digits/gold")), frame));
        assertEquals(List.of(new Rect(100, 200, 200, 100)), areas);
        assertEquals(Optional.empty(), screen.readout(Readout.text(OFF_FRAME), frame));
        assertEquals(Optional.empty(), screen.readout(Readout.text(MapFixtures.area("gone", 1, 0, 2, 1)), frame),
                "its anchor not shown");
        assertEquals(Optional.empty(), new Reading(List.of()).readout(Readout.text(gold), frame), "nothing read");
    }

    /** A read of words that failed is not "nothing shows": the readout says so, and what it shows stays unknown. */
    @Test
    void aReadoutWhoseReadFailedIsUnread() {
        Reading broken = new Reading(List.of()) {
            @Override
            public List<TextResult> read(BufferedImage image) {
                throw new Reach.TextUnread(new IllegalStateException("tesseract failed"));
            }
        };
        BufferedImage frame = broken.look().orElseThrow();
        assertThrows(Reach.TextUnread.class, () -> broken.readout(Readout.text(QUESTS), frame));
    }

    /** 100,200 (200x100) beside {@code quests_icon} at 10,200 (80x80): 1.125 of its widths right, 2.5 by 1.25 of it. */
    private static final Area QUESTS = MapFixtures.area("quests_icon", 1.125, 0, 2.5, 1.25);
    /** Twelve widths right of {@code quests_icon}: past the 800-wide frame. */
    private static final Area OFF_FRAME = MapFixtures.area("quests_icon", 12, 0, 1, 1);

    /** Three Go buttons on a grid of mission cards: two on the top row, one below, found out of reading order. */
    private static final class Cards extends Column {
        final List<Rect> copies = List.of(new Rect(300, 400, 80, 40), new Rect(300, 100, 80, 40),
                new Rect(100, 110, 80, 40));

        Cards() {
            super(Map.of(), 0);
        }

        @Override
        public List<Rect> findAll(ImageTemplate picture, BufferedImage frame) {
            return picture.id().equals("go") ? copies : List.of();
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            done.add("click " + at.x() + "," + at.y());
        }
    }

    /**
     * A look cut wider than its button, a node's card that says Max level, says where the button is by where each was
     * cut (Firestone's Tree I).
     */
    @Test
    void aLookCutElsewhereSaysWhereItsButtonIs() {
        ImageTemplate card = new ImageTemplate("images/card.png").at(new Rect(0, 95, 300, 90));
        Button node = Button.of(TAVERN).looks(List.of(Look.of(card, MapFixtures.MAXED)));
        Column shown = new Column(Map.of(), 0) {
            @Override
            public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
                return picture.id().equals("card") ? Optional.of(new Rect(200, 300, 300, 90)) : Optional.empty();
            }
        };

        Reach.Seen seen = shown.seen(node, shown.look().orElseThrow()).orElseThrow();

        assertEquals(MapFixtures.MAXED, seen.state());
        assertEquals(new Rect(210, 305, 80, 80), seen.place(), "the button's own place, moved as the card was");
    }

    /** A usual picture cut on a maxed card matches it as well as the maxed look: the look tells the state. */
    @Test
    void aLookTiedWithTheUsualPictureTellsTheState() {
        ImageTemplate card = new ImageTemplate("images/card.png").at(new Rect(10, 100, 300, 90));
        Button node = Button.of(TAVERN).looks(List.of(Look.of(card, MapFixtures.MAXED)));
        Column both = new Column(Map.of(), 0) {
            @Override
            public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
                return Optional.of(picture.id().equals("card") ? new Rect(10, 100, 300, 90) : new Rect(10, 100, 80, 80));
            }
        };

        assertEquals(MapFixtures.MAXED, both.seen(node, both.look().orElseThrow()).orElseThrow().state());
        assertEquals(MapFixtures.MAXED, both.copies(node, null, Order.NORTH, both.look().orElseThrow()).getFirst().state());
    }

    /** A learned dim makes the usual look's match Disabled, so it is never pressed; no shade, it is Normal. */
    @Test
    void aLearnedShadeTellsTheStateOfTheUsualLook() {
        Shade dim = new Shade(Shade.Kind.DIM, Shade.Channels.all(0.45), Shade.Channels.all(0), 0, Shade.Cause.GAME,
                State.DISABLED, Shade.Geometry.NONE);
        Column dimmed = new Column(Map.of("tavern", 0), 0) {
            @Override
            public Optional<Shade> shade(ImageTemplate picture, Rect found, BufferedImage frame) {
                return Optional.of(dim);
            }
        };
        Column plain = new Column(Map.of("tavern", 0), 0);
        Button tavern = Button.of(TAVERN);

        assertEquals(State.DISABLED, dimmed.seen(tavern, dimmed.look().orElseThrow()).orElseThrow().state());
        assertFalse(dimmed.press(TAVERN, null), "a dimmed button is never pressed");
        assertEquals(List.of(), dimmed.done);
        assertEquals(State.NORMAL, plain.seen(tavern, plain.look().orElseThrow()).orElseThrow().state());
        Button selected = Button.of(new ImageTemplate("images/arena.png")).looks(List.of(Look.of(TAVERN, State.SELECTED)));
        assertEquals(State.SELECTED, dimmed.seen(selected, dimmed.look().orElseThrow()).orElseThrow().state(),
                "a look cut for a state keeps it");
    }

    private static final Button GO = Button.of(new ImageTemplate("images/go.png")).repeated();

    @Test
    void copiesAreOrderedAlongAnOrder() {
        Cards cards = new Cards();
        Rect topLeft = new Rect(100, 110, 80, 40);
        Rect topRight = new Rect(300, 100, 80, 40);
        Rect below = new Rect(300, 400, 80, 40);
        assertEquals(List.of(topLeft, topRight, below), Reach.readingOrder(cards.copies, r -> r),
                "the top row left to right, then the next row");
        Size frame = new Size(800, 600);
        assertEquals(List.of(below, topLeft, topRight), Reach.ordered(cards.copies, r -> r, Order.SOUTH, frame),
                "the bottom row first");
        assertEquals(List.of(topRight, below, topLeft), Reach.ordered(cards.copies, r -> r, Order.EAST, frame),
                "the right column first, top to bottom");
        assertEquals(List.of(topLeft, topRight, below), Reach.ordered(cards.copies, r -> r, Order.WEST, frame));
        assertEquals(below, Reach.ordered(cards.copies, r -> r, Order.CENTER, frame).getFirst(), "nearest (400, 300)");
        assertEquals(topRight, Reach.ordered(cards.copies, r -> r, Order.NORTH_EAST, frame).getFirst());
        assertEquals(below, Reach.ordered(cards.copies, r -> r, Order.SOUTH_EAST, frame).getFirst());
    }

    @Test
    void aPickClicksThatCopyAlongItsOrder() {
        Cards cards = new Cards();
        assertTrue(cards.perform(GO, null, Pick.nth(2, Order.NORTH), cards.look().orElseThrow()));
        assertEquals(List.of("click 340,120"), cards.done);
        assertFalse(cards.perform(GO, null, Pick.nth(4, Order.NORTH), cards.look().orElseThrow()), "no fourth copy");
        assertTrue(cards.perform(GO, null, Pick.first(Order.SOUTH), cards.look().orElseThrow()));
        assertEquals("click 340,420", cards.done.getLast());
        assertTrue(cards.perform(GO, null, null, cards.look().orElseThrow()), "no pick: the first");
        assertEquals("click 140,130", cards.done.getLast());
        assertEquals(3, cards.done.size());
    }

    @Test
    void eachClicksEveryCopyLettingTheGameSettleBetween() {
        Cards cards = new Cards();
        assertTrue(cards.perform(GO, null, Pick.each(Order.NORTH), cards.look().orElseThrow()));
        assertEquals(List.of("click 340,420", "click 340,120", "click 140,130"), cards.done,
                "last to first: a card claimed and gone shifts none still to press");
        // Nothing on the cards' frame moves: each gap waits out the quiet time, never the whole settle.
        assertTrue(cards.now >= 2 * Reach.CLICK_SETTLE_MS && cards.now < 2 * Wait.SETTLE_MS, "waited " + cards.now);
    }

    @Test
    void aPickReadsInWords() {
        assertEquals("#2 from the north", Pick.nth(2, Order.NORTH).label());
        assertEquals("each from the south-west", Pick.each(Order.SOUTH_WEST).label());
        assertEquals("until none", Pick.untilNone().label());
        assertEquals(Pick.first(), new Pick(null, 7, null), "a first pick holds no nth and reads north");
    }

    /**
     * A screen of pictures and words at known places, at {@code scale} times the size they were cut at: three Claim
     * copies down a column, a Daily title on the middle one's row, a header and a footer around it, an avatar frame.
     */
    private static final class Shown extends Column {
        final int scale;
        final Map<String, List<Rect>> pictures;

        Shown(int scale, Map<String, List<Rect>> pictures) {
            super(Map.of(), 0);
            this.scale = scale;
            this.pictures = pictures;
        }

        Shown(int scale) {
            this(scale, Map.of(
                    "claim", List.of(new Rect(500, 100, 60, 30), new Rect(500, 200, 60, 30), new Rect(500, 300, 60, 30)),
                    "daily", List.of(new Rect(100, 205, 120, 20)),
                    "header", List.of(new Rect(0, 150, 800, 20)),
                    "footer", List.of(new Rect(0, 260, 800, 20)),
                    "avatar_frame", List.of(new Rect(100, 100, 40, 20))));
        }

        private Rect scaled(Rect r) {
            return new Rect(r.x() * scale, r.y() * scale, r.width() * scale, r.height() * scale);
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return findAll(picture, frame).stream().findFirst();
        }

        @Override
        public List<Rect> findAll(ImageTemplate picture, BufferedImage frame) {
            return pictures.getOrDefault(picture.id(), List.of()).stream().map(this::scaled).toList();
        }

        /** Words read where the picture of their id shows. */
        @Override
        public Optional<Rect> findText(Caption caption, BufferedImage frame) {
            return find(new ImageTemplate("images/" + caption.words().text().toLowerCase() + ".png"), frame);
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            done.add("click " + at.x() + "," + at.y());
        }

        boolean press(Button button, Pick pick) {
            return perform(button, null, pick, look().orElseThrow());
        }
    }

    private static final ImageTemplate CLAIM = new ImageTemplate("images/claim.png");
    private static final ImageTemplate DAILY = new ImageTemplate("images/daily.png");
    private static final ImageTemplate AVATAR_FRAME = new ImageTemplate("images/avatar_frame.png");
    private static final Caption DAILY_WORDS = Caption.of(Words.of("Daily"), MapFixtures.area(0, 0, 1, 1));

    @Test
    void aPicturelessButtonIsPressedBesideItsAnchor() {
        Shown home = new Shown(1);
        // Two of the frame's widths right of its centre, on its row: a spot the frame's size.
        assertTrue(home.press(Button.beside(AVATAR_FRAME, 2, 0), null));
        assertEquals(List.of("click 200,110"), home.done);
        assertEquals(new Rect(180, 100, 40, 20),
                home.seen(Button.beside(AVATAR_FRAME, 2, 0), home.look().orElseThrow()).orElseThrow().place());
    }

    @Test
    void aPicturelessButtonWithItsAnchorGoneIsAbsent() {
        Shown elsewhere = new Shown(1, Map.of());
        assertFalse(elsewhere.press(Button.beside(AVATAR_FRAME, 2, 0), null));
        assertTrue(elsewhere.done.isEmpty(), "no anchor, no blind click");
    }

    @Test
    void rightOfPicksTheCopyInTheAnchorsRow() {
        Shown quests = new Shown(1);
        assertTrue(quests.press(Button.of(CLAIM).repeated().place(Place.rightOf(DAILY)), null));
        assertTrue(quests.press(Button.of(CLAIM).repeated(), Pick.at(Place.rightOf(DAILY_WORDS))));
        assertTrue(quests.press(Button.of(CLAIM).place(Place.rightOf(DAILY_WORDS)), null), "repeated or not");
        assertEquals(List.of("click 530,215", "click 530,215", "click 530,215"), quests.done,
                "the Claim on Daily's row, not the topmost");
        assertTrue(quests.press(Button.of(CLAIM).repeated(), Pick.at(Place.above(
                new ImageTemplate("images/header.png")))));
        assertEquals("click 530,115", quests.done.getLast(), "above the header, in its column");
    }

    @Test
    void aPlaceNoCopyMeetsPressesNothing() {
        Shown quests = new Shown(1);
        assertFalse(quests.press(Button.of(CLAIM).repeated(), Pick.at(Place.leftOf(DAILY))), "every Claim is right");
        assertFalse(quests.press(Button.of(CLAIM).repeated().place(Place.rightOf(
                new ImageTemplate("images/weekly.png"))), null), "an anchor not shown");
        assertFalse(quests.press(Button.of(CLAIM).repeated(), Pick.at(Place.above(AVATAR_FRAME))),
                "none in the frame's column");
        assertTrue(quests.done.isEmpty());
    }

    @Test
    void betweenPicksTheCopyInsideBothAnchors() {
        Shown quests = new Shown(1);
        Place inside = Place.between(new ImageTemplate("images/header.png"), new ImageTemplate("images/footer.png"));
        assertTrue(quests.press(Button.of(CLAIM).repeated(), Pick.at(inside)));
        assertEquals(List.of("click 530,215"), quests.done);
        assertEquals("between header and footer", inside.label());
    }

    @Test
    void aPlaceFollowsTheAnchorWhenTheFrameIsScaled() {
        Shown twice = new Shown(2);
        assertTrue(twice.press(Button.beside(AVATAR_FRAME, 2, 0), null));
        assertTrue(twice.press(Button.of(CLAIM).repeated(), Pick.at(Place.rightOf(DAILY))));
        assertEquals(List.of("click 400,220", "click 1060,430"), twice.done, "twice as far, as the anchor is");
    }

    @Test
    void aGridsCellIsPressedByItsRowAndColumn() {
        Shown bag = new Shown(1);
        // The first cell two of the frame's heights below it, then 1.5 widths and 2 heights apart: 60 by 40 cells.
        Button slots = Button.beside(AVATAR_FRAME, 0, 2).grid(Grid.of(2, 3, 1.5, 2));
        assertTrue(bag.press(slots, Pick.cell(2, 3)));
        assertEquals(List.of("click 240,190"), bag.done);
        assertFalse(bag.press(slots, Pick.cell(3, 1)), "no third row");
        assertTrue(bag.press(slots, null), "no pick: the first cell");
        assertEquals("click 120,150", bag.done.getLast());
        bag.done.clear();
        assertTrue(bag.press(slots, Pick.each(Order.NORTH)));
        assertEquals(6, bag.done.size(), "each cell");
        assertFalse(new Shown(1, Map.of()).press(slots, Pick.cell(1, 1)), "no anchor, no cell");
        assertFalse(ScreenWalk.sameCopy(Pick.cell(1, 1), Pick.cell(1, 2)), "a way through one cell is not another's");
        assertTrue(ScreenWalk.sameCopy(Pick.cell(1, 2), Pick.cell(1, 2)));
        assertFalse(ScreenWalk.sameCopy(null, Pick.at(Place.rightOf(DAILY))), "a place is not the first copy");
    }

    @Test
    void theBandRunsAlongTheMembersGrownByTheLargest() {
        assertEquals(new Rect(-70, 20, 240, 740), Reach.band(COLUMN));
        assertEquals(null, Reach.band(null));
        assertEquals(null, Reach.band(new HeldList(Scroll.wheel(-1), List.of(new ImageTemplate("images/x.png")))),
                "members cut nowhere: anywhere");
    }
}
