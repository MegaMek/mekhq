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
package mekhq.campaign.personnel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import javax.xml.parsers.DocumentBuilderFactory;

import megamek.Version;
import mekhq.campaign.Campaign;
import mekhq.campaign.universe.Faction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

/**
 * Tests the refund of the removed Transport Negotiator SPA when a campaign that still has it is loaded.
 */
class PersonLegacyTransportNegotiatorTest {
    private static final LocalDate TODAY = LocalDate.of(3025, 1, 1);
    private static final Version VERSION = new Version("0.51.1");

    private Campaign campaign;

    @BeforeEach
    void setUp() {
        campaign = mockCampaign();
        Faction faction = mock(Faction.class);
        when(faction.getShortName()).thenReturn("MERC");
        when(campaign.getPlayerForce().getFaction()).thenReturn(faction);
        when(campaign.getLocalDate()).thenReturn(TODAY);
        when(campaign.getVersion()).thenReturn(VERSION);
    }

    private Person load(String advantages) throws Exception {
        String xml = "<person><givenName>Legacy</givenName><xp>40</xp><advantages>" + advantages
                           + "</advantages></person>";
        Document document = DocumentBuilderFactory.newInstance()
                                  .newDocumentBuilder()
                                  .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        return Person.generateInstanceFromXML(document.getDocumentElement(), campaign, VERSION);
    }

    @Test
    void theSpaIsRefundedAndNotedInThePersonalLogOnce() throws Exception {
        Person person = load("unofficial_transport_negotiator");

        assertEquals(40 + Person.LEGACY_TRANSPORT_NEGOTIATOR_XP_COST, person.getXP());

        person.logLegacyTransportNegotiatorRefund(campaign);
        person.logLegacyTransportNegotiatorRefund(campaign);

        assertEquals(1, person.getPersonalLog().size());
        assertEquals(TODAY, person.getPersonalLog().get(0).getDate());
        assertTrue(person.getPersonalLog().get(0).getDesc()
                         .contains(String.valueOf(Person.LEGACY_TRANSPORT_NEGOTIATOR_XP_COST)));
    }

    @Test
    void otherSpasAreNotRefunded() throws Exception {
        Person person = load("unofficial_houdini");

        person.logLegacyTransportNegotiatorRefund(campaign);

        assertEquals(40, person.getXP());
        assertTrue(person.getPersonalLog().isEmpty());
    }
}
