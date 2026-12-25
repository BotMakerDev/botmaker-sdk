// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.launch;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.session.launch.BackgroundLauncher;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The launch buttons, headless, over a private bring-up the test holds: one start at a time, whichever is pressed. */
class QuickLaunchTest extends ApplicationTest {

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

    private static final LaunchSpec GAME = new LaunchSpec(LaunchKind.STEAM, "570");

    @TempDir
    Path project;
    @TempDir
    Path otherProject;

    private final List<String> said = new ArrayList<>();
    private final List<BackgroundLauncher.Report> started = new ArrayList<>();

    @Override
    public void start(Stage stage) {
        // No window: a button is pressed by fire(), which a disabled one ignores.
    }

    @Test
    void twoPressesDuringABringUpStartOne() {
        Button button = button(project, GAME);
        press(button);
        report(true, "Bringing up…");
        assertEquals(List.of("Bringing up…"), said, "the progress is shown");
        press(button);
        assertEquals(1, started.size());

        report(true, "Running");
        assertEquals(List.of("Bringing up…", "Running"), said);
        press(button);
        assertEquals(2, started.size(), "it is up: the button works again");
    }

    @Test
    void aButtonPointedAgainDuringABringUpWaitsToo() {
        Button pressed = button(project, GAME);
        press(pressed);
        report(true, "Bringing up…");
        interact(() -> bind(pressed, project, new LaunchSpec(LaunchKind.STEAM, "440")));
        Button another = button(project, GAME);
        Button elsewhere = button(otherProject, GAME);
        press(pressed);
        press(another);
        assertEquals(1, started.size());
        assertFalse(elsewhere.isDisabled(), "another project's game may start");

        report(false, "Couldn't start");
        assertFalse(pressed.isDisabled());
        assertFalse(another.isDisabled());
    }

    @Test
    void aButtonWithNoTargetStaysOffWhenAStartEnds() {
        Button button = button(project, GAME);
        press(button);
        interact(() -> QuickLaunch.bind(button, null, services(project), this::say));
        report(false, "Refused at once");
        assertTrue(button.isDisabled());
        interact(() -> bind(button, project, GAME));
        assertFalse(button.isDisabled());
    }

    @Test
    void aStartThatThrowsGivesTheButtonBack() {
        Button button = new Button();
        interact(() -> {
            QuickLaunch.bind(button, GAME, services(project), this::say, (b, spec, report, services, ended) -> {
                throw new IllegalStateException("no settings");
            });
            assertThrows(IllegalStateException.class, () -> button.getOnAction().handle(null));
        });
        assertFalse(button.isDisabled());
    }

    private Button button(Path of, LaunchSpec spec) {
        Button button = new Button();
        interact(() -> bind(button, of, spec));
        return button;
    }

    private void bind(Button button, Path of, LaunchSpec spec) {
        QuickLaunch.bind(button, spec, services(of), this::say, (b, asked, report, services, ended) ->
                started.add(QuickLaunch.untilUp(line -> report.accept(true, line), (ok, message) -> {
                    ended.run();
                    report.accept(ok, message);
                })));
    }

    private void press(Button button) {
        interact(button::fire);
    }

    /** What the bring-up under way says next. */
    private void report(boolean ok, String message) {
        started.getLast().accept(ok, message);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void say(boolean ok, String message) {
        said.add(message);
    }

    private static StudioServices services(Path project) {
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return project;
            }

            @Override
            public Path resourcesDir() {
                return project;
            }

            @Override
            public Theme theme() {
                return null;
            }

            @Override
            public Dialogs dialogs() {
                return null;
            }

            @Override
            public PluginValues pluginValues() {
                return null;
            }

            @Override
            public History history() {
                return History.NONE;
            }
        };
    }
}
