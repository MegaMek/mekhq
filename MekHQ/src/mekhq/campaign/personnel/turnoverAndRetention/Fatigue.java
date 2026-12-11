/*
 * Copyright (C) 2024-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.personnel.turnoverAndRetention;

import static mekhq.campaign.digitalGM.stratCon.StratConRulesManager.isForceDeployedToStratCon;
import static mekhq.campaign.enums.DailyReportType.PERSONNEL;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.util.List;
import java.util.UUID;
import java.util.Vector;

import megamek.common.enums.SkillLevel;
import megamek.common.equipment.MiscMounted;
import megamek.common.equipment.MiscType;
import megamek.common.units.Entity;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConRulesManager;
import mekhq.campaign.digitalGM.stratCon.StratConTrackState;
import mekhq.campaign.force.CombatTeam;
import mekhq.campaign.force.Formation;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.unit.Unit;
import mekhq.utilities.ReportingUtilities;

/**
 * The {@code Fatigue} class provides utility methods for managing and processing fatigue-related mechanics in the
 * campaign. This includes calculating effective fatigue, processing daily and weekly fatigue recovery, handling field
 * kitchen requirements, and generating related reports.
 *
 * <p>Fatigue is a system that affects personnel as part of campaign management. This class
 * ensures consistent handling of fatigue calculations, recovery, and statuses based on campaign settings and personnel
 * conditions.</p>
 */
public class Fatigue {
    final private static String RESOURCE_BUNDLE = "mekhq.resources.Fatigue";

    static final private int FATIGUE_RECOVERY_RATE = 1;

    /**
     * Calculates the total field kitchen capacity for a given list of units.
     *
     * <p>Deployed, damaged, uncrewed, or partially crewed units are excluded from the calculation.
     * Each remaining unit contributes to the overall capacity based on the presence of the
     * {@link MiscType#F_FIELD_KITCHEN} flag in its equipment.</p>
     *
     * @param units                the list of units to evaluate for field kitchen capacity.
     * @param fieldKitchenCapacity the capacity provided by each field kitchen.
     *
     * @return the total field kitchen capacity available from all eligible units.
     */
    public static int checkFieldKitchenCapacity(List<Unit> units, int fieldKitchenCapacity) {
        int fieldKitchenCount = 0;

        for (Unit unit : units) {
            if (unit.isDeployed()
                      || unit.isDamaged()
                      || !unit.isFullyCrewed()) {
                continue;
            }

            for (MiscMounted item : unit.getEntity().getMisc()) {
                if (item.getType().hasFlag(MiscType.F_FIELD_KITCHEN)) {
                    fieldKitchenCount++;
                }
            }
        }

        return fieldKitchenCount * fieldKitchenCapacity;
    }

    /**
     * Calculates the number of personnel who require field kitchen support.
     *
     * <p>Personnel assigned to units with sufficient onboard field kitchen facilities
     * (e.g., small or large craft units) are excluded. Non-combatant personnel may also be excluded based on the
     * {@code isUseFieldKitchenIgnoreNonCombatants} parameter. The field kitchens travel with the main force, so
     * personnel away from it, such as at a base, are excluded too.</p>
     *
     * @param activePersonnel                      the list of active personnel to evaluate.
     * @param isUseFieldKitchenIgnoreNonCombatants flag to exclude non-combatants from the total.
     *
     * @return the total number of personnel requiring field kitchen support.
     */
    public static int checkFieldKitchenUsage(List<Person> activePersonnel,
          boolean isUseFieldKitchenIgnoreNonCombatants, Campaign campaign) {
        int fieldKitchenUsage = 0;

        for (PersonnelRole personnelRole : campaign.getPlayerForce().getHumanResources().getTempCrewRoleKeys()) {
            if (!personnelRole.isCombat() && isUseFieldKitchenIgnoreNonCombatants) {
                continue;
            }
            fieldKitchenUsage += campaign.getPlayerForce().getHumanResources().getTempCrewPool(personnelRole);
        }

        for (Person person : activePersonnel) {
            if (!person.isCombat() && isUseFieldKitchenIgnoreNonCombatants) {
                continue;
            }

            // The field kitchens travel with the main force, so they only feed the people with it
            if (!LocationUtils.isWithMainForce(person, campaign)) {
                continue;
            }

            Unit unit = person.getUnit();

            if (unit == null) {
                fieldKitchenUsage++;
                continue;
            }

            Entity entity = unit.getEntity();

            if (entity == null) {
                fieldKitchenUsage++;
                continue;
            }

            // These units include sufficient field kitchen capacity for their crews, so their
            // personnel are skipped.
            if (entity.isLargeCraft() || entity.isSmallCraft()) {
                continue;
            }

            fieldKitchenUsage++;
        }

        return fieldKitchenUsage;
    }

    /**
     * Checks if the available field kitchen capacity is sufficient to meet the requirements.
     *
     * @param fieldKitchenCapacity the total available field kitchen capacity.
     * @param fieldKitchenUsage    the total field kitchen usage based on personnel requirements.
     *
     * @return {@code true} if the available capacity is sufficient; {@code false} otherwise.
     */
    public static boolean areFieldKitchensWithinCapacity(int fieldKitchenCapacity, int fieldKitchenUsage) {
        return fieldKitchenCapacity >= fieldKitchenUsage;
    }

    /**
     * Processes fatigue-related actions for a given person in the campaign.
     *
     * <p>This method calculates the effective fatigue of the person, determines their fatigue
     * state (e.g., tired, fatigued, exhausted, critical), generates reports based on their fatigue level, and updates
     * their recovery status. If the fatigue exceeds the campaign's leave threshold, the person's status is updated to
     * {@link PersonnelStatus#ON_LEAVE}.</p>
     *
     * <p>Prisoners still accumulate and recover fatigue, but no fatigue reports are generated for them.</p>
     *
     * <p>This should be called whenever a person gains Fatigue.</p>
     *
     * @param campaign the campaign context in which the person operates.
     * @param person   the person whose fatigue actions are being processed.
     */
    public static void processFatigueActions(Campaign campaign, Person person) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        if (!campaignOptions.get(CampaignOption.USE_FATIGUE)) {
            return;
        }

        int effectiveFatigue = getEffectiveFatigue(person, campaign);
        boolean shouldReportFatigue = shouldReportFatigue(person);

        if ((effectiveFatigue >= 5) && (effectiveFatigue < 9)) {
            if (shouldReportFatigue) {
                campaign.addReport(PERSONNEL, getFormattedTextAt(RESOURCE_BUNDLE, "fatigueTired.text",
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getWarningColor()),
                      CLOSING_SPAN_TAG));
            }

            person.setIsRecoveringFromFatigue(true);
        } else if ((effectiveFatigue >= 9) && (effectiveFatigue < 12)) {
            if (shouldReportFatigue) {
                campaign.addReport(PERSONNEL, getFormattedTextAt(RESOURCE_BUNDLE, "fatigueFatigued.text",
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getWarningColor()),
                      CLOSING_SPAN_TAG));
            }

            person.setIsRecoveringFromFatigue(true);
        } else if ((effectiveFatigue >= 12) && (effectiveFatigue < 17)) {
            if (shouldReportFatigue) {
                campaign.addReport(PERSONNEL, getFormattedTextAt(RESOURCE_BUNDLE, "fatigueExhausted.text",
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                      CLOSING_SPAN_TAG));
            }

            person.setIsRecoveringFromFatigue(true);
        } else if (effectiveFatigue >= 17) {
            if (shouldReportFatigue) {
                campaign.addReport(PERSONNEL, getFormattedTextAt(RESOURCE_BUNDLE, "fatigueCritical.text",
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                      CLOSING_SPAN_TAG));
            }

            person.setIsRecoveringFromFatigue(true);
        }

        processFatigueLeave(campaign, person, effectiveFatigue);
    }

    /**
     * Determines whether fatigue state changes for a person should appear in the daily report. Prisoners are excluded,
     * as their fatigue has no bearing on the campaign's active duty roster; free personnel and bondsmen are reported.
     *
     * @param person the person whose fatigue may be reported.
     *
     * @return {@code true} if the person's fatigue should be reported; {@code false} otherwise.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static boolean shouldReportFatigue(Person person) {
        return person.getPrisonerStatus().isFreeOrBondsman();
    }

    /**
     * Sends a person on leave if their effective fatigue has reached the campaign's leave threshold, and they are an
     * active, free member of the campaign who isn't busy or injured. Does nothing if the threshold is 0.
     *
     * <p>The person is marked as being on fatigue leave, so that this leave (and only this leave) ends once their
     * fatigue has recovered. They are also marked as recovering from fatigue, as a threshold below the "Tired" state
     * would otherwise send them on leave without it.</p>
     *
     * @param campaign         the campaign context in which the person operates.
     * @param person           the person to check.
     * @param effectiveFatigue the person's effective fatigue.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void processFatigueLeave(Campaign campaign, Person person, int effectiveFatigue) {
        int fatigueThreshold = campaign.getCampaignOptions().get(CampaignOption.FATIGUE_LEAVE_THRESHOLD);
        boolean hasThreshold = fatigueThreshold != 0;

        boolean isFatigued = effectiveFatigue >= fatigueThreshold;
        boolean isActive = person.getStatus().isActive() && person.getPrisonerStatus().isFreeOrBondsman();
        boolean isFree = !person.isBusy();

        int hits = person.getNonPermanentInjurySeverity();
        boolean isInjured = hits > 0;

        if (hasThreshold &&
                  isFatigued &&
                  isFree &&
                  !isInjured &&
                  isActive) {
            person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ON_LEAVE);
            person.setIsOnFatigueLeave(true);
            person.setIsRecoveringFromFatigue(true);
        }
    }

    /**
     * Calculates the modifier that a person's fatigue applies to their turnover target number.
     *
     * <p>Effective fatigue of 0-8 gives no modifier, 9-12 gives +1, 13-16 gives +2, and 17 or more gives +3.</p>
     *
     * @param effectiveFatigue the person's effective fatigue, see {@link #getEffectiveFatigue(Person, Campaign)}.
     *
     * @return the turnover target number modifier, between 0 and 3.
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int getTurnoverModifier(int effectiveFatigue) {
        return Math.clamp(((effectiveFatigue - 1) / 4) - 1, 0, 3);
    }

    /**
     * Processes all combat teams in the campaign to evaluate deployment fatigue responses.
     *
     * <p>For each combat team, this method checks whether the fatigue and deployment rules are enabled in the
     * campaign options. If enabled, it iterates through each unit and crew member of the team's force, calculating
     * effective fatigue. If a unit's crew contains at least one individual with effective fatigue above the
     * undeployment threshold, that unit is counted as fatigued.</p>
     *
     * <p>If at least half of the units in a force are fatigued above the threshold, a formatted warning message is
     * created to indicate that the force has reached critical fatigue levels.</p>
     *
     * @param campaign the campaign containing the combat teams, options, and units to be checked
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static void processDeploymentFatigueResponses(Campaign campaign) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        if (!campaignOptions.isUseStratCon() || !campaignOptions.get(CampaignOption.USE_FATIGUE)) {
            return;
        }

        int leaveThreshold = campaignOptions.get(CampaignOption.FATIGUE_UNDEPLOYMENT_THRESHOLD);
        if (leaveThreshold == 0) { // Is disabled
            return;
        }

        List<AbstractContract> activeContracts = campaign.getActiveContracts();

        for (CombatTeam combatTeam : campaign.getPlayerForce().getCombatTeamsAsList(campaign)) {
            Formation formation = combatTeam.getFormation(campaign);
            if (formation == null || formation.isDeployed()) {
                // 'isDeployed' will only return true if the force is deployed to a scenario. In which cases we don't
                // want to yank the unit back until the next Monday checkpoint.
                continue;
            }

            if (!isForceDeployedToStratCon(activeContracts, formation.getId())) {
                continue;
            }

            Vector<UUID> unitsInForce = formation.getAllUnits(false);
            int fatiguedUnits = 0;
            for (UUID unitId : unitsInForce) {
                Unit unit = campaign.getUnit(unitId);
                if (unit == null || !StratConRulesManager.isUnitDeployedToStratCon(unit)) {
                    continue;
                }

                for (Person person : unit.getCrew()) {
                    if (getEffectiveFatigue(person, campaign) >= leaveThreshold) {
                        fatiguedUnits++;
                        break;
                    }
                }
            }

            if (fatiguedUnits >= (unitsInForce.size() + 1) / 2) {
                for (AbstractContract contract : campaign.getActiveContracts()) {
                    if (contract.getStratConCampaignState() != null) {
                        for (StratConTrackState track : contract.getStratConCampaignState().getTracks()) {
                            track.unassignFormation(formation.getId());
                        }
                    }
                }

                String fatigueMessage = getFormattedTextAt(RESOURCE_BUNDLE, "fatigueUndeployed.text",
                      spanOpeningWithCustomColor(getNegativeColor()), CLOSING_SPAN_TAG, formation.getName());
                campaign.addReport(PERSONNEL, fatigueMessage);
            }
        }
    }

    /**
     * Calculates the effective fatigue level based on various modifiers.
     *
     * <p>The base fatigue level is adjusted by factors such as:</p>
     * <ul>
     *     <li>Any permanent fatigue the person has.</li>
     *     <li>Whether the person is classified as Clan personnel.</li>
     *     <li>The person's skill level, with higher-skilled personnel suffering less fatigue.</li>
     * </ul>
     *
     * @param fatigue              the base fatigue level of the person.
     * @param permanentFatigueLoss how many points of fatigue have been permanently applied to the character (usually
     *                             from an EI Implant)
     * @param isClan               flag indicating whether the person is Clan personnel.
     * @param skillLevel           the person's skill level.
     *
     * @return the calculated effective fatigue value.
     */
    private static int getEffectiveFatigue(int fatigue, int permanentFatigueLoss, boolean isClan,
          SkillLevel skillLevel) {
        int effectiveFatigue = fatigue + permanentFatigueLoss;

        if (isClan) {
            effectiveFatigue -= 2;
        }

        switch (skillLevel) {
            case VETERAN -> effectiveFatigue--;
            case ELITE, HEROIC, LEGENDARY -> effectiveFatigue -= 2;
            default -> {}
        }

        return effectiveFatigue;
    }

    /**
     * Calculates the effective fatigue level for a given person based on various modifiers.
     *
     * <p>The base fatigue level is adjusted by factors such as:</p>
     * <ul>
     *     <li>Any permanent fatigue the person has.</li>
     *     <li>Whether the person is classified as Clan personnel.</li>
     *     <li>The person's skill level, with higher-skilled personnel suffering less fatigue.</li>
     * </ul>
     *
     * @param person   the {@link Person} to get the fatigue level for
     * @param campaign the {@link Campaign} context
     *
     * @return the calculated effective fatigue value.
     */
    public static int getEffectiveFatigue(Person person, Campaign campaign) {
        return getEffectiveFatigue(person.getAdjustedFatigue(), person.getPermanentFatigue(),
              person.isClanPersonnel(), person.getSkillLevel(campaign, false, true));
    }

    @Deprecated(since = "0.50.07", forRemoval = true)
    public static void processFatigueRecovery(Campaign campaign, Person person) {
        processFatigueRecovery(campaign, person, false);
    }

    /**
     * Handles weekly fatigue recovery for a specific person in the campaign.
     *
     * <p>If the person has fatigue, their fatigue is reduced based on a standard recovery rate,
     * with additional adjustments if they are on leave or if the campaign has no active contracts, and if field
     * kitchens are within capacity. If fatigue becomes zero or less, the person's recovery state is cleared. People
     * who are already recovering are still sent on leave if their fatigue has reached the leave threshold.</p>
     *
     * <p>Someone who was sent on leave because of fatigue returns to {@code ACTIVE} once their fatigue is zero or
     * less. This happens even if fatigue or the leave threshold has since been turned off, so no one is stranded on
     * leave. Leave for any other reason (maternity, travelling with a student, or set by hand) is left alone.</p>
     *
     * @param campaign                       the campaign context in which the fatigue recovery occurs.
     * @param person                         the person whose fatigue recovery is being handled.
     * @param fieldKitchensAreWithinCapacity flag indicating if field kitchens are within capacity.
     */
    public static void processFatigueRecovery(Campaign campaign, Person person,
          boolean fieldKitchensAreWithinCapacity) {
        if (person.getFatigueDirect() > 0) {
            int fatigueAdjustment = FATIGUE_RECOVERY_RATE;

            // Away from the main force, a person is not on its contract and rests as if off contract
            if (person.getStatus().isOnLeave() || campaign.getActiveContracts().isEmpty()
                      || !LocationUtils.isWithMainForce(person, campaign)) {
                fatigueAdjustment++;
            }

            if (fieldKitchensAreWithinCapacity) {
                fatigueAdjustment++;
            }

            person.changeFatigue(-fatigueAdjustment);
        }

        if (campaign.getCampaignOptions().get(CampaignOption.USE_FATIGUE)) {
            if (!person.getStatus().isOnLeave()) {
                if (person.getIsRecoveringFromFatigue()) {
                    processFatigueLeave(campaign, person, getEffectiveFatigue(person, campaign));
                } else {
                    processFatigueActions(campaign, person);
                }
            }

            if (person.getIsRecoveringFromFatigue()) {
                if (person.getFatigueDirect() <= 0) {
                    if (shouldReportFatigue(person)) {
                        campaign.addReport(PERSONNEL, getFormattedTextAt(RESOURCE_BUNDLE, "fatigueRecovered.text",
                              person.getHyperlinkedFullTitle(),
                              spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                              CLOSING_SPAN_TAG));
                    }

                    person.setIsRecoveringFromFatigue(false);
                }
            }
        }

        boolean isOnFatigueLeave = person.getStatus().isOnLeave() && person.isOnFatigueLeave();
        if (isOnFatigueLeave && (person.getFatigueDirect() <= 0)) {
            person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ACTIVE);
        }
    }
}
