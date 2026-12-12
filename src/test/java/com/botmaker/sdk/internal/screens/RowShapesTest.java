// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.java.grammar.chains.StandIns;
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

    /** An accessor known only as written, as the plugin reads the bot's map: the reader's stand-in. */
    @SuppressWarnings("unchecked")
    private static ShapeField.Accessor<Object, Object> written(String source) {
        return (ShapeField.Accessor<Object, Object>) StandIns.of(ShapeField.Accessor.class, source);
    }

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

        assertEquals(new RecentApp("Brave", ""), RowShapes.builder(rows).apply(read("Brave", Optional.empty())));
    }

    @Test
    void aRowOfNamedAccessorsIsANamedRowInTheFieldsOrder() {
        Readout rows = Readout.element(Element.byId("row")).fields(
                ShapeField.of(written("Shapes.RecentApp::name"), Readout.element(Element.byId("title"))),
                ShapeField.of(written("Shapes.RecentApp::lastOpened"), Readout.element(Element.byId("summary"))));

        Object row = RowShapes.builder(rows).apply(read("Brave", Optional.of(" 3 min. ago ")));

        assertEquals("RecentApp[name=Brave, lastOpened=3 min. ago]", row.toString());
        assertEquals("Brave", RowShapes.valueOf(row, RowShapes.componentOf(written("Shapes.RecentApp::name"))));
    }

    @Test
    void namedAccessorsOfTwoShapesAreRefused() {
        Readout rows = Readout.element(Element.byId("row")).fields(
                ShapeField.of(written("Shapes.RecentApp::name"), Readout.element(Element.byId("title"))),
                ShapeField.of(written("Shapes.Friend::name"), Readout.element(Element.byId("summary"))));

        assertThrows(IllegalArgumentException.class, () -> RowShapes.builder(rows));
    }
}
