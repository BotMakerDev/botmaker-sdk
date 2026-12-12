// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.bot.chains.Chains;
import com.botmaker.bot.params.Params;
import com.botmaker.java.grammar.chains.EnumStandIns;
import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.java.grammar.chains.StandIns;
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

import java.lang.reflect.Type;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The SDK's values read off a bot's Java by their recorded calls, changed by one link as the SDK's tools change them,
 * and written back: the text changes only at that call (spec 2026-12-11-recorded-chains-design.md § 4).
 */
class ChainedTypesTest {

    private static final String SCREENS = "com.botmaker.sdk.api.screens.";
    private static final String PLAN = "com.botmaker.sdk.api.plan.";

    /** No declared shape at all: every value here reads by its chain. */
    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of());

    /** A bot's own enum, as the core's lookup hands its constants over. */
    enum TwoStepWay { TAP_YES, SMS_CODE }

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

    /** {@code java} read as {@code type}, changed by {@code link}, written over its own tree. */
    @SuppressWarnings("unchecked")
    private static <T> String edited(Type type, String java, UnaryOperator<T> link) {
        SourceNode old = SourceNode.parse(java).orElseThrow();
        T read = (T) GRAMMAR.read(type, old, NAMES).orElseThrow(() -> new AssertionError("read nothing of " + java));
        assertTrue(Chains.of(read).isPresent(), "read with its calls: " + java);
        T changed = link.apply(read);
        return GRAMMAR.rewrite(type, changed, old, NAMES).orElseThrow(() -> new AssertionError("wrote nothing"))
                .source();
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
        assertEquals(java + ".ifUnmet()", ChainedTypesTest.<Do>edited(Do.class, java, Do::ifUnmet));
    }

    @Test
    void anAreasLinkChangesOnlyItsArgument() {
        String java = SCREENS + "Scrolling.of(" + SCREENS + "Area.ofFrame(0.0, 0.1, 1.0, 0.9), " + SCREENS
                + "Scroll.wheel(-3)).tall(3.1).endless()";
        assertEquals(java.replace("tall(3.1)", "tall(4.0)"),
                ChainedTypesTest.<Scrolling>edited(Scrolling.class, java, area -> area.tall(4.0)));
    }

    @Test
    void aButtonGetsOneLink() {
        String java = SCREENS + "Button.of(Pictures.OK).tried()";
        assertEquals(java + ".occasional()", ChainedTypesTest.<Button>edited(Button.class, java, Button::occasional));
    }

    @Test
    void anInputGetsOneLink() {
        String java = SCREENS + "Button.of(Pictures.OK)";
        assertEquals(java + ".free()", ChainedTypesTest.<Input>edited(Input.class, java, Input::free));
    }

    @Test
    void aGoalGetsOneLink() {
        String java = PLAN + "Goal.of(Progress::linked)";
        assertEquals(java + ".when(Progress::open)", ChainedTypesTest.<Goal>edited(Goal.class, java,
                goal -> goal.when((Condition) StandIns.of(Condition.class, "Progress::open"))));
    }

    /** A bot's ways in its parameter's order, two arguments a link: read and written back unchanged. */
    @Test
    void pressFirstWritten() {
        String java = SCREENS + "Do.pressFirst(Running::twoStepWays, TwoStepWay.TAP_YES, Screens.SIGN_IN.tapYes)"
                + ".or(TwoStepWay.SMS_CODE, Screens.SIGN_IN.sms)";
        assertEquals(java, ChainedTypesTest.<Do>edited(Do.class, java, UnaryOperator.identity()));
    }

    /** edit_plan's firstOf: ways built from stand-ins, the enum by its simple name, written whole with the goal. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void pressFirstOfStandInsWrittenWhole() {
        List<String> names = List.of("TAP_YES", "SMS_CODE");
        Enum<?> yes = EnumStandIns.of("TwoStepWay", names, "TAP_YES").orElseThrow();
        Enum<?> sms = EnumStandIns.of("TwoStepWay", names, "SMS_CODE").orElseThrow();
        Do ranked = Do.pressFirst((Params.Of) ScreenTypes.parameterReference("SignIn::twoStepWays"), (Enum) yes,
                        BotConstants.input("SIGN_IN", "tapYes"))
                .or((Enum) sms, BotConstants.input("SIGN_IN", "sms"))
                .serves(BotConstants.goal("SIGNED_IN"));

        assertEquals("Do.pressFirst(SignIn::twoStepWays, TwoStepWay.TAP_YES, Screens.SIGN_IN.tapYes)"
                        + ".or(TwoStepWay.SMS_CODE, Screens.SIGN_IN.sms).serves(Goals.SIGNED_IN)",
                GRAMMAR.write(Do.class, ranked, NAMES).orElseThrow().source());
    }

    /** A way that is the screen itself, written as the link that declared it, on sight. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void pressFirstStayingForAWayWrittenWhole() {
        List<String> names = List.of("SMS_CODE", "TAP_YES");
        Enum<?> sms = EnumStandIns.of("TwoStepWay", names, "SMS_CODE").orElseThrow();
        Enum<?> yes = EnumStandIns.of("TwoStepWay", names, "TAP_YES").orElseThrow();
        Do ranked = Do.pressFirst((Params.Of) ScreenTypes.parameterReference("SignIn::twoStepWays"), (Enum) sms,
                        BotConstants.input("CHECK", "another"))
                .staysFor(yes).onSight();

        assertEquals("Do.pressFirst(SignIn::twoStepWays, TwoStepWay.SMS_CODE, Screens.CHECK.another)"
                        + ".staysFor(TwoStepWay.TAP_YES).onSight()",
                GRAMMAR.write(Do.class, ranked, NAMES).orElseThrow().source());
        String java = "Do.pressFirst(SignIn::twoStepWays, TwoStepWay.SMS_CODE, Screens.CHECK.another)"
                + ".staysFor(TwoStepWay.TAP_YES).onSight()";
        assertEquals(java, ChainedTypesTest.<Do>edited(Do.class, java, UnaryOperator.identity()));
    }

    /** The words that spend a way, read and written back as the link that declared them. */
    @Test
    void pressFirstSpentByWordsReadAndWrittenBack() {
        String java = "Do.pressFirst(SignIn::twoStepWays, TwoStepWay.SMS_CODE, Screens.LIST.sms)"
                + ".or(TwoStepWay.BACKUP_CODE, Screens.LIST.backup).spentIf(Words.of(\"Too many failed attempts\"))";
        assertEquals(java, ChainedTypesTest.<Do>edited(Do.class, java, UnaryOperator.identity()));
    }
}
