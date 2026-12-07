// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    /** A bot's {@code Screens} class whose screens leave by a nav bar with a back of its own. */
    public static final class Tabs {

        public static final NavBar NAV_BAR = new NavBar();
        public static final Home HOME = new Home();
        public static final World WORLD = new World();
        public static final Character CHARACTER = new Character();
        public static final Gear GEAR = new Gear();
        public static final Gift GIFT = new Gift();

        public static final class NavBar extends Group {
            public final Button home = Button.of(NAV_HOME);
            public final Button character = Button.of(NAV_CHARACTER);
            public final Button close = Button.of(new ImageTemplate("images/nav_close.png"));

            @Override
            public GroupSetup setup() {
                return GroupSetup.named("Nav bar").back(NAV_BAR.close);
            }
        }

        public static final class Home extends Screen {
            public final Button world = Button.of(new ImageTemplate("images/world.png"));
            public final Button gift = Button.of(new ImageTemplate("images/gift.png"));

            @Override
            public Setup setup() {
                return Setup.named("Home").has(List.of(NAV_BAR)).selected(NAV_BAR.home);
            }
        }

        public static final class World extends Screen {
            public final Button exit = Button.of(new ImageTemplate("images/exit.png"));

            @Override
            public Setup setup() {
                return Setup.named("World").from(HOME.world).has(List.of(NAV_BAR)).back(WORLD.exit);
            }
        }

        public static final class Character extends Screen {
            public final Button gear = Button.of(new ImageTemplate("images/gear.png"));

            @Override
            public Setup setup() {
                return Setup.named("Character").from(NAV_BAR.character).has(List.of(NAV_BAR))
                        .selected(NAV_BAR.character);
            }
        }

        /** A page under Character whose bar still shows character selected. */
        public static final class Gear extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Gear").from(CHARACTER.gear).has(List.of(NAV_BAR)).selected(NAV_BAR.character);
            }
        }

        /** A popup over Home, which shows no bar of its own. */
        public static final class Gift extends Screen {
            public final Button ok = Button.of(new ImageTemplate("images/ok.png"));

            @Override
            public Setup setup() {
                return Setup.named("Gift").from(HOME.gift).popup().back(GIFT.ok);
            }
        }
    }

    private static List<ScreenGraph.Edge> into(ScreenGraph map, String to, String input) {
        return map.edges().stream().filter(e -> e.to().equals(to) && input.equals(e.input())).toList();
    }

    @Test
    void aWayThroughAGroupInputLeavesFromEveryScreenWithTheGroup() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        assertEquals(List.of("HOME", "WORLD"),
                into(map, "CHARACTER", "NAV_BAR.character").stream().map(ScreenGraph.Edge::from).toList(),
                "not from Character itself, nor from Gear, whose selected tab it is, nor from the popup");
        assertEquals(Optional.of(new InputName("WORLD", "NAV_BAR.character")),
                map.nameOn("WORLD", Tabs.NAV_BAR.character));
        assertEquals(Optional.of("CHARACTER"), map.opens("WORLD", "NAV_BAR.character"));
        assertEquals("WORLD", map.holder(into(map, "CHARACTER", "NAV_BAR.character").get(1)));
    }

    @Test
    void aGroupInputNamedByReferenceIsTheFirstScreenWithTheGroups() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        assertEquals(Optional.of(new InputName("HOME", "NAV_BAR.character")),
                map.nameOf(BotConstants.input("NAV_BAR", "character")));
    }

    @Test
    void aScreensOwnFieldWinsOverAGroupOfTheSameName() {
        ScreenGraph map = ScreenGraph.ofScreens(Map.of("SHOP", new Plain.Home()), Map.of("SHOP", new Bot.NavBar()));

        assertEquals(Optional.of(new InputName("SHOP", "shop")), map.nameOf(BotConstants.input("SHOP", "shop")),
                "Screens.SHOP.shop, though Groups.SHOP is a group too");
    }

    @Test
    void aPopupOverABarScreenDoesNotLeaveByTheBar() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        assertTrue(map.edges().stream().filter(e -> e.from().equals("GIFT"))
                .noneMatch(e -> e.input() != null && e.input().startsWith("NAV_BAR.")), map.edges().toString());
    }

    @Test
    void aGroupsBackIsTheBackOfEachScreenWithIt() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        ScreenGraph.Edge back = map.edges().stream().filter(e -> e.back() && e.from().equals("CHARACTER"))
                .findFirst().orElseThrow();
        assertEquals("NAV_BAR.close", back.input());
        assertSame(Tabs.NAV_BAR.close, back.via());
        assertTrue(map.isBack("CHARACTER", "NAV_BAR.close"));
    }

    @Test
    void aScreensOwnBackWinsOverItsGroups() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        ScreenGraph.Edge back = map.edges().stream().filter(e -> e.back() && e.from().equals("WORLD"))
                .findFirst().orElseThrow();
        assertEquals("exit", back.input());
        assertFalse(map.isBack("WORLD", "NAV_BAR.close"));
    }

    @Test
    void aGroupsBackIsNoScreensOwn() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        MapScreen character = map.screen("CHARACTER").orElseThrow();
        assertNull(character.back(), "what an edit writes back stays the screen's own");
        assertSame(Tabs.NAV_BAR.close, map.wayBack("CHARACTER"));
    }

    @Test
    void aSelectedTabOpensNothing() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        assertEquals(Optional.of("CHARACTER"), map.opens("HOME", "NAV_BAR.character"));
        assertTrue(map.opens("CHARACTER", "NAV_BAR.character").isEmpty(), "Character's own tab");
        assertTrue(map.opens("GEAR", "NAV_BAR.character").isEmpty(), "Gear's selected tab");
    }

    /** A bot's {@code Screens} class whose Home is opened by the bar's own home tab. */
    public static final class HomeTab {

        public static final Tabs.NavBar NAV_BAR = new Tabs.NavBar();
        public static final Loading LOADING = new Loading();
        public static final World WORLD = new World();
        public static final Home HOME = new Home();

        public static final class Loading extends Screen {
            public final Button go = Button.of(new ImageTemplate("images/go.png"));

            @Override
            public Setup setup() {
                return Setup.named("Loading");
            }
        }

        public static final class World extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("World").from(LOADING.go).has(List.of(NAV_BAR));
            }
        }

        public static final class Home extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Home").from(NAV_BAR.home).has(List.of(NAV_BAR)).selected(NAV_BAR.home);
            }
        }
    }

    @Test
    void aScreenOpenedByItsOwnGroupsTabComesFromAnotherScreenWithIt() {
        ScreenGraph map = ScreenMaps.read(HomeTab.class);

        assertEquals(Optional.of("WORLD"), map.parent("HOME"));
        assertEquals(List.of("WORLD"), into(map, "HOME", "NAV_BAR.home").stream().map(ScreenGraph.Edge::from)
                .toList());
        assertTrue(map.edges().stream().noneMatch(e -> e.from().equals(e.to())), map.edges().toString());
    }

    @Test
    void aMapWithoutGroupsReadsAsBefore() {
        ScreenGraph map = ScreenMaps.read(Plain.class);

        assertTrue(map.groups().isEmpty());
        assertEquals(List.of("shop"), List.copyOf(map.screen("HOME").orElseThrow().inputs().keySet()));
    }
}
