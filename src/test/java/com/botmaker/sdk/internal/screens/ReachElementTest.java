// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.bot.params.Param;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.shared.emulator.tree.UiTree;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link Reach} finding a bot's elements in the tree read for each frame: synthetic trees, nothing on a device. */
class ReachElementTest {

    private static final UiTree SETTINGS = ElementMatchTest.tree("settings-two-pane.xml", "com.example.settings");
    private static final UiTree DOWNLOADS = ElementMatchTest.tree("downloads-list.xml", "com.example.files");
    private static final UiTree STATES = ElementMatchTest.tree("states.xml", "com.example.app");

    /**
     * An app whose screen is {@code pages}' tree in turn: each scroll shows the next, the last one staying. Every look
     * is a new frame; the tree is read once per frame, as a run reads it. Time is counted, not waited.
     */
    private static final class App implements Reach {
        final List<UiTree> pages;
        final boolean hasTree;
        final FrameTree trees = new FrameTree();
        final List<String> done = new ArrayList<>();
        int page;
        int reads;
        long now;

        App(boolean hasTree, UiTree... pages) {
            this.hasTree = hasTree;
            this.pages = List.of(pages);
        }

        App(UiTree... pages) {
            this(true, pages);
        }

        @Override
        public boolean readsTrees() {
            return hasTree;
        }

        @Override
        public Optional<ElementMatch.Matcher> treeOn(BufferedImage frame) {
            return trees.on(frame, () -> {
                reads++;
                return Optional.of(pages.get(page));
            });
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return Optional.empty();
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            done.add("tap " + at.x() + "," + at.y());
        }

        @Override
        public void keys(Combo combo) {
            done.add("keys");
        }

        @Override
        public void type(String text, boolean clears, boolean submits) {
            done.add("type " + text);
        }

        @Override
        public void scroll(Point at, int notches) {
            done.add("wheel");
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            done.add("drag " + from.x() + "," + from.y() + " to " + to.x() + "," + to.y());
            page = Math.min(page + 1, pages.size() - 1);
        }

        @Override
        public long nowMs() {
            return now;
        }

        @Override
        public void pause(long ms) {
            now += ms;
        }
    }

    private static BufferedImage frame() {
        return new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    }

    private static Words words(String text) {
        return Words.of(text);
    }

    @Test
    void elementFoundTappedAtCentre() {
        App app = new App(SETTINGS);
        Element battery = Element.byId("title").text(words("Battery"));
        Point centre = ElementMatch.place(ElementMatch.matches(battery, SETTINGS).getFirst()).center();
        assertTrue(app.perform(Button.of(battery), frame()));
        assertEquals(List.of("tap " + centre.x() + "," + centre.y()), app.done);
    }

    @Test
    void elementMissingIsNotSeen() {
        App app = new App(SETTINGS);
        Button gone = Button.of(Element.byText(words("Bluetooth")));
        assertTrue(app.seen(gone, frame()).isEmpty());
        assertFalse(app.perform(gone, frame()));
        assertEquals(List.of(), app.done);
    }

    @Test
    void twoMatchesStopTheRun() {
        App app = new App(SETTINGS);
        Button network = Button.of(Element.byText(words("Network & internet")).shot("elements/network.png"));
        IllegalStateException stopped = assertThrows(IllegalStateException.class, () -> app.perform(network, frame()));
        assertTrue(stopped.getMessage().startsWith("network: 2 elements match"), stopped.getMessage());
        assertEquals(List.of(), app.done);
    }

    @Test
    void repeatedOrdersCopiesByBounds() {
        App app = new App(DOWNLOADS);
        Button remove = Button.of(Element.byId("remove")).repeated();
        List<Integer> tops = app.copies(remove, null, Order.NORTH, frame()).stream()
                .map(copy -> copy.place().y()).toList();
        assertEquals(List.of(0, 100, 200), tops);
        assertEquals(List.of(200, 100, 0), app.copies(remove, null, Order.SOUTH, frame()).stream()
                .map(copy -> copy.place().y()).toList());
        assertEquals(100, app.seen(remove, null, Pick.nth(2, Order.NORTH), frame()).orElseThrow().place().y());
    }

    /** A shape of the test's: a recent app's row read whole, one component no field reads. */
    record RecentApp(String name, String lastOpened, int count, boolean pinned) {}

    /** Another shape, which no readout of a {@link RecentApp} may mix in. */
    record Badge(String label) {}

    /** A settings row whose switch, a node inside it, is {@code checked}. */
    static String airplane(boolean checked) {
        return """
                <hierarchy rotation="0">
                  <node text="" resource-id="" class="android.widget.LinearLayout" package="com.android.settings" content-desc="" clickable="true" bounds="[0,600][1080,800]">
                    <node text="Airplane mode" resource-id="android:id/title" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[63,650][700,720]" />
                    <node text="" resource-id="android:id/switch_widget" class="android.widget.Switch" package="com.android.settings" content-desc="" checkable="true" checked="%s" clickable="false" bounds="[900,650][1000,720]" />
                  </node>
                </hierarchy>
                """.formatted(checked);
    }

    /** A toggle is a fact: its readout reads "on" while its row's switch is checked, nothing while it is off. */
    @Test
    void aSwitchReadsWhetherItIsOn() {
        Readout airplane = Readout.checked(Element.byText(words("Airplane mode")));
        App on = new App(UiTree.parse(airplane(true)));
        App off = new App(UiTree.parse(airplane(false)));
        assertEquals(Optional.of("on"), on.readout(airplane, frame()));
        assertEquals(Optional.empty(), off.readout(airplane, frame()), "off reads as nothing shown: a false boolean");
        assertEquals(Optional.of(true), on.switchOn(airplane, frame()));
        assertEquals(Optional.of(false), off.switchOn(airplane, frame()));
        assertEquals(Optional.empty(), on.switchOn(Readout.checked(Element.byText(words("Bluetooth"))), frame()),
                "a switch not found is unknown, never off");
        App page = new App(UiTree.parse(airplane(true).replace("<hierarchy rotation=\"0\">", """
                <hierarchy rotation="0">
                  <node text="" resource-id="com.android.settings:id/recycler_view" class="androidx.recyclerview.widget.RecyclerView" package="com.android.settings" content-desc="" clickable="false" bounds="[0,500][1080,800]">
                  <node text="Network" resource-id="android:id/header" class="android.widget.TextView" package="com.android.settings" content-desc="" clickable="false" bounds="[0,500][1080,580]" />""")
                .replace("</hierarchy>", "</node></hierarchy>")));
        assertEquals(Optional.empty(), page.switchOn(Readout.checked(Element.byText(words("Network"))), frame()),
                "a header in no row a person taps holds no other row's switch");
        assertTrue(airplane.isSwitch());
        assertEquals("switch " + airplane.element().shown(), airplane.label());
    }

    @Test
    void eachRowIsReadWholeIntoItsShape() {
        App app = new App(UiTree.parse(ElementSectionsTest.APPS));
        Element heading = Element.byText(words("Recently opened apps"));
        Element recent = Element.byId("title").after(heading).before(Element.byText(words("General")))
                .having(Element.byId("summary"));
        Readout rows = Readout.element(recent).marking()
                .fields(ShapeField.of(RecentApp::name, Readout.element(Element.byId("title"))),
                        ShapeField.of(RecentApp::lastOpened, Readout.element(Element.byId("summary"))));

        assertEquals(List.of(new RecentApp("Sword x Staff", "23 hr. ago", 0, false),
                        new RecentApp("Brave", "2 days ago", 0, false)), app.rows(rows, frame()),
                "the row holds its name, the summary sits beside it in the row a person taps, a component no field"
                        + " reads its blank");
        assertEquals(app.rows(rows, frame()), app.readings(rows, frame()), "a fact takes the rows");
        assertEquals(Optional.empty(), app.readout(rows, frame()), "a row is never read as text");
        assertFalse(rows.isMarking(), "rows of the user's own tell nothing of their screen");
        assertFalse(rows.marking().isMarking());
    }

    @Test
    void aFieldTheRowLacksReadsItsBlank() {
        App app = new App(UiTree.parse(ElementSectionsTest.APPS));
        Element rows = Element.byId("title").after(Element.byText(words("Recently opened apps")))
                .before(Element.byText(words("General")));
        Readout shaped = Readout.element(rows)
                .fields(ShapeField.of(RecentApp::lastOpened, Readout.element(Element.byId("summary"))),
                        ShapeField.of(RecentApp::pinned, Readout.element(Element.byId("summary"))));
        assertEquals(List.of(new RecentApp("", "23 hr. ago", 0, true), new RecentApp("", "2 days ago", 0, true),
                        new RecentApp("", "", 0, false)), app.rows(shaped, frame()),
                "See all has no summary, and never takes the next row's");
        App game = new App(false, UiTree.parse(ElementSectionsTest.APPS));
        assertThrows(IllegalStateException.class, () -> game.rows(shaped, frame()), "no tree: stopped");
        assertThrows(IllegalArgumentException.class, () -> Readout.text(null).fields(
                ShapeField.of(RecentApp::name, Readout.element(rows))), "an area's readout is not read in rows yet");
        assertThrows(IllegalArgumentException.class, () -> app.rows(Readout.element(rows).fields(
                        ShapeField.of(RecentApp::name, Readout.element(rows)),
                        ShapeField.of(Badge::label, Readout.element(rows))), frame()),
                "the fields of one readout are components of one shape");
        assertThrows(IllegalArgumentException.class, () -> ShapeField.of(RecentApp::name,
                Readout.element(rows).subject()), "a field names nothing of its screen");
    }

    /** The test's choice: the recent app the person running the bot names. */
    @Param
    public static class Chosen {
        static String app;

        public String app() {
            return app;
        }
    }

    /** The Apps page's recent apps: each row read whole, and the button pressing one. */
    private static final Element RECENT = Element.byId("title").after(Element.byText(Words.of("Recently opened apps")))
            .before(Element.byText(Words.of("General"))).having(Element.byId("summary"));
    private static final Readout RECENT_ROWS = Readout.element(RECENT)
            .fields(ShapeField.of(RecentApp::name, Readout.element(Element.byId("title"))),
                    ShapeField.of(RecentApp::lastOpened, Readout.element(Element.byId("summary"))));

    @Test
    void aRowIsPickedByAFieldsValue() {
        App app = new App(UiTree.parse(ElementSectionsTest.APPS));
        Pick named = Pick.where(RecentApp::name, Chosen::app);
        Button row = Button.of(RECENT).repeated();
        ParamsMemory.groups(List.of(Chosen.class));
        try {
            Chosen.app = " Brave";
            assertEquals(Optional.of(Pick.nth(2, Order.NORTH)), app.where(named, RECENT_ROWS, frame()),
                    "the second row from the top holds Brave");
            assertEquals(Optional.empty(), app.seen(row, null, named, frame()), "unread, it is never the first copy");
            Chosen.app = "Chrome";
            assertEquals(Optional.empty(), app.where(named, RECENT_ROWS, frame()), "no row holds Chrome");
            Chosen.app = null;
            assertEquals(Optional.empty(), app.where(named, RECENT_ROWS, frame()), "no value names no row");
            assertEquals(Pick.Mode.FIRST, new Pick(Pick.Mode.WHERE, 0, Order.NORTH, null, 0, null).mode(),
                    "a value pick without its field and parameter is the first");
        } finally {
            Chosen.app = null;
            ParamsMemory.groups(List.of());
        }
    }

    @Test
    void aPressByValuePressesTheRowThatHoldsIt() {
        // The page as a device dumps it, every node enabled: the fixture leaves that out.
        UiTree apps = UiTree.parse(ElementSectionsTest.APPS.replace("clickable=", "enabled=\"true\" clickable="));
        App app = new App(apps);
        Button row = Button.of(RECENT).repeated();
        ScreenGraph reads = ScreenGraph.of(Map.of("APPS", new MapScreen(Setup.named("Apps"),
                Map.of("recentApp", row), Map.of("recent", RECENT_ROWS))));
        ScreenGraph blind = ScreenGraph.of(Map.of("APPS", new MapScreen(Setup.named("Apps"),
                Map.of("recentApp", row))));
        Pick named = Pick.where(RecentApp::name, Chosen::app);
        ParamsMemory.groups(List.of(Chosen.class));
        try {
            Chosen.app = "Brave";
            ScreenWalk.Press none = new ScreenWalk(blind, app, 100, null).press("APPS", "recentApp", named);
            assertEquals(Pressed.Result.NOT_NOW, none.result(), "no readout reads its rows: " + none);
            assertEquals(List.of(), app.done);

            ScreenWalk.Press pressed = new ScreenWalk(reads, app, 100, null).press("APPS", "recentApp", named);
            Point brave = ElementMatch.place(ElementMatch.matches(RECENT, apps).get(1)).center();
            assertEquals(List.of("tap " + brave.x() + "," + brave.y()), app.done, "Brave's row is pressed: " + pressed);

            app.done.clear();
            Chosen.app = "Chrome";
            ScreenWalk.Press absent = new ScreenWalk(reads, app, 100, null).press("APPS", "recentApp", named);
            assertEquals(Pressed.Result.ABSENT, absent.result(), absent.toString());
            assertTrue(absent.why().contains("no row"), absent.why());
            assertEquals(List.of(), app.done, "no row holds Chrome: nothing is pressed");

            Chosen.app = "Brave";
            Button once = Button.of(RECENT);
            ScreenGraph single = ScreenGraph.of(Map.of("APPS", new MapScreen(Setup.named("Apps"),
                    Map.of("recentApp", once), Map.of("recent", RECENT_ROWS))));
            assertEquals(Pressed.Result.NOT_NOW, new ScreenWalk(single, app, 100, null)
                    .press("APPS", "recentApp", named).result(), "a button shown once has no rows to pick");
            Readout dates = Readout.element(RECENT)
                    .fields(ShapeField.of(RecentApp::lastOpened, Readout.element(Element.byId("summary"))));
            ScreenGraph undated = ScreenGraph.of(Map.of("APPS", new MapScreen(Setup.named("Apps"),
                    Map.of("recentApp", row), Map.of("dates", dates))));
            assertEquals(Pressed.Result.NOT_NOW, new ScreenWalk(undated, app, 100, null)
                    .press("APPS", "recentApp", named).result(), "rows read without a name are never compared by it");
            assertEquals(List.of(), app.done);
        } finally {
            Chosen.app = null;
            ParamsMemory.groups(List.of());
        }
    }

    /**
     * A way through a row named by a value goes through the row that holds it, as a press does; it is taken through
     * the first copy's way, never through a way only another copy has.
     */
    @Test
    void aWayThroughARowNamedByAValueTakesTheRowThatHoldsIt() {
        UiTree apps = UiTree.parse(ElementSectionsTest.APPS.replace("clickable=", "enabled=\"true\" clickable="));
        App app = new App(apps);
        Button row = Button.of(RECENT).repeated();
        Pick named = Pick.where(RecentApp::name, Chosen::app);
        ScreenGraph graph = ScreenGraph.of(Map.of(
                "APPS", new MapScreen(Setup.named("Apps"), Map.of("recentApp", row), Map.of("recent", RECENT_ROWS)),
                "INFO", new MapScreen(Setup.named("App info").from(row).fromPick(named), Map.of())));
        ScreenGraph.Edge way = graph.edges().stream().filter(edge -> "INFO".equals(edge.to())).findFirst()
                .orElseThrow();
        ParamsMemory.groups(List.of(Chosen.class));
        try {
            Chosen.app = "Brave";
            ScreenWalk walk = new ScreenWalk(graph, app, 100, null);
            assertEquals(Optional.of(Pick.nth(2, Order.NORTH)), walk.copyOf(way, frame()));
            Chosen.app = "Chrome";
            assertEquals(Optional.empty(), walk.copyOf(way, frame()), "no row holds Chrome: the way is not there");
        } finally {
            Chosen.app = null;
            ParamsMemory.groups(List.of());
        }
        assertTrue(ScreenWalk.sameCopy(null, named), "the first copy's way is any row's");
        assertTrue(ScreenWalk.sameCopy(named, Pick.first()));
        assertTrue(ScreenWalk.sameCopy(named, named), "a way by value pressed by value");
        assertFalse(ScreenWalk.sameCopy(Pick.nth(3, Order.NORTH), named), "the third copy's own way is not");
        assertFalse(ScreenWalk.sameCopy(Pick.cell(1, 2), named));
    }

    /** A shape holding shapes: an app's row and the badges inside it, all of them and the first. */
    record Tagged(String name, List<Badge> badges, Badge top) {}

    /** Two tappable rows: the first holds two badges, the second none. */
    private static final String BADGES = """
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
            """;

    @Test
    void aShapeInsideARowIsReadInsideIt() {
        App app = new App(UiTree.parse(BADGES));
        Readout badge = Readout.element(Element.byId("badge"))
                .fields(ShapeField.of(Badge::label, Readout.element(Element.byId("badge"))));
        Readout tagged = Readout.element(Element.byId("title")).fields(
                ShapeField.of(Tagged::name, Readout.element(Element.byId("title"))),
                ShapeField.of(Tagged::badges, badge), ShapeField.of(Tagged::top, badge));
        assertEquals(List.of(new Tagged("Brave", List.of(new Badge("New"), new Badge("Pinned")), new Badge("New")),
                        new Tagged("Chrome", List.of(), new Badge(""))), app.rows(tagged, frame()),
                "each row's badges are its own, in reading order; a row with none has an empty list and a blank badge");
    }

    @Test
    void aShapeFillsOnlyAComponentThatHoldsIt() {
        App app = new App(UiTree.parse(BADGES));
        Readout badge = Readout.element(Element.byId("badge"))
                .fields(ShapeField.of(Badge::label, Readout.element(Element.byId("badge"))));
        assertThrows(IllegalArgumentException.class, () -> app.rows(Readout.element(Element.byId("title"))
                .fields(ShapeField.of(Tagged::name, badge)), frame()), "a name is no badge");
        assertThrows(IllegalArgumentException.class, () -> app.rows(Readout.element(Element.byId("title"))
                .fields(ShapeField.of(Tagged::top, Readout.element(Element.byId("title"))
                        .fields(ShapeField.of(RecentApp::name, Readout.element(Element.byId("title")))))), frame()),
                "a badge holds no recent app");
        assertThrows(IllegalArgumentException.class, () -> app.rows(Readout.element(Element.byId("title"))
                .fields(ShapeField.of(Tagged::badges, Readout.element(Element.byId("badge")))), frame()),
                "a list of badges is read row by row, never as text");
    }

    /**
     * Rows that are tappable in a tappable list, each badge a box with its label beside it: a badge's label is its
     * own, never another badge's of the row nor another row's, and a row with none takes no other row's.
     */
    @Test
    void aShapeInsideARowNeverReadsOutsideIt() {
        String boxes = """
                <hierarchy rotation="0">
                  <node class="androidx.recyclerview.widget.RecyclerView" clickable="true" bounds="[0,0][100,400]">
                    <node resource-id="app:id/row" package="app" clickable="true" bounds="[0,0][100,200]">
                      <node resource-id="android:id/title" text="Brave" bounds="[0,0][100,50]" />
                      <node class="android.widget.LinearLayout" bounds="[0,50][50,100]">
                        <node resource-id="app:id/box" package="app" bounds="[0,50][10,100]" />
                        <node resource-id="app:id/label" package="app" text="New" bounds="[10,50][50,100]" />
                      </node>
                      <node class="android.widget.LinearLayout" bounds="[50,50][100,100]">
                        <node resource-id="app:id/box" package="app" bounds="[50,50][60,100]" />
                        <node resource-id="app:id/label" package="app" text="Pinned" bounds="[60,50][100,100]" />
                      </node>
                    </node>
                    <node resource-id="app:id/row" package="app" clickable="true" bounds="[0,200][100,400]">
                      <node resource-id="android:id/title" text="Chrome" bounds="[0,200][100,250]" />
                    </node>
                  </node>
                </hierarchy>
                """;
        App app = new App(UiTree.parse(boxes));
        Readout badge = Readout.element(Element.byId("box"))
                .fields(ShapeField.of(Badge::label, Readout.element(Element.byId("label"))));
        Readout tagged = Readout.element(Element.byId("row")).fields(
                ShapeField.of(Tagged::name, Readout.element(Element.byId("title"))),
                ShapeField.of(Tagged::badges, badge));
        assertEquals(List.of(new Tagged("Brave", List.of(new Badge("New"), new Badge("Pinned")), new Badge("")),
                new Tagged("Chrome", List.of(), new Badge(""))), app.rows(tagged, frame()));
    }

    @Test
    void disabledReadFromTree() {
        App app = new App(STATES);
        Button save = Button.of(Element.byId("save"));
        assertEquals(State.DISABLED, app.seen(save, frame()).orElseThrow().state());
        assertFalse(app.perform(save, frame()), "a greyed-out input is not pressed");
        assertEquals(List.of(), app.done);
    }

    @Test
    void selectedReadFromTree() {
        App app = new App(STATES);
        assertEquals(State.SELECTED, app.seen(Button.of(Element.byId("tab").text(words("Today"))), frame())
                .orElseThrow().state());
        assertEquals(State.NORMAL, app.seen(Button.of(Element.byId("tab").text(words("Week"))), frame())
                .orElseThrow().state());
        assertEquals(State.SELECTED, app.seen(Button.of(Element.byId("wifi")), frame()).orElseThrow().state(),
                "a switch that is on is picked");
    }

    @Test
    void treeIsReadOncePerFrame() {
        App app = new App(SETTINGS);
        BufferedImage one = frame();
        app.seen(Button.of(Element.byId("title").text(words("Battery"))), one);
        app.seen(Button.of(Element.byId("wifi_switch")), one);
        Markers.onEach(app, List.of(new Markers(List.of(), List.of(), List.of(),
                List.of(Element.byId("list_pane")))), one);
        assertEquals(1, app.reads);
        app.seen(Button.of(Element.byId("wifi_switch")), frame());
        assertEquals(2, app.reads, "another frame, another read");
    }

    @Test
    void noTreeTargetFailsLoudly() {
        App window = new App(false, SETTINGS);
        Button battery = Button.of(Element.byText(words("Battery")).shot("elements/battery.png"));
        IllegalStateException stopped = assertThrows(IllegalStateException.class,
                () -> window.perform(battery, frame()));
        assertEquals("battery: this target shows no tree; an element is found only in an app's", stopped.getMessage());
    }

    @Test
    void elementMarkersMatchOnTree() {
        App app = new App(SETTINGS);
        Markers settings = new Markers(List.of(), List.of(), List.of(),
                List.of(Element.byId("list_pane"), Element.byId("title")));
        Markers other = new Markers(List.of(), List.of(), List.of(), List.of(Element.byId("search_results")));
        assertEquals(List.of(true, false), Markers.onEach(app, List.of(settings, other), frame()));
        assertTrue(settings.any());
        assertFalse(settings.on(picture -> true, words -> true), "elements need the tree, which no predicate reads");
    }

    @Test
    void elementTabIsToldPickedInTree() {
        App app = new App(STATES);
        Markers today = new Markers(List.of(), List.of(), List.of(), List.of(),
                List.of(Element.byId("tab").text(words("Today"))));
        Markers week = new Markers(List.of(), List.of(), List.of(), List.of(),
                List.of(Element.byId("tab").text(words("Week"))));
        assertEquals(List.of(true, false), Markers.onEach(app, List.of(today, week), frame()),
                "both tabs show; only the picked one tells its screen");
        assertTrue(week.any());
    }

    @Test
    void elementSeenInItsLookOfTheTreesState() {
        App app = new App(STATES);
        ImageTemplate on = new ImageTemplate("elements/wifi_on.png");
        Button wifi = Button.of(Element.byId("wifi").shot("elements/wifi.png"))
                .looks(List.of(Look.of(on, State.SELECTED)));
        assertEquals(on, app.seen(wifi, frame()).orElseThrow().picture(), "Pick.until(on) is met");
        Button save = Button.of(Element.byId("save").shot("elements/save.png"))
                .looks(List.of(Look.of(on, State.SELECTED)));
        assertEquals(save.picture(), app.seen(save, frame()).orElseThrow().picture());
    }

    @Test
    void ambiguousListStopsTheRun() {
        App app = new App(STATES);
        Strip strip = Strip.of(Scroll.drag(Order.NORTH, 400, Duration.ofMillis(100)).in(Element.byId("tab")),
                List.of());
        IllegalStateException stopped = assertThrows(IllegalStateException.class,
                () -> app.inView(Button.of(Element.byText(words("Item 9"))), strip, null, frame()));
        assertTrue(stopped.getMessage().contains("2 elements match"), stopped.getMessage());
    }

    @Test
    void elementReadsNodeText() {
        App app = new App(STATES);
        assertEquals(Optional.of("85 %"), app.readout(Readout.element(Element.byId("level")), frame()));
        assertEquals(Optional.of("Profile"), app.readout(Readout.element(Element.byId("avatar")), frame()),
                "an image is read by its label");
        assertEquals(Optional.empty(), app.readout(Readout.element(Element.byId("gone")), frame()));
    }

    @Test
    void stripInElementScrollsUntilShown() {
        UiTree first = list(1, 2, 3, 4, 5);
        UiTree second = list(5, 6, 7, 8, 9);
        App app = new App(first, second);
        Element list = Element.byId("items");
        Button nine = Button.of(Element.byText(words("Item 9")).shot("elements/item9.png"));
        Strip strip = Strip.of(Scroll.drag(Order.NORTH, 400, Duration.ofMillis(100)).in(list),
                List.of(nine.picture()));
        Reach.Seen seen = app.inView(nine, strip, null, frame()).orElseThrow();
        assertEquals(800, seen.place().y());
        assertEquals(List.of("drag 500,500 to 500,100"), app.done, "dragged once, from the list's middle");
        assertTrue(app.inView(Button.of(Element.byText(words("Item 12"))), strip, null, frame()).isEmpty(),
                "a list whose scroll shows nothing new is at its end");
    }

    /** A synthetic list {@code items} of rows, 200 px each from the top, filling a 1000 px list. */
    private static UiTree list(int... items) {
        StringBuilder rows = new StringBuilder();
        for (int i = 0; i < items.length; i++) {
            rows.append(node("Item " + items[i], "", 0, i * 200, 1000, i * 200 + 200));
        }
        return UiTree.parse("<hierarchy rotation=\"0\">" + node("", "com.example.app:id/items", 0, 0, 1000, 1000)
                .replace("/>", ">") + rows + "</node></hierarchy>").app("com.example.app");
    }

    private static String node(String text, String id, int left, int top, int right, int bottom) {
        return "<node index=\"0\" text=\"" + text + "\" resource-id=\"" + id + "\" class=\"android.widget.TextView\""
                + " package=\"com.example.app\" content-desc=\"\" checkable=\"false\" checked=\"false\""
                + " clickable=\"true\" enabled=\"true\" focusable=\"true\" focused=\"false\" scrollable=\"false\""
                + " long-clickable=\"false\" password=\"false\" selected=\"false\" bounds=\"[" + left + "," + top
                + "][" + right + "," + bottom + "]\"/>";
    }
}
