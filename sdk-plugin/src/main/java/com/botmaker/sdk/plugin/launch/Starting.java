// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.launch;

import com.botmaker.plugin.api.StudioServices;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Whether one of a project's launch buttons is starting a game: one press at a time, whichever button it was. Every
 * button {@link QuickLaunch#bind} points follows {@link #underWay()}, so a window that points its button again during a
 * bring-up does not offer a second one; the source picker's ▶ Launch follows it too. FX thread only.
 */
public final class Starting {

    /** By the project's resources folder, as the private display is held; the empty path with no project open. */
    private static final Map<Path, Starting> BY_PROJECT = new ConcurrentHashMap<>();

    private final ReadOnlyBooleanWrapper underWay = new ReadOnlyBooleanWrapper(false);

    private Starting() {}

    public static Starting of(StudioServices services) {
        Path project = services == null ? null : services.resourcesDir();
        return BY_PROJECT.computeIfAbsent(project == null ? Path.of("") : project, key -> new Starting());
    }

    public ReadOnlyBooleanProperty underWay() {
        return underWay.getReadOnlyProperty();
    }

    /**
     * Runs {@code start}, unless another start is under way. It is given what ends it, to run once the game is up or
     * could not start; a {@code start} that throws has ended.
     */
    public void press(Consumer<Runnable> start) {
        if (underWay.get()) return;
        underWay.set(true);
        boolean[] over = {false};
        Runnable ended = () -> {
            // Once: a late second call must not end the next start.
            if (over[0]) return;
            over[0] = true;
            underWay.set(false);
        };
        orEnd(() -> start.accept(ended), ended).run();
    }

    /** {@code step} of a start, which is over when it throws: no button would work again otherwise. */
    static Runnable orEnd(Runnable step, Runnable ended) {
        return () -> {
            try {
                step.run();
            } catch (RuntimeException e) {
                ended.run();
                throw e;
            }
        };
    }
}
