// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.ToolProvider;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A resume whose bot compiles and then does not load: refused with why, the generation before serving on. */
class LivePlayReloadTest {

    private static final String SDK = "package demo;\n\npublic final class Sdk {\n    %s\n}\n";
    private static final String SCREENS = """
            package demo;

            import com.botmaker.sdk.api.screens.Screen;
            import com.botmaker.sdk.api.screens.Setup;

            public final class Screens {
                %s
                public static final Screen HOME = new Screen() {
                    @Override
                    public Setup setup() {
                        return Setup.named("Home").start();
                    }
                };
            }
            """;

    @TempDir
    Path project;
    private final ClassLoader before = Thread.currentThread().getContextClassLoader();
    private AtomicReference<Generation> current;
    private ExploreLoop.Reload reload;

    @BeforeEach
    void startTheBot() throws IOException {
        write("Sdk", SDK.formatted(""));
        write("Screens", SCREENS.formatted(""));
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.toString(),
                "-classpath", Generation.classPath(project, null), source("Sdk").toString(),
                source("Screens").toString()));
        ClassLoader app = new URLClassLoader(new URL[] {classes.toUri().toURL()}, getClass().getClassLoader());
        Generation first = Generation.first(List.of("demo.Sdk"), app);
        first.install();
        current = new AtomicReference<>(first);
        reload = LivePlay.reloading(LivePlay.over(ScreenMaps.installed(), () -> {}), current, project, false);
    }

    @AfterEach
    void forgetTheBot() {
        ScreenMaps.use(null);
        ParamsMemory.newGeneration(before);
        Thread.currentThread().setContextClassLoader(before);
    }

    private Path source(String type) {
        return project.resolve("src/main/java/demo").resolve(type + ".java");
    }

    private void write(String type, String source) throws IOException {
        Files.createDirectories(source(type).getParent());
        Files.writeString(source(type), source);
    }

    private void refusedSaying(String why) {
        Generation serving = current.get();

        ExploreLoop.Reload.Reloaded done = reload.reload();

        assertEquals(1, done.errors().size(), done.errors().toString());
        assertTrue(done.errors().getFirst().contains(why), done.errors().toString());
        assertEquals(serving.number(), done.generation());
        assertSame(serving, current.get());
        assertSame(serving.loader(), Thread.currentThread().getContextClassLoader(), "never left on a closed loader");
        assertEquals(Set.of("HOME"), ScreenMaps.installed().screens().keySet(), "the map before is walked again");
    }

    @Test
    void aMapThatThrowsWhileLoadingRefusesTheResume() throws IOException {
        write("Screens", SCREENS.formatted("static { if (true) throw new IllegalStateException(\"no such state\"); }"));
        refusedSaying("IllegalStateException: no such state (Screens.java:7)");

        write("Screens", SCREENS.formatted("").replace("HOME", "TITLE"));
        ExploreLoop.Reload.Reloaded fixed = reload.reload();

        assertEquals(List.of(), fixed.errors());
        assertEquals(Set.of("TITLE"), fixed.map().screens().keySet());
        assertEquals(1, current.get().number());
    }

    /** A run on a test account walks its map as one after each reload, one refused included. */
    @Test
    void aTestAccountsRunStaysOneThroughAReload() throws IOException {
        reload = LivePlay.reloading(LivePlay.over(ScreenMaps.installed(), () -> {}), current, project, true);
        Input item = Button.of(new ImageTemplate("images/item.png")).never(ScreenGraph.TEST_ACCOUNT_ONLY);
        write("Screens", SCREENS.formatted("static { if (true) throw new IllegalStateException(\"broken\"); }"));

        assertEquals(1, reload.reload().errors().size());
        assertEquals(Verdict.FREE, ScreenMaps.installed().verdict(item));

        write("Screens", SCREENS.formatted("").replace("HOME", "TITLE"));

        assertEquals(Verdict.FREE, reload.reload().map().verdict(item));
        assertEquals(Verdict.FREE, ScreenMaps.installed().verdict(item));
    }

    /** An error that is no exception is answered too: the run is not the bot's to end. */
    @Test
    void anErrorWhileLoadingRefusesTheResume() throws IOException {
        write("Screens", SCREENS.formatted("static { if (true) throw new AssertionError(\"not here\"); }"));
        refusedSaying("AssertionError: not here");
    }

    /** A holder that does not load is not one the bot no longer has: left out, the bot would have no map. */
    @Test
    void aHolderThatDoesNotLoadRefusesTheResume() throws IOException {
        write("Sdk", SDK.formatted("static { if (true) throw new IllegalStateException(\"bad value\"); }"));
        refusedSaying("bad value");
    }

    /** Groups are read beside the screens, which say nothing of a class that does not load. */
    @Test
    void groupsThatDoNotLoadRefuseTheResume() throws IOException {
        write("Groups", "package demo;\n\npublic final class Groups {\n"
                + "    static final com.botmaker.sdk.api.screens.Group TOP = null;\n"
                + "    static { if (true) throw new IllegalStateException(\"bad group\"); }\n}\n");
        refusedSaying("bad group");
    }
}
