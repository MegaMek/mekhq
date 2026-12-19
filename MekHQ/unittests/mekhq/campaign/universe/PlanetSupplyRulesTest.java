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
package mekhq.campaign.universe;

import static mekhq.utilities.MHQInternationalization.getTextAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import megamek.common.TargetRollModifier;
import megamek.common.rolls.TargetRoll;
import megamek.common.universe.FactionTag;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.enums.PlanetaryAcquisitionFactionLimit;
import mekhq.campaign.universe.PlanetarySystem.PlanetaryRating;
import mekhq.campaign.universe.PlanetarySystem.PlanetarySophistication;
import mekhq.campaign.universe.factionHints.FactionHints;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Under Planetary Acquisition, {@link Planet#getAcquisitionMods} decides whether a world will sell an item to the
 * player's force and, if it will, what its ratings add to the target number. These are the rules the glossary entry
 * 'Planetary Acquisition: Supplying Worlds' describes.
 */
class PlanetSupplyRulesTest {
    private static final LocalDate TODAY = LocalDate.of(3057, 11, 6);
    private static final LocalDate SETTLED = LocalDate.of(3000, 1, 1);
    private static final int CLAN_PART_PENALTY = 4;
    private static final String UNIVERSE_BUNDLE = "mekhq.resources.Universe";

    /** How a world's owner stands with the player's force, as the faction hints record it. */
    private enum Relation {
        ENEMY,
        NEUTRAL,
        ALLY
    }

    private final Set<Faction> enemies = new HashSet<>();
    private final Set<Faction> allies = new HashSet<>();
    private final Set<Faction> contractEnemies = new HashSet<>();
    private Faction playerFaction;

    @BeforeEach
    void setUp() {
        playerFaction = faction("PLR", false);
        FactionHints factionHints = mock(FactionHints.class);
        when(factionHints.isAtWarWith(any(), any(), any()))
              .thenAnswer(invocation -> enemies.contains(invocation.<Faction>getArgument(1)));
        when(factionHints.isAlliedWith(any(), any(), any()))
              .thenAnswer(invocation -> allies.contains(invocation.<Faction>getArgument(1)));
        RandomFactionGenerator randomFactionGenerator = mock(RandomFactionGenerator.class);
        when(randomFactionGenerator.getFactionHints()).thenReturn(factionHints);
        RandomFactionGenerator.setInstance(randomFactionGenerator);
    }

    @AfterEach
    void tearDown() {
        Factions.setInstance(null);
        RandomFactionGenerator.setInstance(null);
    }

    // region Fixtures

    private static Faction faction(String code, boolean isClan) {
        Faction faction = mock(Faction.class);
        when(faction.getShortName()).thenReturn(code);
        when(faction.isClan()).thenReturn(isClan);
        return faction;
    }

    private static void registerFactions(Faction... factions) {
        Factions registry = mock(Factions.class);
        when(registry.getFaction(anyString())).thenAnswer(invocation -> {
            String code = invocation.getArgument(0);
            return Arrays.stream(factions)
                         .filter(faction -> faction.getShortName().equals(code))
                         .findFirst()
                         .orElse(null);
        });
        Factions.setInstance(registry);
    }

    /**
     * @return a world held by {@code owners} since 3000, rated {@code socioIndustrial}
     */
    private static Planet worldHeldBy(SocioIndustrialData socioIndustrial, Faction... owners) {
        registerFactions(owners);
        Planet planet = new Planet("Test World");
        Planet.PlanetaryEvent settlement = new Planet.PlanetaryEvent();
        settlement.date = SETTLED;
        settlement.faction = SourceableValue.of(Arrays.stream(owners).map(Faction::getShortName).toList());
        settlement.socioIndustrial = SourceableValue.of(socioIndustrial);
        planet.putEvent(settlement);
        return planet;
    }

    private static Planet workableWorldHeldBy(Faction... owners) {
        return worldHeldBy(ratings(PlanetarySophistication.C, PlanetaryRating.C, PlanetaryRating.C), owners);
    }

    private static SocioIndustrialData ratings(PlanetarySophistication tech, PlanetaryRating industry,
          PlanetaryRating output) {
        return new SocioIndustrialData(tech, industry, PlanetaryRating.C, output, PlanetaryRating.C);
    }

    private static CampaignOptions options(PlanetaryAcquisitionFactionLimit factionLimit) {
        CampaignOptions options = mock(CampaignOptions.class);
        when(options.get(CampaignOption.PLANET_ACQUISITION_FACTION_LIMIT)).thenReturn(factionLimit);
        when(options.get(CampaignOption.PLANET_ACQUISITION_NO_CLAN_CROSSOVER)).thenReturn(false);
        when(options.get(CampaignOption.NO_CLAN_PARTS_FROM_IS)).thenReturn(false);
        when(options.get(CampaignOption.PENALTY_CLAN_PARTS_FROM_IS)).thenReturn(CLAN_PART_PENALTY);
        return options;
    }

    private static CampaignOptions defaultOptions() {
        return options(PlanetaryAcquisitionFactionLimit.NEUTRAL);
    }

    private List<TargetRollModifier> buyIsPart(Planet planet, CampaignOptions options) {
        return planet.getAcquisitionMods(TODAY, options, playerFaction, contractEnemies, false);
    }

    private List<TargetRollModifier> buyClanPart(Planet planet, CampaignOptions options) {
        return planet.getAcquisitionMods(TODAY, options, playerFaction, contractEnemies, true);
    }

    private static boolean sells(List<TargetRollModifier> modifiers) {
        return modifiers.stream().noneMatch(modifier -> modifier.value() == TargetRoll.IMPOSSIBLE);
    }

    private static String refusal(List<TargetRollModifier> modifiers) {
        assertEquals(1, modifiers.size(), "a refusal is a single impossible modifier: " + modifiers);
        assertEquals(TargetRoll.IMPOSSIBLE, modifiers.getFirst().value());
        return modifiers.getFirst().getDesc();
    }

    private Faction ownerWith(Relation relation, String code) {
        Faction owner = faction(code, false);
        switch (relation) {
            case ENEMY -> enemies.add(owner);
            case ALLY -> allies.add(owner);
            case NEUTRAL -> {
                // no hint either way
            }
        }
        return owner;
    }

    // endregion Fixtures

    // region Worlds that sell nothing

    /**
     * An abandoned world's ratings are all X, which reads as Regressed. Players were told every part was impossible
     * because the world was "Regressed: Pre-industrial world", when the real reason is that no one lives there.
     */
    @Test
    void anAbandonedWorldIsReportedAsUninhabitedRatherThanRegressed() {
        Faction abandoned = faction("ABN", false);
        when(abandoned.is(FactionTag.ABANDONED)).thenReturn(true);
        Planet planet = worldHeldBy(SocioIndustrialData.NONE, abandoned);

        assertEquals(getTextAt(UNIVERSE_BUNDLE, "Planet.acquisition.uninhabited"),
              refusal(buyIsPart(planet, defaultOptions())));
    }

    @Test
    void aWorldWithNoOwnerIsReportedAsUninhabited() {
        Planet planet = new Planet("Test World");

        assertEquals(getTextAt(UNIVERSE_BUNDLE, "Planet.acquisition.uninhabited"),
              refusal(buyIsPart(planet, defaultOptions())));
    }

    static Stream<Arguments> ratingsThatSupplyNothing() {
        return Stream.of(
              Arguments.of(ratings(PlanetarySophistication.REGRESSED, PlanetaryRating.C, PlanetaryRating.C),
                    "Planet.acquisition.regressedTech"),
              Arguments.of(ratings(PlanetarySophistication.C, PlanetaryRating.F, PlanetaryRating.C),
                    "Planet.acquisition.noIndustry"),
              Arguments.of(ratings(PlanetarySophistication.C, PlanetaryRating.C, PlanetaryRating.F),
                    "Planet.acquisition.noOutput"));
    }

    /**
     * Regressed tech, F industry and F output each stop a world supplying anything. They used to share one reason,
     * "Regressed: Pre-industrial world", which was wrong for a world with good tech and no industry.
     */
    @ParameterizedTest
    @MethodSource("ratingsThatSupplyNothing")
    void eachRatingThatStopsSupplyGivesItsOwnReason(SocioIndustrialData socioIndustrial, String reasonKey) {
        Planet planet = worldHeldBy(socioIndustrial, ownerWith(Relation.NEUTRAL, "NTR"));

        assertEquals(getTextAt(UNIVERSE_BUNDLE, reasonKey), refusal(buyIsPart(planet, defaultOptions())));
    }

    // endregion Worlds that sell nothing

    // region World ratings

    @Test
    void aWorldAddsTheModifiersTheCampaignSetsForItsRatings() {
        CampaignOptions options = defaultOptions();
        when(options.getPlanetTechAcquisitionBonus(PlanetarySophistication.B)).thenReturn(-3);
        when(options.getPlanetIndustryAcquisitionBonus(PlanetaryRating.D)).thenReturn(2);
        when(options.getPlanetOutputAcquisitionBonus(PlanetaryRating.A)).thenReturn(-1);
        Planet planet = worldHeldBy(ratings(PlanetarySophistication.B, PlanetaryRating.D, PlanetaryRating.A),
              ownerWith(Relation.NEUTRAL, "NTR"));

        List<TargetRollModifier> modifiers = buyIsPart(planet, options);

        assertEquals(List.of(-3, 2, -1), modifiers.stream().map(TargetRollModifier::value).toList());
        assertTrue(modifiers.get(0).getDesc().endsWith("B"), modifiers.get(0).getDesc());
        assertTrue(modifiers.get(1).getDesc().endsWith("D"), modifiers.get(1).getDesc());
        assertTrue(modifiers.get(2).getDesc().endsWith("A"), modifiers.get(2).getDesc());
    }

    // endregion World ratings

    // region Faction supply limits

    static Stream<Arguments> factionSupplyLimits() {
        return Stream.of(
              Arguments.of(Relation.ENEMY, PlanetaryAcquisitionFactionLimit.ALL, true),
              Arguments.of(Relation.ENEMY, PlanetaryAcquisitionFactionLimit.NEUTRAL, false),
              Arguments.of(Relation.ENEMY, PlanetaryAcquisitionFactionLimit.ALLIED, false),
              Arguments.of(Relation.ENEMY, PlanetaryAcquisitionFactionLimit.SELF, false),
              Arguments.of(Relation.NEUTRAL, PlanetaryAcquisitionFactionLimit.ALL, true),
              Arguments.of(Relation.NEUTRAL, PlanetaryAcquisitionFactionLimit.NEUTRAL, true),
              Arguments.of(Relation.NEUTRAL, PlanetaryAcquisitionFactionLimit.ALLIED, false),
              Arguments.of(Relation.NEUTRAL, PlanetaryAcquisitionFactionLimit.SELF, false),
              Arguments.of(Relation.ALLY, PlanetaryAcquisitionFactionLimit.ALL, true),
              Arguments.of(Relation.ALLY, PlanetaryAcquisitionFactionLimit.NEUTRAL, true),
              Arguments.of(Relation.ALLY, PlanetaryAcquisitionFactionLimit.ALLIED, true),
              Arguments.of(Relation.ALLY, PlanetaryAcquisitionFactionLimit.SELF, false));
    }

    /**
     * Each 'Faction Supply Limits' setting opens up the relations before it: All Factions sells everywhere, Neutral
     * or Allied shuts out enemies, Allied shuts out neutrals too, and Own Faction Only shuts out everyone else.
     */
    @ParameterizedTest(name = "{0} world under {1} sells: {2}")
    @MethodSource("factionSupplyLimits")
    void theFactionSupplyLimitDecidesWhichWorldsSell(Relation relation, PlanetaryAcquisitionFactionLimit factionLimit,
          boolean isExpectedToSell) {
        Planet planet = workableWorldHeldBy(ownerWith(relation, "OWN"));

        assertEquals(isExpectedToSell, sells(buyIsPart(planet, options(factionLimit))));
    }

    @Test
    void aWorldYourOwnFactionHoldsSellsUnderOwnFactionOnly() {
        Planet planet = workableWorldHeldBy(playerFaction);

        assertTrue(sells(buyIsPart(planet, options(PlanetaryAcquisitionFactionLimit.SELF))));
    }

    /**
     * A world counts as an enemy world only when every owner is at war with you, so an enemy sharing a world with a
     * neutral faction does not shut it out under the default limit.
     */
    @Test
    void aWorldSharedByAnEnemyAndANeutralFactionCountsAsNeutral() {
        Planet planet = workableWorldHeldBy(ownerWith(Relation.ENEMY, "ENM"), ownerWith(Relation.NEUTRAL, "NTR"));

        assertTrue(sells(buyIsPart(planet, options(PlanetaryAcquisitionFactionLimit.NEUTRAL))));
    }

    @Test
    void aWorldSharedByAnEnemyAndAnAllyCountsAsAllied() {
        Planet planet = workableWorldHeldBy(ownerWith(Relation.ENEMY, "ENM"), ownerWith(Relation.ALLY, "ALY"));

        assertTrue(sells(buyIsPart(planet, options(PlanetaryAcquisitionFactionLimit.ALLIED))));
    }

    // endregion Faction supply limits

    // region Mercenaries

    private Faction mercenaryCompany() {
        Faction mercenaries = faction("MERC", false);
        when(mercenaries.isMercenary()).thenReturn(true);
        return mercenaries;
    }

    /**
     * A mercenary company holds no worlds, so under 'Own Faction Only' it could buy nowhere. It treats the worlds of
     * any faction that hires mercenaries as its own.
     */
    @Test
    void aMercenaryCompanyBuysOnTheWorldsOfFactionsThatHireMercenaries() {
        playerFaction = mercenaryCompany();
        Faction employer = ownerWith(Relation.NEUTRAL, "EMP");
        when(employer.isUsesMercenaries(anyInt())).thenReturn(true);

        assertTrue(sells(buyIsPart(workableWorldHeldBy(employer), options(PlanetaryAcquisitionFactionLimit.SELF))));
    }

    @Test
    void aMercenaryCompanyCannotBuyFromAFactionThatDoesNotHireMercenaries() {
        playerFaction = mercenaryCompany();
        Faction isolationists = ownerWith(Relation.NEUTRAL, "ISO");
        when(isolationists.isUsesMercenaries(anyInt())).thenReturn(false);

        assertFalse(sells(buyIsPart(workableWorldHeldBy(isolationists),
              options(PlanetaryAcquisitionFactionLimit.SELF))));
    }

    @Test
    void aMercenaryCompanyCannotBuyFromAnEmployerItIsAtWarWith() {
        playerFaction = mercenaryCompany();
        Faction enemy = ownerWith(Relation.ENEMY, "ENM");
        when(enemy.isUsesMercenaries(anyInt())).thenReturn(true);

        assertFalse(sells(buyIsPart(workableWorldHeldBy(enemy), options(PlanetaryAcquisitionFactionLimit.SELF))));
    }

    /**
     * The faction hints put mercenaries at war with almost no one, so without the contract a mercenary company would
     * treat the faction it is fighting as its own, simply because that faction hires mercenaries.
     */
    @Test
    void aMercenaryCompanyCannotBuyOnTheWorldsOfItsContractEnemy() {
        playerFaction = mercenaryCompany();
        Faction contractEnemy = ownerWith(Relation.NEUTRAL, "ENM");
        when(contractEnemy.isUsesMercenaries(anyInt())).thenReturn(true);
        contractEnemies.add(contractEnemy);

        assertEquals(getTextAt(UNIVERSE_BUNDLE, "Planet.acquisition.enemyPlanet"),
              refusal(buyIsPart(workableWorldHeldBy(contractEnemy), options(PlanetaryAcquisitionFactionLimit.SELF))));
    }

    @Test
    void aContractEnemyWorldCountsAsAnEnemyWorldRatherThanANeutralOne() {
        Faction contractEnemy = ownerWith(Relation.NEUTRAL, "ENM");
        contractEnemies.add(contractEnemy);

        assertEquals(getTextAt(UNIVERSE_BUNDLE, "Planet.acquisition.enemyPlanet"),
              refusal(buyIsPart(workableWorldHeldBy(contractEnemy),
                    options(PlanetaryAcquisitionFactionLimit.NEUTRAL))));
    }

    @Test
    void aMercenaryCompanyStillBuysFromItsEmployerWhileFightingSomeoneElse() {
        playerFaction = mercenaryCompany();
        Faction employer = ownerWith(Relation.NEUTRAL, "EMP");
        when(employer.isUsesMercenaries(anyInt())).thenReturn(true);
        contractEnemies.add(ownerWith(Relation.NEUTRAL, "ENM"));

        assertTrue(sells(buyIsPart(workableWorldHeldBy(employer), options(PlanetaryAcquisitionFactionLimit.SELF))));
    }

    // endregion Mercenaries

    // region Clans

    @Test
    void anInnerSphereForceCannotBuyOnAClanWorldWhenSupplySharingIsDisallowed() {
        CampaignOptions options = defaultOptions();
        when(options.get(CampaignOption.PLANET_ACQUISITION_NO_CLAN_CROSSOVER)).thenReturn(true);
        Faction clan = faction("CLN", true);

        assertEquals(getTextAt(UNIVERSE_BUNDLE, "Planet.acquisition.clanCrossover"),
              refusal(buyIsPart(workableWorldHeldBy(clan), options)));
        // with the option off, the same world sells
        assertTrue(sells(buyIsPart(workableWorldHeldBy(clan), defaultOptions())));
    }

    @Test
    void aWorldAClanSharesWithAnInnerSphereFactionStillSellsWhenSupplySharingIsDisallowed() {
        CampaignOptions options = defaultOptions();
        when(options.get(CampaignOption.PLANET_ACQUISITION_NO_CLAN_CROSSOVER)).thenReturn(true);

        assertTrue(sells(buyIsPart(workableWorldHeldBy(faction("CLN", true), ownerWith(Relation.NEUTRAL, "NTR")),
              options)));
    }

    @Test
    void clanPartsOnAWorldNoClanHoldsTakeTheNonClanPenalty() {
        List<TargetRollModifier> modifiers = buyClanPart(workableWorldHeldBy(ownerWith(Relation.NEUTRAL, "NTR")),
              defaultOptions());

        assertTrue(sells(modifiers));
        assertTrue(modifiers.stream().anyMatch(modifier -> modifier.value() == CLAN_PART_PENALTY),
              "expected the non-Clan penalty in " + modifiers);
    }

    @Test
    void clanPartsOnAWorldNoClanHoldsCannotBeBoughtWhenDisallowed() {
        CampaignOptions options = defaultOptions();
        when(options.get(CampaignOption.NO_CLAN_PARTS_FROM_IS)).thenReturn(true);

        assertEquals(getTextAt(UNIVERSE_BUNDLE, "Planet.acquisition.noClanPartsFromNonClan"),
              refusal(buyClanPart(workableWorldHeldBy(ownerWith(Relation.NEUTRAL, "NTR")), options)));
    }

    /** The non-Clan penalty is about who makes the part, so it applies on your own faction's worlds as well. */
    @Test
    void clanPartsTakeTheNonClanPenaltyEvenOnYourOwnWorlds() {
        List<TargetRollModifier> modifiers = buyClanPart(workableWorldHeldBy(playerFaction), defaultOptions());

        assertTrue(modifiers.stream().anyMatch(modifier -> modifier.value() == CLAN_PART_PENALTY),
              "expected the non-Clan penalty in " + modifiers);
    }

    @Test
    void clanPartsOnAClanWorldTakeNoPenalty() {
        List<TargetRollModifier> modifiers = buyClanPart(workableWorldHeldBy(faction("CLN", true)), defaultOptions());

        assertTrue(sells(modifiers));
        assertEquals(0, modifiers.stream().mapToInt(TargetRollModifier::value).sum(),
              "a C-rated world with no-modifier options adds nothing: " + modifiers);
    }

    @Test
    void innerSpherePartsTakeNoClanPenalty() {
        List<TargetRollModifier> modifiers = buyIsPart(workableWorldHeldBy(ownerWith(Relation.NEUTRAL, "NTR")),
              defaultOptions());

        assertEquals(0, modifiers.stream().mapToInt(TargetRollModifier::value).sum(),
              "a C-rated world with no-modifier options adds nothing: " + modifiers);
    }

    // endregion Clans
}
