// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The library is plain (plans {@code 2026-12-19-sdk-split.md}, {@code 2026-12-19-plugin-engine.md} phase 4): a class
 * of this module names no type of the plugin contract and nothing of {@code com.botmaker.sdk.plugin}; its palette is
 * the plugin's {@code SdkPalette}. It reaches its host through {@code internal.host.RunHost}, which the plugin fills.
 * The module does not depend on the contract, so Maven refuses one already; this says where it goes instead.
 */
class LibraryLayerTest {

    private static final Path ROOT = Path.of("src/main/java/com/botmaker/sdk");

    /** A type of the plugin contract, or of the SDK's plugin half. */
    private static final Pattern PLUGIN_TYPE =
            Pattern.compile("com\\.botmaker\\.plugin\\.[a-z]|com\\.botmaker\\.sdk\\.plugin\\.[a-z]");

    @Test
    void theLibraryNamesNoPluginType() throws IOException {
        List<String> found;
        try (Stream<Path> files = Files.walk(ROOT)) {
            found = files.filter(f -> f.toString().endsWith(".java"))
                    .filter(f -> PLUGIN_TYPE.matcher(read(f)).find())
                    .map(f -> ROOT.relativize(f).toString().replace('\\', '/'))
                    .sorted()
                    .toList();
        }
        assertEquals(List.of(), found,
                "a library class names a plugin type: reach it through internal.host.RunHost, or move the class to"
                        + " sdk-plugin, in a package of its own");
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
