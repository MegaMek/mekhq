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
package mekhq.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import megamek.common.bays.LightVehicleBay;
import megamek.common.bays.MekBay;
import megamek.common.board.Board;
import megamek.common.equipment.WeaponMounted;
import megamek.common.equipment.WeaponType;
import megamek.common.options.GameOptions;
import megamek.common.options.OptionsConstants;
import megamek.common.units.Dropship;
import megamek.common.units.Entity;
import megamek.common.units.EntityMovementMode;
import megamek.common.units.LandAirMek;
import megamek.common.units.Mek;
import megamek.common.units.UnitType;
import mekhq.campaign.Campaign;
import mekhq.campaign.enums.CampaignTransportType;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.mission.scenarios.AtBDynamicScenario;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.unit.TransportAssignment;
import mekhq.campaign.unit.TransportShipAssignment;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for issue #9960 (#9952): a space-only unit (WarShip, JumpShip, space station) must be refused on a
 * ground or atmospheric map, since Commander mode has no lobby to catch it. Aerospace fighters and DropShips are not
 * blocked here - they follow the scenario's own rules.
 */
class BriefingTabDeploymentEligibilityTest {

    @Nested
    class WalkOnDeployment {
        private final GameOptions options = new GameOptions();
        private final Campaign campaign = mock(Campaign.class);
        private final Mek mek = mock(Mek.class);
        private final AtBDynamicScenario scenario = new AtBDynamicScenario();
        private final Unit unit = new Unit(mek, campaign);

        @BeforeEach
        void setUp() {
            unit.setId(UUID.randomUUID());
            when(campaign.getGameOptions()).thenReturn(options);
            when(mek.getStartingPos(false)).thenReturn(Board.START_NONE);
            when(mek.getGyroType()).thenReturn(Mek.GYRO_STANDARD);
            when(mek.getGyroHits()).thenReturn(4);
            scenario.setStartingPos(Board.START_S);
        }

        @Test
        void coreRequiresEdgeEntryEvenWhenTheTotalWarfareOptionIsOff() {
            assertNotNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            when(mek.getGyroHits()).thenReturn(1);
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            when(mek.getGyroHits()).thenReturn(2);
            assertNotNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
        }

        @Test
        void heavyDutyGyroUsesCampaignRulesAndTotalWarfareRespectsTheWalkOnOption() {
            when(mek.getGyroType()).thenReturn(Mek.GYRO_HEAVY_DUTY);
            when(mek.getGyroHits()).thenReturn(3);
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            when(mek.getGyroHits()).thenReturn(4);
            assertNotNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));

            options.getOption(OptionsConstants.RULES_SYSTEM).setValue(OptionsConstants.RULES_TW);
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            options.getOption(OptionsConstants.BASE_WALK_ON_DEPLOYMENT).setValue(true);
            when(mek.getGyroHits()).thenReturn(3);
            assertNotNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            when(mek.getGyroHits()).thenReturn(2);
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
        }

        @Test
        void explicitZoneOverridesThePrimaryForceAndOnlyEdgesRequireWalking() {
            when(mek.getStartingPos(false)).thenReturn(Board.START_CENTER);
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            scenario.setStartingPos(Board.START_ANY);
            when(mek.getStartingPos(false)).thenReturn(Board.START_NONE);
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            when(mek.getStartingPos(false)).thenReturn(Board.START_N);
            assertNotNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
        }

        @Test
        void transportHasToBeComingAlong() {
            Unit transport = mock(Unit.class);
            Entity carrier = mock(Entity.class);
            when(transport.getEntity()).thenReturn(carrier);
            unit.setTacticalTransportAssignment(new TransportAssignment(transport));
            when(transport.getTransportedUnits(CampaignTransportType.TACTICAL_TRANSPORT)).thenReturn(Set.of(unit));
            assertNotNull(unit.checkWalkOnDeployment(scenario, Set.of(unit, transport)));
            when(carrier.canLoad(mek)).thenReturn(true);
            assertNotNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit, transport)));
        }

        @Test
        void shipMustHaveACompatibleBayAfterResetWithoutChangingLiveReservations() {
            Dropship dropship = new Dropship();
            dropship.addTransporter(new LightVehicleBay(1, 1, 1));
            Unit ship = assignToShip(dropship);
            Set<Unit> deploying = Set.of(unit, ship);
            assertNotNull(unit.checkWalkOnDeployment(scenario, deploying));

            MekBay bay = new MekBay(2, 1, 2);
            dropship.addTransporter(bay);
            bay.setBayDamage(2);
            assertNotNull(unit.checkWalkOnDeployment(scenario, deploying));
            bay.setBayDamage(0);
            bay.setCurrentSpace(2);
            assertNull(unit.checkWalkOnDeployment(scenario, deploying));
            assertEquals(0, bay.getUnused());
            verify(mek, never()).setTargetBay(anyInt());
            when(mek.isSuperHeavy()).thenReturn(true);
            assertNotNull(unit.checkWalkOnDeployment(scenario, deploying));
        }

        @Test
        void onlyEarlierDeployingShipPassengersReserveTheLastBay() {
            Dropship dropship = new Dropship();
            MekBay bay = new MekBay(1, 1, 1);
            dropship.addTransporter(bay);
            Unit ship = assignToShip(dropship);
            Unit other = new Unit(mock(Mek.class), campaign);
            other.setId(UUID.randomUUID());
            other.setTransportShipAssignment(new TransportShipAssignment(ship, 1));
            ship.addShipTransportedUnit(other);
            Set<Unit> deploying = Set.of(unit, other, ship);

            when(campaign.getPlayerForce().getAllUnitsInTheTOE(false)).thenReturn(List.of(other.getId(), unit.getId()));
            assertNotNull(unit.checkWalkOnDeployment(scenario, deploying));
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit, ship)));
            when(campaign.getPlayerForce().getAllUnitsInTheTOE(false)).thenReturn(List.of(unit.getId(), other.getId()));
            assertNull(unit.checkWalkOnDeployment(scenario, deploying));
            assertEquals(1, bay.getUnused());
        }

        private Unit assignToShip(Dropship dropship) {
            PlayerForce force = mock(PlayerForce.class);
            when(campaign.getPlayerForce()).thenReturn(force);
            Unit ship = new Unit(dropship, campaign);
            ship.setId(UUID.randomUUID());
            ship.initializeShipTransportSpace();
            ship.addShipTransportedUnit(unit);
            unit.setTransportShipAssignment(new TransportShipAssignment(ship, 1));
            return ship;
        }

        @Test
        void offBoardSelectionOnlyExemptsArtillery() {
            scenario.setUnitDeployingOffBoard(unit.getId(), true);
            assertNotNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            WeaponMounted weapon = mock(WeaponMounted.class);
            WeaponType artillery = mock(WeaponType.class);
            when(artillery.getAtClass()).thenReturn(WeaponType.CLASS_ARTILLERY);
            when(weapon.getType()).thenReturn(artillery);
            when(mek.getTotalWeaponList()).thenReturn(List.of(weapon));
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
        }

        @Test
        void gyroDoesNotPreventTrackedWheeledOrFighterEntry() {
            when(mek.getMovementMode()).thenReturn(EntityMovementMode.TRACKED);
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            when(mek.getMovementMode()).thenReturn(EntityMovementMode.WHEELED);
            assertNull(unit.checkWalkOnDeployment(scenario, Set.of(unit)));
            LandAirMek lam = mock(LandAirMek.class);
            when(lam.getGyroHits()).thenReturn(4);
            when(lam.getStartingPos(false)).thenReturn(Board.START_S);
            when(lam.getConversionMode()).thenReturn(LandAirMek.CONV_MODE_FIGHTER);
            assertNull(new Unit(lam, campaign).checkWalkOnDeployment(scenario, Set.of()));
        }
    }

    private static Entity entityOfType(int unitType) {
        Entity entity = mock(Entity.class);
        when(entity.getUnitType()).thenReturn(unitType);
        return entity;
    }

    @Test
    void warShipIsBlockedOnGround() {
        assertTrue(BriefingTab.isSpaceOnlyUnitOnNonSpaceBoard(entityOfType(UnitType.WARSHIP), Scenario.T_GROUND));
    }

    @Test
    void warShipIsBlockedInAtmosphere() {
        assertTrue(BriefingTab.isSpaceOnlyUnitOnNonSpaceBoard(entityOfType(UnitType.WARSHIP), Scenario.T_ATMOSPHERE));
    }

    @Test
    void warShipIsAllowedInSpace() {
        assertFalse(BriefingTab.isSpaceOnlyUnitOnNonSpaceBoard(entityOfType(UnitType.WARSHIP), Scenario.T_SPACE));
    }

    @Test
    void jumpShipAndSpaceStationAreBlockedOnGround() {
        assertTrue(BriefingTab.isSpaceOnlyUnitOnNonSpaceBoard(entityOfType(UnitType.JUMPSHIP), Scenario.T_GROUND));
        assertTrue(BriefingTab.isSpaceOnlyUnitOnNonSpaceBoard(entityOfType(UnitType.SPACE_STATION), Scenario.T_GROUND));
    }

    @Test
    void mekIsAllowedOnGround() {
        assertFalse(BriefingTab.isSpaceOnlyUnitOnNonSpaceBoard(entityOfType(UnitType.MEK), Scenario.T_GROUND));
    }

    @Test
    void dropShipIsNotBlockedHere() {
        // DropShips can make ground/atmospheric landfall, so they follow the scenario's own rules rather than being
        // refused by this space-only guard.
        assertFalse(BriefingTab.isSpaceOnlyUnitOnNonSpaceBoard(entityOfType(UnitType.DROPSHIP), Scenario.T_GROUND));
    }

    @Test
    void aerospaceFighterIsNotBlockedHere() {
        assertFalse(BriefingTab.isSpaceOnlyUnitOnNonSpaceBoard(entityOfType(UnitType.AEROSPACE_FIGHTER),
              Scenario.T_GROUND));
    }
}
