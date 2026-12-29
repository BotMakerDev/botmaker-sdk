// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopRole;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Starts one worker of the explore crew for one stop (spec 2026-11-24-explore-agents-design § Workers): one process per
 * lease, killed when the lease runs out. What it found is the journal records it wrote through the explore tools; its
 * output is its session streamed line by line into its log, which the map's Run tab reads live ({@link WorkerLog}). The
 * process gets the environment without the variables that would bill apart ({@link #SCRUBBED}), so the client runs on
 * the user's own sign-in; its standard input is closed, its folder the run's.
 */
public final class WorkerRunner {

    /**
     * What is taken out of a worker's environment: a key, a cloud provider or another address would take it off the
     * user's subscription, and the crew runs on that subscription only.
     */
    static final List<String> SCRUBBED = List.of("ANTHROPIC_API_KEY", "ANTHROPIC_AUTH_TOKEN",
            "ANTHROPIC_BASE_URL", "CLAUDE_CODE_USE_BEDROCK", "CLAUDE_CODE_USE_VERTEX", "CLAUDE_CODE_USE_FOUNDRY");

    /** The worker-only MCP config's resource, copied into the run's folder. */
    static final String MCP_CONFIG = "worker-mcp.json";
    /** The variable {@code botmaker mcp-bridge} reads the folder of the bot its session works on from. */
    static final String BOT_ENV = "BOTMAKER_BOT";

    private static final ObjectMapper JSON = new ObjectMapper();

    /** The ways a worker's try ends; {@link #id()} is what the journal says of it. */
    public enum End {
        /** It exited cleanly. */
        DONE(""),
        /** Its lease ran out, and it was killed. */
        TIMEOUT("timeout"),
        /** Its run stopped it. */
        STOPPED("stopped"),
        /** The user's usage limit refused it. */
        LIMITED("usage limit"),
        /** It ended by itself with its stop as open as before: no resume, and nothing handed to the user. */
        NOTHING("settled nothing"),
        /** It was not started, or exited with an error. */
        FAILED("failed");

        private final String id;

        End(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    /**
     * How a worker's try ended, {@code why} in a word or two unless it is done; {@code limitedUntil} (epoch
     * milliseconds) when the user's usage limit refused it, 0 otherwise.
     */
    public record Result(End end, String why, long limitedUntil) {

        static Result done() {
            return new Result(End.DONE, End.DONE.id(), 0);
        }

        static Result timeout() {
            return new Result(End.TIMEOUT, End.TIMEOUT.id(), 0);
        }

        static Result stopped() {
            return new Result(End.STOPPED, End.STOPPED.id(), 0);
        }

        static Result limited(long until) {
            return new Result(End.LIMITED, End.LIMITED.id(), until);
        }

        static Result nothing() {
            return new Result(End.NOTHING, End.NOTHING.id(), 0);
        }

        static Result failed(String why) {
            return new Result(End.FAILED, why, 0);
        }

        public boolean ok() {
            return end == End.DONE;
        }

        /**
         * Whether the try is given back by another than its worker's thread: one that ran out by the Coordinator's
         * requeue, a stopped one by the end of its run.
         */
        boolean givenBack() {
            return end == End.TIMEOUT || end == End.STOPPED;
        }
    }

    /** The run's folder: the worker's working directory, and where its MCP config and its log are. */
    private final Path folder;
    /** The bot the run is of, whose tools its workers use; null: not said, the server's own choice. */
    private final Path bot;
    /** What the workers' server serves, of which each is offered its role's tools; null: not asked. */
    private final WorkerServer.Served served;
    /** The names of the screens the run's map holds, which a prompt lists. */
    private final Collection<String> screens;

    public WorkerRunner(Path folder) {
        this(folder, null, null, List.of());
    }

    WorkerRunner(Path folder, Path bot, WorkerServer.Served served, Collection<String> screens) {
        this.folder = folder;
        this.bot = bot;
        this.served = served;
        this.screens = List.copyOf(screens);
    }

    private List<String> others(WorkerRole role) {
        return served == null ? List.of() : served.others(role);
    }

    /** Takes {@link #SCRUBBED} out of {@code environment}. */
    static void scrub(Map<String, String> environment) {
        SCRUBBED.forEach(environment::remove);
    }

    /**
     * Runs {@code client}'s worker for {@code role} on {@code stop}, killed at {@code limit}: the Coordinator's lease.
     * A role no worker takes is not started.
     */
    public Result run(AgentClient client, StopRole role, Stop stop, Duration limit) {
        return run(client, role, stop, "", false, "", limit);
    }

    /**
     * As {@link #run(AgentClient, StopRole, Stop, Duration)}, for a run exploring toward {@code goal} (blank: none),
     * on a {@code testAccount} or not, the bot's {@code notes} of the game given (blank: none).
     */
    public Result run(AgentClient client, StopRole role, Stop stop, String goal, boolean testAccount, String notes,
                      Duration limit) {
        Optional<WorkerRole> worker = WorkerRole.of(role);
        if (worker.isEmpty()) return Result.failed("no worker takes this stop");
        return run(client.command(prompt(worker.get(), stop, goal, testAccount, screens, notes), worker.get(),
                mcpConfig(), others(worker.get())), stop.id(), limit);
    }

    /**
     * The Evaluator's try at the evaluation {@code id} of the run {@code run}, exploring toward {@code goal}, started
     * {@code why}: its result by {@code limit}. What it judged is what it wrote through the explore tools meanwhile.
     */
    Result evaluate(AgentClient client, String id, String run, String goal, EvaluatorTrigger.Why why, Duration limit) {
        return run(client.command(EvaluatorPrompt.of(id, run, goal, why, screens), WorkerRole.EVALUATOR, mcpConfig(),
                others(WorkerRole.EVALUATOR)), id, limit);
    }

    /** Runs {@code command} as a worker of {@code stopId}: its result by {@code limit}. */
    Result run(List<String> command, String stopId, Duration limit) {
        return run(command, stopId, limit, folder, WorkerRunner::scrub);
    }

    /** As {@link #run(List, String, Duration)}, in the folder {@code in}, its environment what {@code scrub} leaves. */
    Result run(List<String> command, String stopId, Duration limit, Path in, Consumer<Map<String, String>> scrub) {
        Process process;
        Thread writer;
        Path log = new Journal(folder).workerLog(stopId);
        long from;
        try {
            Files.createDirectories(log.getParent());
            endLine(log);
            from = Files.isRegularFile(log) ? Files.size(log) : 0;
            ProcessBuilder builder = new ProcessBuilder(command).directory(in.toFile()).redirectErrorStream(true);
            scrub.accept(builder.environment());
            process = builder.start();
            // No one answers it: a worker that waits on its input reads its end at once.
            process.getOutputStream().close();
            writer = Thread.ofVirtual().start(() -> copy(process.getInputStream(), log));
        } catch (IOException notStarted) {
            return Result.failed("not started: " + notStarted.getMessage());
        }
        Result result;
        try {
            if (!process.waitFor(limit.toMillis(), TimeUnit.MILLISECONDS)) {
                kill(process);
                result = Result.timeout();
            } else {
                int exit = process.exitValue();
                result = exit == 0 ? Result.done() : Result.failed("exit " + exit);
            }
        } catch (InterruptedException stopped) {
            kill(process);
            Thread.currentThread().interrupt();
            return Result.stopped();
        }
        try {
            // The pipe closes with the process: what it printed last is in the log before its result is given.
            writer.join(Duration.ofSeconds(5));
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
        // A session the usage limit refused exits cleanly having done nothing: it is no try of the stop's.
        long limited = WorkerLog.limitedUntil(log, from);
        return limited > 0 ? Result.limited(limited) : result;
    }

    /**
     * Appends what a worker prints to {@code log} line by line, as it comes: whole lines only, a picture's data left
     * out ({@link WorkerLog#slim}), and a last line cut by a kill ended, so the next session of the stop starts on a
     * line of its own.
     */
    private static void copy(InputStream printed, Path log) {
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(printed, StandardCharsets.UTF_8));
             Writer out = Files.newBufferedWriter(log, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                     StandardOpenOption.APPEND)) {
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                out.write(WorkerLog.slim(line));
                out.write('\n');
                out.flush();
            }
        } catch (IOException closed) {
            // The process was killed under the read: what was written stays.
        }
    }

    /** Ends {@code log}'s last line when something (a Studio that died mid-write) left it cut. */
    private static void endLine(Path log) throws IOException {
        if (!Files.isRegularFile(log) || Files.size(log) == 0) return;
        try (RandomAccessFile file = new RandomAccessFile(log.toFile(), "rw")) {
            file.seek(file.length() - 1);
            if (file.read() != '\n') file.write('\n');
        }
    }

    private static void kill(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    /**
     * The worker-only MCP config in the run's folder: the SDK's resource, its server told which bot the run is of
     * ({@value #BOT_ENV}), or a worker's calls would go to whichever bot Studio shows. Written for each worker, whole,
     * so one starting at the same time reads all of it.
     */
    Path mcpConfig() {
        Path config = folder.resolve(MCP_CONFIG);
        try (InputStream in = WorkerRunner.class.getResourceAsStream(MCP_CONFIG)) {
            if (in == null) throw new IOException(MCP_CONFIG + " is not in the SDK's jar");
            JsonNode said = JSON.readTree(in);
            if (bot != null) {
                ((ObjectNode) said.path("mcpServers").path(ClaudeCli.SERVER)).putObject("env")
                        .put(BOT_ENV, bot.toAbsolutePath().normalize().toString());
            }
            Files.createDirectories(folder);
            Path whole = Files.createTempFile(folder, MCP_CONFIG, ".tmp");
            try {
                JSON.writerWithDefaultPrettyPrinter().writeValue(whole.toFile(), said);
                Files.move(whole, config, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(whole);
            }
            return config;
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    /**
     * What {@code role} is asked about {@code stop} of a run toward {@code goal}, on a {@code testAccount} or not, its
     * map holding {@code screens} and its bot's {@code notes}: the Reader's own prompt, else which stop, and that its answer goes through the
     * tools.
     */
    static String prompt(WorkerRole role, Stop stop, String goal, boolean testAccount, Collection<String> screens,
                         String notes) {
        if (role == WorkerRole.READER) return ReaderPrompt.of(stop, goal, testAccount, screens, notes);
        return prompt(role, stop);
    }

    /** What {@code role} is asked about {@code stop}: which stop, and that its answer goes through the tools. */
    static String prompt(WorkerRole role, Stop stop) {
        return "You are the " + role.displayName() + " of a BotMaker explore run. Take stop " + stop.id() + " ("
                + stop.kind().id() + (stop.screen() == null ? "" : " on " + stop.screen()) + "): read it with the "
                + "explore tool, and write your answer only through the explore tools, as they say. Reply with "
                + "nothing else.";
    }
}
