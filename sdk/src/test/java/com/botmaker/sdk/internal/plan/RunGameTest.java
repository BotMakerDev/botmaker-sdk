// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.calls.Ending;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.WindowGame;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a plan's step presses on the game. */
class RunGameTest {

    /** Public, as a bot's are: the map reads a screen's fields by reflection. */
    public static final class Title extends Screen {
        public final Custom idle = Custom.of(() -> {}).free();
        public final Do waitOnTitle = Do.press(idle);

        @Override
        public Setup setup() {
            return Setup.named("Title");
        }
    }

    @Test
    void aStepPressesItsActionsInputNotTheActionsOwnField() {
        Title title = new Title();
        ScreenGraph map = ScreenGraph.ofScreens(Map.of("TITLE", title));

        assertEquals("idle", RunGame.inputField(map, new Step(title.waitOnTitle, "TITLE", "waitOnTitle")));
        assertEquals("waitOnTitle", RunGame.inputField(map, new Step(Do.press(Custom.of(() -> {})), "TITLE",
                "waitOnTitle")), "an input the screen does not hold: the step's own field, which the walk says is absent");
    }

    /** A game read by its tree is shown only on a frame whose tree says what is on it; one that has none, always. */
    @Test
    void aFrameWhoseTreeDoesNotReadIsNotShown() {
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

        assertTrue(RunGame.secretFocused(reading(true, null), frame));
        assertFalse(RunGame.secretFocused(reading(true, field(Trait.FOCUSED)), frame));
        assertTrue(RunGame.secretFocused(reading(true, field(Trait.FOCUSED, Trait.PASSWORD)), frame));
        assertFalse(RunGame.secretFocused(reading(false, null), frame));
    }

    private static UiTree field(Trait... traits) {
        return new UiTree(List.of(new UiNode("field", "", "", "android.widget.EditText", "com.example.app",
                new Rectangle(0, 0, 10, 10), Set.of(traits), List.of())));
    }

    /** A game that {@code reads} trees or none, {@code tree} the frame's; null when it does not read. */
    private static Reach reading(boolean reads, UiTree tree) {
        return (Reach) Proxy.newProxyInstance(Reach.class.getClassLoader(), new Class<?>[]{Reach.class},
                (proxy, asked, arguments) -> switch (asked.getName()) {
                    case "readsTrees" -> reads;
                    case "treeOn" -> Optional.ofNullable(tree).map(ElementMatch::in);
                    default -> throw new AssertionError(asked);
                });
    }

    /** A step on a window is pressed there, the window left open: where the run is, before and after. */
    @Test
    void aStepOnAWindowIsPressedOnIt(@TempDir Path pictures) {
        WindowGame game = new WindowGame(pictures);
        try {
            PlanRun.Game run = RunGame.on(game.map);
            assertTrue(run.walk("ITEM_INFO"));
            assertEquals(Pressed.Result.DONE, run.press(new Step(game.info.useIt, "ITEM_INFO", "useIt")));

            assertEquals(List.of("item", "use"), game.clicked);
            assertEquals(Optional.of("ITEM_INFO"), run.where());
            assertEquals("ITEM_INFO", ScreenMaps.at());
        } finally {
            WindowGame.leave();
        }
    }

    /** A step that opens a window the map lacks, which nothing closes: the run ends there, no recovery goes round. */
    @Test
    void aStepThatOpensAWindowTheMapLacksEndsTheRun(@TempDir Path pictures) {
        WindowGame game = new WindowGame(pictures);
        game.useIsUnmapped = true;
        try {
            PlanRun.Game run = RunGame.on(game.map);
            assertTrue(run.walk("ITEM_INFO"));

            Ending.Failed end = assertThrows(Ending.Failed.class,
                    () -> run.press(new Step(game.info.useIt, "ITEM_INFO", "useIt")));

            assertTrue(end.why().startsWith("An unmapped window covers Item info."), end.why());
            assertEquals(List.of("item", "use"), game.clicked);
        } finally {
            WindowGame.leave();
        }
    }
}
