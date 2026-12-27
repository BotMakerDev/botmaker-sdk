// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Edge;

import java.util.List;

/**
 * The quickest way from one screen to another, as a walk would take it; through no button that failed, nor a way back
 * with nothing to press.
 *
 * @param steps its edges in order; empty when no way is known
 */
record WayBetween(String from, String to, List<Edge> steps) {

    static WayBetween of(ScreenGraph map, String from, String to) {
        return new WayBetween(from, to, map.pathTo(from, to,
                edge -> !Neighbours.hasFailed(edge) && !Neighbours.leadsNowhere(map, edge)).orElse(List.of()));
    }

    boolean known() {
        return !steps.isEmpty();
    }

    /** How many of its steps press something; the others only wait. */
    long presses() {
        return steps.stream().filter(step -> !step.onItsOwn()).count();
    }
}
