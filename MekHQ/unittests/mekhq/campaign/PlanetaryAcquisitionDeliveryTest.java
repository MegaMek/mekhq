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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static testUtilities.universe.TestStarSystems.system;

import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.location.IPlace;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.work.IAcquisitionWork;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.FixedDieRolls;
import testUtilities.parts.PartsScenario;

/**
 * Under Planetary Acquisition an order is searched for around the place it will be delivered to, and its delivery
 * time comes from the distance between the world that sold it and that place. These are the rules the glossary entry
 * 'Planetary Acquisition: Delivery' describes.
 */
class PlanetaryAcquisitionDeliveryTest {
    private static final String OWNER = "FS";
    private static final String WORKABLE = "C-C-C-C-C";
    private static final int RECHARGE_DAYS = 7;
    /** 'Days' has no constant: it is any Delivery Scale other than weeks or months (0 on the options page). */
    private static final int DELIVERY_SCALE_DAYS = 0;

    private Campaign campaign;
    private final PlanetarySystem seller = system("Seller", 500, 0, "G2V", OWNER, WORKABLE);

    @BeforeEach
    void setUp() {
        campaign = PartsScenario.create().getCampaign();
        // every die shows 1, so a pool of n dice comes to n
        FixedDieRolls.everyDieShows(1);
    }

    @AfterEach
    void restoreDice() {
        FixedDieRolls.restore();
    }

    private void useDeliveryScale(int transitUnit) {
        campaign.getCampaignOptions().set(CampaignOption.UNIT_TRANSIT_TIME, transitUnit);
    }

    private static int tripToJumpPoint(PlanetarySystem system) {
        return (int) Math.ceil(system.getTimeToJumpPoint(1.0));
    }

    // region Delivery time

    @Test
    void anItemBoughtInItsOwnSystemTakesOnlyTheShippingTime() {
        useDeliveryScale(CampaignOptions.TRANSIT_UNIT_MONTH);
        assertEquals(30 + 14, campaign.calculatePartTransitTime(seller, seller),
              "months: 30 days plus 14d6, with no trip to a jump point");

        useDeliveryScale(CampaignOptions.TRANSIT_UNIT_WEEK);
        assertEquals(7 + 4, campaign.calculatePartTransitTime(seller, seller), "weeks: 7 days plus 4d6");

        useDeliveryScale(DELIVERY_SCALE_DAYS);
        assertEquals(1, campaign.calculatePartTransitTime(seller, seller), "days: 1d6");
    }

    @Test
    void oneJumpAddsMoreShippingDiceAndBothTripsToTheJumpPoints() {
        useDeliveryScale(CampaignOptions.TRANSIT_UNIT_MONTH);
        PlanetarySystem destination = system("One Jump", 525, 0, "M5V", OWNER, WORKABLE);

        assertEquals(30 + (14 * 2) + tripToJumpPoint(seller) + tripToJumpPoint(destination),
              campaign.calculatePartTransitTime(seller, destination));
    }

    @Test
    void eachJumpAfterTheFirstAddsAWeekForTheRecharge() {
        useDeliveryScale(CampaignOptions.TRANSIT_UNIT_MONTH);
        // 70 light years is three jumps
        PlanetarySystem destination = system("Three Jumps", 570, 0, "G2V", OWNER, WORKABLE);

        assertEquals((2 * RECHARGE_DAYS) + 30 + (14 * 4) + tripToJumpPoint(seller) + tripToJumpPoint(destination),
              campaign.calculatePartTransitTime(seller, destination));
    }

    /**
     * An order for a base is delivered to the base, so its delivery time is measured there, not from wherever the
     * force happens to be.
     */
    @Test
    void theDeliveryTimeIsMeasuredToWhereTheItemIsGoing() {
        useDeliveryScale(CampaignOptions.TRANSIT_UNIT_MONTH);
        PlanetarySystem base = system("Base", 525, 0, "G2V", OWNER, WORKABLE);
        PlanetarySystem force = campaign.getCurrentSystem();
        assertNotNull(force);
        assertTrue(seller.getDistanceTo(force) > 90, "the force is several jumps from the seller");

        assertEquals(30 + (14 * 2) + tripToJumpPoint(seller) + tripToJumpPoint(base),
              campaign.calculatePartTransitTime(seller, base));
    }

    // endregion Delivery time

    // region Where an order is delivered

    private static MissingPart orderFor(IPlace place) {
        MissingPart order = mock(MissingPart.class);
        when(order.getPlace()).thenReturn(place);
        return order;
    }

    @Test
    void anOrderForABaseIsSearchedForAroundTheBase() {
        PlanetarySystem baseSystem = system("Base", 525, 0, "G2V", OWNER, WORKABLE);
        IPlace base = mock(IPlace.class);
        when(base.getCurrentSystem()).thenReturn(baseSystem);

        assertSame(baseSystem, campaign.getPlanetaryAcquisitionOrigin(orderFor(base)));
    }

    @Test
    void anOrderForTheForceIsSearchedForAroundTheForce() {
        assertSame(campaign.getCurrentSystem(), campaign.getPlanetaryAcquisitionOrigin(orderFor(null)));
    }

    @Test
    void anOrderWhosePlaceHasNoSystemIsSearchedForAroundTheForce() {
        IPlace placeWithoutASystem = mock(IPlace.class);

        assertSame(campaign.getCurrentSystem(), campaign.getPlanetaryAcquisitionOrigin(orderFor(placeWithoutASystem)));
    }

    @Test
    void aUnitOrderIsSearchedForAroundTheForce() {
        IAcquisitionWork unitOrder = mock(IAcquisitionWork.class);

        assertSame(campaign.getCurrentSystem(), campaign.getPlanetaryAcquisitionOrigin(unitOrder));
    }

    // endregion Where an order is delivered
}
