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
package mekhq.campaign.location;

import static mekhq.campaign.enums.DailyReportType.TECHNICAL;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * A tech only looks after units at their own place. Sending a unit without its tech, or a tech without their unit,
 * ends the tech's care of it, while a tech and unit heading for the same place stay together.
 */
class LocationDispatchTechTest {
    private static final String CAMPAIGN_BUNDLE = "mekhq.resources.Campaign";

    private Campaign campaign;
    private PlayerBase base;
    private Unit locust;
    private Person tech;

    @BeforeEach
    void setUp() {
        PartsScenario scenario = PartsScenario.create();
        campaign = scenario.getCampaign();
        // The base shares the main force's system, so a dispatch there is an overland trip
        base = new PlayerBase(new FixedLocation(campaign.getCurrentSystem()));
        campaign.getCampaignLocationManager().addPlayerBase(base);

        locust = scenario.withUnit(UnitFixture.LOCUST_LCT_1V);
        tech = scenario.withTech(SkillType.EXP_REGULAR);
        locust.setTech(tech);
    }

    private void assertNoLongerLinked() {
        assertNull(locust.getTech(), "the unit has no tech");
        assertTrue(tech.getTechUnits().isEmpty(), "the tech looks after nothing");
    }

    private void assertStillLinked() {
        assertSame(tech, locust.getTech(), "the unit keeps its tech");
        assertTrue(tech.getTechUnits().contains(locust), "the tech still looks after the unit");
    }

    @Test
    void aUnitSentWithoutItsTechLosesItWithAReport() {
        LocationDispatch.dispatchTravelers(List.of(locust), base, campaign);

        assertNoLongerLinked();
        String report = getFormattedTextAt(CAMPAIGN_BUNDLE, "LocationDispatch.techReleased.report",
              tech.getHyperlinkedFullTitle(), locust.getHyperlinkedName());
        assertTrue(campaign.getDailyReportLog().getLines(TECHNICAL).contains(report));
    }

    @Test
    void aTechSentWithoutTheirUnitStopsLookingAfterIt() {
        LocationDispatch.dispatchTravelers(List.of(tech), base, campaign);

        assertNoLongerLinked();
    }

    @Test
    void aTechSentWithTheirUnitKeepsIt() {
        LocationDispatch.dispatchTravelers(List.of(locust, tech), base, campaign);

        assertStillLinked();
    }

    @Test
    void aTechQueuedToFollowTheirUnitKeepsIt() {
        campaign.getCampaignLocationManager().queueTravel(List.of(tech), base);

        LocationDispatch.dispatchTravelers(List.of(locust), base, campaign);

        assertStillLinked();
    }

    @Test
    void aTechSentAwayFromAUnitTheyAreMothballingStopsTheJob() {
        locust.removeTech();
        locust.startMothballing(tech);
        assertTrue(locust.isMothballing(), "the unit is being mothballed");
        assertSame(tech, locust.getTech(), "the tech works on the mothballing");

        LocationDispatch.dispatchTravelers(List.of(tech), base, campaign);

        assertNull(locust.getTech(), "the unit has no tech");
    }

    @Test
    void aTechQueuedWithAUnitThatStaysBehindStopsLookingAfterIt() {
        campaign.getCampaignLocationManager().queueTravel(List.of(locust, tech), base);
        // Deployed after the travel was queued, so the unit stays behind
        locust.setScenarioId(1);

        campaign.getCampaignLocationManager().dispatchPendingTravel(campaign);

        assertNoLongerLinked();
    }

    @Test
    void aUnitSentToTheBaseWhereItsTechIsKeepsThem() {
        tech.setParent(base.getBasePersonnel());

        LocationDispatch.dispatchTravelers(List.of(locust), base, campaign);

        assertStillLinked();
    }
}
