// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** The screens looked at in the Screen tab, in their order: what its ‹ Back goes back through. */
final class LookedAt {

    /** The latest last, which is the one looked at now; never the same one twice in a row. */
    private final List<String> seen = new ArrayList<>();

    /** {@code constant} is looked at now. */
    void see(String constant) {
        if (seen.isEmpty() || !seen.getLast().equals(constant)) seen.add(constant);
    }

    /** The latest one, still so once no screen is picked; empty when none was. */
    Optional<String> latest() {
        return seen.isEmpty() ? Optional.empty() : Optional.of(seen.getLast());
    }

    /** The screen looked at before this one; empty for the first. */
    Optional<String> before() {
        return seen.size() < 2 ? Optional.empty() : Optional.of(seen.get(seen.size() - 2));
    }

    /** Goes back to {@link #before()}, which is the one looked at from now on. */
    Optional<String> back() {
        Optional<String> before = before();
        if (before.isPresent()) seen.removeLast();
        return before;
    }

    void rename(Renamed renamed) {
        seen.replaceAll(renamed::now);
    }

    /** Only the screens still in the map: a deleted one is never gone back to. */
    void retain(Set<String> constants) {
        List<String> left = seen.stream().filter(constants::contains).toList();
        seen.clear();
        // Two side by side once the one between them went are one.
        left.forEach(this::see);
    }
}
