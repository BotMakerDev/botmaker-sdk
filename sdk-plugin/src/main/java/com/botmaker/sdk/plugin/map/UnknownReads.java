// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.internal.screens.PageUnknown;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.UnknownPages;
import com.botmaker.sdk.internal.trace.MissFrames;
import com.botmaker.sdk.internal.vision.Images;
import com.botmaker.sdk.plugin.assist.ScreenShots;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The bot's {@link UnknownScreen}s, read off its runs' folders. The poll asks every 1.5 s: the pages are opened again
 * only once a file came or went or a shot was rewritten. Any thread but the FX one, which it would hold.
 */
final class UnknownReads {

    /** How many of the newest runs are read. */
    static final int RUNS = 10;
    private static final String IGNORED = "unknown-ignored";

    private final Path bot;
    private final Path resources;
    /** Where the pages the user ignores are kept; null when the host keeps nothing. */
    private final Path ignored;
    /** What {@link #last} was read from. */
    private Object readOf;
    private List<UnknownScreen> last = List.of();
    /** Each shot made small, by its file, and when that file was written. */
    private final Map<Path, UnknownScreen.Mapped> small = new HashMap<>();

    UnknownReads(StudioServices services) {
        bot = services.projectDir();
        resources = services.resourcesDir();
        ignored = services.stateDir().map(dir -> dir.resolve(IGNORED)).orElse(null);
    }

    /** The screens the runs met that {@code map} lacks. */
    synchronized List<UnknownScreen> at(ScreenGraph map) {
        if (bot == null) return List.of();
        List<Path> pages = PageUnknown.recentFiles(bot, RUNS);
        if (pages.isEmpty()) return List.of();
        Map<String, Path> shots = shots(map);
        Map<String, Long> written = new TreeMap<>();
        shots.forEach((constant, file) -> written.put(constant, modified(file)));
        List<Object> now = List.of(pages, ignoredFiles(), written, map);
        if (now.equals(readOf)) return last;
        List<PageUnknown.Saved> met = PageUnknown.recent(bot, RUNS);
        long first = met.stream().mapToLong(saved -> saved.page().atMillis()).min().orElse(Long.MAX_VALUE);
        List<UnknownScreen.Mapped> mapped = new ArrayList<>();
        shots.forEach((constant, file) -> {
            // Older than every page: it cannot have been put on the map since.
            if (written.get(constant) > first) mapped(constant, file, written.get(constant)).ifPresent(mapped::add);
        });
        last = UnknownScreen.at(met, ignored == null ? List.of() : PageUnknown.readFrom(ignored), mapped, map);
        readOf = now;
        return last;
    }

    /** Whether {@link #ignore} has a place to keep what is ignored. */
    boolean canIgnore() {
        return ignored != null;
    }

    /**
     * Keeps {@code screen} off the map until it looks different. Its page is copied out of its run's folder, which goes
     * with the run.
     */
    synchronized void ignore(UnknownScreen screen) {
        Path page = bot.resolve(MissFrames.FOLDER).resolve(screen.run()).resolve(screen.file());
        // The run first: two runs name their pages alike.
        Path kept = ignored.resolve(screen.file().replaceFirst("(\\d+\\.json)$", screen.run() + "-$1"));
        try {
            Files.createDirectories(ignored);
            if (!Files.exists(kept)) Files.copy(page, kept);
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    private List<Path> ignoredFiles() {
        if (ignored == null || !Files.isDirectory(ignored)) return List.of();
        try (Stream<Path> files = Files.list(ignored)) {
            return files.sorted().toList();
        } catch (IOException unread) {
            return List.of();
        }
    }

    private Map<String, Path> shots(ScreenGraph map) {
        Map<String, Path> shots = new TreeMap<>();
        if (resources == null) return shots;
        map.screens().forEach((constant, screen) ->
                ScreenShots.file(resources, screen).ifPresent(file -> shots.put(constant, file)));
        return shots;
    }

    private Optional<UnknownScreen.Mapped> mapped(String constant, Path file, long written) {
        UnknownScreen.Mapped kept = small.get(file);
        if (kept != null && kept.written() == written && kept.constant().equals(constant)) return Optional.of(kept);
        try {
            BufferedImage shot = ImageIO.read(file.toFile());
            if (shot == null) return Optional.empty();
            UnknownScreen.Mapped made = new UnknownScreen.Mapped(constant,
                    Images.shrunk(shot, UnknownPages.SHOT_WIDTH), written);
            small.put(file, made);
            return Optional.of(made);
        } catch (IOException halfWritten) {
            return Optional.empty();    // its time moves once it is whole, and it is read again
        }
    }

    private static long modified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException gone) {
            return 0;
        }
    }
}
