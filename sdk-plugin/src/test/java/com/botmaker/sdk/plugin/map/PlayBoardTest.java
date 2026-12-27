// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.internal.vision.FrameChange;
import com.botmaker.sdk.plugin.assist.PlayKeeps;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Keep;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Kept;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.util.WaitForAsyncUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A made up game of five screens played on the board. */
class PlayBoardTest extends BoardOnAGame {

    private final Pretend pretend = new Pretend();
    private final List<Boolean> plays = new CopyOnWriteArrayList<>();
    private final List<String> lists = new CopyOnWriteArrayList<>();
    private PlayBoard play;
    @TempDir
    Path pictures;

    @Override
    public void start(Stage stage) {
        answer = new AnswerLine();
        board = new GameView(answer, () -> {});
        play = new PlayBoard(board, () -> pretend, told -> {
            said.add(told);
            board.say(told);
        }, lit -> {}, plays::add, lists::add, new PlayShots(pictures, "Pretend"));
        stage.setScene(new Scene(panel(), 1200, 700));
        stage.show();
    }

    @AfterEach
    void stopPlaying() {
        interact(() -> play.stop(null));
    }

    @Test
    void fiveScreensAreMappedByPlayingAlone() {
        begin();
        assertTrue(shows("This is the first screen"), texts().toString());
        assertEquals("Home", field(0).getText());

        click("Shop");
        until(() -> asks("Shop"));
        assertTrue(shows("A new screen opened"), texts().toString());
        assertEquals("shop", field(1).getText(), "the button's name is read too");
        click("Back");
        until(() -> shows("back is noted: it opens Home."));
        click("Arena");
        until(() -> asks("Arena"));
        click("Fight");
        until(() -> asks("Battle"));
        click("Bag");
        until(() -> asks("Bag"));
        press("Keep");

        assertEquals(List.of("Home", "Shop", "Arena", "Battle", "Bag"), pretend.shownNames());
        assertTrue(shows("Your map: 5 screens"), texts().toString());
        assertEquals(List.of("ToNew", "ToNew", "Back", "ToNew", "ToNew", "ToNew"),
                pretend.kept.stream().map(keep -> keep.led().getClass().getSimpleName()).toList());
        Keep shop = pretend.kept.get(1);
        assertEquals("HOME", shop.from());
        Rect box = assertInstanceOf(PlayKeeps.ToCut.class, shop.pressed()).box();
        assertTrue(near(box, pretend.button("Home", "Shop")), box.toString());
        assertEquals(Color.CYAN.getRGB(), shop.before().getRGB(1, 299), "the button is cut from the picture before");
        assertEquals(Color.ORANGE.getRGB(), shop.after().getRGB(1, 299), "the shot is the picture after");
    }

    @Test
    void aNameNotReadIsAskedAndTheNextPressWaitsForIt() {
        pretend.unread = Set.of("Shop");
        begin();
        click("Shop");
        until(() -> shows("What is this button called?"));
        int sent = pretend.clicks.size();

        click("Back");

        until(() -> shows("Give the screen a name first"));
        assertEquals(sent, pretend.clicks.size(), "the press was not sent");
        interact(() -> {
            field(0).setText("Store");
            field(1).setText("store");
        });
        click("Back");
        // Its title was not read, so nothing tells the screen yet.
        until(() -> shows(PlayBoard.DRAW_MARKER));
        drag();
        until(() -> pretend.shownNames().contains("Store"));
        assertEquals(sent, pretend.clicks.size());
    }

    /** An ✕ or an arrow has no words: what it does names it. */
    @Test
    void aCloseButtonWithNoWordsIsNamedForItsScreen() {
        pretend.unread = Set.of("Back");
        begin();
        click("Shop");
        until(() -> asks("Shop"));
        click("Back");
        until(() -> shows("shop_back is noted: it opens Home."));
    }

    @Test
    void undoTakesOnePressBackAndAsksItAgain() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));
        press("Keep");
        assertEquals(List.of("Home", "Shop"), pretend.shownNames());

        press("Undo");

        assertEquals(List.of("Home"), pretend.shownNames());
        assertTrue(asks("Shop"), texts().toString());
        interact(() -> field(0).setText("Store"));
        press("Keep");
        assertEquals(List.of("Home", "Store"), pretend.shownNames());
    }

    @Test
    void aScreenKeptByTheNextPressIsRenamedAndTheQuestionAfterItStays() {
        begin();
        click("Arena");
        until(() -> asks("Arena"));
        click("Fight");
        until(() -> asks("Battle"));

        press("Undo");
        assertTrue(asks("Arena"), texts().toString());
        interact(() -> field(0).setText("Colosseum"));
        press("Keep");

        assertTrue(asks("Battle"), texts().toString());
        press("Keep");
        assertEquals(List.of("Home", "Colosseum", "Battle"), pretend.shownNames());
        assertEquals("COLOSSEUM", pretend.kept.getLast().from());
    }

    @Test
    void aPressOnTheMapAlreadyWritesNothing() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));
        click("Back");
        until(() -> shows("back is noted"));
        int kept = pretend.kept.size();

        click("Shop");

        until(() -> shows("● Live: Shop"));
        assertEquals(kept, pretend.kept.size());
    }

    @Test
    void aButtonThatOpensNothingIsNotedOnceTheGameAnswered() {
        begin();
        click("Dead");
        until(() -> shows("the game answered no press yet"));
        assertEquals(1, pretend.kept.size(), "Home only");
        click("Shop");
        until(() -> asks("Shop"));
        click("Back");
        until(() -> shows("back is noted"));

        click("Dead");

        until(() -> shows("dead is noted: it opens nothing."));
        assertInstanceOf(PlayKeeps.Nowhere.class, pretend.kept.getLast().led());
    }

    @Test
    void aButtonIsMarkedWithoutPressingIt() {
        begin();
        press("Keep");
        interact(() -> find(ToggleButton.class, b -> b.getText().equals("Mark without pressing")).orElseThrow().fire());

        click("Gems");

        until(() -> shows("Marked as never pressed"));
        press("Keep");
        assertEquals(List.of(), pretend.clicks);
        assertEquals(new PlayKeeps.Unpressed(PlayBoard.SPENDS), pretend.kept.getLast().led());
        assertTrue(shows("● Live: Home"), texts().toString());
    }

    @Test
    void notAScreenWritesNothing() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));

        press("Not a screen");

        assertEquals(List.of("Home"), pretend.shownNames());
        assertTrue(shows("● Live: not on your map"), texts().toString());
        click("Back");
        until(() -> shows("● Live: Home"));
        assertEquals(1, pretend.kept.size(), "a press from a screen not on the map is not noted");
    }

    @Test
    void doneWithAScreenSaysEveryInputIsCut() {
        begin();
        press("Keep");

        press("✓ Done with this screen");

        assertEquals(List.of("HOME"), pretend.allCut);
    }

    @Test
    void theButtonsBoxIsFixedOnThePictureBefore() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));

        press("Fix the box");
        drag();
        until(() -> asks("Shop"));
        press("Keep");

        Rect box = assertInstanceOf(PlayKeeps.ToCut.class, pretend.kept.getLast().pressed()).box();
        assertFalse(near(box, pretend.button("Home", "Shop")), box.toString());
    }

    @Test
    void aTitleAnotherScreenShowsAsksForABox() {
        begin();
        press("Keep");
        pretend.elsewhere = true;
        click("Shop");
        until(() -> asks("Shop"));

        press("Keep");
        until(() -> shows("Another screen shows the same title."));
        assertEquals(List.of("Home"), pretend.shownNames());
        pretend.elsewhere = false;
        drag();

        until(() -> pretend.shownNames().contains("Shop"));
    }

    @Test
    void aTitleThatIsAnotherScreensNameIsNotOffered() {
        begin();
        pretend.titles.put("Shop", "Home");
        click("Shop");

        until(() -> shows("Your map has a screen called Home already."));
        assertEquals("", field(0).getText());
    }

    @Test
    void aLargeChangeOverTheSameScreenIsAsked() {
        begin();
        press("Keep");
        pretend.popup = true;
        click("Shop");

        until(() -> shows("Is this a new screen, such as a window over it?"));
        press("No, the same screen");

        assertEquals(1, pretend.kept.size());
        assertTrue(shows("● Live: Home"), texts().toString());
    }

    /** Kept as a window, closed by its button, opened again; each keep is one step back. */
    @Test
    void aWindowAButtonOpensIsPlayed() {
        begin();
        press("Keep");
        openChest();
        assertTrue(over().isSelected(), "Home is still recognised behind it");
        assertEquals("Did it open over Home?", over().getText());
        press("Keep");

        Keep chest = pretend.kept.getLast();
        assertEquals("HOME", chest.from());
        assertTrue(assertInstanceOf(PlayKeeps.ToNew.class, chest.led()).overlay());
        assertInstanceOf(PlayKeeps.ToCut.class, chest.pressed());
        assertTrue(said.contains("Chest is on your map, a window over Home."), said.toString());
        assertTrue(shows("● Live: Home, with Chest over it"), texts().toString());

        click("Close");
        until(() -> shows("close is noted: it opens Home."));
        assertInstanceOf(PlayKeeps.Back.class, pretend.kept.getLast().led());
        assertTrue(shows("● Live: Home"), texts().toString());

        press("Undo");
        press("Leave it");
        press("Undo");
        assertEquals(List.of("Home"), pretend.shownNames(), "the button and its window went in one step");
    }

    /** Its way back is told by what it lay on: Shop, though Home opens it on the map. */
    @Test
    void aWindowOpenedOverAnotherScreenGoesBackToThatOne() {
        begin();
        openChest();
        press("Keep");
        pretend.window = null;
        until(() -> shows("The game went to Home with no press here"));
        click("Shop");
        until(() -> asks("Shop"));
        press("Keep");
        pretend.window = "Chest";
        until(() -> shows("● Live: Shop, with Chest over it"));

        click("Close");

        until(() -> shows("close is noted: it opens Shop."));
        assertInstanceOf(PlayKeeps.Back.class, pretend.kept.getLast().led());
        // A second button that closes it leads to no one screen.
        pretend.window = "Chest";
        until(() -> shows("● Live: Shop, with Chest over it"));
        click("Sell");
        until(() -> shows("sell is noted: it opens Shop."));
        assertInstanceOf(PlayKeeps.Leaves.class, pretend.kept.getLast().led());
    }

    @Test
    void aWindowThatComesByItselfIsAskedAsOne() {
        begin();
        press("Keep");

        pretend.window = "Gift";

        until(() -> shows("Is this a new screen, such as a window over it?"));
        press("Yes, a new screen");
        assertTrue(asks("Gift"), texts().toString());
        assertTrue(shows("The screen changed with no press"), texts().toString());
        assertTrue(over().isSelected());
        press("Keep");
        Keep gift = pretend.kept.getLast();
        assertNull(gift.pressed());
        assertTrue(assertInstanceOf(PlayKeeps.ToNew.class, gift.led()).overlay());
        assertTrue(said.contains("Gift is on your map, a window that opens by itself."), said.toString());
        assertTrue(pretend.map().onlyByItself("GIFT"));

        press("Undo");
        assertEquals(List.of("Home"), pretend.shownNames());
        assertTrue(over().isSelected(), "asked again as it was answered");
    }

    /** The user's word goes over what is recognised, both ways. */
    @Test
    void theTickIsTheUsersToChange() {
        begin();
        press("Keep");
        openChest();
        interact(() -> over().fire());
        press("Keep");
        assertFalse(assertInstanceOf(PlayKeeps.ToNew.class, pretend.kept.getLast().led()).overlay());
        assertFalse(shows("over it"), texts().toString());

        click("Close");
        until(() -> shows("is noted: it opens Home."));
        click("Shop");
        until(() -> asks("Shop"));
        assertFalse(over().isSelected(), "Home is not recognised behind a page");
        interact(() -> over().fire());
        press("Keep");
        assertTrue(assertInstanceOf(PlayKeeps.ToNew.class, pretend.kept.getLast().led()).overlay());
    }

    /** Asked once, not once more as it goes. */
    @Test
    void aChangeSaidToBeNoScreenIsNotAskedAsItGoes() {
        begin();
        press("Keep");
        pretend.window = "Gift";
        until(() -> shows("Is this a new screen, such as a window over it?"));
        press("No, the same screen");

        pretend.window = null;

        int seen = pretend.looks;
        until(() -> pretend.looks > seen + 40);
        assertFalse(shows("Is this a new screen"), texts().toString());
        assertEquals(1, pretend.kept.size());
    }

    private void openChest() {
        click("Chest");
        until(() -> shows("Is this a new screen, such as a window over it?"));
        press("Yes, a new screen");
        assertTrue(asks("Chest"), texts().toString());
    }

    private CheckBox over() {
        return find(CheckBox.class, box -> box.getText().startsWith("Did it open over")).orElseThrow();
    }

    @Test
    void twoPressesBeforeTheScreenSettlesAreSentAndNotNoted() {
        begin();
        press("Keep");
        interact(() -> {
            clickNow("Shop");
            clickNow("Shop");
        });

        until(() -> shows("You pressed again before the screen settled."));
        assertEquals(2, pretend.clicks.size());
        assertEquals(1, pretend.kept.size());
    }

    /** A dead button that only lights up, then another: the first is over, and the second is a press of its own. */
    @Test
    void aPressAfterADeadButtonIsNoted() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));
        click("Back");
        until(() -> shows("back is noted"));
        pretend.lights = true;
        click("Dead");
        until(() -> shows(PlayBoard.WAITING));
        WaitForAsyncUtils.sleep(FrameChange.QUIET_MS + 300, TimeUnit.MILLISECONDS);
        assertTrue(shows(PlayBoard.WAITING), "it may still open: " + texts());

        click("Arena");

        until(() -> asks("Arena"));
        assertTrue(said.contains("dead is noted: it opens nothing."), said.toString());
        assertEquals(4, pretend.clicks.size(), "each press is sent once");
    }

    @Test
    void aScreenThatComesOnItsOwnIsAsked() {
        begin();
        press("Keep");

        pretend.now = "Shop";

        until(() -> shows("The screen changed with no press"));
        press("Keep");
        assertNull(pretend.kept.getLast().pressed());
        assertEquals("HOME", pretend.kept.getLast().from());
    }

    @Test
    void theMouseIsOfferedAfterThreeDeadPressesAndUsedOnceAccepted() {
        begin();
        pretend.deaf = true;
        press("Keep");
        for (int n = 1; n <= PlayBoard.DEAD_PRESSES; n++) {
            click("Shop");
            int sent = n;
            until(() -> pretend.clicks.size() == sent && (sent < PlayBoard.DEAD_PRESSES
                    ? shows("the game answered no press yet") : shows("Use my mouse")));
            interact(() -> board.say(""));
        }
        assertFalse(pretend.byMouse.contains(true), "never before it is accepted");

        press("Use my mouse");
        click("Shop");

        until(() -> asks("Shop"));
        assertTrue(pretend.byMouse.getLast());
    }

    @Test
    void aBlackPictureSaysToMoveTheWindow() {
        begin();
        pretend.black = true;

        until(() -> shows(PlayBoard.COVERED));
    }

    @Test
    void aWindowGoneStopsPlaying() {
        begin();
        pretend.gone = true;

        until(() -> shows("The game's window is gone."));
        assertFalse(onFx(play::isPlaying));
        assertEquals(List.of(true, false), plays);
    }

    @Test
    void aRunOfTheBotStopsPlayingBeforeThePress() {
        begin();
        press("Keep");
        pretend.runs = true;

        click("Shop");

        until(() -> shows("The bot is running"));
        assertEquals(List.of(), pretend.clicks);
        assertFalse(onFx(play::isPlaying));
    }

    @Test
    void stoppingPointsAtAQuestionLeftOpenOnce() {
        begin();

        press("Stop playing");
        assertTrue(shows("This is not kept yet."), texts().toString());
        press("Stop playing");

        assertFalse(onFx(play::isPlaying));
        assertTrue(shows("The last press was not kept."), texts().toString());
        int looks = pretend.looks;
        sleep(300);
        assertTrue(pretend.looks - looks <= 1, "the game is read no more");
    }

    @Test
    void aLongPressIsSentAndNotedAsLongAsItWasHeld() {
        begin();
        press("Keep");
        Point on = pretend.button("Home", "Shop").center();

        hold(on, 620);

        until(() -> asks("Shop"));
        press("Keep");
        PlayAct.Hold sent = assertInstanceOf(PlayAct.Hold.class, pretend.sent.getLast());
        assertTrue(sent.held().toMillis() >= 600 && sent.held().toMillis() % 100 == 0, sent.toString());
        assertEquals(sent.held(), assertInstanceOf(PlayKeeps.ToCut.class, pretend.kept.getLast().pressed()).held());
    }

    @Test
    void aClickIsNotedWithNoHold() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));
        press("Keep");
        assertNull(assertInstanceOf(PlayKeeps.ToCut.class, pretend.kept.getLast().pressed()).held());
    }

    /** The map clicks it: a hold that does something else must not change how the bot presses it. */
    @Test
    void aHoldOfAButtonTheMapClicksIsSentAndNotNoted() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));
        click("Back");
        until(() -> shows("back is noted"));
        int kept = pretend.kept.size();

        hold(pretend.button("Home", "Shop").center(), 600);

        until(() -> shows("Your map clicks "));
        assertEquals(kept, pretend.kept.size());
        assertTrue(shows("● Live: Shop"), texts().toString());
    }

    @Test
    void aDragIsSentOnceAndOnlyOffersTheList() {
        begin();
        press("Keep");

        dragGame(new Point(200, 250), new Point(200, 80));

        until(() -> shows("This is a list that scrolls…"));
        PlayAct.Drag sent = assertInstanceOf(PlayAct.Drag.class, pretend.sent.getFirst());
        assertTrue(Math.abs(sent.from().y() - 250) <= 1 && Math.abs(sent.to().y() - 80) <= 1, sent.toString());
        assertEquals(1, pretend.sent.size());
        assertEquals(1, pretend.kept.size(), "nothing is noted of it");

        press("This is a list that scrolls…");
        assertEquals(List.of("HOME"), lists);
        assertFalse(onFx(play::isPlaying));
    }

    @Test
    void theWheelsNotchesAreOneScroll() {
        begin();
        press("Keep");

        interact(() -> {
            for (int n = 0; n < 3; n++) wheel(new Point(100, 200), -40);
        });

        until(() -> shows("This is a list that scrolls…"));
        PlayAct.Wheel sent = assertInstanceOf(PlayAct.Wheel.class, pretend.sent.getFirst());
        // A pixel of the picture as it is drawn is more than one of the game's.
        assertTrue(Math.abs(sent.at().x() - 100) <= 1 && Math.abs(sent.at().y() - 200) <= 1, sent.toString());
        assertEquals(-3, sent.notches());
        assertEquals(1, pretend.sent.size());
        assertEquals(1, pretend.kept.size());
    }

    @Test
    void aButtonScrolledIsKnownWhereItMovedTo() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));
        click("Back");
        until(() -> shows("back is noted"));
        interact(() -> wheel(new Point(100, 200), -40));
        until(() -> shows("This is a list that scrolls…"));
        int kept = pretend.kept.size();

        click("Shop");

        until(() -> shows("● Live: Shop"));
        assertEquals(kept, pretend.kept.size(), "it is the map's button still");
    }

    @Test
    void aPressRightAfterAScrollIsNoted() {
        begin();
        press("Keep");
        interact(() -> wheel(new Point(100, 200), -40));
        until(() -> pretend.sent.size() == 1);
        WaitForAsyncUtils.sleep(500, TimeUnit.MILLISECONDS);

        click("Shop");

        until(() -> asks("Shop"));
        assertEquals(2, pretend.sent.size(), "each is sent once: " + pretend.sent);
    }

    @Test
    void theBackKeyIsNotedAsTheWayBack() {
        begin();
        click("Shop");
        until(() -> asks("Shop"));

        press("◁ Back key");

        until(() -> shows("the Back key is noted: it opens Home."));
        assertInstanceOf(PlayAct.BackKey.class, pretend.sent.getLast());
        Keep back = pretend.kept.getLast();
        assertInstanceOf(PlayKeeps.Back.class, back.led());
        assertEquals(new PlayKeeps.ByKeys(PlayAct.BackKey.KEY), back.pressed());
    }

    @Test
    void theBackKeyThatDoesNothingOrLeadsElsewhereIsNotNoted() {
        begin();
        press("Keep");
        press("◁ Back key");
        until(() -> shows("The Back key opened nothing here"));
        assertTrue(shows("Some games take no key while another window is in front"));
        click("Arena");
        until(() -> asks("Arena"));
        click("Fight");
        until(() -> asks("Battle"));
        press("Keep");
        int kept = pretend.kept.size();

        press("◁ Back key");

        until(() -> shows("The Back key went to Home"));
        assertEquals(kept, pretend.kept.size());
    }

    @Test
    void whatIsTypedReachesTheGameOnlyWhenAskedAndIsNeverSaid() {
        begin();
        press("Keep");
        interact(() -> type("x"));
        interact(() -> find(ToggleButton.class, b -> b.getText().equals("Type into the game")).orElseThrow().fire());

        interact(() -> {
            type("p");
            type("w");
            gamePicture().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false,
                    false));
        });

        until(() -> pretend.sent.size() == 3);
        assertEquals(List.of(new PlayAct.Text("p"), new PlayAct.Text("w"), new PlayAct.Stroke(Key.ENTER)),
                pretend.sent);
        assertEquals("Text[…]", pretend.sent.getFirst().toString());
        assertEquals(1, pretend.kept.size());
    }

    /** A card opening while a password is typed must not take the rest of it. */
    @Test
    void aQuestionOpeningWhileTypingLeavesTheKeysToTheGame() {
        begin();
        press("Keep");
        interact(() -> find(ToggleButton.class, b -> b.getText().equals("Type into the game")).orElseThrow().fire());
        pretend.unread = Set.of("Shop");

        pretend.now = "Shop";

        until(() -> shows("The screen changed with no press"));
        assertTrue(onFx(() -> gamePicture().isFocused()));
    }

    @Test
    void aPressThatWouldLandOnAnotherWindowIsSaid() {
        begin();
        press("Keep");
        pretend.covered = true;

        hold(pretend.button("Home", "Shop").center(), 600);

        until(() -> shows("The press failed: covered"));
        pretend.covered = false;
        click("Shop");
        until(() -> asks("Shop"));
    }

    @Test
    void noPictureIsSavedUnlessAsked() throws IOException {
        begin();
        click("Shop");
        until(() -> asks("Shop"));
        click("Back");
        until(() -> shows("back is noted"));

        assertEquals(List.of(), saved());
        assertFalse(visible("Delete the pictures"));
        assertFalse(visible(PlayShots.UNSURE));
        savePictures();
        assertTrue(visible(PlayShots.UNSURE));
        assertTrue(visible(pictures.toString()));
    }

    @Test
    void thePicturesAroundEachPressAreSavedWithWhatTheMapSays() throws IOException {
        begin();
        savePictures();
        click("Shop");
        until(() -> asks("Shop"));
        click("Back");
        until(() -> visible("Delete the pictures of 2 presses"));

        List<Path> files = saved();
        assertEquals(6, files.size(), files.toString());
        assertEquals(Color.ORANGE.getRGB(), ImageIO.read(files.get(0).toFile()).getRGB(1, 299), "the first press, after");
        assertEquals(Color.CYAN.getRGB(), ImageIO.read(files.get(1).toFile()).getRGB(1, 299), "and before");
        JsonNode shop = facts(files.get(2));
        assertEquals("Pretend", shop.get("bot").asText());
        assertEquals("click", shop.get("press").asText());
        assertTrue(pretend.button("Home", "Shop").contains(new Point(shop.get("x").asInt(), shop.get("y").asInt())));
        assertEquals("HOME", shop.get("before").asText());
        assertTrue(shop.get("after").isNull(), "Shop was not on the map yet");
        JsonNode back = facts(files.get(5));
        assertEquals("SHOP", back.get("before").asText());
        assertEquals("HOME", back.get("after").asText());
    }

    @Test
    void theWindowsOfASavedPressAreNamed() throws IOException {
        begin();
        openChest();
        press("Keep");
        savePictures();
        click("Close");
        until(() -> visible("Delete the pictures of 1 press"));

        JsonNode close = facts(saved().get(2));
        assertEquals("CHEST", close.get("before").asText());
        assertEquals("HOME", close.get("pageBefore").asText());
        assertEquals("CHEST", close.get("windowsBefore").get(0).asText());
        assertEquals("HOME", close.get("after").asText());
        assertEquals("HOME", close.get("pageAfter").asText());
        assertTrue(close.get("windowsAfter").isEmpty());
    }

    /** What is behind a window is in its picture too. */
    @Test
    void aWindowOverAScreenTypedOnIsNotSaved() throws IOException {
        begin();
        press("Keep");
        openChest();
        press("Keep");
        PlayShots shots = onFx(() -> new PlayShots(pictures, "Pretend"));
        interact(() -> {
            under(shots.node()).filter(CheckBox.class::isInstance).map(CheckBox.class::cast).findFirst().orElseThrow()
                    .fire();
            BufferedImage frame = pretend.look().orElseThrow();
            Shown chest = new Shown("HOME", List.of("CHEST"));
            shots.typed("HOME", pretend.map(), false);
            shots.settled(new PressRecord(chest, new PlayAct.Click(new Point(1, 1)), null, null, chest, null, 0,
                    frame, frame), pretend.map(), false);
        });

        assertTrue(onFx(() -> under(shots.node()).anyMatch(node -> node instanceof Labeled label
                && label.getText().contains("you typed on Home"))));
        assertEquals(List.of(), saved());
    }

    @Test
    void aScreenTypedOnIsNeverSaved() throws IOException {
        begin();
        savePictures();
        // Home has no name yet: it is the next screen pressed on.
        typeOnce();
        click("Shop");
        until(() -> shows("not saved: you typed on Home"));
        until(() -> asks("Shop"));

        click("Back");

        until(() -> shows("back is noted"));
        assertTrue(shows("not saved: you typed on Home"), "it shows Home after");
        assertEquals(List.of(), saved());
    }

    @Test
    void whatLooksLikeASignInPageIsNotSaved() throws IOException {
        begin();
        savePictures();
        pretend.titles.put("Shop", "Sign in");
        click("Shop");
        until(() -> shows("not saved: it opened what may be a sign-in page"));
        until(() -> asks("Sign in"));

        click("Back");

        until(() -> shows("not saved: Sign in may be a sign-in page"));
        assertEquals(List.of(), saved());
    }

    @Test
    void aScreenWithAFieldIsNotSaved() throws IOException {
        ScreenGraph map = ScreenGraph.of(Map.of("NAMES", MapFixtures.screen(Setup.named("Names"),
                com.botmaker.sdk.api.screens.TextField.of(MapFixtures.picture("name")))));
        PlayShots shots = onFx(() -> new PlayShots(pictures, "Pretend"));
        interact(() -> {
            under(shots.node()).filter(CheckBox.class::isInstance).map(CheckBox.class::cast).findFirst().orElseThrow()
                    .fire();
            BufferedImage frame = pretend.look().orElseThrow();
            shots.settled(new PressRecord(new Shown("NAMES", List.of()), new PlayAct.Click(new Point(1, 1)), null, null,
                    new Shown("NAMES", List.of()), null, 0,
                    frame, frame), map, false);
        });

        assertTrue(onFx(() -> under(shots.node()).anyMatch(node -> node instanceof Labeled label
                && label.getText().contains("Names has a field to type in"))));
        assertEquals(List.of(), saved());
    }

    @Test
    void theSavedPicturesAreDeletedOnASecondClickAndNothingElseIs() throws IOException {
        Path other = Files.writeString(pictures.resolve("notes.txt"), "mine");
        begin();
        savePictures();
        click("Shop");
        until(() -> visible("Delete the pictures of 1 press"));

        press("Delete the pictures of 1 press");
        assertEquals(4, saved().size(), "asked once more first");
        press("Delete for good? Click again");

        until(() -> shows("Deleted."));
        assertEquals(List.of(other), saved());
    }

    /** Typed on Shop before it had a name, and the game left it by itself. */
    @Test
    void aScreenTypedOnBeforeItHasANameIsNotSavedWhenItOpensAgain() throws IOException {
        begin();
        press("Keep");
        PlayShots shots = onFx(() -> new PlayShots(pictures, "Pretend"));
        interact(() -> {
            under(shots.node()).filter(CheckBox.class::isInstance).map(CheckBox.class::cast).findFirst().orElseThrow()
                    .fire();
            BufferedImage frame = pretend.look().orElseThrow();
            shots.typed(null, pretend.map(), false);
            shots.settled(new PressRecord(new Shown("HOME", List.of()), new PlayAct.Click(new Point(1, 1)), null, null,
                    Shown.NONE, null, 0,
                    frame, frame), pretend.map(), false);
        });

        assertTrue(onFx(() -> under(shots.node()).anyMatch(node -> node instanceof Labeled label
                && label.getText().contains("this may be it"))));
        assertEquals(List.of(), saved());
    }

    @Test
    void aPictureThatCannotBeWrittenIsSaidAndSwitchesSavingOff() throws IOException {
        Files.delete(pictures);
        Files.writeString(pictures, "not a folder");
        begin();
        savePictures();

        click("Shop");

        until(() -> shows("so saving is off again"));
        assertFalse(find(CheckBox.class, box -> box.getText().equals(PlayShots.KEEP)).orElseThrow().isSelected());
        until(() -> asks("Shop"));
    }

    private void savePictures() {
        interact(() -> find(CheckBox.class, box -> box.getText().equals(PlayShots.KEEP)).orElseThrow().fire());
    }

    private void typeOnce() {
        interact(() -> {
            ToggleButton typing = find(ToggleButton.class, b -> b.getText().equals("Type into the game")).orElseThrow();
            typing.fire();
            type("p");
            typing.fire();
        });
        until(() -> !pretend.sent.isEmpty());
    }

    /** What is in the pictures' folder, by name: a press's after, before, then its facts. */
    private List<Path> saved() throws IOException {
        try (Stream<Path> files = Files.list(pictures)) {
            return files.sorted().toList();
        }
    }

    private static JsonNode facts(Path file) throws IOException {
        return new ObjectMapper().readTree(file.toFile());
    }

    // --- the person ---

    private void begin() {
        interact(() -> play.start());
        until(() -> asks("Home"));
    }

    /** Whether the screen's field offers {@code name}. */
    private boolean asks(String name) {
        return shows("What is this screen called?") && field(0).getText().equals(name);
    }

    private TextField field(int at) {
        return onFx(() -> nodes().filter(TextField.class::isInstance).map(TextField.class::cast).toList().get(at));
    }

    private void click(String button) {
        interact(() -> clickNow(button));
    }

    /** A click in the middle of {@code button} as the game shows it, on the picture's node. */
    private void clickNow(String button) {
        Point on = pretend.shownAt(button).center();
        mouse(MouseEvent.MOUSE_PRESSED, on);
        mouse(MouseEvent.MOUSE_RELEASED, on);
    }

    private void hold(Point on, long ms) {
        interact(() -> mouse(MouseEvent.MOUSE_PRESSED, on));
        WaitForAsyncUtils.sleep(ms, TimeUnit.MILLISECONDS);
        interact(() -> mouse(MouseEvent.MOUSE_RELEASED, on));
    }

    private void dragGame(Point from, Point to) {
        interact(() -> {
            mouse(MouseEvent.MOUSE_PRESSED, from);
            mouse(MouseEvent.MOUSE_RELEASED, to);
        });
    }

    private void type(String letter) {
        gamePicture().fireEvent(new KeyEvent(KeyEvent.KEY_TYPED, letter, "", KeyCode.UNDEFINED, false, false, false,
                false));
    }

    private void wheel(Point on, double delta) {
        Point2D at = inScene(on);
        gamePicture().fireEvent(new ScrollEvent(ScrollEvent.SCROLL, at.getX(), at.getY(), 0, 0, false, false, false,
                false, false, false, 0, delta, 0, delta, 40, 40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
    }

    private void mouse(EventType<MouseEvent> what, Point on) {
        Point2D at = inScene(on);
        gamePicture().fireEvent(new MouseEvent(what, at.getX(), at.getY(), 0, 0, MouseButton.PRIMARY, 1, false,
                false, false, false, true, false, false, false, false, true, null));
    }

    /** The node the game's picture is played on. */
    private Node gamePicture() {
        return gameView().getParent();
    }

    private ImageView gameView() {
        return nodes().filter(ImageView.class::isInstance).map(ImageView.class::cast)
                .filter(v -> v.getImage() != null && v.getImage().getWidth() == 400).findFirst().orElseThrow();
    }

    /** An event with no source yet holds the scene's own coordinates. */
    private Point2D inScene(Point on) {
        double scale = gameView().getFitWidth() / 400;
        return gamePicture().localToScene(on.x() * scale, on.y() * scale);
    }

    /** A box drawn on the picture held still. */
    private void drag() {
        interact(() -> {
            Node marks = find(Node.class, node -> node.getCursor() == Cursor.CROSSHAIR).orElseThrow();
            mouse(marks, MouseEvent.MOUSE_PRESSED, 100);
            mouse(marks, MouseEvent.MOUSE_DRAGGED, 300);
            mouse(marks, MouseEvent.MOUSE_RELEASED, 300);
        });
    }

    private static boolean near(Rect a, Rect b) {
        return Math.abs(a.x() - b.x()) <= 6 && Math.abs(a.y() - b.y()) <= 6
                && Math.abs(a.width() - b.width()) <= 12 && Math.abs(a.height() - b.height()) <= 12;
    }

    // --- the game ---

    /** Five screens, 400×300, each a colour, its title and its buttons, two windows; and the map made of them. */
    private static final class Pretend implements PlayGame {

        private static final Map<String, Color> COLOURS = Map.of("Home", Color.CYAN, "Shop", Color.ORANGE, "Arena",
                Color.PINK, "Battle", Color.GREEN, "Bag", Color.YELLOW);
        /** Each screen's buttons, and the screen each opens: none for itself. */
        private static final Map<String, Map<String, String>> BUTTONS = Map.of(
                "Home", linked("Shop", "Shop", "Arena", "Arena", "Dead", "", "Gems", "Bag", "Chest", "+Chest"),
                "Shop", linked("Back", "Home"),
                "Arena", linked("Fight", "Battle"),
                "Battle", linked("Bag", "Bag"),
                "Bag", linked("Back", "Home"));

        /** The windows, over any screen, and their buttons: each closes its window. */
        private static final Map<String, Color> WINDOWS = Map.of("Chest", Color.MAGENTA, "Gift", Color.RED);
        private static final Rect WINDOW = new Rect(10, 60, 380, 230);
        private static final Map<String, Rect> CLOSES = Map.of("Close", new Rect(30, 200, 120, 50), "Sell",
                new Rect(220, 200, 120, 50));

        private volatile String now = "Home";
        /** The window open over it; null for none. */
        private volatile String window;
        private volatile Set<String> unread = Set.of();
        private volatile boolean elsewhere;
        private volatile boolean popup;
        private volatile boolean deaf;
        /** A press lights a button, a change too small to be a screen. */
        private volatile boolean lights;
        private volatile boolean lit;
        private volatile boolean black;
        private volatile boolean gone;
        private volatile boolean runs;
        private volatile int looks;
        private final Map<String, String> titles = new LinkedHashMap<>();
        private final List<String> clicks = new CopyOnWriteArrayList<>();
        /** Everything sent, clicks too. */
        private final List<PlayAct> sent = new CopyOnWriteArrayList<>();
        /** How far up Home's buttons were scrolled. */
        private volatile int up;
        private volatile boolean covered;
        private final List<Boolean> byMouse = new CopyOnWriteArrayList<>();
        private final List<Keep> kept = new CopyOnWriteArrayList<>();
        private final List<String> allCut = new ArrayList<>();
        /** The map after each step, the last one now. */
        private final Deque<Step> steps = new ArrayDeque<>(List.of(new Step("", ScreenGraph.of(Map.of()), Map.of(),
                Map.of())));
        private volatile Map<Integer, String> marked = Map.of();

        /** @param screens the constant each colour is of; @param places each screen's cut buttons */
        private record Step(String label, ScreenGraph map, Map<Integer, String> screens,
                            Map<String, List<Place>> places) {}

        private static Map<String, String> linked(String... pairs) {
            Map<String, String> linked = new LinkedHashMap<>();
            for (int i = 0; i < pairs.length; i += 2) linked.put(pairs[i], pairs[i + 1]);
            return linked;
        }

        List<String> shownNames() {
            ScreenGraph map = map();
            return map.screens().keySet().stream().map(map::shown).toList();
        }

        Rect button(String screen, String name) {
            int at = List.copyOf(BUTTONS.get(screen).keySet()).indexOf(name);
            return new Rect(20 + 190 * (at % 2), 90 + 80 * (at / 2), 150, 50);
        }

        /** Where {@code name} is on the screen shown now. */
        Rect shownAt(String name) {
            if (window != null) return CLOSES.get(name);
            return button(now, name).translate(0, now.equals("Home") ? -up : 0);
        }

        @Override
        public Optional<String> refusal() {
            return Optional.empty();
        }

        @Override
        public boolean botRuns() {
            return runs;
        }

        @Override
        public Optional<BufferedImage> look() {
            looks++;
            if (gone) return Optional.empty();
            BufferedImage frame = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
            if (black) return Optional.of(frame);
            Graphics2D g = frame.createGraphics();
            String shown = now;
            g.setColor(COLOURS.get(shown));
            g.fillRect(0, 0, 400, 300);
            for (String name : BUTTONS.get(shown).keySet()) {
                Rect box = button(shown, name).translate(0, shown.equals("Home") ? -up : 0);
                g.setColor(Color.DARK_GRAY);
                g.fillRect(box.x(), box.y(), box.width(), box.height());
            }
            if (lit) {
                g.setColor(Color.WHITE);
                g.fillRect(200, 170, 20, 20);
            }
            String open = window;
            if (open != null) {
                g.setColor(WINDOWS.get(open));
                g.fillRect(WINDOW.x(), WINDOW.y(), WINDOW.width(), WINDOW.height());
                g.setColor(Color.DARK_GRAY);
                CLOSES.values().forEach(box -> g.fillRect(box.x(), box.y(), box.width(), box.height()));
            }
            if (popup && !clicks.isEmpty()) {
                g.setColor(Color.WHITE);
                g.fillRect(10, 60, 380, 230);
            }
            g.dispose();
            return Optional.of(frame);
        }

        @Override
        public void send(PlayAct act, boolean mouse) {
            if (covered) throw new IllegalStateException("covered");
            sent.add(act);
            switch (act) {
                case PlayAct.Pressing press -> press(press.at().x(), press.at().y(), mouse);
                case PlayAct.Sliding ignored -> up = 30;
                case PlayAct.BackKey ignored -> now = "Home";
                case PlayAct.Typed ignored -> {
                }
            }
        }

        private void press(int x, int y, boolean mouse) {
            String on = now;
            clicks.add(on + " " + x + "," + y);
            byMouse.add(mouse);
            if (lights) lit = true;
            if (popup || deaf && !mouse) return;
            if (window != null) {
                if (CLOSES.values().stream().anyMatch(box -> box.contains(new Point(x, y)))) window = null;
                return;
            }
            BUTTONS.get(on).forEach((name, opens) -> {
                if (!opens.isEmpty() && button(on, name).translate(0, on.equals("Home") ? -up : 0).contains(new Point(x, y))) {
                    if (opens.startsWith("+")) window = opens.substring(1);
                    else now = opens;
                }
            });
        }

        @Override
        public boolean mouseMayHelp() {
            return true;
        }

        @Override
        public Shown shown(BufferedImage frame) {
            String marks = marked.get(frame.getRGB(1, 1));
            String window = marked.get(inWindow(frame));
            // A window said to be a page is told as one.
            if (window == null || window.equals(marks)) {
                return marks == null ? Shown.NONE : new Shown(marks, List.of());
            }
            return map().screens().get(window).isOverlay() ? new Shown(marks, List.of(window))
                    : new Shown(window, List.of());
        }

        /** The colour of the window open, else of the screen. */
        private static int inWindow(BufferedImage frame) {
            return frame.getRGB(WINDOW.x() + 2, WINDOW.y() + 2);
        }

        private static Optional<String> windowOn(int colour) {
            return WINDOWS.keySet().stream().filter(name -> WINDOWS.get(name).getRGB() == colour).findFirst();
        }

        @Override
        public Optional<FrameTitle.Title> title(BufferedImage frame) {
            Optional<String> window = windowOn(inWindow(frame));
            if (window.isPresent()) return window.map(name -> new FrameTitle.Title(name, new Rect(150, 70, 100, 24)));
            return COLOURS.keySet().stream().filter(name -> COLOURS.get(name).getRGB() == frame.getRGB(1, 1))
                    .filter(name -> !unread.contains(name)).findFirst()
                    .map(name -> new FrameTitle.Title(titles.getOrDefault(name, name), new Rect(150, 10, 100, 24)));
        }

        /** The words of the buttons {@code part} holds whole, by where it was taken off the frame. */
        @Override
        public List<TextResult> words(BufferedImage part) {
            int left = -part.getRaster().getSampleModelTranslateX();
            int top = -part.getRaster().getSampleModelTranslateY();
            // The frame's own corner: the part's may be a button's.
            int ground = part.getColorModel().getRGB(part.getRaster().getParent().getDataElements(1, 1, null));
            String screen = COLOURS.keySet().stream().filter(name -> COLOURS.get(name).getRGB() == ground)
                    .findFirst().orElseThrow();
            Rect taken = new Rect(left, top, part.getWidth(), part.getHeight());
            int inside = part.getColorModel().getRGB(part.getRaster().getParent().getDataElements(WINDOW.x() + 2,
                    WINDOW.y() + 2, null));
            if (windowOn(inside).isPresent()) {
                return CLOSES.entrySet().stream().map(close -> new TextResult(close.getKey(), new Rect(
                        close.getValue().x() + 35, close.getValue().y() + 17, 50, 16), 95, TextResult.Level.LINE))
                        .filter(line -> taken.contains(line.bounds().center())).map(line -> new TextResult(line.text(),
                                line.bounds().translate(-left, -top), 95, TextResult.Level.LINE)).toList();
            }
            return BUTTONS.get(screen).keySet().stream().filter(name -> !unread.contains(name)).map(name -> {
                Rect box = button(screen, name).translate(0, screen.equals("Home") ? -up : 0);
                return new TextResult(name, new Rect(box.x() + 50, box.y() + 17, 50, 16), 95, TextResult.Level.LINE);
            }).filter(line -> taken.contains(line.bounds().center())).map(line -> new TextResult(line.text(),
                    line.bounds().translate(-left, -top), 95, TextResult.Level.LINE)).toList();
        }

        @Override
        public ScreenGraph map() {
            return steps.peek().map();
        }

        @Override
        public List<Place> places(ScreenGraph map, String constant) {
            return steps.peek().places().getOrDefault(constant, List.of());
        }

        @Override
        public List<Place> placed(List<Place> places, BufferedImage frame) {
            return places.stream().map(place -> place.at(place.box().translate(0, -up))).toList();
        }

        @Override
        public Set<String> taken() {
            return new TreeSet<>();
        }

        @Override
        public Kept keep(String label, Keep keep) {
            if (elsewhere) return new Kept("Nothing was written: elsewhere.", PlayKeeps.Ending.MARKER_ELSEWHERE, null);
            kept.add(keep);
            Step was = steps.peek();
            Map<String, MapScreen> screens = new LinkedHashMap<>(was.map().screens());
            Map<Integer, String> colours = new LinkedHashMap<>(was.screens());
            Map<String, List<Place>> places = new LinkedHashMap<>(was.places());
            Input input = null;
            String field = null;
            if (keep.pressed() instanceof PlayKeeps.ToCut cut) {
                input = MapFixtures.click(cut.name());
                field = MapFixtures.fieldOf(input);
                List<Place> now = new ArrayList<>(places.getOrDefault(keep.from(), List.of()));
                now.add(new Place(cut.box(), field, null));
                places.put(keep.from(), now);
                screens.put(keep.from(), MapFixtures.with(screens.get(keep.from()), input));
            }
            if (keep.led() instanceof PlayKeeps.Back && field != null) {
                Input back = MapFixtures.ref(keep.from(), field);
                screens.put(keep.from(), screens.get(keep.from()).setup(s -> s.back(back)));
            }
            String made = null;
            if (keep.led() instanceof PlayKeeps.ToNew to) {
                made = to.name().toUpperCase(Locale.ROOT);
                Setup setup = to.overlay() ? Setup.named(to.name()).overlay() : Setup.named(to.name());
                screens.put(made, MapFixtures.screen(MapFixtures.marks(made.toLowerCase(Locale.ROOT)),
                        keep.from() == null ? setup.start() : field == null ? setup
                                : setup.from(MapFixtures.ref(keep.from(), field))));
                colours.put(windowOn(inWindow(keep.after())).isPresent() ? inWindow(keep.after())
                        : keep.after().getRGB(1, 1), made);
            }
            steps.push(new Step(label, ScreenGraph.of(screens), colours, places));
            marked = colours;
            return new Kept(label + ".", PlayKeeps.Ending.WRITTEN, made);
        }

        @Override
        public Optional<String> undo(String label) {
            if (!steps.peek().label().equals(label)) return Optional.of("Not the last.");
            steps.pop();
            marked = steps.peek().screens();
            return Optional.empty();
        }

        @Override
        public String allCut(String constant) {
            allCut.add(constant);
            return "Every input of " + constant + " is cut.";
        }
    }
}
