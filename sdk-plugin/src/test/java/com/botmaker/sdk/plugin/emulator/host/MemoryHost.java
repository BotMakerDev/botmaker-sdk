// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.host;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.slot.TypeRef;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The host's values of this PC in memory, for a test: each write counted, each batch's label noted. */
public final class MemoryHost implements PluginValues {

    /** Each value by its id, as last written. */
    public final Map<String, Object> values = new LinkedHashMap<>();
    /** Each batch's label, in order: one per step of this PC's undo. */
    public final List<String> steps = new ArrayList<>();
    /** How many writes reached a value. */
    public int writes;

    /** Services of a PC whose account book is there but does not read as one. */
    public static StudioServices withUnreadableBook() {
        MemoryHost host = new MemoryHost();
        host.values.put(SdkHostValues.BOOK.id(), "not a book");
        return host.services();
    }

    @Override
    public List<String> ids() {
        return List.copyOf(values.keySet());
    }

    @Override
    public Optional<ValueContext> open(ManagedValue<?> value) {
        if (!values.containsKey(value.id())) return Optional.empty();
        return Optional.of(new ValueContext() {
            public TypeRef type() { return null; }
            public <T> Optional<T> value(Class<T> type) {
                Object held = values.get(value.id());
                return type.isInstance(held) ? Optional.of(type.cast(held)) : Optional.empty();
            }
            public Optional<String> set(Object next) {
                writes++;
                values.put(value.id(), next);
                return Optional.empty();
            }
            public StudioServices services() { return null; }
        });
    }

    @Override
    public Optional<String> create(ManagedValue<?> value) {
        values.put(value.id(), new Object());
        return Optional.empty();
    }

    /** Services whose host values are these, and whose host history notes each batch. */
    public StudioServices services() {
        History recording = new History() {
            public boolean canUndo() { return false; }
            public boolean canRedo() { return false; }
            public String undoLabel() { return ""; }
            public String redoLabel() { return ""; }
            public void undo() {}
            public void redo() {}
            public AutoCloseable onChanged(Runnable listener) { return () -> {}; }
            public void batch(String label, Runnable writes) {
                steps.add(label);
                writes.run();
            }
        };
        PluginValues host = this;
        return new StudioServices() {
            public Path projectDir() { return null; }
            public Path resourcesDir() { return null; }
            public Theme theme() { return null; }
            public Dialogs dialogs() { return null; }
            @Override public PluginValues hostValues() { return host; }
            @Override public History hostHistory() { return recording; }
        };
    }
}
