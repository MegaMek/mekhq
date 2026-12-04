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
package mekhq.campaign.digitalGM.stratCon.facility;

import static megamek.common.compute.Compute.d6;
import static mekhq.campaign.enums.DailyReportType.BATTLE;
import static mekhq.campaign.mission.resupplyAndCaches.PerformResupply.performResupply;
import static mekhq.campaign.mission.resupplyAndCaches.Resupply.ResupplyType.RESUPPLY_LOOT;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.annotation.Nullable;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConCampaignState;
import mekhq.campaign.digitalGM.stratCon.StratConContractDefinition.StrategicObjectiveType;
import mekhq.campaign.digitalGM.stratCon.StratConContractInitializer;
import mekhq.campaign.digitalGM.stratCon.StratConCoords;
import mekhq.campaign.digitalGM.stratCon.StratConEscalation;
import mekhq.campaign.digitalGM.stratCon.StratConRulesManager;
import mekhq.campaign.digitalGM.stratCon.StratConStrategicObjective;
import mekhq.campaign.digitalGM.stratCon.StratConTrackState;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityCondition;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityIntel;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityTier;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityType;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestRules;
import mekhq.campaign.force.CombatTeam;
import mekhq.campaign.force.Formation;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.ContractObjectiveType;
import mekhq.campaign.mission.resupplyAndCaches.Resupply;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogSimple;

/**
 * The rules for the orders a player gives deployed formations at facilities (see {@link FacilityOperation}), and for
 * what the player does with a facility they capture (see {@link FacilityCaptureChoice}). All of it applies only with
 * the Facility Operations campaign option; without it, deploying onto an enemy facility starts an assault, as it
 * always has.
 *
 * <p>Every order costs support points, paid when it is given. Raid and Assault start a scenario on the facility at
 * once. Sabotage is rolled at once, and only a caught saboteur fights. Fortify and Reinforce take effect at once.
 * Recon and Build take time: the formation stays deployed until the order completes, and the order is stored on the
 * sector until then. A siege is stored the same way, but has no set end (see {@link StratConFacilitySiege}).</p>
 *
 * @author Illiani
 * @since 0.51.01
 */
public final class StratConFacilityOperations {
    static final String RESOURCE_BUNDLE = "mekhq.resources.StratConFacilityOperations";
    private static final MMLogger LOGGER = MMLogger.create(StratConFacilityOperations.class);

    static final int RECON_COST = 0;
    static final int RAID_COST = 1;
    static final int SABOTAGE_COST = 2;
    static final int ASSAULT_COST = 0;
    static final int FORTIFY_COST = 3;
    static final int REINFORCE_COST = 1;
    /** What the first Build costs; each facility your side has built and still holds, or is building, adds one. */
    static final int BUILD_COST = 3;
    /** What each facility your side has built costs each month to keep up. */
    static final int BUILT_FACILITY_UPKEEP = 1;
    /**
     * What a formation can put up in two weeks in the field. Strategic sites - space ports, industry, command posts -
     * only change hands by capture.
     */
    static final Set<FacilityType> BUILDABLE_TYPES = Set.of(FacilityType.SupplyDepot,
          FacilityType.FieldFortifications,
          FacilityType.SensorPost,
          FacilityType.JammingStation);
    static final int INTERDICT_COST = 1;
    /** Pays for a siege's first week; each later week costs {@link StratConFacilitySiege#SIEGE_WEEKLY_COST}. */
    static final int SIEGE_COST = 1;

    static final int RECON_DAYS = 7;
    static final int BUILD_DAYS = 14;

    /** The 2d6 roll a recon must meet. */
    static final int RECON_TARGET_NUMBER = 7;
    /** Added to the recon roll when the formation is on Patrol. */
    static final int RECON_PATROL_BONUS = 2;
    /** The 2d6 roll a sabotage must meet. */
    static final int SABOTAGE_TARGET_NUMBER = 8;

    /** The size of the Resupply a won raid carries off. */
    static final int RAID_LOOT_SIZE = 1;

    static final String RECON_MODIFIER = "FacilityHostileRecon.json";
    static final String SABOTAGE_MODIFIER = "FacilityHostileEngage.json";
    /** The extra enemy force caught saboteurs face. */
    public static final String SABOTAGE_CAUGHT_MODIFIER = "HostileBVBudgetIncrease.json";

    private StratConFacilityOperations() {
    }

    /**
     * @param campaign the current campaign
     *
     * @return {@code true} if players give facility orders, rather than deploying onto a facility to assault it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean isEnabled(Campaign campaign) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        // Compared rather than unboxed only so a mocked options object (which returns null) reads as off; real options
        // always return the registered default.
        return Boolean.TRUE.equals(campaignOptions.get(CampaignOption.USE_FACILITY_OPERATIONS))
                     && !campaignOptions.isUseStratConMaplessMode();
    }

    /**
     * @param campaignState the contract's StratCon campaign state, or {@code null} for the base cost
     * @param operation     an order
     *
     * @return what the order costs in support points right now: for a Build, the base cost plus one for each facility
     *       your side has built and still holds, or is building
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int getSupportPointCost(@Nullable StratConCampaignState campaignState, FacilityOperation operation) {
        int cost = getSupportPointCost(operation);
        if ((operation == FacilityOperation.BUILD) && (campaignState != null)) {
            cost += countBuiltFacilities(campaignState);
        }
        return cost;
    }

    /**
     * @param campaignState the contract's StratCon campaign state
     *
     * @return how many facilities your side has built and still holds, plus those being built, across the contract
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int countBuiltFacilities(StratConCampaignState campaignState) {
        int count = 0;
        for (StratConTrackState track : campaignState.getTracks()) {
            count += countBuildOrders(track);
            for (StratConFacility facility : track.getFacilities().values()) {
                if (facility.isPlayerBuilt()) {
                    count++;
                }
            }
        }
        return count;
    }

    private static int countBuildOrders(StratConTrackState track) {
        int count = 0;
        for (StratConFacilityOrder order : track.getFacilityOrders()) {
            if (order.getOperation() == FacilityOperation.BUILD) {
                count++;
            }
        }
        return count;
    }

    /**
     * @param track a sector
     *
     * @return {@code true} if the sector has room for one more facility, counting those already being built, under
     *       the same cap that limits facilities placed at the start of the contract
     *
     * @author Illiani
     * @since 0.51.01
     */
    static boolean hasRoomToBuild(StratConTrackState track) {
        return (track.getOccupiedHexCount() + countBuildOrders(track))
                     < StratConContractInitializer.getFacilityCapacity(track);
    }

    /**
     * @param operation an order
     *
     * @return what the order costs in support points before anything raises it (see
     *       {@link #getSupportPointCost(StratConCampaignState, FacilityOperation)})
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int getSupportPointCost(FacilityOperation operation) {
        return switch (operation) {
            case RECON -> RECON_COST;
            case RAID -> RAID_COST;
            case SABOTAGE -> SABOTAGE_COST;
            case ASSAULT -> ASSAULT_COST;
            case FORTIFY -> FORTIFY_COST;
            case REINFORCE -> REINFORCE_COST;
            case BUILD -> BUILD_COST;
            case INTERDICT -> INTERDICT_COST;
            case SIEGE -> SIEGE_COST;
        };
    }

    /**
     * @param operation an order that can lead to a fight on a facility
     *
     * @return the ID of the scenario modifier holding that fight's objective, or {@code null} if the fight has none
     *       of its own: an assault or raid is settled by the scenario's result alone (see
     *       {@code StratConRulesManager.processFacilityAftermath})
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable String getObjectiveModifierId(FacilityOperation operation) {
        return switch (operation) {
            case RECON -> RECON_MODIFIER;
            case SABOTAGE -> SABOTAGE_MODIFIER;
            default -> null;
        };
    }

    /**
     * @param facility  the facility fought over
     * @param operation the order that started the fight, or {@code null} for none
     *
     * @return the fight's scenario name: the facility, then the order, or "Defense" for a fight on one of the player's
     *       side's facilities that no order started
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static String getFightName(StratConFacility facility, @Nullable FacilityOperation operation) {
        String fightName = (operation == null) ?
                                 getTextAt(RESOURCE_BUNDLE, "fightName.defense") :
                                 getTextAt(RESOURCE_BUNDLE, "operation." + operation.name());
        return getFormattedTextAt(RESOURCE_BUNDLE, "fightName", facility.getDisplayableName(), fightName);
    }

    /**
     * Says, in one line for the briefing, what a fight on a facility decides. With Facility Operations, a fight's
     * result alone settles what becomes of the facility, so this is all the player needs to follow.
     *
     * @param facility        the facility fought over
     * @param operation       the order that started the fight, or {@code null} for none
     * @param isCounterattack {@code true} if the enemy is attacking a facility of the player's side
     *
     * @return the line, ready to show
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static String getStakesText(StratConFacility facility, @Nullable FacilityOperation operation,
          boolean isCounterattack) {
        String key;
        if (isCounterattack) {
            key = "stakes.counterattack";
        } else if (facility.isOwnerAlliedToPlayer()) {
            key = "stakes.defend";
        } else if ((operation == FacilityOperation.RECON) || (operation == FacilityOperation.SABOTAGE)) {
            key = "stakes.escape";
        } else if (operation == FacilityOperation.RAID) {
            key = "stakes.raid";
        } else {
            key = "stakes.assault";
        }
        return getFormattedTextAt(RESOURCE_BUNDLE, key, facility.getDisplayableName());
    }

    /**
     * Pays out a won raid's loot: a size {@value #RAID_LOOT_SIZE} Resupply of captured supplies.
     *
     * @param campaign the current campaign
     * @param contract the contract the raid was fought under
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void resolveRaidSupplies(Campaign campaign, AbstractContract contract) {
        performResupply(new Resupply(campaign, contract, RESUPPLY_LOOT), contract, RAID_LOOT_SIZE);
    }

    /**
     * @param track  a sector
     * @param coords a hex in it
     *
     * @return the orders that make sense on that hex, whether or not they can be given right now: the enemy facility
     *       orders on an enemy facility, Fortify and Reinforce on the player's side's facility, and Build on a hex
     *       with nothing on it, along with Interdict Supply if a known enemy supply route runs through it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static List<FacilityOperation> getOperationsFor(StratConTrackState track, StratConCoords coords) {
        List<FacilityOperation> operations = new ArrayList<>();
        StratConFacility facility = getKnownFacility(track, coords);
        for (FacilityOperation operation : FacilityOperation.values()) {
            boolean isSuitable;
            if (facility == null) {
                isSuitable = (operation == FacilityOperation.BUILD)
                                   || ((operation == FacilityOperation.INTERDICT)
                                             && isKnownEnemySupplyRoute(track, coords));
            } else if (facility.isOwnerAlliedToPlayer()) {
                isSuitable = operation.isOnOwnFacility();
            } else {
                isSuitable = operation.isAgainstEnemyFacility();
            }

            if (isSuitable) {
                operations.add(operation);
            }
        }
        return operations;
    }

    /**
     * @param track  a sector
     * @param coords a hex in it
     *
     * @return the facility on the hex if the player knows it is there (see {@link #isKnownToPlayer}), or
     *       {@code null} if there is none or the player can't see it. An enemy facility the player hasn't found is
     *       treated as absent, so orders can't be used to find it.
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable StratConFacility getKnownFacility(StratConTrackState track, StratConCoords coords) {
        StratConFacility facility = track.getFacility(coords);
        return ((facility != null) && isKnownToPlayer(track, facility)) ? facility : null;
    }

    /**
     * The one test of whether the player knows a facility is there, used alike by the map, the facility window, the
     * Facilities overview and the orders: their side holds it, they have located it, or the whole sector is revealed
     * (by a facility that reveals it, or by the GM).
     *
     * @param track    the facility's sector
     * @param facility the facility
     *
     * @return {@code true} if the player knows the facility is there
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean isKnownToPlayer(StratConTrackState track, StratConFacility facility) {
        return facility.isVisible() || track.hasActiveTrackReveal() || track.isGmRevealed();
    }

    /**
     * Checks whether an order can be given on a hex at all, leaving aside which formation would carry it out.
     *
     * @param campaign  the current campaign
     * @param contract  the contract whose map holds the sector
     * @param track     the sector
     * @param coords    the hex the order acts on
     * @param operation the order
     *
     * @return the resource key of the reason it cannot be given, or {@code null} if it can
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable String getUnavailableReasonKey(Campaign campaign, AbstractContract contract,
          StratConTrackState track, StratConCoords coords, FacilityOperation operation) {
        StratConCampaignState campaignState = contract.getStratConCampaignState();
        if ((campaignState == null)
                  || (campaignState.getSupportPoints() < getSupportPointCost(campaignState, operation))) {
            return "reason.supportPoints";
        }

        StratConFacility facility = getKnownFacility(track, coords);
        if (operation == FacilityOperation.BUILD) {
            // A hidden enemy facility still takes up the hex; the player just isn't told what is there.
            boolean isHexOccupied = (track.getFacility(coords) != null)
                                          || (track.getScenario(coords) != null)
                                          || track.isCity(coords)
                                          || StratConPointOfInterestRules.hasActivePointOfInterest(track, coords)
                                          || isBuildUnderway(track, coords);
            if (isHexOccupied) {
                return "reason.hexOccupied";
            }
            if (!hasRoomToBuild(track)) {
                return "reason.sectorFull";
            }
            return getBuildableDefinitions().isEmpty() ? "reason.nothingToBuild" : null;
        }

        if (operation == FacilityOperation.INTERDICT) {
            return getInterdictUnavailableReasonKey(campaign, track, coords);
        }

        if (facility == null) {
            return "reason.noFacility";
        }

        if (operation.isOnOwnFacility()) {
            if (!facility.isOwnerAlliedToPlayer()) {
                return "reason.notHeld";
            }
            // What the employer holds, the employer manages (see StratConEnemyFacilityActivity#applyMonthlyUpkeep).
            if (facility.getOwner() != ForceAlignment.Player) {
                return "reason.employerHeld";
            }
            // The fight's forces were settled when it began, so building up now would change only what the enemy
            // takes if it wins.
            if (track.getScenario(coords) != null) {
                return "reason.scenarioUnderway";
            }
            // Building up a facility, or bringing in fresh troops, needs the supplies a cut-off one can't get.
            if (StratConFacilitySupply.isCutOff(track, coords)) {
                return "reason.cutOff";
            }
            if ((operation == FacilityOperation.FORTIFY) && (facility.getTier() == FacilityTier.STRONGHOLD)) {
                return "reason.maximumTier";
            }
            if ((operation == FacilityOperation.REINFORCE)
                      && (facility.getGarrison() >= facility.getGarrisonMaximum())) {
                return "reason.garrisonFull";
            }
            return null;
        }

        if (facility.isOwnerAlliedToPlayer()) {
            return "reason.notHostile";
        }
        if (track.getScenario(coords) != null) {
            return "reason.scenarioUnderway";
        }

        return switch (operation) {
            case RECON -> facility.getIntel().isAtLeast(FacilityIntel.DETAILED) ? "reason.fullyScouted" : null;
            case RAID -> isBoundByBatchall(contract) ? "reason.batchall" : null;
            case SABOTAGE -> getSabotageUnavailableReasonKey(campaignState, contract, facility);
            default -> null;
        };
    }

    /**
     * Contracts default to an accepted Batchall even when no Batchall was ever offered, so the flag only means
     * something against an enemy that performs Batchalls.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static boolean isBoundByBatchall(AbstractContract contract) {
        return contract.getEnemyFaction().performsBatchalls() && contract.isBatchallAccepted();
    }

    private static @Nullable String getSabotageUnavailableReasonKey(StratConCampaignState campaignState,
          AbstractContract contract, StratConFacility facility) {
        if (isBoundByBatchall(contract)) {
            return "reason.batchall";
        }

        ContractObjectiveType objectiveType = contract.getObjectiveType();
        boolean isCovertContract = (objectiveType == ContractObjectiveType.ESPIONAGE)
                                         || (objectiveType == ContractObjectiveType.SABOTAGE);
        if (!isCovertContract && !campaignState.isContractsUseSpecialMechanics()) {
            return "reason.sabotageContract";
        }
        if (!facility.getIntel().isAtLeast(FacilityIntel.DETAILED)) {
            return "reason.needsDetailedIntel";
        }
        return (facility.getCondition() == FacilityCondition.CRIPPLED) ? "reason.alreadyCrippled" : null;
    }

    private static @Nullable String getInterdictUnavailableReasonKey(Campaign campaign, StratConTrackState track,
          StratConCoords coords) {
        if (!StratConFacilitySupply.isSupplyLinesActive(campaign)) {
            return "reason.supplyLinesOff";
        }
        if (!isKnownEnemySupplyRoute(track, coords) || (track.getFacility(coords) != null)) {
            return "reason.notSupplyRoute";
        }
        if (track.getScenario(coords) != null) {
            return "reason.scenarioUnderway";
        }
        return track.isRoadCut(coords) ? "reason.alreadyCut" : null;
    }

    /**
     * @return {@code true} if the hex is scouted and one of the enemy's supply routes runs through it. An unscouted
     *       hex never counts, so the orders on offer give away no route the player hasn't seen.
     */
    private static boolean isKnownEnemySupplyRoute(StratConTrackState track, StratConCoords coords) {
        return track.coordsRevealed(coords.getX(), coords.getY())
                     && StratConFacilitySupply.isOnSupplyNetwork(track, coords, false);
    }

    private static boolean isBuildUnderway(StratConTrackState track, StratConCoords coords) {
        for (StratConFacilityOrder order : track.getFacilityOrders()) {
            if ((order.getOperation() == FacilityOperation.BUILD) && order.getTargetCoords().equals(coords)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param campaign  the current campaign
     * @param track     the sector
     * @param coords    the hex the order acts on
     * @param operation the order
     *
     * @return the IDs of the formations that could carry out the order, in ID order: those deployed on the hex, or
     *       next to it for an order that allows that, that are neither in a scenario nor carrying out another order
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static List<Integer> getEligibleFormationIds(Campaign campaign, StratConTrackState track,
          StratConCoords coords, FacilityOperation operation) {
        List<Integer> formationIds = new ArrayList<>();
        for (Map.Entry<Integer, StratConCoords> assignment : track.getAssignedForceCoords().entrySet()) {
            int formationId = assignment.getKey();
            if (!isInReach(assignment.getValue(), coords, operation) || (track.getFacilityOrder(formationId) != null)) {
                continue;
            }

            Formation formation = campaign.getPlayerForce().getFormation(formationId);
            if ((formation != null) && !formation.isDeployed()) {
                formationIds.add(formationId);
            }
        }
        Collections.sort(formationIds);
        return formationIds;
    }

    /**
     * @param formationCoords where a formation is deployed
     * @param targetCoords    the hex an order acts on
     * @param operation       the order
     *
     * @return {@code true} if the formation is on the hex, or next to it for an order that allows that; only next to
     *       it for a siege
     *
     * @author Illiani
     * @since 0.51.01
     */
    static boolean isInReach(@Nullable StratConCoords formationCoords, StratConCoords targetCoords,
          FacilityOperation operation) {
        if (formationCoords == null) {
            return false;
        }
        if (formationCoords.equals(targetCoords)) {
            return !operation.isOnlyFromAdjacentHex();
        }
        if (!operation.isAllowedFromAdjacentHex()) {
            return false;
        }

        for (int direction = 0; direction < 6; direction++) {
            if (targetCoords.translate(direction).equals(formationCoords)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return the facility definitions a Build order can raise: those of a field-built type (see
     *       {@link #BUILDABLE_TYPES}) with a profile for the player's side
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static List<StratConFacilityDefinition> getBuildableDefinitions() {
        List<StratConFacilityDefinition> buildable = new ArrayList<>();
        for (StratConFacilityDefinition definition : StratConFacilityFactory.getDefinitionsFor(ForceAlignment.Player)) {
            if (BUILDABLE_TYPES.contains(definition.getFacilityType())) {
                buildable.add(definition);
            }
        }
        return buildable;
    }

    /**
     * Gives an order, paying its support points. An order that cannot be given, or whose scenario could not be
     * generated, changes nothing and costs nothing.
     *
     * @param campaign        the current campaign
     * @param contract        the contract whose map holds the sector
     * @param track           the sector
     * @param coords          the hex the order acts on
     * @param formationId     the ID of the formation carrying it out
     * @param operation       the order
     * @param buildDefinition for {@link FacilityOperation#BUILD}, what to build; otherwise ignored
     *
     * @return {@code true} if the order was given
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean issueOrder(Campaign campaign, AbstractContract contract, StratConTrackState track,
          StratConCoords coords, int formationId, FacilityOperation operation,
          @Nullable StratConFacilityDefinition buildDefinition) {
        StratConCampaignState campaignState = contract.getStratConCampaignState();
        boolean isBuildWithoutDefinition = (operation == FacilityOperation.BUILD) && (buildDefinition == null);
        if ((campaignState == null)
                  || isBuildWithoutDefinition
                  || (getUnavailableReasonKey(campaign, contract, track, coords, operation) != null)
                  || !getEligibleFormationIds(campaign, track, coords, operation).contains(formationId)) {
            return false;
        }

        int cost = getSupportPointCost(campaignState, operation);
        campaignState.changeSupportPoints(-cost);

        boolean isGiven = switch (operation) {
            case RAID, ASSAULT -> StratConRulesManager.startFacilityOperationScenario(campaign,
                  contract,
                  track,
                  coords,
                  formationId,
                  operation) != null;
            case INTERDICT -> StratConRulesManager.startInterdictionScenario(campaign,
                  contract,
                  track,
                  coords,
                  formationId) != null;
            case SABOTAGE -> {
                resolveSabotage(campaign, contract, track, coords, formationId, d6(2));
                yield true;
            }
            case FORTIFY -> {
                StratConFacility facility = track.getFacility(coords);
                facility.setTier(facility.getTier().next());
                report(campaign, "report.fortified", facility.getDisplayableName());
                yield true;
            }
            case REINFORCE -> {
                StratConFacility facility = track.getFacility(coords);
                facility.setGarrison(facility.getGarrisonMaximum());
                report(campaign, "report.reinforced", facility.getDisplayableName());
                yield true;
            }
            case SIEGE -> {
                StratConFacilitySiege.startSiege(campaign, contract, track, coords, formationId);
                yield true;
            }
            case RECON, BUILD -> {
                int days = (operation == FacilityOperation.RECON) ? RECON_DAYS : BUILD_DAYS;
                String definitionId = (buildDefinition == null) ? null : buildDefinition.getId();
                StratConFacilityOrder order = new StratConFacilityOrder(operation,
                      formationId,
                      coords,
                      campaign.getLocalDate().plusDays(days),
                      definitionId);
                order.setWasAlreadySticky(track.getStickyForces().contains(formationId));
                track.addFacilityOrder(order);
                // The formation holds its position until the order completes.
                track.addStickyForce(formationId);
                yield true;
            }
        };

        if (!isGiven) {
            campaignState.changeSupportPoints(cost);
            // Say so, rather than leave the click looking as if it did nothing.
            report(campaign,
                  "report.orderFailed",
                  getTextAt(RESOURCE_BUNDLE, "operation." + operation.name()));
        }
        return isGiven;
    }

    /**
     * Resolves a sabotage attempt. On a success the facility's condition drops two steps and Escalation rises by
     * 3d6; otherwise the saboteurs are caught, Escalation rises by 2d6, and they fight their way out against extra
     * enemy forces.
     *
     * @param campaign    the current campaign
     * @param contract    the contract whose map holds the sector
     * @param track       the sector
     * @param coords      the facility's hex
     * @param formationId the ID of the formation carrying out the sabotage
     * @param roll        the 2d6 roll
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void resolveSabotage(Campaign campaign, AbstractContract contract, StratConTrackState track,
          StratConCoords coords, int formationId, int roll) {
        StratConFacility facility = track.getFacility(coords);
        if (roll >= SABOTAGE_TARGET_NUMBER) {
            // A hardened facility loses one condition step rather than two.
            FacilityCondition sabotagedCondition = facility.getCondition().worsened();
            if (!facility.hasTrait(FacilityTrait.HARDENED)) {
                sabotagedCondition = sabotagedCondition.worsened();
            }
            facility.setCondition(sabotagedCondition);
            StratConEscalation.onTargetSabotaged(campaign, contract);
            report(campaign, "report.sabotage.success", facility.getDisplayableName());
            return;
        }

        StratConEscalation.onSaboteursCaught(campaign, contract);
        report(campaign, "report.sabotage.caught", facility.getDisplayableName());
        StratConRulesManager.startFacilityOperationScenario(campaign,
              contract,
              track,
              coords,
              formationId,
              FacilityOperation.SABOTAGE);
    }

    /**
     * Moves the sector's timed orders on by a day. An order is abandoned if its formation has left, or, for a
     * build, if anything else has turned up on the hex; the support points it cost are not returned. An order due
     * today completes.
     *
     * @param track    the sector
     * @param campaign the current campaign
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void processOrders(StratConTrackState track, Campaign campaign) {
        if (track.getFacilityOrders().isEmpty()) {
            return;
        }

        AbstractContract contract = StratConPointOfInterestRules.getContract(track, campaign);
        LocalDate today = campaign.getLocalDate();
        for (StratConFacilityOrder order : List.copyOf(track.getFacilityOrders())) {
            if (!isOrderStillPossible(track, order)) {
                endOrder(track, order);
                report(campaign,
                      "report.abandoned." + order.getOperation().name(),
                      getFormationName(campaign, order.getFormationId()));
                continue;
            }

            // A siege has no set end; it is settled each Monday (see StratConFacilitySiege).
            if (order.getOperation() == FacilityOperation.SIEGE) {
                continue;
            }

            if ((contract != null) && !today.isBefore(order.getCompletionDate())) {
                endOrder(track, order);
                if (order.getOperation() == FacilityOperation.RECON) {
                    resolveRecon(campaign, contract, track, order, d6(2));
                } else {
                    completeBuild(campaign, contract, track, order);
                }
            }
        }
    }

    /**
     * @param track a sector
     * @param order a timed order in it
     *
     * @return {@code true} if the formation is still in reach of the hex and nothing has spoiled the order
     *
     * @author Illiani
     * @since 0.51.01
     */
    static boolean isOrderStillPossible(StratConTrackState track, StratConFacilityOrder order) {
        StratConCoords targetCoords = order.getTargetCoords();
        StratConCoords formationCoords = track.getAssignedForceCoords().get(order.getFormationId());
        if (!isInReach(formationCoords, targetCoords, order.getOperation())) {
            return false;
        }

        StratConFacility facility = track.getFacility(targetCoords);
        if ((order.getOperation() == FacilityOperation.RECON) || (order.getOperation() == FacilityOperation.SIEGE)) {
            return (facility != null) && !facility.isOwnerAlliedToPlayer();
        }

        // A build is interrupted by any scenario on its hex.
        return (facility == null) && (track.getScenario(targetCoords) == null);
    }

    static void endOrder(StratConTrackState track, StratConFacilityOrder order) {
        track.removeFacilityOrder(order);
        // A formation the player had already told to remain deployed stays that way.
        if (!order.isWasAlreadySticky()) {
            track.removeStickyForce(order.getFormationId());
        }
    }

    /**
     * Resolves a completed recon. A success raises what the player knows about the facility by one step; a failure
     * means the formation was spotted and must fight its way clear.
     *
     * @param campaign the current campaign
     * @param contract the contract whose map holds the sector
     * @param track    the sector
     * @param order    the completed recon order, already ended
     * @param roll     the 2d6 roll, before the Patrol bonus
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void resolveRecon(Campaign campaign, AbstractContract contract, StratConTrackState track,
          StratConFacilityOrder order, int roll) {
        StratConFacility facility = track.getFacility(order.getTargetCoords());
        int formationId = order.getFormationId();
        int total = roll + (isOnPatrol(campaign, formationId) ? RECON_PATROL_BONUS : 0);
        if (total >= RECON_TARGET_NUMBER) {
            // Another recon may have finished first and already learned everything.
            if (facility.getIntel().isAtLeast(FacilityIntel.DETAILED)) {
                report(campaign, "report.recon.nothingMore", facility.getDisplayableName());
                return;
            }
            facility.raiseIntel(facility.getIntel().next());
            report(campaign, "report.recon.success", facility.getDisplayableName());
            return;
        }

        report(campaign, "report.recon.spotted", facility.getDisplayableName());
        StratConRulesManager.startFacilityOperationScenario(campaign,
              contract,
              track,
              order.getTargetCoords(),
              formationId,
              FacilityOperation.RECON);
    }

    private static boolean isOnPatrol(Campaign campaign, int formationId) {
        CombatTeam combatTeam = campaign.getPlayerForce().getCombatTeamsAsMap(campaign).get(formationId);
        return (combatTeam != null) && combatTeam.getRole().isPatrol();
    }

    /**
     * Completes a build: a new Outpost, held by the player at full garrison, appears on the hex.
     *
     * @param campaign the current campaign
     * @param contract the contract whose map holds the sector
     * @param track    the sector
     * @param order    the completed build order, already ended
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void completeBuild(Campaign campaign, AbstractContract contract, StratConTrackState track,
          StratConFacilityOrder order) {
        StratConFacilityDefinition definition = StratConFacilityFactory.getDefinition(order.getDefinitionId());
        if (definition == null) {
            // The facility data changed since the order was given; hand back what the order cost rather than let the
            // formation's week of work vanish without a word.
            LOGGER.warn("Build order on {} names unknown facility definition {}; refunding its cost.",
                  order.getTargetCoords(),
                  order.getDefinitionId());
            StratConCampaignState campaignState = contract.getStratConCampaignState();
            if (campaignState != null) {
                // The order has already ended, so this is what it cost when it was given.
                campaignState.changeSupportPoints(getSupportPointCost(campaignState, FacilityOperation.BUILD));
            }
            report(campaign, "report.buildFailed");
            return;
        }

        StratConFacility facility = new StratConFacility(definition, ForceAlignment.Player);
        facility.setPlayerBuilt(true);
        facility.setTier(FacilityTier.OUTPOST);
        facility.setGarrison(facility.getGarrisonMaximum());
        track.addFacility(order.getTargetCoords(), facility);
        track.getRevealedCoords().add(order.getTargetCoords());
        // The roads are left as they are: building a base lays no new road.
        report(campaign, "report.built", facility.getDisplayableName());
    }

    /**
     * Charges the month's upkeep for each facility the player's side has built in a sector (see
     * {@link #BUILT_FACILITY_UPKEEP}). A facility the player cannot pay for falls into disrepair: its condition drops
     * one step. Both are reported.
     *
     * @param track    the sector
     * @param campaign the current campaign
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void payBuiltFacilityUpkeep(StratConTrackState track, Campaign campaign) {
        AbstractContract contract = StratConPointOfInterestRules.getContract(track, campaign);
        StratConCampaignState campaignState = (contract == null) ? null : contract.getStratConCampaignState();
        if (campaignState == null) {
            return;
        }

        int paidCount = 0;
        for (StratConFacility facility : track.getFacilities().values()) {
            if (!facility.isPlayerBuilt()) {
                continue;
            }

            if (campaignState.getSupportPoints() >= BUILT_FACILITY_UPKEEP) {
                campaignState.changeSupportPoints(-BUILT_FACILITY_UPKEEP);
                paidCount++;
            } else {
                facility.setCondition(facility.getCondition().worsened());
                report(campaign,
                      "report.builtUpkeep.unpaid",
                      facility.getDisplayableName(),
                      track.getDisplayableName());
            }
        }

        if (paidCount > 0) {
            report(campaign,
                  "report.builtUpkeep",
                  paidCount,
                  track.getDisplayableName(),
                  paidCount * BUILT_FACILITY_UPKEEP);
        }
    }

    /**
     * Asks the player what to do with a facility they have just captured. Without a GUI to ask through, they hold
     * it.
     *
     * @param campaign the current campaign
     * @param facility the captured facility
     *
     * @return the player's choice
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static FacilityCaptureChoice askCaptureChoice(Campaign campaign, StratConFacility facility) {
        return askCaptureChoice(campaign, facility, true);
    }

    /**
     * As {@link #askCaptureChoice(Campaign, StratConFacility)}, but leaving out Raze when the facility must not be
     * destroyed (see {@link #canRaze}).
     *
     * @param campaign the current campaign
     * @param facility the captured facility
     * @param canRaze  whether Raze may be offered
     *
     * @return the player's choice
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static FacilityCaptureChoice askCaptureChoice(Campaign campaign, StratConFacility facility,
          boolean canRaze) {
        if (campaign.getGUI() == null) {
            return FacilityCaptureChoice.HOLD;
        }

        List<FacilityCaptureChoice> choices = new ArrayList<>();
        List<String> buttonLabels = new ArrayList<>();
        for (FacilityCaptureChoice choice : FacilityCaptureChoice.values()) {
            if ((choice == FacilityCaptureChoice.RAZE) && !canRaze) {
                continue;
            }
            choices.add(choice);
            buttonLabels.add(getTextAt(RESOURCE_BUNDLE, "capture.button." + choice.name()));
        }

        String message = getFormattedTextAt(RESOURCE_BUNDLE, "capture.message", facility.getDisplayableName());
        if (!canRaze) {
            message += getTextAt(RESOURCE_BUNDLE, "capture.message.objective");
        }
        ImmersiveDialogSimple dialog = new ImmersiveDialogSimple(campaign,
              null,
              message,
              buttonLabels,
              getTextAt(RESOURCE_BUNDLE, "capture.ooc"));
        int choiceIndex = dialog.getDialogChoice();
        boolean isValidChoice = (choiceIndex >= 0) && (choiceIndex < choices.size());
        return isValidChoice ? choices.get(choiceIndex) : FacilityCaptureChoice.HOLD;
    }

    /**
     * @param track  a sector
     * @param coords a facility's hex
     *
     * @return {@code false} if a strategic objective on the hex needs the facility to still stand - one the player must
     *       control - so razing it would fail the objective for good
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean canRaze(StratConTrackState track, StratConCoords coords) {
        for (StratConStrategicObjective objective : track.getStrategicObjectives()) {
            if (!coords.equals(objective.getObjectiveCoords())) {
                continue;
            }
            StrategicObjectiveType objectiveType = objective.getObjectiveType();
            if ((objectiveType == StrategicObjectiveType.AlliedFacilityControl)
                      || (objectiveType == StrategicObjectiveType.HostileFacilityControl)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Carries out the player's choice for a facility they have just captured, which is now Allied.
     *
     * <ul>
     *     <li>{@link FacilityCaptureChoice#HOLD}: the player holds it, at full garrison.</li>
     *     <li>{@link FacilityCaptureChoice#RAZE}: it is destroyed, raising Escalation by 3d6 for a civilian facility
     *     (a Space Port, Data Center or Industrial Center), or 1d6 otherwise.</li>
     *     <li>{@link FacilityCaptureChoice#HAND_OVER}: it stays with the employer, at full garrison. No combat bonus is
     *     paid: a facility can change hands more than once, and enemy engineers can raise new ones, so paying on each
     *     hand-over could be farmed.</li>
     * </ul>
     *
     * @param campaign the current campaign
     * @param contract the contract whose map holds the sector
     * @param track    the sector
     * @param coords   the facility's hex
     * @param choice   the player's choice
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void resolveCapture(Campaign campaign, AbstractContract contract, StratConTrackState track,
          StratConCoords coords, FacilityCaptureChoice choice) {
        StratConFacility facility = track.getFacility(coords);
        if (facility == null) {
            return;
        }

        String facilityName = facility.getDisplayableName();

        // Recon and sieges on the facility are over now it is taken; say so, rather than have them read as abandoned.
        for (StratConFacilityOrder order : new ArrayList<>(track.getFacilityOrders())) {
            if (coords.equals(order.getTargetCoords())) {
                endOrder(track, order);
                report(campaign,
                      "report.targetTaken." + order.getOperation().name(),
                      getFormationName(campaign, order.getFormationId()),
                      facilityName);
            }
        }

        // Prototype gear is traded to the employer however the facility is dealt with, and only once.
        StratConCampaignState campaignState = contract.getStratConCampaignState();
        if (facility.hasTrait(FacilityTrait.EXPERIMENTAL_WEAPONS) && (campaignState != null)) {
            facility.removeTrait(FacilityTrait.EXPERIMENTAL_WEAPONS);
            campaignState.changeSupportPoints(FacilityTrait.EXPERIMENTAL_WEAPONS_CAPTURE_SUPPORT);
            report(campaign,
                  "report.trait.experimentalWeapons",
                  facilityName,
                  FacilityTrait.EXPERIMENTAL_WEAPONS_CAPTURE_SUPPORT);
        }

        // Never destroy a facility an objective needs standing, whatever was asked for.
        if ((choice == FacilityCaptureChoice.RAZE) && !canRaze(track, coords)) {
            choice = FacilityCaptureChoice.HOLD;
        }

        switch (choice) {
            case HOLD -> {
                // The player's own troops move in; the enemy's leftover garrison is not theirs to keep.
                facility.setOwner(ForceAlignment.Player);
                facility.setGarrison(facility.getGarrisonMaximum());
            }
            case RAZE -> {
                track.removeFacility(coords);
                if (isCivilian(facility.getFacilityType())) {
                    StratConEscalation.onCivilianInfrastructureDestroyed(campaign, contract);
                } else {
                    StratConEscalation.increaseEscalationByDice(campaign, contract, 1);
                }
            }
            case HAND_OVER -> {
                facility.setOwner(ForceAlignment.Allied);
                facility.setGarrison(facility.getGarrisonMaximum());
            }
        }
        report(campaign, "report.capture." + choice.name(), facilityName);

        // However it is dealt with, taking it meets its objective; one that pays the combat bonus pays it, once.
        StratConRulesManager.awardFacilityObjectiveCombatBonus(campaign, contract, track, coords);
    }

    /**
     * @param facilityType a facility type
     *
     * @return {@code true} if razing a facility of that type harms civilians
     *
     * @author Illiani
     * @since 0.51.01
     */
    static boolean isCivilian(@Nullable FacilityType facilityType) {
        return (facilityType == FacilityType.SpacePort)
                     || (facilityType == FacilityType.DataCenter)
                     || (facilityType == FacilityType.IndustrialFacility);
    }

    /**
     * Settles what a won raid brings in beyond the damage it did: extra Employer Support from a well-stocked facility.
     *
     * @param campaign the current campaign
     * @param contract the contract whose map holds the facility
     * @param facility the raided facility
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void resolveRaidLoot(Campaign campaign, AbstractContract contract, StratConFacility facility) {
        StratConCampaignState campaignState = contract.getStratConCampaignState();
        if ((campaignState == null) || facility.isOwnerAlliedToPlayer()
                  || !facility.hasTrait(FacilityTrait.WELL_STOCKED)) {
            return;
        }
        campaignState.changeSupportPoints(FacilityTrait.WELL_STOCKED_RAID_SUPPORT);
        report(campaign,
              "report.trait.wellStocked",
              facility.getDisplayableName(),
              FacilityTrait.WELL_STOCKED_RAID_SUPPORT);
    }

    static String getFormationName(Campaign campaign, int formationId) {
        Formation formation = campaign.getPlayerForce().getFormation(formationId);
        return (formation == null) ? String.valueOf(formationId) : formation.getName();
    }

    static void report(Campaign campaign, String key, Object... arguments) {
        campaign.addReport(BATTLE, getFormattedTextAt(RESOURCE_BUNDLE, key, arguments));
    }
}
