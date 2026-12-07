// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.testing.TestContexts;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.GroupFixtures.Bar;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.plugin.SpelledValues;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The editor's read of a map with groups ({@code Groups.java} beside {@code Screens.java}), where a screen's setup holds
 * its groups and its selected tab as references: the same map a run reads off the bot's classes (2026-12-07).
 */
class GroupMapReadTest {

    private static final Group NAV_BAR = BotConstants.group("NAV_BAR");

    private static Input ref(String constant, String field) {
        return BotConstants.input(constant, field);
    }

    @Test
    void theEditorReadsGroupsAsARunDoes() {
        Values values = new Values();
        values.put("groups", "NAV_BAR", GroupSetup.named("Nav bar"));
        values.put("groups", "NAV_BAR.home", Bar.NAV_BAR.home);
        values.put("groups", "NAV_BAR.character", Bar.NAV_BAR.character);
        values.put("groups", "NAV_BAR.shop", Bar.NAV_BAR.shop);
        values.put("screen_map", "HOME", Setup.named("Home").has(List.of(NAV_BAR)).selected(ref("NAV_BAR", "home")));
        values.put("screen_map", "HOME.world", Bar.HOME.world);
        values.put("screen_map", "HOME.gift", Bar.HOME.gift);
        values.put("screen_map", "WORLD", Setup.named("World").from(ref("HOME", "world")).has(List.of(NAV_BAR)));
        values.put("screen_map", "WORLD.title", Bar.WORLD.title);
        values.put("screen_map", "CHARACTER", Setup.named("Character").from(ref("NAV_BAR", "character"))
                .has(List.of(NAV_BAR)).selected(ref("NAV_BAR", "character")));
        values.put("screen_map", "GIFT", Setup.named("Gift").from(ref("HOME", "gift")).popup()
                .back(ref("GIFT", "ok")));
        values.put("screen_map", "GIFT.ok", Bar.GIFT.ok);

        ScreenGraph editor = ScreenMapRead.of(values);
        ScreenGraph run = ScreenMaps.read(Bar.class);

        assertEquals(run.groups().keySet(), editor.groups().keySet());
        assertEquals(run.groupShown("NAV_BAR"), editor.groupShown("NAV_BAR"));
        for (String c : run.screens().keySet()) {
            MapScreen was = run.screens().get(c);
            MapScreen read = editor.screens().get(c);
            assertEquals(List.copyOf(was.inputs().keySet()), List.copyOf(read.inputs().keySet()), c + "'s inputs");
            assertEquals(List.copyOf(was.marks().keySet()), List.copyOf(read.marks().keySet()), c + "'s marks");
            assertEquals(run.markers(c).said(), editor.markers(c).said(), c + "'s markers");
        }
        assertEquals(edges(run), edges(editor), "ways through the bar's tabs, as a run walks them");
    }

    /** Each way of {@code graph}, from, field and to. */
    private static List<String> edges(ScreenGraph graph) {
        return graph.edges().stream().map(e -> e.from() + " -" + e.label() + "-> " + e.to()).sorted().toList();
    }

    /** A host holding each set's members as the grammar read them, by short id. */
    private static final class Values extends SpelledValues {
        final Map<String, Map<String, TestContexts.Recording>> sets = new LinkedHashMap<>();

        void put(String set, String member, Object value) {
            sets.computeIfAbsent(set, k -> new LinkedHashMap<>())
                    .put(member, TestContexts.row(Object.class, "").withValue(value));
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
            return Optional.ofNullable(set(id).get(member));
        }
    }
}
