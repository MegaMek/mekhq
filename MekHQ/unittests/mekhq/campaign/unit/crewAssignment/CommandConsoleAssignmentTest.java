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
package mekhq.campaign.unit.crewAssignment;

import static mekhq.campaign.unit.crewAssignment.SeatType.CONSOLE_OPERATOR;
import static mekhq.campaign.unit.crewAssignment.SeatType.PILOT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;

import megamek.Version;
import megamek.common.loaders.MekSummary;
import megamek.common.units.Crew;
import mekhq.MHQOptions;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.familiarity.Familiarity;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Unit;
import mekhq.utilities.MHQXMLUtility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import testUtilities.MHQTestUtilities;

class CommandConsoleAssignmentTest {
    private final AssignmentPlan plan = new AssignmentPlan(false, false);
    private Campaign campaign;
    private Unit orion;
    private Person veteran;
    private Person rookie;

    @BeforeEach
    void setUp() {
        if (SkillType.lookupHash == null) {
            SkillType.initializeTypes();
        }
        campaign = MHQTestUtilities.getTestCampaign();
        orion = campaign.addNewUnit(MekSummary.loadEntity("Orion ON1-V-DC"), false, 0, PartQuality.QUALITY_D);
        veteran = warrior("Veteran", 3, 5);
        rookie = warrior("Rookie", 7, 6);
    }

    private Person warrior(String name, int gunnery, int piloting) {
        Person person = new Person(name, "Test", campaign);
        person.setPrimaryRoleDirect(PersonnelRole.MEKWARRIOR);
        person.addSkill(SkillType.S_GUN_MEK, 8 - gunnery, 0);
        person.addSkill(SkillType.S_PILOT_MEK, 8 - piloting, 0);
        campaign.importPerson(person);
        return person;
    }

    @Test
    void bothSeatsRequireQualifiedMekWarriors() {
        assertEquals(List.of(PILOT, CONSOLE_OPERATOR), plan.seatsOf(orion).stream().map(CrewSeat::type).toList());
        veteran.setPrimaryRoleDirect(PersonnelRole.DOCTOR);
        rookie.removeSkill(SkillType.S_PILOT_MEK);
        for (SeatType type : List.of(PILOT, CONSOLE_OPERATOR)) {
            assertFalse(plan.canStage(veteran, orion, type));
            assertFalse(plan.canStage(rookie, orion, type));
        }
        veteran.setSecondaryRoleDirect(PersonnelRole.MEKWARRIOR);
        assertTrue(plan.canStage(veteran, orion, CONSOLE_OPERATOR));
        assertTrue(plan.canStage(veteran, orion, PILOT));
    }

    @Test
    void legacyDriverOrderAndDeliberateSwapSurviveDeploymentAndReload() throws Exception {
        orion.addPilotOrSoldier(veteran);
        orion.addPilotOrSoldier(rookie);
        reload();
        assertCrew(veteran, rookie);
        int entries = orion.getCrewLog().size();
        assertTrue(plan.swapConsoleSeats(orion));
        assertEquals(PILOT, plan.plannedSeatOf(rookie));
        assertEquals(CONSOLE_OPERATOR, plan.plannedSeatOf(veteran));
        assertTrue(plan.undo());
        assertTrue(plan.isEmpty());
        assertTrue(plan.swapConsoleSeats(orion));
        commit(2);
        assertEquals(entries, orion.getCrewLog().size());
        assertCrew(rookie, veteran);
        reload();
        assertCrew(rookie, veteran);
    }

    @Test
    void operatorCanBeAssignedFirstAndKeepsTheirSeatWhenPilotChanges() throws Exception {
        assertTrue(plan.stage(rookie, orion, CONSOLE_OPERATOR));
        commit(1);
        reload();
        assertEquals(1, plan.openSeats(orion, PILOT));
        assertEquals(0, plan.openSeats(orion, CONSOLE_OPERATOR));
        Crew crew = orion.getEntity().getCrew();
        assertTrue(crew.isMissing(0));
        assertSlot(crew, 1, rookie);
        assertEquals(1, crew.getCurrentPilotIndex());
        assertTrue(plan.stage(veteran, orion, PILOT));
        commit(1);
        assertCrew(veteran, rookie);
        Person replacement = warrior("Replacement", 4, 4);
        assertTrue(plan.stageReplacement(replacement, veteran));
        commit(2);
        assertCrew(replacement, rookie);
        orion.remove(rookie, false);
        assertSlot(crew, 0, replacement);
        assertTrue(crew.isMissing(1));
        assertEquals("-1", crew.getExternalIdAsString(1));
    }

    @Test
    void removingPilotPreservesOperatorUntilCrewIsCleared() throws Exception {
        orion.addPilotOrSoldier(veteran);
        orion.addPilotOrSoldier(rookie);
        orion.remove(veteran, false);
        reload();
        Crew crew = orion.getEntity().getCrew();
        assertTrue(crew.isMissing(0));
        assertSlot(crew, 1, rookie);

        orion.clearCrew();
        orion.addPilotOrSoldier(veteran);
        assertSlot(crew, 0, veteran);
        assertTrue(crew.isMissing(1));
    }

    @Test
    void loneOperatorKeepsThePilotSeatVacantAfterMothballAndReload() throws Exception {
        orion.addConsoleOperator(rookie, null, false);
        mothballAndReload();
        orion.completeActivation();

        assertOperatorOnly();
    }

    @Test
    void missingPilotDoesNotPromoteTheSavedOperatorOnActivation() throws Exception {
        orion.addPilotOrSoldier(veteran);
        orion.addPilotOrSoldier(rookie);
        mothballAndReload();
        campaign.getPlayerForce().getHumanResources().removePerson(campaign, veteran, false);
        orion.completeActivation();

        assertOperatorOnly();
    }

    @Test
    void singleDriverWithoutAVacancyMarkerRestoresAsPilot() throws Exception {
        orion.addPilotOrSoldier(veteran);
        mothballAndReload();
        orion.completeActivation();

        assertEquals(veteran, orion.getCommandConsolePilot());
        assertNull(orion.getConsoleOperator());
        Crew crew = orion.getEntity().getCrew();
        assertSlot(crew, 0, veteran);
        assertTrue(crew.isMissing(1));
    }

    @Test
    void mothballRestoresBothSeatsInSavedDriverOrder() throws Exception {
        orion.addPilotOrSoldier(rookie);
        orion.addPilotOrSoldier(veteran);
        mothballAndReload();
        orion.completeActivation();

        assertCrew(rookie, veteran);
    }

    private void mothballAndReload() throws Exception {
        MHQOptions options = mock(MHQOptions.class);
        when(options.getSaveMothballState()).thenReturn(true);
        try (var mekHQ = mockStatic(MekHQ.class, CALLS_REAL_METHODS)) {
            mekHQ.when(MekHQ::getMHQOptions).thenReturn(options);
            orion.startMothballing(null, true);
        }
        reload();
        assertTrue(orion.isMothballed());
        assertTrue(orion.hasPendingMothballRestore());
        assertTrue(orion.getCrew().isEmpty());
    }

    private void assertOperatorOnly() {
        assertNull(orion.getCommandConsolePilot());
        assertEquals(rookie, orion.getConsoleOperator());
        assertEquals(List.of(rookie), orion.getDrivers());
        assertTrue(orion.getGunners().contains(rookie));
        Crew crew = orion.getEntity().getCrew();
        assertTrue(crew.isMissing(0));
        assertSlot(crew, 1, rookie);
    }

    @Test
    void firstRefreshUsesTheOrionEvenBeforePersonnelReferencesResolve() {
        campaign.getCampaignOptions().set(CampaignOption.CHASSIS_FAMILIARITY_MODE, Familiarity.HARD);
        orion.addPilotOrSoldier(veteran);
        orion.addPilotOrSoldier(rookie);
        Crew crew = orion.getEntity().getCrew();
        int pilotGunnery = crew.getGunnery(0);
        int operatorPiloting = crew.getPiloting(1);
        veteran.setUnit(null);
        rookie.setUnit(null);

        orion.resetPilotAndEntity();

        assertEquals(pilotGunnery, crew.getGunnery(0));
        assertEquals(operatorPiloting, crew.getPiloting(1));
    }

    @Test
    void blockedSwapLeavesBothCrewInTheirOriginalSeats() {
        orion.addPilotOrSoldier(veteran);
        orion.addPilotOrSoldier(rookie);
        assertTrue(plan.swapConsoleSeats(orion));
        rookie.setPrimaryRoleDirect(PersonnelRole.DOCTOR);

        var report = CrewAssignmentService.commit(plan, false, campaign.getLocalDate());

        assertEquals(2, report.skippedCount());
        assertEquals(0, report.appliedCount());
        assertEquals(List.of(veteran, rookie), orion.getDrivers());
    }

    @Test
    void swappingAndReplacingTheNewOperatorKeepsTheNewPilot() {
        orion.addPilotOrSoldier(veteran);
        orion.addPilotOrSoldier(rookie);
        assertTrue(plan.swapConsoleSeats(orion));
        Person replacement = warrior("Replacement", 4, 4);
        assertTrue(plan.stageReplacement(replacement, veteran));
        commit(3);
        assertCrew(rookie, replacement);
    }

    @Test
    void swappingStagedCrewDoesNotDependOnCommitOrder() {
        assertTrue(plan.stage(veteran, orion, PILOT));
        assertTrue(plan.stage(rookie, orion, CONSOLE_OPERATOR));
        assertTrue(plan.swapConsoleSeats(orion));
        commit(2);
        assertCrew(rookie, veteran);
    }

    private void commit(int expected) {
        var report = CrewAssignmentService.commit(plan, true, campaign.getLocalDate());
        assertTrue(report.skipped().isEmpty(), report.skipped().toString());
        assertEquals(expected, report.appliedCount());
    }

    private void assertCrew(Person pilot, Person operator) {
        assertEquals(List.of(pilot, operator), orion.getDrivers());
        assertEquals(PILOT, plan.plannedSeatOf(pilot));
        assertEquals(CONSOLE_OPERATOR, plan.plannedSeatOf(operator));
        Crew crew = orion.getEntity().getCrew();
        crew.setCurrentPilot(1);
        orion.resetPilotAndEntity();
        assertEquals(0, crew.getCurrentPilotIndex());
        assertEquals(0, crew.getCurrentGunnerIndex());
        assertSlot(crew, 0, pilot);
        assertSlot(crew, 1, operator);
    }

    private void assertSlot(Crew crew, int slot, Person person) {
        assertFalse(crew.isMissing(slot));
        assertEquals(person.getFullTitle(), crew.getName(slot));
        assertEquals(person.getId().toString(), crew.getExternalIdAsString(slot));
        assertEquals(person.getSkill(SkillType.S_GUN_MEK).getFinalSkillValue(person.getSkillModifierData()),
              crew.getGunnery(slot));
        assertEquals(person.getSkill(SkillType.S_PILOT_MEK).getFinalSkillValue(person.getSkillModifierData()),
              crew.getPiloting(slot));
    }

    private void reload() throws Exception {
        StringWriter xml = new StringWriter();
        orion.writeToXML(new PrintWriter(xml), 0);
        Element element = MHQXMLUtility.newSafeDocumentBuilder()
                                .parse(new InputSource(new StringReader(xml.toString()))).getDocumentElement();
        orion = Unit.generateInstanceFromXML(element, new Version("0.51.01.16"), campaign);
        assertNotNull(orion);
        orion.setCampaign(campaign);
        orion.fixReferences(campaign);
        for (Person driver : orion.getDrivers()) {
            driver.setUnit(orion);
        }
        orion.resetPilotAndEntity();
        plan.refreshSeats();
    }
}
