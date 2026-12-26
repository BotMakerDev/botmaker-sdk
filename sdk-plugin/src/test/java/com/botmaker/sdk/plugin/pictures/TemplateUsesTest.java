// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.plugin.ObjectRow;
import com.botmaker.sdk.plugin.SpelledValues;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which constant a picture is, and the order the picture library asks the host for things in.
 *
 * <p>Nothing here needs a host: finding uses by binding and rewriting the bot are {@code PluginValues}' job
 * and are tested in the editor's own module ({@code ManagedSetsTest}). A recording host stands in.
 */
class TemplateUsesTest {

    @Test
    void aPictureWithNoConstantHasNoUsesToFind() {
        Host host = new Host("ORE");
        host.uses.put("ORE", List.of(use("Main.java", 4)));

        assertTrue(TemplateUses.find(host, "Gold-Ore").isEmpty(), "mixed case and a dash: never a constant");
        assertTrue(TemplateUses.find(host, "gold").isEmpty(), "no Pictures.GOLD is declared");
        assertEquals(1, TemplateUses.find(host, "ore").uses().size());
    }

    @Test
    void declaringAddsTheConstantOnceWithItsPath() {
        Host host = new Host("ORE");

        assertEquals(Optional.empty(), TemplateUses.declare(host, "gold"));
        assertEquals(Optional.empty(), TemplateUses.declare(host, "ore"));
        assertEquals(Optional.empty(), TemplateUses.declare(host, "Gold-Ore"));
        assertEquals(List.of("add GOLD images/gold.png"), host.calls);
    }

    @Test
    void aRenameRenamesTheConstantThenPointsItAtTheNewFile() {
        Host host = new Host("ORE");

        assertEquals(TemplateUses.Renamed.DONE, TemplateUses.rename(host, "ore", "iron"));
        assertEquals(List.of("rename ORE IRON"), host.calls);
        assertEquals("images/iron.png",((ImageTemplate) host.opened.value()).filePath());
    }

    @Test
    void aRenameTheHostRefusesChangesNothingElse() {
        Host host = new Host("ORE");
        host.refuseRename = "would not compile";

        TemplateUses.Renamed renamed = TemplateUses.rename(host, "ore", "iron");

        assertEquals(TemplateUses.Renamed.State.NOT_RENAMED, renamed.state());
        assertEquals("Not renamed: would not compile", renamed.said());
        assertEquals("old.png", ((ImageTemplate) host.opened.value()).filePath(), "the path is not rewritten");
    }

    @Test
    void aConstantWrittenByHandIsLeftAloneAndNamed() {
        for (String java : List.of("Pictures.GOLD", "helper()")) {
            Host host = new Host("ORE", "GOLD");
            host.written.put("ORE", java);

            TemplateUses.Renamed renamed = TemplateUses.rename(host, "ore", "iron");

            assertEquals(TemplateUses.Renamed.State.NOT_RENAMED, renamed.state(), java);
            assertTrue(renamed.said().contains("Pictures.ORE is written by hand"), renamed.said());
            assertEquals(List.of(), host.calls, java);
            assertEquals(0, host.opened.writes(), java);
        }
    }

    @Test
    void aConstantRenamedWhosePathIsRefusedSaysTheFileStayed() {
        Host host = new Host("ORE");
        host.gone = "IRON";

        TemplateUses.Renamed renamed = TemplateUses.rename(host, "ore", "iron");

        assertEquals(TemplateUses.Renamed.State.FILE_STAYED, renamed.state());
        assertTrue(renamed.said().contains("Pictures.IRON") && renamed.said().contains("ore.png"), renamed.said());
        assertEquals(List.of("rename ORE IRON"), host.calls);
    }

    @Test
    void aRepointDeclaresTheReplacementFirstAndSaysItGuessed() {
        Host host = new Host("ORE");
        host.uses.put("ORE", List.of(use("Main.java", 4)));

        assertEquals(Optional.empty(), TemplateUses.repoint(host.services(), List.of("ore"), "gold"));
        assertEquals(List.of("add GOLD images/gold.png",
                "repoint ORE GOLD " + TemplateUses.repointNote("ore", "gold")), host.calls);
    }

    @Test
    void severalPicturesAreRepointedInOneStepDeclaringTheReplacementOnce() {
        Host host = new Host("ORE", "COAL");
        host.uses.put("ORE", List.of(use("Main.java", 4)));
        host.uses.put("COAL", List.of(use("Main.java", 9)));

        assertEquals(Optional.empty(), TemplateUses.repoint(host.services(), List.of("ore", "coal"), "gold"));
        assertEquals(List.of("add GOLD images/gold.png",
                "repoint ORE GOLD " + TemplateUses.repointNote("ore", "gold"),
                "repoint COAL GOLD " + TemplateUses.repointNote("coal", "gold")), host.calls);
        assertEquals(1, host.history.steps.size());
    }

    @Test
    void aSecondRepointRefusedTakesTheFirstBack() {
        Host host = new Host("ORE", "COAL");
        host.uses.put("ORE", List.of(use("Main.java", 4)));
        host.uses.put("COAL", List.of(use("Main.java", 9)));
        host.refuseRepoint = "COAL";

        assertEquals(Optional.of("COAL would not compile"),
                TemplateUses.repoint(host.services(), List.of("ore", "coal"), "gold"));
        assertEquals(List.of(), host.calls, "neither the first nor the replacement's constant is there");
        assertEquals(List.of("ORE", "COAL"), host.members);
    }

    @Test
    void anUnusedPictureHasNothingToRepointAndItsConstantIsForgotten() {
        Host host = new Host("ORE");

        assertEquals(Optional.empty(), TemplateUses.repoint(host.services(), List.of("ore"), "gold"));
        assertEquals(Optional.empty(), TemplateUses.forget(host, "ore"));
        assertEquals(List.of("remove ORE"), host.calls);
    }

    @Test
    void aScanDescribesItselfAsARefusalWould() {
        TemplateUses.Scan scan = new TemplateUses.Scan("ore", List.of(
                use("Main.java", 4), use("Main.java", 9), use("Mining.java", 2)));
        assertEquals("3 uses in 2 files", scan.describe());
        assertEquals("1 use in 1 file", new TemplateUses.Scan("ore", List.of(use("Main.java", 4))).describe());
    }

    @Test
    void aConstantWhoseFileIsGoneIsMissing(@TempDir Path resources) throws IOException {
        TemplateLibrary.saveTemplate(resources, new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "ore");
        Host host = new Host("ORE", "GOLD", "ELSEWHERE");
        host.paths.put("ORE", TemplateLibrary.pathForName("ore"));
        host.paths.put("GOLD", TemplateLibrary.pathForName("gold"));
        host.paths.put("ELSEWHERE", "assets/elsewhere.png");

        assertEquals(List.of("gold"), TemplateUses.missing(host, resources),
                "gold's constant outlived its file; a path the user chose is theirs");
    }

    @Test
    void aRenameKeepsThePicturesTags() {
        Host host = new Host("ORE");
        // What the constant holds once the host has renamed it, before its path is rewritten.
        host.written.put("IRON", "new ImageTemplate(\"" + TemplateLibrary.pathForName("ore") + "\").tags(List.of("
                + "PictureTag.named(\"" + BotConstants.tag("UI").name() + "\")))");

        assertEquals(TemplateUses.Renamed.DONE, TemplateUses.rename(host, "ore", "iron"));
        ImageTemplate renamed = (ImageTemplate) host.opened.value();
        assertEquals(List.of(BotConstants.tag("UI")), renamed.tags());
    }

    @Test
    void eachConstantOfOursSaysWhereItsPictureWasCut() {
        Host host = new Host("ORE", "GOLD", "ELSEWHERE");
        host.held.put("ORE", new ImageTemplate(TemplateLibrary.pathForName("ore")).at(new Rect(820, 610, 96, 40))
                .in(new Size(1280, 720)));
        host.held.put("GOLD", new ImageTemplate(TemplateLibrary.pathForName("gold")));
        host.held.put("ELSEWHERE", new ImageTemplate("assets/elsewhere.png").at(new Rect(1, 2, 3, 4)));

        Map<String, FrameCut> cuts = TemplateUses.cuts(host);

        assertEquals(new FrameCut(new Size(1280, 720), new Rect(820, 610, 96, 40)), cuts.get("ore"));
        assertEquals(new FrameCut(null, null), cuts.get("GOLD"), "no frame or place written; the name matches in any case");
        assertEquals(2, cuts.size(), "a path the user chose is theirs: " + cuts);

        for (String name : List.of("ore", "GOLD", "elsewhere", "nothing")) {
            assertEquals(Optional.ofNullable(cuts.get(name)), TemplateUses.cut(host, name), "one picture, as all: " + name);
        }
        assertEquals(Map.of("ore", cuts.get("ore")), TemplateUses.cuts(host, List.of("ore", "elsewhere")),
                "only the names asked, and only those with a cut");
    }

    @Test
    void theRepointNoteNamesBothPictures() {
        String note = TemplateUses.repointNote("ore", "gold");
        assertTrue(note.contains("\"ore\"") && note.contains("\"gold\""), note);
    }

    private static PluginValues.Use use(String file, int line) {
        return new PluginValues.Use(Path.of("/bot", file), line, "find(Pictures.ORE);");
    }

    /** A host holding one open set, answering from maps and writing down what it was asked to do. */
    private static final class Host extends SpelledValues {
        final List<String> members = new ArrayList<>();
        final Map<String, List<Use>> uses = new LinkedHashMap<>();
        final List<String> calls = new ArrayList<>();
        final QueuedHistory history = new QueuedHistory(this::held);
        String refuseRename;
        /** The constant whose repoint is refused. */
        String refuseRepoint;
        /** The constant that cannot be opened, as one the host reads no value of. */
        String gone;
        ObjectRow opened;

        Host(String... members) {
            this.members.addAll(List.of(members));
        }

        StudioServices services() {
            return history.services(this);
        }

        private Runnable held() {
            List<String> had = List.copyOf(members);
            List<String> called = List.copyOf(calls);
            return () -> {
                members.clear();
                members.addAll(had);
                calls.clear();
                calls.addAll(called);
            };
        }

        @Override public List<String> ids() { return List.of("pictures"); }
        @Override public Optional<ValueContext> open(String id) { return Optional.empty(); }
        @Override public List<String> members(String id) { return List.copyOf(members); }
        @Override public List<Use> uses(String id, String member) { return uses.getOrDefault(member, List.of()); }

        @Override
        public Optional<ValueContext> open(String id, String member) {
            if (!members.contains(member) || member.equals(gone)) return Optional.empty();
            String path = paths.getOrDefault(member, "old.png");
            String java = written.getOrDefault(member, "new ImageTemplate(\"" + path + "\")");
            opened = ObjectRow.row(ImageTemplate.class, "").withExpr(ObjectRow.read(ImageTemplate.class, java));
            if (held.containsKey(member)) opened = opened.withValue(held.get(member));
            return Optional.of(opened);
        }

        /** The Java each constant's initialiser holds, for the constants an edit rewrites. */
        final Map<String, String> written = new LinkedHashMap<>();

        /** The path each constant's initialiser holds, for the constants a test reads back. */
        final Map<String, String> paths = new LinkedHashMap<>();

        /** The whole picture each constant holds, where a test needs more than its path. */
        final Map<String, ImageTemplate> held = new LinkedHashMap<>();

        @Override
        public Optional<String> add(String id, String member, Object value) {
            return history.made(() -> {
                if (members.contains(member)) return Optional.of(member + " is taken.");
                calls.add("add " + member + " " + ((ImageTemplate) value).filePath());
                members.add(member);
                return Optional.empty();
            });
        }

        @Override
        public Optional<String> rename(String id, String member, String newName) {
            if (refuseRename != null) return Optional.of(refuseRename);
            calls.add("rename " + member + " " + newName);
            members.set(members.indexOf(member), newName);
            return Optional.empty();
        }

        @Override
        public Optional<String> repoint(String id, String member, String replacement, String note) {
            return history.made(() -> {
                if (member.equals(refuseRepoint)) return Optional.of(member + " would not compile");
                calls.add("repoint " + member + " " + replacement + " " + note);
                return Optional.empty();
            });
        }

        @Override
        public Optional<String> remove(String id, String member) {
            calls.add("remove " + member);
            members.remove(member);
            return Optional.empty();
        }
    }
}
