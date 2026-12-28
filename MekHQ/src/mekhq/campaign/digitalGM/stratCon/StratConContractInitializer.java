/*
 * Copyright (C) 2019-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.digitalGM.stratCon;

import static java.lang.Math.max;
import static java.lang.Math.min;
import static mekhq.campaign.digitalGM.stratCon.SupportPointNegotiation.negotiateInitialSupportPoints;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.annotation.Nullable;
import megamek.common.compute.Compute;
import megamek.common.util.weightedMaps.WeightedIntMap;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConContractDefinition.ObjectiveParameters;
import mekhq.campaign.digitalGM.stratCon.StratConContractDefinition.PointOfInterestParameters;
import mekhq.campaign.digitalGM.stratCon.StratConContractDefinition.StrategicObjectiveType;
import mekhq.campaign.digitalGM.stratCon.biome.StratConBiomeManifest;
import mekhq.campaign.digitalGM.stratCon.facility.FacilityTrait;
import mekhq.campaign.digitalGM.stratCon.facility.StratConContractFacilityProfile;
import mekhq.campaign.digitalGM.stratCon.facility.StratConEnemyFacilityActivity;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityTier;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityType;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacilityAttacks;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacilityFactory;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacilityOperations;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacilityOrder;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacilitySupply;
import mekhq.campaign.digitalGM.stratCon.gm.StratConGMs;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.IStratConPointOfInterestBehavior;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterest;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestBehaviors;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestDefinition;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestDefinitions;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestPlacer;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConPointOfInterestRules;
import mekhq.campaign.digitalGM.stratCon.pointOfInterest.StratConScheduledPointOfInterest;
import mekhq.campaign.digitalGM.stratCon.sectorGeneration.LatitudeBand;
import mekhq.campaign.digitalGM.stratCon.sectorGeneration.PlanetProfile;
import mekhq.campaign.digitalGM.stratCon.sectorGeneration.SectorShapeProfile;
import mekhq.campaign.digitalGM.stratCon.sectorGeneration.SectorSpec;
import mekhq.campaign.digitalGM.stratCon.sectorGeneration.StratConSectorCountMethod;
import mekhq.campaign.digitalGM.stratCon.sectorGeneration.StratConSectorGenerator;
import mekhq.campaign.digitalGM.stratCon.sectorGeneration.StratConSectorPlanner;
import mekhq.campaign.digitalGM.stratCon.sectorGeneration.StratConSectorShape;
import mekhq.campaign.force.Formation;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractGeneration.AbstractContractGeneration;
import mekhq.campaign.mission.contract.contractGeneration.TrackIntensityTable;
import mekhq.campaign.mission.contract.utilities.ContractCharacteristics;
import mekhq.campaign.mission.scenarios.AtBDynamicScenario;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import mekhq.campaign.mission.scenarios.ScenarioTemplate;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.enums.Alphabet;

/**
 * This class handles StratCon state initialization when a contract is signed.
 */
public class StratConContractInitializer {
    private static final MMLogger LOGGER = MMLogger.create(StratConContractInitializer.class);

    public static final int NUM_FORMATIONS_PER_TRACK = 3;
    public static final int ZERO_CELSIUS_IN_KELVIN = 273;

    /**
     * How many times a newly laid out sector's facilities are checked for a supply route and moved. Moving one re-lays
     * the roads, which can leave another without a route; the limit keeps two from displacing each other forever.
     */
    private static final int MAX_SUPPLY_RELOCATION_PASSES = 3;

    /** Legacy sizing: hexes per required formation, laid out as a wider-than-tall rectangle. */
    private static final int LEGACY_HEXES_PER_FORMATION = 28;

    /**
     * Improved sizing: combat teams per assumed recon force. One in three of the teams fronting a sector is taken to be
     * out scouting it.
     */
    static final int COMBAT_TEAMS_PER_RECON_FORCE = 3;

    /**
     * Improved sizing: the land hexes one recon combat team is expected to cover in a quarter - three hexes a week over
     * the twelve weeks of three months. A sector is sized so the recon teams fronting it can scout all of its dry
     * ground inside three months.
     *
     * <p>Note what the underlying mechanic actually reveals, before revising this: a <em>regular</em> deployment
     * uncovers a single hex (scan range is zero unless a facility grants more), while a Patrol-role deployment covers
     * its hex plus the six around it.</p>
     */
    static final int RECON_HEXES_PER_QUARTER = 36;

    /** Improved sizing: the minimum dry fraction of a sector, so oceans never leave too little land. */
    private static final double MINIMUM_LAND_FRACTION = 0.25;

    /**
     * Improved sizing: the most hexes a generated sector may cover, whatever the planet and options ask for. Roughly a
     * 32x32 sector. Without it, a large ocean world with a condensed multi-unit sector and a doubled size multiplier
     * asks for several thousand hexes.
     */
    private static final int MAX_SECTOR_HEXES = 1024;

    /**
     * Upper bound on the {@link #maximumTeamsPerSector} search. A dry, small world with a reduced size multiplier fits
     * a great many teams into one sector, and nothing needs the exact figure past this - it only has to be larger than
     * any contract will ever ask for.
     */
    private static final int MAXIMUM_TEAMS_PER_SECTOR_SEARCH_LIMIT = 1000;

    /**
     * The most of a sector's dry land that may be given over to facilities, leaving the rest for scenarios to spawn on
     * over the life of the contract. Ordinary contracts sit well under this; it bites when a large contract's
     * facilities - which scale with its combat teams - are concentrated into few sectors whose area is capped.
     */
    private static final double MAXIMUM_FACILITY_COVERAGE = 0.5;

    /** Improved sizing: bounds on either dimension, so no shape profile can produce a sliver or a runaway map. */
    public static final int MIN_SECTOR_DIMENSION = 4;
    private static final int MAX_SECTOR_DIMENSION = 48;

    /** Terrain given to a newly-exposed hex that has no mapped neighbor to take after (an otherwise blank sector). */
    private static final String DEFAULT_FILL_TERRAIN = "Plains";

    /**
     * Initializes the campaign state given a contract, campaign and contract definition
     */
    public static void initializeCampaignState(AbstractContract contract, Campaign campaign,
          StratConContractDefinition contractDefinition) {
        StratConCampaignState campaignState = new StratConCampaignState(contract);

        // dependency: this is required here in order for scenario initialization to
        // work properly
        contract.setStratConCampaignState(campaignState);

        // Fixed for the contract's life, as its Scale was worked out under it: StratCon counts how often things come in
        // the same terms (see StratConSpawnRates#getSpawnScale)
        StratConSpawnRates.recordSupportPointsFactoredIntoScale(campaign.getCampaignOptions(), campaignState);

        // First, initialize the proper number of tracks. Then: for each objective:
        // step 1: calculate objective count if scaled, multiply # required lances by factor, round up, otherwise just
        // fixed number
        // step 2: evenly distribute objectives through tracks if uneven number is remaining, distribute randomly
        // when objective is specific scenario victory, place specially flagged scenarios when objective is
        // allied/hostile facility, place those facilities

        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        boolean isUseMaplessMode = campaignOptions.isUseStratConMaplessMode();

        // Resolve the contract's destination planet once (not the campaign's current location); its data drives every
        // sector's size and temperature.
        PlanetProfile planetProfile = PlanetProfile.from(contract, campaign);

        // Decide how many sectors to generate and how large each one is. The planner always returns at least one
        // sector, so no separate zero-sector fallback is needed.
        List<SectorSpec> sectorSpecs = StratConSectorPlanner.generateSectorSpecs(contract.getScale(),
              campaignOptions.get(CampaignOption.STRAT_CON_SECTOR_COUNT_METHOD),
              maximumTeamsPerSector(planetProfile,
                    campaignOptions.get(CampaignOption.STRAT_CON_SECTOR_SIZE_MULTIPLIER)));

        // Ares Conventions: when both the employer and the enemy are signatories, urban targeting is off-limits.
        int year = campaign.getLocalDate().getYear();
        boolean allowCities = !(contract.getEmployerFaction().isAresConventionsSignatory(year) &&
                                      contract.getEnemyFaction().isAresConventionsSignatory(year));

        // Sectors are named after the Greek alphabet in order (Sector Alpha, Sector Beta, ...). When there are more
        // sectors than letters the letters wrap around, so first tally how many sectors will share each letter; any
        // letter used more than once is disambiguated with a running suffix (Sector Alpha-1, Sector Alpha-2, ...).
        Alphabet[] greekLetters = Alphabet.values();
        int[] letterTotals = new int[greekLetters.length];
        for (int index = 0; index < sectorSpecs.size(); index++) {
            letterTotals[index % greekLetters.length]++;
        }
        int[] letterSeen = new int[greekLetters.length];

        for (int index = 0; index < sectorSpecs.size(); index++) {
            int scenarioOdds = getDeploymentEncounterOdds(contractDefinition);
            int deploymentTime = isUseMaplessMode ? 0 : getDeploymentTime(contractDefinition);

            StratConTrackState track = initializeTrackState(sectorSpecs.get(index),
                  planetProfile,
                  campaignOptions,
                  allowCities,
                  scenarioOdds,
                  deploymentTime);

            int letterIndex = index % greekLetters.length;
            String greek = greekLetters[letterIndex].getGreek();
            if (letterTotals[letterIndex] > 1) {
                track.setDisplayableName(String.format("Sector %s-%d", greek, ++letterSeen[letterIndex]));
            } else {
                track.setDisplayableName(String.format("Sector %s", greek));
            }
            campaignState.addTrack(track);
        }

        seedCampaignState(contract, campaign, contractDefinition, campaignState, contract.getStartDate());
    }

    /**
     * Seeds a campaign state's existing tracks with everything the contract definition calls for: the briefing,
     * objectives and facilities, global scenario modifiers, the scheduled strategic scenarios and points of interest,
     * any special mechanics, required victory points, and starting Support Points.
     *
     * <p>Split out of {@link #initializeCampaignState} so a running contract whose objective changes can have its new
     * objectives laid over the map it already has (see {@link #reseedForNewObjective}).</p>
     *
     * @param fromDate the first day to schedule anything on: the contract's start date when it is accepted, and the
     *                 current day when a running contract is seeded again, so nothing is scheduled in the past to
     *                 arrive all at once
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void seedCampaignState(AbstractContract contract, Campaign campaign,
          StratConContractDefinition contractDefinition, StratConCampaignState campaignState,
          @Nullable LocalDate fromDate) {
        StratConContractFacilityProfile facilityProfile = contractDefinition.getFacilityProfile();
        String facilityBriefing = ((facilityProfile == null) || (facilityProfile.getBriefing() == null)) ?
                                        "" :
                                        "<br/>" + facilityProfile.getBriefing();
        campaignState.setBriefingText(contractDefinition.getBriefing() +
                                            facilityBriefing +
                                            "<br/>" +
                                            contract.getCommandRights().getStratConText());
        campaignState.setAllowEarlyVictory(contractDefinition.isAllowEarlyVictory());

        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        boolean isUseMaplessMode = campaignOptions.isUseStratConMaplessMode();

        // A running contract seeded again keeps the facilities it has, and they keep their hexes.
        Set<StratConFacility> existingFacilities = new HashSet<>();
        for (StratConTrackState track : campaignState.getTracks()) {
            existingFacilities.addAll(track.getFacilities().values());
        }

        // now seed the tracks with objectives and facilities
        boolean isFactorSupportPointsIntoScale =
              campaignOptions.get(CampaignOption.USE_CHAOS_SCALE_SUPPORT_POINT_CONVERSION);
        FacilityTier objectiveTier = adjustTier(facilityProfile,
              getFacilityTier(contract.getScale(), isFactorSupportPointsIntoScale, true));
        if (!isUseMaplessMode) {
            for (ObjectiveParameters objectiveParams : contractDefinition.getObjectiveParameters()) {
                int objectiveCount;
                if (objectiveParams.objectiveCount > 0) {
                    objectiveCount = (int) objectiveParams.objectiveCount;
                } else if (isFacilityObjective(objectiveParams.objectiveType)) {
                    objectiveCount = getObjectiveFacilityCount(contract.getScale(), isFactorSupportPointsIntoScale);
                } else {
                    objectiveCount = (int) max(1, -objectiveParams.objectiveCount * contract.getScale());
                }

                List<Integer> trackObjects = trackObjectDistribution(objectiveCount, campaignState.getTrackCount());

                for (int x = 0; x < trackObjects.size(); x++) {
                    int numObjects = trackObjects.get(x);

                    switch (objectiveParams.objectiveType) {
                        case SpecificScenarioVictory:
                            // Specific-scenario objectives are no longer all placed up front. They spawn over the
                            // contract's months, driven by the contract's scenario schedule - see
                            // spawnScheduledStrategicScenarios, called from the daily StratCon lifecycle.
                            break;
                        case AlliedFacilityControl:
                            initializeTrackFacilities(campaignState.getTrack(x),
                                  numObjects,
                                  ForceAlignment.Allied,
                                  StrategicObjectiveType.AlliedFacilityControl,
                                  objectiveParams.objectiveScenarioModifiers,
                                  objectiveTier,
                                  facilityProfile);
                            break;
                        case HostileFacilityControl:
                        case FacilityDestruction:
                            initializeTrackFacilities(campaignState.getTrack(x),
                                  numObjects,
                                  ForceAlignment.Opposing,
                                  objectiveParams.objectiveType,
                                  objectiveParams.objectiveScenarioModifiers,
                                  objectiveTier,
                                  facilityProfile);
                            break;
                        case PointOfInterest:
                            // Point of interest objectives are not placed up front either. They appear over the
                            // contract's months on a schedule rolled below - see schedulePointsOfInterest.
                            break;
                        case AnyScenarioVictory:
                            // set up a "win X scenarios" objective
                            StratConStrategicObjective sso = new StratConStrategicObjective();
                            sso.setDesiredObjectiveCount(numObjects);
                            sso.setObjectiveType(StrategicObjectiveType.AnyScenarioVictory);
                            campaignState.getTrack(x).addStrategicObjective(sso);

                            // modifiers defined for "any scenario" by definition apply to any scenario
                            // so they get added to the global campaign modifiers. Use sparingly since
                            // this can snowball pretty quickly.
                            if (objectiveParams.objectiveScenarioModifiers != null) {
                                for (String modifier : objectiveParams.objectiveScenarioModifiers) {
                                    if (!campaignState.getGlobalScenarioModifiers().contains(modifier)) {
                                        campaignState.getGlobalScenarioModifiers().add(modifier);
                                    }
                                }
                            }

                            break;
                    }
                }
            }
        }

        // if any modifiers are to be applied across all scenarios in the campaign
        // do so here; do not add duplicates
        if (contractDefinition.getGlobalScenarioModifiers() != null) {
            for (String modifier : contractDefinition.getGlobalScenarioModifiers()) {
                if (!campaignState.getGlobalScenarioModifiers().contains(modifier)) {
                    campaignState.getGlobalScenarioModifiers().add(modifier);
                }
            }
        }

        // Non-objective facilities. Without a facility profile, they are the defender's: allied on a defensive contract
        // and hostile on an offensive one. The objective facilities placed above are the only facilities so far. Those
        // the defender owns count against the scale's share; the other side's objective facilities do not, or they
        // would crowd out the defender's own. With a profile, the profile splits them between the sides, all objective
        // facilities count against the share, and an anchor facility may be placed first.
        if (!isUseMaplessMode) {
            FacilityTier facilityTier = adjustTier(facilityProfile,
                  getFacilityTier(contract.getScale(), isFactorSupportPointsIntoScale, false));
            double density = getFacilityDensity(campaignOptions, facilityProfile);
            boolean isOpForPresent = !contract.isPeaceful();

            if ((facilityProfile == null) || (facilityProfile.getAlliedShare() == null)) {
                ForceAlignment facilityOwner = contract.isPlayerAttacker() ?
                                                     ForceAlignment.Opposing :
                                                     ForceAlignment.Allied;
                int objectiveFacilityCount = countFacilitiesOwnedBy(campaignState.getTracks(), facilityOwner);
                int facilityCount = getNonObjectiveFacilityCount(contract.getScale(),
                      isFactorSupportPointsIntoScale,
                      objectiveFacilityCount,
                      density);
                if ((facilityOwner == ForceAlignment.Opposing) && !isOpForPresent) {
                    facilityCount = 0;
                }
                placeNonObjectiveFacilities(campaignState, facilityCount, facilityOwner, facilityTier,
                      facilityProfile);
            } else {
                int objectiveFacilityCount = countFacilitiesOwnedBy(campaignState.getTracks(), ForceAlignment.Allied)
                                                   + countFacilitiesOwnedBy(campaignState.getTracks(),
                      ForceAlignment.Opposing);
                int facilityCount = getNonObjectiveFacilityCount(contract.getScale(),
                      isFactorSupportPointsIntoScale,
                      objectiveFacilityCount,
                      density);
                int alliedCount = (int) Math.round(facilityCount * facilityProfile.getAlliedShare());
                int hostileCount = isOpForPresent ? facilityCount - alliedCount : 0;

                FacilityType anchorType = facilityProfile.getAnchorType();
                boolean isAnchorAllowed = isOpForPresent
                                                || (facilityProfile.getAnchorOwner() != ForceAlignment.Opposing);
                if ((anchorType != null) && isAnchorAllowed
                          && placeAnchorFacility(campaignState, facilityProfile, facilityTier)) {
                    if (facilityProfile.getAnchorOwner() == ForceAlignment.Opposing) {
                        hostileCount = max(0, hostileCount - 1);
                    } else {
                        alliedCount = max(0, alliedCount - 1);
                    }
                }

                placeNonObjectiveFacilities(campaignState, alliedCount, ForceAlignment.Allied, facilityTier,
                      facilityProfile);
                placeNonObjectiveFacilities(campaignState, hostileCount, ForceAlignment.Opposing, facilityTier,
                      facilityProfile);
            }
        }

        // Now that facilities exist, fold the planet-owner's facilities into each sector's road network via the GM's
        // sector-generation strategy (a road-less generator ignores this). Facilities are only placed outside mapless.
        // Before that, a side left with facilities but no source of supply in a sector is given one, so the roads and
        // supply routes laid next can reach it.
        if (!isUseMaplessMode) {
            for (StratConTrackState track : campaignState.getTracks()) {
                addMissingSupplySources(track, contract, campaign);
                connectFacilitiesToRoads(track, contract, campaign);
                relocateUnroutedFacilities(track, contract, campaign, existingFacilities);
            }
        }

        // A new contract has placed nothing yet, so its point of interest ledger starts empty rather than from the map.
        campaignState.setPointOfInterestLedgerSeeded(true);

        // Normal scenarios are not scheduled up front: they are rolled for each week (see StratConScenarioTempo).

        // Pre-roll the days on which each strategic-objective scenario, and each point of interest, appears over the
        // contract's run.
        if (!isUseMaplessMode) {
            boolean isContractsUseSpecialMechanics =
                  campaignOptions.get(CampaignOption.CONTRACTS_USE_SPECIAL_MECHANICS);
            // Fixed for the contract's life, so the rules acting on what is set up below match it even if the option
            // is changed mid-contract. Left false in mapless play, where none of it is set up.
            campaignState.setContractsUseSpecialMechanics(isContractsUseSpecialMechanics);

            // Most contracts with special points of interest get no Essential scenarios: those points of interest, and
            // the combat bonus paid for each one dealt with, take their place. Nor does a contract whose definition
            // has no Essential scenarios to fight.
            if (usesEssentialScenarios(contract, isContractsUseSpecialMechanics)) {
                scheduleStrategicScenarioSpawnDates(contract, campaignState, fromDate);
            }

            schedulePointsOfInterest(contract, contractDefinition, campaignState, isContractsUseSpecialMechanics,
                  fromDate, 0, Map.of());

            // The enemy's engineers and its attacks on the facilities held by the player and the employer. Single Drop
            // play keeps to its one scenario a week and has no enemy facility activity, so it schedules none.
            if (!campaignOptions.isUseStratConSinglesMode()) {
                StratConEnemyFacilityActivity.scheduleEnemyEngineers(contract, campaignState, fromDate);
                StratConFacilityAttacks.scheduleFacilityAttacks(contract, campaignState, fromDate);
            }

            // A Diversionary Raid's strategic objective is to escalate the fighting, rather than to hit any one target.
            if (isContractsUseSpecialMechanics && contract.getObjectiveType().isDiversionaryRaid()) {
                StratConEscalation.addDiversionaryRaidObjective(contract, campaignState);
            }

            // A Garrison Duty contract starts with its Escalation - the unrest the garrison must calm - at its maximum.
            if (isContractsUseSpecialMechanics) {
                StratConEscalation.startEscalation(contract, campaignState);
            }

            // A Recon Raid's sectors must each be scouted, alongside its Essential scenarios.
            if (StratConReconnaissance.usesReconnaissance(contract, isContractsUseSpecialMechanics)) {
                StratConReconnaissance.addReconnaissanceObjectives(campaignState);
            }
        }

        // Required victory points depend on the StratCon state
        contract.setRequiredVictoryPoints(ContractCharacteristics.bakeRequiredVictoryPoints(
              AbstractContractGeneration.determineRequiredVictoryPoints(contract), contract));

        // Determine starting Support Points
        negotiateInitialSupportPoints(campaign, contract);
    }

    /**
     * Lays a running contract's new objectives over the StratCon map it already has, after its objective type has
     * changed (for example, a defensive contract regenerated as Guerrilla Warfare when its employer loses the planet).
     *
     * <p>The sectors, their terrain, and any forces deployed to them are kept. Everything the old objective type set
     * up is cleared: strategic objectives (facilities that were objectives remain, as ordinary facilities), points of
     * interest placed or still to come, the Essential scenarios still to come, the enemy engineers and facility attacks
     * still to come, global scenario modifiers, Escalation, Victory Points and Support Points. The tracks' scenario
     * odds and deployment times are re-rolled for the new definition, and then the map is seeded as a new contract's
     * would be (see {@link #seedCampaignState}), except that everything is scheduled from the current day on rather
     * than from the contract's start.</p>
     *
     * <p>Normal scenarios already rolled for this week, and scenarios already on the map, are kept: they belong to the
     * sectors, which stay.</p>
     *
     * <p>Facility ownership is left to the caller; this method does not change who holds what.</p>
     *
     * @param contract           the contract, already carrying its new objective type, terms, and schedule
     * @param campaign           the current campaign
     * @param contractDefinition the StratCon definition of the contract's new objective type
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void reseedForNewObjective(AbstractContract contract, Campaign campaign,
          StratConContractDefinition contractDefinition) {
        StratConCampaignState campaignState = contract.getStratConCampaignState();
        if (campaignState == null) {
            return;
        }

        boolean isUseMaplessMode = campaign.getCampaignOptions().isUseStratConMaplessMode();
        for (StratConTrackState track : campaignState.getTracks()) {
            track.setStrategicObjectives(new ArrayList<>());
            for (StratConFacility facility : track.getFacilities().values()) {
                facility.setStrategicObjective(false);
            }
            track.setPointsOfInterest(new ArrayList<>());

            track.setScenarioOdds(getDeploymentEncounterOdds(contractDefinition));
            track.setDeploymentTime(isUseMaplessMode ? 0 : getDeploymentTime(contractDefinition));
        }

        campaignState.getStrategicScenarioSpawnDates().clear();
        campaignState.getScheduledPointsOfInterest().clear();
        campaignState.getEnemyEngineerDates().clear();
        campaignState.getFacilityAttackDates().clear();
        campaignState.setGlobalScenarioModifiers(new ArrayList<>());
        campaignState.setEscalation(0);
        campaignState.setVictoryPoints(0);
        campaignState.setSupportPoints(0);

        seedCampaignState(contract, campaign, contractDefinition, campaignState, campaign.getLocalDate());
    }

    /**
     * Pre-rolls, at contract start, the calendar day each strategic-objective scenario will appear on.
     *
     * <p>The contract's scenario schedule ({@link mekhq.campaign.mission.contract.contractData.ContractIntensityData})
     * gives, per contract month, how many strategic scenarios appear that month. Each such scenario is assigned an
     * independent random day within that month's window, so they trickle in over the month rather than all landing on
     * the first day. The dates are stored on the campaign state and drained by the daily StratCon lifecycle, which
     * spawns whatever is due via {@link #spawnScheduledStrategicScenarios}. Only days on or after {@code fromDate} are
     * kept, so a schedule rolled again partway through the contract leaves the days already past alone.</p>
     *
     * <p>Schedule entries at or beyond the contract's final month are folded into that final month's window, so a
     * schedule longer than the contract still delivers every scenario (its tail lands in the last month); a schedule
     * shorter than the contract simply leaves the later months empty. Does nothing without a settled start date or a
     * schedule.</p>
     *
     * @param contract      the contract whose schedule is being laid out
     * @param campaignState the campaign state to store the rolled spawn dates on
     * @param fromDate      the first day to keep; the contract's start date when it is accepted
     */
    static void scheduleStrategicScenarioSpawnDates(AbstractContract contract, StratConCampaignState campaignState,
          @Nullable LocalDate fromDate) {
        LocalDate startDate = contract.getStartDate();
        List<Integer> schedule = contract.getScenarioSchedule();
        if ((startDate == null) || schedule.isEmpty()) {
            return;
        }

        for (LocalDate spawnDate : rollSpawnDates(startDate, schedule, contract.getLengthInMonths())) {
            if ((fromDate == null) || !spawnDate.isBefore(fromDate)) {
                campaignState.addStrategicScenarioSpawnDate(spawnDate);
            }
        }
    }

    /**
     * Turns a per-month schedule into calendar days: each item in a month gets an independent random day within that
     * month's window, so items trickle in over the month rather than all landing on its first day.
     *
     * <p>Schedule entries at or beyond the contract's final month are folded into that final month's window, so a
     * schedule longer than the contract still delivers every item (its tail lands in the last month); a schedule
     * shorter than the contract simply leaves the later months empty.</p>
     *
     * @param startDate      the contract's start date, which opens its first month
     * @param schedule       the per-month item counts
     * @param lengthInMonths the contract's length in months
     *
     * @return one day per scheduled item, in schedule order
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Public so tests, and the other schedules laid out month by month (see layOutSpawnDates), share the calendar rules.
    public static List<LocalDate> rollSpawnDates(LocalDate startDate, List<Integer> schedule, int lengthInMonths) {
        List<LocalDate> spawnDates = new ArrayList<>();
        int contractMonths = max(1, lengthInMonths);

        for (int entry = 0; entry < schedule.size(); entry++) {
            int itemsThisMonth = schedule.get(entry);
            if (itemsThisMonth <= 0) {
                continue;
            }

            // Entries past the final month share that month's window, so none are stranded by a short contract.
            int month = min(entry, contractMonths - 1);
            LocalDate windowStart = startDate.plusMonths(month);
            LocalDate windowEnd = startDate.plusMonths(month + 1L);
            int windowDays = (int) ChronoUnit.DAYS.between(windowStart, windowEnd);

            for (int item = 0; item < itemsThisMonth; item++) {
                LocalDate spawnDate = (windowDays > 0) ?
                                            windowStart.plusDays(Compute.randomInt(windowDays)) :
                                            windowStart;
                spawnDates.add(spawnDate);
            }
        }

        return spawnDates;
    }

    /**
     * Lays a per-month schedule out as calendar days (see {@link #rollSpawnDates}), the way the schedules that run to
     * the contract's last day - Deployment Orders, ordinary points of interest, enemy engineers and facility attacks -
     * share. A day on or after the contract's last day is moved to the day before, so whatever falls on it has a chance
     * to be dealt with. Only days from {@code fromDate} on are kept, so a schedule laid out again partway through
     * leaves the days already past alone.
     *
     * @param startDate      the contract's start date, which opens its first month
     * @param endDate        the contract's end date, or {@code null} for none to keep days before
     * @param schedule       the per-month item counts
     * @param lengthInMonths the contract's length in months
     * @param fromDate       the first day to keep, or {@code null} to keep every day
     *
     * @return one day per item kept, in schedule order
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static List<LocalDate> layOutSpawnDates(LocalDate startDate, @Nullable LocalDate endDate,
          List<Integer> schedule, int lengthInMonths, @Nullable LocalDate fromDate) {
        List<LocalDate> spawnDates = new ArrayList<>();
        for (LocalDate spawnDate : rollSpawnDates(startDate, schedule, lengthInMonths)) {
            if ((endDate != null) && endDate.isAfter(startDate) && !spawnDate.isBefore(endDate)) {
                spawnDate = endDate.minusDays(1);
            }
            if ((fromDate == null) || !spawnDate.isBefore(fromDate)) {
                spawnDates.add(spawnDate);
            }
        }
        return spawnDates;
    }

    /**
     * Schedules every point of interest the contract definition asks for, both strategic objectives and ordinary ones,
     * to appear over the contract's run instead of all at once - the way strategic-objective scenarios do.
     *
     * <p>Point of interest objectives are a fixed number, spread across the contract's months by the Track Intensity
     * Tables (see {@link TrackIntensityTable#rollScheduleForCount}). Ordinary points of interest come
     * {@value StratConSpawnRates#NAV_POINTS_PER_SCALE} a month per point of Scale (see
     * {@link #scheduleOrdinaryPointsOfInterest}). Each month's points of interest then get random days within it (see
     * {@link #rollSpawnDates}), and are stored on the campaign state for the daily StratCon lifecycle to place as their
     * days come (see {@link #spawnScheduledPointOfInterest}). Which point of interest lands on which day
     * is shuffled, so types are not bunched together.</p>
     *
     * <p>When the "Contracts Use Special Mechanics" option is on, a contract type with a special point of interest (see
     * {@link #getSpecialPointOfInterestTypeId}) ignores its definition's points of interest and schedules its special
     * ones instead (see {@link #scheduleSpecialPointsOfInterest}), and a Recon Raid schedules none at all (see
     * {@link StratConReconnaissance}). With it off, every contract schedules its definition's points of interest.</p>
     *
     * <p>Whatever else it schedules, every contract also schedules the Deployment Orders its command rights call for
     * (see {@link StratConDeploymentOrders}).</p>
     *
     * <p>Does nothing more if the contract asks for no points of interest, or has no settled start date.</p>
     *
     * @param contract                        the contract being accepted
     * @param contractDefinition              its StratCon contract definition
     * @param campaignState                   the campaign state to store the scheduled points of interest on
     * @param isContractsUseSpecialMechanics  whether the "Contracts Use Special Mechanics" option is on
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so scheduling can be tested without standing up a whole contract.
    static void schedulePointsOfInterest(AbstractContract contract, StratConContractDefinition contractDefinition,
          StratConCampaignState campaignState, boolean isContractsUseSpecialMechanics) {
        schedulePointsOfInterest(contract, contractDefinition, campaignState, isContractsUseSpecialMechanics,
              contract.getStartDate(), 0, Map.of());
    }

    /**
     * As {@link #schedulePointsOfInterest(AbstractContract, StratConContractDefinition, StratConCampaignState, boolean,
     * boolean)}, but for a schedule rolled from a given day on, after some points of interest have already been placed
     * or fallen due (see {@link StratConScenarioTempo#regenerateSchedules}).
     *
     * <p>Special points of interest are rolled for the whole contract as usual, and only the days from
     * {@code fromDate} on are kept; the marks already made count against what is marked now. Ordinary points of
     * interest are rolled for the whole contract the same way. A definition's point of interest objectives are a fixed
     * number, so those already placed or due are taken off it, and the rest are spread across the contract's remaining
     * months instead.</p>
     *
     * @param contract                        the contract
     * @param contractDefinition              its StratCon contract definition
     * @param campaignState                   the campaign state to store the scheduled points of interest on
     * @param isContractsUseSpecialMechanics  whether the contract uses its type's special mechanics
     * @param fromDate                        the first day to schedule on; the contract's start date when it is
     *                                        accepted
     * @param committedCount                  how many point of interest objectives have already been placed or fallen
     *                                        due
     * @param alreadyMarkedCounts             how many of those were marked under each initial state key
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void schedulePointsOfInterest(AbstractContract contract, StratConContractDefinition contractDefinition,
          StratConCampaignState campaignState, boolean isContractsUseSpecialMechanics, @Nullable LocalDate fromDate,
          int committedCount, Map<String, Integer> alreadyMarkedCounts) {
        // Deployment Orders come from the contract's command rights rather than its type, so every contract gets them,
        // whatever else it schedules.
        StratConDeploymentOrders.scheduleDeploymentOrders(contract, campaignState, fromDate);

        // A Recon Raid using special mechanics has no other points of interest: its sectors are scouted instead.
        if (StratConReconnaissance.usesReconnaissance(contract, isContractsUseSpecialMechanics)) {
            return;
        }

        String specialTypeId = getSpecialPointOfInterestTypeId(contract, isContractsUseSpecialMechanics);
        if (specialTypeId != null) {
            scheduleSpecialPointsOfInterest(contract, campaignState, specialTypeId, fromDate, alreadyMarkedCounts);
            return;
        }

        scheduleOrdinaryPointsOfInterest(contract, contractDefinition, campaignState, fromDate);

        List<StratConScheduledPointOfInterest> requestedPointsOfInterest =
              getRequestedObjectivePointsOfInterest(contractDefinition, contract.getScale());
        // Those already placed or due are taken off at random, since which type each was drawn as is not remembered.
        int removedCount = min(committedCount, requestedPointsOfInterest.size());
        for (int index = 0; index < removedCount; index++) {
            requestedPointsOfInterest.remove(Compute.randomInt(requestedPointsOfInterest.size()));
        }
        if (requestedPointsOfInterest.isEmpty()) {
            return;
        }

        LocalDate startDate = contract.getStartDate();
        if (startDate == null) {
            LOGGER.warn("Contract {} has no start date, so its {} points of interest cannot be scheduled.",
                  contract.getName(),
                  requestedPointsOfInterest.size());
            return;
        }

        // Spread across the months still to come: from the start date on acceptance, from fromDate when rolled again.
        LocalDate windowStart = ((fromDate == null) || fromDate.isBefore(startDate)) ? startDate : fromDate;
        int elapsedMonths = (int) ChronoUnit.MONTHS.between(startDate, windowStart);
        int remainingMonths = max(1, contract.getLengthInMonths() - elapsedMonths);
        List<Integer> schedule = TrackIntensityTable.rollScheduleForCount(remainingMonths,
              requestedPointsOfInterest.size());

        List<LocalDate> spawnDates = rollSpawnDates(windowStart, schedule, remainingMonths);
        LocalDate endDate = contract.getEndingDate();
        if ((endDate != null) && endDate.isAfter(windowStart)) {
            spawnDates.replaceAll(spawnDate -> spawnDate.isBefore(endDate) ? spawnDate : endDate.minusDays(1));
        }

        int scheduledCount = min(requestedPointsOfInterest.size(), spawnDates.size());
        for (int index = 0; index < scheduledCount; index++) {
            StratConScheduledPointOfInterest scheduledPointOfInterest =
                  requestedPointsOfInterest.remove(Compute.randomInt(requestedPointsOfInterest.size()));
            scheduledPointOfInterest.setSpawnDate(spawnDates.get(index));
            campaignState.addScheduledPointOfInterest(scheduledPointOfInterest);
        }
    }

    /**
     * Schedules a contract definition's ordinary (non-objective) points of interest. They come as often as special points
     * of interest do (see {@link #scheduleSpecialPointsOfInterest}): {@value StratConSpawnRates#NAV_POINTS_PER_SCALE}
     * a month per point of Scale, rounded normally and never below one. Each one's type is drawn from the
     * definition's {@code pointsOfInterest}, weighted by the size of each entry's count (see
     * {@link #getOrdinaryPointOfInterestWeights}).
     *
     * <p>The schedule is rolled for the whole contract and only the days from {@code fromDate} on are kept, so a
     * schedule rolled again partway through leaves the days already past alone.</p>
     *
     * @param contract                        the contract
     * @param contractDefinition              its StratCon contract definition
     * @param campaignState                   the campaign state to store the scheduled points of interest on
     * @param fromDate                        the first day to keep; the contract's start date when it is accepted
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void scheduleOrdinaryPointsOfInterest(AbstractContract contract,
          StratConContractDefinition contractDefinition, StratConCampaignState campaignState,
          @Nullable LocalDate fromDate) {
        Map<String, Double> weights = getOrdinaryPointOfInterestWeights(contractDefinition);
        LocalDate startDate = contract.getStartDate();
        if (weights.isEmpty() || (startDate == null)) {
            return;
        }

        double totalWeight = 0;
        for (double weight : weights.values()) {
            totalWeight += weight;
        }

        // As many as the contract's special points of interest would be (see StratConSpawnRates)
        List<Integer> schedule = StratConSpawnRates.getMonthlySchedule(contract,
              StratConSpawnRates.isFactorSupportPointsIntoScale(campaignState),
              StratConSpawnRates.NAV_POINTS_PER_SCALE);

        for (LocalDate spawnDate : layOutSpawnDates(startDate, contract.getEndingDate(), schedule,
              contract.getLengthInMonths(), fromDate)) {
            String typeId = drawWeightedTypeId(weights, totalWeight);
            campaignState.addScheduledPointOfInterest(new StratConScheduledPointOfInterest(spawnDate, typeId, false));
        }
    }

    private static String drawWeightedTypeId(Map<String, Double> weights, double totalWeight) {
        double roll = Compute.randomFloat() * totalWeight;
        String lastTypeId = null;
        for (Map.Entry<String, Double> entry : weights.entrySet()) {
            lastTypeId = entry.getKey();
            roll -= entry.getValue();
            if (roll < 0) {
                return lastTypeId;
            }
        }
        // Only reached through rounding at the very top of the range.
        return lastTypeId;
    }

    /**
     * Decides which special point of interest, if any, a contract uses in place of its definition's own. Special points
     * of interest belong to the "Contracts Use Special Mechanics" option; which contract types have one, and which, is
     * set out in {@link StratConContractMechanics}.
     *
     * <p>A contract with special points of interest schedules them in place of its definition's points of interest
     * (see {@link #scheduleSpecialPointsOfInterest}). Most also replace the contract's Essential scenarios (see
     * {@link #isReplacingEssentialScenarios}).</p>
     *
     * @param contract                       the contract
     * @param isContractsUseSpecialMechanics whether the "Contracts Use Special Mechanics" option is on
     *
     * @return the type ID of the contract's special point of interest, or {@code null} if it has none
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so the decision can be tested directly.
    static @Nullable String getSpecialPointOfInterestTypeId(AbstractContract contract,
          boolean isContractsUseSpecialMechanics) {
        if (!isContractsUseSpecialMechanics) {
            return null;
        }

        return StratConContractMechanics.forContract(contract).pointOfInterestTypeId();
    }

    /**
     * Decides whether a contract's special points of interest (see {@link #getSpecialPointOfInterestTypeId}) replace
     * its Essential scenarios. Most do: such a contract gets no Essential scenarios, and the combat bonus is paid for
     * each special point of interest dealt with instead. Relief Duty, Cadre Duty, Planetary Assault, Security Duty, and
     * Garrison Duty contracts keep their Essential scenarios alongside theirs (see
     * {@link StratConContractMechanics#isReplacingEssentialScenarios}).
     *
     * @param contract                       the contract
     * @param isContractsUseSpecialMechanics whether the "Contracts Use Special Mechanics" option is on
     *
     * @return {@code true} if the contract gets no Essential scenarios
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so the decision can be tested directly.
    static boolean isReplacingEssentialScenarios(AbstractContract contract, boolean isContractsUseSpecialMechanics) {
        return isContractsUseSpecialMechanics
                     && StratConContractMechanics.forContract(contract).isReplacingEssentialScenarios();
    }

    /**
     * Decides whether a contract fights Essential scenarios: its special points of interest do not replace them (see
     * {@link #isReplacingEssentialScenarios}), and its StratCon definition has a
     * {@link StrategicObjectiveType#SpecificScenarioVictory} objective to draw them from. Without one there is nothing
     * to spawn, so such a contract gets none, and no combat bonus is projected for them.
     *
     * @param contract                       the contract
     * @param isContractsUseSpecialMechanics whether the "Contracts Use Special Mechanics" option is on
     *
     * @return {@code true} if the contract's Essential scenarios are scheduled and spawned
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean usesEssentialScenarios(AbstractContract contract, boolean isContractsUseSpecialMechanics) {
        if (isReplacingEssentialScenarios(contract, isContractsUseSpecialMechanics)) {
            return false;
        }

        return getEssentialScenarioObjective(
              StratConContractDefinition.getContractDefinition(contract.getObjectiveType())) != null;
    }

    /**
     * @param definition a StratCon contract definition, or {@code null}
     *
     * @return its {@link StrategicObjectiveType#SpecificScenarioVictory} objective, whose template pool Essential
     *       scenarios are drawn from; {@code null} if it has none. Every shipped definition has at most one.
     *
     * @author Illiani
     * @since 0.51.01
     */
    static @Nullable ObjectiveParameters getEssentialScenarioObjective(@Nullable StratConContractDefinition definition) {
        if ((definition == null) || (definition.getObjectiveParameters() == null)) {
            return null;
        }

        for (ObjectiveParameters objectiveParams : definition.getObjectiveParameters()) {
            if (objectiveParams.getObjectiveType() == StrategicObjectiveType.SpecificScenarioVictory) {
                return objectiveParams;
            }
        }
        return null;
    }

    /**
     * Decides whether a special point of interest type is a strategic objective (see
     * {@link StratConContractMechanics#isPointOfInterestObjective}). A type no contract uses as its special point of
     * interest counts as one.
     *
     * @param typeId the type ID of a special point of interest
     *
     * @return {@code true} if each point of interest of the type is a strategic objective
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so the decision can be tested directly.
    static boolean isSpecialPointOfInterestObjective(String typeId) {
        StratConContractMechanics mechanics = StratConContractMechanics.forPointOfInterestTypeId(typeId);
        return (mechanics == null) || mechanics.isPointOfInterestObjective();
    }

    /**
     * Schedules a contract's special points of interest (see {@link #getSpecialPointOfInterestTypeId}). Each is a
     * strategic objective if its type is one (see {@link #isSpecialPointOfInterestObjective}).
     *
     * <p>{@value StratConSpawnRates#NAV_POINTS_PER_SCALE} come each month per point of Scale, rounded normally and never
     * below one (see {@link StratConSpawnRates}). Each month's points of interest then get random days within it (see
     * {@link #rollSpawnDates}), and the type's behavior is told of the whole schedule (see
     * {@link IStratConPointOfInterestBehavior#onScheduled}).</p>
     *
     * <p>Does nothing if the contract has no settled start date.</p>
     *
     * @param contract                        the contract being accepted
     * @param campaignState                   the campaign state to store the scheduled points of interest on
     * @param typeId                          the type ID of the special point of interest to schedule
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so scheduling can be tested without standing up a whole contract.
    static void scheduleSpecialPointsOfInterest(AbstractContract contract, StratConCampaignState campaignState,
          String typeId) {
        scheduleSpecialPointsOfInterest(contract, campaignState, typeId, contract.getStartDate(), Map.of());
    }

    /**
     * As {@link #scheduleSpecialPointsOfInterest(AbstractContract, StratConCampaignState, boolean, String)}, but
     * keeping only the days from {@code fromDate} on, with the marks already made earlier in the contract counting
     * against what is marked now (see {@link IStratConPointOfInterestBehavior#onScheduled(List, AbstractContract,
     * Map)}).
     *
     * @param contract                        the contract
     * @param campaignState                   the campaign state to store the scheduled points of interest on
     * @param typeId                          the type ID of the special point of interest to schedule
     * @param fromDate                        the first day to keep; the contract's start date when it is accepted
     * @param alreadyMarkedCounts             how many points of interest earlier in the contract were marked under
     *                                        each initial state key
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void scheduleSpecialPointsOfInterest(AbstractContract contract, StratConCampaignState campaignState,
          String typeId, @Nullable LocalDate fromDate, Map<String, Integer> alreadyMarkedCounts) {
        LocalDate startDate = contract.getStartDate();
        if (startDate == null) {
            LOGGER.warn("Contract {} has no start date, so its {} points of interest cannot be scheduled.",
                  contract.getName(),
                  typeId);
            return;
        }

        // A scale-0 contract (auto-scaled from an empty hangar) still gets one a month, or it would have no objectives.
        List<Integer> schedule = StratConSpawnRates.getMonthlySchedule(contract,
              StratConSpawnRates.isFactorSupportPointsIntoScale(campaignState),
              StratConSpawnRates.NAV_POINTS_PER_SCALE);

        boolean isStrategicObjective = isSpecialPointOfInterestObjective(typeId);
        List<StratConScheduledPointOfInterest> scheduledPointsOfInterest = new ArrayList<>();
        for (LocalDate spawnDate : rollSpawnDates(startDate, schedule, contract.getLengthInMonths())) {
            if ((fromDate == null) || !spawnDate.isBefore(fromDate)) {
                scheduledPointsOfInterest.add(new StratConScheduledPointOfInterest(spawnDate, typeId,
                      isStrategicObjective));
            }
        }

        // Anything a type settles up front - such as which leads pan out - is settled now, so it cannot be gamed later.
        // The behavior is found through the type's definition, as a placed point of interest's is, so the two agree.
        StratConPointOfInterestDefinition definition = StratConPointOfInterestDefinitions.getDefinition(typeId);
        if (definition == null) {
            LOGGER.warn("Point of interest type {} is not defined, so nothing is settled for it when contract {} is "
                              + "accepted.", typeId, contract.getName());
        } else {
            StratConPointOfInterestBehaviors.getBehavior(definition.getBehaviorId())
                  .onScheduled(scheduledPointsOfInterest, contract, alreadyMarkedCounts);
        }

        for (StratConScheduledPointOfInterest scheduledPointOfInterest : scheduledPointsOfInterest) {
            campaignState.addScheduledPointOfInterest(scheduledPointOfInterest);
        }
    }

    /**
     * Places a random hostile facility at an eligible hex of a sector, reveals it, and makes destroying it a strategic
     * objective of the sector - as the contract's own objective facilities are, but revealed. Unlike those, meeting
     * this objective pays the contract's combat bonus, once (see
     * {@link StratConRulesManager#awardFacilityObjectiveCombatBonus}). Respects the sector's facility capacity.
     *
     * @param track    the sector to place the facility in
     * @param contract the contract whose map holds the sector
     * @param campaign the current campaign
     *
     * @return the hex the facility was placed on, or {@code null} if the sector had no room for it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable StratConCoords spawnObjectiveFacility(StratConTrackState track, AbstractContract contract,
          Campaign campaign) {
        if (track.getOccupiedHexCount() >= facilityCapacity(track)) {
            return null;
        }

        StratConCoords coords = getUnoccupiedCoords(track);
        if (coords == null) {
            return null;
        }

        StratConFacility facility = createMidContractFacility(campaign, contract, ForceAlignment.Opposing, true);
        if (facility == null) {
            return null;
        }

        facility.setStrategicObjective(true);
        facility.setVisible(true);
        track.addFacility(coords, facility);
        track.getRevealedCoords().add(coords);

        StratConStrategicObjective objective = new StratConStrategicObjective();
        objective.setObjectiveCoords(coords);
        objective.setObjectiveType(StrategicObjectiveType.FacilityDestruction);
        objective.setCombatBonusOnCompletion(true);
        track.addStrategicObjective(objective);

        // The roads are left as they are: a base that turns up mid-contract lays no new road.
        return coords;
    }

    /**
     * Counts the facilities on the given tracks that belong to the given side.
     *
     * @param tracks the tracks to look over
     * @param owner  the side whose facilities to count
     *
     * @return how many facilities that side owns across the tracks
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so the non-objective share rule can be tested directly.
    static int countFacilitiesOwnedBy(List<StratConTrackState> tracks, ForceAlignment owner) {
        int count = 0;
        for (StratConTrackState track : tracks) {
            for (StratConFacility facility : track.getFacilities().values()) {
                if (facility.getOwner() == owner) {
                    count++;
                }
            }
        }

        return count;
    }

    /**
     * Spreads non-objective facilities for one side across the contract's sectors.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void placeNonObjectiveFacilities(StratConCampaignState campaignState, int facilityCount,
          ForceAlignment owner, FacilityTier tier, @Nullable StratConContractFacilityProfile facilityProfile) {
        List<Integer> trackObjects = trackObjectDistribution(facilityCount, campaignState.getTrackCount());
        for (int x = 0; x < trackObjects.size(); x++) {
            initializeTrackFacilities(campaignState.getTrack(x),
                  trackObjects.get(x),
                  owner,
                  null,
                  Collections.emptyList(),
                  tier,
                  facilityProfile);
        }
    }

    /**
     * Places a contract profile's anchor facility - a single facility of its anchor type for its anchor owner - in a
     * random sector with room for it.
     *
     * @return {@code true} if it was placed
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static boolean placeAnchorFacility(StratConCampaignState campaignState,
          StratConContractFacilityProfile facilityProfile, FacilityTier tier) {
        FacilityType anchorType = facilityProfile.getAnchorType();
        if ((anchorType == null) || (campaignState.getTrackCount() == 0)) {
            return false;
        }

        StratConFacility anchor = StratConContractFacilityProfile.createFacility(anchorType,
              facilityProfile.getAnchorOwner());
        if (anchor == null) {
            return false;
        }

        // Start in a random sector, then try the others in turn, so one full sector doesn't cost the contract its
        // anchor.
        int trackCount = campaignState.getTrackCount();
        int firstTrackIndex = Compute.randomInt(trackCount);
        StratConTrackState track = null;
        StratConCoords coords = null;
        for (int offset = 0; (offset < trackCount) && (coords == null); offset++) {
            track = campaignState.getTrack((firstTrackIndex + offset) % trackCount);
            if (track.getOccupiedHexCount() < facilityCapacity(track)) {
                coords = getUnoccupiedCoords(track);
            }
        }
        if (coords == null) {
            return false;
        }

        anchor.setTier(tier);
        FacilityTrait.assignRandomTraits(anchor);
        anchor.setGarrison(anchor.getGarrisonMaximum());
        track.addFacility(coords, anchor);
        return true;
    }

    /**
     * Creates a facility for a scenario that brings one onto the map partway through a contract, made the same way as
     * those placed when the contract began: its type is picked by the contract's facility profile, if it has one, its
     * tier follows the contract's scale and profile, it rolls traits, and it starts with a full garrison.
     *
     * @param campaign the current campaign
     * @param contract the contract whose map gets the facility
     * @param owner    the side that holds it
     *
     * @return the facility, not yet placed, or {@code null} if no facility definition suits that side
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable StratConFacility createMidContractFacility(Campaign campaign, AbstractContract contract,
          ForceAlignment owner) {
        return createMidContractFacility(campaign, contract, owner, false);
    }

    /**
     * As {@link #createMidContractFacility(Campaign, AbstractContract, ForceAlignment)}, but for a facility that may be
     * a strategic objective, which starts one tier larger.
     *
     * @param campaign    the current campaign
     * @param contract    the contract whose map gets the facility
     * @param owner       the side that holds it
     * @param isObjective whether the facility is a strategic objective
     *
     * @return the facility, not yet placed, or {@code null} if no facility definition suits that side
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable StratConFacility createMidContractFacility(Campaign campaign, AbstractContract contract,
          ForceAlignment owner, boolean isObjective) {
        StratConContractDefinition contractDefinition =
              StratConContractDefinition.getContractDefinition(contract.getObjectiveType());
        StratConContractFacilityProfile facilityProfile = (contractDefinition == null) ?
                                                                null :
                                                                contractDefinition.getFacilityProfile();

        StratConFacility facility;
        if (facilityProfile != null) {
            facility = facilityProfile.createFacility(owner);
        } else {
            facility = (owner == ForceAlignment.Opposing) ?
                             StratConFacilityFactory.getRandomHostileFacility() :
                             StratConFacilityFactory.getRandomAlliedFacility();
        }
        if (facility == null) {
            return null;
        }

        facility.setOwner(owner);
        boolean isFactorSupportPointsIntoScale = campaign.getCampaignOptions()
                                                       .get(CampaignOption.USE_CHAOS_SCALE_SUPPORT_POINT_CONVERSION);
        facility.setTier(adjustTier(facilityProfile,
              getFacilityTier(contract.getScale(), isFactorSupportPointsIntoScale, isObjective)));
        FacilityTrait.assignRandomTraits(facility);
        facility.setGarrison(facility.getGarrisonMaximum());
        return facility;
    }

    /**
     * @return the "Facility Density" option multiplied by the contract profile's own density, if there is a profile
     *
     * @author Illiani
     * @since 0.51.01
     */
    static double getFacilityDensity(CampaignOptions campaignOptions,
          @Nullable StratConContractFacilityProfile facilityProfile) {
        Double optionDensity = campaignOptions.get(CampaignOption.FACILITY_DENSITY);
        double density = (optionDensity == null) ? 1.0 : optionDensity;
        return (facilityProfile == null) ? density : density * facilityProfile.getDensityMultiplier();
    }

    private static FacilityTier adjustTier(@Nullable StratConContractFacilityProfile facilityProfile,
          FacilityTier tier) {
        return (facilityProfile == null) ? tier : facilityProfile.adjustTier(tier);
    }

    /** Normalized Scale (see {@link #getFacilityTier}) up to which facilities are Outposts. */
    static final int OUTPOST_SCALE_LIMIT = 2;

    /** Normalized Scale (see {@link #getFacilityTier}) up to which facilities are Bases; above it, Strongholds. */
    static final int BASE_SCALE_LIMIT = 5;

    /**
     * Works out the tier of a facility placed for a contract. Scale is first normalized, as for the facility share:
     * taken as it is when battlefield support points are factored into scale, and halved otherwise. Up to
     * {@value #OUTPOST_SCALE_LIMIT} gives an Outpost, up to {@value #BASE_SCALE_LIMIT} a Base, and above that a
     * Stronghold. An objective facility is one tier larger, up to a Stronghold.
     *
     * @param scale                          the contract's scale
     * @param isFactorSupportPointsIntoScale whether battlefield support points are factored into scale
     * @param isObjective                    whether the facility is a strategic objective
     *
     * @return the facility's tier
     *
     * @author Illiani
     * @since 0.51.01
     */
    static FacilityTier getFacilityTier(int scale, boolean isFactorSupportPointsIntoScale, boolean isObjective) {
        int normalizedScale = isFactorSupportPointsIntoScale ?
                                    scale :
                                    scale / StratConSpawnRates.SUPPORT_POINT_SCALE_RATIO;

        FacilityTier tier;
        if (normalizedScale <= OUTPOST_SCALE_LIMIT) {
            tier = FacilityTier.OUTPOST;
        } else if (normalizedScale <= BASE_SCALE_LIMIT) {
            tier = FacilityTier.BASE;
        } else {
            tier = FacilityTier.STRONGHOLD;
        }

        return isObjective ? tier.next() : tier;
    }

    /** Objective facilities are twice as scarce as the contract's whole share of facilities. */
    static final int OBJECTIVE_FACILITY_SCALE_DIVISOR = 2;

    /**
     * @param objectiveType a strategic objective type
     *
     * @return {@code true} if the objective places facilities: allied to hold, or hostile to take or destroy
     *
     * @author Illiani
     * @since 0.51.01
     */
    static boolean isFacilityObjective(StrategicObjectiveType objectiveType) {
        return (objectiveType == StrategicObjectiveType.AlliedFacilityControl) ||
                     (objectiveType == StrategicObjectiveType.HostileFacilityControl) ||
                     (objectiveType == StrategicObjectiveType.FacilityDestruction);
    }

    /**
     * Works out how many facilities a facility objective with a scaled count places: one per two points of scale
     * when battlefield support points are factored into scale, and one per four points otherwise, rounded down. As for
     * every other scaled objective, it never drops below one.
     *
     * @param scale                          the contract's scale
     * @param isFactorSupportPointsIntoScale whether battlefield support points are factored into scale
     *
     * @return the number of objective facilities, at least one
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so the counting rule can be tested directly.
    static int getObjectiveFacilityCount(int scale, boolean isFactorSupportPointsIntoScale) {
        int divisor = isFactorSupportPointsIntoScale ?
                            OBJECTIVE_FACILITY_SCALE_DIVISOR :
                            OBJECTIVE_FACILITY_SCALE_DIVISOR * StratConSpawnRates.SUPPORT_POINT_SCALE_RATIO;
        return max(1, scale / divisor);
    }

    /**
     * Works out how many non-objective facilities a contract places. The contract's share of facilities is one per
     * point of scale when battlefield support points are factored into scale, since that makes for smaller scales, and
     * one per two points otherwise, rounded down. Objective facilities owned by the same side count against that
     * share; non-objective facilities only fill what they leave over.
     *
     * @param scale                          the contract's scale
     * @param isFactorSupportPointsIntoScale whether battlefield support points are factored into scale
     * @param objectiveFacilityCount         how many objective facilities the contract has already placed for the side
     *                                       that owns the non-objective facilities
     *
     * @return the number of non-objective facilities, never negative
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so the counting rule can be tested directly.
    static int getNonObjectiveFacilityCount(int scale, boolean isFactorSupportPointsIntoScale,
          int objectiveFacilityCount) {
        return getNonObjectiveFacilityCount(scale, isFactorSupportPointsIntoScale, objectiveFacilityCount, 1.0);
    }

    /**
     * As {@link #getNonObjectiveFacilityCount(int, boolean, int)}, with the contract's share of facilities multiplied
     * by the given density and rounded to the nearest whole facility before the objective facilities are taken off.
     *
     * @param density how much to multiply the share by
     *
     * @author Illiani
     * @since 0.51.01
     */
    static int getNonObjectiveFacilityCount(int scale, boolean isFactorSupportPointsIntoScale,
          int objectiveFacilityCount, double density) {
        int facilityShare = isFactorSupportPointsIntoScale ?
                                  scale :
                                  scale / StratConSpawnRates.SUPPORT_POINT_SCALE_RATIO;
        return max(0, (int) Math.round(facilityShare * density) - objectiveFacilityCount);
    }

    /**
     * Lists every point of interest objective a contract definition asks for, without spawn dates: one per objective,
     * its type drawn at random from that objective's {@code objectivePointsOfInterest}. Counts are worked out as for
     * other objectives - a negative count is scaled by the contract's size, never below one. Ordinary points of
     * interest are rolled instead (see {@link #scheduleOrdinaryPointsOfInterest}).
     *
     * <p>An objective with no types to choose from is skipped and logged.</p>
     *
     * @param contractDefinition the contract definition
     * @param scale              the contract's scale
     *
     * @return the requested point of interest objectives, in definition order
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so the counting rules can be tested directly.
    static List<StratConScheduledPointOfInterest> getRequestedObjectivePointsOfInterest(
          StratConContractDefinition contractDefinition, int scale) {
        List<StratConScheduledPointOfInterest> requestedPointsOfInterest = new ArrayList<>();

        List<ObjectiveParameters> objectiveParameters = contractDefinition.getObjectiveParameters();
        if (objectiveParameters != null) {
            for (ObjectiveParameters objectiveParams : objectiveParameters) {
                if (objectiveParams.getObjectiveType() != StrategicObjectiveType.PointOfInterest) {
                    continue;
                }

                List<String> typeIds = objectiveParams.getObjectivePointsOfInterest();
                if (typeIds.isEmpty()) {
                    LOGGER.warn("A point of interest objective in contract definition {} lists no types; skipping it.",
                          contractDefinition.getContractTypeName());
                    continue;
                }

                // As for every other objective type, a scaled count never drops below one.
                int objectiveCount = (objectiveParams.getObjectiveCount() > 0) ?
                                           (int) objectiveParams.getObjectiveCount() :
                                           (int) max(1, -objectiveParams.getObjectiveCount() * scale);

                for (int objectiveIndex = 0; objectiveIndex < objectiveCount; objectiveIndex++) {
                    String typeId = typeIds.get(Compute.randomInt(typeIds.size()));
                    requestedPointsOfInterest.add(new StratConScheduledPointOfInterest(null, typeId, true));
                }
            }
        }

        return requestedPointsOfInterest;
    }

    /**
     * Works out how likely each of a contract definition's ordinary points of interest is to be drawn (see
     * {@link #scheduleOrdinaryPointsOfInterest}). An entry's weight is the size of its count, so a negative (scaled)
     * count weighs the same as the positive one; the count no longer sets how many appear. Entries of the same type
     * add together. An entry with no type, or a count of zero, is skipped; one with no type is logged.
     *
     * @param contractDefinition the contract definition
     *
     * @return each ordinary point of interest type ID with its weight, in definition order; empty if there are none
     *
     * @author Illiani
     * @since 0.51.01
     */
    // Package-private rather than private so the weighting rules can be tested directly.
    static Map<String, Double> getOrdinaryPointOfInterestWeights(StratConContractDefinition contractDefinition) {
        Map<String, Double> weights = new LinkedHashMap<>();
        for (PointOfInterestParameters pointOfInterestParameters : contractDefinition.getPointsOfInterest()) {
            String typeId = pointOfInterestParameters.getTypeId();
            if ((typeId == null) || typeId.isBlank()) {
                LOGGER.warn("A point of interest entry in contract definition {} has no type; skipping it.",
                      contractDefinition.getContractTypeName());
                continue;
            }

            double weight = Math.abs(pointOfInterestParameters.getCount());
            if (weight > 0) {
                weights.merge(typeId, weight, Double::sum);
            }
        }
        return weights;
    }

    /**
     * Places a scheduled point of interest whose day has come, in one of the contract's sectors: tried in a random
     * order until one has an eligible hex for it (see {@link StratConPointOfInterestPlacer}). Its lifespan counts from
     * today. Does nothing in mapless mode, where there is no map to place it on.
     *
     * @param campaign                 the current campaign
     * @param contract                 the contract the point of interest belongs to
     * @param scheduledPointOfInterest the point of interest to place
     *
     * @return the placed point of interest, or {@code null} if no sector had room for it (logged) or there is no map
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable StratConPointOfInterest spawnScheduledPointOfInterest(Campaign campaign,
          AbstractContract contract, StratConScheduledPointOfInterest scheduledPointOfInterest) {
        StratConCampaignState campaignState = contract.getStratConCampaignState();
        if ((campaignState == null) || campaign.getCampaignOptions().isUseStratConMaplessMode()) {
            return null;
        }

        // Sectors are tried in random order.
        List<StratConTrackState> tracks = new ArrayList<>(campaignState.getTracks());
        while (!tracks.isEmpty()) {
            StratConTrackState track = tracks.remove(Compute.randomInt(tracks.size()));
            StratConPointOfInterest pointOfInterest = scheduledPointOfInterest.isStrategicObjective() ?
                                                            StratConPointOfInterestPlacer.placeAsStrategicObjective(
                                                                  track,
                                                                  scheduledPointOfInterest.getTypeId(),
                                                                  null,
                                                                  campaign.getLocalDate()) :
                                                            StratConPointOfInterestPlacer.place(track,
                                                                  scheduledPointOfInterest.getTypeId(),
                                                                  null,
                                                                  campaign.getLocalDate());
            if (pointOfInterest != null) {
                // Anything the point of interest was told when it was scheduled goes with it onto the map.
                scheduledPointOfInterest.getInitialState().forEach(pointOfInterest::setStateValue);
                return pointOfInterest;
            }
        }

        // Debug rather than info: the daily lifecycle retries it each day until a sector has room.
        LOGGER.debug("No sector of contract {} had room for scheduled point of interest {}; it will be tried again.",
              contract.getName(),
              scheduledPointOfInterest);
        return null;
    }

    /**
     * Retrieves a random deployment time from the provided {@link StratConContractDefinition}.
     *
     * <p>The deployment time is selected randomly from the list of deployment times in the
     * given {@code StratConContractDefinition}.</p>
     *
     * @param contractDefinition the contract definition containing deployment time options
     *
     * @return a randomly selected deployment time
     *
     * @throws IllegalArgumentException if the list of deployment times is empty
     * @throws NullPointerException     if {@code contractDefinition} or its deployment times list is null
     * @author Illiani
     * @since 0.50.05
     */
    private static int getDeploymentTime(StratConContractDefinition contractDefinition) {
        return contractDefinition.getDeploymentTimes()
                     .get(Compute.randomInt(contractDefinition.getDeploymentTimes().size()));
    }

    /**
     * Retrieves a random deployment encounter odds value from the provided {@link StratConContractDefinition}.
     *
     * <p>The odds are selected randomly from the list of deployment encounter odds in the
     * given {@code StratConContractDefinition}.</p>
     *
     * @param contractDefinition the contract definition containing deployment encounter odds options
     *
     * @return a randomly selected deployment encounter odds value
     *
     * @throws IllegalArgumentException if the list of deployment encounter odds is empty
     * @throws NullPointerException     if {@code contractDefinition} or its deployment encounter odds list is null
     * @author Illiani
     * @since 0.50.05
     */
    public static int getDeploymentEncounterOdds(StratConContractDefinition contractDefinition) {
        List<Integer> deploymentEncounterOdds = contractDefinition.getDeploymentEncounterOdds();
        return deploymentEncounterOdds.get(Compute.randomInt(deploymentEncounterOdds.size()));
    }


    /**
     * Sets up the initial state of a single track from its {@link SectorSpec} and the destination planet's profile.
     *
     * <p>Sizing and temperature follow one of two regimes, chosen by
     * {@link StratConSectorCountMethod#usesImprovedSizing()}. Every method but {@code LEGACY} uses the improved sizing
     * (a per-quarter scouting budget scaled by the sector's combat teams, planetary size, the size multiplier, and
     * hydrology) and a latitude-driven temperature. {@code LEGACY} keeps the historical behaviour: a rectangle sized
     * from the formation count, and a broad equatorial temperature swing with no latitude input.</p>
     *
     * @param sector          the sector blueprint (required combat teams, latitude band)
     * @param planetProfile   the destination planet's resolved data
     * @param campaignOptions the campaign options governing which sizing/temperature regime applies
     * @param allowCities     {@code true} to allow the improved terrain generator to place cities; {@code false}
     *                        suppresses them (has no effect on the legacy terrain path, which places no cities)
     * @param scenarioOdds    the per-track scenario odds
     * @param deploymentTime  the per-track deployment time
     *
     * @return the initialized track
     */
    public static StratConTrackState initializeTrackState(SectorSpec sector, PlanetProfile planetProfile,
          CampaignOptions campaignOptions, boolean allowCities, int scenarioOdds, int deploymentTime) {
        StratConTrackState retVal = new StratConTrackState();
        retVal.setRequiredLanceCount(sector.requiredLances());

        boolean useImprovedSizing = campaignOptions.get(CampaignOption.STRAT_CON_SECTOR_COUNT_METHOD)
                                          .usesImprovedSizing();

        if (useImprovedSizing) {
            applyImprovedDimensions(retVal,
                  sector,
                  planetProfile,
                  campaignOptions.get(CampaignOption.STRAT_CON_SECTOR_SIZE_MULTIPLIER));
            retVal.setTemperature(improvedTemperature(planetProfile, sector.latitudeBand()));
        } else {
            applyLegacyDimensions(retVal, sector.requiredLances());
            retVal.setTemperature(legacyTemperature(planetProfile.temperatureCelsius()));
        }

        retVal.setScenarioOdds(scenarioOdds);
        retVal.setDeploymentTime(deploymentTime);

        // Place terrain via the GM's sector-generation strategy (improved geography-aware pipeline or legacy placer).
        StratConGMs.sectorGeneration(campaignOptions)
              .initializeTrack(retVal, planetProfile, sector.latitudeBand(), allowCities);

        return retVal;
    }

    /**
     * Regenerates a single track's terrain in place, as used by the GM "Regenerate Sector" tool. Clears the existing
     * terrain, cities, and fog, then re-runs terrain generation - the improved geography-aware generator when the
     * alternate-terrain option is set, otherwise the legacy placer. The track's dimensions are kept, but a fresh
     * latitude band is rolled and the temperature is recomputed from it, and assigned forces are left untouched.
     * Scenarios and facilities are preserved, but any that the new coastline leaves on an ocean hex are relocated back
     * onto land, and so are any facilities left where their side's supply can't reach (see
     * {@link #relocateUnroutedFacilities}).
     *
     * @param track    the track to regenerate
     * @param contract the contract the track belongs to (source of the planet profile and Ares-Conventions status)
     * @param campaign the campaign (source of options and the current date)
     */
    public static void regenerateTrack(StratConTrackState track, AbstractContract contract, Campaign campaign) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        PlanetProfile planetProfile = PlanetProfile.from(contract, campaign);

        int year = campaign.getLocalDate().getYear();
        boolean allowCities = !(contract.getEmployerFaction().isAresConventionsSignatory(year) &&
                                      contract.getEnemyFaction().isAresConventionsSignatory(year));

        // Re-roll the latitude band and recompute the temperature from it (matching initializeTrackState), so a
        // regenerated sector's climate actually changes and drives the new biome selection - not just its terrain.
        boolean useImprovedSizing = campaignOptions.get(CampaignOption.STRAT_CON_SECTOR_COUNT_METHOD)
                                          .usesImprovedSizing();
        LatitudeBand latitudeBand = LatitudeBand.random();
        if (useImprovedSizing) {
            track.setTemperature(improvedTemperature(planetProfile, latitudeBand));
        } else {
            track.setTemperature(legacyTemperature(planetProfile.temperatureCelsius()));
        }

        // Re-roll the sector's proportions too, so regenerating does not keep handing back the same shape of map.
        if (useImprovedSizing) {
            reshapeForRegeneration(track);
        }

        var sectorStrategy = StratConGMs.sectorGeneration(campaignOptions);
        sectorStrategy.regenerateTrack(track, planetProfile, latitudeBand, allowCities);

        // A regenerated coastline can leave existing facilities and scenarios sitting on new ocean hexes; move them
        // back onto land.
        relocateOccupantsOffOcean(track);

        // Fold the planet-owner's facilities into the (possibly rebuilt) road network; a road-less generator ignores it.
        connectFacilitiesToRoads(track, contract, campaign);
        relocateUnroutedFacilities(track, contract, campaign, Collections.emptySet());
    }

    /** The facility types a side's supply starts from; see {@link StratConFacilitySupply}. */
    static final List<FacilityType> SUPPLY_SOURCE_TYPES = List.of(FacilityType.SupplyDepot,
          FacilityType.BaseOfOperations,
          FacilityType.SpacePort);

    /**
     * Gives each side that has facilities in a sector but no Supply Depot, Base of Operations or Space Port there one
     * of those, picked at random, so its facilities have somewhere for their supply to start from. A side with no
     * facilities in the sector gets nothing. The new facility is made as the contract's other facilities are, and
     * stands where supply routes can reach the side's facilities; it is placed even if the sector is already at its
     * facility cap. The player's side gets one held by the employer.
     *
     * <p>Done once per sector, when its contract is accepted (see {@link StratConTrackState#isSupplySourcesChecked}),
     * so a side that later loses its last source is not given another. Call before {@link #connectFacilitiesToRoads}
     * and {@link #relocateUnroutedFacilities}, which lay the routes to it. Does nothing while supply lines are out of
     * use.</p>
     *
     * @param track    the sector
     * @param contract the contract, for the new facility's tier and type rules
     * @param campaign the current campaign
     *
     * @return {@code true} if a source was added for either side
     *
     * @author Illiani
     * @since 0.51.01
     */
    static boolean addMissingSupplySources(StratConTrackState track, AbstractContract contract,
          Campaign campaign) {
        if (track.isSupplySourcesChecked() || !StratConFacilitySupply.isSupplyLinesActive(campaign)) {
            return false;
        }

        boolean isAdded = false;
        for (boolean isPlayerSide : new boolean[] { true, false }) {
            if (StratConFacilitySupply.isSideWithoutSource(track, isPlayerSide)) {
                isAdded |= addSupplySource(track, contract, campaign, isPlayerSide);
            }
        }
        track.setSupplySourcesChecked(true);
        return isAdded;
    }

    /**
     * Gives the sectors of contracts already under way when a campaign is loaded the sources of supply they would have
     * been given when accepted (see {@link #addMissingSupplySources}), if that was never done: they were saved while
     * supply could still come in from beyond the sector by road, or before supply lines were in use. The supply routes
     * of a sector given a source are brought up to date, and which of its facilities are cut off is worked out afresh,
     * without reporting it; the next day's supply step reports as usual.
     *
     * @param campaign the campaign that has just been loaded
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void addMissingSupplySourcesOnLoad(Campaign campaign) {
        if (!StratConFacilitySupply.isSupplyLinesActive(campaign)) {
            return;
        }

        for (AbstractContract contract : campaign.getActiveContracts(true)) {
            StratConCampaignState campaignState = contract.getStratConCampaignState();
            if (campaignState == null) {
                continue;
            }

            for (StratConTrackState track : campaignState.getTracks()) {
                if (track.isSupplySourcesChecked()) {
                    continue;
                }

                if (addMissingSupplySources(track, contract, campaign)) {
                    LOGGER.info("Gave {} the sources of supply it was missing.", track.getDisplayableName());
                }
                StratConFacilitySupply.reconcileNetworks(track);
                Set<StratConCoords> cutOff = StratConFacilitySupply.updateCutOffFacilities(track);
                track.getCutOffFacilities().clear();
                track.getCutOffFacilities().addAll(cutOff);
            }
        }
    }

    /**
     * Places a new Supply Depot, Base of Operations or Space Port, picked at random, for a side, on a free hex that
     * supply routes can reach the side's facilities from, or any free hex if there is none.
     *
     * @return {@code true} if one was placed
     */
    private static boolean addSupplySource(StratConTrackState track, AbstractContract contract, Campaign campaign,
          boolean isPlayerSide) {
        ForceAlignment owner = isPlayerSide ? ForceAlignment.Allied : ForceAlignment.Opposing;
        StratConFacility source = createMidContractSupplySource(campaign, contract, owner);
        if (source == null) {
            LOGGER.warn("No source of supply could be made for the {} side in {}.", owner, track.getDisplayableName());
            return false;
        }

        Collection<StratConCoords> forceCoords = track.getAssignedForceCoords().values();
        List<StratConCoords> candidates = new ArrayList<>();
        for (StratConCoords coords : StratConFacilitySupply.getSourceCandidateHexes(track, isPlayerSide)) {
            if (isUnoccupied(track, coords, forceCoords, false, false)) {
                candidates.add(coords);
            }
        }
        StratConCoords coords = candidates.isEmpty() ?
                                      getUnoccupiedCoords(track) :
                                      candidates.get(Compute.randomInt(candidates.size()));
        if (coords == null) {
            LOGGER.warn("No room for a source of supply for the {} side in {}.", owner, track.getDisplayableName());
            return false;
        }

        // A source added to an ongoing contract can land on a hex the player has already scouted.
        if (track.getRevealedCoords().contains(coords)) {
            source.setVisible(true);
        }
        track.addFacility(coords, source);
        return true;
    }

    /**
     * Creates a source of supply for a side - a Supply Depot, Base of Operations or Space Port, picked at random among
     * those the side has a definition for - made as {@link #createMidContractFacility} makes any other facility: its
     * tier follows the contract's scale and facility profile, it rolls traits, and it starts with a full garrison.
     *
     * @param campaign the current campaign
     * @param contract the contract whose map gets the facility
     * @param owner    the side that holds it
     *
     * @return the facility, not yet placed, or {@code null} if no source type has a definition for that side
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable StratConFacility createMidContractSupplySource(Campaign campaign,
          AbstractContract contract, ForceAlignment owner) {
        StratConFacility facility = createRandomSupplySource(owner);
        if (facility == null) {
            return null;
        }

        StratConContractDefinition contractDefinition =
              StratConContractDefinition.getContractDefinition(contract.getObjectiveType());
        StratConContractFacilityProfile facilityProfile = (contractDefinition == null) ?
                                                                null :
                                                                contractDefinition.getFacilityProfile();
        boolean isFactorSupportPointsIntoScale = campaign.getCampaignOptions()
                                                       .get(CampaignOption.USE_CHAOS_SCALE_SUPPORT_POINT_CONVERSION);
        facility.setTier(adjustTier(facilityProfile,
              getFacilityTier(contract.getScale(), isFactorSupportPointsIntoScale, false)));
        FacilityTrait.assignRandomTraits(facility);
        facility.setGarrison(facility.getGarrisonMaximum());
        return facility;
    }

    /**
     * @param owner the side that holds it
     *
     * @return a new Supply Depot, Base of Operations or Space Port, picked at random among those the side has a
     *       definition for, with its definition's defaults: no tier, traits or garrison are set. {@code null} if no
     *       source type has a definition for that side.
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static @Nullable StratConFacility createRandomSupplySource(ForceAlignment owner) {
        List<FacilityType> sourceTypes = new ArrayList<>(SUPPLY_SOURCE_TYPES);
        Collections.shuffle(sourceTypes);

        for (FacilityType sourceType : sourceTypes) {
            StratConFacility facility = StratConContractFacilityProfile.createFacility(sourceType, owner);
            if (facility != null) {
                return facility;
            }
        }
        return null;
    }

    /**
     * Moves every facility in a newly laid out sector that no supply route can reach - one on an island where its side
     * has no source of supply, say - to a random free hex its side's routes can, carrying along whatever shares its
     * hex. One with nowhere
     * to go is left where it is, cut off. Does nothing while supply lines are out of use.
     *
     * <p>Call after {@link #connectFacilitiesToRoads}, once the roads and the rest of the sector's sources of supply
     * are in place: they decide what can be reached, and aren't known while facilities are still being placed. Only for
     * a sector being laid out; a facility cut off in play is left where it stands.</p>
     *
     * @param track           the sector
     * @param contract        the contract, for the planet-owner road rules
     * @param campaign        the campaign, for the current date and options
     * @param fixedFacilities the facilities that must keep their hexes
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void relocateUnroutedFacilities(StratConTrackState track, AbstractContract contract, Campaign campaign,
          Set<StratConFacility> fixedFacilities) {
        if (!StratConFacilitySupply.isSupplyLinesActive(campaign)) {
            return;
        }

        boolean isMoved = true;
        for (int pass = 0; isMoved && (pass < MAX_SUPPLY_RELOCATION_PASSES); pass++) {
            isMoved = false;
            for (StratConCoords source : StratConFacilitySupply.getUnroutedFacilityHexes(track)) {
                StratConFacility facility = track.getFacility(source);
                if (fixedFacilities.contains(facility)) {
                    continue;
                }

                StratConCoords destination = findSuppliableCoords(track, facility.isOwnerAlliedToPlayer());
                if (destination == null) {
                    continue;
                }

                // A hex revealed for the facility on it is revealed where the facility now stands.
                if (facility.getVisible() && track.getRevealedCoords().contains(source)) {
                    track.getRevealedCoords().add(destination);
                }
                relocateOccupant(track, source, destination);
                isMoved = true;
            }

            if (isMoved) {
                connectFacilitiesToRoads(track, contract, campaign);
            }
        }

        for (StratConCoords coords : StratConFacilitySupply.getUnroutedFacilityHexes(track)) {
            LOGGER.info("No supply route can be laid to the {} at {} in {}.",
                  track.getFacility(coords).getDisplayableName(),
                  coords.toBTString(),
                  track.getDisplayableName());
        }
    }

    /**
     * @return a random free hex that a side's supply routes can reach, or {@code null} if there is none
     */
    private static @Nullable StratConCoords findSuppliableCoords(StratConTrackState track, boolean isPlayerSide) {
        Collection<StratConCoords> forceCoords = track.getAssignedForceCoords().values();
        List<StratConCoords> candidates = new ArrayList<>();
        for (StratConCoords coords : StratConFacilitySupply.getSuppliableHexes(track, isPlayerSide)) {
            if (isUnoccupied(track, coords, forceCoords, false, false)) {
                candidates.add(coords);
            }
        }
        return candidates.isEmpty() ? null : candidates.get(Compute.randomInt(candidates.size()));
    }

    /**
     * What a proposed resize would disturb, so a GM can be told before anything is moved.
     *
     * @param facilities                how many facilities would be displaced back inside the sector
     * @param scenarios                 how many scenarios would be displaced back inside the sector
     * @param pointsOfInterest          how many points of interest would be displaced back inside the sector
     * @param occupyingPointsOfInterest how many of those points of interest occupy their hex, and so need a free hex
     *                                  of their own
     * @param objectives                how many strategic objectives sit on the ground being cut away
     * @param forces                    how many deployed forces would be recalled
     * @param freeHexes                 how many hexes inside the new bounds are free to receive a displaced occupant
     */
    public record ResizeImpact(int facilities, int scenarios, int pointsOfInterest, int occupyingPointsOfInterest,
          int objectives, int forces, int freeHexes) {
        public boolean isEmpty() {
            return (facilities == 0) &&
                         (scenarios == 0) &&
                         (pointsOfInterest == 0) &&
                         (objectives == 0) &&
                         (forces == 0);
        }

        /**
         * @return how many facilities, scenarios, and occupying points of interest would have to be found a free hex
         *       inside the sector. Points of interest that do not occupy their hex can share one, so they are not
         *       counted.
         */
        public int displacedOccupants() {
            return facilities + scenarios + occupyingPointsOfInterest;
        }

        /**
         * @return {@code true} if the sector would still have somewhere to put everything that must move. A resize that
         *       does not fit is refused rather than performed, because the alternative is destroying bases and
         *       scenarios - and any strategic objective riding on them - to make the numbers work.
         */
        public boolean fits() {
            return displacedOccupants() <= freeHexes;
        }
    }

    /**
     * Reports what {@link #resizeTrack} would disturb at the given size, without changing anything.
     *
     * @param track     the track to be resized
     * @param newWidth  the proposed width
     * @param newHeight the proposed height
     *
     * @return a tally of the occupants that would have to be moved or recalled
     */
    public static ResizeImpact previewResize(StratConTrackState track, int newWidth, int newHeight) {
        int facilities = 0;
        int scenarios = 0;
        int pointsOfInterest = 0;
        int occupyingPointsOfInterest = 0;
        int objectives = 0;
        int forces = 0;

        for (StratConCoords coords : track.getFacilities().keySet()) {
            if (isOutside(coords, newWidth, newHeight)) {
                facilities++;
            }
        }
        for (StratConCoords coords : track.getScenarios().keySet()) {
            if (isOutside(coords, newWidth, newHeight)) {
                scenarios++;
            }
        }
        for (StratConPointOfInterest pointOfInterest : track.getPointsOfInterest()) {
            if ((pointOfInterest.getCoords() != null) && isOutside(pointOfInterest.getCoords(), newWidth, newHeight)) {
                pointsOfInterest++;
                if (pointOfInterest.occupiesHex()) {
                    occupyingPointsOfInterest++;
                }
            }
        }
        for (StratConStrategicObjective objective : track.getStrategicObjectives()) {
            if ((objective.getObjectiveCoords() != null) &&
                      isOutside(objective.getObjectiveCoords(), newWidth, newHeight)) {
                objectives++;
            }
        }
        for (StratConCoords coords : track.getAssignedForceCoords().values()) {
            if (isOutside(coords, newWidth, newHeight)) {
                forces++;
            }
        }

        return new ResizeImpact(facilities,
              scenarios,
              pointsOfInterest,
              occupyingPointsOfInterest,
              objectives,
              forces,
              freeHexes(track, newWidth, newHeight));
    }

    /**
     * Counts the hexes that would still be able to take a relocated occupant at the proposed size, mirroring what
     * {@link #getUnoccupiedCoords(StratConTrackState)} considers eligible: dry land that is not occupied (see
     * {@link StratConTrackState#isHexOccupied}) and holds no deployed force. Anything already inside the new bounds
     * keeps its hex, so it is counted as taken.
     */
    private static int freeHexes(StratConTrackState track, int newWidth, int newHeight) {
        Collection<StratConCoords> forceCoords = track.getAssignedForceCoords().values();
        int free = 0;

        for (int x = 0; x < newWidth; x++) {
            for (int y = 0; y < newHeight; y++) {
                StratConCoords coords = new StratConCoords(x, y);
                boolean available = !StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(coords)) &&
                                          !track.isHexOccupied(coords) &&
                                          !forceCoords.contains(coords);
                if (available) {
                    free++;
                }
            }
        }

        return free;
    }

    /**
     * Resizes a sector, growing or shrinking it at its right and bottom edges.
     *
     * <p>Only those two edges are offered on purpose. StratCon hexes sit on a parity-offset grid - a hex's neighbors
     * depend on whether its x is odd or even (see {@link StratConCoords#translate}) - so shifting every hex to make
     * room at the left or top would silently rewire the whole map's adjacency and tear apart coastlines, ranges, and
     * roads. Growing at the far edges leaves every existing hex on its original coordinates.</p>
     *
     * <p>Ground outside the new bounds is discarded, but its occupants are not: facilities, scenarios, and points of
     * interest are moved back inside (with their strategic objectives), and any force left standing outside is
     * recalled. Call
     * {@link #previewResize} first so the GM knows what is about to move.</p>
     *
     * @param track     the track to resize
     * @param newWidth  the new width, at least 1
     * @param newHeight the new height, at least 1
     * @param contract  the contract, for the planet-owner road rules
     * @param campaign  the campaign, for the current date and options
     */
    public static boolean resizeTrack(StratConTrackState track, int newWidth, int newHeight, AbstractContract contract,
          Campaign campaign) {
        int width = max(1, newWidth);
        int height = max(1, newHeight);

        // Refuse a size with nowhere to put everything that would be displaced, BEFORE touching the track. Squeezing
        // them out would mean destroying bases and scenarios - and any strategic objective riding on them, which would
        // quietly make the contract unwinnable.
        if (!previewResize(track, width, height).fits()) {
            return false;
        }

        applyNewBounds(track, width, height);

        fillNewHexes(track);

        applyTerrainChange(track, contract, campaign);
        return true;
    }

    /**
     * Moves a sector's bounds and puts its occupants back inside: ground outside the new bounds is discarded, but
     * facilities, scenarios, and occupying points of interest are relocated to free hexes (carrying their strategic
     * objectives and any forces deployed to them), points of interest that do not occupy their hex are pulled in to the
     * nearest edge, and a force left standing off the map is recalled.
     *
     * <p>Callers must check {@link #previewResize} first - this assumes the sector can hold what it is about to
     * displace.</p>
     */
    private static void applyNewBounds(StratConTrackState track, int width, int height) {
        // Note who is about to be left outside before the bounds move, so they can be re-homed afterward.
        List<StratConCoords> displacedFacilities = outsideCoords(track.getFacilities().keySet(), width, height);
        List<StratConCoords> displacedScenarios = outsideCoords(track.getScenarios().keySet(), width, height);
        List<StratConCoords> displacedOccupyingPointsOfInterest = outsideCoords(occupyingPointOfInterestCoords(track),
              width,
              height);
        List<StratConPointOfInterest> displacedNonOccupyingPointsOfInterest = new ArrayList<>();
        for (StratConPointOfInterest pointOfInterest : track.getPointsOfInterest()) {
            StratConCoords coords = pointOfInterest.getCoords();
            if (!pointOfInterest.occupiesHex() && (coords != null) && isOutside(coords, width, height)) {
                displacedNonOccupyingPointsOfInterest.add(pointOfInterest);
            }
        }

        track.setWidth(width);
        track.setHeight(height);
        track.trimToBounds();

        for (StratConCoords source : occupiedCoords(displacedFacilities,
              displacedScenarios,
              displacedOccupyingPointsOfInterest)) {
            StratConCoords destination = findRelocationCoords(track, source);
            if (destination == null) {
                // The capacity check above should have prevented this; drop the occupant rather than strand it outside
                // the sector, where it would be invisible and unreachable but still counted.
                LOGGER.warn("No room to relocate occupant at {} on track {}; removing it.",
                      source,
                      track.getDisplayableName());
                dropOccupant(track, source);
                continue;
            }

            relocateOccupant(track, source, destination);
        }

        pullInNonOccupyingPointsOfInterest(track, displacedNonOccupyingPointsOfInterest);

        // Forces left standing on ground that no longer exists are recalled.
        recallForcesOutsideBounds(track);
    }

    /**
     * Brings points of interest that do not occupy their hex back inside a shrunken sector, onto the nearest hex at its
     * new edge. They need no free hex of their own, so they are not scattered the way occupants are - but they are not
     * discarded with the ground either, since any of them may carry a strategic objective.
     *
     * <p>If that edge hex breaks the type's placement rules (see {@link StratConPointOfInterestPlacer#canPlace}), the
     * point of interest goes to a random hex that keeps them instead. Failing that, it stays on the edge hex - unless
     * it is land-only and that hex is ocean, in which case it goes to any free dry hex, and is removed only if the
     * sector has none.</p>
     *
     * @param track            the sector, already at its new bounds
     * @param pointsOfInterest the points of interest left outside those bounds
     */
    private static void pullInNonOccupyingPointsOfInterest(StratConTrackState track,
          List<StratConPointOfInterest> pointsOfInterest) {
        for (StratConPointOfInterest pointOfInterest : pointsOfInterest) {
            StratConCoords coords = pointOfInterest.getCoords();
            StratConCoords edgeCoords = new StratConCoords(min(coords.getX(), track.getWidth() - 1),
                  min(coords.getY(), track.getHeight() - 1));
            StratConCoords destination = edgeCoords;

            StratConPointOfInterestDefinition definition = pointOfInterest.getDefinition();
            if ((definition != null) && !StratConPointOfInterestPlacer.canPlace(track, definition, edgeCoords)) {
                StratConCoords eligibleCoords = StratConPointOfInterestPlacer.findPlacementCoords(track, definition);
                if (eligibleCoords != null) {
                    destination = eligibleCoords;
                } else if (isLandOnly(pointOfInterest) &&
                                 StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(edgeCoords))) {
                    destination = getUnoccupiedCoords(track);
                }
            }

            if ((destination == null) || !track.movePointOfInterest(pointOfInterest.getId(), destination)) {
                LOGGER.warn("No room to relocate point of interest {} on track {}; removing it.",
                      pointOfInterest,
                      track.getDisplayableName());
                dropPointOfInterest(track, pointOfInterest);
            }
        }
    }

    /**
     * Picks where to relocate the occupant of {@code source}. A point of interest that occupies the hex is sent to a
     * hex its type's placement rules allow (see {@link StratConPointOfInterestPlacer#findPlacementCoords}), kept on
     * dry land if a facility or scenario shares the hex and moves with it; anything else, or a point of interest with
     * no such hex, goes to any free dry hex.
     *
     * @param track  the sector
     * @param source the hex whose occupant is moving
     *
     * @return the hex to move it to, or {@code null} if there is none
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static @Nullable StratConCoords findRelocationCoords(StratConTrackState track, StratConCoords source) {
        StratConPointOfInterest occupyingPointOfInterest = track.getOccupyingPointOfInterest(source);
        StratConPointOfInterestDefinition definition = (occupyingPointOfInterest == null) ?
                                                             null :
                                                             occupyingPointOfInterest.getDefinition();

        if (definition != null) {
            StratConCoords eligibleCoords = StratConPointOfInterestPlacer.findPlacementCoords(track, definition);
            boolean sharedWithFacilityOrScenario = (track.getFacility(source) != null) ||
                                                         (track.getScenario(source) != null);
            boolean eligibleCoordsAreOcean = (eligibleCoords != null) &&
                                                   StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(
                                                         eligibleCoords));

            if ((eligibleCoords != null) && !(sharedWithFacilityOrScenario && eligibleCoordsAreOcean)) {
                return eligibleCoords;
            }
        }

        return getUnoccupiedCoords(track);
    }

    /**
     * Removes a point of interest that no hex can receive, along with any strategic objective tied to it - as a
     * facility that cannot be relocated takes its objective with it - so nothing is left pointing at a point of
     * interest that is gone.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void dropPointOfInterest(StratConTrackState track, StratConPointOfInterest pointOfInterest) {
        for (StratConStrategicObjective objective : StratConPointOfInterestRules.getStrategicObjectives(track,
              pointOfInterest)) {
            track.removeStrategicObjective(objective);
        }
        track.removePointOfInterest(pointOfInterest.getId());
    }

    /** @return the hexes of every point of interest in the sector that occupies its hex. */
    private static List<StratConCoords> occupyingPointOfInterestCoords(StratConTrackState track) {
        List<StratConCoords> coords = new ArrayList<>();
        for (StratConPointOfInterest pointOfInterest : track.getPointsOfInterest()) {
            if ((pointOfInterest.getCoords() != null) && pointOfInterest.occupiesHex()) {
                coords.add(pointOfInterest.getCoords());
            }
        }
        return coords;
    }

    /**
     * @return {@code true} if the point of interest's definition keeps it off water; one whose type is no longer
     *       defined is not held to it
     */
    private static boolean isLandOnly(StratConPointOfInterest pointOfInterest) {
        StratConPointOfInterestDefinition definition = pointOfInterest.getDefinition();
        return (definition != null) && definition.isLandOnly();
    }

    /**
     * Collects the distinct hexes holding a displaced facility, scenario, or occupying point of interest, facility
     * hexes first, so that a hex shared by more than one is visited once.
     *
     * <p>A facility scenario is created on its facility's coordinates, and later completion, capture, or destruction
     * resolves the facility by looking it up from the scenario's coordinates. Relocating the facility and the scenario
     * separately - each to its own free hex - splits that pair, and the battle can no longer act on its facility. So
     * the two must move together, as one occupant of a single hex.</p>
     */
    private static Collection<StratConCoords> occupiedCoords(Collection<StratConCoords> facilityCoords,
          Collection<StratConCoords> scenarioCoords, Collection<StratConCoords> pointOfInterestCoords) {
        Set<StratConCoords> coords = new LinkedHashSet<>(facilityCoords);
        coords.addAll(scenarioCoords);
        coords.addAll(pointOfInterestCoords);
        return coords;
    }

    /**
     * Moves everything sitting on {@code source} - a facility, a scenario, the facility scenario that is both, or a
     * point of interest that occupies its hex - to {@code destination} as one occupant, carrying its strategic
     * objective and any forces deployed to it. This keeps a facility and its co-located scenario on the same hex, which
     * their capture and destruction rules depend on.
     *
     * <p>Points of interest that do not occupy their hex stay where they are: they belong to the ground, not to the
     * occupant.</p>
     */
    private static void relocateOccupant(StratConTrackState track, StratConCoords source, StratConCoords destination) {
        // Move an occupying point of interest first: once a facility or scenario lands on the destination, that hex
        // counts as occupied and the point of interest would be refused.
        StratConPointOfInterest occupyingPointOfInterest = track.getOccupyingPointOfInterest(source);
        if ((occupyingPointOfInterest != null) &&
                  !track.movePointOfInterest(occupyingPointOfInterest.getId(), destination)) {
            LOGGER.warn("Could not relocate point of interest {} to {} on track {}.",
                  occupyingPointOfInterest,
                  destination,
                  track.getDisplayableName());
        }

        StratConFacility facility = track.getFacility(source);
        if (facility != null) {
            track.removeFacility(source);
            track.addFacility(destination, facility);
        }

        StratConScenario scenario = track.getScenario(source);
        if (scenario != null) {
            track.getScenarios().remove(source);
            scenario.setCoords(destination);
            track.getScenarios().put(destination, scenario);
        }

        track.moveObjective(source, destination);
        moveAssignedForces(track, source, destination);
        moveFacilityState(track, source, destination);
    }

    /**
     * Points the hex-keyed facility state - orders under way, siege targets, and the cut-off record - that referred to
     * {@code source} at {@code destination} instead, so a moved facility keeps its running orders and sieges.
     */
    private static void moveFacilityState(StratConTrackState track, StratConCoords source,
          StratConCoords destination) {
        for (StratConFacilityOrder order : track.getFacilityOrders()) {
            if (source.equals(order.getTargetCoords())) {
                order.setTargetCoords(destination);
            }
        }

        for (StratConScenario scenario : track.getScenarios().values()) {
            if (source.equals(scenario.getSiegeCoords())) {
                scenario.setSiegeCoords(destination);
            }
        }

        if (track.getCutOffFacilities().remove(source)) {
            track.getCutOffFacilities().add(destination);
        }
    }

    /**
     * Drops the hex-keyed facility state - orders under way, siege targets, and the cut-off record - that referred to
     * an occupant that could not be saved.
     */
    private static void dropFacilityState(StratConTrackState track, StratConCoords source) {
        track.getFacilityOrders().removeIf(order -> {
            boolean targetsSource = source.equals(order.getTargetCoords());
            if (targetsSource) {
                LOGGER.warn("Abandoned {} order on {} on track {}: its target could not be relocated.",
                      order.getOperation(),
                      source,
                      track.getDisplayableName());
            }
            return targetsSource;
        });

        for (StratConScenario scenario : track.getScenarios().values()) {
            if (source.equals(scenario.getSiegeCoords())) {
                scenario.setSiegeCoords(null);
            }
        }

        track.getCutOffFacilities().remove(source);
    }

    /**
     * Removes whatever occupies {@code source} - facility, scenario, occupying point of interest, and its strategic
     * objective - when no free hex can receive it.
     */
    private static void dropOccupant(StratConTrackState track, StratConCoords source) {
        track.removeFacility(source);
        track.getScenarios().remove(source);

        StratConPointOfInterest occupyingPointOfInterest = track.getOccupyingPointOfInterest(source);
        if (occupyingPointOfInterest != null) {
            dropPointOfInterest(track, occupyingPointOfInterest);
        }

        removeObjectiveAt(track, source);
        dropFacilityState(track, source);
    }

    /** Drops any strategic objective tied to a hex whose occupant could not be saved, so nothing points at dead ground. */
    private static void removeObjectiveAt(StratConTrackState track, StratConCoords coords) {
        track.getStrategicObjectives().removeIf(objective -> coords.equals(objective.getObjectiveCoords()));
    }

    /** Moves any forces deployed to {@code source} along with the occupant that just moved to {@code destination}. */
    private static void moveAssignedForces(StratConTrackState track, StratConCoords source,
          StratConCoords destination) {
        Set<Integer> forces = track.getAssignedCoordForces().remove(source);
        if ((forces == null) || forces.isEmpty()) {
            return;
        }

        track.getAssignedCoordForces().computeIfAbsent(destination, key -> new HashSet<>()).addAll(forces);
        for (int forceID : forces) {
            track.getAssignedForceCoords().put(forceID, destination);
        }
    }

    /** Recalls every force still standing outside the sector, so no formation is stranded off the map. */
    private static void recallForcesOutsideBounds(StratConTrackState track) {
        List<Integer> stranded = new ArrayList<>();
        for (Map.Entry<Integer, StratConCoords> entry : track.getAssignedForceCoords().entrySet()) {
            if (track.isOutOfBounds(entry.getValue())) {
                stranded.add(entry.getKey());
            }
        }

        for (int forceID : stranded) {
            track.unassignFormation(forceID);
        }
        track.getAssignedCoordForces().keySet().removeIf(track::isOutOfBounds);
    }

    /**
     * Gives newly-exposed hexes terrain by extending their nearest already-mapped neighbor, so a grown sector reads as
     * more of the same country rather than a blank margin.
     */
    private static void fillNewHexes(StratConTrackState track) {
        for (int x = 0; x < track.getWidth(); x++) {
            for (int y = 0; y < track.getHeight(); y++) {
                StratConCoords coords = new StratConCoords(x, y);
                if (!track.getTerrainTile(coords).isEmpty()) {
                    continue;
                }

                // Walking left-to-right and top-to-bottom means the neighbor we copy has already been filled itself,
                // so terrain propagates outward from the old sector instead of leaving holes.
                String source = (x > 0) ?
                                      track.getTerrainTile(new StratConCoords(x - 1, y)) :
                                      track.getTerrainTile(new StratConCoords(x, max(0, y - 1)));
                track.setTerrainTile(coords, source.isEmpty() ? DEFAULT_FILL_TERRAIN : source);
            }
        }
    }

    private static boolean isOutside(StratConCoords coords, int width, int height) {
        return (coords.getX() >= width) || (coords.getY() >= height);
    }

    private static List<StratConCoords> outsideCoords(Collection<StratConCoords> coords, int width, int height) {
        List<StratConCoords> outside = new ArrayList<>();
        for (StratConCoords candidate : coords) {
            if (isOutside(candidate, width, height)) {
                outside.add(candidate);
            }
        }
        return outside;
    }

    /**
     * Re-settles a track after its terrain has been edited by a GM, so the sector stays internally consistent: cities
     * and occupants cannot be left sitting on new water, open water carries no fog, and the road network has to be
     * re-laid because ocean and relief are what drive its path costs.
     *
     * <p>Call this once when an edit is finished rather than per hex - it rebuilds the whole road network.</p>
     *
     * @param track    the track whose terrain just changed
     * @param contract the contract, for the planet-owner road rules
     * @param campaign the campaign, for the current date and options
     */
    public static void applyTerrainChange(StratConTrackState track, AbstractContract contract, Campaign campaign) {
        // A city that has just been flooded is no longer a city.
        track.getCities().removeIf(coords -> StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(coords)));

        StratConSectorGenerator.revealOceanHexes(track);
        relocateOccupantsOffOcean(track);
        connectFacilitiesToRoads(track, contract, campaign);
    }

    /**
     * Folds the planet-owner's facilities on the given track into its road network, via the GM's sector-generation
     * strategy (a road-less generator ignores this). Call when the sector itself is laid out: at contract start, when
     * the GM regenerates the sector or edits its terrain, and when the GM adds or removes a city.
     *
     * <p>Deliberately <em>not</em> called when a facility comes or goes after the contract is generated - whether a GM
     * adds or removes one, enemy engineers raise an outpost, the player builds one, or one changes hands or is
     * destroyed in play. A road is built ground, so a base turning up at the end of one does not lay it, and one taken
     * or razed does not tear it up - and because this rebuilds the entire network from scratch, calling it
     * mid-campaign could redraw roads far from the facility that changed.</p>
     *
     * <p>Both sides' supply routes follow the roads, so they are laid afresh here too (see
     * {@link StratConFacilitySupply#rebuildNetworks}). A facility that comes or goes later is joined to, or dropped
     * from, the routes as they stand instead.</p>
     *
     * @param track    the track whose road network to refresh
     * @param contract the contract (source of the planet and the employer/enemy factions)
     * @param campaign the campaign, for the current date and options
     */
    public static void connectFacilitiesToRoads(StratConTrackState track, AbstractContract contract,
          Campaign campaign) {
        StratConGMs.sectorGeneration(campaign.getCampaignOptions())
              .connectFacilitiesToRoads(track,
                    planetOwnedFacilityCoords(track, contract, campaign.getLocalDate()));
        StratConFacilitySupply.rebuildNetworks(track);
    }

    /**
     * Returns the hexes of facilities whose owning side controls the contract's planet. Allied (and player) facilities
     * count when the employer holds the planet; opposing facilities count when the enemy holds it. On a contested world
     * both sides can qualify; on a world held by neither contract party, none do.
     *
     * @param track    the track whose facilities to examine
     * @param contract the contract (source of the planet and the employer/enemy factions)
     * @param date     the date at which to evaluate planetary ownership
     *
     * @return the coordinates of the qualifying facilities (possibly empty)
     */
    private static Set<StratConCoords> planetOwnedFacilityCoords(StratConTrackState track, AbstractContract contract,
          LocalDate date) {
        Set<StratConCoords> result = new HashSet<>();

        Planet planet = contract.getTargetPlanet();
        if (planet == null) {
            return result;
        }

        Set<Faction> owners = planet.getFactionSet(date);
        boolean employerOwns = owners.contains(contract.getEmployerFaction());
        boolean enemyOwns = owners.contains(contract.getEnemyFaction());

        if (!employerOwns && !enemyOwns) {
            return result;
        }

        for (Map.Entry<StratConCoords, StratConFacility> entry : track.getFacilities().entrySet()) {
            ForceAlignment owner = entry.getValue().getOwner();
            boolean planetOwned = (enemyOwns && (owner == ForceAlignment.Opposing)) ||
                                        (employerOwns &&
                                               ((owner == ForceAlignment.Allied) || (owner == ForceAlignment.Player)));
            if (planetOwned) {
                result.add(entry.getKey());
            }
        }

        return result;
    }

    /**
     * Moves any facility, scenario, or occupying point of interest that a regeneration left sitting on an ocean hex to
     * a fresh, non-ocean unoccupied hex, carrying any strategic-objective marker along with it. Land-only points of
     * interest that do not occupy their hex are moved ashore the same way; any others stay put, since they can sit on
     * water. Everything is left in place if the sector has no free land to receive it.
     *
     * @param track the freshly regenerated track to clean up
     */
    private static void relocateOccupantsOffOcean(StratConTrackState track) {
        List<StratConCoords> floodedFacilities = floodedCoords(track, track.getFacilities().keySet());
        List<StratConCoords> floodedScenarios = floodedCoords(track, track.getScenarios().keySet());
        List<StratConCoords> floodedPointsOfInterest = floodedCoords(track, occupyingPointOfInterestCoords(track));

        for (StratConCoords source : occupiedCoords(floodedFacilities, floodedScenarios, floodedPointsOfInterest)) {
            StratConCoords destination = findRelocationCoords(track, source);
            if (destination == null) {
                // No dry land left to receive it; leave the occupant where it is rather than destroy it.
                break;
            }

            relocateOccupant(track, source, destination);
        }

        relocateLandOnlyPointsOfInterestOffOcean(track);

        // A force standing on ground that just flooded, with no facility or scenario to carry it ashore, is recalled.
        recallForcesOnOcean(track);
    }

    /**
     * Moves every land-only point of interest that does not occupy its hex, and that a terrain change has left on
     * ocean, to dry land: a hex its type's placement rules allow if there is one, else any free dry hex. Left in place
     * if the sector has no dry land to receive it.
     */
    private static void relocateLandOnlyPointsOfInterestOffOcean(StratConTrackState track) {
        List<StratConPointOfInterest> floodedPointsOfInterest = new ArrayList<>();
        for (StratConPointOfInterest pointOfInterest : track.getPointsOfInterest()) {
            StratConCoords coords = pointOfInterest.getCoords();
            if (!pointOfInterest.occupiesHex() &&
                      (coords != null) &&
                      isLandOnly(pointOfInterest) &&
                      StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(coords))) {
                floodedPointsOfInterest.add(pointOfInterest);
            }
        }

        for (StratConPointOfInterest pointOfInterest : floodedPointsOfInterest) {
            // Prefer a hex its type's placement rules allow; it needs no free hex of its own, only dry land.
            StratConCoords destination = StratConPointOfInterestPlacer.findPlacementCoords(track,
                  pointOfInterest.getDefinition());
            if (destination == null) {
                destination = getUnoccupiedCoords(track);
            }

            if (destination == null) {
                // No dry land left to receive it; leave it where it is rather than destroy it.
                continue;
            }

            track.movePointOfInterest(pointOfInterest.getId(), destination);
        }
    }

    /** @return those of the given occupant hexes that a terrain change has left sitting on ocean. */
    private static List<StratConCoords> floodedCoords(StratConTrackState track, Collection<StratConCoords> coords) {
        List<StratConCoords> flooded = new ArrayList<>();
        for (StratConCoords candidate : coords) {
            if (StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(candidate))) {
                flooded.add(candidate);
            }
        }
        return flooded;
    }

    /**
     * Recalls every force left standing on water, so no formation is stranded at sea after a hex floods.
     *
     * <p>The ocean counterpart to {@link #recallForcesOutsideBounds}: a regeneration or a GM painting {@code Sea} over
     * an occupied hex can put a deployed force in water just as a shrink can put one outside the map.</p>
     */
    private static void recallForcesOnOcean(StratConTrackState track) {
        List<Integer> stranded = new ArrayList<>();
        for (Map.Entry<Integer, StratConCoords> entry : track.getAssignedForceCoords().entrySet()) {
            if (StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(entry.getValue()))) {
                stranded.add(entry.getKey());
            }
        }

        for (int forceID : stranded) {
            track.unassignFormation(forceID);
        }
        track.getAssignedCoordForces()
              .keySet()
              .removeIf(coords -> StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(coords)));
    }

    /**
     * Applies the legacy track dimensions: a total of {@code formations * 28} hexes laid out as a rectangle that is
     * wider than it is tall, so a scout formation deployed to a fresh spot each week can more or less cover it.
     *
     * <p>The area is capped at {@link #MAX_SECTOR_HEXES}, matching the improved path. Nothing reaches that today,
     * because the legacy count hands every sector at most three formations and so at most 84 hexes - the cap is here so
     * that a future count method built on legacy sizing cannot produce an unbounded map. No trim loop is needed after
     * it: {@code width} is the floored quotient of the capped total, so the laid-out area cannot exceed it.</p>
     */
    private static void applyLegacyDimensions(StratConTrackState track, int numFormations) {
        int numHexes = min(MAX_SECTOR_HEXES, numFormations * LEGACY_HEXES_PER_FORMATION);
        int height = max(1, (int) Math.floor(Math.sqrt(numHexes)));
        int width = numHexes / height;
        track.setWidth(width);
        track.setHeight(height);
    }

    /**
     * Applies the improved track dimensions. Starts from a quarter's scouting budget for the sector's combat teams,
     * scaled by planetary size and the configured size multiplier to get the dry playable target, then grows the sector
     * to offset ocean so the dry target survives. The area is laid out by {@link #rollSectorShape}, which rolls a
     * weighted aspect ratio - sectors are deliberately not square.
     */
    private static void applyImprovedDimensions(StratConTrackState track, SectorSpec sector, PlanetProfile profile,
          double sizeMultiplier) {
        // The ceiling is a backstop rather than a working limit: the planner has already split the contract into enough
        // sectors that none of them should ask for more than this. It stays because rounding and the shape roll can
        // land a hex or two over.
        int totalHexes = min(MAX_SECTOR_HEXES, requestedHexes(sector.requiredLances(), profile, sizeMultiplier));

        SectorDimensions shape = rollSectorShape(totalHexes);
        track.setWidth(shape.width());
        track.setHeight(shape.height());
    }

    /**
     * @return the total hexes a sector fronting the given combat teams asks for on this planet, before the area ceiling
     *       is applied.
     *
     *       <p>Size the sector to what its own recon can cover in a quarter: a third of the combat teams fronting it
     *       are assumed to be recon, and each covers {@link #RECON_HEXES_PER_QUARTER} hexes of dry ground in three
     *       months. The recon count is deliberately NOT rounded - a sector fronting four teams gets 1.33 recon teams'
     *       worth of ground, not one team's. Rounding down undersized every sector whose team count was not a multiple
     *       of three. It is floored at one, because even the smallest sector is scouted by someone. The dry total is
     *       then grown by the planet's land fraction, since ocean is not playable.</p>
     */
    static int requestedHexes(int combatTeams, PlanetProfile profile, double sizeMultiplier) {
        double reconTeams = max(1.0, combatTeams / (double) COMBAT_TEAMS_PER_RECON_FORCE);
        double landHexes = reconTeams * RECON_HEXES_PER_QUARTER * profile.sizeFactor() * sizeMultiplier;
        int playableHexes = max(1, (int) Math.round(landHexes));

        double landFraction = max(MINIMUM_LAND_FRACTION, 1.0 - (profile.waterPercent() / 100.0));

        return (int) Math.round(playableHexes / landFraction);
    }

    /**
     * @return the most combat teams a single sector on this planet can front without asking for more ground than
     *       {@link #MAX_SECTOR_HEXES} will grant.
     *
     *       <p>Used by the planner to split a contract into enough sectors that none of them is clipped by the
     *       ceiling. The threshold is planetary, not fixed: a dry, small world fits far more teams into one sector than
     *       a large ocean world does, so this cannot be a constant. Searched rather than solved because the sizing rule
     *       rounds twice and floors the recon share, which an inverted formula would have to reproduce exactly to stay
     *       in step with it.</p>
     */
    public static int maximumTeamsPerSector(PlanetProfile profile, double sizeMultiplier) {
        int teams = 1;
        while ((teams < MAXIMUM_TEAMS_PER_SECTOR_SEARCH_LIMIT) &&
                     (requestedHexes(teams + 1, profile, sizeMultiplier) <= MAX_SECTOR_HEXES)) {
            teams++;
        }

        return teams;
    }

    /** A sector's laid-out proportions. */
    private record SectorDimensions(int width, int height) {}

    /**
     * Lays a sector's area out into width and height, rolling a fresh {@link SectorShapeProfile#SectorShapeProfile} for
     * the proportions.
     *
     * @param totalHexes the area to lay out
     *
     * @return the resulting dimensions, both inside the playable bounds and together inside the area ceiling
     */
    private static SectorDimensions rollSectorShape(int totalHexes) {
        // Both dimensions are derived from the ratio rather than one from the other, so a 1.0 ratio really is square
        // instead of drifting a hex wide.
        double aspectRatio = StratConSectorShape.getInstance().selectProfile().aspectRatioOrDefault();
        int width = clampDimension((int) Math.round(Math.sqrt(totalHexes * aspectRatio)));
        int height = clampDimension((int) Math.round(Math.sqrt(totalHexes / aspectRatio)));

        // Rounding each dimension independently can nudge the laid-out area just past the ceiling, so trim the longer
        // side until it fits. The ceiling is meant to be a hard bound, not an approximate one.
        while (((width * height) > MAX_SECTOR_HEXES) && (max(width, height) > MIN_SECTOR_DIMENSION)) {
            if (width >= height) {
                width--;
            } else {
                height--;
            }
        }

        return new SectorDimensions(width, height);
    }

    /**
     * Re-rolls a sector's proportions when it is regenerated, so a regenerated sector is not stuck with the shape it
     * happened to be given when the contract was signed. Its <em>area</em> is preserved - regeneration re-rolls the
     * terrain and climate, not how much sector there is to fight over.
     *
     * <p>If the new proportions would leave more facilities and scenarios outside the sector than it can re-home, the
     * current shape is kept. A cosmetic re-roll is not worth destroying anything over.</p>
     */
    private static void reshapeForRegeneration(StratConTrackState track) {
        SectorDimensions shape = rollSectorShape(track.getWidth() * track.getHeight());
        if ((shape.width() == track.getWidth()) && (shape.height() == track.getHeight())) {
            return;
        }

        if (!previewResize(track, shape.width(), shape.height()).fits()) {
            return;
        }

        applyNewBounds(track, shape.width(), shape.height());
    }

    /** Keeps a sector dimension inside the playable range, so no shape can produce a sliver or a runaway map. */
    private static int clampDimension(int dimension) {
        return Math.clamp(dimension, MIN_SECTOR_DIMENSION, MAX_SECTOR_DIMENSION);
    }

    /**
     * Improved temperature: the planet's equatorial temperature, shifted colder by the sector's latitude band, plus a
     * small local variation of -5 to +5 degrees.
     */
    private static int improvedTemperature(PlanetProfile profile, LatitudeBand latitudeBand) {
        int localVariation = Compute.randomInt(11) - 5;
        return profile.temperatureCelsius() + latitudeBand.getTemperatureOffset() + localVariation;
    }

    /**
     * Legacy temperature: the equatorial temperature with a random -40 to +10 degree swing, on the notion that the
     * equator is about as hot as it gets, with some exceptions.
     */
    private static int legacyTemperature(int equatorialTemperature) {
        int tempVariation = Compute.randomInt(51) - 40;
        return equatorialTemperature + tempVariation;
    }

    /**
     * Generates an array list representing the number of objects to place in a given number of tracks.
     */
    private static List<Integer> trackObjectDistribution(int numObjects, int numTracks) {
        // This ensures we're not at risk of dividing by 0
        numTracks = max(1, numTracks);

        List<Integer> retVal = new ArrayList<>();
        int leftOver = numObjects % numTracks;

        for (int track = 0; track < numTracks; track++) {
            int trackObjects = numObjects / numTracks;

            // if we are unevenly distributed, add an extra one
            if (leftOver > 0) {
                trackObjects++;
                leftOver--;
            }

            retVal.add(trackObjects);
        }

        // don't always front-load extra objects
        Collections.shuffle(retVal);
        return retVal;
    }

    /**
     * Worker function that takes a track state and plops down the given number of facilities owned by the given faction
     * Avoids places with existing facilities and scenarios, capable of taking facility sub set and setting strategic
     * objective flag.
     *
     * @param objectiveType the strategic objective each facility is tied to, or {@code null} for facilities that are no
     *                      objective at all
     */
    // Package-private rather than private so the capacity rules can be tested directly; reaching them through contract
    // initialization would mean standing up a whole contract to assert on a placement loop.
    static void initializeTrackFacilities(StratConTrackState trackState, int numFacilities, ForceAlignment owner,
          @Nullable StrategicObjectiveType objectiveType, List<String> modifiers) {
        initializeTrackFacilities(trackState, numFacilities, owner, objectiveType, modifiers, FacilityTier.BASE);
    }

    /**
     * As {@link #initializeTrackFacilities(StratConTrackState, int, ForceAlignment, StrategicObjectiveType, List)},
     * placing facilities of the given tier, each with a full garrison.
     *
     * @param tier the tier of every facility placed
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void initializeTrackFacilities(StratConTrackState trackState, int numFacilities, ForceAlignment owner,
          @Nullable StrategicObjectiveType objectiveType, List<String> modifiers, FacilityTier tier) {
        initializeTrackFacilities(trackState, numFacilities, owner, objectiveType, modifiers, tier, null);
    }

    /**
     * As {@link #initializeTrackFacilities(StratConTrackState, int, ForceAlignment, StrategicObjectiveType, List,
     * FacilityTier)}, picking each facility's type from a contract's facility profile.
     *
     * @param facilityProfile the contract's facility profile, or {@code null} for random types
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void initializeTrackFacilities(StratConTrackState trackState, int numFacilities, ForceAlignment owner,
          @Nullable StrategicObjectiveType objectiveType, List<String> modifiers, FacilityTier tier,
          @Nullable StratConContractFacilityProfile facilityProfile) {
        boolean strategicObjective = objectiveType != null;

        int capacity = facilityCapacity(trackState);
        int placed = 0;

        for (int fCount = 0; fCount < numFacilities; fCount++) {
            // Stop deliberately at capacity rather than running on until placement happens to fail.
            if (trackState.getOccupiedHexCount() >= capacity) {
                break;
            }

            StratConFacility sf;
            if (facilityProfile != null) {
                sf = facilityProfile.createFacility(owner);
            } else {
                sf = owner == ForceAlignment.Allied ?
                           StratConFacilityFactory.getRandomAlliedFacility() :
                           StratConFacilityFactory.getRandomHostileFacility();
            }
            if (sf == null) {
                break;
            }

            sf.setOwner(owner);
            sf.setTier(tier);
            FacilityTrait.assignRandomTraits(sf);
            sf.setGarrison(sf.getGarrisonMaximum());
            sf.setStrategicObjective(strategicObjective);
            sf.addAdditionalLocalModifiers(modifiers);

            StratConCoords coords = getUnoccupiedCoords(trackState);

            if (coords == null) {
                break;
            }

            placed++;
            trackState.addFacility(coords, sf);

            if (strategicObjective) {
                StratConStrategicObjective sso = new StratConStrategicObjective();
                sso.setObjectiveCoords(coords);

                if (sf.getOwner() == ForceAlignment.Allied) {
                    trackState.getRevealedCoords().add(coords);
                    sf.setVisible(true);
                } else {
                    sf.setVisible(false);
                }

                sso.setObjectiveType(objectiveType);

                trackState.addStrategicObjective(sso);
            }
        }

        if (placed < numFacilities) {
            LOGGER.info("Sector {} had room for {} of {} {} facilities. The contract asks for facilities in " +
                              "proportion to its combat teams, but a sector's area is capped, so a large contract in " +
                              "few sectors can want more than its ground will hold.",
                  trackState.getDisplayableName(),
                  placed,
                  numFacilities,
                  owner);
        }
    }

    /**
     * @param track a sector
     *
     * @return {@code true} if the sector has room for another facility under its cap (see
     *       {@link #facilityCapacity})
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean hasRoomForFacility(StratConTrackState track) {
        return track.getOccupiedHexCount() < facilityCapacity(track);
    }

    /**
     * @param track a sector
     *
     * @return how many hexes the sector lets facilities, scenarios and points of interest take up (see
     *       {@link #hasRoomForFacility})
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int getFacilityCapacity(StratConTrackState track) {
        return facilityCapacity(track);
    }

    /**
     * @return how many facilities a sector will accept, being a fraction of the hexes that can actually hold one.
     *
     *       <p>Two things make this narrower than it looks. Only dry land counts - {@link #getUnoccupiedCoords} never
     *       returns an ocean hex - so a wet sector holds far fewer facilities than its width times its height would
     *       suggest. And only part of that land is offered, because scenarios need somewhere to spawn for the life of
     *       the contract; a sector paved with facilities has nowhere left to fight.</p>
     */
    private static int facilityCapacity(StratConTrackState trackState) {
        int placeable = 0;
        for (int x = 0; x < trackState.getWidth(); x++) {
            for (int y = 0; y < trackState.getHeight(); y++) {
                if (!StratConBiomeManifest.isOceanTerrain(trackState.getTerrainTile(new StratConCoords(x, y)))) {
                    placeable++;
                }
            }
        }

        return max(1, (int) Math.round(placeable * MAXIMUM_FACILITY_COVERAGE));
    }

    /**
     * Spawns Essential (specific-scenario strategic objective) scenarios whose day has come, each in a random sector.
     *
     * <p>Essential scenarios are scheduled when the contract is accepted, one a month per point of Scale, each on a
     * random day within its month (see {@link #scheduleStrategicScenarioSpawnDates}). The daily StratCon lifecycle calls
     * this with however many are due. The scenarios are drawn from the contract definition's
     * {@link StrategicObjectiveType#SpecificScenarioVictory} template pool and placed visible and ready to fight (see
     * {@link #initializeObjectiveScenarios}). One whose sector is full is placed in another sector instead.</p>
     *
     * <p>Does nothing in mapless mode (there is no map to place on), when the contract has no campaign state, or when
     * the contract definition has no specific-scenario objective.</p>
     *
     * @param campaign      the campaign managing overall gameplay
     * @param contract      the contract whose strategic scenarios are being spawned
     * @param scenarioCount how many strategic scenarios to spawn (skipped when not positive)
     */
    public static void spawnScheduledStrategicScenarios(Campaign campaign, AbstractContract contract,
          int scenarioCount) {
        if (scenarioCount <= 0) {
            return;
        }

        StratConCampaignState campaignState = contract.getStratConCampaignState();
        if (campaignState == null) {
            return;
        }

        // Objective scenarios are placed on a map; mapless play never placed them, so it spawns none here either.
        if (campaign.getCampaignOptions().isUseStratConMaplessMode()) {
            return;
        }

        ObjectiveParameters specificObjective = getEssentialScenarioObjective(
              StratConContractDefinition.getContractDefinition(contract.getObjectiveType()));
        if (specificObjective == null) {
            return;
        }

        // Each lands in a random sector. One whose sector is full tries the others, in random order, so none is lost
        // while any sector has room. A sector with room that still fails - no template, say - is not the sector's
        // fault, so no other is tried: they would fail, and log, the same way.
        for (int scenario = 0; scenario < scenarioCount; scenario++) {
            List<StratConTrackState> tracks = new ArrayList<>(campaignState.getTracks());
            boolean isSectorFound = false;
            while (!tracks.isEmpty() && !isSectorFound) {
                StratConTrackState track = tracks.remove(Compute.randomInt(tracks.size()));
                if (getUnoccupiedCoords(track) == null) {
                    continue;
                }

                initializeObjectiveScenarios(campaign,
                      contract,
                      track,
                      1,
                      specificObjective.getObjectiveScenarios(),
                      specificObjective.getObjectiveScenarioModifiers());
                isSectorFound = true;
            }

            if (!isSectorFound) {
                LOGGER.warn("Every sector of contract {} is full; an Essential scenario could not be placed.",
                      contract.getName());
            }
        }
    }

    /**
     * Initializes and populates a StratCon track with a specified number of objective scenarios. This method selects
     * scenario templates, places them on the track in unoccupied coordinates, and optionally assigns facilities and
     * objectives based on predefined rules.
     *
     * <p>The key steps of this method include:
     * <ul>
     *   <li>Selecting scenario templates from the provided list of objective scenarios.</li>
     *   <li>Identifying unoccupied coordinates on the track to place each scenario.</li>
     *   <li>Adding facilities if the scenario template requires them (hostile or allied).</li>
     *   <li>Generating and configuring scenarios with relevant attributes and modifiers:</li>
     *   <ul>
     *     <li>Marking scenarios as strategic objectives.</li>
     *     <li>Adding optional modifiers to provide additional effects or conditions.</li>
     *   </ul>
     *   <li>Tracking newly added scenarios as strategic objectives for gameplay purposes.</li>
     * </ul>
     *
     * <p>The scenarios keep the deployment dates {@code generateScenario} assigns and are left uncloaked, so each is
     * ready to fight like a normal scenario as soon as it is placed - the player does not have to scout it out first.
     * They are placed on their scheduled day by {@link #spawnScheduledStrategicScenarios}.</p>
     *
     * @param campaign           the {@link Campaign} managing the state of the overall gameplay
     * @param contract           the {@link AbstractContract} related to the current StratCon campaign
     * @param trackState         the {@link StratConTrackState} representing the track where objectives are placed
     * @param numScenarios       the number of objective scenarios to generate
     * @param objectiveScenarios a list of {@link String} identifiers for potential scenarios that can be generated
     * @param objectiveModifiers a list of optional {@link String} modifiers to apply to the generated scenarios; can be
     *                           {@code null} if no modifiers are required
     */
    private static void initializeObjectiveScenarios(Campaign campaign, AbstractContract contract,
          StratConTrackState trackState, int numScenarios, List<String> objectiveScenarios,
          List<String> objectiveModifiers) {
        // pick scenario from subset
        // place it on the map somewhere nothing else has been placed yet
        // if it's a facility scenario, place the facility
        // run generateScenario() to apply all the necessary mods
        // apply objective mods (?)

        int trackSize = trackState.getWidth() * trackState.getHeight();

        for (int sCount = 0; sCount < numScenarios; sCount++) {
            // if there's no possible empty places to put down a new scenario, then move on
            if (trackState.getOccupiedHexCount() >= trackSize) {
                break;
            }

            // pick
            ScenarioTemplate template = StratConScenarioFactory.getSpecificScenario(objectiveScenarios.get(Compute.randomInt(
                  objectiveScenarios.size())));

            if (template == null) {
                LOGGER.error("Unable to place objective scenario on track {}, as no scenario template was available.",
                      trackState.getDisplayableName());
                continue;
            }

            StratConCoords coords = getUnoccupiedCoords(trackState);

            if (coords == null) {
                LOGGER.error("Unable to place objective scenario on track {}, as all coords were occupied. Aborting.",
                      trackState.getDisplayableName());
                return;
            }

            // facility
            StratConFacility facility = null;
            if (template.isFacilityScenario()) {
                facility = createMidContractFacility(campaign,
                      contract,
                      template.isHostileFacility() ? ForceAlignment.Opposing : ForceAlignment.Allied,
                      true);
                if (facility == null) {
                    // Without a facility to sit on, a facility scenario has nothing to fight over; skip it rather
                    // than place one whose objectives point at a missing facility.
                    LOGGER.warn("No facility for objective scenario {} on track {}; skipping it.",
                          template.name,
                          trackState.getDisplayableName());
                    continue;
                }
                trackState.addFacility(coords, facility);
            }

            // create scenario - don't assign a force yet
            StratConScenario scenario = StratConRulesManager.generateScenario(campaign,
                  contract,
                  trackState,
                  Formation.FORMATION_NONE,
                  coords,
                  template,
                  null,
                  true);

            if (scenario != null) {
                if (facility != null) {
                    StratConRulesManager.setupFacilityScenario(campaign, scenario, facility, null);
                }

                // These appear over the contract's run on their scheduled day and are meant to be fought like any
                // normal scenario: keep the deployment dates generateScenario set and leave them uncloaked, so the
                // player can engage immediately rather than having to scout them out first.
                scenario.setStrategicObjective(true);
                scenario.setTurningPoint(false);
                // apply objective mods. With Facility Operations a facility fight is decided by its result alone (see
                // StratConRulesManager.setupFacilityScenario), so the facility objectives of legacy fights - such as
                // an Observation Raid's recon or an Extraction Raid's extract - are left off.
                boolean isResultDecidedFacilityFight = (facility != null) && StratConFacilityOperations.isEnabled(
                      campaign);
                if (objectiveModifiers != null) {
                    for (String modifier : objectiveModifiers) {
                        if (isResultDecidedFacilityFight && AtBScenarioModifier.isLegacyFacilityObjectiveModifier(
                              modifier)) {
                            continue;
                        }
                        scenario.getBackingScenario()
                              .addScenarioModifier(AtBScenarioModifier.getScenarioModifier(modifier));
                    }
                }

                trackState.addScenario(scenario);

                // Reveal the hex (and any facility placed with the scenario) so its location is known from the start,
                // as befits a scenario that is already visible and fightable: the objectives list then shows its
                // coordinates instead of the "Locate and..." wording used for hexes still to be scouted.
                trackState.getRevealedCoords().add(coords);
                if (facility != null) {
                    facility.setVisible(true);
                }

                StratConStrategicObjective sso = new StratConStrategicObjective();
                sso.setObjectiveCoords(coords);
                sso.setObjectiveType(StrategicObjectiveType.SpecificScenarioVictory);
                sso.setDesiredObjectiveCount(1);
                trackState.addStrategicObjective(sso);
            } else if (facility != null) {
                trackState.removeFacility(coords);
            }
        }
    }

    /**
     * Searches for a random, unoccupied coordinate on the specified {@link StratConTrackState}.
     *
     * <p>This method provides a basic, simplified call to search for an unoccupied coordinate
     * with default settings: hexes containing player facilities and forces are not considered eligible targets, and
     * strategic targets are not emphasized.</p>
     *
     * <p>Delegates to {@link #getUnoccupiedCoords(StratConTrackState, boolean, boolean, boolean)}
     * with default values.</p>
     *
     * @param trackState the {@link StratConTrackState} on which to search for unoccupied coordinates
     *
     * @return a {@link StratConCoords} object representing a suitable, unoccupied location, or {@code null} if no such
     *       location is available
     */
    public static @Nullable StratConCoords getUnoccupiedCoords(StratConTrackState trackState) {
        return getUnoccupiedCoords(trackState, false, false, false);
    }

    /**
     * Searches for a suitable, random unoccupied coordinate on the specified {@link StratConTrackState}, applying
     * optional rules regarding player facilities, player forces, and strategic weighting.
     *
     * <p>A coordinate is considered suitable when all the following are true:</p>
     * <ul>
     *     <li>There is <b>no active scenario</b> at that coordinate.</li>
     *     <li>There is <b>no point of interest that occupies</b> that coordinate.</li>
     *     <li>The coordinate does <b>not</b> contain player-assigned forces, unless {@code
     *     allowPlayerForces} is {@code true}.</li>
     *     <li>The coordinate either contains no facility, or contains an <b>allied facility</b> and
     *     {@code allowPlayerFacilities} is {@code true}.</li>
     * </ul>
     *
     * <p>Suitable coordinates are added into a weighted pool:</p>
     * <ul>
     *     <li>Empty coordinates (no facility, no forces) receive a default weight of {@code 1}.</li>
     *     <li>Allowed allied facilities receive a higher weight when {@code emphasizeStrategicTargets} is
     *     {@code true}.</li>
     *     <li>Allowed player-force coordinates receive one more weight for each formation deployed there when
     *     {@code emphasizeStrategicTargets} is {@code true}: twice an empty hex's for one formation, three times for
     *     two, and so on - a small bias towards where the player's forces are.</li>
     * </ul>
     *
     * <p>The allied facility weight is {@code max(trackWidth, trackHeight)} when {@code emphasizeStrategicTargets} is
     * enabled, and {@code 1} otherwise.</p>
     *
     * <p>The method returns one randomly weighted coordinate, or {@code null} if no valid coordinates are
     * available.</p>
     *
     * @param trackState                the {@link StratConTrackState} to search for unoccupied coordinates
     * @param allowPlayerFacilities     whether allied (player-owned or allied-owned) facilities are considered valid
     * @param allowPlayerForces         whether coordinates containing player-assigned forces are valid; if
     *                                  {@code false}, such coordinates are excluded entirely
     * @param emphasizeStrategicTargets whether to apply increased weighting to strategic locations (allowed allied
     *                                  facilities and allowed player-force coordinates)
     *
     * @return a randomly weighted, valid {@link StratConCoords}, or {@code null} if none exist
     */
    public static @Nullable StratConCoords getUnoccupiedCoords(StratConTrackState trackState,
          boolean allowPlayerFacilities, boolean allowPlayerForces, boolean emphasizeStrategicTargets) {
        final int trackHeight = trackState.getHeight();
        final int trackWidth = trackState.getWidth();

        int defaultWeight = 1;
        int strategicEmphasis = emphasizeStrategicTargets ? max(trackHeight, trackWidth) : defaultWeight;

        Collection<StratConCoords> forceCoords = trackState.getAssignedForceCoords().values();
        WeightedIntMap<StratConCoords> weightedMap = new WeightedIntMap<>();
        for (int y = 0; y < trackHeight; y++) {
            for (int x = 0; x < trackWidth; x++) {
                StratConCoords coords = new StratConCoords(x, y);
                if (!isUnoccupied(trackState, coords, forceCoords, allowPlayerFacilities, allowPlayerForces)) {
                    continue;
                }

                int weight = defaultWeight;
                if (trackState.getFacility(coords) != null) {
                    weight = strategicEmphasis;
                } else if (forceCoords.contains(coords) && emphasizeStrategicTargets) {
                    Set<Integer> formationsHere = trackState.getAssignedCoordForces().get(coords);
                    weight = getPlayerForceHexWeight((formationsHere == null) ? 0 : formationsHere.size());
                }
                weightedMap.add(weight, coords);
            }
        }

        return weightedMap.randomItem();
    }

    /**
     * @param forceCoords the hexes where player formations are deployed
     *
     * @return {@code true} if a scenario or facility could be placed on the hex, by the rules of
     *       {@link #getUnoccupiedCoords(StratConTrackState, boolean, boolean, boolean)}
     */
    private static boolean isUnoccupied(StratConTrackState track, StratConCoords coords,
          Collection<StratConCoords> forceCoords, boolean allowPlayerFacilities, boolean allowPlayerForces) {
        // Ocean hexes never host scenarios or facilities.
        if (StratConBiomeManifest.isOceanTerrain(track.getTerrainTile(coords))) {
            return false;
        }

        if (track.getScenario(coords) != null) {
            return false;
        }

        // A point of interest that occupies its hex keeps scenarios and facilities off it.
        if (track.getOccupyingPointOfInterest(coords) != null) {
            return false;
        }

        if (forceCoords.contains(coords) && !allowPlayerForces) {
            return false;
        }

        // Both rules must hold: a formation standing on an enemy facility does not make the facility a place for a
        // scenario to spawn, or the enemy's scenario would become an assault the player never ordered.
        StratConFacility facility = track.getFacility(coords);
        return (facility == null) || (allowPlayerFacilities && facility.isOwnerAlliedToPlayer());
    }

    /**
     * The weight a hex where player formations are deployed gets when a normal scenario's hex is picked (see
     * {@link #getUnoccupiedCoords(StratConTrackState, boolean, boolean, boolean)}): a small bias towards the player's
     * forces, growing with how many formations are there. An empty hex weighs 1.
     *
     * @param formationCount how many formations are deployed on the hex
     *
     * @return 1 plus the number of formations, counting at least one: twice an empty hex for one formation, three
     *       times for two, and so on
     *
     * @author Illiani
     * @since 0.51.01
     */
    static int getPlayerForceHexWeight(int formationCount) {
        return 1 + Math.max(1, formationCount);
    }

    /**
     * Given a mission (that's an AtB contract), restore track state information, such as pointers from StratCon
     * scenario objects to AtB scenario objects.
     */
    public static void restoreTransientStratconInformation(AbstractContract mission, Campaign campaign) {
        // Having loaded scenarios and such, we now need to go through any StratCon
        // scenarios for this contract
        // and set their backing scenario pointers to the existing scenarios stored in
        // the campaign for this contract
        StratConCampaignState campaignState = mission.getStratConCampaignState();
        if (campaignState != null) {
            // The campaign state's contract is an @XmlTransient back-pointer, so it comes back null from the save.
            // Restore it before anything reads it: deploying a force to a scenario goes through
            // StratConCampaignState.getContract(), which would otherwise hand a null contract to scenario generation.
            campaignState.setContract(mission);

            for (StratConTrackState track : campaignState.getTracks()) {
                for (StratConScenario scenario : track.getScenarios().values()) {
                    Scenario campaignScenario = campaign.getScenario(scenario.getBackingScenarioID());

                    if ((campaignScenario instanceof AtBDynamicScenario)) {
                        scenario.setBackingScenario((AtBDynamicScenario) campaignScenario);
                    } else {
                        LOGGER.warn("Unable to set backing scenario for StratCon scenario in track {} ID {}",
                              track.getDisplayableName(),
                              scenario.getBackingScenarioID());
                    }
                }
            }
        }
    }
}
