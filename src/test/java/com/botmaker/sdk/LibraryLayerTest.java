// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What becomes the library names no plugin type (plan {@code 2026-12-19-sdk-split.md}, phase 2): a class under
 * {@code api} or {@code internal} names no type of the plugin contract but its palette annotations, and nothing of
 * {@code com.botmaker.sdk.plugin}. It reaches its host through {@code internal.host.RunHost}, which the plugin fills.
 *
 * <p>{@link #LEFT} lists the classes that still do, each with what takes it away; each phase of the plan shrinks it,
 * and phase 4 ends with it empty. A class that names none any more must leave the list too.
 */
class LibraryLayerTest {

    private static final Path ROOT = Path.of("src/main/java/com/botmaker/sdk");

    /** A contract type but a palette annotation, or a type of the SDK's plugin half. */
    private static final Pattern PLUGIN_TYPE =
            Pattern.compile("com\\.botmaker\\.plugin\\.(?!api\\.palette\\.)[a-z]|com\\.botmaker\\.sdk\\.plugin\\.[a-z]");

    private static final String RUN_ENTRY = "a run entry only the plugin's tools start, its arguments a tool's";
    private static final String TOOL_ARGS = "a tool's arguments (assist.Describe)";
    private static final String GLUE = "the plugin's glue: its marker, its managed values, their reading";

    /** Every class left is plugin-bound (phase 3's sort): phase 4 moves each to the plugin module, same name. */
    private static final Map<String, String> LEFT = Map.ofEntries(
            Map.entry("api/bot/ExploreEntry.java", RUN_ENTRY),
            Map.entry("api/bot/ExploreMap.java", RUN_ENTRY),
            Map.entry("api/bot/SdkValue.java", GLUE + "; its @Migrate.Dropped sits on the element"),
            Map.entry("api/bot/SetupWalk.java", RUN_ENTRY),
            Map.entry("api/bot/WalkToScreen.java", RUN_ENTRY),
            Map.entry("api/console/Ask.java", "deprecated for the contract's Ask, asks through its channel"),
            Map.entry("internal/bot/SdkValues.java", GLUE),
            Map.entry("internal/bot/SettingParams.java", GLUE),
            Map.entry("internal/config/GameAxis.java", "the contract's lock axis, used by the plugin's pools"),
            Map.entry("internal/config/HostAxis.java", "the contract's lock axis of a Claim.Axis"),
            Map.entry("internal/explore/DiscoverArgs.java", TOOL_ARGS),
            Map.entry("internal/explore/ExploreBudget.java", TOOL_ARGS),
            Map.entry("internal/plan/SdkRunValue.java", GLUE),
            Map.entry("internal/plan/SetupArgs.java", TOOL_ARGS),
            Map.entry("internal/screens/MapCheckBudget.java", TOOL_ARGS),
            Map.entry("internal/screens/WalkArgs.java", TOOL_ARGS));

    @Test
    void theLibraryNamesNoPluginTypeButTheListedLeftovers() throws IOException {
        Map<String, String> found = new TreeMap<>();
        try (Stream<Path> files = Stream.concat(Files.walk(ROOT.resolve("api")), Files.walk(ROOT.resolve("internal")))) {
            files.filter(f -> f.toString().endsWith(".java")).forEach(f -> {
                String path = ROOT.relativize(f).toString().replace('\\', '/');
                if (PLUGIN_TYPE.matcher(read(f)).find()) found.put(path, LEFT.getOrDefault(path, "NOT LISTED"));
            });
        }
        assertEquals(new TreeMap<>(LEFT), found,
                "a class bound for the library names a plugin type: reach it through internal.host.RunHost; a class"
                        + " that names none any more leaves LEFT");
    }

    @Test
    void theListedLeftoversAreFiles() {
        List<String> gone = LEFT.keySet().stream().filter(path -> !Files.isRegularFile(ROOT.resolve(path))).toList();
        assertEquals(List.of(), gone);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
