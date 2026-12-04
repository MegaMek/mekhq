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
package mekhq.campaign.mission.contract.contractGeneration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import megamek.client.ratgenerator.FactionRecord;
import megamek.common.enums.SkillLevel;
import mekhq.campaign.enums.DragoonRating;
import mekhq.campaign.mission.contract.contractGeneration.ChaosContractDeterminationDifficulty.EnemyUnitProfile;
import mekhq.campaign.mission.contract.contractGeneration.ChaosContractDeterminationDifficulty.PlayerTeamValues;
import mekhq.campaign.mission.utilities.CombatRole;
import mekhq.campaign.universe.RATGeneratorConnector;
import org.junit.jupiter.api.Test;

class ChaosContractDeterminationDifficultyTest {
    private static final double DELTA = 0.0001;

    // --- modifySkillLevelBasedOnFaction ---

    @Test
    void socIsRaisedToElite() {
        assertEquals(SkillLevel.ELITE,
              ChaosContractDeterminationDifficulty.modifySkillLevelBasedOnFaction("SOC", SkillLevel.GREEN));
        assertEquals(SkillLevel.ELITE,
              ChaosContractDeterminationDifficulty.modifySkillLevelBasedOnFaction("SOC", SkillLevel.VETERAN));
    }

    @Test
    void socAlreadyAboveEliteKeepsItsSkill() {
        assertEquals(SkillLevel.HEROIC,
              ChaosContractDeterminationDifficulty.modifySkillLevelBasedOnFaction("SOC", SkillLevel.HEROIC));
        assertEquals(SkillLevel.LEGENDARY,
              ChaosContractDeterminationDifficulty.modifySkillLevelBasedOnFaction("SOC", SkillLevel.LEGENDARY));
    }

    @Test
    void clanSkillIsNotBumpedAgain() {
        // Generation already applies the Clan edge; the difficulty estimate must take the rolled skill as-is.
        assertEquals(SkillLevel.VETERAN,
              ChaosContractDeterminationDifficulty.modifySkillLevelBasedOnFaction("CJF", SkillLevel.VETERAN));
    }

    @Test
    void otherFactionsAreUnchanged() {
        assertEquals(SkillLevel.REGULAR,
              ChaosContractDeterminationDifficulty.modifySkillLevelBasedOnFaction("FS", SkillLevel.REGULAR));
    }

    // --- ratingFromStrengthRatio ---

    @Test
    void evenStrengthRatesAsEvenlyMatched() {
        assertEquals(5, ChaosContractDeterminationDifficulty.ratingFromStrengthRatio(1.0));
    }

    @Test
    void eachTwentyPercentStepMovesTheRatingOnePoint() {
        assertEquals(6, ChaosContractDeterminationDifficulty.ratingFromStrengthRatio(1.2));
        assertEquals(4, ChaosContractDeterminationDifficulty.ratingFromStrengthRatio(1 / 1.2));
    }

    @Test
    void doubleAndHalfStrengthSitEquallyFarFromEven() {
        assertEquals(9, ChaosContractDeterminationDifficulty.ratingFromStrengthRatio(2.0));
        assertEquals(1, ChaosContractDeterminationDifficulty.ratingFromStrengthRatio(0.5));
    }

    @Test
    void ratingIsClampedToTheScale() {
        assertEquals(10, ChaosContractDeterminationDifficulty.ratingFromStrengthRatio(100));
        assertEquals(1, ChaosContractDeterminationDifficulty.ratingFromStrengthRatio(0));
    }

    // --- estimateClanOvershoot ---

    @Test
    void smallFormationsOvershootByHalfAFormation() {
        assertEquals(8500.0 / 8000, ChaosContractDeterminationDifficulty.estimateClanOvershoot(1000, 8000), DELTA);
    }

    @Test
    void formationLargerThanTheBudgetIsFieldedWhole() {
        assertEquals(2.5, ChaosContractDeterminationDifficulty.estimateClanOvershoot(10000, 4000), DELTA);
    }

    @Test
    void noOvershootWithoutAFormationOrBudget() {
        assertEquals(1.0, ChaosContractDeterminationDifficulty.estimateClanOvershoot(0, 8000), DELTA);
        assertEquals(1.0, ChaosContractDeterminationDifficulty.estimateClanOvershoot(1000, 0), DELTA);
    }

    // --- player budget and strength ---

    @Test
    void stratConSinglesBudgetsFromPatrolTeamsToo() {
        assertEquals(List.of(CombatRole.FRONTLINE, CombatRole.MANEUVER, CombatRole.PATROL),
              ChaosContractDeterminationDifficulty.getBudgetRoles(true));
        assertEquals(List.of(CombatRole.FRONTLINE, CombatRole.MANEUVER),
              ChaosContractDeterminationDifficulty.getBudgetRoles(false));
    }

    @Test
    void stratConSinglesBudgetIsEveryTeamCombined() {
        List<PlayerTeamValues> teams = List.of(new PlayerTeamValues(6000, 15000, 15000),
              new PlayerTeamValues(10000, 25000, 25000));

        assertEquals(16000, ChaosContractDeterminationDifficulty.calculatePlayerBudget(teams, true, true));
        assertEquals(40000, ChaosContractDeterminationDifficulty.calculatePlayerBudget(teams, false, true));
    }

    @Test
    void otherwiseTheBudgetIsATypicalTeam() {
        List<PlayerTeamValues> teams = List.of(new PlayerTeamValues(6000, 15000, 15000),
              new PlayerTeamValues(10000, 25000, 25000));

        assertEquals(8000, ChaosContractDeterminationDifficulty.calculatePlayerBudget(teams, true, false));
    }

    @Test
    void teamsWithoutValueFallBackToTheDefaultBudget() {
        List<PlayerTeamValues> teams = List.of(new PlayerTeamValues(0, 0, 0));

        assertEquals(ChaosContractDeterminationDifficulty.DEFAULT_BATTLE_VALUE_BUDGET,
              ChaosContractDeterminationDifficulty.calculatePlayerBudget(teams, true, false));
    }

    @Test
    void playerStrengthIsMeasuredInTheBudgetsCurrency() {
        // One uncrewed unit: budgeted at 2500 BV2, but only 2000 of it can fight.
        List<PlayerTeamValues> teams = List.of(new PlayerTeamValues(1000, 2500, 2000));

        assertEquals(2.0,
              ChaosContractDeterminationDifficulty.calculatePlayerStrengthPerBudgetPoint(teams, true),
              DELTA);
        assertEquals(0.8,
              ChaosContractDeterminationDifficulty.calculatePlayerStrengthPerBudgetPoint(teams, false),
              DELTA);
    }

    @Test
    void noTeamsHaveNoStrength() {
        assertEquals(0,
              ChaosContractDeterminationDifficulty.calculatePlayerStrengthPerBudgetPoint(List.of(), true),
              DELTA);
    }

    // --- enemy profile ---

    @Test
    void genericBattleValueCampaignsCompareBattleValuePerGenericPoint() {
        EnemyUnitProfile enemy = new EnemyUnitProfile(1000, 1500);

        // Tech and skill both show up: 1500 BV2 at a 2.0 skill multiplier, per 1000 Generic BV.
        assertEquals(3.0, enemy.strengthPerBudgetPoint(true, 2.0), DELTA);
        assertEquals(1000, enemy.averageUnitBudgetValue(true, 2.0), DELTA);
    }

    @Test
    void battleValueCampaignsAlreadyPriceSkillIntoTheBudget() {
        EnemyUnitProfile enemy = new EnemyUnitProfile(1000, 1500);

        assertEquals(1.0, enemy.strengthPerBudgetPoint(false, 2.0), DELTA);
        assertEquals(3000, enemy.averageUnitBudgetValue(false, 2.0), DELTA);
    }

    // --- equipment rating reaching the RAT generator ---

    @Test
    void equipmentRatingIsTranslatedToTheFactionsRatingName() {
        FactionRecord innerSphere = mock(FactionRecord.class);
        ArrayList<String> ratings = new ArrayList<>(List.of("F", "D", "C", "B", "A"));
        when(innerSphere.getRatingLevels()).thenReturn(ratings);
        when(innerSphere.getRatingLevelSystem()).thenReturn(ratings);

        // The RAT generator matches ratings by name, so a bare number such as "2" would match nothing.
        assertEquals("C", RATGeneratorConnector.getFactionSpecificRating(innerSphere,
              DragoonRating.DRAGOON_C.getRating()));
        // A* sits above the top of a five-step ladder and is capped to it.
        assertEquals("A", RATGeneratorConnector.getFactionSpecificRating(innerSphere,
              DragoonRating.DRAGOON_ASTAR.getRating()));
    }
}
