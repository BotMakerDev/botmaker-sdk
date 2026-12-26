// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.host;

import com.botmaker.plugin.api.PluginState;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.ManagedMethod;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.config.GoogleReads;
import com.botmaker.sdk.internal.config.HostGoogleReads;
import com.botmaker.sdk.internal.place.PlaceKeys;
import com.botmaker.sdk.internal.emulator.HostReferencePc;
import com.botmaker.sdk.plugin.run.ChannelHost;
import com.botmaker.sdk.plugin.values.SdkRunValues;
import com.botmaker.shared.emulator.GoogleAccount;
import com.botmaker.shared.emulator.PackageName;
import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.config.ConfigField;
import com.botmaker.shared.emulator.config.ConfigValue;
import com.botmaker.shared.emulator.config.EmulatorConfig;
import com.botmaker.shared.emulator.config.GameRecord;
import com.botmaker.shared.emulator.config.InstanceKey;
import com.botmaker.shared.emulator.config.Layer;
import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.PcSettings.Limits;
import com.botmaker.shared.tools.UserDirs;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * This PC's emulator configuration, between the SDK's values of this PC ({@link SdkHostValues}) and shared's model
 * ({@link EmulatorConfig}). Reading turns the rows into layers; writing turns the layers back into rows and keeps
 * every row this build does not understand (a product, a field or an account kind a newer BotMaker wrote), so an
 * older BotMaker never erases a newer one's data.
 */
public final class HostConfig {

    private HostConfig() {}

    /** The seven values as they are written. */
    public record Rows(HostSettings emulatorSettings, HostGames emulatorGames, HostSettings instanceSettings,
                       HostGames instanceGames, HostLabels tags, HostLabels usedBy, HostAccounts accounts) {

        public static final Rows NONE = new Rows(HostSettings.none(), HostGames.none(), HostSettings.none(),
                HostGames.none(), HostLabels.none(), HostLabels.none(), HostAccounts.none());
    }

    /**
     * What the window reads.
     *
     * @param usedBy the bots seen launching each instance, in the order they were first seen
     */
    public record State(EmulatorConfig config, Map<InstanceKey, List<String>> usedBy) {

        public static final State EMPTY = new State(EmulatorConfig.EMPTY, Map.of());

        public List<String> usedBy(InstanceKey key) {
            return usedBy.getOrDefault(key, List.of());
        }
    }

    // ---- the folder ----

    /**
     * Where the window keeps what is not a value (saved filters, the applies log): {@code state/} in the SDK's folder
     * of this PC, beside the classes the host writes.
     */
    public static Path stateDir() {
        return UserDirs.config().resolve("plugins").resolve(PluginState.part(ChannelHost.GROUP))
                .resolve(PluginState.part(ChannelHost.ARTIFACT)).resolve("state");
    }

    /**
     * This PC's account book, for every emulator and every bot; the first use moves in the {@code accounts.json} an
     * older SDK kept in {@link #stateDir()}.
     */
    public static HostBook accounts(StudioServices services) {
        return new HostBook(services, stateDir(), GoogleAccount::signedIn);
    }

    /**
     * The secrets this PC keeps ({@link SdkHostValues#SECRETS}): names and kinds, no value; none when none was written
     * yet. Throws when the list is there and does not read, so nothing is written over it.
     */
    public static HostSecrets secrets(StudioServices services) throws IOException {
        if (services == null) return HostSecrets.none();
        Optional<ValueContext> list;
        try {
            list = services.hostValues().open(SdkHostValues.SECRETS);
        } catch (RuntimeException failed) {
            throw new IOException("This PC's list of secrets could not be opened: " + failed.getMessage(), failed);
        }
        if (list.isEmpty()) return HostSecrets.none();
        return list.get().value(HostSecrets.class)
                .orElseThrow(() -> new IOException("This PC's list of secrets could not be read."));
    }

    /**
     * Changes the secrets this PC keeps by {@code edit}, read and written under one lock so two adds never lose one;
     * one step of this PC's undo named {@code label}.
     */
    public static void changeSecrets(StudioServices services, String label, UnaryOperator<HostSecrets> edit)
            throws IOException {
        Optional<String> refused = step(services, label, () -> {
            HostSecrets before;
            try {
                before = secrets(services);
            } catch (IOException unread) {
                return Optional.of(unread.getMessage());
            }
            return write(services, SdkHostValues.SECRETS, HostSecrets.class, before, edit.apply(before));
        });
        if (refused.isPresent()) throw new IOException(refused.get());
    }

    // ---- through the host ----

    /**
     * The configuration on this PC; empty when nothing was written yet or the host keeps no values of this PC. Each
     * account an instance lists has the book's note.
     */
    public static State load(StudioServices services) {
        Rows rows = rows(services);
        HostKnown book = read(services, SdkHostValues.BOOK, HostKnown.class, HostKnown.none());
        return new State(config(rows, HostBook.notes(book)), usedBy(rows.usedBy()));
    }

    /**
     * Changes the configuration as it is written now.
     *
     * @return empty when written, else why not, in the host's words
     */
    public static Optional<String> update(StudioServices services, UnaryOperator<EmulatorConfig> change) {
        return step(services, "Change this PC's emulators", () -> {
            Rows before = rows(services);
            Map<AccountRecord.Key, String> notes = HostBook.notes(
                    read(services, SdkHostValues.BOOK, HostKnown.class, HostKnown.none()));
            Rows next = rows(change.apply(config(before, notes)), before, notes);
            return write(services, before, next);
        });
    }

    /**
     * Remembers that {@code bot} launches {@code targets}: it is added to those instances, and taken off the others
     * among {@code known}. An instance not in {@code known} (its emulator was not found this time) keeps the bot.
     * Nothing is written when that is already so.
     */
    public static Optional<String> seen(StudioServices services, String bot, Collection<InstanceKey> targets,
                                        Collection<InstanceKey> known) {
        return step(services, SEEN + bot + " launches",() -> {
            Rows before = rows(services);
            HostLabels next = seen(before.usedBy(), bot, targets, known);
            return write(services, before, new Rows(before.emulatorSettings(), before.emulatorGames(),
                    before.instanceSettings(), before.instanceGames(), before.tags(), next, before.accounts()));
        });
    }

    /**
     * Moves an instance's rows to its new name after the instance was renamed: its settings, games, accounts, tags
     * and the bots seen launching it, with the rows this build does not understand. Rows the new name had are
     * replaced. Then each account of the book that plays at it plays at the new name ({@link #movedPlaysAt}), and its
     * last Google read is the new name's ({@link #movedRead}); either refused leaves the rename recorded.
     */
    public static Optional<String> rename(StudioServices services, InstanceKey from, InstanceKey to) {
        return step(services, RENAMED,() -> {
            Rows before = rows(services);
            Optional<String> refused = write(services, before, renamed(before, from, to));
            if (refused.isPresent()) return refused;
            HostLabels renames = renames(services);
            refused = write(services, SdkHostValues.INSTANCE_RENAMES, HostLabels.class, renames,
                    InstanceRenames.recorded(renames, from, to));
            if (refused.isPresent()) return refused;
            HostKnown book = read(services, SdkHostValues.BOOK, HostKnown.class, null);
            if (book != null) {
                refused = write(services, SdkHostValues.BOOK, HostKnown.class, book, movedPlaysAt(book, from, to));
                if (refused.isPresent()) return refused;
            }
            HostGoogleReads reads = read(services, SdkRunValues.GOOGLE_READS, HostGoogleReads.class, null);
            return reads == null ? Optional.empty()
                    : write(services, SdkRunValues.GOOGLE_READS, HostGoogleReads.class, reads, movedRead(reads, from, to));
        });
    }

    /**
     * {@code reads} with the row of the instance {@code from} names under {@code to}'s name, replacing the row that
     * name had: the instance holds what it held before its rename.
     */
    static HostGoogleReads movedRead(HostGoogleReads reads, InstanceKey from, InstanceKey to) {
        String old = from.reference();
        String now = to.reference();
        if (old.equals(now) || reads.list().stream().noneMatch(row -> row.instance().equals(old))) return reads;
        return new HostGoogleReads(reads.list().stream()
                .filter(row -> !row.instance().equals(now))
                .map(row -> row.instance().equals(old) ? new HostGoogleReads.Row(now, row.accounts(), row.at()) : row)
                .toList());
    }

    /**
     * Forgets an instance that was deleted: its rows, the bots seen launching it, the renames that led to it, and its
     * last Google read, which a new instance of its name would be taken to hold. A bot that still names it is told so
     * by its checks ("no instance").
     */
    public static Optional<String> forget(StudioServices services, InstanceKey key) {
        return step(services, FORGOTTEN,() -> {
            Rows before = rows(services);
            Optional<String> refused = write(services, before, dropped(before, key));
            if (refused.isPresent()) return refused;
            HostLabels renames = renames(services);
            refused = write(services, SdkHostValues.INSTANCE_RENAMES, HostLabels.class, renames,
                    InstanceRenames.dropped(renames, key));
            if (refused.isPresent()) return refused;
            HostGoogleReads reads = read(services, SdkRunValues.GOOGLE_READS, HostGoogleReads.class, null);
            return reads == null ? Optional.empty()
                    : write(services, SdkRunValues.GOOGLE_READS, HostGoogleReads.class, reads, new HostGoogleReads(
                            reads.list().stream().filter(row -> !row.instance().equals(key.reference())).toList()));
        });
    }

    /** Each instance's last-read Google accounts ({@link GoogleReads}); none when unread. */
    public static HostGoogleReads googleReads(StudioServices services) {
        return read(services, SdkRunValues.GOOGLE_READS, HostGoogleReads.class, HostGoogleReads.none());
    }

    /**
     * Notes the Google accounts each instance of {@code read} listed, by its name ({@link GoogleReads}); one step ↶
     * stops at, as it follows what Android said. Nothing is written when every row says so already.
     */
    public static Optional<String> notedGoogle(StudioServices services, Map<String, Set<String>> read, Instant at) {
        if (services == null || read.isEmpty()) return Optional.empty();
        return step(services, GOOGLE_READ, () -> {
            HostGoogleReads before = read(services, SdkRunValues.GOOGLE_READS, HostGoogleReads.class, null);
            HostGoogleReads next = before == null ? HostGoogleReads.none() : before;
            for (Map.Entry<String, Set<String>> one : read.entrySet()) {
                next = GoogleReads.noted(next, one.getKey(), one.getValue(), at);
            }
            return write(services, SdkRunValues.GOOGLE_READS, HostGoogleReads.class, before, next);
        });
    }

    /** The instances' settings rows as written, with those this build does not understand ({@link HostIds}). */
    static HostSettings instanceRows(StudioServices services) {
        return read(services, SdkHostValues.INSTANCE_SETTINGS, HostSettings.class, HostSettings.none());
    }

    /**
     * Sets {@code row} in the instances' settings, replacing the row of its instance and field: a step ↶ stops at, as
     * it follows the emulator (an ID file written on the instance).
     */
    static Optional<String> instanceRow(StudioServices services, HostSettings.Setting row) {
        return step(services, IDENTIFIED, () -> {
            HostSettings before = instanceRows(services);
            List<HostSettings.Setting> next = new ArrayList<>(before.list().stream()
                    .filter(one -> !(one.of().equals(row.of()) && one.field().equals(row.field()))).toList());
            next.add(row);
            return write(services, SdkHostValues.INSTANCE_SETTINGS, HostSettings.class, before,
                    new HostSettings(next));
        });
    }

    /** The worlds of this PC's launch targets; none kept when they cannot be read. */
    public static HostWorlds worlds(StudioServices services) {
        return read(services, SdkHostValues.WORLDS, HostWorlds.class, HostWorlds.none());
    }

    /**
     * Changes the worlds by {@code edit}, read and written under one lock; one step of this PC's undo named
     * {@code label}.
     *
     * @return why the host refused, or empty
     */
    public static Optional<String> changeWorlds(StudioServices services, String label,
                                                UnaryOperator<HostWorlds> edit) {
        return step(services, label, () -> {
            HostWorlds before = worlds(services);
            return write(services, SdkHostValues.WORLDS, HostWorlds.class, before, edit.apply(before));
        });
    }

    /**
     * This PC's settings for every reference device, the defaults when none are kept; empty when they cannot be read,
     * which a boot must not take for the defaults (it would rebuild a device built with other ones).
     */
    public static Optional<PcSettings> referencePc(StudioServices services) {
        if (services == null) return Optional.empty();
        try {
            return Optional.of(services.hostValues().open(SdkRunValues.REFERENCE_PC)
                    .flatMap(ctx -> ctx.value(HostReferencePc.class)).orElseGet(HostReferencePc::none).settings());
        } catch (RuntimeException unreadable) {
            return Optional.empty();
        }
    }

    /**
     * Keeps {@code settings} as this PC's for every reference device, once they fit this PC ({@link Limits#host}); one
     * step of this PC's undo named {@code label}. A memory or cores change rebuilds each built device at its next boot
     * that finds no copy running.
     *
     * @return why they do not fit or the host refused, or empty
     */
    public static Optional<String> changeReferencePc(StudioServices services, String label, PcSettings settings) {
        Optional<String> unfit = settings.refusal(Limits.host());
        if (unfit.isPresent()) return unfit;
        return step(services, label, () -> write(services, SdkRunValues.REFERENCE_PC, HostReferencePc.class,
                read(services, SdkRunValues.REFERENCE_PC, HostReferencePc.class, HostReferencePc.none()),
                HostReferencePc.of(settings)));
    }

    /** The instances renamed on this PC, each row old key → new key ({@link InstanceRenames}). */
    public static HostLabels renames(StudioServices services) {
        return read(services, SdkHostValues.INSTANCE_RENAMES, HostLabels.class, HostLabels.none());
    }

    /** One change at a time in this process: each reads the values, changes them and writes them back. */
    private static final Object WRITES = new Object();

    private static final String RENAMED = "Rename an instance";
    private static final String FORGOTTEN = "Forget an instance";
    private static final String SEEN = "Note the instances ";
    private static final String IDENTIFIED = "Give an instance its BotMaker ID";
    private static final String GOOGLE_READ = "Note the Google accounts the instances hold";

    /**
     * Whether the step {@code label} names followed what happened to an emulator (an instance renamed or deleted, a bot
     * seen launching one): taking it back would put the values out of step with the emulator, so ↶ stops there.
     */
    public static boolean followsTheEmulator(String label) {
        return label != null && (label.equals(RENAMED) || label.equals(FORGOTTEN) || label.equals(IDENTIFIED)
                || label.equals(GOOGLE_READ) || label.startsWith(SEEN));
    }

    /**
     * {@code writes} under {@link #WRITES}, as one step of this PC's undo named {@code label}: one ↶ takes back what one
     * change did, however many values it wrote.
     */
    static Optional<String> step(StudioServices services, String label, Supplier<Optional<String>> writes) {
        synchronized (WRITES) {
            if (services == null) return writes.get();
            AtomicReference<Optional<String>> written = new AtomicReference<>(Optional.empty());
            services.hostHistory().batch(label, () -> written.set(writes.get()));
            return written.get();
        }
    }

    private static Rows rows(StudioServices services) {
        return new Rows(read(services, SdkHostValues.EMULATOR_SETTINGS, HostSettings.class, HostSettings.none()),
                read(services, SdkHostValues.EMULATOR_GAMES, HostGames.class, HostGames.none()),
                read(services, SdkHostValues.INSTANCE_SETTINGS, HostSettings.class, HostSettings.none()),
                read(services, SdkHostValues.INSTANCE_GAMES, HostGames.class, HostGames.none()),
                read(services, SdkHostValues.INSTANCE_TAGS, HostLabels.class, HostLabels.none()),
                read(services, SdkHostValues.INSTANCE_USED_BY, HostLabels.class, HostLabels.none()),
                read(services, SdkHostValues.ACCOUNTS, HostAccounts.class, HostAccounts.none()));
    }

    static <T> T read(StudioServices services, ManagedMethod<T> value, Class<T> type, T none) {
        try {
            return services == null ? none
                    : services.hostValues().open(value).flatMap(ctx -> ctx.value(type)).orElse(none);
        } catch (RuntimeException unreadable) {
            return none;
        }
    }

    /** Writes the values that changed, stopping at the first the host refuses. */
    private static Optional<String> write(StudioServices services, Rows before, Rows next) {
        if (services == null) return Optional.of("BotMaker keeps no values of this PC here.");
        Optional<String> refused = write(services, SdkHostValues.EMULATOR_SETTINGS, HostSettings.class,
                before.emulatorSettings(), next.emulatorSettings());
        if (refused.isEmpty()) {
            refused = write(services, SdkHostValues.EMULATOR_GAMES, HostGames.class, before.emulatorGames(),
                    next.emulatorGames());
        }
        if (refused.isEmpty()) {
            refused = write(services, SdkHostValues.INSTANCE_SETTINGS, HostSettings.class, before.instanceSettings(),
                    next.instanceSettings());
        }
        if (refused.isEmpty()) {
            refused = write(services, SdkHostValues.INSTANCE_GAMES, HostGames.class, before.instanceGames(),
                    next.instanceGames());
        }
        if (refused.isEmpty()) {
            refused = write(services, SdkHostValues.INSTANCE_TAGS, HostLabels.class, before.tags(), next.tags());
        }
        if (refused.isEmpty()) {
            refused = write(services, SdkHostValues.INSTANCE_USED_BY, HostLabels.class, before.usedBy(),
                    next.usedBy());
        }
        if (refused.isEmpty()) {
            refused = write(services, SdkHostValues.ACCOUNTS, HostAccounts.class, before.accounts(), next.accounts());
        }
        return refused;
    }

    /**
     * Writes one value that changed. A value that is there but does not read is left alone, never written over as if
     * it were empty; and the write is read back, since the host says a refusal of its own (a file that would not
     * compile, a lock, an older version) only in its log. A {@code before} of null is a value not written yet.
     */
    static <T> Optional<String> write(StudioServices services, ManagedMethod<T> value, Class<T> type,
                                              T before, T next) {
        if (next.equals(before)) return Optional.empty();
        String name = value.id().toLowerCase(Locale.ROOT).replace('_', ' ');
        try {
            Optional<ValueContext> ctx = services.hostValues().open(value);
            if (ctx.isEmpty()) {
                Optional<String> refused = services.hostValues().create(value);
                if (refused.isPresent()) return refused;
                ctx = services.hostValues().open(value);
                if (ctx.isEmpty()) return Optional.of("BotMaker could not open its values of this PC.");
            } else if (ctx.get().value(type).isEmpty()) {
                return Optional.of("This PC's " + name + " could not be read, so nothing was written over them. "
                        + "Look at the file in BotMaker's folder of this PC.");
            }
            Optional<String> refused = ctx.get().set(next);
            if (refused.isPresent()) return refused;
            boolean written = services.hostValues().open(value).flatMap(now -> now.value(type))
                    .map(next::equals).orElse(false);
            return written ? Optional.empty()
                    : Optional.of("This PC's " + name + " were not written; BotMaker's log says why.");
        } catch (RuntimeException failed) {
            return Optional.of("BotMaker could not write its values of this PC: " + failed.getMessage());
        }
    }

    // ---- rows to the model ----

    /** The layers the rows say, each account with the note its own row has (a row written before the book). */
    static EmulatorConfig config(Rows rows) {
        return config(rows, Map.of());
    }

    /**
     * The layers the rows say; a row this build does not understand says nothing. An account takes the book's note
     * from {@code notes}; one the book lacks, or holds with no note, keeps its row's, until the book takes it in.
     */
    static EmulatorConfig config(Rows rows, Map<AccountRecord.Key, String> notes) {
        Map<String, Layer> layers = new LinkedHashMap<>();
        for (HostSettings.Setting row : concat(rows.emulatorSettings().list(), rows.instanceSettings().list())) {
            ConfigValue value = value(row);
            if (value != null && owner(row.of()) != null) {
                layers.merge(row.of(), Layer.EMPTY.with(ConfigField.fromId(row.field()), value),
                        (layer, one) -> layer.with(ConfigField.fromId(row.field()), value));
            }
        }
        for (HostGames.Game row : concat(rows.emulatorGames().list(), rows.instanceGames().list())) {
            if (!understood(row)) continue;
            Layer layer = layers.getOrDefault(row.of(), Layer.EMPTY);
            layers.put(row.of(), row.removed() ? layer.removingGame(row.packageName())
                    : layer.withGame(new GameRecord(row.packageName(), row.label())));
        }
        for (HostAccounts.Account row : rows.accounts().list()) {
            if (!understood(row)) continue;
            Layer layer = layers.getOrDefault(row.of(), Layer.EMPTY);
            AccountRecord listed = new AccountRecord(AccountRecord.Kind.fromId(row.kind()), row.name(), row.note());
            String booked = notes.getOrDefault(listed.key(), "");
            AccountRecord account = booked.isEmpty() ? listed : new AccountRecord(listed.kind(), listed.name(), booked);
            layer = row.removed() ? layer.removingAccount(account.key()) : layer.withAccount(account);
            if (row.first() && !row.removed() && account.kind() == AccountRecord.Kind.GOOGLE) {
                layer = layer.withDefaultGoogle(account.name());
            }
            layers.put(row.of(), layer);
        }
        Map<String, List<String>> tags = new LinkedHashMap<>();
        for (HostLabels.Label row : rows.tags().list()) {
            if (understood(row)) tags.computeIfAbsent(row.instance(), key -> new ArrayList<>()).add(row.text());
        }
        tags.forEach((instance, words) -> layers.put(instance,
                layers.getOrDefault(instance, Layer.EMPTY).withTags(words)));

        Map<PlatformId, Layer> emulators = new EnumMap<>(PlatformId.class);
        Map<InstanceKey, Layer> instances = new LinkedHashMap<>();
        layers.forEach((of, layer) -> {
            if (owner(of) instanceof InstanceKey key) {
                instances.put(key, withoutEmulatorOnly(layer));
            } else if (owner(of) instanceof PlatformId platform) {
                emulators.put(platform, layer);
            }
        });
        return new EmulatorConfig(emulators, instances);
    }

    static Map<InstanceKey, List<String>> usedBy(HostLabels rows) {
        Map<InstanceKey, List<String>> out = new LinkedHashMap<>();
        for (HostLabels.Label row : rows.list()) {
            if (!understood(row)) continue;
            List<String> bots = out.computeIfAbsent(InstanceKey.parse(row.instance()), key -> new ArrayList<>());
            if (!bots.contains(row.text())) bots.add(row.text());
        }
        return out;
    }

    // ---- the model to rows ----

    /** {@code config} as rows, each account with its note, as no book holds one. */
    static Rows rows(EmulatorConfig config, Rows before) {
        return rows(config, before, Map.of());
    }

    /**
     * {@code config} as rows, then every row of {@code before} this build does not understand, kept. An account names
     * its book entry: its row carries a note only while the book, {@code notes}, does not hold that note yet.
     */
    static Rows rows(EmulatorConfig config, Rows before, Map<AccountRecord.Key, String> notes) {
        List<HostSettings.Setting> emulatorSettings = new ArrayList<>();
        List<HostGames.Game> emulatorGames = new ArrayList<>();
        List<HostSettings.Setting> instanceSettings = new ArrayList<>();
        List<HostGames.Game> instanceGames = new ArrayList<>();
        List<HostLabels.Label> tags = new ArrayList<>();
        List<HostAccounts.Account> accounts = new ArrayList<>();
        config.emulators().forEach((platform, layer) ->
                rows(platform.id(), layer, notes, emulatorSettings, emulatorGames, accounts));
        config.instances().forEach((key, layer) -> {
            rows(key.text(), layer, notes, instanceSettings, instanceGames, accounts);
            layer.tags().forEach(tag -> tags.add(new HostLabels.Label(key.text(), tag)));
        });
        before.emulatorSettings().list().stream().filter(row -> owner(row.of()) == null || value(row) == null)
                .forEach(emulatorSettings::add);
        before.instanceSettings().list().stream().filter(row -> owner(row.of()) == null || value(row) == null)
                .forEach(instanceSettings::add);
        before.emulatorGames().list().stream().filter(row -> !understood(row)).forEach(emulatorGames::add);
        before.instanceGames().list().stream().filter(row -> !understood(row)).forEach(instanceGames::add);
        before.tags().list().stream().filter(row -> !understood(row)).forEach(tags::add);
        before.accounts().list().stream().filter(row -> !understood(row)).forEach(accounts::add);
        return new Rows(new HostSettings(emulatorSettings), new HostGames(emulatorGames),
                new HostSettings(instanceSettings), new HostGames(instanceGames), new HostLabels(tags),
                before.usedBy(), new HostAccounts(accounts));
    }

    private static void rows(String of, Layer layer, Map<AccountRecord.Key, String> notes,
                             List<HostSettings.Setting> settings, List<HostGames.Game> games,
                             List<HostAccounts.Account> accounts) {
        layer.fields().forEach((field, value) ->
                settings.add(new HostSettings.Setting(of, field.id(), value.written())));
        layer.games().forEach(game -> games.add(new HostGames.Game(of, game.packageName(), game.label(), false)));
        layer.removedGames().forEach(packageName -> games.add(new HostGames.Game(of, packageName, "", true)));
        String first = layer.defaultGoogle();
        boolean firstWritten = first == null;
        for (AccountRecord account : layer.accounts()) {
            boolean isFirst = account.kind() == AccountRecord.Kind.GOOGLE && account.name().equalsIgnoreCase(first);
            firstWritten |= isFirst;
            // the account names a book entry, which holds its note; the row keeps one the book does not hold yet
            String note = account.note().equals(notes.getOrDefault(account.key(), "")) ? "" : account.note();
            accounts.add(new HostAccounts.Account(of, account.kind().id(), account.name(), note, false, isFirst));
        }
        // the first Google account is one the emulator's layer lists: it is listed here too, to carry the mark
        if (!firstWritten) {
            accounts.add(new HostAccounts.Account(of, AccountRecord.Kind.GOOGLE.id(), first, "", false, true));
        }
        layer.removedAccounts().forEach(key ->
                accounts.add(new HostAccounts.Account(of, key.kind().id(), key.name(), "", true, false)));
    }

    /**
     * {@code rows} with {@code bot} on {@code targets} and off the other instances of {@code known}; its rows on
     * instances not in {@code known}, and the other bots' rows, as they were.
     */
    static HostLabels seen(HostLabels rows, String bot, Collection<InstanceKey> targets,
                           Collection<InstanceKey> known) {
        List<HostLabels.Label> next = new ArrayList<>();
        Set<String> wanted = new LinkedHashSet<>();
        targets.forEach(key -> wanted.add(key.text()));
        Set<String> found = new LinkedHashSet<>();
        known.forEach(key -> found.add(key.text()));
        for (HostLabels.Label row : rows.list()) {
            if (!row.text().equals(bot) || wanted.remove(row.instance()) || !found.contains(row.instance())) {
                next.add(row);
            }
        }
        wanted.forEach(instance -> next.add(new HostLabels.Label(instance, bot)));
        return new HostLabels(next);
    }

    /** {@code rows} with every row of {@code from} now of {@code to}, and the rows {@code to} had gone. */
    static Rows renamed(Rows rows, InstanceKey from, InstanceKey to) {
        if (from.equals(to)) return rows;
        String old = from.text();
        String now = to.text();
        return new Rows(rows.emulatorSettings(), rows.emulatorGames(),
                new HostSettings(moved(rows.instanceSettings().list(), HostSettings.Setting::of, old, now,
                        row -> new HostSettings.Setting(now, row.field(), row.value()))),
                new HostGames(moved(rows.instanceGames().list(), HostGames.Game::of, old, now,
                        row -> new HostGames.Game(now, row.packageName(), row.label(), row.removed()))),
                new HostLabels(moved(rows.tags().list(), HostLabels.Label::instance, old, now,
                        row -> new HostLabels.Label(now, row.text()))),
                new HostLabels(moved(rows.usedBy().list(), HostLabels.Label::instance, old, now,
                        row -> new HostLabels.Label(now, row.text()))),
                new HostAccounts(moved(rows.accounts().list(), HostAccounts.Account::of, old, now,
                        row -> new HostAccounts.Account(now, row.kind(), row.name(), row.note(), row.removed(),
                                row.first()))));
    }

    /**
     * {@code book} with each account that plays at the instance {@code from} names playing at {@code to}'s name
     * instead: a place names an instance by its name, so a rename made in BotMaker takes the link with it. One renamed
     * or deleted elsewhere is never seen here: its accounts keep the old name, which the Accounts window shows broken.
     */
    static HostKnown movedPlaysAt(HostKnown book, InstanceKey from, InstanceKey to) {
        Place old = Place.android(from.reference());
        Place now = Place.android(to.reference());
        if (old.equals(now)) return book;
        return new HostKnown(book.list().stream()
                .map(entry -> PlaceKeys.parse(entry.playsAt()).filter(old::equals).isEmpty() ? entry
                        : new HostKnown.Entry(entry.kind(), entry.name(), entry.note(), entry.aliases(),
                                entry.verify(), entry.target(), entry.signsInWith(), now.toString(),
                                entry.neverDealt()))
                .toList());
    }

    /** {@code rows} with every row of {@code key} gone. */
    static Rows dropped(Rows rows, InstanceKey key) {
        String gone = key.text();
        return new Rows(rows.emulatorSettings(), rows.emulatorGames(),
                new HostSettings(without(rows.instanceSettings().list(), HostSettings.Setting::of, gone)),
                new HostGames(without(rows.instanceGames().list(), HostGames.Game::of, gone)),
                new HostLabels(without(rows.tags().list(), HostLabels.Label::instance, gone)),
                new HostLabels(without(rows.usedBy().list(), HostLabels.Label::instance, gone)),
                new HostAccounts(without(rows.accounts().list(), HostAccounts.Account::of, gone)));
    }

    private static <T> List<T> without(List<T> rows, Function<T, String> of, String gone) {
        return rows.stream().filter(row -> !of.apply(row).equals(gone)).toList();
    }

    private static <T> List<T> moved(List<T> rows, Function<T, String> of, String old, String now,
                                     UnaryOperator<T> renamed) {
        List<T> out = new ArrayList<>();
        for (T row : rows) {
            if (of.apply(row).equals(old)) {
                out.add(renamed.apply(row));
            } else if (!of.apply(row).equals(now)) {
                out.add(row);
            }
        }
        return out;
    }

    // ---- what this build understands ----

    /** The emulator ({@link PlatformId}) or instance ({@link InstanceKey}) a row is of, or null for neither. */
    private static Object owner(String of) {
        if (of.contains("/")) return InstanceKey.parse(of);
        PlatformId platform = PlatformId.fromId(of);
        return platform != PlatformId.UNKNOWN && platform.id().equals(of) ? platform : null;
    }

    private static ConfigValue value(HostSettings.Setting row) {
        ConfigField field = ConfigField.fromId(row.field());
        return field == ConfigField.UNKNOWN ? null : ConfigValue.read(field.kind(), row.value());
    }

    private static boolean understood(HostGames.Game row) {
        return owner(row.of()) != null && PackageName.of(row.packageName()).isPresent();
    }

    private static boolean understood(HostAccounts.Account row) {
        return owner(row.of()) != null && !row.name().isBlank()
                && AccountRecord.Kind.fromId(row.kind()) != AccountRecord.Kind.UNKNOWN;
    }

    private static boolean understood(HostLabels.Label row) {
        return InstanceKey.parse(row.instance()) != null && !row.text().isBlank();
    }

    private static Layer withoutEmulatorOnly(Layer layer) {
        Layer out = layer;
        for (ConfigField field : layer.fields().keySet()) {
            if (field.emulatorOnly()) out = out.without(field);
        }
        return out;
    }

    private static <T> List<T> concat(List<T> first, List<T> second) {
        List<T> out = new ArrayList<>(first);
        out.addAll(second);
        return out;
    }
}
