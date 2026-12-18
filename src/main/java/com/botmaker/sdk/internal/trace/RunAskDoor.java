// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.trace;

import com.botmaker.plugin.api.ask.Answer;
import com.botmaker.plugin.api.ask.AskDoor;
import com.botmaker.plugin.api.ask.Question;

import java.util.Optional;

/**
 * Where the contract's {@code Ask} asks in a run of an SDK bot (2026-12-18): the run's channel to its host, which shows
 * the question and sends the answer back. Empty with no host, so it asks on the console. Found by
 * {@code ServiceLoader}, so it keeps a public constructor and holds nothing.
 */
public final class RunAskDoor implements AskDoor {

    @Override
    public Optional<Answer> ask(Question question) {
        return SdkRun.channel().ask(question);
    }
}
