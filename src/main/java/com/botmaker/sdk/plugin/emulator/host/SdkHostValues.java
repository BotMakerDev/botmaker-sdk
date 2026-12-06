// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.host;

import com.botmaker.plugin.api.ValueHolder;
import com.botmaker.plugin.api.source.ManagedMethod;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.sdk.internal.capture.AutoPicks;
import com.botmaker.sdk.internal.config.GoogleReads;
import com.botmaker.sdk.internal.emulator.ReferencePc;
import com.botmaker.sdk.internal.plan.DoneRecords;
import com.botmaker.shared.emulator.config.AccountRecord;

import java.util.List;

/**
 * The SDK's values of this PC: what each emulator and each instance should be (spec
 * {@code 2026-11-12-emulators-window-design.md}, amended: the configuration is the SDK's host data). The host keeps
 * them as Java in its folder of this PC, {@code Emulators.java}, {@code Instances.java} and {@code Accounts.java}; no
 * bot holds them and no run reads them. {@link HostConfig} turns them into shared's model and back. Beside them,
 * {@link DoneRecords#VALUE} in {@code Runs.java}, the one a run writes (2026-11-15).
 */
public final class SdkHostValues implements ValueHolder {

    private static final String WINDOW = " Change it in the Emulators window.";

    public static final ManagedMethod<HostSettings> EMULATOR_SETTINGS =
            ManagedValue.method(SdkHostValue.Id.EMULATOR_SETTINGS)
                    .in(SdkHostValue.Holder.EMULATORS)
                    .holds(HostSettings.class, HostSettings.none())
                    .because("These are the settings each emulator's instances start from." + WINDOW);

    public static final ManagedMethod<HostGames> EMULATOR_GAMES = ManagedValue.method(SdkHostValue.Id.EMULATOR_GAMES)
            .in(SdkHostValue.Holder.EMULATORS)
            .holds(HostGames.class, HostGames.none())
            .because("These are the games every instance of an emulator should have." + WINDOW);

    public static final ManagedMethod<HostSettings> INSTANCE_SETTINGS =
            ManagedValue.method(SdkHostValue.Id.INSTANCE_SETTINGS)
                    .in(SdkHostValue.Holder.INSTANCES)
                    .holds(HostSettings.class, HostSettings.none())
                    .because("These are the settings an instance has of its own, over its emulator's." + WINDOW);

    public static final ManagedMethod<HostGames> INSTANCE_GAMES = ManagedValue.method(SdkHostValue.Id.INSTANCE_GAMES)
            .in(SdkHostValue.Holder.INSTANCES)
            .holds(HostGames.class, HostGames.none())
            .because("These are the games an instance should have of its own." + WINDOW);

    public static final ManagedMethod<HostLabels> INSTANCE_TAGS = ManagedValue.method(SdkHostValue.Id.INSTANCE_TAGS)
            .in(SdkHostValue.Holder.INSTANCES)
            .holds(HostLabels.class, HostLabels.none())
            .because("These are your tags for the instances." + WINDOW);

    public static final ManagedMethod<HostLabels> INSTANCE_USED_BY =
            ManagedValue.method(SdkHostValue.Id.INSTANCE_USED_BY)
                    .in(SdkHostValue.Holder.INSTANCES)
                    .holds(HostLabels.class, HostLabels.none())
                    .because("These are the bots seen launching each instance. BotMaker writes them when a bot is"
                            + " opened.");

    public static final ManagedMethod<HostLabels> INSTANCE_RENAMES =
            ManagedValue.method(SdkHostValue.Id.INSTANCE_RENAMES)
                    .in(SdkHostValue.Holder.INSTANCES)
                    .holds(HostLabels.class, HostLabels.none())
                    .because("These are the instances BotMaker renamed, each old name beside its new one. A bot that"
                            + " still names the old one is pointed at the new one when it is opened.");

    public static final ManagedMethod<HostAccounts> ACCOUNTS = ManagedValue.method(SdkHostValue.Id.ACCOUNTS)
            .in(SdkHostValue.Holder.ACCOUNTS)
            .holds(HostAccounts.class, HostAccounts.none())
            .because("These are the accounts the instances should hold, never a password; each note is the"
                    + " book's." + WINDOW);

    public static final ManagedMethod<HostKnown> BOOK = ManagedValue.method(SdkHostValue.Id.BOOK)
            .in(SdkHostValue.Holder.ACCOUNTS)
            .holds(HostKnown.class, HostKnown.none())
            .because("These are the accounts this PC knows, for every emulator and every bot, never a password."
                    + " Change them in the Accounts window.");

    /** A {@code Verification}'s id: what the book's accounts follow unless one picks its own. */
    public static final ManagedMethod<String> DEFAULT_VERIFICATION =
            ManagedValue.method(SdkHostValue.Id.DEFAULT_VERIFICATION)
                    .in(SdkHostValue.Holder.ACCOUNTS)
                    .holds(String.class, AccountRecord.Verification.FIRST_DEFAULT.id())
                    .because("This is the second step a Google sign-in follows for an account that picks none of its"
                            + " own: phone, code, backup-code or ask. Change it in the Accounts window.");

    public static final ManagedMethod<HostSecrets> SECRETS = ManagedValue.method(SdkHostValue.Id.SECRETS)
            .in(SdkHostValue.Holder.SECRETS)
            .holds(HostSecrets.class, HostSecrets.none())
            .because("These are the secrets this PC keeps, by name and kind, never a value: only this PC's"
                    + " credential store holds that. Add one from a secret's picker.");

    public static final ManagedMethod<HostWorlds> WORLDS = ManagedValue.method(SdkHostValue.Id.WORLDS)
            .in(SdkHostValue.Holder.ACCOUNTS)
            .holds(HostWorlds.class, HostWorlds.none())
            .because("These are the launch targets that share a world, and what one session of each world is."
                    + " Change them in the Accounts window.");

    private SdkHostValues() {}

    @Override
    public List<ManagedValue<?>> values() {
        return List.of(EMULATOR_SETTINGS, EMULATOR_GAMES, INSTANCE_SETTINGS, INSTANCE_GAMES, INSTANCE_TAGS,
                INSTANCE_USED_BY, INSTANCE_RENAMES, ACCOUNTS, BOOK, DEFAULT_VERIFICATION, SECRETS, WORLDS,
                DoneRecords.VALUE, ReferencePc.VALUE,
                AutoPicks.VALUE, GoogleReads.VALUE);
    }
}
