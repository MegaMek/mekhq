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
package mekhq.campaign.personnel.medical.advancedMedicalAlternate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.force.Detachment;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.log.MedicalLogger;
import mekhq.campaign.personnel.Injury;
import mekhq.campaign.personnel.InjuryType;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.medical.BodyLocation;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.PlanetarySystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import testUtilities.parts.FixedDieRolls;
import testUtilities.parts.PartsScenario;

/**
 * Diseases spread only among the people at the same place, and each place is exposed to, and inoculated for, its own
 * world rather than the main force's.
 */
class DiseaseAtTheirPlaceTest {
    private static final String BASE_SYSTEM_ID = "Base System";
    private static final String BASE_PLANET_ID = "Base Planet";
    /** With every die showing 1, every roll through Compute is 0, so every new-disease and spread roll succeeds. */
    private static final int EVERY_ROLL_SUCCEEDS = 1;

    private Campaign campaign;
    private ForceHumanResources humanResources;
    private Detachment mainDetachment;
    private PlayerBase base;
    private Person personWithMainForce;
    private Person personAtBase;
    private MockedStatic<MedicalLogger> medicalLogger;
    private MockedStatic<CanonicalDiseaseType> canonicalDiseaseType;

    @BeforeEach
    void setUp() {
        campaign = PartsScenario.create().getCampaign();
        humanResources = campaign.getPlayerForce().getHumanResources();
        mainDetachment = campaign.getPlayerForce().getForceDetachment();

        PlanetarySystem baseSystem = mock(PlanetarySystem.class);
        when(baseSystem.getId()).thenReturn(BASE_SYSTEM_ID);
        Planet basePlanet = mock(Planet.class);
        when(basePlanet.getId()).thenReturn(BASE_PLANET_ID);
        when(basePlanet.getParentSystem()).thenReturn(baseSystem);
        when(baseSystem.getPrimaryPlanet()).thenReturn(basePlanet);
        base = new PlayerBase(new FixedLocation(baseSystem));
        campaign.getCampaignLocationManager().addPlayerBase(base);

        personWithMainForce = person();
        personAtBase = person();
        personAtBase.setParent(base.getBasePersonnel());
        humanResources.invalidateActivePersonnelCache();

        medicalLogger = mockStatic(MedicalLogger.class);
        canonicalDiseaseType = mockStatic(CanonicalDiseaseType.class);
    }

    @AfterEach
    void tearDown() {
        canonicalDiseaseType.close();
        medicalLogger.close();
        FixedDieRolls.restore();
    }

    private Person person() {
        Person person = new Person("Test", "Person", campaign);
        person.setDateOfBirth(campaign.getLocalDate().minusYears(30));
        campaign.importPerson(person);
        return person;
    }

    private String mainPlanetId() {
        return mainDetachment.getCurrentLocation().getPlanet().getId();
    }

    private String mainSystemId() {
        return mainDetachment.getCurrentLocation().getCurrentSystem().getId();
    }

    /** A canonical disease that the given system's people may catch, and whose infections are recorded. */
    private InjuryType diseaseOf(String systemId) {
        InjuryType disease = mock(InjuryType.class);
        when(disease.getKey()).thenReturn("disease of " + systemId);
        when(disease.getSimpleName()).thenReturn("disease of " + systemId);
        Injury injury = mock(Injury.class);
        when(injury.getOriginalTime()).thenReturn(1);
        when(disease.newInjury(any(), any(), any(), anyInt())).thenReturn(injury);
        canonicalDiseaseType.when(() -> CanonicalDiseaseType.getAllActiveDiseases(eq(systemId), any(), anyBoolean()))
              .thenReturn(Set.of(disease));
        return disease;
    }

    @Test
    void theMainForceAndABaseAreTwoPlaces() {
        List<List<Person>> places = LocationUtils.groupByPlace(List.of(personWithMainForce, personAtBase), campaign);

        assertEquals(List.of(List.of(personWithMainForce), List.of(personAtBase)), places);
        assertEquals(mainDetachment, LocationUtils.findPlaceKey(personWithMainForce, campaign));
        assertNotEquals(mainDetachment, LocationUtils.findPlaceKey(personAtBase, campaign));
    }

    @Test
    void eachPlaceCatchesTheDiseasesOfItsOwnWorld() {
        assertNotEquals(BASE_SYSTEM_ID, mainSystemId());
        InjuryType mainForceDisease = diseaseOf(mainSystemId());
        InjuryType baseDisease = diseaseOf(BASE_SYSTEM_ID);
        FixedDieRolls.everyDieShows(EVERY_ROLL_SUCCEEDS);

        Inoculations.performDiseaseChecks(campaign);

        verify(mainForceDisease).newInjury(campaign, personWithMainForce, BodyLocation.INTERNAL, 1);
        verify(mainForceDisease, never()).newInjury(campaign, personAtBase, BodyLocation.INTERNAL, 1);
        verify(baseDisease).newInjury(campaign, personAtBase, BodyLocation.INTERNAL, 1);
        verify(baseDisease, never()).newInjury(campaign, personWithMainForce, BodyLocation.INTERNAL, 1);
    }

    @Test
    void eachPlaceIsExposedToTheBioweaponsOfItsOwnWorld() {
        diseaseOf(mainSystemId());
        diseaseOf(BASE_SYSTEM_ID);
        FixedDieRolls.everyDieShows(EVERY_ROLL_SUCCEEDS);

        Inoculations.performDiseaseChecks(campaign);

        canonicalDiseaseType.verify(() -> CanonicalDiseaseType.getAllActiveBioweapons(eq(mainSystemId()), any(),
              anyBoolean()));
        canonicalDiseaseType.verify(() -> CanonicalDiseaseType.getAllActiveBioweapons(eq(BASE_SYSTEM_ID), any(),
              anyBoolean()));
    }

    @Test
    void enablingDiseasesInoculatesEachPlaceForItsOwnWorld() {
        Inoculations.inoculateAllForNewlyEnabledDiseases(campaign);

        assertTrue(personWithMainForce.hasPlanetaryInoculation(mainPlanetId()));
        assertFalse(personWithMainForce.hasPlanetaryInoculation(BASE_PLANET_ID));
        assertTrue(personAtBase.hasPlanetaryInoculation(BASE_PLANET_ID));
        assertFalse(personAtBase.hasPlanetaryInoculation(mainPlanetId()));
    }

    @Test
    void arrivingAtABaseInoculatesOnlyThePeopleThere() {
        Inoculations.autoInoculateAll(campaign, base);

        assertTrue(personAtBase.hasPlanetaryInoculation(BASE_PLANET_ID));
        assertFalse(personWithMainForce.hasPlanetaryInoculation(BASE_PLANET_ID));
    }

    @Test
    void arrivingWithTheMainForceInoculatesOnlyThePeopleWithIt() {
        Inoculations.autoInoculateAll(campaign, mainDetachment);

        assertTrue(personWithMainForce.hasPlanetaryInoculation(mainPlanetId()));
        assertFalse(personAtBase.hasPlanetaryInoculation(mainPlanetId()));
    }
}
