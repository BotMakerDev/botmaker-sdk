// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.text.Words;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** set_clue: an element found by words it contains, its count the user's left out, written as the bot wrote it. */
class ElementCluesTest {

    private static final String E = "com.botmaker.sdk.api.screens.Element.";
    private static final String W = "com.botmaker.sdk.api.text.Words.of";
    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of());
    private static final Words SEE_ALL = Words.of("See all");

    /** {@code Texts.SEE_ALL}, the constant the new words are kept as. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            return "Texts.SEE_ALL".equals(written.getFullyQualifiedName()) ? Optional.of(SEE_ALL) : Optional.empty();
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            return SEE_ALL.equals(value) ? JavaValue.parse("Texts.SEE_ALL") : Optional.empty();
        }
    };

    private static <T> Expr<T> read(Class<T> type, String java) {
        return GRAMMAR.expression(type, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow();
    }

    /** {@code java} with set_clue's words {@code Texts.SEE_ALL}, checked against the value edit, as written. */
    private static String written(String java) {
        Expr<Element> was = read(Element.class, java);
        Expr<Element> now = ElementClues.withContaining(was, read(Words.class, "Texts.SEE_ALL"));
        assertEquals(ElementClues.withContaining(was.value(), SEE_ALL), now.value());
        return GRAMMAR.write(now, SourceNode.parse(java).orElseThrow(), NAMES).orElseThrow().source();
    }

    @Test
    void itsWordsGiveWayItsOtherCluesStay() {
        String now = written(E + "byHolding(" + W + "(\"See all 29 apps\")).inside(" + E + "byId(\"list\"))\n"
                + "        // the first row\n        .index(0)");
        assertTrue(now.contains("byContaining(Texts.SEE_ALL)") && !now.contains("29 apps"), now);
        assertTrue(now.contains("// the first row") && now.contains(".index(0)") && now.contains("byId(\"list\")"), now);
    }

    @Test
    void aLabelHoldingTheCountGoesToo() {
        String now = written(E + "byLabel(" + W + "(\"See all 29 apps\")).inside(" + E + "byId(\"list\"))");
        assertTrue(now.contains("byContaining(Texts.SEE_ALL)") && !now.contains("byLabel"), now);
    }

    @Test
    void anIdStaysBesideTheWords() {
        String now = written(E + "byId(\"title\").text(" + W + "(\"Brave\"))");
        assertTrue(now.contains("byId(\"title\")") && now.contains(".containing(Texts.SEE_ALL)")
                && !now.contains("Brave"), now);
    }
}
