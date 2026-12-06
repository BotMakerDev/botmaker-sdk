// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.screens.ScreenValues;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.shared.emulator.AdbDevice;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The game versions the bot's map was made on ({@code Sdk.mappedOn()}) and its mark on updates ({@code Sdk.gameUpdates()}),
 * as a run holds them (2026-12-06). A run whose game is outside the map's version, or its range, warns once and goes on
 * ({@link #check}); each screen it then fails to reach or prove is said once, so the report lists what to remap
 * ({@link #unmatched}); a run on a newer version that said no screen ends suggesting the range be widened
 * ({@link #ended}).
 *
 * <p>Kept across a hot generation of the run's code (a pause, an edit, a resume), which installs the values again but
 * reads no device: only a new run resets it ({@link #reset}).
 */
public final class GameVersions {

    private static final Pattern VERSION_NAME = Pattern.compile("\\bversionName=(\\S+)");

    private static volatile List<GameVersion> mapped = List.of();
    private static volatile GameUpdates updates = GameUpdates.FOLLOWS_LATEST;
    /** The instance the run plays on, read once its game is up; {@code ""} for none. */
    private static volatile String playsOn = "";
    private static volatile boolean checked;
    /** Each game whose version is outside the map's, by package. */
    private static final Map<String, Differs> DIFFERS = new ConcurrentHashMap<>();
    private static final Set<String> SAID = ConcurrentHashMap.newKeySet();

    private GameVersions() {}

    /** The game is at {@code game}, the map was made on {@code map}. */
    record Differs(GameVersion game, GameVersion map) {

        /** Whether the game is newer than every version the map holds on. */
        boolean newer() {
            return game.code() > map.upTo();
        }
    }

    /** Back to no version known, following the latest, nothing read or said: a new run, before its values are installed. */
    public static void reset() {
        mapped = List.of();
        updates = GameUpdates.FOLLOWS_LATEST;
        playsOn = "";
        checked = false;
        DIFFERS.clear();
        SAID.clear();
    }

    /** The bot's {@code mappedOn()}, claimed off its mark. */
    public static void mappedOn(List<GameVersion> versions) {
        mapped = versions == null ? List.of() : versions.stream().filter(v -> v != null && !v.packageName().isEmpty())
                .toList();
    }

    /** The bot's {@code gameUpdates()}, claimed off its mark; {@code UNKNOWN} is kept, and updates nothing. */
    public static void updates(GameUpdates mark) {
        updates = mark == null ? GameUpdates.FOLLOWS_LATEST : mark;
    }

    /** The bot's mark on updates. */
    public static GameUpdates updates() {
        return updates;
    }

    /** The version of {@code packageName} the map was made on; empty when the bot records none. */
    public static Optional<GameVersion> mapped(String packageName) {
        return mapped.stream().filter(version -> version.packageName().equals(packageName)).findFirst();
    }

    /**
     * What is written when a picture is cut on a reference device at {@code read}: {@code kept} as it is when the same
     * game's version, or range, holds {@code read}; else {@code read} alone in its place, appended when the bot records
     * none of that game. Pure.
     */
    public static List<GameVersion> recorded(List<GameVersion> kept, GameVersion read) {
        List<GameVersion> all = new ArrayList<>(kept == null ? List.of() : kept);
        all.removeIf(version -> version == null);
        if (all.stream().anyMatch(version -> version.packageName().equals(read.packageName())
                && version.holds(read.code()))) {
            return List.copyOf(all);
        }
        all.removeIf(version -> version.packageName().equals(read.packageName()));
        all.add(read);
        return List.copyOf(all);
    }

    /** The emulator instance the run plays on, as its start decided; read by {@link #checkLaunched} once it is up. */
    public static void playsOn(String instance) {
        playsOn = instance == null ? "" : instance.strip();
    }

    /**
     * {@link #check(AdbDevice)} on the instance the run plays on, once a run, after its game was launched: an instance
     * that does not answer warns nothing, its launch says what is wrong.
     */
    public static void checkLaunched() {
        String instance = playsOn;
        if (checked || mapped.isEmpty() || instance.isEmpty()) return;
        checked = true;
        Emulator emulator = null;
        try {
            emulator = Emulators.named(instance);
            check(emulator.device());
        } catch (RuntimeException unreached) {
            Debug.log("game versions not read on " + instance + ": " + unreached.getMessage());
        } finally {
            if (emulator != null) emulator.disconnect();
        }
    }

    /**
     * Compares the game's version on {@code device} with the map's, for each game the bot records: a game not on the
     * device is left to the launch, a question that fails warns nothing.
     */
    static void check(AdbDevice device) {
        for (GameVersion map : mapped) {
            try {
                installed(device, map.packageName()).ifPresent(game -> check(map, game));
            } catch (RuntimeException unread) {
                Debug.log(map.packageName() + "'s version not read: " + unread.getMessage());
            }
        }
    }

    /** Whether {@code game} is outside what {@code map} holds on, said as a warning carrying both when it is. */
    static boolean check(GameVersion map, GameVersion game) {
        if (map.holds(game.code())) return false;
        DIFFERS.put(map.packageName(), new Differs(game, map));
        Say.warn("The map was made on " + map.shown() + ", the game is " + game.shown() + ": screens may differ",
                Map.of(ScreenValues.GAME_VERSION, game.shown(), ScreenValues.MAP_VERSION, map.shown()));
        return true;
    }

    /**
     * {@code screen} could not be reached, or its press not proven: on a game whose version is outside the map's, said
     * once per screen as a warning carrying it, so the report lists what to remap. Whether it was said.
     */
    public static boolean unmatched(String screen) {
        if (DIFFERS.isEmpty() || screen == null || screen.isBlank() || !SAID.add(screen)) return false;
        String games = DIFFERS.values().stream().map(off -> off.game().shown()).collect(Collectors.joining(", "));
        String maps = DIFFERS.values().stream().map(off -> off.map().shown()).collect(Collectors.joining(", "));
        Say.warn(screen + " did not match: the game is " + games + ", the map was made on " + maps,
                Map.of(ScreenValues.UPDATED_SCREEN, screen, ScreenValues.GAME_VERSION, games));
        return true;
    }

    /**
     * A run that played to its end: on a game newer than the map's range that said no screen, the map held, so the
     * author is told to widen the range. Whether it was said.
     */
    public static boolean ended() {
        if (!SAID.isEmpty()) return false;
        List<Differs> held = DIFFERS.values().stream().filter(Differs::newer).toList();
        for (Differs off : held) {
            GameVersion game = off.game();
            Say.info("The map held on " + game.shown() + ": add it to the range, .upTo(" + game.code() + ")"
                    + (game.name().isEmpty() ? "" : ".upToName(\"" + game.name() + "\")") + " on "
                    + off.map().packageName() + "'s version in Sdk.mappedOn()");
        }
        return !held.isEmpty();
    }

    /** The version of {@code packageName} on {@code device}; empty when it is not installed. Throws when adb fails. */
    public static Optional<GameVersion> installed(AdbDevice device, String packageName) {
        long code = device.installedVersion(packageName);
        if (code < 0) return Optional.empty();
        String name = versionName(device.shell("dumpsys package " + packageName.replaceAll("[^A-Za-z0-9._]", "")));
        return Optional.of(GameVersion.of(packageName, code, name));
    }

    /** The first {@code versionName=} of {@code dumpsys package}, the running one's; {@code ""} for none. Pure. */
    static String versionName(String dumpsys) {
        Matcher found = VERSION_NAME.matcher(dumpsys == null ? "" : dumpsys);
        return found.find() ? found.group(1) : "";
    }
}
