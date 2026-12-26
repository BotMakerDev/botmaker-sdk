// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.plugin.SdkLog;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Notices that the user switched to another of their accounts while a usage limit holds the crew: the limit is then
 * the other account's, and the crew goes on at once. It only looks, and never switches an account itself.
 */
final class AccountWatch {

    /** How often it looks while a limit holds: each look starts the client once. */
    static final Duration EVERY = Duration.ofSeconds(15);

    /** The account active now; empty when signed out or unknown. */
    private final Supplier<Optional<String>> account;
    /** The account the last refused session ran on; null: unknown, or none was refused since this host started. */
    private volatile String refused;
    private long looked = Long.MIN_VALUE;

    AccountWatch(Supplier<Optional<String>> account) {
        this.account = account;
    }

    /** {@code session}'s result, the account it ran on kept when the usage limit refused it. */
    WorkerRunner.Result during(Supplier<WorkerRunner.Result> session) {
        // Asked before it starts: the user may switch while it runs.
        String on = account.get().orElse(null);
        WorkerRunner.Result result = session.get();
        if (result.limitedUntil() > 0) refused = on;
        return result;
    }

    /** Lifts {@code view}'s usage limit in {@code journal} once another account than the refused one is active. */
    void look(Journal journal, JournalView view, long nowMs) {
        if (!view.running() || nowMs >= view.limitedUntil()) {
            looked = Long.MIN_VALUE;
            return;
        }
        if (looked != Long.MIN_VALUE && nowMs - looked < EVERY.toMillis()) return;
        looked = nowMs;
        Optional<String> now = account.get();
        // Signed out, or halfway through a switch: looked at again.
        if (now.isEmpty()) return;
        if (refused == null) {
            // Refused before this host started, or on an account not read: the one active now is taken for it.
            refused = now.get();
        } else if (!now.get().equals(refused)) {
            journal.append(ExploreEvent.Limited.lifted(nowMs));
            SdkLog.info("Explore: another account is active, the crew goes on");
        }
    }
}
