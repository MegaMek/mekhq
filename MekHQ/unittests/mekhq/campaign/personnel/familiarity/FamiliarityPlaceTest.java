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
package mekhq.campaign.personnel.familiarity;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import megamek.common.units.Entity;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.PlanetarySystem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;

/**
 * Familiarity only reaches people who are with the unit, and the periodic gain reaches units wherever they are.
 */
class FamiliarityPlaceTest {
    /** 3025-01-01 is a Saturday. */
    private static final LocalDate FIRST_OF_THE_MONTH = LocalDate.of(3025, 1, 1);
    /** 3025-01-03 is a Monday. */
    private static final LocalDate MONDAY = LocalDate.of(3025, 1, 3);

    private Campaign campaign;
    private PlayerBase base;

    @BeforeEach
    void beforeEach() {
        campaign = mock(Campaign.class, Answers.RETURNS_DEEP_STUBS);
        CampaignOptions options = mock(CampaignOptions.class);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(options.get(CampaignOption.CHASSIS_FAMILIARITY_MODE)).thenReturn(Familiarity.NORMAL);
        when(options.get(CampaignOption.CHASSIS_FAMILIARITY_SPEED)).thenReturn(1);
        base = new PlayerBase(new FixedLocation(mock(PlanetarySystem.class)));
    }

    private Unit eligibleUnitWithTech(Person tech) {
        Unit unit = mock(Unit.class);
        Entity entity = mock(Entity.class);
        when(entity.isChassisFamiliarityEligible()).thenReturn(true);
        when(entity.getChassis()).thenReturn("Atlas");
        when(unit.getEntity()).thenReturn(entity);
        when(unit.getCrew()).thenReturn(List.of());
        when(unit.getTech()).thenReturn(tech);
        return unit;
    }

    @Test
    void aTechAtAnotherPlaceLearnsNothingFromTheUnit() {
        Person techAtABase = mock(Person.class);
        when(techAtABase.getLocationNode()).thenReturn(base.getBasePersonnel().getLocationNode());

        Familiarity.assignFamiliarity(campaign, eligibleUnitWithTech(techAtABase), 200, 1, FamiliarityGainType.SINGLE);

        verify(techAtABase, never()).getTechUnits();
    }

    @Test
    void aTechWithTheUnitLearnsFromIt() {
        Person techWithTheUnit = mock(Person.class);
        when(techWithTheUnit.getTechUnits()).thenReturn(List.of());
        when(techWithTheUnit.getOptions()).thenReturn(mock(PersonnelOptions.class));

        Familiarity.assignFamiliarity(campaign, eligibleUnitWithTech(techWithTheUnit), 200, 1,
              FamiliarityGainType.SINGLE);

        verify(techWithTheUnit).getTechUnits();
    }

    @Test
    void theMonthlyGainReachesUnitsAtABase() {
        Unit unitAtABase = mock(Unit.class);
        when(unitAtABase.getLocationNode()).thenReturn(base.getBaseHangar().getLocationNode());
        when(campaign.getAllUnits()).thenReturn(List.of(unitAtABase));

        Familiarity.processPeriodicFamiliarity(campaign, FIRST_OF_THE_MONTH);

        verify(unitAtABase).getEntity();
    }

    @Test
    void theWeeklyContractGainSkipsUnitsAwayFromTheMainForce() {
        PlanetarySystem contractSystem = mock(PlanetarySystem.class);
        AbstractLocation mainForceLocation = mock(AbstractLocation.class);
        when(mainForceLocation.getCurrentSystem()).thenReturn(contractSystem);
        when(mainForceLocation.isOnPlanet()).thenReturn(true);
        when(campaign.getPlayerForce().getForceDetachment().getCurrentLocation()).thenReturn(mainForceLocation);
        AbstractContract contract = mock(AbstractContract.class);
        when(contract.getTargetSystem()).thenReturn(contractSystem);
        when(contract.isPlayerAttacker()).thenReturn(true);
        when(campaign.getActiveContracts()).thenReturn(List.of(contract));

        Unit unitWithTheMainForce = mock(Unit.class);
        Unit unitAtABase = mock(Unit.class);
        when(unitAtABase.getLocationNode()).thenReturn(base.getBaseHangar().getLocationNode());
        when(campaign.getAllUnits()).thenReturn(List.of(unitWithTheMainForce, unitAtABase));

        Familiarity.processPeriodicFamiliarity(campaign, MONDAY);

        verify(unitWithTheMainForce).getEntity();
        verify(unitAtABase, never()).getEntity();
    }
}
