// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.catalog.MemberId;
import com.botmaker.plugin.api.palette.PaletteSteps;
import com.botmaker.sdk.api.input.Keyboard;
import com.botmaker.sdk.api.screens.Navigate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the palette's steps say beyond what the catalog checks. */
class SdkPaletteTest {

    /** Read by reflection, so an overload added later is traced by nobody's oversight. */
    @Test
    @DisplayName("no call that types a text is traced")
    void typedTextIsNotTraced() {
        PaletteSteps palette = new SdkPalette().palette();
        List<Method> types = Stream.of(Keyboard.class, Navigate.class)
                .flatMap(owner -> Stream.of(owner.getMethods()))
                .filter(method -> method.getName().equals("type"))
                .toList();
        assertEquals(3, types.size(), () -> "the methods named type: " + types);
        for (Method type : types) assertTrue(palette.untraced(MemberId.of(type)), () -> type + " is traced");
    }
}
