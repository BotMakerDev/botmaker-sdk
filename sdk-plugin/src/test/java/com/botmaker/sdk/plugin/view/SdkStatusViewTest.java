// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.view;

import com.botmaker.plugin.api.run.RunStatus;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.plan.DoneStores;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.internal.plan.PlanRun;
import com.botmaker.sdk.internal.plan.view.StudioPlan;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.plan.GoalsViewModel;
import com.botmaker.sdk.plugin.plan.PlanViewModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the SDK's status view shows of a run, worked out with no window. */
class SdkStatusViewTest {

    @TempDir
    Path dir;

    @Test
    void thePlaceIsTheStatussPlaceFact() {
        assertEquals(Optional.of("waydroid"), SdkStatusViewModel.place(RunStatus.of(PlanRun.WORKING_ON + "GOLD")
                .fact("Screen", "Home").fact(PlanRun.PLACE, "waydroid")));
        assertEquals(Optional.empty(), SdkStatusViewModel.place(RunStatus.of(PlanRun.WORKING_ON + "GOLD")));
    }

    /** A waiting status's first picture is the readout, framed where it shows on the live frame. */
    @Test
    void aWaitsReadoutIsFramedOnTheLiveFrame() {
        BufferedImage frame = noise(200, 300, 7);
        BufferedImage cut = frame.getSubimage(40, 120, 60, 30);
        RunStatus waiting = RunStatus.of("Tap the number").waitsOnYou().picture(png(cut), "64");

        BufferedImage readout = SdkStatusViewModel.readout(waiting).orElseThrow();
        assertEquals(new Rect(40, 120, 60, 30), SdkStatusViewModel.framed(frame, readout).orElseThrow());
        assertFalse(SdkStatusViewModel.framed(noise(200, 300, 8), readout).isPresent(), "not on another frame");
        assertFalse(SdkStatusViewModel.readout(RunStatus.of("Working").picture(png(cut))).isPresent(),
                "a working status's still is no readout");
    }

    /** The plan's tiers, the goal the headline works on marked at work. */
    @Test
    void theGoalAtWorkIsMarked() {
        Map<String, Goal> goals = new LinkedHashMap<>();
        goals.put("GOLD", answering(Answer.NO));
        goals.put("GUILD", answering(Answer.NO));
        Do selling = Do.press(BotConstants.input("HOME", "sell")).serves(BotConstants.goal("GOLD"));
        Map<String, MapScreen> screens = Map.of("HOME", new MapScreen(Setup.named("HOME").start(),
                Map.of("sell", click("sell")), Map.of(), Map.of(), Map.of("selling", selling)));
        Plan plan = Plan.of(Plan.tier(BotConstants.goal("GOLD")), Plan.tier(BotConstants.goal("GUILD")));
        StudioPlan studio = StudioPlan.of(plan, goals, ScreenGraph.of(screens));
        PlanViewModel view = PlanViewModel.of(GoalsViewModel.of(new PlanModel(studio.plan(), studio.map(),
                DoneStores.at(dir.resolve("done.json"), Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)), "HOME"),
                studio), ZoneOffset.UTC);

        List<List<SdkStatusViewModel.Goal>> tiers = SdkStatusViewModel.tiers(view, RunStatus.of(PlanRun.WORKING_ON + "GOLD"));
        assertEquals(2, tiers.size());
        assertTrue(tiers.getFirst().getFirst().atWork());
        assertFalse(tiers.get(1).getFirst().atWork());
        assertTrue(SdkStatusViewModel.tiers(view, RunStatus.of("Every goal is met")).stream().flatMap(List::stream)
                .noneMatch(SdkStatusViewModel.Goal::atWork));
    }

    /** An ask's pictures answer by their choices when there is one per picture, else by their places from 1. */
    @Test
    void picksAnswerInPictureOrder() {
        assertEquals("2,5", SdkStatusViewModel.answer(Set.of(4, 1), 9, List.of()));
        assertEquals("cat,dog", SdkStatusViewModel.answer(Set.of(2, 0), 3, List.of("cat", "bird", "dog")));
        assertEquals("", SdkStatusViewModel.answer(Set.of(), 3, List.of()));
        assertEquals("1", SdkStatusViewModel.answer(Set.of(0, 12), 3, List.of()), "a place past the pictures drops");
        RunStatus card = RunStatus.of("Pick the buses").picture(png(1));
        assertTrue(SdkStatusViewModel.picks(true, card));
        assertFalse(SdkStatusViewModel.picks(false, card), "no ask, no picker");
        assertFalse(SdkStatusViewModel.picks(true, RunStatus.of("Pick the buses")), "no pictures, no picker");
    }

    private static Goal answering(Answer answer) {
        return Goal.of(new Condition() {
            @Override
            public Answer answer() {
                return answer;
            }
        });
    }

    private static BufferedImage noise(int width, int height, long seed) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(seed);
        Graphics2D g = image.createGraphics();
        for (int y = 0; y < height; y += 5) {
            for (int x = 0; x < width; x += 5) {
                g.setColor(new Color(random.nextInt(0xFFFFFF)));
                g.fillRect(x, y, 5, 5);
            }
        }
        g.dispose();
        return image;
    }

    private static byte[] png(BufferedImage image) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] png(int size) {
        return png(new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB));
    }
}
