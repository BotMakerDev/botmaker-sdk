// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * The pictures of each screen of the bot's map, read off its {@code Screens} class rather than stored (the user's
 * call, 2026-10-14): a screen's group is the pictures its setup and its fields name, as written ({@link MapShape}). It
 * is nobody's to edit here; a picture used on two screens is under both, and a renamed picture follows its constant.
 */
final class ScreenGroups {

    private ScreenGroups() {}

    /** Each screen's group of {@code files}, keyed by {@link TemplateGalleryModel#screenKey}. On the FX thread. */
    static Map<String, List<Path>> of(StudioServices services, List<Path> files) {
        // A map that will not read costs its groups, never the pictures window.
        return groups(ScreenMapRead.shape(services), files);
    }

    /**
     * {@code map}'s screens, each to the {@code files} it names, in the map's order; a screen naming none of them
     * is still a group, the way a declared tag with nothing in it is a row.
     */
    static Map<String, List<Path>> groups(MapShape map, List<Path> files) {
        Map<String, Path> byName = new LinkedHashMap<>();
        for (Path file : files) byName.putIfAbsent(TemplateLibrary.baseName(file), file);
        Map<String, List<Path>> groups = new LinkedHashMap<>();
        for (ScreenShape screen : map.screens().values()) {
            List<Path> named = screen.pictures().stream().map(byName::get).filter(Objects::nonNull).toList();
            groups.merge(TemplateGalleryModel.screenKey(screen.shown()), named,
                    (a, b) -> Stream.concat(a.stream(), b.stream()).distinct().toList());
        }
        return groups;
    }
}
