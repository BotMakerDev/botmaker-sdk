// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.sdk.plugin.MapSeeds;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Manage Pictures' screen groups: read off the map, never stored, never filed into by hand. */
class ScreenGroupsTest {

    private static final Path HOME = Path.of("images/home.png");
    private static final Path CLOSE = Path.of("images/close_x.png");
    private static final Path TITLE = Path.of("images/campaign_title.png");
    private static final Path ORE = Path.of("images/ore.png");

    @Test
    void eachScreenGroupsThePicturesItsMarkerAndInputsNameAndAPictureMayBeUnderTwo() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("HOME.home", "Mark.of(Pictures.HOME)");
        screens.put("HOME.title", "Button.of(Pictures.CAMPAIGN_TITLE)");
        screens.put("HOME.close", "Button.of(Pictures.CLOSE_X)");
        screens.put("CAMPAIGN", "Setup.named(\"Campaign\").from(Screens.HOME.title).back(Screens.CAMPAIGN.close)");
        screens.put("CAMPAIGN.campaign", "Mark.of(Pictures.CAMPAIGN_TITLE)");
        screens.put("CAMPAIGN.close", "Button.of(Pictures.CLOSE_X)");
        screens.put("ENGINEER", "Setup.named(\"Engineer\")");

        Map<String, List<Path>> groups = ScreenGroups.groups(MapSeeds.shape(screens, Map.of()),
                List.of(HOME, CLOSE, TITLE, ORE));

        assertEquals(List.of("🗺 Home", "🗺 Campaign", "🗺 Engineer"), List.copyOf(groups.keySet()));
        assertEquals(List.of(HOME, TITLE, CLOSE), groups.get("🗺 Home"));
        assertEquals(List.of(TITLE, CLOSE), groups.get("🗺 Campaign"), "its way back is its picture too");
        assertEquals(List.of(), groups.get("🗺 Engineer"), "a screen naming nothing is still a group");
    }

    @Test
    void screenRowsSitUnderTheirOwnHeadingReadOnlyAndNoTagMayTakeTheirName() {
        Map<String, List<Path>> byTag = new LinkedHashMap<>();
        byTag.put(TemplateManifest.ALL, List.of(HOME, ORE));
        byTag.put("Campaign", List.of(ORE));
        byTag.put("🗺 Campaign", List.of(HOME));
        TagCatalog catalog = TagCatalog.of(List.of("Campaign"));

        List<TemplateGalleryModel.Row> rows = TemplateGalleryModel.rows(byTag, catalog, List.of("🗺 Campaign"));
        assertEquals(List.of(new TemplateGalleryModel.TagRow(TemplateManifest.ALL, 2, false),
                new TemplateGalleryModel.Heading("Screens"), new TemplateGalleryModel.TagRow("🗺 Campaign", 1, true),
                new TemplateGalleryModel.Heading("Custom"), new TemplateGalleryModel.TagRow("Campaign", 1, false)),
                rows, "an older bot's screen tag stays a custom tag beside the map's group");

        assertTrue(TemplateGalleryModel.isScreenKey(TemplateGalleryModel.screenKey("Campaign")));
        assertFalse(TemplateGalleryModel.isScreenKey("Campaign"));
        assertNotNull(catalog.nameProblem("🗺 Arena", null));
        assertNull(catalog.nameProblem("Arena", null));
    }
}
