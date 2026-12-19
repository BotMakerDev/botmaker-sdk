// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.PictureTag;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.plugin.SdkPlugin;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A picture's tags in its Java (2026-10-14): {@code .tags(List.of(Tags.UI))} comes apart and goes back together with
 * the rest of it, and a tag inside a picture is only ever written as its constant.
 */
class PictureTagsTypeTest {

    private static final ImageTemplate ORE = new ImageTemplate("src/main/resources/images/ore.png")
            .at(new Rect(1, 2, 3, 4))
            .tags(List.of(BotConstants.tag("UI"), BotConstants.tag("SHARED")));

    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(), List.of(SdkTypes.IMAGE_TEMPLATE));

    @Test
    void aPlainPictureIsWrittenByItsFactory() {
        ImageTemplate plain = new ImageTemplate("src/main/resources/images/ore.png");
        assertEquals(plain, RoundTrips.of(SdkTypes.IMAGE_TEMPLATE, plain));
        assertEquals("new ImageTemplate(\"src/main/resources/images/ore.png\")",
                GRAMMAR.spell(ImageTemplate.class, plain).orElseThrow().source());
        assertEquals(Optional.empty(), GRAMMAR.unwritable(plain));
    }

    /** A run's own picture with links its factory does not take is refused, never written without them. */
    @Test
    void aPictureWithLinksIsRefusedNotCut() {
        ImageTemplate plant = new ImageTemplate("src/main/resources/images/plant.png").at(new Rect(1, 2, 30, 40))
                .frames(4);
        for (ImageTemplate linked : List.of(ORE, plant)) {
            assertEquals(Optional.empty(), GRAMMAR.spell(ImageTemplate.class, linked), linked.toString());
            assertTrue(GRAMMAR.unwritable(linked).orElseThrow()
                    .startsWith("ImageTemplate's declared factory does not build this one back whole"));
        }
    }

    @Test
    void tagsAreHowAPictureDiffersAndTheirOrderIsNot() {
        ImageTemplate untagged = new ImageTemplate("src/main/resources/images/ore.png").at(new Rect(1, 2, 3, 4));
        assertNotEquals(untagged, ORE, "a picture filed elsewhere is written again");
        assertEquals(ORE, untagged.tags(List.of(BotConstants.tag("SHARED"), BotConstants.tag("UI"))));
        assertEquals(ORE.tags(), ORE.at(new Rect(9, 9, 9, 9)).in(null).tags(), "a recut keeps them");
    }

    @Test
    void aTagIsSpelledOutOnlyWhereItIsDeclared() {
        assertTrue(SdkTypes.PICTURE_TAG.writes(PictureTag.named("UI")), "Tags.UI = PictureTag.named(\"UI\")");
        assertFalse(SdkTypes.PICTURE_TAG.writes(BotConstants.tag("UI")), "inside a picture: Tags.UI");
        assertEquals("UI", BotConstants.tagName(BotConstants.tag("UI")));
        assertEquals(null, BotConstants.tagName(PictureTag.named("UI")));
        assertEquals(PictureTag.named("Arena of Kings"), PictureTag.named("  arena   of kings "));
        assertThrows(IllegalArgumentException.class, () -> PictureTag.named(" "));
        assertTrue(new SdkPlugin().componentTypes().contains(SdkTypes.PICTURE_TAG));
    }
}
