// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.PluginState;
import com.botmaker.sdk.internal.vision.TemplateSource;
import com.botmaker.sdk.plugin.assist.WorkerRole;
import com.botmaker.sdk.plugin.run.ChannelHost;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The host names the SDK's folders and tools by its pom's coordinate; what the SDK spells itself must be that one. The
 * split of 2026-12-19 changed the coordinate and left these behind, so a run looked for pictures in a former folder.
 */
class SdkCoordinateTest {

    @Test
    void theCoordinateIsThePoms() throws IOException {
        String pom = Files.readString(Path.of("pom.xml"));
        String own = pom.substring(pom.indexOf("</parent>"));

        assertTrue(own.contains("<groupId>" + ChannelHost.GROUP + "</groupId>"), "its groupId");
        assertTrue(own.contains("<artifactId>" + ChannelHost.ARTIFACT + "</artifactId>"), "its artifactId");
    }

    @Test
    void theRunsPictureFolderIsTheHosts() {
        assertEquals("plugins/" + PluginState.part(ChannelHost.GROUP) + "/" + PluginState.part(ChannelHost.ARTIFACT)
                + "/", TemplateSource.FOLDER);
    }

    @Test
    void aWorkersToolsAreTheSdksUnderTheServersNames() {
        Set<String> served = new SdkAssistant().tools().stream()
                .map(tool -> PluginState.part(ChannelHost.ARTIFACT) + "_" + tool.name()).collect(Collectors.toSet());

        Arrays.stream(WorkerRole.values()).flatMap(role -> role.tools().stream())
                .forEach(tool -> assertTrue(served.contains(tool), tool + " is no tool of the SDK's"));
    }
}
