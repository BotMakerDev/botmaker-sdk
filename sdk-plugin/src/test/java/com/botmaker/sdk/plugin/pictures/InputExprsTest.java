// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link InputExprs}: an input edited as the bot wrote it, through the host's real grammar. Only the calls an edit
 * means change, and what is written evaluates to what the object edit makes.
 */
class InputExprsTest {

    private static final String SCREENS = "com.botmaker.sdk.api.screens.";
    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of());
    private static final Caption OK = Caption.of(Words.of("OK"), Area.ofFrame(0, 0, 1, 1));

    private static final ImageTemplate BUY = new ImageTemplate("buy.png");

    /** {@code Captions.OK} and {@code Pictures.BUY}, the constants these bots name, and the gestures spelled. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            return switch (written.getFullyQualifiedName()) {
                case "Captions.OK" -> Optional.of(OK);
                case "Pictures.BUY" -> Optional.of(BUY);
                default -> Optional.empty();
            };
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            if (value instanceof Gesture gesture) return JavaValue.parse(SCREENS + "Gesture." + gesture.name());
            if (BUY.equals(value)) return JavaValue.parse("Pictures.BUY");
            return OK.equals(value) ? JavaValue.parse("Captions.OK") : Optional.empty();
        }
    };

    private static Expr<Input> read(String java) {
        return GRAMMAR.expression(Input.class, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
    }

    /** {@code java} as {@code edit} writes it, checked to make what {@code change} makes of its input. */
    private static String edited(String java, UnaryOperator<Expr<Input>> edit, UnaryOperator<Input> change) {
        Expr<Input> was = read(java);
        Expr<Input> now = edit.apply(was);
        assertEquals(change.apply(was.value()), now.value());
        return GRAMMAR.write(now, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow().source();
    }

    @Test
    void untriedTakesOnlyTheOutcomeOff() {
        String now = edited(SCREENS + "Button.of(Captions.OK).tried()\n        // only tells\n        .info()",
                InputExprs::untried, in -> Button.of(OK).info());
        assertTrue(now.contains(".info()") && now.contains("// only tells"), now);
        assertFalse(now.contains(".tried()"), now);
    }

    @Test
    void aGestureGoesOnTheButtonsOwnCalls() {
        // The empty grammar reads no enum, so the bot's button starts with none.
        String now = edited(SCREENS + "Button.of(Captions.OK).info()",
                x -> InputExprs.gestured(x, Gesture.RIGHT, null), in -> ((Button) in).gesture(Gesture.RIGHT));
        assertTrue(now.contains("Gesture.RIGHT") && now.contains(".info()"), now);
    }

    @Test
    void aButtonOfAnUnreadablePartTakesAButtonsStep() {
        String java = SCREENS + "Button.of(Captions.NONE).info()";
        Expr<Input> now = InputExprs.gestured(read(java), Gesture.RIGHT, null);
        String written = GRAMMAR.write(now, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow().source();
        assertTrue(written.contains("Captions.NONE") && written.contains("Gesture.RIGHT"), written);
    }

    @Test
    void aTypedButtonIsATextFieldOfTheSameFinder() {
        Typing submits = new Typing(null, null, false, true, false);
        String now = edited(SCREENS + "Button.of(Captions.OK).info()", x -> InputExprs.typing(x, submits, null),
                in -> ((Button) in).field(submits));
        assertTrue(now.contains("TextField.of(Captions.OK)") && now.contains(".info()")
                && now.contains(".submitting()"), now);
    }

    @Test
    void aTextFieldTypingNothingIsAButtonAgain() {
        String now = edited(SCREENS + "TextField.of(Captions.OK).submitting().info()",
                x -> InputExprs.typing(x, null, null), in -> ((TextField) in).button().typing(null));
        assertTrue(now.contains("Button.of(Captions.OK)") && now.contains(".info()"), now);
        assertFalse(now.contains("submitting"), now);
    }

    @Test
    void aButtonOfAPictureCyclesAndBackKeepingItsCalls() {
        String java = SCREENS + "Button.of(Pictures.BUY).tried()";
        Expr<Input> cycling = InputExprs.cycles(read(java), true);
        assertTrue(((Button) cycling.value()).cycles());
        String now = GRAMMAR.write(cycling, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow().source();
        assertTrue(now.contains("cycling(") && now.contains("Pictures.BUY") && now.contains(".tried()"), now);
        Expr<Input> back = InputExprs.cycles(read(now), false);
        assertEquals(Button.of(BUY).tried(), back.value());
    }

    @Test
    void aButtonBesideAPictureCannotCycle() {
        assertThrows(Expr.Refused.class,
                () -> InputExprs.cycles(read(SCREENS + "Button.beside(Pictures.BUY, 1.0, 0.0)"), true));
    }

    @Test
    void aButtonOfWordsCannotCycle() {
        assertThrows(Expr.Refused.class, () -> InputExprs.cycles(read(SCREENS + "Button.of(Captions.OK)"), true));
    }
}
