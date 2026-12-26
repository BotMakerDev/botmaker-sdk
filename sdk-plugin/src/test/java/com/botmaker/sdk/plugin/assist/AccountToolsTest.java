// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.sdk.plugin.emulator.host.HostBook;
import com.botmaker.sdk.plugin.emulator.host.MemoryHost;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.config.AccountRecord.Verification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The assistant's account book tool: what the Accounts window does but a secret, by the refs list names. */
class AccountToolsTest {

    @TempDir
    Path state;

    private final MemoryHost host = new MemoryHost();

    private HostBook book() {
        return new HostBook(host.services(), state, Optional::empty);
    }

    private static String text(AgentReply reply) {
        return reply.parts().getFirst().text();
    }

    private static List<String> names(HostBook book) throws IOException {
        return book.kept().stream().map(AccountRecord::name).toList();
    }

    private AgentReply act(AccountTools.Action action) {
        return AccountTools.act(action, book(), Set.of());
    }

    @Test
    void removeLeavesWhatAConfigurationListsAndWhatMayHaveAPasswordToTheWindow() throws IOException {
        act(new AccountTools.Add("mail", "farm@example.com", null, null));
        act(new AccountTools.Add("google", "alt@example.com", null, null));
        AccountRecord.Key listed = new AccountRecord.Key(AccountRecord.Kind.MAIL, "farm@example.com");
        assertTrue(AccountTools.act(new AccountTools.Remove("farm@example.com"), book(), Set.of(listed)).isRefused());
        assertTrue(act(new AccountTools.Remove("alt@example.com")).isRefused(), "a Google account's password");
        assertEquals(List.of("farm@example.com", "alt@example.com"), names(book()));
    }

    @Test
    void removeIsRefusedForAnAccountAnotherSignsInWith() throws IOException {
        act(new AccountTools.Add("mail", "farm@example.com", null, null));
        act(new AccountTools.Add("launch-target", "main", null, "emu-app:com.game"));
        assertFalse(act(new AccountTools.Link("main", "farm@example.com", null)).isRefused());
        AgentReply refused = act(new AccountTools.Remove("farm@example.com"));
        assertTrue(refused.isRefused());
        assertTrue(text(refused).startsWith("launch-target:emu-app:com.game/main signs in with mail:farm@example.com"),
                text(refused));
        assertFalse(act(new AccountTools.Link("main", null, null)).isRefused());
        assertFalse(act(new AccountTools.Remove("farm@example.com")).isRefused());
        assertEquals(List.of("main"), names(book()));
    }

    @Test
    void aliasesAndVerificationAreAGoogleAccountsOnlyAndNoOpOrBlankIsRefused() {
        act(new AccountTools.Add("facebook", "player", null, null));
        act(new AccountTools.Add("google", "farm@example.com", null, null));
        assertTrue(act(new AccountTools.Alias("player", "other@example.com")).isRefused());
        assertTrue(act(new AccountTools.Verify("player", "code")).isRefused());
        assertTrue(act(new AccountTools.Alias("farm@example.com", "farm@example.com")).isRefused(), "its own name");
        assertTrue(act(new AccountTools.Unalias("farm@example.com", "never@example.com")).isRefused());
        assertTrue(act(new AccountTools.Verify("farm@example.com", " ")).isRefused(), "blank resets nothing");
    }

    @Test
    void dealKeepsAnAccountFromRunsAndListSaysSo() throws IOException {
        act(new AccountTools.Add("google", "own@example.com", null, null));
        assertFalse(act(new AccountTools.Deal("own@example.com", false)).isRefused());
        assertTrue(book().kept().getFirst().neverDealt());
        assertTrue(text(act(new AccountTools.List())).contains("never dealt"));
        assertTrue(act(new AccountTools.Deal("own@example.com", null)).isRefused());
        assertFalse(act(new AccountTools.Deal("own@example.com", true)).isRefused());
        assertFalse(book().kept().getFirst().neverDealt());
    }

    @Test
    void linkRefusesAPlaceThisBotMakerDoesNotRead() {
        act(new AccountTools.Add("launch-target", "player1", null, "emu-app:com.game"));
        assertTrue(act(new AccountTools.Link("player1", null, "this-pc/androdi/MEmu_1")).isRefused());
    }

    @Test
    void listNamesEachAccountByTheRefTheOtherActionsTake() {
        act(new AccountTools.Add("google", "farm@example.com", "farm", null));
        act(new AccountTools.Add("launch-target", "player1", null, "emu-app:com.game"));
        AgentReply listed = act(new AccountTools.List());
        assertFalse(listed.isRefused());
        assertTrue(text(listed).contains("google:farm@example.com"), text(listed));
        assertTrue(text(listed).contains("launch-target:emu-app:com.game/player1"), text(listed));
        assertTrue(text(listed).contains("farm"), "its note");
    }

    @Test
    void firstTakesAPlainAddressAndPutsItsAccountAtTheTop() throws IOException {
        act(new AccountTools.Add("google", "farm@example.com", null, null));
        act(new AccountTools.Add("google", "alt@example.com", null, null));
        AgentReply moved = act(new AccountTools.First("alt@example.com"));
        assertFalse(moved.isRefused(), text(moved));
        assertEquals(List.of("alt@example.com", "farm@example.com"), names(book()));
    }

    @Test
    void addRefusesAKindItDoesNotKnowAndALaunchTargetsAccountWithoutItsTarget() throws IOException {
        assertTrue(act(new AccountTools.Add("steam", "player", null, null)).isRefused());
        assertTrue(act(new AccountTools.Add("launch-target", "player", null, null)).isRefused());
        assertEquals(List.of(), names(book()));
    }

    @Test
    void aNameTwoAccountsShareIsRefusedWithTheirRefs() {
        act(new AccountTools.Add("google", "same", null, null));
        act(new AccountTools.Add("facebook", "same", null, null));
        AgentReply refused = act(new AccountTools.Remove("same"));
        assertTrue(refused.isRefused());
        assertTrue(text(refused).contains("google:same") && text(refused).contains("facebook:same"), text(refused));
        assertFalse(act(new AccountTools.Remove("facebook:same")).isRefused());
    }

    @Test
    void verifyTakesAMethodByIdAndRefusesOneItDoesNotKnow() throws IOException {
        act(new AccountTools.Add("google", "farm@example.com", null, null));
        assertFalse(act(new AccountTools.Verify("farm@example.com", "code")).isRefused());
        assertEquals(Verification.CODE, book().kept().getFirst().verify());
        assertTrue(act(new AccountTools.Verify("farm@example.com", "carrier-pigeon")).isRefused());
    }

    @Test
    void anAliasIsRecordedAndTakenOff() throws IOException {
        act(new AccountTools.Add("google", "farm@example.com", null, null));
        assertFalse(act(new AccountTools.Alias("farm@example.com", "farm@googlemail.com")).isRefused());
        assertEquals(List.of("farm@googlemail.com"), book().kept().getFirst().aliases());
        assertFalse(act(new AccountTools.Unalias("farm@example.com", "farm@googlemail.com")).isRefused());
        assertEquals(List.of(), book().kept().getFirst().aliases());
    }

    @Test
    void aLaunchTargetsAccountIsLinkedToTheGoogleAccountItSignsInWith() throws IOException {
        act(new AccountTools.Add("google", "farm@example.com", null, null));
        act(new AccountTools.Add("launch-target", "player1", null, "emu-app:com.game"));
        AgentReply linked = act(new AccountTools.Link("player1", "farm@example.com", "this-pc/android/MEmu_1"));
        assertFalse(linked.isRefused(), text(linked));
        AccountRecord player = book().kept().stream().filter(a -> a.name().equals("player1")).findFirst().orElseThrow();
        assertEquals(Optional.of(new AccountRecord.Key(AccountRecord.Kind.GOOGLE, "farm@example.com")),
                player.signsInWith());
        assertEquals("this-pc/android/MEmu_1", player.playsAt());
        assertTrue(act(new AccountTools.Link("farm@example.com", null, null)).isRefused(),
                "only a launch target's account is linked");
    }
}
