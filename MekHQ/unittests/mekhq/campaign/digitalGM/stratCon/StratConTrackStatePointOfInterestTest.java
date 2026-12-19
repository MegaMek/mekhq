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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;

import mekhq.campaign.digitalGM.stratCon.StratConContractDefinition.StrategicObjectiveType;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterest;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterest.PointOfInterestStatus;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestDefinition;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestDefinitions;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConScheduledPointOfInterest;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

/**
 * Tests for how a {@link StratConTrackState} holds points of interest: adding, moving and removing them, hex
 * occupancy, trimming to a smaller sector, and surviving a save and load.
 *
 * @author Illiani
 * @since 0.51.01
 */
class StratConTrackStatePointOfInterestTest {
    private static final String OCCUPYING_TYPE_ID = "UnitTestOccupyingPointOfInterest";
    private static final String NON_OCCUPYING_TYPE_ID = "UnitTestNonOccupyingPointOfInterest";
    private static final String UNDEFINED_TYPE_ID = "UnitTestUndefinedPointOfInterest";

    private StratConTrackState track;

    @BeforeEach
    void setUp() {
        registerDefinition(OCCUPYING_TYPE_ID, true);
        registerDefinition(NON_OCCUPYING_TYPE_ID, false);

        track = new StratConTrackState();
        track.setWidth(5);
        track.setHeight(5);
    }

    @AfterEach
    void tearDown() {
        StratConPointOfInterestDefinitions.unregisterDefinition(OCCUPYING_TYPE_ID);
        StratConPointOfInterestDefinitions.unregisterDefinition(NON_OCCUPYING_TYPE_ID);
    }

    private static void registerDefinition(String typeId, boolean occupiesHex) {
        StratConPointOfInterestDefinition definition = new StratConPointOfInterestDefinition();
        definition.setTypeId(typeId);
        definition.setOccupiesHex(occupiesHex);
        StratConPointOfInterestDefinitions.registerDefinition(definition);
    }

    private static StratConPointOfInterest pointOfInterest(String typeId, int x, int y) {
        return new StratConPointOfInterest(typeId, new StratConCoords(x, y));
    }

    @Test
    void addedPointsOfInterestAreFoundByHexAndId() {
        StratConPointOfInterest occupying = pointOfInterest(OCCUPYING_TYPE_ID, 1, 1);
        StratConPointOfInterest nonOccupying = pointOfInterest(NON_OCCUPYING_TYPE_ID, 1, 1);

        assertTrue(track.addPointOfInterest(occupying));
        assertTrue(track.addPointOfInterest(nonOccupying));

        assertEquals(List.of(occupying, nonOccupying), track.getPointsOfInterest(new StratConCoords(1, 1)));
        assertTrue(track.getPointsOfInterest(new StratConCoords(2, 2)).isEmpty());
        assertSame(occupying, track.getPointOfInterest(occupying.getId()));
        assertSame(occupying, track.getOccupyingPointOfInterest(new StratConCoords(1, 1)));
        assertNull(track.getPointOfInterest("no such id"));
    }

    @Test
    void addRefusesMissingOrOutOfBoundsCoordsAndDuplicateIds() {
        StratConPointOfInterest withoutCoords = new StratConPointOfInterest();
        withoutCoords.setTypeId(NON_OCCUPYING_TYPE_ID);
        assertFalse(track.addPointOfInterest(withoutCoords));

        assertFalse(track.addPointOfInterest(pointOfInterest(NON_OCCUPYING_TYPE_ID, 5, 0)));
        assertFalse(track.addPointOfInterest(pointOfInterest(NON_OCCUPYING_TYPE_ID, -1, 0)));

        StratConPointOfInterest original = pointOfInterest(NON_OCCUPYING_TYPE_ID, 0, 0);
        assertTrue(track.addPointOfInterest(original));

        StratConPointOfInterest duplicate = pointOfInterest(NON_OCCUPYING_TYPE_ID, 1, 0);
        duplicate.setId(original.getId());
        assertFalse(track.addPointOfInterest(duplicate));

        assertEquals(1, track.getPointsOfInterest().size());
    }

    @Test
    void occupyingPointsOfInterestOccupyTheirHex() {
        StratConCoords coords = new StratConCoords(2, 2);
        assertFalse(track.isHexOccupied(coords));

        track.addPointOfInterest(pointOfInterest(NON_OCCUPYING_TYPE_ID, 2, 2));
        assertFalse(track.isHexOccupied(coords), "a non-occupying point of interest leaves the hex free");

        track.addPointOfInterest(pointOfInterest(OCCUPYING_TYPE_ID, 2, 2));
        assertTrue(track.isHexOccupied(coords));
    }

    @Test
    void undefinedPointsOfInterestDoNotOccupyTheirHex() {
        track.addPointOfInterest(pointOfInterest(UNDEFINED_TYPE_ID, 2, 2));

        assertFalse(track.isHexOccupied(new StratConCoords(2, 2)));
    }

    @Test
    void facilitiesAndScenariosOccupyTheirHex() {
        StratConCoords facilityCoords = new StratConCoords(0, 0);
        track.addFacility(facilityCoords, new StratConFacility());
        assertTrue(track.isHexOccupied(facilityCoords));

        StratConCoords scenarioCoords = new StratConCoords(1, 0);
        StratConScenario scenario = new StratConScenario();
        scenario.setCoords(scenarioCoords);
        track.getScenarios().put(scenarioCoords, scenario);
        assertTrue(track.isHexOccupied(scenarioCoords));
    }

    @Test
    void occupyingPointOfInterestCannotJoinAnOccupiedHex() {
        StratConCoords facilityCoords = new StratConCoords(0, 0);
        track.addFacility(facilityCoords, new StratConFacility());

        assertFalse(track.addPointOfInterest(pointOfInterest(OCCUPYING_TYPE_ID, 0, 0)),
              "an occupying point of interest cannot share a facility's hex");
        assertTrue(track.addPointOfInterest(pointOfInterest(NON_OCCUPYING_TYPE_ID, 0, 0)),
              "a non-occupying point of interest can share a facility's hex");

        assertTrue(track.addPointOfInterest(pointOfInterest(OCCUPYING_TYPE_ID, 1, 1)));
        assertFalse(track.addPointOfInterest(pointOfInterest(OCCUPYING_TYPE_ID, 1, 1)),
              "two occupying points of interest cannot share a hex");
    }

    @Test
    void moveUpdatesHexLookupAndRespectsOccupancy() {
        StratConPointOfInterest occupying = pointOfInterest(OCCUPYING_TYPE_ID, 0, 0);
        track.addPointOfInterest(occupying);
        track.addFacility(new StratConCoords(3, 3), new StratConFacility());

        assertFalse(track.movePointOfInterest(occupying.getId(), new StratConCoords(3, 3)),
              "cannot move onto an occupied hex");
        assertFalse(track.movePointOfInterest(occupying.getId(), new StratConCoords(9, 9)),
              "cannot move off the sector");
        assertFalse(track.movePointOfInterest("no such id", new StratConCoords(1, 1)));
        assertTrue(track.movePointOfInterest(occupying.getId(), new StratConCoords(0, 0)),
              "moving to where it already is succeeds");

        assertTrue(track.movePointOfInterest(occupying.getId(), new StratConCoords(2, 1)));
        assertEquals(new StratConCoords(2, 1), occupying.getCoords());
        assertTrue(track.getPointsOfInterest(new StratConCoords(0, 0)).isEmpty());
        assertEquals(List.of(occupying), track.getPointsOfInterest(new StratConCoords(2, 1)));
        assertFalse(track.isHexOccupied(new StratConCoords(0, 0)));
        assertTrue(track.isHexOccupied(new StratConCoords(2, 1)));
    }

    @Test
    void nonOccupyingPointOfInterestCanMoveOntoAnOccupiedHex() {
        StratConPointOfInterest nonOccupying = pointOfInterest(NON_OCCUPYING_TYPE_ID, 0, 0);
        track.addPointOfInterest(nonOccupying);
        track.addFacility(new StratConCoords(3, 3), new StratConFacility());

        assertTrue(track.movePointOfInterest(nonOccupying.getId(), new StratConCoords(3, 3)));
    }

    @Test
    void removeReturnsThePointOfInterestAndClearsItsHex() {
        StratConPointOfInterest occupying = pointOfInterest(OCCUPYING_TYPE_ID, 4, 4);
        track.addPointOfInterest(occupying);

        assertSame(occupying, track.removePointOfInterest(occupying.getId()));
        assertNull(track.removePointOfInterest(occupying.getId()));
        assertTrue(track.getPointsOfInterest().isEmpty());
        assertTrue(track.getPointsOfInterest(new StratConCoords(4, 4)).isEmpty());
        assertFalse(track.isHexOccupied(new StratConCoords(4, 4)));
    }

    @Test
    void trimToBoundsLeavesEveryPointOfInterestForTheCallerToRelocate() {
        StratConPointOfInterest outsideNonOccupying = pointOfInterest(NON_OCCUPYING_TYPE_ID, 4, 4);
        StratConPointOfInterest outsideOccupying = pointOfInterest(OCCUPYING_TYPE_ID, 4, 3);
        track.addPointOfInterest(outsideNonOccupying);
        track.addPointOfInterest(outsideOccupying);

        track.setWidth(3);
        track.setHeight(3);
        track.trimToBounds();

        assertEquals(List.of(outsideNonOccupying, outsideOccupying), track.getPointsOfInterest(),
              "points of interest may carry objectives, so trimming the ground never destroys them");
    }

    @Test
    void occupiedHexCountCountsSharedHexesOnce() {
        StratConCoords facilityCoords = new StratConCoords(0, 0);
        track.addFacility(facilityCoords, new StratConFacility());
        StratConScenario scenario = new StratConScenario();
        scenario.setCoords(facilityCoords);
        track.getScenarios().put(facilityCoords, scenario);

        track.addPointOfInterest(pointOfInterest(OCCUPYING_TYPE_ID, 1, 1));
        track.addPointOfInterest(pointOfInterest(NON_OCCUPYING_TYPE_ID, 2, 2));
        track.addPointOfInterest(pointOfInterest(UNDEFINED_TYPE_ID, 3, 3));

        assertEquals(2, track.getOccupiedHexCount(),
              "the facility scenario's hex and the occupying point of interest's hex; the others leave theirs free");
    }

    @Test
    void clearForRegenerationKeepsPointsOfInterest() {
        track.addPointOfInterest(pointOfInterest(NON_OCCUPYING_TYPE_ID, 1, 1));

        track.clearForRegeneration();

        assertEquals(1, track.getPointsOfInterest().size());
    }

    @Test
    void setPointsOfInterestRebuildsHexLookup() {
        StratConPointOfInterest first = pointOfInterest(NON_OCCUPYING_TYPE_ID, 1, 1);
        track.addPointOfInterest(first);
        assertEquals(List.of(first), track.getPointsOfInterest(new StratConCoords(1, 1)));

        StratConPointOfInterest replacement = pointOfInterest(NON_OCCUPYING_TYPE_ID, 2, 2);
        track.setPointsOfInterest(new ArrayList<>(List.of(replacement)));

        assertTrue(track.getPointsOfInterest(new StratConCoords(1, 1)).isEmpty());
        assertEquals(List.of(replacement), track.getPointsOfInterest(new StratConCoords(2, 2)));

        track.setPointsOfInterest(null);
        assertNotNull(track.getPointsOfInterest());
        assertTrue(track.getPointsOfInterest().isEmpty());
    }

    @Test
    void pointsOfInterestSurviveSaveAndLoad() throws Exception {
        StratConPointOfInterest full = pointOfInterest(OCCUPYING_TYPE_ID, 2, 3);
        full.setOwner(ForceAlignment.Opposing);
        full.setStatus(PointOfInterestStatus.RESOLVED);
        full.setRevealed(true);
        full.setExpiryDate(LocalDate.of(3025, 7, 4));
        full.setDisplayNameOverride("Named Point");
        full.setDescriptionOverride("Described point.");
        full.setStateValue("claimedBy", "7");
        full.setLinkedScenarioId(42);
        track.addPointOfInterest(full);

        // neutral, never expiring, no overrides or state
        StratConPointOfInterest bare = pointOfInterest(NON_OCCUPYING_TYPE_ID, 2, 3);
        track.addPointOfInterest(bare);

        StratConTrackState reloadedTrack = saveAndLoad(track);

        assertEquals(2, reloadedTrack.getPointsOfInterest().size());

        StratConPointOfInterest reloadedFull = reloadedTrack.getPointOfInterest(full.getId());
        assertNotNull(reloadedFull);
        assertEquals(OCCUPYING_TYPE_ID, reloadedFull.getTypeId());
        assertEquals(new StratConCoords(2, 3), reloadedFull.getCoords());
        assertEquals(ForceAlignment.Opposing, reloadedFull.getOwner());
        assertEquals(PointOfInterestStatus.RESOLVED, reloadedFull.getStatus());
        assertTrue(reloadedFull.isRevealed());
        assertEquals(LocalDate.of(3025, 7, 4), reloadedFull.getExpiryDate());
        assertEquals("Named Point", reloadedFull.getDisplayNameOverride());
        assertEquals("Described point.", reloadedFull.getDescriptionOverride());
        assertEquals("7", reloadedFull.getStateValue("claimedBy"));
        assertEquals(42, reloadedFull.getLinkedScenarioId());

        StratConPointOfInterest reloadedBare = reloadedTrack.getPointOfInterest(bare.getId());
        assertNotNull(reloadedBare);
        assertNull(reloadedBare.getOwner());
        assertEquals(PointOfInterestStatus.ACTIVE, reloadedBare.getStatus());
        assertFalse(reloadedBare.isRevealed());
        assertNull(reloadedBare.getExpiryDate());
        assertNull(reloadedBare.getDisplayNameOverride());
        assertTrue(reloadedBare.getState().isEmpty());
        assertNull(reloadedBare.getLinkedScenarioId());

        assertEquals(2, reloadedTrack.getPointsOfInterest(new StratConCoords(2, 3)).size(),
              "the hex lookup is rebuilt after loading");
        assertFalse(reloadedTrack.isHexOccupied(new StratConCoords(2, 3)),
              "a resolved point of interest no longer occupies its hex, and the other never did");
    }

    @Test
    void sectorsSavedWithoutPointsOfInterestLoadWithAnEmptyList() throws Exception {
        StratConTrackState reloadedTrack = saveAndLoad(track);

        assertNotNull(reloadedTrack.getPointsOfInterest());
        assertTrue(reloadedTrack.getPointsOfInterest().isEmpty());
    }

    @Test
    void pointOfInterestObjectivesSurviveSaveAndLoad() throws Exception {
        StratConPointOfInterest pointOfInterest = pointOfInterest(OCCUPYING_TYPE_ID, 1, 1);
        track.addPointOfInterest(pointOfInterest);
        StratConStrategicObjective objective = new StratConStrategicObjective();
        objective.setObjectiveType(StrategicObjectiveType.PointOfInterest);
        objective.setPointOfInterestId(pointOfInterest.getId());
        objective.setDesiredObjectiveCount(1);
        track.addStrategicObjective(objective);

        StratConTrackState reloadedTrack = saveAndLoad(track);

        assertEquals(1, reloadedTrack.getStrategicObjectives().size());
        StratConStrategicObjective reloadedObjective = reloadedTrack.getStrategicObjectives().get(0);
        assertEquals(StrategicObjectiveType.PointOfInterest, reloadedObjective.getObjectiveType());
        assertEquals(pointOfInterest.getId(), reloadedObjective.getPointOfInterestId());
        assertNotNull(reloadedObjective.getPointOfInterest(reloadedTrack),
              "the objective still finds its point of interest after loading");
    }

    @Test
    void facilityObjectiveCombatBonusFlagsSurviveSaveAndLoad() throws Exception {
        StratConStrategicObjective unpaid = new StratConStrategicObjective();
        unpaid.setObjectiveType(StrategicObjectiveType.FacilityDestruction);
        unpaid.setObjectiveCoords(new StratConCoords(1, 1));
        unpaid.setCombatBonusOnCompletion(true);
        track.addStrategicObjective(unpaid);

        StratConStrategicObjective paid = new StratConStrategicObjective();
        paid.setObjectiveType(StrategicObjectiveType.FacilityDestruction);
        paid.setObjectiveCoords(new StratConCoords(2, 2));
        paid.setCombatBonusOnCompletion(true);
        paid.setCombatBonusPaid(true);
        track.addStrategicObjective(paid);

        StratConStrategicObjective neverPays = new StratConStrategicObjective();
        neverPays.setObjectiveType(StrategicObjectiveType.FacilityDestruction);
        neverPays.setObjectiveCoords(new StratConCoords(3, 3));
        track.addStrategicObjective(neverPays);

        StratConTrackState reloadedTrack = saveAndLoad(track);

        StratConStrategicObjective reloadedUnpaid = reloadedTrack.getObjectivesByCoords().get(new StratConCoords(1, 1));
        assertTrue(reloadedUnpaid.isCombatBonusOnCompletion());
        assertFalse(reloadedUnpaid.isCombatBonusPaid());

        StratConStrategicObjective reloadedPaid = reloadedTrack.getObjectivesByCoords().get(new StratConCoords(2, 2));
        assertTrue(reloadedPaid.isCombatBonusOnCompletion());
        assertTrue(reloadedPaid.isCombatBonusPaid(), "a paid objective stays paid, so loading never pays it again");

        StratConStrategicObjective reloadedNeverPays = reloadedTrack.getObjectivesByCoords()
                                                             .get(new StratConCoords(3, 3));
        assertFalse(reloadedNeverPays.isCombatBonusOnCompletion());
        assertFalse(reloadedNeverPays.isCombatBonusPaid());
    }

    @Test
    void escalationAndScheduledPointsOfInterestSurviveSaveAndLoad() throws Exception {
        StratConCampaignState campaignState = new StratConCampaignState();
        campaignState.addTrack(track);
        campaignState.setEscalation(37);
        campaignState.setContractsUseSpecialMechanics(true);

        StratConScheduledPointOfInterest marked = new StratConScheduledPointOfInterest(LocalDate.of(3025, 8, 1),
              OCCUPYING_TYPE_ID,
              true);
        marked.getInitialState().put("realTarget", "true");
        campaignState.addScheduledPointOfInterest(marked);
        campaignState.addScheduledPointOfInterest(new StratConScheduledPointOfInterest(LocalDate.of(3025, 9, 15),
              NON_OCCUPYING_TYPE_ID,
              false));

        StratConCampaignState reloadedState = saveAndLoad(campaignState);

        assertEquals(37, reloadedState.getEscalation());
        assertTrue(reloadedState.isContractsUseSpecialMechanics(),
              "the special-mechanics snapshot taken at acceptance survives loading");

        List<StratConScheduledPointOfInterest> reloadedSchedule = reloadedState.getScheduledPointsOfInterest();
        assertEquals(2, reloadedSchedule.size());

        StratConScheduledPointOfInterest reloadedMarked = reloadedSchedule.get(0);
        assertEquals(LocalDate.of(3025, 8, 1), reloadedMarked.getSpawnDate());
        assertEquals(OCCUPYING_TYPE_ID, reloadedMarked.getTypeId());
        assertTrue(reloadedMarked.isStrategicObjective());
        assertEquals("true", reloadedMarked.getInitialState().get("realTarget"));

        StratConScheduledPointOfInterest reloadedPlain = reloadedSchedule.get(1);
        assertEquals(LocalDate.of(3025, 9, 15), reloadedPlain.getSpawnDate());
        assertFalse(reloadedPlain.isStrategicObjective());
        assertTrue(reloadedPlain.getInitialState().isEmpty());
    }

    private static StratConTrackState saveAndLoad(StratConTrackState track) throws Exception {
        StratConCampaignState campaignState = new StratConCampaignState();
        campaignState.addTrack(track);

        StratConCampaignState reloadedState = saveAndLoad(campaignState);
        assertEquals(1, reloadedState.getTracks().size());
        return reloadedState.getTrack(0);
    }

    private static StratConCampaignState saveAndLoad(StratConCampaignState campaignState) throws Exception {
        StringWriter stringWriter = new StringWriter();
        try (PrintWriter printWriter = new PrintWriter(stringWriter)) {
            campaignState.Serialize(printWriter);
        }

        Document document = DocumentBuilderFactory.newInstance()
                                  .newDocumentBuilder()
                                  .parse(new ByteArrayInputStream(stringWriter.toString()
                                                                        .getBytes(StandardCharsets.UTF_8)));

        StratConCampaignState reloadedState = StratConCampaignState.Deserialize(document.getDocumentElement());
        assertNotNull(reloadedState, "the campaign state should load back");
        return reloadedState;
    }
}
