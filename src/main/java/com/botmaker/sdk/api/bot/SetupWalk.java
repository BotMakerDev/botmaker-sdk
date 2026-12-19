// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.bot.params.ParamKey;
import com.botmaker.plugin.api.palette.Hidden;
import com.botmaker.plugin.api.run.RunArguments;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.plan.SetupArgs;
import com.botmaker.sdk.internal.plan.SetupRun;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.sdk.internal.trace.SdkRun;

import java.util.ArrayList;
import java.util.List;

/**
 * The SDK's <em>Set up the game</em> run (2026-12-07, spec {@code 2026-12-07-game-setup-layer-design.md} § The setup
 * walk): on the writable reference device its {@link SetupArgs} names, starts the game and walks the bot's setup plan,
 * then the map's ready screen ({@link SetupRun}). The plugin saves the device as the game's layer when it says met.
 * Its last line, after {@link SetupRun#ENDED}, says how it ended.
 */
public final class SetupWalk {

    private SetupWalk() {}

    /**
     * The run's main: {@code args} are the binary names of the bot's value holders, as Studio hands a declared run; the
     * device is its {@link SetupArgs}. An arg that does not load is said, and nothing is walked.
     */
    @Hidden("the SDK's Set up the game run")
    public static void main(String[] args) {
        SetupArgs setup;
        try {
            setup = RunArguments.read(SetupArgs.class);
        } catch (IllegalArgumentException e) {
            Say.info(SetupRun.said(new SetupRun.Unmet("its arguments do not read: " + e.getMessage()), null, null));
            return;
        }
        List<Class<?>> holders = new ArrayList<>();
        for (String name : args) {
            try {
                holders.add(Class.forName(name, false, Thread.currentThread().getContextClassLoader()));
            } catch (ClassNotFoundException | LinkageError e) {
                Debug.error("Set up the game cannot load the bot's " + name + ": " + e);
                Say.info(SetupRun.said(new SetupRun.Unmet("the bot's " + name + " does not load"), null, null));
                return;
            }
        }
        // Read and pressed where the plugin booted the device, whatever place the run would be dealt.
        System.setProperty(InstalledGame.CAPTURE_EMULATOR, setup.instance());
        Class<?>[] values = holders.toArray(Class<?>[]::new);
        Bot.trial(() -> walk(values), values);
    }

    /** Starts the game, then walks; the last line is said however the walk ends, a stop's or a failure's included. */
    private static void walk(Class<?>[] values) {
        String said = SetupRun.said(new SetupRun.Unmet("the walk stopped before its end"), null, null);
        String fingerprint = null;
        try {
            Plan authors = SdkRun.channel().marks(values).setupPlan() instanceof Plan plan ? plan : Plan.NONE;
            fingerprint = SetupRun.fingerprint(authors, values);
            said = SetupRun.said(new SetupRun.Unmet("the game did not start"), fingerprint, null);
            Bot.launchConfiguredTarget(Bot.StartMode.COLD);
            said = SetupRun.said(new SetupRun.Unmet("the walk stopped before its end"), fingerprint, null);
            said = SetupRun.said(SetupRun.walk(authors, values), fingerprint, System.getProperty(ParamKey.BOT_PROPERTY));
        } catch (RuntimeException e) {
            // A stuck run's throw says why; a stop says nothing and keeps the line above.
            if (e.getMessage() != null && !e.getMessage().isBlank()) {
                said = SetupRun.said(new SetupRun.Unmet(e.getMessage()), fingerprint, null);
            }
            throw e;
        } finally {
            Say.info(said);
        }
    }
}
