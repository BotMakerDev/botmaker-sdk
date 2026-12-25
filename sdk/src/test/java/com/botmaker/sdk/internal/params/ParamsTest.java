// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Params;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.internal.params.fixture.params.bot.Progress;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A run's during-a-run parameters, held for the run (2026-11-04; written to no file since 2026-12-04). */
class ParamsTest {

    @BeforeEach
    void aNewRun() {
        ParamsMemory.startOver();
    }

    @Test
    void aSetValueIsReadBack() {
        Params.set(Progress::level, 5);

        assertEquals(5, Params.get(Progress::level));
    }

    @Test
    void aValueOfAnotherTypeIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Params.set(Progress::level, "System.exit(0)"));
        assertThrows(IllegalArgumentException.class, () -> Params.set(Progress::level, null));

        assertEquals(1, Params.get(Progress::level));
    }

    @Test
    void aValueNoPluginSpellsIsHeld() {
        Object value = new Object();

        Params.set(Progress::unspellable, value);

        assertEquals(value, Params.get(Progress::unspellable));
    }

    @Test
    void aParameterEditedOutsideARunCannotBeSet() {
        assertThrows(IllegalArgumentException.class, () -> Params.set(Progress::tries, 3));
    }

    @Test
    void aLambdaIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Params.get((Progress p) -> p.tries()));
    }

    @Test
    void anUnsetParameterReadsItsMethod() {
        assertEquals(10, Params.get(Progress::tries));
    }

    @Test
    void aConditionReadsTheValueEachTime() {
        var atLeastFive = Need.when(Progress::level).atLeast(5);
        var atMostFive = Need.when(Progress::level).atMost(5);
        var isRank = Need.when(Progress::rank).is(Progress.Rank.HIGH);
        var open = Need.when(Progress::open).isTrue();
        assertEquals(Answer.NO, atLeastFive.answer());
        assertEquals(Answer.YES, atMostFive.answer());
        assertEquals(Answer.NO, isRank.answer());
        assertEquals(Answer.NO, open.answer());

        Params.set(Progress::level, 6);
        Params.set(Progress::rank, Progress.Rank.HIGH);
        Params.set(Progress::open, true);

        assertEquals(Answer.YES, atLeastFive.answer());
        assertEquals(Answer.NO, atMostFive.answer());
        assertEquals(Answer.YES, isRank.answer());
        assertEquals(Answer.YES, open.answer());
    }

    @Test
    void aValueThatCannotBeComparedIsUnknown() {
        assertEquals(Answer.UNKNOWN, Need.when(Progress::unspellable).is("x").answer());
        assertEquals(Answer.UNKNOWN, Need.when(Progress::tries).isTrue().answer());
    }

    @Test
    void aValueSetMovesToTheBotLoadedAgain() throws Exception {
        Params.set(Progress::level, 5);
        Params.set(Progress::rank, Progress.Rank.HIGH);
        Params.set(Progress::unspellable, List.of(Optional.of(new Progress.Row("old"))));
        Params.set(Progress::rows, List.of(new Progress.Row("old")));
        Params.set(Progress::names, List.of("kept"));
        long at = ParamsMemory.keptAt(Progress.class.getDeclaredMethod("level")).orElseThrow();
        ClassLoader again = new ClassLoader(getClass().getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith(Progress.class.getName())) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    Class<?> loaded = findLoadedClass(name);
                    if (loaded != null) return loaded;
                    try (var in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        byte[] bytes = in.readAllBytes();
                        return defineClass(name, bytes, 0, bytes.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
            }
        };
        Class<?> reloaded = again.loadClass(Progress.class.getName());
        assertFalse(reloaded == Progress.class);

        ParamsMemory.newGeneration(again);

        assertEquals(at, ParamsMemory.keptAt(reloaded.getDeclaredMethod("level")).orElseThrow(), "the value's time moved");
        assertTrue(ParamsMemory.keptAt(Progress.class.getDeclaredMethod("level")).isEmpty(), "the old class holds none");
        Object rank = ParamsMemory.setValue(reloaded.getDeclaredMethod("rank")).orElseThrow();
        assertEquals("HIGH", ((Enum<?>) rank).name());
        assertSame(again, rank.getClass().getClassLoader(), "the bot's own enum, as the new classes load it");
        assertTrue(ParamsMemory.keptAt(reloaded.getDeclaredMethod("rows")).isEmpty(), "rows of the old classes");
        assertTrue(ParamsMemory.keptAt(reloaded.getDeclaredMethod("unspellable")).isEmpty(), "one deeper");
        assertEquals(List.of("kept"), ParamsMemory.setValue(reloaded.getDeclaredMethod("names")).orElseThrow());
    }
}
