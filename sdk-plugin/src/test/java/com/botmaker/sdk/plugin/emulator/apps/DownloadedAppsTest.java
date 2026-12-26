// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.apps;

import com.botmaker.sdk.plugin.emulator.apps.DownloadedApps.Row;
import com.botmaker.shared.emulator.ApkLibrary;
import com.botmaker.shared.emulator.CpuAbi;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What <em>Delete the ones installed nowhere</em> offers, and that it deletes only what its question named. */
class DownloadedAppsTest {

    private static final ReferenceDevice REFERENCE = ReferenceDevices.ANDROID_34_V2.recipe();

    @Test
    void aGameKeptOnAReferenceDeviceIsInstalledThere() {
        EmulatorInstance phone = new EmulatorInstance(PlatformId.PHYSICAL, "Pixel", "192.168.1.20", 5555);
        AndroidDevices.Device device = new AndroidDevices.Device(phone, true,
                List.of(new AndroidDevices.App("com.phone", "Phone game", null, true)));

        Map<String, List<String>> on = DownloadedApps.where(List.of("com.phone", "com.layer", "com.none"),
                List.of(device), List.of(REFERENCE), (recipe, pkg) -> pkg.equals("com.layer"));

        assertEquals(List.of(phone.caption()), on.get("com.phone"));
        assertEquals(List.of("Reference device " + REFERENCE.displayName()), on.get("com.layer"));
        assertEquals(List.of(), on.get("com.none"));
    }

    @Test
    void theQuestionNamesTheFilesAndNoOther() {
        List<String> asked = new ArrayList<>();
        ApkLibrary.Entry unused = entry("com.none", 7);

        List<ApkLibrary.Entry> deleted = DownloadedApps.nowhereToDelete(
                List.of(new Row(entry("com.used", 3), List.of("Pixel")), new Row(unused, List.of())), question -> {
                    asked.add(question);
                    return true;
                });

        assertEquals(List.of(unused), deleted);
        assertEquals(1, asked.size());
        assertTrue(asked.getFirst().contains("com.none 1.7"), asked.getFirst());
        assertTrue(!asked.getFirst().contains("com.used"), asked.getFirst());
    }

    @Test
    void aRefusedQuestionDeletesNothing() {
        assertEquals(List.of(), DownloadedApps.nowhereToDelete(List.of(new Row(entry("com.none", 7), List.of())),
                question -> false));
    }

    @Test
    void nothingToDeleteAsksNothing() {
        List<String> asked = new ArrayList<>();
        assertEquals(List.of(), DownloadedApps.nowhereToDelete(List.of(new Row(entry("com.used", 3), List.of("Pixel"))),
                asked::add));
        assertEquals(List.of(), asked);
    }

    @Test
    void aLongListIsCutAndSaysHowManyMore() {
        List<Row> rows = IntStream.rangeClosed(1, 20).mapToObj(i -> new Row(entry("com.app" + i, i), List.of()))
                .toList();
        List<String> asked = new ArrayList<>();
        DownloadedApps.nowhereToDelete(rows, asked::add);
        assertTrue(asked.getFirst().contains("com.app15 "), asked.getFirst());
        assertTrue(!asked.getFirst().contains("com.app16 "), asked.getFirst());
        assertTrue(asked.getFirst().contains("and 5 more"), asked.getFirst());
    }

    private static ApkLibrary.Entry entry(String pkg, long code) {
        return new ApkLibrary.Entry(pkg, code, "1." + code, CpuAbi.X86_64, Path.of("/nowhere", pkg + code + ".apk"));
    }
}
