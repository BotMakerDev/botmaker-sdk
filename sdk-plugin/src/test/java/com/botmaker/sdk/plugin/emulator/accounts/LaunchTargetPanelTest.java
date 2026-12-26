// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.accounts;

import com.botmaker.sdk.plugin.emulator.AccountPool;
import com.botmaker.sdk.plugin.emulator.host.HostWorlds;
import com.botmaker.sdk.plugin.emulator.worlds.Worlds;
import com.botmaker.shared.emulator.config.AccountRecord;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Accounts window's side panel for a launch target's account, headless: an Add and an edit (run-places 7d). */
class LaunchTargetPanelTest extends ApplicationTest {

    static {
        // Read when the toolkit starts, so before ApplicationTest starts it: no display needed.
        System.setProperty("testfx.robot", "glass");
        System.setProperty("testfx.headless", "true");
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.text", "t2k");
        System.setProperty("java.awt.headless", "true");
    }

    private static final String GAME = "emu-app:com.game";
    private static final AccountRecord GOOGLE = new AccountRecord(AccountRecord.Kind.GOOGLE, "main@gmail.com");
    private static final AccountRecord MAIN = AccountRecord.ofLaunchTarget(GAME, "main", "farm");
    private static final List<AccountRecord> BOOK = List.of(GOOGLE, MAIN);
    private static final AccountPool.Pc PC = new AccountPool.Pc(Set.of("MEmu_1"), Map.of());

    private final List<LaunchTargetPanel.Edit> saved = new ArrayList<>();
    private StackPane root;

    @Override
    public void start(Stage stage) {
        root = new StackPane();
        stage.setScene(new Scene(root, 320, 640));
        stage.show();
    }

    private final List<String> linked = new ArrayList<>();

    private LaunchTargetPanel.Form form;

    private void show(AccountsListModel.Row row) {
        show(row, BOOK, Optional.empty());
    }

    private void show(AccountsListModel.Row row, List<AccountRecord> book, Optional<LaunchTargetPanel.Draft> before) {
        LaunchTargetPanel.World world = new LaunchTargetPanel.World(Worlds.of(HostWorlds.none(), GAME),
                LaunchTargetPanel.otherTargets(GAME, BOOK, List.of(GAME, "pc-app:game.exe")));
        interact(() -> {
            form = LaunchTargetPanel.of(GAME, row, book, PC, Optional.empty(), world, before,
                    new LaunchTargetPanel.Actions(saved::add, () -> {}, () -> {}, () -> {}, linked::add, () -> {}));
            root.getChildren().setAll(form.node());
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void linkAsksForTheTargetPicked() {
        show(null);
        Button link = lookup("#lt-world-link").queryButton();
        assertTrue(link.isDisabled(), "no target picked yet");
        assertTrue(lookup("#lt-world-unlink").tryQuery().isEmpty(), "a world of one has nothing to unlink");
        ComboBox<String> other = lookup("#lt-world-other").query();
        assertFalse(other.getItems().contains(GAME), "never the target itself");
        interact(() -> other.setValue("pc-app:game.exe"));
        clickOn(link);

        assertEquals(List.of("pc-app:game.exe"), linked);
    }

    @Test
    void addKeepsTheNameTypedWithThePlacePickedAndNothingBeforeAName() {
        show(null);
        Button add = lookup("#lt-save").queryButton();
        assertTrue(add.isDisabled(), "no name yet");
        clickOn("#lt-name").write("alt");
        ComboBox<String> playsAt = lookup("#lt-plays-at").query();
        interact(() -> playsAt.setValue("this-pc/android/MEmu_1"));
        clickOn(add);

        assertEquals(1, saved.size());
        assertNull(saved.getFirst().was());
        AccountRecord next = saved.getFirst().next();
        assertEquals(new AccountRecord.Key(AccountRecord.Kind.LAUNCH_TARGET, GAME, "alt"), next.key());
        assertEquals("this-pc/android/MEmu_1", next.playsAt());
        assertEquals(Optional.empty(), next.signsInWith());
    }

    @Test
    void anAccountThatSignsInWithGoogleNeedsNoNameAndNoPassword() {
        show(null);
        ComboBox<Optional<AccountRecord.Key>> signsInWith = lookup("#lt-signs-in-with").query();
        interact(() -> signsInWith.setValue(Optional.of(GOOGLE.key())));
        Button add = lookup("#lt-save").queryButton();
        assertFalse(add.isDisabled(), "the Google account names it");
        clickOn(add);
        assertEquals(new AccountRecord.Key(AccountRecord.Kind.LAUNCH_TARGET, GAME, "main@gmail.com"),
                saved.getFirst().next().key());

        AccountRecord linked = AccountRecord.ofLaunchTarget(GAME, "main@gmail.com", "")
                .withSignsInWith(Optional.of(GOOGLE.key()));
        show(AccountsListModel.rows(List.of(GOOGLE, linked), Map.of(), Set.of(), Set.of()).stream()
                .filter(row -> row.account().equals(linked)).findFirst().orElseThrow());
        assertFalse(lookup("#lt-password-part").query().isVisible(), "Google holds its password");
        interact(() -> lookup("#lt-signs-in-with").<ComboBox<Optional<AccountRecord.Key>>>query()
                .setValue(Optional.empty()));
        assertTrue(lookup("#lt-password-part").query().isVisible(), "its own login has one");
    }

    @Test
    void saveKeepsTheEditOfAnAccountInPlaceOfItsKey() {
        show(AccountsListModel.rows(BOOK, Map.of(), Set.of(), Set.of()).stream()
                .filter(row -> row.account().equals(MAIN)).findFirst().orElseThrow());
        ComboBox<Optional<AccountRecord.Key>> signsInWith = lookup("#lt-signs-in-with").query();
        interact(() -> signsInWith.setValue(Optional.of(GOOGLE.key())));
        TextField name = lookup("#lt-name").query();
        interact(() -> name.setText("main2"));
        clickOn("#lt-save");

        assertEquals(1, saved.size());
        assertEquals(MAIN.key(), saved.getFirst().was());
        assertEquals("main2", saved.getFirst().next().name());
        assertEquals("farm", saved.getFirst().next().note(), "the note kept");
        assertEquals(Optional.of(GOOGLE.key()), saved.getFirst().next().signsInWith());

        interact(() -> {
            signsInWith.setValue(Optional.empty());
            name.setText("");
        });
        assertTrue(lookup("#lt-save").queryButton().isDisabled(), "blank, with nothing to sign in with");
    }

    private static AccountsListModel.Row row(AccountRecord account, List<AccountRecord> book, Set<String> kept) {
        return AccountsListModel.rows(book, Map.of(), Set.of(), kept).stream()
                .filter(row -> row.account().equals(account)).findFirst().orElseThrow();
    }

    @Test
    void thePanelDrawnAgainForAPasswordKeepsWhatWasTyped() {
        show(row(MAIN, BOOK, Set.of()));
        interact(() -> {
            lookup("#lt-name").<TextField>query().setText("typed");
            lookup("#lt-signs-in-with").<ComboBox<Optional<AccountRecord.Key>>>query()
                    .setValue(Optional.of(GOOGLE.key()));
            lookup("#lt-plays-at").<ComboBox<String>>query().setValue("this-pc/android/MEmu_1");
        });

        // the password is kept, and the book has another note now
        AccountRecord noted = AccountRecord.ofLaunchTarget(GAME, "main", "from the book");
        List<AccountRecord> book = List.of(GOOGLE, noted);
        show(row(noted, book, Set.of(AccountsListModel.secret(noted).key())), book, Optional.of(form.draft().get()));

        assertEquals("Replace…", lookup("#lt-password").queryButton().getText());
        assertEquals("typed", lookup("#lt-name").<TextField>query().getText());
        assertEquals("from the book", lookup("#lt-note").<TextField>query().getText(), "not typed: the book's");
        clickOn("#lt-save");
        assertEquals(MAIN.key(), saved.getFirst().was());
        assertEquals("typed", saved.getFirst().next().name());
        assertEquals(Optional.of(GOOGLE.key()), saved.getFirst().next().signsInWith());
        assertEquals("this-pc/android/MEmu_1", saved.getFirst().next().playsAt());
    }

    @Test
    void anAccountPickedThatLeftTheBookIsNotKept() {
        show(row(MAIN, BOOK, Set.of()));
        interact(() -> lookup("#lt-signs-in-with").<ComboBox<Optional<AccountRecord.Key>>>query()
                .setValue(Optional.of(GOOGLE.key())));
        List<AccountRecord> book = List.of(MAIN);
        show(row(MAIN, book, Set.of()), book, Optional.of(form.draft().get()));
        assertEquals(Optional.empty(),
                lookup("#lt-signs-in-with").<ComboBox<Optional<AccountRecord.Key>>>query().getValue());
    }
}
