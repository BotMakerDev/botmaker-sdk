// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.PictureTag;
import com.botmaker.sdk.internal.bot.BotConstants;
import org.eclipse.jdt.core.dom.QualifiedName;

import java.util.Locale;
import java.util.Optional;

/**
 * The bot's constants a test host names, as the core's {@code ManagedConstants.Lookup} names them: a reference an
 * editor holds ({@link BotConstants}) is spelled {@code Screens.HOME}, {@code Screens.HOME.ore}, {@code Groups.NAV_BAR},
 * {@code Tags.HOME} or {@code Goals.GOT}, and each reads back as that reference.
 */
public class TestNames implements BotNames {

    public static final TestNames NAMES = new TestNames();

    @Override
    public Optional<Object> named(QualifiedName written) {
        String[] parts = written.getFullyQualifiedName().split("\\.");
        if (parts.length == 3 && parts[0].equals("Screens")) return Optional.of(BotConstants.input(parts[1], parts[2]));
        if (parts.length == 3 && parts[0].equals("Groups")) return Optional.of(BotConstants.input(parts[1], parts[2]));
        if (parts.length != 2) return Optional.empty();
        return switch (parts[0]) {
            case "Screens" -> Optional.of(BotConstants.screen(parts[1]));
            case "Groups" -> Optional.of(BotConstants.group(parts[1]));
            case "Tags" -> Optional.of(BotConstants.tag(parts[1]));
            case "Goals" -> Optional.of(BotConstants.goal(parts[1]));
            // A picture constant has its value, as a real host reads it: what picks Mark.of(ImageTemplate) over
            // Mark.of(Caption) for Pictures.LOGO.
            case "Pictures" -> Optional.of(new ImageTemplate("images/" + parts[1].toLowerCase(Locale.ROOT) + ".png"));
            default -> Optional.empty();
        };
    }

    @Override
    public Optional<JavaValue> spell(Object value) {
        String name = switch (value) {
            case Input input when BotConstants.inputName(input) != null -> "Screens." + BotConstants.inputName(input);
            case Screen screen when BotConstants.screenName(screen) != null -> "Screens." + BotConstants.screenName(screen);
            case Group group when BotConstants.groupName(group) != null -> "Groups." + BotConstants.groupName(group);
            case PictureTag tag when BotConstants.tagName(tag) != null -> "Tags." + BotConstants.tagName(tag);
            case Goal goal when BotConstants.goalName(goal).isPresent() -> "Goals." + BotConstants.goalName(goal).get();
            case null, default -> null;
        };
        return name == null ? Optional.empty() : JavaValue.parse(name);
    }
}
