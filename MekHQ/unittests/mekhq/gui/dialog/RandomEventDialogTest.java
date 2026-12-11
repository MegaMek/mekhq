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
package mekhq.gui.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import megamek.common.compute.Compute;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.skills.enums.SkillAttribute;
import mekhq.campaign.randomEvents.randomEventsSystem.RandomEventData;
import mekhq.campaign.randomEvents.randomEventsSystem.RandomEventResponseEntry;
import mekhq.campaign.randomEvents.randomEventsSystem.RandomEventResponseQuality;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogSimple;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

class RandomEventDialogTest {
    /**
     * A campaign with nobody to speak for a prisoner event (no Security formation and no administrator) used to crash
     * Advance Day. Responses that would call for a skill or attribute check fall back to a plain 2d6 roll instead.
     */
    @ParameterizedTest
    @CsvSource({ "7, true", "6, false" })
    void checkedResponseWithoutParticipantUsesFallbackRoll(int roll, boolean expectedSuccess) {
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        when(campaignOptions.get(CampaignOption.USE_AGE_EFFECTS)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_RANDOM_PERSONALITIES)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_EDGE)).thenReturn(false);
        Campaign campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        when(campaign.getPlayerForce()).thenReturn(mock(PlayerForce.class));
        when(campaign.getLocalDate()).thenReturn(LocalDate.of(3131, 1, 5));

        RandomEventResponseEntry checkedResponse = new RandomEventResponseEntry(
              RandomEventResponseQuality.RESPONSE_NEUTRAL, null, SkillType.S_LEADER, SkillAttribute.WILLPOWER, null,
              null);
        RandomEventData event = new RandomEventData("TEST_EVENT", List.of(checkedResponse));

        try (MockedStatic<Compute> compute = mockStatic(Compute.class);
              MockedConstruction<ImmersiveDialogSimple> ignored = mockConstruction(ImmersiveDialogSimple.class)) {
            // The mocked dialog reports choice 0; a neutral response has a target number of 7
            compute.when(() -> Compute.d6(2)).thenReturn(roll);

            RandomEventDialog dialog = new RandomEventDialog(campaign, null, null, event);

            assertEquals(expectedSuccess, dialog.wasSuccessful());
        }
    }
}
