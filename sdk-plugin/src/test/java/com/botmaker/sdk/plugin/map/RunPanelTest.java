// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.run.RunWatcher;
import com.botmaker.plugin.api.run.ViewedRun;
import com.botmaker.sdk.internal.observe.RunEvent;
import com.botmaker.sdk.internal.observe.RunFrames;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.internal.explore.Agent;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.FindingKind;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.StopRole;
import com.botmaker.sdk.internal.screens.MapWalk;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.screen.ScreenCapture;
import javafx.geometry.Orientation;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Run tab beside the map, headless: the runs watched, who works on what, the feed, the stop pinned, no journal. */
class RunPanelTest extends ApplicationTest {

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

    /** What the fake host says of a run: the explore run's JVM up or not. */
    private boolean running;
    /** The process the fake host runs; none known by default. */
    private OptionalLong pid = OptionalLong.empty();
    private Journal journal;
    /** The bot's live runs the fake host lists, oldest first; and the watches open now, by run. */
    private volatile List<ViewedRun> goingRuns = List.of();
    private final Map<String, RunWatcher> watchers = new ConcurrentHashMap<>();
    /** The panel's clock, in milliseconds. */
    private volatile long clock = 10_000;
    private RunPanel panel;
    private Stage stage;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
    }

    @BeforeEach
    void build() {
        journal = new Journal(folder.resolve("explore"));
        interact(() -> {
            panel = new RunPanel(services(), () -> ScreenGraph.of(Map.of()), () -> Optional.of(journal), () -> clock);
            stage.setScene(new Scene((Region) panel.node(), 900, 600));
            stage.show();
            // The window is every test class's: one before this may have given it a size of its own.
            stage.sizeToScene();
        });
    }

    /**
     * Two live runs: a chip each, the newest watched; its frame shows once it told its device, a pick moves the watch,
     * and a hidden panel watches nothing.
     */
    @Test
    void liveRunsAreChipsAndTheShownOneIsWatched() {
        List<ViewedRun> two = List.of(new ViewedRun("r-1", "GoogleSignIn"), new ViewedRun("r-2", "GoogleSignIn"));
        goingRuns = two;
        interact(() -> panel.going(two));
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(List.of("r-2"), List.copyOf(watchers.keySet()));
        assertEquals("r-2", panel.watchedRun());
        RunWatcher watcher = watchers.get("r-2");
        watcher.frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(0, panel.runTab().frameScale(), 0, "no frame before the run told its device");

        watcher.telemetry(RunFrames.encode(new RunEvent.Device("BotMaker_android-34_v2_fast (2)")));
        watcher.frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> stage.getScene().getRoot().layout());
        assertTrue(panel.runTab().frameScale() > 0);
        assertEquals(List.of(RunChips.DEVICE_NOT_KNOWN, "BotMaker_android-34_v2_fast (2)*"), panel.runChipTexts());

        List<Button> buttons = lookup(".explore-run-chip").queryAllAs(Button.class).stream().toList();
        assertTrue(buttons.stream().noneMatch(Button::isMnemonicParsing), "a device's _ is shown, not a mnemonic");
        Button first = buttons.getFirst();
        interact(first::fire);
        assertEquals(List.of("r-1"), List.copyOf(watchers.keySet()));

        interact(() -> stage.getScene().setRoot(new Pane()));
        assertTrue(watchers.isEmpty(), "hidden: nothing watched");
        assertEquals(null, panel.watchedRun());
    }

    /** A window hidden and shown again, its scene kept: as Studio does with a bot's windows left for another's. */
    @Test
    void aHiddenWindowWatchesNothingUntilItIsShownAgain() {
        List<ViewedRun> one = List.of(new ViewedRun("r-1", "GoogleSignIn"));
        goingRuns = one;
        interact(() -> panel.going(one));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("r-1", panel.watchedRun());

        interact(stage::hide);
        assertTrue(watchers.isEmpty(), "hidden: nothing watched");

        interact(stage::show);
        interact(() -> panel.going(one));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("r-1", panel.watchedRun(), "shown again: watched again");
    }

    /** The shown run ends: its note and frame stay a moment, and a late frame of it is never drawn as another's. */
    @Test
    void endedRunIsHeldAndItsLateFrameDropped() {
        List<ViewedRun> two = List.of(new ViewedRun("r-1", "GoogleSignIn"), new ViewedRun("r-2", "GoogleSignIn"));
        goingRuns = two;
        interact(() -> panel.going(two));
        WaitForAsyncUtils.waitForFxEvents();
        RunWatcher old = watchers.get("r-2");
        old.telemetry(RunFrames.encode(new RunEvent.Device("copy 2")));
        WaitForAsyncUtils.waitForFxEvents();

        goingRuns = List.of(two.getFirst());
        old.ended();
        WaitForAsyncUtils.waitForFxEvents();
        sleep(300);
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals("r-1", panel.watchedRun(), "follows the newest run left");
        watchers.get("r-1").telemetry(RunFrames.encode(new RunEvent.Device("copy 1")));
        WaitForAsyncUtils.waitForFxEvents();
        old.frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> stage.getScene().getRoot().layout());
        assertEquals(0, panel.runTab().frameScale(), 0, "r-2's late frame is not r-1's");
    }

    /** A capture that failed a moment says so, and its note goes with the next frame drawn. */
    @Test
    void aFrameClearsTheCaptureNote() {
        List<ViewedRun> one = List.of(new ViewedRun("r-1", "GoogleSignIn"));
        goingRuns = one;
        interact(() -> panel.going(one));
        WaitForAsyncUtils.waitForFxEvents();
        RunWatcher watcher = watchers.get("r-1");
        watcher.telemetry(RunFrames.encode(new RunEvent.Device("copy 1")));
        WaitForAsyncUtils.waitForFxEvents();

        watcher.unavailable("The run's screen could not be captured just now.");
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("The run's screen could not be captured just now.", panel.runTab().noteText());

        watcher.frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("", panel.runTab().noteText(), "the frame came back");
    }

    /** The only run ends: the note says so while its frame is held. */
    @Test
    void lastRunEndedSaysSo() {
        List<ViewedRun> one = List.of(new ViewedRun("r-1", "GoogleSignIn"));
        goingRuns = one;
        interact(() -> panel.going(one));
        WaitForAsyncUtils.waitForFxEvents();

        goingRuns = List.of();
        watchers.get("r-1").ended();
        WaitForAsyncUtils.waitForFxEvents();
        sleep(300);
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(null, panel.watchedRun());
        assertEquals("This run ended; the frame stays as last seen.", panel.runTab().noteText());
    }

    /** A run that never tells its device still shows, once it had time to. */
    @Test
    void silentRunShowsAfterTheWait() {
        List<ViewedRun> one = List.of(new ViewedRun("r-1", "GoogleSignIn"));
        goingRuns = one;
        interact(() -> panel.going(one));
        WaitForAsyncUtils.waitForFxEvents();

        clock += RunPanel.DEVICE_WAIT_MILLIS;
        watchers.get("r-1").frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> stage.getScene().getRoot().layout());

        assertTrue(panel.runTab().frameScale() > 0);
        assertTrue(panel.runTab().noteText().startsWith("This run told no device"), panel.runTab().noteText());
    }

    @Test
    void feedShowsNewestFirst() {
        running = true;
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.NewScreen("HOME", null, null, 2_000));
        journal.append(new ExploreEvent.NewScreen("SHOP", "HOME", "shop", 3_000));
        journal.append(new ExploreEvent.GoalMet("GOLD", 4_000));

        interact(() -> panel.show(JournalView.of(journal)));

        List<String> lines = panel.feedLines();
        assertEquals(4, lines.size());
        assertTrue(lines.get(0).endsWith("🎯 GOLD met"), lines.get(0));
        assertTrue(lines.get(1).endsWith("✚ SHOP, from HOME by shop"), lines.get(1));
        assertTrue(lines.get(3).endsWith("▶ Began"), lines.get(3));
        assertEquals("Explorer is on SHOP · 7 s", panel.nowText());
        assertEquals("Why: HOME.shop opened it", panel.whyText());
    }

    @Test
    void openStopIsPinned() {
        running = true;
        Stop stop = new Stop("MISSING_FACT-1", StopKind.MISSING_FACT, "HOME", "HOME#10,10", "", List.of(), List.of(),
                Map.of(), List.of(), "the gold no readout reads", 2_000);
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.Stopped(stop, false, 2_000));
        journal.append(new ExploreEvent.Claude("crop_pictures", 3_000));

        interact(() -> panel.show(JournalView.of(journal)));

        List<String> pinned = panel.pinnedLines();
        assertEquals(2, pinned.size());
        assertTrue(pinned.get(0).startsWith("⏸ MISSING_FACT-1"), pinned.get(0));
        assertTrue(pinned.get(0).endsWith("the gold no readout reads"), pinned.get(0));
        assertEquals("Claude: crop_pictures", pinned.get(1));
        assertEquals("The run waits on Claude: HOME: the gold no readout reads · 8 s", panel.nowText());
        assertEquals("", panel.whyText(), "no press led there: none is made up");
        assertFalse(panel.feedLines().stream().anyMatch(l -> l.contains("crop_pictures")), "Claude's calls are pinned");

        journal.append(new ExploreEvent.Fixed("MISSING_FACT-1", "a readout", 4_000));
        interact(() -> panel.show(JournalView.of(journal)));
        assertEquals(List.of(), panel.pinnedLines(), "a fixed stop is not pinned");
    }

    /** A stop handed to the user is listed for them; its Ignore writes the run's resume with ignore. */
    @Test
    void theUsersStopsAreListedWithTheirButtons() throws InterruptedException {
        running = true;
        Stop buy = new Stop("no_verdict-1", StopKind.NO_VERDICT, "SHOP", "SHOP", "", List.of(), List.of(), Map.of(),
                List.of(), "Buy has no verdict", 2_000);
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.Stopped(buy, false, 2_000));
        journal.append(new ExploreEvent.Asked(buy.id(), "Buy costs real money: spends or never?", 3_000));

        interact(() -> panel.show(JournalView.of(journal)));

        assertEquals(List.of("❓ no_verdict-1 — No verdict on SHOP: Buy costs real money: spends or never?"),
                panel.yourLines());
        assertTrue(panel.feedLines().getFirst().endsWith(
                        "❓ no_verdict-1 for you: Buy costs real money: spends or never?"),
                panel.feedLines().getFirst());
        clickOn("For you (1)");
        clickOn("Ignore");
        for (int i = 0; i < 50 && !journal.commandWaiting(); i++) Thread.sleep(20);
        assertEquals(Optional.of(new Journal.Command.Resume(buy.id(), true)), journal.takeCommand());

        journal.append(new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 4_000));
        running = false;
        interact(() -> panel.show(JournalView.of(journal)));
        assertEquals(List.of(), panel.yourLines(), "nothing to resume once the run ended");
    }

    /** A run told what to map shows it, a chip per agent, chips on the feed and who works on the stop. */
    @Test
    void aGoalRunShowsItsCrew() {
        running = true;
        Stop unknown = new Stop("unknown-1", StopKind.UNKNOWN_SCREEN, "", "HOME.shop→?", "/gone/unknown-1.png",
                List.of(), List.of(), Map.of(), List.of("shop"), "a screen not on the map", 4_000);
        journal.append(new ExploreEvent.Began(false, "reach the shop", 1_000));
        journal.append(new ExploreEvent.NewScreen("HOME", null, null, 2_000));
        journal.append(new ExploreEvent.Tried("HOME", "shop", ExploreLoop.Mode.UNTRIED, MapWalk.Arrival.UNKNOWN, 3_000));
        journal.append(new ExploreEvent.Stopped(unknown, false, 4_000));
        journal.append(new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, 1, 124_000, 4_000));

        interact(() -> panel.show(JournalView.of(journal)));

        assertEquals("Maps reach the shop · HOME › ? (depth 1)", panel.mappingText(),
                "off the map, one step past HOME");
        assertEquals("Reader reads a screen not on the map · 6 s", panel.nowText());
        assertEquals("Why: HOME.shop was pressed", panel.whyText());
        assertEquals(List.of("Explorer · Waiting", "● Reader · Working", "Evaluator · Idle", "Coordinator · Idle",
                "Mechanic · Idle"), panel.chipLines(), "a dot on the one working");
        interact(() -> panel.pickChip(Agent.READER));
        assertTrue(panel.crewTab().headingText().startsWith("Reader · Working · on unknown-1"),
                panel.crewTab().headingText());
        assertEquals(Agent.COORDINATOR, panel.feedRows().getFirst().agent(), "the lease is the Coordinator's line");
        assertTrue(panel.feedLines().getFirst().endsWith("⇢ unknown-1 to Reader"), "named as its chip is");
        assertEquals("/gone/unknown-1.png", panel.feedRows().get(1).frame(), "the stop's row names its frame");
    }

    /** A session is counted when its stop is handed over, before its log is there: the empty log says it just started. */
    @Test
    void aWorkerThatJustStartedIsNotSaidToHaveNoSession() throws InterruptedException {
        running = true;
        Stop unknown = new Stop("unknown-1", StopKind.UNKNOWN_SCREEN, "", "HOME.shop→?", "", List.of(), List.of(),
                Map.of(), List.of("shop"), "a screen not on the map", 2_000);
        journal.append(new ExploreEvent.Began(false, "reach the shop", 1_000));
        journal.append(new ExploreEvent.Stopped(unknown, false, 2_000));
        journal.append(new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, 1, 124_000, 2_000));
        interact(() -> panel.show(JournalView.of(journal)));

        interact(() -> panel.pickChip(Agent.READER));
        for (int i = 0; i < 100 && panel.reading(); i++) Thread.sleep(20);
        WaitForAsyncUtils.waitForFxEvents();
        interact(panel::readCrew);
        assertEquals("Its session has just started: nothing written yet", panel.crewTab().emptyText());

        interact(() -> panel.crewTab().select(Agent.EVALUATOR));
        interact(panel::readCrew);
        assertEquals("No session yet", panel.crewTab().emptyText());
    }

    @Test
    void aRunWithoutAGoalShowsNoChips() {
        running = true;
        journal.append(new ExploreEvent.Began(false, 1_000));

        interact(() -> panel.show(JournalView.of(journal)));

        assertEquals(List.of(), panel.chipLines());
        assertEquals("Maps everything: Claude works the stops · on no screen of the map yet", panel.mappingText());
    }

    /** A chip's click opens the Crew tab on its agent, which shows that worker's log as it was written. */
    @Test
    void aChipOpensTheCrewTabOnItsAgentsLiveLog() throws IOException, InterruptedException {
        running = true;
        Stop unknown = new Stop("unknown-1", StopKind.UNKNOWN_SCREEN, "", "HOME.shop→?", "", List.of(), List.of(),
                Map.of(), List.of("shop"), "a screen not on the map", 2_000);
        journal.append(new ExploreEvent.Began(false, "reach the shop", 1_000));
        journal.append(new ExploreEvent.Stopped(unknown, false, 2_000));
        journal.append(new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, 1, 124_000, 2_000));
        Path log = journal.workerLog("unknown-1");
        Files.createDirectories(log.getParent());
        Files.writeString(log, String.join("\n",
                "{\"type\":\"system\",\"subtype\":\"init\",\"model\":\"claude-sonnet-5-5\"}",
                "{\"type\":\"assistant\",\"message\":{\"content\":[{\"type\":\"thinking\",\"thinking\":\"The frame "
                        + "shows Settings.\"}]}}",
                "{\"type\":\"assistant\",\"message\":{\"content\":[{\"type\":\"tool_use\",\"name\":"
                        + "\"mcp__botmaker__botmaker_sdk_read_map\",\"input\":{}}]}}",
                "{\"type\":\"result\",\"subtype\":\"success\",\"num_turns\":2,\"duration_ms\":4000}",
                "{\"type\":\"system\",\"subtype\":\"init\",\"model\":\"claude-sonnet-5-5\"}",
                "{\"type\":\"assistant\",\"message\":{\"content\":[{\"type\":\"text\",\"text\":\"Trying again"));
        interact(() -> panel.show(JournalView.of(journal)));

        interact(() -> panel.pickChip(Agent.READER));
        // The click's own read, off the FX thread, is over before the one read here.
        for (int i = 0; i < 100 && panel.reading(); i++) Thread.sleep(20);
        WaitForAsyncUtils.waitForFxEvents();
        interact(panel::readCrew);

        assertEquals("Crew", panel.tabShown());
        assertEquals(Agent.READER, panel.crewTab().selected());
        assertEquals(List.of("unknown-1", "unknown-1 · try 2"), panel.crewTab().sessionTitles());
        assertEquals(List.of("Started: claude-sonnet-5-5"), panel.crewTab().logLines(),
                "the newest session followed; its half-written line not shown yet");

        Files.writeString(log, ".\"}]}}\n", StandardOpenOption.APPEND);
        interact(panel::readCrew);
        assertEquals(List.of("Started: claude-sonnet-5-5", "Said: Trying again."), panel.crewTab().logLines());

        // Away and back before any read of the other agent: nothing new in the Reader's log, yet it shows again.
        interact(() -> {
            panel.crewTab().select(Agent.EVALUATOR);
            panel.crewTab().select(Agent.READER);
        });
        interact(panel::readCrew);
        assertEquals(List.of("Started: claude-sonnet-5-5", "Said: Trying again."), panel.crewTab().logLines());

        interact(() -> panel.pickChip(Agent.EXPLORER));
        assertEquals(List.of(), panel.crewTab().logLines(), "the run's own code writes no session");
    }

    @Test
    void theFrameFitsWholeByWidthAndHeight() {
        assertEquals(500.0 / 2400, ExploreRunTab.fit(1080, 2400, 600, 500), 1e-9, "a tall frame by its height");
        assertEquals(600.0 / 1920, ExploreRunTab.fit(1920, 1080, 600, 500), 1e-9, "a wide frame by its width");
        assertEquals(0, ExploreRunTab.fit(1080, 2400, 0, 500));

        BufferedImage tall = new BufferedImage(1080, 2400, BufferedImage.TYPE_INT_RGB);
        interact(() -> {
            panel.runTab().frame(ScreenCapture.toFxImage(tall), Map.of());
            stage.getScene().getRoot().layout();
        });
        double scale = panel.runTab().frameScale(), room = panel.runTab().game().getLayoutBounds().getHeight();
        assertTrue(room > 0 && room < stage.getScene().getHeight(), "the game has a part of the panel: " + room);
        assertTrue(scale > 0 && 2400 * scale <= room, "drawn whole in the game's part, " + room + " high: " + scale);
    }

    @Test
    void theUsersCountIsInItsTabsTitleAndTheSummarySaysWhatIsLeftOpen() {
        running = true;
        Stop buy = new Stop("no_verdict-1", StopKind.NO_VERDICT, "SHOP", "SHOP", "", List.of(), List.of(), Map.of(),
                List.of(), "Buy has no verdict", 2_000);
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.Stopped(buy, false, 2_000));
        journal.append(new ExploreEvent.Asked(buy.id(), "Buy costs real money: spends or never?", 3_000));
        journal.append(new ExploreEvent.Finding(FindingKind.BAD_MAP, "frame 3", "Home is marked by Private DNS",
                3_500));

        interact(() -> panel.show(JournalView.of(journal)));

        assertEquals("For you (1)", panel.yoursTitle());
        assertEquals(List.of("The run goes on: its summary is written at its end",
                "⚑ " + FindingKind.BAD_MAP.displayName() + ": Home is marked by Private DNS (frame 3)"),
                panel.summaryLines());
    }

    @Test
    void killedRunShowsEnded() {
        Stop stop = new Stop("GUARD-1", StopKind.GUARD, "HOME", "HOME", "", List.of(), List.of(), Map.of(), List.of(),
                "a foreign window", 2_000);
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.Stopped(stop, false, 4_000));

        // Its JVM was stopped from Studio: no Ended line, and the host runs nothing.
        interact(() -> panel.show(JournalView.of(journal)));

        assertEquals("Last explore run: 0:00:03 · 0 screens known (+0 new) · 0 stops fixed · ended", panel.nowText());
        assertEquals(List.of(), panel.pinnedLines(), "nothing waits on Claude");
        assertEquals(List.of("The run ended without its summary"), panel.summaryLines());
    }

    @Test
    void runRestartedOnTheRebuiltSdkIsLive() {
        long processBegan = ProcessHandle.current().info().startInstant().orElseThrow().toEpochMilli();
        journal.append(new ExploreEvent.Began(true, 1_000));
        // The SDK's reload started a new process long after the run began, which goes on from its memory.
        journal.append(new ExploreEvent.Restarted("fault-3", true, processBegan + 500));

        running = true;
        pid = OptionalLong.of(ProcessHandle.current().pid());
        interact(() -> panel.show(JournalView.of(journal)));

        assertTrue(panel.nowText().startsWith("Explorer starts again on the rebuilt SDK"), panel.nowText());
    }

    @Test
    void laterRunIsNotTheExploreRun() {
        Stop stop = new Stop("GUARD-1", StopKind.GUARD, "HOME", "HOME", "", List.of(), List.of(), Map.of(), List.of(),
                "a foreign window", 2_000);
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.Stopped(stop, false, 4_000));

        // The explore run was killed; the host now runs a process that began long after it: the bot's own run.
        running = true;
        pid = OptionalLong.of(ProcessHandle.current().pid());
        interact(() -> panel.show(JournalView.of(journal)));

        assertTrue(panel.nowText().endsWith("ended"), panel.nowText());
        assertEquals(List.of(), panel.pinnedLines());
    }

    @Test
    void claudeBeforeTheStopIsNotPinned() {
        running = true;
        Stop first = new Stop("MISSING_FACT-1", StopKind.MISSING_FACT, "HOME", "HOME#10,10", "", List.of(), List.of(),
                Map.of(), List.of(), "the gold no readout reads", 2_000);
        Stop second = new Stop("MISSING_FACT-2", StopKind.MISSING_FACT, "SHOP", "SHOP#5,5", "", List.of(), List.of(),
                Map.of(), List.of(), "the gems no readout reads", 5_000);
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.Stopped(first, false, 2_000));
        journal.append(new ExploreEvent.Claude("edit_map", 3_000));
        journal.append(new ExploreEvent.Fixed("MISSING_FACT-1", "a readout", 4_000));
        journal.append(new ExploreEvent.Stopped(second, false, 5_000));

        interact(() -> panel.show(JournalView.of(journal)));

        assertEquals("Claude: not on it yet", panel.pinnedLines().get(1));
    }

    @Test
    void noJournalShowsEmpty() {
        // The scene's tick read the journal folder, which no run ever made.
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> panel.show(JournalView.of(journal)));

        assertEquals(List.of(), panel.feedLines());
        assertEquals(List.of(), panel.pinnedLines());
        assertTrue(panel.nowText().startsWith("No explore run yet"), panel.nowText());
    }

    /** A screen picked comes to the front; back on Run, the feed is where it was left. The same pick moves nothing. */
    @Test
    void theRunTabComesBackWhereItWasLeft() {
        running = true;
        journal.append(new ExploreEvent.Began(false, 1_000));
        for (int i = 0; i < 200; i++) journal.append(new ExploreEvent.NewScreen("S" + i, "HOME", "b" + i, 2_000 + i));
        SidePanel[] side = new SidePanel[1];
        interact(() -> {
            stage.getScene().setRoot(new Pane());
            side[0] = new SidePanel(new Label("the screen"), panel.node());
            side[0].show(SidePanel.Tab.RUN);
            stage.getScene().setRoot((Parent) side[0].node());
            panel.show(JournalView.of(journal));
        });
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> feedBar().setValue(0.5));
        double left = feedBar().getValue();
        assertTrue(left > 0, "scrolled: " + left);

        interact(() -> side[0].screen("SHOP_1"));
        assertEquals(SidePanel.Tab.SCREEN, side[0].showing());
        assertTrue(lookup("the screen").tryQuery().isPresent());
        assertTrue(lookup("SHOP_1").tryQuery().isPresent(), "the tab is named after the screen");

        clickOn("Run");
        assertEquals(SidePanel.Tab.RUN, side[0].showing());
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(left, feedBar().getValue(), 0.02);
        interact(() -> side[0].screen("SHOP_1"));
        assertEquals(SidePanel.Tab.RUN, side[0].showing(), "the same pick, told again by a redraw");
        clickOn("Run");
        assertEquals(SidePanel.Tab.RUN, side[0].showing(), "one tab always shows");
    }

    /** The feed's upright scroll bar. */
    private ScrollBar feedBar() {
        return panel.node().lookupAll(".list-view .scroll-bar").stream().map(ScrollBar.class::cast)
                .filter(bar -> bar.getOrientation() == Orientation.VERTICAL && bar.isVisible())
                .findFirst().orElseThrow();
    }

    private StudioServices services() {
        Runs runs = new Runs() {
            @Override
            public void start() {
            }

            @Override
            public void stop() {
            }

            @Override
            public boolean isRunning() {
                return running;
            }

            @Override
            public OptionalLong pid() {
                return pid;
            }

            @Override
            public AutoCloseable onStateChanged(Consumer<Boolean> listener) {
                return () -> {
                };
            }

            @Override
            public AutoCloseable onTelemetry(Consumer<byte[]> listener) {
                return () -> {
                };
            }

            @Override
            public List<ViewedRun> going() {
                return goingRuns;
            }

            @Override
            public AutoCloseable onGoing(Runnable changed) {
                return () -> {
                };
            }

            @Override
            public AutoCloseable watch(String runId, RunWatcher watcher) {
                watchers.put(runId, watcher);
                return () -> watchers.remove(runId);
            }
        };
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return folder;
            }

            @Override
            public Path resourcesDir() {
                return folder;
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

            @Override
            public Runs runs() {
                return runs;
            }

            @Override
            public Optional<Path> stateDir() {
                return Optional.of(folder.resolve("state"));
            }
        };
    }
}
