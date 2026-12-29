/*
 * Copyright (C) 2025-2026 The MegaMek Team. All Rights Reserved.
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import megamek.common.equipment.EquipmentType;
import mekhq.MHQOptions;
import mekhq.MekHQ;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.Transaction;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.ContractObjectiveType;
import mekhq.campaign.mission.rentals.FacilityRentals;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;
import testUtilities.MHQTestUtilities;
import testUtilities.parts.FixedDieRolls;
import testUtilities.parts.UnitFixture;

/**
 * Tests for daily campaign operations and temporary crew pools.
 */
public class CampaignNewDayManagerTest {

    private Campaign testCampaign;
    private ForceHumanResources humanResources;
    private CampaignOptions campaignOptions;
    private MHQOptions mhqOptions;

    @BeforeAll
    public static void setupAll() {
        EquipmentType.initializeTypes();
    }

    @BeforeEach
    public void setup() {
        testCampaign = spy(MHQTestUtilities.getTestCampaign());
        humanResources = spy(testCampaign.getPlayerForce().getHumanResources());
        testCampaign.getPlayerForce().setHumanResources(humanResources);
        campaignOptions = testCampaign.getCampaignOptions();
        mhqOptions = MekHQ.getMHQOptions();
    }

    @Test
    void mondayPaydayFundsMonthlyRentWeeklyBaysAndUnitMaintenance() {
        LocalDate payday = LocalDate.of(3052, 3, 1);
        testCampaign.setLocalDate(payday);
        campaignOptions.set(CampaignOption.RENTED_FACILITIES_COST_KITCHENS, 500);
        campaignOptions.set(CampaignOption.RENTED_FACILITIES_COST_REPAIR_BAYS, 200);
        campaignOptions.set(CampaignOption.PAY_FOR_HOT_SPOTS_UPKEEP, false);
        campaignOptions.set(CampaignOption.PAY_FOR_MAINTAIN, true);
        campaignOptions.set(CampaignOption.CHECK_MAINTENANCE, true);
        campaignOptions.set(CampaignOption.MAINTENANCE_CYCLE_DAYS, 1);
        Unit unit = testCampaign.addNewUnit(UnitFixture.LOCUST_LCT_1V.loadEntity(), false, 0, PartQuality.QUALITY_D);
        unit.setSite(Unit.SITE_FACILITY_MAINTENANCE);

        AbstractContract contract = mock(AbstractContract.class);
        when(contract.getMonthlyPayOut()).thenReturn(Money.of(250_000));
        when(contract.getRentedKitchens()).thenReturn(1);
        when(contract.getObjectiveType()).thenReturn(ContractObjectiveType.OBJECTIVE_RAID);
        doReturn(List.of(contract)).when(testCampaign).getActiveContracts();
        Finances finances = testCampaign.getPlayerForce().getFinances();
        finances.credit(TransactionType.STARTING_CAPITAL, payday.minusDays(1), Money.of(-17_394), "In debt");
        assertTrue(finances.getBalance().isNegative());

        CampaignNewDayManager manager = new CampaignNewDayManager(testCampaign);
        try {
            FixedDieRolls.everyDieShows(4);
            manager.processDailyOperations(payday.minusDays(1));
        } finally {
            FixedDieRolls.restore();
            MekHQ.unregisterHandler(manager);
        }

        List<Transaction> payments = finances.getTransactions().stream()
                                           .filter(transaction -> transaction.getDate().equals(payday))
                                           .filter(transaction -> switch (transaction.getType()) {
                                               case CONTRACT_PAYMENT, RENT, MAINTENANCE -> true;
                                               default -> false;
                                           }).toList();
        assertEquals(List.of(TransactionType.CONTRACT_PAYMENT, TransactionType.RENT, TransactionType.RENT,
              TransactionType.MAINTENANCE), payments.stream().map(Transaction::getType).toList());
        assertEquals(Money.of(-500), payments.get(1).getAmount());
        assertEquals(Money.of(-200), payments.get(2).getAmount());
        assertTrue(payments.getLast().getAmount().isNegative());
        assertEquals(Unit.SITE_FACILITY_MAINTENANCE, unit.getSite());
    }

    @Test
    void freeRentalsNeverCreateTransactionsOrEvictionReports() {
        LocalDate today = testCampaign.getLocalDate();
        Finances finances = new Finances();
        Money free = Money.zero();
        assertTrue(FacilityRentals.payForAllContractRentals(finances, today, free, free, free).isEmpty());
        assertTrue(finances.getTransactions().isEmpty());

        finances.credit(TransactionType.STARTING_CAPITAL, today, Money.of(-1), "In debt");
        assertTrue(FacilityRentals.payForAllContractRentals(finances, today, free, free, free).isEmpty());
        assertEquals(1, FacilityRentals.payForAllContractRentals(finances, today, free, Money.of(500), free).size());
        assertEquals(1, finances.getTransactions().size());
    }

    /**
     * Provides test cases for all combinations of campaign and MekHQ options
     * Format: PersonnelRole, campaignOptionEnabled, mhqOptionEnabled, shouldDistribute
     */
    private static Stream<Arguments> getDailyReminderOptionCombinations() {
        return Stream.of(
            // SOLDIER combinations
            Arguments.of(PersonnelRole.SOLDIER, false, false, false),
            Arguments.of(PersonnelRole.SOLDIER, false, true, false),
            Arguments.of(PersonnelRole.SOLDIER, true, false, false),
            Arguments.of(PersonnelRole.SOLDIER, true, true, true),

            // BATTLE_ARMOUR combinations
            Arguments.of(PersonnelRole.BATTLE_ARMOUR, false, false, false),
            Arguments.of(PersonnelRole.BATTLE_ARMOUR, false, true, false),
            Arguments.of(PersonnelRole.BATTLE_ARMOUR, true, false, false),
            Arguments.of(PersonnelRole.BATTLE_ARMOUR, true, true, true),

            // VEHICLE_CREW_GROUND combinations
            Arguments.of(PersonnelRole.VEHICLE_CREW_GROUND, false, false, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_GROUND, false, true, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_GROUND, true, false, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_GROUND, true, true, true),

            // VEHICLE_CREW_VTOL combinations
            Arguments.of(PersonnelRole.VEHICLE_CREW_VTOL, false, false, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_VTOL, false, true, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_VTOL, true, false, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_VTOL, true, true, true),

            // VEHICLE_CREW_NAVAL combinations
            Arguments.of(PersonnelRole.VEHICLE_CREW_NAVAL, false, false, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_NAVAL, false, true, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_NAVAL, true, false, false),
            Arguments.of(PersonnelRole.VEHICLE_CREW_NAVAL, true, true, true),

            // VESSEL_PILOT combinations
            Arguments.of(PersonnelRole.VESSEL_PILOT, false, false, false),
            Arguments.of(PersonnelRole.VESSEL_PILOT, false, true, false),
            Arguments.of(PersonnelRole.VESSEL_PILOT, true, false, false),
            Arguments.of(PersonnelRole.VESSEL_PILOT, true, true, true),

            // VESSEL_GUNNER combinations
            Arguments.of(PersonnelRole.VESSEL_GUNNER, false, false, false),
            Arguments.of(PersonnelRole.VESSEL_GUNNER, false, true, false),
            Arguments.of(PersonnelRole.VESSEL_GUNNER, true, false, false),
            Arguments.of(PersonnelRole.VESSEL_GUNNER, true, true, true),

            // VESSEL_CREW combinations
            Arguments.of(PersonnelRole.VESSEL_CREW, false, false, false),
            Arguments.of(PersonnelRole.VESSEL_CREW, false, true, false),
            Arguments.of(PersonnelRole.VESSEL_CREW, true, false, false),
            Arguments.of(PersonnelRole.VESSEL_CREW, true, true, true)
        );
    }

    /**
     * Nested test class for daily temp crew pool processing
     */
    @Nested
    class DailyTempCrewPoolTests {

        /**
         * Tests all combinations of campaign and MekHQ options for temp crew pool processing
         */
        @ParameterizedTest
        @MethodSource("mekhq.campaign.CampaignNewDayManagerTest#getDailyReminderOptionCombinations")
        void testDailyTempCrewPoolProcessing(PersonnelRole role, boolean campaignOptionEnabled,
                                              boolean mhqOptionEnabled, boolean shouldDistribute) {
            // Arrange
            configureCampaignOption(role, campaignOptionEnabled);
            configureMHQOption(role, mhqOptionEnabled);

            // Set initial pool value
            testCampaign.getPlayerForce().getHumanResources().setTempCrewPool(testCampaign, role, 10);

            // Act
            processNewDayForRole(role);

            // Assert
            if (shouldDistribute) {
                // Pool should be reset to 0, then distribution called
                Mockito.verify(humanResources, Mockito.times(1)).setTempCrewPool(testCampaign, role, 0);
                Mockito.verify(humanResources, Mockito.times(1))
                      .distributeTempCrewPoolToUnits(testCampaign, testCampaign.getCampaignOptions(), role);
            } else {
                // Pool should remain unchanged
                assertEquals(10, testCampaign.getPlayerForce().getHumanResources().getTempCrewPool(role));
            }
        }

        /**
         * Tests that daily processing only affects the specified role
         */
        @Test
        void testDailyProcessingIsolation() {
            // Arrange
            campaignOptions.set(CampaignOption.USE_BLOB_INFANTRY, true);
            mhqOptions.setNewDaySoldierPoolFill(true);

            testCampaign.getPlayerForce().getHumanResources().setTempCrewPool(testCampaign, PersonnelRole.SOLDIER, 10);
            testCampaign.getPlayerForce().getHumanResources().setTempCrewPool(testCampaign,
                  PersonnelRole.BATTLE_ARMOUR,
                  20);

            // Act
            processNewDayForRole(PersonnelRole.SOLDIER);

            // Assert
            Mockito.verify(humanResources, Mockito.times(1))
                  .setTempCrewPool(testCampaign, PersonnelRole.SOLDIER, 0);
            assertEquals(20,
                  testCampaign.getPlayerForce()
                        .getHumanResources()
                        .getTempCrewPool(mekhq.campaign.personnel.enums.PersonnelRole.BATTLE_ARMOUR));
        }

        /**
         * Helper to configure campaign option for a role
         */
        private void configureCampaignOption(PersonnelRole role, boolean enabled) {
            switch (role) {
                case SOLDIER -> campaignOptions.set(CampaignOption.USE_BLOB_INFANTRY, enabled);
                case BATTLE_ARMOUR -> campaignOptions.set(CampaignOption.USE_BLOB_BATTLE_ARMOR, enabled);
                case VEHICLE_CREW_GROUND -> campaignOptions.set(CampaignOption.USE_BLOB_VEHICLE_CREW_GROUND, enabled);
                case VEHICLE_CREW_VTOL -> campaignOptions.set(CampaignOption.USE_BLOB_VEHICLE_CREW_VTOL, enabled);
                case VEHICLE_CREW_NAVAL -> campaignOptions.set(CampaignOption.USE_BLOB_VEHICLE_CREW_NAVAL, enabled);
                case VESSEL_PILOT -> campaignOptions.set(CampaignOption.USE_BLOB_VESSEL_PILOT, enabled);
                case VESSEL_GUNNER -> campaignOptions.set(CampaignOption.USE_BLOB_VESSEL_GUNNER, enabled);
                case VESSEL_CREW -> campaignOptions.set(CampaignOption.USE_BLOB_VESSEL_CREW, enabled);
            }
        }

        /**
         * Helper to configure MekHQ option for a role
         */
        private void configureMHQOption(PersonnelRole role, boolean enabled) {
            switch (role) {
                case SOLDIER -> mhqOptions.setNewDaySoldierPoolFill(enabled);
                case BATTLE_ARMOUR -> mhqOptions.setNewDayBattleArmorPoolFill(enabled);
                case VEHICLE_CREW_GROUND -> mhqOptions.setNewDayVehicleCrewGroundPoolFill(enabled);
                case VEHICLE_CREW_VTOL -> mhqOptions.setNewDayVehicleCrewVTOLPoolFill(enabled);
                case VEHICLE_CREW_NAVAL -> mhqOptions.setNewDayVehicleCrewNavalPoolFill(enabled);
                case VESSEL_PILOT -> mhqOptions.setNewDayVesselPilotPoolFill(enabled);
                case VESSEL_GUNNER -> mhqOptions.setNewDayVesselGunnerPoolFill(enabled);
                case VESSEL_CREW -> mhqOptions.setNewDayVesselCrewPoolFill(enabled);
            }
        }

        /**
         * Helper to simulate new day processing for a specific role
         * Mimics the logic in CampaignNewDayManager
         */
        private void processNewDayForRole(PersonnelRole role) {
            boolean mhqOptionEnabled = getMHQOptionForRole(role);
            boolean campaignOptionEnabled = testCampaign.getPlayerForce()
                                                  .getHumanResources()
                                                  .isBlobCrewEnabled(role, testCampaign.getCampaignOptions());

            if (mhqOptionEnabled && campaignOptionEnabled) {
                testCampaign.getPlayerForce().getHumanResources().setTempCrewPool(testCampaign, role, 0);
                testCampaign.getPlayerForce()
                      .getHumanResources()
                      .distributeTempCrewPoolToUnits(testCampaign, testCampaign.getCampaignOptions(),
                            role);
            }
        }

        /**
         * Helper to get MekHQ option value for a role
         */
        private boolean getMHQOptionForRole(PersonnelRole role) {
            return switch (role) {
                case SOLDIER -> mhqOptions.getNewDaySoldierPoolFill();
                case BATTLE_ARMOUR -> mhqOptions.getNewDayBattleArmorPoolFill();
                case VEHICLE_CREW_GROUND -> mhqOptions.getNewDayVehicleCrewGroundPoolFill();
                case VEHICLE_CREW_VTOL -> mhqOptions.getNewDayVehicleCrewVTOLPoolFill();
                case VEHICLE_CREW_NAVAL -> mhqOptions.getNewDayVehicleCrewNavalPoolFill();
                case VESSEL_PILOT -> mhqOptions.getNewDayVesselPilotPoolFill();
                case VESSEL_GUNNER -> mhqOptions.getNewDayVesselGunnerPoolFill();
                case VESSEL_CREW -> mhqOptions.getNewDayVesselCrewPoolFill();
                default -> false;
            };
        }
    }
}
