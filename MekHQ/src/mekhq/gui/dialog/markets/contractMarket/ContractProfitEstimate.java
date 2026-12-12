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
package mekhq.gui.dialog.markets.contractMarket;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import mekhq.campaign.Campaign;
import mekhq.campaign.JumpPath;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConCombatBonusProjection;
import mekhq.campaign.finances.Accountant;
import mekhq.campaign.finances.ContractExpenseProjection;
import mekhq.campaign.finances.Money;
import mekhq.campaign.force.Detachment;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractGeneration.AbstractContractDeterminationPay;
import mekhq.campaign.mission.contract.contractSpecialRules.ContractSupportPayments;
import mekhq.campaign.mission.contract.utilities.ContractAutomation;
import mekhq.campaign.mission.utilities.ContractUtilities;
import mekhq.campaign.mission.utilities.TransportCostCalculations;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.factionStanding.FactionStandings;

/**
 * A back-of-the-envelope profit estimate for a single contract offer.
 *
 * <p>The estimate weighs the guaranteed contract income (monthly pay plus the transport lump sum) against the
 * campaign's expenses over the whole engagement. Crucially, the outbound transit is treated as unpaid: the player still
 * pays their monthly expenses while jumping to the target system but earns no monthly contract pay during that time, so
 * those months are pure cost.</p>
 *
 * <p>Expenses follow the way they are actually charged. Salaries, overhead, Hot Spots upkeep, and peacetime operating
 * costs are charged each month wherever the force is. Food is charged throughout, but housing only once the force is on
 * the target planet. Maintenance is projected per unit for each leg: off contract and travelling during the transit,
 * then on contract on the planet, where a combat contract maintains more often but at its own cost multiplier.</p>
 *
 * <p>When the campaign pays for transport, the jumps to the target are costed as the map charges them (see
 * {@link TransportCostCalculations}). If the employer also pays for the trip back, so is the trip back.</p>
 *
 * <p>Straight support pays back its share of overhead and food and housing, but only for the contract term: the
 * contract is not active during the trip out. That share is capped at the whole charge. It does not cover maintenance
 * (Hot Spots: Draconis Reach pg 27), and the repairs it does cover are excluded along with the rest of the fighting's
 * cost.</p>
 *
 * <p>When the player has chosen to mothball units on departure, the units contract automation will mothball (see
 * {@link ContractAutomation#getAutomatedMothballCandidates}) cost nothing on the way out: they leave the TO&amp;E, so
 * add no Hot Spots upkeep or peacetime operating costs, and need no maintenance until they are activated on arrival.
 * Their crews are still paid and fed.</p>
 *
 * <p>The estimated net is deliberately conservative: it counts only guaranteed pay and straight support, and excludes
 * repairs and battlefield losses (which depend on how the fighting goes). Combat pay is given separately, as the most
 * the contract can pay if every chance at the bonus is won (see {@link StratConCombatBonusProjection}).</p>
 *
 * @param transitDays        one-way travel time to the target system, in days, or {@link #NO_ROUTE} when no jump path
 *                           reaches it
 * @param contractMonths     the contract term, in months
 * @param guaranteedIncome   monthly pay across the contract term plus the transport payment
 * @param operatingCosts     the total expenses across the contract term and the transit out
 * @param estimatedNet       {@code guaranteedIncome} plus {@code straightSupport}, minus {@code operatingCosts}
 * @param salaries           the payroll part of {@code operatingCosts}
 * @param maintenance        the unit maintenance part of {@code operatingCosts}
 * @param overhead           the overhead part of {@code operatingCosts}
 * @param hotSpotsUpkeep     the Hot Spots upkeep part of {@code operatingCosts}
 * @param spareParts         the peacetime spare parts part of {@code operatingCosts}
 * @param trainingMunitions  the peacetime training munitions part of {@code operatingCosts}
 * @param fuel               the peacetime fuel part of {@code operatingCosts}
 * @param foodAndHousing     the food and housing part of {@code operatingCosts}
 * @param transport          the jump cost part of {@code operatingCosts}
 * @param straightSupport    the straight support paid back on overhead and food and housing over the contract term
 * @param combatBonus        how many times the combat bonus can be paid, and what pays it
 * @param potentialCombatPay the combat pay if every chance at the bonus is won
 *
 * @author Illiani
 * @since 0.51.01
 */
public record ContractProfitEstimate(int transitDays, int contractMonths, Money guaranteedIncome, Money operatingCosts,
      Money estimatedNet, Money salaries, Money maintenance, Money overhead, Money hotSpotsUpkeep, Money spareParts,
      Money trainingMunitions, Money fuel, Money foodAndHousing, Money transport, Money straightSupport,
      StratConCombatBonusProjection combatBonus, Money potentialCombatPay) {
    /**
     * The {@link #transitDays} of an offer whose target no jump path reaches. Its trip out cannot be costed, so the
     * estimate covers the contract term alone, and the offer is never ranked as the nearest.
     */
    public static final int NO_ROUTE = -1;

    /**
     * Computes the profit estimate for the given offer in the context of the supplied campaign.
     *
     * @param campaign            the campaign
     * @param contract            the offer to estimate
     * @param mothballOnDeparture whether eligible units will be mothballed for the journey out
     * @param isUsedStratCon      whether the contract will be played with StratCon; without it, the combat bonus is
     *                            projected from the combat bonus scenarios the player declared
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static ContractProfitEstimate estimate(Campaign campaign, AbstractContract contract,
          boolean mothballOnDeparture, boolean isUsedStratCon) {
        PlayerForce playerForce = campaign.getPlayerForce();
        Detachment detachment = playerForce.getForceDetachment();
        FactionStandings factionStandings = playerForce.getFactionStandings();

        // getTravelDays reads zero days when there is no route, which would make an unreachable offer look closest.
        JumpPath path = ContractUtilities.getJumpPath(campaign, contract, detachment.getCurrentLocation());
        int transitDays = (path == null || path.isEmpty()) ? NO_ROUTE : ContractUtilities.getTravelDays(campaign,
              contract,
              detachment.getCurrentLocation(),
              false,
              factionStandings);
        int costedTransitDays = Math.max(0, transitDays);

        int months = contract.getLengthInMonths();
        Money guaranteedIncome = contract.getTotalMonthlyPay().plus(contract.getTransportPayment());

        double transitMonths = costedTransitDays / ContractExpenseProjection.DAYS_PER_MONTH;
        double engagementMonths = months + transitMonths;

        // Contract automation only mothballs when there is a journey ahead. The units are activated on arrival, so the
        // contract term is costed with the whole force.
        List<Unit> mothballedForTransit = List.of();
        if (mothballOnDeparture && (costedTransitDays > 0)) {
            mothballedForTransit = ContractAutomation.getAutomatedMothballCandidates(campaign, detachment);
        }

        Accountant accountant = campaign.getAccountant();
        Money salaries = getMonthlySalaries(campaign, accountant).multipliedBy(engagementMonths);
        Money monthlyOverhead = accountant.getOverheadExpenses();
        Money overhead = monthlyOverhead.multipliedBy(engagementMonths);
        Money hotSpotsUpkeep = getHotSpotsUpkeep(accountant, months, transitMonths, mothballedForTransit);
        Money foodAndHousing = getFoodAndHousing(campaign, contract, months, transitMonths);
        Money maintenance = getMaintenance(campaign, contract, months, costedTransitDays, mothballedForTransit);
        Money spareParts = Money.zero();
        Money trainingMunitions = Money.zero();
        Money fuel = Money.zero();
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        if (campaignOptions.isChargingPeacetimeCost()) {
            Collection<Unit> units = accountant.getUnitsInFormations();
            List<Unit> transitUnits = new ArrayList<>(units);
            transitUnits.removeAll(mothballedForTransit);
            if (campaignOptions.isChargingPeacetimeSpareParts()) {
                spareParts = Accountant.getSparePartsTotal(units).multipliedBy(months)
                                   .plus(Accountant.getSparePartsTotal(transitUnits).multipliedBy(transitMonths));
            }
            if (campaignOptions.isChargingPeacetimeTrainingMunitions()) {
                trainingMunitions = Accountant.getAmmoTotal(units).multipliedBy(months)
                                          .plus(Accountant.getAmmoTotal(transitUnits).multipliedBy(transitMonths));
            }
            if (campaignOptions.isChargingPeacetimeFuel()) {
                // Every active fusion engine in the hangar adds to the hydrogen pool, not only those in the TO&E
                Collection<Unit> hydrogenProducers = campaign.getPlayerForce().getHangar().getUnits();
                List<Unit> transitHydrogenProducers = new ArrayList<>(hydrogenProducers);
                transitHydrogenProducers.removeAll(mothballedForTransit);
                fuel = Accountant.getFuelTotal(hydrogenProducers, units).multipliedBy(months)
                             .plus(Accountant.getFuelTotal(transitHydrogenProducers, transitUnits)
                                         .multipliedBy(transitMonths));
            }
        }

        Money transport = getTransport(campaign, path, detachment);

        Money operatingCosts = salaries.plus(maintenance)
                                     .plus(overhead)
                                     .plus(hotSpotsUpkeep)
                                     .plus(spareParts)
                                     .plus(trainingMunitions)
                                     .plus(fuel)
                                     .plus(foodAndHousing)
                                     .plus(transport);
        Money straightSupport = getStraightSupport(campaign, contract, monthlyOverhead, months);
        Money estimatedNet = guaranteedIncome.plus(straightSupport).minus(operatingCosts);

        StratConCombatBonusProjection combatBonus = StratConCombatBonusProjection.project(campaign, contract,
              isUsedStratCon);
        Money potentialCombatPay = contract.getContractFinanceData().combatPay()
                                         .multipliedBy(combatBonus.bonusCount());

        return new ContractProfitEstimate(transitDays,
              months,
              guaranteedIncome,
              operatingCosts,
              estimatedNet,
              salaries,
              maintenance,
              overhead,
              hotSpotsUpkeep,
              spareParts,
              trainingMunitions,
              fuel,
              foodAndHousing,
              transport,
              straightSupport,
              combatBonus,
              potentialCombatPay);
    }

    /**
     * The cost of the jumps to the target, as the map charges them, or nothing when the campaign doesn't pay for
     * transport. When the employer pays for the trip back too, the trip back is costed as well.
     */
    private static Money getTransport(Campaign campaign, JumpPath path, Detachment detachment) {
        if ((path == null) || !campaign.getCampaignOptions().get(CampaignOption.PAY_FOR_TRANSPORT)) {
            return Money.zero();
        }

        Money transport = campaign.getTransportCostCalculation()
                                .calculateJourneyCost(campaign.getCampaignOptions(), path);
        if (AbstractContractDeterminationPay.isTwoWayTransportPay(campaign, campaign.getLocalDate(),
              detachment.getCurrentLocation())) {
            transport = transport.multipliedBy(AbstractContractDeterminationPay.HIRING_HALL_RETURN_MULTIPLIER);
        }
        return transport;
    }

    /**
     * @return the estimated net plus the combat pay, if every chance at the combat bonus is won
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Money getNetWithCombatPay() {
        return estimatedNet.plus(potentialCombatPay);
    }

    /**
     * @return how long the force is away earning nothing else: the contract term plus the unpaid trip out, in months
     *
     * @author Illiani
     * @since 0.51.01
     */
    public double getEngagementMonths() {
        return contractMonths + (Math.max(0, transitDays) / ContractExpenseProjection.DAYS_PER_MONTH);
    }

    /**
     * @return {@code true} if a jump path reaches the target, so {@link #transitDays} is a real travel time
     */
    public boolean hasRoute() {
        return transitDays != NO_ROUTE;
    }

    /**
     * The estimated net spread over the whole engagement. Because it counts the trip out, it lets a short contract far
     * away be weighed fairly against a long one nearby.
     *
     * @return the estimated net per month of the engagement
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Money getNetPerMonth() {
        double engagementMonths = getEngagementMonths();
        return engagementMonths > 0 ? estimatedNet.dividedBy(engagementMonths) : estimatedNet;
    }

    /**
     * @return the monthly payroll, or zero when salaries are not paid
     */
    private static Money getMonthlySalaries(Campaign campaign, Accountant accountant) {
        if (!campaign.getCampaignOptions().get(CampaignOption.PAY_FOR_SALARIES)) {
            return Money.zero();
        }
        return accountant.getPayRoll();
    }

    /**
     * Food is charged for the whole engagement, housing only on the target planet. While travelling the force is not on
     * a planet, so only food is charged.
     *
     * @return the food and housing across the contract term and the transit out
     */
    private static Money getFoodAndHousing(Campaign campaign, AbstractContract contract, int months,
          double transitMonths) {
        Money transitFood = ContractExpenseProjection.getMonthlyTransitFood(campaign).multipliedBy(transitMonths);
        Money contractFoodAndHousing = ContractExpenseProjection.getMonthlyContractFoodAndHousing(campaign, contract)
                                             .multipliedBy(months);
        return transitFood.plus(contractFoodAndHousing);
    }

    /**
     * Straight support on the overhead and food and housing charged over the contract term. Nothing is paid back for
     * the trip out, as the contract is not yet active. The offer is costed alone: once accepted, support is drawn from
     * whichever active contract is most generous (see {@link ContractSupportPayments#getStraightSupportContract}).
     *
     * <p>One charge is counted per month of the term. The real refund is paid on each first of the month the contract
     * is active, so depending on the start date it can be one charge more or fewer.</p>
     *
     * @return the straight support paid back across the contract term
     */
    private static Money getStraightSupport(Campaign campaign, AbstractContract contract, Money monthlyOverhead,
          int months) {
        if (ContractSupportPayments.getMonthlyStraightSupportShare(contract) <= 0) {
            return Money.zero();
        }
        Money monthlyContractFoodAndHousing = ContractExpenseProjection.getMonthlyContractFoodAndHousing(campaign,
              contract);
        return getStraightSupport(contract, monthlyOverhead.plus(monthlyContractFoodAndHousing), months);
    }

    /**
     * Straight support across the contract term, from monthly costs already worked out. This lets a caller that tries
     * several support terms in a row, such as the negotiation screen, work the costs out once.
     *
     * @param contract              the contract, whose support term sets the share paid back
     * @param monthlySupportedCosts the monthly overhead plus the monthly food and housing on the target planet
     * @param months                the contract term, in months
     *
     * @return the straight support paid back across the contract term
     *
     * @author Illiani
     * @since 0.51.01
     */
    static Money getStraightSupport(AbstractContract contract, Money monthlySupportedCosts, int months) {
        double supportShare = ContractSupportPayments.getMonthlyStraightSupportShare(contract);
        if (supportShare <= 0) {
            return Money.zero();
        }
        return monthlySupportedCosts.multipliedBy(months).multipliedBy(supportShare);
    }

    /**
     * @return the monthly costs straight support pays a share of: overhead plus food and housing on the target planet
     *
     * @author Illiani
     * @since 0.51.01
     */
    static Money getMonthlySupportedCosts(Campaign campaign, AbstractContract contract) {
        return campaign.getAccountant().getOverheadExpenses()
                     .plus(ContractExpenseProjection.getMonthlyContractFoodAndHousing(campaign, contract));
    }

    /**
     * Hot Spots upkeep on the whole TO&amp;E for the term, and without the units mothballed for the journey while
     * travelling out.
     *
     * @return the Hot Spots upkeep across the contract term and the transit out
     */
    private static Money getHotSpotsUpkeep(Accountant accountant, int months, double transitMonths,
          List<Unit> mothballedForTransit) {
        Money contractUpkeep = accountant.getHotSpotsUpkeepCosts().multipliedBy(months);
        if (transitMonths <= 0) {
            return contractUpkeep;
        }
        return contractUpkeep.plus(accountant.getHotSpotsUpkeepCostsExcluding(mothballedForTransit)
                                         .multipliedBy(transitMonths));
    }

    /**
     * Unit maintenance off contract while travelling out, then on contract for the term. Straight support covers
     * repairs, not maintenance (Hot Spots: Draconis Reach pg 27), so none of it is reimbursed. Units mothballed for the
     * journey need no maintenance until they are activated on arrival.
     *
     * @return the maintenance across the contract term and the transit out
     */
    private static Money getMaintenance(Campaign campaign, AbstractContract contract, int months, int transitDays,
          List<Unit> mothballedForTransit) {
        Money transitMaintenance = ContractExpenseProjection.getTransitMaintenance(campaign,
              transitDays,
              mothballedForTransit);
        Money contractMaintenance = ContractExpenseProjection.getMonthlyContractMaintenance(campaign, contract)
                                          .multipliedBy(months);
        return transitMaintenance.plus(contractMaintenance);
    }
}
