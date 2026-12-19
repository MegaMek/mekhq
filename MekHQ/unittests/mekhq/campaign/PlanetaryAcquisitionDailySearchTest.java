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
package mekhq.campaign;

import static mekhq.campaign.enums.DailyReportType.ACQUISITIONS;
import static mekhq.campaign.personnel.skills.SkillType.EXP_REGULAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static testUtilities.universe.TestStarSystems.addToStarMap;
import static testUtilities.universe.TestStarSystems.system;

import java.util.List;

import megamek.common.rolls.TargetRoll;
import mekhq.campaign.campaignOptions.AcquisitionsType;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.market.ForceShoppingList;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.equipment.EquipmentPart;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.PlanetarySystem.PlanetaryRating;
import mekhq.campaign.universe.PlanetarySystem.PlanetarySophistication;
import mekhq.campaign.universe.TestSystems;
import mekhq.campaign.work.IAcquisitionWork;
import mekhq.campaign.work.PlanetaryAcquisitionModifiers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.FixedDieRolls;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * The daily Planetary Acquisition search, run end to end on a small cluster of fictional worlds. The force sits on an
 * uninhabited world, the nearest world is Regressed, then come an ordinary C-rated world one jump away and an A-rated
 * world two jumps away. Every planet modifier starts at 0, so each test sets only the ones it is about.
 *
 * <p>These are the rules the glossary entry 'Planetary Acquisition: The Daily Search' describes.</p>
 */
class PlanetaryAcquisitionDailySearchTest {
    private static final int WAITING_PERIOD_DAYS = 7;
    private static final Money STARTING_FUNDS = Money.of(1_000_000);
    private static final String OWNER = "FS";
    /** A roll of 10 on two dice. */
    private static final int ROLL_OF_TEN_FACE = 5;
    private static final int ROLL_OF_TWELVE_FACE = 6;

    private final PlanetarySystem home = system("Acq Home", 2000, 2000, "G2V", null, "X-X-X-X-X");
    private final PlanetarySystem regressedWorld = system("Acq Regressed", 2010, 2000, "G2V", OWNER, "X-X-X-X-X");
    private final PlanetarySystem nearWorld = system("Acq Near", 2020, 2000, "G2V", OWNER, "C-C-C-C-C");
    private final PlanetarySystem betterWorld = system("Acq Better", 2050, 2000, "G2V", OWNER, "A-C-C-A-C");

    private PartsScenario scenario;
    private Campaign campaign;
    private Person tech;
    private MissingPart missingLaser;

    @BeforeEach
    void setUp() {
        scenario = PartsScenario.create();
        campaign = scenario.getCampaign();
        CampaignOptions options = campaign.getCampaignOptions();
        options.set(CampaignOption.ACQUISITIONS_TYPE, AcquisitionsType.ANY_TECH);
        options.set(CampaignOption.USE_PLANETARY_ACQUISITION, true);
        options.set(CampaignOption.MAX_JUMPS_PLANETARY_ACQUISITION, 2);
        options.set(CampaignOption.PLANET_ACQUISITION_VERBOSE, false);
        options.set(CampaignOption.USE_MARGIN_OF_SUCCESS_DELIVERY, false);
        options.set(CampaignOption.PAY_FOR_PARTS, true);
        options.set(CampaignOption.WAITING_PERIOD, WAITING_PERIOD_DAYS);
        options.set(CampaignOption.MAX_ACQUISITIONS, 0);
        options.set(CampaignOption.UNIT_TRANSIT_TIME, CampaignOptions.TRANSIT_UNIT_MONTH);
        for (PlanetarySophistication sophistication : PlanetarySophistication.values()) {
            options.setPlanetTechAcquisitionBonus(0, sophistication);
        }
        for (PlanetaryRating rating : PlanetaryRating.values()) {
            options.setPlanetIndustryAcquisitionBonus(0, rating);
            options.setPlanetOutputAcquisitionBonus(0, rating);
        }
        campaign.getPlayerForce().getFinances().credit(TransactionType.MISCELLANEOUS, campaign.getLocalDate(),
              STARTING_FUNDS, "test funds");

        TestSystems starMap = TestSystems.getInstance();
        assertTrue(starMap.getSystems().containsValue(campaign.getCurrentSystem()),
              "the test campaign's systems are the TestSystems instance");
        addToStarMap(starMap, home, regressedWorld, nearWorld, betterWorld);
        campaign.setLocation(new CurrentLocation(home, 0));
        assertSame(home, campaign.getCurrentSystem());

        Unit locust = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        tech = scenario.withTech(EXP_REGULAR);
        for (EquipmentPart equipmentPart : PartsScenario.unitParts(locust, EquipmentPart.class)) {
            if ("Medium Laser".equals(equipmentPart.getName())) {
                equipmentPart.remove(false);
                break;
            }
        }
        missingLaser = PartsScenario.unitParts(locust, MissingPart.class).getFirst();
    }

    @AfterEach
    void restoreDice() {
        FixedDieRolls.restore();
    }

    // region Helpers

    private IAcquisitionWork orderReplacementLaser() {
        IAcquisitionWork order = missingLaser.getAcquisitionPart().getAcquisitionWork();
        shoppingList().addShoppingItem(order, 1, campaign);
        return order;
    }

    private ForceShoppingList shoppingList() {
        return campaign.getPlayerForce().getShoppingList();
    }

    private void shopForTheDay() {
        campaign.getPlayerForce().setShoppingList(campaign.goShopping(shoppingList()));
    }

    /** @return the target number for {@code order} before any world's modifiers */
    private int targetNumberWithoutAWorld(IAcquisitionWork order) {
        return campaign.checkAcquisition(order, tech).getTargetNumber().getValue();
    }

    /** @return the target number and modifiers the purchase screens show for {@code order} */
    private TargetRoll shownOdds(IAcquisitionWork order) {
        return PlanetaryAcquisitionModifiers.addForSearchArea(campaign, order,
              campaign.getAcquisitionModifiers(order));
    }

    private boolean acquisitionsReportContains(String text) {
        return campaign.getDailyReportLog().getLines(ACQUISITIONS).stream().anyMatch(line -> line.contains(text));
    }

    private Part deliveredLaser() {
        List<Part> spareParts = scenario.getWarehouse().getSpareParts();
        assertEquals(1, spareParts.size(), "expected exactly one laser outside the Locust");
        return spareParts.getFirst();
    }

    private void setTechModifier(PlanetarySophistication sophistication, int modifier) {
        campaign.getCampaignOptions().setPlanetTechAcquisitionBonus(modifier, sophistication);
    }

    // endregion Helpers

    /**
     * The force is on an uninhabited world and the nearest world is Regressed; neither is searched, and the laser is
     * bought one jump away, with the delivery time from there.
     */
    @Test
    void aForceOnAnUninhabitedWorldBuysFromTheNearestWorldThatSells() {
        IAcquisitionWork order = orderReplacementLaser();
        FixedDieRolls.everyDieShows(ROLL_OF_TWELVE_FACE);
        int deliveryFromTheNearWorld = campaign.calculatePartTransitTime(nearWorld, home);

        shopForTheDay();

        assertTrue(shoppingList().getShoppingList().isEmpty());
        assertTrue(acquisitionsReportContains("on Acq Near"), "the report names the world the laser came from");
        assertEquals(deliveryFromTheNearWorld, deliveredLaser().getDaysToArrival());
        assertEquals(1, tech.getAcquisitions(), "only the buying roll uses an acquisition attempt");
        assertEquals(0, order.getQuantity());
    }

    /**
     * Failing to find a contact costs nothing, so with only one acquisition attempt the tech can fail on the near
     * world and still buy on the next one.
     */
    @Test
    void aFailedContactRollCostsNoAttemptSoTheSearchMovesOn() {
        campaign.getCampaignOptions().set(CampaignOption.MAX_ACQUISITIONS, 1);
        IAcquisitionWork order = orderReplacementLaser();
        int baseTargetNumber = targetNumberWithoutAWorld(order);
        assertTrue(baseTargetNumber <= 10, "the tech needs a reachable target number for this test");
        // the near world needs an 11, the better world a 10, and every die rolls a 10
        setTechModifier(PlanetarySophistication.C, 11 - baseTargetNumber);
        setTechModifier(PlanetarySophistication.A, 10 - baseTargetNumber);
        FixedDieRolls.everyDieShows(ROLL_OF_TEN_FACE);

        shopForTheDay();

        assertTrue(shoppingList().getShoppingList().isEmpty(), "the laser is bought on the better world");
        assertTrue(acquisitionsReportContains("on Acq Better"));
        assertEquals(1, tech.getAcquisitions());
    }

    @Test
    void aWorldBeyondTheJumpRangeIsNotSearched() {
        campaign.getCampaignOptions().set(CampaignOption.MAX_JUMPS_PLANETARY_ACQUISITION, 1);
        IAcquisitionWork order = orderReplacementLaser();
        // only the better world, two jumps away, can supply the laser
        setTechModifier(PlanetarySophistication.C, 20);
        FixedDieRolls.everyDieShows(ROLL_OF_TWELVE_FACE);

        shopForTheDay();

        assertSame(order, shoppingList().getShoppingList().getFirst());
        assertTrue(acquisitionsReportContains("can reach the target number for"),
              "no one can reach the laser on any world in range");
        assertEquals(WAITING_PERIOD_DAYS, order.getDaysToWait());
    }

    /**
     * The purchase screens show the best target number in range, and name the world it comes from, so the player
     * sees the odds the search actually has.
     */
    @Test
    void theShownOddsAreThoseOfTheBestWorldInRange() {
        IAcquisitionWork order = orderReplacementLaser();
        setTechModifier(PlanetarySophistication.A, -2);
        setTechModifier(PlanetarySophistication.C, 1);
        int withoutAWorld = campaign.getAcquisitionModifiers(order).getValue();

        TargetRoll withBothInRange = shownOdds(order);
        assertEquals(withoutAWorld - 2, withBothInRange.getValue());
        assertTrue(withBothInRange.getDesc().contains("Acq Better"), withBothInRange.getDesc());

        campaign.getCampaignOptions().set(CampaignOption.MAX_JUMPS_PLANETARY_ACQUISITION, 1);
        TargetRoll withOnlyTheNearWorld = shownOdds(order);
        assertEquals(withoutAWorld + 1, withOnlyTheNearWorld.getValue());
        assertTrue(withOnlyTheNearWorld.getDesc().contains("Acq Near"), withOnlyTheNearWorld.getDesc());
    }

    @Test
    void withNoInhabitedWorldInRangeTheOrderIsImpossibleAndWaitsOutThePeriod() {
        campaign.getCampaignOptions().set(CampaignOption.MAX_JUMPS_PLANETARY_ACQUISITION, 0);
        IAcquisitionWork order = orderReplacementLaser();

        assertTrue(shownOdds(order).isImpossible(), "the force's own world is uninhabited");

        FixedDieRolls.everyDieShows(ROLL_OF_TWELVE_FACE);
        shopForTheDay();

        assertSame(order, shoppingList().getShoppingList().getFirst());
        assertEquals(WAITING_PERIOD_DAYS, order.getDaysToWait(), "an order with nowhere to look is not retried daily");
        assertEquals(0, tech.getAcquisitions());
    }

    @Test
    void aLogisticianShortensAPlanetaryDelivery() {
        tech.getOptions().getOption(PersonnelOptions.ADMIN_LOGISTICIAN).setValue(true);
        orderReplacementLaser();
        FixedDieRolls.everyDieShows(ROLL_OF_TWELVE_FACE);
        int deliveryFromTheNearWorld = campaign.calculatePartTransitTime(nearWorld, home);

        shopForTheDay();

        assertEquals((int) Math.round(deliveryFromTheNearWorld * 0.9), deliveredLaser().getDaysToArrival());
    }
}
