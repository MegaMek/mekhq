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
package mekhq.campaign.mission.contract.contractGeneration;

import static java.lang.Math.log;
import static java.lang.Math.max;
import static java.lang.Math.round;
import static megamek.client.ratgenerator.ModelRecord.NETWORK_NONE;
import static megamek.client.ratgenerator.UnitTable.findTable;
import static megamek.codeUtilities.MathUtility.getGaussianAverage;
import static megamek.common.enums.SkillLevel.ELITE;
import static megamek.common.units.UnitType.MEK;
import static mekhq.campaign.mission.utilities.CombatRole.FRONTLINE;
import static mekhq.campaign.mission.utilities.CombatRole.MANEUVER;
import static mekhq.campaign.mission.utilities.CombatRole.PATROL;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import jakarta.annotation.Nullable;
import megamek.client.ratgenerator.FactionRecord;
import megamek.client.ratgenerator.UnitTable;
import megamek.common.enums.SkillLevel;
import megamek.common.loaders.MekSummary;
import megamek.common.units.Entity;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.force.CombatTeam;
import mekhq.campaign.force.Formation;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.AtBDynamicScenarioFactory;
import mekhq.campaign.mission.utilities.CombatRole;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.RATGeneratorConnector;

/**
 * Estimates a difficulty rating for an {@link AbstractContract}.
 *
 * <p>The rating predicts how the BV2 of a typical OpFor compares to the BV2 of the player force it was sized
 * against. It follows the steps {@link AtBDynamicScenarioFactory} takes when it builds a BV-scaled OpFor:</p>
 *
 * <ol>
 *     <li>The OpFor budget is taken from the player's combat teams (see {@link #calculatePlayerBudget}) in whichever
 *     currency the campaign balances in: Generic BV or BV2.</li>
 *     <li>The budget is scaled by the campaign difficulty multiplier.</li>
 *     <li>Clan OpFors are not culled back to the budget, so they overshoot it by part of a Star (see
 *     {@link #estimateClanOvershoot}).</li>
 * </ol>
 *
 * <p>Combat strength is measured in BV2 with crew skill on both sides. When the campaign balances in Generic BV,
 * which sees only tonnage, both sides' BV2 is expressed per point of Generic BV. That captures tech base, equipment
 * quality and skill while tonnage cancels out, because a lighter OpFor simply fields more units to fill the same
 * budget. When the campaign balances in BV2, skill and equipment are already priced into the budget, so the rating
 * comes from the difficulty multiplier and the Clan overshoot.</p>
 *
 * <p>Scenario modifiers, allied forces and the mix of unit types in a scenario are not known when the contract is
 * offered, so they play no part in the rating. The enemy estimate is drawn from 'Mek tables.</p>
 *
 * <p>A strength ratio of {@code 1.0} rates as {@code 5}. Every 20% step in the ratio, up or down, moves the rating by
 * one point, producing values from {@code 1} (easiest) to {@code 10} (hardest).</p>
 *
 * @author Illiani
 * @since 0.51.01
 */
public class ChaosContractDeterminationDifficulty {
    public static final int UNKNOWN_DIFFICULTY = -99;
    /** The 1-10 band the rating is reported on; the skulls in the contract market render the same scale. */
    public static final int MINIMUM_DIFFICULTY = 1;
    public static final int MAXIMUM_DIFFICULTY = 10;
    /** The rating that represents evenly matched forces. */
    static final int EVEN_DIFFICULTY = 5;
    /** Each step on the rating represents this ratio of enemy to player strength. */
    static final double STRENGTH_RATIO_PER_STEP = 1.2;
    /**
     * The budget the scenario generator falls back to when the player has no combat teams in a role it budgets
     * from.
     */
    static final int DEFAULT_BATTLE_VALUE_BUDGET = 10000;

    /**
     * Calculates the difficulty rating for a contract, measuring the player's force for this one contract.
     *
     * <p>Measuring the player's force works out the Battle Value of every unit in their budget teams, which costs far
     * more than the rest of the rating. When rating several contracts at once, measure the force once with
     * {@link #measurePlayerForce(Campaign)} and pass it to
     * {@link #calculateContractDifficulty(Campaign, AbstractContract, PlayerForceStrength)} instead.</p>
     *
     * @param campaign the active campaign, supplying the player's combat teams and balancing options
     * @param contract the contract being rated
     *
     * @return a difficulty rating from {@code 1} to {@code 10}, or {@link #UNKNOWN_DIFFICULTY} if the enemy strength
     *       cannot be estimated
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int calculateContractDifficulty(Campaign campaign, AbstractContract contract) {
        return calculateContractDifficulty(campaign, contract, null);
    }

    /**
     * Calculates the difficulty rating for a contract against an already measured player force.
     *
     * @param campaign            the active campaign, supplying the difficulty option
     * @param contract            the contract being rated
     * @param playerForceStrength the player's force, as {@link #measurePlayerForce(Campaign)} returns it for the
     *                            current state of the campaign; {@code null} to measure it here
     *
     * @return a difficulty rating from {@code 1} to {@code 10}, or {@link #UNKNOWN_DIFFICULTY} if the enemy strength
     *       cannot be estimated
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int calculateContractDifficulty(Campaign campaign, AbstractContract contract,
          @Nullable PlayerForceStrength playerForceStrength) {
        String enemyCode = contract.getEnemyFactionCode();

        SkillLevel opposingSkill = modifySkillLevelBasedOnFaction(enemyCode, contract.getEnemyForceSkill());

        // Public entry point, so the contract need not be one this class just generated - a legacy-converted one can
        // arrive with no schedule, and without a start year there is no era to size the enemy against.
        final LocalDate startDate = contract.getStartDate();
        if (startDate == null) {
            return UNKNOWN_DIFFICULTY;
        }

        EnemyUnitProfile enemyProfile = estimateEnemyUnitProfile(startDate.getYear(),
              enemyCode,
              contract.getEnemyEquipmentRating());

        if (enemyProfile == null) {
            return UNKNOWN_DIFFICULTY;
        }

        // Measured only once the enemy can be estimated, so an unratable contract never pays for it.
        PlayerForceStrength playerForce = (playerForceStrength == null)
                                                ? measurePlayerForce(campaign)
                                                : playerForceStrength;

        // The rating is a ratio, so with no crewed combat units there is no denominator to scale against. Say so
        // outright: fighting anything with nothing is as hard as the scale goes.
        if (playerForce.strengthPerBudgetPoint() <= 0) {
            return MAXIMUM_DIFFICULTY;
        }

        boolean isGenericBattleValue = playerForce.isGenericBattleValue();
        double skillMultiplier = getSkillMultiplier(opposingSkill);
        double difficultyMultiplier = AtBDynamicScenarioFactory.getDifficultyMultiplier(campaign);
        double enemyBudget = playerForce.budget() * difficultyMultiplier;

        double overshoot = 1.0;
        Faction enemyFaction = Factions.getInstance().getFaction(enemyCode);
        if (enemyFaction.isClan()) {
            double enemyFormationValue = CombatTeam.getStandardFormationSize(enemyFaction) *
                                               enemyProfile.averageUnitBudgetValue(isGenericBattleValue,
                                                     skillMultiplier);
            overshoot = estimateClanOvershoot(enemyFormationValue, enemyBudget);
        }

        double enemyStrengthPerBudgetPoint = enemyProfile.strengthPerBudgetPoint(isGenericBattleValue,
              skillMultiplier);

        double strengthRatio = difficultyMultiplier *
                                     overshoot *
                                     enemyStrengthPerBudgetPoint /
                                     playerForce.strengthPerBudgetPoint();

        return ratingFromStrengthRatio(strengthRatio);
    }

    /**
     * Measures the player's force the way the scenario generator sizes OpFors against it. The result depends only on
     * the campaign, not on any contract, so it can be reused to rate every contract generated or loaded in one go. It
     * reflects the campaign as it stands, so measure it again after the TO&E, crews or balancing options change.
     *
     * @param campaign the active campaign
     *
     * @return the player's budget and strength
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static PlayerForceStrength measurePlayerForce(Campaign campaign) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        boolean isGenericBattleValue = campaignOptions.get(CampaignOption.USE_GENERIC_BATTLE_VALUE);
        boolean isStratConSingles = campaignOptions.isUseStratConSinglesMode();

        return summarizePlayerForce(gatherPlayerTeamValues(campaign, isGenericBattleValue),
              isGenericBattleValue,
              isStratConSingles);
    }

    /**
     * Works out the player's budget and strength from the values of all their combat teams.
     *
     * <p>The generator budgets from the teams in {@link #getBudgetRoles(boolean) the budget roles}. With none to draw
     * on it falls back to a fixed budget, and the player still fights with whatever combat teams they have.</p>
     *
     * @param allTeams             every combat team, measured in the campaign's balancing currency
     * @param isGenericBattleValue {@code true} if the campaign balances in Generic BV, {@code false} for BV2
     * @param isStratConSingles    {@code true} if the campaign uses StratCon Singles
     *
     * @author Illiani
     * @since 0.51.01
     */
    static PlayerForceStrength summarizePlayerForce(List<PlayerTeamValues> allTeams, boolean isGenericBattleValue,
          boolean isStratConSingles) {
        List<CombatRole> budgetRoles = getBudgetRoles(isStratConSingles);
        List<PlayerTeamValues> budgetTeams = allTeams.stream()
                                                   .filter(team -> budgetRoles.contains(team.role()))
                                                   .toList();

        int budget;
        if (budgetTeams.isEmpty()) {
            budgetTeams = allTeams;
            budget = DEFAULT_BATTLE_VALUE_BUDGET;
        } else {
            budget = calculatePlayerBudget(budgetTeams, isStratConSingles);
        }

        return new PlayerForceStrength(budget,
              calculatePlayerStrengthPerBudgetPoint(budgetTeams),
              isGenericBattleValue);
    }

    /**
     * Converts a ratio of enemy to player strength into a rating. The scale is logarithmic so that an enemy twice
     * as strong as the player sits as far above {@link #EVEN_DIFFICULTY} as an enemy half as strong sits below it.
     *
     * @param strengthRatio enemy strength divided by player strength
     *
     * @return the rating, clamped to {@link #MINIMUM_DIFFICULTY}-{@link #MAXIMUM_DIFFICULTY}
     *
     * @author Illiani
     * @since 0.51.01
     */
    static int ratingFromStrengthRatio(double strengthRatio) {
        if (strengthRatio <= 0) {
            return MINIMUM_DIFFICULTY;
        }

        int steps = (int) round(log(strengthRatio) / log(STRENGTH_RATIO_PER_STEP));
        return Math.clamp(EVEN_DIFFICULTY + steps, MINIMUM_DIFFICULTY, MAXIMUM_DIFFICULTY);
    }

    /**
     * Estimates how far a Clan OpFor overshoots its budget.
     *
     * <p>The scenario generator adds whole formations until the force is over budget, and skips culling for Clan
     * factions. The final formation therefore lands, on average, half a formation past the budget; and when a single
     * formation is larger than the whole budget, that one formation is what is fielded.</p>
     *
     * @param formationValue the value of one enemy formation, in the budget's currency
     * @param enemyBudget    the OpFor budget after the difficulty multiplier
     *
     * @return the expected fielded value as a multiple of the budget; {@code 1.0} when either input is not positive
     *
     * @author Illiani
     * @since 0.51.01
     */
    static double estimateClanOvershoot(double formationValue, double enemyBudget) {
        if ((formationValue <= 0) || (enemyBudget <= 0)) {
            return 1.0;
        }

        double expectedFieldedValue = max(formationValue, enemyBudget + (formationValue / 2));
        return expectedFieldedValue / enemyBudget;
    }

    /**
     * Returns the combat roles the scenario generator draws the OpFor budget from. StratCon Singles budgets from
     * Frontline, Maneuver and Patrol teams; otherwise a typical Frontline or Maneuver team sets the budget.
     *
     * @author Illiani
     * @since 0.51.01
     */
    static List<CombatRole> getBudgetRoles(boolean isStratConSingles) {
        return isStratConSingles ? List.of(FRONTLINE, MANEUVER, PATROL) : List.of(FRONTLINE, MANEUVER);
    }

    /**
     * Calculates the OpFor budget the scenario generator would draw from the given teams.
     *
     * <p>StratCon Singles budgets against every team combined. Otherwise the budget is the Gaussian-weighted average
     * team, as when the campaign does not use seed forces; with seed forces the budget is whatever the player
     * deploys, which is not known when the contract is offered, so a typical team stands in for it.</p>
     *
     * @param playerTeams       the teams in the budget roles
     * @param isStratConSingles {@code true} if the campaign uses StratCon Singles
     *
     * @return the OpFor budget before the difficulty multiplier
     *
     * @author Illiani
     * @since 0.51.01
     */
    static int calculatePlayerBudget(List<PlayerTeamValues> playerTeams, boolean isStratConSingles) {
        List<Integer> teamBudgets = new ArrayList<>();
        for (PlayerTeamValues team : playerTeams) {
            int teamBudget = team.budgetValue();
            if (teamBudget > 0) {
                teamBudgets.add(teamBudget);
            }
        }

        if (teamBudgets.isEmpty()) {
            return DEFAULT_BATTLE_VALUE_BUDGET;
        }

        if (isStratConSingles) {
            return teamBudgets.stream().mapToInt(Integer::intValue).sum();
        }

        return getGaussianAverage(teamBudgets);
    }

    /**
     * Calculates how much fighting strength (BV2 with crew skill, crewed units only) the player fields for each point
     * of budget the generator credits them with.
     *
     * @param playerTeams the teams the budget is drawn from
     *
     * @return the player's strength per budget point, or {@code 0} if the teams carry no budget value
     *
     * @author Illiani
     * @since 0.51.01
     */
    static double calculatePlayerStrengthPerBudgetPoint(List<PlayerTeamValues> playerTeams) {
        long totalFightingBattleValue = 0;
        long totalBudgetValue = 0;

        for (PlayerTeamValues team : playerTeams) {
            totalFightingBattleValue += team.fightingBattleValue();
            totalBudgetValue += team.budgetValue();
        }

        if (totalBudgetValue <= 0) {
            return 0;
        }

        return (double) totalFightingBattleValue / totalBudgetValue;
    }

    /**
     * Measures every one of the player's combat teams in the campaign's balancing currency, counting only units with
     * the main force, as the scenario generator does.
     *
     * <p>Working out a unit's BV2 is the expensive part, so it is only done where the result is used: for every unit
     * when the campaign balances in BV2, but only for crewed units when it balances in Generic BV.</p>
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static List<PlayerTeamValues> gatherPlayerTeamValues(Campaign campaign, boolean isGenericBattleValue) {
        List<PlayerTeamValues> teamValues = new ArrayList<>();

        for (CombatTeam combatTeam : campaign.getPlayerForce().getCombatTeamsAsList(campaign)) {
            Formation formation = combatTeam.getFormation(campaign);
            if (formation == null) {
                continue;
            }

            int budgetValue = 0;
            int fightingBattleValue = 0;

            for (UUID unitId : formation.getAllUnits(false)) {
                Unit unit = campaign.getUnit(unitId);
                if ((unit == null) || LocationUtils.isAwayFromMainForce(unit, campaign)) {
                    continue;
                }

                Entity entity = unit.getEntity();
                if (entity == null) {
                    continue;
                }

                // The generator budgets against every unit in the team, but a unit with nobody aboard cannot fight.
                boolean isCrewed = !unit.isUnmanned();

                if (isGenericBattleValue) {
                    budgetValue += entity.getGenericBattleValue();
                    if (isCrewed) {
                        fightingBattleValue += entity.calculateBattleValue();
                    }
                } else {
                    int unitBattleValue = entity.calculateBattleValue();
                    budgetValue += unitBattleValue;
                    if (isCrewed) {
                        fightingBattleValue += unitBattleValue;
                    }
                }
            }

            teamValues.add(new PlayerTeamValues(combatTeam.getRole(), budgetValue, fightingBattleValue));
        }

        return teamValues;
    }

    /**
     * Adjusts a faction's effective skill level to account for special training characteristics. ComStar Special
     * Operations ({@code SOC}) forces never rate below {@link SkillLevel#ELITE}; a force already generated above that
     * keeps its higher skill.
     *
     * <p>Clan forces receive no adjustment here: contract generation ({@link ChaosEmployerForceRating}) already
     * raises Clan skill and floors it at Veteran, so bumping it again would count the Clan edge twice.</p>
     *
     * @author Illiani
     * @since 0.51.01
     */
    static SkillLevel modifySkillLevelBasedOnFaction(String factionCode, SkillLevel skillLevel) {
        if (Objects.equals(factionCode, "SOC") && (skillLevel.getExperienceLevel() < ELITE.getExperienceLevel())) {
            return ELITE;
        }

        return skillLevel;
    }

    /**
     * Returns the Total Warfare BV skill multiplier for the gunnery/piloting pair each skill level represents.
     *
     * @author Illiani
     * @since 0.51.01
     */
    static double getSkillMultiplier(SkillLevel skillLevel) {
        return switch (skillLevel) {
            case NONE -> 0.68;
            case ULTRA_GREEN -> 0.77;
            case GREEN -> 0.86;
            case REGULAR -> 1.00;
            case VETERAN -> 1.32;
            case ELITE -> 1.68;
            case HEROIC -> 2.02;
            case LEGENDARY -> 2.31;
        };
    }

    /**
     * Estimates the average Generic BV and BV2 of the non-salvage 'Meks available to a faction at a given quality
     * level, weighted by how often each appears.
     *
     * @return the profile, or {@code null} if no table could be built for the faction
     *
     * @author Illiani
     * @since 0.51.01
     */
    static @Nullable EnemyUnitProfile estimateEnemyUnitProfile(int gameYear, String factionCode, int quality) {
        // Factions that exist in MekHQ but have no RAT record (or no rating system of their own) fall back to the
        // generic Inner Sphere, Periphery or Clan record, the same as when their forces are generated.
        FactionRecord faction = Factions.getInstance().getFactionRecordOrFallback(factionCode);

        if (faction == null) {
            return null;
        }

        UnitTable unitTable;
        try {
            // The RAT generator looks ratings up by the faction's own rating names ("F".."A", or the Clan ladder),
            // so the numeric equipment rating has to be translated; passing the bare number silently matches nothing
            // and drops the rating adjustment altogether.
            unitTable = findTable(faction,
                  MEK,
                  gameYear,
                  RATGeneratorConnector.getFactionSpecificRating(faction, quality),
                  new ArrayList<>(),
                  NETWORK_NONE,
                  new ArrayList<>(),
                  new ArrayList<>(),
                  new ArrayList<>(),
                  0,
                  faction);
        } catch (Exception ignored) {
            return null;
        }

        long totalGenericBattleValue = 0;
        long totalStandardBattleValue = 0;
        long totalWeight = 0;

        for (int i = 0; i < unitTable.getNumEntries(); i++) {
            // Salvage entries have no associated unit data.
            if (unitTable.getBV(i) == 0) {
                continue;
            }

            MekSummary mekSummary = unitTable.getMekSummary(i);
            if (mekSummary == null) {
                continue;
            }

            int weight = unitTable.getEntryWeight(i);

            // The summary's BV2 assumes a regular (4/5) crew; skill is applied separately.
            totalGenericBattleValue += (long) mekSummary.getGenericBattleValue() * weight;
            totalStandardBattleValue += (long) mekSummary.getBV() * weight;
            totalWeight += weight;
        }

        if ((totalWeight == 0) || (totalGenericBattleValue == 0)) {
            return null;
        }

        return new EnemyUnitProfile((double) totalGenericBattleValue / totalWeight,
              (double) totalStandardBattleValue / totalWeight);
    }

    /**
     * The player's force as the scenario generator sizes OpFors against it. Measure it with
     * {@link #measurePlayerForce(Campaign)}.
     *
     * @param budget                 the OpFor budget before the difficulty multiplier, in the campaign's balancing
     *                               currency
     * @param strengthPerBudgetPoint the player's fighting strength (BV2 with crew skill, crewed units only) for each
     *                               point of budget
     * @param isGenericBattleValue   {@code true} if the budget is in Generic BV, {@code false} for BV2
     *
     * @author Illiani
     * @since 0.51.01
     */
    public record PlayerForceStrength(int budget, double strengthPerBudgetPoint, boolean isGenericBattleValue) {
    }

    /**
     * The Battle Values of one player combat team.
     *
     * @param role                the team's combat role
     * @param budgetValue         the value the scenario generator budgets the team at: Generic BV or BV2 (with crew
     *                            skill) of every unit with the main force, depending on the campaign's balancing
     *                            currency
     * @param fightingBattleValue BV2, with crew skill, of the crewed units only
     *
     * @author Illiani
     * @since 0.51.01
     */
    record PlayerTeamValues(CombatRole role, int budgetValue, int fightingBattleValue) {
    }

    /**
     * The average enemy 'Mek, as drawn from the faction's unit tables.
     *
     * @param averageGenericBattleValue  average Generic BV
     * @param averageStandardBattleValue average BV2 with a regular (4/5) crew
     *
     * @author Illiani
     * @since 0.51.01
     */
    record EnemyUnitProfile(double averageGenericBattleValue, double averageStandardBattleValue) {
        /**
         * @return the value the scenario generator counts one enemy unit as against its budget. BV2 includes the
         *       crew the unit is generated with; Generic BV ignores it.
         */
        double averageUnitBudgetValue(boolean isGenericBattleValue, double skillMultiplier) {
            return isGenericBattleValue ? averageGenericBattleValue : averageStandardBattleValue * skillMultiplier;
        }

        /**
         * @return the enemy's fighting strength (BV2 with crew skill) for each point of budget it is counted at.
         *       In BV2 campaigns the budget already is that strength.
         */
        double strengthPerBudgetPoint(boolean isGenericBattleValue, double skillMultiplier) {
            if (!isGenericBattleValue) {
                return 1.0;
            }

            return averageStandardBattleValue * skillMultiplier / averageGenericBattleValue;
        }
    }
}
