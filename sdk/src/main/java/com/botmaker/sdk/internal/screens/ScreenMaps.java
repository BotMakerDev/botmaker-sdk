// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.emulator.LayerWatch;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.sdk.internal.vision.TemplateNames;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The bot's screen map at run time: each {@code static final} {@link Screen} of the {@code Screens} class beside a
 * holder ({@code Sdk.class}), read as {@code InstalledRun.nameFlows} reads {@code Flows}.
 */
public final class ScreenMaps {

    /** The class the screen constants live in, beside {@code Sdk}. */
    public static final String HOLDER = "Screens";
    /** The bot's class of groups, beside {@value #HOLDER}. */
    public static final String GROUPS = "Groups";

    /** The map the running bot holds, set at its start; empty before. */
    private static volatile ScreenGraph installed = ScreenGraph.of(Map.of());

    private ScreenMaps() {}

    /**
     * Learns the running bot's map: the {@code Screens} class beside the first of {@code holders} ({@code Sdk.class})
     * that has one. A bot with none walks an empty map.
     */
    public static void install(Class<?>... holders) {
        ScreenGraph found = ScreenGraph.of(Map.of());
        for (Class<?> holder : holders == null ? new Class<?>[0] : holders) {
            Optional<ScreenGraph> map = beside(holder);
            if (map.isPresent()) {
                found = map.get();
                break;
            }
        }
        installed = found;
        last = null;
        backSpent = false;
        lost();
        // The run's last lines: one per screen it came to, which only a local run's reports read.
        SdkRun.atEnd(ScreenMaps::sayTime);
    }

    /** How long the run spent on each screen, and how often it came to it, from {@link #seen}. */
    private static final ScreenTime TIME = new ScreenTime(System::currentTimeMillis);

    /** One INFO line per screen the run came to, with its {@code visits} and {@code millis}. */
    private static void sayTime() {
        SdkRun.Origin origin = new SdkRun.Origin("Screens", ScreenMaps.class.getName(), "sayTime");
        for (ScreenTime.Spent s : TIME.spent()) {
            SdkRun.info(origin, "On " + s.screen() + ": " + s.visits() + (s.visits() == 1 ? " visit, " : " visits, ")
                    + Math.round(s.millis() / 1000.0) + " s in all.", Map.of(ScreenValues.SCREEN, s.screen(),
                    ScreenValues.VISITS, Integer.toString(s.visits()), ScreenValues.MILLIS, Long.toString(s.millis())));
        }
    }

    /** Walks {@code map} from now on, as {@link #install} would learn it; {@code null} is the empty map. */
    public static void use(ScreenGraph map) {
        installed = map == null ? ScreenGraph.of(Map.of()) : map;
        last = null;
        backSpent = false;
        lost();
    }

    /**
     * The game is on no screen of the map now, as far as the run knows: later lines carry none and no screen's time
     * runs. The screen last seen is kept, as where a walk looks first.
     */
    public static void lost() {
        held = null;
        SdkRun.screen(null);
        TIME.off();
    }

    /** How the run's last walk ended ({@code Navigate.to}); null before any. */
    private static volatile ScreenWalk.Outcome lastWalk;

    /** Keeps how the run's last walk ended, {@code outcome}; null forgets it. */
    public static void walked(ScreenWalk.Outcome outcome) {
        lastWalk = outcome;
    }

    /** How the run's last walk ended; empty before any, or once forgotten. */
    public static Optional<ScreenWalk.Outcome> lastWalk() {
        return Optional.ofNullable(lastWalk);
    }

    /**
     * The page of the installed map the game was last seen on, under the overlay {@link #held} when there is one: a
     * walk
     * looks for its neighbours first.
     */
    private static volatile String last;

    public static String lastSeen() {
        return last;
    }

    /**
     * Whether Android's Back was pressed on a window the map lacks and no screen of the map was {@link #seen} since: a
     * second one can quit the game, so a recovery or a restart does not give it back.
     */
    private static volatile boolean backSpent;

    static boolean backSpent() {
        return backSpent;
    }

    static void spendBack() {
        backSpent = true;
    }

    /** The overlay the run is on; null while it is on a page. */
    private static volatile String held;

    /**
     * The overlay the run is on, one an input opens that it walked to or read there: left open by the popup guard and
     * by the next look. Empty on a page, or once the game is on no screen of the map.
     */
    public static Optional<String> held() {
        return Optional.ofNullable(held);
    }

    /** Where the run was last seen: the overlay it is on, else the page; null before any. */
    public static String at() {
        String over = held;
        return over == null ? last : over;
    }

    /**
     * Remembers {@code constant} as where the game was last seen: a page, or the overlay an input opens
     * ({@link #held}); one that opens {@link ScreenGraph#onlyByItself by itself} is never it. The run's later lines
     * carry it ({@link ScreenValues#SCREEN}), and its time is counted from now.
     */
    public static void seen(String constant) {
        ScreenGraph map = installed;
        if (constant == null) return;
        // A screen only a fresh install shows, an overlay's too: the game's setup layer no longer holds it set up.
        map.screen(constant).ifPresent(s -> LayerWatch.setupOnlyReached(s.setup()));
        Optional<MapScreen> screen = map.screen(constant);
        if (screen.isEmpty() || map.onlyByItself(constant)) return;
        backSpent = false;
        UnknownPages.on(constant);
        if (screen.get().isOverlay()) {
            held = constant;
        } else {
            last = constant;
            held = null;
        }
        String shown = map.shown(constant);
        SdkRun.screen(shown);
        TIME.on(shown);
        Consumer<String> listener = onSeen;
        if (listener != null) listener.accept(constant);
    }

    /** Told each screen {@link #seen}: the facts read on it ({@code RunFacts}). */
    private static volatile Consumer<String> onSeen;

    /** Tells {@code listener} each screen the game is seen on from now; {@code null} tells nobody. */
    public static void onSeen(Consumer<String> listener) {
        onSeen = listener;
    }

    /** The running bot's map, as {@link #install} learned it. */
    public static ScreenGraph installed() {
        return installed;
    }

    /**
     * The map in the {@code Screens} class beside {@code holder}; empty when the bot has none. A map whose constants
     * fail to build throws, so the bot's author sees why rather than a bot with no map.
     */
    public static Optional<ScreenGraph> beside(Class<?> holder) {
        if (holder == null) return Optional.empty();
        try {
            return Optional.of(read(Class.forName(holder.getPackageName() + "." + HOLDER, true,
                    holder.getClassLoader())));
        } catch (ClassNotFoundException none) {
            return Optional.empty();
        }
    }

    /**
     * {@code holder}'s {@code static final} {@link Screen} constants, in the order it declares them, each read once
     * every constant is set: a setup names any screen's inputs. The {@link Group} constants of the {@code Groups}
     * class beside it are read too, and any in {@code holder} itself, and each screen holds the parts of the groups
     * it has.
     */
    public static ScreenGraph read(Class<?> holder) {
        Map<String, Screen> screens = new LinkedHashMap<>();
        Map<String, Group> groups = new LinkedHashMap<>();
        constants(holder, screens, groups);
        try {
            Class<?> beside = Class.forName(holder.getPackageName() + "." + GROUPS, true, holder.getClassLoader());
            if (beside != holder) constants(beside, new LinkedHashMap<>(), groups);
        } catch (ClassNotFoundException none) {
            // A bot that shows no group has no Groups class.
        } catch (LinkageError broken) {
            // A Groups class that will not load leaves the screens read, as a screen constant that will not does.
        }
        return ScreenGraph.ofScreens(screens, groups).withClose(close(holder));
    }

    /** {@code holder}'s {@code static final} screen and group constants, each put in its map in declared order. */
    private static void constants(Class<?> holder, Map<String, Screen> screens, Map<String, Group> groups) {
        for (Field field : holder.getDeclaredFields()) {
            int modifiers = field.getModifiers();
            boolean screen = Screen.class.isAssignableFrom(field.getType());
            if (!screen && !Group.class.isAssignableFrom(field.getType()) || !Modifier.isStatic(modifiers)
                    || !Modifier.isFinal(modifiers)) {
                continue;
            }
            try {
                switch (field.get(null)) {
                    case Screen s -> screens.put(field.getName(), s);
                    case Group g -> groups.put(field.getName(), g);
                    case null, default -> {}
                }
            } catch (IllegalAccessException | LinkageError unreadable) {
                // Not the bot's to read here: the map lacks that screen or group, and a walk to it says so.
            }
        }
    }

    /**
     * The game's usual close button: the {@code Pictures} constant beside {@code holder} named for
     * {@value ScreenGraph#CLOSE}, as the assistant's walks click it. Null when the bot has none.
     */
    static Button close(Class<?> holder) {
        try {
            Class<?> pictures = Class.forName(holder.getPackageName() + "." + TemplateNames.CLASS_NAME, true,
                    holder.getClassLoader());
            Field field = pictures.getField(TemplateNames.constantFor(ScreenGraph.CLOSE));
            return Modifier.isStatic(field.getModifiers()) && field.get(null) instanceof ImageTemplate picture
                    ? Button.of(picture) : null;
        } catch (ReflectiveOperationException none) {
            return null;
        } catch (LinkageError broken) {
            // A Pictures class that fails to load fails elsewhere too; its first cause is said here.
            Debug.log("The bot's " + TemplateNames.CLASS_NAME + " did not load, so a run has no close button: "
                    + broken);
            return null;
        }
    }
}
