// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.plugin.api.TypeHolder;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.plugin.api.value.DeclaredCall;
import com.botmaker.plugin.api.value.PluginType;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.internal.capture.AutomaticSource;
import com.botmaker.sdk.internal.capture.CurrentSource;
import com.botmaker.sdk.internal.capture.Desktop;
import com.botmaker.sdk.internal.capture.Monitor;
import com.botmaker.sdk.internal.capture.NamedWindow;
import com.botmaker.sdk.internal.capture.RegionSource;

import java.util.List;
import com.botmaker.sdk.internal.host.RunCard;
import com.botmaker.sdk.internal.host.RunHost;
import com.botmaker.sdk.internal.launch.LaunchTarget;
import com.botmaker.sdk.internal.screens.MapLaws;
import com.botmaker.sdk.internal.screens.MapForm;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import java.util.Map;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.internal.web.WebSource;


/**
 * The calls a {@link CaptureSource} is written as. The type itself is {@link SdkTypes#CAPTURE_SOURCE}, declared
 * with the others and written through these ({@code writtenAsParts()}).
 *
 * <p>{@code CaptureSource} is an interface, so the host cannot take one apart through a single
 * {@link ComponentType}. Each concrete source is its own part: {@code Source.current()},
 * {@code CaptureSource.desktop()}, {@code .monitor(i)}, {@code .window("t")},
 * {@code .emulator("n")} and {@code CaptureSource.region(source, rect)}. The host reads a
 * {@code CaptureSource} slot as whichever of them the Java is, and writes a value back through the one
 * matching its class — which is what {@code writtenAsParts()} on the type says.
 *
 * <p>{@code SdkPlugin} names this class; the host tries the shapes in {@link #components()}'s order: the six it
 * writes, then the chained region, which it only reads.
 */
public final class CaptureTypes implements TypeHolder {

    private CaptureTypes() {}

    @Override
    public List<PluginType<?>> types() {
        return List.of();
    }

    @Override
    public List<ComponentType<?>> components() {
        return List.of(CURRENT, AUTOMATIC, DESKTOP, MONITOR, WINDOW, EMULATOR, REGION, REGION_CHAIN, RUN_CARD_OF, RUN_HOST_CONSOLE, RUN_HOST_FOUND, LAUNCH_TARGET_PARSE, MAP_LAWS_OF, SCREEN_GRAPH_OF, SCREEN_GRAPH_OF_2, SCREEN_GRAPH_OF_SCREENS, SCREEN_GRAPH_OF_SCREENS_2, WEB_SOURCE_OVER, OPTIONS_DEFAULTS);
    }

    /** {@code CaptureSource.automatic()}: where the game's launch target says its pixels are (2026-11-25). */
    public static final DeclaredCall<AutomaticSource> AUTOMATIC = ComponentType.part(AutomaticSource.class)
            .writtenAs(CaptureSource::automatic);

    /**
     * {@code Source.current()}. Built as the ambient source itself rather than by calling the factory, which
     * would resolve it to whatever the editor's own process has installed.
     */
    public static final DeclaredCall<CurrentSource> CURRENT = ComponentType.part(CurrentSource.class)
            .writtenAs(Source::current)
            .builtAs(CurrentSource::new);

    /** {@code CaptureSource.desktop()}. */
    public static final DeclaredCall<Desktop> DESKTOP = ComponentType.part(Desktop.class)
            .writtenAs(CaptureSource::desktop);

    /** {@code CaptureSource.monitor(index)}. */
    public static final DeclaredCall<Monitor> MONITOR = ComponentType.part(Monitor.class)
            .writtenAs(CaptureSource::monitor);

    /** {@code CaptureSource.window("class", "title")}. */
    public static final DeclaredCall<NamedWindow> WINDOW = ComponentType.part(NamedWindow.class)
            .writtenAs(CaptureSource::window);

    /**
     * {@code CaptureSource.emulator("name")}: the class behind it is {@code internal}, and a bot writes the
     * factory, never the class.
     */
    public static final DeclaredCall<EmulatorSource> EMULATOR = ComponentType.part(EmulatorSource.class)
            .writtenAs(CaptureSource::emulator);

    /**
     * {@code CaptureSource.region(source, new Rect(x, y, w, h))}: a region is a part of which pixels the bot
     * reads, so it is a value too. A region of a region is written as one call inside the other.
     *
     * <p>Named with {@link Ref#member}, not a reference: {@code CaptureSource} has a static
     * {@code region(source, rect)} and an instance {@code source.region(rect)}, so {@code CaptureSource::region}
     * is ambiguous in javac. It is the one factory here that a reference cannot name.
     *
     * <p><b>It stays (decided).</b> Both {@code region}s are what a bot writes, and a new-named
     * static factory would still leave {@link #REGION_CHAIN} reading the instance one through
     * {@code Ref.member}.
     */
    public static final DeclaredCall<RegionSource> REGION = ComponentType.part(RegionSource.class)
            .writtenAsMember(Ref.member(CaptureSource.class, "region", CaptureSource.class, Rect.class),
                    RegionSource::parent, RegionSource::sub);

    /**
     * {@code source.region(new Rect(…))}: the chain a person writes, read as the region it builds. It is an
     * instance factory, so the host never writes it: an edited region is written as {@link #REGION}. Named by
     * {@link Ref#member} for the reason {@link #REGION} is.
     */
    public static final DeclaredCall<RegionSource> REGION_CHAIN = ComponentType.part(RegionSource.class)
            .writtenAsMember(Ref.member(CaptureSource.class, "region", Rect.class),
                    RegionSource::parent, RegionSource::sub);

    public static final DeclaredCall<RunCard> RUN_CARD_OF = ComponentType.part(RunCard.class).writtenAs(RunCard::of);

    public static final DeclaredCall<RunHost> RUN_HOST_CONSOLE = ComponentType.part(RunHost.class)
            .writtenAs(RunHost::console);

    public static final DeclaredCall<RunHost> RUN_HOST_FOUND = ComponentType.part(RunHost.class)
            .writtenAs(RunHost::found);

    public static final DeclaredCall<LaunchTarget> LAUNCH_TARGET_PARSE = ComponentType.part(LaunchTarget.class)
            .writtenAs(LaunchTarget::parse);

    public static final DeclaredCall<MapLaws> MAP_LAWS_OF = ComponentType.part(MapLaws.class)
            .writtenAs((Ref.Of1<MapForm<Object, Object>, MapLaws<Object, Object>>) MapLaws::of);

    public static final DeclaredCall<ScreenGraph> SCREEN_GRAPH_OF = ComponentType.part(ScreenGraph.class)
            .writtenAs((Ref.Of1<Map<String, MapScreen>, ScreenGraph>) ScreenGraph::of);

    public static final DeclaredCall<ScreenGraph> SCREEN_GRAPH_OF_2 = ComponentType.part(ScreenGraph.class)
            .writtenAs((Ref.Of2<Map<String, MapScreen>, Map<String, MapGroup>, ScreenGraph>) ScreenGraph::of);

    public static final DeclaredCall<ScreenGraph> SCREEN_GRAPH_OF_SCREENS = ComponentType.part(ScreenGraph.class)
            .writtenAs((Ref.Of1<Map<String, Screen>, ScreenGraph>) ScreenGraph::ofScreens);

    public static final DeclaredCall<ScreenGraph> SCREEN_GRAPH_OF_SCREENS_2 = ComponentType.part(ScreenGraph.class)
            .writtenAs((Ref.Of2<Map<String, Screen>, Map<String, Group>, ScreenGraph>) ScreenGraph::ofScreens);

    public static final DeclaredCall<WebSource> WEB_SOURCE_OVER = ComponentType.part(WebSource.class)
            .writtenAs(WebSource::over);

    public static final DeclaredCall<WebSource.Options> OPTIONS_DEFAULTS = ComponentType.part(WebSource.Options.class)
            .writtenAs(WebSource.Options::defaults);
}
