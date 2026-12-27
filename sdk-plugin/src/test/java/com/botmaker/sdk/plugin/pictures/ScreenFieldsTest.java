// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.TypeRef;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.plugin.SpelledValues;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ScreenFields}: a screen's fields edited as the bot wrote them, through the host's real grammar: only what an
 * edit changes is rewritten, and the writes go in the order a setup naming its fields needs.
 */
class ScreenFieldsTest {

    private static final String SCREENS = "com.botmaker.sdk.api.screens.";
    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of());
    private static final ImageTemplate OK = new ImageTemplate("images/ok.png");
    private static final Ref.Of2<Scrolling, Integer, Scrolling> ROWS = Scrolling::rows;

    /** {@code Pictures.OK}, the one constant these bots name. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            return written.getFullyQualifiedName().equals("Pictures.OK") ? Optional.of(OK) : Optional.empty();
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            return OK.equals(value) ? JavaValue.parse("Pictures.OK") : Optional.empty();
        }
    };

    @Test
    void anAreasRowsChangeOnlyThatCallOfThatField() {
        Values values = new Values();
        String list = SCREENS + "Scrolling.of(" + SCREENS + "Area.ofFrame(0, 0, 1, 1), " + SCREENS
                + "Scroll.wheel(-1)).endless()\n"
                + "        // shown only after the tutorial\n"
                + "        .occasional()";
        values.java.put("HOME", SCREENS + "Setup.named(\"Home\")");
        values.java.put("HOME.list", list);
        values.java.put("HOME.ok", SCREENS + "Button.of(Pictures.OK)");
        ScreenFields fields = new ScreenFields(values, "HOME");

        Expr<Scrolling> was = fields.field("list", Scrolling.class).orElseThrow();
        fields.set("list", was.remove(Scrolling::endless).remove(ROWS).add(ROWS, Expr.of(3)));

        assertEquals(Optional.empty(), fields.write());
        assertEquals(List.of("set HOME.list"), values.writes);
        String now = values.java.get("HOME.list");
        assertTrue(now.contains("// shown only after the tutorial"), now);
        assertTrue(now.contains(".occasional()") && now.contains(".rows(3)") && !now.contains("endless"), now);
    }

    @Test
    void aLastCallTakenOutForANewOneKeepsTheCallsBefore() {
        Values values = new Values();
        values.java.put("HOME", SCREENS + "Setup.named(\"Home\")");
        values.java.put("HOME.list", SCREENS + "Scrolling.of(" + SCREENS + "Area.ofFrame(0, 0, 1, 1), " + SCREENS
                + "Scroll.wheel(-1))\n"
                + "        // shown only after the tutorial\n"
                + "        .occasional()\n"
                + "        .endless()");
        ScreenFields fields = new ScreenFields(values, "HOME");

        Expr<Scrolling> was = fields.field("list", Scrolling.class).orElseThrow();
        fields.set("list", was.remove(Scrolling::endless).add(ROWS, Expr.of(2)));

        assertEquals(Optional.empty(), fields.write());
        String now = values.java.get("HOME.list");
        assertTrue(now.contains("// shown only after the tutorial\n        .occasional()"), now);
        assertTrue(now.endsWith(".rows(2)") && !now.contains("endless"), now);
    }

    @Test
    void aFieldTakenOutThenSetAgainIsChangedInPlace() {
        Values values = new Values();
        values.java.put("HOME", SCREENS + "Setup.named(\"Home\")");
        values.java.put("HOME.ok", SCREENS + "Button.of(Pictures.OK)");
        ScreenFields fields = new ScreenFields(values, "HOME");

        fields.remove("ok").set("ok", Expr.call(Button::of, Expr.of(OK)).add(Button::tried)).remove("never");

        assertEquals(Optional.empty(), fields.write());
        assertEquals(List.of("set HOME.ok"), values.writes);
    }

    @Test
    void aNewFieldIsDeclaredFromItsCalls() {
        Values values = new Values();
        values.java.put("HOME", SCREENS + "Setup.named(\"Home\")");
        ScreenFields fields = new ScreenFields(values, "HOME");

        fields.set("ok", Expr.call(Button::of, Expr.of(OK)).add(Button::tried));

        assertEquals(Optional.empty(), fields.write());
        assertEquals(List.of("add HOME.ok"), values.writes);
        assertEquals("Button.of(Pictures.OK).tried()", values.java.get("HOME.ok"));
    }

    @Test
    void theSetupIsWrittenAfterTheFieldsAndBeforeARemoval() {
        Values values = new Values();
        values.java.put("HOME", SCREENS + "Setup.named(\"Home\")");
        values.java.put("HOME.old", SCREENS + "Button.of(Pictures.OK)");
        ScreenFields fields = new ScreenFields(values, "HOME");

        Expr<Setup> setup = fields.setup().orElseThrow();
        fields.remove("old").setup(setup).add("ok", Expr.call(Button::of, Expr.of(OK)));

        assertEquals(Optional.empty(), fields.write());
        assertEquals(List.of("add HOME.ok", "set HOME", "remove HOME.old"), values.writes);
    }

    /** A bot's screen map as Java per member, written by the grammar as the core writes it. */
    private static final class Values extends SpelledValues {

        final Map<String, String> java = new LinkedHashMap<>();
        final List<String> writes = new ArrayList<>();

        @Override
        public List<String> ids() {
            return List.of();
        }

        @Override
        public Optional<ValueContext> open(String id) {
            return Optional.empty();
        }

        @Override
        public Optional<ValueContext> open(String id, String member) {
            return java.containsKey(member) ? Optional.of(new Context(member)) : Optional.empty();
        }

        @Override
        public Optional<String> remove(String id, String member) {
            java.remove(member);
            writes.add("remove " + member);
            return Optional.empty();
        }

        @Override
        public <E> Optional<String> add(ManagedValue<E> set, Member member, Expr<? extends E> value) {
            Optional<JavaValue> written = GRAMMAR.write(value, null, NAMES);
            if (written.isEmpty()) return Optional.of("not written");
            java.put(member.toString(), written.get().source());
            writes.add("add " + member);
            return Optional.empty();
        }

        private final class Context implements ValueContext {

            private final String member;

            Context(String member) {
                this.member = member;
            }

            private SourceNode node() {
                return SourceNode.parse(java.get(member)).orElseThrow();
            }

            @Override public TypeRef type() { return TypeRef.of(Object.class); }

            @Override public <T> Optional<T> value(Class<T> type) {
                return GRAMMAR.read(type, node(), NAMES).filter(type::isInstance).map(type::cast);
            }

            @Override public Optional<String> set(Object value) {
                throw new AssertionError("written by its object: " + value);
            }

            @Override public <T> Expr<T> expression(Class<T> type) {
                return GRAMMAR.expression(type, node(), NAMES).orElseThrow();
            }

            @Override public Optional<String> set(Expr<?> edited) {
                Optional<JavaValue> written = GRAMMAR.write(edited, node(), NAMES);
                if (written.isEmpty()) return Optional.of("not written");
                java.put(member, written.get().source());
                writes.add("set " + member);
                return Optional.empty();
            }

            @Override public StudioServices services() { return null; }
        }
    }
}
