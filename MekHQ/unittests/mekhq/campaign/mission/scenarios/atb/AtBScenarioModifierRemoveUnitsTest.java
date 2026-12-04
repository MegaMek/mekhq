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
package mekhq.campaign.mission.scenarios.atb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import megamek.common.units.Entity;
import mekhq.campaign.Campaign;
import mekhq.campaign.mission.scenarios.AtBDynamicScenario;
import mekhq.campaign.mission.scenarios.BotForce;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import org.junit.jupiter.api.Test;

/**
 * Covers the floor in {@link AtBScenarioModifierApplicator#removeUnits}. The floor used to count every unit on the
 * side, so in a Mole Hunt the lone, non-removable mole kept the side "above" the floor while Good Intel stripped the
 * entire bodyguard.
 */
class AtBScenarioModifierRemoveUnitsTest {
    private static final int OPPOSING_TEAM = ScenarioForceTemplate.TEAM_IDS.get(ForceAlignment.Opposing.ordinal());

    /**
     * Builds a mocked bot force whose fixed entity list is backed by a real list, so removals are visible.
     */
    private static BotForce botForce(int unitCount) {
        List<Entity> entities = new ArrayList<>();
        for (int unitIndex = 0; unitIndex < unitCount; unitIndex++) {
            entities.add(mock(Entity.class));
        }

        BotForce botForce = mock(BotForce.class);
        when(botForce.getTeam()).thenReturn(OPPOSING_TEAM);
        when(botForce.getFixedEntityList()).thenAnswer(invocation -> Collections.unmodifiableList(entities));
        when(botForce.removeEntity(anyInt())).thenAnswer(invocation -> {
            int index = invocation.getArgument(0);
            entities.remove(index);
            return true;
        });
        return botForce;
    }

    private static ScenarioForceTemplate template(boolean subjectToRandomRemoval) {
        ScenarioForceTemplate template = mock(ScenarioForceTemplate.class);
        when(template.isSubjectToRandomRemoval()).thenReturn(subjectToRandomRemoval);
        return template;
    }

    private static AtBDynamicScenario scenario(Map<BotForce, ScenarioForceTemplate> forcesAndTemplates) {
        List<BotForce> botForces = new ArrayList<>(forcesAndTemplates.keySet());
        AtBDynamicScenario scenario = mock(AtBDynamicScenario.class);
        when(scenario.getNumBots()).thenReturn(botForces.size());
        when(scenario.getBotForce(anyInt())).thenAnswer(invocation -> botForces.get(invocation.getArgument(0)));
        when(scenario.getBotForceTemplates()).thenReturn(forcesAndTemplates);
        return scenario;
    }

    @Test
    void nonRemovableObjectiveDoesNotLetTheLastRemovableUnitGo() {
        BotForce mole = botForce(1);
        BotForce bodyguard = botForce(4);
        Map<BotForce, ScenarioForceTemplate> forces = new HashMap<>();
        forces.put(mole, template(false));
        forces.put(bodyguard, template(true));

        AtBScenarioModifierApplicator.removeUnits(scenario(forces), mock(Campaign.class), ForceAlignment.Opposing, 4);

        assertEquals(1, bodyguard.getFixedEntityList().size());
        assertEquals(1, mole.getFixedEntityList().size());
    }

    @Test
    void removesTheFullCountWhenEnoughRemovableUnitsRemain() {
        BotForce opposingForce = botForce(8);
        Map<BotForce, ScenarioForceTemplate> forces = new HashMap<>();
        forces.put(opposingForce, template(true));

        AtBScenarioModifierApplicator.removeUnits(scenario(forces), mock(Campaign.class), ForceAlignment.Opposing, 4);

        assertEquals(4, opposingForce.getFixedEntityList().size());
    }

    @Test
    void loneRemovableUnitIsKept() {
        BotForce opposingForce = botForce(1);
        Map<BotForce, ScenarioForceTemplate> forces = new HashMap<>();
        forces.put(opposingForce, template(true));

        AtBScenarioModifierApplicator.removeUnits(scenario(forces), mock(Campaign.class), ForceAlignment.Opposing, 4);

        assertEquals(1, opposingForce.getFixedEntityList().size());
    }
}
