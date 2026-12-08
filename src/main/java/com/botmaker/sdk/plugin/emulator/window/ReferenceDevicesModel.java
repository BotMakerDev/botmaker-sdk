// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.window;

import com.botmaker.sdk.plugin.emulator.KeptRow;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.ReferenceBoot;
import com.botmaker.shared.emulator.reference.ReferenceBuild;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What the Reference devices tab shows, with no JavaFX (spec {@code 2026-12-06-reference-pc-settings-design.md}): one
 * card per version and renderer, and what a change of this PC's memory or cores rebuilds.
 */
final class ReferenceDevicesModel {

    private ReferenceDevicesModel() {}

    /**
     * One version drawn by one renderer, as this PC has it.
     *
     * @param version  the version, {@code android-34-v1}
     * @param recipe   its recipe drawn by the card's renderer
     * @param built    whether its snapshot is on this PC
     * @param games    its game layers, by snapshot name
     * @param running  how many copies run now
     * @param drift    how its {@code config.ini} differs from this PC's memory and cores: a rebuild owed
     * @param thisBot  whether the open bot plays on it
     * @param kept     its kept devices, those on this version (an older one stays on its own version's card)
     */
    record Card(ReferenceDevices version, ReferenceDevice recipe, boolean built, List<String> games, int running,
                List<String> drift, boolean thisBot, List<KeptRow> kept) {

        Card {
            games = List.copyOf(games);
            drift = List.copyOf(drift);
            kept = List.copyOf(kept);
        }

        /** Why New kept device makes none now; empty when it may. */
        Optional<String> keptRefusal() {
            if (!built) return Optional.of("Build it first: a kept device is a copy of the built device");
            if (running > 0) return Optional.of("Copies of it run: its disks must be at rest while it is copied");
            return Optional.empty();
        }

        /** {@code android-34 v1}, {@code android-34 v1 fast}. */
        String title() {
            return recipe.displayName();
        }

        /** {@code Exact (software)} or {@code Fast (graphics card)}. */
        String renderer() {
            return recipe.gpu() == Gpu.HOST ? "Fast, drawn by the graphics card" : "Exact, drawn in software";
        }

        /** Its game layers in a few words. */
        String layers() {
            return games.isEmpty() ? "No game layer" : EmulatorsModel.count(games.size(), "game layer") + ": "
                    + String.join(", ", games.stream().map(ReferenceDevicesModel::game).toList());
        }

        /** The owed rebuild, in words; empty when none is. */
        Optional<String> waiting() {
            if (drift.isEmpty()) return Optional.empty();
            String why = String.join("; ", drift);
            return Optional.of(running > 0
                    ? "A rebuild waits until no copy runs (" + why + "). Until then copies start on the old settings."
                    : "Rebuilds at its next start (" + why + ").");
        }
    }

    /** {@code game-com.example-42} as {@code com.example (42)}. */
    static String game(String snapshot) {
        String name = snapshot.startsWith("game-") ? snapshot.substring(5) : snapshot;
        int dash = name.lastIndexOf('-');
        return dash <= 0 ? name : name.substring(0, dash) + " (" + name.substring(dash + 1) + ")";
    }

    /**
     * Every version and renderer, read on this PC with {@code pc}; {@code botPlaysOn} is the open bot's device, drawn
     * by its renderer; {@code kept} the kept devices under the recipe they are on ({@link KeptRow#read}). It asks adb
     * and reads files, so never on the UI thread.
     */
    static List<Card> read(PcSettings pc, Optional<ReferenceDevice> botPlaysOn,
                           Map<ReferenceDevice, List<KeptRow>> kept) {
        List<Card> out = new ArrayList<>();
        for (ReferenceDevices version : ReferenceDevices.values()) {
            if (version == ReferenceDevices.UNKNOWN) continue;
            for (Gpu gpu : List.of(Gpu.SOFTWARE, Gpu.HOST)) {
                ReferenceDevice recipe = version.recipe().drawnBy(gpu);
                boolean built = ReferenceBuild.isBuilt(recipe);
                out.add(new Card(version, recipe, built, built ? Layers.games(recipe) : List.of(),
                        ReferenceBoot.running(recipe), ReferenceBoot.settingsDrift(recipe, pc),
                        botPlaysOn.map(recipe::equals).orElse(false), kept.getOrDefault(recipe, List.of())));
            }
        }
        return List.copyOf(out);
    }

    /**
     * What keeping {@code now} in place of {@code was} rebuilds: one phrase per built card, with its game layers; empty
     * when memory and cores stay, since scale and sound are read at each start.
     */
    static List<String> rebuilds(List<Card> cards, PcSettings was, PcSettings now) {
        List<String> out = new ArrayList<>();
        for (Card card : cards) {
            ReferenceDevice recipe = card.recipe();
            if (!card.built() || (was.ramMb(recipe) == now.ramMb(recipe) && was.cores(recipe) == now.cores(recipe))) {
                continue;
            }
            out.add(card.title() + (card.games().isEmpty() ? "" : " and its "
                    + EmulatorsModel.count(card.games().size(), "game layer")));
        }
        return List.copyOf(out);
    }
}
