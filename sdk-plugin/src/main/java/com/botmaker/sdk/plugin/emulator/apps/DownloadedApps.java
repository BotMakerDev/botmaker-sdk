// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.apps;

import com.botmaker.shared.emulator.ApkLibrary;
import com.botmaker.shared.emulator.CpuAbi;
import com.botmaker.shared.emulator.reference.ReferenceDevice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * The Downloaded apps window's rows (spec {@code 2026-11-25-game-window-design.md}, footer): every file of the APK
 * library, with the devices that have its app, and what each bulk action deletes. Deleting a file never uninstalls
 * an app.
 */
final class DownloadedApps {

    /** How many files a question names: more would not fit the screen. */
    private static final int NAMED = 15;

    private DownloadedApps() {}

    /** One file, and the captions of the devices whose apps include its package. */
    record Row(ApkLibrary.Entry entry, List<String> on) {

        Row {
            on = List.copyOf(on);
        }

        /** Its version and processor, {@code 1.3.0 · x86 64-bit}. */
        String version() {
            return entry.version() + " · " + entry.abi().displayName();
        }
    }

    /** Every file of {@code library}, package by package and newest first; {@code onDevices} maps a package to devices. */
    static List<Row> rows(ApkLibrary library, Map<String, List<String>> onDevices) {
        List<Row> rows = new ArrayList<>();
        for (String pkg : library.packages()) {
            for (ApkLibrary.Entry entry : library.versions(pkg)) rows.add(new Row(entry, onDevices.getOrDefault(pkg,
                    List.of())));
        }
        return rows;
    }

    /**
     * Where each of {@code packages} is, by package: the captions of the {@code devices} that have it, then the
     * {@code recipes} that keep it as a game layer, as {@code layered} says, since a layer is rebuilt from the file.
     */
    static Map<String, List<String>> where(List<String> packages, List<AndroidDevices.Device> devices,
                                           List<ReferenceDevice> recipes,
                                           BiPredicate<ReferenceDevice, String> layered) {
        Map<String, List<String>> on = new HashMap<>();
        for (String pkg : packages) {
            List<String> names = new ArrayList<>();
            for (AndroidDevices.Device device : devices) {
                if (device.apps().stream().anyMatch(app -> app.packageName().equals(pkg))) {
                    names.add(device.instance().caption());
                }
            }
            for (ReferenceDevice recipe : recipes) {
                if (layered.test(recipe, pkg)) names.add("Reference device " + recipe.displayName());
            }
            on.put(pkg, names);
        }
        return on;
    }

    /** The files whose app no device has. */
    static List<ApkLibrary.Entry> installedNowhere(List<Row> rows) {
        return rows.stream().filter(row -> row.on().isEmpty()).map(Row::entry).toList();
    }

    /**
     * What <em>Delete the ones installed nowhere</em> deletes: those files once {@code confirmed} said yes to the
     * question that names them, else none.
     */
    static List<ApkLibrary.Entry> nowhereToDelete(List<Row> rows, Predicate<String> confirmed) {
        List<Row> unused = rows.stream().filter(row -> row.on().isEmpty()).toList();
        if (unused.isEmpty()) return List.of();
        StringBuilder question = new StringBuilder(unused.size() == 1 ? "Delete this app file?\n"
                : "Delete these " + unused.size() + " app files?\n");
        unused.stream().limit(NAMED).forEach(row -> question.append("\n").append(row.entry().packageName())
                .append(" ").append(row.version()));
        if (unused.size() > NAMED) question.append("\nand ").append(unused.size() - NAMED).append(" more");
        question.append("\n\nBotMaker looked on your phones, in Waydroid or LDPlayer, and at the games its reference "
                + "devices are rebuilt from. It didn't look at kept devices or other emulators, and a stopped device it "
                + "never read shows no app. Installing one again needs its file, which is downloaded again or, for a "
                + "file of yours, given again.");
        return confirmed.test(question.toString()) ? unused.stream().map(Row::entry).toList() : List.of();
    }

    /** Every file but the newest of each app and processor; {@code rows} is newest first per app. */
    static List<ApkLibrary.Entry> allButNewest(List<Row> rows) {
        Set<String> seen = new HashSet<>();
        List<ApkLibrary.Entry> older = new ArrayList<>();
        for (Row row : rows) {
            CpuAbi abi = row.entry().abi();
            if (!seen.add(row.entry().packageName() + "|" + abi.name())) older.add(row.entry());
        }
        return older;
    }

    /** {@code bytes} as a person reads it: {@code 0 B}, {@code 12 KB}, {@code 1.4 GB}. */
    static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        String[] units = {"KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = -1;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return value >= 10 ? Math.round(value) + " " + units[unit]
                : String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }
}
