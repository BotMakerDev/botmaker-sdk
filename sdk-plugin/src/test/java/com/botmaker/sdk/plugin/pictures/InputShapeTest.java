// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.internal.screens.RowShapes;
import com.botmaker.sdk.plugin.ObjectRow;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputShapeTest {

    /** Inputs whose traits the shape reads as the evaluated input says them. */
    private static final List<String> PLAIN = List.of(
            "Button.of(Pictures.OK)",
            "Button.of(Pictures.OK).tried()",
            "Button.of(Pictures.OK).tried().untried()",
            "Button.of(Pictures.OK).never(\"costs gems\")",
            "Button.of(Pictures.OK).never(\"costs gems\").untried()",
            "Button.of(Pictures.OK).never(\"costs gems\").free()",
            "Button.of(Pictures.OK).free().never(\"costs gems\")",
            "Button.of(Pictures.OK).failed(\"no change\")",
            "Button.of(Pictures.OK).failed(\"no change\").tried()",
            "Button.of(Pictures.OK).tried().failed(\"no change\")",
            "Button.of(Pictures.OK).locked(Pictures.LOCK)",
            "Button.of(Pictures.OK).locked(Pictures.LOCK).untried()",
            "Button.of(Pictures.OK).leaving().info().occasional()",
            "TextField.of(Pictures.SEARCH).leaving()",
            "Strip.of(Scroll.wheel(-5), List.of(Pictures.A, Pictures.B)).tried()",
            "Hotkey.of(Key.Q).info()");

    @Test
    void anInputsTraitsReadAsTheBotSaysThem() {
        for (String java : PLAIN) {
            Expr<Input> written = ObjectRow.read(Input.class, java);
            Input input = SdkExprs.value(written).orElseThrow();
            InputShape shape = InputShape.of(written);
            assertEquals(Optional.ofNullable(input.never()), shape.never(), java);
            assertEquals(input.locked() != null, shape.locked(), java);
            assertEquals(input.isTried(), shape.tried(), java);
            assertEquals(input.isLeaving(), shape.leaving(), java);
            assertEquals(Optional.ofNullable(input.failed()), shape.failed(), java);
            assertEquals(input.isInfo(), shape.info(), java);
            assertEquals(input.isOccasional(), shape.occasional(), java);
        }
    }

    @Test
    void anInputsTraitsSayHowItActsAsAMapCardDoes() {
        Map<String, String> said = new LinkedHashMap<>();
        said.put("Button.of(Pictures.OK).when(Bot::eventOn)", "");
        said.put("Button.of(Pictures.OK).repeated()", "repeated");
        said.put("Button.cycling(List.of(Pictures.A, Pictures.B))", "cycling");
        said.put("Button.of(Pictures.OK).dragsOnto(Pictures.SLOT)", "dragged onto slot");
        said.put("Button.of(Pictures.OK).dragsOnto(Pictures.SLOT).dragTime(Duration.ofMillis(800))",
                "dragged onto slot, 800 ms");
        said.put("Button.of(Pictures.OK).dragsOnto(Pictures.SLOT).gesture(Gesture.DOUBLE_CLICK)", "");
        said.put("Button.of(Pictures.OK).unlike(List.of(Pictures.A, Pictures.B))", "unlike a, b");
        said.put("Button.of(Caption.of(Words.of(\"Claim\"), Area.of(Pictures.A, 0, 0, 1, 1)))", "reads \"Claim\"");
        said.put("TextField.of(Pictures.SEARCH).typesParameter(Login::email).submitting()",
                "types the parameter Login::email, then Enter");
        said.put("TextField.of(Pictures.SEARCH).typesSecret(Login::password)", "types the secret Login::password");
        said.put("TextField.of(Pictures.SEARCH)", "types the body's text");
        said.put("Strip.of(Scroll.wheel(-5), List.of(Pictures.A, Pictures.B))", "wheel -5, not measured");
        said.put("Tree.of(List.of(Node.of(Pictures.A), Node.of(Pictures.B).after(List.of(Pictures.A)))).dragged()",
                "dragged, 2 nodes, 1 not placed");
        said.put("Hotkey.of(Key.Q)", "");
        said.put("Custom.of(Bot::solve)", "Bot::solve");
        said.put("Scrolling.of(Area.of(Pictures.LIST, 0, 0, 1, 1), Scroll.wheel(-5))",
                "area vertical from list, wheel -5, not measured, not surveyed");
        said.forEach((java, traits) -> assertEquals(traits, InputTraits.of(ObjectRow.read(Input.class, java)), java));
    }

    @Test
    void theParameterAFieldTypesIsTheOneItsLastCallNames() {
        Map<String, Optional<String>> typed = new LinkedHashMap<>();
        typed.put("TextField.of(Pictures.SEARCH).typesParameter(Login::email).submitting()",
                Optional.of("Login::email"));
        typed.put("TextField.of(Pictures.SEARCH).typesSecret(Login::password)", Optional.of("Login::password"));
        typed.put("TextField.of(Pictures.SEARCH).typesParameter(Login::email).typesSecret(Login::password)",
                Optional.of("Login::password"));
        typed.put("TextField.of(Pictures.SEARCH).typesParameter(Login::email).types(Words.of(\"Lia\"))",
                Optional.empty());
        typed.put("Button.of(Pictures.SEARCH).typesParameter(Login::email)", Optional.of("Login::email"));
        typed.put("TextField.of(Pictures.SEARCH)", Optional.empty());
        typed.put("Button.of(Pictures.OK)", Optional.empty());
        typed.put("Custom.of(Bot::solve)", Optional.empty());
        typed.forEach((java, parameter) ->
                assertEquals(parameter, InputTraits.typedParameter(ObjectRow.read(Input.class, java)), java));
    }

    @Test
    void aShapedReadoutReadsTheComponentsItsFieldsName() {
        Expr<Readout> rows = ObjectRow.read(Readout.class, "Readout.each(Pictures.A).fields("
                + "ShapeField.of(Shapes.Account::email, Readout.element(Element.byId(\"mail\"))), "
                + "ShapeField.of(Shapes.Account::games, Readout.element(Element.byId(\"game\")).fields("
                + "ShapeField.of(Shapes.Game::title, Readout.element(Element.byId(\"title\"))))))");
        assertTrue(ShapeFields.reads(rows, RowShapes.named("Shapes.Account::email")));
        assertFalse(ShapeFields.reads(rows, RowShapes.named("Shapes.Account::name")), "no field reads it");
        assertFalse(ShapeFields.reads(rows, RowShapes.named("Shapes.Account::games")), "rows, not a text");
        assertFalse(ShapeFields.reads(rows, RowShapes.named("Shapes.Game::title")), "another record's");

        Expr<Readout> twice = ObjectRow.read(Readout.class, "Readout.each(Pictures.A).fields("
                + "ShapeField.of(Shapes.Account::name, Readout.element(Element.byId(\"name\")))).fields("
                + "ShapeField.of(Shapes.Account::email, Readout.element(Element.byId(\"mail\"))))");
        assertTrue(ShapeFields.reads(twice, RowShapes.named("Shapes.Account::name")));
        assertTrue(ShapeFields.reads(twice, RowShapes.named("Shapes.Account::email")), "written twice, they add up");
    }

    @Test
    void aConditionIsKeptAsWrittenAndMakesItComeAndGo() {
        InputShape shape = InputShape.of(ObjectRow.read(Input.class, "Button.of(Pictures.OK).when(Bot::eventOn)"));
        assertTrue(shape.occasional());
        assertEquals(Optional.of("Bot::eventOn"), shape.when().flatMap(Expr::label));
    }

    @Test
    void aConditionReadsAsAMapCardSaysIt() {
        Map<String, String> said = new LinkedHashMap<>();
        said.put("Bot::eventOn", "Bot::eventOn");
        said.put("Need.when(Progress::gold).atLeast(5)", "Progress::gold at least 5");
        said.put("Need.when(Progress::name).is(\"Lia\")", "Progress::name is \"Lia\"");
        said.put("Need.when(Progress::boss).isTrue()", "Progress::boss is true");
        said.put("Need.when(Progress::name).isUnset()", "Progress::name is unset");
        said.put("Need.atMost(Progress::gold, 9)", "Progress::gold at most 9");
        said.put("Need.is(Progress::boss)", "Progress::boss is true");
        said.forEach((java, words) -> assertEquals(words, ConditionWords.of(InputShape.of(ObjectRow.read(Input.class,
                "Button.of(Pictures.OK).when(" + java + ")")).when()), java));
    }

    @Test
    void customCodeCountsTriedAndActsOnNoPicture() {
        InputShape shape = InputShape.of(ObjectRow.read(Input.class, "Custom.of(Bot::solve)"));
        assertTrue(shape.tried());
        assertEquals(Optional.empty(), shape.picture());
    }

    @Test
    void thePictureIsTheButtonsOrTheStripsFirst() {
        assertEquals(Optional.of("ok"),
                InputShape.of(ObjectRow.read(Input.class, "Button.of(Pictures.OK).tried()")).picture());
        assertEquals(Optional.of("a"), InputShape.of(ObjectRow.read(Input.class,
                "Strip.of(Scroll.wheel(-5), List.of(Pictures.A, Pictures.B))")).picture());
        assertFalse(InputShape.of(ObjectRow.read(Input.class, "Hotkey.of(Key.Q)")).picture().isPresent());
    }
}
