// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params.fixture;

import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.internal.params.fixture.params.bot.Hero;
import com.botmaker.sdk.internal.params.fixture.params.bot.Veteran;
import com.botmaker.sdk.internal.params.fixture.params.bot.Wallet;
import com.botmaker.sdk.internal.screens.MapFixtures;

import java.time.Duration;

/** A bot's map, for {@code RunFactsTest}, {@code NeedTest} and {@code ReadoutIntoTest}. */
public final class Screens {

    private Screens() {}

    public static final class Home extends Screen {
        public final Readout level = Readout.text(MapFixtures.area(0, 0, 40, 20)).into(Hero::level);
        public final Readout player = Readout.text(MapFixtures.area(0, 20, 80, 20)).into(Hero::kind);
        public final Readout badge = Readout.text(MapFixtures.area(0, 40, 80, 20)).into(Hero::badge);
        public final Readout veteran = Readout.text(MapFixtures.area(0, 60, 80, 20)).into(Veteran::read);

        @Override
        public Setup setup() {
            return Setup.named("Home");
        }
    }

    public static final class Shop extends Screen {
        public final Readout coins = Readout.text(MapFixtures.area(0, 0, 40, 20)).into(Wallet::coins)
                .staleAfter(Duration.ofMinutes(10));
        public final Readout owner = Readout.text(MapFixtures.area(0, 20, 80, 20)).into(Wallet::owner);
        public final Readout rank = Readout.text(MapFixtures.area(0, 40, 80, 20)).into(Wallet::rank);
        public final Readout sale = Readout.text(MapFixtures.area(0, 60, 80, 20)).into(Wallet::sale);
        public final Readout saleBadge = Readout.text(MapFixtures.area(0, 80, 80, 20)).into(Wallet::sale);
        public final Readout tips = Readout.text(MapFixtures.area(0, 100, 80, 20)).into(Wallet::tips);
        public final Readout recent = Readout.element(Element.byId("title"))
                .fields(ShapeField.of(Shapes.Visit::app, Readout.element(Element.byId("title"))),
                        ShapeField.of(Shapes.Visit::when, Readout.element(Element.byId("summary"))))
                .into(Wallet::recent);
        public final Readout last = Readout.element(Element.byId("title"))
                .fields(ShapeField.of(Shapes.Visit::app, Readout.element(Element.byId("title"))))
                .into(Wallet::last);

        @Override
        public Setup setup() {
            return Setup.named("Shop");
        }
    }
}
