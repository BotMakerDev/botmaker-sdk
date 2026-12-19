// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.Showcase;
import com.botmaker.plugin.host.Exprs;
import com.botmaker.sdk.api.screens.Button;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SdkShowcaseTest {

    private final List<Showcase.Step> steps = new SdkPlugin().showcase().steps();

    @Test
    void theShowcaseCopiesItsPicturesThenDeclaresThemAScreenAndTheButtonSample() {
        assertEquals("showcase", assertInstanceOf(Showcase.Resources.class, steps.getFirst()).folder());
        for (String picture : SdkShowcase.PICTURES) {
            assertNotNull(SdkShowcase.class.getClassLoader().getResource("showcase/images/" + picture + ".png"),
                    picture + " is in the jar");
        }
        assertEquals(List.of("CAMP", "CLAIM", "BACK", "HOME.camp", "HOME.claim", "HOME.back"),
                steps.stream().filter(Showcase.Constant.class::isInstance).map(Showcase.Constant.class::cast)
                        .map(constant -> constant.member().toString()).toList());
        assertEquals(SdkShowcase.HOME, steps.stream().filter(Showcase.Group.class::isInstance)
                .map(Showcase.Group.class::cast).findFirst().orElseThrow().name());
    }

    @Test
    void everyStepBuildsItsExpressionWithoutABot() {
        List<String> written = steps.stream().map(SdkShowcaseTest::built).filter(java -> !java.isEmpty()).toList();

        assertEquals(List.of(
                "new ImageTemplate(\"images/camp.png\")",
                "new ImageTemplate(\"images/claim.png\")",
                "new ImageTemplate(\"images/back.png\")",
                "Setup.named(\"Home\").start()",
                "Button.of(new ImageTemplate(\"images/camp.png\"))",
                "Button.of(new ImageTemplate(\"images/claim.png\"))",
                "Button.of(new ImageTemplate(\"images/back.png\"))",
                "Button.of(new ImageTemplate(\"images/camp.png\"))"), written);
        Showcase.Sample sample = steps.stream().filter(Showcase.Sample.class::isInstance)
                .map(Showcase.Sample.class::cast).findFirst().orElseThrow();
        assertEquals(Button.class, sample.type());
    }

    private static String built(Showcase.Step step) {
        return switch (step) {
            case Showcase.Resources ignored -> "";
            case Showcase.Value value -> Exprs.write(value.expr().build(null));
            case Showcase.Constant constant -> Exprs.write(constant.value().build(null));
            case Showcase.Group group -> Exprs.write(group.setup().build(null));
            case Showcase.Sample sample -> Exprs.write(sample.sample().build(null));
        };
    }
}
