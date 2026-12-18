/*
 * Copyright (C) 2025-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.personnel.medical.advancedMedicalAlternate;

import static java.lang.Math.max;
import static megamek.common.compute.Compute.randomInt;
import static megamek.common.units.Crew.DEATH;
import static mekhq.campaign.personnel.PersonnelOptions.ATOW_FIT;
import static mekhq.campaign.personnel.PersonnelOptions.ATOW_TOUGHNESS;
import static mekhq.campaign.personnel.enums.PersonnelStatus.MEDICAL_COMPLICATIONS;
import static mekhq.campaign.personnel.medical.BodyLocation.GENERIC;
import static mekhq.campaign.personnel.medical.MedicalController.ACADEMY_MEDICAL_CARE_TARGET_NUMBER;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.HealingMarginOfSuccessEffects.getEffectFromHealingAttempt;
import static mekhq.campaign.personnel.skills.SkillType.S_MEDTECH;
import static mekhq.campaign.personnel.skills.SkillType.S_SURGERY;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_CYBERNETICS;
import static mekhq.campaign.personnel.skills.enums.SkillAttribute.BODY;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import jakarta.annotation.Nullable;
import megamek.common.TargetRollModifier;
import megamek.common.rolls.TargetRoll;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.enums.DailyReportType;
import mekhq.campaign.log.MedicalLogger;
import mekhq.campaign.log.PatientLogger;
import mekhq.campaign.personnel.Injury;
import mekhq.campaign.personnel.InjuryType;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.medical.BodyLocation;
import mekhq.campaign.personnel.medical.MedicalController;
import mekhq.campaign.personnel.skills.ActionCheckResult;
import mekhq.campaign.personnel.skills.ActionCheckRoll.RollType;
import mekhq.campaign.personnel.skills.AttributeCheck;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillCheck;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.skills.enums.SkillAttribute;
import mekhq.campaign.personnel.turnoverAndRetention.Fatigue;


/**
 * Handles daily healing for the "Advanced Medical Alternate" ruleset.
 *
 * <p>This class implements the logic for processing natural and assisted healing checks for {@link Injury} instances
 * on a {@link Person} under the alternate advanced medical rules. It applies SPA-based modifiers, prosthetic penalties,
 * and optional fatigue damage, and interprets the margin of success using {@link HealingMarginOfSuccessEffects}.</p>
 *
 * @author Illiani
 * @since 0.50.10
 */
public class AdvancedMedicalAlternateHealing {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.AdvancedMedicalAlternateHealing";
    static final int PROSTHETIC_PENALTY = 4; // Interstellar Operations page 70

    /**
     * Processes the start-of-day healing for a given patient.
     *
     * <p>This method calculates any SPA-based modifiers, determines whether the healing attempt is assisted or
     * unassisted based on the presence of a doctor, and then performs the appropriate healing checks. It also handles
     * optional fatigue changes and the use of medical Edge.</p>
     *
     * @param campaign the {@link Campaign} context
     * @param patient  the person undergoing healing
     * @param doctor   the doctor providing treatment, or {@code null} if the patient is healing naturally
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static void processNewDay(Campaign campaign, Person patient,
          @Nullable Person doctor) {
        // Modifiers
        List<TargetRollModifier> modifiers = getSPAModifiers(patient);
        Set<BodyLocation> prostheticPenalties = getProstheticPenalties(patient);


        // Healing
        if (doctor == null) {
            modifiers.add(new TargetRollModifier(-3, "Unassisted Healing"));
        }

        performHealingCheck(campaign,
              patient,
              Objects.requireNonNullElse(doctor, patient),
              modifiers,
              prostheticPenalties);
    }

    /**
     * Processes the start-of-day healing for a student whose injuries are tended by their academy's medical staff.
     *
     * <p>Academy care is treated as assisted healing: injuries recover at the assisted pace and each resolving check
     * is a Surgery check against {@link MedicalController#ACADEMY_MEDICAL_CARE_TARGET_NUMBER}. The campaign's own
     * doctors play no part, so no doctor SPAs, Edge, or task awards apply.</p>
     *
     * @param campaign the {@link Campaign} context
     * @param patient  the student undergoing healing
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void processNewDayUnderAcademyCare(Campaign campaign, Person patient) {
        List<TargetRollModifier> modifiers = getSPAModifiers(patient);
        Set<BodyLocation> prostheticPenalties = getProstheticPenalties(patient);
        HealingSPAOptions healingSPAOptions = HealingSPAOptions.fromPatientOnly(patient);
        LocalDate today = campaign.getLocalDate();

        // We need a defensive copy of the list as we're going to be removing injuries from it when successfully healing
        for (Injury injury : new ArrayList<>(patient.getInjuries())) {
            attemptHealing(campaign, patient, patient, modifiers, prostheticPenalties, 0, 0, injury,
                  healingSPAOptions, today, true);
        }
    }

    /**
     * Determines which body locations incur a prosthetic penalty during healing.
     *
     * <p>This method scans all permanent injuries and records the primary body locations that are associated with
     * prosthetic subtypes. These locations will later receive a flat penalty to healing attempts.</p>
     *
     * <p>Cloned limbs are excluded, as they are biological replacements rather than artificial prosthetics. Cosmetic
     * surgery and fracture repair are excluded too, as they fit nothing artificial.</p>
     *
     * @param patient the person whose permanent injuries are being examined
     *
     * @return a set of body locations that suffer the prosthetic penalty
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static Set<BodyLocation> getProstheticPenalties(Person patient) {
        Set<BodyLocation> prostheticPenalties = new HashSet<>();
        for (Injury injury : patient.getPermanentInjuries()) {
            InjurySubType injurySubType = injury.getSubType();
            if (injurySubType.isPermanentModification() && incursProstheticPenalty(injury)) {
                BodyLocation location = injury.getLocation();
                BodyLocation primaryLocation = location.getPrimaryLocation();

                if (primaryLocation != null) {
                    prostheticPenalties.add(primaryLocation);
                }
            }
        }
        return prostheticPenalties;
    }

    private static boolean incursProstheticPenalty(Injury injury) {
        InjuryType injuryType = injury.getType();
        if (injuryType == null) {
            return true;
        }

        ProstheticType prostheticType = ProstheticType.getProstheticFromInjury(injuryType);
        return prostheticType == null || prostheticType.incursProstheticHealingPenalty();
    }

    /**
     * Builds the list of Target Roll modifiers granted by the patient's SPAs (Special Pilot Abilities).
     *
     * <p>Currently this considers the {@code ATOW_FIT} and {@code ATOW_TOUGHNESS} options and applies a -1 modifier
     * for each if present.</p>
     *
     * @param patient the person whose SPAs are being checked
     *
     * @return a list of {@link TargetRollModifier} instances representing SPA-based healing modifiers
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static List<TargetRollModifier> getSPAModifiers(Person patient) {
        List<TargetRollModifier> modifiers = new ArrayList<>();

        PersonnelOptions options = patient.getOptions();
        if (options.booleanOption(ATOW_FIT)) {
            modifiers.add(new TargetRollModifier(-1, "Fit SPA"));
        }

        if (options.booleanOption(ATOW_TOUGHNESS)) {
            modifiers.add(new TargetRollModifier(-1, "Toughness SPA"));
        }
        return modifiers;
    }

    private static void addPathologicInsightModifier(List<TargetRollModifier> modifiers, Injury injury,
          boolean hasPathologicInsight) {
        if (hasPathologicInsight && injury.isDisease()) {
            modifiers.add(new TargetRollModifier(-2, "Pathologic Insight"));
        }
    }


    /**
     * Calculates the combined penalty applied to a healing roll for a specific injury.
     *
     * <p>The base penalty is the total injury severity for the patient. If the injury is located on a body part
     * represented by a prosthetic and that location is present in {@code prostheticPenalties}, the prosthetic penalty
     * is added. Each level of the healer's Tech/Cybernetics skill, and the prothesis technician SPA, reduce the
     * prosthetic penalty by 1, to a minimum of 0.</p>
     *
     * @param injuryPenalty          the total injury severity for the patient
     * @param prostheticPenalties    the set of body locations that incur prosthetic penalties
     * @param location               the body location of the injury being healed
     * @param cyberneticsLevel       the healer's Tech/Cybernetics skill level (reduces prosthetic penalty)
     * @param hasTraumaSurgeon       {@code true} if the patient has the trauma surgeon SPA (reduces injury penalty)
     * @param hasProthesisTechnician {@code true} if the patient has the prothesis technician SPA (reduces prosthetic
     *                               penalty)
     *
     * @return the sum of the base injury penalty and any applicable prosthetic penalty
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static int getMiscPenalty(int injuryPenalty, Set<BodyLocation> prostheticPenalties, BodyLocation location,
          int cyberneticsLevel, boolean hasTraumaSurgeon, boolean hasProthesisTechnician) {
        int miscPenalty = injuryPenalty;
        int traumaSurgeonModifier = hasTraumaSurgeon ? -1 : 0;
        miscPenalty = max(0, miscPenalty + traumaSurgeonModifier);

        BodyLocation primaryLocation = location.getPrimaryLocation();
        if (prostheticPenalties.contains(primaryLocation)) {
            int technicianModifier = hasProthesisTechnician ? -1 : 0;
            miscPenalty += max(0, PROSTHETIC_PENALTY - cyberneticsLevel + technicianModifier);
        }

        return miscPenalty;
    }

    /**
     * @param healer    the person providing care
     * @param skillName the skill to look up
     *
     * @return the healer's total level in the skill, or 0 if they don't have it
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static int getHealerSkillLevel(Person healer, String skillName) {
        Skill skill = healer.getSkill(skillName);
        return (skill == null) ? 0 : skill.getTotalSkillLevel(healer.getSkillModifierData());
    }

    /**
     * Performs the daily assisted healing checks for a patient treated by a doctor.
     *
     * <p>This method iterates over all non-permanent injuries, decrements their remaining healing time, and once the
     * timer reaches zero or below, resolves a surgery skill check by the doctor. The result is then interpreted into
     * concrete healing effects, logging, and task rewards. Medical Edge may be used to reroll potentially permanent
     * results.</p>
     *
     * <p>A defensive copy of the injury list is used because successful healing may remove injuries from the
     * underlying collection.</p>
     *
     * @param campaign            the {@link Campaign} context
     * @param patient             the person being treated
     * @param doctor              the doctor performing the assisted healing
     * @param modifiers           the list of modifiers applied to the surgery check
     * @param prostheticPenalties the set of body locations that should incur a prosthetic penalty
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void performHealingCheck(Campaign campaign, Person patient, Person doctor,
          List<TargetRollModifier> modifiers, Set<BodyLocation> prostheticPenalties) {
        HealingSPAOptions healingSPAOptions = HealingSPAOptions.from(doctor, patient);
        int cyberneticsLevel = prostheticPenalties.isEmpty() ? 0 : getHealerSkillLevel(doctor, S_TECH_CYBERNETICS);
        int medTechLevel = getHealerSkillLevel(doctor, S_MEDTECH);
        LocalDate today = campaign.getLocalDate();

        // We need a defensive copy of the list as we're going to be removing injuries from it when successfully healing
        for (Injury injury : new ArrayList<>(patient.getInjuries())) {
            attemptHealing(campaign, patient, doctor, modifiers, prostheticPenalties, cyberneticsLevel, medTechLevel,
                  injury, healingSPAOptions, today, false);
        }
    }

    /**
     * Attempts to heal a specified injury for a given patient under the care of a doctor within a campaign context. The
     * method takes into account various modifiers, penalties, and situational factors to determine the progress of
     * healing or possible worsening of the injury.
     *
     * <p><b>Note:</b> for unassisted healing the patient is also going to be the doctor.</p>
     *
     * @param campaign            The campaign context in which the healing attempt is taking place.
     * @param patient             The person receiving treatment for the injury.
     * @param doctor              The person providing medical care for the injury.
     * @param modifiers           A list of target roll modifiers that influence the healing outcome.
     * @param prostheticPenalties A set of body locations where prosthetic-related penalties may apply.
     * @param cyberneticsLevel    The healer's Tech/Cybernetics skill level, which reduces the prosthetic penalty.
     * @param medTechLevel        The healer's MedTech skill level, which reduces the injury penalty.
     * @param injury             The injury being treated, which includes severity, location, and status.
     * @param healingSPAOptions   Various special options and attributes influencing the healing process, such as
     *                            holistic care or medical proficiency features.
     * @param today               The current date in the campaign, used for determining the healing progress for
     *                            unassisted healing and for reporting healing outcomes.
     * @param isUnderAcademyCare  {@code true} if the patient is being treated by their academy's medical staff rather
     *                            than {@code doctor}.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void attemptHealing(Campaign campaign, Person patient, Person doctor,
          List<TargetRollModifier> modifiers, Set<BodyLocation> prostheticPenalties, int cyberneticsLevel,
          int medTechLevel, Injury injury, HealingSPAOptions healingSPAOptions, LocalDate today,
          boolean isUnderAcademyCare) {
        addPathologicInsightModifier(modifiers, injury, healingSPAOptions.hasPathologicInsight());

        // If we're performing unassisted healing, recovery time is substantially decreased sevenfold, as per ATOW
        // pg193 (6th printing). We represent this by only decreasing healing time on Mondays.
        boolean isUnassistedHealing = !isUnderAcademyCare && Objects.equals(doctor, patient);
        if (isUnassistedHealing) {
            if (today.getDayOfWeek() != DayOfWeek.MONDAY) {
                return;
            }
        }

        if (!injury.isPermanent()) {
            // This needs to be refetched each cycle as the number of concurrent injuries might have changed
            int injuryPenalty = getConcurrentInjuryPenalty(patient, injury, medTechLevel);

            int healingDelta = healingSPAOptions.hasHolisticCareSPA() && randomInt(20) == 0 ? -2 : -1;
            injury.changeTime(healingDelta);

            int miscPenalty = getMiscPenalty(injuryPenalty, prostheticPenalties, injury.getLocation(),
                  cyberneticsLevel, healingSPAOptions.hasTraumaSurgeon(), healingSPAOptions.hasProthesisTechnician());
            miscPenalty += healingSPAOptions.hasHypochondriac() ? 1 : 0;

            boolean isUseKinderHealing = campaign.getCampaignOptions()
                                               .get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES);

            // The healing outcome is only applied on the cycle where the recovery timer has run out; on every other
            // cycle a bad roll simply stalls that cycle's progress. Medical Edge is a limited resource, so we only
            // allow it to be spent on the resolving cycle (and, within the roll, only to avert an injury that is
            // genuinely permanent under the active campaign options).
            boolean willResolveThisCycle = injury.getTime() <= 0;

            // A delayed recovery was already decided by an earlier final check, so once the extra time runs out the
            // injury heals without another one.
            if (willResolveThisCycle && injury.getExtended()) {
                HealingMarginOfSuccessEffects outcome = processHealingEffects(campaign, patient, injury,
                      HealingMarginOfSuccessEffects.RECOVERY);
                if (isUnderAcademyCare) {
                    processAcademyCareLogUpdates(today, patient, injury, outcome);
                } else {
                    processTaskAwardsAndPersonnelLogUpdates(today, patient, doctor, injury, outcome);
                }
                return;
            }

            boolean useEdge = campaign.getCampaignOptions().get(CampaignOption.USE_EDGE);
            useEdge = useEdge && healingSPAOptions.hasMedicalEdge() && willResolveThisCycle;
            int marginOfSuccess = isUnderAcademyCare
                                        ? getMarginOfSuccessForAcademyCare(patient,
                                              campaign,
                                              modifiers,
                                              miscPenalty,
                                              willResolveThisCycle)
                                        : getMarginOfSuccessForHealing(doctor,
                                              patient,
                                              campaign,
                                              modifiers,
                                              miscPenalty,
                                              useEdge,
                                              isUnassistedHealing,
                                              isUseKinderHealing,
                                              willResolveThisCycle);

            if (willResolveThisCycle) {
                HealingMarginOfSuccessEffects outcome = processHealingEffects(campaign,
                      patient,
                      injury,
                      marginOfSuccess);
                if (isUnderAcademyCare) {
                    processAcademyCareLogUpdates(today, patient, injury, outcome);
                } else {
                    processTaskAwardsAndPersonnelLogUpdates(today, patient, doctor, injury, outcome);
                }
            } else if (marginOfSuccess < 0) { // The injury took longer to heal
                injury.changeTime(1); // Undo the prior reduction
            }
        }
    }

    /**
     * Works out the healing penalty caused by the patient's other injuries.
     *
     * <p>Every injury the patient carries, except the one being treated, adds its hits to the penalty, and the
     * patient's adjusted Toughness and each level the healer has in MedTech offset that total. The injury being
     * treated is left out, so a patient with a single injury takes no penalty.</p>
     *
     * @param patient      the person being treated
     * @param injury       the injury being treated
     * @param medTechLevel the healer's MedTech skill level; a negative level gives no reduction
     *
     * @return the penalty to the healing roll, never negative
     *
     * @author Illiani
     * @since 0.51.01
     */
    static int getConcurrentInjuryPenalty(Person patient, Injury injury, int medTechLevel) {
        int otherInjurySeverity = patient.getTotalInjurySeverity() - injury.getHits();
        return max(0, otherInjurySeverity - patient.getAdjustedToughness() - max(0, medTechLevel));
    }

    /**
     * Builds the daily report line for a healing roll, noting what the roll means for the injury.
     *
     * <p>Only the roll made on the day an injury's recovery time runs out decides how it heals. On every other day a
     * failed roll only delays recovery by a day, so the report says so to stop those rolls looking like setbacks.</p>
     *
     * @param actionCheckResult the result of the healing roll
     * @param isResolvingCheck  {@code true} if this roll decides how the injury heals
     *
     * @return the report line, with a note on what the roll means
     *
     * @author Illiani
     * @since 0.51.01
     */
    static String getHealingReport(ActionCheckResult actionCheckResult, boolean isResolvingCheck) {
        String noteKey;
        if (isResolvingCheck) {
            noteKey = "AdvancedMedicalAlternateHealing.check.final";
        } else if (actionCheckResult.isSuccess()) {
            noteKey = "AdvancedMedicalAlternateHealing.check.progress";
        } else {
            noteKey = "AdvancedMedicalAlternateHealing.check.delayed";
        }

        return actionCheckResult.getReport() + ' ' + getTextAt(RESOURCE_BUNDLE, noteKey);
    }

    /**
     * Performs the healing roll for a doctor and returns its margin of success.
     *
     * @param doctor           the person performing the surgery check
     * @param patient          the person being healed
     * @param campaign         the {@link Campaign} context
     * @param modifiers        the list of modifiers applied to the surgery roll
     * @param miscPenalty      the combined penalty for this healing attempt
     * @param useEdge          {@code true} if medical Edge may be used to reroll a potentially permanent injury;
     *                         {@code false} otherwise
     * @param isResolvingCheck {@code true} if this roll decides how the injury heals
     *
     * @return the final margin of success after any Edge reroll
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static int getMarginOfSuccessForHealing(Person doctor, Person patient, Campaign campaign,
          List<TargetRollModifier> modifiers, int miscPenalty, boolean useEdge, boolean isUnassistedHealing,
          boolean isUseKinderHealing, boolean isResolvingCheck) {
        ActionCheckResult actionCheckResult = getActionCheckResult(doctor,
              patient,
              campaign,
              modifiers,
              miscPenalty,
              useEdge,
              isUnassistedHealing,
              isUseKinderHealing,
              isResolvingCheck);

        return actionCheckResult.getMarginOfSuccess();
    }

    private static ActionCheckResult getActionCheckResult(Person doctor, Person patient, Campaign campaign,
          List<TargetRollModifier> modifiers, int miscPenalty, boolean useEdge, boolean isUnassistedHealing,
          boolean isUseKinderHealing, boolean isResolvingCheck) {
        ActionCheckResult actionCheckResult;
        if (isUnassistedHealing) {
            actionCheckResult = performBodyAttributeCheck(doctor, modifiers, miscPenalty, useEdge, isUseKinderHealing);
        } else {
            actionCheckResult = performSurgerySkillCheck(doctor,
                  patient,
                  campaign,
                  modifiers,
                  miscPenalty,
                  useEdge,
                  isUseKinderHealing);
        }

        campaign.addReport(DailyReportType.SKILL_CHECKS, getHealingReport(actionCheckResult, isResolvingCheck));

        return actionCheckResult;
    }

    /**
     * Performs the healing roll for a patient under academy care and returns its margin of success.
     *
     * <p>The roll is a {@code Surgery} check against {@link MedicalController#ACADEMY_MEDICAL_CARE_TARGET_NUMBER},
     * modified by the provided target roll modifiers and miscellaneous penalties. The academy's staff have no Edge to
     * spend.</p>
     *
     * @param patient     the student being healed
     * @param campaign    the {@link Campaign} context
     * @param modifiers   the list of modifiers applied to the surgery roll
     * @param miscPenalty      the combined penalty for this healing attempt
     * @param isResolvingCheck {@code true} if this roll decides how the injury heals
     *
     * @return the margin of success of the healing roll
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static int getMarginOfSuccessForAcademyCare(Person patient, Campaign campaign,
          List<TargetRollModifier> modifiers, int miscPenalty, boolean isResolvingCheck) {
        TargetRoll targetNumber = new TargetRoll(ACADEMY_MEDICAL_CARE_TARGET_NUMBER, getTextAt(RESOURCE_BUNDLE,
              "AdvancedMedicalAlternateHealing.academyHealing.staff"));
        // The academy's staff make the roll, so the patient's own aptitude must not affect it
        SkillCheck skillCheck = new SkillCheck(patient, SkillType.getType(S_SURGERY), targetNumber)
                                      .withRollType(RollType.NORMAL)
                                      .withMiscModifier(miscPenalty)
                                      .withExternalModifiers(modifiers);
        ActionCheckResult actionCheckResult = skillCheck.resolve(false, getTextAt(RESOURCE_BUNDLE,
              "AdvancedMedicalAlternateHealing.academyHealing.normal"));

        campaign.addReport(DailyReportType.SKILL_CHECKS, getHealingReport(actionCheckResult, isResolvingCheck));

        return actionCheckResult.getMarginOfSuccess();
    }

    /**
     * Determines whether the supplied healing roll would leave the injury permanent under the currently active campaign
     * options.
     *
     * <p>This is what gates a Medical Edge reroll: with {@code useAlternativeAdvancedMedicalFewerPermanentInjuries}
     * enabled, margins of -3 through -5 resolve to a delay rather than a permanent injury, so Edge should not be spent
     * (and potentially rerolled into a worse result) in that case.</p>
     */
    private static boolean isPermanentOutcome(ActionCheckResult actionCheckResult, boolean isUseKinderHealing) {
        return getEffectFromHealingAttempt(actionCheckResult.getMarginOfSuccess(), isUseKinderHealing).isPermanent();
    }

    /**
     * Performs a healing action check.
     *
     * <p>The roll is an attribute check based on the patient's {@link SkillAttribute#BODY} attribute, modified by the
     * provided target roll modifiers and miscellaneous penalties. If the initial result would leave the injury
     * permanent under the active campaign options and {@code useEdge} is {@code true}, a second roll is made and its
     * result replaces the original.</p>
     */
    private static ActionCheckResult performBodyAttributeCheck(Person doctor, List<TargetRollModifier> modifiers,
          int miscPenalty, boolean useEdge, boolean isUseKinderHealing) {
        ActionCheckResult actionCheckResult;
        AttributeCheck attributeCheck = doctor.checkAttribute(BODY)
                                              .withMiscModifier(miscPenalty)
                                              .withExternalModifiers(modifiers);
        String resourceBundleKey = "AdvancedMedicalAlternateHealing.naturalHealing.normal";
        String reportText = getTextAt(RESOURCE_BUNDLE, resourceBundleKey);
        actionCheckResult = attributeCheck.resolve(false, reportText);

        // Edge
        if (isPermanentOutcome(actionCheckResult, isUseKinderHealing) && useEdge && doctor.getCurrentEdge() > 0) {
            // manually update edge because if we pass useEdge == true, the doctor will get one free roll
            doctor.spendEdge();
            actionCheckResult = attributeCheck.resolve(false, getTextAt(RESOURCE_BUNDLE,
                  "AdvancedMedicalAlternateHealing.naturalHealing.edge"));
        }
        return actionCheckResult;
    }

    /**
     * Performs a healing action check.
     *
     * <p>The roll is a skill check using the doctor's {@code Surgery} skill, modified by the provided target roll
     * modifiers and miscellaneous penalties. If the initial result would leave the injury permanent under the active
     * campaign options and {@code useEdge} is {@code true}, a second roll is made and its result replaces the
     * original.</p>
     */
    private static ActionCheckResult performSurgerySkillCheck(Person doctor, Person patient, Campaign campaign,
          List<TargetRollModifier> modifiers, int miscPenalty, boolean useEdge, boolean isUseKinderHealing) {
        ActionCheckResult actionCheckResult;
        SkillCheck skillCheck = doctor.checkSkill(S_SURGERY, campaign)
                                      .withMiscModifier(miscPenalty)
                                      .withExternalModifiers(modifiers);
        String patientName = patient.getHyperlinkedFullTitle();
        String reportText = getFormattedTextAt(RESOURCE_BUNDLE, "AdvancedMedicalAlternateHealing.assistedHealing.normal",
              patientName);
        actionCheckResult = skillCheck.resolve(false, reportText);

        // Edge
        if (isPermanentOutcome(actionCheckResult, isUseKinderHealing) && useEdge && doctor.getCurrentEdge() > 0) {
            // manually update edge because if we pass useEdge == true, the doctor will get one free roll
            doctor.spendEdge();
            actionCheckResult = skillCheck.resolve(false, getFormattedTextAt(RESOURCE_BUNDLE,
                  "AdvancedMedicalAlternateHealing.assistedHealing.edge", patientName));
        }
        return actionCheckResult;
    }

    /**
     * Updates task counters and logs healing outcomes based on the margin of success.
     *
     * <p>On success ({@code marginOfSuccess >= 0}), this method increments the appropriate task counter (for the
     * doctor or the patient) and logs a successful treatment entry. On partial failure, it logs that treatment was
     * unsuccessful and the injury is taking longer to heal. On severe failure, it logs that the injury has become
     * permanent.</p>
     *
     * @param today           the current in-game date
     * @param patient         the person receiving treatment
     * @param doctor          the doctor performing the treatment, or {@code null} if this was an unassisted healing
     *                        attempt
     * @param injury          the injury being resolved
     * @param marginOfSuccess the final margin of success for the healing attempt
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void processTaskAwardsAndPersonnelLogUpdates(LocalDate today, Person patient,
          @Nullable Person doctor, Injury injury, HealingMarginOfSuccessEffects marginOfSuccess) {
        if (marginOfSuccess.isHealed()) {
            if (doctor != null && !Objects.equals(doctor, patient)) {
                doctor.changeNTasks(1);
                PatientLogger.successfullyTreatedAltAdvancedMedical(doctor, patient, today, injury.getName());
            } else {
                patient.changeNTasks(1);
                PatientLogger.successfullyTreatedOwnInjuryAltAdvancedMedical(patient, today, injury.getName());
            }
        }

        logPermanentInjuryAndComplications(today, patient, injury, marginOfSuccess);
    }

    /**
     * Logs healing outcomes for a patient treated by their academy's medical staff. No task counters are changed, as
     * nobody in the campaign performed the treatment.
     *
     * @param today           the current in-game date
     * @param patient         the student receiving treatment
     * @param injury          the injury being resolved
     * @param marginOfSuccess the final margin of success for the healing attempt
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void processAcademyCareLogUpdates(LocalDate today, Person patient, Injury injury,
          HealingMarginOfSuccessEffects marginOfSuccess) {
        if (marginOfSuccess.isHealed()) {
            MedicalLogger.injuryHealed(patient, today, injury);
        }

        logPermanentInjuryAndComplications(today, patient, injury, marginOfSuccess);
    }

    private static void logPermanentInjuryAndComplications(LocalDate today, Person patient, Injury injury,
          HealingMarginOfSuccessEffects marginOfSuccess) {
        if (marginOfSuccess.isPermanent()) {
            MedicalLogger.permanentInjuryAltAdvancedMedical(patient, today, injury.getName());
        }

        if (marginOfSuccess.isHasComplication()) {
            MedicalLogger.medicalComplicationAltAdvancedMedical(patient, today, injury.getName());
        }
    }

    /**
     * Applies the concrete effects of a healing attempt to the patient and injury based on the margin of success.
     *
     * <p>The margin of success is translated into a {@link HealingMarginOfSuccessEffects} instance, which defines
     * fatigue damage, recovery, permanence, and/or additional healing delay. If fatigue is enabled, the patient's
     * fatigue is changed. If the effect indicates recovery, the injury is removed. If the effect indicates permanence,
     * the injury is marked permanent. Otherwise, the configured delay adjusts the injury's remaining healing time.</p>
     *
     * @param campaign        the {@link Campaign} context
     * @param patient         the person undergoing healing
     * @param injury          the injury being updated
     * @param marginOfSuccess the final margin of success for the healing attempt
     *
     * @return the {@link HealingMarginOfSuccessEffects} instance representing the healing outcome
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static HealingMarginOfSuccessEffects processHealingEffects(Campaign campaign, Person patient, Injury injury,
          int marginOfSuccess) {
        boolean isUseKinderHealing = campaign.getCampaignOptions()
                                           .get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES);
        HealingMarginOfSuccessEffects healingEffect = getEffectFromHealingAttempt(marginOfSuccess, isUseKinderHealing);
        return processHealingEffects(campaign, patient, injury, healingEffect);
    }

    /**
     * Applies the concrete effects of a healing outcome to the patient and injury.
     *
     * <p>A delayed outcome marks the injury as extended, so it heals without another final check once the added
     * recovery time runs out.</p>
     *
     * @param campaign      the {@link Campaign} context
     * @param patient       the person undergoing healing
     * @param injury        the injury being updated
     * @param healingEffect the healing outcome to apply
     *
     * @return {@code healingEffect}
     *
     * @since 0.51.01
     */
    private static HealingMarginOfSuccessEffects processHealingEffects(Campaign campaign, Person patient,
          Injury injury, HealingMarginOfSuccessEffects healingEffect) {
        // Some healing effects are mutually exclusive. These conditionals are constructed so we bypass illogical
        // values.
        LocalDate today = campaign.getLocalDate();
        if (healingEffect.isHealed()) {
            patient.removeInjury(injury, today);

            if (patient.getInjuries().isEmpty()) {
                if (!(null == patient.getDoctorId())) {
                    if (patient.getPrisonerStatus().isFreeOrBondsman()) {
                        MedicalLogger.dismissedFromInfirmary(patient, campaign);
                    } else {
                        MedicalLogger.prisonerDismissedFromInfirmary(patient, campaign);
                    }
                }
                // AAM doesn't use 'days to wait for healing' so we just set it to '1.' If the player toggles AAM off,
                // they will get a free day's worth of healing the next day, but that's not a huge issue.
                patient.setDoctorId(null, 1); // Clear old doctor assignment, if any
            }
        } else {
            if (healingEffect.isDelayed()) {
                injury.changeTime(healingEffect.getHealingDelay(injury.getOriginalTime()));
                injury.setExtended(true);
            } else if (healingEffect.isPermanent()) {
                injury.setPermanent(true);
            }
        }

        // The following effects are universal and can apply even if the original injury is healed
        int fatigueDamage = 0;
        if (campaign.getCampaignOptions().get(CampaignOption.USE_FATIGUE)) {
            int fatigueRate = campaign.getCampaignOptions().get(CampaignOption.FATIGUE_RATE);
            fatigueDamage = healingEffect.getFatigueDamage() * fatigueRate;
            patient.changeFatigue(fatigueDamage);
        }

        if (healingEffect.isHasComplication()) {
            patient.addInjury(createMedicalComplicationInjury(campaign, patient));
            if (patient.getTotalInjurySeverity() >= DEATH) {
                patient.changeStatus(campaign, today, MEDICAL_COMPLICATIONS);
            }
        }

        // Process after any complication is added, so the injured patient isn't sent on leave
        if (fatigueDamage > 0 && !patient.getStatus().isDead()) {
            Fatigue.processFatigueActions(campaign, patient);
        }

        return healingEffect;
    }

    private static Injury createMedicalComplicationInjury(Campaign campaign, Person person) {
        return AlternateInjuries.MEDICAL_COMPLICATION.newInjury(campaign, person, GENERIC, 1);
    }
}
