// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.config;

import java.io.File;
import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.stream.Stream;

/**
 * Where a run finds the classes beside the ones {@code Bot.run} is handed — {@code Sdk.class}, the bot's data: the
 * bot's {@code params} package and each holder's own package, listed by name in the holder's own class loader. What
 * their marks say is the plugin's to read ({@code MarkedValues}, phase 3 of the SDK split).
 */
public final class ParamGroups {

    /** The package segment a bot's plugin files sit under. */
    private static final String PLUGINS = ".plugins.";

    /** The package segment a bot's parameters sit under. */
    private static final String PARAMS = ".params.";

    private ParamGroups() {}

    /**
     * Every top-level class of the bot's {@code params} package, at any depth: the bot found from the first of
     * {@code holders} under its {@code plugins} package, in that holder's class loader. A class that cannot be loaded
     * is left out; loading initialises none.
     */
    public static List<Class<?>> allBeside(Class<?>... holders) {
        for (Class<?> holder : holders == null ? new Class<?>[0] : holders) {
            int at = holder == null ? -1 : holder.getName().lastIndexOf(PLUGINS);
            if (at < 0) continue;
            String root = (holder.getName().substring(0, at) + PARAMS.substring(0, PARAMS.length() - 1)).replace('.', '/');
            return classesIn(holder.getClassLoader(), root, true);
        }
        return List.of();
    }

    /**
     * The top-level classes of each of {@code holders}' own packages, in its class loader: where a plugin's values sit
     * beside the classes the bot keeps with them ({@code Goals} beside {@code Sdk}). Loading initialises none.
     */
    public static List<Class<?>> besideHolders(Class<?>... holders) {
        Set<Class<?>> out = new LinkedHashSet<>();
        for (Class<?> holder : holders == null ? new Class<?>[0] : holders) {
            if (holder == null) continue;
            out.addAll(classesIn(holder.getClassLoader(), holder.getPackageName().replace('.', '/'), false));
        }
        return List.copyOf(out);
    }

    /**
     * The top-level classes of the package at resource path {@code root} in {@code loader}, by name, and of its
     * sub-packages when {@code deep}; none that cannot be loaded, and loading initialises none.
     */
    public static List<Class<?>> classesIn(ClassLoader loader, String root, boolean deep) {
        Set<String> names = new TreeSet<>();
        try {
            for (URL folder : Collections.list(loader.getResources(root))) {
                names.addAll(classesUnder(folder, root, deep));
            }
        } catch (IOException | RuntimeException unlisted) {
            return List.of();
        }
        List<Class<?>> out = new ArrayList<>();
        for (String name : names) {
            try {
                out.add(Class.forName(name, false, loader));
            } catch (ClassNotFoundException | LinkageError unloadable) {
                // not a class this run can read a value from
            }
        }
        return out;
    }

    /** The binary names of the top-level classes under {@code root}, a resource path found at {@code folder}. */
    private static List<String> classesUnder(URL folder, String root, boolean deep) throws IOException {
        if (folder.openConnection() instanceof JarURLConnection jar) {
            try (Stream<JarEntry> entries = jar.getJarFile().stream()) {
                return entries.map(JarEntry::getName).filter(name -> name.startsWith(root + "/"))
                        .filter(name -> deep || name.indexOf('/', root.length() + 1) < 0)
                        .filter(ParamGroups::isTopLevelClass).map(ParamGroups::binaryName).toList();
            }
        }
        if (!"file".equals(folder.getProtocol())) return List.of();
        Path base;
        try {
            base = Path.of(folder.toURI());
        } catch (URISyntaxException unreadable) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(base, deep ? Integer.MAX_VALUE : 1)) {
            return files.filter(Files::isRegularFile)
                    .map(file -> root + "/" + base.relativize(file).toString().replace(File.separatorChar, '/'))
                    .filter(ParamGroups::isTopLevelClass).map(ParamGroups::binaryName).toList();
        }
    }

    private static boolean isTopLevelClass(String path) {
        return path.endsWith(".class") && !path.substring(path.lastIndexOf('/') + 1).contains("$");
    }

    private static String binaryName(String path) {
        return path.substring(0, path.length() - ".class".length()).replace('/', '.');
    }
}
