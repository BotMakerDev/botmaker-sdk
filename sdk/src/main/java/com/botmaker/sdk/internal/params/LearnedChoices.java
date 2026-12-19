// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Choice;
import com.botmaker.bot.params.Choices;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.internal.trace.Say;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The running bot's {@link Choices}: for each list parameter a choice ranks, the fact its entries come from
 * (2026-12-18, the learned list). A run that reads entries off the app for such a parameter adds the new ones to the
 * fact, in the order first seen, so the Parameters window offers them next time.
 */
public final class LearnedChoices {

    private static volatile Map<Method, Method> factOf = Map.of();

    private LearnedChoices() {}

    /** Learns the choices among {@code classes}, the bot's {@code params} package: each {@code @Choices} class's. */
    public static void use(List<Class<?>> classes) {
        Map<Method, Method> found = new HashMap<>();
        for (Class<?> each : classes) {
            try {
                if (each.isAnnotationPresent(Choices.class)) found.putAll(choicesOf(each));
            } catch (RuntimeException | LinkageError unreadable) {
                Say.warn(each.getSimpleName() + "'s choices cannot be read: " + unreadable);
            }
        }
        factOf = Map.copyOf(found);
    }

    /** The fact a choice names for {@code parameter}; empty when none does. */
    public static Optional<Method> factFor(Method parameter) {
        return Optional.ofNullable(factOf.get(parameter));
    }

    /**
     * Adds to the fact a choice names for {@code parameter} each of {@code seen} it lacks, after the entries it holds.
     * Nothing when no choice names the parameter, or when every entry is already there.
     */
    public static void learn(Method parameter, List<String> seen) {
        Method fact = factOf.get(parameter);
        if (fact == null || seen.isEmpty()) return;
        Set<Object> entries = new LinkedHashSet<>();
        Object now;
        try {
            now = ParamsMemory.setValue(fact).orElseGet(() -> body(fact));
        } catch (RuntimeException unread) {
            Say.warn(named(fact) + " cannot be read, so the rows seen are not added to it: " + unread.getMessage());
            return;
        }
        if (now instanceof List<?> held) entries.addAll(held);
        int before = entries.size();
        entries.addAll(seen);
        if (entries.size() == before) return;
        try {
            ParamsMemory.setParameter(fact, List.copyOf(entries));
        } catch (RuntimeException refused) {
            // Learning is a convenience: a refusal or the host's failing keep never ends the run.
            Say.warn(named(fact) + " does not keep the rows seen: " + refused.getMessage());
        }
    }

    /** Each choice of {@code group} that ranks a parameter, by that parameter. */
    private static Map<Method, Method> choicesOf(Class<?> group) {
        Object made = made(group);
        Map<Method, Method> found = new HashMap<>();
        for (Method method : group.getDeclaredMethods()) {
            if (Modifier.isStatic(method.getModifiers()) || method.getParameterCount() != 0
                    || !Choice.class.equals(method.getReturnType()) || method.isSynthetic()) {
                continue;
            }
            try {
                method.setAccessible(true);
                Choice<?> choice = (Choice<?>) method.invoke(made);
                if (choice == null || choice.parameter().isEmpty()) {
                    Say.warn(group.getSimpleName() + "." + method.getName() + " ranks no parameter: it is left out.");
                    continue;
                }
                found.put(choice.parameter().get(), choice.fact());
            } catch (IllegalAccessException | InvocationTargetException refused) {
                Throwable why = refused instanceof InvocationTargetException thrown ? thrown.getCause() : refused;
                Say.warn(group.getSimpleName() + "." + method.getName() + " is no choice: " + why.getMessage());
            }
        }
        return found;
    }

    /** What {@code fact}'s own body answers: the value the run's values compiled into it. */
    private static Object body(Method fact) {
        try {
            fact.setAccessible(true);
            return fact.invoke(made(fact.getDeclaringClass()));
        } catch (IllegalAccessException | InvocationTargetException unread) {
            throw new IllegalStateException(unread.getMessage(), unread);
        }
    }

    private static Object made(Class<?> group) {
        try {
            Constructor<?> constructor = group.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException unmade) {
            throw new IllegalStateException(group.getSimpleName() + " cannot be made: " + unmade.getMessage(), unmade);
        }
    }

    private static String named(Method method) {
        return method.getDeclaringClass().getSimpleName() + "::" + method.getName();
    }
}
