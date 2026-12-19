// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.host;

import java.util.stream.Collectors;

/** {@link RunHost#console()}: its own debug switch, and a card that waits on its user printed once. */
final class ConsoleHost implements RunHost {

    private volatile boolean debug;
    private String lastWait = "";

    ConsoleHost(boolean debug) {
        this.debug = debug;
    }

    @Override
    public boolean debug() {
        return debug;
    }

    @Override
    public void debug(boolean on) {
        debug = on;
    }

    @Override
    public synchronized void status(RunCard card) {
        String words = card == null || !card.isWaiting() ? "" : card.headline() + card.facts().stream()
                .map(fact -> " · " + fact.name() + ": " + fact.value()).collect(Collectors.joining());
        if (!words.isEmpty() && !words.equals(lastWait)) System.out.println(words);
        lastWait = words;
    }
}
