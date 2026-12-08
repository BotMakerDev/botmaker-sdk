// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.testing.TestContexts;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.GroupFixtures.Bar;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.plugin.SpelledValues;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link PartEdits}: the inspector's one writer, a screen's own input to its screen and a group's part to its group. */
class PartEditsTest {

    @Test
    void aGroupPartsVerdictIsWrittenToTheGroup() {
        Values values = bar(true);

        String said = PartEdits.set(services(values), "HOME", PartKey.of("NAV_BAR", "home"),
                in -> in.verdict(Verdict.FREE));

        assertTrue(said.startsWith("Noted"), said);
        assertEquals(1, values.recording("groups", "NAV_BAR.home").writes());
        assertEquals(Verdict.FREE, ((Input) values.recording("groups", "NAV_BAR.home").value()).verdict());
        assertEquals(0, values.recording("screen_map", "HOME.world").writes(), "the screen's own fields are left");
    }

    @Test
    void anOwnFieldIsWrittenToTheScreen() {
        Values values = bar(true);

        String said = PartEdits.set(services(values), "HOME", PartKey.own("world"), in -> in.verdict(Verdict.FREE));

        assertTrue(said.startsWith("Noted"), said);
        assertEquals(1, values.recording("screen_map", "HOME.world").writes());
        assertEquals(0, values.recording("groups", "NAV_BAR.home").writes(), "the group is left");
    }

    @Test
    void aGroupWrittenByHandIsRefused() {
        Values values = bar(false);

        String said = PartEdits.set(services(values), "HOME", PartKey.of("NAV_BAR", "home"),
                in -> in.verdict(Verdict.FREE));

        assertTrue(said.startsWith(ScreenEdits.NOT_WRITTEN), said);
        assertTrue(PartEdits.byHand(values, PartKey.of("NAV_BAR", "home")).isPresent());
        assertTrue(PartEdits.byHand(values, PartKey.own("world")).isEmpty());
    }

    /** Home showing the nav bar, its parts writable or (when {@code writable} is false) only read, as hand-written. */
    private static Values bar(boolean writable) {
        Values values = new Values(writable);
        values.put("groups", "NAV_BAR", GroupSetup.named("Nav bar"));
        values.put("groups", "NAV_BAR.home", Bar.NAV_BAR.home);
        values.put("groups", "NAV_BAR.character", Bar.NAV_BAR.character);
        values.put("groups", "NAV_BAR.shop", Bar.NAV_BAR.shop);
        values.put("screen_map", "HOME", Setup.named("Home").has(List.of(BotConstants.group("NAV_BAR")))
                .selected(BotConstants.input("NAV_BAR", "home")));
        values.put("screen_map", "HOME.world", Bar.HOME.world);
        values.put("screen_map", "HOME.gift", Bar.HOME.gift);
        return values;
    }

    /** A host holding each set's members as the grammar read them, by short id; a group's parts hidden when by hand. */
    private static final class Values extends SpelledValues {
        final Map<String, Map<String, TestContexts.Recording>> sets = new LinkedHashMap<>();
        private final boolean groupsWritable;

        Values(boolean groupsWritable) {
            this.groupsWritable = groupsWritable;
        }

        void put(String set, String member, Object value) {
            sets.computeIfAbsent(set, k -> new LinkedHashMap<>())
                    .put(member, TestContexts.row(Object.class, "").withValue(value));
        }

        TestContexts.Recording recording(String set, String member) {
            return sets.get(set).get(member);
        }

        private Map<String, TestContexts.Recording> set(String id) {
            return sets.getOrDefault(id.substring(id.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT), Map.of());
        }

        @Override
        public List<String> ids() {
            return List.of();
        }

        @Override
        public Optional<ValueContext> open(String id) {
            return Optional.empty();
        }

        @Override
        public List<String> groups(String id) {
            return set(id).keySet().stream().filter(m -> !m.contains(".")).toList();
        }

        @Override
        public List<String> members(String id) {
            return List.copyOf(set(id).keySet());
        }

        @Override
        public Optional<ValueContext> open(String id, String member) {
            if (!groupsWritable && id.toLowerCase(Locale.ROOT).endsWith("groups") && member.contains(".")) {
                return Optional.empty();
            }
            return Optional.ofNullable(set(id).get(member));
        }
    }

    private static StudioServices services(Values values) {
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return null;
            }

            @Override
            public Path resourcesDir() {
                return null;
            }

            @Override
            public Theme theme() {
                return null;
            }

            @Override
            public Dialogs dialogs() {
                return null;
            }

            @Override
            public SpelledValues pluginValues() {
                return values;
            }

            @Override
            public History history() {
                return History.NONE;
            }
        };
    }
}
