// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.java.index.nav.OwnBody;
import com.botmaker.plugin.api.value.PluginType;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.plugin.types.SdkTypes;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The SDK's own {@code @Migrate} rules. The host never runs one: it substitutes a site's parts into the body. So the
 * body is checked here by calling it as Java would, and the rule's text by what the host reads in the sources jar.
 */
class MigrationsTest {

    @Test
    void anInstanceBecomesTheAndroidPlaceOfItsName() {
        // The review-focus bot: Instance.named("MEmu_1") opens as Place.android("MEmu_1").
        assertEquals(Place.android("MEmu_1"), Migrations.instance("MEmu_1"));
        assertEquals(Place.android(""), Migrations.instance(""), "an instance naming none is the place naming none");
    }

    @Test
    void theRuleIsATypeRuleOverInstanceInTheSources() throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/botmaker/sdk/plugin/Migrations.java"));
        assertTrue(source.contains("@Migrate(value = Instance.class, kind = Migrate.Kind.TYPE)"), source);
    }

    /** What Studio's upgrade writes for a use of each: the body of the element itself, which needs no rule. */
    @Test
    void aPopupsWordsBecomeAnOverlays() throws IOException {
        Path setup = Path.of("../sdk/src/main/java/com/botmaker/sdk/api/screens/Setup.java");
        Map<String, String> bodies = OwnBody.read(
                Map.of("com/botmaker/sdk/api/screens/Setup.java", Files.readString(setup)),
                List.of(System.getProperty("java.class.path").split(File.pathSeparator)),
                (jar, named) -> !named.contains(".internal.")).stream()
                // panelOf's rule is written, below.
                .filter(body -> !body.name().toLowerCase(Locale.ROOT).contains("panel"))
                .collect(Collectors.toMap(OwnBody::name,
                        body -> body.problem() == null ? body.body() : body.problem()));
        assertEquals(Map.of("popup", "self.overlay()", "notPopup", "self.notOverlay()", "isPopup",
                "self.isOverlay()"), bodies);
    }

    /**
     * A panel of a screen, or of none, is an overlay: the rule names no screen, its way in says where it opens
     * from.
     */
    @SuppressWarnings("removal")
    @Test
    void aPanelBecomesAnOverlay() throws IOException {
        Setup panel = Setup.named("Upgrade");
        assertEquals(panel.overlay(), Migrations.panelOf(panel, null));
        assertEquals(panel.overlay(), panel.panelOf(new Screen() {
            @Override
            public Setup setup() {
                return Setup.named("Home");
            }
        }), "the element's own body until then");
        String source = Files.readString(Path.of("src/main/java/com/botmaker/sdk/plugin/Migrations.java"));
        assertTrue(source.contains("static Setup panelOf(@Migrate.Self Setup self, Screen screen)"), source);
    }

    @Test
    void aStripBecomesAnAreaOverTheFrameHoldingItsMembers() {
        ImageTemplate tavern = ImageTemplate.of("tavern", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
        Scrolling area = Migrations.of(Scroll.wheel(-5), List.of(tavern));
        assertEquals(Scrolling.of(Area.ofFrame(0, 0, 1, 1), Scroll.wheel(-5)).members(List.of(tavern)), area);
        // Its traits' calls read the same on an area.
        assertTrue(area.occasional().never("costs gems").isOccasional());
        Scrolling made = Migrations.strip(Scroll.wheel(-5), List.of(tavern), true, false, true, null, false, null,
                null, null);
        assertTrue(made.isTried() && made.isInfo() && made.members().equals(List.of(tavern)));
    }

    @Test
    void aTreeBecomesAnAreaBothWaysAndANodeItsPicture() {
        ImageTemplate damage = ImageTemplate.of("damage", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
        assertEquals(damage, Migrations.of(damage));
        assertEquals(damage, Migrations.after(damage, List.of()));
        assertEquals(damage, Migrations.beside(damage, List.of()));
        Scrolling tree = Migrations.dragged(Migrations.of(List.of(damage)));
        assertEquals(Axes.BOTH, tree.axes());
        assertEquals(List.of(damage), tree.members());
        assertTrue(tree.scroll().drag() != null);
        assertEquals(Scroll.wheel(-2), Migrations.wheel(tree, 2).scroll(), "a tree's notches say how far only");
        assertEquals(Scroll.wheel(0), Migrations.of(List.of(damage)).scroll(), "a tree of nodes only fits");
        Scrolling made = Migrations.tree(List.of(damage), false, 4, false, false, false, null, false, null, null,
                null);
        assertEquals(Scroll.wheel(-4), made.scroll());
        assertEquals(Axes.BOTH, made.axes());
    }

    @Test
    void theStripTreeAndNodeRulesAreInTheSources() throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/botmaker/sdk/plugin/Migrations.java"));
        for (String rule : List.of("@Migrate(value = Strip.class, kind = Migrate.Kind.TYPE)",
                "@Migrate(value = Strip.class)", "@Migrate(value = Tree.class, kind = Migrate.Kind.TYPE)",
                "@Migrate(value = Tree.class)", "@Migrate(value = Node.class, kind = Migrate.Kind.TYPE)",
                "@Migrate(value = Node.class)")) {
            assertTrue(source.contains(rule), rule);
        }
    }

    @Test
    @SuppressWarnings("removal")
    void theOldTypeIsStillDeclaredSoTheRuleCanReadALeftoverValue() throws ReflectiveOperationException {
        Constructor<SdkTypes> made = SdkTypes.class.getDeclaredConstructor();
        made.setAccessible(true);
        List<PluginType<?>> declared = made.newInstance().types();
        assertTrue(declared.contains(SdkTypes.INSTANCE) && declared.contains(SdkTypes.PLACE), declared::toString);
    }
}
