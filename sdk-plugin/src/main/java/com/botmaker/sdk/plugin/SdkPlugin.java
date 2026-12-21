// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.DeclaredPlugin;
import com.botmaker.plugin.api.StudioPlugin;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.plugin.launch.GameButton;
import com.botmaker.sdk.plugin.launch.GameReady;
import com.botmaker.sdk.api.bot.Bot;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.emulator.DeviceLook;
import com.botmaker.sdk.internal.emulator.EmulatorSize;
import com.botmaker.sdk.plugin.assist.SdkAssist;
import com.botmaker.sdk.plugin.assist.SdkCompanions;
import com.botmaker.sdk.plugin.view.SdkStatusViews;
import com.botmaker.sdk.plugin.view.SdkViews;
import com.botmaker.sdk.plugin.emulator.SdkPools;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.sdk.plugin.emulator.SdkStarts;
import com.botmaker.sdk.plugin.emulator.StaleRebuilds;
import com.botmaker.sdk.plugin.assist.FxCall;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;
import com.botmaker.shared.launch.LaunchSpec;

import java.util.Optional;
import com.botmaker.sdk.plugin.emulator.host.HostIds;
import com.botmaker.sdk.plugin.emulator.host.SdkHostValues;
import com.botmaker.sdk.plugin.emulator.host.UsedBy;
import com.botmaker.sdk.plugin.secrets.SignInDoor;
import com.botmaker.sdk.plugin.types.HostTypes;
import com.botmaker.sdk.plugin.map.ScreenMap;
import com.botmaker.sdk.plugin.overlay.SdkOverlay;
import com.botmaker.sdk.plugin.editors.SdkEditors;
import com.botmaker.sdk.plugin.pictures.MoveOffer;
import com.botmaker.sdk.plugin.run.ChannelHost;
import com.botmaker.sdk.plugin.run.SdkReportViews;
import com.botmaker.sdk.plugin.run.SdkRunOverlay;
import com.botmaker.sdk.plugin.run.SdkRuns;
import com.botmaker.sdk.plugin.settings.VmKeeper;
import com.botmaker.sdk.plugin.source.WindowDoubtPicker;
import com.botmaker.shared.emulator.reference.ThisPc;
import com.botmaker.shared.platform.Os;
import com.botmaker.sdk.plugin.types.CaptureTypes;
import com.botmaker.sdk.plugin.types.PlanTypes;
import com.botmaker.sdk.plugin.types.RunTypes;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import com.botmaker.sdk.plugin.types.SdkTypes;
import com.botmaker.sdk.plugin.types.SettingsTypes;

/**
 * The BotMaker SDK, as a Studio plugin.
 *
 * <p>This is plugin #1, and it is deliberately <b>an ordinary implementation of {@link StudioPlugin} with no
 * back door</b>: no {@code instanceof SdkPlugin} branch in the host, no package-private hook, no second
 * interface. Studio loads it off the open project's classpath like any other plugin. One implementor proves
 * little about a contract; an implementor that cannot cheat proves rather more.
 *
 * <h2>The palette</h2>
 *
 * <p>{@link SdkPalette} states it as steps: the classes offered, and what menus and the run's trace say of their
 * members; the library carries no mark of it. What an older pin may be offered is that catalog <b>intersected with
 * the bot's own resolved jar</b>, which the host computes from bytecode.
 *
 * <h2>Where this class may live, and where it may not</h2>
 *
 * <p>Under {@code com.botmaker.sdk.plugin}, never {@code com.botmaker.sdk.api} or {@code internal}: a bot
 * cannot write this name down, and nothing a bot links may reach JavaFX or the toolkit
 * ({@code PluginLayersTest}).
 */
public final class SdkPlugin extends DeclaredPlugin {

    /**
     * The whole plugin, stated once: the types it owns and the parts inside its values ({@link SdkTypes}), the
     * editors a type cannot choose for itself ({@link SdkEditors}), the {@code @SdkValue} values its windows keep
     * ({@link SdkValues}), its buttons ({@link SdkToolbarItems}), its part of the run overlay
     * ({@link SdkRunOverlay}), and what it does while a project is open ({@link #opened}, {@link #closing}).
     *
     * <p><b>Constructing a plugin must not link an optional dependency</b>, so every surface is named by its
     * holder class, built and asked only when the host asks.
     * {@code javafx-controls} is {@code optional} here, so the classpath a headless host resolves this plugin
     * onto — the CLI's {@code validate} and {@code run}, the registry's CI — does not have it, and a constructor
     * that touched a JavaFX type fails there with:
     *
     * <pre>
     * NoClassDefFoundError: javafx/scene/Node
     * </pre>
     *
     * <p>{@code PluginLoader} catches that, so the symptom is an empty palette and one refusal. It never
     * shows locally, because an {@code optional} dependency <em>is</em> on this module's own classpath
     * ({@code SdkPluginHeadlessTest}).
     */
    public SdkPlugin() {
        super(StudioPlugin.declare()
                .types(SdkTypes.class, RunTypes.class, ScreenTypes.class, PlanTypes.class, CaptureTypes.class,
                        SettingsTypes.class, HostTypes.class)
                .editors(SdkEditors.class)
                .palette(SdkPalette.class)
                .values(SdkValues.class, SdkHostValues.class)
                .toolbar(SdkToolbarItems.class)
                .runOverlay(SdkRunOverlay.class)
                .overlay(SdkOverlay.class)
                .assistant(SdkAssistant.class)
                .assistantGuide(SdkAssist.GUIDE)
                .trial(Bot::trial)
                .readiness(GameReady::now)
                .onProjectOpened(SdkPlugin::opened)
                .onProjectClosing(SdkPlugin::closing)
                .onBotRun(ChannelHost::started)
                .reportViews(SdkReportViews.class)
                .runs(SdkRuns.class)
                .companions(SdkCompanions.class)
                .views(SdkViews.class)
                .statusViews(SdkStatusViews.class)
                .reopen(SdkWindows.class)
                .pools(SdkPools.class)
                .starts(SdkStarts.class)
                .showcase(SdkShowcase.class));
    }

    /** Whether the window-doubt picker listens to this project's runs: in a process with a screen only. */
    private static volatile boolean doubtPickerBound;

    /**
     * The toolbar's game button names what this project launches, so it is told which project that is, and the
     * plugin half's warnings go to its log. A project whose pictures are still at its resources' root is asked about
     * moving them into the SDK's folder ({@link MoveOffer}), and the bot is noted beside the emulator instances it
     * launches, for the Emulators window ({@link UsedBy}). On Windows, the game VMs' shutdown settings are applied
     * while a project is open.
     *
     * <p>This runs once in each process that hosts the plugin (the core and Studio, since the core's phase 10c): the
     * offer is a dialog and the VMs are the user's machine's, so both happen once, where there is a screen.
     */
    private static void opened(StudioServices services) {
        SdkLog.bind(services);
        GameButton.bind(services);
        GameReady.bind(services);
        HostIds.bind(services);
        // every reference device this process boots or builds reads this PC's memory, cores, scale and sound
        ThisPc.readFrom(() -> HostConfig.referencePc(services));
        // the door every run of this PC types its secrets through, open until the process exits
        SignInDoor.serve(services);
        // a stale game setup layer of the open bot's game is walked again once nothing plays on its device
        StaleRebuilds.start(services, () -> FxCall.call(() -> staleGame(services)));
        if (!services.hasUi()) return;
        UsedBy.remember(services);
        MoveOffer.offer(services);
        // a run that cannot tell which window its launch opened is the game's asks here
        WindowDoubtPicker.bind(services);
        doubtPickerBound = true;
        if (Os.current() == Os.WINDOWS) VmKeeper.start(services);
    }

    /** The open bot's game on its reference device, as the stale layer watch reads it; empty for any other. On FX. */
    private static Optional<StaleRebuilds.Game> staleGame(StudioServices services) {
        String played = LaunchTargetValue.played(services);
        if (played == null) return Optional.empty();
        LaunchSpec target = LaunchSpec.parse(played);
        return ScreenSize.playsOn(services).map(recipe -> new StaleRebuilds.Game(target, recipe, services.projectDir()));
    }

    /** Releases what this plugin bound to the project that is being left; the instance is reused for the next. */
    private static void closing() {
        StaleRebuilds.stop();
        GameButton.unbind();
        GameReady.unbind();
        VmKeeper.stop();
        // only where a UI bound it: the picker is JavaFX, which a headless host may not have
        if (doubtPickerBound) WindowDoubtPicker.unbind();
        doubtPickerBound = false;
        ScreenMap.letGoAll();
        // the emulator sizes the look and act tools set go back to the user's
        EmulatorSize.releaseAll();
        DeviceLook.releaseAll();
        SdkLog.unbind();
    }
}
