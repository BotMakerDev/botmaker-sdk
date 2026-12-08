// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Groups: parts many screens show, declared once in the bot's {@code Screens} (spec 2026-12-07). */
public class ScreenGroupsTest {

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
    void aScreensGroupPartsAreKeyedByTheirGroup() {
        ScreenGraph map = ScreenMaps.read(Bot.class);
        PartKey character = PartKey.of("NAV_BAR", "character");

        MapScreen home = map.screen("HOME").orElseThrow();
        assertEquals(List.of("shop"), List.copyOf(home.inputs().keySet()), "its own inputs only");
        assertEquals(List.of(PartKey.own("shop"), PartKey.of("NAV_BAR", "home"), character),
                List.copyOf(home.allInputs().keySet()));
        assertEquals(List.of("NAV_BAR"), List.copyOf(map.groups().keySet()));
        assertEquals(List.of("home", "character"), List.copyOf(map.groups().get("NAV_BAR").inputs().keySet()));
        assertEquals("Nav bar", map.groups().get("NAV_BAR").setup().name());
        assertSame(Bot.NAV_BAR.character, map.input("HOME", character).orElseThrow(),
                "a group's part is the group's own input");
        assertEquals(Optional.of(character), map.keyOn("HOME", Bot.NAV_BAR.character));
        assertEquals(Optional.of(PartKey.own("shop")), map.keyOn("HOME", home.inputs().get("shop")),
                "a screen's own field is no group's");
        assertEquals("NAV_BAR.character", character.toString());
        assertEquals(BotConstants.input("NAV_BAR", "character"), character.reference("HOME"),
                "its reference names the group, whichever screen shows it");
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

    private static List<ScreenGraph.Edge> into(ScreenGraph map, String to, PartKey input) {
        return map.edges().stream().filter(e -> e.to().equals(to) && input.equals(e.input())).toList();
    }

    @Test
    void aWayThroughAGroupInputLeavesFromEveryScreenWithTheGroup() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        PartKey character = PartKey.of("NAV_BAR", "character");
        assertEquals(List.of("HOME", "WORLD"),
                into(map, "CHARACTER", character).stream().map(ScreenGraph.Edge::from).toList(),
                "not from Character itself, nor from Gear, whose selected tab it is, nor from the popup");
        assertEquals(Optional.of(character), map.keyOn("WORLD", Tabs.NAV_BAR.character));
        assertEquals(Optional.of("CHARACTER"), map.opens("WORLD", character));
        assertEquals("WORLD", map.holder(into(map, "CHARACTER", character).get(1)));
    }

    @Test
    void aGroupInputIsNamedByItsGroupAsTheBotsJavaNamesIt() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        assertEquals(Optional.of(new InputName("NAV_BAR", "character")),
                map.nameOf(BotConstants.input("NAV_BAR", "character")));
        assertEquals(Optional.of(new InputName("NAV_BAR", "character")), map.nameOf(Tabs.NAV_BAR.character));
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
                .noneMatch(e -> e.input() instanceof PartKey.OfGroup), map.edges().toString());
    }

    @Test
    void aGroupsBackIsTheBackOfEachScreenWithIt() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        ScreenGraph.Edge back = map.edges().stream().filter(e -> e.back() && e.from().equals("CHARACTER"))
                .findFirst().orElseThrow();
        assertEquals(PartKey.of("NAV_BAR", "close"), back.input());
        assertSame(Tabs.NAV_BAR.close, back.via());
        assertTrue(map.isBack("CHARACTER", PartKey.of("NAV_BAR", "close")));
    }

    @Test
    void aScreensOwnBackWinsOverItsGroups() {
        ScreenGraph map = ScreenMaps.read(Tabs.class);

        ScreenGraph.Edge back = map.edges().stream().filter(e -> e.back() && e.from().equals("WORLD"))
                .findFirst().orElseThrow();
        assertEquals(PartKey.own("exit"), back.input());
        assertFalse(map.isBack("WORLD", PartKey.of("NAV_BAR", "close")));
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

        PartKey character = PartKey.of("NAV_BAR", "character");
        assertEquals(Optional.of("CHARACTER"), map.opens("HOME", character));
        assertTrue(map.opens("CHARACTER", character).isEmpty(), "Character's own tab");
        assertTrue(map.opens("GEAR", character).isEmpty(), "Gear's selected tab");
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
        assertEquals(List.of("WORLD"), into(map, "HOME", PartKey.of("NAV_BAR", "home")).stream().map(ScreenGraph.Edge::from)
                .toList());
        assertTrue(map.edges().stream().noneMatch(e -> e.from().equals(e.to())), map.edges().toString());
    }

    @Test
    void aMapWithoutGroupsReadsAsBefore() {
        ScreenGraph map = ScreenMaps.read(Plain.class);

        assertTrue(map.groups().isEmpty());
        assertEquals(List.of("shop"), List.copyOf(map.screen("HOME").orElseThrow().inputs().keySet()));
    }

    /** Home opens World; World opens Stage and Cave; both show the shared back button, Stage's landing on Home. */
    public static final class Landing {

        public static final Back BACK = new Back();
        public static final Home HOME = new Home();
        public static final World WORLD = new World();
        public static final Stage STAGE = new Stage();
        public static final Cave CAVE = new Cave();
        public static final Mine MINE = new Mine();

        public static final class Back extends Group {
            public final Button close = Button.of(new ImageTemplate("images/back.png"));

            @Override
            public GroupSetup setup() {
                return GroupSetup.named("Back").back(BACK.close);
            }
        }

        public static final class Home extends Screen {
            public final Button world = Button.of(new ImageTemplate("images/world.png"));

            @Override
            public Setup setup() {
                return Setup.named("Home");
            }
        }

        public static final class World extends Screen {
            public final Button stage = Button.of(new ImageTemplate("images/stage.png"));
            public final Button cave = Button.of(new ImageTemplate("images/cave.png"));
            public final Button mine = Button.of(new ImageTemplate("images/mine.png"));

            @Override
            public Setup setup() {
                return Setup.named("World").from(HOME.world);
            }
        }

        /** A screen left by a button of its own, landing on Home. */
        public static final class Mine extends Screen {
            public final Button exit = Button.of(new ImageTemplate("images/exit.png"));

            @Override
            public Setup setup() {
                return Setup.named("Mine").from(WORLD.mine).back(MINE.exit).backTo(HOME);
            }
        }

        public static final class Stage extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Stage").from(WORLD.stage).has(List.of(BACK)).backTo(HOME);
            }
        }

        public static final class Cave extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Cave").from(WORLD.cave).has(List.of(BACK));
            }
        }
    }

    /** Camp says it is reached through the shared back button, Den through Pit's own: neither is a way in. */
    public static final class ThroughBack {

        public static final Back BACK = new Back();
        public static final Home HOME = new Home();
        public static final Pit PIT = new Pit();
        public static final Hall HALL = new Hall();
        public static final Camp CAMP = new Camp();
        public static final Den DEN = new Den();
        public static final Quit QUIT = new Quit();
        public static final Title TITLE = new Title();

        /** A popup whose close, yes, opens Title. */
        public static final class Quit extends Screen {
            public final Button yes = Button.of(new ImageTemplate("images/yes.png"));

            @Override
            public Setup setup() {
                return Setup.named("Quit?").from(HOME.quit).back(QUIT.yes).popup();
            }
        }

        public static final class Title extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Title").from(QUIT.yes);
            }
        }

        public static final class Back extends Group {
            public final Button close = Button.of(new ImageTemplate("images/back.png"));

            @Override
            public GroupSetup setup() {
                return GroupSetup.named("Back").back(BACK.close);
            }
        }

        public static final class Home extends Screen {
            public final Button pit = Button.of(new ImageTemplate("images/pit.png"));
            public final Button hall = Button.of(new ImageTemplate("images/hall.png"));
            public final Button den = Button.of(new ImageTemplate("images/den.png"));
            public final Button quit = Button.of(new ImageTemplate("images/quit.png"));

            @Override
            public Setup setup() {
                return Setup.named("Home");
            }
        }

        public static final class Pit extends Screen {
            public final Button exit = Button.of(new ImageTemplate("images/exit.png"));

            @Override
            public Setup setup() {
                return Setup.named("Pit").from(HOME.pit).back(PIT.exit);
            }
        }

        public static final class Hall extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Hall").from(HOME.hall).has(List.of(BACK));
            }
        }

        public static final class Camp extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Camp").from(BACK.close);
            }
        }

        public static final class Den extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Den").from(PIT.exit).alsoFrom(List.of(Way.of(HOME.den)));
            }
        }
    }

    @Test
    void aWayInThroughABackIsNoEdge() {
        ScreenGraph map = ScreenMaps.read(ThroughBack.class);

        assertTrue(map.edges().stream().noneMatch(e -> e.to().equals("CAMP")), "the group's back opens nothing");
        assertEquals(List.of("HOME"), map.edges().stream().filter(e -> e.to().equals("DEN"))
                .map(ScreenGraph.Edge::from).toList(), "Pit's own back opens nothing; Home's button still does");
        assertEquals(List.of(new InputName("BACK", "close")), map.backWaysInto("CAMP"));
        assertEquals(List.of(new InputName("PIT", "exit")), map.backWaysInto("DEN"));
        assertEquals(List.of(), map.backWaysInto("PIT"));
        assertEquals(Optional.of("HOME"), map.parent("DEN"), "Den's next way in makes it known");
        assertEquals(Set.of("HOME"), map.opensFrom("DEN"));
        assertTrue(map.leads("PIT", PartKey.own("exit")).isEmpty(), "Pit's exit opens nothing");
    }

    @Test
    void aPopupsCloseMayOpenAPage() {
        ScreenGraph map = ScreenMaps.read(ThroughBack.class);

        assertEquals(List.of("QUIT"), map.edges().stream().filter(e -> e.to().equals("TITLE"))
                .map(ScreenGraph.Edge::from).toList(), "Quit?'s yes opens Title");
        assertEquals(List.of(), map.backWaysInto("TITLE"));
    }

    private static ScreenGraph.Edge backFrom(ScreenGraph map, String constant) {
        return map.edges().stream().filter(e -> e.back() && e.from().equals(constant)).findFirst().orElseThrow();
    }

    @Test
    void aBackToLandsWhereItSays() {
        ScreenGraph map = ScreenMaps.read(Landing.class);

        ScreenGraph.Edge back = backFrom(map, "STAGE");
        assertEquals("HOME", back.to());
        assertEquals(PartKey.of("BACK", "close"), back.input());
    }

    @Test
    void aWalkTakesABackToAfterComingFromElsewhere() {
        ScreenGraph map = ScreenMaps.read(Landing.class);

        List<ScreenGraph.Edge> path = map.pathTo("WORLD", "HOME",
                e -> !(e.back() && e.from().equals("WORLD"))).orElseThrow();
        assertEquals(List.of("STAGE", "HOME"), path.stream().map(ScreenGraph.Edge::to).toList(),
                "into Stage from World, then its back lands on Home though World opened it");
    }

    @Test
    void noBackToLandsOnTheOpener() {
        ScreenGraph map = ScreenMaps.read(Landing.class);

        assertEquals("WORLD", backFrom(map, "CAVE").to());
    }

    @Test
    void aScreensOwnBackHonoursBackTo() {
        ScreenGraph map = ScreenMaps.read(Landing.class);

        ScreenGraph.Edge back = backFrom(map, "MINE");
        assertEquals("HOME", back.to());
        assertEquals(PartKey.own("exit"), back.input());
        assertEquals(Optional.of("HOME"), map.goesTo("MINE", "exit"));
    }

    @Test
    void aGroupsPartGoesWhereAWalkPressingItLands() {
        ScreenGraph map = ScreenMaps.read(Landing.class);

        assertEquals(Optional.of("HOME"), map.goesTo("STAGE", PartKey.of("BACK", "close")), "Stage's back lands home");
        assertEquals(Optional.of("WORLD"), map.goesTo("CAVE", PartKey.of("BACK", "close")), "Cave's on its opener");
        assertEquals(Optional.of("WORLD"), map.goesTo("HOME", PartKey.own("world")));
    }

    @Test
    void aWayBackLandsOnTheScreenItWasOpenedFrom() {
        ScreenGraph map = ScreenMaps.read(Hud.class);
        PartKey claim = PartKey.own("claim");

        assertEquals(Optional.of("HOME"), map.goesTo("DOWNLOAD", claim, Optional.of("HOME")),
                "opened by the HUD on Home, its claim closes back to Home");
        assertEquals(Optional.of("STAGE"), map.goesTo("DOWNLOAD", claim, Optional.of("STAGE")));
        assertEquals(map.goesTo("DOWNLOAD", claim), map.goesTo("DOWNLOAD", claim, Optional.of("FARM")),
                "a screen that never opens it changes nothing");
        assertEquals(Optional.of("FARM"), map.goesTo("HOME", PartKey.own("farm"), Optional.of("STAGE")),
                "an input that opens a screen goes there, wherever it was come from");
    }

    /** A popup opened from a group two screens show, Stage first, closed by a button of its own. */
    public static final class Hud {

        public static final Bar BAR = new Bar();
        public static final Stage STAGE = new Stage();
        public static final Home HOME = new Home();
        public static final Farm FARM = new Farm();
        public static final Download DOWNLOAD = new Download();

        public static final class Bar extends Group {
            public final Button download = Button.of(new ImageTemplate("images/download.png"));

            @Override
            public GroupSetup setup() {
                return GroupSetup.named("Bar");
            }
        }

        public static final class Stage extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Stage").from(HOME.stage).has(List.of(BAR));
            }
        }

        public static final class Home extends Screen {
            public final Button stage = Button.of(new ImageTemplate("images/stage.png"));
            public final Button farm = Button.of(new ImageTemplate("images/farm.png"));

            @Override
            public Setup setup() {
                return Setup.named("Home").has(List.of(BAR));
            }
        }

        public static final class Farm extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Farm").from(HOME.farm);
            }
        }

        public static final class Download extends Screen {
            public final Button claim = Button.of(new ImageTemplate("images/claim.png"));

            @Override
            public Setup setup() {
                return Setup.named("Download").from(BAR.download).back(DOWNLOAD.claim).popup();
            }
        }
    }
}
