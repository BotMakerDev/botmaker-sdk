// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ShapeField;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A row built into its record, or, where only the accessors' names are known (the plugin's), into a named row. */
class RowShapesTest {

    record RecentApp(String name, String lastOpened) {}

    private static final ShapeField.Accessor<Object, Object> NAME = row -> "";
    private static final ShapeField.Accessor<Object, Object> LAST_OPENED = row -> "";

    /** A readout of two fields whose accessors only the tool can name, as it reads them off the bot's Java. */
    private static final Readout WRITTEN = Readout.element(Element.byId("row")).fields(
            ShapeField.of(NAME, Readout.element(Element.byId("title"))),
            ShapeField.of(LAST_OPENED, Readout.element(Element.byId("summary"))));

    private static Map<String, Object> read(String name, Optional<String> lastOpened) {
        Map<String, Object> read = new LinkedHashMap<>();
        read.put("name", Optional.of(name));
        read.put("lastOpened", lastOpened);
        return read;
    }

    @Test
    void aRowOfTheBotsRecordIsBuiltIntoIt() {
        Readout rows = Readout.element(Element.byId("row")).fields(
                ShapeField.of(RecentApp::name, Readout.element(Element.byId("title"))),
                ShapeField.of(RecentApp::lastOpened, Readout.element(Element.byId("summary"))));

        assertEquals(new RecentApp("Brave", ""),
                RowShapes.builder(rows, RowShapes::componentOf).apply(read("Brave", Optional.empty())));
    }

    @Test
    void aRowOfNamedAccessorsIsANamedRowInTheFieldsOrder() {
        RowShapes.Component name = RowShapes.named("Shapes.RecentApp::name");
        RowShapes.Component lastOpened = RowShapes.named("Shapes.RecentApp::lastOpened");

        Object row = RowShapes.builder(WRITTEN, accessor -> accessor == NAME ? name : lastOpened)
                .apply(read("Brave", Optional.of(" 3 min. ago ")));

        assertEquals("RecentApp[name=Brave, lastOpened=3 min. ago]", row.toString());
        assertEquals("Brave", RowShapes.valueOf(row, name));
    }

    @Test
    void namedAccessorsOfTwoShapesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> RowShapes.builder(WRITTEN, accessor ->
                RowShapes.named(accessor == NAME ? "Shapes.RecentApp::name" : "Shapes.Friend::name")));
    }

    @Test
    void aNameThatIsNoAccessorIsRefused() {
        for (String source : new String[] {null, "", "name", "::name", "Shapes.RecentApp::"}) {
            assertThrows(IllegalArgumentException.class, () -> RowShapes.named(source), source);
        }
    }
}
