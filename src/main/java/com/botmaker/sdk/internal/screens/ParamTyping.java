// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.bot.calls.Ending;
import com.botmaker.java.grammar.chains.StandIns;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.signin.Typed;
import com.botmaker.sdk.internal.plan.SetupRun;
import com.botmaker.sdk.internal.signin.SignInClient;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A field typing a parameter (2026-11-17, spec {@code 2026-11-17-google-sign-in-map-design.md} §2): its value as this
 * run reads it, typed as any text, or the {@link Secret} it names, typed by BotMaker behind a {@link Door}, the run
 * handing it only the secret's name and where. A parameter holding nothing presses nothing.
 */
public final class ParamTyping {

    /** Why a field typing a parameter was not pressed: the run holds no value of it. */
    public static final String NO_VALUE = "no value dealt";

    /** The secrets this run typed: each is typed once per run; {@link #forgetTyped} at each run's start. */
    private static final Set<Secret> TYPED = ConcurrentHashMap.newKeySet();

    /** What types a secret: BotMaker taps {@code field} and types what {@code secret} names. Never the value. */
    @FunctionalInterface
    public interface Door {
        Typed type(Secret secret, Rect field);

        /** Whether a secret handed now could be typed at all: false when nothing would answer. */
        default boolean ready() {
            return true;
        }
    }

    private ParamTyping() {}

    /**
     * This run's door: {@link SignInClient#door()}, asked to type on the emulator instance the run reads. Refuses, at
     * once and saying why, a run no door serves or one reading no instance.
     */
    public static Door door() {
        return new Door() {
            @Override
            public Typed type(Secret secret, Rect field) {
                Optional<SignInClient> client = SignInClient.door();
                if (client.isEmpty()) {
                    return Typed.refused("nothing types this run's secrets: start it from BotMaker, which keeps \""
                            + SignInClient.shown(secret) + "\"");
                }
                Optional<String> instance = SignInClient.instance();
                if (instance.isEmpty()) {
                    return Typed.refused("\"" + SignInClient.shown(secret) + "\" is typed only into an emulator instance, and this "
                            + "run reads none");
                }
                return client.get().type(secret, field, instance.get());
            }

            @Override
            public boolean ready() {
                return SignInClient.instance().isPresent() && SignInClient.door().isPresent();
            }
        };
    }

    /**
     * Whether {@code button}, a field typing a parameter, could be typed now: a value dealt, and a secret's door
     * ready. A way through a field that could not is left untried.
     */
    public static boolean typeable(Button button) {
        return dealt(button).isPresent() && (!button.isSecret() || door().ready());
    }

    /** Whether {@code button} types a parameter, its value or the secret it names. */
    public static boolean typesParameter(Button button) {
        return button.typedParameter() != null;
    }

    /**
     * The parameter {@code button} types, as it is written ({@code GoogleAccount::password}), when only a run of the bot
     * could type it: the map was read by the plugin, which holds a parameter by its name and is dealt no value (spec
     * {@code 2026-12-06-tool-walks-and-rests-design.md}, the walk entry). Empty in a run, and for a field typing none.
     */
    public static Optional<String> onlyARunTypes(Button button) {
        return StandIns.source(button.typedParameter());
    }

    /**
     * The value {@code button}'s parameter holds as this run reads it; empty when it is none, its text blank (a login
     * not dealt), or it cannot be read.
     */
    public static Optional<Object> dealt(Button button) {
        if (onlyARunTypes(button).isPresent()) return Optional.empty();
        try {
            return read(button);
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    /**
     * Why {@code button}, a field typing a parameter, cannot be pressed now: {@link #NO_VALUE}, or the words a part
     * no parameter of the bot holds is refused with; empty when it can.
     */
    public static Optional<String> unready(Button button) {
        Optional<String> named = onlyARunTypes(button);
        if (named.isPresent()) return Optional.of(named.get() + " is dealt only to a run of the bot");
        try {
            return read(button).isPresent() ? Optional.empty() : Optional.of(NO_VALUE);
        } catch (RuntimeException unread) {
            return Optional.of(unread.getMessage() == null ? NO_VALUE : unread.getMessage());
        }
    }

    private static Optional<Object> read(Button button) {
        @SuppressWarnings("unchecked")
        Params.Of<Object, Object> parameter = (Params.Of<Object, Object>) button.typedParameter();
        if (parameter == null) return Optional.empty();
        return Optional.ofNullable(Params.get(parameter)).filter(value -> !String.valueOf(value).isBlank());
    }

    /**
     * {@code button}, a field typing a parameter, pressed at {@code place}: clicked and its value typed, or its secret
     * handed to {@code door}, Enter pressed after when it submits. Refused, saying why, with no value dealt, a secret
     * field whose parameter is no {@link Secret}, or the door's refusal.
     */
    public static Typed press(Reach reach, Button button, Rect place, Door door) {
        // A typed parameter is a login or a secret the run was dealt: a setup walk is dealt none.
        SetupRun.refuseAccount();
        Optional<String> why = unready(button);
        if (why.isPresent()) return Typed.refused(why.get());
        Optional<Object> value = dealt(button);
        if (value.isEmpty()) return Typed.refused(NO_VALUE);
        if (!button.isSecret()) {
            // Its name typed in clear into a game's field would be a password typed wrong, seen by anyone near.
            if (value.get() instanceof Secret) return Typed.refused("its parameter is a secret: typesSecret types it");
            reach.press(reach.pointOn(place), button.gesture(), button.holdTime());
            reach.pause(Reach.FIELD_FOCUS_MS);
            reach.type(String.valueOf(value.get()), button.isClearing(), button.isSubmitting());
            return Typed.typed();
        }
        if (!(value.get() instanceof Secret secret)) return Typed.refused("its parameter holds no secret");
        if (TYPED.contains(secret)) {
            // A run that comes back to a secret's field went round its sign-in: typing it again signs in again, and
            // an account signed in again and again is locked out (2026-12-06, seven rounds on one account).
            throw Ending.fail("\"" + SignInClient.shown(secret) + "\" was typed once in this run already, and the run "
                    + "came back to its field: the sign-in goes round, so the run ends rather than sign in again.");
        }
        Typed typed = door.type(secret, place);
        // The door taps the field itself, through no press of the reach: the live view rings it here.
        if (typed.isTyped()) reach.toldPressed(place.center());
        if (typed.isTyped()) TYPED.add(secret);
        if (typed.isTyped() && button.isSubmitting()) reach.key(Key.ENTER);
        return typed;
    }

    /** Forgets the secrets typed so far: a run starts with none typed, a try in a warm JVM included. */
    public static void forgetTyped() {
        TYPED.clear();
    }
}
