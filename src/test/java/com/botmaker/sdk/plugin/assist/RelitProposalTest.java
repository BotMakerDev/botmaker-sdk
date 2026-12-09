// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.RelitRunTest.MeanColour;
import com.botmaker.sdk.internal.vision.Relit;
import com.botmaker.shared.opencv.OpenCvNative;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.botmaker.sdk.internal.screens.RelitRunTest.noise;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * which_screen's relit proposal and learn_shade's write of it. The model is {@link MeanColour}: each patch's mean
 * colour, so a darkened red place is a red picture's to it while colour sees nothing.
 */
class RelitProposalTest {

    private static final Rect CHEST = new Rect(100, 600, 84, 84);
    private static final Rect MAP = new Rect(360, 200, 84, 84);

    @TempDir
    Path dir;

    @BeforeAll
    static void natives() {
        OpenCvNative.ensureLoaded();
    }

    private RelitProposals.Missed missed(String name, BufferedImage image, Rect place) throws IOException {
        Path file = dir.resolve(name + ".png");
        ImageIO.write(image, "png", file.toFile());
        return new RelitProposals.Missed(name, new ImageTemplate(file.toString()).at(place), place.center());
    }

    /** A blue night frame with a dark red patch over the chest and a dark green one over the map. */
    private static BufferedImage night() {
        BufferedImage frame = noise(540, 960, 20, 30, 90, 20, 3);
        frame.createGraphics().drawImage(noise(84, 84, 110, 20, 15, 20, 4), CHEST.x(), CHEST.y(), null);
        frame.createGraphics().drawImage(noise(84, 84, 15, 110, 20, 20, 5), MAP.x(), MAP.y(), null);
        return frame;
    }

    @Test
    void whichScreenProposesRelit() throws IOException {
        List<RelitProposals.Missed> missed = List.of(
                missed("chest", noise(84, 84, 200, 30, 20, 50, 1), CHEST),
                missed("map", noise(84, 84, 30, 200, 30, 50, 2), MAP));

        Optional<String> said = RelitProposals.said("HOME", missed, night(), new Relit(new MeanColour()));

        assertTrue(said.isPresent(), "both pictures colour missed are the model's");
        assertTrue(said.get().contains("edit_map learn_shade fit relit-home"), said.get());
        assertFalse(said.get().contains("relit-home state"), "no state is asked: " + said.get());
    }

    @Test
    void oneFoundIsNoProposal() throws IOException {
        // Only the chest shows at night; the map's place is plain night sky.
        BufferedImage frame = noise(540, 960, 20, 30, 90, 20, 3);
        frame.createGraphics().drawImage(noise(84, 84, 110, 20, 15, 20, 4), CHEST.x(), CHEST.y(), null);
        List<RelitProposals.Missed> missed = List.of(
                missed("chest", noise(84, 84, 200, 30, 20, 50, 1), CHEST),
                missed("map", noise(84, 84, 30, 200, 30, 50, 2), MAP));

        assertTrue(RelitProposals.said("HOME", missed, frame, new Relit(new MeanColour())).isEmpty());
    }

    @Test
    void learnAddsTheScreenOnce() {
        Shade dim = new Shade(Shade.Kind.DIM, Shade.Channels.all(0.45), Shade.Channels.all(0), 0.08, Shade.Cause.GAME,
                State.DISABLED, Shade.Geometry.NONE);

        List<Shade> once = RelitProposals.learned(List.of(dim), "HOME");
        List<Shade> twice = RelitProposals.learned(once, "HOME");

        assertEquals(List.of(dim, Shade.relit(BotConstants.screen("HOME"))), twice);
        List<Shade> more = RelitProposals.learned(twice, "CHARACTER");
        assertEquals(List.of(dim, Shade.relit(BotConstants.screen("HOME"), BotConstants.screen("CHARACTER"))), more,
                "a second screen joins the relit shade the bot has");
    }

    @Test
    void aRelitShadeIsListedByItsScreensNames() {
        Shade relit = Shade.relit(BotConstants.screen("HOME"), BotConstants.screen("CHARACTER"));
        Map<String, String> names = Map.of("HOME", "Home", "CHARACTER", "Character");

        assertEquals("relit on Home, Character", RelitProposals.label(relit, names::get));
        assertEquals("relit on no screen", RelitProposals.label(Shade.relit(), names::get));
    }

    @Test
    void anIdNamesItsScreen() {
        assertEquals(Optional.of("HOME"), RelitProposals.screenOf("relit-home"));
        assertEquals(Optional.of("HOUSE_STORAGE"), RelitProposals.screenOf(RelitProposals.id("HOUSE_STORAGE")));
        assertTrue(RelitProposals.screenOf("dim-3fa2").isEmpty());
        assertTrue(RelitProposals.screenOf("relit-").isEmpty());
    }
}
