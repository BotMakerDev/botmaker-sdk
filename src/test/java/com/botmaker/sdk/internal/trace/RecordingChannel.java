// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.trace;

import com.botmaker.sdk.internal.host.RunHost;
import com.botmaker.sdk.internal.host.RunLine;

import java.util.ArrayList;
import java.util.List;

/** A run channel that keeps every line it is handed, with its own debug switch; tests start a run on it. */
public final class RecordingChannel implements RunHost {

    public final List<RunLine> lines = new ArrayList<>();
    private volatile boolean debug;

    public RecordingChannel(boolean debug) {
        this.debug = debug;
    }

    /** Starts the SDK's run on a fresh channel and answers it. */
    public static RecordingChannel start(boolean debug) {
        RecordingChannel channel = new RecordingChannel(debug);
        SdkRun.started(channel);
        return channel;
    }

    /** Puts the run back on the console. */
    public static void stop() {
        SdkRun.ended();
    }

    @Override
    public void line(RunLine line, Throwable cause) {
        lines.add(line);
    }

    @Override
    public boolean debug() {
        return debug;
    }

    @Override
    public void debug(boolean on) {
        debug = on;
    }
}
