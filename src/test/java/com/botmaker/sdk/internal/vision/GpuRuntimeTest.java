// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.sdk.internal.vision.GpuRuntime.Platform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GpuRuntimeTest {

    @Test
    void theWheelServesThreePlatformsOnly() {
        assertEquals(Optional.of(Platform.LINUX_X64), Platform.of("Linux", "amd64"));
        assertEquals(Optional.of(Platform.WINDOWS_X64), Platform.of("Windows 11", "amd64"));
        assertEquals(Optional.of(Platform.MAC_ARM64), Platform.of("Mac OS X", "aarch64"));
        assertEquals(Optional.empty(), Platform.of("Mac OS X", "x86_64"));
        assertEquals(Optional.empty(), Platform.of("Linux", "aarch64"));
    }

    @Test
    void aLinuxGpuIsARenderNode(@TempDir Path dri) throws IOException {
        assertFalse(GpuRuntime.hasRenderNode(dri.resolve("missing")));
        Files.createFile(dri.resolve("card0"));
        assertFalse(GpuRuntime.hasRenderNode(dri));
        Files.createFile(dri.resolve("renderD128"));
        assertTrue(GpuRuntime.hasRenderNode(dri));
    }

    @Test
    void unpacksOnlyTheNamedNativesOfTheCapiFolder(@TempDir Path folder) throws IOException {
        Path wheel = folder.resolve("w.whl");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(wheel))) {
            put(zip, "onnxruntime/capi/libonnxruntime.so.1.27.0", new byte[]{1, 2, 3});
            put(zip, "onnxruntime/capi/onnxruntime_pybind11_state.so", new byte[]{9});
        }

        GpuRuntime.unpack(wheel, folder, List.of("libonnxruntime.so.1.27.0"));

        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(folder.resolve("libonnxruntime.so.1.27.0")));
        assertFalse(Files.exists(folder.resolve("onnxruntime_pybind11_state.so")));
        assertThrows(IOException.class, () -> GpuRuntime.unpack(wheel, folder, List.of("dxil.dll")));
    }

    @Test
    void aRefusalHoldsSevenDays(@TempDir Path folder) throws IOException {
        Path marker = folder.resolve("refused");
        Instant written = Instant.parse("2026-12-01T00:00:00Z");
        assertFalse(GpuRuntime.refusedSince(marker, written));
        Files.writeString(marker, "no adapter");
        Files.setLastModifiedTime(marker, FileTime.from(written));

        assertTrue(GpuRuntime.refusedSince(marker, written.plus(Duration.ofDays(6))));
        assertFalse(GpuRuntime.refusedSince(marker, written.plus(Duration.ofDays(8))));
    }

    @Test
    void anotherOnnxRuntimeLoadedFirstIsThisProcesssNotTheMachines() {
        assertTrue(GpuRuntime.loadedElsewhere(new ExceptionInInitializerError(new UnsatisfiedLinkError(
                "/tmp/x/libonnxruntime4j_jni.so: /tmp/y/libonnxruntime.so: version `VERS_1.27.0' not found"))));
        assertTrue(GpuRuntime.loadedElsewhere(new UnsatisfiedLinkError(
                "Native Library /a/libonnxruntime.so already loaded in another classloader")));
        assertFalse(GpuRuntime.loadedElsewhere(new UnsatisfiedLinkError(
                "/a/libonnxruntime.so: libvulkan.so.1: cannot open shared object file")));
        assertFalse(GpuRuntime.loadedElsewhere(new UnsatisfiedLinkError(
                "/a/libonnxruntime.so: /lib64/libc.so.6: version `GLIBC_2.38' not found")));
    }

    @Test
    void aLibraryOfAnotherSizeIsUnpackedAgainLeavingNoPart(@TempDir Path folder) throws IOException {
        Path wheel = folder.resolve("w.whl");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(wheel))) {
            put(zip, "onnxruntime/capi/onnxruntime.dll", new byte[]{1, 2, 3});
        }
        Files.write(folder.resolve("onnxruntime.dll"), new byte[]{7});

        GpuRuntime.unpack(wheel, folder, List.of("onnxruntime.dll"));

        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(folder.resolve("onnxruntime.dll")));
        try (Stream<Path> files = Files.list(folder)) {
            assertEquals(List.of(), files.filter(file -> file.toString().endsWith(".part")).toList());
        }
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }
}
