// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.source.PluginValues.Component;
import com.botmaker.plugin.api.source.PluginValues.RecordOf;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import com.botmaker.sdk.plugin.assist.ShapeSaves.Parsed;
import com.botmaker.sdk.plugin.assist.ShapeSaves.Planned;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A list of the user's saved as a shape: its rows and fields found by the app's own ids or roles, never by the words
 * the sample row shows; a record declared or reused; the readout said back as JSON.
 */
class ShapeSavesTest {

    /** Two recent apps, the first with two badges in a row of their own. */
    static final UiTree BADGES = UiTree.parse("""
            <hierarchy rotation="0">
              <node class="android.widget.FrameLayout" bounds="[0,0][100,400]">
                <node class="android.widget.LinearLayout" clickable="true" bounds="[0,0][100,200]">
                  <node resource-id="android:id/title" text="Brave" bounds="[0,0][100,50]" />
                  <node class="android.widget.LinearLayout" bounds="[0,50][100,100]">
                    <node resource-id="app:id/badge" package="app" text="Pinned" bounds="[50,50][100,100]" />
                    <node resource-id="app:id/badge" package="app" text="New" bounds="[0,50][50,100]" />
                  </node>
                </node>
                <node class="android.widget.LinearLayout" clickable="true" bounds="[0,200][100,400]">
                  <node resource-id="android:id/title" text="Chrome" bounds="[0,200][100,250]" />
                </node>
              </node>
            </hierarchy>
            """);

    /** Two rows told apart by their words alone. */
    private static final UiTree WORDS_ONLY = UiTree.parse("""
            <hierarchy rotation="0">
              <node class="android.widget.FrameLayout" bounds="[0,0][100,200]">
                <node class="android.widget.TextView" clickable="true" text="Brave" bounds="[0,0][100,100]" />
                <node class="android.widget.TextView" clickable="true" text="Chrome" bounds="[0,100][100,200]" />
              </node>
            </hierarchy>
            """);

    /** {@link ShapeSaves#plan}, each accessor as a host finds it in a bot that declares the record. */
    private static Planned plan(UiTree tree, UiNode row, ShapeSaves.Spec spec, Map<String, Element> elements,
                                List<RecordOf> records) {
        return ShapeSaves.plan(tree, row, spec, elements, records,
                (shape, component) -> ScreenTypes.component("Shapes." + shape + "::" + component.name()));
    }

    private static UiNode rowOf(UiTree tree, String said) {
        UiNode shown = tree.all().stream().filter(n -> n.text().equals(said)).findFirst().orElseThrow();
        UiNode parent = tree.parentOf(shown);
        return parent != null && parent.has(Trait.CLICKABLE) ? parent : shown;
    }

    private static ShapeSaves.Spec spec(String json) {
        Parsed parsed = ShapeSaves.parse(json);
        assertNull(parsed.refusal(), parsed.refusal());
        return parsed.spec();
    }

    /** Settings' Apps: a recent app and See all share the icon frame; only the app has a summary. */
    private static final UiTree SEE_ALL = UiTree.parse("""
            <hierarchy rotation="0">
              <node class="android.widget.FrameLayout" bounds="[0,0][100,200]">
                <node class="android.widget.LinearLayout" clickable="true" bounds="[0,0][100,100]">
                  <node resource-id="android:id/icon_frame" bounds="[0,0][20,100]" />
                  <node resource-id="android:id/title" text="Brave" bounds="[20,0][100,50]" />
                  <node resource-id="android:id/summary" text="3 min. ago" bounds="[20,50][100,100]" />
                </node>
                <node class="android.widget.LinearLayout" clickable="true" bounds="[0,100][100,200]">
                  <node resource-id="android:id/icon_frame" bounds="[0,100][20,200]" />
                  <node resource-id="android:id/title" text="See all 29 apps" bounds="[20,100][100,200]" />
                </node>
              </node>
            </hierarchy>
            """);

    @Test
    void aRowsClueHoldsAPartSomeOfItsCopiesLack() {
        Planned planned = plan(SEE_ALL, rowOf(SEE_ALL, "Brave"),
                spec("{\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Brave\", \"lastOpened\": \"3 min. ago\"}}"),
                Map.of(), List.of());

        assertNull(planned.refusal(), planned.refusal());
        assertEquals(Element.byId("icon_frame").having(Element.byId("summary")),
                planned.constants().getLast().element(), "declared after the part it holds: " + planned.constants());
    }

    @Test
    void aFlatShapeIsDeclaredAndFoundByItsIdNeverItsWords() {
        Planned planned = plan(BADGES, rowOf(BADGES, "Brave"),
                spec("{\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Brave\"}}"), Map.of(), List.of());

        assertNull(planned.refusal(), planned.refusal());
        assertEquals(List.of(RecordOf.of("RecentApp", List.of(Component.of("name", String.class)))),
                planned.records());
        assertEquals(1, planned.constants().size(), "the row and its name share one clue: " + planned.constants());
        assertEquals(Element.byId("title"), planned.constants().getFirst().element());
        String json = ShapeSaves.json(planned.readout());
        assertTrue(json.contains("\"shape\":\"RecentApp\""), json);
        assertTrue(json.contains("\"name\":"), json);
        assertFalse(json.contains("Brave"), "the user's words are no clue: " + json);
    }

    @Test
    void aShapeInsideARowIsDeclaredBeforeTheOneHoldingIt() {
        Planned planned = plan(BADGES, rowOf(BADGES, "Brave"), spec("""
                {"shape": "Tagged", "fields": {"name": "Brave",
                  "badges": {"each": "New", "shape": "Badge", "fields": {"label": "New"}}}}"""), Map.of(), List.of());

        assertNull(planned.refusal(), planned.refusal());
        assertEquals(List.of(RecordOf.of("Badge", List.of(Component.of("label", String.class))),
                RecordOf.of("Tagged", List.of(Component.of("name", String.class),
                        Component.ofRecord("badges", "Badge").listed()))), planned.records());
        String json = ShapeSaves.json(planned.readout());
        assertTrue(json.contains("\"badges\":{\"shape\":\"Badge\""), json);
        assertFalse(json.contains("New") || json.contains("Pinned"), json);
    }

    @Test
    void anInnerRowsOtherFieldsAreFoundBesideTheOneItWasFoundBy() {
        UiTree tree = UiTree.parse("""
                <hierarchy rotation="0">
                  <node class="android.widget.FrameLayout" bounds="[0,0][100,400]">
                    <node class="android.widget.LinearLayout" clickable="true" bounds="[0,0][100,200]">
                      <node resource-id="android:id/title" text="Brave" bounds="[0,0][100,50]" />
                      <node class="android.widget.LinearLayout" bounds="[0,50][100,150]">
                        <node class="android.widget.LinearLayout" bounds="[0,50][50,150]">
                          <node resource-id="app:id/label" package="app" text="New" bounds="[0,50][50,100]" />
                          <node resource-id="app:id/count" package="app" text="3" bounds="[0,100][50,150]" />
                        </node>
                        <node class="android.widget.LinearLayout" bounds="[50,50][100,150]">
                          <node resource-id="app:id/label" package="app" text="Hot" bounds="[50,50][100,100]" />
                          <node resource-id="app:id/count" package="app" text="9" bounds="[50,100][100,150]" />
                        </node>
                      </node>
                    </node>
                    <node class="android.widget.LinearLayout" clickable="true" bounds="[0,200][100,400]">
                      <node resource-id="android:id/title" text="Chrome" bounds="[0,200][100,250]" />
                    </node>
                  </node>
                </hierarchy>
                """);
        Planned planned = plan(tree, rowOf(tree, "Brave"), spec("""
                {"shape": "Tagged", "fields": {"name": "Brave", "badges": {"each": "New", "shape": "Badge",
                  "fields": {"label": "New", "count": "3"}}}}"""), Map.of(), List.of());

        assertNull(planned.refusal(), planned.refusal());
        assertEquals(RecordOf.of("Badge", List.of(Component.of("label", String.class),
                Component.of("count", String.class))), planned.records().getFirst());
    }

    @Test
    void aRowsClueFindsItsCopiesBeforeAClueOnlyItHolds() {
        UiTree tree = UiTree.parse("""
                <hierarchy rotation="0">
                  <node class="android.widget.FrameLayout" bounds="[0,0][100,200]">
                    <node resource-id="app:id/row_0" package="app" class="android.widget.LinearLayout"
                          clickable="true" bounds="[0,0][100,100]">
                      <node resource-id="android:id/title" text="Brave" bounds="[0,0][100,50]" />
                    </node>
                    <node resource-id="app:id/row_1" package="app" class="android.widget.LinearLayout"
                          clickable="true" bounds="[0,100][100,200]">
                      <node resource-id="android:id/title" text="Chrome" bounds="[0,100][100,150]" />
                    </node>
                  </node>
                </hierarchy>
                """);
        Planned planned = plan(tree, rowOf(tree, "Brave"),
                spec("{\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Brave\"}}"), Map.of(), List.of());

        assertNull(planned.refusal(), planned.refusal());
        assertEquals(Element.byId("title"), planned.readout().element(), "row_0 finds one row only");
        assertEquals("RecentApp", ShapeSaves.shapeOf(planned.readout()));
    }

    @Test
    void aRecordHoldingTheComponentsIsReusedAndTheBotsConstantKept() {
        RecordOf held = RecordOf.of("RecentApp", List.of(Component.of("name", String.class),
                Component.of("opened", String.class)));
        Planned planned = plan(BADGES, rowOf(BADGES, "Brave"),
                spec("{\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Brave\"}}"),
                Map.of("TITLE", Element.byId("title")), List.of(held));

        assertNull(planned.refusal(), planned.refusal());
        assertEquals(List.of(), planned.records());
        assertEquals(List.of("RecentApp"), planned.reused());
        assertEquals(List.of(), planned.constants(), "the bot's TITLE has the same clue");
    }

    @Test
    void aRecordOfOtherComponentsIsRefused() {
        Planned planned = plan(BADGES, rowOf(BADGES, "Brave"),
                spec("{\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Brave\"}}"), Map.of(),
                List.of(RecordOf.of("RecentApp", List.of(Component.of("title", String.class)))));

        assertNotNull(planned.refusal());
        assertTrue(planned.refusal().contains("Shapes.RecentApp holds title"), planned.refusal());
        assertTrue(planned.refusal().endsWith("Nothing was saved."), planned.refusal());
    }

    @Test
    void rowsToldApartByWordsAloneAreRefused() {
        Planned planned = plan(WORDS_ONLY, rowOf(WORDS_ONLY, "Brave"),
                spec("{\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Brave\"}}"), Map.of(), List.of());

        assertNotNull(planned.refusal());
        assertTrue(planned.refusal().contains("they are the user's"), planned.refusal());
    }

    @Test
    void wordsTheRowDoesNotShowAreRefused() {
        Planned planned = plan(BADGES, rowOf(BADGES, "Brave"),
                spec("{\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Firefox\"}}"), Map.of(), List.of());

        assertTrue(planned.refusal().contains("nothing in the row picked shows \"Firefox\""), planned.refusal());
    }

    @Test
    void aShapeThatIsNoneIsRefusedWithItsForm() {
        for (String bad : List.of("not json", "[]", "{\"shape\": \"recent\", \"fields\": {\"name\": \"x\"}}",
                "{\"shape\": \"RecentApp\"}", "{\"shape\": \"RecentApp\", \"fields\": {\"Name\": \"x\"}}",
                "{\"shape\": \"RecentApp\", \"fields\": {\"name\": 3}}",
                "{\"shape\": \"A\", \"fields\": {\"b\": {\"shape\": \"B\", \"fields\": {\"c\": \"x\"}}}}")) {
            Parsed parsed = ShapeSaves.parse(bad);
            assertNull(parsed.spec(), bad);
            assertTrue(parsed.refusal().endsWith(ShapeSaves.FORM), bad + ": " + parsed.refusal());
        }
    }

    /** A Settings screen reading {@link #BADGES}' rows as recent apps by their names. */
    static MapScreen readingRecentApps() {
        Planned planned = plan(BADGES, rowOf(BADGES, "Brave"),
                spec("{\"shape\": \"RecentApp\", \"fields\": {\"name\": \"Brave\"}}"), Map.of(), List.of());
        return MapScreen.of(Setup.named("Settings")).withReadout("recentAppRows", planned.readout());
    }

    @Test
    void theWordsAShapeReadsAreTheUsersAndClashWithAClue() {
        MapScreen screen = readingRecentApps();

        Set<String> data = ShapeSaves.dataWords(screen, BADGES);
        assertEquals(Set.of("brave", "chrome"), data);
        assertEquals(Optional.of("Chrome"), ShapeSaves.clash(Element.byText(Words.of("Chrome")), data));
        assertEquals(Optional.of("brave"), ShapeSaves.clash(Element.byId("open")
                .below(Element.byText(Words.of("brave"))), data), "an anchor's words count too");
        assertEquals(Optional.empty(), ShapeSaves.clash(Element.byText(Words.of("Recent apps")), data));
        assertEquals(Set.of(), ShapeSaves.dataWords(MapScreen.of(Setup.named("Settings")), BADGES));
    }
}
