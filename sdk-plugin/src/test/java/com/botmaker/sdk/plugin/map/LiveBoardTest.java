// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.plugin.assist.BoardCuts;
import com.botmaker.sdk.plugin.assist.ElementRows;
import com.botmaker.sdk.plugin.pictures.FrameWatch;
import com.botmaker.shared.emulator.tree.UiTree;
import javafx.event.Event;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The frozen frame, headless: what replaces it, what keeps it, and a read of the game that fails. */
class LiveBoardTest extends BoardOnAGame {

    @Test
    void freezeGrabsOneFrame() {
        BufferedImage frame = image(4, 3);
        AtomicInteger looks = new AtomicInteger();
        Optional<BufferedImage> got = LiveBoard.grabOne(() -> {
            looks.incrementAndGet();
            return Optional.of(frame);
        });
        assertEquals(1, looks.get());
        assertSame(frame, got.orElseThrow());
    }

    @Test
    void aFailedReadFreezesNothing() {
        assertTrue(LiveBoard.grabOne(() -> {
            throw new IllegalStateException("no device");
        }).isEmpty());
        assertTrue(LiveBoard.grabOne(Optional::empty).isEmpty());
    }

    @Test
    void theMarkerOfAScreenATryOpenedIsCutOnTheTrysShot() {
        freeze();
        interact(() -> assertEquals(Optional.empty(), live.cutOpened("SHOP", true)));
        assertTrue(shows("60×20: Shop"), texts().toString());
        assertTrue(shows("✕ Stop cutting"), "the cut starts: " + texts());
    }

    @Test
    void aCutUnderWayStaysWhenATryOpensAScreen() {
        freeze();
        cutABox();
        interact(() -> {
            String kept = live.cutOpened("SHOP", true).orElseThrow();
            assertTrue(kept.startsWith("Shop") && kept.contains("Stop cutting"), kept);
        });
        theCutIsKept();
    }

    /** The game off: the kept picture is cut on, and the form asks nothing about the picture it is a new image of. */
    @Test
    void aPictureIsCutAgainOnTheKeptPictureOfItsScreen() {
        game.look = Optional::empty;
        interact(() -> live.cutAgain("SHOP", "shop_offer"));
        assertTrue(shows("60×20: Shop"), texts().toString());
        assertTrue(shows("drag a box round shop_offer"), texts().toString());
        drawABox();
        press("✓ Save it…");
        assertTrue(find(ComboBox.class, box -> box.getValue() == CutForm.Kind.RECUT).isPresent());
        assertTrue(find(ComboBox.class, box -> "shop_offer".equals(box.getValue())).isPresent());
    }

    @Test
    void aPictureIsNotCutAgainOverCutsNotSaved() {
        freeze();
        cutABox();
        interact(() -> live.cutAgain("HOME", "home_play"));
        assertTrue(said.getLast().contains("comes first"), said.toString());
        theCutIsKept();
    }

    /** A website's kept picture is its whole page: a place on it is none on what the bot sees. */
    @Test
    void nothingIsCutOnAWebsitesWholePage() {
        graph = ScreenGraph.of(Map.of("SHOP", MapFixtures.screen(MapFixtures.marks("shop_title"),
                Setup.named("Shop").route("/shop"))), Map.of());
        interact(() -> live.cut("SHOP", false));
        assertTrue(said.getLast().contains("its whole page") && said.getLast().contains("❄ Freeze"), said.toString());
        assertFalse(shows("✕ Stop cutting"));
        interact(() -> assertTrue(live.cutOpened("SHOP", true).isPresent()));
    }

    /** Another screen looked at in the middle of a cut: nothing is asked, and nothing drawn is lost. */
    @Test
    void aCutUnderWayIsKeptWhileAnotherScreenIsLookedAt() {
        interact(() -> live.picked("HOME"));
        freeze();
        cutABox();
        interact(() -> live.picked("SHOP"));
        assertTrue(board.isAside(), "Shop never shows Home's picture");
        assertEquals(Optional.of("The picture of Home you were cutting is kept, with what you drew."), live.kept());

        interact(() -> live.freeze());
        assertTrue(said.getLast().contains("then ❄ Freeze again"), said.toString());
        interact(() -> live.cut("SHOP", true));
        assertTrue(said.getLast().contains("is Home's"), said.toString());
        assertTrue(board.isAside());

        interact(() -> live.picked("HOME"));
        assertTrue(board.shows());
        assertEquals(Optional.empty(), live.kept());
        theCutIsKept();
    }

    @Test
    void goingBackToTheCutPicksItsScreen() {
        interact(() -> live.picked("HOME"));
        freeze();
        cutABox();
        interact(() -> live.picked("SHOP"));
        selected.clear();
        interact(() -> live.back());
        assertEquals(List.of("HOME"), selected);
        theCutIsKept();
    }

    /** Esc lets go of the cut picked, and only the next one makes the panel smaller, the cut kept. */
    @Test
    void escInTheMiddleOfACutIsTheCutsFirst() {
        interact(() -> live.picked("HOME"));
        freeze();
        cutABox();
        Node marks = find(Node.class, node -> node.getCursor() == Cursor.CROSSHAIR).orElseThrow();
        assertFalse(onFx(() -> live.takesEsc(marks)), "drawn, and none picked");
        interact(() -> Event.fireEvent(marks, new MouseEvent(MouseEvent.MOUSE_CLICKED, 200, 200, 200, 200,
                MouseButton.PRIMARY, 1, false, false, false, false, false, false, false, false, false, true, null)));
        assertTrue(onFx(() -> live.takesEsc(marks)), "a click on the cut picks it");
        interact(() -> Event.fireEvent(marks, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false,
                false, false)));
        assertFalse(onFx(() -> live.takesEsc(marks)));
        interact(() -> live.putAside());
        assertTrue(board.isAside());
        interact(() -> live.back());
        theCutIsKept();
    }

    /** The window is hidden while another bot is in front, and shown again: the cut waits there, aside or not. */
    @Test
    void theWindowHiddenInTheMiddleOfACutKeepsIt() {
        interact(() -> live.picked("HOME"));
        freeze();
        cutABox();
        interact(() -> live.pause());
        theCutIsKept();
        interact(() -> live.putAside());
        interact(() -> live.close());
        assertTrue(board.isAside());
        interact(() -> live.back());
        theCutIsKept();
        assertTrue(said.isEmpty(), "nothing is written or said: " + said);
    }

    @Test
    void smallerInTheMiddleOfACutKeepsIt() {
        interact(() -> live.picked("HOME"));
        freeze();
        cutABox();
        press("Smaller");
        assertTrue(board.isAside());
        interact(() -> live.back());
        theCutIsKept();
    }

    @Test
    void aFrameWithNothingDrawnIsLetGoWithItsScreen() {
        interact(() -> live.picked("HOME"));
        freeze();
        press("✂ Cut");
        interact(() -> live.picked("SHOP"));
        assertFalse(board.shows() || board.isAside());
    }

    @Test
    void aRenamedScreensCutIsStillItsOwn() {
        interact(() -> live.picked("HOME"));
        freeze();
        cutABox();
        interact(() -> {
            live.renamed(new Renamed("HOME", "SHOP"));
            live.picked("SHOP");
        });
        assertTrue(board.shows());
        theCutIsKept();
    }

    @Test
    void theRowsTickedStayWhenATryOpensAScreen() {
        game.tree = () -> Optional.of(UiTree.parse(TREE));
        freeze();
        until(() -> find(CheckBox.class, box -> !box.getText().isEmpty()).isPresent());
        interact(() -> find(CheckBox.class, box -> !box.getText().isEmpty()).orElseThrow().fire());
        interact(() -> {
            String kept = live.cutOpened("SHOP", true).orElseThrow();
            assertTrue(kept.startsWith("Shop") && kept.contains("ticked"), kept);
        });
        assertTrue(shows("40×30"), texts().toString());
        assertTrue(find(CheckBox.class, CheckBox::isSelected).isPresent());
    }

    @Test
    void rowsSavedHoldNothing() {
        List<ElementRows.Row> rows = ElementRows.of(UiTree.parse(TREE));
        interact(() -> {
            ElementList list = new ElementList(services(), () -> ScreenGraph.of(Map.of(), Map.of()),
                    (row, ticked) -> {}, (screen, picks) -> {});
            list.show(rows, null, false);
            list.tick(rows.getFirst(), true);
            assertTrue(list.hasUnsaved());
            list.saved(rows);
            assertFalse(list.hasUnsaved());
        });
    }

    @Test
    void theFrameStaysWhenTheTryTookNoShot() {
        game.shot = Optional.empty();
        freeze();
        interact(() -> assertTrue(live.cutOpened("SHOP", true).orElseThrow().startsWith("Shop has no shot")));
        assertTrue(shows("40×30"), texts().toString());
        assertFalse(shows("✕ Stop cutting"), texts().toString());
    }

    @Test
    void aGrabThatDiesSaysSo() {
        game.look = () -> raise(new LinkageError("no library"));
        press("❄ Freeze");
        until(() -> !said.isEmpty());
        assertEquals("It failed: no library", said.getLast());
        assertFalse(button("❄ Freeze").isDisabled());
    }

    @Test
    void aMissedFrameIsRefusedWhileCutting() throws IOException {
        Path missed = missed();
        freeze();
        cutABox();
        interact(() -> live.openMissed(missed, screen -> {}));
        until(() -> !said.isEmpty());
        assertTrue(said.getLast().startsWith("Cutting on this frame: ✓ Save or ✕ Stop cutting first"),
                said.toString());
        theCutIsKept();
    }

    /** What is cut on the frame goes to the window in front; the line says the page behind it too. */
    @Test
    void aFrameWithAWindowOverThePageSaysBothAndCutsOnTheWindow() {
        graph = ScreenGraph.of(Map.of("HOME", MapScreen.of(Setup.named("Home")),
                "REWARD", MapScreen.of(Setup.named("Reward").overlay())));
        game.shown = () -> new Shown("HOME", List.of("REWARD"));

        freeze();

        until(() -> shows("Home, with Reward over it"));
        assertTrue(shows("Retake Reward's shot"), texts().toString());
    }

    /** One tick makes a screen a window, whatever opens it. */
    @Test
    void theScreenMenuHasOneTickForAWindow() {
        ScreenHands hands = new ScreenHands(services(), () -> graph, said::add);

        List<String> ticks = onFx(() -> hands.screenItems("HOME", c -> {}).stream()
                .filter(CheckMenuItem.class::isInstance).map(MenuItem::getText).toList());

        assertEquals("A window over a screen", ticks.getFirst());
        assertEquals(3, ticks.size(), ticks.toString());
    }

    @Test
    void aMissedFrameReadWhileACutBeganIsRefused() throws IOException {
        Path missed = missed();
        freeze();
        CountDownLatch cut = new CountDownLatch(1);
        game.shown = () -> {
            await(cut);
            return new Shown("HOME", List.of());
        };
        interact(() -> live.openMissed(missed, screen -> {}));
        cutABox();
        cut.countDown();
        until(() -> !said.isEmpty());
        assertTrue(said.getLast().startsWith("Cutting on this frame"), said.toString());
        theCutIsKept();
    }

    @Test
    void aMissedFrameOpensWhenItsScreenCannotBeRead() throws IOException {
        game.shown = () -> {
            throw new IllegalStateException("no device");
        };
        Path missed = missed();
        interact(() -> live.openMissed(missed, screen -> {}));
        until(() -> shows("50×50"));
        assertTrue(said.getLast().contains("no device"), said.toString());
    }

    @Test
    void aWatchThatFailsFreesTheBoard() {
        for (Throwable failure : List.of(new IllegalStateException("no device"), new LinkageError("no library"))) {
            said.clear();
            game.watch = () -> raise(failure);
            if (!shows("40×30")) {
                freeze();
                cutABox();
            }
            press("◉ Watch");
            until(() -> !said.isEmpty());
            assertEquals("It failed: " + failure.getMessage(), said.getLast());
            assertFalse(button("◉ Watch").isDisabled());
            theCutIsKept();
        }
    }

    @Test
    void aLongerWatchThatFailsFreesTheForm() {
        game.watch = () -> new BoardCuts.Watch(new FrameWatch.Watched(List.of(image(8, 8), image(8, 8)), 60, 60,
                Duration.ofSeconds(1), Optional.empty(), FrameWatch.Ending.LONGEST_REACHED), null);
        freeze();
        cutABox();
        press("◉ Watch");
        until(() -> find(Button.class, titled("◉ Watch longer")).isPresent());
        game.watch = () -> raise(new IllegalStateException("no device"));
        press("◉ Watch longer");
        until(() -> shows("It failed: no device"));
        assertFalse(button("◉ Watch longer").isDisabled());
        assertTrue(find(CheckBox.class, box -> box.getText().equals("frame 1") && !box.isDisabled()).isPresent());
    }

    @Test
    void aLookThatFailsAfterTheTreeWasReadKeepsTheTree() {
        game.tree = () -> Optional.of(UiTree.parse(TREE));
        game.look = new Supplier<>() {
            private final AtomicInteger looks = new AtomicInteger();

            @Override
            public Optional<BufferedImage> get() {
                if (looks.getAndIncrement() > 0) throw new IllegalStateException("no device");
                return Optional.of(image(40, 30));
            }
        };
        press("❄ Freeze");
        until(() -> shows("40×30: Home"));
        assertTrue(said.getLast().contains("no device"), said.toString());
        assertTrue(find(CheckBox.class, box -> !box.getText().isEmpty()).isPresent(), texts().toString());
    }

    @Test
    void aFrameWhoseReadDiesSaysSo() {
        game.tree = () -> raise(new LinkageError("no library"));
        press("❄ Freeze");
        until(() -> !said.isEmpty());
        assertEquals("It failed: no library", said.getLast());
        assertTrue(shows(ElementRows.UNREAD), texts().toString());
        assertFalse(shows("reading which screen"), texts().toString());
    }
}
