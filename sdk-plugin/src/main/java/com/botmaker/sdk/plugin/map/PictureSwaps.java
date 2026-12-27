// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.pictures.TemplateUses;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * The images a picture had before it was cut again. The bot's history holds where a picture was cut, not its file: when
 * ↶ or ↷ moves the cut back or forth, the image cut there is put back in the file. Known while the window lives, and
 * only as long as nothing else writes the file. On the FX thread.
 */
final class PictureSwaps {

    /** A picture as it was cut once: where, and its file. */
    private record Version(FrameCut cut, byte[] image) {
        boolean same(Version other) {
            return cut.equals(other.cut) && Arrays.equals(image, other.image);
        }
    }

    /** A picture's versions, oldest first, and the one its file holds. */
    private static final class Known {
        private final List<Version> versions = new ArrayList<>();
        private int at;

        private Known(Version first) {
            versions.add(first);
        }

        private Version now() {
            return versions.get(at);
        }

        /** The version cut at {@code cut} fewest steps away, an earlier one before a later one; -1 for none. */
        private int nearest(FrameCut cut) {
            return IntStream.range(0, versions.size()).filter(i -> versions.get(i).cut().equals(cut)).boxed()
                    .min((a, b) -> Integer.compare(Math.abs(a - at), Math.abs(b - at))).orElse(-1);
        }
    }

    private final Function<String, Path> files;
    private final Function<String, FrameCut> cuts;
    private final Map<String, Known> known = new HashMap<>();

    /**
     * @param files the file of a picture
     * @param cuts  where the bot's Java says a picture was cut; null when it does not name it
     */
    PictureSwaps(Function<String, Path> files, Function<String, FrameCut> cuts) {
        this.files = files;
        this.cuts = cuts;
    }

    static PictureSwaps of(StudioServices services) {
        return new PictureSwaps(name -> TemplateLibrary.fileForName(services.resourcesDir(), name),
                name -> services.pluginValues() == null ? null
                        : TemplateUses.cut(services.pluginValues(), name).orElse(null));
    }

    /** {@code name} is about to be cut again. */
    void before(String name) {
        Version now = read(name);
        if (now == null) {
            known.remove(name);
            return;
        }
        Known had = known.get(name);
        if (had == null || !had.now().same(now)) known.put(name, new Known(now));
    }

    /** {@code name} was cut again, or its cut refused. False when its Java did not change: ↶ has no step to take back. */
    boolean after(String name) {
        Known had = known.get(name);
        Version now = had == null ? null : read(name);
        if (now == null || had.now().same(now)) return true;
        had.versions.subList(had.at + 1, had.versions.size()).clear();
        if (had.now().cut().equals(now.cut())) {
            had.versions.set(had.at, now);
            return false;
        }
        had.versions.add(now);
        had.at++;
        return true;
    }

    /** Puts back the image of each picture whose cut moved to one known, a failure said; whether a file was written. */
    boolean follow(Consumer<String> failed) {
        boolean wrote = false;
        for (Map.Entry<String, Known> one : known.entrySet()) {
            Known had = one.getValue();
            FrameCut cut = cuts.apply(one.getKey());
            if (cut == null || cut.equals(had.now().cut())) continue;
            int to = had.nearest(cut);
            if (to < 0) continue;
            Path file = files.apply(one.getKey());
            try {
                // Written by something else since: not this one's to change.
                if (!Arrays.equals(Files.readAllBytes(file), had.now().image())) continue;
                Files.write(file, had.versions.get(to).image());
                had.at = to;
                wrote = true;
            } catch (IOException e) {
                // Said once: the next step of the history would fail alike.
                known.remove(one.getKey());
                failed.accept("The image of " + one.getKey() + " could not be put back: " + e.getMessage());
                break;
            }
        }
        return wrote;
    }

    /** {@code name} as its file and the bot's Java have it; null when either does not. */
    private Version read(String name) {
        FrameCut cut = cuts.apply(name);
        if (cut == null) return null;
        try {
            return new Version(cut, Files.readAllBytes(files.apply(name)));
        } catch (IOException unreadable) {
            return null;
        }
    }
}
