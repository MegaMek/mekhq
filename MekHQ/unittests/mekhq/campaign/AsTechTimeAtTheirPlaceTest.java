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
package mekhq.campaign;

import static mekhq.campaign.personnel.skills.SkillType.EXP_REGULAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayInputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import megamek.Version;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.parts.meks.MekActuator;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Maintenance;
import mekhq.campaign.unit.Unit;
import mekhq.gui.dialog.nagDialogs.nagLogic.InsufficientAsTechTimeNagLogic;
import mekhq.utilities.MHQXMLUtility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.FixedDieRolls;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * The AsTechs at each place have their own time for the day. Work at a base draws on the AsTechs there, not on those
 * with the main force, and the temporary AsTechs stay with the main force.
 */
class AsTechTimeAtTheirPlaceTest {
    private static final int FULL_ASTECH_TEAM = 6;
    private static final int TEAM_POOL_MINUTES = FULL_ASTECH_TEAM * Person.PRIMARY_ROLE_SUPPORT_TIME;
    private static final int MINUTES_LEFT_ON_THE_FIRST_DAY = 30;
    /** Every die shows 3, a roll of 6, which meets the damaged actuator's target of 6. */
    private static final int PASSING_DIE_FACE = 3;

    private PartsScenario scenario;
    private Campaign campaign;
    private ForceHumanResources humanResources;
    private PlayerBase base;
    private Unit locustAtBase;

    @BeforeEach
    void setUp() {
        scenario = PartsScenario.create();
        campaign = scenario.getCampaign();
        humanResources = campaign.getPlayerForce().getHumanResources();
        base = new PlayerBase(new FixedLocation(campaign.getCurrentSystem()));
        campaign.getCampaignLocationManager().addPlayerBase(base);

        locustAtBase = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        campaign.getPlayerForce().getHangar().removeUnit(locustAtBase.getId());
        base.getBaseHangar().addUnit(locustAtBase);
        UnitPartsTransfer.moveUnitParts(campaign, locustAtBase, base.getBaseWarehouse());

        // The temporary AsTechs, who stay with the main force
        scenario.withAsTechs(FULL_ASTECH_TEAM);
    }

    @AfterEach
    void restoreDice() {
        FixedDieRolls.restore();
    }

    private Person asTechWithMainForce() {
        if (SkillType.lookupHash == null) {
            SkillType.initializeTypes();
        }
        Person asTech = new Person("Test", "AsTech", campaign);
        asTech.setPrimaryRoleDirect(PersonnelRole.ASTECH);
        asTech.addSkill(SkillType.S_ASTECH, SkillType.getType(SkillType.S_ASTECH).getLevelFromExperience(EXP_REGULAR),
              0);
        campaign.importPerson(asTech);
        // The campaign's event handler clears this cache when someone joins, but it isn't listening in these tests
        humanResources.invalidateActivePersonnelCache();
        return asTech;
    }

    private Person asTechAtBase() {
        Person asTech = asTechWithMainForce();
        asTech.setParent(base.getBasePersonnel());
        humanResources.invalidateActivePersonnelCache();
        return asTech;
    }

    private static void makeSecondaryAsTech(Person asTech) {
        asTech.setPrimaryRoleDirect(PersonnelRole.MEKWARRIOR);
        asTech.setSecondaryRoleDirect(PersonnelRole.ASTECH);
    }

    /** Runs the daily maintenance call until the unit's maintenance check is made. */
    private void maintainUntilChecked(Unit unit) {
        for (int day = 0; day < 100; day++) {
            Maintenance.doMaintenance(campaign, unit);
            if (unit.getDaysSinceMaintenance() == 0) {
                return;
            }
        }
        fail("the maintenance check was never made");
    }

    private void asTechTeamAtBase() {
        for (int i = 0; i < FULL_ASTECH_TEAM; i++) {
            asTechAtBase();
        }
    }

    private Person techAtBase() {
        Person tech = scenario.withTech(EXP_REGULAR);
        tech.setParent(base.getBasePersonnel());
        return tech;
    }

    @Test
    void anAsTechAtABaseDoesNotFillTheMainPool() {
        asTechAtBase();

        humanResources.resetAsTechMinutes(campaign);

        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null), "only the temporary AsTechs");
        assertEquals(FULL_ASTECH_TEAM, campaign.getNumberAsTechs(), "the AsTechs shown with the main pool");
        assertEquals(Person.PRIMARY_ROLE_SUPPORT_TIME, humanResources.getAsTechPoolMinutes(campaign, locustAtBase));
    }

    @Test
    void theTemporaryAsTechsOnlyHelpTheMainForce() {
        assertEquals(FULL_ASTECH_TEAM, humanResources.getNumberAsTechsAt(campaign, null));
        assertEquals(0, humanResources.getNumberAsTechsAt(campaign, locustAtBase));
        assertEquals(0, humanResources.getAvailableAsTechs(120, false, true, campaign, locustAtBase),
              "no AsTechs at the base to help");
    }

    @Test
    void aRepairAtABaseIsChargedToTheAsTechsThere() {
        asTechTeamAtBase();
        Person tech = techAtBase();
        MekActuator actuator = PartsScenario.unitParts(locustAtBase, MekActuator.class).getFirst();
        actuator.setHits(1);
        tech.setMinutesLeft(MINUTES_LEFT_ON_THE_FIRST_DAY);

        FixedDieRolls.everyDieShows(PASSING_DIE_FACE);
        campaign.fixPart(actuator, tech);

        assertEquals(TEAM_POOL_MINUTES - (MINUTES_LEFT_ON_THE_FIRST_DAY * FULL_ASTECH_TEAM),
              humanResources.getAsTechPoolMinutes(campaign, locustAtBase), "the base's AsTechs did the work");
        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null), "the main force's AsTechs did not");
    }

    @Test
    void theAsTechsAtABaseGetAFreshDay() {
        asTechTeamAtBase();
        humanResources.setAsTechPoolMinutes(campaign, locustAtBase, 0);
        humanResources.setAsTechPoolOvertime(campaign, locustAtBase, 0);

        humanResources.resetAsTechMinutes(campaign);

        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, locustAtBase));
        assertEquals(FULL_ASTECH_TEAM * Person.PRIMARY_ROLE_OVERTIME_SUPPORT_TIME,
              humanResources.getAsTechPoolOvertime(campaign, locustAtBase));
    }

    @Test
    void theMainForceAsTechsGetAFreshDay() {
        humanResources.setAsTechPoolMinutes(campaign, null, 0);
        humanResources.setAsTechPoolOvertime(campaign, null, 0);

        humanResources.resetAsTechMinutes(campaign);

        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null));
        assertEquals(FULL_ASTECH_TEAM * Person.PRIMARY_ROLE_OVERTIME_SUPPORT_TIME,
              humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void aSecondaryAsTechAtABaseGivesTheTimeTheWarningCounts() {
        makeSecondaryAsTech(asTechAtBase());
        humanResources.invalidateActivePersonnelCache();

        assertEquals(humanResources.getPossibleAsTechPoolMinutes(campaign, locustAtBase),
              humanResources.getAsTechPoolMinutes(campaign, locustAtBase));
        assertEquals(humanResources.getPossibleAsTechPoolOvertime(campaign, locustAtBase),
              humanResources.getAsTechPoolOvertime(campaign, locustAtBase));
        assertEquals(Person.SECONDARY_ROLE_SUPPORT_TIME, humanResources.getAsTechPoolMinutes(campaign, locustAtBase));
    }

    @Test
    void aSecondaryAsTechWithTheMainForceGivesTheTimeTheWarningCounts() {
        makeSecondaryAsTech(asTechWithMainForce());
        humanResources.invalidateActivePersonnelCache();

        humanResources.resetAsTechMinutes(campaign);

        assertEquals(TEAM_POOL_MINUTES + Person.SECONDARY_ROLE_SUPPORT_TIME, humanResources.getAsTechPoolMinutes(campaign, null));
        assertEquals(humanResources.getPossibleAsTechPoolMinutes(campaign, null),
              humanResources.getAsTechPoolMinutes(campaign, null));
        assertEquals(humanResources.getPossibleAsTechPoolOvertime(campaign, null),
              humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void aSecondaryAsTechLeavingTheMainForceTakesOnlyTheirTime() {
        Person secondaryAsTech = asTechWithMainForce();
        makeSecondaryAsTech(secondaryAsTech);
        humanResources.invalidateActivePersonnelCache();
        humanResources.resetAsTechMinutes(campaign);
        int minutesBefore = humanResources.getAsTechPoolMinutes(campaign, null);
        int overtimeBefore = humanResources.getAsTechPoolOvertime(campaign, null);

        humanResources.removePerson(campaign, secondaryAsTech, false);

        assertEquals(minutesBefore - Person.SECONDARY_ROLE_SUPPORT_TIME, humanResources.getAsTechPoolMinutes(campaign, null));
        assertEquals(overtimeBefore - Person.SECONDARY_ROLE_OVERTIME_SUPPORT_TIME,
              humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void anEmployedSecondaryAsTechAddsOnlyTheirTimeToTheMainPool() {
        Person secondaryAsTech = asTechWithMainForce();
        makeSecondaryAsTech(secondaryAsTech);
        secondaryAsTech.setStatus(PersonnelStatus.CAMP_FOLLOWER);
        humanResources.invalidateActivePersonnelCache();
        humanResources.resetAsTechMinutes(campaign);

        humanResources.employCampFollower(campaign, secondaryAsTech);

        assertEquals(TEAM_POOL_MINUTES + Person.SECONDARY_ROLE_SUPPORT_TIME, humanResources.getAsTechPoolMinutes(campaign, null));
        assertEquals((FULL_ASTECH_TEAM * Person.PRIMARY_ROLE_OVERTIME_SUPPORT_TIME)
                           + Person.SECONDARY_ROLE_OVERTIME_SUPPORT_TIME, humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void aSkilledSecondaryAsTechLeavingTheMainForceTakesTheTimeTheyGave() {
        campaign.getCampaignOptions().set(CampaignOption.USE_USEFUL_AS_TECHS, true);
        Person skilledAsTech = asTechWithMainForce();
        makeSecondaryAsTech(skilledAsTech);
        skilledAsTech.setAdvancedAsTechContribution(1);
        humanResources.invalidateActivePersonnelCache();
        humanResources.resetAsTechMinutes(campaign);
        assertEquals(TEAM_POOL_MINUTES + (2 * Person.SECONDARY_ROLE_SUPPORT_TIME),
              humanResources.getAsTechPoolMinutes(campaign, null), "worth two assistants, so a full day");

        humanResources.removePerson(campaign, skilledAsTech, false);

        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null));
        assertEquals(FULL_ASTECH_TEAM * Person.PRIMARY_ROLE_OVERTIME_SUPPORT_TIME,
              humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void removingAnUnhiredCampFollowerAsTechLeavesTheMainPoolAlone() {
        campaign.getCampaignOptions().set(CampaignOption.USE_USEFUL_AS_TECHS, true);
        Person campFollower = asTechWithMainForce();
        makeSecondaryAsTech(campFollower);
        campFollower.setAdvancedAsTechContribution(1);
        campFollower.setStatus(PersonnelStatus.CAMP_FOLLOWER);
        humanResources.invalidateActivePersonnelCache();
        humanResources.resetAsTechMinutes(campaign);

        humanResources.removePerson(campaign, campFollower, false);

        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null), "they never added any time");
        assertEquals(FULL_ASTECH_TEAM * Person.PRIMARY_ROLE_OVERTIME_SUPPORT_TIME,
              humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void aDeployedAsTechLeavingTakesNoTimeFromTheMainPool() {
        campaign.getCampaignOptions().set(CampaignOption.USE_USEFUL_AS_TECHS, true);
        Person deployed = asTechWithMainForce();
        makeSecondaryAsTech(deployed);
        deployed.setAdvancedAsTechContribution(1);
        Unit locust = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        locust.addPilotOrSoldier(deployed);
        locust.setScenarioId(1);
        humanResources.invalidateActivePersonnelCache();
        humanResources.resetAsTechMinutes(campaign);
        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null), "deployed, so no time");

        humanResources.removePerson(campaign, deployed, false);

        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null), "they never added any time");
        assertEquals(FULL_ASTECH_TEAM * Person.PRIMARY_ROLE_OVERTIME_SUPPORT_TIME,
              humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void anAsTechKilledMidDayTakesTheirTimeButNotTheTimeSpent() {
        Person killed = asTechWithMainForce();
        humanResources.resetAsTechMinutes(campaign);
        humanResources.spendAsTechTime(campaign, null, MINUTES_LEFT_ON_THE_FIRST_DAY);

        killed.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.KIA);
        humanResources.invalidateActivePersonnelCache();

        assertEquals(TEAM_POOL_MINUTES - MINUTES_LEFT_ON_THE_FIRST_DAY,
              humanResources.getAsTechPoolMinutes(campaign, null));
    }

    /** Has the team and one more AsTech spend more than the team alone can give, then sends that AsTech to battle. */
    private Unit overspendThenDeployAnAsTech() {
        Unit locust = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        locust.addPilotOrSoldier(asTechWithMainForce());
        humanResources.resetAsTechMinutes(campaign);
        humanResources.spendAsTechTime(campaign, null, TEAM_POOL_MINUTES + MINUTES_LEFT_ON_THE_FIRST_DAY);

        locust.setScenarioId(1);
        assertEquals(0, humanResources.getAsTechPoolMinutes(campaign, null), "the team alone has nothing left");
        return locust;
    }

    @Test
    void aJobWhileSomeAsTechsAreDeployedKeepsTheTimeAlreadySpent() {
        Unit locust = overspendThenDeployAnAsTech();

        humanResources.spendAsTechTime(campaign, null, 0);
        locust.setScenarioId(-1);

        assertEquals(Person.PRIMARY_ROLE_SUPPORT_TIME - MINUTES_LEFT_ON_THE_FIRST_DAY,
              humanResources.getAsTechPoolMinutes(campaign, null), "only the unspent time is back");
        assertEquals((FULL_ASTECH_TEAM + 1) * Person.PRIMARY_ROLE_OVERTIME_SUPPORT_TIME,
              humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void savingWhileSomeAsTechsAreDeployedKeepsTheTimeAlreadySpent() throws Exception {
        Unit locust = overspendThenDeployAnAsTech();
        StringWriter saved = new StringWriter();
        humanResources.writeToXML(new PrintWriter(saved), 0, campaign);
        StringBuilder poolXml = new StringBuilder("<humanResources>");
        Matcher spentTags = Pattern.compile("<asTech\\w+Spent>\\d+</asTech\\w+Spent>").matcher(saved.toString());
        while (spentTags.find()) {
            poolXml.append(spentTags.group());
        }
        poolXml.append("</humanResources>");

        humanResources.resetAsTechMinutes(campaign);
        ForceHumanResources.loadFromXML(MHQXMLUtility.newSafeDocumentBuilder()
                                              .parse(new ByteArrayInputStream(poolXml.toString()
                                                                                    .getBytes(StandardCharsets.UTF_8)))
                                              .getDocumentElement(), campaign, new Version());
        locust.setScenarioId(-1);

        assertEquals(Person.PRIMARY_ROLE_SUPPORT_TIME - MINUTES_LEFT_ON_THE_FIRST_DAY,
              humanResources.getAsTechPoolMinutes(campaign, null), "only the unspent time is back");
    }

    @Test
    void theMainForceTimeLeftSurvivesLoading() {
        humanResources.setSavedAsTechPoolMinutes(MINUTES_LEFT_ON_THE_FIRST_DAY);
        humanResources.setSavedAsTechPoolOvertime(2 * MINUTES_LEFT_ON_THE_FIRST_DAY);
        humanResources.settleSavedAsTechTime(campaign);

        assertEquals(MINUTES_LEFT_ON_THE_FIRST_DAY, humanResources.getAsTechPoolMinutes(campaign, null));
        assertEquals(2 * MINUTES_LEFT_ON_THE_FIRST_DAY, humanResources.getAsTechPoolOvertime(campaign, null));

        asTechWithMainForce();

        assertEquals(MINUTES_LEFT_ON_THE_FIRST_DAY + Person.PRIMARY_ROLE_SUPPORT_TIME,
              humanResources.getAsTechPoolMinutes(campaign, null), "a hire after loading brings a full day");
    }

    /** The main force's time left is always the full day of the AsTechs with it now, less the time spent today. */
    private void assertMainPoolIsAFullDayLess(int minutesSpent, String afterWhat) {
        assertEquals(humanResources.getPossibleAsTechPoolMinutes(campaign, null) - minutesSpent,
              humanResources.getAsTechPoolMinutes(campaign, null), afterWhat);
        assertEquals(humanResources.getPossibleAsTechPoolOvertime(campaign, null),
              humanResources.getAsTechPoolOvertime(campaign, null), afterWhat);
    }

    @Test
    void everyRosterChangeKeepsTheMainPoolAFullDayLessTheTimeSpent() {
        campaign.getCampaignOptions().set(CampaignOption.USE_USEFUL_AS_TECHS, true);
        Person primary = asTechWithMainForce();
        Person moving = asTechWithMainForce();
        Person secondary = asTechWithMainForce();
        makeSecondaryAsTech(secondary);
        secondary.setAdvancedAsTechContribution(1);
        Person campFollower = asTechWithMainForce();
        campFollower.setStatus(PersonnelStatus.CAMP_FOLLOWER);
        Unit locust = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        locust.addPilotOrSoldier(secondary);
        humanResources.invalidateActivePersonnelCache();
        humanResources.resetAsTechMinutes(campaign);
        humanResources.spendAsTechTime(campaign, null, MINUTES_LEFT_ON_THE_FIRST_DAY);
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after the day's first job");

        locust.setScenarioId(1);
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after a deployment");
        locust.setScenarioId(-1);
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after a return from battle");
        humanResources.removePerson(campaign, secondary, false);
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after a departure");
        humanResources.employCampFollower(campaign, campFollower);
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after a camp follower is employed");
        asTechWithMainForce();
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after a hire");
        moving.setParent(base.getBasePersonnel());
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after an AsTech moves to a base");
        primary.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.KIA);
        humanResources.invalidateActivePersonnelCache();
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after a death");
        humanResources.increaseAsTechPool(campaign, 2);
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after temporary AsTechs are hired");
        humanResources.decreaseAsTechPool(campaign, 1);
        assertMainPoolIsAFullDayLess(MINUTES_LEFT_ON_THE_FIRST_DAY, "after a temporary AsTech is let go");
    }

    @Test
    void anEmployedSkilledSecondaryAsTechAddsTheTimeTheDailyPoolCounts() {
        campaign.getCampaignOptions().set(CampaignOption.USE_USEFUL_AS_TECHS, true);
        Person skilledAsTech = asTechWithMainForce();
        makeSecondaryAsTech(skilledAsTech);
        skilledAsTech.setAdvancedAsTechContribution(1);
        skilledAsTech.setStatus(PersonnelStatus.CAMP_FOLLOWER);
        humanResources.invalidateActivePersonnelCache();
        humanResources.resetAsTechMinutes(campaign);

        humanResources.employCampFollower(campaign, skilledAsTech);

        assertEquals(humanResources.getPossibleAsTechPoolMinutes(campaign, null),
              humanResources.getAsTechPoolMinutes(campaign, null));
        assertEquals(humanResources.getPossibleAsTechPoolOvertime(campaign, null),
              humanResources.getAsTechPoolOvertime(campaign, null));
    }

    @Test
    void maintenanceAtABaseChargesOvertimeOnceTheMinutesRunOut() {
        asTechTeamAtBase();
        locustAtBase.setTech(techAtBase());
        campaign.getCampaignOptions().set(CampaignOption.CHECK_MAINTENANCE, true);
        campaign.setOvertime(true);
        int teamOvertime = locustAtBase.getMaintenanceTime() * FULL_ASTECH_TEAM;
        humanResources.setAsTechPoolMinutes(campaign, locustAtBase, 0);
        humanResources.setAsTechPoolOvertime(campaign, locustAtBase, teamOvertime);

        FixedDieRolls.everyDieShows(PASSING_DIE_FACE);
        maintainUntilChecked(locustAtBase);

        assertEquals(0, humanResources.getAsTechPoolMinutes(campaign, locustAtBase));
        assertEquals(0, humanResources.getAsTechPoolOvertime(campaign, locustAtBase),
              "the overtime the helpers worked is spent, so the next job cannot use it again");
    }

    @Test
    void anAsTechArrivingAtABaseMidDayAddsTheirTime() {
        asTechTeamAtBase();
        humanResources.setAsTechPoolMinutes(campaign, locustAtBase, TEAM_POOL_MINUTES - MINUTES_LEFT_ON_THE_FIRST_DAY);

        asTechAtBase();

        assertEquals(TEAM_POOL_MINUTES - MINUTES_LEFT_ON_THE_FIRST_DAY + Person.PRIMARY_ROLE_SUPPORT_TIME,
              humanResources.getAsTechPoolMinutes(campaign, locustAtBase));
    }

    @Test
    void anAsTechLeavingABaseMidDayTakesTheirTimeWithoutRestoringTimeSpent() {
        asTechTeamAtBase();
        Person leaving = asTechAtBase();
        int fullDay = TEAM_POOL_MINUTES + Person.PRIMARY_ROLE_SUPPORT_TIME;
        humanResources.setAsTechPoolMinutes(campaign, locustAtBase, fullDay - MINUTES_LEFT_ON_THE_FIRST_DAY);

        humanResources.removePerson(campaign, leaving, false);

        assertEquals(TEAM_POOL_MINUTES - MINUTES_LEFT_ON_THE_FIRST_DAY,
              humanResources.getAsTechPoolMinutes(campaign, locustAtBase));
    }

    @Test
    void anAsTechLeavingTheMainForceShrinksItsPool() {
        Person asTech = asTechWithMainForce();
        humanResources.resetAsTechMinutes(campaign);

        humanResources.removePerson(campaign, asTech, false);

        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null));
    }

    @Test
    void anAsTechLeavingABaseDoesNotShrinkTheMainPool() {
        Person asTech = asTechAtBase();

        humanResources.removePerson(campaign, asTech, false);

        assertEquals(TEAM_POOL_MINUTES, humanResources.getAsTechPoolMinutes(campaign, null));
    }

    @Test
    void theAsTechTimeNagWeighsEachPlaceOnItsOwn() {
        Unit locustWithMainForce = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        locustWithMainForce.setTech(scenario.withTech(EXP_REGULAR));
        locustAtBase.setTech(techAtBase());
        assertTrue(locustAtBase.isMaintained(), "the base's tech maintains its unit");
        int baseNeed = locustAtBase.getMaintenanceTime() * FULL_ASTECH_TEAM;
        int expectedDeficit = (int) Math.ceil(baseNeed / (double) Person.PRIMARY_ROLE_SUPPORT_TIME);

        assertEquals(expectedDeficit, InsufficientAsTechTimeNagLogic.getAsTechTimeDeficit(campaign),
              "the main force's spare AsTechs cannot maintain the base's unit");

        // Each AsTech brings a full day, so as many as the deficit cover the base's unit
        for (int i = 0; i < expectedDeficit; i++) {
            asTechAtBase();
        }

        assertEquals(0, InsufficientAsTechTimeNagLogic.getAsTechTimeDeficit(campaign));
    }
}
