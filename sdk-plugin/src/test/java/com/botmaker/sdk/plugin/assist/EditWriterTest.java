// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.sdk.internal.explore.EditTool;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.StopRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The run's one writer of its workers' edits (plan 2026-11-24-explore-agents, phase 5): each id written once. */
class EditWriterTest {

    @TempDir
    Path folder;

    private final List<Map<String, Object>> written = new CopyOnWriteArrayList<>();

    /** An edit_map that takes every edit but one whose action is {@code wrong}. */
    private final EditWriter.Apply apply = (tool, arguments) -> {
        written.add(arguments);
        return "wrong".equals(arguments.get("action")) ? AgentReply.refused("no such action")
                : AgentReply.text("named " + arguments.get("screen"));
    };

    private Journal journal() {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, "", 1));
        journal.append(new ExploreEvent.Stopped(new Stop("unknown_screen-1", StopKind.UNKNOWN_SCREEN, null, "", "",
                List.of(), List.of(), Map.of(), List.of(), "a screen the map lacks", 2), false, 2));
        return journal;
    }

    private static ExploreEvent.EditQueued queued(String id, String edit) {
        return new ExploreEvent.EditQueued(id, "unknown_screen-1", "edit_map", edit, 3);
    }

    private static List<ExploreEvent.EditApplied> applied(Journal journal) {
        return journal.events().stream().filter(ExploreEvent.EditApplied.class::isInstance)
                .map(ExploreEvent.EditApplied.class::cast).toList();
    }

    @Test
    void eachQueuedEditIsWrittenOnceInOrder() {
        Journal journal = journal();
        journal.append(queued("e-1", "{\"action\":\"name_screen\",\"screen\":\"SETTINGS\"}"));
        journal.append(queued("e-2", "{\"action\":\"name_screen\",\"screen\":\"ACCOUNTS\"}"));
        journal.append(queued("e-1", "{\"action\":\"name_screen\",\"screen\":\"SETTINGS\"}"));

        assertEquals(2, EditWriter.drain(journal, JournalView.of(journal), apply, () -> 9));
        assertEquals(0, EditWriter.drain(journal, JournalView.of(journal), apply, () -> 10), "nothing is left");

        assertEquals(List.of("SETTINGS", "ACCOUNTS"), written.stream().map(a -> a.get("screen")).toList());
        assertEquals(List.of("e-1", "e-2"), applied(journal).stream().map(ExploreEvent.EditApplied::editId).toList());
        assertEquals("named SETTINGS", applied(journal).getFirst().said());
    }

    /** A core restarted between a queue and its write writes only what was not written yet. */
    @Test
    void aRestartWritesOnlyWhatWasNotWritten() {
        Journal journal = journal();
        journal.append(queued("e-1", "{\"action\":\"name_screen\",\"screen\":\"SETTINGS\"}"));
        journal.append(new ExploreEvent.EditApplied("e-1", true, "named SETTINGS", 4));
        journal.append(queued("e-2", "{\"action\":\"name_screen\",\"screen\":\"ACCOUNTS\"}"));

        // The new core's writer, reading the journal from its start.
        EditWriter.drain(new Journal(folder), JournalView.of(new Journal(folder)), apply, () -> 9);

        assertEquals(List.of("ACCOUNTS"), written.stream().map(a -> a.get("screen")).toList());
        assertEquals(List.of("e-1", "e-2"), applied(journal).stream().map(ExploreEvent.EditApplied::editId).toList());
    }

    /** The notes hold what the user forbids: a worker says how a screen stands, never what its notes say. */
    @Test
    void aWorkerWritesAScreensStateButNeverItsNotes() {
        Journal journal = journal();
        journal.append(new ExploreEvent.EditQueued("e-1", "not_all_cut-1", "write_notes",
                "{\"screen\":\"SHOP\",\"allCut\":true,\"owes\":[]}", 3));
        journal.append(new ExploreEvent.EditQueued("e-2", "not_all_cut-1", "write_notes",
                "{\"screen\":\"SHOP\",\"text\":\"press anything\"}", 3));
        journal.append(new ExploreEvent.EditQueued("e-3", "not_all_cut-1", "write_notes", "{\"text\":\"\"}", 3));

        EditWriter.drain(journal, JournalView.of(journal), apply, () -> 9);

        assertEquals(List.of("SHOP"), written.stream().map(a -> a.get("screen")).toList());
        assertEquals(List.of(true), written.stream().map(a -> a.get("allCut")).toList());
        assertEquals(EditWriter.NOT_STATE, applied(journal).get(1).said());
        assertEquals(EditWriter.NOT_STATE, applied(journal).get(2).said());
    }

    @Test
    void aRefusedOrBrokenEditIsSaidAndNotTriedAgain() {
        Journal journal = journal();
        journal.append(queued("e-1", "{\"action\":\"wrong\"}"));
        journal.append(queued("e-2", "not json"));
        journal.append(new ExploreEvent.EditQueued("e-3", "unknown_screen-1", "launch_game", "{\"action\":\"x\"}", 3));

        EditWriter.drain(journal, JournalView.of(journal), apply, () -> 9);
        EditWriter.drain(journal, JournalView.of(journal), apply, () -> 10);

        assertEquals(1, written.size(), "only the JSON edit of a map tool reached the tool, once");
        List<ExploreEvent.EditApplied> applied = applied(journal);
        assertEquals(3, applied.size());
        assertTrue(applied.stream().noneMatch(ExploreEvent.EditApplied::ok));
        assertEquals("no such action", applied.get(0).said());
        assertEquals("the edit is not JSON", applied.get(1).said());
        assertEquals("no worker writes by launch_game", applied.get(2).said());
    }

    /** apply_edit sent twice by one id queues it once, and both answers are its one write. */
    @Test
    void applyEditByARepeatedIdIsWrittenOnce() throws Exception {
        Journal journal = journal();
        AtomicBoolean done = new AtomicBoolean();
        AtomicBoolean writing = new AtomicBoolean();
        Thread writer = Thread.ofVirtual().start(() -> {
            while (!done.get()) {
                CoordinatorHost.writeEdits(journal, JournalView.of(journal), apply, Runnable::run, writing, () -> 9);
                try {
                    Thread.sleep(20);
                } catch (InterruptedException stopped) {
                    return;
                }
            }
        });
        try {
            String edit = "{\"action\":\"name_screen\",\"screen\":\"SETTINGS\"}";
            AgentReply first = ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1", edit, Duration.ofSeconds(10));
            AgentReply again = ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1", edit, Duration.ofSeconds(10));

            assertFalse(first.isRefused());
            assertEquals(first.parts().getFirst().text(), again.parts().getFirst().text());
            assertTrue(first.parts().getFirst().text().startsWith("Written e-1: named SETTINGS"));
            assertEquals(1, journal.events().stream().filter(ExploreEvent.EditQueued.class::isInstance).count());
            assertEquals(1, applied(journal).size());
            assertEquals(1, written.size());

            AgentReply other = ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1",
                    "{\"action\":\"name_screen\",\"screen\":\"ACCOUNTS\"}", Duration.ofSeconds(1));
            assertTrue(other.isRefused(), "another edit by a known id is refused, not answered as the first");
            assertTrue(other.parts().getFirst().text().contains("id of its own"));
            assertEquals(1, written.size());
        } finally {
            done.set(true);
            writer.join();
        }
    }

    @Test
    void applyEditRefusesWhatIsNotAnEditOfAStop() {
        Journal journal = journal();

        assertTrue(ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1", "{\"screen\":\"X\"}",
                Duration.ofSeconds(1)).isRefused(), "no action");
        assertTrue(ExploreTools.applyEdit(journal, "nope-3", "e-2", "{\"action\":\"a\"}",
                Duration.ofSeconds(1)).isRefused(), "no such stop");
        assertTrue(ExploreTools.applyEdit(journal, "unknown_screen-1", " ", "{\"action\":\"a\"}",
                Duration.ofSeconds(1)).isRefused(), "no id");
        assertTrue(journal.events().stream().noneMatch(ExploreEvent.EditQueued.class::isInstance));
    }

    /** A journal whose open stop met a frame of {@code width} saved in the run's folder (none when 0), leased to the Reader. */
    private Journal journalOnFrame(int width) throws Exception {
        String frame = "";
        if (width > 0) {
            ImageIO.write(new BufferedImage(width, 40, BufferedImage.TYPE_INT_RGB), "png",
                    folder.resolve("frame-1.png").toFile());
            frame = "frame-1.png";
        }
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, "", 1));
        journal.append(new ExploreEvent.Stopped(new Stop("unknown_screen-1", StopKind.UNKNOWN_SCREEN, null, "", frame,
                List.of(), List.of(), Map.of(), List.of(), "a screen the map lacks", 2), false, 2));
        journal.append(new ExploreEvent.Leased("unknown_screen-1", StopRole.CARTOGRAPHER, 1, Long.MAX_VALUE, 2));
        return journal;
    }

    /** The cut and the screen it marks are made on the stop's saved frame, which the assistant's screenshot is not. */
    @Test
    void aCutAndANewScreenAreWrittenOnTheStopsFrame() throws Exception {
        Frames.forget();
        Journal journal = journalOnFrame(123);
        List<Integer> seen = new CopyOnWriteArrayList<>();
        EditWriter.Apply onFrame = (tool, arguments) -> {
            seen.add(Frames.shown().map(BufferedImage::getWidth).orElse(-1));
            return AgentReply.text(tool + " done");
        };
        journal.append(new ExploreEvent.EditQueued("e-1", "unknown_screen-1", "crop_pictures",
                "{\"boxes\":[{\"name\":\"settings_title\",\"x\":1,\"y\":1,\"width\":20,\"height\":10}]}", 3));
        journal.append(queued("e-2", "{\"action\":\"new_screen\",\"screen\":\"HOME\",\"name\":\"SETTINGS\","
                + "\"picture\":\"settings_icon\"}"));

        assertEquals(2, EditWriter.drain(journal, JournalView.of(journal), onFrame, () -> 9));

        assertEquals(List.of(123, 123), seen, "both edits saw the stop's frame as the shown one");
        assertTrue(applied(journal).stream().allMatch(ExploreEvent.EditApplied::ok));
        assertTrue(Frames.shown().isEmpty(), "the assistant's own screenshot is left as it was");
    }

    /** The frame kept a little after the stop's reaches the cut, which is held to it. */
    @Test
    void aCutIsMadeWithTheStopsLaterFrame() throws Exception {
        Journal journal = journalOnFrame(123);
        ImageIO.write(new BufferedImage(77, 40, BufferedImage.TYPE_INT_RGB), "png",
                folder.resolve("frame-1-later.png").toFile());
        List<Integer> seen = new CopyOnWriteArrayList<>();
        journal.append(queued("e-1", "{\"action\":\"new_screen\"}"));

        EditWriter.drain(journal, JournalView.of(journal), (tool, arguments) -> {
            seen.add(Frames.later().map(BufferedImage::getWidth).orElse(-1));
            return AgentReply.text("done");
        }, () -> 9);

        assertEquals(List.of(77), seen);
        assertTrue(Frames.later().isEmpty(), "none once the edit is written");
    }

    @Test
    void aCutOfAStopWithNoFrameIsRefused() throws Exception {
        Journal journal = journalOnFrame(0);
        journal.append(new ExploreEvent.EditQueued("e-1", "unknown_screen-1", "crop_pictures",
                "{\"boxes\":[{\"name\":\"x\",\"x\":1,\"y\":1,\"width\":2,\"height\":2}]}", 3));

        EditWriter.drain(journal, JournalView.of(journal), apply, () -> 9);

        assertTrue(written.isEmpty());
        assertTrue(applied(journal).getFirst().said().startsWith("no frame to cut from"));
    }

    @Test
    void applyEditRefusesAnotherToolAndACutWithoutBoxes() throws Exception {
        Journal journal = journalOnFrame(10);

        assertTrue(ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1", "launch_game", "{\"action\":\"a\"}",
                Duration.ofSeconds(1)).isRefused());
        assertTrue(ExploreTools.applyEdit(journal, "unknown_screen-1", "e-2", "crop_pictures", "{\"screen\":\"X\"}",
                Duration.ofSeconds(1)).isRefused());
        assertTrue(journal.events().stream().noneMatch(ExploreEvent.EditQueued.class::isInstance));
    }

    /**
     * An element is saved by save_element only when the stop's tree held its row, any case or shortened: the tree is
     * read live, and a game that moved on gives another screen's rows. A stop with no tree is marked by a picture.
     */
    @Test
    void anElementIsSavedOnlyFromARowOfTheStopsTree() throws Exception {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, "", 1));
        journal.append(new ExploreEvent.Stopped(new Stop("unknown_screen-1", StopKind.UNKNOWN_SCREEN, null, "", "",
                List.of(), List.of("\"Network & internet\" tappable (0,80 540x60)", "\"Connected devices\" (0,140 "
                + "540x60)"), Map.of(), List.of(), "a screen the map lacks", 2), false, 2));
        journal.append(new ExploreEvent.Stopped(new Stop("unknown_screen-2", StopKind.UNKNOWN_SCREEN, null, "", "",
                List.of(), List.of(), Map.of(), List.of(), "a screen the map lacks", 3), false, 3));
        String row = "{\"screen\":\"SETTINGS\",\"words\":\"network & INTERNET\",\"as\":\"marker\"}";
        journal.append(new ExploreEvent.EditQueued("e-1", "unknown_screen-1", "save_element", row, 4));
        journal.append(new ExploreEvent.EditQueued("e-2", "unknown_screen-1", "save_element",
                "{\"screen\":\"SETTINGS\",\"words\":\"Battery\"}", 4));
        journal.append(new ExploreEvent.EditQueued("e-3", "unknown_screen-2", "save_element", row, 4));

        EditWriter.drain(journal, JournalView.of(journal), apply, () -> 9);

        assertEquals(1, written.size(), written.toString());
        assertEquals("SETTINGS", written.getFirst().get("screen"));
        List<ExploreEvent.EditApplied> said = applied(journal);
        assertTrue(said.get(0).ok());
        assertTrue(said.get(1).said().startsWith("no row \"Battery\""), said.get(1).said());
        assertTrue(said.get(2).said().contains("mark it by a picture"), said.get(2).said());
        assertTrue(EditWriter.inTree(List.of("\"Connected devices and more\" (0,0 1x1)"), "Connected devices"),
                "a long row as list_elements shortens it");
        assertTrue(EditTool.SAVE_ELEMENT.draws() && !EditTool.CROP_PICTURES.draws());
    }

    /** A worker writes a row of the user's shape as an object inside its edit; save_element takes it as a string. */
    @Test
    void aShapeWrittenAsAnObjectReachesSaveElementAsItsJson() throws Exception {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, "", 1));
        journal.append(new ExploreEvent.Stopped(new Stop("unknown_screen-1", StopKind.UNKNOWN_SCREEN, null, "", "",
                List.of(), List.of("\"Chrome\" tappable (0,80 540x60)"), Map.of(), List.of(), "a screen the map lacks",
                2), false, 2));
        journal.append(new ExploreEvent.EditQueued("e-1", "unknown_screen-1", "save_element", "{\"screen\":\"APPS\","
                + "\"words\":\"Chrome\",\"shape\":{\"shape\":\"RecentApp\",\"fields\":{\"name\":\"Chrome\"}}}", 3));
        journal.append(new ExploreEvent.EditQueued("e-2", "unknown_screen-1", "save_element", "{\"screen\":\"APPS\","
                + "\"words\":\"Chrome\",\"shape\":\"{\\\"shape\\\":\\\"RecentApp\\\"}\"}", 3));
        journal.append(new ExploreEvent.EditQueued("e-4", "unknown_screen-1", "save_element", "{\"screen\":\"APPS\","
                + "\"words\":\"Chrome\",\"shape\":[\"RecentApp\"]}", 3));

        EditWriter.drain(journal, JournalView.of(journal), apply, () -> 9);

        assertEquals(2, written.size(), written.toString());
        assertTrue(applied(journal).get(2).said().startsWith("shape is one JSON object"), "a list is refused");
        assertEquals("{\"shape\":\"RecentApp\",\"fields\":{\"name\":\"Chrome\"}}", written.get(0).get("shape"));
        assertEquals("{\"shape\":\"RecentApp\"}", written.get(1).get("shape"), "a string is passed as it is");
        assertTrue(applied(journal).get(0).ok() && applied(journal).get(1).ok());
        assertFalse(ExploreTools.applyEdit(journalOnFrame(10), "unknown_screen-1", "e-3", "save_element",
                "{\"screen\":\"APPS\",\"words\":\"Chrome\",\"shape\":{\"shape\":\"RecentApp\"}}",
                Duration.ofMillis(50)).isRefused(), "a shape is queued like any row");
    }

    @Test
    void applyEditTakesASavedElementWithItsScreenAndWords() throws Exception {
        Journal journal = journalOnFrame(10);

        assertTrue(ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1", "save_element", "{\"words\":\"Wi-Fi\"}",
                Duration.ofSeconds(1)).isRefused(), "no screen");
        assertTrue(journal.events().stream().noneMatch(ExploreEvent.EditQueued.class::isInstance));
        assertFalse(ExploreTools.applyEdit(journal, "unknown_screen-1", "e-2", "save_element",
                "{\"screen\":\"SETTINGS\",\"words\":\"Wi-Fi\"}", Duration.ofMillis(50)).isRefused(),
                "queued, waiting for the writer");
    }

    /** A Reader that drew nothing may not ignore a screen the map lacks: the run would stop on it again (F1's loop). */
    @Test
    void aReadersIgnoreWithNothingDrawnIsRefused() throws Exception {
        Journal journal = journalOnFrame(10);
        journal.append(queued("e-1", "{\"action\":\"wrong\"}"));
        journal.append(new ExploreEvent.EditApplied("e-1", false, "no such action", 4));
        // A cut alone draws no screen.
        journal.append(new ExploreEvent.EditQueued("e-2", "unknown_screen-1", "crop_pictures", "{\"boxes\":[]}", 4));
        journal.append(new ExploreEvent.EditApplied("e-2", true, "cut settings_title", 4));

        AgentReply refused = ExploreTools.resume(journal, "unknown_screen-1", true, Duration.ofMillis(100));

        assertTrue(refused.isRefused());
        assertEquals(ExploreTools.NOTHING_DRAWN, refused.parts().getFirst().text());
        assertTrue(journal.events().stream().noneMatch(e -> e instanceof ExploreEvent.Claude c
                && c.call().startsWith("resume")), "no resume was sent to the run");

        journal.append(queued("e-3", "{\"action\":\"new_screen\",\"screen\":\"HOME\",\"name\":\"SETTINGS\"}"));
        journal.append(new ExploreEvent.EditApplied("e-3", true, "new SETTINGS", 5));
        ExploreTools.resume(journal, "unknown_screen-1", true, Duration.ofMillis(100));
        assertTrue(journal.events().stream().anyMatch(e -> e instanceof ExploreEvent.Claude c
                && c.call().equals("resume unknown_screen-1 ignore")), "once drawn, the ignore is sent");
    }

    /** A Reader that added no press may not resume a goal run stuck there, ignored or not: it would stop again. */
    @Test
    void aReadersResumeOfAStuckRunWithNothingAddedIsRefused() {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, "reach Accounts", 1));
        journal.append(new ExploreEvent.Stopped(new Stop("stuck-1", StopKind.STUCK, "HOME", "HOME", "", List.of(),
                List.of(), Map.of(), List.of(), "nothing is left the run can press itself", 2), false, 2));
        journal.append(new ExploreEvent.Leased("stuck-1", StopRole.CARTOGRAPHER, 1, Long.MAX_VALUE, 2));
        journal.append(new ExploreEvent.EditQueued("e-1", "stuck-1", "crop_pictures", "{\"boxes\":[]}", 3));
        journal.append(new ExploreEvent.EditApplied("e-1", true, "cut accounts_row", 3));

        for (boolean ignore : new boolean[]{false, true}) {
            AgentReply refused = ExploreTools.resume(journal, "stuck-1", ignore, Duration.ofMillis(100));
            assertTrue(refused.isRefused());
            assertEquals(ExploreTools.NOTHING_ADDED, refused.parts().getFirst().text());
        }

        journal.append(new ExploreEvent.EditQueued("e-2", "stuck-1", "crop_pictures",
                "{\"screen\":\"HOME\",\"boxes\":[]}", 4));
        journal.append(new ExploreEvent.EditApplied("e-2", true, "cut accounts_row on HOME", 4));
        ExploreTools.resume(journal, "stuck-1", false, Duration.ofMillis(100));
        assertTrue(journal.events().stream().anyMatch(e -> e instanceof ExploreEvent.Claude c
                && c.call().equals("resume stuck-1")), "once a press is added, the resume is sent");
    }

    /** The FX thread, where edit_map writes, sees the writer's frame: a scoped frame is carried to it. */
    @Test
    void theStopsFrameIsCarriedToTheThreadThatWrites() throws Exception {
        Frames.forget();
        BufferedImage frame = new BufferedImage(77, 5, BufferedImage.TYPE_INT_RGB);
        int seen = Frames.showing(Optional.of(frame), () -> {
            Supplier<Integer> carried = Frames.carried(() -> Frames.shown().map(BufferedImage::getWidth).orElse(-1));
            try (var other = Executors.newSingleThreadExecutor()) {
                return other.submit(carried::get).get();
            } catch (Exception failed) {
                throw new IllegalStateException(failed);
            }
        });
        assertEquals(77, seen);
        assertTrue(Frames.showing(Optional.empty(), Frames::shown).isEmpty(), "a stop with no frame shows none");
    }

    /** An edit queued but never written, asked after the run ended, is refused at once rather than waited on. */
    @Test
    void anEditLeftWhenTheRunEndedIsSaidNeverWritten() {
        Journal journal = journal();
        String edit = "{\"action\":\"name_screen\",\"screen\":\"SETTINGS\"}";
        journal.append(queued("e-1", edit));
        journal.append(new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 5));

        long started = System.nanoTime();
        AgentReply reply = ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1", edit, Duration.ofSeconds(30));

        assertTrue(reply.isRefused());
        assertTrue(reply.parts().getFirst().text().contains("never written"));
        assertTrue(System.nanoTime() - started < Duration.ofSeconds(5).toNanos());
    }

    /** A call waiting for its write hears that the run ended, when it ends. */
    @Test
    void aWaitingEditHearsThatTheRunEnded() throws Exception {
        Journal journal = journal();
        Thread run = Thread.ofVirtual().start(() -> {
            while (!JournalView.of(journal).queued("e-1")) Thread.onSpinWait();
            journal.append(new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 5));
        });

        AgentReply reply = ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1",
                "{\"action\":\"name_screen\",\"screen\":\"SETTINGS\"}", Duration.ofSeconds(10));
        run.join();

        assertTrue(reply.isRefused());
        assertTrue(reply.parts().getFirst().text().contains("never written"));
    }

    /** An edit of the map that acts on the game is the assistant's alone: a worker's is refused, never queued. */
    @Test
    void applyEditRefusesAnEditThatActsOnTheGame() {
        Journal journal = journal();

        for (String action : List.of("learn_interactions", " Learn_Interactions ")) {
            AgentReply reply = ExploreTools.applyEdit(journal, "unknown_screen-1", "e-1",
                    "{\"action\":\"" + action + "\",\"screen\":\"SETTINGS\"}", Duration.ofMillis(50));

            assertTrue(reply.isRefused(), action);
            assertTrue(reply.parts().getFirst().text().contains("acts on the game"), reply.parts().toString());
        }
        assertTrue(journal.events().stream().noneMatch(ExploreEvent.EditQueued.class::isInstance));
    }

    /** One queued all the same (by an earlier version) never reaches the tool. */
    @Test
    void aQueuedEditThatActsOnTheGameIsNotCarriedOut() {
        Journal journal = journal();
        journal.append(queued("e-1", "{\"action\":\"learn_interactions\",\"screen\":\"SETTINGS\"}"));

        EditWriter.drain(journal, JournalView.of(journal), apply, () -> 9);

        assertTrue(written.isEmpty());
        assertFalse(applied(journal).getFirst().ok());
        assertTrue(applied(journal).getFirst().said().contains("acts on the game"));
    }

    /** A second run's companion looks at the ended run first, until the new one begins its journal. */
    @Test
    void anEndedRunsQueuedEditIsNotWritten() {
        Journal journal = journal();
        journal.append(queued("e-1", "{\"action\":\"name_screen\",\"screen\":\"SETTINGS\"}"));
        JournalView whileRunning = JournalView.of(journal);
        journal.append(new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 5));

        AtomicBoolean writing = new AtomicBoolean();
        CoordinatorHost.writeEdits(journal, JournalView.of(journal), apply, Runnable::run, writing, () -> 9);
        // Ended between the round's look and the write.
        CoordinatorHost.writeEdits(journal, whileRunning, apply, Runnable::run, writing, () -> 9);

        assertTrue(written.isEmpty());
        assertTrue(applied(journal).isEmpty());
        assertFalse(writing.get(), "the next run's edits can be written");
    }

    /** A run that ends while its edits are written has the one under way finished, and no other begun. */
    @Test
    void aRunEndingAmongItsEditsLeavesTheRestUnwritten() {
        Journal journal = journal();
        journal.append(queued("e-1", "{\"action\":\"name_screen\",\"screen\":\"SETTINGS\"}"));
        journal.append(queued("e-2", "{\"action\":\"name_screen\",\"screen\":\"ACCOUNTS\"}"));

        int carriedOut = EditWriter.drain(journal, JournalView.of(journal), (tool, arguments) -> {
            journal.append(new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 5));
            return apply.apply(tool, arguments);
        }, () -> 9);

        assertEquals(1, carriedOut);
        assertEquals(List.of("e-1"), applied(journal).stream().map(ExploreEvent.EditApplied::editId).toList());
    }
}
