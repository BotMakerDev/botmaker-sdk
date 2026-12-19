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
 * The library names no plugin type (plan {@code 2026-12-19-sdk-split.md}): a class of this module names no type of
 * the plugin contract but its palette annotations, and nothing of {@code com.botmaker.sdk.plugin}. It reaches its
 * host through {@code internal.host.RunHost}, which the plugin fills. Maven already refuses a plugin type this module
 * does not depend on; this also holds the contract, which it has at {@code provided} for the annotations.
 */
class LibraryLayerTest {

    private static final Path ROOT = Path.of("src/main/java/com/botmaker/sdk");

    /** A contract type but a palette annotation, or a type of the SDK's plugin half. */
    private static final Pattern PLUGIN_TYPE =
            Pattern.compile("com\\.botmaker\\.plugin\\.(?!api\\.palette\\.)[a-z]|com\\.botmaker\\.sdk\\.plugin\\.[a-z]");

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
                        + " sdk-plugin under the same name");
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
