// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.Launcher;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.shared.emulator.reference.DeviceSetting;
import com.botmaker.shared.emulator.reference.DeviceSetting.Namespace;
import com.botmaker.shared.emulator.reference.ReferenceDevice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The emulator settings that change what the bot's app shows, besides its size and density ({@link EmulatorSize}),
 * as the recipe of the bot's reference device holds them (2026-12-06; the bot named each until then): the app's
 * language, the font scale, the theme, the display's turn, the animation scales and the clock. The reference's
 * snapshot already holds them, so setting them confirms it and catches drift. A run sets them at its start
 * and puts the user's back when the bot's process ends ({@link #showAt}); the look and act tools set them before they
 * read or press and put them back when the project closes ({@link #holdAt}, {@link #releaseAll}). What goes back is
 * read before the first change.
 */
public final class DeviceLook {

    private static final String SOURCE = "Screen";
    private static final Pattern NIGHT = Pattern.compile("Night mode:\\s*(\\w+)");
    private static final Pattern APP_LOCALES = Pattern.compile("are \\[([^]]*)]");
    /** A BCP 47 tag, or a comma list of them: all a locale may be, since it reaches the emulator's shell. */
    static final Pattern LOCALE_TAGS = Pattern.compile("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*(,[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*)*");
    /** An Android package name: all an app may be, for the same reason. */
    static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private static final String[] ANIMATION_SCALES =
            {"window_animation_scale", "transition_animation_scale", "animator_duration_scale"};
    /** The devices whose restore already waits for the bot's end. */
    private static final Set<String> HOOKED = ConcurrentHashMap.newKeySet();
    /** What the tools set, by emulator, and what goes back when the project closes. */
    private static final Map<String, Held> HELD = new ConcurrentHashMap<>();

    private static volatile List<String> apps = List.of();

    private DeviceLook() {}

    /**
     * What the reference's recipe holds: {@code locale} set on each of {@code apps}, the emulator apps the bot launches
     * ({@code ""} leaves their language as it is), the display turned {@code quarterTurns} from its own.
     */
    public record Look(String locale, double fontScale, boolean dark, int quarterTurns, double animations,
                       boolean clock24h, List<String> apps) {
        public Look {
            locale = locale == null ? "" : locale.trim();
            quarterTurns = Math.floorMod(quarterTurns, 4);
            apps = apps == null ? List.of() : List.copyOf(apps);
        }

        /**
         * The look {@code recipe} holds (2026-12-06): its language, and its settings of font scale, night mode
         * ({@code ui_night_mode} 2 is dark), turn, animation scale and clock; a setting it lacks keeps Android's own.
         */
        public static Look of(ReferenceDevice recipe, List<String> apps) {
            return new Look(recipe.locale(),
                    number(setting(recipe, Namespace.SYSTEM, "font_scale"), 1.0),
                    "2".equals(setting(recipe, Namespace.SECURE, "ui_night_mode")),
                    (int) number(setting(recipe, Namespace.SYSTEM, "user_rotation"), 0),
                    number(setting(recipe, Namespace.GLOBAL, "window_animation_scale"), 1.0),
                    "24".equals(setting(recipe, Namespace.SYSTEM, "time_12_24")),
                    apps);
        }

        private static String setting(ReferenceDevice recipe, Namespace namespace, String name) {
            DeviceSetting.Key key = new DeviceSetting.Key(namespace, name);
            return recipe.settings().stream().filter(setting -> setting.key().equals(key))
                    .map(DeviceSetting::value).findFirst().orElse("");
        }

        private static double number(String value, double otherwise) {
            try {
                return value.isEmpty() ? otherwise : Double.parseDouble(value);
            } catch (NumberFormatException notOne) {
                return otherwise;
            }
        }
    }

    private record Held(EmulatorSize.Display display, Look look, List<String> back) {}

    /** Takes the bot's launch targets, as the run hands them over: their emulator apps get the reference's language. */
    public static void useTargets(List<Launcher> targets) {
        apps = appsOf(targets == null ? List.of()
                : targets.stream().filter(Objects::nonNull).map(Launcher::spec).toList());
    }

    /** The look a run confirms: its reference's ({@link BotReference}); empty when the bot names none. */
    public static Optional<Look> current() {
        return BotReference.recipe().map(recipe -> Look.of(recipe, apps));
    }

    /** The emulator apps among launcher {@code specs}: {@code emu-app:<package>[@instance][#page]}. */
    public static List<String> appsOf(List<String> specs) {
        List<String> out = new ArrayList<>();
        if (specs == null) return out;
        for (String spec : specs) {
            if (spec == null || !spec.startsWith("emu-app:")) continue;
            String app = spec.substring("emu-app:".length()).split("[@#]", 2)[0].trim();
            if (!app.isEmpty() && !out.contains(app)) out.add(app);
        }
        return out;
    }

    /** Sets {@code source}'s emulator to {@code look} for a run, until the bot's process ends; false when none. */
    public static boolean showAt(CaptureSource source, Look look) {
        Emulator emulator = source instanceof Emulator e ? e
                : source instanceof EmulatorSource s ? s.connected() : null;
        if (emulator == null) return false;
        EmulatorSize.Display display = EmulatorSize.Display.of(emulator.device());
        try {
            List<String> back = show(display, look);
            if (HOOKED.add(display.endpoint())) {
                Runtime.getRuntime().addShutdownHook(new Thread(() -> restore(display, back), "emulator-look-reset"));
            }
            SdkRun.debug(SOURCE, "The emulator shows the bot's look for this run: " + said(look)
                    + "; it is reset when the bot ends.");
            return true;
        } catch (RuntimeException refused) {
            SdkRun.warn(SOURCE, "Could not set the emulator's look: " + refused.getMessage());
            return false;
        }
    }

    /**
     * Sets {@code source}'s emulator to {@code look} for the look and act tools, until {@link #releaseAll}, once per
     * emulator and look. False when it is no emulator or is down. Blocking: it may connect to the emulator.
     */
    public static boolean holdAt(CaptureSource source, Look look) {
        if (source == null) return false;
        CaptureSource base = source.base();
        String key = base instanceof EmulatorSource s ? s.instanceName() : null;
        Held held = key == null ? null : HELD.get(key);
        if (held != null && held.look().equals(look)) return true;
        Emulator emulator = base instanceof EmulatorSource s ? s.reachedIfUp() : base instanceof Emulator e ? e : null;
        if (emulator == null) return false;
        return hold(key == null ? emulator.device().endpoint() : key, EmulatorSize.Display.of(emulator.device()), look);
    }

    /** {@link #holdAt} on {@code display}: a second look keeps the first restore, the user's own. */
    static synchronized boolean hold(String key, EmulatorSize.Display display, Look look) {
        Held held = HELD.get(key);
        if (held != null && held.look().equals(look)) return true;
        try {
            List<String> back = show(display, look);
            HELD.put(key, new Held(display, look, held != null ? held.back() : back));
            return true;
        } catch (RuntimeException refused) {
            return false;
        }
    }

    /** Puts back every emulator look the tools set: the project closes. */
    public static synchronized void releaseAll() {
        HELD.values().forEach(held -> restore(held.display(), held.back()));
        HELD.clear();
    }

    /** Sets {@code display} to {@code look}, answering the commands that put back what it had, read first. */
    static List<String> show(EmulatorSize.Display display, Look look) {
        List<String> back = new ArrayList<>();
        List<String> set = new ArrayList<>();
        // Only a well-formed tag and package reach the shell: a bot's Java names them, and a bot may be anyone's.
        if (LOCALE_TAGS.matcher(look.locale()).matches()) {
            for (String app : look.apps()) {
                if (!PACKAGE.matcher(app).matches()) continue;
                Matcher had = APP_LOCALES.matcher(answer(display, "cmd locale get-app-locales " + app));
                String was = had.find() ? had.group(1).replace(" ", "") : "";
                back.add("cmd locale set-app-locales " + app + " --locales "
                        + (LOCALE_TAGS.matcher(was).matches() ? was : "''"));
                set.add("cmd locale set-app-locales " + app + " --locales " + look.locale());
            }
        }
        back.add(settingBack(display, "system", "font_scale"));
        set.add("settings put system font_scale " + number(look.fontScale()));
        Matcher night = NIGHT.matcher(answer(display, "cmd uimode night"));
        back.add("cmd uimode night " + (night.find() ? night.group(1) : "no"));
        set.add("cmd uimode night " + (look.dark() ? "yes" : "no"));
        back.add(settingBack(display, "system", "accelerometer_rotation"));
        back.add(settingBack(display, "system", "user_rotation"));
        set.add("settings put system accelerometer_rotation 0");
        set.add("settings put system user_rotation " + look.quarterTurns());
        for (String scale : ANIMATION_SCALES) {
            back.add(settingBack(display, "global", scale));
            set.add("settings put global " + scale + " " + number(look.animations()));
        }
        back.add(settingBack(display, "system", "time_12_24"));
        set.add("settings put system time_12_24 " + (look.clock24h() ? "24" : "12"));
        set.forEach(display::shell);
        return List.copyOf(back);
    }

    /** The command that puts a setting back as {@code settings get} says it is now: deleted when it was unset. */
    static String settingBack(EmulatorSize.Display display, String namespace, String key) {
        String was = answer(display, "settings get " + namespace + " " + key).trim();
        // Every setting held here is a number: anything else the device says is not written back to its shell.
        return !was.matches("-?[0-9]+(\\.[0-9]+)?") ? "settings delete " + namespace + " " + key
                : "settings put " + namespace + " " + key + " " + was;
    }

    private static String answer(EmulatorSize.Display display, String command) {
        String said = display.shell(command);
        return said == null ? "" : said;
    }

    private static void restore(EmulatorSize.Display display, List<String> back) {
        for (String command : back) {
            try {
                display.shell(command);
            } catch (RuntimeException gone) {
                // The emulator closed first: nothing is left to reset.
                return;
            }
        }
    }

    private static String number(double value) {
        return value == Math.rint(value) ? String.format(Locale.ROOT, "%.1f", value)
                : String.format(Locale.ROOT, "%s", value);
    }

    private static String said(Look look) {
        return (look.locale().isEmpty() ? "its language" : look.locale()) + ", font " + number(look.fontScale())
                + (look.dark() ? ", dark" : ", light")
                + (look.quarterTurns() == 0 ? ", upright" : ", turned " + look.quarterTurns() + " quarter(s)")
                + ", animations " + number(look.animations()) + (look.clock24h() ? ", 24 h" : ", 12 h");
    }
}
