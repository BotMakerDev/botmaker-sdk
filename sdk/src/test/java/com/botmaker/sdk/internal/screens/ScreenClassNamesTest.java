// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Screen;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenClassNamesTest {

    @Test
    void aScreenNeverTakesTheNameOfTheClassItExtends() {
        assertTrue(ScreenClassNames.clashes("Screen"));
        assertEquals("Page", ScreenClassNames.className("Screen"));
        // The constant a screen called "Screen" gets is the one its class, Page, is written from.
        assertEquals("PAGE", ScreenClassNames.constant("SCREEN"));
    }

    @Test
    void aNameTheScreensFileImportsOrJavaLangHoldsKeepsAScreenSuffix() {
        assertEquals("MarkScreen", ScreenClassNames.className("Mark"));
        assertEquals("ObjectScreen", ScreenClassNames.className("Object"));
        assertEquals("MARK_SCREEN", ScreenClassNames.constant("MARK"));
        assertEquals("SDK_VALUE_SCREEN", ScreenClassNames.constant("SDK_VALUE"));
    }

    /** What a screen's fields and setup are written with: each type of the map's own packages, and each their calls take. */
    @Test
    void everyTypeAScreenIsWrittenWithKeepsASuffix() throws Exception {
        Set<String> written = new TreeSet<>();
        for (Class<?> pack : List.of(Screen.class, Need.class)) {
            Path folder = Path.of(pack.getResource(pack.getSimpleName() + ".class").toURI()).getParent();
            try (Stream<Path> files = Files.list(folder)) {
                for (String file : files.map(f -> f.getFileName().toString()).filter(f -> f.matches("\\w+\\.class"))
                        .toList()) {
                    Class<?> type = Class.forName(pack.getPackageName() + "." + file.replace(".class", ""));
                    if (!Modifier.isPublic(type.getModifiers())) continue;
                    written.add(type.getSimpleName());
                    for (Method call : type.getMethods()) {
                        if (call.getDeclaringClass() == Object.class) continue;
                        Stream.of(call.getParameterTypes()).filter(t -> !t.isPrimitive() && !t.isArray())
                                .filter(t -> t.getEnclosingClass() == null).map(Class::getSimpleName)
                                .forEach(written::add);
                    }
                }
            }
        }

        assertTrue(written.containsAll(Set.of("State", "Area", "Duration")), written.toString());
        assertEquals(List.of(), written.stream().filter(name -> !ScreenClassNames.clashes(name)).toList());
    }

    @Test
    void aFreeNameIsLeftAlone() {
        assertFalse(ScreenClassNames.clashes("Settings"));
        assertEquals("Settings", ScreenClassNames.className("Settings"));
        assertEquals("GUILD_HALL", ScreenClassNames.constant("GUILD_HALL"));
        // A numbered twin keeps its number: SCREEN_2 is the class Screen2, which clashes with nothing.
        assertEquals("SCREEN_2", ScreenClassNames.constant("SCREEN_2"));
    }
}
