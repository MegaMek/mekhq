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
package mekhq.campaign.force;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import java.util.Vector;

import megamek.common.units.Entity;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.reputation.camOpsReputation.ForceReputationController;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.factionStanding.FactionStandings;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link AbstractForce#calculateFleetAltitudeCapability(Campaign)}, in particular that conventional fighters -
 * which {@link Entity#isAerospace()} reports as aerospace - are not counted as space-capable.
 */
class FleetAltitudeCapabilityCalculationTest {
    private enum UnitKind {
        GROUND,
        CONVENTIONAL_FIGHTER,
        AEROSPACE_FIGHTER
    }

    private static PlayerForce forceWithOneCombatTeamOf(Campaign campaign, UnitKind... unitKinds) {
        PlayerForce playerForce = spy(new PlayerForce(mock(Faction.class),
              megamek.common.enums.Faction.IS,
              null,
              mock(Finances.class),
              mock(ForceReputationController.class),
              0,
              mock(FactionStandings.class),
              mock(CampaignOptions.class)));

        Vector<UUID> unitIds = new Vector<>();
        for (UnitKind unitKind : unitKinds) {
            Entity entity = mock(Entity.class);
            when(entity.isConventionalFighter()).thenReturn(unitKind == UnitKind.CONVENTIONAL_FIGHTER);
            // Conventional fighters are fighters, so isAerospace() is true for them too
            when(entity.isAerospace()).thenReturn(unitKind != UnitKind.GROUND);

            Unit unit = mock(Unit.class);
            when(unit.getEntity()).thenReturn(entity);

            UUID unitId = UUID.randomUUID();
            when(campaign.getUnit(unitId)).thenReturn(unit);
            unitIds.add(unitId);
        }

        Formation formation = mock(Formation.class);
        when(formation.getAllUnits(false)).thenReturn(unitIds);

        CombatTeam combatTeam = mock(CombatTeam.class);
        when(combatTeam.getFormation(campaign)).thenReturn(formation);

        doReturn(List.of(combatTeam)).when(playerForce).getCombatTeamsAsList(campaign);
        return playerForce;
    }

    @Test
    void conventionalFightersOnlyAreAtmosphereOnly() {
        Campaign campaign = mock(Campaign.class);
        PlayerForce playerForce = forceWithOneCombatTeamOf(campaign,
              UnitKind.CONVENTIONAL_FIGHTER,
              UnitKind.CONVENTIONAL_FIGHTER);

        assertEquals(FleetAltitudeCapability.ATMOSPHERE_ONLY, playerForce.calculateFleetAltitudeCapability(campaign));
    }

    @Test
    void aerospaceFightersAreSpaceAndAtmosphere() {
        Campaign campaign = mock(Campaign.class);
        PlayerForce playerForce = forceWithOneCombatTeamOf(campaign,
              UnitKind.CONVENTIONAL_FIGHTER,
              UnitKind.AEROSPACE_FIGHTER);

        assertEquals(FleetAltitudeCapability.SPACE_AND_ATMOSPHERE,
              playerForce.calculateFleetAltitudeCapability(campaign));
    }

    @Test
    void anyGroundUnitIsUnrestricted() {
        Campaign campaign = mock(Campaign.class);
        PlayerForce playerForce = forceWithOneCombatTeamOf(campaign,
              UnitKind.CONVENTIONAL_FIGHTER,
              UnitKind.GROUND);

        assertEquals(FleetAltitudeCapability.UNRESTRICTED, playerForce.calculateFleetAltitudeCapability(campaign));
    }
}
