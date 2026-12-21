// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.plugin.api.PluginState;
import com.botmaker.plugin.api.TraceLine;
import com.botmaker.plugin.api.ask.Ask;
import com.botmaker.plugin.api.managed.ManagedValues;
import com.botmaker.plugin.api.managed.RunHostValues;
import com.botmaker.plugin.api.source.ManagedMethod;
import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.RunChannel;
import com.botmaker.plugin.api.run.RunLocks;
import com.botmaker.plugin.api.run.RunStatus;
import com.botmaker.plugin.api.run.Scope;
import com.botmaker.plugin.api.run.ScopePart;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.capture.HostWindows;
import com.botmaker.sdk.internal.place.HostAxis;
import com.botmaker.sdk.internal.config.HostGoogleReads;
import com.botmaker.sdk.internal.emulator.HostReferencePc;
import com.botmaker.sdk.internal.host.BotMarks;
import com.botmaker.sdk.internal.host.Claim;
import com.botmaker.sdk.internal.host.Kept;
import com.botmaker.sdk.internal.host.RunCard;
import com.botmaker.sdk.internal.host.RunHost;
import com.botmaker.sdk.internal.host.RunLine;
import com.botmaker.sdk.internal.plan.HostDone;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.sdk.plugin.values.SdkRunValues;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * The library's run host filled by the contract (plan {@code 2026-12-19-sdk-split.md}, phase 2): lines, details,
 * frames, debug and the card go to the run's {@link RunChannel}, claims are the run's {@link RunLocks}, and the run's
 * user is asked through the contract's {@link Ask}. {@code SdkPlugin}'s {@code onBotRun} wraps the host's channel; a
 * run nobody hosts finds this by {@code ServiceLoader}, over {@link RunChannel#console()}.
 */
public final class ChannelHost implements RunHost, Supplier<RunChannel> {

    private final RunChannel channel;

    /** Over the console, for a run nobody hosts. */
    public ChannelHost() {
        this(RunChannel.console());
    }

    public ChannelHost(RunChannel channel) {
        this.channel = Objects.requireNonNull(channel, "channel");
    }

    /** Starts the SDK's run on the host's {@code channel}: {@code SdkPlugin}'s {@code onBotRun}. */
    public static void started(RunChannel channel) {
        if (channel != null) SdkRun.started(new ChannelHost(channel));
    }

    /** The contract's channel of this run: its host's, the console's when the library runs on another host. */
    public static RunChannel current() {
        return SdkRun.channel() instanceof ChannelHost host ? host.channel : RunChannel.console();
    }

    /** The contract's channel under this host: the deprecated {@code console.Ask} asks through it. */
    @Override
    public RunChannel get() {
        return channel;
    }

    /** The contract's lock of {@code claim}: the same axes, by name, on {@link HostAxis}. */
    public static Lock lock(Claim claim) {
        List<ScopePart> parts = claim.parts().stream()
                .map(part -> ScopePart.of(HostAxis.valueOf(part.axis().name()), part.value()))
                .toList();
        return Lock.of(Scope.of(parts), claim.capacity());
    }

    /** The contract's status of {@code card}. */
    static RunStatus runStatus(RunCard card) {
        RunStatus status = RunStatus.of(card.headline()).progress(card.done(), card.total());
        for (RunCard.Fact fact : card.facts()) status = status.fact(fact.name(), fact.value());
        for (RunCard.Picture picture : card.pictures()) status = status.picture(picture.bytes(),picture.caption());
        return card.isWaiting() ? status.waitsOnYou() : status;
    }

    /** The contract's line of {@code line}. */
    static TraceLine traceLine(RunLine line) {
        Optional<TraceLine.Region> region = line.where()
                .map(where -> new TraceLine.Region(where.x(), where.y(), where.width(), where.height()));
        return new TraceLine(line.at(), TraceLine.Level.valueOf(line.level().name()), line.source(), line.text(),
                line.count(), line.writerClass(), line.writerMethod(), "", OptionalInt.empty(), region,
                line.values());
    }

    @Override
    public void line(RunLine line, Throwable cause) {
        if (line != null) channel.line(traceLine(line), cause);
    }

    @Override
    public void details(Map<String, String> details) {
        channel.details(details);
    }

    @Override
    public void frame(byte[] frame) {
        channel.frame(frame);
    }

    @Override
    public boolean debug() {
        return channel.debug();
    }

    @Override
    public void debug(boolean on) {
        channel.debug(on);
    }

    @Override
    public boolean recorded() {
        return channel.recorded();
    }

    @Override
    public Optional<Path> folder() {
        return channel.folder();
    }

    @Override
    public void status(RunCard card) {
        if (card != null) channel.status(runStatus(card));
    }

    @Override
    public boolean take(Claim claim) {
        return RunLocks.take(lock(claim));
    }

    @Override
    public void release(Claim claim) {
        RunLocks.release(lock(claim));
    }

    @Override
    public List<String> ordered(String prompt, List<String> rows) {
        return Ask.ordered(prompt, rows);
    }

    /** Claims the SDK's values, then hands the bot's to whoever claimed them. */
    @Override
    public void install(Class<?>... values) {
        SdkValues.claim();
        ManagedValues.install(values);
    }

    @Override
    public BotMarks marks(Class<?>... values) {
        return MarkedValues.read(values);
    }

    @Override
    public Kept<HostDone> done() {
        return kept(SdkRunValues.DONE);
    }

    @Override
    public Kept<HostWindows> windows() {
        return kept(SdkRunValues.WINDOWS);
    }

    @Override
    public Kept<HostGoogleReads> googleReads() {
        return kept(SdkRunValues.GOOGLE_READS);
    }

    @Override
    public Kept<HostReferencePc> referencePc() {
        return kept(SdkRunValues.REFERENCE_PC);
    }

    /** The SDK's state folder in the bot, named by the plugin's coordinate. */
    @Override
    public Path stateFolder(Path project) {
        return PluginState.folder(project, GROUP, ARTIFACT);
    }

    /** The SDK's coordinate, its pom's: it names its folders in a bot and on this PC, and starts its tools' names. */
    public static final String GROUP = "com.github.BotMakerDev.botmaker-sdk";
    public static final String ARTIFACT = "sdk-plugin";

    /** {@code value} in the run's values of this PC ({@link RunHostValues}). */
    static <T> Kept<T> kept(ManagedMethod<T> value) {
        return new Kept<>() {
            @Override
            public Optional<T> read() {
                return RunHostValues.read(value);
            }

            @Override
            public Optional<String> update(UnaryOperator<T> change) {
                return RunHostValues.update(value, change);
            }
        };
    }
}
