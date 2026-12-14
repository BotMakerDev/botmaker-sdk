// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.plugin.api.value.Expr;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A value taken apart and put back the way the host writes an object a run made: by its declared factory's parts
 * (plan {@code 2026-12-13-plugin-expressions.md} phase 9).
 *
 * <p>A value with links its factory does not build back is no object a run writes: the bot wrote it, and it is
 * read and edited as its expression. For one, this asserts the grammar refuses to write it, rather than writing it
 * without its links, and hands the value back as the bot's Java keeps it.
 */
public final class RoundTrips {

    private RoundTrips() {}

    /** {@code value} built again by {@code shape}'s factory from its parts, or, linked, as the bot keeps it. */
    public static <T> T of(ComponentType<T> shape, T value) {
        if (shape.rebuilds(value)) return shape.build(shape.components(value));
        assertTrue(ValueGrammar.of(List.of(), List.of(shape)).unwritable(value).isPresent(),
                () -> "a linked " + value.getClass().getSimpleName() + " a run made was written without its links");
        return value;
    }

    /**
     * {@code java}, a chain as the bot wrote it, read by {@code grammar} as a {@code type}, after asserting that its
     * expression written back over its own tree, unchanged, is the same Java: what a plugin's edit keeps of it.
     */
    public static <T> T bots(ValueGrammar grammar, Class<T> type, String java) {
        SourceNode old = SourceNode.parse(java).orElseThrow(() -> new AssertionError("no Java: " + java));
        Expr<T> expr = grammar.expression(type, old, BotNames.NONE)
                .orElseThrow(() -> new AssertionError("read nothing of " + java));
        assertEquals(java, grammar.write(expr, old, BotNames.NONE)
                .orElseThrow(() -> new AssertionError("wrote nothing of " + java)).source());
        return type.cast(grammar.read(type, java).orElseThrow(() -> new AssertionError("read no value of " + java)));
    }
}
