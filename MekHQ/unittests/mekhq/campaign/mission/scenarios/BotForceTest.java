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
package mekhq.campaign.mission.scenarios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static testUtilities.MHQTestUtilities.getEntityForUnitTesting;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.io.ByteArrayInputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

import megamek.common.board.Board;
import megamek.common.equipment.EquipmentType;
import megamek.common.options.GameOptions;
import megamek.common.units.Entity;
import megamek.utilities.xml.MMXMLUtility;
import mekhq.MHQConstants;
import mekhq.campaign.Campaign;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

class BotForceTest {
    private static final String LOCUST = "Locust LCT-1V";

    @BeforeAll
    static void initializeEquipment() {
        EquipmentType.initializeTypes();
    }

    @Test
    void unitsWithTheSameNameAreStillNumberedAfterLoading() throws Exception {
        Campaign campaign = mockCampaign();
        when(campaign.getGameOptions()).thenReturn(new GameOptions());
        BotForce saved = new BotForce("OpFor",
              2,
              Board.START_N,
              List.of(getEntityForUnitTesting(LOCUST, false),
                    getEntityForUnitTesting(LOCUST, false),
                    getEntityForUnitTesting(LOCUST, false)));
        StringWriter xml = new StringWriter();
        saved.writeToXML(new PrintWriter(xml, true), 0);
        Document document = MMXMLUtility.newSafeDocumentBuilder()
                                  .parse(new ByteArrayInputStream(xml.toString().getBytes(StandardCharsets.UTF_8)));

        BotForce loaded = new BotForce();
        loaded.setFieldsFromXmlNode(document.getDocumentElement(), MHQConstants.VERSION, campaign);

        assertEquals(List.of(LOCUST, LOCUST + " #2", LOCUST + " #3"), names(loaded));
        loaded.removeEntity(0);
        assertEquals(List.of(LOCUST, LOCUST + " #2"), names(loaded));
    }

    private static List<String> names(BotForce force) {
        return force.getFixedEntityList().stream().map(Entity::getShortName).toList();
    }
}
