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

import static java.lang.Math.ceil;
import static java.lang.Math.round;

import jakarta.annotation.Nonnull;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.chaosCampaign.ChaosCampaignUtilities;
import mekhq.campaign.chaosCampaign.ChaosScaleLimits;
import mekhq.campaign.digitalGM.stratCon.StratConCombatBonusProjection;
import mekhq.campaign.finances.Accountant;
import mekhq.campaign.finances.ContractExpenseProjection;
import mekhq.campaign.finances.Money;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractSpecialRules.ContractSupportPayments;

/**
 * The default Chaos Campaign pay scheme: monthly and combat pay are derived from the contract's abstract scale and
 * fixed support-point multipliers, then optionally converted to C-bills. Transport pay is inherited unchanged from
 * {@link AbstractContractDeterminationPay}.
 *
 * @see AbstractContractDeterminationPay
 * @see CamOpsContractDeterminationPay
 */
public class ChaosContractDeterminationPay extends AbstractContractDeterminationPay {
    public final static int DEFAULT_MONTHLY_PAY_MULTIPLIER = 500; // Draconis Reach first printing pg 26
    public final static int DEFAULT_COMBAT_PAY_MULTIPLIER = 500; // Draconis Reach first printing pg 26

    @Override
    public @Nonnull Money getCombatPay(Campaign campaign, AbstractContract contract) {
        double economicScale = contract.getEconomicScale(campaign.getCampaignOptions()
                                                               .get(CampaignOption.USE_FRACTIONAL_SCALE));
        double combatPayInSupportPoints = DEFAULT_COMBAT_PAY_MULTIPLIER * economicScale;
        if (campaign.getCampaignOptions().get(CampaignOption.TAPER_COMBAT_PAY_AND_SALVAGE_BY_SCALE)) {
            combatPayInSupportPoints = DEFAULT_COMBAT_PAY_MULTIPLIER * ChaosScaleLimits.getTaperedScale(economicScale);
        }
        // A contract brings its combat bonuses a set number of times a month per point of Scale (see
        // StratConSpawnRates), so combat pay is spread across them: it stays flat however many come, and every contract
        // type - whether paid through Essential scenarios or the Nav Points that replace them - offers the same total.
        combatPayInSupportPoints /= StratConCombatBonusProjection.getMonthlyCombatBonusCount(
              campaign.getCampaignOptions(), contract);
        int roundedCombatPayInSupportPoints = (int) round(combatPayInSupportPoints);
        return ChaosCampaignUtilities.getMoneyFromChaosSupportPoints(roundedCombatPayInSupportPoints,
              shouldConvertSupportPoints(campaign));
    }

    /**
     * Salvage rights taper off above Scale 3 when {@link CampaignOption#TAPER_COMBAT_PAY_AND_SALVAGE_BY_SCALE} is set,
     * matching the combat pay taper.
     */
    @Override
    public double getSalvageTaperMultiplier(Campaign campaign, AbstractContract contract) {
        if (!campaign.getCampaignOptions().get(CampaignOption.TAPER_COMBAT_PAY_AND_SALVAGE_BY_SCALE)) {
            return 1.0;
        }
        return ChaosScaleLimits.getTaperMultiplier(contract.getEconomicScale(campaign.getCampaignOptions()
                                                                     .get(CampaignOption.USE_FRACTIONAL_SCALE)));
    }

    /**
     * The monthly retainer. Hot Spots: Draconis Reach (first printing pg 26) intends Base Pay to cover maintenance and
     * salaries, so by default it is the force's covered monthly running costs (see {@link #getCoveredMonthlyCosts}).
     * With {@link CampaignOption#BASE_PAY_ONLY_CONSIDERS_SCALE} it is instead a flat amount per Scale. Either way it is
     * scaled by the contract's base pay multiplier.
     */
    @Override
    public @Nonnull Money getMonthlyPay(Campaign campaign, AbstractContract contract) {
        return getMonthlyPayAtRate(campaign, contract, contract.getBasePayMultiplier());
    }

    /** {@link #getMonthlyPay} at the full rate, before the contract's base pay multiplier. */
    @Override
    public @Nonnull Money getFullRateMonthlyPay(Campaign campaign, AbstractContract contract) {
        return getMonthlyPayAtRate(campaign, contract, 1.0);
    }

    private static Money getMonthlyPayAtRate(Campaign campaign, AbstractContract contract, double basePayMultiplier) {
        boolean isConvertSupportPoints = shouldConvertSupportPoints(campaign);

        if (campaign.getCampaignOptions().get(CampaignOption.BASE_PAY_ONLY_CONSIDERS_SCALE)) {
            double economicScale = contract.getEconomicScale(campaign.getCampaignOptions()
                                                                   .get(CampaignOption.USE_FRACTIONAL_SCALE));
            int monthlyPayInSupportPoints = (int) round(DEFAULT_MONTHLY_PAY_MULTIPLIER * economicScale
                                                              * basePayMultiplier);
            return ChaosCampaignUtilities.getMoneyFromChaosSupportPoints(monthlyPayInSupportPoints,
                  isConvertSupportPoints);
        }

        Money monthlyPay = getCoveredMonthlyCosts(campaign, contract)
                                 .multipliedBy(getJobShare(campaign, contract))
                                 .multipliedBy(basePayMultiplier);
        if (isConvertSupportPoints) {
            return monthlyPay;
        }

        // Pay is expressed in raw support points, so convert the C-bill costs, rounding up
        double monthlyPayInSupportPoints = monthlyPay.getAmount().doubleValue()
                                                 / ChaosCampaignUtilities.SUPPORT_POINTS_TO_MONEY_CONVERSION;
        return Money.of(ceil(monthlyPayInSupportPoints));
    }

    /**
     * When the Hiring Hall caps the job's Scale, the employer only covers the costs of the part of the force the job
     * needs: the capped Scale as a share of the committed force's Scale.
     *
     * <p>Both Scales are worked out from the force as it is now, the same way generation caps a contract (see
     * {@link ChaosScaleLimits#capScaleByHiringHall}), rather than from the Scale stored on the contract. That stored
     * Scale is a snapshot from when the offer was generated, so comparing it against today's force would treat any
     * growth since then (units added, or moved into combat formations) as a Hiring Hall cap, and cut Base Pay even
     * where the Hiring Hall caps nothing.</p>
     *
     * @param campaign the campaign
     * @param contract the contract being paid
     *
     * @return the share of the force's costs the employer covers, {@code [0, 1]}
     *
     * @author Illiani
     * @since 0.51.01
     */
    static double getJobShare(Campaign campaign, AbstractContract contract) {
        if (!campaign.getCampaignOptions().get(CampaignOption.CAP_CONTRACT_SCALE_BY_HIRING_HALL)) {
            return 1.0;
        }

        PlayerForce playerForce = campaign.getPlayerForce();
        boolean useFractionalScale = campaign.getCampaignOptions().get(CampaignOption.USE_FRACTIONAL_SCALE);
        double exactUncappedScale = AbstractContractGeneration.determineUncappedScale(campaign, playerForce,
              playerForce.getHangar(), contract);
        double uncappedScale = ChaosContractDeterminationScale.getEconomicScale(exactUncappedScale,
              useFractionalScale);
        double jobScale = ChaosContractDeterminationScale.getEconomicScale(
              ChaosScaleLimits.capScaleByHiringHall(campaign, exactUncappedScale), useFractionalScale);
        if (uncappedScale <= 0 || jobScale >= uncappedScale) {
            return 1.0;
        }

        return jobScale / uncappedScale;
    }

    /**
     * The monthly running costs Base Pay covers: salaries, unit maintenance, and Hot Spots upkeep. Each is only included
     * while the campaign actually charges it. The player force is a single detachment, so its costs are the
     * detachment's costs.
     *
     * <p>Overhead and food and housing are left out: the contract's straight support pays those back as they are
     * charged (see {@link ContractSupportPayments#reimburseMonthlyStraightSupport}), so Base Pay covering them too would
     * pay for them twice.</p>
     *
     * <p>Maintenance is projected for the contract itself rather than taken from where the force is now (see
     * {@link ContractExpenseProjection}), at the pace and cost multiplier of this contract.</p>
     *
     * @param campaign the campaign
     * @param contract the contract being paid
     *
     * @return the covered monthly costs, in C-bills
     *
     * @author Illiani
     * @since 0.51.01
     */
    static Money getCoveredMonthlyCosts(Campaign campaign, AbstractContract contract) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        Accountant accountant = campaign.getAccountant();

        Money coveredCosts = Money.zero();
        if (campaignOptions.get(CampaignOption.PAY_FOR_SALARIES)) {
            coveredCosts = coveredCosts.plus(accountant.getPayRoll());
        }

        if (campaignOptions.isChargingMaintenance()) {
            coveredCosts = coveredCosts.plus(ContractExpenseProjection.getMonthlyContractMaintenance(campaign,
                  contract));
        }

        // Zero unless its option is enabled
        coveredCosts = coveredCosts.plus(accountant.getHotSpotsUpkeepCosts());

        return coveredCosts;
    }
}
