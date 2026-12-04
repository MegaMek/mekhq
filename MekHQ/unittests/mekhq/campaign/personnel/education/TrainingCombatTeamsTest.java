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
package mekhq.campaign.personnel.education;

import static mekhq.campaign.personnel.education.TrainingCombatTeams.XP_RATE_BASE_LINE;
import static mekhq.campaign.personnel.skills.SkillType.EXP_GREEN;
import static mekhq.campaign.personnel.skills.SkillType.EXP_LEGENDARY;
import static mekhq.campaign.personnel.skills.enums.MarginOfSuccess.ALMOST;
import static mekhq.campaign.personnel.skills.enums.MarginOfSuccess.BARELY_MADE_IT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Vector;

import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.force.Formation;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.skills.ActionCheckResult;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.PlanetarySystem;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import testUtilities.MHQTestUtilities;

class TrainingCombatTeamsTest {
    private Campaign campaign;
    private Person trainee;
    private Skill gunneryMek;

    @BeforeAll
    static void beforeAll() {
        SkillType.initializeTypes();
    }

    @BeforeEach
    void beforeEach() {
        campaign = MHQTestUtilities.getTestCampaign();

        trainee = new Person(campaign);
        campaign.importPerson(trainee);

        trainee.addSkill(SkillType.S_GUN_MEK, 0, 0);
        gunneryMek = trainee.getSkill(SkillType.S_GUN_MEK);
    }

    @Test
    void test_ImproveSkill_ProgressChanged_SomeXpProgressRemains() {
        int startingXpProgress = 10;
        gunneryMek.changeXpProgress(startingXpProgress);

        int baseCostToImprove = 5;
        TrainingCombatTeams.improveSkill(campaign, trainee, gunneryMek, baseCostToImprove);

        int expectedXPProgress = startingXpProgress - baseCostToImprove;
        int newXPProgress = gunneryMek.getXpProgress();

        assertEquals(expectedXPProgress, newXPProgress);
    }

    @Test
    void test_ImproveSkill_ProgressChanged_NoXpProgressRemains() {
        int startingXpProgress = 5;
        gunneryMek.changeXpProgress(startingXpProgress);

        int baseCostToImprove = 5;
        TrainingCombatTeams.improveSkill(campaign, trainee, gunneryMek, baseCostToImprove);

        int expectedXPProgress = 0;
        int newXPProgress = gunneryMek.getXpProgress();

        assertEquals(expectedXPProgress, newXPProgress);
    }

    @Test
    void test_ImproveSkill_ProgressChanged_NegativeXpProgress() {
        int startingXpProgress = 0;
        gunneryMek.changeXpProgress(startingXpProgress);

        int baseCostToImprove = 5;
        TrainingCombatTeams.improveSkill(campaign, trainee, gunneryMek, baseCostToImprove);

        int expectedXPProgress = 0;
        int newXPProgress = gunneryMek.getXpProgress();

        assertEquals(expectedXPProgress, newXPProgress);
    }

    @Test
    void test_ImproveSkill_SkillImproved() {
        int baseCostToImprove = 0;
        TrainingCombatTeams.improveSkill(campaign, trainee, gunneryMek, baseCostToImprove);

        int expectedLevel = 1;
        int actualLevel = gunneryMek.getLevel();

        assertEquals(expectedLevel, actualLevel);
    }

    @Test
    void test_IsWasTrainingCompleted_NotEnoughXP() {
        int baseCostToImprove = 10;
        int finalXpProgress = 5;
        boolean wasTrainingCompleted = TrainingCombatTeams.isWasTrainingCompleted(baseCostToImprove, finalXpProgress);

        assertFalse(wasTrainingCompleted);
    }

    @Test
    void test_IsWasTrainingCompleted_EnoughXP() {
        int baseCostToImprove = 5;
        int finalXpProgress = 5;
        boolean wasTrainingCompleted = TrainingCombatTeams.isWasTrainingCompleted(baseCostToImprove, finalXpProgress);

        assertTrue(wasTrainingCompleted);
    }

    @Test
    void test_IsWasTrainingCompleted_TooMuchXP() {
        int baseCostToImprove = 5;
        int finalXpProgress = 10;
        boolean wasTrainingCompleted = TrainingCombatTeams.isWasTrainingCompleted(baseCostToImprove, finalXpProgress);

        assertTrue(wasTrainingCompleted);
    }

    @Test
    void test_GetFinalXPProgress_ZeroMarginOfSuccess() {
        int marginOfSuccess = 0;
        TrainingCombatTeams.getFinalXPProgress(marginOfSuccess, gunneryMek);

        int expectedProgress = XP_RATE_BASE_LINE;
        int actualXPProgress = gunneryMek.getXpProgress();

        assertEquals(expectedProgress, actualXPProgress);
    }

    @Test
    void test_GetFinalXPProgress_NonZeroMarginOfSuccess() {
        int marginOfSuccess = 2;
        TrainingCombatTeams.getFinalXPProgress(marginOfSuccess, gunneryMek);

        int expectedProgress = XP_RATE_BASE_LINE * marginOfSuccess;
        int actualXPProgress = gunneryMek.getXpProgress();

        assertEquals(expectedProgress, actualXPProgress);
    }

    @Test
    void test_SortSkillsLowestLevelToHighest_GunneryMekFirst() {
        trainee.addSkill(SkillType.S_PILOT_MEK, 10, 0);
        Skill pilotingMek = trainee.getSkill(SkillType.S_PILOT_MEK);

        List<Skill> skillList = new ArrayList<>();
        skillList.add(gunneryMek);
        skillList.add(pilotingMek);


        TrainingCombatTeams.sortSkillsLowestLevelToHighest(skillList);

        assertEquals(skillList.getFirst(), gunneryMek);
    }

    @Test
    void test_SortSkillsLowestLevelToHighest_NotGunneryMekFirst() {
        trainee.addSkill(SkillType.S_PILOT_MEK, 0, 0);
        Skill pilotingMek = trainee.getSkill(SkillType.S_PILOT_MEK);

        gunneryMek.setLevel(10);

        List<Skill> skillList = new ArrayList<>();
        skillList.add(gunneryMek);
        skillList.add(pilotingMek);

        TrainingCombatTeams.sortSkillsLowestLevelToHighest(skillList);

        assertEquals(skillList.getFirst(), pilotingMek);
    }

    @Test
    void test_IsTrainingImpossible_NoSkills_CheckSuccessful() {
        boolean isTrainingImpossible = TrainingCombatTeams.isTrainingImpossible(List.of(),
              new ActionCheckResult(null, BARELY_MADE_IT.getLowerBound(), false, ""));
        assertTrue(isTrainingImpossible);
    }

    @Test
    void test_IsTrainingImpossible_YesSkills_CheckFailed() {
        boolean isTrainingImpossible = TrainingCombatTeams.isTrainingImpossible(List.of(gunneryMek),
              new ActionCheckResult(null, ALMOST.getLowerBound(), false, ""));
        assertTrue(isTrainingImpossible);
    }

    @Test
    void test_IsTrainingImpossible_NoSkills_CheckFailed() {
        boolean isTrainingImpossible = TrainingCombatTeams.isTrainingImpossible(List.of(),
              new ActionCheckResult(null, ALMOST.getLowerBound(), false, ""));
        assertTrue(isTrainingImpossible);
    }

    @Test
    void test_IsTrainingImpossible_YesSkills_CheckSuccessful() {
        boolean isTrainingImpossible = TrainingCombatTeams.isTrainingImpossible(List.of(gunneryMek),
              new ActionCheckResult(null, BARELY_MADE_IT.getLowerBound(), false, ""));
        assertFalse(isTrainingImpossible);
    }

    @ParameterizedTest
    @CsvSource({ "0, 1", "2, 2", "4, 4", "-2, 1", "-8, 1", "100000, 6" })
    void test_GetFinalXPProgress_(int marginOfSuccess, int xp) {
        Skill skill = mock(Skill.class);
        TrainingCombatTeams.getFinalXPProgress(marginOfSuccess, skill);
        verify(skill).changeXpProgress(xp);
    }

    @Test
    void test_GetSkillsBeingTrained_BelowRegular_IsTrained() {
        int regularSkillLevel = SkillType.getType(SkillType.S_GUN_MEK).getRegularLevel();
        gunneryMek.setLevel(regularSkillLevel - 1);

        List<Skill> skillsBeingTrained = TrainingCombatTeams.getSkillsBeingTrained(trainee,
              Map.of(SkillType.S_GUN_MEK, EXP_LEGENDARY));

        assertEquals(List.of(gunneryMek), skillsBeingTrained);
    }

    @Test
    void test_GetSkillsBeingTrained_AtRegular_IsNotTrained() {
        int regularSkillLevel = SkillType.getType(SkillType.S_GUN_MEK).getRegularLevel();
        gunneryMek.setLevel(regularSkillLevel);

        List<Skill> skillsBeingTrained = TrainingCombatTeams.getSkillsBeingTrained(trainee,
              Map.of(SkillType.S_GUN_MEK, EXP_LEGENDARY));

        assertTrue(skillsBeingTrained.isEmpty());
    }

    @Test
    void test_GetSkillsBeingTrained_AboveRegular_IsNotTrained() {
        int veteranSkillLevel = SkillType.getType(SkillType.S_GUN_MEK).getVeteranLevel();
        gunneryMek.setLevel(veteranSkillLevel);

        List<Skill> skillsBeingTrained = TrainingCombatTeams.getSkillsBeingTrained(trainee,
              Map.of(SkillType.S_GUN_MEK, EXP_LEGENDARY));

        assertTrue(skillsBeingTrained.isEmpty());
    }

    @Test
    void test_GetSkillsBeingTrained_NotFarEnoughBelowTrainer_IsNotTrained() {
        int greenSkillLevel = SkillType.getType(SkillType.S_GUN_MEK).getGreenLevel();
        gunneryMek.setLevel(greenSkillLevel);

        // A Regular trainer is recorded one level lower, as Green, so a Green trainee is not far enough behind
        List<Skill> skillsBeingTrained = TrainingCombatTeams.getSkillsBeingTrained(trainee,
              Map.of(SkillType.S_GUN_MEK, EXP_GREEN));

        assertTrue(skillsBeingTrained.isEmpty());
    }

    @Test
    void test_GetSkillsBeingTrained_TraineeLacksSkill_IsNotTrained() {
        List<Skill> skillsBeingTrained = TrainingCombatTeams.getSkillsBeingTrained(trainee,
              Map.of(SkillType.S_PILOT_MEK, EXP_LEGENDARY));

        assertTrue(skillsBeingTrained.isEmpty());
    }

    @ParameterizedTest
    @CsvSource({ "4, 4, 0", "2, 4, 0", "1, 5, 0", "5, 4, 1", "7, 4, 3", "8, 5, 3", "6, 6, 0" })
    void testClassSizeModifierOnlyPenalisesOversizedClasses(int formationSize, int standardClassSize, int expected) {
        assertEquals(expected, TrainingCombatTeams.getClassSizeModifier(formationSize, standardClassSize));
    }

    @Test
    void onlyUnitsAtTheCommandersPlaceTrainWithThem() {
        Campaign mockCampaign = mock(Campaign.class);
        Formation formation = mock(Formation.class);
        Person commander = mock(Person.class);
        Unit unitWithTheCommander = mock(Unit.class);
        Unit unitAtABase = mock(Unit.class);
        PlayerBase base = new PlayerBase(new FixedLocation(mock(PlanetarySystem.class)));
        when(unitAtABase.getLocationNode()).thenReturn(base.getBaseHangar().getLocationNode());
        UUID withTheCommanderId = UUID.randomUUID();
        UUID atABaseId = UUID.randomUUID();
        when(formation.getUnits()).thenReturn(new Vector<>(List.of(withTheCommanderId, atABaseId)));
        when(mockCampaign.getUnit(withTheCommanderId)).thenReturn(unitWithTheCommander);
        when(mockCampaign.getUnit(atABaseId)).thenReturn(unitAtABase);

        assertEquals(List.of(unitWithTheCommander),
              TrainingCombatTeams.getUnitsTrainingWith(mockCampaign, formation, commander));
    }
}
