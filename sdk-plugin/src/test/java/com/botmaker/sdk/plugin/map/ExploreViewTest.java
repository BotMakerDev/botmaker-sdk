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
import javafx.scene.control.Button;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.run.RunArguments;
import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.internal.explore.Agent;
import com.botmaker.sdk.internal.explore.ExploreBudget;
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
import com.botmaker.sdk.plugin.run.SdkRuns;
import com.botmaker.sdk.plugin.screen.ScreenCapture;
import javafx.scene.Scene;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 🔭 Explore, headless: its feed, the stop pinned, an empty journal, and Start asking for Keep exploring. */
class ExploreViewTest extends ApplicationTest {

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

    private final List<RunEntry> started = new ArrayList<>();
    /** The arguments each start with arguments was handed. */
    private final List<Map<String, ?>> startedWith = new ArrayList<>();
    /** What the fake host says of a run: the explore run's JVM up or not. */
    private boolean running;
    /** The process the fake host runs; none known by default. */
    private OptionalLong pid = OptionalLong.empty();
    private Journal journal;
    /** The bot's live runs the fake host lists, oldest first; and the watches open now, by run. */
    private volatile List<ViewedRun> goingRuns = List.of();
    private final Map<String, RunWatcher> watchers = new java.util.concurrent.ConcurrentHashMap<>();
    /** The view's clock, in milliseconds. */
    private volatile long clock = 10_000;
    private ExploreView view;
    private Stage stage;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
    }

    @BeforeEach
    void build() {
        journal = new Journal(folder.resolve("explore"));
        interact(() -> {
            view = new ExploreView(services(), () -> ScreenGraph.of(Map.of()), () -> Optional.of(journal), () -> clock);
            stage.setScene(new Scene((Region) view.node(), 900, 600));
            stage.show();
        });
    }

    /**
     * Two live runs: a chip each, the newest watched; its frame shows once it told its device, a pick moves the watch,
     * and a hidden view watches nothing.
     */
    @Test
    void liveRunsAreChipsAndTheShownOneIsWatched() {
        List<ViewedRun> two = List.of(new ViewedRun("r-1", "GoogleSignIn"), new ViewedRun("r-2", "GoogleSignIn"));
        goingRuns = two;
        interact(() -> view.going(two));
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(List.of("r-2"), List.copyOf(watchers.keySet()));
        assertEquals("r-2", view.watchedRun());
        RunWatcher watcher = watchers.get("r-2");
        watcher.frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(0, view.runTab().frameScale(), 0, "no frame before the run told its device");

        watcher.telemetry(RunFrames.encode(new RunEvent.Device("BotMaker_android-34_v2_fast (2)")));
        watcher.frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> stage.getScene().getRoot().layout());
        assertTrue(view.runTab().frameScale() > 0);
        assertEquals(List.of(RunChips.DEVICE_NOT_KNOWN, "BotMaker_android-34_v2_fast (2)*"), view.runChipTexts());

        List<Button> buttons = lookup(".explore-run-chip").queryAllAs(Button.class).stream().toList();
        assertTrue(buttons.stream().noneMatch(Button::isMnemonicParsing), "a device's _ is shown, not a mnemonic");
        Button first = buttons.getFirst();
        interact(first::fire);
        assertEquals(List.of("r-1"), List.copyOf(watchers.keySet()));

        interact(() -> stage.getScene().setRoot(new javafx.scene.layout.Pane()));
        assertTrue(watchers.isEmpty(), "hidden: nothing watched");
        assertEquals(null, view.watchedRun());
    }

    /** A window hidden and shown again, its scene kept: as Studio does with a bot's windows left for another's. */
    @Test
    void aHiddenWindowWatchesNothingUntilItIsShownAgain() {
        List<ViewedRun> one = List.of(new ViewedRun("r-1", "GoogleSignIn"));
        goingRuns = one;
        interact(() -> view.going(one));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("r-1", view.watchedRun());

        interact(stage::hide);
        assertTrue(watchers.isEmpty(), "hidden: nothing watched");

        interact(stage::show);
        interact(() -> view.going(one));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("r-1", view.watchedRun(), "shown again: watched again");
    }

    /** The shown run ends: its note and frame stay a moment, and a late frame of it is never drawn as another's. */
    @Test
    void endedRunIsHeldAndItsLateFrameDropped() {
        List<ViewedRun> two = List.of(new ViewedRun("r-1", "GoogleSignIn"), new ViewedRun("r-2", "GoogleSignIn"));
        goingRuns = two;
        interact(() -> view.going(two));
        WaitForAsyncUtils.waitForFxEvents();
        RunWatcher old = watchers.get("r-2");
        old.telemetry(RunFrames.encode(new RunEvent.Device("copy 2")));
        WaitForAsyncUtils.waitForFxEvents();

        goingRuns = List.of(two.getFirst());
        old.ended();
        WaitForAsyncUtils.waitForFxEvents();
        sleep(300);
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals("r-1", view.watchedRun(), "follows the newest run left");
        watchers.get("r-1").telemetry(RunFrames.encode(new RunEvent.Device("copy 1")));
        WaitForAsyncUtils.waitForFxEvents();
        old.frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> stage.getScene().getRoot().layout());
        assertEquals(0, view.runTab().frameScale(), 0, "r-2's late frame is not r-1's");
    }

    /** A capture that failed a moment says so, and its note goes with the next frame drawn. */
    @Test
    void aFrameClearsTheCaptureNote() {
        List<ViewedRun> one = List.of(new ViewedRun("r-1", "GoogleSignIn"));
        goingRuns = one;
        interact(() -> view.going(one));
        WaitForAsyncUtils.waitForFxEvents();
        RunWatcher watcher = watchers.get("r-1");
        watcher.telemetry(RunFrames.encode(new RunEvent.Device("copy 1")));
        WaitForAsyncUtils.waitForFxEvents();

        watcher.unavailable("The run's screen could not be captured just now.");
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("The run's screen could not be captured just now.", view.runTab().noteText());

        watcher.frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("", view.runTab().noteText(), "the frame came back");
    }

    /** The only run ends: the note says so while its frame is held. */
    @Test
    void lastRunEndedSaysSo() {
        List<ViewedRun> one = List.of(new ViewedRun("r-1", "GoogleSignIn"));
        goingRuns = one;
        interact(() -> view.going(one));
        WaitForAsyncUtils.waitForFxEvents();

        goingRuns = List.of();
        watchers.get("r-1").ended();
        WaitForAsyncUtils.waitForFxEvents();
        sleep(300);
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(null, view.watchedRun());
        assertEquals("This run ended; the frame stays as last seen.", view.runTab().noteText());
    }

    /** A run that never tells its device still shows, once it had time to. */
    @Test
    void silentRunShowsAfterTheWait() {
        List<ViewedRun> one = List.of(new ViewedRun("r-1", "GoogleSignIn"));
        goingRuns = one;
        interact(() -> view.going(one));
        WaitForAsyncUtils.waitForFxEvents();

        clock += ExploreView.DEVICE_WAIT_MILLIS;
        watchers.get("r-1").frame(new BufferedImage(54, 120, BufferedImage.TYPE_INT_RGB));
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> stage.getScene().getRoot().layout());

        assertTrue(view.runTab().frameScale() > 0);
        assertTrue(view.runTab().noteText().startsWith("This run told no device"), view.runTab().noteText());
    }

    @Test
    void feedShowsNewestFirst() {
        running = true;
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.NewScreen("HOME", null, null, 2_000));
        journal.append(new ExploreEvent.NewScreen("SHOP", "HOME", "shop", 3_000));
        journal.append(new ExploreEvent.GoalMet("GOLD", 4_000));

        interact(() -> view.show(JournalView.of(journal)));

        List<String> lines = view.feedLines();
        assertEquals(4, lines.size());
        assertTrue(lines.get(0).endsWith("🎯 GOLD met"), lines.get(0));
        assertTrue(lines.get(1).endsWith("✚ SHOP, from HOME by shop"), lines.get(1));
        assertTrue(lines.get(3).endsWith("▶ Began"), lines.get(3));
        assertTrue(view.statusText().contains("(+1 new)"), view.statusText());
        assertTrue(view.statusText().endsWith("running"), view.statusText());
    }

    @Test
    void openStopIsPinned() {
        running = true;
        Stop stop = new Stop("MISSING_FACT-1", StopKind.MISSING_FACT, "HOME", "HOME#10,10", "", List.of(), List.of(),
                Map.of(), List.of(), "the gold no readout reads", 2_000);
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.Stopped(stop, false, 2_000));
        journal.append(new ExploreEvent.Claude("crop_pictures", 3_000));

        interact(() -> view.show(JournalView.of(journal)));

        List<String> pinned = view.pinnedLines();
        assertEquals(2, pinned.size());
        assertTrue(pinned.get(0).startsWith("⏸ MISSING_FACT-1"), pinned.get(0));
        assertTrue(pinned.get(0).endsWith("the gold no readout reads"), pinned.get(0));
        assertEquals("Claude: crop_pictures", pinned.get(1));
        assertTrue(view.statusText().endsWith("⏸ waiting on Claude"), view.statusText());
        assertFalse(view.feedLines().stream().anyMatch(l -> l.contains("crop_pictures")), "Claude's calls are pinned");

        journal.append(new ExploreEvent.Fixed("MISSING_FACT-1", "a readout", 4_000));
        interact(() -> view.show(JournalView.of(journal)));
        assertEquals(List.of(), view.pinnedLines(), "a fixed stop is not pinned");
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

        interact(() -> view.show(JournalView.of(journal)));

        assertEquals(List.of("❓ no_verdict-1 — No verdict on SHOP: Buy costs real money: spends or never?"),
                view.yourLines());
        assertTrue(view.feedLines().getFirst().endsWith("❓ no_verdict-1 for you: Buy costs real money: spends or never?"),
                view.feedLines().getFirst());
        clickOn("For you (1)");
        clickOn("Ignore");
        for (int i = 0; i < 50 && !journal.commandWaiting(); i++) Thread.sleep(20);
        assertEquals(Optional.of(new Journal.Command.Resume(buy.id(), true)), journal.takeCommand());

        journal.append(new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 4_000));
        running = false;
        interact(() -> view.show(JournalView.of(journal)));
        assertEquals(List.of(), view.yourLines(), "nothing to resume once the run ended");
    }

    /** A goal run shows its goal bar, a card per agent, chips on the feed and who the stop waits on. */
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

        interact(() -> view.show(JournalView.of(journal)));

        assertEquals("🎯 reach the shop · HOME › ? (depth 1)", view.goalText(), "off the map, one step past HOME");
        assertTrue(view.statusText().endsWith("last press 7 s ago · ⏸ waiting on Reader"), view.statusText());
        assertEquals(List.of("Explorer · Waiting", "● Reader · Working", "Evaluator · Idle", "Coordinator · Idle",
                "Mechanic · Idle"), view.chipLines(), "a dot on the one working");
        List<String> crew = view.crewLines();
        assertEquals(5, crew.size(), crew.toString());
        assertTrue(crew.get(0).startsWith("Explorer · Waiting · on unknown-1"), crew.get(0));
        assertTrue(crew.get(1).startsWith("Reader · Working · on unknown-1"), crew.get(1));
        assertTrue(crew.get(3).startsWith("Coordinator · Idle"), crew.get(3));
        assertEquals(Agent.COORDINATOR, view.feedRows().getFirst().agent(), "the lease is the Coordinator's line");
        assertEquals("/gone/unknown-1.png", view.feedRows().get(1).frame(), "the stop's row names its frame");
    }

    @Test
    void aRunWithoutAGoalShowsNoChips() {
        running = true;
        journal.append(new ExploreEvent.Began(false, 1_000));

        interact(() -> view.show(JournalView.of(journal)));

        assertEquals(List.of(), view.chipLines());
        assertEquals(List.of(), view.crewLines());
        assertEquals("No goal: Claude works the stops · on no screen of the map yet", view.goalText());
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
        interact(() -> view.show(JournalView.of(journal)));

        interact(() -> view.pickChip(Agent.READER));
        // The click's own read, off the FX thread, is over before the one read here.
        for (int i = 0; i < 100 && view.reading(); i++) Thread.sleep(20);
        WaitForAsyncUtils.waitForFxEvents();
        interact(view::readCrew);

        assertEquals("Crew", view.tabShown());
        assertEquals(Agent.READER, view.crewTab().selected());
        assertEquals(List.of("unknown-1", "unknown-1 · try 2"), view.crewTab().sessionTitles());
        assertEquals(List.of("Started: claude-sonnet-5-5"), view.crewTab().logLines(),
                "the newest session followed; its half-written line not shown yet");

        Files.writeString(log, ".\"}]}}\n", StandardOpenOption.APPEND);
        interact(view::readCrew);
        assertEquals(List.of("Started: claude-sonnet-5-5", "Said: Trying again."), view.crewTab().logLines());

        // Away and back before any read of the other agent: nothing new in the Reader's log, yet it shows again.
        interact(() -> {
            view.crewTab().select(Agent.EVALUATOR);
            view.crewTab().select(Agent.READER);
        });
        interact(view::readCrew);
        assertEquals(List.of("Started: claude-sonnet-5-5", "Said: Trying again."), view.crewTab().logLines());

        interact(() -> view.pickChip(Agent.EXPLORER));
        assertEquals(List.of(), view.crewTab().logLines(), "the run's own code writes no session");
    }

    @Test
    void theFrameFitsWholeByWidthAndHeight() {
        assertEquals(500.0 / 2400, ExploreRunTab.fit(1080, 2400, 600, 500), 1e-9, "a tall frame by its height");
        assertEquals(600.0 / 1920, ExploreRunTab.fit(1920, 1080, 600, 500), 1e-9, "a wide frame by its width");
        assertEquals(0, ExploreRunTab.fit(1080, 2400, 0, 500));

        BufferedImage tall = new BufferedImage(1080, 2400, BufferedImage.TYPE_INT_RGB);
        interact(() -> {
            view.runTab().frame(ScreenCapture.toFxImage(tall), Map.of());
            stage.getScene().getRoot().layout();
        });
        double scale = view.runTab().frameScale();
        assertTrue(scale > 0 && 2400 * scale <= 600, "drawn whole in a 900×600 window: " + scale);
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

        interact(() -> view.show(JournalView.of(journal)));

        assertEquals("For you (1)", view.yoursTitle());
        assertEquals(List.of("The run goes on: its summary is written at its end",
                "⚑ " + FindingKind.BAD_MAP.displayName() + ": Home is marked by Private DNS (frame 3)"),
                view.summaryLines());
    }

    @Test
    void killedRunShowsEnded() {
        Stop stop = new Stop("GUARD-1", StopKind.GUARD, "HOME", "HOME", "", List.of(), List.of(), Map.of(), List.of(),
                "a foreign window", 2_000);
        journal.append(new ExploreEvent.Began(false, 1_000));
        journal.append(new ExploreEvent.Stopped(stop, false, 4_000));

        // Its JVM was stopped from Studio: no Ended line, and the host runs nothing.
        interact(() -> view.show(JournalView.of(journal)));

        assertEquals("0:00:03 · 0 screens known (+0 new) · 0 stops fixed · ended", view.statusText());
        assertEquals(List.of(), view.pinnedLines(), "nothing waits on Claude");
        assertEquals(List.of("The run ended without its summary"), view.summaryLines());
    }

    @Test
    void runRestartedOnTheRebuiltSdkIsLive() {
        long processBegan = ProcessHandle.current().info().startInstant().orElseThrow().toEpochMilli();
        journal.append(new ExploreEvent.Began(true, 1_000));
        // The SDK's reload started a new process long after the run began, which goes on from its memory.
        journal.append(new ExploreEvent.Restarted("fault-3", true, processBegan + 500));

        running = true;
        pid = OptionalLong.of(ProcessHandle.current().pid());
        interact(() -> view.show(JournalView.of(journal)));

        assertFalse(view.statusText().endsWith("ended"), view.statusText());
        assertFalse(view.stopButton().isDisabled(), "Stop ends the restarted run");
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
        interact(() -> view.show(JournalView.of(journal)));

        assertTrue(view.statusText().endsWith("ended"), view.statusText());
        assertEquals(List.of(), view.pinnedLines());
        assertTrue(view.stopButton().isDisabled(), "Stop never ends the bot's own run");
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

        interact(() -> view.show(JournalView.of(journal)));

        assertEquals("Claude: not on it yet", view.pinnedLines().get(1));
        assertFalse(view.stopButton().isDisabled(), "the explore run's Stop");
    }

    @Test
    void noJournalShowsEmpty() {
        // The scene's tick read the journal folder, which no run ever made.
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> view.show(JournalView.of(journal)));

        assertEquals(List.of(), view.feedLines());
        assertEquals(List.of(), view.pinnedLines());
        assertTrue(view.statusText().startsWith("No explore run yet"), view.statusText());
        assertFalse(view.startButton().isDisabled(), "Start enabled");
    }

    @Test
    void startAsksForKeepExploring() {
        interact(() -> view.startButton().fire());

        assertEquals(List.of(SdkRuns.KEEP_EXPLORING), started.stream().map(RunEntry::title).toList());
        assertFalse(started.getFirst().onBar());
        assertEquals(List.of(Map.of()), startedWith, "an empty goal field starts the run with no goal");
    }

    @Test
    void aGoalTypedStartsTheRunTowardItAndIsKeptForTheBot() {
        interact(() -> {
            view.aimField().setText("  the Google sign-in page ");
            view.startButton().fire();
        });

        assertEquals(List.of(Map.of("goal", "the Google sign-in page")), startedWith);
        // The entry takes it: its arguments carry the goal to the run.
        assertEquals(List.of("the Google sign-in page"), startedWith.stream()
                .map(args -> started.getFirst().arguments(args)).map(text -> {
                    String before = System.getProperty(RunArguments.PROPERTY);
                    try {
                        System.setProperty(RunArguments.PROPERTY, text);
                        return RunArguments.read(ExploreBudget.class).goal();
                    } finally {
                        if (before == null) System.clearProperty(RunArguments.PROPERTY);
                        else System.setProperty(RunArguments.PROPERTY, before);
                    }
                }).toList());

        interact(() -> view.close());
        interact(() -> view = new ExploreView(services(), () -> ScreenGraph.of(Map.of()), () -> Optional.of(journal),
                () -> 10_000));
        assertEquals("the Google sign-in page", view.aimField().getText(), "the field opens on the bot's last goal");

        interact(() -> {
            view.aimField().clear();
            view.startButton().fire();
        });
        assertEquals(Map.of(), startedWith.getLast(), "emptied, it starts with none");
        interact(() -> view = new ExploreView(services(), () -> ScreenGraph.of(Map.of()), () -> Optional.of(journal),
                () -> 10_000));
        assertEquals("", view.aimField().getText(), "and forgets the last");

        running = true;
        interact(() -> view.show(JournalView.of(journal)));
        assertTrue(view.aimField().isDisabled(), "a run's goal is fixed while it goes");
    }

    private StudioServices services() {
        Runs runs = new Runs() {
            @Override
            public void start() {
            }

            @Override
            public void start(RunEntry entry) {
                started.add(entry);
            }

            @Override
            public void start(RunEntry entry, Map<String, ?> arguments) {
                started.add(entry);
                startedWith.add(Map.copyOf(arguments));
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
