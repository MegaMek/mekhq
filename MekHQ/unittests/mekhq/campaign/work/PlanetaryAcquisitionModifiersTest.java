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
package mekhq.campaign.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import megamek.common.TargetRollModifier;
import megamek.common.rolls.TargetRoll;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.AcquisitionsType;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.parts.equipment.EquipmentPart;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.PlanetarySystem.PlanetarySophistication;
import mekhq.campaign.universe.TestSystems;
import mekhq.campaign.work.PlanetaryAcquisitionModifiers.SearchAreaCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * Under Planetary Acquisition the daily search adds the planet's tech, industry and output modifiers, but the
 * Procurement tab and the other screens showed the target number without them. A part shown at 3+ was rolled against a
 * much higher number, and failed day after day with no reason given (issue #5691).
 *
 * <p>The screens then showed only the current system's modifiers, though the search tries every inhabited world in
 * range and skips empty ones. A force at an abandoned world was shown every item as impossible ("Regressed:
 * Pre-industrial world") while friendly worlds a jump away could supply it. The screens now show the best world in the
 * search's range.</p>
 */
class PlanetaryAcquisitionModifiersTest {
    private static final int PLANET_TECH_PENALTY = 3;

    private Campaign campaign;
    private MissingPart missingLaser;

    @BeforeEach
    void setUp() {
        PartsScenario scenario = PartsScenario.create();
        campaign = scenario.getCampaign();
        // the test systems are loaded without being indexed by location, so the search would find no system at all
        TestSystems systems = TestSystems.getInstance();
        assertTrue(systems.getSystems().containsValue(campaign.getCurrentSystem()),
              "the test campaign's systems are the TestSystems instance");
        systems.indexLoadedSystems();
        CampaignOptions options = campaign.getCampaignOptions();
        options.set(CampaignOption.USE_PLANETARY_ACQUISITION, true);
        options.set(CampaignOption.MAX_JUMPS_PLANETARY_ACQUISITION, 0);
        for (PlanetarySophistication sophistication : PlanetarySophistication.values()) {
            options.setPlanetTechAcquisitionBonus(PLANET_TECH_PENALTY, sophistication);
        }
        Unit locust = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        PartsScenario.unitParts(locust, EquipmentPart.class).getFirst().remove(false);
        missingLaser = PartsScenario.unitParts(locust, MissingPart.class).getFirst();
    }

    private int shownModifiers() {
        return PlanetaryAcquisitionModifiers.addForSearchArea(campaign, missingLaser,
              campaign.getAcquisitionModifiers(missingLaser)).getValue();
    }

    private int modifiersWithoutThePlanet() {
        return campaign.getAcquisitionModifiers(missingLaser).getValue();
    }

    @Test
    void theShownModifiersIncludeTheOnlyPlanetInRange() {
        PlanetarySystem currentSystem = campaign.getCurrentSystem();
        assertNotNull(currentSystem, "The test campaign starts in a star system");
        List<TargetRollModifier> planetModifiers = PlanetaryAcquisitionModifiers.forSystem(campaign, missingLaser,
              currentSystem);
        int planetTotal = planetModifiers.stream().mapToInt(TargetRollModifier::value).sum();
        assertTrue(planetTotal >= PLANET_TECH_PENALTY, "Every tech level carries a penalty in this test");

        assertEquals(modifiersWithoutThePlanet() + planetTotal, shownModifiers(),
              "The shown modifiers include the ones the daily search adds here");
    }

    @Test
    void theShownModifiersIgnoreThePlanetWithoutPlanetaryAcquisition() {
        campaign.getCampaignOptions().set(CampaignOption.USE_PLANETARY_ACQUISITION, false);

        assertEquals(modifiersWithoutThePlanet(), shownModifiers());
    }

    /**
     * Under Automatic acquisitions every order simply arrives, so Planetary Acquisition has no effect and the shown
     * odds must not say an order is impossible for want of a world in range.
     */
    @Test
    void theShownModifiersIgnoreThePlanetUnderAutomaticAcquisitions() {
        campaign.getCampaignOptions().set(CampaignOption.ACQUISITIONS_TYPE, AcquisitionsType.AUTOMATIC);

        assertEquals(modifiersWithoutThePlanet(), shownModifiers());
    }

    private int planetModifiersShownBy(SearchAreaCache searchAreaCache) {
        return PlanetaryAcquisitionModifiers.addForSearchArea(searchAreaCache, missingLaser,
              campaign.getAcquisitionModifiers(missingLaser)).getValue() - modifiersWithoutThePlanet();
    }

    @Test
    void aSearchAreaCacheReusesTheBestWorldUntilTheDayChanges() {
        SearchAreaCache searchAreaCache = new SearchAreaCache(campaign);
        int planetModifiersBefore = planetModifiersShownBy(searchAreaCache);

        for (PlanetarySophistication sophistication : PlanetarySophistication.values()) {
            campaign.getCampaignOptions().setPlanetTechAcquisitionBonus(PLANET_TECH_PENALTY + 3, sophistication);
        }
        assertEquals(planetModifiersBefore, planetModifiersShownBy(searchAreaCache),
              "The same day, the cache reuses the search area it already worked out");
        assertEquals(planetModifiersBefore + 3, planetModifiersShownBy(new SearchAreaCache(campaign)),
              "A new cache works the search area out again");

        campaign.setLocalDate(campaign.getLocalDate().plusDays(1));
        assertEquals(planetModifiersBefore + 3, planetModifiersShownBy(searchAreaCache),
              "On a new day, the cache works the search area out again");
    }

    @Test
    void aPurchaseNotTiedToASystemHasNoPlanetModifiers() {
        assertTrue(PlanetaryAcquisitionModifiers.forSystem(campaign, missingLaser, null).isEmpty());
    }

    /**
     * @return a system whose primary planet gives {@code modifiers} to any purchase
     */
    private static PlanetarySystem systemWithModifiers(String name, TargetRollModifier... modifiers) {
        Planet planet = mock(Planet.class);
        when(planet.getAcquisitionMods(any(), any(), any(), any(), anyBoolean())).thenReturn(List.of(modifiers));
        PlanetarySystem system = mock(PlanetarySystem.class);
        when(system.getPrimaryPlanet()).thenReturn(planet);
        when(system.getPrintableName(any())).thenReturn(name);
        return system;
    }

    private static int total(List<TargetRollModifier> modifiers) {
        return modifiers.stream().mapToInt(TargetRollModifier::value).sum();
    }

    @Test
    void theShownModifiersAreThoseOfTheBestWorldInRange() {
        PlanetarySystem nearWorld = systemWithModifiers("Jarett", new TargetRollModifier(2, "planet tech: D"),
              new TargetRollModifier(2, "planet output: D"));
        PlanetarySystem betterWorld = systemWithModifiers("Polcenigo", new TargetRollModifier(2, "planet tech: D"),
              new TargetRollModifier(1, "planet output: C"));

        List<TargetRollModifier> shown = PlanetaryAcquisitionModifiers.forBestSystem(campaign, missingLaser,
              List.of(nearWorld, betterWorld));

        assertEquals(3, total(shown), "The search can roll against the lower total on Polcenigo");
        assertTrue(shown.stream().allMatch(modifier -> modifier.getDesc().startsWith("Polcenigo")),
              "Each shown modifier names the world it comes from");
    }

    @Test
    void aWorldThatCannotSupplyTheItemIsPassedOver() {
        PlanetarySystem abandonedWorld = systemWithModifiers("Ferranil",
              new TargetRollModifier(TargetRoll.IMPOSSIBLE, "Uninhabited world: no one here can supply parts"));
        PlanetarySystem friendlyWorld = systemWithModifiers("Polcenigo", new TargetRollModifier(2, "planet tech: D"));

        List<TargetRollModifier> shown = PlanetaryAcquisitionModifiers.forBestSystem(campaign, missingLaser,
              List.of(abandonedWorld, friendlyWorld));

        assertEquals(2, total(shown), "The search skips Ferranil and can still buy on Polcenigo");
    }

    @Test
    void whenNoWorldCanSupplyTheItemTheNearestSaysWhy() {
        PlanetarySystem nearestWorld = systemWithModifiers("Garstedt",
              new TargetRollModifier(TargetRoll.IMPOSSIBLE, "Industry F: too little industry to supply parts"));
        PlanetarySystem enemyWorld = systemWithModifiers("Idlewind",
              new TargetRollModifier(TargetRoll.IMPOSSIBLE, "No supplies from enemy planets"));

        List<TargetRollModifier> shown = PlanetaryAcquisitionModifiers.forBestSystem(campaign, missingLaser,
              List.of(nearestWorld, enemyWorld));

        assertEquals(1, shown.size());
        assertEquals(TargetRoll.IMPOSSIBLE, shown.getFirst().value());
        assertTrue(shown.getFirst().getDesc().contains("Garstedt"), shown.getFirst().getDesc());
        assertTrue(shown.getFirst().getDesc().contains("Industry F: too little industry to supply parts"),
              shown.getFirst().getDesc());
    }

    @Test
    void withNoInhabitedWorldInRangeTheItemCannotBeBought() {
        List<TargetRollModifier> shown = PlanetaryAcquisitionModifiers.forBestSystem(campaign, missingLaser,
              List.of());

        assertEquals(1, shown.size());
        assertEquals(TargetRoll.IMPOSSIBLE, shown.getFirst().value());
    }
}
