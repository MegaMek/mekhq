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
package mekhq.campaign.mission.scenarios;

import static megamek.common.units.UnitType.AEROSPACE_FIGHTER;
import static mekhq.campaign.mission.scenarios.AtBDynamicScenarioFactory.getPlanetOwnerAlignment;
import static mekhq.campaign.mission.scenarios.AtBDynamicScenarioFactory.getPlanetOwnerFaction;
import static mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment.Allied;
import static mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment.PlanetOwner;
import static mekhq.campaign.mission.scenarios.ScenarioForceTemplate.REINFORCEMENT_TEMPLATE_ID;
import static mekhq.campaign.mission.scenarios.ScenarioForceTemplate.SPECIAL_UNIT_TYPE_ATB_AERO_MIX;

import java.io.PrintWriter;
import java.text.ParseException;
import java.util.*;
import java.util.stream.Collectors;

import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.codeUtilities.MathUtility;
import megamek.common.board.Board;
import megamek.common.enums.SkillLevel;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.enums.DragoonRating;
import mekhq.campaign.force.CombatTeam;
import mekhq.campaign.force.Formation;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceGenerationMethod;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier.EventTiming;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.skills.SkillModifierData;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Unit;
import mekhq.utilities.MHQXMLUtility;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.builder.EqualsBuilder;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Data structure intended to hold data relevant to AtB Dynamic Scenarios (AtB 3.0)
 *
 * @author NickAragua
 */
public class AtBDynamicScenario extends AtBScenario {
    /**
     * Data relevant to an entity that was swapped out in a "player or fixed unit count" force.
     */
    public static class BenchedEntityData {
        public Entity entity;
        public String templateName;
    }

    // by convention, this is the ID specified in the template for the primary player force
    public static final String PRIMARY_PLAYER_FORCE_ID = "Player";

    private static final String PLAYER_UNIT_SWAPS_ELEMENT = "PlayerUnitSwaps";
    private static final String PLAYER_UNIT_SWAP_ELEMENT = "PlayerUnitSwap";
    private static final String PLAYER_UNIT_SWAP_ID_ELEMENT = "UnitID";
    private static final String PLAYER_UNIT_SWAP_TEMPLATE_ELEMENT = "Template";
    private static final String PLAYER_UNIT_SWAP_ENTITY_ELEMENT = "entity";
    private static final String PLAYER_UNIT_TEMPLATES_ELEMENT = "playerUnitTemplates";
    private static final String PLAYER_UNIT_TEMPLATE_ELEMENT = "playerUnitTemplate";
    private static final String PLAYER_UNIT_TEMPLATE_UNIT_ID_ELEMENT = "unitId";
    private static final String PLAYER_UNIT_TEMPLATE_NAME_ELEMENT = "templateName";

    private ScenarioTemplate template; // the template that is being used to generate this scenario

    private double effectivePlayerUnitCountMultiplier;
    private double effectivePlayerBVMultiplier; // Additive multiplier

    private int friendlyReinforcementDelayReduction;
    private List<UUID> friendlyDelayedReinforcements;
    private List<UUID> friendlyInstantReinforcements;
    private int hostileReinforcementDelayReduction;

    // derived fields used for various calculations
    private SkillLevel effectiveOpForSkill;
    private int effectiveOpForQuality;

    // map of player unit external ID to bot unit external ID where the bot unit was swapped out.
    private Map<UUID, BenchedEntityData> playerUnitSwaps;

    // IDs of player forces the player chose to deploy off-board (artillery only) in the deployment wizard.
    private Set<Integer> offBoardForceIDs = new LinkedHashSet<>();

    // IDs of individually deployed player units (auxiliaries) the player chose to deploy off-board (artillery only).
    private Set<UUID> offBoardUnitIDs = new LinkedHashSet<>();

    private boolean finalized;

    // convenient pointers that let us keep data around that would otherwise need reloading
    private transient Map<BotForce, ScenarioForceTemplate> botForceTemplates;
    private transient Map<UUID, ScenarioForceTemplate> botUnitTemplates;
    private transient Map<Integer, ScenarioForceTemplate> playerForceTemplates;
    private transient Map<UUID, ScenarioForceTemplate> playerUnitTemplates;
    private transient List<AtBScenarioModifier> scenarioModifiers;

    private static final MMLogger logger = MMLogger.create(AtBDynamicScenario.class);


    public AtBDynamicScenario() {
        super();

        setTemplate(null);
        setEffectivePlayerUnitCountMultiplier(0.0);
        setEffectivePlayerBVMultiplier(0.0);
        setFriendlyReinforcementDelayReduction(0);
        setFriendlyDelayedReinforcements(new ArrayList<>());
        setFriendlyInstantReinforcements(new ArrayList<>());
        setHostileReinforcementDelayReduction(0);
        setEffectiveOpForSkill(SkillLevel.REGULAR);
        setEffectiveOpForQuality(DragoonRating.DRAGOON_C.getRating());
        setPlayerUnitSwaps(new HashMap<>());
        setFinalized(false);
        setBotForceTemplates(new HashMap<>());
        setBotUnitTemplates(new HashMap<>());
        setPlayerForceTemplates(new HashMap<>());
        setPlayerUnitTemplates(new HashMap<>());
        setScenarioModifiers(new ArrayList<>());
    }

    @Override
    public void addForces(int forceID) {
        super.addForces(forceID);

        // loop through all player-supplied forces in the template, if there is one
        // assign the newly-added force to the first template we find
        if (template != null) {
            for (ScenarioForceTemplate forceTemplate : template.getAllScenarioForces()) {
                if ((forceTemplate.getGenerationMethod() == ForceGenerationMethod.PlayerSupplied.ordinal()) &&
                          !playerForceTemplates.containsValue(forceTemplate)) {
                    playerForceTemplates.put(forceID, forceTemplate);
                    return;
                }
            }
        }

        playerForceTemplates.put(forceID, null);
    }

    /**
     * Add a force to the scenario, explicitly linked to the given template.
     *
     * @param forceID      ID of the force to add.
     * @param templateName Name of the force template.
     */
    public void addForce(int forceID, String templateName) {
        // if we're not supplied a template name, fall back to trying to automatically place the force
        if (StringUtils.isEmpty(templateName)) {
            addForces(forceID);
            return;
        }

        final ScenarioForceTemplate forceTemplate = template.getScenarioForces().get(templateName);
        if (forceTemplate != null) {
            super.addForces(forceID);
            playerForceTemplates.put(forceID, forceTemplate);
        }
    }

    public void addUnit(UUID unitID, String templateName) {
        super.addUnit(unitID);
        ScenarioForceTemplate forceTemplate = template.getScenarioForces().get(templateName);
        playerUnitTemplates.put(unitID, forceTemplate);
        AtBDynamicScenarioFactory.benchAllyUnit(unitID, templateName, this);
    }

    @Override
    public void removeFormation(int fid) {
        super.removeFormation(fid);
        playerForceTemplates.remove(fid);
        offBoardForceIDs.remove(fid);
    }

    /**
     * @return the set of player force IDs the player chose to deploy off-board (artillery only)
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Set<Integer> getOffBoardForceIDs() {
        return offBoardForceIDs;
    }

    public void setOffBoardForceIDs(Set<Integer> offBoardForceIDs) {
        this.offBoardForceIDs = offBoardForceIDs;
    }

    /**
     * @param forceID the player force ID to check
     *
     * @return {@code true} if the player marked this force to deploy off-board
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isForceDeployingOffBoard(int forceID) {
        return offBoardForceIDs.contains(forceID);
    }

    /**
     * Marks (or unmarks) a player force to deploy off-board.
     *
     * @param forceID  the player force ID
     * @param offBoard {@code true} to deploy the force off-board, {@code false} to deploy it on-board
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setForceDeployingOffBoard(int forceID, boolean offBoard) {
        if (offBoard) {
            offBoardForceIDs.add(forceID);
        } else {
            offBoardForceIDs.remove(forceID);
        }
    }

    /**
     * @return the set of individually deployed player unit IDs (auxiliaries) the player chose to deploy off-board
     *       (artillery only)
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Set<UUID> getOffBoardUnitIDs() {
        return offBoardUnitIDs;
    }

    public void setOffBoardUnitIDs(Set<UUID> offBoardUnitIDs) {
        this.offBoardUnitIDs = offBoardUnitIDs;
    }

    /**
     * @param unitID the individually deployed player unit ID to check
     *
     * @return {@code true} if the player marked this unit to deploy off-board
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isUnitDeployingOffBoard(UUID unitID) {
        return offBoardUnitIDs.contains(unitID);
    }

    /**
     * Marks (or unmarks) an individually deployed player unit (an auxiliary) to deploy off-board.
     *
     * @param unitID   the player unit ID
     * @param offBoard {@code true} to deploy the unit off-board, {@code false} to deploy it on-board
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setUnitDeployingOffBoard(UUID unitID, boolean offBoard) {
        if (offBoard) {
            offBoardUnitIDs.add(unitID);
        } else {
            offBoardUnitIDs.remove(unitID);
        }
    }

    @Override
    public void removeUnit(UUID unitID) {
        super.removeUnit(unitID);
        AtBDynamicScenarioFactory.unbenchAttachedAlly(unitID, this);
        playerUnitTemplates.remove(unitID);
        offBoardUnitIDs.remove(unitID);
    }

    /**
     * The Board.START_X constant representing the starting zone for the player's primary force
     */
    @Override
    public int getStartingPos() {
        ScenarioForceTemplate forceTemplate = getDeployedPrimaryForceTemplate();
        if (forceTemplate != null) {
            return forceTemplate.getActualDeploymentZone();
        }

        return super.getStartingPos();
    }

    /**
     * Sets the starting zone for the player's primary force. Once the scenario has been finalized,
     * {@link #getStartingPos()} reports the first force's generated deployment zone, so that zone is changed as well;
     * otherwise a deployment picked in the Customize Scenario dialog would never reach the game.
     */
    @Override
    public void setStartingPos(int start) {
        super.setStartingPos(start);

        ScenarioForceTemplate forceTemplate = getDeployedPrimaryForceTemplate();
        if (forceTemplate != null) {
            forceTemplate.setActualDeploymentZone(start);
        }
    }

    /**
     * @return the player force template linked to the first assigned force, if that template's deployment zone has
     *       been generated (the scenario has been finalized); otherwise {@code null}
     */
    private @Nullable ScenarioForceTemplate getDeployedPrimaryForceTemplate() {
        // If we've assigned at least one force
        // and there's a player force template associated with the first force
        // and that template's deployment zone has been generated (the scenario has been finalized)
        // then that template holds the primary force's deployment zone
        if (getForceIDs().isEmpty()) {
            return null;
        }

        ScenarioForceTemplate forceTemplate = playerForceTemplates.get(getForceIDs().getFirst());
        if ((forceTemplate != null) && (forceTemplate.getActualDeploymentZone() != Board.START_NONE)) {
            return forceTemplate;
        }
        return null;
    }

    /**
     * Horizontal map size. Unlike the AtBScenario, we only perform map size calculations once (once all primary forces
     * are committed), so we don't re-calculate the map size each time.
     */
    @Override
    public int getMapX() {
        return getMapSizeX();
    }

    /**
     * Vertical map size. Unlike the AtBScenario, we only perform map size calculations once (once all primary forces
     * are committed), so we don't re-calculate the map size each time.
     */
    @Override
    public int getMapY() {
        return getMapSizeY();
    }

    @Override
    public void setMapSize(Campaign campaign) {
        AtBDynamicScenarioFactory.setScenarioMapSize(this, campaign);
    }

    /**
     * Adds a bot force to this scenario.
     */
    public void addBotForce(BotForce botForce, ScenarioForceTemplate forceTemplate, Campaign c) {
        botForce.setTemplateName(forceTemplate.getForceName());
        super.addBotForce(botForce, c);
        botForceTemplates.put(botForce, forceTemplate);

        // put all bot units into the external ID lookup.
        for (Entity entity : botForce.getFullEntityList(c)) {
            getExternalIDLookup().put(entity.getExternalIdAsString(), entity);
        }
    }

    /**
     * Removes a bot force from this dynamic scenario, and its associated template as well.
     */
    @Override
    public void removeBotForce(int x) {
        // safety check, just in case
        if ((x >= 0) && (x < getBotForces().size())) {
            BotForce botToRemove = getBotForces().get(x);

            botForceTemplates.remove(botToRemove);
        }

        super.removeBotForce(x);
    }

    public double getEffectivePlayerUnitCountMultiplier() {
        return effectivePlayerUnitCountMultiplier;
    }

    public void setEffectivePlayerUnitCountMultiplier(double multiplier) {
        effectivePlayerUnitCountMultiplier = multiplier;
    }

    public double getEffectivePlayerBVMultiplier() {
        return effectivePlayerBVMultiplier;
    }

    public void setEffectivePlayerBVMultiplier(double multiplier) {
        effectivePlayerBVMultiplier = multiplier;
    }

    public @Nullable ScenarioTemplate getTemplate() {
        return template;
    }

    public void setTemplate(final @Nullable ScenarioTemplate template) {
        this.template = template;
    }

    public Map<Integer, ScenarioForceTemplate> getPlayerForceTemplates() {
        return playerForceTemplates;
    }

    public void setPlayerForceTemplates(Map<Integer, ScenarioForceTemplate> playerForceTemplates) {
        this.playerForceTemplates = playerForceTemplates;
    }

    public Map<UUID, ScenarioForceTemplate> getPlayerUnitTemplates() {
        return playerUnitTemplates;
    }

    public void setPlayerUnitTemplates(Map<UUID, ScenarioForceTemplate> playerUnitTemplates) {
        this.playerUnitTemplates = playerUnitTemplates;
    }

    public Map<BotForce, ScenarioForceTemplate> getBotForceTemplates() {
        return botForceTemplates;
    }

    public void setBotForceTemplates(Map<BotForce, ScenarioForceTemplate> botForceTemplates) {
        this.botForceTemplates = botForceTemplates;
    }

    public Map<UUID, ScenarioForceTemplate> getBotUnitTemplates() {
        return botUnitTemplates;
    }

    public void setBotUnitTemplates(Map<UUID, ScenarioForceTemplate> botUnitTemplates) {
        this.botUnitTemplates = botUnitTemplates;
    }

    public Map<UUID, BenchedEntityData> getPlayerUnitSwaps() {
        return playerUnitSwaps;
    }

    public void setPlayerUnitSwaps(Map<UUID, BenchedEntityData> playerUnitSwaps) {
        this.playerUnitSwaps = playerUnitSwaps;
    }

    public SkillLevel getEffectiveOpForSkill() {
        return effectiveOpForSkill;
    }

    public void setEffectiveOpForSkill(SkillLevel skillLevel) {
        effectiveOpForSkill = skillLevel;
    }

    public int getEffectiveOpForQuality() {
        return effectiveOpForQuality;
    }

    public void setEffectiveOpForQuality(int qualityLevel) {
        effectiveOpForQuality = qualityLevel;
    }

    public List<UUID> getFriendlyDelayedReinforcements() {
        return friendlyDelayedReinforcements;
    }

    public void setFriendlyDelayedReinforcements(final List<UUID> friendlyDelayedReinforcements) {
        this.friendlyDelayedReinforcements = friendlyDelayedReinforcements;
    }

    public List<UUID> getFriendlyInstantReinforcements() {
        return friendlyInstantReinforcements;
    }

    public void setFriendlyInstantReinforcements(final List<UUID> friendlyInstantReinforcements) {
        this.friendlyInstantReinforcements = friendlyInstantReinforcements;
    }

    public int getFriendlyReinforcementDelayReduction() {
        return friendlyReinforcementDelayReduction;
    }

    public void setFriendlyReinforcementDelayReduction(int friendlyReinforcementDelayReduction) {
        this.friendlyReinforcementDelayReduction = friendlyReinforcementDelayReduction;
    }

    public int getHostileReinforcementDelayReduction() {
        return hostileReinforcementDelayReduction;
    }

    public void setHostileReinforcementDelayReduction(int hostileReinforcementDelayReduction) {
        this.hostileReinforcementDelayReduction = hostileReinforcementDelayReduction;
    }

    /**
     * This is used to indicate that player forces have been assigned to this scenario and that
     * AtBDynamicScenarioFactory.finalizeScenario() has been called on this scenario to generate opposing forces and
     * their bots, apply any present scenario modifiers, set up deployment turns, calculate which units belong to which
     * objectives, and many other things.
     * <p>
     * Further "post-force-generation" modifiers can be applied to this scenario, but calling finalizeScenario() on it
     * again will lead to "unsupported" behavior.
     * <p>
     * Can be called as a shorthand way of telling "is this scenario ready to play".
     */
    public boolean isFinalized() {
        return finalized;
    }

    public void setFinalized(boolean finalized) {
        this.finalized = finalized;
    }

    /**
     * A list of all the force IDs associated with pre-defined scenario templates
     */
    public List<Integer> getPlayerTemplateForceIDs() {
        List<Integer> retVal = new ArrayList<>();

        for (int forceID : getForceIDs()) {
            if (getPlayerForceTemplates().containsKey(forceID)) {
                retVal.add(forceID);
            }
        }

        return retVal;
    }

    /**
     * Convenience method that returns the commander of the first force assigned to this scenario.
     *
     */
    public Person getLanceCommander(Campaign campaign) {
        CombatTeam combatTeam = getPrimaryCombatTeam(campaign.getPlayerForce().getCombatTeamsAsMap(campaign));
        if (combatTeam == null) {
            return null; // if we don't have forces, just a bunch of units, then get the highest-ranked?
        }

        combatTeam.refreshCommander(campaign);
        return combatTeam.getCommander(campaign);
    }

    private @Nullable CombatTeam getPrimaryCombatTeam(Hashtable<Integer, CombatTeam> combatTeamHashtable) {
        if (getForceIDs().isEmpty()) {
            return null;
        }

        return combatTeamHashtable.get(getForceIDs().getFirst());
    }

    /**
     * Convenience method to return the int value of the lance commander's skill in the specified area. Encapsulates a
     * fairly obnoxious number of null checks and other safety code.
     *
     * @param skillType The type of skill to check
     * @param campaign  The campaign the lance commander is a part of
     *
     * @return The skill level. SKILL_NONE (0) if not present.
     */
    public int getLanceCommanderSkill(String skillType, Campaign campaign) {
        Person commander = getLanceCommander(campaign);
        int skillValue = SkillType.SKILL_NONE;

        if ((commander != null) &&
                  commander.hasSkill(skillType)) {
            SkillModifierData skillModifierData = commander.getSkillModifierData(campaign.getCampaignOptions()
                                                                                       .get(CampaignOption.USE_AGE_EFFECTS),
                  campaign.getPlayerForce().isClanForce(), campaign.getLocalDate());
            skillValue = commander.getSkill(skillType).getTotalSkillLevel(skillModifierData);
        }

        return skillValue;
    }

    public void setScenarioModifiers(List<AtBScenarioModifier> scenarioModifiers) {
        this.scenarioModifiers = new ArrayList<>();
        Collections.copy(this.scenarioModifiers, scenarioModifiers);
    }

    public List<AtBScenarioModifier> getScenarioModifiers() {
        return scenarioModifiers;
    }

    public enum ModifierAddition {
        ADDED, SKILL_SKIPPED, SKILL_CONFLICT, NOT_APPLICABLE;

        public boolean wasAdded() {
            return (this == ADDED) || (this == SKILL_SKIPPED);
        }
    }

    public boolean canAddModifierFromEditor(AtBScenarioModifier modifier) {
        if (isFinalized() || (getNumBots() > 0)) {
            return modifier.getEventTiming() == EventTiming.PostForceGeneration;
        }
        // Skill adjustments can be queued now, but must wait for the crews to exist.
        return (modifier.getEventTiming() == EventTiming.PreForceGeneration)
                     || ((modifier.getEventTiming() == EventTiming.PostForceGeneration)
                               && (modifier.getSkillAdjustment() != null));
    }

    /** Queue an editor selection or, if the forces already exist, apply only the newly added events. */
    public ModifierAddition addModifierFromEditor(AtBScenarioModifier modifier, Campaign campaign) {
        boolean applyNow = isFinalized() || (getNumBots() > 0);
        boolean terrainKnown = applyNow || (getTerrainType() != null);
        if (!canAddModifierFromEditor(modifier) || (terrainKnown && !modifier.appliesToScenarioTerrain(this))) {
            return ModifierAddition.NOT_APPLICABLE;
        }
        int firstNewModifier = scenarioModifiers.size();
        ModifierAddition result = queueScenarioModifier(modifier, terrainKnown);
        if (result.wasAdded() && applyNow) {
            applyModifiersFrom(firstNewModifier, campaign, EventTiming.PostForceGeneration);
        }
        return result;
    }

    void applyModifiersFrom(int first, Campaign campaign, EventTiming when) {
        // Earlier events still claim their teams, but must not run again when the GM adds a modifier.
        int end = scenarioModifiers.size();
        for (int index = first; index < end; index++) {
            AtBScenarioModifier modifier = scenarioModifiers.get(index);
            modifier.processModifier(this, campaign, when, hasEarlierSkillAdjustment(modifier, index, true));
        }
    }

    private boolean hasEarlierSkillAdjustment(AtBScenarioModifier modifier, int before, boolean terrainKnown) {
        Integer team = modifier.getSkillAdjustmentTeam();
        if (team == null) {
            return false;
        }
        for (int index = 0; index < before; index++) {
            AtBScenarioModifier existing = scenarioModifiers.get(index);
            if (!team.equals(existing.getSkillAdjustmentTeam())) {
                continue;
            }
            // StratCon may still replace the terrain while modifiers are being queued.
            if (!existing.hasTerrainRestriction() || (terrainKnown && existing.appliesToScenarioTerrain(this))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Adds a scenario modifier and any linked modifiers to this scenario, provided that the modifier exists and can be
     * applied to the scenario. The first applicable skill adjustment for each team takes precedence.
     *
     * @return whether the modifier was added
     */
    public boolean addScenarioModifier(@Nullable AtBScenarioModifier modifier) {
        return queueScenarioModifier(modifier, false).wasAdded();
    }

    private ModifierAddition queueScenarioModifier(@Nullable AtBScenarioModifier modifier, boolean terrainKnown) {
        if (modifier == null) {
            return ModifierAddition.NOT_APPLICABLE;
        }

        // the default is that this modifier is allowed to apply to any map
        if ((modifier.getAllowedMapLocations() != null) && !modifier.getAllowedMapLocations().isEmpty() &&
                  ((getTemplate() == null) ||
                        !modifier.getAllowedMapLocations().contains(getTemplate().mapParameters.getMapLocation()))) {
            return ModifierAddition.NOT_APPLICABLE;
        }

        ModifierAddition result = ModifierAddition.ADDED;
        if (hasEarlierSkillAdjustment(modifier, scenarioModifiers.size(), terrainKnown)) {
            if (!modifier.hasNonSkillEffects()) {
                return ModifierAddition.SKILL_CONFLICT;
            }
            result = ModifierAddition.SKILL_SKIPPED;
        }

        scenarioModifiers.add(modifier);

        for (String modifierKey : modifier.getLinkedModifiers().keySet()) {
            AtBScenarioModifier subMod = AtBScenarioModifier.getScenarioModifier(modifierKey);

            // if the modifier exists and has not already been added (to avoid infinite loops, as it's possible to define those in data)
            if ((subMod != null) && !alreadyHasModifier(subMod)) {
                // set the briefing text of the alternate modifier to the 'alternate' text supplied here
                subMod.setAdditionalBriefingText(modifier.getLinkedModifiers().get(modifierKey));
                queueScenarioModifier(subMod, terrainKnown);
            }
        }
        return result;
    }

    /**
     * Check if the modifier list already has a modifier with the given modifier's name.
     */
    public boolean alreadyHasModifier(AtBScenarioModifier modifier) {
        for (AtBScenarioModifier existingModifier : scenarioModifiers) {
            if (Objects.equals(existingModifier.getModifierName(), modifier.getModifierName())) {
                return true;
            }
        }

        return false;
    }

    @Override
    public int getScenarioType() {
        return DYNAMIC;
    }

    @Override
    public String getDesc() {
        return getScenarioTypeDescription();
    }

    @Override
    public String getScenarioTypeDescription() {
        return (getTemplate() != null) && (getTemplate().name != null) && !getTemplate().name.isBlank() ?
                     getTemplate().name : "Dynamic Scenario";
    }

    @Override
    public String getResourceKey() {
        return null;
    }

    @Override
    protected void writeToXMLEnd(final PrintWriter pw, int indent) {
        // if we have a scenario template and haven't played the scenario out yet, serialize the template
        // in its current state
        if ((getTemplate() != null) && getStatus().isCurrent()) {
            getTemplate().Serialize(pw);

            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "effectivePlayerUnitCountMultiplier",
                  getEffectivePlayerUnitCountMultiplier());
            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "effectivePlayerBVMultiplier",
                  getEffectivePlayerBVMultiplier());
            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "friendlyReinforcementDelayReduction",
                  getFriendlyReinforcementDelayReduction());
            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "friendlyDelayedReinforcements",
                  getFriendlyDelayedReinforcements());
            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "friendlyInstantReinforcements",
                  getFriendlyInstantReinforcements());
            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "hostileReinforcementDelayReduction",
                  getHostileReinforcementDelayReduction());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "effectiveOpForSkill", getEffectiveOpForSkill().name());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "effectiveOpForQuality", getEffectiveOpForQuality());

            if (!playerUnitSwaps.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, PLAYER_UNIT_SWAPS_ELEMENT);

                // note: if you update the order in which data is stored here or anything else about it
                // double-check loadFieldsFromXmlNode
                for (UUID unitID : playerUnitSwaps.keySet()) {
                    MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, PLAYER_UNIT_SWAP_ELEMENT);
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, PLAYER_UNIT_SWAP_ID_ELEMENT, unitID);

                    BenchedEntityData benchedEntityData = playerUnitSwaps.get(unitID);
                    MHQXMLUtility.writeSimpleXMLTag(pw,
                          indent,
                          PLAYER_UNIT_SWAP_TEMPLATE_ELEMENT,
                          benchedEntityData.templateName);
                    pw.println(MHQXMLUtility.writeEntityToXmlString(benchedEntityData.entity,
                          indent,
                          Collections.emptyList()));
                    MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, PLAYER_UNIT_SWAP_ELEMENT);
                }

                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, PLAYER_UNIT_SWAPS_ELEMENT);
            }
            writePlayerUnitTemplates(pw, indent);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "finalized", isFinalized());

            if (!offBoardForceIDs.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "offBoardForceIDs",
                      offBoardForceIDs.stream().map(String::valueOf).collect(Collectors.joining(",")));
            }

            if (!offBoardUnitIDs.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "offBoardUnitIDs",
                      offBoardUnitIDs.stream().map(UUID::toString).collect(Collectors.joining(",")));
            }
        }

        super.writeToXMLEnd(pw, indent);
    }

    /**
     * Writes the template each individually deployed unit is linked to. Individual units (auxiliary/leadership,
     * utility, and hand-assigned units) rejoin the scenario on load without a template, unlike formations, which are
     * re-linked by {@link #addForces(int)}. Without this they lose their deployment zone and arrival turn on reload.
     */
    private void writePlayerUnitTemplates(final PrintWriter printWriter, int indent) {
        List<Map.Entry<UUID, ScenarioForceTemplate>> linkedUnits = new ArrayList<>();
        for (Map.Entry<UUID, ScenarioForceTemplate> entry : playerUnitTemplates.entrySet()) {
            if ((entry.getValue() != null) && containsPlayerUnit(entry.getKey())) {
                linkedUnits.add(entry);
            }
        }

        if (linkedUnits.isEmpty()) {
            return;
        }

        MHQXMLUtility.writeSimpleXMLOpenTag(printWriter, indent++, PLAYER_UNIT_TEMPLATES_ELEMENT);
        for (Map.Entry<UUID, ScenarioForceTemplate> entry : linkedUnits) {
            MHQXMLUtility.writeSimpleXMLOpenTag(printWriter, indent++, PLAYER_UNIT_TEMPLATE_ELEMENT);
            MHQXMLUtility.writeSimpleXMLTag(printWriter, indent, PLAYER_UNIT_TEMPLATE_UNIT_ID_ELEMENT, entry.getKey());
            MHQXMLUtility.writeSimpleXMLTag(printWriter,
                  indent,
                  PLAYER_UNIT_TEMPLATE_NAME_ELEMENT,
                  entry.getValue().getForceName());
            MHQXMLUtility.writeSimpleXMLCloseTag(printWriter, --indent, PLAYER_UNIT_TEMPLATE_ELEMENT);
        }
        MHQXMLUtility.writeSimpleXMLCloseTag(printWriter, --indent, PLAYER_UNIT_TEMPLATES_ELEMENT);
    }

    /**
     * Reads the unit-to-template names written by {@link #writePlayerUnitTemplates(PrintWriter, int)}.
     *
     * @param templatesNode      the {@value #PLAYER_UNIT_TEMPLATES_ELEMENT} node
     * @param savedTemplateNames receives each unit ID and the name of the template it was linked to
     */
    private void loadPlayerUnitTemplateNames(Node templatesNode, Map<UUID, String> savedTemplateNames) {
        NodeList templateNodes = templatesNode.getChildNodes();
        for (int templateIndex = 0; templateIndex < templateNodes.getLength(); templateIndex++) {
            Node templateNode = templateNodes.item(templateIndex);
            if (!templateNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_TEMPLATE_ELEMENT)) {
                continue;
            }

            UUID unitId = null;
            String templateName = null;
            NodeList fieldNodes = templateNode.getChildNodes();
            for (int fieldIndex = 0; fieldIndex < fieldNodes.getLength(); fieldIndex++) {
                Node fieldNode = fieldNodes.item(fieldIndex);
                if (fieldNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_TEMPLATE_UNIT_ID_ELEMENT)) {
                    try {
                        unitId = UUID.fromString(fieldNode.getTextContent().trim());
                    } catch (IllegalArgumentException exception) {
                        logger.warn("Skipping unreadable unit ID '{}' in the unit templates of scenario {}",
                              fieldNode.getTextContent().trim(), getName());
                    }
                } else if (fieldNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_TEMPLATE_NAME_ELEMENT)) {
                    templateName = fieldNode.getTextContent().trim();
                }
            }

            if ((unitId != null) && !StringUtils.isBlank(templateName)) {
                savedTemplateNames.put(unitId, templateName);
            }
        }
    }

    /**
     * Re-links each individually deployed unit to its saved template. Runs once the whole scenario node has been read,
     * so the scenario template is in place whatever order the elements were written in.
     */
    private void restorePlayerUnitTemplates(Map<UUID, String> savedTemplateNames) {
        if (savedTemplateNames.isEmpty() || (getTemplate() == null)) {
            return;
        }

        for (Map.Entry<UUID, String> entry : savedTemplateNames.entrySet()) {
            ScenarioForceTemplate forceTemplate = getTemplate().getScenarioForces().get(entry.getValue());
            if (forceTemplate == null) {
                logger.warn("Unit {} in scenario {} was linked to template '{}', which the scenario no longer has",
                      entry.getKey(), getName(), entry.getValue());
                continue;
            }
            playerUnitTemplates.put(entry.getKey(), forceTemplate);
        }
    }

    @Override
    protected void loadFieldsFromXmlNode(final Node scenarioNode, final Version version, final Campaign campaign)
          throws ParseException {
        NodeList childNodes = scenarioNode.getChildNodes();
        Map<UUID, String> savedUnitTemplateNames = new HashMap<>();

        for (int childIndex = 0; childIndex < childNodes.getLength(); childIndex++) {
            Node childNode = childNodes.item(childIndex);

            if (childNode.getNodeName().equalsIgnoreCase(ScenarioTemplate.ROOT_XML_ELEMENT_NAME)) {
                setTemplate(ScenarioTemplate.Deserialize(childNode));
            } else if (childNode.getNodeName().equalsIgnoreCase("effectivePlayerUnitCountMultiplier")) {
                setEffectivePlayerUnitCountMultiplier(MathUtility.parseDouble(childNode.getTextContent().trim()));
            } else if (childNode.getNodeName().equalsIgnoreCase("effectivePlayerBVMultiplier")) {
                setEffectivePlayerBVMultiplier(MathUtility.parseDouble(childNode.getTextContent().trim()));
            } else if (childNode.getNodeName().equalsIgnoreCase("friendlyReinforcementDelayReduction")) {
                setFriendlyReinforcementDelayReduction(MathUtility.parseInt(childNode.getTextContent().trim()));
            } else if (childNode.getNodeName().equalsIgnoreCase("friendlyDelayedReinforcements")) {
                String[] values = childNode.getTextContent().split(",");
                for (String value : values) {
                    getFriendlyDelayedReinforcements().add(UUID.fromString(value));
                }
            } else if (childNode.getNodeName().equalsIgnoreCase("friendlyInstantReinforcements")) {
                String[] values = childNode.getTextContent().split(",");
                for (String value : values) {
                    getFriendlyInstantReinforcements().add(UUID.fromString(value));
                }
            } else if (childNode.getNodeName().equalsIgnoreCase("hostileReinforcementDelayReduction")) {
                setHostileReinforcementDelayReduction(MathUtility.parseInt(childNode.getTextContent().trim()));
            } else if (childNode.getNodeName().equalsIgnoreCase("effectiveOpForSkill")) {
                setEffectiveOpForSkill(SkillLevel.valueOf(childNode.getTextContent().trim()));
            } else if (childNode.getNodeName().equalsIgnoreCase("effectiveOpForQuality")) {
                setEffectiveOpForQuality(MathUtility.parseInt(childNode.getTextContent().trim()));
            } else if (childNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_SWAPS_ELEMENT)) {
                for (int swapsIndex = 0; swapsIndex < childNode.getChildNodes().getLength(); swapsIndex++) {
                    Node swapNode = childNode.getChildNodes().item(swapsIndex);

                    if (swapNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_SWAP_ELEMENT)) {
                        BenchedEntityData benchedEntityData = new BenchedEntityData();
                        UUID playerUnitID = null;

                        for (int swapIndex = 0; swapIndex < swapNode.getChildNodes().getLength(); swapIndex++) {
                            Node dataNode = swapNode.getChildNodes().item(swapIndex);

                            if (dataNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_SWAP_ID_ELEMENT)) {
                                playerUnitID = UUID.fromString(dataNode.getTextContent());
                            } else if (dataNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_SWAP_TEMPLATE_ELEMENT)) {
                                benchedEntityData.templateName = dataNode.getTextContent();
                            } else if (dataNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_SWAP_ENTITY_ELEMENT)) {
                                benchedEntityData.entity = MHQXMLUtility.parseSingleEntityMul((Element) dataNode,
                                      campaign);
                            }
                        }

                        playerUnitSwaps.put(playerUnitID, benchedEntityData);
                    }
                }
            } else if (childNode.getNodeName().equalsIgnoreCase(PLAYER_UNIT_TEMPLATES_ELEMENT)) {
                loadPlayerUnitTemplateNames(childNode, savedUnitTemplateNames);
            } else if (childNode.getNodeName().equalsIgnoreCase("finalized")) {
                setFinalized(Boolean.parseBoolean(childNode.getTextContent().trim()));
            } else if (childNode.getNodeName().equalsIgnoreCase("offBoardForceIDs")) {
                loadOffBoardForceIDs(childNode.getTextContent());
            } else if (childNode.getNodeName().equalsIgnoreCase("offBoardUnitIDs")) {
                loadOffBoardUnitIDs(childNode.getTextContent());
            }
        }

        restorePlayerUnitTemplates(savedUnitTemplateNames);

        super.loadFieldsFromXmlNode(scenarioNode, version, campaign);
    }

    @Override
    protected void afterLoadFromXml(final Version version) {
        super.afterLoadFromXml(version);
        if (version.isLowerThan(new Version("0.51.02"))) {
            restoreFixedTimeLimitsFromTemplate();
        }
        if (template != null && version.isLowerThan(new Version("0.51.02.4"))) {
            restoreMixedSpaceReinforcements();
        }
    }

    /**
     * Old saves don't mark generated slots. Only repair the two stock mixed space scenarios and require the
     * entire old default to match, apart from the zone rolled during deployment.
     */
    private void restoreMixedSpaceReinforcements() {
        boolean stockScenario = "Space - Intercept".equals(template.name)
                                      || "Space Reinforcements Intercepted".equals(template.name);
        if (!stockScenario || !template.usesMixedSpaceForces()) {
            return;
        }

        ScenarioForceTemplate saved = template.getScenarioForces().get(REINFORCEMENT_TEMPLATE_ID);
        if (saved == null || template.getAllPlayerReinforcementForces().size() != 1) {
            return;
        }

        ScenarioForceTemplate legacy = ScenarioForceTemplate.getDefaultReinforcementsTemplate();
        legacy.setAllowedUnitType(AEROSPACE_FIGHTER);
        legacy.setActualDeploymentZone(saved.getActualDeploymentZone());
        if (EqualsBuilder.reflectionEquals(legacy, saved)) {
            saved.setAllowedUnitType(SPECIAL_UNIT_TYPE_ATB_AERO_MIX);
        }
    }

    /**
     * Older versions overwrote every objective's time limit with the 6-turn default when the scenario was finalized,
     * including objectives whose template gives a fixed time limit. This puts the template's fixed time limit back on
     * any such objective that was left at the default.
     *
     * <p>Each scenario objective is matched to an unused template objective with the same criterion, amount and
     * at most/at least direction.</p>
     *
     * <p>This is a one-time repair for saves written before the fix, so it only runs for those saves. An objective
     * left at exactly 6 turns can't be told apart from one a GM deliberately set to 6, so running it on every load
     * would undo such edits.</p>
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void restoreFixedTimeLimitsFromTemplate() {
        final int overwrittenTimeLimit = 6;
        ScenarioTemplate scenarioTemplate = getTemplate();
        if (scenarioTemplate == null) {
            return;
        }

        List<ScenarioObjective> unmatchedTemplateObjectives = new ArrayList<>(scenarioTemplate.scenarioObjectives);
        for (ScenarioObjective scenarioObjective : getScenarioObjectives()) {
            if ((scenarioObjective == null) ||
                      (scenarioObjective.getTimeLimitType() != ScenarioObjective.TimeLimitType.Fixed)) {
                continue;
            }

            ScenarioObjective matchingTemplateObjective = null;
            for (ScenarioObjective templateObjective : unmatchedTemplateObjectives) {
                if ((templateObjective != null) &&
                          (templateObjective.getTimeLimitType() == ScenarioObjective.TimeLimitType.Fixed) &&
                          (templateObjective.getObjectiveCriterion() == scenarioObjective.getObjectiveCriterion()) &&
                          (templateObjective.getPercentage() == scenarioObjective.getPercentage()) &&
                          Objects.equals(templateObjective.getFixedAmount(), scenarioObjective.getFixedAmount()) &&
                          (templateObjective.isTimeLimitAtMost() == scenarioObjective.isTimeLimitAtMost())) {
                    matchingTemplateObjective = templateObjective;
                    break;
                }
            }

            if (matchingTemplateObjective == null) {
                continue;
            }
            unmatchedTemplateObjectives.remove(matchingTemplateObjective);

            Integer templateTimeLimit = matchingTemplateObjective.getTimeLimit();
            Integer scenarioTimeLimit = scenarioObjective.getTimeLimit();
            if ((templateTimeLimit != null) && (scenarioTimeLimit != null) &&
                      (scenarioTimeLimit == overwrittenTimeLimit) && (templateTimeLimit != overwrittenTimeLimit)) {
                logger.info("Restoring fixed time limit of {} turns (was {}) on an objective in scenario {}",
                      templateTimeLimit, scenarioTimeLimit, getName());
                scenarioObjective.setTimeLimit(templateTimeLimit);
            }
        }
    }

    /**
     * Restores the off-board force IDs from their saved comma-separated form. A value that is not a number is logged
     * and skipped, so a hand-edited or corrupted save neither aborts the scenario load nor marks force {@code 0} (the
     * whole player TOE) as deploying off-board.
     *
     * @param content the tag text, for example {@code "3,7"}; blank entries are ignored
     */
    private void loadOffBoardForceIDs(String content) {
        for (String value : content.split(",")) {
            String trimmedValue = value.trim();
            if (trimmedValue.isBlank()) {
                continue;
            }
            try {
                offBoardForceIDs.add(Integer.parseInt(trimmedValue));
            } catch (NumberFormatException exception) {
                logger.warn("Skipping unreadable off-board force ID '{}' while loading scenario {}",
                      trimmedValue, getName());
            }
        }
    }

    /**
     * Restores the off-board unit IDs from their saved comma-separated form. A value that is not a valid UUID is logged
     * and skipped, so a hand-edited or corrupted save does not abort the scenario load.
     *
     * @param content the tag text, a comma-separated list of unit UUIDs; blank entries are ignored
     */
    private void loadOffBoardUnitIDs(String content) {
        for (String value : content.split(",")) {
            String trimmedValue = value.trim();
            if (trimmedValue.isBlank()) {
                continue;
            }
            try {
                offBoardUnitIDs.add(UUID.fromString(trimmedValue));
            } catch (IllegalArgumentException exception) {
                logger.warn("Skipping unreadable off-board unit ID '{}' while loading scenario {}",
                      trimmedValue, getName());
            }
        }
    }

    @Override
    public void refresh(Campaign campaign) {

    }

    @Override
    public void clearAllFormationsAndPersonnel(Campaign campaign) {
        playerUnitTemplates.clear();
        playerForceTemplates.clear();
        // The off-board choices belong to the deployment being cleared; leaving them would carry a stale choice into
        // the next deployment of the same force or unit.
        offBoardForceIDs.clear();
        offBoardUnitIDs.clear();
        super.clearAllFormationsAndPersonnel(campaign);
    }

    /**
     * Derives the "who controls the battlefield" line shown in the scenario briefing directly from the template's
     * {@link ScenarioTemplate.BattlefieldControlType}, so template authors no longer have to state it by hand in the
     * briefing text. {@code UNDEFINED} (or a missing template) yields an empty string, matching the prior behavior of
     * showing nothing.
     */
    @Override
    public String getBattlefieldControlDescription() {
        ScenarioTemplate template = getTemplate();
        ScenarioTemplate.BattlefieldControlType battlefieldControl = (template != null) ?
                                                                           template.getBattlefieldControl() :
                                                                           ScenarioTemplate.BattlefieldControlType.UNDEFINED;
        if (battlefieldControl == null) {
            battlefieldControl = ScenarioTemplate.BattlefieldControlType.UNDEFINED;
        }

        return switch (battlefieldControl) {
            case VICTOR -> getResourceBundle().getString("battleDetails.common.winnerControlsBattlefield");
            case PLAYER -> getResourceBundle().getString("battleDetails.common.playerControlsBattlefield");
            case ENEMY -> getResourceBundle().getString("battleDetails.common.enemyControlsBattlefield");
            case UNDEFINED -> "";
        };
    }

    /**
     * Returns the total battle value (BV) either for allied forces or opposing forces in a given contract campaign, as
     * per the parameter {@code isAllied}.
     * <p>
     * If {@code isAllied} is {@code true}, the method calculates the total BV for the allied forces inclusive of player
     * forces. If {@code isAllied} is {@code false}, the total BV for opposing forces is calculated.
     * <p>
     * The calculation is done based on Bot forces attributed to each side. In the case of PlanetOwner, the alignment of
     * the owner faction is considered to determine the ownership of Bot forces.
     *
     * @param campaign The campaign in which the forces are participating.
     * @param isAllied A boolean value indicating whether to calculate the total BV for allied forces (if true) or
     *                 opposing forces (if false).
     *
     * @return The total battle value (BV) either for the allied forces or opposing forces, as specified by the
     *       parameter isAllied.
     */
    public int getTeamTotalBattleValue(Campaign campaign, boolean isAllied) {
        AbstractContract contract = getContract(campaign);
        int totalBattleValue = 0;

        for (BotForce botForce : getBotForces()) {
            int battleValue = botForce.getTotalBV(campaign);

            int team = botForce.getTeam();

            if (team == PlanetOwner.ordinal()) {
                String planetOwnerFaction = getPlanetOwnerFaction(contract, campaign.getLocalDate());
                ForceAlignment forceAlignment = getPlanetOwnerAlignment(contract,
                      planetOwnerFaction,
                      campaign.getLocalDate());
                team = forceAlignment.ordinal();
            }

            if (team <= Allied.ordinal()) {
                if (isAllied) {
                    totalBattleValue += battleValue;
                }
            } else if (!isAllied) {
                totalBattleValue += battleValue;
            }
        }

        if (isAllied) {
            Formation playerForces = this.getForces(campaign);

            for (UUID unitID : playerForces.getAllUnits(false)) {
                try {
                    Unit unit = campaign.getUnit(unitID);
                    Entity entity = unit.getEntity();

                    totalBattleValue += entity.calculateBattleValue();
                } catch (Exception ex) {
                    logger.warn(ex.getMessage(), ex);
                }
            }
        }

        return totalBattleValue;
    }
}
