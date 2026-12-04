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

import static mekhq.campaign.enums.DailyReportType.BATTLE;
import static mekhq.campaign.enums.DailyReportType.GENERAL;
import static mekhq.utilities.MHQInternationalization.isResourceKeyValid;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConContractDefinition.StrategicObjectiveType;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.PointOfInterestDeploymentOutcome;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterest;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestDefinition;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestDefinitions;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestRules;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConScheduledPointOfInterest;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConTargetIntelligenceBehavior;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.ContractFinanceData;
import mekhq.campaign.mission.contract.contractData.ContractMoraleLevel;
import mekhq.campaign.mission.contract.contractData.ContractObjectiveType;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for target intelligence on Objective Raid contracts: which intelligence leads to a facility (settled at
 * contract start, one per point of scale at most), the intelligence never being an objective itself while the facility
 * it turns up is, the facility spawning, the combat bonus paid once when its objective is met, and ordinary
 * intelligence proving worthless.
 *
 * @author Illiani
 * @since 0.51.01
 */
class StratConTargetIntelligenceTest {
    private static final String TYPE_ID = "UnitTestTargetIntelligence";
    private static final LocalDate TODAY = LocalDate.of(3151, 1, 1);
    private static final StratConCoords INTEL_COORDS = new StratConCoords(0, 0);
    private static final int FORMATION_ID = 7;
    private static final Money COMBAT_PAY = Money.of(25000);

    private StratConTrackState track;
    private StratConCampaignState campaignState;
    private AbstractContract contract;

    @BeforeAll
    static void loadStratConData() {
        StratConTestData.install();
    }

    @BeforeEach
    void setUp() {
        StratConPointOfInterestDefinition definition = new StratConPointOfInterestDefinition();
        definition.setTypeId(TYPE_ID);
        definition.setBehaviorId(StratConTargetIntelligenceBehavior.BEHAVIOR_ID);
        definition.setOccupiesHex(true);
        definition.setHiddenUntilScouted(true);
        StratConPointOfInterestDefinitions.registerDefinition(definition);

        track = new StratConTrackState();
        track.setWidth(5);
        track.setHeight(5);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                track.setTerrainTile(new StratConCoords(x, y), "Plains");
            }
        }

        campaignState = new StratConCampaignState();
        campaignState.addTrack(track);

        contract = mock(AbstractContract.class);
        when(contract.getObjectiveType()).thenReturn(ContractObjectiveType.OBJECTIVE_RAID);
        when(contract.getStratConCampaignState()).thenReturn(campaignState);
        when(contract.getMoraleLevel()).thenReturn(ContractMoraleLevel.STALEMATE);
        when(contract.getStartDate()).thenReturn(TODAY);
        when(contract.getLengthInMonths()).thenReturn(3);
        when(contract.getScale()).thenReturn(3);
    }

    @AfterEach
    void tearDown() {
        StratConPointOfInterestDefinitions.unregisterDefinition(TYPE_ID);
    }

    /**
     * A campaign with real options holding the test contract, whose sector's scenario odds no roll can meet, so no
     * scenario can break out.
     */
    private Campaign campaign() {
        CampaignOptions options = new CampaignOptions();
        track.setScenarioOdds(-100);

        Campaign campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(campaign.getLocalDate()).thenReturn(TODAY);
        when(campaign.getActiveContracts()).thenReturn(List.of(contract));
        return campaign;
    }

    /**
     * @return a campaign that can be paid, for a contract that carries combat pay
     */
    private Campaign payingCampaign() {
        when(contract.getContractFinanceData()).thenReturn(new ContractFinanceData(Money.zero(),
              Money.zero(),
              COMBAT_PAY));

        Campaign campaign = campaign();
        PlayerForce playerForce = mock(PlayerForce.class);
        Finances finances = mock(Finances.class);
        when(playerForce.getFinances()).thenReturn(finances);
        when(campaign.getPlayerForce()).thenReturn(playerForce);
        return campaign;
    }

    private StratConPointOfInterest placeIntelligence(boolean isFacilityLead) {
        StratConPointOfInterest intelligence = new StratConPointOfInterest(TYPE_ID, INTEL_COORDS);
        if (isFacilityLead) {
            intelligence.setStateValue(StratConTargetIntelligenceBehavior.FACILITY_LEAD_STATE_KEY, "true");
        }
        assertTrue(track.addPointOfInterest(intelligence), "test setup: the intelligence should be placed");
        return intelligence;
    }

    private static int countFacilityLeads(List<StratConScheduledPointOfInterest> scheduled) {
        int leads = 0;
        for (StratConScheduledPointOfInterest pointOfInterest : scheduled) {
            if ("true".equals(pointOfInterest.getInitialState()
                                    .get(StratConTargetIntelligenceBehavior.FACILITY_LEAD_STATE_KEY))) {
                leads++;
            }
        }
        return leads;
    }

    // Scheduling

    @Test
    void anObjectiveRaidSchedulesTargetIntelligenceInPlaceOfItsEssentialScenarios() {
        assertEquals(StratConTargetIntelligenceBehavior.TYPE_ID,
              StratConContractInitializer.getSpecialPointOfInterestTypeId(contract, true));
        assertTrue(StratConContractInitializer.isReplacingEssentialScenarios(contract, true));
        assertFalse(StratConContractInitializer.isSpecialPointOfInterestObjective(
              StratConTargetIntelligenceBehavior.TYPE_ID), "the intelligence is not itself an objective");
    }

    @Test
    void onlyOnePieceOfIntelligencePerPointOfScaleLeadsToAFacility() {
        // Three a month per point of Scale: 3 x Scale 3 x 3 months, twenty-seven in all.
        when(contract.getExactScale()).thenReturn(3.0);
        StratConCampaignState scheduleState = new StratConCampaignState();

        // The behavior told of the schedule is the one the type's definition names.
        StratConPointOfInterestDefinition realDefinition = new StratConPointOfInterestDefinition();
        realDefinition.setTypeId(StratConTargetIntelligenceBehavior.TYPE_ID);
        realDefinition.setBehaviorId(StratConTargetIntelligenceBehavior.BEHAVIOR_ID);
        StratConPointOfInterestDefinitions.registerDefinition(realDefinition);
        try {
            StratConContractInitializer.scheduleSpecialPointsOfInterest(contract, scheduleState,
                  StratConTargetIntelligenceBehavior.TYPE_ID);
        } finally {
            StratConPointOfInterestDefinitions.unregisterDefinition(StratConTargetIntelligenceBehavior.TYPE_ID);
        }

        List<StratConScheduledPointOfInterest> scheduled = scheduleState.getScheduledPointsOfInterest();
        assertEquals(27, scheduled.size());
        assertEquals(3, countFacilityLeads(scheduled), "one lead per point of scale");
        for (StratConScheduledPointOfInterest pointOfInterest : scheduled) {
            assertFalse(pointOfInterest.isStrategicObjective());
        }
    }

    @Test
    void fewerPiecesOfIntelligenceThanTheScaleAllLead() {
        List<StratConScheduledPointOfInterest> scheduled = new ArrayList<>();
        for (int index = 0; index < 2; index++) {
            scheduled.add(new StratConScheduledPointOfInterest(TODAY, StratConTargetIntelligenceBehavior.TYPE_ID,
                  false));
        }

        AbstractContract largeContract = mock(AbstractContract.class);
        when(largeContract.getScale()).thenReturn(5);

        new StratConTargetIntelligenceBehavior().onScheduled(scheduled, largeContract);

        assertEquals(2, countFacilityLeads(scheduled));
    }

    // The facility

    @Test
    void aSpawnedFacilityIsAHostileRevealedObjectiveToDestroy() {
        StratConCoords coords = StratConContractInitializer.spawnObjectiveFacility(track, contract, campaign());

        assertNotNull(coords);
        StratConFacility facility = track.getFacility(coords);
        assertNotNull(facility);
        assertEquals(ForceAlignment.Opposing, facility.getOwner());
        assertTrue(facility.isStrategicObjective());
        assertTrue(facility.isVisible());
        assertTrue(track.getRevealedCoords().contains(coords));

        StratConStrategicObjective objective = track.getObjectivesByCoords().get(coords);
        assertNotNull(objective);
        assertEquals(StrategicObjectiveType.FacilityDestruction, objective.getObjectiveType());
        assertFalse(objective.isObjectiveCompleted(track));

        track.removeFacility(coords);
        assertTrue(objective.isObjectiveCompleted(track), "met once the facility is destroyed");
    }

    // The combat bonus for meeting its objective

    @Test
    void aSpawnedFacilitysObjectivePaysTheCombatBonusOnCompletion() {
        StratConCoords coords = StratConContractInitializer.spawnObjectiveFacility(track, contract, campaign());

        assertNotNull(coords);
        StratConStrategicObjective objective = track.getObjectivesByCoords().get(coords);
        assertTrue(objective.isCombatBonusOnCompletion());
        assertFalse(objective.isCombatBonusPaid());
    }

    @Test
    void aSpawnedFacilityStillStandingPaysNothing() {
        Campaign campaign = payingCampaign();
        StratConCoords coords = StratConContractInitializer.spawnObjectiveFacility(track, contract, campaign);

        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);

        verify(campaign.getPlayerForce().getFinances(), never()).credit(any(), any(), any(), anyString());
        assertFalse(track.getObjectivesByCoords().get(coords).isCombatBonusPaid());
    }

    @Test
    void destroyingASpawnedFacilityPaysTheCombatBonusOnce() {
        Campaign campaign = payingCampaign();
        StratConCoords coords = StratConContractInitializer.spawnObjectiveFacility(track, contract, campaign);
        StratConStrategicObjective objective = track.getObjectivesByCoords().get(coords);

        track.removeFacility(coords);
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);

        verify(campaign.getPlayerForce().getFinances(), times(1)).credit(eq(TransactionType.CONTRACT_PAYMENT),
              eq(TODAY),
              eq(COMBAT_PAY),
              anyString());
        assertTrue(objective.isCombatBonusPaid());
    }

    @Test
    void takingASpawnedFacilityPaysTheCombatBonus() {
        Campaign campaign = payingCampaign();
        StratConCoords coords = StratConContractInitializer.spawnObjectiveFacility(track, contract, campaign);

        track.getFacility(coords).setOwner(ForceAlignment.Allied);
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);

        verify(campaign.getPlayerForce().getFinances(), times(1)).credit(eq(TransactionType.CONTRACT_PAYMENT),
              eq(TODAY),
              eq(COMBAT_PAY),
              anyString());
    }

    @Test
    void aSpawnedFacilityRetakenAndTakenAgainPaysNothingMore() {
        Campaign campaign = payingCampaign();
        StratConCoords coords = StratConContractInitializer.spawnObjectiveFacility(track, contract, campaign);
        StratConFacility facility = track.getFacility(coords);

        facility.setOwner(ForceAlignment.Player);
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);
        facility.setOwner(ForceAlignment.Opposing);
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);
        facility.setOwner(ForceAlignment.Player);
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);

        verify(campaign.getPlayerForce().getFinances(), times(1)).credit(any(), any(), any(), anyString());
    }

    @Test
    void aFacilityObjectiveNotMarkedToPayPaysNothingWhenMet() {
        Campaign campaign = payingCampaign();
        StratConCoords coords = new StratConCoords(2, 2);
        StratConStrategicObjective objective = new StratConStrategicObjective();
        objective.setObjectiveCoords(coords);
        objective.setObjectiveType(StrategicObjectiveType.FacilityDestruction);
        track.addStrategicObjective(objective);

        // No facility on the hex, so the objective is met
        assertTrue(objective.isObjectiveCompleted(track));
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);

        verify(campaign.getPlayerForce().getFinances(), never()).credit(any(), any(), any(), anyString());
        assertFalse(objective.isCombatBonusPaid());
    }

    @Test
    void aHexWithNoObjectivePaysNothing() {
        Campaign campaign = payingCampaign();

        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, new StratConCoords(4, 4));
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, null);

        verify(campaign.getPlayerForce().getFinances(), never()).credit(any(), any(), any(), anyString());
    }

    // Following it up

    @Test
    void aFacilityLeadTurnsUpAFacilityWithNoRoll() {
        StratConPointOfInterest intelligence = placeIntelligence(true);
        Campaign campaign = campaign();

        assertEquals(PointOfInterestDeploymentOutcome.SUPPRESS_SCENARIO,
              StratConPointOfInterestRules.processFormationDeployment(track, INTEL_COORDS, FORMATION_ID, campaign));

        assertNull(track.getPointOfInterest(intelligence.getId()), "the intelligence is used up");
        assertEquals(1, track.getFacilities().size(), "one facility turned up");
        assertEquals(1, track.getStrategicObjectives().size(), "the facility is the objective, not the intelligence");
        verify(campaign).addReport(eq(BATTLE), anyString());
    }

    @Test
    void ordinaryIntelligenceProvesWorthless() {
        StratConPointOfInterest intelligence = placeIntelligence(false);
        Campaign campaign = campaign();

        assertEquals(PointOfInterestDeploymentOutcome.SUPPRESS_SCENARIO,
              StratConPointOfInterestRules.processFormationDeployment(track, INTEL_COORDS, FORMATION_ID, campaign));

        assertNull(track.getPointOfInterest(intelligence.getId()));
        assertTrue(track.getFacilities().isEmpty(), "no facility");
        assertTrue(track.getStrategicObjectives().isEmpty());
        verify(campaign).addReport(eq(GENERAL), anyString());
        verify(campaign, never()).addReport(eq(BATTLE), anyString());
    }

    @Test
    void theIntelligenceHasItsOwnText() {
        StratConPointOfInterest intelligence = placeIntelligence(false);

        String description = intelligence.getBehavior().getObjectiveDescription(intelligence, track);
        assertTrue(isResourceKeyValid(description), "missing resource key: " + description);
    }
}
