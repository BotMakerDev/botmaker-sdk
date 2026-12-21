// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.bot.params.Param;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.values.SdkValue;
import com.botmaker.sdk.internal.values.SettingParams;
import com.botmaker.sdk.internal.config.ParamGroups;
import com.botmaker.sdk.internal.host.BotMarks;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Reads the bot's {@code @SdkValue} marks for the library's run (plan {@code 2026-12-19-sdk-split.md}, phase 3): each
 * class {@code Bot.run} is handed — {@code Sdk.class}, the bot's data — and the parameter groups beside it, which
 * {@code main} never names (2026-11-04, the user's call). The marks are the plugin's, so the library reads the
 * {@link BotMarks} this makes, through {@code RunHost.marks}.
 *
 * <p>A plugin's groups mirror its holder's place: the holder {@code com.mybot.plugins.g.a.Sdk} has its parameters in
 * the package {@code com.mybot.params.g.a}, each class there marked {@code @Param} one group whose methods are this
 * computer's values ({@code Running}, {@code Game}; 2026-11-05, a plugin declares several). The groups are listed in
 * the holder's own class loader, by name, and made with their no-argument constructors; a bot without one has no
 * parameters, and each reads as nothing.
 */
public final class MarkedValues {

    /** The package segment a bot's plugin files sit under. */
    private static final String PLUGINS = ".plugins.";

    /** The package segment a bot's parameters sit under. */
    private static final String PARAMS = ".params.";

    private MarkedValues() {}

    /** What the marked values in {@code values} and the groups beside them say, each group made once. */
    public static BotMarks read(Class<?>... values) {
        if (values == null) return BotMarks.NONE;
        List<Object> groups = groups(values);
        BotSettings settings = SettingParams.from(field -> Optional.ofNullable(marked(field.id(), groups, values)));
        return new BotMarks(marked(SdkValue.Id.CAPTURE, groups, values), marked(SdkValue.Id.PLACE, groups, values),
                marked(SdkValue.Id.LAUNCH_TARGETS, groups, values), marked(SdkValue.Id.LAUNCH_TARGET, groups, values),
                marked(SdkValue.Id.VM, groups, values), marked(SdkValue.Id.GAME_ZONE, groups, values),
                marked(SdkValue.Id.PLAN, groups, values), marked(SdkValue.Id.SETUP_PLAN, groups, values),
                marked(SdkValue.Id.GUARD_WORDS, groups, values), groups, settings);
    }

    /**
     * The value marked {@code id}: a {@code public static} method of no argument in one of {@code values}, else a
     * method of the group beside one of them; null when none marks it or it cannot be called.
     */
    public static Object marked(SdkValue.Id id, Class<?>... values) {
        return values == null ? null : marked(id, groups(values), values);
    }

    /** As {@link #marked(SdkValue.Id, Class[])}, among {@code groups} already made: several ids read on one set. */
    public static Object marked(SdkValue.Id id, List<Object> groups, Class<?>... values) {
        if (values == null) return null;
        for (Class<?> type : values) {
            if (type == null) continue;
            Optional<Object> found = staticMarked(type, id);
            if (found.isPresent()) return found.get();
        }
        for (Object group : groups) {
            Optional<Object> found = instanceMarked(group, id);
            if (found.isPresent()) return found.get();
        }
        return null;
    }

    /**
     * The parameter groups beside {@code values}, made once each, in their order and each holder's by name; none that
     * cannot be made.
     */
    public static List<Object> groups(Class<?>... values) {
        List<Object> out = new ArrayList<>();
        if (values == null) return out;
        Set<Class<?>> seen = new LinkedHashSet<>();
        for (Class<?> type : values) {
            if (type != null) seen.addAll(GROUPS.get(type));
        }
        for (Class<?> group : seen) {
            try {
                Constructor<?> made = group.getDeclaredConstructor();
                made.setAccessible(true);
                out.add(made.newInstance());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unmade) {
                // a group that cannot be made has no values to give
            }
        }
        return out;
    }

    /** Each holder's groups, found once: a class's package does not change while it is loaded. */
    private static final ClassValue<List<Class<?>>> GROUPS = new ClassValue<>() {
        @Override
        protected List<Class<?>> computeValue(Class<?> holder) {
            return find(holder);
        }
    };

    /**
     * The {@code @Param} classes of {@code holder}'s plugin — the package {@link #paramsPackage} names — by name: the
     * package's classes, and, should its loader list no folder, the SDK's own groups by their {@link SdkValue.Holder}
     * names, which load by name from any loader. None outside {@code plugins}.
     */
    private static List<Class<?>> find(Class<?> holder) {
        String pkg = paramsPackage(holder.getName());
        if (pkg == null) return List.of();
        ClassLoader loader = holder.getClassLoader();
        Set<Class<?>> found = new TreeSet<>(Comparator.comparing(Class::getName));
        found.addAll(ParamGroups.classesIn(loader, pkg.replace('.', '/'), false));
        for (SdkValue.Holder each : SdkValue.Holder.values()) {
            try {
                found.add(Class.forName(pkg + "." + className(each), false, loader));
            } catch (ClassNotFoundException | LinkageError absent) {
                // not a group this bot has
            }
        }
        return found.stream().filter(group -> group.isAnnotationPresent(Param.class)).toList();
    }

    /** A holder constant's class name, {@code SCREEN_MAP} as {@code ScreenMap}. */
    private static String className(SdkValue.Holder holder) {
        StringBuilder out = new StringBuilder();
        for (String part : holder.name().split("_")) {
            out.append(part.charAt(0)).append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    /** The package of {@code holder}'s groups: {@code a.plugins.b.Sdk} as {@code a.params.b}; null outside plugins. */
    public static String paramsPackage(String holder) {
        int at = holder.lastIndexOf(PLUGINS);
        int dot = holder.lastIndexOf('.');
        return at < 0 || dot < at + PLUGINS.length() ? null
                : holder.substring(0, at) + PARAMS + holder.substring(at + PLUGINS.length(), dot);
    }

    private static Optional<Object> staticMarked(Class<?> type, SdkValue.Id id) {
        for (Method method : methods(type)) {
            if (!Modifier.isStatic(method.getModifiers()) || !marks(method, id)) continue;
            return call(method, null);
        }
        return Optional.empty();
    }

    private static Optional<Object> instanceMarked(Object group, SdkValue.Id id) {
        for (Method method : methods(group.getClass())) {
            if (Modifier.isStatic(method.getModifiers()) || !marks(method, id)) continue;
            return call(method, group);
        }
        return Optional.empty();
    }

    private static boolean marks(Method method, SdkValue.Id id) {
        SdkValue mark = method.getAnnotation(SdkValue.class);
        // Public only, as Studio's editor counts a value: a private helper carrying the mark is no value.
        return mark != null && mark.value() == id && Modifier.isPublic(method.getModifiers())
                && method.getParameterCount() == 0 && method.getReturnType() != void.class;
    }

    private static Method[] methods(Class<?> type) {
        try {
            return type.getDeclaredMethods();
        } catch (RuntimeException | LinkageError unreadable) {
            return new Method[0];
        }
    }

    /** What {@code method} returns on {@code target}, empty when it throws: a value that cannot be read is none. */
    private static Optional<Object> call(Method method, Object target) {
        try {
            method.setAccessible(true);
            return Optional.ofNullable(method.invoke(target));
        } catch (InvocationTargetException threw) {
            // The bot's own body threw, ZoneId.of("Asia/Tokio"): said, so a typo does not silently become no value.
            System.err.println("The parameter " + method.getName() + " of " + method.getDeclaringClass().getSimpleName()
                    + " cannot be read, so it is taken as none: " + threw.getCause());
            return Optional.empty();
        } catch (ReflectiveOperationException | RuntimeException unreadable) {
            return Optional.empty();
        }
    }
}
