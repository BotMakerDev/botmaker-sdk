// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The SDK's values read off a bot's Java as the expression the bot wrote, changed by one call as the SDK's tools change
 * them, and written back: the text changes only at that call (spec 2026-12-13-plugin-expressions-design.md).
 */
class ChainedTypesTest {

    private static final String SCREENS = "com.botmaker.sdk.api.screens.";
    private static final String PLAN = "com.botmaker.sdk.api.plan.";

    private static final Ref.Of1<Do, Do> IF_UNMET = Do::ifUnmet;
    private static final Ref.Of2<Scrolling, Double, Scrolling> TALL = Scrolling::tall;
    private static final Ref.Of1<Button, Button> OCCASIONAL = Button::occasional;
    private static final Ref.Of1<Input, Input> FREE = Input::free;
    private static final Ref.Of2<Goal, Condition, Goal> WHEN = Goal::when;

    /** No declared shape at all: every value here reads by its chain. */
    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of());

    /** A bot's own enum, as the core's lookup hands its constants over. */
    enum TwoStepWay { TAP_YES, SMS_CODE, BACKUP_CODE }

    private static final ImageTemplate OK = new ImageTemplate("images/ok.png");

    /** The bot's constants by name, {@code Screens.S.f}, {@code Goals.X}, {@code Pictures.OK}, {@code TwoStepWay.X}. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            String name = written.getFullyQualifiedName();
            String[] parts = name.split("\\.");
            if (name.equals("Pictures.OK")) return Optional.of(OK);
            if (parts.length == 2 && parts[0].equals("Goals")) return Optional.of(BotConstants.goal(parts[1]));
            if (parts.length == 2 && parts[0].equals("TwoStepWay")) return Optional.of(TwoStepWay.valueOf(parts[1]));
            if (parts.length == 3 && parts[0].equals("Screens")) {
                return Optional.of(BotConstants.input(parts[1], parts[2]));
            }
            return Optional.empty();
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            if (OK.equals(value)) return JavaValue.parse("Pictures.OK");
            if (value instanceof TwoStepWay way) return JavaValue.parse("TwoStepWay." + way.name());
            // A plugin's stand-in, named by the simple name only, as the core's lookup spells it.
            if (value instanceof Enum<?> way && way.getDeclaringClass().getName().equals("TwoStepWay")) {
                return JavaValue.parse("TwoStepWay." + way.name());
            }
            if (value instanceof Goal goal) {
                return BotConstants.goalName(goal).flatMap(name -> JavaValue.parse("Goals." + name));
            }
            BotConstants.InputName input = value instanceof Input in ? BotConstants.inputName(in) : null;
            return input == null ? Optional.empty() : JavaValue.parse("Screens." + input.screen() + "." + input.field());
        }
    };

    /** {@code java} read as the expression of a {@code type}, changed by {@code edit}, written over its own tree. */
    private static <T> String edited(Class<T> type, String java, UnaryOperator<Expr<T>> edit) {
        SourceNode old = SourceNode.parse(java).orElseThrow();
        Expr<T> read = GRAMMAR.expression(type, old, NAMES)
                .orElseThrow(() -> new AssertionError("read nothing of " + java));
        assertTrue(read.value() != null, "read with its calls: " + java);
        return GRAMMAR.write(edit.apply(read), old, NAMES).orElseThrow(() -> new AssertionError("wrote nothing"))
                .source();
    }

    /** {@code java} read as the expression of a {@code type}, as a tool hands an argument the bot wrote. */
    private static <T> Expr<T> written(Class<T> type, String java) {
        return GRAMMAR.expression(type, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
    }

    /** A picture as a bot's {@code Pictures.java} declares it, its place beside it, read by the grammar. */
    @Test
    void aPictureWithItsPlaceReads() {
        String java = "new com.botmaker.sdk.api.vision.ImageTemplate(\"images/list_tap_yes_choice.png\")"
                + ".at(new com.botmaker.sdk.api.geometry.Rect(60, 912, 630, 62))";
        Object read = GRAMMAR.read(ImageTemplate.class, SourceNode.parse(java).orElseThrow(), NAMES)
                .orElseThrow(() -> new AssertionError("read nothing of " + java));
        assertEquals("list_tap_yes_choice", ((ImageTemplate) read).id());
    }

    /** A Pictures constant's initialiser, read with no type asked, as the core reads a bot's constants. */
    @Test
    void aPictureWithItsPlaceReadsUntyped() {
        ValueGrammar grammar = ValueGrammar.of(List.of(), List.of(SdkTypes.IMAGE_TEMPLATE));
        for (String java : List.of("new ImageTemplate(\"images/list_tap_yes_choice.png\")",
                "new ImageTemplate(\"images/list_tap_yes_choice.png\").at(new Rect(60, 912, 630, 62))")) {
            Object read = grammar.valueOfAny(java).orElseThrow(() -> new AssertionError("read nothing of " + java));
            assertEquals("list_tap_yes_choice", ((ImageTemplate) read).id(), java);
        }
    }

    /** A marking button of a verdict, as GoogleSignIn's list declares it, keeps its picture. */
    @Test
    void aMarkingButtonOfAVerdictKeepsItsPicture() {
        for (String links : List.of(".marking()", ".verdict(" + SCREENS + "Verdict.never(\"by a ranked step\"))",
                ".marking().verdict(" + SCREENS + "Verdict.never(\"by a ranked step\"))")) {
            String java = SCREENS + "Button.of(Pictures.OK)" + links;
            Button read = (Button) GRAMMAR.read(Button.class, SourceNode.parse(java).orElseThrow(), NAMES)
                    .orElseThrow(() -> new AssertionError("read nothing of " + java));
            assertEquals(OK, read.picture(), links);
        }
    }

    @Test
    void anActionGetsOneLinkAndKeepsItsComment() {
        String java = SCREENS + "Do.press(Screens.LINK.google)\n        // the account's own page\n"
                + "        .serves(Goals.LINKED)";
        assertEquals(java + ".ifUnmet()", edited(Do.class, java, expr -> expr.add(IF_UNMET)));
    }

    @Test
    void anAreasLinkChangesOnlyItsArgument() {
        String java = SCREENS + "Scrolling.of(" + SCREENS + "Area.ofFrame(0.0, 0.1, 1.0, 0.9), " + SCREENS
                + "Scroll.wheel(-3)).tall(3.1).endless()";
        assertEquals(java.replace("tall(3.1)", "tall(4.0)"),
                edited(Scrolling.class, java, expr -> expr.set(TALL, Expr.of(4.0))));
    }

    @Test
    void aButtonGetsOneLink() {
        String java = SCREENS + "Button.of(Pictures.OK).tried()";
        assertEquals(java + ".occasional()", edited(Button.class, java, expr -> expr.add(OCCASIONAL)));
    }

    @Test
    void anInputGetsOneLink() {
        String java = SCREENS + "Button.of(Pictures.OK)";
        assertEquals(java + ".free()", edited(Input.class, java, expr -> expr.add(FREE)));
    }

    @Test
    void aGoalGetsOneLink() {
        String java = PLAN + "Goal.of(Progress::linked)";
        assertEquals(java + ".when(Progress::open)", edited(Goal.class, java,
                expr -> expr.add(WHEN, written(Condition.class, "Progress::open"))));
    }

    /** A bot's ways in its parameter's order, two arguments a link: read and written back unchanged. */
    @Test
    void pressFirstWritten() {
        String java = SCREENS + "Do.pressFirst(Running::twoStepWays, TwoStepWay.TAP_YES, Screens.SIGN_IN.tapYes)"
                + ".or(TwoStepWay.SMS_CODE, Screens.SIGN_IN.sms)";
        assertEquals(java, edited(Do.class, java, UnaryOperator.identity()));
    }

    /**
     * A {@code Do} a run built has no declared factory, and nothing recorded its calls: it is refused, by a message
     * naming {@code Do}, and edited as the bot wrote it instead (plan {@code 2026-12-13-plugin-expressions.md} phase 9).
     */
    @Test
    void aRunsOwnDoIsRefused() {
        Do ranked = Do.press(BotConstants.input("SIGN_IN", "tapYes")).serves(BotConstants.goal("SIGNED_IN"));

        assertEquals(Optional.empty(), GRAMMAR.write(Do.class, ranked, NAMES));
        assertTrue(GRAMMAR.unwritable(ranked).orElseThrow().startsWith("Do has no declared factory"),
                GRAMMAR.unwritable(ranked).toString());
    }

    /** A way that is the screen itself, read and written back as the link that declared it, on sight. */
    @Test
    void pressFirstStayingForAWayReadAndWrittenBack() {
        String java = "Do.pressFirst(SignIn::twoStepWays, TwoStepWay.SMS_CODE, Screens.CHECK.another)"
                + ".staysFor(TwoStepWay.TAP_YES).onSight()";
        assertEquals(java, edited(Do.class, java, UnaryOperator.identity()));
    }

    /** The words that spend a way, read and written back as the link that declared them. */
    @Test
    void pressFirstSpentByWordsReadAndWrittenBack() {
        String java = "Do.pressFirst(SignIn::twoStepWays, TwoStepWay.SMS_CODE, Screens.LIST.sms)"
                + ".or(TwoStepWay.BACKUP_CODE, Screens.LIST.backup).spentIf(Words.of(\"Too many failed attempts\"))";
        assertEquals(java, edited(Do.class, java, UnaryOperator.identity()));
    }
}
