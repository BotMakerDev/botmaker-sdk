// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Manage Pictures' rename refuses in the words a new name is refused in, and never refuses a picture itself. */
class TemplateNamingTest {

    @Test
    void aRenameMayNotBeBlankOrTaken(@TempDir Path resources) throws IOException {
        save(resources, "ore");
        save(resources, "gold");

        assertTrue(TemplateNaming.renameProblem(resources, "ore", "").contains("needs a name"));
        assertTrue(TemplateNaming.renameProblem(resources, "ore", "gold").contains("already exists"));
        assertNull(TemplateNaming.renameProblem(resources, "ore", "templates"), "no file of the library's is called that now");
        assertNull(TemplateNaming.renameProblem(resources, "ore", "iron"));
    }

    @Test
    void aPictureNamedBeforeNamesWereLowercaseCanBeRenamedToItsLowercaseSelf(@TempDir Path resources)
            throws IOException {
        save(resources, "Ore");

        assertNull(TemplateNaming.renameProblem(resources, "Ore", "ore"),
                "the only picture called ore, case aside, is the one being renamed");
    }

    @Test
    void aNameTheBotsJavaCannotSayIsRefused(@TempDir Path resources) throws IOException {
        save(resources, "ore");

        for (String name : List.of("1up", "_")) {
            String problem = TemplateNaming.renameProblem(resources, "ore", name);
            assertNotNull(problem, name);
            assertTrue(problem.contains("\"" + name + "\"") && problem.contains("letter"), problem);
        }
        assertNull(TemplateNaming.renameProblem(resources, "ore", "_1up"));
    }

    private static void save(Path resources, String name) throws IOException {
        TemplateLibrary.saveTemplate(resources, new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), name);
    }
}
