// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.accounts;

import com.botmaker.plugin.toolkit.Styles;
import com.botmaker.plugin.api.StyleClasses;
import com.botmaker.sdk.plugin.emulator.AccountPool;
import com.botmaker.sdk.plugin.emulator.window.Look;
import com.botmaker.sdk.plugin.emulator.worlds.Worlds;
import com.botmaker.shared.emulator.config.AccountRecord;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The Accounts window's side panel for a launch target's account (run-places phase 7d, layout B): its name, what it
 * signs in with (a pick of the book), where it plays (a pick of this PC's places), its note and its password. A new
 * account is the same panel with nothing filled and <i>Add</i> for <i>Save</i>. It writes nothing itself: the window
 * does what its actions ask.
 */
final class LaunchTargetPanel {

    private LaunchTargetPanel() {}

    /** What Add or Save asks: {@code next} in place of the account {@code was} keys, {@code null} for a new one. */
    record Edit(AccountRecord.Key was, AccountRecord next) {}

    /** What the panel's buttons ask of the window: {@code link} takes the other target to link. */
    record Actions(Consumer<Edit> save, Runnable setPassword, Runnable forgetPassword, Runnable remove,
                   Consumer<String> link, Runnable unlink) {}

    /** The panel, and what its fields hold when asked. */
    record Form(VBox node, Supplier<Draft> draft) {}

    /** What the fields hold: a blank name is typed as such, {@code signsInWith}'s name only its prompt. */
    record Values(String name, Optional<AccountRecord.Key> signsInWith, String playsAt, String note) {

        /** The account's, or a new one's for null. */
        static Values of(AccountRecord account) {
            return account == null ? new Values("", Optional.empty(), "", "")
                    : new Values(account.name(), account.signsInWith(), account.playsAt(), account.note());
        }
    }

    /** The fields as filled from the book, and as they are now: what a panel drawn again starts from. */
    record Draft(Values read, Values typed) {

        /** {@code fresh}, with every field the user changed as they left it. */
        Values over(Values fresh) {
            return new Values(kept(Values::name, fresh), kept(Values::signsInWith, fresh), kept(Values::playsAt, fresh),
                    kept(Values::note, fresh));
        }

        private <T> T kept(Function<Values, T> field, Values fresh) {
            T now = field.apply(typed);
            return now.equals(field.apply(read)) ? field.apply(fresh) : now;
        }
    }

    /** The target's world and the other launch targets it may be linked to. */
    record World(Worlds.World world, List<String> others) {}

    /** The launch targets but {@code target}: the book's and the open bot's, each once, in that order. */
    static List<String> otherTargets(String target, List<AccountRecord> book, List<String> botTargets) {
        Set<String> out = new LinkedHashSet<>();
        book.stream().filter(account -> account.kind() == AccountRecord.Kind.LAUNCH_TARGET)
                .map(AccountRecord::target).forEach(out::add);
        out.addAll(botTargets);
        out.remove(target);
        out.remove("");
        return List.copyOf(out);
    }

    /**
     * The panel for {@code row}'s account of {@code target}, or for a new one when {@code row} is null.
     *
     * @param warning what the list's ⚠ says of the row, shown above the links
     * @param world   the target's world, shown below the account
     * @param typed   what the fields of the panel this one replaces held, when it was of the same account
     */
    static Form of(String target, AccountsListModel.Row row, List<AccountRecord> book, AccountPool.Pc pc,
                   Optional<String> warning, World world, Optional<Draft> typed, Actions actions) {
        AccountRecord account = row == null ? null : row.account();
        AccountRecord.Key was = account == null ? null : account.key();
        Values read = Values.of(account);
        Values shown = typed.map(draft -> draft.over(read)).orElse(read);
        VBox panel = new VBox(6);

        panel.getChildren().add(account == null ? Look.heading("New account", null)
                : Look.heading(account.name(), Look.avatar(account.name(), account.key().name())));
        panel.getChildren().add(Look.muted("An account of " + target));
        warning.ifPresent(words -> {
            Label warned = Look.line("⚠ " + words);
            warned.setWrapText(true);
            warned.getStyleClass().add("em-warning-text");
            panel.getChildren().add(warned);
        });

        TextField name = new TextField(shown.name());
        name.setId("lt-name");
        Label refused = Styles.on(new Label(), StyleClasses.MUTED_TEXT);
        refused.setWrapText(true);

        ComboBox<Optional<AccountRecord.Key>> signsInWith = new ComboBox<>();
        signsInWith.setId("lt-signs-in-with");
        signsInWith.getItems().setAll(AccountsListModel.signInChoices(book, read.signsInWith()));
        // an account picked that has left the book since is no choice any more
        signsInWith.setValue(signsInWith.getItems().contains(shown.signsInWith()) ? shown.signsInWith()
                : read.signsInWith());
        cells(signsInWith, key -> key.map(one -> one.name() + " (" + one.kind().displayName() + ")")
                .orElse("No account"));
        signsInWith.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> playsAt = new ComboBox<>();
        playsAt.setId("lt-plays-at");
        playsAt.getItems().setAll(AccountsListModel.placeChoices(pc, shown.playsAt()));
        playsAt.setValue(shown.playsAt());
        cells(playsAt, AccountsListModel::playsAtText);
        playsAt.setMaxWidth(Double.MAX_VALUE);

        TextField note = new TextField(shown.note());
        note.setId("lt-note");
        note.setPromptText("Optional");

        Button save = new Button(account == null ? "Add" : "Save");
        save.setId("lt-save");
        save.setDefaultButton(true);
        Supplier<Optional<AccountRecord.Key>> picked = () ->
                signsInWith.getValue() == null ? Optional.empty() : signsInWith.getValue();
        Supplier<String> at = () -> playsAt.getValue() == null ? "" : playsAt.getValue();
        Supplier<String> saidName = () -> AccountsListModel.name(name.getText(), picked.get());
        VBox passwordPart = new VBox(6);
        passwordPart.setId("lt-password-part");
        boolean kept = row != null && row.password() == AccountsListModel.Password.KEPT;
        Runnable check = () -> {
            Optional<String> why = AccountsListModel.nameRefused(target, saidName.get(), was, book);
            refused.setText(why.orElse(""));
            save.setDisable(why.isPresent());
            name.setPromptText(picked.get().map(signIn -> "Blank: " + signIn.name()).orElse("The name it logs in as"));
            // a game that logs in with Google has no password of its own; one kept already stays to forget
            boolean own = picked.get().isEmpty() || kept;
            passwordPart.setVisible(own);
            passwordPart.setManaged(own);
        };
        name.textProperty().addListener((o, before, now) -> check.run());
        signsInWith.valueProperty().addListener((o, before, now) -> check.run());
        check.run();
        save.setOnAction(e -> {
            if (AccountsListModel.nameRefused(target, saidName.get(), was, book).isPresent()) return;
            actions.save().accept(new Edit(was, AccountRecord.ofLaunchTarget(target, saidName.get(), note.getText())
                    .withSignsInWith(picked.get())
                    .withPlaysAt(at.get())));
        });

        panel.getChildren().addAll(Look.cap("Name"), name, refused,
                Look.cap("Signs in with"), signsInWith,
                Look.muted("The Google, Facebook or mail account of the book it signs in to the game with; a blank"
                        + " name is that account's."),
                Look.cap("Plays at"), playsAt,
                Look.muted("Several runs at once deal it to a run at this place; any free place for none."),
                Look.cap("Note"), note);

        if (row != null) {
            HBox password = new HBox(6, Look.pill(row.password().pill()));
            password.setAlignment(Pos.CENTER_LEFT);
            Button set = new Button(row.password() == AccountsListModel.Password.KEPT ? "Replace…" : "Set password…");
            set.setId("lt-password");
            set.setOnAction(e -> actions.setPassword().run());
            password.getChildren().add(set);
            if (row.password() == AccountsListModel.Password.KEPT) {
                Button forget = new Button("Forget");
                forget.setOnAction(e -> actions.forgetPassword().run());
                password.getChildren().add(forget);
            }
            passwordPart.getChildren().addAll(Look.cap("Password"), password, Look.muted(row.password().words(true)));
            panel.getChildren().add(passwordPart);
        }

        HBox buttons = new HBox(6, save);
        if (row != null && row.removable()) {
            Button remove = new Button("Remove");
            remove.setOnAction(e -> actions.remove().run());
            buttons.getChildren().add(remove);
        }
        panel.getChildren().add(buttons);
        panel.getChildren().addAll(worldPart(target, world, actions));
        return new Form(panel, () -> new Draft(read, new Values(name.getText(), picked.get(), at.get(),
                note.getText())));
    }

    /**
     * The World part: the targets that share this one's accounts and data, a pick of another to link, and Unlink for a
     * world of several (plan {@code 2026-12-04-params-variants.md} phase 5d).
     */
    private static List<Node> worldPart(String target, World world, Actions actions) {
        List<String> shared = world.world().targets().stream().filter(each -> !each.equals(target)).toList();
        Label with = Look.line(shared.isEmpty() ? "Its own world" : "Shares its world with " + String.join(", ", shared));
        with.setId("lt-world");
        with.setWrapText(true);

        ComboBox<String> other = new ComboBox<>();
        other.setId("lt-world-other");
        other.getItems().setAll(world.others().stream().filter(each -> !shared.contains(each)).toList());
        other.setPromptText("Another launch target");
        other.setMaxWidth(Double.MAX_VALUE);
        Button link = new Button("Link");
        link.setId("lt-world-link");
        link.disableProperty().bind(other.valueProperty().isNull());
        link.setOnAction(e -> actions.link().accept(other.getValue()));
        HBox linking = new HBox(6, other, link);
        linking.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(other, Priority.ALWAYS);
        if (!shared.isEmpty()) {
            Button unlink = new Button("Unlink");
            unlink.setId("lt-world-unlink");
            unlink.setOnAction(e -> actions.unlink().run());
            linking.getChildren().add(unlink);
        }
        return List.of(Look.cap("World"), with, linking,
                Look.muted("Linked launch targets share accounts and what runs learn of the game, and one session of"
                        + " the world admits " + world.world().capacity() + " run" + (world.world().capacity() == 1 ? ""
                        : "s") + " at a time."));
    }

    private static <T> void cells(ComboBox<T> pick, Function<T, String> said) {
        pick.setCellFactory(list -> cell(said));
        pick.setButtonCell(cell(said));
    }

    private static <T> ListCell<T> cell(Function<T, String> said) {
        return new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : said.apply(item));
            }
        };
    }
}
