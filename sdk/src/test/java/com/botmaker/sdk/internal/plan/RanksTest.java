// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Do;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RanksTest {

    enum Way { TAP_YES, SMS_CODE, BACKUP_CODE, SECURITY_CODE }

    static final class Running {
        List<Way> ways() {
            return List.of();
        }
    }

    private static final Button TAP = click("tap");
    private static final Button SMS = click("sms");
    private static final Button BACKUP = click("backup");

    private static Do choosing() {
        return Do.pressFirst(Running::ways, Way.TAP_YES, TAP).or(Way.SMS_CODE, SMS).or(Way.BACKUP_CODE, BACKUP);
    }

    @Test
    void theWaysComeInTheParametersOrder() {
        List<Do.Way> ranked = Ranks.inOrder(List.of(Way.SMS_CODE, Way.TAP_YES), choosing().ranked().ways());

        assertEquals(List.of(SMS, TAP), ranked.stream().map(Do.Way::input).toList(), "backup is left out");
    }

    @Test
    void aConstantNoWayHasIsSkippedAndOneNamedTwiceComesOnce() {
        List<Do.Way> ranked = Ranks.inOrder(List.of(Way.SECURITY_CODE, Way.BACKUP_CODE, Way.BACKUP_CODE),
                choosing().ranked().ways());

        assertEquals(List.of(BACKUP), ranked.stream().map(Do.Way::input).toList());
    }

    @Test
    void aValueThatIsNoListRanksNothing() {
        assertTrue(Ranks.inOrder(null, choosing().ranked().ways()).isEmpty());
        assertTrue(Ranks.inOrder(Way.TAP_YES, choosing().ranked().ways()).isEmpty());
    }

    @Test
    void aWayTheScreenStaysForCutsTheWaysRankedAfterIt() {
        Do leaving = Do.pressFirst(Running::ways, Way.SMS_CODE, SMS).or(Way.BACKUP_CODE, BACKUP)
                .staysFor(Way.TAP_YES);

        assertEquals(List.of(), Ranks.before(List.of(Way.TAP_YES, Way.SMS_CODE), leaving.ranked()),
                "tap Yes first: the screen is the way, nothing pressed");
        assertEquals(List.of(SMS), Ranks.before(List.of(Way.SMS_CODE, Way.TAP_YES, Way.BACKUP_CODE),
                leaving.ranked()).stream().map(Do.Way::input).toList());
        assertEquals(List.of(BACKUP, SMS), Ranks.before(List.of(Way.BACKUP_CODE, Way.SMS_CODE),
                leaving.ranked()).stream().map(Do.Way::input).toList(), "left out of the order, it stops nothing");
        assertEquals(List.of(Way.TAP_YES), leaving.staysFor(Way.TAP_YES).ranked().stays(), "named once");
        assertThrows(IllegalStateException.class, () -> Do.press(TAP).staysFor(Way.TAP_YES));
    }

    @Test
    void aRankedPressIsTheFirstWaysInputAndKeepsItsWaysThroughItsLinks() {
        Do action = choosing().first().onSight();

        assertSame(TAP, action.input());
        assertEquals(3, action.ranked().ways().size());
        assertTrue(action.isFirst());
        assertThrows(IllegalStateException.class, () -> Do.press(TAP).or(Way.SMS_CODE, SMS));
    }
}
