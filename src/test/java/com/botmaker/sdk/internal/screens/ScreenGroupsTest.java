// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Groups: parts many screens show, declared once in the bot's {@code Screens} (spec 2026-12-07). */
class ScreenGroupsTest {

    static final ImageTemplate NAV_HOME = new ImageTemplate("images/nav_home.png");
    static final ImageTemplate NAV_CHARACTER = new ImageTemplate("images/nav_character.png");
    static final ImageTemplate SHOP = new ImageTemplate("images/shop.png");

    /** A bot's {@code Screens} class with one group. */
    public static final class Bot {

        public static final NavBar NAV_BAR = new NavBar();
        public static final Home HOME = new Home();

        public static final class NavBar extends Group {
            public final Button home = Button.of(NAV_HOME);
            public final Button character = Button.of(NAV_CHARACTER);

            @Override
            public GroupSetup setup() {
                return GroupSetup.named("Nav bar");
            }
        }

        public static final class Home extends Screen {
            public final Button shop = Button.of(SHOP);

            @Override
            public Setup setup() {
                return Setup.named("Home").has(List.of(NAV_BAR));
            }
        }
    }

    /** A bot's {@code Screens} class with no group. */
    public static final class Plain {

        public static final Home HOME = new Home();

        public static final class Home extends Screen {
            public final Button shop = Button.of(SHOP);

            @Override
            public Setup setup() {
                return Setup.named("Home");
            }
        }
    }

    @Test
    void aScreensPartsIncludeItsGroupsUnderTheGroupsName() {
        ScreenGraph map = ScreenMaps.read(Bot.class);

        assertEquals(List.of("shop", "NAV_BAR.home", "NAV_BAR.character"),
                List.copyOf(map.screen("HOME").orElseThrow().inputs().keySet()));
        assertEquals(List.of("NAV_BAR"), List.copyOf(map.groups().keySet()));
        assertEquals(List.of("home", "character"), List.copyOf(map.groups().get("NAV_BAR").inputs().keySet()));
        assertEquals("Nav bar", map.groups().get("NAV_BAR").setup().name());
        assertSame(Bot.NAV_BAR.character, map.input("HOME", "NAV_BAR.character").orElseThrow(),
                "a folded part is the group's own input");
        assertEquals("NAV_BAR", map.groupOf("HOME", "NAV_BAR.character").orElseThrow());
        assertTrue(map.groupOf("HOME", "shop").isEmpty(), "a screen's own field is no group's");
    }

    /** A bot's {@code Screens} class whose screen has a group no constant holds. */
    public static final class Unnamed {

        public static final Bot.NavBar NAV_BAR = new Bot.NavBar();
        public static final Home HOME = new Home();

        public static final class Home extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Home").has(List.of(new Bot.NavBar()));
            }
        }
    }

    @Test
    void aGroupNoConstantHoldsIsRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> ScreenMaps.read(Unnamed.class));
        assertTrue(refused.getMessage().contains("no static final constant"), refused.getMessage());
    }

    @Test
    void aMapWithoutGroupsReadsAsBefore() {
        ScreenGraph map = ScreenMaps.read(Plain.class);

        assertTrue(map.groups().isEmpty());
        assertEquals(List.of("shop"), List.copyOf(map.screen("HOME").orElseThrow().inputs().keySet()));
    }
}
