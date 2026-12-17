/*
 * Copyright (C) 2020-2026 The MegaMek Team. All Rights Reserved.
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

import static mekhq.campaign.enums.DailyReportType.ACQUISITIONS;
import static mekhq.campaign.parts.AmmoUtilities.getAmmoType;
import static mekhq.campaign.parts.AmmoUtilities.getInfantryWeapon;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.util.List;
import java.util.UUID;

import megamek.common.enums.TechBase;
import megamek.common.enums.TechRating;
import megamek.common.equipment.AmmoType;
import megamek.common.equipment.EquipmentTypeLookup;
import megamek.common.units.Entity;
import megamek.common.units.Infantry;
import megamek.common.weapons.infantry.InfantryWeapon;
import mekhq.EventSpy;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.parts.PartArrivedEvent;
import mekhq.campaign.events.parts.PartChangedEvent;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.finances.enums.UnitCostModel;
import mekhq.campaign.parts.AmmoStorage;
import mekhq.campaign.parts.Armor;
import mekhq.campaign.parts.InfantryAmmoStorage;
import mekhq.campaign.parts.OmniPod;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.Refit;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.parts.meks.MekLocation;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.unit.TestUnit;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.UnitAcquisitionType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.stubbing.Answer;

public class QuartermasterTest {
    @Test
    public void addPartDoesntAddTestUnitParts() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);
        TestUnit mockUnit = mock(TestUnit.class);
        when(mockPart.getUnit()).thenReturn(mockUnit);

        // Add a part on a test unit...
        quartermaster.addPart(mockPart, 0, false);

        // ...and verify we never put it in the warehouse.
        verify(mockWarehouse, times(0)).addPart(eq(mockPart), anyBoolean());
    }

    @Test
    public void addPartDoesntAddSpareMissingParts() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        MissingPart mockPart = mock(MissingPart.class);

        // Add a spare missing part...
        quartermaster.addPart(mockPart, 0, false);

        // ...and verify we never put it in the warehouse.
        verify(mockWarehouse, times(0)).addPart(eq(mockPart), anyBoolean());
    }

    @Test
    public void addPartTransitDaysNeverNegative() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);
        doReturn(mockPart).when(mockWarehouse).addPart(eq(mockPart), eq(true));

        // Add a spare missing part...
        quartermaster.addPart(mockPart, -10, false);

        ArgumentCaptor<Integer> captor = ArgumentCaptor.forClass(Integer.class);
        verify(mockPart, times(1)).setDaysToArrival(captor.capture());

        assertEquals(Integer.valueOf(0), captor.getValue());
    }

    @Test
    public void addPartPlacesSparePartInWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);
        doReturn(mockPart).when(mockWarehouse).addPart(eq(mockPart), eq(true));

        // Add a part...
        quartermaster.addPart(mockPart, 1, false);

        // ...and ensure it is added to the warehouse (with merging!)
        verify(mockWarehouse, times(1)).addPart(eq(mockPart), eq(true));
    }

    @Test
    public void addPartPlacesUnitPartInWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);
        Unit mockUnit = mock(Unit.class);
        when(mockPart.getUnit()).thenReturn(mockUnit);
        doReturn(mockPart).when(mockWarehouse).addPart(eq(mockPart), eq(true));

        // Add a part on an actual unit...
        quartermaster.addPart(mockPart, 0, false);

        // ...and ensure it is added to the warehouse (with merging!)
        verify(mockWarehouse, times(1)).addPart(eq(mockPart), eq(true));
    }

    @Test
    public void addPartPlacesUnitMissingPartInWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        MissingPart mockPart = mock(MissingPart.class);
        Unit mockUnit = mock(Unit.class);
        when(mockPart.getUnit()).thenReturn(mockUnit);

        // Add a missing part on an actual unit...
        quartermaster.addPart(mockPart, 0, false);

        // ...and ensure it is added to the warehouse (with merging!)
        verify(mockWarehouse, times(1)).addPart(eq(mockPart), eq(true));
    }

    @Test
    public void arrivePartDoesNothingForUnitParts() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);
        Unit mockUnit = mock(Unit.class);
        when(mockPart.getUnit()).thenReturn(mockUnit);

        // Arrive a part on a unit...
        quartermaster.arrivePart(mockPart);

        // ...and ensure it is never added to the warehouse.
        verify(mockWarehouse, times(0)).addPart(eq(mockPart), eq(true));
    }

    @Test
    public void arrivePartSetsDaysToArrivalToZero() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);
        doReturn(mockPart).when(mockWarehouse).addPart(eq(mockPart), eq(true));

        // Arrive a part...
        quartermaster.arrivePart(mockPart);

        // ...and ensure it is now 'present'.
        ArgumentCaptor<Integer> captor = ArgumentCaptor.forClass(Integer.class);
        verify(mockPart, times(1)).setDaysToArrival(captor.capture());

        // '0' days until arrival is 'present'
        assertEquals(Integer.valueOf(0), captor.getValue());
    }

    @Test
    public void arrivePartPlacesPartInWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);
        doReturn(mockPart).when(mockWarehouse).addPart(eq(mockPart), eq(true));

        // Arrive a part...
        quartermaster.arrivePart(mockPart);

        // ...and ensure it is added to the warehouse.
        verify(mockWarehouse, times(1)).addPart(eq(mockPart), eq(true));
    }

    @Test
    public void arrivePartNotifiesPartArrival() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);
        String arrivalReport = "Test Arrival Report";
        when(mockPart.getArrivalReport()).thenReturn(arrivalReport);
        doReturn(mockPart).when(mockWarehouse).addPart(eq(mockPart), eq(true));

        try (EventSpy eventSpy = new EventSpy()) {
            // Arrive a part...
            quartermaster.arrivePart(mockPart);

            // ...and see that we put in a report the part arrived...
            verify(mockCampaign, times(1)).addReport(eq(ACQUISITIONS), eq(arrivalReport));

            // ...and make sure we got a notification!
            assertNotNull(eventSpy.findEvent(PartArrivedEvent.class, e -> e.getPart() == mockPart));
        }
    }

    @Test
    public void buyUnitAddsUnconditionallyIfNotPayingForUnits() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_UNIT_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we don't pay for units...
        when(mockOptions.get(CampaignOption.PAY_FOR_UNITS)).thenReturn(false);

        // ...then we should automatically buy a unit...
        Entity mockEntity = mock(Entity.class);
        int transitDays = 10;

        Unit mockUnit = mock(Unit.class);
        when(mockCampaign.addNewUnit(eq(mockEntity),
              eq(false),
              eq(transitDays),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED))).thenReturn(mockUnit);

        assertTrue(quartermaster.buyUnit(mockEntity, transitDays));

        // ...and the new unit should be added to the campaign.
        verify(mockCampaign, times(1)).addNewUnit(eq(mockEntity),
              eq(false),
              eq(transitDays),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED));
    }

    @Test
    public void buyUnitReturnsFalseIfOutOfCash() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_UNIT_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for units...
        when(mockOptions.get(CampaignOption.PAY_FOR_UNITS)).thenReturn(true);

        // ...but can't afford a unit...
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        doReturn(false).when(mockFinances).debit(eq(TransactionType.UNIT_PURCHASE), any(), any(), anyString());

        Entity mockEntity = mock(Entity.class);
        doReturn(1.0).when(mockEntity).getCost(anyBoolean());

        // ...then we should not be able to buy the unit...
        assertFalse(quartermaster.buyUnit(mockEntity, 0));

        // ...and the new unit should NOT be added to the campaign.
        verify(mockCampaign, times(0)).addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED));
    }

    @Test
    public void buyUnitBuysAUnitIfWeCanAffordIt() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for units...
        when(mockOptions.get(CampaignOption.PAY_FOR_UNITS)).thenReturn(true);
        when(mockOptions.get(CampaignOption.INNER_SPHERE_UNIT_PRICE_MULTIPLIER)).thenReturn(1.0);

        // ...and can afford a unit...
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ArgumentCaptor<Money> captor = ArgumentCaptor.forClass(Money.class);
        doReturn(true).when(mockFinances)
              .debit(eq(TransactionType.UNIT_PURCHASE), any(), captor.capture(), anyString());

        Entity mockEntity = mock(Entity.class);
        double cost = 1.0;
        doReturn(cost).when(mockEntity).getCost(anyBoolean());

        Unit mockUnit = mock(Unit.class);
        when(mockCampaign.addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED))).thenReturn(mockUnit);


        // ...then we should be able to buy the unit...
        assertTrue(quartermaster.buyUnit(mockEntity, 0));

        // ...and the new unit should be added to the campaign...
        verify(mockCampaign, times(1)).addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED));

        // ...and it should cost the right amount.
        assertEquals(Money.of(cost), captor.getValue());
    }

    @Test
    public void buyUnitBuysInfantryUsingAlternateCost() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for units...
        when(mockOptions.get(CampaignOption.PAY_FOR_UNITS)).thenReturn(true);
        when(mockOptions.get(CampaignOption.INNER_SPHERE_UNIT_PRICE_MULTIPLIER)).thenReturn(1.0);

        // ...and can afford a unit...
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ArgumentCaptor<Money> captor = ArgumentCaptor.forClass(Money.class);
        doReturn(true).when(mockFinances)
              .debit(eq(TransactionType.UNIT_PURCHASE), any(), captor.capture(), anyString());

        Infantry mockEntity = mock(Infantry.class);
        double cost = 2.0;
        when(mockEntity.getAlternateCost()).thenReturn(cost);

        Unit mockUnit = mock(Unit.class);
        when(mockCampaign.addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED))).thenReturn(mockUnit);

        // ...then we should be able to buy the infantry...
        assertTrue(quartermaster.buyUnit(mockEntity, 0));

        // ...and the new infantry should be added to the campaign...
        verify(mockCampaign, times(1)).addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED));

        // ...and it should cost the right amount.
        assertEquals(Money.of(cost), captor.getValue());
    }

    @Test
    public void buyUnitAppliesClanCostMultiplier() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_UNIT_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for units...
        when(mockOptions.get(CampaignOption.PAY_FOR_UNITS)).thenReturn(true);

        // ...and clan units cost 2x...
        double clanMultiplier = 2.0;
        when(mockOptions.get(CampaignOption.CLAN_UNIT_PRICE_MULTIPLIER)).thenReturn(clanMultiplier);

        // ...and can afford a unit...
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ArgumentCaptor<Money> captor = ArgumentCaptor.forClass(Money.class);
        doReturn(true).when(mockFinances)
              .debit(eq(TransactionType.UNIT_PURCHASE), any(), captor.capture(), anyString());

        // ...and the unit is a clan unit...
        Entity mockEntity = mock(Entity.class);
        when(mockEntity.isClan()).thenReturn(true);
        double cost = 1.0;
        doReturn(cost).when(mockEntity).getCost(anyBoolean());

        Unit mockUnit = mock(Unit.class);
        when(mockCampaign.addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED))).thenReturn(mockUnit);

        // ...then we should be able to buy the unit...
        assertTrue(quartermaster.buyUnit(mockEntity, 0));

        // ...and the new unit should be added to the campaign...
        verify(mockCampaign, times(1)).addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED));

        // ...and it should cost the right amount.
        assertEquals(Money.of(clanMultiplier * cost), captor.getValue());
    }

    /** The acquisition multipliers raise what a unit costs to buy, but not what the unit is worth once owned. */
    @Test
    public void buyUnitAppliesAcquisitionMultiplierOnlyToThePurchase() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_UNIT_PRICE_MULTIPLIER)).thenReturn(1.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for units...
        when(mockOptions.get(CampaignOption.PAY_FOR_UNITS)).thenReturn(true);

        // ...and tech rating F costs 1.25x to buy...
        double techRatingFMultiplier = 1.25;
        when(mockOptions.get(CampaignOption.TECH_RATING_F_PRICE_MULTIPLIER)).thenReturn(techRatingFMultiplier);

        // ...and can afford a unit...
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ArgumentCaptor<Money> captor = ArgumentCaptor.forClass(Money.class);
        doReturn(true).when(mockFinances)
              .debit(eq(TransactionType.UNIT_PURCHASE), any(), captor.capture(), anyString());

        // ...and the unit is tech rating F...
        Entity mockEntity = mock(Entity.class);
        when(mockEntity.getTechRating()).thenReturn(TechRating.F);
        double cost = 1.0;
        doReturn(cost).when(mockEntity).getCost(anyBoolean());
        when(mockCampaign.addNewUnit(eq(mockEntity), eq(false), eq(0), eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED))).thenReturn(mock(Unit.class));

        // ...then buying it should cost the multiplied amount...
        assertTrue(quartermaster.buyUnit(mockEntity, 0));
        assertEquals(Money.of(techRatingFMultiplier * cost), captor.getValue());

        // ...but the unit's value should not change.
        assertEquals(Money.of(cost), new Unit(mockEntity, mockCampaign).getBuyCost());
    }

    @Test
    public void buyUnitAppliesClanCostMultiplierToInfantryAlso() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_UNIT_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for units...
        when(mockOptions.get(CampaignOption.PAY_FOR_UNITS)).thenReturn(true);

        // ...and clan units cost 2x...
        double clanMultiplier = 2.0;
        when(mockOptions.get(CampaignOption.CLAN_UNIT_PRICE_MULTIPLIER)).thenReturn(clanMultiplier);

        // ...and can afford a unit...
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ArgumentCaptor<Money> captor = ArgumentCaptor.forClass(Money.class);
        doReturn(true).when(mockFinances)
              .debit(eq(TransactionType.UNIT_PURCHASE), any(), captor.capture(), anyString());

        // ...and the unit is clan infantry...
        Infantry mockEntity = mock(Infantry.class);
        when(mockEntity.isClan()).thenReturn(true);
        double cost = 1.0;
        when(mockEntity.getAlternateCost()).thenReturn(cost);

        Unit mockUnit = mock(Unit.class);
        when(mockCampaign.addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED))).thenReturn(mockUnit);

        // ...then we should be able to buy the clan infantry...
        assertTrue(quartermaster.buyUnit(mockEntity, 0));

        // ...and the new clan infantry should be added to the campaign...
        verify(mockCampaign, times(1)).addNewUnit(eq(mockEntity),
              eq(false),
              eq(0),
              eq(PartQuality.QUALITY_D),
              eq(UnitAcquisitionType.PURCHASED));

        // ...and it should cost the right amount.
        assertEquals(Money.of(clanMultiplier * cost), captor.getValue());
    }

    @Test
    public void sellUnitCreditsCorrectAmount() {
        Campaign mockCampaign = mockCampaign();
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Unit mockUnit = mock(Unit.class);
        when(mockUnit.getId()).thenReturn(UUID.randomUUID());
        Money sellValue = Money.of(42.0);
        when(mockUnit.getSalePrice()).thenReturn(sellValue);
        when(mockCampaign.removeUnit(mockUnit.getId())).thenReturn(true);

        // When you sell a unit with a certain value...
        quartermaster.sellUnit(mockUnit);

        // ...make sure we get that money!
        verify(mockFinances, times(1)).credit(eq(TransactionType.UNIT_SALE), any(), eq(sellValue), anyString());
    }

    @Test
    public void sellUnitRemovesTheUnitFromTheCampaign() {
        Campaign mockCampaign = mockCampaign();
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Unit mockUnit = mock(Unit.class);
        UUID mockId = UUID.randomUUID();
        when(mockUnit.getId()).thenReturn(mockId);
        when(mockUnit.getSalePrice()).thenReturn(Money.of(42.0));

        // When you sell a unit...
        quartermaster.sellUnit(mockUnit);

        // ...make sure we don't get to keep the unit.
        verify(mockCampaign, times(1)).removeUnit(eq(mockId));
    }

    @Test
    public void buyPartAddsUnconditionallyIfNotPayingForParts() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we don't pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(false);

        Part mockPart = mock(Part.class);

        // ...then we should buy a part unconditionally...
        int transitDays = 10;
        assertTrue(quartermaster.buyPart(mockPart, 50.0, transitDays));

        // ...and the part should arrive in the correct number of days...
        verify(mockPart, times(1)).setDaysToArrival(eq(transitDays));

        // ...and it should be added to the warehouse.
        verify(mockWarehouse, times(1)).addPart(eq(mockPart), eq(true));
    }

    @Test
    public void buyPartAddsRefitKitUnconditionallyIfNotPayingForParts() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we don't pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(false);

        Refit mockRefit = mock(Refit.class);

        // ...then we should buy a refit kit unconditionally...
        int transitDays = 10;
        assertTrue(quartermaster.buyPart(mockRefit, 50.0, transitDays));

        // ...and the refit kit should add its parts, arriving in
        // the correct amount of time.
        verify(mockRefit, times(1)).addRefitKitParts(eq(transitDays));
    }

    @Test
    public void buyPartReturnsFalseIfOutOfCash() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Part mockPart = mock(Part.class);
        Money cost = Money.of(42.0);
        when(mockPart.getPurchaseCost()).thenReturn(cost);

        // ...and we can't afford the part...
        doReturn(false).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE), any(), eq(cost), anyString());

        // ...then we should not be able to buy the part...
        assertFalse(quartermaster.buyPart(mockPart, 0));

        // ...and it should NOT be added to the warehouse.
        verify(mockWarehouse, times(0)).addPart(eq(mockPart), eq(true));
    }

    @Test
    public void buyPartOfRefitReturnsFalseIfOutOfCash() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Refit mockRefit = mock(Refit.class);
        Money cost = Money.of(42.0);
        when(mockRefit.getPurchaseCost()).thenReturn(cost);

        // ...and we can't afford the refit kit...
        doReturn(false).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE), any(), eq(cost), anyString());

        // ...then we should not be able to buy the refit kit...
        assertFalse(quartermaster.buyPart(mockRefit, 0));

        // ...and it should NOT add its parts.
        verify(mockRefit, times(0)).addRefitKitParts(anyInt());
    }

    @Test
    public void buyPartCalculatesWithoutUsingCostMultiplier() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Part mockPart = mock(Part.class);
        Money cost = Money.of(1.0);
        when(mockPart.getPurchaseCost()).thenReturn(cost);

        ArgumentCaptor<Money> costCaptor = ArgumentCaptor.forClass(Money.class);
        doReturn(false).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE),
              any(), costCaptor.capture(), anyString());

        // ...when we try to buy the part...
        quartermaster.buyPart(mockPart, 0);

        // ...it should cost the exact amount without a multiplier.
        assertEquals(cost, costCaptor.getValue());
    }

    @Test
    public void buyPartCalculatesUsingCostMultiplier() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Part mockPart = mock(Part.class);
        Money cost = Money.of(1.0);
        when(mockPart.getPurchaseCost()).thenReturn(cost);

        ArgumentCaptor<Money> costCaptor = ArgumentCaptor.forClass(Money.class);
        doReturn(false).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE),
              any(), costCaptor.capture(), anyString());

        // ...when we try to buy the part...
        double costMultiplier = 10.0;
        quartermaster.buyPart(mockPart, costMultiplier, 0);

        // ...it should cost the exact amount with a multiplier.
        assertEquals(cost.multipliedBy(costMultiplier), costCaptor.getValue());
    }

    @Test
    public void buyPartRefitCalculatesWithoutUsingCostMultiplier() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Refit mockRefit = mock(Refit.class);
        Money cost = Money.of(1.0);
        when(mockRefit.getPurchaseCost()).thenReturn(cost);

        ArgumentCaptor<Money> costCaptor = ArgumentCaptor.forClass(Money.class);
        doReturn(false).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE),
              any(), costCaptor.capture(), anyString());

        // ...when we try to buy the refit kit...
        quartermaster.buyPart(mockRefit, 0);

        // ...it should cost the exact amount without a multiplier.
        assertEquals(cost, costCaptor.getValue());
    }

    @Test
    public void buyPartRefitCalculatesUsingCostMultiplier() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Refit mockRefit = mock(Refit.class);
        Money cost = Money.of(1.0);
        when(mockRefit.getPurchaseCost()).thenReturn(cost);

        ArgumentCaptor<Money> costCaptor = ArgumentCaptor.forClass(Money.class);
        doReturn(false).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE),
              any(), costCaptor.capture(), anyString());

        // ...when we try to buy the refit kit with a cost multiplier...
        double costMultiplier = 2.0;
        quartermaster.buyPart(mockRefit, costMultiplier, 0);

        // ...it should cost the exact amount with a multiplier.
        assertEquals(cost.multipliedBy(costMultiplier), costCaptor.getValue());
    }

    @Test
    public void buyPartBuysThePartIfAble() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Part mockPart = mock(Part.class);
        Money cost = Money.of(42.0);
        when(mockPart.getPurchaseCost()).thenReturn(cost);

        // ...and we can afford the part...
        doReturn(true).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE), any(), eq(cost), anyString());

        // ...then we should be able to buy the part...
        assertTrue(quartermaster.buyPart(mockPart, 0));

        // ...and it should be added to the warehouse.
        verify(mockWarehouse, times(1)).addPart(eq(mockPart), eq(true));
    }

    @Test
    public void buyPartBuysTheRefitIfAble() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Refit mockRefit = mock(Refit.class);
        Money cost = Money.of(42.0);
        when(mockRefit.getPurchaseCost()).thenReturn(cost);

        // ...and we can afford the refit kit...
        doReturn(true).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE), any(), eq(cost), anyString());

        // ...then we should be able to buy the refit kit...
        assertTrue(quartermaster.buyPart(mockRefit, 0));

        // ...and it should add its parts.
        verify(mockRefit, times(1)).addRefitKitParts(anyInt());
    }

    @Test
    public void buyRefurbishmentReturnsTrueIfNotPayingForParts() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we don't pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(false);

        Part mockPart = mock(Part.class);
        Money cost = Money.of(42.0);
        when(mockPart.getActualValue()).thenReturn(cost);

        // ...then we should be able to refurbish the part...
        assertTrue(quartermaster.buyRefurbishment(mockPart));

        // ...and we never should have tried to spend our money!
        verify(mockFinances, times(0)).debit(any(), any(), any(), anyString());
    }

    @Test
    public void buyRefurbishmentReturnsFalseIfOutOfCash() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Part mockPart = mock(Part.class);
        Money cost = Money.of(42.0);
        when(mockPart.getActualValue()).thenReturn(cost);

        // ...and we can't afford the refurbishment...
        doReturn(false).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE), any(), eq(cost), anyString());

        // ...then we should not be able to refurbish the part.
        assertFalse(quartermaster.buyRefurbishment(mockPart));
    }

    @Test
    public void buyRefurbishmentReturnsTrueIfWeHaveTheMoney() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockOptions);
        lenient().when(mockOptions.get(CampaignOption.UNIT_COST_MODEL)).thenReturn(UnitCostModel.TOTAL_WARFARE);
        lenient().when(mockOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // If we pay for parts...
        when(mockOptions.get(CampaignOption.PAY_FOR_PARTS)).thenReturn(true);

        Part mockPart = mock(Part.class);
        Money cost = Money.of(42.0);
        when(mockPart.getActualValue()).thenReturn(cost);

        // ...and we can afford the refurbishment...
        doReturn(true).when(mockFinances).debit(eq(TransactionType.EQUIPMENT_PURCHASE), any(), eq(cost), anyString());

        // ...then we should be able to refurbish the part.
        assertTrue(quartermaster.buyRefurbishment(mockPart));
    }

    @Test
    public void sellPartWontSellZeroParts() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);

        quartermaster.sellPart(mockPart, 0);

        // No attempt should be made to sell or remove zero parts.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removePart(eq(mockPart), anyInt());
    }

    @Test
    public void sellPartWontSellNegativeParts() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockPart = mock(Part.class);

        quartermaster.sellPart(mockPart, -10);

        // No attempt should be made to sell or remove negative parts.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removePart(eq(mockPart), anyInt());
    }

    @Test
    public void sellPartWontSellMoreThanInStock() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Zero parts on hand...
        Part mockPart = mock(Part.class);
        when(mockPart.getQuantity()).thenReturn(0);

        // ...so try to sell 10 of them...
        quartermaster.sellPart(mockPart, 10);

        // ...and no attempt should be made to sell or remove parts we don't have.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removePart(eq(mockPart), anyInt());
    }

    @Test
    public void sellPartCalculatesSalePrice() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Two parts on hand worth 1 C-bill each...
        Part mockPart = mock(Part.class);
        when(mockPart.isSpare()).thenReturn(true);
        when(mockPart.getQuantity()).thenReturn(2);
        when(mockPart.getSalePrice()).thenReturn(Money.of(1.0));

        // ...so try to sell 2 of them...
        quartermaster.sellPart(mockPart, 2);

        // ...and we should be credited 2 C-bills for the sale!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(2.0)),
              anyString());
    }

    @Test
    public void sellPartRemovesPartsFromWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Ten parts on hand worth 1 C-bill each...
        Part mockPart = mock(Part.class);
        when(mockPart.isSpare()).thenReturn(true);
        when(mockPart.getQuantity()).thenReturn(10);
        when(mockPart.getSalePrice()).thenReturn(Money.of(1.0));

        // ...so try to sell some of them...
        int saleQuantity = 7;
        quartermaster.sellPart(mockPart, saleQuantity);

        // ...and we should remove that exact number!
        verify(mockWarehouse, times(1)).removePart(eq(mockPart), eq(saleQuantity));
    }

    @Test
    public void sellPartRemovesNoMorePartsFromWarehouseThanOnHand() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Five parts on hand worth 1 C-bill each...
        Part mockPart = mock(Part.class);
        when(mockPart.isSpare()).thenReturn(true);
        int warehouseQuantity = 5;
        when(mockPart.getQuantity()).thenReturn(warehouseQuantity);
        when(mockPart.getSalePrice()).thenReturn(Money.of(1.0));

        // ...so try to sell more of them than we have...
        int saleQuantity = 100;
        quartermaster.sellPart(mockPart, saleQuantity);

        // ...and we should remove no more than we have!
        verify(mockWarehouse, times(1)).removePart(eq(mockPart), eq(warehouseQuantity));
    }

    @Test
    public void sellPartCalculatesSalePriceWhenFewerPartsOnHand() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Five parts on hand worth 1 C-bill each...
        Part mockPart = mock(Part.class);
        when(mockPart.isSpare()).thenReturn(true);
        int warehouseQuantity = 5;
        when(mockPart.getQuantity()).thenReturn(warehouseQuantity);
        double value = 1.0;
        when(mockPart.getSalePrice()).thenReturn(Money.of(value));

        // ...so try to sell more of them than we have...
        int saleQuantity = 100;
        quartermaster.sellPart(mockPart, saleQuantity);

        // ...and we should be credited for no more than we have!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(), eq(Money.of(warehouseQuantity * value)), anyString());
    }

    @Test
    public void sellAllPartsSellsNothingIfYouHaveNothing() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Zero parts on hand...
        Part mockPart = mock(Part.class);
        when(mockPart.getQuantity()).thenReturn(0);

        // ...so try to sell all of them...
        quartermaster.sellPart(mockPart);

        // ...and no attempt should be made to sell or remove parts we don't have.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removePart(eq(mockPart), anyInt());
    }

    @Test
    public void sellAllPartsRemovesPartsFromWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Ten parts on hand worth 1 C-bill each...
        Part mockPart = mock(Part.class);
        when(mockPart.isSpare()).thenReturn(true);
        int warehouseQuantity = 10;
        when(mockPart.getQuantity()).thenReturn(warehouseQuantity);
        when(mockPart.getSalePrice()).thenReturn(Money.of(1.0));

        // ...so try to sell all of them...
        quartermaster.sellPart(mockPart);

        // ...and we should remove all of them!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(10.0)),
              anyString());
        verify(mockWarehouse, times(1)).removePart(eq(mockPart), eq(warehouseQuantity));
    }

    @Test
    public void sellAmmoWontSellZeroAmmo() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        AmmoStorage mockAmmo = mock(AmmoStorage.class);

        quartermaster.sellAmmo(mockAmmo, 0);

        // No attempt should be made to sell or remove zero parts.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removeAmmo(eq(mockAmmo), anyInt());
    }

    @Test
    public void sellAmmoWontSellNegativeAmmo() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        AmmoStorage mockAmmo = mock(AmmoStorage.class);

        quartermaster.sellAmmo(mockAmmo, -10);

        // No attempt should be made to sell or remove negative parts.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removeAmmo(eq(mockAmmo), anyInt());
    }

    @Test
    public void sellAmmoWontSellMoreThanInStock() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Zero parts on hand...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.getShots()).thenReturn(0);

        // ...so try to sell 10 of them...
        quartermaster.sellAmmo(mockAmmo, 10);

        // ...and no attempt should be made to sell or remove parts we don't have.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removeAmmo(eq(mockAmmo), anyInt());
    }

    @Test
    public void sellAmmoCalculatesSalePrice() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // One hundred rounds of ammo on hand worth 1 C-bill each...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.isSpare()).thenReturn(true);
        when(mockAmmo.getShots()).thenReturn(100);
        when(mockAmmo.getSalePrice()).thenReturn(Money.of(100.0));

        // ...so try to sell 2 of them...
        quartermaster.sellAmmo(mockAmmo, 2);

        // ...and we should be credited 2 C-bills for the sale!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(2.0)),
              anyString());
    }

    @Test
    public void sellAmmoRemovesAmmoFromWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Ten rounds of ammo on hand worth 1 C-bill each...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.isSpare()).thenReturn(true);
        when(mockAmmo.getShots()).thenReturn(10);
        when(mockAmmo.getSalePrice()).thenReturn(Money.of(10.0));

        // ...so try to sell some of them...
        int saleQuantity = 7;
        quartermaster.sellAmmo(mockAmmo, saleQuantity);

        // ...and we should remove that exact number!
        verify(mockWarehouse, times(1)).removeAmmo(eq(mockAmmo), eq(saleQuantity));
    }

    @Test
    public void sellAmmoRemovesNoMoreAmmoFromWarehouseThanOnHand() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Five rounds of ammo on hand worth 1 C-bill each...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.isSpare()).thenReturn(true);
        int warehouseQuantity = 5;
        when(mockAmmo.getShots()).thenReturn(warehouseQuantity);
        when(mockAmmo.getSalePrice()).thenReturn(Money.of(5.0));

        // ...so try to sell more of them than we have...
        int saleQuantity = 100;
        quartermaster.sellAmmo(mockAmmo, saleQuantity);

        // ...and we should remove no more than we have!
        verify(mockWarehouse, times(1)).removeAmmo(eq(mockAmmo), eq(warehouseQuantity));
    }

    @Test
    public void sellAmmoCalculatesSalePriceWhenFewerAmmoOnHand() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Five rounds of ammo on hand worth 1 C-bill each...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.isSpare()).thenReturn(true);
        int warehouseQuantity = 5;
        when(mockAmmo.getShots()).thenReturn(warehouseQuantity);
        double value = 5.0;
        when(mockAmmo.getSalePrice()).thenReturn(Money.of(value));

        // ...so try to sell more of them than we have...
        int saleQuantity = 100;
        quartermaster.sellAmmo(mockAmmo, saleQuantity);

        // ...and we should be credited for no more than we have!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(value)),
              anyString());
    }

    @Test
    public void sellAllAmmoSellsNothingIfYouHaveNothing() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Zero rounds of ammo on hand...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.getShots()).thenReturn(0);

        // ...so try to sell all of them...
        quartermaster.sellAmmo(mockAmmo);

        // ...and no attempt should be made to sell or remove parts we don't have.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removeAmmo(eq(mockAmmo), anyInt());
    }

    @Test
    public void sellAllAmmoRemovesAmmoFromWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // One hundred rounds of ammo on hand worth 1 C-bill each...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.isSpare()).thenReturn(true);
        int warehouseQuantity = 100;
        when(mockAmmo.getShots()).thenReturn(warehouseQuantity);
        when(mockAmmo.getSalePrice()).thenReturn(Money.of(100.0));

        // ...so try to sell all of them...
        quartermaster.sellAmmo(mockAmmo);

        // ...and we should sell and remove all of them!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(100.0)),
              anyString());
        verify(mockWarehouse, times(1)).removeAmmo(eq(mockAmmo), eq(warehouseQuantity));
    }

    @Test
    public void sellPartWithAmmoSellsAmmo() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Ten rounds of ammo on hand worth 1 C-bill each...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.isSpare()).thenReturn(true);
        when(mockAmmo.getShots()).thenReturn(10);
        when(mockAmmo.getSalePrice()).thenReturn(Money.of(10.0));

        // ...so try to sell some of them...
        int saleQuantity = 7;
        quartermaster.sellPart(mockAmmo, saleQuantity);

        // ...and we should sell and remove that exact number!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(7.0)),
              anyString());
        verify(mockWarehouse, times(1)).removeAmmo(eq(mockAmmo), eq(saleQuantity));
    }

    @Test
    public void sellAllPartsWithAmmoSellsAllAmmo() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // One hundred rounds of ammo on hand worth 1 C-bill each...
        AmmoStorage mockAmmo = mock(AmmoStorage.class);
        when(mockAmmo.isSpare()).thenReturn(true);
        int warehouseQuantity = 100;
        when(mockAmmo.getShots()).thenReturn(warehouseQuantity);
        when(mockAmmo.getSalePrice()).thenReturn(Money.of(100.0));

        // ...so try to sell all of them...
        quartermaster.sellPart(mockAmmo);

        // ...and we should sell and remove all of them!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(100.0)),
              anyString());
        verify(mockWarehouse, times(1)).removeAmmo(eq(mockAmmo), eq(warehouseQuantity));
    }

    @Test
    public void sellArmorWontSellZeroArmor() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Armor mockArmor = mock(Armor.class);

        quartermaster.sellArmor(mockArmor, 0);

        // No attempt should be made to sell or remove zero parts.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removeArmor(eq(mockArmor), anyInt());
    }

    @Test
    public void sellArmorWontSellNegativeArmor() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Armor mockArmor = mock(Armor.class);

        quartermaster.sellArmor(mockArmor, -10);

        // No attempt should be made to sell or remove negative parts.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removeArmor(eq(mockArmor), anyInt());
    }

    @Test
    public void sellArmorWontSellMoreThanInStock() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Zero parts on hand...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.getAmount()).thenReturn(0);

        // ...so try to sell 10 of them...
        quartermaster.sellArmor(mockArmor, 10);

        // ...and no attempt should be made to sell or remove parts we don't have.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removeArmor(eq(mockArmor), anyInt());
    }

    @Test
    public void sellArmorCalculatesSalePrice() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // One hundred points of armor on hand worth 1 C-bill each...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.isSpare()).thenReturn(true);
        when(mockArmor.getAmount()).thenReturn(100);
        when(mockArmor.getSalePrice()).thenReturn(Money.of(100.0));

        // ...so try to sell 2 of them...
        quartermaster.sellArmor(mockArmor, 2);

        // ...and we should be credited 2 C-bills for the sale!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(2.0)),
              anyString());
    }

    @Test
    public void sellArmorRemovesArmorFromWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Ten points of armor on hand worth 1 C-bill each...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.isSpare()).thenReturn(true);
        when(mockArmor.getAmount()).thenReturn(10);
        when(mockArmor.getSalePrice()).thenReturn(Money.of(10.0));

        // ...so try to sell some of them...
        int saleQuantity = 7;
        quartermaster.sellArmor(mockArmor, saleQuantity);

        // ...and we should remove that exact number!
        verify(mockWarehouse, times(1)).removeArmor(eq(mockArmor), eq(saleQuantity));
    }

    @Test
    public void sellArmorRemovesNoMoreArmorFromWarehouseThanOnHand() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Five points of armor on hand worth 1 C-bill each...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.isSpare()).thenReturn(true);
        int warehouseQuantity = 5;
        when(mockArmor.getAmount()).thenReturn(warehouseQuantity);
        when(mockArmor.getSalePrice()).thenReturn(Money.of(5.0));

        // ...so try to sell more of them than we have...
        int saleQuantity = 100;
        quartermaster.sellArmor(mockArmor, saleQuantity);

        // ...and we should remove no more than we have!
        verify(mockWarehouse, times(1)).removeArmor(eq(mockArmor), eq(warehouseQuantity));
    }

    @Test
    public void sellArmorCalculatesSalePriceWhenFewerArmorOnHand() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Five points of armor on hand worth 1 C-bill each...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.isSpare()).thenReturn(true);
        int warehouseQuantity = 5;
        when(mockArmor.getAmount()).thenReturn(warehouseQuantity);
        double value = 5.0;
        when(mockArmor.getSalePrice()).thenReturn(Money.of(value));

        // ...so try to sell more of them than we have...
        int saleQuantity = 100;
        quartermaster.sellArmor(mockArmor, saleQuantity);

        // ...and we should be credited for no more than we have!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(value)),
              anyString());
    }

    @Test
    public void sellAllArmorSellsNothingIfYouHaveNothing() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Zero points of armor on hand...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.getAmount()).thenReturn(0);

        // ...so try to sell all of them...
        quartermaster.sellArmor(mockArmor);

        // ...and no attempt should be made to sell or remove parts we don't have.
        verify(mockFinances, times(0)).credit(eq(TransactionType.EQUIPMENT_SALE), any(), any(), anyString());
        verify(mockWarehouse, times(0)).removeArmor(eq(mockArmor), anyInt());
    }

    @Test
    public void sellAllArmorRemovesArmorFromWarehouse() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // One hundred points of armor on hand worth 1 C-bill each...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.isSpare()).thenReturn(true);
        int warehouseQuantity = 100;
        when(mockArmor.getAmount()).thenReturn(warehouseQuantity);
        when(mockArmor.getSalePrice()).thenReturn(Money.of(100.0));

        // ...so try to sell all of them...
        quartermaster.sellArmor(mockArmor);

        // ...and we should sell and remove all of them!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(100.0)),
              anyString());
        verify(mockWarehouse, times(1)).removeArmor(eq(mockArmor), eq(warehouseQuantity));
    }

    @Test
    public void sellPartWithArmorSellsArmor() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Ten points of armor on hand worth 1 C-bill each...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.isSpare()).thenReturn(true);
        when(mockArmor.getAmount()).thenReturn(10);
        when(mockArmor.getSalePrice()).thenReturn(Money.of(10.0));

        // ...so try to sell some of them...
        int saleQuantity = 7;
        quartermaster.sellPart(mockArmor, saleQuantity);

        // ...and we should sell and remove that exact number!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(7.0)),
              anyString());
        verify(mockWarehouse, times(1)).removeArmor(eq(mockArmor), eq(saleQuantity));
    }

    @Test
    public void sellAllPartsWithArmorSellsAllArmor() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        Finances mockFinances = mock(Finances.class);
        when(mockCampaign.getPlayerForce().getFinances()).thenReturn(mockFinances);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // One hundred points of armor on hand worth 1 C-bill each...
        Armor mockArmor = mock(Armor.class);
        when(mockArmor.isSpare()).thenReturn(true);
        int warehouseQuantity = 100;
        when(mockArmor.getAmount()).thenReturn(warehouseQuantity);
        when(mockArmor.getSalePrice()).thenReturn(Money.of(100.0));

        // ...so try to sell all of them...
        quartermaster.sellPart(mockArmor);

        // ...and we should sell and remove all of them!
        verify(mockFinances, times(1)).credit(eq(TransactionType.EQUIPMENT_SALE),
              any(),
              eq(Money.of(100.0)),
              anyString());
        verify(mockWarehouse, times(1)).removeArmor(eq(mockArmor), eq(warehouseQuantity));
    }

    @Test
    public void remotePartFromPodOnlyDepodsOmniPoddedParts() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(false);
        when(mockOmniPart.getQuantity()).thenReturn(1);

        quartermaster.remotePartFromPod(mockOmniPart, 1);

        verify(mockOmniPart, times(0)).changeQuantity(-1);
    }

    @Test
    public void depodPartDoesNotRemoteZeroPartsFromPod() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(true);
        when(mockOmniPart.getQuantity()).thenReturn(1);

        quartermaster.remotePartFromPod(mockOmniPart, 0);

        verify(mockOmniPart, times(0)).changeQuantity(-1);
    }

    @Test
    public void depodPartDoesNotRemoteNegativePartsFromPod() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(true);
        when(mockOmniPart.getQuantity()).thenReturn(1);

        quartermaster.remotePartFromPod(mockOmniPart, -10);

        verify(mockOmniPart, times(0)).changeQuantity(-1);
    }

    @Test
    public void remotePartAddsPartFromPodAndCorrectOmniPod() {
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaignOptions.get(CampaignOption.COMMON_PART_PRICE_MULTIPLIER)).thenReturn(1d);
        when(mockCampaignOptions.get(CampaignOption.DAMAGED_PARTS_VALUE_MULTIPLIER)).thenReturn(1d);

        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);

        Campaign mockCampaign = mockCampaign();
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);

        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Create a spare omni-podded part...
        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(true);
        when(mockOmniPart.getQuantity()).thenReturn(1);

        // ...and create a clone of the part...
        Part mockOmniPartClone = mock(Part.class);
        when(mockOmniPartClone.getStickerPrice()).thenReturn(Money.of(5.0));
        when(mockOmniPart.clone()).thenReturn(mockOmniPartClone);
        when(mockOmniPartClone.clone()).thenReturn(mockOmniPartClone); // CAW: test only.
        when(mockOmniPartClone.getTechBase()).thenReturn(TechBase.ALL);

        // ...and depod that part...
        quartermaster.remotePartFromPod(mockOmniPart, 1);

        // ...giving us a clone of the part...
        verify(mockWarehouse, times(1)).addPart(eq(mockOmniPartClone), eq(true));
        verify(mockOmniPartClone, atLeast(1)).setOmniPodded(eq(false));

        // ...and a new omnipod for the clone...
        ArgumentCaptor<Part> omniPodCaptor = ArgumentCaptor.forClass(Part.class);
        verify(mockWarehouse, times(2)).addPart(omniPodCaptor.capture(), eq(true));

        // ...and decrementing the number of the original parts.
        verify(mockOmniPart, times(1)).changeQuantity(-1);

        // The second call contains the omnipod.
        Part omniPod = omniPodCaptor.getAllValues().get(1);
        omniPod.setCampaign(mockCampaign);
        omniPod.setBrandNew(true);
        assertInstanceOf(OmniPod.class, omniPod);
        // OmniPods cost 1/5th the part's cost, so since our mock part costs
        // 5 C-bills, if we're calculating things properly then the OmniPod will cost only a buck.
        assertEquals(Money.of(1.0), omniPod.getActualValue());

    }

    @Test
    public void remotePartAddsCorrectNumberOfPartFromPodAndOmniPod() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Create a spare omni-podded part...
        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(true);
        when(mockOmniPart.getQuantity()).thenReturn(10);
        when(mockOmniPart.clone()).then(createOmniPodPartAnswer());

        // ...and depod four of that part...
        int quantity = 4;
        quartermaster.remotePartFromPod(mockOmniPart, quantity);

        // ...giving us four clones of the part and its omnipod...
        ArgumentCaptor<Part> partCaptor = ArgumentCaptor.forClass(Part.class);
        verify(mockWarehouse, times(2 * quantity)).addPart(partCaptor.capture(), eq(true));

        // ...and decrementing the number of the original parts.
        verify(mockOmniPart, times(quantity)).changeQuantity(-1);

        // There should then be 4 of the parts and 4 of their omnipods
        List<Part> addedParts = partCaptor.getAllValues();
        assertEquals(quantity, addedParts.stream().filter(p -> !(p instanceof OmniPod)).count());
        assertEquals(quantity, addedParts.stream().filter(p -> (p instanceof OmniPod)).count());
    }

    @Test
    public void remotePartAddsCorrectNumberOfPartFromPodAndOmniPodIfLessOnHand() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Create a spare omni-podded part...
        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(true);
        int warehouseQuantity = 2;
        when(mockOmniPart.getQuantity()).thenReturn(warehouseQuantity);
        when(mockOmniPart.clone()).then(createOmniPodPartAnswer());

        // ...and try to depod four of that part...
        int quantity = 4;
        quartermaster.remotePartFromPod(mockOmniPart, quantity);

        // ...giving us only two clones of the part and its omnipod...
        ArgumentCaptor<Part> partCaptor = ArgumentCaptor.forClass(Part.class);
        verify(mockWarehouse, times(2 * warehouseQuantity)).addPart(partCaptor.capture(), eq(true));

        // ...and decrementing the number of the original parts.
        verify(mockOmniPart, times(warehouseQuantity)).changeQuantity(-1);

        // There should then be two of the parts and two of their omnipods
        List<Part> addedParts = partCaptor.getAllValues();
        assertEquals(warehouseQuantity, addedParts.stream().filter(p -> !(p instanceof OmniPod)).count());
        assertEquals(warehouseQuantity, addedParts.stream().filter(p -> (p instanceof OmniPod)).count());
    }

    @Test
    public void depodAllPartsAddsCorrectNumberOfPartAndOmniPod() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Create a spare omni-podded part...
        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(true);
        int quantity = 4;
        when(mockOmniPart.getQuantity()).thenReturn(quantity);
        when(mockOmniPart.clone()).then(createOmniPodPartAnswer());

        // ...and depod all of that part...
        quartermaster.remotePartFromPod(mockOmniPart);

        // ...giving us four clones of the part and its omnipod...
        ArgumentCaptor<Part> partCaptor = ArgumentCaptor.forClass(Part.class);
        verify(mockWarehouse, times(2 * quantity)).addPart(partCaptor.capture(), eq(true));

        // ...and decrementing the number of the original parts.
        verify(mockOmniPart, times(quantity)).changeQuantity(-1);

        // There should then be 4 of the parts and 4 of their omnipods
        List<Part> addedParts = partCaptor.getAllValues();
        assertEquals(quantity, addedParts.stream().filter(p -> !(p instanceof OmniPod)).count());
        assertEquals(quantity, addedParts.stream().filter(p -> (p instanceof OmniPod)).count());
    }

    @Test
    public void remotePartFromPodRaisesChangedEventIfSomeRemain() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Create a spare omni-podded part...
        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(true);
        when(mockOmniPart.getQuantity()).thenReturn(10).thenReturn(5);
        when(mockOmniPart.clone()).then(createOmniPodPartAnswer());

        try (EventSpy eventSpy = new EventSpy()) {
            // ...and depod some of that part...
            quartermaster.remotePartFromPod(mockOmniPart, 5);

            // ...and since some remain, we should receive a PartChangedEvent.
            assertNotNull(eventSpy.findEvent(PartChangedEvent.class, e -> e.getPart() == mockOmniPart));
        }
    }

    @Test
    public void remotePartFromPodDoesNotRaiseChangedEventIfNoneRemain() {
        Campaign mockCampaign = mockCampaign();
        LocalWarehouse mockWarehouse = mock(LocalWarehouse.class);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(mockWarehouse);
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);

        // Create a spare omni-podded part...
        Part mockOmniPart = mock(Part.class);
        when(mockOmniPart.isOmniPodded()).thenReturn(true);
        when(mockOmniPart.getQuantity()).thenReturn(10).thenReturn(0);
        when(mockOmniPart.clone()).then(createOmniPodPartAnswer());

        try (EventSpy eventSpy = new EventSpy()) {
            // ...and depod all of that part...
            quartermaster.remotePartFromPod(mockOmniPart);

            // ...and since none remain, we should NOT receive a PartChangedEvent.
            assertNull(eventSpy.findEvent(PartChangedEvent.class, e -> e.getPart() == mockOmniPart));
        }
    }

    private Answer<Part> createOmniPodPartAnswer() {
        return invocation -> {
            Part mockOmniPart = mock(Part.class);
            when(mockOmniPart.isOmniPodded()).thenReturn(true);
            when(mockOmniPart.getQuantity()).thenReturn(1);
            // ... omniception!
            when(mockOmniPart.clone()).then(createOmniPodPartAnswer());
            return mockOmniPart;
        };
    }

    @Test
    public void addAmmoNoSpareFound() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        // Set up an empty warehouse
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        AmmoType ammoType = getAmmoType("ISSRM4 Ammo");

        // Add shots to the Campaign when we don't have any spare ammo of that type...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, addedShots);

        // ... which should result in more ammo being added to the campaign.
        AmmoStorage added = null;
        for (Part part : warehouse.getParts()) {
            // Only one part in the campaign.
            assertInstanceOf(AmmoStorage.class, part);
            added = (AmmoStorage) part;
            break;
        }

        assertNotNull(added);
        assertTrue(added.isSpare());
        assertTrue(added.isPresent());
        assertEquals(ammoType, added.getType());
        assertEquals(addedShots, added.getShots());
        assertEquals(addedShots, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void addAmmoNoSpareFoundBecauseCurrentlyInTransit() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Ammo");

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        AmmoStorage inTransit = new AmmoStorage(0, ammoType, ammoType.getShots(), mockCampaign);
        inTransit.setDaysToArrival(10);
        warehouse.addPart(inTransit);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Add shots to the Campaign when we don't have any spare ammo of that type present...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, addedShots);

        // ... which should result in more ammo being added to the campaign.
        AmmoStorage added = null;
        for (Part part : warehouse.getParts()) {
            if (part.isPresent()) {
                // Only one part present in the campaign.
                assertInstanceOf(AmmoStorage.class, part);
                added = (AmmoStorage) part;
            } else {
                // The other part should be our in transit part
                assertEquals(inTransit, part);
            }
        }

        assertNotNull(added);
        assertTrue(added.isSpare());
        assertTrue(added.isPresent());
        assertEquals(ammoType, added.getType());
        assertEquals(addedShots, added.getShots());
        assertEquals(addedShots, quartermaster.getAmmoAvailable(ammoType));
        assertEquals(ammoType.getShots(), inTransit.getShots());
    }

    @Test
    public void addAmmoNoSpareFoundBecauseWrongMunitionType() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        AmmoType otherAmmoType = getAmmoType("ISSRM4 Inferno Ammo");
        AmmoStorage otherAmmo = new AmmoStorage(0, otherAmmoType, otherAmmoType.getShots(), mockCampaign);
        warehouse.addPart(otherAmmo);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        AmmoType ammoType = getAmmoType("ISSRM4 Ammo");

        // Add shots to the Campaign when we don't have any spare ammo of that type present...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, addedShots);

        // ... which should result in more ammo being added to the campaign.
        AmmoStorage added = null;
        for (Part part : warehouse.getParts()) {
            if (part.getId() != otherAmmo.getId()) {
                // Only one other part should be in the campaign.
                assertNull(added);
                assertInstanceOf(AmmoStorage.class, part);
                added = (AmmoStorage) part;
            } else {
                // The other part should be our part of another type
                assertEquals(otherAmmo, part);
            }
        }

        assertNotNull(added);
        assertTrue(added.isSpare());
        assertTrue(added.isPresent());
        assertEquals(ammoType, added.getType());
        assertEquals(addedShots, added.getShots());
        assertEquals(addedShots, quartermaster.getAmmoAvailable(ammoType));
        assertEquals(otherAmmoType.getShots(), otherAmmo.getShots());
    }

    @Test
    public void addAmmoSpareFound() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with ammo on hand
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 1;
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);
        existing.setBrandNew(false);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Add shots to the Campaign when we have spare ammo of that type present...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, addedShots);

        // ... which should result in the existing ammo count increasing in the campaign.
        AmmoStorage updated = null;
        for (Part part : warehouse.getParts()) {
            // Only one part present in the campaign.
            assertInstanceOf(AmmoStorage.class, part);
            updated = (AmmoStorage) part;
            break;
        }

        assertNotNull(updated);
        assertEquals(updated.getId(), existing.getId());
        assertEquals(existing.getType(), updated.getType());
        assertEquals(originalShots + addedShots, updated.getShots());
        assertEquals(originalShots + addedShots, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void addAmmoSpareFoundWithOtherJunk() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with ammo on hand plus other junk
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 1;
        AmmoStorage existingInTransit = new AmmoStorage(0, ammoType, originalShots + 5, mockCampaign);
        existingInTransit.setDaysToArrival(10);
        warehouse.addPart(existingInTransit);
        Part otherPart = new MekLocation();
        warehouse.addPart(otherPart);
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        existing.setBrandNew(false);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Add shots to the Campaign when we have spare ammo of that type present...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, addedShots);

        // ... which should result in the existing ammo count increasing in the campaign.
        AmmoStorage updated = null;
        for (Part part : warehouse.getParts()) {
            if ((part instanceof AmmoStorage) && part.isPresent()) {
                // Only one part present in the campaign.
                updated = (AmmoStorage) part;
                break;
            }
        }

        assertNotNull(updated);
        assertEquals(updated.getId(), existing.getId());
        assertEquals(existing.getType(), updated.getType());
        assertEquals(originalShots + addedShots, updated.getShots());
        assertEquals(originalShots + addedShots, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void addAmmoNone() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 1;
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Add nothing to the Campaign when we have spare ammo of that type present...
        quartermaster.addAmmo(ammoType, 0);

        // ... which should result in the existing ammo count staying the same in the campaign.
        AmmoStorage updated = null;
        for (Part part : warehouse.getParts()) {
            // Only one part present in the campaign.
            assertInstanceOf(AmmoStorage.class, part);
            updated = (AmmoStorage) part;
            break;
        }

        assertNotNull(updated);
        assertEquals(updated.getId(), existing.getId());
        assertEquals(existing.getType(), updated.getType());
        assertEquals(originalShots, updated.getShots());
        assertEquals(originalShots, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void addAmmoNegative() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 1;
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Add less than nothing to the Campaign when we have spare ammo of that type present...
        quartermaster.addAmmo(ammoType, -100);

        // ... which should result in the existing ammo count staying the same in the campaign.
        AmmoStorage updated = null;
        for (Part part : warehouse.getParts()) {
            // Only one part present in the campaign.
            assertInstanceOf(AmmoStorage.class, part);
            updated = (AmmoStorage) part;
            break;
        }

        assertNotNull(updated);
        assertEquals(updated.getId(), existing.getId());
        assertEquals(existing.getType(), updated.getType());
        assertEquals(originalShots, updated.getShots());
        assertEquals(originalShots, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void removeAmmoNoneFound() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        // Set up an empty warehouse
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        AmmoType ammoType = getAmmoType("ISSRM4 Ammo");

        // Request ammo from the quartermaster when we don't have any
        int shotsNeeded = 100;
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        // ... which should result in nothing happening.
        assertEquals(0, shotsRemoved);
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void removeAmmoNoneFoundBecauseCurrentlyInTransit() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Ammo");

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        AmmoStorage inTransit = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        inTransit.setDaysToArrival(10);
        warehouse.addPart(inTransit);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Try to remove shots from the Campaign when we don't have any spare ammo of that type present...
        int shotsRemoved = quartermaster.removeAmmo(ammoType, originalShots);

        assertEquals(0, shotsRemoved);

        // ... which should result in nothing changing.
        AmmoStorage existing = null;
        for (Part part : warehouse.getParts()) {
            // Only one part in the campaign.
            assertInstanceOf(AmmoStorage.class, part);
            existing = (AmmoStorage) part;
            break;
        }

        assertNotNull(existing);
        assertEquals(inTransit.getId(), existing.getId());
        assertEquals(inTransit.getDaysToArrival(), existing.getDaysToArrival());
        assertEquals(ammoType, existing.getType());
        assertEquals(originalShots, existing.getShots());
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void removeAmmoFoundEnoughAmmo() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Remove shots from the Campaign when we have spare ammo of that type present...
        int shotsNeeded = 50;
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        assertEquals(shotsNeeded, shotsRemoved);

        // ... which should result in the existing ammo count decreasing in the campaign.
        AmmoStorage updated = null;
        for (Part part : warehouse.getParts()) {
            // Only one part in the campaign.
            assertNull(updated);
            assertInstanceOf(AmmoStorage.class, part);
            updated = (AmmoStorage) part;
        }

        assertNotNull(updated);
        assertEquals(updated.getId(), existing.getId());
        assertEquals(existing.getType(), updated.getType());
        assertEquals(originalShots - shotsNeeded, updated.getShots());
        assertEquals(originalShots - shotsNeeded, quartermaster.getAmmoAvailable(ammoType));
    }


    @Test
    public void removeAmmoNoneOrNegative() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Remove nothing.
        int shotsRemoved = quartermaster.removeAmmo(ammoType, 0);

        assertEquals(0, shotsRemoved);

        // ... which should result in the existing ammo staying exactly the same.
        assertFalse(warehouse.getParts().isEmpty());
        assertEquals(originalShots, quartermaster.getAmmoAvailable(ammoType));

        // Remove less than nothing.
        shotsRemoved = quartermaster.removeAmmo(ammoType, -100);

        assertEquals(0, shotsRemoved);

        // ... which should result in the existing ammo staying exactly the same.
        assertFalse(warehouse.getParts().isEmpty());
        assertEquals(originalShots, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void removeAmmoAll() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Remove all the shots from the Campaign when we have spare ammo of that type present...
        int shotsRemoved = quartermaster.removeAmmo(ammoType, originalShots);

        assertEquals(originalShots, shotsRemoved);

        // ... which should result in the existing ammo being removed from the campaign.
        assertTrue(warehouse.getParts().isEmpty());
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void removeAmmoWayMoreThanAvailable() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with ammo in transit and available
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        AmmoStorage inTransit = new AmmoStorage(0, ammoType, originalShots + 1, mockCampaign);
        inTransit.setDaysToArrival(10);
        warehouse.addPart(inTransit);
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Remove way more than the number shots from the Campaign when we have
        // spare ammo of that type present...
        int shotsRemoved = quartermaster.removeAmmo(ammoType, 10 * originalShots);

        assertEquals(originalShots, shotsRemoved);

        // ... which should result in the existing ammo being removed from the campaign,
        // and not some weird situation where some part is there with negative or zero
        // rounds of ammo present.
        assertFalse(warehouse.getParts().contains(existing));
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType));
    }

    @Test
    public void removeAmmoWayMoreThanAvailableButCompatibleAmmoExists() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(true);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");
        AmmoType compatibleAmmoType = getAmmoType("ISSRM2 Inferno Ammo");

        // Set up a warehouse with compatible ammo types
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // We only have one ton of the ammo we want.
        int originalShots = ammoType.getShots();
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);

        // But we have gobs of compatible ammunition.
        int compatibleShots = compatibleAmmoType.getShots() * 10;
        AmmoStorage compatible = new AmmoStorage(0, compatibleAmmoType, compatibleShots, mockCampaign);
        warehouse.addPart(compatible);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Ask for two tons of ammo (double what we have on hand)
        int shotsNeeded = 2 * ammoType.getShots();
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        // Between the ammo on hand and our compatible ammo, we should have enough.
        assertEquals(shotsNeeded, shotsRemoved);

        // ... which should result in the existing ammo being removed from the campaign,
        // and not some weird situation where some part is there with negative or zero
        // rounds of ammo present.
        assertTrue(existing.getId() < 0);
        assertEquals(0, existing.getShots());
        assertFalse(warehouse.getParts().contains(existing));

        // ... but should leave the compatible ammo available, just less the correct
        // number of rounds.
        assertTrue(warehouse.getParts().contains(compatible));

        // Calculate the shots removed from the compatible ammo type ...
        int compatibleShotsRemoved = ((shotsRemoved - originalShots) * ammoType.getRackSize())
                                           / compatibleAmmoType.getRackSize();

        // ... and ensure they were deducted.
        assertEquals(compatibleShots - compatibleShotsRemoved, compatible.getShots());

        // Also ensure we calculate the correct amount of ammo available.
        int convertedShots = ((compatibleShots - compatibleShotsRemoved) * compatibleAmmoType.getRackSize())
                                   / ammoType.getRackSize();
        assertEquals(convertedShots, quartermaster.getAmmoAvailable(ammoType));
        assertEquals(compatibleShots - compatibleShotsRemoved, quartermaster.getAmmoAvailable(compatibleAmmoType));
    }

    @Test
    public void removeAmmoWhenExactlyEnoughCompatibleAmmoExists() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(true);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");
        AmmoType compatibleAmmoType = getAmmoType("ISSRM2 Inferno Ammo");

        // Set up a warehouse with compatible ammo types
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // We have JUST enough compatible ammo
        int compatibleShots = compatibleAmmoType.getShots();
        AmmoStorage compatible = new AmmoStorage(0, compatibleAmmoType, compatibleShots, mockCampaign);
        warehouse.addPart(compatible);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Ask for one ton of ammo (exactly what we have on hand in a compatible ammo type)
        int shotsNeeded = ammoType.getShots();
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        // Between the ammo on hand and our compatible ammo, we should have enough.
        assertEquals(shotsNeeded, shotsRemoved);
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType));

        // ... which should result in the existing ammo being removed from the campaign,
        // and not some weird situation where some part is there with negative or zero
        // rounds of ammo present.
        assertFalse(warehouse.getParts().contains(compatible));
        assertEquals(0, compatible.getShots());
        assertEquals(0, quartermaster.getAmmoAvailable(compatibleAmmoType));
    }

    @Test
    public void removeAmmoWhenExactlyEnoughCompatibleAmmoExists2() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(true);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISLRM5 Ammo");
        AmmoType compatibleAmmoType = getAmmoType("ISLRM20 Ammo");

        // Set up a warehouse with compatible ammo types
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // We have JUST enough compatible ammo
        int compatibleShots = compatibleAmmoType.getShots();
        AmmoStorage compatible = new AmmoStorage(0, compatibleAmmoType, compatibleShots, mockCampaign);
        warehouse.addPart(compatible);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Ask for one ton of ammo (exactly what we have on hand in a compatible ammo type)
        int shotsNeeded = ammoType.getShots();
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        // Between the ammo on hand and our compatible ammo, we should have enough.
        assertEquals(shotsNeeded, shotsRemoved);
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType));

        // ... which should result in the existing ammo being removed from the campaign,
        // and not some weird situation where some part is there with negative or zero
        // rounds of ammo present.
        assertFalse(warehouse.getParts().contains(compatible));
        assertEquals(0, compatible.getShots());
        assertEquals(0, quartermaster.getAmmoAvailable(compatibleAmmoType));
    }

    @Test
    public void removeAmmoWayMoreThanAvailableButCompatibleAndIncompatibleAmmoExists() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(true);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");
        AmmoType compatibleAmmoType = getAmmoType("ISSRM2 Inferno Ammo");
        AmmoType incompatibleAmmoType = getAmmoType("ISSRM2 Ammo");

        // Set up a warehouse with compatible ammo types
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // We only have one ton of the ammo we want.
        int originalShots = ammoType.getShots();
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);

        // But we have gobs of compatible and incompatible ammunition.
        int incompatibleShots = incompatibleAmmoType.getShots() * 10;
        AmmoStorage incompatible = new AmmoStorage(0, incompatibleAmmoType, incompatibleShots, mockCampaign);
        warehouse.addPart(incompatible);

        int compatibleShots = compatibleAmmoType.getShots() * 10;
        AmmoStorage compatible = new AmmoStorage(0, compatibleAmmoType, compatibleShots, mockCampaign);
        warehouse.addPart(compatible);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Ask for two tons of ammo (double what we have on hand)
        int shotsNeeded = 2 * ammoType.getShots();
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        // Between the ammo on hand and our compatible ammo, we should have enough.
        assertEquals(shotsNeeded, shotsRemoved);

        // ... which should result in the existing ammo being removed from the campaign,
        // and not some weird situation where some part is there with negative or zero
        // rounds of ammo present.
        assertTrue(existing.getId() < 0);
        assertEquals(0, existing.getShots());
        assertFalse(warehouse.getParts().contains(existing));

        // ... but should leave the compatible ammo available, just less the correct
        // number of rounds.
        assertTrue(warehouse.getParts().contains(compatible));

        // Calculate the shots removed from the compatible ammo type ...
        int compatibleShotsRemoved = ((shotsRemoved - originalShots) * ammoType.getRackSize())
                                           / compatibleAmmoType.getRackSize();

        // ... and ensure they were deducted.
        assertEquals(compatibleShots - compatibleShotsRemoved, compatible.getShots());

        // ... and we're taking this into account when we ask for the amount available.
        assertEquals(compatibleShots - compatibleShotsRemoved, quartermaster.getAmmoAvailable(compatibleAmmoType));

        // ... and we did not touch our incompatible ammo.
        assertEquals(incompatibleShots, incompatible.getShots());
        assertEquals(incompatibleShots, quartermaster.getAmmoAvailable(incompatibleAmmoType));
    }

    @Test
    public void removeAmmoWayMoreThanAvailableButNotEnoughCompatibleAmmoExists() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(true);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");
        AmmoType compatibleAmmoType = getAmmoType("ISSRM2 Inferno Ammo");

        // Set up a warehouse with compatible ammo types
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // We only have one ton of the ammo we want.
        int originalShots = ammoType.getShots();
        AmmoStorage existing = new AmmoStorage(0, ammoType, originalShots, mockCampaign);
        warehouse.addPart(existing);

        // But we have just a skosh of compatible ammunition (not enough to convert).
        int compatibleShots = 1;
        AmmoStorage compatible = new AmmoStorage(0, compatibleAmmoType, compatibleShots, mockCampaign);
        warehouse.addPart(compatible);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Ask for two tons of ammo (double what we have on hand)
        int shotsNeeded = 2 * ammoType.getShots();
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        // We only have enough for half of our request.
        assertEquals(originalShots, shotsRemoved);

        // ... which should result in the existing ammo being removed from the campaign,
        // and not some weird situation where some part is there with negative or zero
        // rounds of ammo present.
        assertTrue(existing.getId() < 0);
        assertEquals(0, existing.getShots());
        assertFalse(warehouse.getParts().contains(existing));
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType));

        // ... but should leave the compatible ammo available, because there wasn't
        // quite enough of it to use any.
        assertTrue(warehouse.getParts().contains(compatible));

        // ... and ensure they were NOT deducted.
        assertEquals(compatibleShots, compatible.getShots());
        assertEquals(compatibleShots, quartermaster.getAmmoAvailable(compatibleAmmoType));
    }

    @Test
    public void removeAmmoWhenEnoughCompatibleAmmoExists() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(true);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISLRM5 Ammo");
        AmmoType compatibleAmmoType = getAmmoType("ISLRM20 Ammo");

        // Set up a warehouse with compatible ammo types
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // We have enough compatible ammo
        int compatibleShots = compatibleAmmoType.getShots();
        AmmoStorage compatible = new AmmoStorage(0, compatibleAmmoType, compatibleShots, mockCampaign);
        warehouse.addPart(compatible);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Ask for one round of ammo
        int shotsNeeded = 1;
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        // Between the ammo on hand and our compatible ammo, we have enough.
        assertEquals(shotsNeeded, shotsRemoved);

        // We'll have some converted shots "left over", as an LRM20 shot breaks
        // down into more than one LRM5 shot ...
        int convertedShots = compatibleAmmoType.getRackSize() / ammoType.getRackSize();
        assertEquals((convertedShots - shotsRemoved) + ((compatibleShots - 1) * convertedShots),
              quartermaster.getAmmoAvailable(ammoType));

        // ... and some more left over in our compatible type as well.
        assertTrue(warehouse.getParts().contains(compatible));
        assertEquals(compatibleShots - 1, compatible.getShots());
        assertEquals(compatibleShots - 1, quartermaster.getAmmoAvailable(compatibleAmmoType));
    }

    @Test
    public void removeAmmoWhenEnoughCompatibleAmmoExists2() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(true);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISLRM20 Ammo");
        AmmoType compatibleAmmoType = getAmmoType("ISLRM5 Ammo");

        // Set up a warehouse with compatible ammo types
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // We have JUST enough compatible ammo
        int compatibleShots = compatibleAmmoType.getShots();
        AmmoStorage compatible = new AmmoStorage(0, compatibleAmmoType, compatibleShots, mockCampaign);
        warehouse.addPart(compatible);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Ask for one shot of ammo
        int shotsNeeded = 1;
        int shotsRemoved = quartermaster.removeAmmo(ammoType, shotsNeeded);

        // Between the ammo on hand and our compatible ammo, we should have enough.
        assertEquals(shotsNeeded, shotsRemoved);

        // There should be compatible ammo available ...
        int convertedShots = ammoType.getRackSize() / compatibleAmmoType.getRackSize();
        assertEquals((compatibleAmmoType.getRackSize() * (compatibleShots - convertedShots)) / ammoType.getRackSize(),
              quartermaster.getAmmoAvailable(ammoType));

        // ... which should result in the existing ammo being removed from the campaign,
        // and not some weird situation where some part is there with negative or zero
        // rounds of ammo present.
        assertTrue(warehouse.getParts().contains(compatible));
        assertEquals(compatibleShots - convertedShots, compatible.getShots());
        assertEquals(compatibleShots - convertedShots, quartermaster.getAmmoAvailable(compatibleAmmoType));
    }

    @Test
    public void addInfantryAmmoNoSpareFound() {
        Campaign mockCampaign = mockCampaign();

        // Set up an empty warehouse
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_AMMO);
        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Add shots to the Campaign when we don't have any spare ammo of that type...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, weaponType, addedShots);

        // ... which should result in more ammo being added to the campaign.
        InfantryAmmoStorage added = null;
        for (Part part : warehouse.getParts()) {
            // Only one part in the campaign.
            assertInstanceOf(InfantryAmmoStorage.class, part);
            added = (InfantryAmmoStorage) part;
            break;
        }

        assertNotNull(added);
        assertTrue(added.isSpare());
        assertTrue(added.isPresent());
        assertEquals(ammoType, added.getType());
        assertEquals(weaponType, added.getWeaponType());
        assertTrue(added.isSameAmmoType(ammoType, weaponType));
        assertEquals(addedShots, added.getShots());
        assertEquals(addedShots, quartermaster.getAmmoAvailable(ammoType, weaponType));
    }

    @Test
    public void addInfantryAmmoNoSpareFoundBecauseCurrentlyInTransit() {
        Campaign mockCampaign = mockCampaign();

        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_AMMO);
        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        InfantryAmmoStorage inTransit = new InfantryAmmoStorage(0,
              ammoType,
              ammoType.getShots(),
              weaponType,
              mockCampaign);
        inTransit.setDaysToArrival(10);
        warehouse.addPart(inTransit);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Add shots to the Campaign when we don't have any spare ammo of that type present...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, weaponType, addedShots);

        // ... which should result in more ammo being added to the campaign.
        InfantryAmmoStorage added = null;
        for (Part part : warehouse.getParts()) {
            if (part.isPresent()) {
                // Only one part present in the campaign.
                assertInstanceOf(InfantryAmmoStorage.class, part);
                added = (InfantryAmmoStorage) part;
            } else {
                // The other part should be our in transit part
                assertEquals(inTransit, part);
            }
        }

        assertNotNull(added);
        assertTrue(added.isSpare());
        assertTrue(added.isPresent());
        assertEquals(ammoType, added.getType());
        assertEquals(weaponType, added.getWeaponType());
        assertTrue(added.isSameAmmoType(ammoType, weaponType));
        assertEquals(addedShots, added.getShots());
        assertEquals(addedShots, quartermaster.getAmmoAvailable(ammoType, weaponType));
        assertEquals(ammoType.getShots(), inTransit.getShots());
    }

    @Test
    public void addInfantryAmmoNoSpareFoundBecauseWrongWeaponType() {
        Campaign mockCampaign = mockCampaign();

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_AMMO);
        InfantryWeapon otherWeaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_TAG);
        InfantryAmmoStorage otherAmmo = new InfantryAmmoStorage(0,
              ammoType,
              ammoType.getShots(),
              otherWeaponType,
              mockCampaign);
        warehouse.addPart(otherAmmo);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Add shots to the Campaign when we don't have any spare ammo of that type present...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, weaponType, addedShots);

        // ... which should result in more ammo being added to the campaign.
        InfantryAmmoStorage added = null;
        for (Part part : warehouse.getParts()) {
            if (part.getId() != otherAmmo.getId()) {
                // Only one other part should be in the campaign.
                assertNull(added);
                assertInstanceOf(InfantryAmmoStorage.class, part);
                added = (InfantryAmmoStorage) part;
            } else {
                // The other part should be our part of another type
                assertEquals(otherAmmo, part);
            }
        }

        assertNotNull(added);
        assertTrue(added.isSpare());
        assertTrue(added.isPresent());
        assertEquals(ammoType, added.getType());
        assertEquals(weaponType, added.getWeaponType());
        assertTrue(added.isSameAmmoType(ammoType, weaponType));
        assertFalse(added.isSameAmmoType(ammoType, otherWeaponType));
        assertEquals(addedShots, added.getShots());
        assertEquals(addedShots, quartermaster.getAmmoAvailable(ammoType, weaponType));
        assertEquals(ammoType.getShots(), otherAmmo.getShots());
        assertEquals(otherAmmo.getShots(), quartermaster.getAmmoAvailable(ammoType, otherWeaponType));
    }

    @Test
    public void addInfantryAmmoSpareFound() {
        Campaign mockCampaign = mockCampaign();

        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_INFERNO_AMMO);
        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 1;
        InfantryAmmoStorage existing = new InfantryAmmoStorage(0, ammoType, originalShots, weaponType, mockCampaign);
        existing.setBrandNew(false);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Add shots to the Campaign when we have spare ammo of that type present...
        int addedShots = 100;
        quartermaster.addAmmo(ammoType, weaponType, addedShots);

        // ... which should result in the existing ammo count increasing in the campaign.
        InfantryAmmoStorage updated = null;
        for (Part part : warehouse.getParts()) {
            // Only one part present in the campaign.
            assertInstanceOf(InfantryAmmoStorage.class, part);
            updated = (InfantryAmmoStorage) part;
            break;
        }

        assertNotNull(updated);
        assertEquals(updated.getId(), existing.getId());
        assertEquals(existing.getType(), updated.getType());
        assertEquals(existing.getWeaponType(), updated.getWeaponType());
        assertTrue(existing.isSameAmmoType(ammoType, weaponType));
        assertEquals(originalShots + addedShots, updated.getShots());
        assertEquals(originalShots + addedShots, quartermaster.getAmmoAvailable(ammoType, weaponType));
    }

    @Test
    public void removeInfantryAmmoNoneFound() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        // Set up an empty warehouse
        LocalWarehouse warehouse = new LocalWarehouse();
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_AMMO);
        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Request ammo from the quartermaster when we don't have any
        int shotsNeeded = 100;
        int shotsRemoved = quartermaster.removeAmmo(ammoType, weaponType, shotsNeeded);

        // ... which should result in nothing happening.
        assertEquals(0, shotsRemoved);
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType, weaponType));
    }

    @Test
    public void removeInfantryAmmoNoneFoundBecauseCurrentlyInTransit() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_AMMO);
        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        InfantryAmmoStorage inTransit = new InfantryAmmoStorage(0, ammoType, originalShots, weaponType, mockCampaign);
        inTransit.setDaysToArrival(10);
        warehouse.addPart(inTransit);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Try to remove shots from the Campaign when we don't have any spare ammo of that type present...
        int shotsRemoved = quartermaster.removeAmmo(ammoType, weaponType, originalShots);

        assertEquals(0, shotsRemoved);

        // ... which should result in nothing changing.
        InfantryAmmoStorage existing = null;
        for (Part part : warehouse.getParts()) {
            // Only one part in the campaign.
            assertInstanceOf(InfantryAmmoStorage.class, part);
            existing = (InfantryAmmoStorage) part;
            break;
        }

        assertNotNull(existing);
        assertEquals(inTransit.getId(), existing.getId());
        assertEquals(inTransit.getDaysToArrival(), existing.getDaysToArrival());
        assertEquals(ammoType, existing.getType());
        assertEquals(weaponType, existing.getWeaponType());
        assertEquals(originalShots, existing.getShots());
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType, weaponType));
    }

    @Test
    public void removeInfantryAmmoFoundEnoughAmmo() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_INFERNO_AMMO);
        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        InfantryAmmoStorage existing = new InfantryAmmoStorage(0, ammoType, originalShots, weaponType, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Remove shots from the Campaign when we have spare ammo of that type present...
        int shotsNeeded = 50;
        int shotsRemoved = quartermaster.removeAmmo(ammoType, weaponType, shotsNeeded);

        assertEquals(shotsNeeded, shotsRemoved);

        // ... which should result in the existing ammo count decreasing in the campaign.
        InfantryAmmoStorage updated = null;
        for (Part part : warehouse.getParts()) {
            // Only one part in the campaign.
            assertNull(updated);
            assertInstanceOf(InfantryAmmoStorage.class, part);
            updated = (InfantryAmmoStorage) part;
        }

        assertNotNull(updated);
        assertEquals(updated.getId(), existing.getId());
        assertEquals(existing.getType(), updated.getType());
        assertEquals(existing.getWeaponType(), updated.getWeaponType());
        assertEquals(originalShots - shotsNeeded, updated.getShots());
        assertEquals(originalShots - shotsNeeded, quartermaster.getAmmoAvailable(ammoType, weaponType));
    }

    @Test
    public void removeInfantryAmmoAll() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_INFERNO_AMMO);
        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        InfantryAmmoStorage existing = new InfantryAmmoStorage(0, ammoType, originalShots, weaponType, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Remove all the shots from the Campaign when we have spare ammo of that type present...
        int shotsRemoved = quartermaster.removeAmmo(ammoType, weaponType, originalShots);

        assertEquals(originalShots, shotsRemoved);

        // ... which should result in the existing ammo being removed from the campaign.
        assertTrue(warehouse.getParts().isEmpty());
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType, weaponType));
    }

    @Test
    public void removeInfantryAmmoWayMoreThanAvailable() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType(EquipmentTypeLookup.INFANTRY_INFERNO_AMMO);
        InfantryWeapon weaponType = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);

        // Set up a warehouse with ammo in transit
        LocalWarehouse warehouse = new LocalWarehouse();
        int originalShots = 100;
        InfantryAmmoStorage existing = new InfantryAmmoStorage(0, ammoType, originalShots, weaponType, mockCampaign);
        warehouse.addPart(existing);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        // And a basic quartermaster
        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Remove way more than the number shots from the Campaign when we have
        // spare ammo of that type present...
        int shotsRemoved = quartermaster.removeAmmo(ammoType, weaponType, 10 * originalShots);

        assertEquals(originalShots, shotsRemoved);

        // ... which should result in the existing ammo being removed from the campaign,
        // and not some weird situation where some part is there with negative or zero
        // rounds of ammo present.
        assertTrue(warehouse.getParts().isEmpty());
        assertEquals(0, quartermaster.getAmmoAvailable(ammoType, weaponType));
    }

    @Test
    public void convertShotsTest() {
        AmmoType lrm5 = getAmmoType("ISLRM5 Ammo");
        AmmoType lrm15 = getAmmoType("ISLRM15 Ammo");
        AmmoType lrm20 = getAmmoType("ISLRM20 Ammo");

        // 1 shot
        assertEquals(1, ForceQuartermaster.convertShots(lrm5, 1, lrm5));
        assertEquals(3, ForceQuartermaster.convertShots(lrm15, 1, lrm5));
        assertEquals(4, ForceQuartermaster.convertShots(lrm20, 1, lrm5));

        assertEquals(0, ForceQuartermaster.convertShots(lrm5, 1, lrm15));
        assertEquals(1, ForceQuartermaster.convertShots(lrm15, 1, lrm15));
        assertEquals(1, ForceQuartermaster.convertShots(lrm20, 1, lrm15));

        assertEquals(0, ForceQuartermaster.convertShots(lrm5, 1, lrm20));
        assertEquals(0, ForceQuartermaster.convertShots(lrm15, 1, lrm20));
        assertEquals(1, ForceQuartermaster.convertShots(lrm20, 1, lrm20));

        // 3 shots
        assertEquals(3, ForceQuartermaster.convertShots(lrm5, 3, lrm5));
        assertEquals(9, ForceQuartermaster.convertShots(lrm15, 3, lrm5));
        assertEquals(12, ForceQuartermaster.convertShots(lrm20, 3, lrm5));

        assertEquals(1, ForceQuartermaster.convertShots(lrm5, 3, lrm15));
        assertEquals(3, ForceQuartermaster.convertShots(lrm15, 3, lrm15));
        assertEquals(4, ForceQuartermaster.convertShots(lrm20, 3, lrm15));

        assertEquals(0, ForceQuartermaster.convertShots(lrm5, 3, lrm20));
        assertEquals(2, ForceQuartermaster.convertShots(lrm15, 3, lrm20));
        assertEquals(3, ForceQuartermaster.convertShots(lrm20, 3, lrm20));

        // 100 shots
        assertEquals(100, ForceQuartermaster.convertShots(lrm5, 100, lrm5));
        assertEquals(300, ForceQuartermaster.convertShots(lrm15, 100, lrm5));
        assertEquals(400, ForceQuartermaster.convertShots(lrm20, 100, lrm5));

        assertEquals(33, ForceQuartermaster.convertShots(lrm5, 100, lrm15));
        assertEquals(100, ForceQuartermaster.convertShots(lrm15, 100, lrm15));
        assertEquals(133, ForceQuartermaster.convertShots(lrm20, 100, lrm15));

        assertEquals(25, ForceQuartermaster.convertShots(lrm5, 100, lrm20));
        assertEquals(75, ForceQuartermaster.convertShots(lrm15, 100, lrm20));
        assertEquals(100, ForceQuartermaster.convertShots(lrm20, 100, lrm20));
    }

    @Test
    public void convertShotsNeededTest() {
        AmmoType lrm5 = getAmmoType("ISLRM5 Ammo");
        AmmoType lrm15 = getAmmoType("ISLRM15 Ammo");
        AmmoType lrm20 = getAmmoType("ISLRM20 Ammo");

        // 1 shot
        assertEquals(1, ForceQuartermaster.convertShotsNeeded(lrm5, 1, lrm5));
        assertEquals(3, ForceQuartermaster.convertShotsNeeded(lrm15, 1, lrm5));
        assertEquals(4, ForceQuartermaster.convertShotsNeeded(lrm20, 1, lrm5));

        assertEquals(1, ForceQuartermaster.convertShotsNeeded(lrm5, 1, lrm15));
        assertEquals(1, ForceQuartermaster.convertShotsNeeded(lrm15, 1, lrm15));
        assertEquals(2, ForceQuartermaster.convertShotsNeeded(lrm20, 1, lrm15));

        assertEquals(1, ForceQuartermaster.convertShotsNeeded(lrm5, 1, lrm20));
        assertEquals(1, ForceQuartermaster.convertShotsNeeded(lrm15, 1, lrm20));
        assertEquals(1, ForceQuartermaster.convertShotsNeeded(lrm20, 1, lrm20));

        // 3 shots
        assertEquals(3, ForceQuartermaster.convertShotsNeeded(lrm5, 3, lrm5));
        assertEquals(9, ForceQuartermaster.convertShotsNeeded(lrm15, 3, lrm5));
        assertEquals(12, ForceQuartermaster.convertShotsNeeded(lrm20, 3, lrm5));

        assertEquals(1, ForceQuartermaster.convertShotsNeeded(lrm5, 3, lrm15));
        assertEquals(3, ForceQuartermaster.convertShotsNeeded(lrm15, 3, lrm15));
        assertEquals(4, ForceQuartermaster.convertShotsNeeded(lrm20, 3, lrm15));

        assertEquals(1, ForceQuartermaster.convertShotsNeeded(lrm5, 3, lrm20));
        assertEquals(3, ForceQuartermaster.convertShotsNeeded(lrm15, 3, lrm20));
        assertEquals(3, ForceQuartermaster.convertShotsNeeded(lrm20, 3, lrm20));

        // 100 shots
        assertEquals(100, ForceQuartermaster.convertShotsNeeded(lrm5, 100, lrm5));
        assertEquals(300, ForceQuartermaster.convertShotsNeeded(lrm15, 100, lrm5));
        assertEquals(400, ForceQuartermaster.convertShotsNeeded(lrm20, 100, lrm5));

        assertEquals(34, ForceQuartermaster.convertShotsNeeded(lrm5, 100, lrm15));
        assertEquals(100, ForceQuartermaster.convertShotsNeeded(lrm15, 100, lrm15));
        assertEquals(134, ForceQuartermaster.convertShotsNeeded(lrm20, 100, lrm15));

        assertEquals(25, ForceQuartermaster.convertShotsNeeded(lrm5, 100, lrm20));
        assertEquals(75, ForceQuartermaster.convertShotsNeeded(lrm15, 100, lrm20));
        assertEquals(100, ForceQuartermaster.convertShotsNeeded(lrm20, 100, lrm20));
    }

    /**
     * Regression test for GitHub #7414: removeAmmo should clean up 0-shot AmmoStorage entries rather than leaving them
     * in the warehouse where they block future ammo lookups.
     */
    @Test
    public void removeAmmoCleanUpZeroShotAmmoStorage() {
        Campaign mockCampaign = mockCampaign();
        CampaignOptions mockCampaignOptions = mock(CampaignOptions.class);
        when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER)).thenReturn(0.0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_AMMO_BY_TYPE)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)).thenReturn(false);

        AmmoType ammoType = getAmmoType("ISSRM4 Inferno Ammo");

        // Set up a warehouse with a 0-shot AmmoStorage (the buggy state)
        LocalWarehouse warehouse = new LocalWarehouse();
        AmmoStorage emptyAmmo = new AmmoStorage(0, ammoType, 0, mockCampaign);
        warehouse.addPart(emptyAmmo);
        when(mockCampaign.getPlayerForce().getWarehouse()).thenReturn(warehouse);

        ForceQuartermaster quartermaster = new ForceQuartermaster(mockCampaign);
        when(mockCampaign.getQuartermaster()).thenReturn(quartermaster);

        // Try to remove ammo — this should clean up the 0-shot entry
        int shotsRemoved = quartermaster.removeAmmo(ammoType, 10);

        assertEquals(0, shotsRemoved);

        // The 0-shot AmmoStorage should have been removed from the warehouse
        assertTrue(warehouse.getParts().isEmpty());
    }
}
