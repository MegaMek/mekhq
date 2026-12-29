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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Hashtable;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConCoords;
import mekhq.campaign.digitalGM.stratCon.StratConTestData;
import mekhq.campaign.digitalGM.stratCon.StratConTrackState;
import mekhq.campaign.digitalGM.stratCon.facility.FacilityOperation;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityIntel;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityType;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacilityOrder;
import mekhq.campaign.force.CombatTeam;
import mekhq.campaign.force.Formation;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import mekhq.campaign.mission.utilities.CombatRole;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class StratConPanelTest {
    private static final StratConCoords HEX = new StratConCoords(4, 2);
    private static final LocalDate DATE = LocalDate.of(3037, 1, 2);
    private final Campaign campaign = mock(Campaign.class);
    private final PlayerForce playerForce = mock(PlayerForce.class);
    private final StratConTrackState track = new StratConTrackState();
    private final StratConFacility port = StratConTestData.facility(ForceAlignment.Opposing, FacilityType.SpacePort);

    @BeforeAll
    static void loadStratConData() {
        StratConTestData.install();
    }

    private StratConPanel createPanel(JLabel info, boolean gm) {
        when(campaign.getPlayerForce()).thenReturn(playerForce);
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

    private void assign(int id, String name, boolean remainDeployed) {
        Formation formation = mock(Formation.class);
        when(formation.getName()).thenReturn(name);
        when(playerForce.getFormation(id)).thenReturn(formation);
        track.assignForce(id, HEX, DATE, remainDeployed);
    }

    @Test
    void separatesReconAndEachFormationWithItsOwnDeploymentStatus() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JLabel info = new JLabel();
            StratConPanel panel = createPanel(info, false);
            track.getRevealedCoords().add(HEX);
            assign(1, "Alfa", true);
            assign(2, "Bravo", false);
            track.setReturnDate(1, DATE.plusDays(5));
            panel.focusOnHex(HEX);

            String text = info.getText();
            assertTrue(text.contains("Recon Complete</span><br/>"));
            assertTrue(text.contains("<br/><b>Alfa</b> assigned<br/>Until recalled"));
            assertTrue(text.contains("<br/><b>Bravo</b> assigned<br/>Returns On: " + DATE));
            assertFalse(text.contains(DATE.plusDays(5).toString()));
            assertEquals(DATE.plusDays(5), track.getAssignedForceReturnDates().get(1));
        });
    }

    @Test
    void patrolDateChangesMeaningOnlyWhenRemainingDeployedUnderAdvancedScouting() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JLabel info = new JLabel();
            StratConPanel panel = createPanel(info, false);
            assign(1, "Patrol", false);
            CombatTeam patrol = new CombatTeam();
            patrol.setRole(CombatRole.PATROL);
            Hashtable<Integer, CombatTeam> teams = new Hashtable<>();
            teams.put(1, patrol);
            when(playerForce.getCombatTeamsMap()).thenReturn(teams);
            campaign.getCampaignOptions().set(CampaignOption.USE_ADVANCED_SCOUTING, true);
            panel.focusOnHex(HEX);
            assertTrue(info.getText().contains("Returns On: " + DATE));

            JCheckBoxMenuItem remainDeployed = new JCheckBoxMenuItem();
            remainDeployed.setActionCommand("StickyForce");
            remainDeployed.putClientProperty("StickyForceID", 1);
            remainDeployed.addActionListener(panel);
            remainDeployed.doClick(0);
            assertTrue(info.getText().contains("Next scouting check: " + DATE));
            assertFalse(info.getText().contains("Returns On"));
            verify(playerForce, never()).getCombatTeamsAsMap(campaign);

            StratConFacilityOrder order = new StratConFacilityOrder(FacilityOperation.RECON, 1, HEX, DATE, null);
            order.setWasAlreadySticky(true);
            track.addFacilityOrder(order);
            panel.focusOnHex(HEX);
            assertTrue(info.getText().contains("Cannot recall until the facility order is completed or canceled."));
            assertFalse(info.getText().contains(DATE.toString()));

            track.removeFacilityOrder(order);
            campaign.getCampaignOptions().set(CampaignOption.USE_ADVANCED_SCOUTING, false);
            panel.focusOnHex(HEX);
            assertTrue(info.getText().contains("Until recalled"));
            assertFalse(info.getText().contains(DATE.toString()));
            remainDeployed.doClick(0);
            assertTrue(info.getText().contains("Returns On: " + DATE));
        });
    }

    @Test
    void missingReturnDateIsUnknown() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JLabel info = new JLabel();
            StratConPanel panel = createPanel(info, false);
            assign(1, "Bravo", false);
            track.getAssignedForceReturnDates().remove(1);
            panel.focusOnHex(HEX);
            assertTrue(info.getText().contains("Returns On: Unknown"));
        });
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
