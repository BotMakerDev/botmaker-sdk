// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.shared.tools.UserDirs;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The picture model on the GPU: ONNX Runtime's WebGPU build (Dawn over Vulkan, D3D12 or Metal, so AMD, NVIDIA and
 * Intel alike, nothing for the user to install) and DINOv2-small in fp32, whose int8 twin runs slower there than on
 * the CPU. Microsoft publishes the WebGPU build only as the Python wheel {@code onnxruntime-webgpu}; its
 * {@code capi} folder holds the plain C library, which the Java bindings of the same version load in place of their
 * own CPU one ({@code onnxruntime.native.onnxruntime.path}). Both are pinned here, fetched into the user's cache
 * beside the int8 model, and used only when every part is there: a machine without them runs on the CPU as before.
 */
public final class GpuRuntime {

    /** The ONNX Runtime the wheel and the pom's Java bindings share; they move together. */
    static final String VERSION = "1.27.0";
    private static final String NATIVE_PATH = "onnxruntime.native.onnxruntime.path";

    /** A platform the wheel serves, its pin and the native files kept from its {@code capi} folder. */
    enum Platform {
        LINUX_X64("linux-x64", 25_163_729L,
                "fe5e49e00ad71bc667316d57670bfbf525438783d4a3468e0d337314ec985cbe",
                "24/11/6cd5f840be97819cbd172bacc1868726ab5fa54ceaaa79508c5a64e61233/onnxruntime_webgpu-1.27.0-cp312-"
                        + "cp312-manylinux_2_27_x86_64.manylinux_2_28_x86_64.whl",
                List.of("libonnxruntime.so.1.27.0")),
        WINDOWS_X64("win-x64", 27_226_899L,
                "7ef99275b13e8cb9584bd0db7a6f00ebf76095601eeccf7d34749b89ee991c19",
                "df/28/016260c51c877ba5b3eba823b43107e894659e73e0ecf250eb07e801e3c2/onnxruntime_webgpu-1.27.0-cp312-"
                        + "cp312-win_amd64.whl",
                List.of("onnxruntime.dll", "dxcompiler.dll", "dxil.dll")),
        MAC_ARM64("osx-arm64", 24_081_620L,
                "8e6c43281318283a31977ebe752e7b0454db9b2dc42c768ac88641952357196a",
                "b4/1f/be670672fa0dc367fd28113b5e410a6e71cb6ee66c188ed1a8eb1439c941/onnxruntime_webgpu-1.27.0-cp312-"
                        + "cp312-macosx_14_0_arm64.whl",
                List.of("libonnxruntime.1.27.0.dylib"));

        private final String id;
        private final long size;
        private final String sha256;
        private final URI wheel;
        private final List<String> natives;

        Platform(String id, long size, String sha256, String path, List<String> natives) {
            this.id = id;
            this.size = size;
            this.sha256 = sha256;
            this.wheel = URI.create("https://files.pythonhosted.org/packages/" + path);
            this.natives = natives;
        }

        /** This JVM's platform, or empty where the wheel has no build. */
        static Optional<Platform> current() {
            return of(System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
        }

        static Optional<Platform> of(String osName, String osArch) {
            String os = osName.toLowerCase(Locale.ROOT);
            String arch = osArch.toLowerCase(Locale.ROOT);
            boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
            if (os.startsWith("linux") && x64) return Optional.of(LINUX_X64);
            if (os.startsWith("windows") && x64) return Optional.of(WINDOWS_X64);
            if (os.startsWith("mac") && arch.equals("aarch64")) return Optional.of(MAC_ARM64);
            return Optional.empty();
        }
    }

    static final long FP32_SIZE = 88_532_934L;
    static final String FP32_SHA256 = "f22797eabf810a75e41de68d378541ebea372122b25c4ce3ef25ff618250c20a";

    private static final Path HOME = UserDirs.cache().resolve("onnxruntime-webgpu").resolve(VERSION);
    /** Written when the WebGPU library failed to load or run, so later runs go straight to the CPU for a while. */
    private static final Path REFUSED = HOME.resolve("refused");
    static final Duration REFUSAL_KEPT = Duration.ofDays(7);

    private static final Optional<Platform> PLATFORM = Platform.current();
    private static final Optional<FeatureModel.Store> WHEEL = PLATFORM.map(p -> new FeatureModel.Store(
            HOME.resolve(p.id).resolve("onnxruntime_webgpu.whl"), p.size, p.sha256, p.wheel, FeatureModel::download));
    private static final FeatureModel.Store FP32 = new FeatureModel.Store(
            FeatureModel.file().resolveSibling("model.onnx"), FP32_SIZE, FP32_SHA256,
            URI.create("https://huggingface.co/onnx-community/dinov2-small/resolve/" + FeatureModel.REVISION
                    + "/onnx/model.onnx"), FeatureModel::download);

    private GpuRuntime() {
    }

    /**
     * Whether this machine is worth the 113 MB: a platform the wheel serves, a GPU device on Linux (Windows has
     * D3D12 and an Apple Silicon Mac has Metal on every machine), and no refusal in the last {@link #REFUSAL_KEPT}.
     */
    static boolean wanted() {
        if (PLATFORM.isEmpty() || refusedSince(REFUSED, Instant.now())) return false;
        return PLATFORM.get() != Platform.LINUX_X64 || hasRenderNode(Path.of("/dev/dri"));
    }

    /** Whether {@code marker} was written within {@link #REFUSAL_KEPT} of {@code now}: a driver may be fixed since. */
    static boolean refusedSince(Path marker, Instant now) {
        try {
            return Files.getLastModifiedTime(marker).toInstant().plus(REFUSAL_KEPT).isAfter(now);
        } catch (IOException none) {
            return false;
        }
    }

    static boolean hasRenderNode(Path dri) {
        try (Stream<Path> nodes = Files.list(dri)) {
            return nodes.anyMatch(node -> node.getFileName().toString().startsWith("renderD"));
        } catch (IOException | RuntimeException none) {
            return false;
        }
    }

    /** Fetches the wheel and the fp32 model unless they are there, once a process after a failure; true once both are. */
    static CompletableFuture<Boolean> fetch() {
        if (!wanted() || WHEEL.orElseThrow().fetchFailed() || FP32.fetchFailed()) {
            return CompletableFuture.completedFuture(false);
        }
        return WHEEL.orElseThrow().fetch().thenCombine(FP32.fetch(), Boolean::logicalAnd);
    }

    /**
     * The fp32 model, with ONNX Runtime pointed at the WebGPU library, when every part is here; called before the
     * first use of ONNX Runtime in this JVM, since the library it loads first is the one it keeps.
     */
    static Optional<Path> prepare() {
        if (!wanted() || !WHEEL.orElseThrow().ready() || !FP32.ready()) return Optional.empty();
        Platform platform = PLATFORM.orElseThrow();
        Path folder = WHEEL.get().file().getParent();
        try {
            unpack(WHEEL.get().file(), folder, platform.natives);
        } catch (IOException failed) {
            Say.warn("the picture model stays on the CPU: the GPU library did not unpack: " + failed.getMessage());
            return Optional.empty();
        }
        // The library keeps its versioned name where the wheel gives one; the Java bindings take any file.
        Path library = folder.resolve(platform.natives.getFirst());
        try {
            // Loaded here first: a library this system cannot load fails now, before ONNX Runtime's own setup,
            // which would leave it unusable in this JVM, the CPU's library too. ONNX Runtime's load is then a no-op.
            System.load(library.toString());
        } catch (UnsatisfiedLinkError | SecurityException failed) {
            String why = String.valueOf(failed.getMessage());
            // Loaded by a plugin's earlier copy in this JVM: the machine runs it, this process no more.
            if (loadedElsewhere(failed)) {
                notInThisProcess(why);
            } else {
                refused(why);
            }
            return Optional.empty();
        }
        System.setProperty(NATIVE_PATH, library.toString());
        return Optional.of(FP32.file());
    }

    /**
     * The recogniser on the GPU when every part is here and it runs, else empty and the CPU's int8 serves. A process
     * that loaded the CPU's library first, its parts still coming, keeps it until it ends.
     */
    static Optional<Features> features() {
        Optional<Path> fp32 = prepare();
        if (fp32.isEmpty()) return Optional.empty();
        Optional<Features> features = Features.loadOnGpu(fp32.get());
        features.ifPresent(ignored -> Say.info("the picture model runs on the GPU (WebGPU)"));
        return features;
    }

    /**
     * Says that the WebGPU library cannot run in this process, which loaded another ONNX Runtime first (a core whose
     * plugin was reloaded), and remembers nothing: the next process runs it.
     */
    /**
     * Whether {@code failed}, or a cause of it, comes of another ONNX Runtime this JVM loaded first: the library held by
     * another classloader, or ORT's JNI bound to another version's {@code libonnxruntime} ({@code version
     * `VERS_1.27.0' not found}, a plugin's earlier copy, 2026-12-09). Not the machine's: any other failure is,
     * remembered.
     */
    static boolean loadedElsewhere(Throwable failed) {
        for (Throwable each = failed; each != null; each = each.getCause() == each ? null : each.getCause()) {
            String message = String.valueOf(each.getMessage());
            if (message.contains("another classloader")
                    || message.contains("version `VERS_") && message.contains("libonnxruntime")) {
                return true;
            }
        }
        return false;
    }

    static void notInThisProcess(String why) {
        Say.warn("the picture model cannot run on the GPU in this process, which loaded another ONNX Runtime first;"
                + " restart it: " + why);
    }

    /** Remembers that the WebGPU library could not run here, said once; later runs use the CPU's. */
    static void refused(String why) {
        Say.warn("the picture model runs on the CPU: the GPU library cannot run here: " + why);
        try {
            Files.createDirectories(HOME);
            Files.writeString(REFUSED, why);
        } catch (IOException ignored) {
            // Tried again next run.
        }
    }

    /** Copies each named native out of the wheel's {@code capi} folder into {@code folder}, once. */
    static void unpack(Path wheel, Path folder, List<String> natives) throws IOException {
        try (ZipFile zip = new ZipFile(wheel.toFile())) {
            for (String name : natives) {
                Path target = folder.resolve(name);
                ZipEntry entry = zip.getEntry("onnxruntime/capi/" + name);
                if (entry == null) throw new IOException("the wheel has no " + name);
                if (entry.getSize() >= 0 && Files.isRegularFile(target) && Files.size(target) == entry.getSize()) {
                    continue;
                }
                // A part of this process's own: two runs unpacking at once each move a whole file.
                Path part = Files.createTempFile(folder, name, ".part");
                try {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                    }
                    Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } finally {
                    Files.deleteIfExists(part);
                }
            }
        }
    }
}
