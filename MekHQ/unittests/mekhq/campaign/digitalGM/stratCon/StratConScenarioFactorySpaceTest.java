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
package mekhq.campaign.digitalGM.stratCon;

import static megamek.common.units.UnitType.AEROSPACE_FIGHTER;
import static megamek.common.units.UnitType.CONV_FIGHTER;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mekhq.campaign.mission.scenarios.ScenarioMapParameters.MapLocation;
import mekhq.campaign.mission.scenarios.ScenarioTemplate;
import org.junit.jupiter.api.Test;

/**
 * Tests that {@link StratConScenarioFactory#getRandomScenario(int, boolean, boolean, java.util.Set)} never hands a
 * conventional fighter force a space scenario, while aerospace fighters still get them. Reads the shipped scenario
 * templates.
 */
class StratConScenarioFactorySpaceTest {
    // Roughly a third of the aerospace templates are set in space, so this many draws all but guarantees one is seen
    private static final int DRAW_COUNT = 300;

    @Test
    void conventionalFightersNeverGetSpaceScenarios() {
        for (int draw = 0; draw < DRAW_COUNT; draw++) {
            ScenarioTemplate template = StratConScenarioFactory.getRandomScenario(CONV_FIGHTER, false, false, null);

            assertNotNull(template);
            assertNotEquals(MapLocation.Space, template.mapParameters.getMapLocation(), template.name);
        }
    }

    @Test
    void conventionalFightersNeverGetSpaceAmbushes() {
        for (int draw = 0; draw < DRAW_COUNT; draw++) {
            ScenarioTemplate template = StratConScenarioFactory.getRandomScenario(CONV_FIGHTER, true, false, null);

            if (template != null) {
                assertNotEquals(MapLocation.Space, template.mapParameters.getMapLocation(), template.name);
            }
        }
    }

    @Test
    void aerospaceFightersStillGetSpaceScenarios() {
        boolean sawSpaceScenario = false;
        for (int draw = 0; (draw < DRAW_COUNT) && !sawSpaceScenario; draw++) {
            ScenarioTemplate template = StratConScenarioFactory.getRandomScenario(AEROSPACE_FIGHTER,
                  false,
                  false,
                  null);

            assertNotNull(template);
            sawSpaceScenario = template.mapParameters.getMapLocation() == MapLocation.Space;
        }

        assertTrue(sawSpaceScenario);
    }
}
