// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * A test host's history that makes a together as Studio does: each write answers empty when asked, all are made in
 * order at the end, and one refused puts back what the test's bot held before the first.
 */
final class QueuedHistory implements History {

    /** The togethers made, by label. */
    final List<String> steps = new ArrayList<>();
    /** What the bot holds now, as the way to put it back. */
    private final Supplier<Runnable> held;
    private List<Supplier<Optional<String>>> queue;

    QueuedHistory(Supplier<Runnable> held) {
        this.held = held;
    }

    /** {@code write} made now and answered, or queued and answered empty while a together is open. */
    Optional<String> made(Supplier<Optional<String>> write) {
        if (queue == null) return write.get();
        queue.add(write);
        return Optional.empty();
    }

    /** A host that has {@code values} and this history, and nothing else. */
    StudioServices services(PluginValues values) {
        return (StudioServices) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{StudioServices.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "pluginValues" -> values;
                    case "history" -> this;
                    default -> null;
                });
    }

    @Override
    public Optional<String> together(String label, Runnable writes) {
        List<Supplier<Optional<String>>> asked = new ArrayList<>();
        queue = asked;
        try {
            writes.run();
        } finally {
            queue = null;
        }
        Runnable putBack = held.get();
        for (Supplier<Optional<String>> write : asked) {
            Optional<String> refused = write.get();
            if (refused.isPresent()) {
                putBack.run();
                return refused;
            }
        }
        steps.add(label);
        return Optional.empty();
    }

    @Override public boolean canUndo() { return false; }
    @Override public boolean canRedo() { return false; }
    @Override public String undoLabel() { return ""; }
    @Override public String redoLabel() { return ""; }
    @Override public void undo() { }
    @Override public void redo() { }
    @Override public AutoCloseable onChanged(Runnable listener) { return () -> { }; }
    @Override public void batch(String label, Runnable writes) { writes.run(); }
}
