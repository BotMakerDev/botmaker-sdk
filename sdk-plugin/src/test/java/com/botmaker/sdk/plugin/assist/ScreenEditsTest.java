// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.testing.TestContexts;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.GroupFixtures;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.SpelledValues;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import javafx.application.Platform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The names {@link ScreenEdits} gives what it adds to the bot, and the markers it adds. */
class ScreenEditsTest extends ApplicationTest {

    static {
        // Read when the toolkit starts, so before ApplicationTest starts it: no display needed.
        System.setProperty("testfx.robot", "glass");
        System.setProperty("testfx.headless", "true");
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.text", "t2k");
        System.setProperty("java.awt.headless", "true");
    }

    @TempDir
    Path resources;

    /** A field's text kept in {@code Texts} is named after it, as a constant, never a name taken already. */
    @Test
    void aTextsConstantIsNamedAfterItsText() {
        assertEquals("DRAGONS_GUILD", ScreenEdits.textName("  Dragons guild! ", Set.of()));
        assertEquals("DRAGONS_2", ScreenEdits.textName("dragons", Set.of("DRAGONS")));
        assertEquals("DRAGONS_3", ScreenEdits.textName("dragons", Set.of("DRAGONS", "DRAGONS_2")));
        assertEquals("TEXT_42", ScreenEdits.textName("42", Set.of()));
        assertEquals("TEXT", ScreenEdits.textName("…", Set.of()));
        assertEquals("A_VERY_LONG_SEARCH_THAT_GOES_ON", ScreenEdits.textName(
                "a very long search that goes on and on", Set.of()), "cut at a word's end");
    }

    /**
     * add_marker by an element (2026-11-27): added beside the screen's pictures, or as one it never holds; held already
     * is said, and one on the other side is refused. The element is named as typed, with or without its class.
     */
    @Test
    void anElementMarksAScreenBesideItsPictures() {
        Element wifi = Element.byId("wifi_title");
        Markers was = new Markers(List.of(new ImageTemplate("images/wifi.png")), List.of());

        ScreenEdits.Marked added = ScreenEdits.withElement(was, "WIFI_TITLE", wifi, false);
        assertEquals(List.of(wifi), added.now().elements());
        assertEquals(1, added.now().shown().size(), "its picture kept");

        ScreenEdits.Marked absent = ScreenEdits.withElement(was, "WIFI_TITLE", wifi, true);
        assertEquals(List.of(wifi), absent.now().absentElements());

        ScreenEdits.Marked again = ScreenEdits.withElement(added.now(), "WIFI_TITLE", wifi, false);
        assertNull(again.now());
        assertTrue(again.said().startsWith("It is told by"), again.said());

        ScreenEdits.Marked other = ScreenEdits.withElement(added.now(), "WIFI_TITLE", wifi, true);
        assertTrue(other.said().startsWith(ScreenEdits.NOT_WRITTEN), other.said());

        assertEquals("WIFI_TITLE", MapEdits.elementName(" Elements.WIFI_TITLE "));
        assertEquals("WIFI_TITLE", MapEdits.elementName("WIFI_TITLE"));
    }

    /** A screen told by its selected tab is said so, never by each look of its group's tabs (spec 2026-12-07). */
    @Test
    void aSelectedTabIsNamedNotItsGroupsLooks() {
        MapScreen home = ScreenMaps.read(GroupFixtures.Bar.class).screen("HOME").orElseThrow();

        String said = ScreenEdits.toldSaid(home, Markers.of(home));

        assertEquals("its selected tab NAV_BAR.home", said);
        assertFalse(ScreenEdits.ownMarkers(home, Markers.of(home)).any(), "its tab's looks are the tab's");
    }

    /** A text marker is read and taken off on the FX thread, asked from another. */
    @Test
    void aTextIsTakenOffOnTheFxThread() {
        Values values = shop(Mark.of(picture("title")), Mark.of(SHOP_ABOVE));

        String said = ScreenEdits.removeText(services(values), "SHOP", SHOP_ABOVE);

        assertTrue(said.startsWith("Told by title"), said);
        assertEquals(List.of("SHOP.mark_1"), values.removed);
        assertTrue(values.onFx, "every read and write of the bot's Java on the FX thread");
    }

    /** The words that alone tell a screen stay. */
    @Test
    void theLastMarkerIsNotTakenOff() {
        Values values = shop(Mark.of(SHOP_ABOVE));

        String said = ScreenEdits.removeText(services(values), "SHOP", SHOP_ABOVE);

        assertEquals(ScreenEdits.NOT_WRITTEN + "\"Shop\" is its last marker: add another first.", said);
        assertEquals(List.of(), values.removed);
    }

    /** Words are kept when another screen's shot shows what would be left. */
    @Test
    void wordsThatTellItFromAnotherScreenAreNotTakenOff() throws IOException {
        BufferedImage title = noise(40, 40, 1);
        BufferedImage shot = noise(320, 180, 2);
        Graphics2D g = shot.createGraphics();
        g.drawImage(title, 20, 20, null);
        g.dispose();
        write(title, TemplateLibrary.fileForName(resources, "title"));
        write(shot, resources.resolve("screens/BANK.png"));
        Values values = shop(Mark.of(picture("title")), Mark.of(SHOP_ABOVE));
        values.put("BANK", Setup.named("Bank").shot("screens/BANK.png"));

        String said = ScreenEdits.removeText(services(values), "SHOP", SHOP_ABOVE);

        assertTrue(said.startsWith(ScreenEdits.NOT_WRITTEN) && said.contains("Bank"), said);
        assertEquals(List.of(), values.removed);
    }

    /** Of two markers with the same words, the row asked for goes and the other stays. */
    @Test
    void ofTwoTextsWithTheSameWordsOnlyTheOneAskedForGoes() {
        Values values = shop(Mark.of(SHOP_ABOVE), Mark.of(SHOP_BELOW));

        String said = ScreenEdits.removeText(services(values), "SHOP", SHOP_BELOW);

        assertTrue(said.startsWith("Told by"), said);
        assertEquals(List.of("SHOP.mark_1"), values.removed);
        assertTrue(ScreenEdits.removeText(services(values), "SHOP", SHOP_BELOW)
                .startsWith(ScreenEdits.NOT_WRITTEN), "one it no longer has");
    }

    /** Asked by words alone, two markers of them are told apart by their places. */
    @Test
    void wordsTwoTextsHaveAreAskedForWithTheirPlace() {
        Values values = shop(Mark.of(SHOP_ABOVE), Mark.of(SHOP_BELOW));

        String said = ScreenEdits.removeText(services(values), "SHOP", " shop ");

        String below = "\"Shop\" at " + SHOP_BELOW.in().said();
        assertTrue(said.startsWith(ScreenEdits.NOT_WRITTEN) && said.contains(below), said);
        assertEquals(List.of(), values.removed);

        said = ScreenEdits.removeText(services(values), "SHOP", below);
        assertTrue(said.startsWith("Told by"), said);
        assertEquals(List.of("SHOP.mark_1"), values.removed);
    }

    /** Words that differ in case alone, in one place, are told apart by the text the refusal gives. */
    @Test
    void wordsOfAnotherCaseInTheSamePlaceAreAskedForAsWritten() {
        Caption capitals = Caption.of(Words.of("SHOP"), SHOP_ABOVE.in());
        Values values = shop(Mark.of(SHOP_ABOVE), Mark.of(capitals));

        String said = ScreenEdits.removeText(services(values), "SHOP", "\"SHOP\" at " + SHOP_ABOVE.in().said());

        assertTrue(said.startsWith("Told by"), said);
        assertEquals(List.of("SHOP.mark_1"), values.removed);
    }

    private static final Caption SHOP_ABOVE = Caption.of(Words.of("Shop"), MapFixtures.area("bar", 0, -1, 1, 1));
    private static final Caption SHOP_BELOW = Caption.of(Words.of("Shop"), MapFixtures.area("bar", 0, 1, 1, 1));

    private static ImageTemplate picture(String id) {
        return MapFixtures.picture(id);
    }

    private static BufferedImage noise(int width, int height, long seed) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
        Random random = new Random(seed);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) image.setRGB(x, y, random.nextInt(0xFFFFFF));
        }
        return image;
    }

    private static void write(BufferedImage image, Path file) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    /** A bot whose Shop is told by {@code marks}, its fields {@code mark_0}, {@code mark_1}, …. */
    private static Values shop(Mark... marks) {
        Values values = new Values();
        values.put("SHOP", Setup.named("Shop"));
        for (int i = 0; i < marks.length; i++) values.put("SHOP.mark_" + i, marks[i]);
        return values;
    }

    /** A host holding the map's members, noting what is taken off and whether every call came on the FX thread. */
    private static final class Values extends SpelledValues {
        final Map<String, ValueContext> screens = new LinkedHashMap<>();
        final List<String> removed = new ArrayList<>();
        volatile boolean onFx = true;

        void put(String member, Object value) {
            screens.put(member, TestContexts.row(Object.class, "").withValue(value));
        }

        private boolean map(String id) {
            onFx &= Platform.isFxApplicationThread();
            return id.equals(SdkValues.SCREEN_MAP.id());
        }

        @Override
        public List<String> ids() {
            return List.of();
        }

        @Override
        public Optional<ValueContext> open(String id) {
            return Optional.empty();
        }

        @Override
        public List<String> groups(String id) {
            return map(id) ? screens.keySet().stream().filter(m -> !m.contains(".")).toList() : List.of();
        }

        @Override
        public List<String> members(String id) {
            return map(id) ? List.copyOf(screens.keySet()) : List.of();
        }

        @Override
        public Optional<ValueContext> open(String id, String member) {
            return map(id) ? Optional.ofNullable(screens.get(member)) : Optional.empty();
        }

        @Override
        public Optional<String> remove(String id, String member) {
            if (!map(id)) return Optional.of("not the map's");
            screens.remove(member);
            removed.add(member);
            return Optional.empty();
        }
    }

    private StudioServices services(Values values) {
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return null;
            }

            @Override
            public Path resourcesDir() {
                return resources;
            }

            @Override
            public Theme theme() {
                return null;
            }

            @Override
            public Dialogs dialogs() {
                return null;
            }

            @Override
            public SpelledValues pluginValues() {
                return values;
            }

            @Override
            public History history() {
                return History.NONE;
            }
        };
    }
}
