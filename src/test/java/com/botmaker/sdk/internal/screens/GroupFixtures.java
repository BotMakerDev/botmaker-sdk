// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.List;

/** Bots' {@code Screens} classes with groups, for the tests of markers, twins and the audit (spec 2026-12-07). */
public final class GroupFixtures {

    private GroupFixtures() {}

    public static final ImageTemplate NAV_HOME = new ImageTemplate("images/nav_home.png");
    public static final ImageTemplate NAV_HOME_SELECTED = new ImageTemplate("images/nav_home_selected.png");
    public static final ImageTemplate NAV_CHARACTER = new ImageTemplate("images/nav_character.png");
    public static final ImageTemplate NAV_CHARACTER_SELECTED = new ImageTemplate("images/nav_character_selected.png");
    public static final ImageTemplate NAV_SHOP = new ImageTemplate("images/nav_shop.png");
    public static final ImageTemplate WORLD_TITLE = new ImageTemplate("images/world_title.png");
    public static final ImageTemplate FRAME_CLOSE = new ImageTemplate("images/frame_close.png");

    /** A nav bar of tabs, each but the shop with a selected look, on Home, World and Character; a popup without it. */
    public static final class Bar {

        public static final NavBar NAV_BAR = new NavBar();
        public static final Home HOME = new Home();
        public static final World WORLD = new World();
        public static final Character CHARACTER = new Character();
        public static final Gift GIFT = new Gift();

        public static final class NavBar extends Group {
            public final Button home = Button.of(NAV_HOME)
                    .looks(List.of(Look.of(NAV_HOME_SELECTED, State.SELECTED))).marking();
            public final Button character = Button.of(NAV_CHARACTER)
                    .looks(List.of(Look.of(NAV_CHARACTER_SELECTED, State.SELECTED))).marking();
            public final Button shop = Button.of(NAV_SHOP).marking();

            @Override
            public GroupSetup setup() {
                return GroupSetup.named("Nav bar");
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
            public final Mark title = Mark.of(WORLD_TITLE);

            @Override
            public Setup setup() {
                return Setup.named("World").from(HOME.world).has(List.of(NAV_BAR));
            }
        }

        public static final class Character extends Screen {
            @Override
            public Setup setup() {
                return Setup.named("Character").from(NAV_BAR.character).has(List.of(NAV_BAR))
                        .selected(NAV_BAR.character);
            }
        }

        public static final class Gift extends Screen {
            public final Button ok = Button.of(new ImageTemplate("images/ok.png")).marking();

            @Override
            public Setup setup() {
                return Setup.named("Gift").from(HOME.gift).popup().back(GIFT.ok);
            }
        }
    }

    /** A screen field of its own group's picture, and one picture in two groups: both map errors. */
    public static final class Doubled {

        public static final NavBar NAV_BAR = new NavBar();
        public static final Frame FRAME = new Frame();
        public static final Home HOME = new Home();
        public static final Shop SHOP = new Shop();

        public static final class NavBar extends Group {
            public final Button home = Button.of(NAV_HOME).looks(List.of(Look.of(NAV_HOME_SELECTED, State.SELECTED)));
            public final Button close = Button.of(FRAME_CLOSE);

            @Override
            public GroupSetup setup() {
                return GroupSetup.named("Nav bar");
            }
        }

        public static final class Frame extends Group {
            public final Button close = Button.of(FRAME_CLOSE);

            @Override
            public GroupSetup setup() {
                return GroupSetup.named("Frame");
            }
        }

        public static final class Home extends Screen {
            public final Button goHome = Button.of(NAV_HOME);

            @Override
            public Setup setup() {
                return Setup.named("Home").has(List.of(NAV_BAR));
            }
        }

        /** A screen marked by its bar's selected look, as a field of its own. */
        public static final class Shop extends Screen {
            public final Mark lit = Mark.of(NAV_HOME_SELECTED);

            @Override
            public Setup setup() {
                return Setup.named("Shop").has(List.of(NAV_BAR));
            }
        }
    }
}
