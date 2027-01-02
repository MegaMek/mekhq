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
package mekhq.campaign.mission.scenarios;

import static megamek.common.units.UnitType.MEK;
import static mekhq.campaign.mission.scenarios.AtBDynamicScenarioFactory.createEntityWithCrew;
import static mekhq.campaign.mission.scenarios.Scenario.T_GROUND;
import static mekhq.campaign.mission.scenarios.Scenario.T_SPACE;
import static mekhq.campaign.mission.utilities.CombatRole.FRONTLINE;
import static mekhq.campaign.mission.utilities.CombatRole.MANEUVER;
import static mekhq.campaign.mission.utilities.CombatRole.PATROL;
import static mekhq.campaign.mission.utilities.CombatRole.TRAINING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;
import static testUtilities.MHQTestUtilities.getEntityForUnitTesting;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import megamek.client.bot.princess.BehaviorSettings;
import megamek.client.bot.princess.CardinalEdge;
import megamek.client.generator.RandomNameGenerator;
import megamek.common.Player;
import megamek.common.board.Board;
import megamek.common.enums.Gender;
import megamek.common.enums.SkillLevel;
import megamek.common.equipment.EquipmentType;
import megamek.common.game.Game;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.units.Crew;
import megamek.common.units.Entity;
import mekhq.MHQConstants;
import mekhq.campaign.Campaign;
import mekhq.campaign.LocalHangar;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.force.CombatTeam;
import mekhq.campaign.force.Formation;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.AtBDynamicScenario.ModifierAddition;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.SynchronizedDeploymentType;
import mekhq.campaign.mission.scenarios.ScenarioMapParameters.MapLocation;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier.EventTiming;
import mekhq.campaign.mission.utilities.CombatRole;
import mekhq.campaign.personnel.skills.RandomSkillPreferences;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.utilities.MHQXMLUtility;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.w3c.dom.DOMException;
import org.xml.sax.InputSource;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AtBDynamicScenarioFactoryTest {
    Campaign campaign;
    Player player = new Player(1, "Test");
    Game game = new Game();

    @BeforeAll
    public static void setUpBeforeClass() throws DOMException {
        EquipmentType.initializeTypes();
    }

    @BeforeEach
    public void setUp() {
        // Initialize the mock objects
        campaign = mockCampaign();
        CampaignOptions options = mock(CampaignOptions.class);
        when(options.get(CampaignOption.NON_BINARY_DICE_SIZE)).thenReturn(60);
        when(options.get(CampaignOption.AUTO_GENERATE_OP_FOR_CALL_SIGNS)).thenReturn(false);
        when(options.get(CampaignOption.MINIMUM_CALLSIGN_SKILL_LEVEL)).thenReturn(SkillLevel.VETERAN);
        when(options.get(CampaignOption.USE_TACTICS)).thenReturn(false);
        when(options.get(CampaignOption.USE_INITIATIVE_BONUS)).thenReturn(false);

        RandomSkillPreferences randomSkillPreferences = mock(RandomSkillPreferences.class);
        when(randomSkillPreferences.randomizeSkill()).thenReturn(false);
        when(randomSkillPreferences.getCommandSkillsModifier(org.mockito.ArgumentMatchers.anyInt())).thenReturn(0);

        when(campaign.getPlayer()).thenReturn(player);
        when(campaign.getGame()).thenReturn(game);

        when(campaign.getCampaignOptions()).thenReturn(options);
        lenient().when(options.get(CampaignOption.USE_IMPLANTS)).thenReturn(false);
        lenient().when(options.get(CampaignOption.USE_SENSIBLE_TACTICS)).thenReturn(false);
        // Read when rolling the generated crew's Natural Aptitudes
        lenient().when(options.get(CampaignOption.USE_ARTILLERY)).thenReturn(false);
        when(campaign.getRandomSkillPreferences()).thenReturn(randomSkillPreferences);

        when(campaign.getGameYear()).thenReturn(3025);
    }

    @Test
    public void testCreateEntityWithCrewNoCallSigns() {
        // Auto-generated call signs disabled
        Faction faction = new Faction();
        Entity entity = getShadowHawk();

        SkillLevel skill = SkillLevel.VETERAN;
        createEntityWithCrew(faction, skill, campaign, entity, true);

        assertTrue(entity.getCrew().getNickname(0).isEmpty());
        assertEquals(1, entity.getCrew().getSlotCount());
        assertEquals(Set.of(0), entity.getCrew().getExtraData().keySet());
    }

    @ParameterizedTest(name = "Command console crew survives save/load (bot randomizer: {0}, faction: {1})")
    @CsvSource({ "false, LC", "true, LC", "true, CW" })
    void commandConsoleCrewHasSeparateIdentities(boolean useRandomizer, String factionCode) throws Exception {
        MekSummary atlas = MekSummaryCache.getInstance().getMek("Atlas AS7-D-DC");
        assertNotNull(atlas);
        Faction faction = Factions.getInstance().getFaction(factionCode);
        boolean clan = faction.isClan();
        RandomNameGenerator names = mock(RandomNameGenerator.class);
        String[] pilot = { "Jim", clan ? "" : "Barnacha" };
        String[] commander = { "Alex", clan ? "" : "Chen" };
        when(names.generateGivenNameSurnameSplit(any(Gender.class), eq(clan), eq(faction.getNameGenerator())))
              .thenReturn(pilot, pilot, commander);

        Entity entity;
        try (MockedStatic<RandomNameGenerator> generator = mockStatic(RandomNameGenerator.class)) {
            generator.when(RandomNameGenerator::getInstance).thenReturn(names);
            if (useRandomizer) {
                BotForceRandomizer randomizer = new BotForceRandomizer();
                randomizer.setFactionCode(factionCode);
                randomizer.setSkill(SkillLevel.ULTRA_GREEN);
                entity = randomizer.createEntityWithCrew(atlas, campaign);
            } else {
                entity = createEntityWithCrew(faction, SkillLevel.ULTRA_GREEN, campaign, atlas);
            }
        }

        assertNotNull(entity);
        Crew crew = entity.getCrew();
        assertEquals(clan ? "Jim" : "Jim Barnacha", crew.getName(0));
        assertEquals(clan ? "Alex" : "Alex Chen", crew.getName(1));
        assertNotEquals(Gender.RANDOMIZE, crew.getGender(1));
        assertNotEquals(crew.getExternalIdAsString(0), crew.getExternalIdAsString(1));
        assertEquals(crew.getGunnery(0), crew.getGunnery(1));
        assertEquals(crew.getPiloting(0), crew.getPiloting(1));
        assertEquals("Jim", crew.getExtraDataValue(0, Crew.MAP_GIVEN_NAME));
        assertEquals("Alex", crew.getExtraDataValue(1, Crew.MAP_GIVEN_NAME));
        assertEquals(clan ? null : "Chen", crew.getExtraDataValue(1, Crew.MAP_SURNAME));

        StringWriter xml = new StringWriter();
        new BotForce("Reinforcements", 2, 1, List.of(entity)).writeToXML(new PrintWriter(xml), 0);
        var document = MHQXMLUtility.newSafeDocumentBuilder().parse(new InputSource(new StringReader(xml.toString())));
        BotForce restored = new BotForce();
        restored.setFieldsFromXmlNode(document.getDocumentElement(), MHQConstants.VERSION, campaign);
        Crew loaded = restored.getFixedEntityList().getFirst().getCrew();
        for (int slot = 0; slot < 2; slot++) {
            assertEquals(crew.getName(slot), loaded.getName(slot));
            assertEquals(crew.getGender(slot), loaded.getGender(slot));
            assertEquals(crew.getExternalIdAsString(slot), loaded.getExternalIdAsString(slot));
            assertEquals(crew.getExtraDataForCrewMember(slot), loaded.getExtraDataForCrewMember(slot));
        }
    }

    @Test
    void createEntityWithCrewPreservesConfiguredNameFaction() {
        RandomNameGenerator nameGenerator = RandomNameGenerator.getInstance();
        String previousFaction = nameGenerator.getChosenFaction();
        Faction capellanFaction = mock(Faction.class);
        when(capellanFaction.getNameGenerator()).thenReturn("CC");
        when(capellanFaction.getShortName()).thenReturn("CC");

        try {
            nameGenerator.setChosenFaction("FS");
            createEntityWithCrew(capellanFaction, SkillLevel.VETERAN, campaign, getShadowHawk(), true);

            assertEquals("FS", nameGenerator.getChosenFaction());
        } finally {
            nameGenerator.setChosenFaction(previousFaction);
        }
    }

    private static Entity getShadowHawk() {
        String unitName = "Shadow Hawk SHD-2H";
        Entity entity = getEntityForUnitTesting(unitName, false);
        assertNotNull(entity, unitName + " couldn't be found");
        return entity;
    }

    @Test
    public void testCreateEntityWithCrew_allPossible() {
        // Auto-generated call signs enabled for all
        CampaignOptions options = campaign.getCampaignOptions();
        when(options.get(CampaignOption.AUTO_GENERATE_OP_FOR_CALL_SIGNS)).thenReturn(true);
        when(options.get(CampaignOption.MINIMUM_CALLSIGN_SKILL_LEVEL)).thenReturn(SkillLevel.ULTRA_GREEN);

        // Auto-generated call signs disabled
        Faction faction = new Faction();
        Entity entity = getShadowHawk();

        SkillLevel skill = SkillLevel.ULTRA_GREEN;
        createEntityWithCrew(faction, skill, campaign, entity, true);

        assertFalse(entity.getCrew().getNickname(0).isEmpty());
    }

    @Test
    public void testCreateEntityWithCrew_RegularPlus() {
        // Auto-generated call signs enabled for pilots above a certain skill
        // VETERAN will always be >= REGULAR even with randomization
        CampaignOptions options = campaign.getCampaignOptions();
        when(options.get(CampaignOption.AUTO_GENERATE_OP_FOR_CALL_SIGNS)).thenReturn(true);
        when(options.get(CampaignOption.MINIMUM_CALLSIGN_SKILL_LEVEL)).thenReturn(SkillLevel.REGULAR);

        // Two mekwarriors, both alike in dignity (but not in exp or pay grade)
        Faction faction = new Faction();
        Entity entity1 = getShadowHawk();
        Entity entity2 = getShadowHawk();

        // First crew, scrub, gets no callsign
        SkillLevel skill = SkillLevel.ULTRA_GREEN;
        createEntityWithCrew(faction, skill, campaign, entity1, true);
        assertTrue(entity1.getCrew().getNickname(0).isEmpty());

        // 2nd crew, vet, gets a callsign
        skill = SkillLevel.VETERAN;
        createEntityWithCrew(faction, skill, campaign, entity2, true);
        assertFalse(entity2.getCrew().getNickname(0).isEmpty());
    }

    @Test
    public void testCreateEntityWithCrew_HeroicPlus() {
        // Auto-generated call signs enabled for pilots above a certain skill
        // VETERAN will always be < HEROIC even with randomization
        CampaignOptions options = campaign.getCampaignOptions();
        when(options.get(CampaignOption.AUTO_GENERATE_OP_FOR_CALL_SIGNS)).thenReturn(true);
        when(options.get(CampaignOption.MINIMUM_CALLSIGN_SKILL_LEVEL)).thenReturn(SkillLevel.HEROIC);

        Faction faction = new Faction();
        Entity entity1 = getShadowHawk();
        Entity entity2 = getShadowHawk();
        Entity entity3 = getShadowHawk();

        // First crew, scrub, gets no callsign
        SkillLevel skill = SkillLevel.ULTRA_GREEN;
        createEntityWithCrew(faction, skill, campaign, entity1, true);
        assertTrue(entity1.getCrew().getNickname(0).isEmpty());

        // 2nd crew, vet, gets no callsign
        skill = SkillLevel.VETERAN;
        createEntityWithCrew(faction, skill, campaign, entity2, true);
        assertTrue(entity2.getCrew().getNickname(0).isEmpty());

        // 2nd crew, vet, gets a callsign
        skill = SkillLevel.LEGENDARY;
        createEntityWithCrew(faction, skill, campaign, entity3, true);
        assertFalse(entity3.getCrew().getNickname(0).isEmpty());
    }

    @Test
    void calculateEffectiveBVNoSeedForceReturnsDefaultWhenNoValidCombatTeamsExist() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        AtBDynamicScenario scenario = mockScenario(T_GROUND);

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of());

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(10000, actual);
    }

    @Test
    void calculateEffectiveBVNoSeedForceIgnoresInvalidCombatRoles() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        AtBDynamicScenario scenario = mockScenario(T_GROUND);

        CombatTeam trainingTeam = mockCombatTeam(TRAINING, mockFormationWithBV(campaign, hangar, false, 4000));
        CombatTeam patrolTeam = mockCombatTeam(PATROL, mockFormationWithBV(campaign, hangar, false, 6000));

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(trainingTeam, patrolTeam));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(10000, actual);
    }

    @Test
    void calculateEffectiveBVNoSeedForceUsesFrontlineFormationBV() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        AtBDynamicScenario scenario = mockScenario(T_GROUND);

        CombatTeam frontlineTeam = mockCombatTeam(FRONTLINE, mockFormationWithBV(campaign, hangar, false, 4500));

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(frontlineTeam));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(4500, actual);
    }

    @Test
    void calculateEffectiveBVNoSeedForceUsesManeuverFormationBV() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        AtBDynamicScenario scenario = mockScenario(T_GROUND);

        CombatTeam maneuverTeam = mockCombatTeam(MANEUVER, mockFormationWithBV(campaign, hangar, false, 7250));

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(maneuverTeam));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(7250, actual);
    }

    @Test
    void calculateEffectiveBVNoSeedForceIgnoresZeroBVFormations() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        AtBDynamicScenario scenario = mockScenario(T_GROUND);

        CombatTeam zeroBvTeam = mockCombatTeam(FRONTLINE, mockFormationWithBV(campaign, hangar, false, 0));
        CombatTeam validTeam = mockCombatTeam(MANEUVER, mockFormationWithBV(campaign, hangar, false, 5000));

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(zeroBvTeam, validTeam));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(5000, actual);
    }

    @Test
    void calculateEffectiveBVNoSeedForceUsesStandardBVWhenForced() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        AtBDynamicScenario scenario = mockScenario(T_GROUND);

        Formation formation = mock(Formation.class);
        when(formation.getUnitsAsUnits(hangar)).thenReturn(List.of());
        when(formation.getTotalBV(campaign, false)).thenReturn(3000);
        when(formation.getTotalBV(campaign, true)).thenReturn(3500);

        CombatTeam frontlineTeam = mockCombatTeam(FRONTLINE, formation);

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(frontlineTeam));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, true);

        assertEquals(3500, actual);
    }

    @Test
    void calculateEffectiveBVNoSeedForceSkipsFormationDoomedOnGround() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        AtBDynamicScenario scenario = mockScenario(T_GROUND);

        Formation doomedFormation = mockFormationWithBVAndEntity(campaign, hangar, false, 9000, true, false, false);
        CombatTeam doomedTeam = mockCombatTeam(FRONTLINE, doomedFormation);

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(doomedTeam));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(10000, actual);
    }

    @Test
    void calculateEffectiveBVNoSeedForceSkipsFormationDoomedInSpace() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        AtBDynamicScenario scenario = mockScenario(T_SPACE);

        Formation doomedFormation = mockFormationWithBVAndEntity(campaign, hangar, false, 9000, false, true, false);
        CombatTeam doomedTeam = mockCombatTeam(FRONTLINE, doomedFormation);

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(doomedTeam));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(10000, actual);
    }

    @Test
    void calculateEffectiveBVNoSeedForceSkipsFormationDoomedInLowAtmosphere() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        AtBDynamicScenario scenario = mockScenario(AtBScenario.T_ATMOSPHERE);

        Formation doomedFormation = mockFormationWithBVAndEntity(campaign, hangar, false, 9000, false, false, true);
        CombatTeam doomedTeam = mockCombatTeam(FRONTLINE, doomedFormation);

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(doomedTeam));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(10000, actual);
    }

    @ParameterizedTest
    @EnumSource(value = CardinalEdge.class)
    void setDestinationZoneMapsStoredZoneAsCardinalEdgeIndex(CardinalEdge storedEdge) {
        BotForce force = createBotForce(Board.START_N);

        AtBDynamicScenarioFactory.setDestinationZone(force, createForceTemplate(storedEdge.getIndex()));

        assertEquals(storedEdge, force.getBehaviorSettings().getDestinationEdge());
    }

    @Test
    void setDestinationZoneRandomOnlyPicksCardinalEdges() {
        Set<CardinalEdge> cardinalEdges = EnumSet.of(CardinalEdge.NORTH,
              CardinalEdge.SOUTH,
              CardinalEdge.EAST,
              CardinalEdge.WEST);
        ScenarioForceTemplate forceTemplate = createForceTemplate(ScenarioForceTemplate.DESTINATION_EDGE_RANDOM);

        for (int attempt = 0; attempt < 200; attempt++) {
            BotForce force = createBotForce(Board.START_N);

            AtBDynamicScenarioFactory.setDestinationZone(force, forceTemplate);

            CardinalEdge destinationEdge = force.getBehaviorSettings().getDestinationEdge();
            assertTrue(cardinalEdges.contains(destinationEdge), "Unexpected random destination " + destinationEdge);
            assertEquals(destinationEdge, force.getBehaviorSettings().getRetreatEdge());
        }
    }

    @ParameterizedTest
    @CsvSource(value = { "2, SOUTH", "6, NORTH", "4, WEST", "8, EAST" })
    void setDestinationZoneOppositeDeploymentMapsBoardStartEdge(int startingPosition, CardinalEdge expectedEdge) {
        BotForce force = createBotForce(startingPosition);

        AtBDynamicScenarioFactory.setDestinationZone(force,
              createForceTemplate(ScenarioForceTemplate.DESTINATION_EDGE_OPPOSITE_DEPLOYMENT));

        assertEquals(expectedEdge, force.getBehaviorSettings().getDestinationEdge());
        assertEquals(expectedEdge, force.getBehaviorSettings().getRetreatEdge());
    }

    @ParameterizedTest
    @EnumSource(value = CardinalEdge.class, names = { "NORTH", "SOUTH", "EAST", "WEST" })
    void setDestinationZoneAlignsRetreatEdgeWithExplicitDestination(CardinalEdge storedEdge) {
        BotForce force = createBotForce(Board.START_N);

        AtBDynamicScenarioFactory.setDestinationZone(force, createForceTemplate(storedEdge.getIndex()));

        assertEquals(storedEdge, force.getBehaviorSettings().getRetreatEdge());
        assertTrue(force.getBehaviorSettings().shouldAutoFlee());
    }

    @ParameterizedTest
    @EnumSource(value = CardinalEdge.class, names = { "NEAREST", "NONE" })
    void setDestinationZoneLeavesRetreatEdgeForNonExplicitDestination(CardinalEdge storedEdge) {
        BotForce force = createBotForce(Board.START_N);

        AtBDynamicScenarioFactory.setDestinationZone(force, createForceTemplate(storedEdge.getIndex()));

        assertEquals(CardinalEdge.NEAREST, force.getBehaviorSettings().getRetreatEdge());
    }

    @Test
    void defaultReinforcementsTemplateIsSyncedToPlayerArc() {
        ScenarioForceTemplate reinforcements = ScenarioForceTemplate.getDefaultReinforcementsTemplate();

        assertEquals(SynchronizedDeploymentType.SameArc, reinforcements.getSyncDeploymentType());
        assertEquals(ScenarioForceTemplate.PRIMARY_FORCE_TEMPLATE_ID, reinforcements.getSyncedForceName());
    }

    @ParameterizedTest
    @CsvSource(value = { "2, 1 2 3", "3, 2 3 4", "4, 3 4 5", "6, 5 6 7", "8, 7 8 1", "9, 9", "10, 10" })
    void defaultReinforcementsDeployInPlayerArc(int playerZone, String expectedArc) {
        Set<Integer> expectedZones = Arrays.stream(expectedArc.split(" "))
                                           .map(Integer::valueOf)
                                           .collect(Collectors.toSet());

        for (int attempt = 0; attempt < 100; attempt++) {
            ScenarioForceTemplate playerTemplate = new ScenarioForceTemplate();
            playerTemplate.setForceName(ScenarioForceTemplate.PRIMARY_FORCE_TEMPLATE_ID);
            playerTemplate.setDeploymentZones(List.of(playerZone));
            playerTemplate.setActualDeploymentZone(Board.START_NONE);
            playerTemplate.setSyncDeploymentType(SynchronizedDeploymentType.None);

            ScenarioForceTemplate reinforcements = ScenarioForceTemplate.getDefaultReinforcementsTemplate();

            ScenarioTemplate scenarioTemplate = new ScenarioTemplate();
            scenarioTemplate.getScenarioForces().put(playerTemplate.getForceName(), playerTemplate);
            scenarioTemplate.getScenarioForces().put(reinforcements.getForceName(), reinforcements);

            AtBDynamicScenario scenario = new AtBDynamicScenario();
            scenario.setTemplate(scenarioTemplate);

            int zone = AtBDynamicScenarioFactory.calculateDeploymentZone(reinforcements,
                  scenario,
                  reinforcements.getForceName());

            assertTrue(expectedZones.contains(zone),
                  "Reinforcements deployed to " + zone + " outside player arc " + expectedZones);
        }
    }

    /**
     * Creates a bot force with fresh default behavior settings, so the tests don't depend on the Princess behavior
     * settings file loading.
     *
     * @param startingPosition the force's deployment edge, as a {@code Board.START_*} value
     *
     * @return the bot force
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static BotForce createBotForce(int startingPosition) {
        BotForce force = new BotForce();
        force.setBehaviorSettings(new BehaviorSettings());
        force.setStartingPos(startingPosition);
        return force;
    }

    /**
     * @param destinationZone the stored destination zone value
     *
     * @return a force template with the given destination zone
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static ScenarioForceTemplate createForceTemplate(int destinationZone) {
        ScenarioForceTemplate forceTemplate = new ScenarioForceTemplate();
        forceTemplate.setDestinationZone(destinationZone);
        return forceTemplate;
    }

    @Test
    void calculateEffectiveBVIncludesContributingAlliedBotForces() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        AtBDynamicScenario scenario = mockScenarioWithAlliedBotForce(campaign, 4500, 3000);

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(7500, actual);
    }

    @Test
    void calculateEffectiveBVPlayerOnlyExcludesAlliedBotForces() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        AtBDynamicScenario scenario = mockScenarioWithAlliedBotForce(campaign, 4500, 3000);

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false, false);

        assertEquals(4500, actual);
    }

    @Test
    void calculateEffectiveBVResupplyUsesNPCConvoyInsteadOfSeedlessBudget() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        AtBDynamicScenario scenario = mockScenarioWithAlliedBotForce(campaign, 4500, 3000);
        when(scenario.getStratConScenarioType()).thenReturn(ScenarioType.SPECIAL_RESUPPLY);

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(3000, actual);
    }

    @Test
    void calculateEffectiveBVResupplyPlayerOnlyIgnoresSeedlessBudget() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        AtBDynamicScenario scenario = mockScenarioWithAlliedBotForce(campaign, 4500, 3000);
        when(scenario.getStratConScenarioType()).thenReturn(ScenarioType.SPECIAL_RESUPPLY);

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false, false);

        assertEquals(0, actual);
    }

    @Test
    void calculateEffectiveBVResupplyUsesPlayerConvoyWhenNoNPCConvoy() {
        Campaign campaign = mockCampaignWithNoSeedForces();
        PlayerForce playerForce = mock(PlayerForce.class);
        Formation convoy = mockFormationWithBV(campaign, mock(LocalHangar.class), false, 3000);
        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getFormation(1)).thenReturn(convoy);

        ScenarioForceTemplate playerTemplate = new ScenarioForceTemplate();
        playerTemplate.setContributesToBV(true);

        AtBDynamicScenario scenario = mockScenario(T_GROUND);
        when(scenario.getStratConScenarioType()).thenReturn(ScenarioType.SPECIAL_RESUPPLY);
        when(scenario.getEffectivePlayerBVMultiplier()).thenReturn(2.0);
        when(scenario.getForceIDs()).thenReturn(List.of(1));
        when(scenario.getPlayerForceTemplates()).thenReturn(Map.of(1, playerTemplate));

        int actual = AtBDynamicScenarioFactory.calculateEffectiveBV(scenario, campaign, false);

        assertEquals(3000, actual);
    }

    @Test
    void pivotalEngagementKeepsVeteransAndMekBaseReinforcementsWhenRookiesRoll() {
        ScenarioTemplate template = ScenarioTemplate.Deserialize(
              MHQConstants.STRAT_CON_SCENARIO_TEMPLATE_PATH + "Pivotal Engagement.json");
        assertNotNull(template);
        AtBScenarioModifier veterans = loadModifier("Veterans.json");
        AtBScenarioModifier reinforcements = loadModifier("EnemyMekReinforcements.json");
        AtBScenarioModifier rookies = loadModifier("Rookies.json");
        CampaignOptions options = campaign.getCampaignOptions();
        when(options.get(CampaignOption.USE_PLANETARY_CONDITIONS)).thenReturn(false);
        when(options.get(CampaignOption.USE_LIGHT_CONDITIONS)).thenReturn(false);
        when(options.get(CampaignOption.USE_WEATHER_CONDITIONS)).thenReturn(false);
        when(options.get(CampaignOption.SCENARIO_MOD_MAX)).thenReturn(1);
        when(options.get(CampaignOption.SCENARIO_MOD_CHANCE)).thenReturn(100);
        AbstractContract contract = regularEnemyContract();

        AtBDynamicScenario scenario;
        try (MockedStatic<AtBScenarioModifier> modifiers = mockStatic(AtBScenarioModifier.class)) {
            modifiers.when(AtBScenarioModifier::getScenarioModifiers).thenReturn(Map.of("Veterans.json", veterans));
            modifiers.when(() -> AtBScenarioModifier.getRandomBattleModifier(MapLocation.AllGroundTerrain))
                  .thenReturn(rookies);
            scenario = AtBDynamicScenarioFactory.initializeScenarioFromTemplate(template, contract, campaign);
            scenario.addScenarioModifier(reinforcements);
            AtBDynamicScenarioFactory.setScenarioModifiers(options, scenario, false, false);
            modifiers.verify(() -> AtBScenarioModifier.getRandomBattleModifier(MapLocation.AllGroundTerrain));
        }

        Entity original = getShadowHawk();
        Entity reinforcement = getShadowHawk();
        reinforcement.getCrew().setGunnery(4, 0);
        reinforcement.getCrew().setPiloting(5, 0);
        scenario.addBotForce(new BotForce("OpFor", 2, 1, List.of(original)), campaign);
        // Stand in for the random force draw, but run the real briefing and skill changes in generation order.
        try (MockedStatic<AtBDynamicScenarioFactory> factory = mockStatic(AtBDynamicScenarioFactory.class)) {
            factory.when(() -> AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign,
                  EventTiming.PostForceGeneration)).thenCallRealMethod();
            factory.when(() -> AtBDynamicScenarioFactory.generateForce(eq(scenario), eq(contract), eq(campaign),
                  anyInt(), anyInt(), anyInt(), eq(reinforcements.getForceDefinition()), eq(true)))
                  .thenAnswer(invocation -> {
                      scenario.addBotForce(new BotForce("Mek Base", 2, 1, List.of(reinforcement)), campaign);
                      return 1;
                  });
            AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign, EventTiming.PostForceGeneration);
        }

        assertEquals(3, original.getCrew().getGunnery());
        assertEquals(4, original.getCrew().getPiloting());
        assertEquals(2, scenario.getNumBots());
        assertEquals(4, reinforcement.getCrew().getGunnery());
        assertEquals(5, reinforcement.getCrew().getPiloting());
        assertEquals(template.detailedBriefing + "\n\n" + veterans.getAdditionalBriefingText() + "\n\n"
                           + reinforcements.getAdditionalBriefingText(), scenario.getDescription());
        assertEquals(List.of(veterans, reinforcements), scenario.getScenarioModifiers());
    }

    @Test
    void rookiesFirstBlocksLinkedVeteransButNotAlliedSkillsOrOtherEffects() {
        AtBDynamicScenario scenario = new AtBDynamicScenario();
        scenario.setMissionId(regularEnemyContract().getId());
        AtBScenarioModifier rookies = loadModifier("Rookies.json");
        AtBScenarioModifier veterans = loadModifier("Veterans.json");
        AtBScenarioModifier allied = veterans.clone();
        allied.setEventRecipient(ForceAlignment.Allied);
        allied.setModifierName("Allied veterans");
        AtBScenarioModifier delay = new AtBScenarioModifier();
        delay.setModifierName("Delay");
        delay.setEventRecipient(ForceAlignment.Opposing);
        delay.setReinforcementDelayReduction(2);
        delay.setEventTiming(EventTiming.PostForceGeneration);
        delay.getLinkedModifiers().put("Veterans.json", "Linked veterans");

        scenario.addScenarioModifier(rookies);
        try (MockedStatic<AtBScenarioModifier> modifiers = mockStatic(AtBScenarioModifier.class)) {
            modifiers.when(() -> AtBScenarioModifier.getScenarioModifier("Veterans.json")).thenReturn(veterans);
            scenario.addScenarioModifier(delay);
        }
        scenario.addScenarioModifier(allied);
        Entity enemy = getShadowHawk();
        Entity ally = getShadowHawk();
        scenario.addBotForce(new BotForce("OpFor", 2, 1, List.of(enemy)), campaign);
        scenario.addBotForce(new BotForce("Allies", 1, 1, List.of(ally)), campaign);
        AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign, EventTiming.PostForceGeneration);

        assertEquals(List.of(rookies, delay, allied), scenario.getScenarioModifiers());
        assertEquals(5, enemy.getCrew().getGunnery());
        assertEquals(3, ally.getCrew().getGunnery());
        assertEquals(2, scenario.getHostileReinforcementDelayReduction());
    }

    @Test
    void preGenerationSkillAdjustmentDoesNotBlockTheFirstPostGenerationAdjustment() {
        AtBDynamicScenario scenario = new AtBDynamicScenario();
        scenario.setMissionId(regularEnemyContract().getId());
        AtBScenarioModifier early = new AtBScenarioModifier();
        early.setEventTiming(EventTiming.PreForceGeneration);
        early.setEventRecipient(ForceAlignment.Opposing);
        early.setSkillAdjustment(-1);
        early.setReinforcementDelayReduction(2);
        scenario.addScenarioModifier(early);
        scenario.addScenarioModifier(loadModifier("Veterans.json"));
        scenario.addScenarioModifier(loadModifier("Rookies.json"));

        AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign, EventTiming.PreForceGeneration);
        assertEquals(2, scenario.getHostileReinforcementDelayReduction());

        Entity enemy = getShadowHawk();
        enemy.getCrew().setGunnery(4, 0);
        enemy.getCrew().setPiloting(5, 0);
        scenario.addBotForce(new BotForce("OpFor", 2, 1, List.of(enemy)), campaign);
        AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign, EventTiming.PostForceGeneration);

        assertEquals(3, enemy.getCrew().getGunnery());
        assertEquals(4, enemy.getCrew().getPiloting());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void editorRejectsConflictingSkillsBeforeAndAfterGeneration(boolean finalized) {
        AtBDynamicScenario scenario = new AtBDynamicScenario();
        scenario.setMissionId(regularEnemyContract().getId());
        scenario.setDesc("Briefing");
        Entity enemy = getShadowHawk();
        if (finalized) {
            scenario.addBotForce(new BotForce("OpFor", 2, 1, List.of(enemy)), campaign);
            scenario.setFinalized(true);
        }

        AtBScenarioModifier veterans = loadModifier("Veterans.json");
        AtBScenarioModifier elites = loadModifier("Elites.json");
        assertTrue(scenario.canAddModifierFromEditor(elites));
        assertEquals(ModifierAddition.ADDED, scenario.addModifierFromEditor(veterans, campaign));
        assertEquals(ModifierAddition.SKILL_CONFLICT, scenario.addModifierFromEditor(elites, campaign));
        if (!finalized) {
            assertEquals("Briefing", scenario.getDescription());
            scenario.addBotForce(new BotForce("OpFor", 2, 1, List.of(enemy)), campaign);
            AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign, EventTiming.PostForceGeneration);
        }

        assertEquals(3, enemy.getCrew().getGunnery());
        assertEquals("Briefing\n\n" + veterans.getAdditionalBriefingText(), scenario.getDescription());
    }

    @Test
    void editorKeepsDelayWithoutRepeatingVeteransOrChangingTheSharedModifier() {
        AtBDynamicScenario scenario = new AtBDynamicScenario();
        scenario.setMissionId(regularEnemyContract().getId());
        AtBScenarioModifier veterans = loadModifier("Veterans.json");
        scenario.addScenarioModifier(veterans);
        Entity enemy = getShadowHawk();
        scenario.addBotForce(new BotForce("OpFor", 2, 1, List.of(enemy)), campaign);
        AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign, EventTiming.PostForceGeneration);
        scenario.setFinalized(true);
        String briefing = scenario.getDescription();
        Entity reinforcement = getShadowHawk();
        reinforcement.getCrew().setGunnery(4, 0);
        scenario.addBotForce(new BotForce("Reinforcements", 2, 1, List.of(reinforcement)), campaign);

        AtBScenarioModifier mixed = loadModifier("Rookies.json");
        mixed.setReinforcementDelayReduction(2);
        String originalText = mixed.getAdditionalBriefingText();
        assertEquals(ModifierAddition.SKILL_SKIPPED, scenario.addModifierFromEditor(mixed, campaign));

        assertEquals(2, scenario.getHostileReinforcementDelayReduction());
        assertEquals(3, enemy.getCrew().getGunnery());
        assertEquals(4, reinforcement.getCrew().getGunnery());
        assertEquals(briefing, scenario.getDescription());
        assertEquals(-1, mixed.getSkillAdjustment());
        assertEquals(originalText, mixed.getAdditionalBriefingText());
    }

    @Test
    void zeroAdjustmentNeitherClaimsTheTeamNorResetsItsCrews() {
        AtBDynamicScenario scenario = new AtBDynamicScenario();
        scenario.setMissionId(regularEnemyContract().getId());
        AtBScenarioModifier zero = new AtBScenarioModifier();
        zero.setEventTiming(EventTiming.PostForceGeneration);
        zero.setEventRecipient(ForceAlignment.Opposing);
        zero.setSkillAdjustment(0);
        zero.setReinforcementDelayReduction(2);
        scenario.addScenarioModifier(zero);
        assertTrue(scenario.addScenarioModifier(loadModifier("Veterans.json")));
        Entity enemy = getShadowHawk();
        scenario.addBotForce(new BotForce("OpFor", 2, 1, List.of(enemy)), campaign);
        AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign, EventTiming.PostForceGeneration);
        assertEquals(2, scenario.getHostileReinforcementDelayReduction());
        assertEquals(3, enemy.getCrew().getGunnery());

        assertEquals(ModifierAddition.ADDED, scenario.addModifierFromEditor(zero, campaign));
        assertEquals(3, enemy.getCrew().getGunnery());
    }

    @ParameterizedTest
    @CsvSource({ "Desert, 3", "Forest, 5" })
    void firstApplicableSkillModifierUsesFinalTerrain(String terrain, int expectedGunnery) {
        AtBDynamicScenario scenario = new AtBDynamicScenario();
        scenario.setMissionId(regularEnemyContract().getId());
        ScenarioTemplate template = new ScenarioTemplate();
        template.mapParameters.setMapLocation(MapLocation.SpecificGroundTerrain);
        scenario.setTemplate(template);
        AtBScenarioModifier veterans = loadModifier("Veterans.json");
        veterans.setAllowedMapLocations(List.of(MapLocation.SpecificGroundTerrain));
        veterans.setAllowedTerrainTypes(List.of("Desert"));
        scenario.addScenarioModifier(veterans);
        AtBScenarioModifier rookies = loadModifier("Rookies.json");
        rookies.setReinforcementDelayReduction(2);
        scenario.addScenarioModifier(rookies);

        scenario.setTerrainType(terrain);
        Entity enemy = getShadowHawk();
        scenario.addBotForce(new BotForce("OpFor", 2, 1, List.of(enemy)), campaign);
        AtBDynamicScenarioFactory.applyScenarioModifiers(scenario, campaign, EventTiming.PostForceGeneration);

        assertEquals(expectedGunnery, enemy.getCrew().getGunnery());
        assertEquals(2, scenario.getHostileReinforcementDelayReduction());
        AtBScenarioModifier winner = terrain.equals("Desert") ? veterans : rookies;
        assertEquals("\n\n" + winner.getAdditionalBriefingText(), scenario.getDescription());
    }

    private AbstractContract regularEnemyContract() {
        AbstractContract contract = mock(AbstractContract.class);
        when(contract.getEnemyForceSkill()).thenReturn(SkillLevel.REGULAR);
        when(contract.getEnemyFactionCode()).thenReturn("CC");
        when(campaign.getContract(contract.getId())).thenReturn(contract);
        return contract;
    }

    private static AtBScenarioModifier loadModifier(String name) {
        AtBScenarioModifier modifier = AtBScenarioModifier.Deserialize("./data/scenariomodifiers/" + name);
        assertNotNull(modifier);
        modifier.setModifierName(name);
        return modifier;
    }

    @Test
    void removeModifierForceTemplatesRemovesModifierAddedForces() {
        ScenarioTemplate template = new ScenarioTemplate();
        ScenarioForceTemplate playerForce = createNamedForceTemplate("Player");
        ScenarioForceTemplate modifierForce = createNamedForceTemplate("Allied Ground Reinforcements");
        template.getScenarioForces().put(playerForce.getForceName(), playerForce);
        template.getScenarioForces().put(modifierForce.getForceName(), modifierForce);

        AtBDynamicScenario scenario = mockScenarioWithModifierForce(template, modifierForce);

        AtBDynamicScenarioFactory.removeModifierForceTemplates(scenario);

        assertEquals(Set.of("Player"), template.getScenarioForces().keySet());
    }

    @Test
    void removeModifierForceTemplatesKeepsTemplateForceSharingModifierForceName() {
        ScenarioTemplate template = new ScenarioTemplate();
        ScenarioForceTemplate templateForce = createNamedForceTemplate("Reinforcements");
        template.getScenarioForces().put(templateForce.getForceName(), templateForce);

        // A modifier whose force shares the name but was never written into the template
        AtBDynamicScenario scenario = mockScenarioWithModifierForce(template,
              createNamedForceTemplate("Reinforcements"));

        AtBDynamicScenarioFactory.removeModifierForceTemplates(scenario);

        assertSame(templateForce, template.getScenarioForces().get("Reinforcements"));
    }

    /**
     * @param campaign    the mocked no-seed-force campaign
     * @param playerBV    the BV of the player's single Frontline formation
     * @param alliedBotBV the BV of the scenario's single allied bot force, which contributes to BV
     *
     * @return a scenario with one allied bot force flagged as contributing to BV
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static AtBDynamicScenario mockScenarioWithAlliedBotForce(Campaign campaign, int playerBV,
          int alliedBotBV) {
        PlayerForce playerForce = mock(PlayerForce.class);
        LocalHangar hangar = mock(LocalHangar.class);
        CombatTeam frontlineTeam = mockCombatTeam(FRONTLINE, mockFormationWithBV(campaign, hangar, false, playerBV));

        when(campaign.getPlayerForce()).thenReturn(playerForce);
        when(playerForce.getHangar()).thenReturn(hangar);
        when(playerForce.getCombatTeamsAsList(campaign)).thenReturn(List.of(frontlineTeam));

        BotForce alliedBotForce = mock(BotForce.class);
        when(alliedBotForce.getTotalBV(campaign)).thenReturn(alliedBotBV);

        ScenarioForceTemplate alliedTemplate = new ScenarioForceTemplate();
        alliedTemplate.setContributesToBV(true);

        AtBDynamicScenario scenario = mockScenario(T_GROUND);
        when(scenario.getNumBots()).thenReturn(1);
        when(scenario.getBotForce(0)).thenReturn(alliedBotForce);
        when(scenario.getBotForceTemplates()).thenReturn(Map.of(alliedBotForce, alliedTemplate));

        return scenario;
    }

    /**
     * @param template      the scenario's template
     * @param modifierForce the force definition of the scenario's single modifier
     *
     * @return a scenario with the given template and one modifier carrying the given force definition
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static AtBDynamicScenario mockScenarioWithModifierForce(ScenarioTemplate template,
          ScenarioForceTemplate modifierForce) {
        AtBScenarioModifier modifier = mock(AtBScenarioModifier.class);
        when(modifier.getForceDefinition()).thenReturn(modifierForce);

        AtBDynamicScenario scenario = mock(AtBDynamicScenario.class);
        when(scenario.getTemplate()).thenReturn(template);
        when(scenario.getScenarioModifiers()).thenReturn(List.of(modifier));

        return scenario;
    }

    /**
     * @param forceName the force template's name
     *
     * @return a force template with the given name
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static ScenarioForceTemplate createNamedForceTemplate(String forceName) {
        ScenarioForceTemplate forceTemplate = new ScenarioForceTemplate();
        forceTemplate.setForceName(forceName);
        return forceTemplate;
    }

    private static Campaign mockCampaignWithNoSeedForces() {
        Campaign campaign = mock(Campaign.class, RETURNS_DEEP_STUBS);
        CampaignOptions campaignOptions = mock(CampaignOptions.class);

        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        lenient().when(campaignOptions.get(CampaignOption.USE_IMPLANTS)).thenReturn(false);
        lenient().when(campaignOptions.get(CampaignOption.USE_SENSIBLE_TACTICS)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.NO_SEED_FORCES)).thenReturn(true);
        when(campaignOptions.isUseStratConSinglesMode()).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_GENERIC_BATTLE_VALUE)).thenReturn(false);

        Faction faction = mock(Faction.class);
        when(campaign.getPlayerForce().getFaction()).thenReturn(faction);

        return campaign;
    }

    private static AtBDynamicScenario mockScenario(int boardType) {
        AtBDynamicScenario scenario = mock(AtBDynamicScenario.class);

        when(scenario.getBoardType()).thenReturn(boardType);
        when(scenario.getStratConScenarioType()).thenReturn(ScenarioType.NONE);
        when(scenario.getEffectivePlayerBVMultiplier()).thenReturn(0.0);
        when(scenario.getNumBots()).thenReturn(0);

        return scenario;
    }

    private static CombatTeam mockCombatTeam(CombatRole role, Formation formation) {
        CombatTeam combatTeam = mock(CombatTeam.class);

        when(combatTeam.getRole()).thenReturn(role);
        when(combatTeam.getFormation(org.mockito.ArgumentMatchers.any(Campaign.class))).thenReturn(formation);

        return combatTeam;
    }

    private static Formation mockFormationWithBV(Campaign campaign, LocalHangar hangar,
          boolean forceStandardBattleValue, int battleValue) {
        Formation formation = mock(Formation.class);

        when(formation.getUnitsAsUnits(hangar)).thenReturn(List.of());
        when(formation.getTotalBV(campaign, forceStandardBattleValue)).thenReturn(battleValue);

        return formation;
    }

    private static Formation mockFormationWithBVAndEntity(Campaign campaign, LocalHangar hangar,
          boolean forceStandardBattleValue, int battleValue, boolean doomedOnGround, boolean doomedInSpace,
          boolean doomedInAtmosphere) {
        Entity entity = mock(Entity.class);
        when(entity.getUnitType()).thenReturn(MEK);
        when(entity.doomedOnGround()).thenReturn(doomedOnGround);
        when(entity.doomedInSpace()).thenReturn(doomedInSpace);
        when(entity.doomedInAtmosphere()).thenReturn(doomedInAtmosphere);

        Unit unit = mock(Unit.class);
        when(unit.getEntity()).thenReturn(entity);

        Formation formation = mock(Formation.class);
        when(formation.getUnitsAsUnits(hangar)).thenReturn(List.of(unit));
        when(formation.getTotalBV(campaign, forceStandardBattleValue)).thenReturn(battleValue);

        return formation;
    }
}
