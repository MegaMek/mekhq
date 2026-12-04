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

package mekhq.campaign.unit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.skills.SkillType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * A tech can only mothball or activate a unit at their own place. Choosing a tech who is somewhere else starts
 * nothing and leaves the unit as it was.
 */
class UnitMothballTechPlaceTest {
    private PlayerBase base;
    private Unit locust;
    private Person tech;

    @BeforeEach
    void setUp() {
        PartsScenario scenario = PartsScenario.create();
        Campaign campaign = scenario.getCampaign();
        base = new PlayerBase(new FixedLocation(campaign.getCurrentSystem()));
        campaign.getCampaignLocationManager().addPlayerBase(base);

        locust = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        tech = scenario.withTech(SkillType.EXP_REGULAR);
    }

    @Test
    void aTechWithTheUnitStartsMothballingIt() {
        locust.startMothballing(tech);

        assertSame(tech, locust.getTech());
        assertTrue(locust.isMothballing());
    }

    @Test
    void aTechAtAnotherPlaceCannotMothballTheUnit() {
        tech.setParent(base.getBasePersonnel());

        locust.startMothballing(tech);

        assertNull(locust.getTech());
        assertFalse(locust.isMothballing());
    }

    @Test
    void aTechWithTheUnitStartsActivatingIt() {
        locust.setMothballed(true);

        locust.startActivating(tech);

        assertSame(tech, locust.getTech());
        assertTrue(locust.isMothballing(), "the activation is under way");
    }

    @Test
    void aTechAtAnotherPlaceCannotActivateTheUnit() {
        locust.setMothballed(true);
        tech.setParent(base.getBasePersonnel());

        locust.startActivating(tech);

        assertNull(locust.getTech());
        assertFalse(locust.isMothballing(), "no activation is under way");
        assertTrue(locust.isMothballed());
    }
}
