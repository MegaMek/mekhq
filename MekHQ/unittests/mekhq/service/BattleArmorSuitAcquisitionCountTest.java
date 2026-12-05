/*
 * Copyright (C) 2026 The MegaMek Team. All Rights Reserved.
 *
 * This file is part of MekHQ.
 *
 * MekHQ is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MekHQ is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: The MegaMek organization is a non-profit group of volunteers
 * creating free software for the BattleTech community.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MekHQ was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package mekhq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import mekhq.campaign.Campaign;
import mekhq.campaign.parts.BattleArmorSuit;
import mekhq.campaign.parts.missing.MissingBattleArmorSuit;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * The parts acquisition dialog (also opened as the Parts Needed Report) counts a bought battle armor suit on its way
 * as in transit, as the repair bay does (issue #11371).
 */
class BattleArmorSuitAcquisitionCountTest {
    private static final int TRANSIT_DAYS = 5;

    private final PartsScenario scenario = PartsScenario.create();

    private MissingBattleArmorSuit destroyOneSuit(UnitFixture fixture) {
        Unit squad = scenario.withUnit(fixture);
        BattleArmorSuit suit = PartsScenario.unitParts(squad, BattleArmorSuit.class).getFirst();
        suit.remove(false);
        return PartsScenario.unitParts(squad, MissingBattleArmorSuit.class).getFirst();
    }

    private int countInTransitForDialog(MissingBattleArmorSuit missingSuit) {
        Campaign campaign = scenario.getCampaign();
        return PartsAcquisitionService.countInTransit(missingSuit,
              campaign.getPartInventory(missingSuit.getAcquisitionPart()));
    }

    private void assertBoughtSuitInTransit(UnitFixture fixture) {
        MissingBattleArmorSuit missingSuit = destroyOneSuit(fixture);

        scenario.getCampaign().getQuartermaster().addPart(missingSuit.getNewPart(), TRANSIT_DAYS, true);

        assertEquals(1, countInTransitForDialog(missingSuit), fixture.name());
    }

    @Test
    void anInnerSphereSuitOnItsWayIsInTransit() {
        assertBoughtSuitInTransit(UnitFixture.IS_STANDARD_BATTLE_ARMOR_LASER);
    }

    @Test
    void anElementalSuitOnItsWayIsInTransit() {
        assertBoughtSuitInTransit(UnitFixture.ELEMENTAL_BATTLE_ARMOR_LASER);
    }

    @Test
    void aSuitThatHasArrivedIsNotInTransit() {
        MissingBattleArmorSuit missingSuit = destroyOneSuit(UnitFixture.IS_STANDARD_BATTLE_ARMOR_LASER);

        scenario.getCampaign().getQuartermaster().addPart(missingSuit.getNewPart(), 0, true);

        assertEquals(0, countInTransitForDialog(missingSuit));
    }

    @Test
    void noSuitBoughtIsNoneInTransit() {
        MissingBattleArmorSuit missingSuit = destroyOneSuit(UnitFixture.IS_STANDARD_BATTLE_ARMOR_LASER);

        assertEquals(0, countInTransitForDialog(missingSuit));
    }
}
