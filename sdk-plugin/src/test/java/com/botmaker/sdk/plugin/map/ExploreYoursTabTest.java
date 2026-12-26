// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The user's queue: an answer that could not be written is said in its row. */
class ExploreYoursTabTest extends ApplicationTest {

    static {
        // Read when the toolkit starts, so before ApplicationTest starts it: no display needed.
        System.setProperty("testfx.robot", "glass");
        System.setProperty("testfx.headless", "true");
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.text", "t2k");
        System.setProperty("java.awt.headless", "true");
    }

    @TempDir
    Path folder;
    private volatile Journal journal;
    private ExploreYoursTab tab;

    @Override
    public void start(Stage stage) {
        tab = new ExploreYoursTab(() -> Optional.ofNullable(journal));
        tab.show(List.of(asked("guard-1")));
        stage.setScene(new Scene((Parent) tab.node(), 500, 200));
        stage.show();
    }

    private static JournalView.ForUser asked(String id) {
        return new JournalView.ForUser(new Stop(id, StopKind.FAULT, "A", "A", "", List.of(), List.of(), Map.of(),
                List.of(), "x", 1), "What now?");
    }

    private Button resume() {
        return lookup(".button").queryAllAs(Button.class).stream().filter(b -> b.getText().equals("Resume"))
                .findFirst().orElseThrow();
    }

    private boolean says(String words) {
        return lookup(".label").queryAllAs(Labeled.class).stream().anyMatch(l -> l.isVisible()
                && l.getText().contains(words));
    }

    private void answered() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !resume().isDisabled());
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void anAnswerThatCannotBeWrittenIsSaidUntilTheNextOne() throws Exception {
        Path file = Files.writeString(folder.resolve("file"), "");
        journal = new Journal(file);
        interact(() -> resume().fire());
        answered();
        assertTrue(says("could not be written"));
        interact(() -> tab.show(List.of(asked("guard-1"), asked("guard-2"))));
        assertTrue(says("could not be written"), "another stop listed builds the rows again");

        journal = new Journal(folder.resolve("run"));
        interact(() -> resume().fire());
        assertFalse(says("could not be written"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, journal::commandWaiting);
        journal.takeCommand();
        answered();
        assertFalse(says("could not be written"));
    }

    @Test
    void anAnswerWithNoRunToTakeItIsSaid() throws Exception {
        interact(() -> resume().fire());
        answered();
        assertTrue(says("No run"));
    }
}
