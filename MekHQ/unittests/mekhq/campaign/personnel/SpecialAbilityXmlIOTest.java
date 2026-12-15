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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import megamek.Version;
import mekhq.utilities.MHQXMLUtility;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Node;

/**
 * Tests how campaign presets read special abilities through
 * {@link SpecialAbility#generateSeparateInstanceFromXML(Node, Map, PersonnelOptions, Version)}.
 */
class SpecialAbilityXmlIOTest {
    private static Map<String, SpecialAbility> readPresetAbility(String lookupName) throws Exception {
        String xml = "<ability><lookupName>" + lookupName + "</lookupName><xpCost>100</xpCost></ability>";
        Node node = MHQXMLUtility.newSafeDocumentBuilder()
                          .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))
                          .getDocumentElement();
        Map<String, SpecialAbility> abilities = new HashMap<>();
        SpecialAbility.generateSeparateInstanceFromXML(node, abilities, new PersonnelOptions(), new Version());
        return abilities;
    }

    @Test
    void presetKeepsAnAbilityThatStillExists() throws Exception {
        assertTrue(readPresetAbility(PersonnelOptions.UNOFFICIAL_HOUDINI).containsKey(
              PersonnelOptions.UNOFFICIAL_HOUDINI));
    }

    @Test
    void presetSkipsAnAbilityThatNoLongerExists() throws Exception {
        assertFalse(readPresetAbility("unofficial_transport_negotiator").containsKey(
              "unofficial_transport_negotiator"));
    }
}
