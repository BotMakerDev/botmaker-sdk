// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A section's rows, found by where they sit and what their row holds, never by their words: Android Settings' Apps
 * page, whose <i>Recently opened apps</i> are the user's own (2026-11-27). Its rows are flat siblings of one list.
 */
class ElementSectionsTest {

    /** The Apps page's tree, which {@code ReachElementTest} reads parts in. */
    static final String APPS = """
            <hierarchy rotation="0">
              <node text="" resource-id="com.android.settings:id/recycler_view" class="androidx.recyclerview.widget.RecyclerView" package="com.android.settings" content-desc="" clickable="false" bounds="[0,470][1080,1719]">
                <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="false" bounds="[0,512][1080,605]">
                  <node text="Recently opened apps" resource-id="android:id/title" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[63,533][1038,584]" />
                </node>
                <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="true" bounds="[0,605][1080,811]">
                  <node text="" resource-id="android:id/icon" class="android.widget.ImageView" package="com.android.settings" content-desc="" clickable="false" bounds="[63,666][147,750]" />
                  <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="false" bounds="[189,605][1038,811]">
                    <node text="Sword x Staff" resource-id="android:id/title" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[189,647][503,718]" />
                    <node text="23 hr. ago" resource-id="android:id/summary" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[189,718][1038,769]" />
                  </node>
                </node>
                <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="true" bounds="[0,811][1080,1017]">
                  <node text="" resource-id="android:id/icon" class="android.widget.ImageView" package="com.android.settings" content-desc="" clickable="false" bounds="[63,872][147,956]" />
                  <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="false" bounds="[189,811][1038,1017]">
                    <node text="Brave" resource-id="android:id/title" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[189,853][400,924]" />
                    <node text="2 days ago" resource-id="android:id/summary" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[189,924][1038,975]" />
                  </node>
                </node>
                <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="true" bounds="[0,1017][1080,1172]">
                  <node text="" resource-id="android:id/icon" class="android.widget.ImageView" package="com.android.settings" content-desc="" clickable="false" bounds="[63,1052][126,1115]" />
                  <node text="" resource-id="" class="android.widget.RelativeLayout" package="com.android.settings" content-desc="" clickable="false" bounds="[189,1017][1038,1172]">
                    <node text="See all 29 apps" resource-id="android:id/title" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[189,1059][546,1130]" />
                  </node>
                </node>
                <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="false" bounds="[0,1214][1080,1307]">
                  <node text="General" resource-id="android:id/title" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[63,1235][1038,1286]" />
                </node>
                <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="true" bounds="[0,1307][1080,1513]">
                  <node text="" resource-id="" class="android.widget.RelativeLayout" package="com.android.settings" content-desc="" clickable="false" bounds="[63,1307][1038,1513]">
                    <node text="Default apps" resource-id="android:id/title" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[63,1349][361,1420]" />
                    <node text="Chrome" resource-id="android:id/summary" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[63,1420][256,1471]" />
                  </node>
                </node>
              </node>
            </hierarchy>
            """;

    private static final Element RECENT = Element.byText(Words.of("Recently opened apps"));
    private static final Element GENERAL = Element.byText(Words.of("General"));
    private static final Element TITLE = Element.byId("title");
    private static final Element SUMMARY = Element.byId("summary");

    private static List<String> texts(Element element) {
        return ElementMatch.matches(element, UiTree.parse(APPS)).stream().map(UiNode::text).toList();
    }

    @Test
    void afterAndBeforeFindEveryRowOfASection() {
        assertEquals(List.of("Sword x Staff", "Brave", "See all 29 apps"), texts(TITLE.after(RECENT).before(GENERAL)));
        assertEquals(List.of("Sword x Staff"), texts(TITLE.below(RECENT)), "below is the nearest one only");
    }

    @Test
    void aSectionWithNoNextHeadingRunsToTheEnd() {
        assertEquals(List.of("General", "Default apps"), texts(TITLE.after(Element.byText(Words.of("See all 29 apps")))));
        assertEquals(6, texts(TITLE.before(Element.byText(Words.of("Nowhere")))).size(),
                "a next heading not on screen ends nothing");
    }

    @Test
    void aSectionWhoseHeadingIsNotOnScreenHasNoRows() {
        assertEquals(List.of(), texts(TITLE.after(Element.byText(Words.of("Nowhere")))));
    }

    @Test
    void havingKeepsTheRowsThatHoldThePart() {
        assertEquals(List.of("Sword x Staff", "Brave"), texts(TITLE.after(RECENT).before(GENERAL).having(SUMMARY)),
                "See all has no summary");
        assertEquals(List.of(), texts(Element.byText(Words.of("See all 29 apps")).having(SUMMARY)));
    }

    @Test
    void aRowIsTheNearestHolderOfNoOtherHit() {
        // Every title's list holds every summary: only a title's own row may count.
        assertEquals(List.of("Sword x Staff", "Brave", "Default apps"), texts(TITLE.having(SUMMARY)));
    }

    /** A lone copy with no tappable holder: its row is never the whole screen, which holds every part. */
    @Test
    void aLoneCopysRowIsNotTheScreen() {
        String lone = """
                <hierarchy rotation="0">
                  <node class="android.widget.FrameLayout" bounds="[0,0][100,300]">
                    <node class="android.widget.LinearLayout" bounds="[0,0][100,100]">
                      <node resource-id="android:id/title" text="See all" bounds="[0,0][100,50]" />
                    </node>
                    <node class="android.widget.LinearLayout" bounds="[0,100][100,200]">
                      <node resource-id="android:id/summary" text="Chrome" bounds="[0,100][100,150]" />
                    </node>
                  </node>
                </hierarchy>
                """;
        assertEquals(List.of(), ElementMatch.matches(TITLE.having(SUMMARY), UiTree.parse(lone)),
                "the summary sits in another holder of the screen, not in See all's row");
    }

    /** A copy that is itself tappable sits in the row around it, which holds what is beside it. */
    @Test
    void aTappableCopySitsInTheRowAroundIt() {
        String tappable = """
                <hierarchy rotation="0">
                  <node class="android.widget.FrameLayout" bounds="[0,0][100,300]">
                    <node class="android.widget.LinearLayout" bounds="[0,0][100,100]">
                      <node resource-id="android:id/title" text="Brave" clickable="true" bounds="[0,0][100,50]" />
                      <node resource-id="android:id/summary" text="2 days ago" bounds="[0,50][100,100]" />
                    </node>
                    <node class="android.widget.LinearLayout" bounds="[0,100][100,200]">
                      <node resource-id="android:id/title" text="Chrome" clickable="true" bounds="[0,100][100,150]" />
                      <node resource-id="android:id/summary" text="Today" bounds="[0,150][100,200]" />
                    </node>
                  </node>
                </hierarchy>
                """;
        assertEquals(List.of("Brave", "Chrome"), ElementMatch.matches(TITLE.having(SUMMARY), UiTree.parse(tappable))
                .stream().map(UiNode::text).toList(), "each title's summary sits beside it");
    }

    @Test
    void theNewCluesAreShown() {
        assertEquals("title after \"Recently opened apps\" before \"General\" having summary",
                TITLE.after(RECENT).before(GENERAL).having(SUMMARY).shown());
    }
}
