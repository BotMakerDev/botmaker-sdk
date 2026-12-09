// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.shared.tools.UserDirs;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * The relit shade's model (spec {@code 2026-12-08-relit-shade-design.md}): DINOv2-small int8, pinned here and only
 * here, kept in the user's cache and never in a bot. The SDK plugin fetches it in the core's process; a run only reads
 * it, and without it goes on with colour alone, said once.
 */
public final class FeatureModel {

    static final String REVISION = "8b1f705a3a7f6f062f6bdd21986c1583d3ef105d";
    static final long SIZE = 24_446_700L;
    static final String SHA256 = "dfce54a839b491f395c516350ebb4a78f947e9170a6beac0f2bc5638e0f09d61";
    static final URI URL = URI.create("https://huggingface.co/onnx-community/dinov2-small/resolve/" + REVISION
            + "/onnx/model_int8.onnx");

    /** Writes what {@code from} serves into {@code to}; a test's counts and serves its own bytes. */
    @FunctionalInterface
    interface Downloader {
        void download(URI from, Path to) throws IOException;
    }

    private static final Store STORE = new Store(UserDirs.cache().resolve("models/dinov2-small").resolve(REVISION)
            .resolve("model_int8.onnx"), SIZE, SHA256, URL, FeatureModel::download, GpuRuntime::features);

    private FeatureModel() {
    }

    /** Where the model is kept: {@code <cache>/models/dinov2-small/<revision>/model_int8.onnx}. */
    public static Path file() {
        return STORE.file();
    }

    /** Whether the file is there with the pinned size and sha256, hashed once per process. */
    public static boolean ready() {
        return STORE.ready();
    }

    /**
     * Fetches the model unless it is ready, one fetch at a time per process: true once it is there and checked. On a
     * machine with a GPU, the WebGPU library and the fp32 model come too, in their own time ({@link GpuRuntime}).
     */
    public static CompletableFuture<Boolean> fetch() {
        GpuRuntime.fetch();
        return STORE.fetch();
    }

    /** Whether this process's last fetch failed. */
    public static boolean fetchFailed() {
        return STORE.fetchFailed();
    }

    /** The recogniser on the kept model, loaded once per process; empty, said once, when it is not ready. */
    public static Optional<Features> features() {
        return STORE.features();
    }

    /** The model's place, pin and download, one per process; a test's has its own. */
    static final class Store {

        private final Path file;
        private final long size;
        private final String sha256;
        private final URI from;
        private final Downloader downloader;
        /** A recogniser tried before the one on this file: the GPU's, for the int8 model's store. */
        private final Supplier<Optional<Features>> preferred;

        private final Object loading = new Object();

        private Boolean checked;
        private CompletableFuture<Boolean> fetching;
        private boolean failed;
        private Optional<Features> loaded;
        private boolean told;

        Store(Path file, long size, String sha256, URI from, Downloader downloader) {
            this(file, size, sha256, from, downloader, Optional::empty);
        }

        Store(Path file, long size, String sha256, URI from, Downloader downloader,
              Supplier<Optional<Features>> preferred) {
            this.file = file;
            this.size = size;
            this.sha256 = sha256;
            this.from = from;
            this.downloader = downloader;
            this.preferred = preferred;
        }

        Path file() {
            return file;
        }

        synchronized boolean ready() {
            if (checked == null) checked = matches(file);
            return checked;
        }

        synchronized CompletableFuture<Boolean> fetch() {
            if (ready()) return CompletableFuture.completedFuture(true);
            if (fetching != null) return fetching;
            CompletableFuture<Boolean> started = new CompletableFuture<>();
            fetching = started;
            Thread.ofVirtual().name("relit-model-fetch").start(() -> {
                boolean got = false;
                try {
                    got = download();
                } finally {
                    // Even an Error ends the fetch: a dead future would answer every later fetch.
                    synchronized (this) {
                        checked = got ? Boolean.TRUE : null;
                        failed = !got;
                        fetching = null;
                    }
                    started.complete(got);
                }
            });
            return started;
        }

        synchronized boolean fetchFailed() {
            return failed;
        }

        /** Loads under its own lock, so a slow load (the GPU's shaders) never holds up {@link #ready} or a fetch. */
        Optional<Features> features() {
            synchronized (loading) {
                synchronized (this) {
                    if (loaded != null) return loaded;
                    if (!ready()) {
                        if (!told) Say.warn("relit screens on colour only: the picture model is not at " + file);
                        told = true;
                        return Optional.empty();
                    }
                }
                Optional<Features> got = preferred.get().or(() -> Features.load(file));
                synchronized (this) {
                    loaded = got;
                }
                return got;
            }
        }

        /**
         * Downloads to this process's {@code .part} beside the file, moved over it when its size and sha256 match;
         * two processes fetching at once each move a whole file.
         */
        private boolean download() {
            Path part = file.resolveSibling(file.getFileName() + "." + ProcessHandle.current().pid() + ".part");
            try {
                Files.createDirectories(file.getParent());
                Files.deleteIfExists(part);
                downloader.download(from, part);
                if (!matches(part)) {
                    Say.warn("the picture model did not download: what came is not the pinned file");
                    return false;
                }
                Files.move(part, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return true;
            } catch (IOException | RuntimeException failed) {
                Say.warn("the picture model did not download: " + failed.getMessage());
                return false;
            } finally {
                try {
                    Files.deleteIfExists(part);
                } catch (IOException ignored) {
                    // A leftover part is overwritten by the next fetch.
                }
            }
        }

        private boolean matches(Path candidate) {
            try {
                if (!Files.isRegularFile(candidate) || Files.size(candidate) != size) return false;
                return sha256.equals(sha256(candidate));
            } catch (IOException unreadable) {
                return false;
            }
        }
    }

    static String sha256(Path file) throws IOException {
        try (DigestInputStream in = new DigestInputStream(Files.newInputStream(file),
                MessageDigest.getInstance("SHA-256"))) {
            in.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(in.getMessageDigest().digest());
        } catch (NoSuchAlgorithmException never) {
            throw new IllegalStateException(never);
        }
    }

    /** The real fetch: no header names the user. */
    static void download(URI from, Path to) throws IOException {
        try (HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(20)).build()) {
            HttpResponse<Path> response = client.send(HttpRequest.newBuilder(from).timeout(Duration.ofMinutes(10))
                    .GET().build(), HttpResponse.BodyHandlers.ofFile(to));
            if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode() + " from " + from);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", interrupted);
        }
    }
}
