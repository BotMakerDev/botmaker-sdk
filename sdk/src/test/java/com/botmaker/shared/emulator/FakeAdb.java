// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.shared.emulator;

import com.botmaker.shared.steps.DeviceSteps;
import dadb.AdbStream;
import dadb.Dadb;
import okio.Buffer;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * An {@link AdbDevice} of no device, in its package for its test constructor: it keeps what is sent, answers a command
 * sent beside the held shell with the text it was made with, and refuses any other.
 */
public final class FakeAdb {

    /** What was sent, in order, whichever way it went. */
    public final List<String> sent = new CopyOnWriteArrayList<>();
    private final AdbDevice device;

    public FakeAdb(String answer) {
        Dadb dadb = proxy(Dadb.class, (method, argument) -> {
            if (!method.equals("open") || !argument.startsWith("exec:")) return null;
            sent.add(argument.substring("exec:".length()));
            return proxy(AdbStream.class, (read, none) -> read.equals("getSource") ? new Buffer().writeUtf8(answer)
                    : new Buffer());
        });
        device = new AdbDevice(AdbEndpoint.loopback(5555), dadb, null, null, 5);
    }

    public AdbDevice device() {
        return device;
    }

    /** Runs {@code work}, its commands on the held shell kept too. */
    public void during(Runnable work) {
        DeviceSteps.recording(new DeviceSteps.Recorder() {
            @Override
            public void step(DeviceSteps.Step step) {
                sent.add(step.command());
            }

            @Override
            public void progress(String device, String command, long done, long total) {
            }
        }, () -> {
            work.run();
            return null;
        });
    }

    private interface Answer {
        /** What {@code method} answers, its first argument as text ({@code ""} with none); null refuses it. */
        Object to(String method, String argument);
    }

    private static <T> T proxy(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(FakeAdb.class.getClassLoader(), new Class<?>[]{type},
                (self, method, args) -> {
                    if (method.getName().equals("close")) return null;
                    Object answered = answer.to(method.getName(), args == null ? "" : String.valueOf(args[0]));
                    if (answered == null) throw new UnsupportedOperationException(method.getName());
                    return answered;
                }));
    }
}
