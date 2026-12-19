/*
 * Copyright (C) 2018-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.mission.scenarios.atb;

import static mekhq.campaign.mission.scenarios.AtBDynamicScenarioFactory.*;

import java.util.ArrayList;
import java.util.List;

import megamek.client.bot.princess.CardinalEdge;
import megamek.client.generator.enums.SkillGeneratorType;
import megamek.client.generator.skillGenerators.AbstractSkillGenerator;
import megamek.client.generator.skillGenerators.ModifiedConstantSkillGenerator;
import megamek.common.HitData;
import megamek.common.ToHitData;
import megamek.common.compute.Compute;
import megamek.common.enums.SkillLevel;
import megamek.common.equipment.Mounted;
import megamek.common.options.OptionsConstants;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.enums.DragoonRating;
import mekhq.campaign.force.CombatTeam;
import mekhq.campaign.mission.scenarios.AtBDynamicScenario;
import mekhq.campaign.mission.scenarios.BotForce;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import mekhq.campaign.mission.scenarios.ScenarioObjective;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier.EventTiming;
import mekhq.campaign.personnel.skills.Skills;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;

/**
 * Class that handles the application of scenario modifier actions to AtBDynamicScenarios
 *
 * @author NickAragua
 */
public class AtBScenarioModifierApplicator {
    private static final MMLogger LOGGER = MMLogger.create(AtBScenarioModifierApplicator.class);

    static final int MINIMUM_UNITS_AFTER_REMOVAL = 1;

    /**
     * Adds the given force to the given scenario at the appropriate point in time.
     */
    public static void addForce(Campaign campaign, AtBDynamicScenario scenario, ScenarioForceTemplate forceToApply,
          EventTiming eventTiming) {
        preAddForce(campaign, scenario, forceToApply);

        if (eventTiming == EventTiming.PostForceGeneration) {
            postAddForce(campaign, scenario, forceToApply);
        }
    }

    /**
     * Adds the given force to the scenario after primary forces have been generated.
     *
     * @param campaign        the current campaign
     * @param scenario        the current scenario
     * @param templateToApply the force template to apply to the scenario
     */
    private static void postAddForce(Campaign campaign, AtBDynamicScenario scenario,
          ScenarioForceTemplate templateToApply) {
        int effectiveBV = calculateEffectiveBV(scenario, campaign, false);
        int effectiveUnitCount = calculateEffectiveUnitCount(scenario, campaign, false);
        int deploymentZone = calculateDeploymentZone(templateToApply, scenario, templateToApply.getForceName());

        int weightClass = randomForceWeight();

        LOGGER.info(String.format("++ Generating a force for the %s template ++", templateToApply.getForceName())
                          .toUpperCase());

        generateForce(scenario,
              scenario.getContract(campaign),
              campaign,
              effectiveBV,
              effectiveUnitCount,
              weightClass,
              templateToApply,
              true);

        // the most recently added bot force is the one we just generated
        BotForce generatedBotForce = scenario.getBotForce(scenario.getNumBots() - 1);
        generatedBotForce.setStartingPos(deploymentZone);
        setDeploymentTurns(generatedBotForce, templateToApply, scenario, campaign);
        setDestinationZone(generatedBotForce, templateToApply);

        // at this point, we have to re-translate the scenario objectives
        // since we're adding a force that could potentially go into any of them
        translateTemplateObjectives(scenario, campaign);
        scaleObjectiveTimeLimits(scenario, campaign);
    }

    /**
     * Adds the given force to the scenario template prior to primary force generation.
     */
    private static void preAddForce(Campaign campaign, AtBDynamicScenario scenario,
          ScenarioForceTemplate forceToApply) {
        if (scenario.getTemplate() != null) {
            scenario.getTemplate().getScenarioForces().put(forceToApply.getForceName(), forceToApply);
        }
    }

    /**
     * Worker function that removes the number of units from the specified side.
     *
     * <p>Units are only taken from that side's bot forces that are subject to random removal, and those forces
     * always keep at least one unit between them. Without that floor, a modifier that removes a full lance would wipe
     * out a side that only fielded a lance or fewer in total, leaving the scenario with no opposition.</p>
     *
     * <p>The floor counts only removable units. Forces that are not subject to random removal, such as the mole in a
     * Mole Hunt, are often non-combatant objectives; counting them would let the modifier strip every combat unit
     * (for example the mole's entire bodyguard) while the objective unit alone kept the side "above" the floor.</p>
     */
    public static void removeUnits(AtBDynamicScenario scenario, Campaign campaign, ForceAlignment eventRecipient,
          int unitRemovalCount) {
        // can't do this if we don't have bots
        if (scenario.getNumBots() == 0) {
            return;
        }

        int actualUnitsToRemove = unitRemovalCount;

        if (unitRemovalCount == ScenarioForceTemplate.FIXED_UNIT_SIZE_LANCE) {
            String factionCode;

            if (eventRecipient == ForceAlignment.Allied) {
                factionCode = scenario.getContract(campaign).getEmployerFactionCode();
            } else {
                factionCode = scenario.getContract(campaign).getEnemyFactionCode();
            }

            Faction faction = Factions.getInstance().getFaction(factionCode);
            actualUnitsToRemove = CombatTeam.getStandardFormationSize(faction);
        }

        int recipientTeam = ScenarioForceTemplate.TEAM_IDS.get(eventRecipient.ordinal());

        for (int removalIndex = 0; removalIndex < actualUnitsToRemove; removalIndex++) {
            int removableUnitCount = 0;
            List<BotForce> eligibleForces = new ArrayList<>();

            for (int botIndex = 0; botIndex < scenario.getNumBots(); botIndex++) {
                BotForce botForce = scenario.getBotForce(botIndex);
                if (botForce.getTeam() != recipientTeam) {
                    continue;
                }

                // Only fixed entities can be removed, so forces without any can't give up a unit
                ScenarioForceTemplate template = scenario.getBotForceTemplates().get(botForce);
                if ((template != null) && template.isSubjectToRandomRemoval() &&
                          !botForce.getFixedEntityList().isEmpty()) {
                    eligibleForces.add(botForce);
                    removableUnitCount += botForce.getFixedEntityList().size();
                }
            }

            if (removableUnitCount <= MINIMUM_UNITS_AFTER_REMOVAL) {
                return;
            }

            BotForce botForce = eligibleForces.get(Compute.randomInt(eligibleForces.size()));
            botForce.removeEntity(Compute.randomInt(botForce.getFixedEntityList().size()));
        }
    }

    /**
     * Worker function that inflicts battle damage on all units belonging to the side specified in this modifier. May
     * theoretically result in a crippled or destroyed unit (?)
     */
    public static void inflictBattleDamage(AtBDynamicScenario scenario, Campaign campaign,
          ForceAlignment eventRecipient, int battleDamageIntensity) {
        // now go through all the entities belonging to the recipient currently in the
        // scenario
        // and apply random battle damage
        for (int botIndex = 0; botIndex < scenario.getNumBots(); botIndex++) {
            BotForce bf = scenario.getBotForce(botIndex);
            if (bf.getTeam() == ScenarioForceTemplate.TEAM_IDS.get(eventRecipient.ordinal())) {
                for (Entity en : bf.getFullEntityList(campaign)) {
                    int numClusters = Compute.randomInt(battleDamageIntensity);

                    for (int clusterCount = 0; clusterCount < numClusters; clusterCount++) {
                        HitData hitData = en.rollHitLocation(ToHitData.HIT_NORMAL, Compute.randomInt(4));
                        int resultingArmor = Math.max(1, en.getArmor(hitData) - 5);

                        en.setArmor(resultingArmor, hitData);
                    }
                }
            }
        }
    }

    /**
     * Worker function that expends ammo from all units belonging to the side specified in this modifier.
     */
    public static void expendAmmo(AtBDynamicScenario scenario, Campaign campaign, ForceAlignment eventRecipient,
          int ammoExpenditureIntensity) {
        // now go through all the entities belonging to the recipient currently in the
        // scenario
        // and remove a random amount of ammo from each bin
        for (int botIndex = 0; botIndex < scenario.getNumBots(); botIndex++) {
            BotForce bf = scenario.getBotForce(botIndex);
            if (bf.getTeam() == ScenarioForceTemplate.TEAM_IDS.get(eventRecipient.ordinal())) {
                for (Entity en : bf.getFullEntityList(campaign)) {
                    for (Mounted<?> ammoBin : en.getAmmo()) {
                        int remainingShots = Math.max(0,
                              ammoBin.getUsableShotsLeft() - Compute.randomInt(ammoExpenditureIntensity));
                        ammoBin.setShotsLeft(remainingShots);
                    }
                }
            }
        }
    }

    /**
     * Helper function that re-generates skill levels for all existing units in the scenario
     */
    public static void adjustSkill(AtBDynamicScenario scenario, Campaign campaign, ForceAlignment eventRecipient,
          int skillAdjustment) {
        // We want a non-none Skill Level
        final SkillLevel adjustedSkill = Skills.SKILL_LEVELS[Math.clamp(scenario.getEffectiveOpForSkill()
                                                                              .ordinal() + skillAdjustment,
              SkillLevel.ULTRA_GREEN.ordinal(),
              SkillLevel.LEGENDARY.ordinal())];
        // fire up a skill generator set to the appropriate skill model
        final AbstractSkillGenerator abstractSkillGenerator = new ModifiedConstantSkillGenerator();
        abstractSkillGenerator.setLevel(adjustedSkill);

        if (Factions.getInstance().getFaction(scenario.getContract(campaign).getEnemyFactionCode()).isClan()) {
            abstractSkillGenerator.setType(SkillGeneratorType.CLAN);
        }

        // now go through all the op for entities currently in the scenario
        // and re-generate their
        for (int x = 0; x < scenario.getNumBots(); x++) {
            BotForce bf = scenario.getBotForce(x);
            if (bf.getTeam() == ScenarioForceTemplate.TEAM_IDS.get(eventRecipient.ordinal())) {
                for (Entity en : bf.getFullEntityList(campaign)) {
                    int[] skills = abstractSkillGenerator.generateRandomSkills(en);
                    en.getCrew().setGunnery(skills[0], en.getCrew().getCrewType().getGunnerPos());
                    en.getCrew().setPiloting(skills[1], en.getCrew().getCrewType().getPilotPos());
                }
            }
        }
    }

    /**
     * Worker function that adjusts the scenario's unit quality by the indicated amount, capped between 0 and 5. Only
     * effective for units generated after the adjustment has taken place. Only capable of being applied to op for.
     */
    public static void adjustQuality(AtBDynamicScenario scenario, Campaign c, ForceAlignment eventRecipient,
          int qualityAdjustment) {
        if (eventRecipient != ForceAlignment.Opposing) {
            LOGGER.warn("Can only adjust op for unit quality");
            return;
        }

        int currentQuality = scenario.getContract(c).getEnemyEquipmentRating();

        currentQuality += qualityAdjustment;
        currentQuality = Math.min(DragoonRating.DRAGOON_ASTAR.getRating(), currentQuality);
        currentQuality = Math.max(DragoonRating.DRAGOON_F.getRating(), currentQuality);
        scenario.setEffectiveOpForQuality(currentQuality);
    }

    /**
     * Helper function that sets up an "ambush" for the force added by a scenario modifier. If that force will be on
     * the battlefield at the start of the scenario, some portion of its non-airborne units are declared as "hidden".
     * The force keeps the deployment zone from its own definition. No other force in the scenario is affected.
     * <p>
     * Forces with a destination edge are left alone, as they need to keep moving toward that edge.
     * <p>
     * The force is found by object identity, as the modifier's own template object is the one generated into the
     * scenario. Another force that happens to share its name is not affected.
     *
     * @param scenario    The scenario to process.
     * @param campaign    The current campaign.
     * @param ambushForce The force template added by the scenario modifier.
     */
    public static void setupAmbush(AtBDynamicScenario scenario, Campaign campaign, ScenarioForceTemplate ambushForce) {
        // Prevent Hidden Units from Causing Issues if Disabled
        if (!campaign.getGameOptions().booleanOption(OptionsConstants.ADVANCED_HIDDEN_UNITS)) {
            LOGGER.debug("Skipping ambush for {}: hidden units are disabled", ambushForce.getForceName());
            return;
        }

        if (ambushForce.getArrivalTurn() != 0) {
            LOGGER.debug("Skipping ambush for {}: it arrives on turn {}, not at the start", ambushForce.getForceName(),
                  ambushForce.getArrivalTurn());
            return;
        }

        // Forces with a destination edge (such as convoys) are meant to cross the map. Hidden units never move, so leave
        // these forces out of the ambush.
        if (ambushForce.getDestinationZone() != CardinalEdge.NONE.getIndex()) {
            LOGGER.debug("Skipping ambush for {}: it has destination edge {}", ambushForce.getForceName(),
                  ambushForce.getDestinationZone());
            return;
        }

        int totalHiddenUnits = 0;

        for (BotForce botForce : scenario.getBotForces()) {
            if (scenario.getBotForceTemplates().get(botForce) != ambushForce) {
                continue;
            }

            List<Entity> entities = botForce.getFullEntityList(campaign);
            int maxHiddenUnits = entities.size() / 2;
            int numHiddenUnits = 0;

            for (Entity entity : entities) {
                if (numHiddenUnits >= maxHiddenUnits) {
                    break;
                }

                // to hide, a unit must not be in midair
                if (!entity.isAero() && !entity.hasETypeFlag(Entity.ETYPE_VTOL)) {
                    entity.setHidden(true);
                    numHiddenUnits++;
                }
            }

            totalHiddenUnits += numHiddenUnits;
        }

        LOGGER.debug("Ambush for {}: hid {} unit(s)", ambushForce.getForceName(), totalHiddenUnits);
    }

    /**
     * Worker method that turns all your allies into treacherous enemies Look into a variant of this where some hostiles
     * defect or go rogue?
     *
     * @param scenario  The scenario to process.
     * @param recipient Who's switching sides. Only valid recipient is Allied currently.
     */
    public static void switchSides(AtBDynamicScenario scenario, ForceAlignment recipient) {
        // this operation is only meaningful for the allied forces currently
        if (recipient != ForceAlignment.Allied) {
            return;
        }

        int team = ScenarioForceTemplate.TEAM_IDS.get(recipient.ordinal());
        int oppositeTeam = ScenarioForceTemplate.TEAM_IDS.get(ForceAlignment.Opposing.ordinal());

        for (int x = 0; x < scenario.getNumBots(); x++) {
            BotForce bf = scenario.getBotForce(x);
            if (bf.getTeam() == team) {
                bf.setTeam(oppositeTeam);
            }
        }
    }

    /**
     * Appends the given text to the scenario briefing.
     *
     * @param scenario               The scenario to modify.
     * @param additionalBriefingText The additional briefing text.
     */
    public static void appendScenarioBriefingText(AtBDynamicScenario scenario, String additionalBriefingText) {
        scenario.setDesc(String.format("%s\n\n%s", scenario.getDescription(), additionalBriefingText));
    }

    /**
     * Applies an objective to the scenario.
     */
    public static void applyObjective(AtBDynamicScenario scenario, Campaign campaign, ScenarioObjective objective,
          EventTiming timing) {
        // Only apply objective if it isn't already added
        if (!scenario.getTemplate().scenarioObjectives.contains(objective)) {
            // if we're doing this before force generation, just add the objective for
            // future translation
            scenario.getTemplate().scenarioObjectives.add(objective);

            // if we're doing it after, we have to translate it individually
            if (timing == EventTiming.PostForceGeneration) {
                ScenarioObjective actualObjective = translateTemplateObjective(scenario, campaign, objective);
                scenario.getScenarioObjectives().add(actualObjective);
            }
        }
    }

    /**
     * Applies an additional event, selected from only modifiers that benefit the player or do not benefit the player
     */
    public static void applyExtraEvent(AtBDynamicScenario scenario, boolean goodEvent) {
        scenario.addScenarioModifier(AtBScenarioModifier.getRandomBattleModifier(scenario.getTemplate().mapParameters.getMapLocation(),
              goodEvent));
    }

    /**
     * Applies a flat reduction to the reinforcement arrival times, either of player/allied forces or hostile forces.
     */
    public static void applyReinforcementDelayReduction(AtBDynamicScenario scenario, ForceAlignment recipient,
          int value) {
        if (recipient == ForceAlignment.Allied) {
            scenario.setFriendlyReinforcementDelayReduction(value);
        } else if (recipient == ForceAlignment.Opposing) {
            scenario.setHostileReinforcementDelayReduction(value);
        }
    }
}
