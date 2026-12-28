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
package mekhq.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConCoords;
import mekhq.campaign.digitalGM.stratCon.StratConTestData;
import mekhq.campaign.digitalGM.stratCon.StratConTrackState;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityIntel;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityType;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class StratConPanelTest {
    private static final StratConCoords HEX = new StratConCoords(4, 2);
    private final StratConTrackState track = new StratConTrackState();
    private final StratConFacility port = StratConTestData.facility(ForceAlignment.Opposing, FacilityType.SpacePort);

    @BeforeAll
    static void loadStratConData() {
        StratConTestData.install();
    }

    private StratConPanel createPanel(JLabel info, boolean gm) {
        Campaign campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(new CampaignOptions());
        when(campaign.isGM()).thenReturn(gm);
        CampaignGUI gui = mock(CampaignGUI.class);
        when(gui.getCampaign()).thenReturn(campaign);
        track.setWidth(5);
        track.setHeight(3);
        track.setTerrainTile(HEX, "Plains");
        StratConPanel panel = new StratConPanel(gui, info);
        panel.setCurrentTrack(track);
        return panel;
    }

    @Test
    void aScoutedHexHidesAnUnknownFacilityUntilTheGmRevealsIt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JLabel info = new JLabel();
            StratConPanel panel = createPanel(info, true);
            track.getRevealedCoords().add(HEX);
            panel.focusOnHex(HEX);
            String emptyHex = info.getText();

            track.addFacility(HEX, port);
            panel.focusOnHex(HEX);
            assertEquals(emptyHex, info.getText());

            panel.toggleHiddenObjects();
            assertTrue(info.getText().contains(port.getFormattedDisplayableName()));
            panel.toggleHiddenObjects();
            assertEquals(emptyHex, info.getText());
            assertEquals(FacilityIntel.UNKNOWN, port.getIntel());
        });
    }

    @Test
    void aLocatedFacilityIsShownEvenBeforeItsHexIsScouted() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JLabel info = new JLabel();
            StratConPanel panel = createPanel(info, false);
            port.setIntel(FacilityIntel.LOCATED);
            track.addFacility(HEX, port);
            panel.focusOnHex(HEX);

            assertTrue(info.getText().contains(port.getFormattedDisplayableName()));
            assertFalse(track.getRevealedCoords().contains(HEX));
        });
    }
}
