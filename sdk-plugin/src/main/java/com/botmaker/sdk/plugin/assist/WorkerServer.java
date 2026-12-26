// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.ToolSchema;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

/**
 * The MCP server the crew's workers will use, asked before the first of them starts: their prompts name actions of this
 * plugin's own tools, and the server may serve an older version of it, where they are missing (a goal run's Reader had
 * no {@code apply_edit}, 2026-11-25). It is started as {@value WorkerRunner#MCP_CONFIG} says a worker starts it.
 */
final class WorkerServer {

    /** How the tools of this plugin are called on the server: {@code sdk_plugin_explore}. */
    static final String PREFIX = "sdk_plugin_";
    private static final String OPERATIONS = "operations";
    private static final String PROTOCOL = "2025-06-18";
    private static final ObjectMapper JSON = new ObjectMapper();

    /** Its whole answer's time, under the Coordinator's heartbeat: a run is not ended as silent while it is asked. */
    static final Duration LIMIT = Duration.ofSeconds(40);

    /**
     * What the server serves: each tool's name with the fields and the actions it takes, the {@code version} of this
     * plugin it serves (blank when it does not say), and what a worker's prompt may name that it lacks,
     * {@code missing}: {@code "explore apply_edit"}.
     */
    record Served(Map<String, Set<String>> tools, String version, List<String> missing) {
        Served {
            tools = Map.copyOf(tools);
            version = version == null ? "" : version;
            missing = List.copyOf(missing);
        }

        /** The server's tools a worker of {@code role} is not to be offered. */
        List<String> others(WorkerRole role) {
            return tools.keySet().stream().filter(name -> !role.tools().contains(name)).sorted().toList();
        }
    }

    private final List<String> command;
    /** This plugin's tools a worker of any role may call, by their names on the server. */
    private final Map<String, ToolSchema> needed;
    private final Duration limit;

    /** The server {@code command} starts, asked for {@code own}, this plugin's tools, within {@code limit}. */
    WorkerServer(List<String> command, List<AssistantTool<?>> own, Duration limit) {
        this.command = List.copyOf(command);
        this.needed = needed(own);
        this.limit = limit;
    }

    /** The server {@value WorkerRunner#MCP_CONFIG} names, as a worker's client starts it, asked for {@code own}. */
    static WorkerServer ofWorkers(List<AssistantTool<?>> own) {
        try (InputStream in = WorkerServer.class.getResourceAsStream(WorkerRunner.MCP_CONFIG)) {
            if (in == null) throw new IOException(WorkerRunner.MCP_CONFIG + " is not in the SDK's jar");
            JsonNode server = JSON.readTree(in).path("mcpServers").path(ClaudeCli.SERVER);
            List<String> command = new ArrayList<>(List.of(server.path("command").asText()));
            server.path("args").forEach(arg -> command.add(arg.asText()));
            return new WorkerServer(command, own, LIMIT);
        } catch (IOException failed) {
            throw new IllegalStateException(failed);
        }
    }

    private static Map<String, ToolSchema> needed(List<AssistantTool<?>> own) {
        Set<String> called = new HashSet<>();
        for (WorkerRole role : WorkerRole.values()) called.addAll(role.tools());
        Map<String, ToolSchema> needed = new LinkedHashMap<>();
        for (AssistantTool<?> tool : own) {
            if (called.contains(PREFIX + tool.name())) needed.put(PREFIX + tool.name(), tool.schema());
        }
        return needed;
    }

    /** What a worker's prompt may name that {@code tools}, those the server serves, lack; empty when nothing. */
    private List<String> missing(Map<String, Set<String>> tools) {
        List<String> missing = new ArrayList<>();
        needed.forEach((name, schema) -> {
            String said = name.substring(PREFIX.length());
            Set<String> takes = tools.get(name);
            if (takes == null) {
                missing.add(said);
                return;
            }
            Stream.concat(schema.actions().stream().map(ToolSchema.Action::id),
                            schema.fields().stream().map(ToolSchema.Field::name))
                    .distinct().filter(one -> !takes.contains(one)).forEach(one -> missing.add(said + " " + one));
        });
        return missing;
    }

    /** This plugin's own version, which its prompts are written for; blank when no jar says it. */
    static String needs() {
        String version = WorkerServer.class.getPackage().getImplementationVersion();
        return version == null ? "" : version;
    }

    /** Why no worker can start on {@code served} (empty: the server did not answer), in plain words; empty when one can. */
    static Optional<String> refusal(Optional<Served> served) {
        if (served.isEmpty()) {
            return Optional.of("BotMaker's tools did not answer, and the crew works through them: its stops are yours");
        }
        List<String> missing = served.get().missing();
        if (missing.isEmpty()) return Optional.empty();
        String version = served.get().version();
        return Optional.of("BotMaker serves the SDK plugin " + (version.isEmpty() ? "in an unknown version" : version)
                + ", this run needs " + (needs().isEmpty() ? "its own version" : needs()) + ": the crew's tools lack "
                + String.join(", ", missing) + ". Its stops are yours");
    }

    /** What the server serves now; empty when it did not start or answer in time. */
    Optional<Served> ask() {
        Process process;
        try {
            ProcessBuilder builder = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD);
            WorkerRunner.scrub(builder.environment());
            process = builder.start();
        } catch (IOException notStarted) {
            return Optional.empty();
        }
        CompletableFuture<Served> answer = new CompletableFuture<>();
        Thread.ofVirtual().name("explore-worker-server").start(() -> {
            try {
                answer.complete(asked(process));
            } catch (IOException | RuntimeException failed) {
                answer.completeExceptionally(failed);
            }
        });
        try {
            return Optional.of(answer.get(limit.toMillis(), TimeUnit.MILLISECONDS));
        } catch (ExecutionException | TimeoutException unanswered) {
            return Optional.empty();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } finally {
            end(process);
        }
    }

    /** The bridge ends its session with the core once its input closes; one that does not is killed. */
    private static void end(Process process) {
        // An interrupted ask still lets it end its session.
        boolean interrupted = Thread.interrupted();
        try {
            process.getOutputStream().close();
            if (process.waitFor(3, TimeUnit.SECONDS)) return;
        } catch (IOException closed) {
            // It ended by itself.
        } catch (InterruptedException stopped) {
            interrupted = true;
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private Served asked(Process process) throws IOException {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream(),
                StandardCharsets.UTF_8))) {
            OutputStream out = process.getOutputStream();
            ObjectNode hello = JSON.createObjectNode().put("protocolVersion", PROTOCOL);
            hello.putObject("capabilities");
            hello.putObject("clientInfo").put("name", "botmaker-explore").put("version", needs());
            call(out, in, 1, "initialize", hello);
            send(out, JSON.createObjectNode().put("jsonrpc", "2.0").put("method", "notifications/initialized"));
            Map<String, Set<String>> tools = new LinkedHashMap<>();
            for (JsonNode tool : call(out, in, 2, "tools/list", JSON.createObjectNode()).path("tools")) {
                Set<String> takes = new HashSet<>();
                JsonNode fields = tool.path("inputSchema").path("properties");
                fields.fieldNames().forEachRemaining(takes::add);
                fields.path(AssistantTool.ACTION).path("enum").forEach(action -> takes.add(action.asText()));
                tools.put(tool.path("name").asText(), takes);
            }
            List<String> missing = missing(tools);
            // Its version is for the refusal alone: a server with all that is needed is not asked more.
            boolean asks = !missing.isEmpty() && tools.containsKey(OPERATIONS);
            return new Served(tools, asks ? version(out, in) : "", missing);
        }
    }

    /** This plugin's version as the server's list of plugins says it; blank when it is not there. */
    private static String version(OutputStream out, BufferedReader in) throws IOException {
        ObjectNode call = JSON.createObjectNode().put("name", OPERATIONS);
        call.putObject("arguments");
        JsonNode plugins;
        try {
            JsonNode said = call(out, in, 3, "tools/call", call).path("content").path(0).path("text");
            plugins = JSON.readTree(said.asText()).path("plugins");
        } catch (IOException refused) {
            // An error, or a sentence rather than the list: no version is known.
            return "";
        }
        for (JsonNode plugin : plugins) {
            if (PREFIX.equals(plugin.path("artifactId").asText().replace('-', '_') + "_")) {
                return plugin.path("version").asText();
            }
        }
        return "";
    }

    /** The result of {@code method} called as {@code id}; what else the server says meanwhile is passed over. */
    private static JsonNode call(OutputStream out, BufferedReader in, int id, String method, ObjectNode params)
            throws IOException {
        ObjectNode request = JSON.createObjectNode().put("jsonrpc", "2.0").put("id", id).put("method", method);
        request.set("params", params);
        send(out, request);
        for (String line = in.readLine(); line != null; line = in.readLine()) {
            JsonNode answer = JSON.readTree(line);
            if (answer.path("id").asInt(-1) != id || answer.has("method")) continue;
            if (answer.has("error")) throw new IOException(method + ": " + answer.path("error").path("message").asText());
            return answer.path("result");
        }
        throw new IOException("the server ended before it answered " + method);
    }

    private static void send(OutputStream out, ObjectNode message) throws IOException {
        out.write((JSON.writeValueAsString(message) + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
