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
package mekhq.campaign.mission.contract.contractGeneration;

import java.util.function.ToDoubleFunction;

import jakarta.annotation.Nullable;
import mekhq.campaign.location.ILocation;
import mekhq.campaign.mission.contract.contractData.ContractObjectiveType;
import mekhq.campaign.mission.contract.contractGeneration.targetFinder.MissionLocationProfile;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.RandomFactionGenerator;

/**
 * Determines the target star system for a generated contract by delegating to the random faction generator with the
 * attacker and defender resolved from the player's role. This is a static utility class and is not instantiable.
 */
public class ChaosContractDeterminationLocation {
    /** Hot Spots: Draconis Reach (first printing pg 26): every four jumps is a month of travel, at up to 30 LY a jump. */
    static final double LIGHT_YEARS_PER_TRAVEL_MONTH = 4 * 30.0;

    /** Beyond the distance a contract's travel pay covers, each further two jumps halves a target's chance. */
    static final double HALVING_DISTANCE = 2 * 30.0;

    private ChaosContractDeterminationLocation() {}

    /**
     * Determines the contract's target system. The employer and enemy are assigned to attacker/defender roles based on
     * whether the player is attacking, then a mission target is drawn using the objective type's location profile.
     * Targets further than the contract's travel pay covers are made rarer (see {@link #getTravelDistanceWeight}).
     *
     * @param objectiveType       the contract's objective type, whose location profile guides target selection
     * @param isPlayerAttacker    whether the player's employer is the attacker (otherwise the defender)
     * @param employerFactionCode the employer faction's short code
     * @param enemyFactionCode    the enemy faction's short code
     * @param currentLocation     the campaign's current location
     *
     * @return the target system id, or {@code null} if no valid target could be found
     */
    public static @Nullable String determineContractLocation(ContractObjectiveType objectiveType,
          boolean isPlayerAttacker,
          String employerFactionCode, String enemyFactionCode, ILocation currentLocation) {
        MissionLocationProfile missionLocationProfile = objectiveType.getMissionLocationProfile();

        RandomFactionGenerator randomFactionGenerator = RandomFactionGenerator.getInstance();
        String attackerFactionCode = isPlayerAttacker ? employerFactionCode : enemyFactionCode;
        String defenderFactionCode = !isPlayerAttacker ? employerFactionCode : enemyFactionCode;

        PlanetarySystem currentSystem = currentLocation.getCurrentSystem();
        ChaosObjectiveType chaosObjectiveType = objectiveType.getChaosObjectiveType();
        ToDoubleFunction<PlanetarySystem> distanceWeight = system -> 1.0;
        if ((currentSystem != null) && (chaosObjectiveType != null)) {
            int contractMonths = chaosObjectiveType.getMonthsLength();
            distanceWeight = system -> getTravelDistanceWeight(currentSystem.getDistanceTo(system), contractMonths);
        }

        return randomFactionGenerator.getMissionTarget(attackerFactionCode, defenderFactionCode,
              currentLocation, missionLocationProfile, distanceWeight);
    }

    /**
     * How likely a target this far away is, relative to a nearby one. Travel pay covers the journey for up to a third
     * of the contract (see {@link AbstractContractDeterminationPay#getTransportPayBeforeTerms}); targets within that
     * distance are all equally likely, and each {@link #HALVING_DISTANCE} beyond it halves the chance.
     *
     * @param distance       the straight-line distance to the target, in light years
     * @param contractMonths the contract's length in months
     *
     * @return the target's weight, {@code (0, 1]}
     */
    static double getTravelDistanceWeight(double distance, int contractMonths) {
        double coveredDistance = contractMonths * AbstractContractDeterminationPay.MAXIMUM_PAID_TRAVEL_SHARE_OF_CONTRACT
                                       * LIGHT_YEARS_PER_TRAVEL_MONTH;
        double excessDistance = distance - coveredDistance;
        if (excessDistance <= 0) {
            return 1.0;
        }
        return Math.pow(0.5, excessDistance / HALVING_DISTANCE);
    }
}
