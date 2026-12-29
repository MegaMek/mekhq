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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import mekhq.campaign.digitalGM.stratCon.StratConCampaignState;
import mekhq.campaign.digitalGM.stratCon.StratConCoords;
import mekhq.campaign.digitalGM.stratCon.StratConTrackState;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterest;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestDefinition;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestDefinitions;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestPlacer;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestRules;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.ContractObjectiveType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StratConTabTest {
    private static final String TYPE_ID = "TestNavPoint";
    private final AbstractContract contract = mock(AbstractContract.class);
    private final StratConCampaignState state = new StratConCampaignState(contract);
    private final StratConTrackState track = new StratConTrackState();

    @BeforeEach
    void setUp() {
        StratConPointOfInterestDefinition definition = new StratConPointOfInterestDefinition();
        definition.setTypeId(TYPE_ID);
        definition.setDisplayableName("Sabotage Target");
        definition.setHiddenUntilScouted(true);
        StratConPointOfInterestDefinitions.registerDefinition(definition);
        track.setWidth(6);
        track.setHeight(6);
        state.addTrack(track);
        state.setContractsUseSpecialMechanics(true);
        when(contract.getStratConCampaignState()).thenReturn(state);
        when(contract.getObjectiveType()).thenReturn(ContractObjectiveType.SABOTAGE);
    }

    @AfterEach
    void tearDown() {
        StratConPointOfInterestDefinitions.unregisterDefinition(TYPE_ID);
    }

    private StratConPointOfInterest placeTarget(int x) {
        StratConPointOfInterest target = new StratConPointOfInterest(TYPE_ID, new StratConCoords(x, 3));
        assertTrue(track.addPointOfInterest(target));
        StratConPointOfInterestPlacer.addStrategicObjective(track, target);
        return target;
    }

    @Test
    void removedTargetsKeepTheirIndividualOutcomes() throws Exception {
        StratConPointOfInterest completed = placeTarget(1);
        StratConPointOfInterestRules.resolvePointOfInterest(track, completed);
        track.removePointOfInterest(completed.getId());
        track.removePointOfInterest(placeTarget(2).getId());
        StratConPointOfInterestRules.losePointOfInterest(track, placeTarget(3));

        SwingUtilities.invokeAndWait(() -> {
            JLabel label = new JLabel();
            StratConTab.updateObjectiveLabel(label, contract, track, false);
            String text = label.getText();
            assertTrue(text.contains("1/3 completed"));
            assertTrue(text.contains("&#10003; Sabotage Target \u2014 Completed"));
            assertEquals(2, text.split("x Sabotage Target \u2014 Failed", -1).length - 1);
            assertFalse(text.contains("Expired"));
        });
    }

    @Test
    void unavailableTypesKeepTheOutcomeWithoutShowingInternalIds() throws Exception {
        StratConPointOfInterestRules.losePointOfInterest(track, placeTarget(1));
        StratConPointOfInterest completed = placeTarget(2);
        StratConPointOfInterestRules.resolvePointOfInterest(track, completed);
        track.removePointOfInterest(completed.getId());
        track.getStrategicObjectives().getFirst().setPointOfInterestTypeId(null);
        track.getStrategicObjectives().getLast().setPointOfInterestTypeId("RetiredType");

        SwingUtilities.invokeAndWait(() -> {
            JLabel label = new JLabel();
            StratConTab.updateObjectiveLabel(label, contract, track, false);
            assertTrue(label.getText().contains("Nav Point \u2014 Failed"));
            assertTrue(label.getText().contains("Nav Point \u2014 Completed"));
            assertFalse(label.getText().contains("RetiredType"));
        });
    }

    @Test
    void scoutingAdviceFollowsTheContractWithoutRevealingHiddenTargets() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JLabel label = new JLabel();
            StratConTab.updateObjectiveLabel(label, contract, track, true);
            String hint = label.getToolTipText();
            assertTrue(hint.contains("Sabotage Targets"));
            assertTrue(hint.contains("1\u20136"));

            StratConPointOfInterest target = placeTarget(2);
            StratConTab.updateObjectiveLabel(label, contract, track, false);
            assertEquals(hint, label.getToolTipText());
            assertTrue(label.getText().contains("Locate and investigate a Nav Point"));
            assertFalse(label.getText().contains("Sabotage Target"));
            assertFalse(label.getText().contains("0203"));

            track.getRevealedCoords().add(target.getCoords());
            StratConTab.updateObjectiveLabel(label, contract, track, false);
            assertTrue(label.getText().contains("Investigate Sabotage Target at 0203"));

            state.setContractsUseSpecialMechanics(false);
            StratConTab.updateObjectiveLabel(label, contract, track, false);
            assertNull(label.getToolTipText());
            state.setContractsUseSpecialMechanics(true);
            when(contract.getObjectiveType()).thenReturn(ContractObjectiveType.CADRE_DUTY);
            StratConTab.updateObjectiveLabel(label, contract, track, false);
            assertNull(label.getToolTipText());
        });
    }
}
