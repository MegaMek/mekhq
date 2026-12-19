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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import megamek.common.units.Entity;
import mekhq.campaign.Campaign;
import mekhq.campaign.LocalHangar;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.force.Formation;
import mekhq.campaign.force.FormationType;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.mission.utilities.CombatRole;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Tests the whole-TO&amp;E Scale used by Hot Spots upkeep and the Command Center:
 * {@link ChaosContractDeterminationScale#generateScaleForTableOfOrganization} and its per-day cache,
 * {@link ChaosContractDeterminationScale#getScaleForTableOfOrganization}.
 *
 * <p>It counts the same units as the contract Scale: units in STANDARD formations with a Frontline or Maneuver role.
 * Units outside the TO&amp;E, units in other roles or formation types, and mothballed units are left out.</p>
 */
class ChaosTableOfOrganizationScaleTest {
    /** Per-Scale Battle Value without the battlefield support point conversion */
    private static final int BATTLE_VALUE_PER_SCALE = 4_500;
    /** Per-Scale Battle Value with 32 BSP x 500 BV folded in */
    private static final int CONVERTED_BATTLE_VALUE_PER_SCALE = 20_500;

    private static final int FORMATION_ID = 7;
    private static final int OTHER_FORMATION_ID = 8;
    private static final int RESERVE_FORMATION_ID = 9;
    private static final int PATROL_FORMATION_ID = 10;
    private static final int FRONTLINE_SUPPORT_FORMATION_ID = 11;
    private static final int UNASSIGNED_FORMATION_ID = -1;

    private PlayerForce playerForce;
    private LocalHangar hangar;
    private List<Unit> units;

    @BeforeEach
    void setUp() {
        playerForce = mock(PlayerForce.class);
        hangar = mock(LocalHangar.class);
        units = new ArrayList<>();
        when(hangar.getUnits()).thenAnswer(invocation -> new ArrayList<>(units));

        Formation frontline = mock(Formation.class);
        when(frontline.getCombatRoleInMemory()).thenReturn(CombatRole.FRONTLINE);
        when(frontline.isFormationType(FormationType.STANDARD)).thenReturn(true);
        when(playerForce.getFormation(FORMATION_ID)).thenReturn(frontline);

        // Every formation starts out Frontline, and changing its type does not change that role
        Formation frontlineSupport = mock(Formation.class);
        when(frontlineSupport.getCombatRoleInMemory()).thenReturn(CombatRole.FRONTLINE);
        when(frontlineSupport.isFormationType(FormationType.STANDARD)).thenReturn(false);
        when(playerForce.getFormation(FRONTLINE_SUPPORT_FORMATION_ID)).thenReturn(frontlineSupport);

        Formation reserve = mock(Formation.class);
        when(reserve.getCombatRoleInMemory()).thenReturn(CombatRole.RESERVE);
        when(reserve.isFormationType(FormationType.STANDARD)).thenReturn(true);
        when(playerForce.getFormation(RESERVE_FORMATION_ID)).thenReturn(reserve);

        Formation patrol = mock(Formation.class);
        when(patrol.getCombatRoleInMemory()).thenReturn(CombatRole.PATROL);
        when(patrol.isFormationType(FormationType.STANDARD)).thenReturn(true);
        when(playerForce.getFormation(PATROL_FORMATION_ID)).thenReturn(patrol);

        Formation maneuver = mock(Formation.class);
        when(maneuver.getCombatRoleInMemory()).thenReturn(CombatRole.MANEUVER);
        when(maneuver.isFormationType(FormationType.STANDARD)).thenReturn(true);
        when(playerForce.getFormation(OTHER_FORMATION_ID)).thenReturn(maneuver);

        when(playerForce.getFormation(UNASSIGNED_FORMATION_ID)).thenReturn(null);
    }

    private Unit addUnit(int formationId, boolean isMothballed, Integer battleValue) {
        Unit unit = mock(Unit.class);
        when(unit.getFormationId()).thenReturn(formationId);
        when(unit.isMothballed()).thenReturn(isMothballed);
        if (battleValue == null) {
            when(unit.getEntity()).thenReturn(null);
        } else {
            Entity entity = mock(Entity.class);
            when(entity.calculateBattleValue(true, true)).thenReturn(battleValue);
            when(unit.getEntity()).thenReturn(entity);
        }
        units.add(unit);
        return unit;
    }

    private int scale(boolean convertSupportPoints) {
        return ChaosContractDeterminationScale.roundScale(exactScale(convertSupportPoints));
    }

    private double exactScale(boolean convertSupportPoints) {
        return ChaosContractDeterminationScale.generateScaleForTableOfOrganization(playerForce, hangar,
              convertSupportPoints);
    }

    @Nested
    class GenerateScaleForTableOfOrganization {

        @Test
        void exactScaleKeepsThePartScale() {
            addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE + (BATTLE_VALUE_PER_SCALE / 2));

            assertEquals(1.5, exactScale(false), 0.000001);
        }

        @Test
        void anyBattleValueIsAtLeastScaleOne() {
            addUnit(FORMATION_ID, false, 1);

            assertEquals(1, scale(false));
        }

        /** A Support, Convoy, Security or Salvage formation left on its default Frontline role does not count. */
        @Test
        void nonStandardFormationsDoNotCount() {
            addUnit(FRONTLINE_SUPPORT_FORMATION_ID, false, BATTLE_VALUE_PER_SCALE * 10);
            addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE);

            assertEquals(1, scale(false));
        }

        /** The Command Center figure and the contract market's figure come from the same rule. */
        @Test
        void matchesTheContractScaleForTheSameHangar() {
            addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE * 2);
            addUnit(OTHER_FORMATION_ID, false, BATTLE_VALUE_PER_SCALE / 3);
            addUnit(FRONTLINE_SUPPORT_FORMATION_ID, false, BATTLE_VALUE_PER_SCALE);
            addUnit(RESERVE_FORMATION_ID, false, BATTLE_VALUE_PER_SCALE);
            addUnit(FORMATION_ID, true, BATTLE_VALUE_PER_SCALE);
            addUnit(UNASSIGNED_FORMATION_ID, false, BATTLE_VALUE_PER_SCALE);

            assertEquals(ChaosContractDeterminationScale.generateScaleForDetachment(playerForce, hangar, false),
                  exactScale(false), 0.000001);
        }

        @Test
        void reserveAndPatrolFormationsDoNotCount() {
            addUnit(RESERVE_FORMATION_ID, false, BATTLE_VALUE_PER_SCALE * 10);
            addUnit(PATROL_FORMATION_ID, false, BATTLE_VALUE_PER_SCALE * 10);
            addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE);

            assertEquals(1, scale(false));
        }

        @Test
        void mothballedUnitsDoNotCount() {
            Unit mothballed = addUnit(FORMATION_ID, true, BATTLE_VALUE_PER_SCALE * 10);
            addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE);

            assertEquals(1, scale(false));
            verify(mothballed, times(0)).getEntity();
        }

        @Test
        void unitsWithoutAnEntityAddNothing() {
            addUnit(FORMATION_ID, false, null);

            assertEquals(0, scale(false));
        }
    }

    @Nested
    class Cache {
        private final LocalDate today = LocalDate.of(3052, 6, 1);
        private Campaign campaign;
        private CampaignOptions campaignOptions;

        @BeforeEach
        void setUpCampaign() {
            campaign = campaignFor(playerForce, today);
            campaignOptions = campaign.getCampaignOptions();
            when(playerForce.getHangar()).thenReturn(hangar);
        }

        private Campaign campaignFor(PlayerForce force, LocalDate date) {
            Campaign newCampaign = mockCampaign();
            CampaignOptions newOptions = new CampaignOptions();
            newOptions.set(CampaignOption.USE_CHAOS_SCALE_SUPPORT_POINT_CONVERSION, false);
            when(newCampaign.getCampaignOptions()).thenReturn(newOptions);
            when(newCampaign.getPlayerForce()).thenReturn(force);
            when(newCampaign.getLocalDate()).thenReturn(date);
            return newCampaign;
        }

        @Test
        void repeatCallsTheSameDayReuseTheResult() {
            Unit unit = addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE * 2);
            Entity entity = unit.getEntity();

            assertEquals(2, ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign));
            assertEquals(2, ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign));
            assertEquals(2, ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign));

            verify(entity, times(1)).calculateBattleValue(true, true);
        }

        @Test
        void aNewDayRecalculates() {
            Unit unit = addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE * 2);
            Entity entity = unit.getEntity();
            ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign);

            when(entity.calculateBattleValue(true, true)).thenReturn(BATTLE_VALUE_PER_SCALE * 5);
            when(campaign.getLocalDate()).thenReturn(today.plusDays(1));

            assertEquals(5, ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign));
        }

        @Test
        void buyingOrSellingAUnitRecalculates() {
            addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE * 2);
            assertEquals(2, ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign));

            Unit bought = addUnit(FORMATION_ID, false, BATTLE_VALUE_PER_SCALE * 3);
            assertEquals(5, ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign));

            units.remove(bought);
            assertEquals(2, ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign));
        }

        @Test
        void changingTheConversionOptionRecalculates() {
            addUnit(FORMATION_ID, false, CONVERTED_BATTLE_VALUE_PER_SCALE);
            // 20,500 / 4,500 rounds to 5
            assertEquals(5,
                  ChaosContractDeterminationScale.roundScale(
                        ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign)));

            campaignOptions.set(CampaignOption.USE_CHAOS_SCALE_SUPPORT_POINT_CONVERSION, true);

            assertEquals(1, ChaosContractDeterminationScale.getScaleForTableOfOrganization(campaign));
        }
    }
}
