// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A text field tried by its picture is the field the map holds, never a second, plain button (2026-12-07). */
class HeldFieldTest {

    @Test
    void aTextFieldIsHeldByItsPicture() {
        ImageTemplate name = ImageTemplate.of("name_field", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
        MapScreen screen = MapScreen.of(Setup.named("Character name")).withInput("nameField", TextField.of(name));

        assertEquals(Optional.of("nameField"), MapTools.held(screen, "name_field", null, 0, null, "CHARACTER_NAME"));
    }
}
