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
package mekhq.gui.view;

import static mekhq.utilities.MHQInternationalization.getTextAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Component;
import java.awt.Dimension;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import megamek.common.options.GameOptions;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.mission.scenarios.AtBDynamicScenario;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AtBScenarioViewPanelTest {
    @ParameterizedTest
    @ValueSource(ints = { 0, 5 })
    void narrowGridKeepsCaptionsAndRerollControlsAtTheirCurrentSize(int rerolls) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel stats = createStatsPanel(rerolls);
            String caption = getTextAt("mekhq.resources.ScenarioViewPanel", "lblBlowingSand.text");
            JLabel sand = null;
            JButton button = null;
            boolean hasRerollChoices = false;
            for (Component component : stats.getComponents()) {
                if (component instanceof JLabel label && caption.equals(label.getText())) {
                    sand = label;
                } else if (component instanceof JButton rerollButton) {
                    button = rerollButton;
                } else if (component instanceof JCheckBox && component.isVisible()) {
                    hasRerollChoices = true;
                }
            }
            assertNotNull(sand);
            assertNotNull(button);
            assertEquals(rerolls > 0, hasRerollChoices);

            // Simulate a change of display metrics after the panel has been constructed.
            sand.setFont(sand.getFont().deriveFont(sand.getFont().getSize2D() * 1.5f));
            button.setFont(button.getFont().deriveFont(button.getFont().getSize2D() * 1.5f));
            Dimension preferred = stats.getPreferredSize();
            int width = (preferred.width + stats.getMinimumSize().width) / 2;
            assertTrue(width < preferred.width);
            stats.setSize(width, preferred.height);
            stats.doLayout();

            assertEquals(sand.getPreferredSize(), sand.getSize());
            assertEquals(button.getPreferredSize(), button.getSize());
        });
    }

    private static JPanel createStatsPanel(int rerolls) {
        CampaignOptions options = new CampaignOptions();
        options.set(CampaignOption.USE_WEATHER_CONDITIONS, true);
        Campaign campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(campaign.getGameOptions()).thenReturn(new GameOptions());

        AtBDynamicScenario scenario = new AtBDynamicScenario();
        scenario.setRerolls(rerolls);
        scenario.setMap("<html>" + "Wooded lake ".repeat(12) + "</html>");
        AtBScenarioViewPanel view = new AtBScenarioViewPanel(scenario, campaign, null);
        for (Component section : view.getComponents()) {
            if (section instanceof JPanel panel) {
                for (Component child : panel.getComponents()) {
                    if (child instanceof JPanel stats && "pnlStats".equals(stats.getName())) {
                        return stats;
                    }
                }
            }
        }
        throw new AssertionError("Scenario stats panel not found");
    }
}
