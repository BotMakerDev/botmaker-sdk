// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import com.botmaker.sdk.plugin.types.SdkTypes;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link PartWrites}: a part an edit of the map changed, written through the host's real grammar in only the calls that
 * say what changed, and evaluating to what the edit made.
 */
class PartWritesTest {

    private static final String SCREENS = "com.botmaker.sdk.api.screens.";
    /** The area's factories, as the SDK declares them: a run's own {@code Area} is written by them alone. */
    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(),
            List.of(SdkTypes.AREA, ScreenTypes.AREA_FRAME_SHAPE));
    private static final ImageTemplate A = new ImageTemplate("images/a.png");
    private static final ImageTemplate B = new ImageTemplate("images/b.png");

    /** {@code Pictures.A} and {@code Pictures.B}, the constants these bots name. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            return switch (written.getFullyQualifiedName()) {
                case "Pictures.A" -> Optional.of(A);
                case "Pictures.B" -> Optional.of(B);
                default -> Optional.empty();
            };
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            if (A.equals(value)) return JavaValue.parse("Pictures.A");
            return B.equals(value) ? JavaValue.parse("Pictures.B") : Optional.empty();
        }
    };

    /** A host whose only constants are the bot's two pictures. */
    private static final StudioServices SERVICES = new StudioServices() {
        @Override public Path projectDir() { return null; }
        @Override public Path resourcesDir() { return null; }
        @Override public Theme theme() { return null; }
        @Override public Dialogs dialogs() { return null; }

        @Override
        @SuppressWarnings("unchecked")
        public <T> List<Expr<T>> constants(Class<T> type) {
            if (type != ImageTemplate.class) return List.of();
            return List.of((Expr<T>) read(ImageTemplate.class, "Pictures.A"),
                    (Expr<T>) read(ImageTemplate.class, "Pictures.B"));
        }
    };

    private static <T> Expr<T> read(Class<T> type, String java) {
        return GRAMMAR.expression(type, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
    }

    /** {@code java} as {@link PartWrites} writes what {@code change} makes of it, checked to evaluate to that. */
    private static String written(String java, UnaryOperator<ScreenPart> change) {
        Expr<Input> was = read(Input.class, java);
        ScreenPart now = change.apply(was.value());
        Expr<?> edited = PartWrites.edited(SERVICES, was, was.value(), now);
        assertEquals(now, edited.value());
        return GRAMMAR.write(edited, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow().source();
    }

    @Test
    void aStripLosingAMemberKeepsItsOtherCalls() {
        String now = written(SCREENS + "Strip.of(" + SCREENS + "Scroll.wheel(-1), java.util.List.of(Pictures.A, "
                        + "Pictures.B))\n        // costs gems\n        .never(\"spends gems\")",
                part -> ((Strip) part).members(List.of(A)));
        assertTrue(now.contains("// costs gems") && now.contains(".never(\"spends gems\")"), now);
        assertTrue(now.contains("Pictures.A") && !now.contains("Pictures.B"), now);
        assertTrue(now.contains("wheel(-1)"), now);
    }

    @Test
    void aLinkWritesOnlyThatNodesLines() {
        String now = written(SCREENS + "Tree.of(java.util.List.of(" + SCREENS + "Node.of(Pictures.A), " + SCREENS
                        + "Node.of(Pictures.B))).dragged()\n        // after the tutorial\n        .occasional()",
                part -> {
                    Tree tree = (Tree) part;
                    return tree.nodes(List.of(tree.nodes().getFirst(), Node.of(B).after(List.of(A))));
                });
        assertTrue(now.contains("Node.of(Pictures.B).after(") && now.contains(".dragged()"), now);
        assertTrue(now.contains("// after the tutorial") && now.contains(".occasional()"), now);
    }

    @Test
    void anAreaLettingAMemberGoKeepsItsBoxAndScroll() {
        String now = written(SCREENS + "Scrolling.of(" + SCREENS + "Area.ofFrame(0, 0.1, 1, 0.8), " + SCREENS
                        + "Scroll.wheel(-3)).members(java.util.List.of(Pictures.A, Pictures.B))\n"
                        + "        // the shop's list\n        .occasional()",
                part -> ((Scrolling) part).members(List.of(B)));
        assertTrue(now.contains("// the shop's list") && now.contains(".occasional()"), now);
        assertTrue(now.contains("Pictures.B") && !now.contains("Pictures.A") && now.contains("wheel(-3)"), now);
    }

    @Test
    void aButtonNoLongerMarkingKeepsItsOtherCalls() {
        String now = written(SCREENS + "Button.of(Pictures.A).marking()\n        // only tells\n        .info()",
                part -> ((Button) part).unmarked());
        assertTrue(now.contains("// only tells") && now.contains(".info()"), now);
        assertFalse(now.contains("marking"), now);
    }

    @Test
    void aButtonMarkingAddsOneCall() {
        String now = written(SCREENS + "Button.of(Pictures.A).info()", part -> ((Button) part).marking());
        assertTrue(now.contains(".info()") && now.contains(".marking()"), now);
    }

    @Test
    void anInputTriedLosesItsNeverAndKeepsItsComment() {
        String now = written(SCREENS + "Button.of(Pictures.A).never(\"spends gems\")\n        // the shop's buy\n"
                + "        .occasional()", part -> ((Input) part).untried().tried());
        assertTrue(now.contains("// the shop's buy") && now.contains(".occasional()"), now);
        assertTrue(now.contains(".tried()") && !now.contains("never"), now);
    }

    @Test
    void aTextFieldTriedIsWrittenByItsTraitsAlone() {
        String now = written(SCREENS + "TextField.of(Pictures.A).submitting()", part -> ((Input) part).tried());
        assertTrue(now.contains(".submitting()") && now.contains(".tried()"), now);
    }

    @Test
    void aNewLookOfAButtonIsAddedAsItsPicture() {
        String now = written(SCREENS + "Button.of(Pictures.A).info()",
                part -> ((Button) part).looks(List.of(Look.of(B, State.DISABLED))));
        assertTrue(now.contains("Look.of(Pictures.B") && now.contains("DISABLED") && now.contains(".info()"), now);
    }

    @Test
    void aLookTakenOffKeepsTheOthersAsWritten() {
        String now = written(SCREENS + "Button.of(Pictures.A).looks(java.util.List.of(" + SCREENS + "Look.of(Pictures.A, "
                        + SCREENS + "State.SELECTED), " + SCREENS + "Look.of(Pictures.B, " + SCREENS + "State.DISABLED)))",
                part -> ((Button) part).looks(List.of(((Button) part).looks().getLast())));
        assertTrue(now.contains("Look.of(Pictures.B") && !now.contains("SELECTED"), now);
    }

    @Test
    void aFreeButtonMadeToSpendNothingLosesFree() {
        String now = written(SCREENS + "Button.of(Pictures.A).free().info()",
                part -> ((Button) part).verdict(Verdict.NONE));
        assertTrue(now.contains(".info()") && !now.contains("free"), now);
    }

    @Test
    void aButtonNoLongerRepeatedLosesThatCallAlone() {
        String now = written(SCREENS + "Button.of(Pictures.A).repeated().info()",
                part -> ((Button) part).repeats(false));
        assertTrue(now.contains(".info()") && !now.contains("repeated"), now);
    }

    @Test
    void anAreaSurveyedAgainWritesItsBoxViewsAndGridAlone() {
        String now = written(SCREENS + "Scrolling.of(" + SCREENS + "Area.ofFrame(0, 0.1, 1, 0.8), " + SCREENS
                        + "Scroll.wheel(-3)).members(java.util.List.of(Pictures.A))\n"
                        + "        // the island\n        .views(\"views/home\").columns(2)",
                part -> {
                    Scrolling a = (Scrolling) part;
                    return new Scrolling(Area.ofFrame(0, 0.2, 1, 0.7), a.scroll(), a.axes(), null, 1, 1, true,
                            a.element(), a.traits(), a.members(), a.places(), "views/home2", 1, 3);
                });
        assertTrue(now.contains("// the island") && now.contains("Pictures.A") && now.contains("wheel(-3)"), now);
        assertTrue(now.contains("0.2") && now.contains("views/home2") && now.contains(".rows(3)")
                && now.contains(".endless()") && !now.contains("columns"), now);
    }

    @Test
    void aNewAbsentMarkIsWrittenAsItsCalls() {
        // GoogleSignIn's two-step list, 2026-12-15: an absent mark fell to its evaluated object, which no grammar writes.
        Mark absent = Mark.of(B).absent();
        Expr<?> fresh = PartWrites.fresh(SERVICES, absent);
        assertEquals(absent, fresh.value());
        String java = GRAMMAR.write(fresh, null, NAMES).orElseThrow().source();
        assertTrue(java.contains("Mark.of(Pictures.B)") && java.contains(".absent()"), java);
    }
}
