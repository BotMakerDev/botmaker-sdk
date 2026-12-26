// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.accounts;

import com.botmaker.shared.emulator.config.AccountRecord;
import javafx.beans.value.ObservableValue;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.stage.Window;

import java.util.function.Consumer;

/**
 * An account's note, edited in place in the Accounts window: written when Enter is pressed, the focus moves to another
 * control or the window closes, if it changed; the window alone losing the focus (another window, a dialog) writes
 * nothing.
 */
final class NoteEdit {

    private final AccountRecord account;
    private final Consumer<AccountRecord> write;
    private final TextField field;
    /** Whether the field's window is showing; held here, for a binding lives as long as something holds it. */
    private final ObservableValue<Boolean> windowShowing;
    /** The note as last written or read: a commit writes only what differs from it. */
    private String written;

    /** {@code write} is given the account with its new note, and nothing else of it. */
    NoteEdit(AccountRecord account, Consumer<AccountRecord> write) {
        this.account = account;
        this.write = write;
        written = account.note();
        field = new TextField(written);
        field.setPromptText("No note");
        field.setOnAction(e -> commit());
        field.focusedProperty().addListener((o, was, now) -> {
            // still the scene's focus owner: only the window lost the focus
            if (!now && (field.getScene() == null || field.getScene().getFocusOwner() != field)) commit();
        });
        windowShowing = field.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty);
        windowShowing.addListener((o, was, now) -> {
            // null once the field is out of its window, as when another account is shown
            if (Boolean.FALSE.equals(now)) commit();
        });
    }

    TextField field() {
        return field;
    }

    AccountRecord.Key key() {
        return account.key();
    }

    /** The note as the book now has it; what is being typed stays. */
    void reread(String note) {
        boolean typing = !field.getText().strip().equals(written);
        written = note;
        if (!typing) field.setText(note);
    }

    private void commit() {
        String typed = field.getText().strip();
        if (typed.equals(written)) return;
        written = typed;
        write.accept(new AccountRecord(account.kind(), account.name(), typed));
    }
}
