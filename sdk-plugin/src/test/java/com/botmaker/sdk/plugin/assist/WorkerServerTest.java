// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.ToolSchema;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.FindingKind;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.StopRole;
import com.botmaker.sdk.plugin.map.MapReport;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The workers' server, asked what it serves before the first of them starts. */
class WorkerServerTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Coordinator.Crew SIGNED_IN = new Coordinator.Crew(Set.of(StopRole.SETTLER,
            StopRole.CARTOGRAPHER, StopRole.EVALUATOR, StopRole.MECHANIC), Set.of());

    @TempDir
    Path folder;

    /** The actions a worker's prompt names are all there, and it is offered its role's tools alone. */
    @Test
    void thisVersionServedHasWhatEachRoleNeeds() throws IOException {
        WorkerServer.Served served = server("").ask().orElseThrow();

        assertEquals(List.of(), served.missing());
        assertTrue(WorkerServer.refusal(Optional.of(served)).isEmpty());
        for (WorkerRole role : List.of(WorkerRole.READER, WorkerRole.EVALUATOR)) {
            assertEquals(List.of("edit_code", "operations", "sdk_plugin_click"), served.others(role));
        }
    }

    /** SwordXStaff's goal run, 2026-11-25: the plugin served was older than the prompts, with no {@code apply_edit}. */
    @Test
    void anOlderPluginServedStartsNoWorkerAndTheRunSaysWhichVersion() throws IOException {
        Journal journal = new Journal(folder.resolve("run"));
        journal.append(new ExploreEvent.Began(false, "reach the shop", 1));
        journal.append(new ExploreEvent.Stopped(new Stop("unknown-1", StopKind.UNKNOWN_SCREEN, null, "", "", List.of(),
                List.of(), Map.of(), List.of(), "why", 2), false, 2));
        List<WorkerServer.Served> told = new ArrayList<>();

        Coordinator.Crew crew = CoordinatorHost.equipped(SIGNED_IN, journal, server("apply_edit")::ask, told::add,
                () -> 5);

        assertEquals(new Coordinator.Crew(Set.of(StopRole.SETTLER, StopRole.MECHANIC), Set.of(StopRole.CARTOGRAPHER,
                StopRole.EVALUATOR)), crew);
        assertEquals(List.of(), told);
        List<Coordinator.Action> actions = new Coordinator(Coordinator.Settings.DEFAULT, crew)
                .step(JournalView.of(journal), 6, false);
        assertTrue(actions.stream().noneMatch(a -> a instanceof Coordinator.Action.Lease), actions.toString());
        assertTrue(actions.stream().anyMatch(a -> a instanceof Coordinator.Action.Park), actions.toString());
        ExploreEvent.Finding said = JournalView.of(journal).findings().getLast();
        assertEquals(FindingKind.NO_TOOLS, said.kind());
        assertTrue(said.why().contains("SDK plugin 1.2.3") && said.why().contains("explore apply_edit")
                && said.why().contains("this run needs"), said.why());
    }

    /** A server that does not start, ends early or never answers equips nobody, within its limit. */
    @Test
    void aServerThatDoesNotAnswerStartsNoWorker() {
        for (List<String> command : List.of(List.of("no-such-command-here"), List.of("sh", "-c", "exit 0"),
                List.of("sh", "-c", "sleep 30"))) {
            assertTrue(new WorkerServer(command, List.of(), Duration.ofMillis(500)).ask().isEmpty(),
                    command.toString());
        }
        assertTrue(WorkerServer.refusal(Optional.empty()).orElseThrow().contains("did not answer"));
    }

    /** Its version is only said with what is missing: a server that cannot say it is judged by its tools alone. */
    @Test
    void aServerThatCannotSayItsVersionIsStillJudgedByItsTools() throws IOException {
        WorkerServer.Served served = server("apply_edit", false).ask().orElseThrow();

        assertEquals("", served.version());
        assertEquals(List.of("explore apply_edit"), served.missing());
        assertTrue(WorkerServer.refusal(Optional.of(served)).orElseThrow().contains("in an unknown version"));
    }

    /** The core may be starting: a server that answers the second time equips the crew. */
    @Test
    void aServerIsAskedOnceMoreBeforeTheCrewIsGivenUp() throws IOException {
        List<Optional<WorkerServer.Served>> answers = new ArrayList<>(List.of(Optional.empty(), server("").ask()));
        List<WorkerServer.Served> told = new ArrayList<>();

        assertEquals(SIGNED_IN, CoordinatorHost.equipped(SIGNED_IN, new Journal(folder.resolve("run")),
                answers::removeFirst, told::add, () -> 5));
        assertEquals(1, told.size());
        assertTrue(answers.isEmpty());
    }

    /** With nobody signed in, or no goal, no worker would start: the server is not asked. */
    @Test
    void aCrewWithNoWorkerAsksNothing() {
        assertEquals(Coordinator.Crew.SETTLER_ONLY, CoordinatorHost.equipped(Coordinator.Crew.SETTLER_ONLY,
                new Journal(folder), () -> {
                    throw new AssertionError("asked");
                }, served -> {}, () -> 5));
    }

    /** A server that answers as the core does, its {@code explore} without {@code without} (blank: with all). */
    private WorkerServer server(String without) throws IOException {
        return server(without, true);
    }

    /** As {@link #server(String)}, ending before it says its version unless {@code versioned}. */
    private WorkerServer server(String without, boolean versioned) throws IOException {
        ObjectNode list = JSON.createObjectNode();
        ArrayNode tools = list.putArray("tools");
        List<AssistantTool<?>> own = List.of(ExploreTools.TOOLS.getFirst(), MapReport.TOOLS.getFirst());
        for (AssistantTool<?> tool : own) {
            ObjectNode one = tools.addObject().put("name", WorkerServer.PREFIX + tool.name());
            ObjectNode properties = one.putObject("inputSchema").putObject("properties");
            tool.schema().fields().forEach(field -> properties.putObject(field.name()));
            if (tool.schema().actions().isEmpty()) continue;
            ArrayNode actions = properties.putObject(AssistantTool.ACTION).putArray("enum");
            tool.schema().actions().stream().map(ToolSchema.Action::id).filter(id -> !id.equals(without))
                    .forEach(actions::add);
        }
        for (String other : List.of("sdk_plugin_click", "edit_code", "operations")) tools.addObject().put("name", other);
        ObjectNode operations = JSON.createObjectNode();
        operations.putArray("content").addObject().put("type", "text").put("text",
                "{\"plugins\":[{\"artifactId\":\"sdk-plugin\",\"version\":\"1.2.3\"}]}");
        Path said = Files.writeString(folder.resolve("said-" + without), answer(1, JSON.createObjectNode())
                + "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/tools/list_changed\"}\n" + answer(2, list)
                + (versioned ? answer(3, operations) : ""));
        return new WorkerServer(List.of("sh", "-c", "cat \"$0\"; " + (versioned ? "cat" : "head -n 4")
                + " >/dev/null", said.toString()), own, Duration.ofSeconds(10));
    }

    private static String answer(int id, ObjectNode result) throws IOException {
        ObjectNode answer = JSON.createObjectNode().put("jsonrpc", "2.0").put("id", id);
        answer.set("result", result);
        return JSON.writeValueAsString(answer) + "\n";
    }
}
