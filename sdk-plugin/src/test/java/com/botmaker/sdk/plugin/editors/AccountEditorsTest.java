// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.plugin.emulator.SdkPools;
import com.botmaker.sdk.plugin.emulator.host.MemoryHost;
import javafx.scene.control.MenuItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the two account pills offer besides no account. */
class AccountEditorsTest {

    /** A pill over a book that cannot be read says so in one line nobody can pick, never an empty list. */
    @Test
    void aBookThatCannotBeReadIsOneDisabledItem() {
        StudioServices services = MemoryHost.withUnreadableBook();
        for (List<MenuItem> items : List.of(
                AccountEditors.offered(() -> SdkPools.accounts(services), each -> new MenuItem("an account")),
                AccountEditors.offered(() -> AccountEditors.googleOffered(services), each -> new MenuItem("one")))) {
            assertEquals(1, items.size());
            assertTrue(items.getFirst().isDisable());
            assertTrue(items.getFirst().getText().startsWith("This PC's account book could not be read"));
        }
    }

    @Test
    void eachAccountIsAnItemInTheBooksOrder() {
        List<MenuItem> items = AccountEditors.offered(() -> List.of("a", "b"), MenuItem::new);

        assertEquals(List.of("a", "b"), items.stream().map(MenuItem::getText).toList());
        assertFalse(items.getFirst().isDisable());
    }
}
