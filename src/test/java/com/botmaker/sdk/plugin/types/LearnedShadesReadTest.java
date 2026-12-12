// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.Shades;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.plugin.SdkPlugin;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A bot's {@code shades()} as bots wrote it before relit shades still reads, so the host may rewrite it. */
class LearnedShadesReadTest {

    private static final String S = "com.botmaker.sdk.api.screens.";

    /** A button's shade in seven arguments, as SwordXStaff's {@code Sdk.java} holds it. */
    private static final String SEVEN = "new " + S + "Shade(" + S + "Shade.Kind.BRIGHT, new " + S
            + "Shade.Channels(1.98, 1.99, 2.0), new " + S + "Shade.Channels(0.02, 0.02, 0.02), 0.08, " + S
            + "Shade.Cause.GAME, " + S + "State.SELECTED, new " + S + "Shade.Geometry(0, 1.0, 1.0, 0, 0))";

    /** The bot's own states, as the core's lookup names them: {@code States.Group.NAME}. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            String[] parts = written.getFullyQualifiedName().split("\\.");
            return parts.length == 3 && parts[0].equals("States")
                    ? Optional.of(BotConstants.state(parts[1], parts[2])) : Optional.empty();
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            return Optional.empty();
        }
    };

    @Test
    void aSevenArgumentShadeReadsAsTheBotWroteIt() {
        ValueGrammar grammar = ValueGrammar.of(new SdkPlugin().types(), new SdkPlugin().componentTypes());
        String ownState = SEVEN.replace(S + "State.SELECTED", "States.Blocks.LOADOUT_1");
        assertTrue(read(grammar, Shade.class, SEVEN));
        assertTrue(read(grammar, Shade.class, ownState), "a state of the bot's own");
        assertTrue(read(grammar, Shades.class, S + "Shades.of(" + SEVEN + ", " + ownState + ")"));
        assertNull(grammar.firstUnknown(Shades.class));
        ValueGrammar recordOnly = ValueGrammar.of(new SdkPlugin().types(), new SdkPlugin().componentTypes().stream()
                .filter(shape -> shape != ScreenTypes.BUTTON_SHADE_SHAPE).toList());
        // Read by the woven type's own public calls (2026-12-12): no declared shape is needed for the seven arguments.
        assertTrue(read(recordOnly, Shade.class, SEVEN), "read by its own calls, without BUTTON_SHADE_SHAPE");
    }

    private static boolean read(ValueGrammar grammar, Class<?> type, String java) {
        return grammar.read(type, SourceNode.parse(java).orElseThrow(), NAMES).isPresent();
    }
}
