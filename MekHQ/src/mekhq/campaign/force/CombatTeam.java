/*
 * Copyright (c) 2011 - Carl Spain. All rights reserved.
 * Copyright (C) 2014-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.force;

import static megamek.common.units.Entity.ETYPE_AEROSPACE_FIGHTER;
import static megamek.common.units.Entity.ETYPE_MEK;
import static megamek.common.units.Entity.ETYPE_PROTOMEK;
import static megamek.common.units.Entity.ETYPE_TANK;
import static megamek.common.units.EntityWeightClass.WEIGHT_ULTRA_LIGHT;
import static mekhq.campaign.force.Formation.COMBAT_TEAM_OVERRIDE_NONE;
import static mekhq.campaign.force.Formation.COMBAT_TEAM_OVERRIDE_TRUE;
import static mekhq.campaign.force.FormationLevel.LANCE;
import static mekhq.campaign.force.FormationType.STANDARD;

import java.io.PrintWriter;
import java.time.LocalDate;
import java.util.Hashtable;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import jakarta.annotation.Nullable;
import megamek.common.compute.Compute;
import megamek.common.units.Entity;
import megamek.common.units.EntityWeightClass;
import megamek.common.units.Infantry;
import megamek.common.units.UnitType;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.OrganizationChangedEvent;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.AtBScenario;
import mekhq.campaign.mission.utilities.CombatRole;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Faction;
import mekhq.utilities.EntityUtilities;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Used by Against the Bot &amp; StratCon to track additional information about each formation on the TO&amp;E that has
 * at least one unit assigned. Extra info includes whether the formation counts as a Combat Team eligible for assignment
 * to a scenario role and what the assignment is on which contract.
 *
 * @author Neoancient
 */
public class CombatTeam {
    private static final MMLogger LOGGER = MMLogger.create(CombatTeam.class);

    public static final int LANCE_SIZE = 4;
    public static final int STAR_SIZE = 5;
    public static final int LEVEL_II_SIZE = 6;

    /** Indicates a lance has no assigned mission */
    @jakarta.annotation.Nullable
    public static final UUID NO_MISSION = null;

    private int formationId;
    private UUID missionId;
    private CombatRole role = CombatRole.RESERVE;
    private UUID commanderId;

    /**
     * Determines the standard size for a given faction. The size varies depending on whether the faction is a Clan,
     * ComStar/WoB, or others (Inner Sphere). This overloaded method defaults to Lance/Star/Level II
     *
     * @param faction The {@link Faction} object for which the standard formation size is to be calculated.
     *
     * @return The standard formation size, at the provided formation level, for the provided faction
     */
    public static int getStandardFormationSize(Faction faction) {
        return getStandardFormationSize(faction, LANCE.getDepth());
    }

    /**
     * Determines the standard size for a given faction. The size varies depending on whether the faction is
     * ComStar/WoB, or others (Inner Sphere, Clan, etc.).
     *
     * @param faction             The {@link Faction} object for which the standard formation size is to be calculated.
     * @param formationLevelDepth The {@link FormationLevel} {@code Depth} from which the standard formation size is to
     *                            be calculated.
     *
     * @return The standard formation size, at the provided formation level, for the provided faction
     */
    public static int getStandardFormationSize(Faction faction, int formationLevelDepth) {
        int multiplier = faction.isComStar() ? 6 : 3;
        int base = faction.getFormationBaseSize();

        return (int) (base * Math.pow(multiplier, formationLevelDepth - 1));
    }

    /**
     * Default constructor
     */
    public CombatTeam() {
    }

    public CombatTeam(int formationId, Campaign campaign) {
        this.formationId = formationId;

        Formation formation = campaign.getPlayerForce().getFormation(formationId);
        role = formation != null ? formation.getCombatRoleInMemory() : CombatRole.FRONTLINE;

        missionId = null;
        for (AbstractContract contract : campaign.getActiveContracts()) {
            missionId = contract.getId();
        }
        commanderId = findCommander(this.formationId, campaign);
    }

    public int getFormationId() {
        return formationId;
    }

    public @jakarta.annotation.Nullable UUID getMissionId() {
        return missionId;
    }

    public void setMissionId(@jakarta.annotation.Nullable UUID missionId) {
        this.missionId = missionId;
    }

    public AbstractContract getContract(Campaign campaign) {
        return campaign.getContract(missionId);
    }

    public void setContract(AbstractContract atBContract) {
        if (null == atBContract) {
            missionId = NO_MISSION;
        } else {
            missionId = atBContract.getId();
        }
    }

    /**
     * Moves every combat team that has no contract, or whose contract is no longer active, onto the first active
     * contract. With no active contract the team is left without one. StratCon reads these assignments to decide which
     * forces are available, so this runs during each new day as well as whenever the lance assignment table is shown.
     *
     * @param campaign the campaign whose combat teams are checked
     */
    public static void assignInactiveTeamsToActiveContract(Campaign campaign) {
        List<AbstractContract> activeContracts = campaign.getActiveContracts();
        AbstractContract defaultContract = activeContracts.isEmpty() ? null : activeContracts.getFirst();
        UUID defaultMissionId = (defaultContract == null) ? NO_MISSION : defaultContract.getId();
        LocalDate today = campaign.getLocalDate();
        int reassignedTeams = 0;
        for (CombatTeam combatTeam : campaign.getPlayerForce().getCombatTeamsAsMap(campaign).values()) {
            AbstractContract contract = combatTeam.getContract(campaign);
            boolean hasActiveContract = (contract != null) && contract.isActiveOn(today);
            boolean isAlreadyOnDefault = Objects.equals(combatTeam.getMissionId(), defaultMissionId);
            if (hasActiveContract || isAlreadyOnDefault) {
                continue;
            }
            combatTeam.setContract(defaultContract);
            reassignedTeams++;
        }
        if (reassignedTeams > 0) {
            LOGGER.debug("[CombatTeam] {} combat teams without an active contract assigned to {}",
                  reassignedTeams, (defaultContract == null) ? "no contract" : defaultContract.getName());
        }
    }

    public CombatRole getRole() {
        return role;
    }

    public void setRole(CombatRole role) {
        this.role = role;
    }

    public @Nullable UUID getCommanderId() {
        return commanderId;
    }

    public @Nullable Person getCommander(Campaign campaign) {
        return campaign.getPlayerForce().getHumanResources().getPerson(commanderId);
    }

    public void setCommander(UUID id) {
        commanderId = id;
    }

    public void setCommander(Person p) {
        commanderId = p.getId();
    }

    public void refreshCommander(Campaign campaign) {
        commanderId = findCommander(formationId, campaign);
    }

    /* Code to find unit commander from ForceViewPanel */
    public static @Nullable UUID findCommander(int formationId, Campaign campaign) {
        return campaign.getPlayerForce().getFormation(formationId).getFormationCommanderID();
    }

    /**
     * Worker function that calculates the total weight of a formation with the given ID. Units away from the main
     * force don't fight with it, so they are not weighed.
     *
     * @param campaign    Campaign in which the formation resides
     * @param formationId Formation for which to calculate weight
     *
     * @return Total formation weight
     */
    public static double calculateTotalWeight(Campaign campaign, int formationId) {
        double weight = 0.0;

        for (UUID id : campaign.getPlayerForce().getFormation(formationId).getUnits()) {
            try {
                Unit unit = campaign.getUnit(id);
                if ((unit == null) || LocationUtils.isAwayFromMainForce(unit, campaign)) {
                    continue;
                }
                Entity entity = unit.getEntity();
                long entityType = entity.getEntityType();

                boolean isClan = campaign.getPlayerForce().isClanForce();

                CampaignOptions campaignOptions = campaign.getCampaignOptions();
                if (!campaignOptions.isUseStratCon()) {
                    if (entityType == ETYPE_TANK) {
                        if (isClan) {
                            weight += entity.getWeight() * 0.5;
                        } else {
                            weight += entity.getWeight();
                        }
                    } else if (entityType == ETYPE_AEROSPACE_FIGHTER) {
                        if (isClan) {
                            weight += entity.getWeight() * 0.5;
                        } else {
                            weight += entity.getWeight();
                        }
                    }
                } else {
                    weight += entity.getWeight();
                }
            } catch (Exception exception) {
                LOGGER.error("Failed to parse unit ID {}: {}", formationId, exception);
            }
        }

        return weight;
    }

    /**
     * This static method updates the combat teams across the campaign. It starts at the top level formation, and
     * calculates the combat teams for each sub-formation. It keeps only the eligible combat teams and imports them into
     * the campaign. Once every formation is processed, a single 'OrganizationChangedEvent' is triggered.
     *
     * @param campaign the current campaign.
     */
    public static void recalculateCombatTeams(Campaign campaign) {
        Hashtable<Integer, CombatTeam> combatTeamsTable = campaign.getPlayerForce().getCombatTeamsAsMap(campaign);
        CombatTeam combatTeam = combatTeamsTable.get(0); // This is the origin node
        Formation formation = campaign.getPlayerForce().getFormation(0);

        // Does the formation already exist in our hashtable? If so, update it accordingly
        if (combatTeam != null) {
            boolean isEligible = combatTeam.isEligible(campaign);

            if (!isEligible) {
                campaign.getPlayerForce().removeCombatTeam(0);
            }

            formation.setCombatTeamStatus(isEligible);
            // Otherwise, create a new formation and then add it to the table, if appropriate
        } else {
            combatTeam = new CombatTeam(0, campaign);
            boolean isEligible = combatTeam.isEligible(campaign);

            if (isEligible) {
                campaign.getPlayerForce().addCombatTeam(combatTeam);
            }

            formation.setCombatTeamStatus(isEligible);
        }

        // Walk the rest of the TO&E, then tell the TO&E once. An event per formation made a single unit move fire
        // hundreds of events on a large campaign, and every listener only needs to know that something changed.
        recalculateSubFormationStrategicStatus(campaign,
              campaign.getPlayerForce().getCombatTeamsAsMap(campaign), formation);
        MekHQ.triggerEvent(new OrganizationChangedEvent(formation));
    }

    /**
     * This method is used to update the combat teams for the campaign working downwards from a specified node, through
     * all of its sub-formations. It creates a new {@link CombatTeam} for each sub-formation and checks its eligibility.
     * Eligible formations are imported into the campaign, and the combat team status of the respective formation is set
     * to {@code true}. This function
     * runs recursively on each sub-formation, effectively traversing the complete TO&E.
     *
     * @param campaign    the current {@link Campaign}.
     * @param workingNode the {@link Formation} node from which the method starts working down through all its
     *                    sub-formations.
     */
    private static void recalculateSubFormationStrategicStatus(Campaign campaign,
          Hashtable<Integer, CombatTeam> combatTeamsTable, Formation workingNode) {

        for (Formation formation : workingNode.getSubFormations()) {
            int formationId = formation.getId();
            CombatTeam combatTeam = combatTeamsTable.get(formationId);

            // Does the formation already exist in our hashtable? If so, update it accordingly
            if (combatTeam != null) {
                boolean isEligible = combatTeam.isEligible(campaign);

                if (!isEligible) {
                    campaign.getPlayerForce().removeCombatTeam(formationId);
                }

                formation.setCombatTeamStatus(isEligible);
                // Otherwise, create a new formation and then add it to the table, if appropriate
            } else {
                combatTeam = new CombatTeam(formationId, campaign);
                boolean isEligible = combatTeam.isEligible(campaign);

                if (isEligible) {
                    campaign.getPlayerForce().addCombatTeam(combatTeam);
                }

                formation.setCombatTeamStatus(isEligible);
            }

            // Continue recursively walking the TO&E; recalculateCombatTeams fires the one event when the walk ends
            recalculateSubFormationStrategicStatus(campaign,
                  campaign.getPlayerForce().getCombatTeamsAsMap(campaign), formation);
        }
    }

    /**
     * Effective size used when determining for many units this combat team is. Sometimes a unit may count as less than
     * a unit, like a vehicle point in a Clan star (two vehicles would return a size of 1).
     * <p>
     * This method iterates through all combat teams in the specified campaign, ignoring combat teams with the auxiliary
     * role. For each valid combat team, it retrieves the associated formation and evaluates all units within that
     * formation. The unit contribution to the total is determined based on its type: </p>
     * <ul>
     *     <li><b>TANK, VTOL, NAVAL, CONV_FIGHTER, AEROSPACE_FIGHTER:</b> Adds 1 for non-clan factions, and 0.5
     *     for clan factions.</li>
     *     <li><b>PROTOMEK:</b> Adds 0.2 to the total.</li>
     *     <li><b>BATTLE_ARMOR, INFANTRY:</b> Adds 0 (excluded from the total, unless no other units).</li>
     *     <li><b>Other types:</b> Adds 1 to the total.</li>
     * </ul>
     *
     * @return effective size of the combat team
     */
    public int getSize(Campaign campaign) {
        if (campaign.getPlayerForce().getFaction().isClan()) {
            return (int) Math.ceil(getEffectivePoints(campaign));
        }
        if (campaign.getPlayerForce().getFormation(formationId) != null) {
            return (int) Math.ceil(getEffectiveLanceSize(campaign));
        } else {
            return 0;
        }
    }

    /**
     * Effective size used when determining for many combat elements this combat team is.
     * <p>
     * Retrieves the associated formation and evaluates all units within that formation. The unit contribution to the
     * total is determined based on its type: </p>
     * <ul>
     *     <li><b>TANK, VTOL, NAVAL, CONV_FIGHTER, AEROSPACE_FIGHTER:</b> Adds 1 for non-clan factions, and 0.5
     *     for clan factions.</li>
     *     <li><b>PROTOMEK:</b> Adds 0.2 to the total.</li>
     *     <li><b>BATTLE_ARMOR, INFANTRY:</b> Adds 1. Infantry squads add 1/3. (excluded from the total if count
     *     of infantry is less than the count of everything else)
     *     .</li>
     *     <li><b>Other types:</b> Adds 1 to the total.</li>
     *     </ul>
     *
     * @return effective size of the lance for calculating contract requirements
     */
    private double getEffectiveLanceSize(Campaign campaign) {
        double numUnits = 0;
        double numInfantry = 0;
        Formation formation = getFormation(campaign);

        if (formation == null) {
            return numUnits;
        }

        if (!formation.isFormationType(STANDARD)) {
            return numUnits;
        }

        for (UUID unitId : formation.getAllUnits(true)) {
            Entity entity = EntityUtilities.getEntityFromUnitId(campaign.getPlayerForce().getHangar(), unitId);

            if (entity == null) {
                continue;
            }

            switch (entity.getUnitType()) {
                case UnitType.TANK,
                     UnitType.VTOL,
                     UnitType.NAVAL,
                     UnitType.CONV_FIGHTER,
                     UnitType.AEROSPACE_FIGHTER,
                     UnitType.MEK -> numUnits += 1;
                case UnitType.PROTOMEK -> numUnits += 0.2;
                case UnitType.BATTLE_ARMOR -> numInfantry += 1;
                case UnitType.INFANTRY ->
                      numInfantry += entity instanceof Infantry infantry && infantry.isSquad() ? 1.0 / 4 : 1;
                default -> numUnits += 0; // All other unit types
            }
        }

        if (numInfantry > numUnits) {
            return (int) Math.floor(numInfantry);
        }
        return (int) Math.floor(numUnits);
    }

    public static LocalDate getBattleDate(LocalDate today) {
        return today.plusDays(Compute.randomInt(7));
    }

    public AtBScenario checkForBattle(Campaign campaign) {
        // Old AtB method
        return null;
    }

    public void writeToXML(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "lance", "type", getClass());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "formationId", formationId);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "missionId", missionId);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "role", role.name());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "commanderId", commanderId);
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "lance");
    }

    public static CombatTeam generateInstanceFromXML(Node wn) {
        CombatTeam retVal = null;
        try {
            retVal = new CombatTeam();
            NodeList nl = wn.getChildNodes();

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);

                // forceId is needed for 0.50.11 milestone saves
                if (wn2.getNodeName().equalsIgnoreCase("formationId") ||
                          wn2.getNodeName().equalsIgnoreCase("forceId")) {
                    // We're not using MathUtility here because there is no good fallback value.
                    // If this breaks, we need it to break loudly so we immediately notice
                    retVal.formationId = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("missionId")) {
                    retVal.missionId = parseMissionId(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("role")) {
                    retVal.setRole(CombatRole.parseFromString(wn2.getTextContent().trim()));
                } else if (wn2.getNodeName().equalsIgnoreCase("commanderId")) {
                    retVal.commanderId = UUID.fromString(wn2.getTextContent());
                }
            }
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }
        return retVal;
    }

    /**
     * Parses a combat team's mission id for backward compatibility.
     *
     * <p>Missions are now identified by {@link UUID}. Saves written before that change stored the mission id as a
     * plain integer, which is not a valid {@link UUID}. Returning {@code null} for such a value (rather than throwing)
     * keeps the rest of the combat team's parse - including its role - intact; the campaign loader re-hooks the team to
     * the contract the legacy mission was converted into, so the assignment is not lost.</p>
     *
     * @param text the raw {@code missionId} element text
     *
     * @return the parsed {@link UUID}, or {@code null} for a blank or legacy integer value (to be re-hooked on load)
     */
    private static @jakarta.annotation.Nullable UUID parseMissionId(final String text) {
        if ((text == null) || text.isBlank()) {
            return null;
        }

        try {
            return UUID.fromString(text.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private double getEffectivePoints(Campaign campaign) {
        /*
         * Used to check against formation size limits; for this purpose we
         * consider a 'Mek and a Point of BA to be a single Point so that
         * a Nova that has 10 actual Points is calculated as 5 effective
         * Points. We also count Points of vehicles with 'Meks and
         * conventional infantry with BA to account for CHH vehicle Novas.
         */
        double armor = 0.0;
        double infantry = 0.0;
        double other = 0.0;
        for (UUID id : campaign.getPlayerForce().getFormation(formationId).getAllUnits(true)) {
            Unit unit = campaign.getUnit(id);
            if (null != unit) {
                Entity entity = unit.getEntity();
                if (null != entity) {
                    if ((entity.getEntityType() & ETYPE_MEK) != 0) {
                        armor += 1;
                    } else if ((entity.getEntityType() & ETYPE_AEROSPACE_FIGHTER) != 0) {
                        other += 0.5;
                    } else if ((entity.getEntityType() & ETYPE_TANK) != 0) {
                        armor += 0.5;
                    } else if ((entity.getEntityType() & ETYPE_PROTOMEK) != 0) {
                        other += 0.2;
                    } else if ((entity.getEntityType() & Entity.ETYPE_INFANTRY) != 0) {
                        infantry += ((Infantry) entity).isSquad() ? 0.2 : 1;
                    }
                }
            }
        }
        return Math.max(armor, infantry) + other;
    }

    public int getWeightClass(Campaign campaign) {
        /*
         * Clan units only count half the weight of ASF and vehicles
         * (2/Point). IS units only count half the weight of vehicles
         * if the option is enabled, possibly dropping the lance to a lower
         * weight class and decreasing the enemy formation against vehicle/combined
         * lances.
         */
        double weight = calculateTotalWeight(campaign, formationId);

        Formation originFormation = campaign.getPlayerForce().getFormation(formationId);

        if (originFormation == null) {
            return WEIGHT_ULTRA_LIGHT;
        }

        List<Formation> subFormations = originFormation.getSubFormations();
        int subFormationsCount = subFormations.size();

        for (Formation childFormation : subFormations) {
            double childFormationWeight = calculateTotalWeight(campaign, childFormation.getId());

            if (childFormationWeight > 0) {
                weight += childFormationWeight;
            } else {
                subFormationsCount--;
            }
        }

        if (subFormationsCount > 0) {
            weight = weight / subFormationsCount;
        }

        int standardFormationSize = getStandardFormationSize(campaign.getPlayerForce().getFaction());

        weight = weight / standardFormationSize;

        final int CATEGORY_ULTRA_LIGHT = 20;
        final int CATEGORY_LIGHT = 35;
        final int CATEGORY_MEDIUM = 55;
        final int CATEGORY_HEAVY = 75;
        final int CATEGORY_ASSAULT = 100;

        if (weight < CATEGORY_ULTRA_LIGHT) {
            return WEIGHT_ULTRA_LIGHT;
        }
        if (weight <= CATEGORY_LIGHT) {
            return EntityWeightClass.WEIGHT_LIGHT;
        }
        if (weight <= CATEGORY_MEDIUM) {
            return EntityWeightClass.WEIGHT_MEDIUM;
        }
        if (weight <= CATEGORY_HEAVY) {
            return EntityWeightClass.WEIGHT_HEAVY;
        }
        if (weight <= CATEGORY_ASSAULT) {
            return EntityWeightClass.WEIGHT_ASSAULT;
        }
        return EntityWeightClass.WEIGHT_SUPER_HEAVY;
    }

    public boolean isEligible(Campaign campaign) {
        // ensure the lance is marked as a combat formation
        final Formation formation = campaign.getPlayerForce().getFormation(formationId);

        if (formation == null) {
            return false;
        }

        if (!formation.isFormationType(STANDARD)) {
            formation.setCombatTeamStatus(false);
            return false;
        }

        /*
         * Check that the number of units and weight are within the limits.
         */
        if (campaign.getCampaignOptions().isLimitLanceNumUnits()) {
            int size = getSize(campaign);
            if (size < getStandardFormationSize(campaign.getPlayerForce().getFaction()) - 1 ||
                      size > getStandardFormationSize(campaign.getPlayerForce().getFaction()) + 2) {
                formation.setCombatTeamStatus(false);
                return false;
            }
        }

        if (false &&
                  getWeightClass(campaign) > EntityWeightClass.WEIGHT_ASSAULT) {
            formation.setCombatTeamStatus(false);
            return false;
        }

        int isOverridden = formation.getOverrideCombatTeam();
        if (isOverridden != COMBAT_TEAM_OVERRIDE_NONE) {
            boolean overrideState = isOverridden == COMBAT_TEAM_OVERRIDE_TRUE;
            formation.setCombatTeamStatus(overrideState);

            List<Formation> associatedFormations = formation.getAllParents();
            associatedFormations.addAll(formation.getAllSubFormations());

            for (Formation associatedFormation : associatedFormations) {
                associatedFormation.setCombatTeamStatus(false);
            }

            return overrideState;
        }

        // This should never be getAllUnits() as otherwise parent nodes will be assessed as being
        // automatically eligible to be Combat Teams preventing child nodes from being Combat Teams
        if (formation.getUnits().isEmpty()) {
            formation.setCombatTeamStatus(false);
            return false;
        }

        List<Formation> childFormations = formation.getAllSubFormations();

        for (Formation childFormation : childFormations) {
            if (childFormation.isCombatTeam()) {
                formation.setCombatTeamStatus(false);
                return false;
            }
        }

        List<Formation> parentFormations = formation.getAllParents();

        for (Formation parentFormation : parentFormations) {
            if (parentFormation.isCombatTeam()) {
                formation.setCombatTeamStatus(false);
                return false;
            }

            if (!parentFormation.isFormationType(STANDARD)) {
                formation.setCombatTeamStatus(false);
                return false;
            }
        }

        formation.setCombatTeamStatus(true);
        return true;
    }

    /**
     * Retrieves the formation associated with the given campaign using the stored formation ID.
     *
     * <p>
     * This method returns a {@link Formation} object corresponding to the stored {@code formationId}, if it exists
     * within the specified campaign. If no matching formation is found, {@code null} is returned.
     * </p>
     *
     * @param campaign the campaign containing the formations to search for the specified {@code formationId}
     *
     * @return the {@link Formation} object associated with the {@code formationId}, or {@code null} if not found
     */
    public @Nullable Formation getFormation(Campaign campaign) {
        return campaign.getPlayerForce().getFormation(formationId);
    }
}
