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
package mekhq.campaign.mission.scenarios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import megamek.common.OffBoardDirection;
import mekhq.campaign.ResolveScenarioTracker;
import mekhq.campaign.force.Formation;
import mekhq.campaign.mission.scenarios.ObjectiveEffect.ObjectiveEffectType;
import mekhq.campaign.mission.scenarios.ScenarioObjective.ObjectiveCriterion;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

class ScenarioObjectiveProcessorTest {
    private final ScenarioObjectiveProcessor processor = new ScenarioObjectiveProcessor();
    private final ResolveScenarioTracker tracker = mock(ResolveScenarioTracker.class);
    private final Scenario battle = new Scenario("Supply Convoy Interdiction");
    private final ScenarioObjective objective = new ScenarioObjective();
    private Unit lead;
    private Unit trailer;

    @BeforeEach
    void setUpConvoy() {
        PartsScenario scenario = PartsScenario.create();
        Formation convoy = new Formation("Logistics");
        convoy.setId(1);
        scenario.getCampaign().getPlayerForce().importFormation(convoy);
        battle.addForces(convoy.getId());
        lead = scenario.withUnit(UnitFixture.VEDETTE_MEDIUM_TANK);
        trailer = scenario.withUnit(UnitFixture.VEDETTE_MEDIUM_TANK);
        convoy.addUnit(lead.getId());
        convoy.addUnit(trailer.getId());
        convoy.addUnit(scenario.withUnit(UnitFixture.VEDETTE_MEDIUM_TANK).getId());
        convoy.addUnit(scenario.withUnit(UnitFixture.VEDETTE_MEDIUM_TANK).getId());

        objective.addForce(convoy.getName());
        objective.setObjectiveCriterion(ObjectiveCriterion.ReachMapEdge);
        objective.setDestinationEdge(OffBoardDirection.NORTH);
        objective.setPercentage(66);
        ObjectiveEffect penalty = new ObjectiveEffect();
        penalty.effectType = ObjectiveEffectType.ScenarioDefeat;
        penalty.howMuch = 1;
        objective.addFailureEffect(penalty);
        battle.getScenarioObjectives().add(objective);

        lead.getEntity().setRetreatedDirection(OffBoardDirection.NORTH);
        when(tracker.getCampaign()).thenReturn(scenario.getCampaign());
        when(tracker.getScenario()).thenReturn(battle);
        when(tracker.getAllInvolvedUnits()).thenReturn(Map.of(lead.getId(), lead.getEntity(),
              trailer.getId(), trailer.getEntity()));
    }

    @Test
    void bothParticipantsReachTheEdgeEvenThoughFourWereAssigned() {
        trailer.getEntity().setRetreatedDirection(OffBoardDirection.NORTH);
        processor.evaluateScenarioObjectives(tracker);

        int count = processor.getQualifyingObjectiveUnits().get(objective).size();
        assertEquals(2, count);
        assertTrue(processor.objectiveMet(objective, count));
        assertEquals(ScenarioStatus.DRAW,
              processor.determineScenarioStatus(battle, Map.of(), Map.of(objective, count)));
        assertFalse(processor.objectiveMet(objective, 1), "unchecking one vehicle leaves only half the convoy");
    }

    @Test
    void aParticipantLeavingByTheWrongEdgeStillCountsAgainstTheObjective() {
        trailer.getEntity().setRetreatedDirection(OffBoardDirection.SOUTH);
        processor.evaluateScenarioObjectives(tracker);

        assertEquals(Set.of(lead.getId().toString(), trailer.getId().toString()),
              processor.getPotentialObjectiveUnits().get(objective));
        int count = processor.getQualifyingObjectiveUnits().get(objective).size();
        assertEquals(1, count);
        assertFalse(processor.objectiveMet(objective, count));
        assertEquals(ScenarioStatus.DEFEAT,
              processor.determineScenarioStatus(battle, Map.of(), Map.of(objective, count)));
    }

    @Test
    void anAbsentUnitDoesNotReduceAFixedTarget() {
        ScenarioObjective fixed = new ScenarioObjective();
        fixed.setFixedAmount(2);
        fixed.addUnit(lead.getId().toString());
        fixed.addUnit(UUID.randomUUID().toString());
        battle.getScenarioObjectives().add(fixed);
        processor.evaluateScenarioObjectives(tracker);

        assertEquals(Set.of(lead.getId().toString()), processor.getPotentialObjectiveUnits().get(fixed));
        assertFalse(processor.objectiveMet(fixed, 1));
    }

    @Test
    void noParticipantsLeavesTheObjectiveToTheManualOverride() {
        when(tracker.getAllInvolvedUnits()).thenReturn(Map.of());
        processor.evaluateScenarioObjectives(tracker);

        assertTrue(processor.getPotentialObjectiveUnits().get(objective).isEmpty());
        assertFalse(processor.objectiveMet(objective, 0));
        assertEquals(ScenarioStatus.DRAW,
              processor.determineScenarioStatus(battle, Map.of(objective, true), Map.of()));
    }
}
