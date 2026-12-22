// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.KeptDevices;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import com.botmaker.shared.launch.LaunchSpec;

import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * One kept device as the Reference devices tab and the setup tool's {@code kept_devices} show it (2026-12-08, spec
 * {@code 2026-12-08-kept-devices-design.md} § Studio): its name, the Google account signed in on it (masked), its
 * games, its disk use and its state. Its account and games are the account book's that play at it, read with no
 * device up.
 *
 * @param device its kept device
 * @param name   {@code kept 1}
 * @param google the Google accounts its accounts sign in with, masked ({@code b•••@gmail.com}); {@link #googleSaid()}
 * @param games  the games its accounts play, by package
 * @param disk   {@code up to 3.2 GB}
 * @param status how it is now; {@link #state()} in words
 */
public record KeptRow(KeptDevice device, String name, List<String> google, List<String> games, String disk,
                      Status status) {

    public KeptRow {
        google = List.copyOf(google);
        games = List.copyOf(games);
    }

    /**
     * How a kept device is now. Which run is on a running one is not said: the live runs answer that only to a hold,
     * which would keep a starting run off it. An upgrade runs in the bot's own process and shows as Running.
     */
    public sealed interface Status {
        /** Down, on the newest version of its recipe. */
        record Free() implements Status {}

        /** Up: a run plays on it, or it was left up. */
        record Running() implements Status {}

        /** Down; a bot naming {@code version} of its recipe upgrades it at its next start. */
        record Behind(int version) implements Status {}
    }

    /** {@code device}'s row: its accounts those of {@code book} that play at it, {@code bytes} its disk use. */
    public static KeptRow of(KeptDevice device, List<Account> book, long bytes, Status status) {
        Place at = Place.android(device.avd());
        List<Account> there = book.stream().filter(account -> account.playsAt().filter(at::equals).isPresent())
                .toList();
        List<String> google = there.stream().flatMap(account -> account.signsInWith().stream())
                .filter(with -> with.kind() == Account.Kind.GOOGLE).map(with -> masked(with.login())).distinct()
                .toList();
        List<String> games = there.stream().map(account -> game(account.target())).distinct().toList();
        return new KeptRow(device, device.shownName(), google, games, disk(bytes), status);
    }

    /** Its Google accounts, masked, or {@code —}. */
    public String googleSaid() {
        return google.isEmpty() ? "—" : String.join(", ", google);
    }

    /** Free, Running, or Needs upgrade to vX. */
    public String state() {
        return said(status);
    }

    /** Whether it is down, so the user may delete it. */
    public boolean down() {
        return status instanceof Status.Free || status instanceof Status.Behind;
    }

    /** {@code bob@gmail.com} as {@code b•••@gmail.com}: every answer shows an address so. */
    public static String masked(String address) {
        if (address == null || address.isBlank()) return "—";
        String plain = address.strip();
        int at = plain.indexOf('@');
        if (at <= 0) return plain.charAt(0) + "•••";
        return plain.charAt(0) + "•••" + plain.substring(at);
    }

    /** Bytes as a person reads disk use: the most it takes, reflinked blocks counted whole. */
    static String disk(long bytes) {
        if (bytes <= 0) return "—";
        double gb = bytes / (1024.0 * 1024 * 1024);
        if (gb >= 1) return String.format(Locale.ROOT, "up to %.1f GB", gb);
        return String.format(Locale.ROOT, "up to %d MB", Math.max(1, bytes / (1024 * 1024)));
    }

    static String said(Status status) {
        return switch (status) {
            case Status.Free free -> "Free";
            case Status.Running running -> "Running";
            case Status.Behind behind -> "Needs upgrade to v" + behind.version();
        };
    }

    /** {@code emu-app:com.game} as {@code com.game}; any other target as it is. */
    private static String game(String target) {
        String pkg = target == null ? null : LaunchSpec.parse(target) == null ? null
                : LaunchSpec.parse(target).emulatorPackage();
        return pkg == null ? String.valueOf(target) : pkg;
    }

    /**
     * The newest version of {@code device}'s recipe, drawn by its renderer and on its system images, above the one it
     * is on: what an upgrade in place may move it to.
     */
    static OptionalInt behind(KeptDevice device) {
        Optional<ReferenceDevice> now = device.recipe();
        if (now.isEmpty()) return OptionalInt.empty();
        return Arrays.stream(ReferenceDevices.values()).filter(ref -> ref != ReferenceDevices.UNKNOWN)
                .map(ReferenceDevices::recipe)
                .filter(recipe -> recipe.id().equals(device.reference()) && recipe.version() > device.on()
                        && recipe.images().equals(now.get().images()))
                .mapToInt(ReferenceDevice::version).max();
    }

    // ---- through the host: adb and the disk, so never on a UI thread ----

    /** Every kept device of this PC, under the recipe it is on (drawn by its renderer), in the order they list. */
    public static Map<ReferenceDevice, List<KeptRow>> read(StudioServices services) {
        List<Account> book = book(services);
        Map<ReferenceDevice, List<KeptRow>> out = new LinkedHashMap<>();
        for (KeptDevice device : KeptDevices.list()) {
            device.recipe().ifPresent(recipe -> out.computeIfAbsent(recipe, key -> new ArrayList<>())
                    .add(of(device, book, KeptDevices.diskUse(device), status(device))));
        }
        out.replaceAll((recipe, rows) -> List.copyOf(rows));
        return out;
    }

    /** The accounts the rows name; none when the book cannot be read, since a device is there whoever plays on it. */
    static List<Account> book(StudioServices services) {
        try {
            return AccountPool.candidates(services);
        } catch (UncheckedIOException unread) {
            return List.of();
        }
    }

    private static Status status(KeptDevice device) {
        if (KeptDevices.running(device)) return new Status.Running();
        OptionalInt newer = behind(device);
        return newer.isPresent() ? new Status.Behind(newer.getAsInt()) : new Status.Free();
    }
}
