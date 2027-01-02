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
package mekhq.campaign;

import static megamek.common.units.EntityListFile.saveTo;
import static mekhq.campaign.mission.contract.contractData.ChaosObjectiveSpecialRules.SIMULATED_DAMAGE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static testUtilities.MHQTestUtilities.getEntityForUnitTesting;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.Vector;

import megamek.client.Client;
import megamek.client.IClient;
import megamek.common.Player;
import megamek.common.battleArmor.BattleArmor;
import megamek.common.board.Coords;
import megamek.common.compute.Compute;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.EscapePods;
import megamek.common.equipment.IArmorState;
import megamek.common.event.GameVictoryEvent;
import megamek.common.event.PostGameResolution;
import megamek.common.game.Game;
import megamek.common.icons.Camouflage;
import megamek.common.interfaces.IEntityRemovalConditions;
import megamek.common.loaders.MULParser;
import megamek.common.options.OptionsConstants;
import megamek.common.units.CombatVehicleEscapePod;
import megamek.common.units.Crew;
import megamek.common.units.Dropship;
import megamek.common.units.EjectedCrew;
import megamek.common.units.Entity;
import megamek.common.units.KillCredit;
import megamek.common.units.MekWarrior;
import megamek.common.units.SmallCraft;
import megamek.common.units.Tank;
import megamek.utilities.xml.MMXMLUtility;
import mekhq.MHQConstants;
import mekhq.Utilities;
import mekhq.campaign.ResolveScenarioTracker.OppositionPersonnelStatus;
import mekhq.campaign.ResolveScenarioTracker.PersonStatus;
import mekhq.campaign.ResolveScenarioTracker.UnitStatus;
import mekhq.campaign.WindResolution.WindRemoval;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.enums.DailyReportType;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.force.Formation;
import mekhq.campaign.force.FormationLevel;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.AtBScenario;
import mekhq.campaign.mission.scenarios.BotForce;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.mission.scenarios.ScenarioStatus;
import mekhq.campaign.mission.scenarios.ScenarioType;
import mekhq.campaign.mission.scenarios.salvage.SalvageSystem;
import mekhq.campaign.personnel.Award;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.autoAwards.KillAwards;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.randomEvents.prisoners.PrisonerCaptureStyle;
import mekhq.campaign.unit.CrewEdge;
import mekhq.campaign.unit.CrewType;
import mekhq.campaign.unit.TestUnit;
import mekhq.campaign.unit.TrooperSlots;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.xml.sax.InputSource;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * Tests for {@link ResolveScenarioTracker#processGame()}, verifying that enemy entities destroyed by ammo detonation
 * (devastated) are properly tracked for prisoner capture.
 *
 * @see <a href="https://github.com/MegaMek/mekhq/issues/6497">GitHub issue #6497</a>
 */
class ResolveScenarioTrackerTest {

    private Campaign campaign;
    private Scenario scenario;
    private IClient client;
    private PostGameResolution victoryEvent;

    // Players
    private Player localPlayer;
    private Player enemyPlayer;

    @BeforeAll
    static void beforeAll() {
        EquipmentType.initializeTypes();
    }

    @BeforeEach
    void setUp() {
        // Create two players on different teams so isEnemyOf works correctly
        localPlayer = new Player(0, "LocalPlayer");
        localPlayer.setTeam(1);

        enemyPlayer = new Player(1, "EnemyPlayer");
        enemyPlayer.setTeam(2);

        // Mock IClient
        client = mock(IClient.class);
        when(client.getLocalPlayer()).thenReturn(localPlayer);

        // Mock Scenario - return empty forces and loot
        scenario = mock(Scenario.class);
        Formation emptyFormation = mock(Formation.class);
        when(emptyFormation.getAllUnits(anyBoolean())).thenReturn(new Vector<>());
        when(scenario.getForces(any())).thenReturn(emptyFormation);
        when(scenario.getTraitorUnits(any())).thenReturn(Collections.emptyList());
        when(scenario.getLoot()).thenReturn(List.of());
        when(scenario.isTraitor(any(Entity.class), any(Campaign.class))).thenReturn(false);

        // Mock Campaign
        campaign = mockCampaign();
        when(campaign.getPlayerForce().getFaction()).thenReturn(null);
        when(campaign.getLocalDate()).thenReturn(LocalDate.of(3067, 1, 1));
        CampaignOptions campaignOptions = new CampaignOptions();
        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        when(campaign.getGameOptions()).thenReturn(new megamek.common.options.GameOptions());

        // Mock PostGameResolution - default empty enumerations
        victoryEvent = mock(PostGameResolution.class);
        when(victoryEvent.getEntities()).thenReturn(Collections.emptyEnumeration());
        when(victoryEvent.getGraveyardEntities()).thenReturn(Collections.emptyEnumeration());
        when(victoryEvent.getRetreatedEntities()).thenReturn(Collections.emptyEnumeration());
        when(victoryEvent.getDevastatedEntities()).thenReturn(Collections.emptyEnumeration());
        when(victoryEvent.getWreckedEntities()).thenReturn(Collections.emptyEnumeration());
    }

    @Test
    void unitExcludedFromWalkOnIsNotCountedAsMissingOrDeployed() {
        UUID id = UUID.randomUUID();
        Unit leftBehind = mock(Unit.class);
        when(campaign.getUnit(id)).thenReturn(leftBehind);
        when(scenario.getForces(campaign).getAllUnits(false)).thenReturn(new Vector<>(List.of(id)));

        ResolveScenarioTracker tracker = new ResolveScenarioTracker(scenario, campaign, true,
              Collections.singleton(mock(Unit.class)));

        assertFalse(tracker.getUnits().contains(leftBehind));
        assertFalse(tracker.getUnitsStatus().containsKey(id));
    }

    /**
     * Creates a ResolveScenarioTracker with the test fixtures and sets the victory event and client.
     */
    private ResolveScenarioTracker createTracker() {
        ResolveScenarioTracker tracker = new ResolveScenarioTracker(scenario, campaign, true);
        tracker.setClient(client);
        tracker.setEvent(victoryEvent);
        return tracker;
    }

    private Unit edgeUnit(UnitFixture fixture) {
        if (SkillType.lookupHash == null) {
            SkillType.initializeTypes();
        }
        PartsScenario setup = PartsScenario.create();
        CampaignOptions options = setup.getCampaign().getCampaignOptions();
        options.set(CampaignOption.USE_EDGE, true);
        options.set(CampaignOption.SALVAGE_SYSTEM, SalvageSystem.CAM_OPS_STRICT);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(campaign.getContract(any())).thenReturn(mock(AbstractContract.class));
        when(scenario.getStratConScenarioType()).thenReturn(ScenarioType.NONE);
        Unit unit = setup.withUnit(fixture);
        unit.getEntity().setOwner(localPlayer);
        unit.getEntity().setExternalIdAsString(unit.getId().toString());
        Game game = new Game();
        game.addPlayer(localPlayer.getId(), localPlayer);
        game.getOptions().getOption(OptionsConstants.EDGE).setValue(true);
        when(client.getGame()).thenReturn(game);
        return unit;
    }

    private Person edgeMember(Unit unit, PersonnelRole role, int available) {
        Person person = new Person("Test", "Crew", unit.getCampaign());
        person.setPrimaryRoleDirect(role);
        person.addSkill(SkillType.getDrivingSkillFor(unit.getEntity()), 4, 0);
        person.addSkill(SkillType.getGunnerySkillFor(unit.getEntity()), 4, 0);
        unit.getCampaign().importPerson(person);
        person.setEdge(6);
        person.setCurrentEdge(available);
        when(campaign.getPlayerForce().getHumanResources().getPerson(person.getId())).thenReturn(person);
        return person;
    }

    private Map<UUID, CrewEdge> deploy(ResolveScenarioTracker tracker, Unit unit) {
        unit.resetPilotAndEntity();
        registerUnit(tracker, unit, unit.getEntity(), false);
        return CrewEdge.capture(List.of(unit), campaign.getCampaignOptions());
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1, 3, 4 })
    void liveEdgeIsDeductedOnlyOnConfirmationAndSurvivesCrewRebuild(int remaining) {
        Unit mek = edgeUnit(UnitFixture.WOLVERINE_WVR_6R);
        Person pilot = edgeMember(mek, PersonnelRole.MEKWARRIOR, 3);
        mek.addPilotOrSoldier(pilot);
        ResolveScenarioTracker tracker = createTracker();
        Map<UUID, CrewEdge> deployed = deploy(tracker, mek);
        assertEquals(3, deployed.get(mek.getId()).deployed());

        Entity returned = createPlayerEntity("Wolverine WVR-6R");
        returned.setExternalIdAsString(mek.getId().toString());
        returned.getCrew().setExternalIdAsString(pilot.getId().toString(), 0);
        returned.getCrew().getOptions().getOption(OptionsConstants.EDGE).setValue(remaining);
        returned.setRemovalCondition(IEntityRemovalConditions.REMOVE_IN_RETREAT);
        Game game = (Game) client.getGame();
        game.setOutOfGameEntitiesVector(List.of(returned));
        tracker.setEvent(new GameVictoryEvent(game, game));
        tracker.processGame(deployed);
        assertEquals(3, pilot.getCurrentEdge(), "Closing the wizard must not spend Edge");

        tracker.resolveScenario(ScenarioStatus.VICTORY, "", null);

        assertEquals(Math.min(3, remaining), pilot.getCurrentEdge());
        assertEquals(pilot.getCurrentEdge(), mek.getEntity().getCrew().getOptions().intOption(OptionsConstants.EDGE));
        assertEquals(6, pilot.getEdge());
    }

    @Test
    void ejectionAndWreckChargeOnceAgainstTheDeployedBalance() {
        Unit mek = edgeUnit(UnitFixture.WOLVERINE_WVR_6R);
        Person pilot = edgeMember(mek, PersonnelRole.MEKWARRIOR, 4);
        mek.addPilotOrSoldier(pilot);
        ResolveScenarioTracker tracker = createTracker();
        Map<UUID, CrewEdge> deployed = deploy(tracker, mek);
        Entity wreck = mek.getEntity();
        wreck.setId(1);
        wreck.getCrew().setEjected(true);
        wreck.getCrew().decreaseEdge();
        EjectedCrew escapee = new EjectedCrew(wreck);
        escapee.setId(2);
        escapee.setExternalIdAsString(UUID.randomUUID().toString());
        escapee.setCrew(createPlayerEntity("Locust LCT-1V").getCrew());
        escapee.getCrew().setExternalIdAsString(pilot.getId().toString(), 0);
        escapee.getCrew().getOptions().getOption(OptionsConstants.EDGE).setValue(2);
        when(victoryEvent.getEntities()).thenAnswer(call -> Collections.enumeration(List.of(wreck, escapee)));
        when(victoryEvent.getGraveyardEntities()).thenAnswer(call -> Collections.enumeration(List.of(wreck)));

        tracker.processGame(deployed);
        pilot.setCurrentEdge(3); // A separate campaign expense must not be refunded.
        tracker.applyEdgeSpending();
        tracker.applyEdgeSpending();

        assertEquals(1, pilot.getCurrentEdge());
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void onlyTheContributorsPayForTheVehiclePool(boolean commandersOnly) {
        Unit tank = edgeUnit(UnitFixture.VEDETTE_MEDIUM_TANK);
        campaign.getCampaignOptions().set(CampaignOption.ONLY_COMMANDERS_MATTER_VEHICLES, commandersOnly);
        Person driver = edgeMember(tank, PersonnelRole.VEHICLE_CREW_GROUND, 5);
        Person gunner = edgeMember(tank, PersonnelRole.VEHICLE_CREW_GROUND, 2);
        Person support = edgeMember(tank, PersonnelRole.DOCTOR, 6);
        tank.addDriver(driver);
        tank.addGunner(gunner);
        tank.addVesselCrew(support);
        Person commander = tank.getCommander();
        ResolveScenarioTracker tracker = createTracker();
        Map<UUID, CrewEdge> deployed = deploy(tracker, tank);
        assertEquals(commandersOnly ? commander.getCurrentEdge() : 4, deployed.get(tank.getId()).deployed());
        Entity returned = tank.getEntity();
        returned.getCrew().getOptions().getOption(OptionsConstants.EDGE).setValue(1);
        when(victoryEvent.getEntities()).thenAnswer(call -> Collections.enumeration(List.of(returned)));

        tracker.processGame(deployed);
        tracker.applyEdgeSpending();

        assertEquals(6, support.getCurrentEdge());
        assertEquals(commandersOnly && commander != driver ? 5 : 1, driver.getCurrentEdge());
        assertEquals(commandersOnly && commander != gunner ? 2 : 1, gunner.getCurrentEdge());
        tank.resetPilotAndEntity();
        assertEquals(1, tank.getEntity().getCrew().getOptions().intOption(OptionsConstants.EDGE));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1 })
    void infantryContributeOnceAndBreakRoundingTiesByPersonnelId(int remaining) {
        Unit platoon = edgeUnit(UnitFixture.FOOT_PLATOON_LASER);
        campaign.getCampaignOptions().set(CampaignOption.ONLY_COMMANDERS_MATTER_INFANTRY, false);
        Person first = edgeMember(platoon, PersonnelRole.SOLDIER, 3);
        Person second = edgeMember(platoon, PersonnelRole.SOLDIER, 1);
        platoon.addPilotOrSoldier(first);
        platoon.addPilotOrSoldier(second);
        ResolveScenarioTracker tracker = createTracker();
        Map<UUID, CrewEdge> deployed = deploy(tracker, platoon);
        assertEquals(2, deployed.get(platoon.getId()).deployed());
        Entity returned = platoon.getEntity();
        returned.getCrew().getOptions().getOption(OptionsConstants.EDGE).setValue(remaining);
        when(victoryEvent.getEntities()).thenAnswer(call -> Collections.enumeration(List.of(returned)));

        tracker.processGame(deployed);
        tracker.applyEdgeSpending();

        boolean firstPaysExtra = first.getId().compareTo(second.getId()) < 0;
        assertEquals(remaining == 0 ? 0 : (firstPaysExtra ? 1 : 2), first.getCurrentEdge());
        assertEquals(remaining == 0 || !firstPaysExtra ? 0 : 1, second.getCurrentEdge());
        platoon.resetPilotAndEntity();
        assertEquals(remaining, platoon.getEntity().getCrew().getOptions().intOption(OptionsConstants.EDGE));
    }

    @ParameterizedTest
    @ValueSource(strings = { "disabled", "noGameEdge", "missing", "differentCrew", "noLaunch", "mul", "noOptions" })
    void noDeductionWithoutAnEnabledMatchingLiveResult(String reason, @TempDir File directory) throws IOException {
        Unit mek = edgeUnit(UnitFixture.WOLVERINE_WVR_6R);
        Person pilot = edgeMember(mek, PersonnelRole.MEKWARRIOR, 3);
        mek.addPilotOrSoldier(pilot);
        ResolveScenarioTracker tracker = createTracker();
        Map<UUID, CrewEdge> deployed = deploy(tracker, mek);
        Entity returned = mek.getEntity();
        returned.getCrew().getOptions().getOption(OptionsConstants.EDGE).setValue(0);
        Game game = (Game) client.getGame();
        returned.setRemovalCondition(IEntityRemovalConditions.REMOVE_IN_RETREAT);
        game.setOutOfGameEntitiesVector(List.of(returned));
        switch (reason) {
            case "disabled" -> campaign.getCampaignOptions().set(CampaignOption.USE_EDGE, false);
            case "noGameEdge" -> game.getOptions().getOption(OptionsConstants.EDGE).setValue(false);
            case "missing" -> game.setOutOfGameEntitiesVector(List.of());
            case "noOptions" -> returned.getCrew().setOptions(null);
            case "differentCrew" -> returned.getCrew().setExternalIdAsString(UUID.randomUUID().toString(), 0);
            case "noLaunch" -> deployed = Map.of();
            case "mul" -> resolveResults(tracker, game, true, directory);
            default -> throw new IllegalArgumentException(reason);
        }
        if (!reason.equals("mul")) {
            tracker.setEvent(new GameVictoryEvent(game, game));
            tracker.processGame(deployed);
        }
        tracker.applyEdgeSpending();
        assertEquals(3, pilot.getCurrentEdge());
    }

    /**
     * Creates an enemy entity with a unique external ID, assigned to the enemy player.
     */
    private Entity createEnemyEntity(String unitName) {
        Entity entity = getEntityForUnitTesting(unitName, false);
        if (entity == null) {
            throw new IllegalStateException("Failed to load test entity: " + unitName);
        }
        entity.setOwner(enemyPlayer);
        entity.setExternalIdAsString(UUID.randomUUID().toString());
        entity.setCamouflage(new Camouflage());
        return entity;
    }

    /**
     * Verifies that an enemy entity in the devastated list is added to devastatedEnemyUnits and tracked in
     * salvageStatus. This is the fix for GitHub issue #6497: pilots of opfor units destroyed by ammo detonation were
     * missing from the capturable personnel list.
     */
    @Test
    void processGameAddsDevastatedEnemyUnitsToDevastatedList() {
        Entity devastatedEnemy = createEnemyEntity("Locust LCT-1V");

        // Every call gets a fresh enumeration, as the real results do; the tracker reads this list more than once
        when(victoryEvent.getDevastatedEntities())
              .thenAnswer(invocation -> Collections.enumeration(List.of(devastatedEnemy)));

        ResolveScenarioTracker tracker = createTracker();
        tracker.processGame();

        assertFalse(tracker.devastatedEnemyUnits.isEmpty(),
              "Devastated enemy units should contain the destroyed enemy entity");
        assertEquals(1, tracker.devastatedEnemyUnits.size(),
              "Should have exactly one devastated enemy unit");

        TestUnit capturedUnit = tracker.devastatedEnemyUnits.getFirst();
        assertTrue(tracker.salvageStatus.containsKey(capturedUnit.getId()),
              "Devastated enemy unit should be tracked in salvageStatus for prisoner processing");
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void intactDevastatedEnemyIsNotUndamagedOrAWindDecision(boolean fromMul, @TempDir File directory)
          throws IOException {
        Entity enemy = createPlayerBlkEntity("Vedette Medium Tank");
        enemy.setOwner(enemyPlayer);
        enemy.setId(1);
        enemy.setDestroyed(true);
        enemy.setSalvage(false);
        Game game = new Game();
        game.addPlayer(localPlayer.getId(), localPlayer);
        game.addPlayer(enemyPlayer.getId(), enemyPlayer);
        game.setOutOfGameEntitiesVector(List.of(enemy));
        ResolveScenarioTracker tracker = createTracker();

        resolveResults(tracker, game, fromMul, directory);

        assertTrue(tracker.getWindRemovals().isEmpty());
        TestUnit wreck = tracker.getPotentialSalvage().getFirst();
        assertTrue(tracker.isUnsalvageable(wreck));
        UnitStatus status = tracker.getSalvageStatus().get(wreck.getId());
        assertEquals(Entity.DMG_NONE, status.getEntity().getDamageLevel(false));
        assertTrue(status.getDesc().contains("Devastated"), status::getDesc);
        assertTrue(status.getDesc(true).contains("Devastated"));
    }

    @ParameterizedTest(name = "Shifting winds (MUL: {0}, battlefield control: {1})")
    @CsvSource({ "false, true", "false, false", "true, true", "true, false" })
    void windDecisionsAreIndependentAndReversible(boolean fromMul, boolean control,
          @TempDir File directory) throws IOException {
        Entity friendly = createPlayerBlkEntity("Vedette Medium Tank");
        Entity enemy = createPlayerBlkEntity("Vedette Medium Tank");
        enemy.setOwner(enemyPlayer);
        friendly.setId(1);
        enemy.setId(2);
        for (Entity vehicle : List.of(friendly, enemy)) {
            vehicle.setDestroyed(true);
            vehicle.setSalvage(false);
            vehicle.setRemovedByWind(true);
            assertEquals(Entity.DMG_NONE, vehicle.getDamageLevel(false));
        }
        if (control) {
            friendly.setArmor(0, Tank.LOC_FRONT);
        }
        enemy.setArmor(3, Tank.LOC_FRONT);

        Game game = new Game();
        game.addPlayer(localPlayer.getId(), localPlayer);
        game.addPlayer(enemyPlayer.getId(), enemyPlayer);
        game.setOutOfGameEntitiesVector(List.of(friendly, enemy));
        ResolveScenarioTracker tracker = new ResolveScenarioTracker(scenario, campaign, control);
        tracker.setClient(client);
        UUID unitId = UUID.fromString(friendly.getExternalIdAsString());
        Entity deployed = createPlayerBlkEntity("Vedette Medium Tank");
        deployed.setExternalIdAsString(unitId.toString());
        Person driver = registerCrewedUnit(tracker, deployed);
        friendly.getCrew().setExternalIdAsString(driver.getId().toString(), 0);
        when(driver.getHits()).thenReturn(2);
        resolveResults(tracker, game, fromMul, directory);

        assertEquals(2, tracker.getWindRemovals().size());
        WindRemoval ours = tracker.getWindRemovals().stream().filter(WindRemoval::isFriendly).findFirst().orElseThrow();
        WindRemoval theirs = tracker.getWindRemovals().stream().filter(r -> !r.isFriendly()).findFirst().orElseThrow();
        UnitStatus status = tracker.getUnitsStatus().get(unitId);
        when(status.getUnit().getSellValue()).thenReturn(Money.zero());
        assertTrue(status.isTotalLoss());
        assertTrue(status.getDesc().contains("Devastated"), status::getDesc);
        assertTrue(status.getDesc(true).contains("Devastated"));
        assertTrue(tracker.getPeopleStatus().get(driver.getId()).isDead());
        assertTrue(tracker.getPotentialSalvage().isEmpty());
        assertTrue(tracker.getOppositionPersonnel().isEmpty());
        assertTrue(tracker.getKillCredits().isEmpty());

        tracker.setWindSurvival(theirs, true);
        assertEquals(3, theirs.getEntity().getArmor(Tank.LOC_FRONT));
        assertFalse(theirs.getEntity().isDestroyed());
        assertTrue(status.isTotalLoss());
        tracker.setWindSurvival(ours, true);
        assertFalse(status.isTotalLoss());
        assertTrue(tracker.isWindRemoval(unitId));
        assertFalse(status.getEntity().isRemovedByWind());
        assertFalse(status.getEntity().isDestroyed());
        assertFalse(status.getEntity().isDoomed());
        assertTrue(status.getEntity().isSalvage());
        assertEquals(IEntityRemovalConditions.REMOVE_UNKNOWN, status.getEntity().getRemovalCondition());
        assertEquals(friendly.getArmor(Tank.LOC_FRONT), status.getEntity().getArmor(Tank.LOC_FRONT));
        assertTrue(status.getDesc().contains(control ? "Crippled" : "Undamaged"), status::getDesc);
        PersonStatus survivor = tracker.getPeopleStatus().get(driver.getId());
        assertFalse(survivor.isDead());
        assertFalse(survivor.isMissing());
        assertEquals(2, survivor.getHits());

        tracker.setWindSurvival(ours, false);
        assertTrue(status.isTotalLoss());
        assertEquals(IEntityRemovalConditions.REMOVE_DEVASTATED, status.getEntity().getRemovalCondition());
        assertTrue(status.getDesc().contains("Devastated"), status::getDesc);
        assertTrue(tracker.getPeopleStatus().get(driver.getId()).isDead());
        tracker.setWindSurvival(theirs, false);
        assertTrue(theirs.getEntity().isDestroyed());
        tracker.setWindSurvival(ours, true);
        assertSame(survivor, tracker.getPeopleStatus().get(driver.getId()));
        assertTrue(tracker.getPotentialSalvage().isEmpty());
        assertTrue(tracker.getOppositionPersonnel().isEmpty());
    }

    private void resolveResults(ResolveScenarioTracker tracker, Game game, boolean fromMul, File directory)
          throws IOException {
        if (fromMul) {
            Client gameClient = mock(Client.class);
            when(gameClient.getGame()).thenReturn(game);
            when(gameClient.playerExists(localPlayer.getId())).thenReturn(true);
            File results = new File(directory, "results.mul");
            saveTo(results, gameClient, localPlayer);
            tracker.unitList = Optional.of(results);
            tracker.processMulFiles();
        } else {
            tracker.setEvent(new GameVictoryEvent(game, game));
            tracker.processGame();
        }
    }

    private Person registerCrewedUnit(ResolveScenarioTracker tracker, Entity entity) {
        Person commander = mockCrewMember("Commander");
        entity.getCrew().setExternalIdAsString(commander.getId().toString(), 0);
        Unit unit = createMockUnit(entity, UUID.fromString(entity.getExternalIdAsString()));
        when(unit.getCommander()).thenReturn(commander);
        when(unit.getCrew()).thenReturn(List.of(commander));
        when(unit.getActiveCrew()).thenAnswer(invocation -> new ArrayList<>(List.of(commander)));
        when(unit.getTotalCrewSize()).thenReturn(1);
        registerUnit(tracker, unit, entity, false);
        return commander;
    }

    @ParameterizedTest
    @CsvSource({ "true, 2, 2", "true, 6, 6", "false, 0, 6" })
    void windDecisionDoesNotApplyVehicleRulesToPilots(boolean wind, int hits, int expectedHits) {
        ResolveScenarioTracker tracker = createTracker();
        Entity mek = createPlayerEntity("Locust LCT-1V");
        Person pilot = registerCrewedUnit(tracker, mek);
        mek.getCrew().setHits(hits, 0);
        mek.setSalvage(false);
        mek.setRemovedByWind(wind);
        when(victoryEvent.getDevastatedEntities()).thenAnswer(invocation -> Collections.enumeration(List.of(mek)));

        tracker.processGame();

        PersonStatus status = tracker.getPeopleStatus().get(pilot.getId());
        assertEquals(expectedHits, status.getHits());
        assertEquals(expectedHits == 6, status.isDead());
        assertEquals(wind, !tracker.getWindRemovals().isEmpty());
        if (wind) {
            tracker.setWindSurvival(tracker.getWindRemovals().iterator().next(), true);
            assertEquals(hits, tracker.getPeopleStatus().get(pilot.getId()).getHits());
        }
    }

    @Test
    void windLossDoesNotReplaceTheEjectedPilotsResult() {
        ResolveScenarioTracker tracker = createTracker();
        Entity mek = createPlayerEntity("Locust LCT-1V");
        Person pilot = registerCrewedUnit(tracker, mek);
        mek.setId(1);
        mek.setSalvage(false);
        mek.setRemovedByWind(true);
        mek.getCrew().setEjected(true);
        EjectedCrew ejection = new EjectedCrew(mek);
        ejection.setId(2);
        ejection.setExternalIdAsString(UUID.randomUUID().toString());
        ejection.setCrew(createPlayerEntity("Locust LCT-1V").getCrew());
        ejection.getCrew().setExternalIdAsString(pilot.getId().toString(), 0);
        ejection.getCrew().setHits(3, 0);
        when(victoryEvent.getEntities()).thenAnswer(invocation -> Collections.enumeration(List.of(ejection)));
        when(victoryEvent.getDevastatedEntities()).thenAnswer(invocation -> Collections.enumeration(List.of(mek)));

        tracker.processGame();

        assertEquals(3, tracker.getPeopleStatus().get(pilot.getId()).getHits());
        tracker.setWindSurvival(tracker.getWindRemovals().iterator().next(), true);
        assertEquals(3, tracker.getPeopleStatus().get(pilot.getId()).getHits());
    }

    @ParameterizedTest
    @CsvSource({ "false, true", "false, false", "true, true", "true, false" })
    void escapeesHaveTheirOwnWindOutcome(boolean fromMul, boolean pod, @TempDir File directory) throws IOException {
        ResolveScenarioTracker tracker = createTracker();
        Tank tank = (Tank) createPlayerBlkEntity("Vedette Medium Tank");
        Person driver = registerCrewedUnit(tracker, tank);
        tank.setId(1);
        tank.getCrew().setEjected(true);
        EjectedCrew crew = pod ? new CombatVehicleEscapePod(tank, new Coords(1, 1)) : new EjectedCrew(tank);
        crew.setId(2);
        for (Entity entity : List.of(tank, crew)) {
            entity.setDestroyed(true);
            entity.setSalvage(false);
            entity.setRemovedByWind(true);
        }
        Game game = new Game();
        game.addPlayer(localPlayer.getId(), localPlayer);
        game.setOutOfGameEntitiesVector(List.of(tank, crew));
        resolveResults(tracker, game, fromMul, directory);

        assertEquals(2, tracker.getWindRemovals().size());
        assertTrue(tracker.getWindRemovals().stream().allMatch(WindRemoval::isFriendly));
        WindRemoval vehicle = tracker.getWindRemovals().stream()
                                    .filter(r -> r.getEntity() instanceof Tank).findFirst().orElseThrow();
        WindRemoval escapees = tracker.getWindRemovals().stream()
                                     .filter(r -> r.getEntity() instanceof EjectedCrew).findFirst().orElseThrow();
        assertEquals(pod, escapees.getEntity() instanceof CombatVehicleEscapePod);
        tracker.setWindSurvival(vehicle, true);
        assertTrue(tracker.getPeopleStatus().get(driver.getId()).isDead());
        tracker.setWindSurvival(escapees, true);
        tracker.setWindSurvival(vehicle, false);
        assertFalse(tracker.getPeopleStatus().get(driver.getId()).isDead());
        assertTrue(tracker.getPotentialSalvage().isEmpty());
        assertTrue(tracker.getOppositionPersonnel().isEmpty());
    }

    @Test
    void totalLossAloneDoesNotReplacePhysicalDamage() {
        Entity tank = createPlayerBlkEntity("Vedette Medium Tank");
        UnitStatus status = new UnitStatus(createMockUnit(tank, UUID.fromString(tank.getExternalIdAsString())));
        status.setTotalLoss(true);
        assertTrue(status.getDesc().contains("Undamaged"), status::getDesc);

        tank.setRemovalCondition(IEntityRemovalConditions.REMOVE_SALVAGEABLE);
        tank.setDestroyed(true);
        tank.setArmor(0, Tank.LOC_FRONT);
        assertTrue(status.getDesc().contains("Crippled"), status::getDesc);
    }

    @ParameterizedTest
    @CsvSource({ "true, true", "true, false", "false, true", "false, false" })
    void savedWindResultsRecognizeAlliedRidesAndEscapees(boolean playerControlled, boolean crewFirst,
          @TempDir File directory) throws IOException {
        Tank ally = (Tank) createPlayerBlkEntity("Vedette Medium Tank");
        ally.setId(1);
        ally.getCrew().setEjected(true);
        EjectedCrew crew = playerControlled ? new EjectedCrew(ally)
                                 : new CombatVehicleEscapePod(ally, new Coords(1, 1));
        crew.setId(2);
        Entity enemy = createEnemyEntity("Locust LCT-1V");
        enemy.setId(3);
        for (Entity entity : List.of(ally, crew, enemy)) {
            entity.setDestroyed(true);
            entity.setSalvage(false);
            entity.setRemovedByWind(true);
        }
        AtBScenario battle = mock(AtBScenario.class);
        Formation formation = scenario.getForces(campaign);
        when(battle.getForces(campaign)).thenReturn(formation);
        when(battle.getAlliesPlayer()).thenReturn(playerControlled ? List.of(ally) : List.of());
        BotForce bot = mock(BotForce.class);
        when(bot.getTeam()).thenReturn(playerControlled ? 2 : 1);
        when(bot.getFullEntityList(campaign)).thenReturn(List.of(playerControlled ? enemy : ally));
        when(battle.getBotForces()).thenReturn(List.of(bot));
        ResolveScenarioTracker tracker = new ResolveScenarioTracker(battle, campaign, true);
        Game game = new Game();
        game.addPlayer(localPlayer.getId(), localPlayer);
        game.addPlayer(enemyPlayer.getId(), enemyPlayer);
        game.setOutOfGameEntitiesVector(crewFirst ? List.of(crew, ally, enemy) : List.of(ally, crew, enemy));

        resolveResults(tracker, game, true, directory);

        assertEquals(3, tracker.getWindRemovals().size());
        for (WindRemoval removal : tracker.getWindRemovals()) {
            assertEquals(!enemy.getExternalIdAsString().equals(removal.getEntity().getExternalIdAsString()),
                  removal.isFriendly(), removal.getEntity()::getDisplayName);
        }
        assertTrue(tracker.unitsStatus.containsKey(UUID.fromString(ally.getExternalIdAsString())));
    }

    @ParameterizedTest
    @CsvSource({ "true, true", "true, false", "false, false" })
    void escapeCraftRulingRefreshesEvacuatedPersonnel(boolean shipSwept, boolean shipFirst) {
        ResolveScenarioTracker tracker = createTracker();
        Dropship ship = new Dropship();
        ship.setId(1);
        ship.setOwner(localPlayer);
        ship.setCrew(new Crew(megamek.common.units.CrewType.CREW));
        ship.getCrew().setEjected(true);
        ship.setDestroyed(true);
        ship.setSalvage(false);
        ship.setRemovedByWind(shipSwept);
        EscapePods pods = new EscapePods(ship, 1, true);
        pods.setId(2);
        pods.setOwner(localPlayer);
        pods.setDestroyed(true);
        pods.setSalvage(false);
        pods.setRemovedByWind(true);
        pods.addNOtherCrew(ship.getExternalIdAsString(), 2);
        pods.addPassengers(ship.getExternalIdAsString(), 2);
        ship.addEscapeCraft(pods.getExternalIdAsString());
        Unit unit = createBlobCrewUnit(ship, PersonnelRole.VESSEL_CREW, 2, 2);
        registerUnit(tracker, unit, ship, true);
        Entity cargo = createPlayerEntity("Locust LCT-1V");
        cargo.setId(3);
        cargo.setTransportId(ship.getId());
        cargo.setDestroyed(true);
        UUID cargoId = UUID.fromString(cargo.getExternalIdAsString());
        Unit transported = createMockUnit(cargo, cargoId);
        Person passenger = mockCrewMember("Passenger");
        when(transported.getActiveCrew()).thenAnswer(invocation -> new ArrayList<>(List.of(passenger)));
        when(campaign.getUnit(cargoId)).thenReturn(transported);
        registerUnit(tracker, transported, cargo, true);
        when(victoryEvent.getGraveyardEntities()).thenAnswer(invocation -> Collections.enumeration(List.of(cargo)));
        when(victoryEvent.getDevastatedEntities())
              .thenAnswer(invocation -> Collections.enumeration(List.of(ship, pods)));

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.getFullCrewSize(ship)).thenReturn(2);
            tracker.processGame();
            WindRemoval rescue = tracker.getWindRemovals().stream()
                                       .filter(r -> r.getEntity() == pods).findFirst().orElseThrow();
            PersonStatus lost = tracker.getPeopleStatus().get(passenger.getId());
            assertTrue(lost.isDead());
            verifyNoTempCrewLost(unit);
            if (shipSwept) {
                WindRemoval hull = tracker.getWindRemovals().stream()
                                         .filter(r -> r.getEntity() == ship).findFirst().orElseThrow();
                tracker.setWindSurvival(shipFirst ? hull : rescue, true);
                tracker.setWindSurvival(shipFirst ? rescue : hull, true);
                assertFalse(tracker.getPeopleStatus().get(passenger.getId()).isDead());
                tracker.setWindSurvival(hull, false);
            } else {
                tracker.setWindSurvival(rescue, true);
            }
            PersonStatus rescued = tracker.getPeopleStatus().get(passenger.getId());
            assertFalse(rescued.isDead());
            tracker.setWindSurvival(rescue, false);
            assertSame(lost, tracker.getPeopleStatus().get(passenger.getId()));
            tracker.setWindSurvival(rescue, true);
            assertSame(rescued, tracker.getPeopleStatus().get(passenger.getId()));
            verifyNoTempCrewLost(unit);
            if (shipFirst) {
                tracker.setWindSurvival(rescue, false);
            }
            tracker.applyWindCrewLosses();
            if (shipFirst) {
                verify(campaign).decreaseTempCrewPool(PersonnelRole.VESSEL_CREW, 2);
            } else {
                verifyNoTempCrewLost(unit);
            }
        }
    }

    /**
     * Verifies that an enemy EjectedCrew in the devastated list is routed to enemyEjections and NOT added to
     * devastatedEnemyUnits, matching the graveyard handling pattern.
     */
    @Test
    void processGameAddsDevastatedEnemyEjectedCrewToEnemyEjections() {
        Entity originalRide = createEnemyEntity("Locust LCT-1V");
        EjectedCrew ejectedCrew = new EjectedCrew(originalRide);
        ejectedCrew.setOwner(enemyPlayer);
        UUID ejectedId = UUID.randomUUID();
        ejectedCrew.setExternalIdAsString(ejectedId.toString());
        ejectedCrew.getCrew().setExternalIdAsString(ejectedId.toString(), 0);
        ejectedCrew.setCamouflage(new Camouflage());

        // Every call gets a fresh enumeration, as the real results do; the tracker reads this list more than once
        when(victoryEvent.getDevastatedEntities())
              .thenAnswer(invocation -> Collections.enumeration(List.of(ejectedCrew)));

        ResolveScenarioTracker tracker = createTracker();
        tracker.processGame();

        assertTrue(tracker.enemyEjections.containsKey(ejectedId),
              "Ejected enemy crew from devastated unit should be in enemyEjections");
        assertTrue(tracker.devastatedEnemyUnits.isEmpty(),
              "EjectedCrew should not appear in devastatedEnemyUnits");
    }

    /**
     * Creates a player entity with a unique external ID and crew, assigned to the local player.
     */
    private Entity createPlayerEntity(String unitName) {
        Entity entity = getEntityForUnitTesting(unitName, false);
        if (entity == null) {
            throw new IllegalStateException("Failed to load test entity: " + unitName);
        }
        entity.setOwner(localPlayer);
        UUID entityId = UUID.randomUUID();
        entity.setExternalIdAsString(entityId.toString());
        entity.setCamouflage(new Camouflage());

        // Ensure the crew has a valid external ID so crew recovery can be tested
        if (entity.getCrew() != null) {
            entity.getCrew().setExternalIdAsString(UUID.randomUUID().toString(), 0);
        }
        return entity;
    }

    /**
     * Creates a mock {@link Unit} wrapping the given entity with a specific ID.
     */
    private Unit createMockUnit(Entity entity, UUID unitId) {
        Unit unit = mock(Unit.class);
        when(unit.getId()).thenReturn(unitId);
        when(unit.getEntity()).thenReturn(entity);
        when(unit.getName()).thenReturn(entity.getDisplayName());
        when(unit.getActiveCrew()).thenReturn(new ArrayList<>());
        when(unit.getCrew()).thenReturn(new ArrayList<>());
        return unit;
    }

    /**
     * Verifies that a player unit deployed by MekHQ but never present in game results (e.g., rejected by the server as
     * an illegal design) is recovered rather than treated as a total loss. This is the fix for GitHub issue #6606.
     *
     * @see <a href="https://github.com/MegaMek/mekhq/issues/6606">GitHub issue #6606</a>
     */
    @Test
    void processGameRecoversDeployedUnitNotInResults() {
        Entity playerEntity = createPlayerEntity("Locust LCT-1V");
        UUID unitId = UUID.fromString(playerEntity.getExternalIdAsString());
        Unit unit = createMockUnit(playerEntity, unitId);

        ResolveScenarioTracker tracker = createTracker();

        // Simulate the state the constructor creates: unit is deployed but assumed lost
        tracker.units.add(unit);
        ResolveScenarioTracker.UnitStatus status = new ResolveScenarioTracker.UnitStatus(unit);
        tracker.unitsStatus.put(unitId, status);

        // Precondition: UnitStatus defaults to total loss
        assertTrue(status.isTotalLoss(), "UnitStatus should default to total loss");

        // The unit does NOT appear in any victory event enumeration (all are empty),
        // so entities map will remain empty after processGame
        tracker.processGame();

        // The safety net should have recovered the unit
        assertFalse(status.isTotalLoss(),
              "Unit should not be a total loss when it never appeared in game results");

        // Crew should be tracked as alive
        UUID crewId = UUID.fromString(playerEntity.getCrew().getExternalIdAsString());
        assertTrue(tracker.pilots.containsKey(crewId),
              "Crew of recovered unit should be tracked in pilots map");
    }

    /**
     * Verifies that a player unit which DID appear in results is NOT double-processed by the safety-net recovery
     * logic.
     */
    @Test
    void processGameDoesNotRecoverUnitFoundInResults() {
        Entity playerEntity = createPlayerEntity("Locust LCT-1V");
        UUID unitId = UUID.fromString(playerEntity.getExternalIdAsString());
        Unit unit = createMockUnit(playerEntity, unitId);

        // Make the entity appear in the devastated list — it IS in results, genuinely destroyed
        playerEntity.setRemovalCondition(IEntityRemovalConditions.REMOVE_DEVASTATED);

        // Every call gets a fresh enumeration, as the real results do; the tracker reads this list more than once
        when(victoryEvent.getDevastatedEntities())
              .thenAnswer(invocation -> Collections.enumeration(List.of(playerEntity)));

        ResolveScenarioTracker tracker = createTracker();
        tracker.units.add(unit);
        ResolveScenarioTracker.UnitStatus status = new ResolveScenarioTracker.UnitStatus(unit);
        tracker.unitsStatus.put(unitId, status);

        tracker.processGame();

        // The entity was found in devastated results, so it should be marked as a total loss
        assertTrue(status.isTotalLoss(),
              "Unit that appeared in devastated results should remain a total loss");
    }

    /**
     * Creates a mock crew member with a unique ID.
     */
    private Person mockCrewMember(String fullName) {
        Person person = mock(Person.class);
        when(person.getId()).thenReturn(UUID.randomUUID());
        when(person.getFullName()).thenReturn(fullName);
        return person;
    }

    /**
     * Sets up a unit credited with a single kill, and returns it.
     */
    private Unit unitCreditedWithAKill(ResolveScenarioTracker tracker, List<Person> activeCrew) {
        Entity playerEntity = createPlayerEntity("Locust LCT-1V");
        UUID unitId = UUID.fromString(playerEntity.getExternalIdAsString());
        Unit unit = createMockUnit(playerEntity, unitId);
        when(unit.getFormationId()).thenReturn(1);
        when(unit.getActiveCrew()).thenReturn(activeCrew);

        tracker.units.add(unit);
        tracker.killCredits.add(new KillCredit(1, "Atlas AS7-D", unitId.toString()));
        return unit;
    }

    /**
     * A unit scores a kill once, not once per crew member. Multi-crew units used to record the same destroyed unit in
     * their history for every named crew member aboard.
     */
    @Test
    void assignKillsRecordsOneUnitHistoryEntryForAMultiCrewUnit() {
        ResolveScenarioTracker tracker = createTracker();
        Person commander = mockCrewMember("Natasha Kerensky");
        Unit unit = unitCreditedWithAKill(tracker,
              List.of(commander, mockCrewMember("Joanna Fetladral"), mockCrewMember("Nikolai Malthus")));
        when(unit.getCommander()).thenReturn(commander);

        tracker.assignKills();

        verify(unit, times(1)).addKillLogEntry(any());
    }

    /**
     * A unit run entirely by temporary (blob) crew still scored the kill, so it still records one. Its history used to
     * be empty, because the entry was written from inside the loop over named crew.
     */
    @Test
    void assignKillsRecordsAUnitHistoryEntryForAUnitWithoutNamedCrew() {
        ResolveScenarioTracker tracker = createTracker();
        Unit unit = unitCreditedWithAKill(tracker, List.of());

        tracker.assignKills();

        verify(unit, times(1)).addKillLogEntry(any());
    }

    /**
     * Two enemies can share a display name. Each is still its own kill, for its own killer (issue #2412).
     */
    @ParameterizedTest(name = "Enemies with the same name (MUL: {0})")
    @ValueSource(booleans = { false, true })
    void enemiesWithTheSameNameAreSeparateKills(boolean fromMul, @TempDir File directory) throws IOException {
        ResolveScenarioTracker tracker = createTracker();
        Game game = new Game();
        game.addPlayer(localPlayer.getId(), localPlayer);
        game.addPlayer(enemyPlayer.getId(), enemyPlayer);
        Entity alpha = createPlayerEntity("Locust LCT-1V");
        Entity bravo = createPlayerEntity("Locust LCT-1V");
        Person alphaPilot = registerCrewedUnit(tracker, alpha);
        Person bravoPilot = registerCrewedUnit(tracker, bravo);
        Entity wreck = createEnemyEntity("Locust LCT-1V");
        Entity devastated = createEnemyEntity("Locust LCT-1V");
        int id = 1;
        for (Entity entity : List.of(alpha, bravo, wreck, devastated)) {
            entity.setId(id++);
        }
        game.addEntity(alpha);
        game.addEntity(bravo);
        alpha.addKill(wreck);
        bravo.addKill(devastated);
        wreck.setRemovalCondition(IEntityRemovalConditions.REMOVE_SALVAGEABLE);
        devastated.setRemovalCondition(IEntityRemovalConditions.REMOVE_DEVASTATED);
        game.setOutOfGameEntitiesVector(List.of(wreck, devastated));

        resolveResults(tracker, game, fromMul, directory);

        String name = wreck.getDisplayName();
        assertEquals(name, devastated.getDisplayName());
        KillCredit alphaKill = new KillCredit(wreck.getId(), name, alpha.getExternalIdAsString());
        KillCredit bravoKill = new KillCredit(devastated.getId(), name, bravo.getExternalIdAsString());
        assertEquals(Set.of(alphaKill, bravoKill), Set.copyOf(tracker.getKillCredits()));

        tracker.assignKills();
        for (Person pilot : List.of(alphaPilot, bravoPilot)) {
            assertEquals(List.of(name),
                  tracker.getPeopleStatus().get(pilot.getId()).getKills().stream().map(Kill::getWhatKilled).toList());
        }

        tracker.setKiller(alphaKill, null);
        assertEquals(Set.of(new KillCredit(wreck.getId(), name, MULParser.VALUE_NONE), bravoKill),
              Set.copyOf(tracker.getKillCredits()));
    }

    @ParameterizedTest
    @ValueSource(strings = { "Lance", "Company" })
    void formationAwardsCountEachVictimOnceAcrossTheCrew(String size) throws Exception {
        AbstractContract mission = mock(AbstractContract.class);
        UUID missionId = UUID.randomUUID();
        when(mission.getId()).thenReturn(missionId);
        when(scenario.getMissionId()).thenReturn(missionId);
        when(scenario.getId()).thenReturn(7);
        when(campaign.getContract(missionId)).thenReturn(mission);
        ResolveScenarioTracker tracker = createTracker();
        Person driver = mockCrewMember("Driver");
        Person gunner = mockCrewMember("Gunner");
        Unit unit = unitCreditedWithAKill(tracker, List.of(driver, gunner));
        tracker.killCredits.add(new KillCredit(0, "Atlas AS7-D", unit.getId().toString()));
        for (Person person : List.of(driver, gunner)) {
            tracker.peopleStatus.put(person.getId(),
                  new PersonStatus(person.getFullName(), unit.getName(), 0, person.getId()));
        }
        tracker.assignKills();

        // A lance award walks the formation tree; a company award totals the whole smaller force.
        Formation lance = mock(Formation.class);
        when(lance.getId()).thenReturn(1);
        when(lance.getFormationLevel()).thenReturn(FormationLevel.LANCE);
        when(campaign.getPlayerForce().getFormation(0)).thenReturn(lance);
        when(campaign.getPlayerForce().getFormation(1)).thenReturn(lance);
        UUID pilotId = driver.getId();
        when(campaign.getPlayerForce().getHumanResources().getPerson(pilotId).getUnit()).thenReturn(unit);
        Award two = formationAward(size, 2);
        Award three = formationAward(size, 3);
        List<Kill> credits = new ArrayList<>();
        List<Kill> reloaded = new ArrayList<>();
        for (PersonStatus status : tracker.peopleStatus.values()) {
            assertEquals(List.of("Atlas AS7-D", "Atlas AS7-D"),
                  status.getKills().stream().map(Kill::getWhatKilled).toList());
            for (Kill kill : status.getKills()) {
                credits.add(kill);
                reloaded.add(reloadKill(kill));
            }
        }
        List<Award> thresholds = List.of(two, three);
        for (List<Kill> kills : List.of(credits, reloaded)) {
            List<Kill> personalKills = kills.stream().filter(kill -> pilotId.equals(kill.getPilotId())).toList();
            when(campaign.getKillsFor(pilotId)).thenReturn(personalKills);
            var awards = KillAwards.KillAwardProcessor(campaign, mission, pilotId, thresholds, Map.of(1, kills));
            assertEquals(Map.of(0, List.of(pilotId, two, true)), awards);
        }

        Kill nextBattle = reloaded.getFirst().clone();
        assertEquals(reloaded.getFirst().getAwardIdentifier(), nextBattle.getAwardIdentifier());
        nextBattle.setScenarioId(nextBattle.getScenarioId() + 1);
        assertNotEquals(reloaded.getFirst().getAwardIdentifier(), nextBattle.getAwardIdentifier());
    }

    private static Award formationAward(String size, int kills) {
        return new Award("Kills " + kills, "test", "", "", List.of(), List.of(), List.of(), 0, 0, false, kills,
              "Kill", size, "Mission", 0);
    }

    @Test
    void manualAndLegacyKillsStillUseNamesForAwards() throws Exception {
        Kill manual = new Kill(UUID.randomUUID(), "Panther", "Griffin", campaign.getLocalDate(), null, 0, -1, -1);
        Kill loaded = reloadKill(manual);
        loaded.setPilotId(UUID.randomUUID());
        assertEquals(manual.getAwardIdentifier(), loaded.getAwardIdentifier());
        loaded.setWhatKilled("Panther #2");
        assertNotEquals(manual.getAwardIdentifier(), loaded.getAwardIdentifier());
    }

    private static Kill reloadKill(Kill kill) throws Exception {
        StringWriter xml = new StringWriter();
        kill.writeToXML(new PrintWriter(xml), 0);
        var document = MMXMLUtility.newSafeDocumentBuilder().parse(new InputSource(new StringReader(xml.toString())));
        Kill loaded = Kill.generateInstanceFromXML(document.getDocumentElement(), MHQConstants.VERSION);
        assertEquals(kill.getWhatKilled(), loaded.getWhatKilled());
        assertEquals(kill.getAwardIdentifier(), loaded.getAwardIdentifier());
        return loaded;
    }

    // region Blob (temporary) crew casualties

    /**
     * Loads a test entity from a BLK file (infantry, vehicles) and prepares it as a player unit with a valid external
     * ID and crew ID.
     */
    private Entity createPlayerBlkEntity(String unitName) {
        Entity entity = getEntityForUnitTesting(unitName, true);
        if (entity == null) {
            throw new IllegalStateException("Failed to load test entity: " + unitName);
        }
        entity.setOwner(localPlayer);
        entity.setExternalIdAsString(UUID.randomUUID().toString());
        entity.setCamouflage(new Camouflage());
        if (entity.getCrew() != null) {
            entity.getCrew().setExternalIdAsString(UUID.randomUUID().toString(), 0);
        }
        return entity;
    }

    /**
     * Creates a mock {@link Unit} wrapping the given entity with no named crew but the supplied number of temp (blob)
     * crew of a single role.
     */
    private Unit createBlobCrewUnit(Entity entity, PersonnelRole tempRole, int tempCount, int totalCrewSize) {
        UUID unitId = UUID.fromString(entity.getExternalIdAsString());
        Unit unit = mock(Unit.class);
        when(unit.getId()).thenReturn(unitId);
        when(unit.getEntity()).thenReturn(entity);
        // Use a literal rather than entity.getDisplayName(): calling a method on the (possibly mocked) entity while
        // this stubbing is open trips Mockito's unfinished-stubbing detection.
        when(unit.getName()).thenReturn("Blob Crew Test Unit");
        when(unit.getActiveCrew()).thenReturn(new ArrayList<>());
        when(unit.getCrew()).thenReturn(new ArrayList<>());
        when(unit.getTotalCrewSize()).thenReturn(totalCrewSize);
        when(unit.getTotalTempCrew()).thenReturn(tempCount);
        when(unit.getTempCrewByPersonnelRole(tempRole)).thenReturn(tempCount);
        return unit;
    }

    /**
     * Registers a unit with the tracker, forcing its post-battle entity and total-loss state.
     */
    private void registerUnit(ResolveScenarioTracker tracker, Unit unit, Entity entity, boolean totalLoss) {
        tracker.units.add(unit);
        ResolveScenarioTracker.UnitStatus status = new ResolveScenarioTracker.UnitStatus(unit);
        status.assignFoundEntity(entity, totalLoss);
        tracker.unitsStatus.put(unit.getId(), status);
    }

    /**
     * A wiped-out infantry platoon (for example a field gun) crewed almost entirely by temp crew used to process only
     * one casualty per named crew member, leaving the rest of the platoon untouched. Every casualty must now fall on
     * the temp crew, and each loss must be removed from the campaign pool so it is permanent.
     */
    @Test
    void checkStatusOfPersonnelDrainsAllTempCrewWhenInfantryIsWipedOut() {
        Entity infantry = createPlayerBlkEntity("Foot Platoon (DCMS) (MG 2620+)");
        int tempCrew = 10;
        Unit unit = createBlobCrewUnit(infantry, PersonnelRole.SOLDIER, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, infantry, true);

        tracker.checkStatusOfPersonnel();

        verify(campaign).decreaseTempCrewPool(PersonnelRole.SOLDIER, tempCrew);
        verify(unit).setTempCrew(PersonnelRole.SOLDIER, 0);
    }

    /**
     * A destroyed vehicle crewed by temp crew now kills them: each temp crew member rolls to survive on the same odds
     * as named vehicle crew (2d6 >= 7 survives). Here the roll is lethal, so all of them die and are removed from the
     * campaign pool.
     */
    @Test
    void checkStatusOfPersonnelKillsVehicleTempCrewWhenCrewIsLostAndRollIsLethal() {
        Entity tank = createPlayerBlkEntity("Prime Mover");
        int tempCrew = 5;
        Unit unit = createBlobCrewUnit(tank, PersonnelRole.VEHICLE_CREW_GROUND, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, tank, true);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.d6(2)).thenReturn(2); // < 7: killed
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        verify(campaign).decreaseTempCrewPool(PersonnelRole.VEHICLE_CREW_GROUND, tempCrew);
    }

    /**
     * Same destroyed vehicle, but the survival rolls are non-lethal: the temp crew survive, so nothing is removed from
     * the campaign pool.
     */
    @Test
    void checkStatusOfPersonnelSparesVehicleTempCrewWhenCrewIsLostButRollSurvives() {
        Entity tank = createPlayerBlkEntity("Prime Mover");
        int tempCrew = 5;
        Unit unit = createBlobCrewUnit(tank, PersonnelRole.VEHICLE_CREW_GROUND, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, tank, true);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.d6(2)).thenReturn(12); // >= 7: survives
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        verify(campaign, never()).decreaseTempCrewPool(any(PersonnelRole.class), anyInt());
    }

    /**
     * A vehicle that survives the battle with its named crew intact does not endanger its temp crew.
     */
    @Test
    void checkStatusOfPersonnelSparesVehicleTempCrewWhenVehicleSurvivesWithItsCrew() {
        Entity tank = createPlayerBlkEntity("Prime Mover");
        int tempCrew = 5;
        Unit unit = createBlobCrewUnit(tank, PersonnelRole.VEHICLE_CREW_GROUND, tempCrew, tempCrew + 1);
        Person commander = mockCrewMember("Driver");
        when(unit.getCommander()).thenReturn(commander);

        ResolveScenarioTracker tracker = createTracker();
        // A recovered crew means the vehicle was not lost.
        tracker.pilots.put(commander.getId(), tank.getCrew());
        registerUnit(tracker, unit, tank, false);

        tracker.checkStatusOfPersonnel();

        verify(campaign, never()).decreaseTempCrewPool(any(PersonnelRole.class), anyInt());
    }

    @Test
    void windDecisionDefersTemporaryCrewLossesUntilResolution() {
        Entity tank = createPlayerBlkEntity("Prime Mover");
        tank.setSalvage(false);
        tank.setRemovedByWind(true);
        Unit unit = createBlobCrewUnit(tank, PersonnelRole.VEHICLE_CREW_GROUND, 4, 5);
        Person commander = mockCrewMember("Driver");
        when(unit.getCommander()).thenReturn(commander);
        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, tank, true);
        when(victoryEvent.getDevastatedEntities()).thenAnswer(invocation -> Collections.enumeration(List.of(tank)));
        tracker.processGame();
        WindRemoval removal = tracker.getWindRemovals().iterator().next();
        tracker.setWindSurvival(removal, true);
        tracker.setWindSurvival(removal, false);
        verifyNoTempCrewLost(unit);
        tracker.applyWindCrewLosses();
        verify(campaign).decreaseTempCrewPool(PersonnelRole.VEHICLE_CREW_GROUND, 4);
        verify(unit).setTempCrew(PersonnelRole.VEHICLE_CREW_GROUND, 0);
    }

    /**
     * A vehicle that survives as a total unit but whose hull is breached (a non-turret, non-body location reduced to
     * zero internal structure) has lost its crew compartment, so its temp crew are at risk even though it was not a
     * total loss and its named crew were recovered.
     */
    @Test
    void checkStatusOfPersonnelKillsVehicleTempCrewWhenHullIsBreached() {
        Entity tank = createPlayerBlkEntity("Prime Mover");
        breachFirstCrewLocation(tank);
        int tempCrew = 4;
        Unit unit = createBlobCrewUnit(tank, PersonnelRole.VEHICLE_CREW_GROUND, tempCrew, tempCrew + 1);
        Person commander = mockCrewMember("Driver");
        when(unit.getCommander()).thenReturn(commander);

        ResolveScenarioTracker tracker = createTracker();
        tracker.pilots.put(commander.getId(), tank.getCrew());
        registerUnit(tracker, unit, tank, false);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.d6(2)).thenReturn(2); // < 7: killed
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        verify(campaign).decreaseTempCrewPool(PersonnelRole.VEHICLE_CREW_GROUND, tempCrew);
    }

    /**
     * Reduces the first non-turret, non-body location of a vehicle to zero internal structure, matching the "hull
     * breach" criteria used by the resolution logic.
     */
    private void breachFirstCrewLocation(Entity tank) {
        for (int loc = 0; loc < tank.locations(); loc++) {
            if ((loc == Tank.LOC_TURRET) || (loc == Tank.LOC_TURRET_2) || (loc == Tank.LOC_BODY)) {
                continue;
            }
            tank.setInternal(0, loc);
            return;
        }
    }

    /**
     * A destroyed large craft (DropShip, JumpShip, WarShip, Small Craft) computes casualties from crew hits, which can
     * far exceed the number of named crew. The overflow must fall on the temp (blob) vessel crew rather than being
     * dropped, and each loss must leave the campaign pool.
     */
    @Test
    void checkStatusOfPersonnelDrainsLargeCraftTempCrewBeyondNamedCrew() {
        SmallCraft smallCraft = mock(SmallCraft.class);
        Crew crew = mock(Crew.class); // isEjected() and getHits() default to false/0
        when(smallCraft.getCrew()).thenReturn(crew);
        when(smallCraft.isDestroyed()).thenReturn(true);
        when(smallCraft.getFullChassis()).thenReturn("Test");
        when(smallCraft.getModel()).thenReturn("Craft");
        when(smallCraft.getExternalIdAsString()).thenReturn(UUID.randomUUID().toString());

        int fullCrewSize = 8;
        int tempCrew = 20;
        Unit unit = createBlobCrewUnit(smallCraft, PersonnelRole.VESSEL_CREW, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, smallCraft, true);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.getFullCrewSize(smallCraft)).thenReturn(fullCrewSize);
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        verify(campaign).decreaseTempCrewPool(PersonnelRole.VESSEL_CREW, fullCrewSize);
    }

    /**
     * Places the scenario in a contract that uses the {@code SIMULATED_DAMAGE} special rule, under which no one
     * actually dies.
     */
    private void useSimulatedDamage() {
        AbstractContract contract = mock(AbstractContract.class);
        when(contract.usesSpecialRule(SIMULATED_DAMAGE)).thenReturn(true);
        when(campaign.getContract(any())).thenReturn(contract);
    }

    /**
     * Verifies that neither the unit's temp crew nor the campaign temp crew pool lost anyone.
     */
    private void verifyNoTempCrewLost(Unit unit) {
        verify(unit, never()).setTempCrew(any(PersonnelRole.class), anyInt());
        verify(campaign, never()).decreaseTempCrewPool(any(PersonnelRole.class), anyInt());
    }

    /**
     * A wiped-out infantry platoon in a simulated battle keeps all its temp crew, both on the unit and in the
     * campaign pool.
     */
    @Test
    void checkStatusOfPersonnelSparesInfantryTempCrewUnderSimulatedDamage() {
        useSimulatedDamage();
        Entity infantry = createPlayerBlkEntity("Foot Platoon (DCMS) (MG 2620+)");
        int tempCrew = 10;
        Unit unit = createBlobCrewUnit(infantry, PersonnelRole.SOLDIER, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, infantry, true);

        tracker.checkStatusOfPersonnel();

        verifyNoTempCrewLost(unit);
    }

    /**
     * A destroyed vehicle in a simulated battle keeps its temp crew even when every survival roll is lethal.
     */
    @Test
    void checkStatusOfPersonnelSparesVehicleTempCrewUnderSimulatedDamage() {
        useSimulatedDamage();
        Entity tank = createPlayerBlkEntity("Prime Mover");
        int tempCrew = 5;
        Unit unit = createBlobCrewUnit(tank, PersonnelRole.VEHICLE_CREW_GROUND, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, tank, true);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.d6(2)).thenReturn(2); // < 7: killed, were the battle real
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        verifyNoTempCrewLost(unit);
    }

    /**
     * A destroyed large craft in a simulated battle keeps its temp vessel crew, however many crew hits it took.
     */
    @Test
    void checkStatusOfPersonnelSparesLargeCraftTempCrewUnderSimulatedDamage() {
        useSimulatedDamage();
        SmallCraft smallCraft = mock(SmallCraft.class);
        Crew crew = mock(Crew.class);
        when(smallCraft.getCrew()).thenReturn(crew);
        when(smallCraft.isDestroyed()).thenReturn(true);
        when(smallCraft.getFullChassis()).thenReturn("Test");
        when(smallCraft.getModel()).thenReturn("Craft");
        when(smallCraft.getExternalIdAsString()).thenReturn(UUID.randomUUID().toString());

        int tempCrew = 20;
        Unit unit = createBlobCrewUnit(smallCraft, PersonnelRole.VESSEL_CREW, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, smallCraft, true);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.getFullCrewSize(smallCraft)).thenReturn(8);
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        verifyNoTempCrewLost(unit);
    }

    /**
     * Temp crew killed in ordinary combat earn death benefits: each is paid their role's base salary times the
     * enlisted payout rate, debited as a single transaction and reported.
     */
    @Test
    void processTempCrewDeathPayoutsPaysForTempCrewKilledInCombat() {
        Entity infantry = createPlayerBlkEntity("Foot Platoon (DCMS) (MG 2620+)");
        int tempCrew = 10;
        Unit unit = createBlobCrewUnit(infantry, PersonnelRole.SOLDIER, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, infantry, true);

        tracker.checkStatusOfPersonnel();
        tracker.processTempCrewDeathPayouts();

        CampaignOptions options = campaign.getCampaignOptions();
        Money expectedPayout = options.get(CampaignOption.ROLE_BASE_SALARIES)[PersonnelRole.SOLDIER.ordinal()]
                                     .multipliedBy(options.get(CampaignOption.PAYOUT_RATE_ENLISTED))
                                     .multipliedBy(tempCrew);
        Finances finances = campaign.getPlayerForce().getFinances();
        verify(finances).debit(eq(TransactionType.SALARIES), any(), eq(expectedPayout), anyString());
        verify(campaign).addReport(eq(DailyReportType.PERSONNEL), anyString());
    }

    /**
     * No one dies in a simulated battle, so temp crew "killed" in one earn no death benefits: nothing is debited and
     * nothing is reported.
     */
    @Test
    void processTempCrewDeathPayoutsPaysNothingUnderSimulatedDamage() {
        useSimulatedDamage();
        Entity infantry = createPlayerBlkEntity("Foot Platoon (DCMS) (MG 2620+)");
        int tempCrew = 10;
        Unit unit = createBlobCrewUnit(infantry, PersonnelRole.SOLDIER, tempCrew, tempCrew);

        ResolveScenarioTracker tracker = createTracker();
        registerUnit(tracker, unit, infantry, true);

        tracker.checkStatusOfPersonnel();
        tracker.processTempCrewDeathPayouts();

        Finances finances = campaign.getPlayerForce().getFinances();
        verify(finances, never()).debit(any(), any(), any(), anyString());
        verify(campaign, never()).addReport(eq(DailyReportType.PERSONNEL), anyString());
    }

    // endregion Blob (temporary) crew casualties

    // region Battle armor casualties by suit

    /**
     * Sets up a four-trooper battle armor squad with one named person in each suit, registered with the tracker.
     * The suits listed in {@code lostSuits} come back from the battle with no living trooper.
     */
    private List<Person> squadThatLostSuits(ResolveScenarioTracker tracker, boolean isTotalLoss, int... lostSuits) {
        BattleArmor battleArmor = (BattleArmor) createPlayerBlkEntity("IS Standard BA [Laser] (Sqd4)");
        List<Person> troopers = new ArrayList<>();
        List<UUID> trooperIds = new ArrayList<>();
        List<Integer> suits = new ArrayList<>();
        for (int slot = BattleArmor.LOC_TROOPER_1; slot <= battleArmor.getSquadSize(); slot++) {
            Person trooper = mockCrewMember("Trooper " + slot);
            troopers.add(trooper);
            trooperIds.add(trooper.getId());
            suits.add(slot);
            battleArmor.setInternal(1, slot);
        }
        TrooperSlots trooperSlots = new TrooperSlots();
        trooperSlots.seat(trooperIds, suits);
        for (int lostSuit : lostSuits) {
            battleArmor.setInternal(IArmorState.ARMOR_DESTROYED, lostSuit);
        }

        Unit squad = mock(Unit.class);
        UUID squadId = UUID.fromString(battleArmor.getExternalIdAsString());
        when(squad.getId()).thenReturn(squadId);
        when(squad.getEntity()).thenReturn(battleArmor);
        when(squad.getName()).thenReturn("Battle Armor Test Squad");
        when(squad.getActiveCrew()).thenAnswer(invocation -> new ArrayList<>(troopers));
        when(squad.getCrew()).thenReturn(troopers);
        when(squad.getTotalCrewSize()).thenReturn(troopers.size());
        when(squad.getCommander()).thenReturn(troopers.getFirst());
        when(squad.getTrooperSlots()).thenReturn(trooperSlots);
        tracker.pilots.put(troopers.getFirst().getId(), battleArmor.getCrew());
        registerUnit(tracker, squad, battleArmor, isTotalLoss);
        return troopers;
    }

    private static boolean isCasualty(ResolveScenarioTracker tracker, Person trooper) {
        PersonStatus status = tracker.getPeopleStatus().get(trooper.getId());
        assertNotNull(status, trooper.getFullName() + " has a status");
        return status.isDead() || (status.getHits() > 0);
    }

    /**
     * The person in the lost suit is the casualty, not someone picked at random from the squad (issue #10257).
     */
    @Test
    void checkStatusOfPersonnelHurtsTheTrooperWhoseSuitWasLost() {
        ResolveScenarioTracker tracker = createTracker();
        List<Person> troopers = squadThatLostSuits(tracker, false, 3);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.d6(2)).thenReturn(2); // < 7: killed
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        assertTrue(tracker.getPeopleStatus().get(troopers.get(2).getId()).isDead(), "The trooper in suit 3 died");
        for (Person survivor : List.of(troopers.get(0), troopers.get(1), troopers.get(3))) {
            assertFalse(isCasualty(tracker, survivor), survivor.getFullName() + " is unhurt");
        }
    }

    /**
     * A squad that comes back with every suit intact has no casualties.
     */
    @Test
    void checkStatusOfPersonnelHurtsNobodyWhenNoSuitWasLost() {
        ResolveScenarioTracker tracker = createTracker();
        List<Person> troopers = squadThatLostSuits(tracker, false);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.d6(2)).thenReturn(2);
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        for (Person trooper : troopers) {
            assertFalse(isCasualty(tracker, trooper), trooper.getFullName() + " is unhurt");
        }
    }

    /**
     * When the whole squad is lost, everyone in it is a casualty.
     */
    @Test
    void checkStatusOfPersonnelHurtsEveryTrooperWhenTheSquadIsLost() {
        ResolveScenarioTracker tracker = createTracker();
        List<Person> troopers = squadThatLostSuits(tracker, true, 1, 2, 3, 4);

        try (MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            compute.when(() -> Compute.d6(2)).thenReturn(2);
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);

            tracker.checkStatusOfPersonnel();
        }

        for (Person trooper : troopers) {
            assertTrue(tracker.getPeopleStatus().get(trooper.getId()).isDead(), trooper.getFullName() + " died");
        }
    }

    // endregion Battle armor casualties by suit

    // region Prisoner capture

    /**
     * Enables prisoner capture and places the scenario in a contract that does or does not use the
     * {@code SIMULATED_DAMAGE} special rule.
     */
    private void captureEnabledInContract(boolean simulatedDamage) {
        campaign.getCampaignOptions().set(CampaignOption.PRISONER_CAPTURE_STYLE, PrisonerCaptureStyle.MEKHQ);
        AbstractContract contract = mock(AbstractContract.class);
        when(contract.usesSpecialRule(SIMULATED_DAMAGE)).thenReturn(simulatedDamage);
        when(campaign.getContract(any())).thenReturn(contract);
    }

    /**
     * Registers an intact enemy Mek as potential salvage, crewed by the returned (randomly generated) pilot.
     */
    private Person enemyPilotInPotentialSalvage(ResolveScenarioTracker tracker) {
        Entity enemy = createEnemyEntity("Locust LCT-1V");
        TestUnit enemyUnit = mock(TestUnit.class);
        when(enemyUnit.getId()).thenReturn(UUID.randomUUID());
        when(enemyUnit.getEntity()).thenReturn(enemy);
        when(enemyUnit.getName()).thenReturn("Enemy Test Unit");

        ResolveScenarioTracker.UnitStatus status = new ResolveScenarioTracker.UnitStatus(enemyUnit);
        status.assignFoundEntity(enemy, false);
        tracker.salvageStatus.put(enemyUnit.getId(), status);
        tracker.potentialSalvage.add(enemyUnit);
        return mockCrewMember("Enemy Pilot");
    }

    private void checkStatusOfPersonnelWithEnemyCrew(ResolveScenarioTracker tracker, Person... enemyPilots) {
        try (MockedStatic<Utilities> utilities = mockStatic(Utilities.class);
              MockedStatic<Compute> compute = mockStatic(Compute.class)) {
            for (int i = 0; i < enemyPilots.length; i++) {
                TestUnit unit = tracker.potentialSalvage.get(i);
                utilities.when(() -> Utilities.genRandomCrewWithCombinedSkill(eq(campaign), eq(unit), any()))
                      .thenReturn(Map.of(CrewType.PILOT, List.of(enemyPilots[i])));
            }
            compute.when(() -> Compute.randomInt(anyInt())).thenReturn(0);
            compute.when(() -> Compute.d6(2)).thenReturn(12);

            tracker.checkStatusOfPersonnel();
        }
    }

    @Test
    void onlyTheSurvivingEjectedPilotIsCapturableWhenNamesMatch() {
        captureEnabledInContract(false);
        ResolveScenarioTracker tracker = createTracker();
        Person casualty = enemyPilotInPotentialSalvage(tracker);
        Person survivor = enemyPilotInPotentialSalvage(tracker);
        MekWarrior killed = ejectEnemyPilot(tracker, tracker.potentialSalvage.getFirst(), 0);
        killed.setInternal(0, MekWarrior.LOC_INFANTRY);
        MekWarrior wounded = ejectEnemyPilot(tracker, tracker.potentialSalvage.getLast(), 2);
        wounded.getCrew().setUnconscious(true);

        checkStatusOfPersonnelWithEnemyCrew(tracker, casualty, survivor);

        OppositionPersonnelStatus killedStatus = tracker.getOppositionPersonnel().get(casualty.getId());
        assertTrue(killedStatus.isDead());
        assertEquals(Crew.DEATH, killedStatus.getHits());
        assertFalse(killedStatus.isCaptured());
        OppositionPersonnelStatus survivorStatus = tracker.getOppositionPersonnel().get(survivor.getId());
        assertFalse(survivorStatus.isDead());
        assertEquals(2, survivorStatus.getHits());
        assertTrue(survivorStatus.isCaptured());
    }

    private MekWarrior ejectEnemyPilot(ResolveScenarioTracker tracker, TestUnit unit, int hits) {
        UUID crewId = UUID.randomUUID();
        Crew crew = unit.getEntity().getCrew();
        crew.setExternalIdAsString(crewId.toString(), 0);
        crew.setName("Enemy Pilot", 0);
        crew.setHits(hits, 0);
        crew.setEjected(true);
        MekWarrior pilot = new MekWarrior(unit.getEntity());
        tracker.enemyEjections.put(crewId, pilot);
        return pilot;
    }

    /**
     * Under {@code SIMULATED_DAMAGE} the combat was only simulated, so the enemy crew cannot be taken prisoner even
     * with prisoner capture enabled.
     */
    @Test
    void checkStatusOfPersonnelTakesNoEnemyPrisonersUnderSimulatedDamage() {
        captureEnabledInContract(true);
        ResolveScenarioTracker tracker = createTracker();
        Person enemyPilot = enemyPilotInPotentialSalvage(tracker);

        checkStatusOfPersonnelWithEnemyCrew(tracker, enemyPilot);

        assertTrue(tracker.getOppositionPersonnel().isEmpty(), "No enemy crew should be up for capture");
    }

    /**
     * The same scenario in ordinary combat still offers the enemy crew up for capture.
     */
    @Test
    void checkStatusOfPersonnelOffersEnemyPrisonersInOrdinaryCombat() {
        captureEnabledInContract(false);
        ResolveScenarioTracker tracker = createTracker();
        Person enemyPilot = enemyPilotInPotentialSalvage(tracker);

        checkStatusOfPersonnelWithEnemyCrew(tracker, enemyPilot);

        assertTrue(tracker.getOppositionPersonnel().containsKey(enemyPilot.getId()),
              "The enemy pilot should be up for capture");
    }

    // endregion Prisoner capture
}
