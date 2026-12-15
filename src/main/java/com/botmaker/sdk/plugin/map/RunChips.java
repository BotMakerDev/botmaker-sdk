// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.run.ViewedRun;
import com.botmaker.sdk.internal.observe.RunEvent;
import com.botmaker.sdk.internal.screens.ScreenStep;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The chip row above 🔭 Explore's live frame (plan 2026-12-15-explore-live-runs, phase 5): one chip per live run of the
 * bot, and which one is shown. It follows the newest run until the user picks one; a picked run stays shown until it
 * ends, and then the newest is followed again. Each chip names the device the run told it plays on, and the screen of
 * the map it last reached. No JavaFX here. FX thread only.
 */
final class RunChips {

    /** What a chip says before its run told its device (the user's call, 2026-12-15). */
    static final String DEVICE_NOT_KNOWN = "device not known yet";
    /** What a chip says for a run that plays on what the project's capture names. */
    static final String PROJECT_DEVICE = "the project's device";

    /** One chip: its run, its text, and whether its run is the one shown. */
    record Chip(String runId, String text, boolean shown) {}

    /** The going runs, oldest first, as the host lists them. */
    private List<ViewedRun> going = List.of();
    /** The run the user picked, or null while the newest is followed. */
    private String picked;
    private final Map<String, String> places = new HashMap<>();
    private final Map<String, String> screens = new HashMap<>();

    /** The going runs are now {@code runs}, oldest first; answers whether the run shown changed. */
    boolean going(List<ViewedRun> runs) {
        String before = shown().orElse(null);
        going = List.copyOf(runs);
        if (picked != null && !isGoing(picked)) picked = null;
        places.keySet().removeIf(id -> !isGoing(id));
        screens.keySet().removeIf(id -> !isGoing(id));
        return !Objects.equals(before, shown().orElse(null));
    }

    /** The user picked {@code runId}'s chip; answers whether the run shown changed. */
    boolean pick(String runId) {
        if (!isGoing(runId)) return false;
        String before = shown().orElse(null);
        picked = runId;
        return !runId.equals(before);
    }

    /** The run shown: the one picked, else the newest; empty while none goes. */
    Optional<String> shown() {
        if (picked != null) return Optional.of(picked);
        return going.isEmpty() ? Optional.empty() : Optional.of(going.getLast().id());
    }

    /** {@code runId} told {@code event}: the device it plays on, or a screen it reached. */
    void told(String runId, RunEvent event) {
        if (!isGoing(runId)) return;
        switch (event) {
            case RunEvent.Device device -> places.put(runId,
                    device.instance().isEmpty() ? PROJECT_DEVICE : device.instance());
            case RunEvent.Step step -> ScreenStep.screen(step.action())
                    .ifPresent(reached -> screens.put(runId, reached.name()));
            default -> { }
        }
    }

    /** Whether {@code runId} told the device it plays on: till then its frame is not shown. */
    boolean deviceKnown(String runId) {
        return places.containsKey(runId);
    }

    /** The screen {@code runId} last reached, or empty. */
    Optional<String> screen(String runId) {
        return Optional.ofNullable(screens.get(runId));
    }

    /** The chips, oldest run first. */
    List<Chip> chips() {
        String shown = shown().orElse(null);
        return going.stream().map(run -> new Chip(run.id(), text(run), run.id().equals(shown))).toList();
    }

    private String text(ViewedRun run) {
        String place = places.getOrDefault(run.id(), DEVICE_NOT_KNOWN);
        String screen = screens.get(run.id());
        return screen == null ? place : place + " · " + screen;
    }

    private boolean isGoing(String runId) {
        return going.stream().anyMatch(run -> run.id().equals(runId));
    }
}
