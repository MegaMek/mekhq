/*
 * Copyright (C) 2020-2025 The MegaMek Team. All Rights Reserved.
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

import static mekhq.campaign.enums.CampaignTransportType.SHIP_TRANSPORT;
import static mekhq.campaign.enums.CampaignTransportType.TACTICAL_TRANSPORT;
import static mekhq.campaign.unit.enums.TransporterType.CARGO_BAY;
import static mekhq.campaign.unit.enums.TransporterType.INFANTRY_BAY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static testUtilities.MHQTestUtilities.getTestCampaign;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.util.Set;
import java.util.UUID;
import java.util.Vector;
import javax.swing.JMenu;
import javax.swing.SwingUtilities;

import megamek.common.bays.ASFBay;
import megamek.common.bays.Bay;
import megamek.common.bays.CargoBay;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.Transporter;
import megamek.common.game.Game;
import megamek.common.units.Aero;
import megamek.common.units.AeroSpaceFighter;
import megamek.common.units.ConvInfantry;
import megamek.common.units.Dropship;
import megamek.common.units.Entity;
import megamek.common.units.EntityMovementMode;
import megamek.common.units.Mek;
import megamek.common.units.VTOL;
import mekhq.campaign.Campaign;
import mekhq.campaign.enums.CampaignTransportType;
import mekhq.campaign.force.FormationType;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.utilities.CampaignTransportUtilities;
import mekhq.gui.menus.AssignForceToTacticalTransportMenu;
import mekhq.gui.menus.TransportAssignmentMenus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

public class UnitTransportTest {

    @BeforeAll
    static void before() {
        EquipmentType.initializeTypes();
    }

    private static Unit importUnit(Campaign campaign, Entity entity) {
        entity.setOwner(campaign.getPlayer());
        Unit unit = new Unit(entity, campaign);
        unit.setId(UUID.randomUUID());
        unit.setFormationId(0);
        campaign.importUnit(unit);
        return unit;
    }

    private static Unit cargoFerret(Campaign campaign) {
        VTOL ferret = new VTOL();
        ferret.setChassis("Ferret Light Scout VTOL");
        ferret.setModel("(Cargo)");
        ferret.setWeight(5);
        ferret.addTransporter(new CargoBay(2.5, 1, 1));
        Unit transport = importUnit(campaign, ferret);
        transport.setTempCrew(PersonnelRole.VEHICLE_CREW_VTOL, transport.getFullCrewSize());
        return transport;
    }

    private static ConvInfantry footPlatoon(int squads) {
        ConvInfantry infantry = new ConvInfantry();
        infantry.setSquadSize(7);
        infantry.setSquadCount(squads);
        infantry.autoSetInternal();
        return infantry;
    }

    @ParameterizedTest
    @CsvSource({ "2, 14, 1.0", "4, 28, 0.0", "4, 7, 0.0" })
    void tacticalCargoReservesFullStrengthWeightUntilReleased(int squads, int survivors, double remaining)
          throws Exception {
        Campaign campaign = getTestCampaign();
        Unit ferret = cargoFerret(campaign);
        ConvInfantry infantry = footPlatoon(squads);
        infantry.setInternal(survivors, ConvInfantry.LOC_INFANTRY);
        Unit platoon = importUnit(campaign, infantry);
        Set<Unit> selection = Set.of(platoon);

        assertTrue(ferret.getEntity().canLoad(infantry, false));
        SwingUtilities.invokeAndWait(() -> {
            var menu = new AssignForceToTacticalTransportMenu(campaign, selection);
            assertEquals(1, menu.getItemCount());
            JMenu cargo = assertInstanceOf(JMenu.class, menu.getItem(0));
            cargo.getItem(0).doClick(0);
        });
        assertEquals(ferret, platoon.getTacticalTransportAssignment().getTransport());
        assertEquals(remaining, ferret.getCurrentTransportCapacity(TACTICAL_TRANSPORT, CARGO_BAY));
        assertEquals(remaining, ferret.getCargoCapacity(0, FormationType.CONVOY));
        assertTrue(campaign.getTransportsByType(TACTICAL_TRANSPORT, CARGO_BAY, 1.5).isEmpty());

        TransportAssignmentMenus.unassignFromTransport(campaign, TACTICAL_TRANSPORT, selection);
        assertFalse(platoon.hasTacticalTransportAssignment());
        assertEquals(2.5, ferret.getCurrentTransportCapacity(TACTICAL_TRANSPORT, CARGO_BAY));
        assertEquals(2.5, ferret.getCargoCapacity(0, FormationType.CONVOY));
        assertEquals(Set.of(ferret), campaign.getTransportsByType(TACTICAL_TRANSPORT, CARGO_BAY, 2.5));
    }

    @Test
    void tacticalCargoRejectsOverweightUnitsAndCombinedLoadsEvenAfterCasualties() throws Exception {
        Campaign campaign = getTestCampaign();
        cargoFerret(campaign);
        ConvInfantry motorized = footPlatoon(2);
        motorized.setMovementMode(EntityMovementMode.INF_MOTORIZED);
        motorized.setInternal(7, ConvInfantry.LOC_INFANTRY);
        Unit tooHeavy = importUnit(campaign, motorized);

        ConvInfantry infantry = footPlatoon(2);
        infantry.setInternal(7, ConvInfantry.LOC_INFANTRY);
        Set<Unit> selection = Set.of(importUnit(campaign, infantry), importUnit(campaign, footPlatoon(2)));

        SwingUtilities.invokeAndWait(() -> {
            assertEquals(0, new AssignForceToTacticalTransportMenu(campaign, Set.of(tooHeavy)).getItemCount());
            assertEquals(0, new AssignForceToTacticalTransportMenu(campaign, selection).getItemCount());
        });
    }

    @Test
    void shipTransportStillRequiresAnInfantryBay() {
        ConvInfantry infantry = footPlatoon(2);
        assertEquals(Set.of(INFANTRY_BAY),
              CampaignTransportUtilities.mapICarryableToTransporters(SHIP_TRANSPORT, infantry));
        assertEquals(5.0, CampaignTransportUtilities.transportCapacityUsage(INFANTRY_BAY, infantry));
    }

    @ParameterizedTest
    @EnumSource(value = CampaignTransportType.class)
    public void basicTransportedUnits(CampaignTransportType campaignTransportType) {
        Game mockGame = mock(Game.class);
        Campaign mockCampaign = mockCampaign();


        Unit transport = new Unit();
        when(mockCampaign.getGame()).thenReturn(mockGame);
        mockCampaign.importUnit(transport);


        // We start with empty transport bays
        assertFalse(transport.hasTransportedUnits(campaignTransportType));
        assertNotNull(transport.getTransportedUnits(campaignTransportType));
        assertTrue(transport.getTransportedUnits(campaignTransportType).isEmpty());

        // Create a fake unit to transport
        Unit mockUnit = mock(Unit.class);
        when(mockUnit.getId()).thenReturn(UUID.randomUUID());

        // Add a transported unit
        transport.addTransportedUnit(campaignTransportType, mockUnit);

        // Now we should have units
        assertTrue(transport.hasTransportedUnits(campaignTransportType));
        assertEquals(1, transport.getTransportedUnits(campaignTransportType).size());
        assertTrue(transport.getTransportedUnits(campaignTransportType).contains(mockUnit));

        // Adding the same unit again...
        transport.addTransportedUnit(campaignTransportType, mockUnit);

        // ... should leave everything the same.
        assertTrue(transport.hasTransportedUnits(campaignTransportType));
        assertEquals(1, transport.getTransportedUnits(campaignTransportType).size());
        assertTrue(transport.getTransportedUnits(campaignTransportType).contains(mockUnit));

        Unit mockOtherUnit = mock(Unit.class);
        when(mockOtherUnit.getId()).thenReturn(UUID.randomUUID());

        // We should not be able to remove an unknown unit
        transport.removeTransportedUnit(campaignTransportType, mockOtherUnit);

        // But we can add at least one more unit...
        transport.addTransportedUnit(campaignTransportType, mockOtherUnit);

        assertTrue(transport.hasTransportedUnits(campaignTransportType));
        assertEquals(2, transport.getTransportedUnits(campaignTransportType).size());
        assertTrue(transport.getTransportedUnits(campaignTransportType).contains(mockUnit));
        assertTrue(transport.getTransportedUnits(campaignTransportType).contains(mockOtherUnit));

        // ... and removing the first...
        assertTrue(transport.removeTransportedUnit(campaignTransportType, mockUnit));

        // ... should leave us with just that one other unit.
        assertTrue(transport.hasTransportedUnits(campaignTransportType));
        assertEquals(1, transport.getTransportedUnits(campaignTransportType).size());
        assertTrue(transport.getTransportedUnits(campaignTransportType).contains(mockOtherUnit));

        // ... and clearing out our transport bays...
        transport.clearTransportedUnits(campaignTransportType);

        // ... should leave us empty again.
        assertFalse(transport.hasTransportedUnits(campaignTransportType));
        assertNotNull(transport.getTransportedUnits(campaignTransportType));
        assertTrue(transport.getTransportedUnits(campaignTransportType).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = CampaignTransportType.class)
    public void isCarryingAeroAndGround(CampaignTransportType campaignTransportType) {
        Unit transport = new Unit();

        // No units? No aeros.
        assertFalse(transport.hasTransportedUnits(campaignTransportType));

        // Add a ground unit
        Entity mockGroundEntity = mock(Mek.class);
        when(mockGroundEntity.isAero()).thenReturn(false);
        Unit mockGroundUnit = mock(Unit.class);
        when(mockGroundUnit.getId()).thenReturn(UUID.randomUUID());
        when(mockGroundUnit.getEntity()).thenReturn(mockGroundEntity);

        transport.addTransportedUnit(campaignTransportType, mockGroundUnit);

        // No aeros, just a ground unit
        assertTrue(transport.hasTransportedUnits(campaignTransportType));

        // Add an aero unit
        Entity mockAeroEntity = mock(Aero.class);
        when(mockAeroEntity.isAero()).thenReturn(true);
        Unit mockAeroUnit = mock(Unit.class);
        when(mockAeroUnit.getId()).thenReturn(UUID.randomUUID());
        when(mockAeroUnit.getEntity()).thenReturn(mockAeroEntity);

        transport.addTransportedUnit(campaignTransportType, mockAeroUnit);

        // Now we have an areo
        assertTrue(transport.hasTransportedUnits(campaignTransportType));

        // Removing the ground unit should not affect our aero calculation
        transport.removeTransportedUnit(campaignTransportType, mockGroundUnit);

        assertTrue(transport.hasTransportedUnits(campaignTransportType));
    }

    @ParameterizedTest
    @EnumSource(value = CampaignTransportType.class)
    public void testUnitTypeForAerosMatchesAeroBayType() {
        Campaign campaign = mockCampaign();

        // Create a fake entity to back the real transport Unit
        Dropship mockVengeance = mock(Dropship.class);
        Unit transport = new Unit(mockVengeance, campaign);
        ASFBay mockASFBay = new ASFBay(100, 1, 0);

        // Initialize bays
        Vector<Bay> bays = new Vector<>();
        bays.add(mockASFBay);
        Vector<Transporter> transporters = new Vector<>();
        transporters.add(mockASFBay);
        when(mockVengeance.getTransportBays()).thenReturn(bays);
        when(mockVengeance.getTransports()).thenReturn(transporters);
        mockASFBay.setGame(mock(Game.class));
        transport.initializeShipTransportSpace();

        // Add an aero unit
        Entity aero = new AeroSpaceFighter();
        Unit mockAeroUnit = mock(Unit.class);
        when(mockAeroUnit.getId()).thenReturn(UUID.randomUUID());
        when(mockAeroUnit.getEntity()).thenReturn(aero);

        // Verify the AeroSpaceFighter is recognized as a valid ASFBay occupant
        double remainingCap = transport.getCorrectBayCapacity(aero.getUnitType(), 50);
        assertEquals(100.0, remainingCap);
    }

    @ParameterizedTest
    @EnumSource(value = CampaignTransportType.class)
    public void unloadFromTransportDoesNothingIfNotLoaded(CampaignTransportType campaignTransportType) {
        Unit transport = spy(new Unit());

        Unit randomUnit = mock(Unit.class);
        when(randomUnit.hasTransportAssignment(campaignTransportType)).thenReturn(false);

        // Try removing a ship that's not on our transport.
        transport.removeTransportedUnit(campaignTransportType, randomUnit);

        // The unit should NOT have its assignment changed.
        verify(randomUnit, times(0)).setTransportAssignment(eq(campaignTransportType), eq(null));

        // And we should not have had our bay space recalculated.
        verify(transport, times(0)).initializeTransportSpace(campaignTransportType);
    }

    @ParameterizedTest
    @EnumSource(value = CampaignTransportType.class)
    public void unloadFromTransportDoesNothingIfLoadedOnAnotherTransport(CampaignTransportType campaignTransportType) {
        Unit transport0 = spy(new Unit());

        Unit transport1 = mock(Unit.class);
        Unit randomUnit = mock(Unit.class);
        ITransportAssignment transportAssignment = mock(campaignTransportType.getTransportAssignmentType());
        when(randomUnit.hasTransportAssignment(eq(campaignTransportType))).thenReturn(true);
        when(randomUnit.getTransportAssignment(eq(campaignTransportType))).thenReturn(transportAssignment);
        when(transportAssignment.getTransport()).thenReturn(transport1);

        // Try removing a ship that's on somebody else's transport
        transport0.removeTransportedUnit(campaignTransportType, randomUnit);

        // The unit should NOT have its assignment changed.
        verify(randomUnit, times(0)).setTransportAssignment(eq(campaignTransportType), eq(null));

        // And we should not have had our bay space recalculated.
        verify(transport0, times(0)).initializeTransportSpace(campaignTransportType);
    }
}
