// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.window;

import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.emulator.config.ConfigDiff;
import com.botmaker.shared.emulator.config.ConfigField;
import com.botmaker.shared.emulator.config.ConfigValue;
import com.botmaker.shared.emulator.config.EmulatorConfig;
import com.botmaker.shared.emulator.config.InstanceFacts;
import com.botmaker.shared.emulator.config.InstanceKey;
import com.botmaker.shared.emulator.config.Layer;
import com.botmaker.shared.emulator.config.Operation;
import com.botmaker.shared.emulator.config.Wanted;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What one Apply would do on the rows picked. */
class ApplyPlanTest {

    private static final EmulatorInstance FARM = new EmulatorInstance(PlatformId.LDPLAYER, "Farm", "127.0.0.1", 5555);
    private static final ConfigValue.Megabytes MEMORY = new ConfigValue.Megabytes(4096);

    @Test
    void aSettingTheProductDidNotNameIsApplied() {
        EmulatorsModel.InstanceRow row = row(Map.of(ConfigField.MEMORY, MEMORY));

        assertTrue(row.applicable());
        assertEquals(1, row.changes());
        assertEquals("1 change to apply", EmulatorsModel.Column.DIFFERS.text(row));
        assertEquals(List.of("FPS: not read → 60"), ApplyPlan.lines(ApplyPlan.of(List.of(row)).getFirst(), Set.of()));
    }

    @Test
    void aSettingWrittenOrOfAProductNotReadIsNot() {
        for (Map<ConfigField, ConfigValue> settings : List.<Map<ConfigField, ConfigValue>>of(
                Map.of(ConfigField.MEMORY, MEMORY, ConfigField.FPS, new ConfigValue.Count(60)), Map.of())) {
            EmulatorsModel.InstanceRow row = row(settings);
            assertFalse(row.applicable());
            assertEquals(0, row.changes());
            assertEquals(List.of(), ApplyPlan.of(List.of(row)));
        }
    }

    @Test
    void whatASignInPutBackIsSaidWhetherTheApplyIsDoneOrNot() {
        List<String> steps = new ArrayList<>();
        Operation.Context context = new Operation.Context() {
            @Override
            public void step(String words) {
                steps.add(words);
            }

            @Override
            public void progress(double fraction) {}

            @Override
            public void needsYou(String why) {}

            @Override
            public void resumed() {}

            @Override
            public boolean cancelled() {
                return false;
            }
        };
        assertNull(ApplyPlan.ended(List.of(), List.of("Its time zone is set."), context));
        assertEquals(List.of("Its time zone is set."), steps, "a done operation shows its last step");
        assertEquals("Locale: needs root. Its time zone is set.",
                ApplyPlan.ended(List.of("Locale: needs root."), List.of("Its time zone is set."), context));
        assertNull(ApplyPlan.ended(List.of(), List.of(), context));
        assertEquals(1, steps.size());
    }

    /** Farm, stopped, its configuration asking 60 FPS and its product saying {@code settings}. */
    private static EmulatorsModel.InstanceRow row(Map<ConfigField, ConfigValue> settings) {
        InstanceKey key = InstanceKey.of(FARM);
        Wanted wanted = EmulatorConfig.EMPTY.withEmulator(PlatformId.LDPLAYER,
                Layer.EMPTY.with(ConfigField.FPS, new ConfigValue.Count(60))).wanted(key);
        InstanceFacts facts = new InstanceFacts(key, settings, Instant.EPOCH, Optional.empty(), false);
        return new EmulatorsModel.InstanceRow(FARM, key, false, wanted, facts, ConfigDiff.of(wanted, facts), List.of());
    }
}
