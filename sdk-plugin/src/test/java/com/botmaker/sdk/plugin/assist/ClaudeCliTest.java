// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Claude's CLI as the crew's client: the user's own claude.ai sign-in, headless and lean, never an API key. */
class ClaudeCliTest {

    private static String after(List<String> command, String flag) {
        return command.get(command.indexOf(flag) + 1);
    }

    @Test
    void aWorkerIsLeanHeadlessAndAlwaysNamesItsModel() {
        for (WorkerRole role : List.of(WorkerRole.READER, WorkerRole.EVALUATOR)) {
            List<String> command = new ClaudeCli().command("rank it", role, Path.of("/run/worker-mcp.json"),
                    List.of("sdk_plugin_click", "edit_code"));

            assertEquals(List.of("claude", "-p", "rank it"), command.subList(0, 3));
            assertEquals(role.model(), after(command, "--model"));
            assertEquals("stream-json", after(command, "--output-format"));
            assertTrue(command.contains("--verbose"), "print mode streams only with --verbose");
            assertEquals("", after(command, "--setting-sources"));
            assertEquals("", after(command, "--tools"));
            assertEquals("/run/worker-mcp.json", after(command, "--mcp-config"));
            assertTrue(command.containsAll(List.of("--disable-slash-commands", "--no-session-persistence",
                    "--strict-mcp-config")), command.toString());
            assertFalse(command.contains("--bare"), "--bare reads only an API key");
            assertEquals("mcp__botmaker__sdk_plugin_explore,mcp__botmaker__sdk_plugin_read_map",
                    after(command, "--allowedTools"));
            assertEquals("mcp__botmaker__sdk_plugin_click,mcp__botmaker__edit_code",
                    after(command, "--disallowedTools"));
        }
    }

    @Test
    void theMechanicsSessionStreamsToo() {
        List<String> command = new ClaudeCli().laneCommand("fix it", WorkerRole.MECHANIC, Path.of("/lane"),
                List.of(), List.of());

        assertEquals("stream-json", after(command, "--output-format"));
        assertTrue(command.contains("--verbose"));
    }

    @Test
    void onlyAClaudeAiSignInIsAvailable() {
        assertTrue(ClaudeCli.byClaudeAi("{\"loggedIn\": true, \"authMethod\": \"claude.ai\"}"));
        assertFalse(ClaudeCli.byClaudeAi("{\"loggedIn\": true, \"authMethod\": \"api_key\"}"));
        assertFalse(ClaudeCli.byClaudeAi("{\"loggedIn\": false, \"authMethod\": \"claude.ai\"}"));
        assertFalse(ClaudeCli.byClaudeAi("Not logged in"));
    }

    @Test
    void availableAsksAuthStatusAndAFailureIsNotAvailable() {
        List<List<String>> asked = new ArrayList<>();
        ClaudeCli signedIn = new ClaudeCli("claude", command -> {
            asked.add(command);
            return Optional.of("{\"loggedIn\": true, \"authMethod\": \"claude.ai\"}");
        });

        assertTrue(signedIn.available());
        assertEquals(List.of(List.of("claude", "auth", "status")), asked);
        assertFalse(new ClaudeCli("claude", command -> Optional.empty()).available());
    }

    /** Two accounts answer differently, the same one the same, and a sign-in by a key is none. */
    @Test
    void anAccountIsTheClaudeAiSignInsOwn() {
        assertEquals(account("claude.ai", "a@b.c", "1"), account("claude.ai", "a@b.c", "1"));
        assertTrue(account("claude.ai", "a@b.c", "1").isPresent());
        assertNotEquals(account("claude.ai", "a@b.c", "1"), account("claude.ai", "d@b.c", "2"));
        assertTrue(account("api_key", "a@b.c", "1").isEmpty());
    }

    private static Optional<String> account(String method, String email, String organization) {
        return new ClaudeCli("claude", command -> Optional.of("{\"loggedIn\": true, \"authMethod\": \"" + method
                + "\", \"email\": \"" + email + "\", \"orgId\": \"" + organization + "\"}")).account();
    }
}
