// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.window;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.emulator.Platforms;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.config.AndroidState;
import com.botmaker.shared.emulator.config.ApplyHost;
import com.botmaker.shared.emulator.config.ConfigDiff;
import com.botmaker.shared.emulator.config.ConfigField;
import com.botmaker.shared.emulator.config.ConfigValue;
import com.botmaker.shared.emulator.config.EmulatorConfig;
import com.botmaker.shared.emulator.config.GameRecord;
import com.botmaker.shared.emulator.config.InstanceFacts;
import com.botmaker.shared.emulator.config.InstanceKey;
import com.botmaker.shared.emulator.config.Layer;
import com.botmaker.shared.emulator.config.SavedFilters;
import com.botmaker.shared.emulator.config.Sourced;
import com.botmaker.shared.emulator.config.Wanted;
import com.botmaker.shared.platform.Os;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the Emulators window shows, with no JavaFX: one read of this PC ({@link Snapshot}), its rows, and the sorting
 * and filtering every view does. The window draws these and holds nothing of its own.
 */
public final class EmulatorsModel {

    private EmulatorsModel() {}

    /** Where a read gets this PC's state; the window gives the live one, a test its own. */
    public interface Source {
        Platforms.DiscoveryReport discover();

        HostConfig.State configuration();

        boolean running(EmulatorInstance instance);

        /** What the instance has now; {@code last} is the previous read's, whose Android answer a stopped one keeps. */
        InstanceFacts facts(EmulatorInstance instance, InstanceFacts last);

        /** This PC, read for real. */
        static Source live(StudioServices services) {
            return new Source() {
                @Override
                public Platforms.DiscoveryReport discover() {
                    return Platforms.discoverDetailed();
                }

                @Override
                public HostConfig.State configuration() {
                    return HostConfig.load(services);
                }

                @Override
                public boolean running(EmulatorInstance instance) {
                    return ApplyHost.live().running(instance);
                }

                @Override
                public InstanceFacts facts(EmulatorInstance instance, InstanceFacts last) {
                    return ApplyHost.live().read(instance, last);
                }
            };
        }

        /**
         * This PC as the Emulators and Accounts windows show it: only the {@link #SHOWN} products, and phones. The
         * rest is still read, started and configured where a bot names it; the windows just don't list it.
         */
        static Source shown(StudioServices services) {
            Source live = live(services);
            return new Source() {
                @Override
                public Platforms.DiscoveryReport discover() {
                    Platforms.DiscoveryReport all = live.discover();
                    return new Platforms.DiscoveryReport(
                            all.instances().stream().filter(i -> listedHere(i.platformId())).toList(),
                            all.statuses().stream().filter(s -> listedHere(s.platformId())).toList());
                }

                @Override
                public HostConfig.State configuration() {
                    return live.configuration();
                }

                @Override
                public boolean running(EmulatorInstance instance) {
                    return live.running(instance);
                }

                @Override
                public InstanceFacts facts(EmulatorInstance instance, InstanceFacts last) {
                    return live.facts(instance, last);
                }
            };
        }
    }

    /** The products the windows list on this computer: {@link #shownOn} its OS. */
    public static final Set<PlatformId> SHOWN = shownOn(Os.current());

    /**
     * The products the windows list on {@code os} (2026-11-23, the user's call; LDPlayer alone everywhere since
     * 2026-11-14): on Windows LDPlayer, the one that numbers its instances' ports itself and whose console makes and
     * copies them; on Linux Waydroid, the one container of the machine; and on both Android Studio's emulator, whose
     * virtual devices are places too (2026-12-05, the user's call); elsewhere none yet. The code for the others stays.
     */
    static Set<PlatformId> shownOn(Os os) {
        return switch (os) {
            case WINDOWS -> Set.of(PlatformId.LDPLAYER, PlatformId.AVD);
            case LINUX -> Set.of(PlatformId.WAYDROID, PlatformId.AVD);
            case MAC, UNKNOWN -> Set.of();
        };
    }

    /**
     * Whether the windows list {@code platform} here: a {@link #SHOWN} product, or phones, which are an emulator and
     * an instance at once (2026-11-26, the user's call) on every OS. Making, cloning and starting go by {@link #SHOWN}
     * and {@link ManageModel}, which leave phones out.
     */
    static boolean listedHere(PlatformId platform) {
        return platform == PlatformId.PHYSICAL || SHOWN.contains(platform);
    }

    /** One product, installed or not; {@code PHYSICAL} is the Phones row, {@code running} its phones connected. */
    public record EmulatorRow(PlatformId platform, boolean installed, String status, int instances, int running,
                              Layer layer, int differing) {

        /** Whether this is the Phones row, which BotMaker neither configures nor starts. */
        public boolean phones() {
            return platform == PlatformId.PHYSICAL;
        }

        /** What its configuration holds, in a few words; the Phones row has none. */
        public String configured() {
            if (phones()) return "—";
            if (layer.isEmpty()) return "Nothing set";
            List<String> parts = new ArrayList<>();
            if (!layer.fields().isEmpty()) parts.add(count(layer.fields().size(), "setting"));
            if (!layer.accounts().isEmpty()) parts.add(count(layer.accounts().size(), "account"));
            if (!layer.games().isEmpty()) parts.add(count(layer.games().size(), "game"));
            return String.join(", ", parts);
        }
    }

    /**
     * One instance.
     *
     * @param facts what it has now, or null when it could not be read
     * @param diff  where it differs from {@code wanted}, or null with no facts
     */
    public record InstanceRow(EmulatorInstance instance, InstanceKey key, boolean running, Wanted wanted,
                              InstanceFacts facts, ConfigDiff diff, List<String> usedBy) {

        public InstanceRow {
            usedBy = List.copyOf(usedBy);
        }

        public List<String> tags() {
            return wanted.tags();
        }

        /** Whether this is a phone: it takes accounts and games, and nothing starts, stops or configures it. */
        public boolean phone() {
            return key.platform() == PlatformId.PHYSICAL;
        }

        /** A phone's connection as the Instances tab says it: "connected · USB", "connected · Wi-Fi", "not connected". */
        public String connection() {
            return InspectorModel.phoneState(this);
        }

        public boolean differs() {
            return diff != null && diff.differs();
        }

        /** Whether Apply has something to do on it. */
        public boolean applicable() {
            return diff != null && diff.applicable();
        }

        /** How many things Apply would change. */
        public int changes() {
            if (diff == null) return 0;
            return (int) diff.fields().stream().filter(f -> f.status() == ConfigDiff.Status.CHANGE).count()
                    + diff.accounts().size() + diff.missingGames().size();
        }

        /** The accounts it should hold, by name. */
        public List<String> accounts() {
            return wanted.accounts().stream().map(Sourced::value).map(AccountRecord::name).toList();
        }

        /** The games it should have, by label. */
        public List<String> games() {
            return wanted.games().stream().map(Sourced::value).map(GameRecord::label).toList();
        }

        /** Its row in words, for a screen reader and Studio's {@code ui} tool: name, emulator, state, accounts. */
        public String said() {
            List<String> names = accounts();
            return "Instance " + instance.name() + " (" + key.platform().displayName() + "): "
                    + (phone() ? connection()
                            : facts == null ? "not read" : running ? "running" : "stopped")
                    + " · " + (names.isEmpty() ? "no account" : count(names.size(), "account") + " "
                    + String.join(", ", names))
                    + " · " + Column.DIFFERS.text(this);
        }

        Optional<AndroidState> android() {
            return facts == null ? Optional.empty() : facts.android();
        }

        Optional<ConfigValue> now(ConfigField field) {
            return facts == null ? Optional.empty() : facts.field(field).map(InstanceFacts.Read::value);
        }
    }

    /** One read of this PC, and the configuration read with it. */
    public record Snapshot(List<EmulatorRow> emulators, List<InstanceRow> instances, EmulatorConfig config,
                           Instant readAt) {

        public static final Snapshot EMPTY = new Snapshot(List.of(), List.of(), EmulatorConfig.EMPTY, Instant.EPOCH);

        public Snapshot {
            emulators = List.copyOf(emulators);
            instances = List.copyOf(instances);
        }

        public int running() {
            return (int) instances.stream().filter(InstanceRow::running).count();
        }

        public Optional<InstanceRow> instance(InstanceKey key) {
            return instances.stream().filter(row -> row.key().equals(key)).findFirst();
        }

        /** Every tag any instance carries, sorted. */
        public List<String> tags() {
            Set<String> tags = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            instances.forEach(row -> tags.addAll(row.tags()));
            return List.copyOf(tags);
        }

        /** The instances of {@code platform} Apply would change. */
        public List<InstanceRow> applicable(PlatformId platform) {
            return instances.stream().filter(row -> row.key().platform() == platform && row.applicable()).toList();
        }
    }

    /**
     * The one instance {@code reference} names, read alone; several when two emulators have an instance of that name,
     * none when nothing has. Runs off the UI thread.
     */
    public static List<InstanceRow> named(Source source, String reference) {
        HostConfig.State state = source.configuration();
        return source.discover().instances().stream().filter(EmulatorsModel::listed)
                .filter(instance -> instance.reference().equals(reference))
                .map(instance -> row(source, state, instance, null)).toList();
    }

    /**
     * The instances a configuration applies to, phones included, read without asking any of them anything. Runs off
     * the UI thread.
     */
    public static List<EmulatorInstance> instances(Source source) {
        return source.discover().instances().stream().filter(EmulatorsModel::listed).toList();
    }

    /**
     * Every instance of a known product, a phone too: it holds accounts and games like any. What a phone can't do is
     * left out further on: its {@link Wanted} has no setting, {@link ManageModel} manages none, and this PC's
     * {@link ApplyHost} neither starts nor stops one.
     */
    private static boolean listed(EmulatorInstance instance) {
        return instance.platformId() != PlatformId.UNKNOWN;
    }

    private static InstanceRow row(Source source, HostConfig.State state, EmulatorInstance instance,
                                   InstanceFacts last) {
        InstanceKey key = InstanceKey.of(instance);
        Wanted wanted = state.config().wanted(key);
        boolean running = false;
        InstanceFacts facts = null;
        try {
            running = source.running(instance);
            // a phone not connected keeps the last read: asking a saved address that is off waits out its timeout
            facts = running || instance.platformId() != PlatformId.PHYSICAL ? source.facts(instance, last) : last;
        } catch (RuntimeException unread) {
            // the row says "not read"; one instance that fails to answer hides no other
        }
        return new InstanceRow(instance, key, running, wanted, facts,
                facts == null ? null : ConfigDiff.of(wanted, facts), state.usedBy(key));
    }

    /**
     * The Google accounts each instance of {@code read} listed, by its name ({@code GoogleReads}): only the instances
     * Android answered for this time, so a stopped one's kept answer is not read again as new.
     */
    public static Map<String, Set<String>> googleRead(Snapshot read) {
        Map<String, Set<String>> out = new LinkedHashMap<>();
        for (InstanceRow row : read.instances()) {
            if (!row.running()) continue;
            row.android().flatMap(AndroidState::googleAccounts)
                    .ifPresent(accounts -> out.put(row.instance().reference(), accounts));
        }
        return out;
    }

    /** Reads this PC; {@code last} gives each stopped instance its Android answer back. Runs off the UI thread. */
    public static Snapshot read(Source source, Snapshot last, Instant now) {
        Platforms.DiscoveryReport report = source.discover();
        HostConfig.State state = source.configuration();
        List<InstanceRow> instances = new ArrayList<>();
        for (EmulatorInstance instance : report.instances()) {
            if (!listed(instance)) continue;
            instances.add(row(source, state, instance,
                    last.instance(InstanceKey.of(instance)).map(InstanceRow::facts).orElse(null)));
        }
        List<EmulatorRow> emulators = new ArrayList<>();
        for (Platforms.PlatformStatus status : report.statuses()) {
            PlatformId platform = status.platformId();
            if (platform == PlatformId.UNKNOWN) continue;
            List<InstanceRow> own = instances.stream().filter(row -> row.key().platform() == platform).toList();
            emulators.add(new EmulatorRow(platform, status.installed(), status.statusLine(), own.size(),
                    (int) own.stream().filter(InstanceRow::running).count(), state.config().emulator(platform),
                    (int) own.stream().filter(InstanceRow::differs).count()));
        }
        return new Snapshot(emulators, instances, state.config(), now);
    }

    // ---- columns ----

    /** The Instances tab's columns: what each shows for a row, and how it sorts. */
    public enum Column {
        NAME("name", "Instance", true),
        EMULATOR("emulator", "Emulator", false),
        STATE("state", "State", true),
        ACCOUNTS("accounts", "Accounts", true),
        GAMES("games", "Games", true),
        DIFFERS("differs", "Configuration", true),
        TAGS("tags", "Tags", true),
        USED_BY("used_by", "Used by bots", false),
        ANDROID("android", "Android", false),
        SCREEN("screen", "Screen", false),
        MEMORY("memory", "Memory", false),
        ROOT("root", "Root", false),
        PORT("port", "ADB address", false),
        UNKNOWN("unknown", "Unknown", false);

        private final String id;
        private final String displayName;
        private final boolean shownAtFirst;

        Column(String id, String displayName, boolean shownAtFirst) {
            this.id = id;
            this.displayName = displayName;
            this.shownAtFirst = shownAtFirst;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        /** Whether the column shows before the user chose any. */
        public boolean shownAtFirst() {
            return shownAtFirst;
        }

        public static Column fromId(String id) {
            for (Column column : values()) {
                if (column.id.equals(id)) return column;
            }
            return UNKNOWN;
        }

        /** The columns a table offers. */
        public static List<Column> offered() {
            return List.of(values()).stream().filter(column -> column != UNKNOWN).toList();
        }

        /** What the cell says. */
        public String text(InstanceRow row) {
            return switch (this) {
                case NAME -> row.instance().name();
                case EMULATOR -> row.phone() ? "Phone" : row.key().platform().displayName();
                case STATE -> row.phone() ? InspectorModel.phoneState(row) : row.running() ? "Running" : "Stopped";
                case DIFFERS -> row.phone() && row.changes() == 0 ? "—"
                        : row.diff() == null ? "Not read"
                        : row.changes() > 0 ? count(row.changes(), "change") + " to apply"
                        : row.differs() ? "Differs, set by hand" : "As configured";
                case ACCOUNTS -> String.join(", ", row.accounts());
                case GAMES -> String.join(", ", row.games());
                case TAGS -> String.join(", ", row.tags());
                case USED_BY -> String.join(", ", row.usedBy());
                case ANDROID -> row.android().map(AndroidState::android).orElse("");
                case SCREEN -> row.now(ConfigField.SCREEN).map(ConfigValue::said).orElse("");
                case MEMORY -> row.now(ConfigField.MEMORY).map(ConfigValue::said).orElse("");
                case ROOT -> row.now(ConfigField.ROOT).map(ConfigValue::said).orElse("");
                case PORT -> row.instance().endpoint();
                case UNKNOWN -> "";
            };
        }

        /** The column's order, rising; rows that tie keep the emulator-then-name order. */
        public Comparator<InstanceRow> order() {
            Comparator<InstanceRow> own = switch (this) {
                case STATE -> Comparator.comparing(row -> !row.running());
                case DIFFERS -> Comparator.comparingInt(row -> -row.changes());
                case MEMORY -> Comparator.comparingInt(row -> row.now(ConfigField.MEMORY)
                        .map(value -> ((ConfigValue.Megabytes) value).value()).orElse(0));
                default -> Comparator.comparing(this::text, String.CASE_INSENSITIVE_ORDER);
            };
            return own.thenComparing(row -> row.key().platform().displayName(), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(row -> row.instance().name(), String.CASE_INSENSITIVE_ORDER);
        }
    }

    /** The rows in {@code column}'s order, or the other way round. */
    public static List<InstanceRow> sorted(List<InstanceRow> rows, Column column, boolean rising) {
        Comparator<InstanceRow> order = column.order();
        return rows.stream().sorted(rising ? order : order.reversed()).toList();
    }

    // ---- filters ----

    /** Which instances a filter keeps by their state. */
    public enum Running {
        ANY("any", "Any state"),
        RUNNING("running", "Running"),
        STOPPED("stopped", "Stopped");

        private final String id;
        private final String displayName;

        Running(String id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        public static Running fromId(String id) {
            for (Running running : values()) {
                if (running.id.equals(id)) return running;
            }
            return ANY;
        }
    }

    /**
     * The Instances tab's filter; every part narrows, and an empty part keeps everything.
     *
     * @param text     words found, case aside, in the instance's name, an account it should hold, a game it should
     *                 have (its label or package) or a tag: what the window's Find types
     * @param emulator the product, or null for any
     * @param account  words found in an account it should hold, only there: set by a saved filter or the Accounts
     *                 window's <i>N instances</i>, shown by the tab as a part the user removes
     * @param app      words found in a game it should have, its label or its package; as {@code account}
     * @param tag      a tag it carries, exactly, case aside
     * @param differs  only the instances that differ from their configuration
     */
    public record Filter(String text, PlatformId emulator, Running state, String account, String app, String tag,
                         boolean differs) {

        public static final Filter NONE = new Filter("", null, Running.ANY, "", "", "", false);

        public Filter {
            text = clean(text);
            emulator = emulator == PlatformId.UNKNOWN ? null : emulator;
            state = state == null ? Running.ANY : state;
            account = clean(account);
            app = clean(app);
            tag = clean(tag);
        }

        public boolean keeps(InstanceRow row) {
            if (!text.isEmpty() && !contains(row.instance().name(), text)
                    && row.accounts().stream().noneMatch(name -> contains(name, text))
                    && row.wanted().games().stream().map(Sourced::value)
                            .noneMatch(game -> contains(game.label(), text) || contains(game.packageName(), text))
                    && row.tags().stream().noneMatch(one -> contains(one, text))) return false;
            if (emulator != null && row.key().platform() != emulator) return false;
            if (state == Running.RUNNING && !row.running() || state == Running.STOPPED && row.running()) return false;
            if (!account.isEmpty() && row.accounts().stream().noneMatch(name -> contains(name, account))) return false;
            if (!app.isEmpty() && row.wanted().games().stream().map(Sourced::value)
                    .noneMatch(game -> contains(game.label(), app) || contains(game.packageName(), app))) return false;
            if (!tag.isEmpty() && row.tags().stream().noneMatch(tag::equalsIgnoreCase)) return false;
            return !differs || row.differs();
        }

        /** The filter as a saved filter keeps it: only the parts that narrow. */
        public Map<String, String> values() {
            Map<String, String> out = new LinkedHashMap<>();
            if (!text.isEmpty()) out.put("text", text);
            if (emulator != null) out.put("emulator", emulator.id());
            if (state != Running.ANY) out.put("state", state.id());
            if (!account.isEmpty()) out.put("account", account);
            if (!app.isEmpty()) out.put("app", app);
            if (!tag.isEmpty()) out.put("tag", tag);
            if (differs) out.put("differs", "true");
            return out;
        }

        /** The filter {@link #values()} wrote; a key or value this build does not know narrows nothing. */
        public static Filter of(Map<String, String> values) {
            return new Filter(values.get("text"), values.containsKey("emulator")
                    ? PlatformId.fromId(values.get("emulator")) : null, Running.fromId(values.get("state")),
                    values.get("account"), values.get("app"), values.get("tag"),
                    Boolean.parseBoolean(values.get("differs")));
        }

        public SavedFilters.SavedFilter saved(String name) {
            return new SavedFilters.SavedFilter(name, SavedFilters.Tab.INSTANCES, values());
        }

        private static String clean(String words) {
            return words == null ? "" : words.strip();
        }

        private static boolean contains(String in, String words) {
            return words.isEmpty() || in.toLowerCase(Locale.ROOT).contains(words.toLowerCase(Locale.ROOT));
        }
    }

    public static List<InstanceRow> filtered(List<InstanceRow> rows, Filter filter) {
        return rows.stream().filter(filter::keeps).toList();
    }

    // ---- groups ----

    /** One emulator's instances, as the Instances tab folds them under it. */
    public record Group(PlatformId platform, List<InstanceRow> rows) {

        public Group {
            rows = List.copyOf(rows);
        }

        public int running() {
            return (int) rows.stream().filter(InstanceRow::running).count();
        }

        /** Its heading in words, for a screen reader and Studio's {@code ui} tool. */
        public String said() {
            return platform.displayName() + " · " + count(rows.size(), "instance") + " · " + running() + " running";
        }
    }

    /** {@code rows} by emulator, the emulators by name and each one's instances by name. */
    public static List<Group> byEmulator(List<InstanceRow> rows) {
        Map<PlatformId, List<InstanceRow>> by = new LinkedHashMap<>();
        for (InstanceRow row : sorted(rows, Column.NAME, true)) {
            by.computeIfAbsent(row.key().platform(), platform -> new ArrayList<>()).add(row);
        }
        return by.entrySet().stream().map(one -> new Group(one.getKey(), one.getValue()))
                .sorted(Comparator.comparing(group -> group.platform().displayName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // ---- tags ----

    /** {@code typed} as tags: split at commas, blanks dropped, each once, case aside, in the order typed. */
    public static List<String> tags(String typed) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        for (String tag : (typed == null ? "" : typed).split(",")) {
            String one = tag.strip();
            if (!one.isEmpty() && seen.add(one.toLowerCase(Locale.ROOT))) out.add(one);
        }
        return out;
    }

    static String count(int n, String thing) {
        return n + " " + thing + (n == 1 ? "" : "s");
    }
}
