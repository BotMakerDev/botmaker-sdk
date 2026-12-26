// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore.tree;

import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeTellsTest {

    private static final Rectangle FRAME = new Rectangle(0, 0, 1080, 1920);

    private static UiNode node(String cls, String id, String text, String label, Rectangle box, Set<Trait> traits,
                               UiNode... children) {
        return new UiNode(id, text, label, cls, "app", box, traits, List.of(children));
    }

    /** Sword x Staff's window: one view the game is drawn on, clickable or not, beside a cutout or not. */
    private static UiNode game(Rectangle view, Set<Trait> traits) {
        return node("android.widget.FrameLayout", "", "", "", FRAME, Set.of(),
                node("android.view.View", "app:id/unitySurfaceView", "", "Game view", view, traits));
    }

    @Test
    void aViewTheGameIsDrawnOnTellsNothing() {
        assertFalse(TreeTells.tells(new UiTree(List.of(game(FRAME, Set.of())))));
        assertFalse(TreeTells.tells(new UiTree(List.of(game(FRAME, EnumSet.of(Trait.CLICKABLE))))));
        assertFalse(TreeTells.tells(new UiTree(List.of(game(new Rectangle(0, 80, 1080, 1840), Set.of())))));
        // Android's bars are named by their id alone, on every screen.
        assertFalse(TreeTells.tells(new UiTree(List.of(game(FRAME, Set.of()), node("android.view.View",
                "android:id/statusBarBackground", "", "", new Rectangle(0, 0, 1080, 60), Set.of())))));
        assertFalse(TreeTells.tells(new UiTree(List.of())));
    }

    /** A game between black bars, and one drawn in a web view that says its page's title. */
    @Test
    void aGameNotFillingTheFrameOrDrawnInAWebViewTellsNothing() {
        assertFalse(TreeTells.tells(new UiTree(List.of(game(new Rectangle(0, 240, 1080, 1440), Set.of())))));
        assertFalse(TreeTells.tells(new UiTree(List.of(
                node("android.webkit.WebView", "", "My game", "", FRAME, Set.of())))));
    }

    /** A button over the game marks no screen, so the game's screen is still found by its picture. */
    @Test
    void aLoneButtonOverTheGameTellsNothing() {
        assertFalse(TreeTells.tells(new UiTree(List.of(game(FRAME, Set.of()), node("android.widget.ImageView",
                "ads:id/close", "", "Close", new Rectangle(1000, 0, 80, 80), EnumSet.of(Trait.CLICKABLE))))));
    }

    @Test
    void anAndroidPageTells() {
        assertTrue(TreeTells.tells(new UiTree(List.of(node("android.widget.FrameLayout", "", "", "", FRAME, Set.of(),
                node("android.widget.TextView", "android:id/title", "Network & internet", "",
                        new Rectangle(60, 200, 700, 60), Set.of()))))));
        assertTrue(TreeTells.tells(new UiTree(List.of(node("android.widget.FrameLayout", "", "", "", FRAME, Set.of(),
                node("android.widget.ImageButton", "app:id/up", "", "", new Rectangle(0, 60, 90, 90),
                        EnumSet.of(Trait.CLICKABLE)))))));
    }

    @Test
    void aSheetOverTheGameTells() {
        assertTrue(TreeTells.tells(new UiTree(List.of(game(FRAME, Set.of()), node("android.widget.TextView",
                "gms:id/main_title", "Choose an account", "", new Rectangle(100, 900, 800, 80), Set.of())))));
    }

    @Test
    void aWebsitesHeadingTells() {
        assertTrue(TreeTells.tells(new UiTree(List.of(node("web:RootWebArea", "", "", "", FRAME, Set.of(),
                node("web:heading", "", "", "Pricing", FRAME, Set.of()))))));
    }
}
