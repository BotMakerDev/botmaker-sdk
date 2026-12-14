// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.TypeRef;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.PluginType;
import com.botmaker.plugin.basics.BasicsPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A value of a test host, held as an object, whose {@link #expression} is as a real host reads it off the bot's Java:
 * the expression last written or seeded ({@link #withExpr}), else the value written through the SDK's grammar and read
 * back. A value a run built, which no Java writes back (phase 9), is a plain value.
 */
public final class ObjectRow implements ValueContext {

    /** The SDK's grammar, with the basics' JDK types under it, as a bot's host has both. */
    public static final ValueGrammar GRAMMAR = grammar();

    private final Class<?> type;
    private Object value;
    /** The expression last written or seeded, kept as written; null while the row holds only a value. */
    private Expr<?> expr;
    private int writes;

    private ObjectRow(Class<?> type) {
        this.type = type;
    }

    /** A row of {@code type}, no value yet; {@code source} is ignored, kept for the toolkit's signature. */
    public static ObjectRow row(Class<?> type, String source) {
        return new ObjectRow(type == null ? Object.class : type);
    }

    /** This row holding {@code value}, seeded: not counted as a write. */
    public ObjectRow withValue(Object value) {
        this.value = value;
        this.expr = null;
        return this;
    }

    /**
     * This row holding {@code written}, as a bot wrote it: what a test seeds when the SDK edits a call of it, which a
     * value a run built cannot give (its Java is gone).
     */
    public ObjectRow withExpr(Expr<?> written) {
        this.value = written.value();
        this.expr = written;
        return this;
    }

    /** The row's Java as the bot's file would hold it, or empty when it does not write. */
    public String java() {
        return GRAMMAR.write(expression(Object.class), null, TestNames.NAMES).map(JavaValue::source).orElse("");
    }

    /** The value held: seeded, or the last written. */
    public Object value() {
        return value;
    }

    /** How many writes this row took. */
    public int writes() {
        return writes;
    }

    @Override
    public TypeRef type() {
        return TypeRef.of(type);
    }

    @Override
    public <T> Optional<T> value(Class<T> asked) {
        return asked.isInstance(value) ? Optional.of(asked.cast(value)) : Optional.empty();
    }

    @Override
    public Optional<String> set(Object newValue) {
        value = newValue;
        expr = null;
        writes++;
        return Optional.empty();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Expr<T> expression(Class<T> asked) {
        if (expr != null && (asked == Object.class || asked.isInstance(value))) return (Expr<T>) expr;
        if (value == null) return Expr.of(null);
        if (!asked.isInstance(value)) throw new ClassCastException(value.getClass() + " is no " + asked);
        Class<?> written = asked == Object.class ? value.getClass() : asked;
        return GRAMMAR.write(written, value, TestNames.NAMES)
                .flatMap(java -> SourceNode.parse(java.source()))
                .flatMap(node -> GRAMMAR.expression(asked, node, TestNames.NAMES))
                .orElseGet(() -> Expr.of(asked.cast(value)));
    }

    /**
     * {@code java} read as a bot's file holds it, its types by simple name and the bot's constants as {@link TestNames}
     * names them: {@code Setup.named("Portal").from(Screens.HOME.navHome)}. A test seeds a value a run built so,
     * which no Java writes back.
     *
     * @throws IllegalArgumentException when {@code java} does not read as a {@code type}
     */
    public static <T> Expr<T> read(Class<T> type, String java) {
        return SourceNode.parse(java).flatMap(node -> GRAMMAR.expression(type, node, TestNames.NAMES))
                .orElseThrow(() -> new IllegalArgumentException("Does not read as a " + type.getSimpleName() + ": "
                        + java));
    }

    @Override
    public Optional<String> set(Expr<?> edited) {
        if (edited == null) return Optional.of("No expression to write.");
        Object now;
        try {
            now = edited.value();
        } catch (Expr.Unreadable unreadable) {
            return Optional.of(unreadable.getMessage());
        }
        // Read back from the Java written, as a host rereads the bot's file: a constant is the reference it names, a
        // plain value the calls its Java holds.
        Class<?> written = now == null ? type : now.getClass();
        Optional<SourceNode> java = GRAMMAR.write(edited, null, TestNames.NAMES)
                .flatMap(source -> SourceNode.parse(source.source()));
        Optional<Object> reread = java.flatMap(node -> GRAMMAR.read(written, node, TestNames.NAMES));
        set(reread.orElse(now));
        expr = java.flatMap(node -> GRAMMAR.expression(written, node, TestNames.NAMES)).<Expr<?>>map(e -> e)
                .orElse(edited);
        return Optional.empty();
    }

    @Override
    public StudioServices services() {
        return null;
    }

    private static ValueGrammar grammar() {
        SdkPlugin sdk = new SdkPlugin();
        BasicsPlugin basics = new BasicsPlugin();
        List<PluginType<?>> types = new ArrayList<>(basics.types());
        types.addAll(sdk.types());
        List<ComponentType<?>> components = new ArrayList<>(basics.componentTypes());
        components.addAll(sdk.componentTypes());
        return ValueGrammar.of(types, components);
    }
}
