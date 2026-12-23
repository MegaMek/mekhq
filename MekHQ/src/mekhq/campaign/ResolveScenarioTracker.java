/*
 * Copyright (c) 2009 Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
 * Copyright (C) 2013-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign;

import static java.lang.Math.ceil;
import static mekhq.campaign.enums.DailyReportType.TECHNICAL;
import static mekhq.campaign.mission.contract.contractData.ChaosObjectiveSpecialRules.SIMULATED_DAMAGE;
import static mekhq.campaign.mission.scenarios.Scenario.T_SPACE;
import static mekhq.campaign.parts.enums.PartQuality.QUALITY_D;
import static mekhq.campaign.randomEvents.prisoners.NonCombatPrisoners.getCivilianCaptives;
import static mekhq.campaign.universe.Faction.INDEPENDENT_FACTION_CODE;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

import jakarta.annotation.Nullable;
import megamek.client.IClient;
import megamek.common.CriticalSlot;
import megamek.common.autoResolve.acar.SimulatedClient;
import megamek.common.battleArmor.BattleArmor;
import megamek.common.compute.Compute;
import megamek.common.equipment.EscapePods;
import megamek.common.equipment.IArmorState;
import megamek.common.equipment.MiscType;
import megamek.common.event.PostGameResolution;
import megamek.common.icons.Camouflage;
import megamek.common.interfaces.IEntityRemovalConditions;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.MULParser;
import megamek.common.loaders.MekFileParser;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.options.OptionsConstants;
import megamek.common.units.*;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.Utilities;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.persons.PersonBattleFinishedEvent;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.force.Formation;
import mekhq.campaign.log.ServiceLogger;
import mekhq.campaign.log.UnitLogger;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractSpecialRules.ContractSupportPayments;
import mekhq.campaign.mission.scenarios.AtBScenario;
import mekhq.campaign.mission.scenarios.BotForce;
import mekhq.campaign.mission.scenarios.Loot;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.mission.scenarios.ScenarioStatus;
import mekhq.campaign.mission.scenarios.salvage.SalvageRecoveryPresenter;
import mekhq.campaign.parts.Part;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.familiarity.Familiarity;
import mekhq.campaign.personnel.familiarity.FamiliarityGainType;
import mekhq.campaign.personnel.medical.InjurySPAUtility;
import mekhq.campaign.personnel.turnoverAndRetention.Fatigue;
import mekhq.campaign.randomEvents.prisoners.CapturePrisoners;
import mekhq.campaign.unit.AerospaceRefueling;
import mekhq.campaign.unit.BombRearmer;
import mekhq.campaign.unit.SlotMounts;
import mekhq.campaign.unit.TestUnit;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.VehicleLocations;
import mekhq.campaign.unit.actions.AdjustLargeCraftAmmoAction;
import mekhq.campaign.universe.Faction;
import mekhq.gui.FileDialogs;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogNotification;
import mekhq.utilities.ReportingUtilities;

/**
 * This object will be the main workhorse for the scenario resolution wizard. It will keep track of information and be
 * fed back and forth between the various wizards
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class ResolveScenarioTracker {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.ResolveScenarioTracker";

    Map<UUID, Entity> entities;
    Map<UUID, List<Entity>> bayLoadedEntities;
    Map<Integer, UUID> idMap;
    Hashtable<UUID, UnitStatus> unitsStatus;
    Hashtable<UUID, UnitStatus> salvageStatus;
    Hashtable<UUID, Crew> pilots;
    Hashtable<UUID, Crew> mia;
    List<TestUnit> potentialSalvage;
    Money dropShipBonus;
    List<TestUnit> alliedUnits;
    List<TestUnit> actualSalvage;
    List<TestUnit> ransomedSalvage;
    List<TestUnit> leftoverSalvage;
    List<TestUnit> devastatedEnemyUnits;
    /** IDs of units in {@link #potentialSalvage} that were destroyed beyond recovery (ammo explosion, etc.). */
    Set<UUID> unsalvageableUnitIds;
    List<Unit> units;
    List<Loot> potentialLoot;
    List<Loot> actualLoot;
    Hashtable<UUID, PersonStatus> peopleStatus;
    Hashtable<UUID, OppositionPersonnelStatus> oppositionPersonnel;
    Hashtable<String, String> killCredits;
    Hashtable<UUID, EjectedCrew> ejections;
    Hashtable<UUID, EjectedCrew> enemyEjections;
    private final Map<UUID, WindRemoval> windRemovals = new LinkedHashMap<>();
    private final Map<UUID, WindCrew> windCrews = new LinkedHashMap<>();

    /* AtB */ int contractBreaches = 0;
    int bonusRolls = 0;

    /* Blob crew casualties */
    Map<PersonnelRole, Integer> killedTempCrew = new HashMap<>();

    /**
     * Blob crew losses rolled for the unit currently being processed, but not yet applied to it. Applying each loss
     * individually would reset the unit and fire a change event per casualty, so they are batched and applied by
     * {@link #applyPendingBlobCrewLosses(Unit)} once the unit's casualties have all been assigned.
     */
    private final Map<PersonnelRole, Integer> pendingBlobCrewLosses = new EnumMap<>(PersonnelRole.class);

    Campaign campaign;
    Scenario scenario;
    Optional<File> unitList = Optional.empty();
    IClient client;
    Boolean control;
    private PostGameResolution victoryEvent;
    private final CapturePrisoners capturePrisoners;

    private static final MMLogger logger = MMLogger.create(ResolveScenarioTracker.class);

    public ResolveScenarioTracker(Scenario s, Campaign c, boolean ctrl) {
        this.scenario = s;
        this.campaign = c;
        this.control = ctrl;
        unitsStatus = new Hashtable<>();
        salvageStatus = new Hashtable<>();
        potentialSalvage = new ArrayList<>();
        dropShipBonus = Money.zero();
        alliedUnits = new ArrayList<>();
        actualSalvage = new ArrayList<>();
        ransomedSalvage = new ArrayList<>();
        leftoverSalvage = new ArrayList<>();
        devastatedEnemyUnits = new ArrayList<>();
        unsalvageableUnitIds = new HashSet<>();
        pilots = new Hashtable<>();
        mia = new Hashtable<>();
        units = new ArrayList<>();
        potentialLoot = scenario.getLoot();
        actualLoot = new ArrayList<>();
        peopleStatus = new Hashtable<>();
        oppositionPersonnel = new Hashtable<>();
        killCredits = new Hashtable<>();
        ejections = new Hashtable<>();
        enemyEjections = new Hashtable<>();
        entities = new HashMap<>();
        bayLoadedEntities = new HashMap<>();
        idMap = new HashMap<>();
        for (UUID uid : scenario.getForces(campaign).getAllUnits(false)) {
            Unit u = campaign.getUnit(uid);
            if (null != u && null == u.checkDeployment()) {
                units.add(u);
                // assume its missing until we can confirm otherwise
                unitsStatus.put(uid, new UnitStatus(u));
            }
        }
        // add potential traitor units
        for (Unit u : scenario.getTraitorUnits(campaign)) {
            units.add(u);
            // assume its missing until we can confirm otherwise
            unitsStatus.put(u.getId(), new UnitStatus(u));
        }

        Faction searchingFaction = null;
        int sarQuality = QUALITY_D.ordinal();
        if (scenario instanceof AtBScenario) {
            AbstractContract contract = ((AtBScenario) scenario).getContract(campaign);

            if (control) {
                searchingFaction = campaign.getPlayerForce().getFaction();
            } else {
                searchingFaction = contract.getEnemyFaction();
                sarQuality = contract.getEnemyEquipmentRating();
            }
        }
        capturePrisoners = new CapturePrisoners(campaign, searchingFaction, scenario, sarQuality);
    }

    public CapturePrisoners getCapturePrisoners() {
        return capturePrisoners;
    }

    public boolean isAutoResolve() {
        return this.client instanceof SimulatedClient;
    }

    public void findUnitFile() {
        unitList = FileDialogs.openUnits(null);
    }

    public String getUnitFilePath() {
        return unitList.map(File::getAbsolutePath).orElse("No file selected");
    }

    public void setClient(IClient c) {
        client = c;
    }

    public void processMulFiles() {
        if (unitList.isPresent()) {
            try {
                loadUnitsAndPilots(unitList.get());
            } catch (Exception ex) {
                logger.error("", ex);
            }
        } else {
            initUnitsAndPilotsWithoutBattle();
        }

        recoverUnfoundDeployedUnits();

        checkStatusOfPersonnel();
    }

    /**
     * Recovers units that were deployed by MekHQ but never appeared in the game/MUL results. This can happen when the
     * MegaMek server rejects a unit (e.g., flagged as an illegal design). Such units should not be treated as total
     * losses — they are returned to the campaign unharmed, and their crews are tracked as alive.
     *
     * @see <a href="https://github.com/MegaMek/mekhq/issues/6606">GitHub issue #6606</a>
     */
    private void recoverUnfoundDeployedUnits() {
        for (Unit u : units) {
            UUID uid = u.getId();
            UnitStatus status = unitsStatus.get(uid);
            if (status != null && status.isTotalLoss() && !entities.containsKey(uid)) {
                status.assignFoundEntity(u.getEntity(), false);
                logger.warn("Unit {} ({}) was deployed but never appeared in results. "
                                  + "It may have been rejected by the server. Returning it to the campaign.",
                      u.getName(), uid);

                Crew crew = u.getEntity().getCrew();
                if (crew != null && !"-1".equals(crew.getExternalIdAsString())) {
                    pilots.put(UUID.fromString(crew.getExternalIdAsString()), crew);
                }
            }
        }
    }

    /**
     * Returns the camouflage MekHQ assigned to an entity before the scenario started.
     *
     * <p>The entity is matched to its unit in the scenario's bot forces. That unit's own camouflage is used if it has
     * one; otherwise the bot force's camouflage is used. Changes made in the MegaMek lobby are deliberately ignored. If
     * the entity isn't part of a bot force, its in-game camouflage is used.</p>
     *
     * @param entity the entity to check
     *
     * @return the camouflage assigned before the scenario started
     *
     * @author Illiani
     * @since 0.51.01
     */
    Camouflage getPreScenarioCamouflage(Entity entity) {
        String externalId = entity.getExternalIdAsString();
        if (!"-1".equals(externalId)) {
            for (BotForce botForce : scenario.getBotForces()) {
                for (Entity botEntity : botForce.getFullEntityList(campaign)) {
                    if ((botEntity != null) && externalId.equals(botEntity.getExternalIdAsString())) {
                        Camouflage unitCamouflage = botEntity.getCamouflage();
                        Camouflage forceCamouflage = botForce.getCamouflage();
                        if (unitCamouflage.hasDefaultCategory() && (forceCamouflage != null)) {
                            return forceCamouflage;
                        }
                        return unitCamouflage;
                    }
                }
            }
        }

        return entity.getCamouflage();
    }

    private TestUnit generateNewTestUnit(Entity e) {
        TestUnit nu = new TestUnit(e, campaign, true);
        nu.getEntity().setCamouflage(getPreScenarioCamouflage(e).clone());
        /* AtB uses id to track status of allied units */
        if (e.getExternalIdAsString().equals("-1")) {
            UUID id = UUID.randomUUID();
            nu.getEntity().setExternalIdAsString(id.toString());
            nu.setId(id);
        } else {
            nu.setId(UUID.fromString(e.getExternalIdAsString()));
        }

        for (Part part : nu.getParts()) {
            part.setBrandNew(false);
        }
        return nu;
    }

    /**
     * Checks whether an entity has already been processed while resolving this scenario, recording it if not.
     *
     * <p>MegaMek can occasionally report the same entity more than once at the end of a game (seen after resuming a
     * saved game). Processing it twice would list its salvage twice, with both copies sharing a unit ID, and would
     * duplicate kill credits.</p>
     *
     * @param entity             the entity about to be processed
     * @param processedEntityIds the game IDs of entities already processed
     *
     * @return {@code true} if the entity is a duplicate and should be skipped
     *
     * @author Illiani
     * @since 0.51.01
     */
    static boolean isDuplicateEntity(Entity entity, Set<Integer> processedEntityIds) {
        int entityId = entity.getId();
        if (entityId == Entity.NONE) {
            return false; // Without a game ID we can't tell duplicates apart, so process it
        }

        if (processedEntityIds.add(entityId)) {
            return false;
        }

        logger.warn("Entity {} (id {}) was reported more than once at the end of the scenario; ignoring the duplicate",
              entity.getDisplayName(), entityId);
        return true;
    }

    /**
     * Checks whether an entity is also reported in an end-of-game list with a more final status, in which case that
     * later list's report is used instead of this one.
     *
     * <p>Lists are ranked devastated, then graveyard/salvage, then retreated, then live. Must be checked before
     * {@link #isDuplicateEntity(Entity, Set)} so a superseded report doesn't claim the entity's ID.</p>
     *
     * @param entity             the entity about to be processed
     * @param laterListEntityIds the game IDs of entities reported in a list with a more final status
     *
     * @return {@code true} if the entity should be skipped here
     *
     * @author Illiani
     * @since 0.51.01
     */
    static boolean isSupersededEntity(Entity entity, Set<Integer> laterListEntityIds) {
        int entityId = entity.getId();
        if ((entityId == Entity.NONE) || !laterListEntityIds.contains(entityId)) {
            return false;
        }

        logger.warn("Entity {} (id {}) was reported in more than one end-of-game list; using its most final status",
              entity.getDisplayName(), entityId);
        return true;
    }

    /**
     * Collects the game IDs of every entity in the given end-of-game lists.
     *
     * @param entityLists the lists to collect from
     *
     * @return the game IDs, excluding {@link Entity#NONE}
     *
     * @author Illiani
     * @since 0.51.01
     */
    @SafeVarargs
    static Set<Integer> collectEntityIds(Collection<Entity>... entityLists) {
        Set<Integer> entityIds = new HashSet<>();
        for (Collection<Entity> entityList : entityLists) {
            for (Entity entity : entityList) {
                if (entity.getId() != Entity.NONE) {
                    entityIds.add(entity.getId());
                }
            }
        }
        return entityIds;
    }

    public void processGame() {
        int playerId = client.getLocalPlayer().getId();
        int team = client.getLocalPlayer().getTeam();

        sanitizeAllEntityExternalIds();

        // MegaMek can occasionally report the same entity more than once (seen after resuming a saved game), which
        // would otherwise duplicate salvage and kill credits. When an entity appears in more than one list, the most
        // final status wins: devastated, then graveyard, then retreated, then live.
        Set<Integer> processedEntityIds = new HashSet<>();
        Set<Integer> supersededLiveEntityIds = collectEntityIds(Collections.list(victoryEvent.getDevastatedEntities()),
              Collections.list(victoryEvent.getRetreatedEntities()),
              Collections.list(victoryEvent.getGraveyardEntities()));
        Set<Integer> supersededRetreatedEntityIds =
              collectEntityIds(Collections.list(victoryEvent.getGraveyardEntities()));

        for (Enumeration<Entity> entityIterator = victoryEvent.getEntities(); entityIterator.hasMoreElements(); ) {
            Entity entity = entityIterator.nextElement();
            if (!entity.getSubEntities().isEmpty()) {
                // Sub-entities have their own entry in the VictoryEvent data
                continue;
            }

            if (isSupersededEntity(entity, supersededLiveEntityIds) ||
                      isDuplicateEntity(entity, processedEntityIds)) {
                continue;
            }

            entities.put(UUID.fromString(entity.getExternalIdAsString()), entity);
            // Convenience data
            idMap.put(entity.getId(), UUID.fromString(entity.getExternalIdAsString()));

            checkForLostLimbs(entity, control);
            if ((entity.getOwnerId() == playerId) ||
                      (entity.getOwner().getTeam() == team) ||
                      scenario.isTraitor(entity, campaign)) {
                if (!"-1".equals(entity.getExternalIdAsString())) {
                    UnitStatus status = unitsStatus.get(UUID.fromString(entity.getExternalIdAsString()));
                    if (null == status && scenario instanceof AtBScenario) {
                        status = processAlliedUnit(entity);
                    }

                    if (null != status) {
                        boolean lost = (!entity.canEscape() && !control) ||
                                             entity.getRemovalCondition() == IEntityRemovalConditions.REMOVE_DEVASTATED;
                        status.assignFoundEntity(entity, lost);
                    }
                }
                if (null != entity.getCrew()) {
                    if (!"-1".equals(entity.getCrew().getExternalIdAsString())) {
                        if (!entity.getCrew().isEjected() || (entity instanceof EjectedCrew)) {
                            pilots.put(UUID.fromString(entity.getCrew().getExternalIdAsString()), entity.getCrew());
                        }
                        if (entity instanceof EjectedCrew) {
                            ejections.put(UUID.fromString(entity.getCrew().getExternalIdAsString()),
                                  (EjectedCrew) entity);
                        }
                    }
                }
            } else if (entity.getOwner().isEnemyOf(client.getLocalPlayer())) {
                if (control) {
                    if (entity instanceof EjectedCrew) {
                        enemyEjections.put(UUID.fromString(entity.getCrew().getExternalIdAsString()),
                              (EjectedCrew) entity);
                        continue;
                    }

                    if ((entity instanceof BattleArmor) && entity.isDestroyed()) {
                        // BA can only be salvaged with a 10+ roll
                        if (Utilities.dice(2, 6) < 10) {
                            continue;
                        }
                    }

                    // Under SIMULATED_DAMAGE the enemy took no lasting damage either, so nothing is left behind to
                    // salvage.
                    if (!voidsCombatDamage()) {
                        if (entity.isDropShip() && scenario.getBoardType() == T_SPACE &&
                                  campaign.getCampaignOptions().get(CampaignOption.USE_DROP_SHIP_BONUS_IN_SPACE)) {
                            addDropShipBonus(entity);
                        } else {
                            TestUnit newUnit = generateNewTestUnit(entity);
                            UnitStatus unitStatus = new UnitStatus(newUnit);
                            unitStatus.setTotalLoss(false);
                            salvageStatus.put(newUnit.getId(), unitStatus);
                            potentialSalvage.add(newUnit);
                        }
                    }
                }
            }
            // Kill credit automatically assigned only if they can't escape
            if (!entity.canEscape()) {
                appendKillCredit(entity);
            }
        }

        // If any units ended the game with others loaded in its bays, map those out
        for (Enumeration<Entity> entityIterator = victoryEvent.getEntities(); entityIterator.hasMoreElements(); ) {
            Entity entity = entityIterator.nextElement();
            if (!entity.getBayLoadedUnitIds().isEmpty()) {
                List<Entity> cargo = new ArrayList<>();
                for (int entityId : entity.getBayLoadedUnitIds()) {
                    UUID extId = idMap.get(entityId);
                    if (extId != null) {
                        cargo.add(entities.get(extId));
                    }
                }
                bayLoadedEntities.put(UUID.fromString(entity.getExternalIdAsString()), cargo);
            }
        }

        // Utterly destroyed entities
        for (Enumeration<Entity> entityIterator = victoryEvent.getDevastatedEntities();
              entityIterator.hasMoreElements(); ) {
            Entity entity = entityIterator.nextElement();
            if (!entity.getSubEntities().isEmpty()) {
                // Sub-entities have their own entry in the VictoryEvent data
                continue;
            }

            if (isDuplicateEntity(entity, processedEntityIds)) {
                continue;
            }

            recordDevastatedEntity(entity);
            if (entity instanceof CombatVehicleEscapePod pod && !pod.isCrewInside()) {
                continue; // The crew on foot has its own result, with the same crew ID.
            }
            boolean friendly = (entity.getOwnerId() == playerId) || (entity.getOwner().getTeam() == team) ||
                                     scenario.isTraitor(entity, campaign);
            if (entity.isRemovedByWind()) {
                registerWindRemoval(entity, friendly);
                continue;
            }
            if (friendly) {
                if (!"-1".equals(entity.getExternalIdAsString())) {
                    UnitStatus status = unitsStatus.get(UUID.fromString(entity.getExternalIdAsString()));

                    if (null == status && scenario instanceof AtBScenario) {
                        status = processAlliedUnit(entity);
                    }

                    if (null != status) {
                        status.assignFoundEntity(entity, true);
                    }
                }
            } else if (entity.getOwner().isEnemyOf(client.getLocalPlayer())) {
                if (entity instanceof EjectedCrew) {
                    enemyEjections.put(UUID.fromString(entity.getCrew().getExternalIdAsString()),
                          (EjectedCrew) entity);
                } else {
                    // Completely destroyed units (such as from an ammo explosion) need to be
                    // kept track of, as their crew may still be capturable
                    TestUnit nu = generateNewTestUnit(entity);
                    UnitStatus us = new UnitStatus(nu);
                    salvageStatus.put(nu.getId(), us);
                    addDevastatedEnemyUnit(nu, control);
                }
            }

            appendKillCredit(entity);
        }

        // add retreated units
        for (Enumeration<Entity> entityIterator = victoryEvent.getRetreatedEntities();
              entityIterator.hasMoreElements(); ) {
            Entity entity = entityIterator.nextElement();
            if (!entity.getSubEntities().isEmpty()) {
                // Sub-entities have their own entry in the VictoryEvent data
                continue;
            }

            if (isSupersededEntity(entity, supersededRetreatedEntityIds) ||
                      isDuplicateEntity(entity, processedEntityIds)) {
                continue;
            }

            entities.put(UUID.fromString(entity.getExternalIdAsString()), entity);

            checkForLostLimbs(entity, control);
            if ((entity.getOwnerId() == playerId) ||
                      (entity.getOwner().getTeam() == team) ||
                      scenario.isTraitor(entity, campaign)) {
                if (!"-1".equals(entity.getExternalIdAsString())) {
                    UnitStatus status = unitsStatus.get(UUID.fromString(entity.getExternalIdAsString()));
                    if (null == status && scenario instanceof AtBScenario) {
                        status = processAlliedUnit(entity);
                    }

                    if (null != status) {
                        status.assignFoundEntity(entity, false);
                    }
                }
                if (null != entity.getCrew()) {
                    if (!"-1".equals(entity.getCrew().getExternalIdAsString())) {
                        pilots.put(UUID.fromString(entity.getCrew().getExternalIdAsString()), entity.getCrew());
                        if (entity instanceof EjectedCrew) {
                            ejections.put(UUID.fromString(entity.getCrew().getExternalIdAsString()),
                                  (EjectedCrew) entity);
                        }
                    }
                }
            }
        }

        Enumeration<Entity> wrecks = victoryEvent.getGraveyardEntities();
        while (wrecks.hasMoreElements()) {
            Entity wreck = wrecks.nextElement();
            if (!wreck.getSubEntities().isEmpty()) {
                // Sub-entities have their own entry in the VictoryEvent data
                continue;
            }

            if (isDuplicateEntity(wreck, processedEntityIds)) {
                continue;
            }

            entities.put(UUID.fromString(wreck.getExternalIdAsString()), wreck);
            idMap.put(wreck.getId(), UUID.fromString(wreck.getExternalIdAsString()));

            checkForLostLimbs(wreck, control);
            if ((wreck.getOwnerId() == playerId) ||
                      (wreck.getOwner().getTeam() == team) ||
                      scenario.isTraitor(wreck, campaign)) {
                if (!"-1".equals(wreck.getExternalIdAsString())) {
                    UnitStatus status = unitsStatus.get(UUID.fromString(wreck.getExternalIdAsString()));

                    if (null == status && scenario instanceof AtBScenario) {
                        status = processAlliedUnit(wreck);
                    }

                    if (null != status) {
                        status.assignFoundEntity(wreck, !control);
                        if (wreck instanceof EjectedCrew) {
                            ejections.put(UUID.fromString(wreck.getExternalIdAsString()), (EjectedCrew) wreck);
                        }
                    }
                }
                recordFriendlyWreckCrew(wreck);
            } else if (wreck.getOwner().isEnemyOf(client.getLocalPlayer())) {
                boolean useDropShipBonusInSpace = campaign.getCampaignOptions()
                                                        .get(CampaignOption.USE_DROP_SHIP_BONUS_IN_SPACE);
                if (wreck.isDropShip() && (scenario.getBoardType() != T_SPACE || useDropShipBonusInSpace)) {
                    addDropShipBonus(wreck);
                    appendKillCredit(wreck);
                    continue;
                }

                if (wreck instanceof EjectedCrew) {
                    enemyEjections.put(UUID.fromString(wreck.getCrew().getExternalIdAsString()), (EjectedCrew) wreck);
                    continue;
                }
                // Under SIMULATED_DAMAGE the enemy took no lasting damage either, so nothing is left behind to
                // salvage.
                if (control && !voidsCombatDamage()) {
                    TestUnit nu = generateNewTestUnit(wreck);
                    UnitStatus us = new UnitStatus(nu);
                    us.setTotalLoss(false);
                    salvageStatus.put(nu.getId(), us);
                    potentialSalvage.add(nu);
                }
            }

            appendKillCredit(wreck);
        }
        // If a unit in a bay was destroyed, add it. We still need to deal with the crew
        for (Enumeration<Entity> entityIterator = victoryEvent.getGraveyardEntities();
              entityIterator.hasMoreElements(); ) {
            Entity entity = entityIterator.nextElement();
            if (entity.getTransportId() != Entity.NONE) {
                UUID trnId = idMap.get(entity.getTransportId());
                List<Entity> cargo;
                if (bayLoadedEntities.containsKey(trnId)) {
                    cargo = bayLoadedEntities.get(trnId);
                } else {
                    cargo = new ArrayList<>();
                }
                cargo.add(entity);
                bayLoadedEntities.put(trnId, cargo);
            }
        }

        recoverUnfoundDeployedUnits();

        checkStatusOfPersonnel();
    }

    /** A unit prohibited by shifting winds (TO:AR p. 55), not a confirmed combat kill. */
    public static final class WindRemoval {
        private final Entity entity;
        private final boolean friendly;

        private WindRemoval(Entity entity, boolean friendly) {
            this.entity = entity;
            this.friendly = friendly;
        }

        public Entity getEntity() {
            return entity;
        }

        public boolean isFriendly() {
            return friendly;
        }
    }

    /** A ship and its escape craft can have separate rulings but share one set of personnel. */
    private static final class WindCrew {
        private final Unit unit;
        private final List<WindRemoval> rulings;
        private final Map<List<Boolean>, WindCrewResult> results = new HashMap<>();

        private WindCrew(Unit unit, List<WindRemoval> rulings) {
            this.unit = unit;
            this.rulings = rulings;
        }

        private List<Boolean> currentOutcome() {
            return rulings.stream().map(ruling -> ruling.entity.isDestroyed()).toList();
        }
    }

    private static final class WindCrewResult {
        private final Map<UUID, PersonStatus> personnel = new HashMap<>();
        private final Map<PersonnelRole, Integer> tempLosses = new EnumMap<>(PersonnelRole.class);
    }

    public Collection<WindRemoval> getWindRemovals() {
        return Collections.unmodifiableCollection(windRemovals.values());
    }

    /** Surviving units clear their battle flags but still belong to the GM's wind ruling. */
    public boolean isWindRemoval(UUID unitId) {
        return windRemovals.containsKey(unitId);
    }

    private void recordDevastatedEntity(Entity entity) {
        UUID id = UUID.fromString(entity.getExternalIdAsString());
        entities.put(id, entity);
        // Bay passengers are matched by transport ID even if their ship never appears in the live or salvage lists.
        if (entity.isLargeCraft() && entity.getId() != Entity.NONE && unitsStatus.containsKey(id)) {
            idMap.put(entity.getId(), id);
        }
    }

    private void registerWindRemoval(Entity entity, boolean friendly) {
        UUID id = UUID.fromString(entity.getExternalIdAsString());
        if (windRemovals.putIfAbsent(id, new WindRemoval(entity, friendly)) != null) {
            return;
        }
        // The MUL section establishes the default even when the individual entity has no destruction flags.
        entity.setDestroyed(true);
        entity.setSalvage(false);
        checkForLostLimbs(entity, friendly == control);
        if (entity instanceof EjectedCrew crew) {
            String crewId = crew.getCrew().getExternalIdAsString();
            if (!"-1".equals(crewId)) {
                (friendly ? ejections : enemyEjections).put(UUID.fromString(crewId), crew);
            }
        } else if (friendly) {
            UnitStatus status = unitsStatus.get(id);
            if (status == null && scenario instanceof AtBScenario) {
                status = processAlliedUnit(entity);
            }
            if (status != null) {
                status.assignFoundEntity(entity, true);
            }
        }
    }

    /** Changes only this wind ruling. Revisiting an outcome must not reroll casualties or debit the crew pool. */
    public void setWindSurvival(WindRemoval removal, boolean survived) {
        Entity entity = removal.entity;
        UUID id = UUID.fromString(entity.getExternalIdAsString());
        if (windRemovals.get(id) != removal) {
            throw new IllegalArgumentException("Not a wind removal in this scenario");
        }
        boolean destroyed = !survived;
        if (entity.isDestroyed() == destroyed) {
            return;
        }
        entity.setDestroyed(destroyed);
        entity.setDoomed(false);
        if (survived) {
            entity.clearBattleOutcome();
        } else {
            entity.setSalvage(false);
            entity.setRemovedByWind(true);
        }
        UnitStatus status = unitsStatus.get(id);
        if (status != null) {
            status.setTotalLoss(destroyed);
        }
        for (WindCrew crew : windCrews.values()) {
            if (crew.rulings.contains(removal)) {
                resolveWindCrew(crew);
            }
        }
    }

    private void resolveWindCrew(WindCrew crew) {
        WindCrewResult result = crew.results.computeIfAbsent(crew.currentOutcome(), outcome -> {
            WindCrewResult projection = new WindCrewResult();
            checkFriendlyPersonnel(List.of(crew.unit), projection);
            return projection;
        });
        peopleStatus.putAll(result.personnel);
    }

    /** The devastated MUL section mixes both sides, and escapees can precede their original ride. */
    private Set<String> getFriendlyUnitIds() {
        Set<String> ids = new HashSet<>();
        for (UUID id : unitsStatus.keySet()) {
            ids.add(id.toString());
        }
        if (scenario instanceof AtBScenario battle) {
            for (Entity ally : battle.getAlliesPlayer()) {
                ids.add(ally.getExternalIdAsString());
            }
        }
        for (BotForce force : scenario.getBotForces()) {
            if (force.getTeam() == 1) {
                for (Entity ally : force.getFullEntityList(campaign)) {
                    if (ally != null) {
                        ids.add(ally.getExternalIdAsString());
                    }
                }
            }
        }
        ids.remove("-1");
        return ids;
    }

    private boolean isFriendlyEscapee(Entity entity, Set<String> friendlyIds) {
        if (entity instanceof EscapePods pods) {
            // Spacecraft pods store the launching ship's ID with the evacuee counts in the MUL.
            return !Collections.disjoint(friendlyIds, pods.getNOtherCrew().keySet()) ||
                         !Collections.disjoint(friendlyIds, pods.getPassengers().keySet());
        }
        if (!(entity instanceof EjectedCrew escapees)) {
            return false;
        }
        if (friendlyIds.contains(escapees.getOriginalRideExternalIdAsString())) {
            return true;
        }
        String crewId = escapees.getCrew().getExternalIdAsString();
        for (Unit unit : units) {
            Crew crew = unit.getEntity().getCrew();
            if (crew != null && !"-1".equals(crewId) && crewId.equals(crew.getExternalIdAsString())) {
                return true;
            }
        }
        return false;
    }

    private void recordFriendlyWreckCrew(Entity wreck) {
        Crew crew = wreck.getCrew();
        if ((crew == null) || "-1".equals(crew.getExternalIdAsString())) {
            return;
        }

        UUID crewId = UUID.fromString(crew.getExternalIdAsString());
        if (wreck instanceof EjectedCrew ejectedCrew) {
            ejections.put(crewId, ejectedCrew);
        } else if (crew.isEjected()) {
            // The ejection has its own result, which takes precedence over the abandoned unit.
            return;
        }
        if (control) {
            pilots.put(crewId, crew);
        } else {
            mia.put(crewId, crew);
        }
    }

    /**
     * Pays the DropShip Bonus Percent of the given DropShip's sell value into the scenario's DropShip bonus, in place
     * of offering the DropShip as salvage. Does nothing if the bonus percent is 0.
     *
     * @param dropShip the enemy DropShip being converted into a bounty
     */
    private void addDropShipBonus(Entity dropShip) {
        double dropShipBonusPercentage = (double) campaign.getCampaignOptions()
                                                        .get(CampaignOption.DROP_SHIP_BONUS_PERCENTAGE) / 100;

        if (dropShipBonusPercentage > 0) {
            dropShipBonus = dropShipBonus.plus(generateNewTestUnit(dropShip).getSellValue()
                                                     .multipliedBy(dropShipBonusPercentage));
        }
    }

    /**
     * Ensures that every entity in all relevant victory event collections has a proper unique external ID assigned. If
     * a UUID is missing ("-1"), a new one is generated and set.
     *
     * @author Illiani
     * @since 0.50.07
     */
    private void sanitizeAllEntityExternalIds() {
        sanitizeEntityEnumeration(victoryEvent.getEntities());
        sanitizeEntityEnumeration(victoryEvent.getGraveyardEntities());
        sanitizeEntityEnumeration(victoryEvent.getWreckedEntities());
        sanitizeEntityEnumeration(victoryEvent.getRetreatedEntities());
        sanitizeEntityEnumeration(victoryEvent.getDevastatedEntities());
    }

    /**
     * Ensures each entity in the given enumeration has a UUID assigned. If not set, a new UUID is created and
     * assigned.
     *
     * @param entities Enumeration of entities to sanitize
     *
     * @author Illiani
     * @since 0.50.07
     */
    private void sanitizeEntityEnumeration(Enumeration<Entity> entities) {
        String UNSET_UUID = "-1";

        while (entities.hasMoreElements()) {
            Entity entity = entities.nextElement();
            if (UNSET_UUID.equals(entity.getExternalIdAsString())) {
                String uuid = UUID.randomUUID().toString();
                entity.setExternalIdAsString(uuid);
            }
        }
    }

    /**
     * Worker function that, where appropriate, appends kill credit to the local killCredits tracker
     */
    private void appendKillCredit(Entity e) {
        // no need to add kill credits for player or allied units
        if (!e.getOwner().isEnemyOf(client.getLocalPlayer())) {
            return;
        }

        Entity killer = victoryEvent.getEntity(e.getKillerId());

        if ((null != killer) && !"-1".equals(killer.getExternalIdAsString())) {
            killCredits.put(e.getDisplayName(), killer.getExternalIdAsString());
        } else {
            killCredits.put(e.getDisplayName(), "None");
        }
    }

    private UnitStatus processAlliedUnit(Entity e) {
        TestUnit nu = generateNewTestUnit(e);
        UnitStatus us = new UnitStatus(nu);
        unitsStatus.put(nu.getId(), us);
        alliedUnits.add(nu);

        return us;
    }

    /**
     * This checks whether an entity has any blown off limbs. If the battlefield was not controlled it marks the limb as
     * destroyed. if the battlefield was controlled it clears the missing status from any equipment.
     * <p>
     * This method should be run the first time an entity is loaded into the tracker, either from the game or from a MUL
     * file.
     */
    private void checkForLostLimbs(Entity en, boolean controlsField) {
        for (int loc = 0; loc < en.locations(); loc++) {
            if (en.isLocationBlownOff(loc) && !controlsField) {
                // Sorry dude, we can't find your arm
                en.setLocationBlownOff(loc, false);
                en.setArmor(IArmorState.ARMOR_DESTROYED, loc);
                en.setInternal(IArmorState.ARMOR_DESTROYED, loc);
            }
            // Check for mounted and critical slot missingness as well
            for (int i = 0; i < en.getNumberOfCriticalSlots(loc); i++) {
                final CriticalSlot cs = en.getCritical(loc, i);
                if (null == cs || !cs.isEverHittable()) {
                    continue;
                }
                if (cs.isMissing()) {
                    if (controlsField) {
                        cs.setMissing(false);
                    }
                    // Both items in a superheavy's shared slot are found, or lost, with it
                    SlotMounts.forEach(cs, mount -> mount.setMissing(!controlsField));
                }
            }
        }
    }

    private List<Person> shuffleCrew(List<Person> source) {
        List<Person> sortedList = new ArrayList<>();

        while (!source.isEmpty()) {
            int position = Compute.randomInt(source.size());
            sortedList.add(source.get(position));
            source.remove(position);
        }

        return sortedList;
    }

    public void assignKills() {
        for (Unit unit : units) {
            for (String killed : killCredits.keySet()) {
                if (killCredits.get(killed).equalsIgnoreCase("None")) {
                    continue;
                }

                if (unit.getId().toString().equals(killCredits.get(killed))) {
                    int formationId = unit.getFormationId();
                    if (formationId == Formation.FORMATION_NONE) {
                        logger.error("Unit {} has no actual formation when trying to assign kills",
                              unit.getId().toString());
                        continue;
                    }

                    // one unit history entry per kill, regardless of how many named crew the unit has - a unit run
                    // entirely by temporary crew still scored the kill
                    Person commander = unit.getCommander();
                    UnitLogger.scoredKill(unit,
                          campaign.getLocalDate(),
                          killed,
                          (commander == null) ? null : commander.getFullName());

                    for (Person person : unit.getActiveCrew()) {
                        PersonStatus status = peopleStatus.get(person.getId());

                        if (null == status) {
                            // this shouldn't happen so report
                            logger.error("A null person status was found for person id {} when trying to assign kills",
                                  person.getId().toString());
                            continue;
                        }

                        status.addKill(new Kill(person.getId(),
                              killed,
                              unit.getEntity().getShortNameRaw(),
                              campaign.getLocalDate(),
                              getMissionId(),
                              getScenarioId(),
                              formationId,
                              unit.getEntity().getEntityType()));
                    }
                }
            }
        }
    }

    public void checkStatusOfPersonnel() {
        List<Unit> regularUnits = new ArrayList<>();
        for (Unit unit : units) {
            List<WindRemoval> rulings = getCrewRulings(unit);
            if (rulings.isEmpty()) {
                regularUnits.add(unit);
            } else {
                WindCrew crew = windCrews.computeIfAbsent(unit.getId(), id -> new WindCrew(unit, rulings));
                resolveWindCrew(crew);
            }
        }
        checkFriendlyPersonnel(regularUnits, null);

        // Under SIMULATED_DAMAGE nobody can be taken prisoner.
        if (!campaign.getCampaignOptions().get(CampaignOption.PRISONER_CAPTURE_STYLE).isNone() &&
                  !voidsCombatDamage()) {
            processPrisonerCapture(potentialSalvage);
            // Devastated units listed as (unsalvageable) salvage were already handled above.
            processPrisonerCapture(devastatedEnemyUnits.stream()
                                         .filter(unit -> !unsalvageableUnitIds.contains(unit.getId()))
                                         .toList());
            for (WindRemoval removal : windRemovals.values()) {
                Entity entity = removal.entity;
                if (!removal.friendly && !(entity instanceof EjectedCrew) && entity.getCrew() != null &&
                          entity.getCrew().isEjected() && !"-1".equals(entity.getCrew().getExternalIdAsString())) {
                    EjectedCrew escaped = enemyEjections.get(UUID.fromString(entity.getCrew().getExternalIdAsString()));
                    if (escaped != null && !escaped.isRemovedByWind()) {
                        TestUnit ride = generateNewTestUnit(entity);
                        salvageStatus.put(ride.getId(), new UnitStatus(ride));
                        processPrisonerCapture(List.of(ride));
                    }
                }
            }
        }
    }

    private List<WindRemoval> getCrewRulings(Unit unit) {
        if (windRemovals.isEmpty()) {
            return List.of();
        }
        UnitStatus status = unitsStatus.get(unit.getId());
        Entity entity = status == null ? null : status.getEntity();
        List<WindRemoval> rulings = new ArrayList<>();
        WindRemoval removal = windRemovals.get(unit.getId());
        if (entity instanceof SmallCraft || entity instanceof Jumpship) {
            Aero ship = (Aero) entity;
            if (ship.getCrew().isEjected() || ship.isEjecting()) {
                for (String id : ship.getEscapeCraft()) {
                    WindRemoval craft = windRemovals.get(UUID.fromString(id));
                    if (craft != null) {
                        rulings.add(craft);
                    }
                }
            }
        } else if (entity != null && entity.getCrew() != null && entity.getCrew().isEjected()) {
            // An abandoned vehicle and its crew (possibly still inside a pod) have independent outcomes.
            String crewId = entity.getCrew().getExternalIdAsString();
            EjectedCrew escapees = "-1".equals(crewId) ? null : ejections.get(UUID.fromString(crewId));
            removal = escapees == null ? null : windRemovals.get(UUID.fromString(escapees.getExternalIdAsString()));
        }
        if (removal != null) {
            rulings.add(removal);
        }
        return rulings;
    }

    private void checkFriendlyPersonnel(List<Unit> participants, @Nullable WindCrewResult projection) {
        Map<UUID, PersonStatus> results = projection == null ? peopleStatus : projection.personnel;
        // let's cycle through units and get their crew
        for (Unit u : participants) {
            // shuffling the crew ensures that casualties are randomly assigned in
            // multi-crew units
            List<Person> crew = shuffleCrew(u.getActiveCrew());
            Entity en = null;
            UnitStatus unitStatus = unitsStatus.get(u.getId());
            if (null != unitStatus) {
                en = unitStatus.getEntity();
            }
            if (null == en) {
                continue;
            }
            // Handle spacecraft a bit differently
            if ((en instanceof SmallCraft) || (en instanceof Jumpship)) {
                processLargeCraft(u, en, crew, results);
                finishCrewLosses(u, projection);
            } else {
                if (en.getTransportId() != Entity.NONE) {
                    // Check to see if the unit is in a large craft bay, if so, its crew will be
                    // processed with the ship,
                    // so ignore it here.
                    UUID trnId = idMap.get(en.getTransportId());
                    if (trnId != null) {
                        Entity transport = unitsStatus.get(trnId).getEntity();
                        if ((transport != null) && transport.isLargeCraft()) {
                            continue;
                        }
                    }
                }
                // No crew? All's good, no personnel, next.
                if (u.isNotCrewedEntityType()) {
                    continue;
                }

                // check for an ejected entity and if we find one then assign it instead to
                // switch vees
                // over to infantry checks for casualties
                String crewId = en.getCrew().getExternalIdAsString();
                Infantry ejected = "-1".equals(crewId) ? null : ejections.get(UUID.fromString(crewId));
                boolean separateCrew = ejected != null && (projection != null || isWindRemoval(u.getId()));
                boolean totalLossForCrew = separateCrew ? ejected.isDestroyed() : unitStatus.isTotalLoss();
                // TW p. 128: this is not a Crew Killed critical. Aboard crew die with the vehicle.
                boolean windFatality = projection != null && totalLossForCrew && (en instanceof Tank || separateCrew);
                // determine total casualties for infantry and large craft
                int casualties = 0;
                int casualtiesAssigned = 0;
                Infantry infantry = null;
                if (en instanceof Infantry) {
                    infantry = (Infantry) en;
                } else if (ejected != null) {
                    infantry = ejected;
                }
                if (infantry != null) {
                    infantry.applyDamage();
                    // If reading from a MUL, the shooting strength is set to Integer.MAX_VALUE if
                    // there is no damage.
                    // Include blob crew in total crew count for casualty calculation
                    int totalCrewSize = u.getTotalCrewSize();
                    int strength = Math.min(infantry.getShootingStrength(), totalCrewSize);
                    casualties = totalCrewSize - strength;
                    if (totalLossForCrew) {
                        casualties = totalCrewSize;
                    }
                    // If a tank has already taken hits to the commander or driver, do not assign
                    // them again.
                    if (en instanceof Tank && !separateCrew) {
                        if (((Tank) en).isDriverHit()) {
                            casualtiesAssigned++;
                        }
                        if (((Tank) en).isCommanderHit()) {
                            casualtiesAssigned++;
                        }
                    }
                }
                // try to find the crew in our pilot and mia vectors
                Crew pilot = u.getCommander() == null ? null : pilots.get(u.getCommander().getId());
                boolean missingCrew = false;
                // For multi-crew cockpits, the crew id is the first slot, which is not
                // necessarily the commander
                if (null == pilot) {
                    for (Person p : u.getCrew()) {
                        if (pilots.containsKey(p.getId())) {
                            pilot = pilots.get(p.getId());
                            break;
                        }
                    }
                }
                if (projection != null) {
                    pilot = separateCrew ? ejected.getCrew() : en.getCrew();
                    missingCrew = totalLossForCrew && !control;
                } else if (pilot == null) {
                    pilot = "-1".equals(crewId) ? null : mia.get(UUID.fromString(crewId));
                    missingCrew = true;
                }
                boolean allCrewDead = windFatality || (projection != null && pilot.isDead());
                boolean isBattleArmor = en instanceof BattleArmor;
                Set<UUID> lostTrooperIds = findLostBattleArmorTroopers(u, en, crew, totalLossForCrew);
                for (Person p : crew) {
                    PersonStatus status = new PersonStatus(p.getFullName(),
                          u.getEntity().getDisplayName(),
                          p.getHits(),
                          p.getId());
                    status.setMissing(missingCrew);
                    // if the pilot was not found in either the pilot or mia vector
                    // then the unit was devastated and no one ejected, so they should be dead,
                    // really dead
                    if (null == pilot || allCrewDead) {
                        status.setHits(6);
                        status.setDead(true);
                    }
                    // multi-crewed cockpit; set each crew member separately
                    else if (pilot.getSlotCount() > 1) {
                        for (int slot = 0; slot < pilot.getSlotCount(); slot++) {
                            if (p.getId().toString().equals(pilot.getExternalIdAsString(slot))) {
                                status.setHits(pilot.getHits(slot));
                                break;
                            }
                        }
                        // else if: can't do the following by u.usesSoloPilot because entity may be
                        // different if ejected
                    } else if (en instanceof Mek || en instanceof ProtoMek || en.isFighter()) {
                        status.setHits(pilot.getHits());
                    } else {
                        // we have a multi-crewed Vehicle/Aero/Infantry
                        boolean wounded = false;
                        // tanks need to be handled specially because of the special crits and because
                        // tank destruction should "kill" the crew
                        if (en instanceof Tank tank && !separateCrew) {
                            boolean destroyed = false;
                            for (int loc = 0; loc < en.locations(); loc++) {
                                if (VehicleLocations.canLoseWithoutWrecking(tank, loc)) {
                                    continue;
                                }
                                if (en.getInternal(loc) <= 0) {
                                    destroyed = true;
                                    break;
                                }
                            }
                            if (destroyed || null == en.getCrew() || en.getCrew().isDead()) {
                                if (Compute.d6(2) >= 7) {
                                    wounded = true;
                                } else {
                                    status.setHits(6);
                                    status.setDead(true);
                                }
                            } else if (((Tank) en).isDriverHit() && u.isDriver(p)) {
                                if (Compute.d6(2) >= 7) {
                                    wounded = true;
                                } else {
                                    status.setHits(6);
                                    status.setDead(true);
                                }
                            } else if (((Tank) en).isCommanderHit() && (u.isCommander(p) || u.isTechOfficer(p))) {
                                // If there is a command console, the commander hit flag is set on the second
                                // such critical,
                                // which means both commanders have been hit.
                                if (Compute.d6(2) >= 7) {
                                    wounded = true;
                                } else {
                                    status.setHits(6);
                                    status.setDead(true);
                                }
                            } else if (((Tank) en).isUsingConsoleCommander() && u.isCommander(p)) {
                                // This flag is set after the first commander hit critical.
                                if (Compute.d6(2) >= 7) {
                                    wounded = true;
                                } else {
                                    status.setHits(6);
                                    status.setDead(true);
                                }
                            }
                        }
                        if (isBattleArmor) {
                            // a battle armor casualty is the person whose suit was lost, not someone picked at random
                            if (lostTrooperIds.contains(p.getId())) {
                                casualtiesAssigned++;
                                if (rollPersonCasualty(status) == CasualtyAssignment.PERSON_WOUNDED) {
                                    wounded = true;
                                }
                            }
                        } else if (casualtiesAssigned < casualties) {
                            CasualtyAssignment assignment = assignTempCrewCasualty(u, status);
                            casualtiesAssigned++;
                            if (assignment == CasualtyAssignment.PERSON_WOUNDED) {
                                wounded = true;
                            }
                        }
                        if (wounded) {
                            int hits = campaign.getCampaignOptions().get(CampaignOption.MINIMUM_HITS_FOR_VEHICLES);
                            if (campaign.getCampaignOptions().isUseAdvancedMedical() ||
                                      campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_HITS_FOR_VEHICLES)) {
                                int range = 6 - hits;
                                hits = hits + Compute.randomInt(range);
                            }
                            // Store cumulative hits (this scenario's wound on top of any pre-existing injury
                            // severity) so resolveScenario correctly derives the new hits taken.
                            status.setHits(hits + p.getTotalInjurySeverity());
                        }
                    }
                    status.setXP(campaign.getCampaignOptions().get(CampaignOption.SCENARIO_XP));
                    status.setDeployed(!en.wasNeverDeployed());
                    results.put(p.getId(), status);
                }

                // Distribute remaining casualties among the blob crew
                while (casualtiesAssigned < casualties && killOneBlobCrew(u)) {
                    casualtiesAssigned++;
                }

                // Vehicle temp (blob) crew are not Person records, so the crit-based vehicle crew handling above never
                // touches them. When the vehicle is lost with its crew, its temp crew are at risk too: each rolls to
                // survive on the same odds as named vehicle crew (2d6 >= 7 survives, otherwise killed).
                int remainingTempCrew = getRemainingBlobCrew(u);
                if (allCrewDead && remainingTempCrew > 0) {
                    for (PersonnelRole role : PersonnelRole.values()) {
                        int count = u.getTempCrewByPersonnelRole(role);
                        if (count > 0) {
                            pendingBlobCrewLosses.put(role, count);
                        }
                    }
                } else if ((en instanceof Tank) && !separateCrew && (remainingTempCrew > 0)) {
                    boolean crewLost = (pilot == null) || totalLossForCrew || isVehicleCrewLost(en);
                    if (crewLost) {
                        for (int i = 0; i < remainingTempCrew; i++) {
                            if ((Compute.d6(2) < 7) && !killOneBlobCrew(u)) {
                                break;
                            }
                        }
                    }
                }

                finishCrewLosses(u, projection);
            }
        }
    }

    /**
     * Result type for temp crew casualty assignment.
     */
    private enum CasualtyAssignment {
        /** Casualty was assigned to blob crew (temp crew) */
        BLOB_CREW,
        /** Casualty was assigned to a Person who was wounded */
        PERSON_WOUNDED,
        /** Casualty was assigned to a Person who was killed */
        PERSON_DEAD
    }

    /**
     * Attempts to assign a casualty to temp crew members (blob crew) if any exist. Casualties are randomly distributed
     * across all temp crew types proportional to their numbers. If no blob crew exists or the random roll indicates a
     * Person should be hit, the casualty is assigned to the Person instead (setting dead or wounded status). This can
     * be expanded in the future to include support for wounding temp crew.
     *
     * @param unit   The unit with potential temp crew
     * @param status The personnel status object to update if casualty assigned to a Person
     *
     * @return The type of casualty assignment that occurred
     */
    private CasualtyAssignment assignTempCrewCasualty(Unit unit, PersonStatus status) {
        // Blob crew already killed but not yet applied to the unit are no longer available to take hits
        int totalBlobCrew = getRemainingBlobCrew(unit);
        int totalCrew = unit.getTotalCrewSize() - (unit.getTotalTempCrew() - totalBlobCrew);

        // Determine if blob crew is hit (proportional to blob crew / total crew)
        boolean hitBlobCrew = false;
        if (totalBlobCrew > 0 && totalCrew > 0) {
            hitBlobCrew = Compute.randomInt(totalCrew) < totalBlobCrew;
        }

        if (hitBlobCrew && killOneBlobCrew(unit)) {
            return CasualtyAssignment.BLOB_CREW;
        }

        return rollPersonCasualty(status);
    }

    /**
     * Rolls whether a person who became a casualty is wounded or killed.
     *
     * @param status the person's status, marked dead if they are killed
     *
     * @return {@link CasualtyAssignment#PERSON_WOUNDED} or {@link CasualtyAssignment#PERSON_DEAD}
     */
    private CasualtyAssignment rollPersonCasualty(PersonStatus status) {
        if (Compute.d6(2) >= 7) {
            return CasualtyAssignment.PERSON_WOUNDED;
        } else {
            status.setHits(6);
            status.setDead(true);
            return CasualtyAssignment.PERSON_DEAD;
        }
    }

    /**
     * Finds the people in a battle armor squad who lost their suit in the battle. They, and only they, are the squad's
     * named casualties; any further casualties fall on the squad's temporary troopers. When the whole squad is lost,
     * everyone in it is a casualty.
     *
     * @param unit         the squad
     * @param battleEntity the squad as it came back from the battle
     * @param crew         the people who fought in it
     * @param isTotalLoss  whether the whole squad was lost
     *
     * @return the ids of the people who lost their suit, empty if the unit is not battle armor
     */
    private Set<UUID> findLostBattleArmorTroopers(Unit unit, Entity battleEntity, List<Person> crew,
          boolean isTotalLoss) {
        if (!(battleEntity instanceof BattleArmor battleArmor)) {
            return Set.of();
        }
        Set<UUID> lostTrooperIds = new HashSet<>();
        if (isTotalLoss) {
            for (Person person : crew) {
                lostTrooperIds.add(person.getId());
            }
        } else {
            lostTrooperIds.addAll(unit.getTrooperSlots().findWearersOfLostSuits(battleArmor));
        }
        logger.debug("[TrooperSlots] {}: {} of {} people lost their suit (total loss: {})", unit.getName(),
              lostTrooperIds.size(), crew.size(), isTotalLoss);
        return lostTrooperIds;
    }

    /**
     * Kills a single blob (temp) crew member on the given unit, selected at random and weighted by how many temp crew
     * occupy each {@link PersonnelRole}. The loss is recorded for death benefits and queued in
     * {@link #pendingBlobCrewLosses}; it is removed from the unit and the campaign temp crew pool when
     * {@link #applyPendingBlobCrewLosses(Unit)} is called.
     *
     * @param unit the unit to remove a temp crew member from
     *
     * @return {@code true} if a temp crew member was killed; {@code false} if the unit had no temp crew remaining
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean killOneBlobCrew(Unit unit) {
        // EnumMap so iteration order (and therefore which role a given roll selects) is deterministic
        Map<PersonnelRole, Integer> tempCrewCounts = new EnumMap<>(PersonnelRole.class);
        int totalBlobCrew = 0;
        for (PersonnelRole role : PersonnelRole.values()) {
            int count = unit.getTempCrewByPersonnelRole(role) - pendingBlobCrewLosses.getOrDefault(role, 0);
            if (count > 0) {
                tempCrewCounts.put(role, count);
                totalBlobCrew += count;
            }
        }

        if (totalBlobCrew <= 0) {
            return false;
        }

        // Randomly select which PersonnelRole to decrement (proportional to their counts)
        int roll = Compute.randomInt(totalBlobCrew);
        int cumulative = 0;
        for (Map.Entry<PersonnelRole, Integer> entry : tempCrewCounts.entrySet()) {
            cumulative += entry.getValue();
            if (roll < cumulative) {
                PersonnelRole role = entry.getKey();
                pendingBlobCrewLosses.merge(role, 1, Integer::sum);
                return true;
            }
        }

        return false;
    }

    /**
     * Returns how many blob (temp) crew remain on the given unit once the losses queued in
     * {@link #pendingBlobCrewLosses} are taken into account.
     *
     * @param unit the unit to count temp crew for
     *
     * @return the number of temp crew still available to take casualties
     *
     * @author Illiani
     * @since 0.51.01
     */
    private int getRemainingBlobCrew(Unit unit) {
        int pendingLosses = 0;
        for (int count : pendingBlobCrewLosses.values()) {
            pendingLosses += count;
        }
        return unit.getTotalTempCrew() - pendingLosses;
    }

    void applyWindCrewLosses() {
        for (WindCrew crew : windCrews.values()) {
            pendingBlobCrewLosses.putAll(crew.results.get(crew.currentOutcome()).tempLosses);
            applyPendingBlobCrewLosses(crew.unit);
        }
    }

    private void finishCrewLosses(Unit unit, @Nullable WindCrewResult projection) {
        if (projection == null) {
            applyPendingBlobCrewLosses(unit);
        } else {
            projection.tempLosses.putAll(pendingBlobCrewLosses);
            pendingBlobCrewLosses.clear();
        }
    }

    /**
     * Applies all blob (temp) crew losses queued in {@link #pendingBlobCrewLosses} to the given unit, making a single
     * update per {@link PersonnelRole}, then clears the queue. Under {@code SIMULATED_DAMAGE} the losses are discarded
     * instead, as no one actually dies in a simulated battle.
     *
     * @param unit the unit the queued losses were rolled against
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void applyPendingBlobCrewLosses(Unit unit) {
        if (voidsCombatDamage()) {
            pendingBlobCrewLosses.clear();
            return;
        }

        for (Map.Entry<PersonnelRole, Integer> entry : pendingBlobCrewLosses.entrySet()) {
            PersonnelRole role = entry.getKey();
            int losses = entry.getValue();
            killedTempCrew.merge(role, losses, Integer::sum);
            unit.setTempCrew(role, unit.getTempCrewByPersonnelRole(role) - losses);
            // Remove the casualties from the campaign pool too. Otherwise the daily empty/fill cycle in
            // CampaignNewDayManager silently refills the losses for free and the total temp crew count never drops.
            campaign.decreaseTempCrewPool(role, losses);
        }
        pendingBlobCrewLosses.clear();
    }

    /**
     * Determines whether a vehicle has lost its crew, using the same criteria as the crit-based handling for named
     * vehicle crew: the crew is gone if the crew object is missing or dead, or if any non-turret, non-body location has
     * been breached (internal structure reduced to zero or below).
     *
     * @param entity the post-battle entity to inspect
     *
     * @return {@code true} if the vehicle's crew is considered lost; {@code false} otherwise
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean isVehicleCrewLost(Entity entity) {
        if (!(entity instanceof Tank tank)) {
            return false;
        }

        if ((entity.getCrew() == null) || entity.getCrew().isDead()) {
            return true;
        }

        for (int loc = 0; loc < entity.locations(); loc++) {
            if (VehicleLocations.canLoseWithoutWrecking(tank, loc)) {
                continue;
            }
            if (entity.getInternal(loc) <= 0) {
                return true;
            }
        }

        return false;
    }

    /**
     * Helper function that handles crew and passengers ejected from a large spacecraft, which may be scattered about on
     * numerous other entities
     *
     * @param ship       The large craft unit we're currently processing
     * @param en         The entity associated with the unit Ship
     * @param personnel  The list of persons assigned to the ship as crew and marines
     * @param results    The personnel results for the selected outcome
     */
    private void processLargeCraft(Unit ship, Entity en, List<Person> personnel, Map<UUID, PersonStatus> results) {
        // The entity must be an Aero for us to get here
        Aero aero = (Aero) en;
        // Find out if this large craft ejected or was in the process of ejecting,
        // and if so what entities are carrying the personnel
        int rescuedCrew = 0;
        int rescuedPassengers = 0;
        if (en.getCrew().isEjected() || aero.isEjecting()) {
            for (String id : aero.getEscapeCraft()) {
                Entity e = entities.get(UUID.fromString(id));
                // Invalid entity?
                if (e == null) {
                    logger.error("Null entity reference in:{}getEscapeCraft()", aero.getDisplayName());
                    continue;
                }
                // If the escape craft was destroyed in combat, skip it
                if (e.isDestroyed() || e.isDoomed()) {
                    continue;
                }
                // Now let's see how many passengers and crew we picked up
                if (e instanceof SmallCraft craft) {
                    if (craft.getPassengers().get(en.getExternalIdAsString()) != null) {
                        rescuedPassengers += craft.getPassengers().get(en.getExternalIdAsString());
                    }

                    if (craft.getNOtherCrew().get(en.getExternalIdAsString()) != null) {
                        rescuedCrew += craft.getNOtherCrew().get(en.getExternalIdAsString());
                    }
                } else if (e instanceof EjectedCrew crew) {
                    if (crew.getPassengers().get(en.getExternalIdAsString()) != null) {
                        rescuedPassengers += crew.getPassengers().get(en.getExternalIdAsString());
                    }

                    if (crew.getNOtherCrew().get(en.getExternalIdAsString()) != null) {
                        rescuedCrew += crew.getNOtherCrew().get(en.getExternalIdAsString());
                    }
                }
            }
        }
        // Check crewed aerospace for existing hits since they could be flying without full
        // crews
        int casualties;
        int casualtiesAssigned = 0;
        int existingHits = 0;
        int currentHits = 0;
        if (null != ship.getEntity().getCrew()) {
            existingHits = ship.getEntity().getCrew().getHits();
        }

        if (null != en.getCrew()) {
            currentHits = en.getCrew().getHits();
        }

        if (en.isDestroyed()) {
            currentHits = 6;
        }
        int newHits = Math.max(0, currentHits - existingHits);
        casualties = (int) ceil(Compute.getFullCrewSize(en) * (newHits / 6.0));
        // Now reduce the casualties if some "hits" were caused by ejection
        casualties = Math.max(0, casualties - rescuedCrew);

        // And assign the casualties and experience amongst the crew and marines
        for (Person p : personnel) {
            PersonStatus status = new PersonStatus(p.getFullName(),
                  ship.getEntity().getDisplayName(),
                  p.getHits(),
                  p.getId());
            boolean wounded = false;
            if (casualtiesAssigned < casualties) {
                casualtiesAssigned++;
                // Route through the shared assignment so casualties can fall on temp (blob) crew proportionally
                // rather than always landing on the named crew.
                if (assignTempCrewCasualty(ship, status) == CasualtyAssignment.PERSON_WOUNDED) {
                    wounded = true;
                }
            }

            if (wounded) {
                int hits = campaign.getCampaignOptions().get(CampaignOption.MINIMUM_HITS_FOR_VEHICLES);
                if (campaign.getCampaignOptions().isUseAdvancedMedical() ||
                          campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_HITS_FOR_VEHICLES)) {
                    int range = 6 - hits;
                    hits = hits + Compute.randomInt(range);
                }
                // Store cumulative hits (this scenario's wound on top of any pre-existing injury severity)
                // so resolveScenario correctly derives the new hits taken.
                status.setHits(hits + p.getTotalInjurySeverity());
            }
            status.setXP(campaign.getCampaignOptions().get(CampaignOption.SCENARIO_XP));
            status.setDeployed(!en.wasNeverDeployed());
            results.put(p.getId(), status);
        }

        // Casualties beyond the named crew fall on the temp (blob) crew, which are not Person records and so are never
        // visited by the loop above.
        while (casualtiesAssigned < casualties && killOneBlobCrew(ship)) {
            casualtiesAssigned++;
        }

        // Now, did the passengers take any hits?
        // We'll assume that if units in transport bays were hit, their crews and techs
        // might also have been
        Set<PersonStatus> allPassengersStatus = new HashSet<>(); // Use this to keep track of ejected passengers for the
        // next step
        List<Entity> cargo = bayLoadedEntities.get(UUID.fromString(en.getExternalIdAsString()));
        if (cargo != null) {
            for (Entity e : cargo) {
                // Match the still-loaded cargo entity with its unit so we can get the crew
                Unit u = campaign.getUnit(UUID.fromString(e.getExternalIdAsString()));
                if (u != null) {
                    List<Person> cargoCrew = u.getActiveCrew();
                    Person tech = u.getTech();
                    if (tech != null) {
                        cargoCrew.add(tech);
                    }
                    cargoCrew = shuffleCrew(cargoCrew);
                    for (Person p : cargoCrew) {
                        PersonStatus status = new PersonStatus(p.getFullName(),
                              u.getEntity().getDisplayName(),
                              p.getHits(),
                              p.getId());
                        boolean wounded = false;
                        // The lore says bay crews have pressurized sleeping alcoves in the corners of
                        // each bay
                        // Let's assume people are injured on an 8+ if the unit is destroyed, same as a
                        // critical hit chance
                        if (e.isDestroyed() && Compute.d6(2) >= 8) {
                            // As with crewmembers, on a 7+ they're only wounded
                            if (Compute.d6(2) >= 7) {
                                wounded = true;
                            } else {
                                status.setHits(6);
                                status.setDead(true);
                            }

                            if (wounded) {
                                int hits = campaign.getCampaignOptions().get(CampaignOption.MINIMUM_HITS_FOR_VEHICLES);
                                if (campaign.getCampaignOptions().isUseAdvancedMedical() ||
                                          campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_HITS_FOR_VEHICLES)) {
                                    int range = 6 - hits;
                                    hits = hits + Compute.randomInt(range);
                                }
                                // Store cumulative hits (this scenario's wound on top of any pre-existing
                                // injury severity) so resolveScenario correctly derives the new hits taken.
                                status.setHits(hits + p.getTotalInjurySeverity());
                            }
                        }
                        // Go ahead and add everyone to this master list, even if they're killed/wounded
                        // above.
                        // It's normal to have some casualties in the lifeboats...
                        allPassengersStatus.add(status);
                    }
                }
            }
        }
        // Now let's account for any passengers aboard escape craft
        // If the host ship ended the game mid-ejection but remains undestroyed, add its
        // remaining passengers
        if (aero.isEjecting() || aero.getCrew().isEjected()) {
            if (aero.isEjecting() && !aero.isDestroyed()) {
                rescuedPassengers = allPassengersStatus.size();
            }
            // Convert the set to a list so we can pick a random value by index...
            List<PersonStatus> allPassengersStatusList = new ArrayList<>(allPassengersStatus);

            // Passenger quarters can account for more evacuees than the campaign tracks by name.
            while (rescuedPassengers > 0 && !allPassengersStatusList.isEmpty()) {
                PersonStatus s = allPassengersStatusList.remove(Compute.randomInt(allPassengersStatusList.size()));
                UUID pid = s.getId();
                results.put(pid, s);
                rescuedPassengers--;
            }
            // Everyone who didn't make it to an escape craft dies
            for (PersonStatus s : allPassengersStatusList) {
                s.setHits(6);
                s.setDead(true);
                results.put(s.getId(), s);
            }
        } else {
            // No ejection is involved, just add everyone to our master peopleStatus table
            for (PersonStatus s : allPassengersStatus) {
                results.put(s.getId(), s);
            }
        }
    }

    /**
     * Records an enemy unit that was utterly destroyed (for example by an uncontained ammunition explosion). Its crew
     * may still be capturable, so it is always tracked. If the player has battlefield control, the unit is also listed
     * as potential salvage - flagged as unsalvageable - so the player can see why it is unavailable and may choose to
     * override that.
     *
     * @param unit    the destroyed enemy unit
     * @param listAsSalvage whether the unit should also be listed (as unsalvageable) in the salvage panel
     */
    private void addDevastatedEnemyUnit(TestUnit unit, boolean listAsSalvage) {
        devastatedEnemyUnits.add(unit);

        // Under SIMULATED_DAMAGE nothing is left behind to salvage, so there is nothing to show
        if (listAsSalvage && !voidsCombatDamage()) {
            unsalvageableUnitIds.add(unit.getId());
            potentialSalvage.add(unit);
        }
    }

    /**
     * Helper function that contains the logic for processing prisoner capture. Copy and pasted from
     * checkStatusOfPersonnel, so the internal logic is kind of opaque.
     *
     * @param unitsToProcess The list of TestUnit entities to process. Note that in order to be processed, a unit must
     *                       be in the salvageStatus hashtable.
     */
    private void processPrisonerCapture(List<TestUnit> unitsToProcess) {
        AbstractContract currentMission = campaign.getContract(scenario.getMissionId());
        String enemyCode;
        if (currentMission == null) {
            enemyCode = INDEPENDENT_FACTION_CODE;
        } else {
            enemyCode = currentMission.getEnemyFactionCode();
        }

        for (Unit unit : unitsToProcess) {
            if (null == unit) {
                continue; // Shouldn't happen... but well... ya know
            }
            Entity entity = null;
            UnitStatus unitStatus = salvageStatus.get(unit.getId());
            if (null != unitStatus) {
                entity = unitStatus.getEntity();
            }
            if (null == entity) {
                continue;
            }
            // check for an ejected entity and if we find one then assign it instead to
            // switch vees
            // over to infantry checks for casualties
            Entity ejected = null;
            if (!entity.getCrew().getExternalIdAsString().equals("-1")) {
                ejected = enemyEjections.get(UUID.fromString(entity.getCrew().getExternalIdAsString()));
            }

            if (null != ejected) {
                if (ejected.isRemovedByWind()) {
                    continue;
                }
                entity = ejected;
            }
            // check if this ejection was picked up by a player's unit
            boolean pickedUp = entity instanceof MekWarrior &&
                                     !((MekWarrior) entity).getPickedUpByExternalIdAsString().equals("-1") &&
                                     null !=
                                           unitsStatus.get(UUID.fromString(((MekWarrior) entity).getPickedUpByExternalIdAsString()));
            // if the crew ejected from this unit, then skip it because we should find them
            // elsewhere
            // if they are alive
            if (!(entity instanceof EjectedCrew) &&
                      null != entity.getCrew() &&
                      (entity.getCrew().isEjected() &&
                             !campaign.getGameOptions()
                                    .booleanOption(OptionsConstants.ADVANCED_GROUND_MOVEMENT_EJECTED_PILOTS_FLEE))) {
                continue;
            }
            // shuffling the crew ensures that casualties are randomly assigned in
            // multi-crew units
            List<Person> crew = Utilities.genRandomCrewWithCombinedSkill(campaign, unit, enemyCode)
                                      .values()
                                      .stream()
                                      .flatMap(Collection::stream)
                                      .collect(Collectors.toList());
            crew = shuffleCrew(crew);

            // For vees, we may need to know the commander or driver, which aren't assigned
            // for TestUnit.
            Person commander = null;
            Person driver = null;
            Person console = null;
            if (entity instanceof Tank) {
                // Prefer gunner to driver, as in Unit::getCommander
                for (Person p : crew) {
                    boolean isGunner = unit.isGunner(p);
                    if (isGunner) {
                        commander = p;
                    } else if (p.getPrimaryRole().isVehicleCrewGround() ||
                                     p.getPrimaryRole().isVehicleCrewNaval() ||
                                     p.getPrimaryRole().isVehicleCrewVTOL()) {
                        driver = p;
                    }
                }

                if (entity.hasWorkingMisc(MiscType.F_COMMAND_CONSOLE)) {
                    for (Person p : crew) {
                        if (!p.equals(commander) && !p.equals(driver)) {
                            console = p;
                            break;
                        }
                    }
                }
            }

            if ((commander == null) && !crew.isEmpty()) {
                commander = crew.getFirst();
            }

            int casualties = 0;
            int casualtiesAssigned = 0;
            if (entity instanceof Infantry) {
                entity.applyDamage();
                int strength = ((Infantry) entity).getShootingStrength();
                // The generated opposition crew is never assigned to the unit, so unit.getTotalCrewSize() would be
                // zero here and no casualties would ever be rolled. Count the generated crew directly, plus any blob
                // crew the unit carries.
                int totalCrewSize = crew.size() + unit.getTotalTempCrew();
                casualties = totalCrewSize - strength;
            }

            if ((entity instanceof Aero) && !unit.usesSoloPilot()) {
                // need to check for existing hits because you can fly aerospace with less than full
                // crew
                int existingHits = 0;
                int currentHits = 0;
                if (null != unit.getEntity().getCrew()) {
                    existingHits = unit.getEntity().getCrew().getHits();
                }

                if (null != entity.getCrew()) {
                    currentHits = entity.getCrew().getHits();
                }
                int newHits = Math.max(0, currentHits - existingHits);
                casualties = (int) ceil(Compute.getFullCrewSize(entity) * (newHits / 6.0));
            }

            for (Person person : crew) {
                OppositionPersonnelStatus status = new OppositionPersonnelStatus(person.getFullName(),
                      unit.getEntity().getDisplayName(),
                      person);
                if (entity instanceof Mek ||
                          entity instanceof ProtoMek ||
                          entity.isFighter() ||
                          entity instanceof MekWarrior) {
                    Crew pilot = entity.getCrew();
                    if (null == pilot) {
                        continue;
                    }
                    int slot = 0;
                    // For multi-person cockpits the person id has been set to match the crew slot
                    for (int pos = 0; pos < pilot.getSlotCount(); pos++) {
                        if (person.getId().toString().equals(pilot.getExternalIdAsString(pos))) {
                            slot = pos;
                            break;
                        }
                    }
                    status.setHits(pilot.getHits(slot));
                } else {
                    // we have a multi-crewed vee
                    boolean wounded = false;
                    if (entity instanceof Tank tank) {
                        boolean destroyed = false;
                        for (int loc = 0; loc < entity.locations(); loc++) {
                            if (VehicleLocations.canLoseWithoutWrecking(tank, loc)) {
                                continue;
                            }
                            if (entity.getInternal(loc) <= 0) {
                                destroyed = true;
                                break;
                            }
                        }

                        if (destroyed || (null == entity.getCrew()) || entity.getCrew().isDead()) {
                            if (Compute.d6(2) >= 7) {
                                wounded = true;
                            } else {
                                status.setHits(6);
                            }
                        } else if (((Tank) entity).isDriverHit() && person.equals(driver)) {
                            if (Compute.d6(2) >= 7) {
                                wounded = true;
                            } else {
                                status.setHits(6);
                                status.setDead(true);
                            }
                        } else if (((Tank) entity).isCommanderHit() &&
                                         (person.equals(commander) || person.equals(console))) {
                            // If there is a command console, the commander hit flag does not
                            // get set until after the second such critical, which means that
                            // both commanders have been hit.
                            if (Compute.d6(2) >= 7) {
                                wounded = true;
                            } else {
                                status.setHits(6);
                                status.setDead(true);
                            }
                        } else if (((Tank) entity).isUsingConsoleCommander() && person.equals(commander)) {
                            // If this flag is set we are using a command console and have already
                            // taken one commander hit critical, which takes out the primary commander.
                            if (Compute.d6(2) >= 7) {
                                wounded = true;
                            } else {
                                status.setHits(6);
                                status.setDead(true);
                            }
                        }
                    } else if (entity instanceof Infantry || entity instanceof Aero) {
                        if (casualtiesAssigned < casualties) {
                            CasualtyAssignment assignment = assignTempCrewCasualty(unit, status);
                            casualtiesAssigned++;
                            if (assignment == CasualtyAssignment.PERSON_WOUNDED) {
                                wounded = true;
                            }
                        }
                    }
                    if (wounded) {
                        int hits = campaign.getCampaignOptions().get(CampaignOption.MINIMUM_HITS_FOR_VEHICLES);
                        if (campaign.getCampaignOptions().isUseAdvancedMedical() ||
                                  campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_HITS_FOR_VEHICLES)) {
                            int range = 6 - hits;
                            hits = hits + Compute.randomInt(range);
                        }
                        status.setHits(hits);
                    }
                }

                status.setPickedUp(pickedUp);

                if (control) {
                    status.setCaptured(capturePrisoners.attemptCaptureOfNPC(pickedUp));
                } else {
                    status.setCaptured(pickedUp);
                }
                status.setXP(campaign.getCampaignOptions().get(CampaignOption.SCENARIO_XP));
                oppositionPersonnel.put(person.getId(), status);
            }
            applyPendingBlobCrewLosses(unit);
        }
    }

    private void loadUnitsAndPilots(final @Nullable File unitFile) {
        if (unitFile == null) {
            return;
        }

        // I need to get the parser myself, because I want to pull both
        // entities and pilots from it
        // Create an empty parser.
        final MULParser parser;
        try {
            parser = new MULParser(unitFile, campaign.getGameOptions());
        } catch (Exception ex) {
            logger.error("", ex);
            return;
        }

        killCredits = parser.getKills();

        // MUL files are written from the same end-of-game data as the live path, so the same entity can be listed
        // more than once; see processGame()
        Set<Integer> processedEntityIds = new HashSet<>();
        Set<Integer> supersededLiveEntityIds = collectEntityIds(parser.getDevastated(),
              parser.getSalvage(),
              parser.getRetreated());

        // Escapees created during play may have no campaign ID, particularly in saves made before live resolution.
        sanitizeEntityEnumeration(parser.getSurvivors().elements());
        sanitizeEntityEnumeration(parser.getAllies().elements());
        sanitizeEntityEnumeration(parser.getDevastated().elements());
        sanitizeEntityEnumeration(parser.getSalvage().elements());
        sanitizeEntityEnumeration(parser.getRetreated().elements());

        // Map everyone's ID to External ID
        for (Entity e : parser.getEntities()) {
            idMap.put(e.getId(), UUID.fromString(e.getExternalIdAsString()));
        }
        for (Entity e : parser.getSalvage()) {
            idMap.put(e.getId(), UUID.fromString(e.getExternalIdAsString()));
        }
        for (Entity e : parser.getRetreated()) {
            idMap.put(e.getId(), UUID.fromString(e.getExternalIdAsString()));
        }

        // If any units ended the game with others loaded in its bays, map those out
        for (Entity e : parser.getEntities()) {
            if (!e.getBayLoadedUnitIds().isEmpty()) {
                List<Entity> cargo = new ArrayList<>();
                for (int id : e.getBayLoadedUnitIds()) {
                    UUID extId = idMap.get(id);
                    if (extId != null) {
                        cargo.add(entities.get(extId));
                    }
                }
                bayLoadedEntities.put(UUID.fromString(e.getExternalIdAsString()), cargo);
            }
        }

        for (Entity e : parser.getSurvivors()) {
            if (isSupersededEntity(e, supersededLiveEntityIds) || isDuplicateEntity(e, processedEntityIds)) {
                continue;
            }

            entities.put(UUID.fromString(e.getExternalIdAsString()), e);
            checkForLostLimbs(e, control);
            if (!"-1".equals(e.getExternalIdAsString())) {
                UnitStatus status = unitsStatus.get(UUID.fromString(e.getExternalIdAsString()));
                if (null == status && scenario instanceof AtBScenario && !(e instanceof EjectedCrew)) {
                    status = processAlliedUnit(e);
                }

                if (null != status) {
                    boolean lost = (!e.canEscape() && !control) ||
                                         e.getRemovalCondition() == IEntityRemovalConditions.REMOVE_DEVASTATED;
                    status.assignFoundEntity(e, lost);
                }
            }

            if (null != e.getCrew()) {
                if (!"-1".equals(e.getCrew().getExternalIdAsString())) {
                    if (!e.getCrew().isEjected() || e instanceof EjectedCrew) {
                        pilots.put(UUID.fromString(e.getCrew().getExternalIdAsString()), e.getCrew());
                    }
                    if (e instanceof EjectedCrew) {
                        ejections.put(UUID.fromString(e.getCrew().getExternalIdAsString()), (EjectedCrew) e);
                    }

                }
            }
        }

        for (Entity e : parser.getAllies()) {
            if (isSupersededEntity(e, supersededLiveEntityIds) || isDuplicateEntity(e, processedEntityIds)) {
                continue;
            }

            entities.put(UUID.fromString(e.getExternalIdAsString()), e);
            checkForLostLimbs(e, control);
            if (!"-1".equals(e.getExternalIdAsString())) {
                UnitStatus status = unitsStatus.get(UUID.fromString(e.getExternalIdAsString()));
                if (null == status && scenario instanceof AtBScenario && !(e instanceof EjectedCrew)) {
                    status = processAlliedUnit(e);
                }

                if (null != status) {
                    boolean lost = (!e.canEscape() && !control) ||
                                         e.getRemovalCondition() == IEntityRemovalConditions.REMOVE_DEVASTATED;
                    status.assignFoundEntity(e, lost);
                }
            }
            if (null != e.getCrew()) {
                if (!"-1".equals(e.getCrew().getExternalIdAsString())) {
                    if (!e.getCrew().isEjected() || e instanceof EjectedCrew) {
                        pilots.put(UUID.fromString(e.getCrew().getExternalIdAsString()), e.getCrew());
                    }
                    if (e instanceof EjectedCrew) {
                        ejections.put(UUID.fromString(e.getCrew().getExternalIdAsString()), (EjectedCrew) e);
                    }
                }
            }
        }

        Set<String> friendlyIds = parser.getDevastated().stream().anyMatch(Entity::isRemovedByWind)
                                        ? getFriendlyUnitIds() : Set.of();
        // Utterly destroyed entities
        for (Entity e : parser.getDevastated()) {
            if (isDuplicateEntity(e, processedEntityIds)) {
                continue;
            }

            // MUL records devastation by section, not as a removal condition on the individual entity.
            e.setRemovalCondition(IEntityRemovalConditions.REMOVE_DEVASTATED);
            recordDevastatedEntity(e);
            if (e instanceof CombatVehicleEscapePod pod && !pod.isCrewInside()) {
                continue;
            }
            UnitStatus status = unitsStatus.get(UUID.fromString(e.getExternalIdAsString()));
            if (e.isRemovedByWind()) {
                boolean friendly = friendlyIds.contains(e.getExternalIdAsString()) || isFriendlyEscapee(e, friendlyIds);
                registerWindRemoval(e, friendly);
            } else if (null != status) {
                status.assignFoundEntity(e, true);
            } else {
                // completely destroyed units (such as from an ammo explosion) need to be
                // kept track of, as mekwarriors may eject from them, etc.
                TestUnit nu = generateNewTestUnit(e);
                UnitStatus us = new UnitStatus(nu);
                salvageStatus.put(nu.getId(), us);
                addDevastatedEnemyUnit(nu, control && !(e instanceof EjectedCrew));
            }
        }

        for (Entity e : parser.getSalvage()) {
            if (isDuplicateEntity(e, processedEntityIds)) {
                continue;
            }

            entities.put(UUID.fromString(e.getExternalIdAsString()), e);
            checkForLostLimbs(e, control);
            UnitStatus status = null;
            if (!"-1".equals(e.getExternalIdAsString()) && e.isSalvage()) {
                // Check to see if this is a friendly deployed unit with a unit ID in the
                // campaign
                status = unitsStatus.get(UUID.fromString(e.getExternalIdAsString()));
            }
            // If a unit in a bay was destroyed, add it. We still need to deal with the crew
            if (e.getTransportId() != Entity.NONE) {
                UUID trnId = idMap.get(e.getTransportId());
                List<Entity> cargo;
                if (bayLoadedEntities.containsKey(trnId)) {
                    cargo = bayLoadedEntities.get(trnId);
                } else {
                    cargo = new ArrayList<>();
                }
                e.setDestroyed(true);
                cargo.add(e);
                bayLoadedEntities.put(trnId, cargo);
            }
            if (null != status) {
                status.assignFoundEntity(e, !control);
                recordFriendlyWreckCrew(e);
            } else {
                // Enemy crew/pilot entity is actually in the salvage list
                if ((e instanceof EjectedCrew) &&
                          (null != e.getCrew()) &&
                          !"-1".equals(e.getCrew().getExternalIdAsString())) {
                    // check for possible traitors
                    if (scenario.isTraitor(UUID.fromString(e.getCrew().getExternalIdAsString()))) {
                        pilots.put(UUID.fromString(e.getCrew().getExternalIdAsString()), e.getCrew());
                        ejections.put(UUID.fromString(e.getCrew().getExternalIdAsString()), (EjectedCrew) e);
                    } else if (!windRemovals.isEmpty() && isFriendlyEscapee(e, friendlyIds)) {
                        recordFriendlyWreckCrew(e);
                    } else {
                        enemyEjections.put(UUID.fromString(e.getCrew().getExternalIdAsString()), (EjectedCrew) e);
                    }
                    continue;
                }
                // Under SIMULATED_DAMAGE the enemy took no lasting damage either, so nothing is left behind to
                // salvage.
                if (control && !voidsCombatDamage()) {
                    TestUnit nu = generateNewTestUnit(e);
                    UnitStatus us = new UnitStatus(nu);
                    us.setTotalLoss(false);
                    salvageStatus.put(nu.getId(), us);
                    potentialSalvage.add(nu);
                }
            }
        }

        for (Entity e : parser.getRetreated()) {
            if (isDuplicateEntity(e, processedEntityIds)) {
                continue;
            }

            if (!"-1".equals(e.getExternalIdAsString())) {
                UnitStatus status = unitsStatus.get(UUID.fromString(e.getExternalIdAsString()));
                if (null == status && scenario instanceof AtBScenario) {
                    status = processAlliedUnit(e);
                }

                if (null != status) {
                    status.assignFoundEntity(e, false);
                }
                if (!e.getBayLoadedUnitIds().isEmpty()) {
                    List<Entity> cargo = new ArrayList<>();
                    for (int id : e.getBayLoadedUnitIds()) {
                        UUID extId = idMap.get(id);
                        if (extId != null) {
                            cargo.add(entities.get(extId));
                        }
                    }
                    bayLoadedEntities.put(UUID.fromString(e.getExternalIdAsString()), cargo);
                }
            }
            if (null != e.getCrew()) {
                if (!"-1".equals(e.getCrew().getExternalIdAsString())) {
                    pilots.put(UUID.fromString(e.getCrew().getExternalIdAsString()), e.getCrew());
                    if (e instanceof EjectedCrew) {
                        ejections.put(UUID.fromString(e.getCrew().getExternalIdAsString()), (EjectedCrew) e);
                    }
                }
            }

            entities.put(UUID.fromString(e.getExternalIdAsString()), e);
        }
    }

    /**
     * When resolving the battle manually without a resolution file (such as MekHQ + tabletop), set initial status of
     * units and crew as pre-battle.
     */
    private void initUnitsAndPilotsWithoutBattle() {
        for (Unit u : units) {
            UnitStatus status = unitsStatus.get(u.getId());
            status.assignFoundEntity(u.getEntity(), false);
            u.getEntity().setDeployed(true);
            Crew crew = u.getEntity().getCrew();
            if ((null != crew) && !crew.getExternalIdAsString().equals("-1")) {
                pilots.put(UUID.fromString(crew.getExternalIdAsString()), crew);
            }

            entities.put(UUID.fromString(u.getEntity().getExternalIdAsString()), u.getEntity());
        }

        // if it's an AtB scenario, load up all the bot units into the entities
        // collection
        // for objective processing
        if (scenario instanceof AtBScenario atbScenario) {
            for (Entity e : atbScenario.getAlliesPlayer()) {
                entities.put(UUID.fromString(e.getExternalIdAsString()), e);
            }

            for (int x = 0; x < atbScenario.getNumBots(); x++) {
                BotForce botForce = atbScenario.getBotForce(x);

                for (Entity e : botForce.getFullEntityList(campaign)) {
                    entities.put(UUID.fromString(e.getExternalIdAsString()), e);
                }
            }
        }
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public List<TestUnit> getAlliedUnits() {
        return alliedUnits;
    }

    public List<TestUnit> getPotentialSalvage() {
        return potentialSalvage;
    }

    /**
     * Returns whether the given unit was destroyed beyond recovery (for example by an uncontained ammunition explosion
     * or by being buried) and so is not normally recoverable as salvage. Such units are still listed among the
     * {@linkplain #getPotentialSalvage() potential salvage} so the player can see why they are unavailable, and may
     * choose to override that status.
     *
     * @param unit the unit to check
     *
     * @return {@code true} if the unit is normally unsalvageable
     */
    public boolean isUnsalvageable(Unit unit) {
        return (unit != null) && unsalvageableUnitIds.contains(unit.getId());
    }

    public Money getDropShipBonus() {
        return dropShipBonus;
    }

    public List<TestUnit> getActualSalvage() {
        return actualSalvage;
    }

    public List<TestUnit> getSoldSalvage() {
        return ransomedSalvage;
    }

    public List<TestUnit> getLeftoverSalvage() {
        return leftoverSalvage;
    }

    public void salvageUnit(int i) {
        if (i < getPotentialSalvage().size()) {
            TestUnit salvageUnit = getPotentialSalvage().get(i);
            getActualSalvage().add(salvageUnit);
        }
    }

    public void sellUnit(int i) {
        if (i < getPotentialSalvage().size()) {
            TestUnit ransomUnit = getPotentialSalvage().get(i);
            getSoldSalvage().add(ransomUnit);
        }
    }

    public void doNotSalvageUnit(int i) {
        if (i < getPotentialSalvage().size()) {
            getLeftoverSalvage().add(getPotentialSalvage().get(i));
        }
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public void setContractBreaches(int i) {
        contractBreaches = i;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public void setBonusRolls(int i) {
        bonusRolls = i;
    }

    public Campaign getCampaign() {
        return campaign;
    }

    public Scenario getScenario() {
        return scenario;
    }

    public @jakarta.annotation.Nullable AbstractContract getMission() {
        return campaign.getContract(scenario.getMissionId());
    }

    /**
     * Whether this scenario's mission carries the {@code SIMULATED_DAMAGE} contract special rule, which voids every
     * combat consequence of the scenario: neither side's units take lasting damage or losses, so there is nothing
     * for the player to salvage, and no prisoners are taken by either side.
     *
     * @return {@code true} when the scenario's mission uses the {@code SIMULATED_DAMAGE} special rule
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean voidsCombatDamage() {
        AbstractContract mission = getMission();
        return (mission != null) && mission.usesSpecialRule(SIMULATED_DAMAGE);
    }

    public @jakarta.annotation.Nullable UUID getMissionId() {
        return getMission() == null ? null : getMission().getId();
    }

    /**
     * Processes death payouts for killed temp crew (blob crew). Calculates appropriate compensation based on role base
     * salaries and campaign payout settings. Under {@code SIMULATED_DAMAGE} nothing is paid, as no one actually dies in
     * a simulated battle.
     */
    void processTempCrewDeathPayouts() {
        if (voidsCombatDamage() || killedTempCrew.isEmpty()) {
            return;
        }

        CampaignOptions options = campaign.getCampaignOptions();
        Money totalPayout = Money.zero();
        int totalKilled = 0;

        // Calculate payout for each killed temp crew role
        for (Map.Entry<PersonnelRole, Integer> entry : killedTempCrew.entrySet()) {
            PersonnelRole role = entry.getKey();
            int count = entry.getValue();

            if (count > 0) {
                Money baseSalary = options.get(CampaignOption.ROLE_BASE_SALARIES)[role.ordinal()];
                Money payout = calculateTempCrewPayout(baseSalary, false);
                totalPayout = totalPayout.plus(payout.multipliedBy(count));
                totalKilled += count;
            }
        }

        // Debit the total payout from campaign finances
        if (totalPayout.isPositive()) {
            campaign.getPlayerForce().getFinances().debit(
                  TransactionType.SALARIES,
                  campaign.getLocalDate(),
                  totalPayout,
                  getTextAt(RESOURCE_BUNDLE, "ResolveScenarioTracker.tempCrewDeathBenefitsTransaction")
            );

            // Add a report entry
            campaign.addReport(
                  mekhq.campaign.enums.DailyReportType.PERSONNEL,
                  getFormattedTextAt(RESOURCE_BUNDLE, "ResolveScenarioTracker.tempCrewDeathBenefitsReport",
                        totalPayout.toAmountAndSymbolString(),
                        totalKilled)
            );
        }
    }

    /**
     * Calculates the payout amount for a temp crew member based on base salary. Uses the same multipliers as regular
     * personnel death benefits.
     *
     * @param baseSalary The base salary for the role
     * @param isOfficer  Whether the crew member is an officer (always false for temp crew)
     *
     * @return The calculated payout amount
     */
    private Money calculateTempCrewPayout(Money baseSalary, boolean isOfficer) {
        CampaignOptions options = campaign.getCampaignOptions();
        double bonusMultiplier = options.get(CampaignOption.PAYOUT_RATE_ENLISTED);

        if (isOfficer) {
            bonusMultiplier = options.get(CampaignOption.PAYOUT_RATE_OFFICER);
        }

        return baseSalary.multipliedBy(bonusMultiplier);
    }

    public int getScenarioId() {
        return scenario.getId();
    }

    public Hashtable<String, String> getKillCredits() {
        return killCredits;
    }

    public List<Unit> getUnits() {
        return units;
    }

    /**
     * Resolves the scenario: settles the fate of every unit and person in it, then its salvage and loot.
     *
     * @param resolution        the scenario's outcome
     * @param report            the player's after-action report
     * @param recoveryPresenter shows the player the salvage recovery, for salvage systems that recover wrecks after
     *                          the scenario
     */
    public void resolveScenario(ScenarioStatus resolution, String report,
          SalvageRecoveryPresenter recoveryPresenter) {
        // let's start by generating a stub file for our records
        scenario.generateStub(campaign);

        // ok lets do the whole enchilada and go ahead and update campaign
        // first figure out if we need any battle loss comp
        double blc = 0;
        final AbstractContract mission = getMission();


        blc = mission.getBattlefieldLossMultiplier();

        boolean voidsCombatDamage = voidsCombatDamage();

        // now lets update personnel
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        boolean isUseInjuryFatigue = InjurySPAUtility.isUseInjuryFatigue(campaignOptions);
        int fatigueRate = campaignOptions.get(CampaignOption.FATIGUE_RATE);
        for (UUID pid : peopleStatus.keySet()) {
            Person person = campaign.getPlayerForce().getHumanResources().getPerson(pid);
            PersonStatus status = peopleStatus.get(pid);
            if (null == person || null == status) {
                continue;
            }

            MekHQ.triggerEvent(new PersonBattleFinishedEvent(person, status));
            // status.getHits() reports the deployed crew's cumulative hits. Because injured crews now deploy with
            // their existing injuries applied (see Unit#resetPilotAndEntity), that cumulative value already includes
            // any pre-existing injury severity. Use the total injury severity - not just the base hit count, which is
            // 0 under Advanced Medical - as the baseline so we only apply the hits actually suffered this scenario.
            int priorSeverity = person.getTotalInjurySeverity();
            // hitsPrior records the pre-scenario value of the `hits` field only, so that an aborted auto-resolve can
            // restore it (see MekHQ#resetPersonsHits). It must not hold total injury severity: `hits` and Advanced
            // Medical injuries are stored separately, so writing severity back into `hits` would double-count.
            int priorHits = person.getHits();
            int newInjuryHits = 0;
            if (!voidsCombatDamage && status.getHits() > priorSeverity) {
                int newHits = status.getHits() - priorSeverity;
                // Note: newInjuryHits modifies the newHits. It can increase or decrease the value.
                newInjuryHits = InjurySPAUtility.adjustInjuriesAndFatigueForSPAs(person, isUseInjuryFatigue,
                      fatigueRate, newHits);

                person.setHits(priorSeverity + newInjuryHits);
            }
            // Always update, even when no new hits were suffered, so a stale value from an earlier scenario cannot
            // leak into the abort restore.
            person.setHitsPrior(priorHits);
            // Publish the hits actually suffered this scenario. status.getHits() is cumulative, so downstream
            // consumers (such as auto awards) cannot derive this themselves once the person's injuries are updated.
            status.setNewHits(newInjuryHits);

            if (status.wasDeployed()) {
                person.awardXP(campaign, status.getXP());
                ServiceLogger.participatedInScenarioDuringMission(person,
                      campaign.getLocalDate(),
                      scenario.getName(),
                      mission.getName());
            }

            for (Kill k : status.getKills()) {
                getCampaign().addKill(k);
            }

            boolean hasCheatedDeath = false;
            if (!voidsCombatDamage) {
                if (status.isMissing()) {
                    if (control) {
                        person.changeStatus(getCampaign(), getCampaign().getLocalDate(), PersonnelStatus.MIA);
                    } else {
                        boolean isSpace = scenario.getBoardType() == T_SPACE;
                        capturePrisoners.attemptCaptureOfPlayerCharacter(person, status.pickedUp, isSpace);
                    }
                } else if (status.isDead()) {
                    person.changeStatus(getCampaign(), getCampaign().getLocalDate(), PersonnelStatus.KIA);

                    hasCheatedDeath = !person.getStatus().isDead();
                    if (!hasCheatedDeath) {
                        getCampaign().getPlayerForce().getHumanResources().getRetirementDefectionTracker()
                              .removeFromCampaign(person, true, false, getCampaign(), mission);
                    }
                }
            }

            if ((voidsCombatDamage || !status.isDead()) && campaignOptions.get(CampaignOption.USE_FATIGUE)) {
                person.changeFatigue(fatigueRate);
                Fatigue.processFatigueActions(campaign, person);
            }

            if (campaignOptions.isUseAdvancedMedical()) {
                // Pass only the hits suffered this scenario. status.getHits() is cumulative and would regenerate
                // injuries for the pre-existing severity the person already carries, doubling their injuries.
                person.diagnose(getCampaign(), newInjuryHits);

                if (hasCheatedDeath && !person.getStatus().isDead()) {
                    person.healExcessInjuriesAfterCheatingDeath(getCampaign());
                }
            }

            if (status.toRemove()) {
                Campaign campaign1 = getCampaign();
                campaign1.getPlayerForce().getHumanResources().removePerson(campaign1, person, false);
            }
        }

        Familiarity familiarity = campaignOptions.get(CampaignOption.CHASSIS_FAMILIARITY_MODE);
        int familiarityDice = campaignOptions.get(CampaignOption.CHASSIS_FAMILIARITY_SPEED);
        if (familiarity.isEnabled()) {
            processFamiliarity(familiarityDice, familiarity);
        }

        // Process payouts for killed temp crew (blob crew).
        applyWindCrewLosses();
        processTempCrewDeathPayouts();

        // region Prisoners
        for (UUID pid : oppositionPersonnel.keySet()) {
            OppositionPersonnelStatus status = oppositionPersonnel.get(pid);
            Person person = status.getPerson();
            if (person == null) {
                continue;
            }
            MekHQ.triggerEvent(new PersonBattleFinishedEvent(person, status));
            if (status.isCaptured()) {
                capturePrisoners.processCaptureOfNPC(person);

                if (status.getHits() > person.getHits()) {
                    person.setHits(status.getHits());
                }

                if (campaignOptions.isUseAdvancedMedical()) {
                    person.diagnose(getCampaign(), status.getHits());
                }

                ServiceLogger.capturedInScenarioDuringMission(person,
                      campaign.getLocalDate(),
                      scenario.getName(),
                      mission.getName());
            }
        }

        if (scenario.getStratConScenarioType().isHostileFacility() && control && !voidsCombatDamage) {
            new ImmersiveDialogNotification(campaign,
                  getTextAt(RESOURCE_BUNDLE, "ResolveScenarioTracker.civilianCaptives"), true);

            Hashtable<UUID, OppositionPersonnelStatus> civilianPersonnel = getCivilianCaptives(campaign, mission);
            for (UUID pid : civilianPersonnel.keySet()) {
                OppositionPersonnelStatus status = civilianPersonnel.get(pid);
                Person person = status.getPerson();
                if (person == null) {
                    continue;
                }
                MekHQ.triggerEvent(new PersonBattleFinishedEvent(person, status));
                capturePrisoners.processCaptureOfNPC(person);

                ServiceLogger.capturedInScenarioDuringMission(person,
                      campaign.getLocalDate(),
                      scenario.getName(),
                      mission.getName());
            }
        }
        // endregion Prisoners

        // now lets update all units
        for (Unit unit : getUnits()) {
            UnitStatus unitStatus = unitsStatus.get(unit.getId());
            if (null == unitStatus) {
                // shouldn't happen
                continue;
            }
            Entity en = unitStatus.getEntity();

            // the unit took part in the scenario, so this is the point at which the deployment becomes history. It is
            // deliberately not logged when the unit is assigned to the scenario, as that assignment can be undone.
            UnitLogger.deployed(unit, campaign.getLocalDate(), scenario.getName());

            Money unitValue = unit.getBuyCost();
            if (campaignOptions.get(CampaignOption.BLC_SALE_VALUE)) {
                unitValue = unit.getSellValue();
            }

            if (voidsCombatDamage) {
                // The unit's own entity is left untouched - the battle's damage is never applied to it - so it comes
                // back from the scenario exactly as it went in.
                unit.runDiagnostic(true);
                unit.resetPilotAndEntity();
                campaign.addReport(TECHNICAL, unit.getHyperlinkedName() + " has been recovered.");
            } else if (unitStatus.isTotalLoss()) {
                // The unit is destroyed beyond recovery: pay battle loss compensation on its purchase (or sale) value.
                ContractSupportPayments.payBattlefieldLoss(campaign, mission, unitValue.multipliedBy(blc),
                      unit.getName());
                campaign.removeUnit(unit.getId());
            } else {
                campaign.clearGameData(en);
                AerospaceRefueling.refuel(en, unitStatus.getBaseEntity());
                unit.setEntity(en);
                if (en.usesWeaponBays()) {
                    new AdjustLargeCraftAmmoAction().execute(campaign, unit);
                }
                unit.runDiagnostic(true);
                unit.resetPilotAndEntity();
                campaign.addReport(TECHNICAL, unit.getHyperlinkedName() + " has been recovered.");
                if (!unit.isRepairable()) {
                    unit.setSalvage(true);
                    // A recovered unit that cannot be repaired is a battle loss: pay compensation on its purchase (or
                    // sale) value. Repairable units are instead covered by the straight-support reimbursement applied
                    // as their repairs are carried out.
                    ContractSupportPayments.payBattlefieldLoss(campaign, mission, unitValue.multipliedBy(blc),
                          unit.getName());
                } else {
                    BombRearmer.rearmAfterScenario(campaign, unit);
                }
            }
        }

        campaignOptions.get(CampaignOption.SALVAGE_SYSTEM)
              .getSalvage()
              .resolveScenarioSalvage(campaign, mission, scenario, control, getActualSalvage(), getSoldSalvage(),
                    getLeftoverSalvage(), recoveryPresenter);

        for (Loot loot : actualLoot) {
            loot.getLoot(campaign, scenario, unitsStatus);
        }

        scenario.setStatus(resolution);
        scenario.setReport(report);
        scenario.clearAllFormationsAndPersonnel(campaign);
        // let's reset the network ids from the c3UUIDs
        campaign.reloadGameEntities();
        campaign.getPlayerForce().refreshNetworks(campaign.getGame());
        scenario.setDate(campaign.getLocalDate());
        client = null;
    }

    private void processFamiliarity(int familiaritySpeed, Familiarity familiarity) {
        // Techs gaining familiarity even if the unit is undamaged is intentional. I opted not to have techs gain
        // familiarity when repairing or maintaining directly because otherwise tech familiarity gain would skyrocket
        // - Illiani Aug/1/26
        int cap = familiarity.getFamiliarityCap();
        if (familiaritySpeed > 0) {
            for (Unit unit : units) {
                Familiarity.assignFamiliarity(campaign, unit, cap, familiaritySpeed, FamiliarityGainType.D6);
            }
        }
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public ArrayList<Person> getMissingPersonnel() {
        ArrayList<Person> mia = new ArrayList<>();
        for (UUID pid : peopleStatus.keySet()) {
            PersonStatus status = peopleStatus.get(pid);
            if (status.isMissing()) {
                Person p = campaign.getPlayerForce().getHumanResources().getPerson(pid);
                if (null != p) {
                    mia.add(p);
                }
            }
        }
        return mia;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public ArrayList<Person> getDeadPersonnel() {
        ArrayList<Person> kia = new ArrayList<>();
        for (UUID pid : peopleStatus.keySet()) {
            PersonStatus status = peopleStatus.get(pid);
            if (status.isDead()) {
                Person p = campaign.getPlayerForce().getHumanResources().getPerson(pid);
                if (null != p) {
                    kia.add(p);
                }
            }
        }
        return kia;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public ArrayList<Person> getRecoveredPersonnel() {
        ArrayList<Person> recovered = new ArrayList<>();
        for (UUID pid : peopleStatus.keySet()) {
            PersonStatus status = peopleStatus.get(pid);
            if (!status.isDead() && !status.isMissing()) {
                Person p = campaign.getPlayerForce().getHumanResources().getPerson(pid);
                if (null != p) {
                    recovered.add(p);
                }
            }
        }
        return recovered;
    }

    public Hashtable<UUID, PersonStatus> getPeopleStatus() {
        return peopleStatus;
    }

    public Hashtable<UUID, OppositionPersonnelStatus> getOppositionPersonnel() {
        return oppositionPersonnel;
    }

    public Hashtable<UUID, UnitStatus> getUnitsStatus() {
        return unitsStatus;
    }

    public Hashtable<UUID, UnitStatus> getSalvageStatus() {
        return salvageStatus;
    }

    public Map<UUID, Entity> getAllInvolvedUnits() {
        return entities;
    }

    public List<Loot> getPotentialLoot() {
        return potentialLoot;
    }

    public void addLoot(Loot loot) {
        actualLoot.add(loot);
    }

    public ArrayList<PersonStatus> getSortedPeople() {
        // put all the PersonStatuses in an ArrayList and sort by the unit name
        ArrayList<PersonStatus> toReturn = new ArrayList<>();
        for (UUID id : getPeopleStatus().keySet()) {
            PersonStatus status = peopleStatus.get(id);
            if (null != status) {
                toReturn.add(status);
            }
        }
        // now sort
        Collections.sort(toReturn);
        return toReturn;
    }

    public ArrayList<OppositionPersonnelStatus> getSortedPrisoners() {
        // put all the PersonStatuses in an ArrayList and sort by the unit name
        ArrayList<OppositionPersonnelStatus> toReturn = new ArrayList<>();
        for (UUID id : getOppositionPersonnel().keySet()) {
            OppositionPersonnelStatus status = oppositionPersonnel.get(id);
            if (null != status) {
                toReturn.add(status);
            }
        }
        // now sort
        Collections.sort(toReturn);
        return toReturn;
    }

    /**
     * Determines whether a salvage exchange is used based on the current contract's conditions.
     *
     * <p>Salvage is exchange if the contract has salvage exchange rights, or if the employer is evoking the special
     * Clan salvage clause (see {@link AbstractContract#isSalvageTreatedAsExchange(Campaign)}).</p>
     *
     * @return {@code true} if the current mission uses a salvage exchange, {@code false} otherwise.
     */
    public boolean usesSalvageExchange() {
        return (getMission() != null) && getMission().isSalvageTreatedAsExchange(campaign);
    }

    public boolean isEmployerEvokingSpecialClause() {
        return (getMission() != null) && getMission().isEmployerEvokingClanSalvageClause(campaign);
    }

    /**
     * This object is used to track the status of a particular personnel. At the present, we track the person's missing
     * status, hits, and XP
     *
     * @author Jay Lawson
     */
    public static class PersonStatus implements Comparable<PersonStatus> {
        private final String name;
        private final String unitName;
        private int hits;
        private int newHits;
        private boolean missing;
        private int xp;
        private final ArrayList<Kill> kills;
        private boolean remove;
        private boolean pickedUp;
        private UUID personId;
        private boolean deployed;
        private boolean dead;

        public PersonStatus(String n, String u, int h, UUID id) {
            name = n;
            unitName = u;
            hits = h;
            missing = false;
            xp = 0;
            kills = new ArrayList<>();
            remove = false;
            pickedUp = false;
            personId = id;
            deployed = true;
            dead = false;
        }

        public UUID getId() {
            return personId;
        }

        public void setRemove(UUID set) {
            personId = set;
        }

        public boolean toRemove() {
            return remove;
        }

        public void setRemove(boolean set) {
            remove = set;
        }

        public String getName() {
            return name;
        }

        public String getUnitName() {
            return unitName;
        }

        public int getHits() {
            return hits;
        }

        public void setHits(int h) {
            hits = h;
            setDead(hits >= 6);
        }

        /**
         * Retrieves the hits suffered during this scenario alone, after any SPA adjustments.
         *
         * <p>Unlike {@link #getHits()}, which is cumulative and includes any injury severity the person was
         * already carrying when they deployed, this value covers only the new wound. It is populated by
         * {@link ResolveScenarioTracker#resolveScenario(ScenarioStatus, String, SalvageRecoveryPresenter)} and is
         * therefore {@code 0} until the scenario has been resolved.</p>
         *
         * @return the number of hits suffered during this scenario
         */
        public int getNewHits() {
            return newHits;
        }

        /**
         * Sets the hits suffered during this scenario alone.
         *
         * @param newHits the number of hits suffered during this scenario
         */
        public void setNewHits(int newHits) {
            this.newHits = newHits;
        }

        public boolean isDead() {
            return dead || (hits >= 6);
        }

        public void setDead(boolean dead) {
            this.dead = dead;
        }

        public boolean isMissing() {
            return missing && !isDead();
        }

        public void setMissing(boolean b) {
            missing = b;
        }

        public boolean wasPickedUp() {
            return pickedUp;
        }

        public void setPickedUp(boolean set) {
            pickedUp = set;
        }

        public int getXP() {
            if (isDead()) {
                return 0;
            }
            return xp;
        }

        public void setXP(int x) {
            xp = x;
        }

        public void addKill(Kill k) {
            kills.add(k);
        }

        public ArrayList<Kill> getKills() {
            return kills;
        }

        public void setDeployed(boolean b) {
            deployed = b;
        }

        public boolean wasDeployed() {
            return deployed;
        }

        @Override
        public String toString() {
            return unitName;
        }

        @Override
        public int compareTo(PersonStatus status) {
            return unitName.compareTo(status.getUnitName());
        }

    }

    /**
     * This object is used to track the status of an opposition personnel. We need to actually put the whole person
     * object here because we are not already tracking it on the campaign
     *
     * @author Jay Lawson
     */
    public static class OppositionPersonnelStatus extends PersonStatus {
        // for prisoners, we have to track a whole person
        private final Person person;
        private boolean captured;

        public OppositionPersonnelStatus(String n, String u, Person p) {
            super(n, u, 0, p.getId());
            person = p;
        }

        public Person getPerson() {
            return person;
        }

        public boolean isCaptured() {
            return captured;
        }

        public void setCaptured(boolean set) {
            captured = set;
        }
    }

    /**
     * This object is used to track the status of a particular unit.
     *
     * @author Jay Lawson
     */
    public static class UnitStatus {
        private final String name;
        private final String chassis;
        private final String model;
        private boolean totalLoss;
        private Entity entity;
        private Entity baseEntity;
        private final Unit unit;

        public UnitStatus(Unit unit) {
            this.unit = unit;
            this.name = unit.getName();
            chassis = unit.getEntity().getFullChassis();
            model = unit.getEntity().getModel();
            // assume it's a total loss until we find something that says otherwise
            totalLoss = true;
            // The unit's own entity is always usable; the unit cache is only needed for the pristine base entity, so a
            // cache miss (custom design, cache reloading, etc.) must not leave the status without an entity.
            entity = unit.getEntity();
            MekSummary summary = MekSummaryCache.getInstance().getMek(getLookupName());
            if (null != summary) {
                try {
                    baseEntity = new MekFileParser(summary.getSourceFile(), summary.getEntryName()).getEntity();
                } catch (EntityLoadingException e) {
                    logger.error("", e);
                }
            }
        }

        @Override
        public String toString() {
            return "Unit status for: " + getName() + ", loss: " + isTotalLoss();
        }

        public String getName() {
            return name;
        }

        public String getLookupName() {
            String s = chassis + ' ' + model;
            s = s.trim();
            return s;
        }

        public Entity getEntity() {
            return entity;
        }

        public void assignFoundEntity(Entity e, boolean loss) {
            totalLoss = loss;
            entity = e;
        }

        public Entity getBaseEntity() {
            return baseEntity;
        }

        @Deprecated(since = "0.51.0", forRemoval = true)
        public void setBaseEntity(Entity baseEntity) {
            this.baseEntity = baseEntity;
        }

        public Unit getUnit() {
            return unit;
        }

        public boolean isTotalLoss() {
            return totalLoss;
        }

        public void setTotalLoss(boolean b) {
            totalLoss = b;
        }

        public String getDesc() {
            return getDesc(false);
        }

        public String getDesc(boolean printSellValue) {
            if (null == entity) {
                return "Whoops, No Entity";
            }
            String color;
            String status;
            if (entity.getRemovalCondition() == IEntityRemovalConditions.REMOVE_DEVASTATED) {
                color = ReportingUtilities.getNegativeColor();
                status = getTextAt(RESOURCE_BUNDLE, "ResolveScenarioTracker.devastated");
            } else if (!Unit.isRepairable(entity)) {
                color = "rgb(190, 150, 55)";
                status = "Irreparable";
            } else if (!Unit.isFunctional(entity)) {
                color = "rgb(205, 92, 92)";
                status = "Inoperable";
            } else {
                int damageLevel = entity.getDamageLevel(false);
                status = Unit.getDamageStateName(damageLevel);
                color = switch (damageLevel) {
                    case Entity.DMG_LIGHT -> ReportingUtilities.getPositiveColor();
                    case Entity.DMG_MODERATE -> "yellow";
                    case Entity.DMG_HEAVY -> ReportingUtilities.getWarningColor();
                    case Entity.DMG_CRIPPLED -> ReportingUtilities.getNegativeColor();
                    default -> "black";
                };
            }

            if (printSellValue) {
                return "<html><b>" +
                             getName() +
                             "</b><br> (" +
                             unit.getSellValue().toAmountAndSymbolString() +
                             ") <font color='" +
                             color +
                             "'>" +
                             status +
                             "</font></html>";
            } else {
                return "<html><b>" + getName() + "</b><br><font color='" + color + "'>" + status + "</font></html>";
            }
        }

        public boolean isLikelyCaptured() {
            if (null == entity) {
                return false;
            }
            return Utilities.isLikelyCapture(entity);
        }
    }

    public void setEvent(PostGameResolution gve) {
        victoryEvent = gve;
    }

    public boolean playerHasBattlefieldControl() {
        return control;
    }
}
