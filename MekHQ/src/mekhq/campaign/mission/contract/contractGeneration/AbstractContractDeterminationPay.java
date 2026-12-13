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

import java.time.LocalDate;

import jakarta.annotation.Nonnull;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.JumpPath;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.finances.ContractExpenseProjection;
import mekhq.campaign.finances.Money;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.ChaosObjectiveSpecialRules;
import mekhq.campaign.mission.contract.contractData.ContractFinanceData;
import mekhq.campaign.mission.contract.contractData.ContractObjectiveType;
import mekhq.campaign.mission.utilities.ContractUtilities;
import mekhq.campaign.mission.utilities.TransportCostCalculations;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.factionStanding.FactionStandingUtilities;

/**
 * Base class for the contract pay schemes: given a generated contract, each scheme decides how much the employer pays
 * as a monthly retainer, a per-battle combat bonus, and up-front transport compensation.
 *
 * <p>Two schemes exist. The default {@link ChaosContractDeterminationPay} derives pay from the contract's abstract
 * scale and support-point multipliers; {@link CamOpsContractDeterminationPay} grounds the monthly retainer in the
 * Campaign Operations force-value calculation instead. A campaign opts into the CamOps scheme with
 * {@link CampaignOption#USE_LEGACY_CONTRACT_PAY}; use {@link #forCampaign(Campaign)} to obtain the scheme it has
 * chosen.</p>
 *
 * <p>Both schemes share the transport-pay calculation, so it lives here rather than in either subclass.</p>
 *
 * @see ChaosContractDeterminationPay
 * @see CamOpsContractDeterminationPay
 */
public abstract class AbstractContractDeterminationPay {
    public final static int DEFAULT_TRANSPORT_COST_MULTIPLIER = 50; // Draconis Reach first printing pg 26
    public final static int HIRING_HALL_RETURN_MULTIPLIER = 2; // Draconis Reach first printing pg 26
    private static final double MAXIMUM_PAID_TRAVEL_SHARE_OF_CONTRACT = 1.0 / 3; // Draconis Reach first printing pg 27

    /**
     * The deniability premium a false flag operation pays on its retainer and combat bonus, over the going rate for the
     * same job. Deliberately modest: it is meant to read as "suspiciously generous" to an attentive player rather than
     * to announce itself, the only in-market tell that a contract is a false flag.
     */
    private static final double FALSE_FLAG_PAY_PREMIUM = 1.25;

    /**
     * The fraction of normal combat pay actually paid out when the contract carries the
     * {@link ChaosObjectiveSpecialRules#REDUCED_COMBAT_PAY} special rule.
     */
    private static final double REDUCED_COMBAT_PAY_FRACTION = 0.25;

    /**
     * Returns the pay scheme the campaign has opted into: the CamOps force-value scheme when
     * {@link CampaignOption#USE_LEGACY_CONTRACT_PAY} is set, otherwise the default Chaos scheme.
     */
    public static @Nonnull AbstractContractDeterminationPay forCampaign(Campaign campaign) {
        if (campaign.getCampaignOptions().get(CampaignOption.USE_LEGACY_CONTRACT_PAY)) {
            return new CamOpsContractDeterminationPay();
        }
        return new ChaosContractDeterminationPay();
    }

    /**
     * Populates the contract's {@link ContractFinanceData} from this scheme's three pay components: the monthly
     * retainer, the per-battle combat bonus, and up-front transport compensation.
     */
    public void determineContractPay(Campaign campaign, LocalDate currentDate, AbstractContract contract,
          AbstractLocation currentLocation) {
        Money monthlyPay = getContractMonthlyPay(campaign, contract);
        Money combatPay = getContractCombatPay(campaign, contract);
        Money transportPay = getTransportPay(campaign, currentDate, contract, currentLocation);

        ContractFinanceData contractFinanceData = new ContractFinanceData(transportPay, monthlyPay, combatPay);
        contract.setContractFinanceData(contractFinanceData);
        // Locked in with the pay, so changing campaign options later doesn't alter terms already agreed
        contract.setSalvageTaperMultiplier(getSalvageTaperMultiplier(campaign, contract));
    }

    /**
     * The fraction of the contract's salvage rights the player actually receives, locked in when pay is determined.
     *
     * @param campaign the campaign
     * @param contract the contract being paid
     *
     * @return the salvage rights multiplier; {@code 1.0} unless a scheme tapers salvage
     *
     * @author Illiani
     * @since 0.51.01
     */
    public double getSalvageTaperMultiplier(Campaign campaign, AbstractContract contract) {
        return 1.0;
    }

    /** The monthly retainer the employer pays. */
    public abstract @Nonnull Money getMonthlyPay(Campaign campaign, AbstractContract contract);

    /**
     * The monthly retainer at the full rate: {@link #getMonthlyPay} before the contract's base pay multiplier. Transport
     * pay uses it to cover the force's pay while it travels to the contract.
     */
    public abstract @Nonnull Money getFullRateMonthlyPay(Campaign campaign, AbstractContract contract);

    /** The per-battle combat bonus the employer pays; some schemes fold this into the monthly retainer and return zero. */
    public abstract @Nonnull Money getCombatPay(Campaign campaign, AbstractContract contract);

    /**
     * The monthly retainer actually owed for this contract: the active scheme's {@link #getMonthlyPay monthly pay},
     * scaled by the campaign's Faction Standing with the employer (if enabled), plus the false flag deniability
     * premium. Prefer this over {@link #getMonthlyPay} wherever a contract's real retainer is
     * computed, so the premium holds on every path (generation, the GM editor, and negotiation).
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nonnull Money getContractMonthlyPay(Campaign campaign, AbstractContract contract) {
        Money monthlyPay = getMonthlyPay(campaign, contract)
                                 .multipliedBy(FactionStandingUtilities.getContractPayMultiplier(campaign, contract));
        return applyFalseFlagPremium(contract, monthlyPay);
    }

    /**
     * The per-battle combat bonus actually owed for this contract: the active scheme's {@link #getCombatPay combat pay},
     * except an opportunistic (non-covert) pirate raid always earns zero - the band loots for itself, and only a
     * secretly-bankrolled (covert) pirate raid is paid a combat bonus, by its hidden sponsor. A contract carrying the
     * {@link ChaosObjectiveSpecialRules#REDUCED_COMBAT_PAY} special rule instead has its combat pay quartered, and a
     * false flag operation adds its deniability premium. Prefer this over {@link #getCombatPay} wherever a contract's
     * real combat bonus is computed, so the rules hold on every path (generation, the GM editor, and negotiation).
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nonnull Money getContractCombatPay(Campaign campaign, AbstractContract contract) {
        ContractObjectiveType objectiveType = contract.getObjectiveType();
        ChaosObjectiveType chaosObjectiveType = objectiveType == null ? null : objectiveType.getChaosObjectiveType();
        if ((chaosObjectiveType == ChaosObjectiveType.PIRATE_RAID) && !contract.isCovertOperation()) {
            return Money.zero();
        }

        Money combatPay = getCombatPay(campaign, contract);
        if (contract.usesSpecialRule(ChaosObjectiveSpecialRules.REDUCED_COMBAT_PAY)) {
            combatPay = combatPay.multipliedBy(REDUCED_COMBAT_PAY_FRACTION);
        }
        return applyFalseFlagPremium(contract, combatPay);
    }

    /**
     * A false flag operation quietly pays a deniability premium on the retainer and combat bonus - the "too generous
     * for this job" tell an attentive player can learn to notice. Transport is cost reimbursement, so it is left alone.
     *
     * @param contract the contract being paid
     * @param pay      the retainer or combat bonus before the premium
     *
     * @return {@code pay} with the premium applied for a false flag operation, otherwise {@code pay} unchanged
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static Money applyFalseFlagPremium(AbstractContract contract, Money pay) {
        return contract.isFalseFlag() ? pay.multipliedBy(FALSE_FLAG_PAY_PREMIUM) : pay;
    }

    /**
     * Up-front transport compensation for getting the force from its current location to the contract's target:
     * {@link #getTransportPayBeforeTerms the jumps and pay while travelling}, scaled by the contract's transport terms.
     * Shared by every pay scheme.
     */
    public @Nonnull Money getTransportPay(Campaign campaign, LocalDate currentDate, AbstractContract contract,
          AbstractLocation currentLocation) {
        return getTransportPayBeforeTerms(campaign, currentDate, contract, currentLocation)
                     .multipliedBy(contract.getTransportMultiplier())
                     .round();
    }

    /**
     * What the employer covers for getting the force to the contract, before the contract's transport terms are applied.
     * Following Hot Spots: Draconis Reach (first printing pg 27), it covers two things:
     * <ul>
     *     <li><b>The jumps</b> &mdash; what the force will pay for the jumps there (see
     *     {@link TransportCostCalculations}), so nothing for a force that carries itself. When the Hiring Hall caps the
     *     job's Scale, only the share of the force the job needs (see {@link ChaosContractDeterminationPay#getJobShare})
     *     is covered.</li>
     *     <li><b>Pay while travelling</b> &mdash; see {@link #getTravelPay}.</li>
     * </ul>
     * When the force sets out from a Hiring Hall with two-way pay enabled, both are covered for the trip back too. A
     * campaign that does not pay for transport is paid nothing.
     *
     * @param campaign        the campaign
     * @param currentDate     the current date
     * @param contract        the contract being paid
     * @param currentLocation where the force sets out from
     *
     * @return the transport pay before the contract's transport terms
     */
    public @Nonnull Money getTransportPayBeforeTerms(Campaign campaign, LocalDate currentDate,
          AbstractContract contract, AbstractLocation currentLocation) {
        if (!campaign.getCampaignOptions().get(CampaignOption.PAY_FOR_TRANSPORT)) {
            return Money.zero();
        }

        JumpPath jumpPath = ContractUtilities.getJumpPath(campaign, contract, currentLocation);
        int jumpCount = (jumpPath == null) ? 0 : jumpPath.getJumps();
        if (jumpCount == 0) {
            return Money.zero();
        }

        Money journeyCost = campaign.getTransportCostCalculation()
                                  .calculateJourneyCost(campaign.getCampaignOptions(), jumpCount)
                                  .multipliedBy(ChaosContractDeterminationPay.getJobShare(campaign, contract));
        Money oneWayPay = journeyCost.plus(getTravelPay(campaign, currentDate, contract, currentLocation));
        if (isTwoWayTransportPay(campaign, currentDate, currentLocation)) {
            oneWayPay = oneWayPay.multipliedBy(HIRING_HALL_RETURN_MULTIPLIER);
        }
        return oneWayPay.round();
    }

    /**
     * The force's pay while it travels to the contract, which starts on arrival. Hot Spots: Draconis Reach (first
     * printing pg 27) lets transport cover Base Pay for the travel time, up to one-third of the contract's length. It is
     * paid at the {@link #getFullRateMonthlyPay full rate}, so the transport terms set how much of it the employer
     * covers, and for the time actually spent travelling rather than whole months.
     *
     * @param campaign        the campaign
     * @param currentDate     the current date
     * @param contract        the contract being paid
     * @param currentLocation where the force sets out from
     *
     * @return the pay while travelling, before the contract's transport terms
     */
    private Money getTravelPay(Campaign campaign, LocalDate currentDate, AbstractContract contract,
          AbstractLocation currentLocation) {
        PlayerForce playerForce = campaign.getPlayerForce();
        int travelDays = ContractUtilities.getTravelDays(campaign, currentDate, contract, currentLocation,
              playerForce.isOverridingCommandCircuitRequirements(), campaign.isGM(),
              playerForce.getFactionStandings());
        double travelMonths = Math.min(travelDays / ContractExpenseProjection.DAYS_PER_MONTH,
              contract.getLengthInMonths() * MAXIMUM_PAID_TRAVEL_SHARE_OF_CONTRACT);
        if (travelMonths <= 0) {
            return Money.zero();
        }
        return getFullRateMonthlyPay(campaign, contract).multipliedBy(travelMonths);
    }

    /**
     * Whether the employer covers the trip back as well as the trip out: the force sets out from a Hiring Hall and the
     * campaign has {@link CampaignOption#IS_USE_TWO_WAY_PAY} enabled.
     *
     * @param campaign        the campaign
     * @param currentDate     the current date
     * @param currentLocation where the force sets out from
     *
     * @return {@code true} if transport is paid both ways
     */
    public static boolean isTwoWayTransportPay(Campaign campaign, LocalDate currentDate,
          AbstractLocation currentLocation) {
        PlanetarySystem currentSystem = currentLocation.getCurrentSystem();
        return (currentSystem != null) && currentSystem.isHiringHall(currentDate)
                     && campaign.getCampaignOptions().get(CampaignOption.IS_USE_TWO_WAY_PAY);
    }

    /**
     * Whether Chaos support-point pay should be converted to C-bills (the "BSP to BV" conversion). Enabled by default;
     * when disabled, pay is expressed in raw support points.
     */
    protected static boolean shouldConvertSupportPoints(Campaign campaign) {
        return campaign.getCampaignOptions().get(CampaignOption.USE_CHAOS_SUPPORT_POINT_CONVERSION);
    }
}
