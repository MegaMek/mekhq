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

import static megamek.common.compute.Compute.d6;
import static mekhq.campaign.enums.DailyReportType.SKILL_CHECKS;
import static mekhq.campaign.personnel.PersonnelOptions.EDGE_RANDOM_EVENTS;
import static mekhq.campaign.randomEvents.personalities.PersonalityController.getPersonalityValue;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import megamek.codeUtilities.StringUtility;
import megamek.common.TargetRollModifier;
import megamek.common.enums.SkillLevel;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.skills.ActionCheck;
import mekhq.campaign.personnel.skills.ActionCheckResult;
import mekhq.campaign.personnel.skills.AttributeCheck;
import mekhq.campaign.personnel.skills.Attributes;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillCheck;
import mekhq.campaign.personnel.skills.SkillModifierData;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.skills.enums.SkillAttribute;
import mekhq.campaign.randomEvents.randomEventsSystem.RandomEventData;
import mekhq.campaign.randomEvents.randomEventsSystem.RandomEventResponseEntry;
import mekhq.campaign.randomEvents.randomEventsSystem.RandomEventResponseQuality;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogSimple;

public class RandomEventDialog {
    private static final String RESOURCES_RANDOM_EVENT_DIALOG = "mekhq.resources.RandomEventDialog";
    private static final String RESOURCES_RANDOM_EVENT_EFFECTS = "mekhq.resources.RandomEventEffectsManager";

    private final static String CHECK_REASON_KEY = "RandomEventDialog.check.reason";

    private final static String RESPONSE_PREFIX = "response";
    private final static String BUTTON_SUFFIX = ".button";

    private final static String RESULT_OOC = "result.ooc";

    private final static String EVENT_PREFIX = "event.";
    private final static String MESSAGE_SUFFIX = ".message";

    private final Campaign campaign;
    private final @Nullable Person activeEventParticipant;
    private final boolean isUseAgingEffects;
    private final boolean isUseRandomPersonalities;
    private final boolean isClanCampaign;
    private final LocalDate today;
    private boolean useEdge = false;
    private int personalityModifier = 0;

    private final Map<Integer, String> followOnEventMap = new HashMap<>();
    private final Map<Integer, ActionCheck<?>> actionCheckMap = new HashMap<>();
    private final Map<Integer, Integer> difficultyMap = new HashMap<>();

    private int choiceIndex;
    private String actionCheckResultsText = "";
    private boolean wasSuccessful;

    public int getDialogChoice() {
        return choiceIndex;
    }

    public boolean wasSuccessful() {
        return wasSuccessful;
    }

    public @Nullable String getFollowOnEvent(int responseIndex) {
        return followOnEventMap.get(responseIndex);
    }

    /**
     * Shows the event and resolves the player's response.
     *
     * @param activeEventParticipant the character who responds to the event, or {@code null} if the campaign has
     *                               nobody suitable. Responses then resolve with a plain 2d6 roll instead of a skill
     *                               or attribute check.
     */
    public RandomEventDialog(Campaign campaign, @Nullable Person activeEventParticipant,
          @Nullable Person passiveEventParticipant, RandomEventData eventData) {
        this.campaign = campaign;
        this.activeEventParticipant = activeEventParticipant;

        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        isUseAgingEffects = campaignOptions.get(CampaignOption.USE_AGE_EFFECTS);
        isUseRandomPersonalities = campaignOptions.get(CampaignOption.USE_RANDOM_PERSONALITIES);

        isClanCampaign = campaign.getPlayerForce().isClanForce();
        today = campaign.getLocalDate();

        populateActiveParticipantSpecialValues(activeEventParticipant, campaignOptions);

        populateHashMaps(eventData);

        resolveDialog(campaign,
              activeEventParticipant,
              passiveEventParticipant,
              eventData);
    }

    private void populateActiveParticipantSpecialValues(Person activeEventParticipant,
          CampaignOptions campaignOptions) {
        boolean edgeEnabled = campaignOptions.get(CampaignOption.USE_EDGE);
        boolean speakerIsReal = activeEventParticipant != null;

        if (speakerIsReal) {
            useEdge = edgeEnabled && activeEventParticipant.getOptions().booleanOption(EDGE_RANDOM_EVENTS);
            personalityModifier = getPersonalityModifier(activeEventParticipant);
        }
    }

    private void resolveDialog(Campaign campaign, @Nullable Person activeEventParticipant,
          @Nullable Person passiveEventParticipant,
          RandomEventData eventData) {
        triggerDialog(campaign, activeEventParticipant, passiveEventParticipant, eventData);

        resolveEvent(useEdge);
        reportActionCheckResults();
    }

    private void triggerDialog(Campaign campaign, @Nullable Person activeEventParticipant,
          @Nullable Person passiveEventParticipant,
          RandomEventData eventData) {
        String eventName = eventData.randomEventType();
        String commanderAddress = getCommanderAddress();

        String inCharacterMessage = getInCharacterMessage(eventName, commanderAddress);
        String outOfCharacterMessage = getOutOfCharacterMessage();
        List<String> options = getOptions(eventData, eventName);

        ImmersiveDialogSimple eventDialog = new ImmersiveDialogSimple(campaign,
              activeEventParticipant,
              passiveEventParticipant,
              inCharacterMessage,
              options,
              outOfCharacterMessage,
              null,
              true);

        choiceIndex = eventDialog.getDialogChoice();
    }

    private int getPersonalityModifier(Person activeEventParticipant) {
        // This polarity inversion is intentional. Positive is a penalty, negative is a bonus
        return -getPersonalityValue(isUseRandomPersonalities,
              activeEventParticipant.getAggression(),
              activeEventParticipant.getAmbition(),
              activeEventParticipant.getGreed(),
              activeEventParticipant.getSocial());
    }

    private void populateHashMaps(RandomEventData event) {
        List<RandomEventResponseEntry> responseEntries = event.responseEntries();
        for (int responseIndex = 0; responseIndex < event.responseEntries().size(); responseIndex++) {
            RandomEventResponseEntry response = responseEntries.get(responseIndex);

            List<TargetRollModifier> externalModifiers = applyExternalModifiers(personalityModifier,
                  response, responseIndex);

            addFollowOnEvent(response.followOnEvent(), responseIndex);

            // Without a participant there's nobody to make a check, so resolveEvent falls back to a plain roll
            if (activeEventParticipant != null) {
                addSkillCheck(response.skillCheckSkill(), externalModifiers, responseIndex);
                addAttributeCheck(response.abilityCheckType(), externalModifiers, responseIndex);
            }
        }
    }

    private void addFollowOnEvent(String eventTypeKey, int responseIndex) {
        if (!StringUtility.isNullOrBlank(eventTypeKey)) {
            followOnEventMap.put(responseIndex, eventTypeKey);
        }
    }

    private int getDifficultyModifier(RandomEventResponseEntry response, int responseIndex) {
        RandomEventResponseQuality quality = response.quality();
        int difficultyModifier = quality.getTargetNumberModifier();

        difficultyMap.put(responseIndex, difficultyModifier);

        return difficultyModifier;
    }

    private void addAttributeCheck(SkillAttribute attribute, List<TargetRollModifier> externalModifiers,
          int responseIndex) {
        // Skill checks take precedence over attribute checks, so don't overwrite one that's already present.
        if (attribute != SkillAttribute.NO_ATTRIBUTE && !actionCheckMap.containsKey(responseIndex)) {
            AttributeCheck attributeCheck = activeEventParticipant.checkAttribute(attribute)
                                                  .withExternalModifiers(externalModifiers);

            actionCheckMap.put(responseIndex, attributeCheck);
        }
    }

    private void addSkillCheck(String skillName, List<TargetRollModifier> externalModifiers,
          int responseIndex) {
        if (!StringUtility.isNullOrBlank(skillName)) {
            SkillCheck skillCheck = activeEventParticipant.checkSkill(skillName,
                        isUseAgingEffects,
                        isClanCampaign,
                        today)
                                          .withExternalModifiers(externalModifiers);

            actionCheckMap.put(responseIndex, skillCheck);
        }
    }

    private List<TargetRollModifier> applyExternalModifiers(int personalityModifier, RandomEventResponseEntry response,
          int responseIndex) {
        List<TargetRollModifier> externalModifiers = new ArrayList<>();
        if (personalityModifier != 0) {
            addModifier("RandomEventDialog.modifier.personality", externalModifiers, personalityModifier);
        }

        int difficultyModifier = getDifficultyModifier(response, responseIndex);
        if (difficultyModifier != 0) {
            addModifier("RandomEventDialog.modifier.difficulty", externalModifiers, difficultyModifier);
        }

        return externalModifiers;
    }

    private static void addModifier(String resourceKey, List<TargetRollModifier> modifierArray, int modifier) {
        String modifierLabel = getTextAt(RESOURCES_RANDOM_EVENT_DIALOG, resourceKey);
        modifierArray.add(new TargetRollModifier(modifier, modifierLabel));
    }

    private static @Nonnull String getOutOfCharacterMessage() {
        return getFormattedTextAt(RESOURCES_RANDOM_EVENT_EFFECTS, RESULT_OOC);
    }

    private List<String> getOptions(RandomEventData event, String eventName) {
        List<String> options = new ArrayList<>();

        List<RandomEventResponseEntry> responseEntries = event.responseEntries();
        for (int responseIndex = 0; responseIndex < responseEntries.size(); responseIndex++) {
            String optionText = getOptionText(eventName, responseIndex);
            options.add(optionText);
        }

        return options;
    }

    private @Nonnull String getOptionText(String eventName, int responseIndex) {
        String resourceKey = RESPONSE_PREFIX + "." + responseIndex + "." + eventName + BUTTON_SUFFIX;
        String optionText = getFormattedTextAt(RESOURCES_RANDOM_EVENT_EFFECTS, resourceKey);

        // The addendum is UI-specific (localized labels, skill/attribute levels rendered for this dialog), so it
        // stays here rather than in the domain check classes; the check type selects the appropriate rendering.
        ActionCheck<?> actionCheck = actionCheckMap.get(responseIndex);
        if (actionCheck instanceof SkillCheck skillCheck) {
            optionText = getSkillAddendum(skillCheck, optionText);
        } else if (actionCheck instanceof AttributeCheck attributeCheck) {
            optionText = getAttributeAddendum(attributeCheck, optionText);
        }

        return optionText;
    }

    private @Nonnull String getAttributeAddendum(AttributeCheck attributeCheck, String optionText) {
        SkillAttribute attribute = attributeCheck.getFirstAttribute();
        String attributeName = attribute.getLabel();
        String attributeLevel = Attributes.getAttributeLevel(activeEventParticipant, attribute);

        optionText = attributeName + " (" + attributeLevel + ")<br>" + optionText;

        return optionText;
    }

    private @Nonnull String getSkillAddendum(SkillCheck skillCheck, String optionText) {
        SkillType skillType = skillCheck.getSkillType();
        String skillName = skillType.getName();

        Skill skill = activeEventParticipant.getSkill(skillName);
        String skillLevelLabel = getTextAt(RESOURCES_RANDOM_EVENT_DIALOG, "RandomEventDialog.skill.unskilled");
        if (skill != null) {
            SkillModifierData skillModifierData = activeEventParticipant.getSkillModifierData(isUseAgingEffects,
                  isClanCampaign,
                  today);
            SkillLevel skillLevel = skill.getSkillLevel(skillModifierData);
            skillLevelLabel = skillLevel.toString();
        }

        optionText = skillName + " (" + skillLevelLabel + ")<br>" + optionText;
        return optionText;
    }

    private static @Nonnull String getInCharacterMessage(String eventName, String commanderAddress) {
        String resourceKey = EVENT_PREFIX + eventName + MESSAGE_SUFFIX;
        return getFormattedTextAt(RESOURCES_RANDOM_EVENT_EFFECTS, resourceKey, commanderAddress);
    }

    private String getCommanderAddress() {
        return campaign.getCommanderAddress();
    }

    public void resolveEvent(boolean useEdge) {
        // Skill checks take precedence over attribute checks; that precedence is applied when the map is populated,
        // so whichever check is present here resolves polymorphically.
        ActionCheck<?> actionCheck = actionCheckMap.get(choiceIndex);

        if (actionCheck != null) {
            String reason = getTextAt(RESOURCES_RANDOM_EVENT_DIALOG, CHECK_REASON_KEY);
            ActionCheckResult result = actionCheck.resolve(useEdge, reason);
            actionCheckResultsText = result.getReport();
            wasSuccessful = result.isSuccess();
            return;
        }

        // Fallback
        int externalModifiers = difficultyMap.get(choiceIndex) + personalityModifier;
        final int RESPONSE_TARGET_NUMBER = 7 + externalModifiers;

        int roll = d6(2);
        wasSuccessful = roll >= RESPONSE_TARGET_NUMBER;
    }

    public void reportActionCheckResults() {
        if (!actionCheckResultsText.isBlank()) {
            campaign.addReport(SKILL_CHECKS, actionCheckResultsText);
        }
    }


    /**
     * Displays a dialog to the player presenting the outcome of their response to a prisoner event.
     *
     * <p>
     * Generates an in-character message based on whether the player's action was successful or a failure, using
     * localized resources and the specific response choice. The dialog presents this message along with an optional
     * event report to provide context or details about the event's resolution.
     * </p>
     *
     * @param event       the {@link RandomEventData} associated with the dialog
     * @param eventReport additional report or commentary to display in the dialog (maybe {@code null})
     *
     * @author Illiani
     * @since 0.50.06
     */
    public void showResolutionDialog(RandomEventData event, String eventReport) {
        String commanderAddress = campaign.getCommanderAddress();

        String suffix = wasSuccessful ? ".success" : ".failure";
        String resourceKey = RESPONSE_PREFIX + '.' + choiceIndex + '.' + event.randomEventType() + suffix;
        String inCharacterMessage = getFormattedTextAt(RESOURCES_RANDOM_EVENT_EFFECTS, resourceKey, commanderAddress);

        new ImmersiveDialogSimple(campaign,
              activeEventParticipant,
              null,
              inCharacterMessage,
              null,
              eventReport,
              null,
              false);
    }
}
