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
package mekhq.campaign.mission.contract.utilities;

import static java.lang.Math.max;
import static java.lang.Math.min;
import static megamek.common.compute.Compute.d6;
import static megamek.common.compute.Compute.randomInt;
import static mekhq.campaign.mission.contract.contractData.ContractMoraleLevel.OVERWHELMING;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;

import java.time.LocalDate;

import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.digitalGM.stratCon.StratConCampaignState;
import mekhq.campaign.digitalGM.stratCon.StratConScenarioTempo;
import mekhq.campaign.events.missions.MissionChangedEvent;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.ContractMoraleLevel;
import mekhq.campaign.mission.contract.contractData.ContractObjectiveType;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogSimple;

public class ContractEmergencyExtension {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.ContractEmergencyExtension";

    public static boolean contractExtended(Campaign campaign, AbstractContract contract) {
        // A contract whose outcome is already decided (e.g. breached by salvage theft, or canceled when its employer
        // lost the planet) has ended for good, so the employer can't invoke the emergency clause to extend it.
        if (contract.getMandatedCompletionStatus() != null) {
            return false;
        }

        // A raid is a strike in and out, not a position the unit holds: there is nowhere for the employer to keep it.
        ContractObjectiveType objectiveType = contract.getObjectiveType();
        if (objectiveType.isRaidType()) {
            return false;
        }

        final String warName = ContractWar.getCurrentWar(contract, campaign.getLocalDate());
        if (warName == null) {
            return false;
        }

        final int extension;
        int roll = d6();

        if (roll == 1) {
            extension = max(1, contract.getLengthInMonths() / 2);
        } else if (roll == 2) {
            extension = 1;
        } else {
            return false;
        }

        LocalDate endingDate = contract.getEndingDate();
        if (endingDate == null) {
            return false;
        }

        // Recorded before the end date moves, since moving it also recomputes the length: nothing else would remember
        // where the agreed term ended. A second extension keeps the first one's start.
        if (contract.getEmergencyExtensionStartDate() == null) {
            contract.setEmergencyExtensionStartDate(endingDate.plusDays(1));
        }

        LocalDate newEndDate = endingDate.plusMonths(extension);
        contract.updateScheduleData(null, newEndDate);

        // The active-contract flag was last set at the start of the day, when this contract had already passed its
        // old end date. Without a refresh, the next day's nags (e.g. prisoners) would still treat the campaign as
        // having no active contract.
        campaign.setHasActiveContract();

        // StratCon's schedule was rolled to the old end date, so it is rolled again to cover the extension.
        StratConCampaignState campaignState = contract.getStratConCampaignState();
        if (campaignState != null) {
            StratConScenarioTempo.regenerateSchedules(campaign, contract, campaignState);
        }

        // We spike morale to create a jump in contract difficulty - essentially the reason why the employer is using
        // the emergency clause.
        int moraleOrdinal = contract.getMoraleLevel().ordinal();
        roll = randomInt(3) + 1; // 1d3
        moraleOrdinal = min(moraleOrdinal + roll, OVERWHELMING.ordinal());
        contract.changeMorale(ContractMoraleLevel.values()[moraleOrdinal]);
        // The enemy surge that prompts the clause ends any peace a garrison-type contract was enjoying. On
        // such a contract the surge counts as a raid, so if the enemy has not raided yet, it brings the Batchall the
        // first raid would have.
        contract.setPeaceful(false);
        boolean isFirstRaid = contract.getObjectiveType().isGarrisonType() && !contract.hasBeenRaided();
        if (isFirstRaid) {
            contract.setHasBeenRaided(true);
        }

        MekHQ.triggerEvent(new MissionChangedEvent(contract));

        triggerDialog(campaign, contract, extension, warName);

        if (isFirstRaid) {
            ContractBatchall.offerBatchall(campaign, contract);
        }

        return true;
    }

    /**
     * Shows the employer's liaison invoking the emergency clause. In character, the liaison names the enemy and the
     * planet it is pushing on, so the player knows why the unit cannot leave; out of character, the dialog names the
     * war that allows the clause, the new end date, and the enemy's raised morale.
     */
    private static void triggerDialog(Campaign campaign, AbstractContract contract, int extension,
          String warName) {
        LocalDate today = campaign.getLocalDate();
        String inCharacter = getFormattedTextAt(RESOURCE_BUNDLE,
              "ContractEmergencyExtension.ic",
              campaign.getCommanderAddress(),
              extension,
              contract.getEnemyDisplayName(),
              EmployerLostPlanet.getPlanetName(contract, today));

        String outOfCharacter = getFormattedTextAt(RESOURCE_BUNDLE,
              "ContractEmergencyExtension.ooc",
              warName,
              MekHQ.getMHQOptions().getDisplayFormattedDate(contract.getEndingDate()),
              contract.getMoraleLevel().toString());

        new ImmersiveDialogSimple(campaign,
              contract.getEmployerLiaison(),
              null,
              inCharacter,
              null,
              outOfCharacter,
              null,
              false);
    }
}
