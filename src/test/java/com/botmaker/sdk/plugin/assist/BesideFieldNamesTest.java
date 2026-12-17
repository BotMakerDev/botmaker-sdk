// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A field typed beside a picture is named by its field: Google's password field, {@code Button.beside(SHOW_PASSWORD,
 * …).clearing().submitting()}, is a {@code TextField}, and try_input by {@code passwordField} answered "No picture
 * called" (2026-12-02).
 */
class BesideFieldNamesTest {

    private static final ImageTemplate SHOW = new ImageTemplate("show_password");

    private static MapScreen password() {
        return MapScreen.of(Setup.named("Enter password")).withInput("showPassword", Button.of(SHOW).never("shows it"))
                .withInput("passwordField", Button.beside(SHOW, 0.8, -2.4).clearing().submitting());
    }

    /** The same screen as the bot's Java writes it, read and never evaluated whole. */
    private static ScreenShape written() {
        Map<String, String> java = new LinkedHashMap<>();
        java.put("PASSWORD", "Setup.named(\"Enter password\")");
        java.put("PASSWORD.showPassword", "Button.of(Pictures.SHOW_PASSWORD).never(\"shows it\")");
        java.put("PASSWORD.passwordField", "Button.beside(Pictures.SHOW_PASSWORD, 0.8, -2.4).clearing().submitting()");
        return MapSeeds.shape(java, Map.of()).screens().get("PASSWORD");
    }

    private record Named(String picture, Integer scroll, String key) implements MapEdits.OfInput {
    }

    @Test
    void tryInputByTheFieldName() {
        assertEquals(Optional.of("passwordField"), MapTools.spotField(password(), "passwordField"));
        assertEquals(Optional.of("show_password"), MapTools.spotPicture(password(), "passwordField"),
                "its anchor is the picture looked for");
        assertEquals(Optional.empty(), MapTools.spotField(password(), "showPassword"), "the anchor's own button");
    }

    @Test
    void setInputAndNewScreenByTheFieldName() {
        assertEquals(Optional.of("passwordField"), MapEdits.field(written(), new Named("passwordField", null, null)));
        assertEquals(Optional.of("showPassword"), MapEdits.field(written(), new Named("show_password", null, null)),
                "a picture names the anchor's own button");
    }
}
