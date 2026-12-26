// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.bot.BotConstants;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SetupExprs}: a screen's setup edited as the bot wrote it, through the host's real grammar. Only the calls an
 * edit means change; the bot's other calls and its comments stay, and what is written evaluates to the setup the
 * object edit makes.
 */
class SetupExprsTest {

    private static final String SCREENS = "com.botmaker.sdk.api.screens.";
    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of());
    private static final Screen SHOP = BotConstants.screen("SHOP");

    /** {@code Screens.SHOP}, the one constant these bots name. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            return written.getFullyQualifiedName().equals("Screens.SHOP") ? Optional.of(SHOP) : Optional.empty();
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            return SHOP.equals(value) ? JavaValue.parse("Screens.SHOP") : Optional.empty();
        }
    };

    /** A host that knows no constant of the bot's. */
    private static final StudioServices SERVICES = (StudioServices) Proxy.newProxyInstance(
            SetupExprsTest.class.getClassLoader(), new Class<?>[]{StudioServices.class},
            (proxy, method, args) -> method.getReturnType() == List.class ? List.of()
                    : method.getReturnType() == Optional.class ? Optional.empty() : null);

    private static Expr<Setup> read(String java) {
        return GRAMMAR.expression(Setup.class, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
    }

    /** {@code java} as {@code edit} writes it, checked to make what {@code change} makes of its setup. */
    private static String edited(String java, UnaryOperator<Expr<Setup>> edit, UnaryOperator<Setup> change) {
        Expr<Setup> was = read(java);
        Expr<Setup> now = edit.apply(was);
        assertEquals(change.apply(was.value()), now.value());
        return GRAMMAR.write(now, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow().source();
    }

    @Test
    void aRenameChangesTheFactorysNameAndKeepsEveryCallAndComment() {
        String now = edited(SCREENS + "Setup.named(\"Home\")\n        // the shop's popup\n        .popup()",
                x -> SetupExprs.named(x, "Shop"), s -> s.name("Shop"));
        assertTrue(now.contains("Setup.named(\"Shop\")") && now.contains("// the shop's popup")
                && now.contains(".popup()"), now);
        assertFalse(now.contains(".name("), now);
    }

    @Test
    void aSetupOfItsNameAloneIsRenamed() {
        String now = edited(SCREENS + "Setup.named(\"Home\")", x -> SetupExprs.named(x, "Shop"), s -> s.name("Shop"));
        assertTrue(now.endsWith("Setup.named(\"Shop\")"), now);
    }

    @Test
    void aChangedPickKeepsTheWaysOtherCalls() {
        Way had = Way.onItsOwn(SHOP).pick(Pick.each(Order.WEST));
        Way way = Way.onItsOwn(SHOP).pick(Pick.each(Order.EAST));
        String java = SCREENS + "Setup.named(\"Home\").popup().alsoFrom(java.util.List.of(" + SCREENS
                + "Way.onItsOwn(Screens.SHOP)\n        // through the list\n        .pick(" + SCREENS
                + "Pick.each(" + SCREENS + "Order.WEST))))";
        String now = edited(java, x -> SetupExprs.ways(SERVICES, x, s -> s.alsoFrom(List.of(way))),
                s -> s.alsoFrom(List.of(way)));
        assertTrue(now.contains("// through the list") && now.contains("EAST") && !now.contains("WEST"), now);
        assertFalse(had.equals(way));
    }

    @Test
    void anOverlayTakesOutTheKindItOverrides() {
        String now = edited(SCREENS + "Setup.named(\"Home\").tab().notes(\"kept\")",
                x -> SetupExprs.overlay(x, true), Setup::overlay);
        assertTrue(now.contains(".overlay()") && now.contains(".notes(\"kept\")"), now);
        assertFalse(now.contains(".tab()"), now);
        for (String other : List.of(".start()", ".tab()")) {
            String left = edited(SCREENS + "Setup.named(\"Home\").overlay()",
                    x -> other.equals(".tab()") ? SetupExprs.tab(x, true) : SetupExprs.start(x, true),
                    s -> other.equals(".tab()") ? s.tab() : s.start());
            assertTrue(left.endsWith("Setup.named(\"Home\")" + other), left);
        }
    }

    @Test
    void aPopupMadeAnOverlayIsWrittenInTheNewWord() {
        String popup = SCREENS + "Setup.named(\"Home\").popup()";
        String now = edited(popup, x -> SetupExprs.overlay(x, true), Setup::overlay);
        assertTrue(now.endsWith("Setup.named(\"Home\").overlay()"), now);
        String tree = edited(popup, x -> SetupExprs.overlay(x, false), Setup::notOverlay);
        assertTrue(tree.endsWith("Setup.named(\"Home\")"), tree);
    }

    @Test
    void aPanelMadeAnOverlayIsWrittenInTheNewWord() {
        String panel = SCREENS + "Setup.named(\"Home\").panelOf(Screens.SHOP)";
        String now = edited(panel, x -> SetupExprs.overlay(x, true), Setup::overlay);
        assertTrue(now.endsWith("Setup.named(\"Home\").overlay()"), now);
        String tree = edited(panel, x -> SetupExprs.overlay(x, false), Setup::notOverlay);
        assertTrue(tree.endsWith("Setup.named(\"Home\")"), tree);
    }

    @Test
    void aSetupThatCannotBeReadOnlyLosesItsKindCalls() {
        String java = SCREENS + "Setup.named(\"Home\").panelOf(Screens.OTHER).popup()";
        Expr<Setup> was = read(java);
        assertThrows(Expr.Unreadable.class, was::value);
        String now = GRAMMAR.write(SetupExprs.ofTheTree(was), SourceNode.parse(java).orElseThrow(), NAMES)
                .orElseThrow().source();
        assertTrue(now.endsWith("Setup.named(\"Home\")"), now);
    }

    @Test
    void aClearedValueTakesItsCallOff() {
        String now = edited(SCREENS + "Setup.named(\"Home\").notes(\"old\").popup()",
                x -> SetupExprs.value(x, SetupExprs.NOTES, null), s -> s.notes(null));
        assertFalse(now.contains("notes"), now);
        assertTrue(now.contains(".popup()"), now);
    }

    @Test
    void aValueIsSetInPlace() {
        String now = edited(SCREENS + "Setup.named(\"Home\").notes(\"old\").popup()",
                x -> SetupExprs.value(x, SetupExprs.NOTES, Expr.of("new")), s -> s.notes("new"));
        assertTrue(now.contains(".notes(\"new\").popup()") && !now.contains("old"), now);
    }

    @Test
    void aWayInOnItsOwnIsWrittenAsAfterTheScreen() {
        Way way = Way.onItsOwn(SHOP);
        String now = edited(SCREENS + "Setup.named(\"Home\").popup()",
                x -> SetupExprs.ways(SERVICES, x, s -> s.fromWay(way)), s -> s.fromWay(way));
        assertTrue(now.contains(".popup()") && now.contains(".after(Screens.SHOP)"), now);
    }

    @Test
    void anotherWayInKeepsTheTreesAsWritten() {
        Way way = Way.onItsOwn(SHOP).pick(Pick.each(Order.WEST));
        String java = SCREENS + "Setup.named(\"Home\")\n        // the tree's\n        .after(Screens.SHOP)";
        String now = edited(java, x -> SetupExprs.ways(SERVICES, x, s -> s.alsoFrom(List.of(way))),
                s -> s.alsoFrom(List.of(way)));
        assertTrue(now.contains("// the tree's") && now.contains(".after(Screens.SHOP)") && now.contains("alsoFrom(")
                        && now.contains("Pick.each("),
                now);
    }

    @Test
    void aLookNotWrittenAsAListIsRefused() {
        assertThrows(Expr.Refused.class, () -> SetupExprs.variant(read(SCREENS + "Setup.named(\"Home\")"),
                "night", x -> x, v -> v));
    }
}
