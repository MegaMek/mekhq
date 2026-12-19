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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import jakarta.annotation.Nonnull;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.JumpPath;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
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
import mekhq.campaign.universe.factionStanding.FactionStandings;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/**
 * Tests the shared behavior on {@link AbstractContractDeterminationPay}: the
 * {@link AbstractContractDeterminationPay#forCampaign(Campaign)} scheme selector, the
 * {@link AbstractContractDeterminationPay#determineContractPay} template method that composes the three pay components
 * into the contract's {@link ContractFinanceData}, and the shared transport-pay calculation.
 */
class AbstractContractDeterminationPayTest {
    private static final LocalDate DATE = LocalDate.of(3025, 1, 1);

    /** A campaign whose {@code campaignOptions.get(option)} returns the supplied value, and nothing else stubbed. */
    private static Campaign campaignWithOption(CampaignOption<Boolean> option, boolean value) {
        CampaignOptions options = mock(CampaignOptions.class);
        when(options.get(option)).thenReturn(value);
        Campaign campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(options);
        return campaign;
    }

    /** A campaign with every option mocked off, so Faction Standing leaves contract pay unchanged. */
    private static Campaign campaignWithoutStandingPay() {
        Campaign campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(mock(CampaignOptions.class));
        return campaign;
    }

    /** A campaign that applies Faction Standing to contract pay, holding the given Regard with every faction. */
    private static Campaign campaignWithStandingPay(double regard) {
        CampaignOptions options = mock(CampaignOptions.class);
        when(options.isUseFactionStandingContractPaySafe()).thenReturn(true);
        FactionStandings standings = mock(FactionStandings.class);
        when(standings.getRegardForFaction(any(), eq(true))).thenReturn(regard);
        PlayerForce playerForce = mock(PlayerForce.class);
        when(playerForce.getFactionStandings()).thenReturn(standings);
        Campaign campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(campaign.getPlayerForce()).thenReturn(playerForce);
        return campaign;
    }

    // region forCampaign

    @Test
    void forCampaignPicksChaosByDefault() {
        Campaign campaign = campaignWithOption(CampaignOption.USE_LEGACY_CONTRACT_PAY, false);
        assertInstanceOf(ChaosContractDeterminationPay.class,
              AbstractContractDeterminationPay.forCampaign(campaign));
    }

    @Test
    void forCampaignPicksCamOpsWhenLegacyContractPayIsSet() {
        Campaign campaign = campaignWithOption(CampaignOption.USE_LEGACY_CONTRACT_PAY, true);
        assertInstanceOf(CamOpsContractDeterminationPay.class,
              AbstractContractDeterminationPay.forCampaign(campaign));
    }

    // endregion forCampaign

    // region determineContractPay template

    /** A scheme with fixed, distinct pay components, so the template's wiring into the record can be checked. */
    private static class FixedPay extends AbstractContractDeterminationPay {
        static final Money MONTHLY = Money.of(500);
        static final Money COMBAT = Money.of(250);
        static final Money TRANSPORT = Money.of(1_000);

        @Override
        public Money getMonthlyPay(Campaign campaign, AbstractContract contract) {
            return MONTHLY;
        }

        @Override
        public @Nonnull Money getFullRateMonthlyPay(Campaign campaign, AbstractContract contract) {
            return MONTHLY;
        }

        @Override
        public @Nonnull Money getCombatPay(Campaign campaign, AbstractContract contract) {
            return COMBAT;
        }

        @Override
        public @Nonnull Money getTransportPay(Campaign campaign, LocalDate currentDate, AbstractContract contract,
              AbstractLocation currentLocation) {
            return TRANSPORT;
        }
    }

    // endregion determineContractPay template

    // region combat pay (pirate raids)

    /** A contract mock whose objective and covert flag drive the combat-pay rule. */
    private static AbstractContract contractWith(ContractObjectiveType objectiveType, boolean covertOperation) {
        AbstractContract contract = mock(AbstractContract.class);
        when(contract.getObjectiveType()).thenReturn(objectiveType);
        when(contract.isCovertOperation()).thenReturn(covertOperation);
        return contract;
    }

    @Test
    void getContractCombatPayIsZeroForANonCovertPirateRaid() {
        AbstractContract contract = contractWith(ContractObjectiveType.PIRATE_RAID, false);
        assertEquals(Money.zero(), new FixedPay().getContractCombatPay(mock(Campaign.class), contract));
    }

    @Test
    void getContractCombatPayIsPaidForACovertPirateRaid() {
        AbstractContract contract = contractWith(ContractObjectiveType.PIRATE_RAID, true);
        assertEquals(FixedPay.COMBAT, new FixedPay().getContractCombatPay(mock(Campaign.class), contract));
    }

    // endregion combat pay (pirate raids)

    // region combat pay (reduced combat pay)

    private static AbstractContract contractWith(ContractObjectiveType objectiveType, boolean covertOperation,
          boolean usesReducedCombatPay) {
        AbstractContract contract = contractWith(objectiveType, covertOperation);
        when(contract.usesSpecialRule(ChaosObjectiveSpecialRules.REDUCED_COMBAT_PAY)).thenReturn(usesReducedCombatPay);
        return contract;
    }

    @Test
    void getContractCombatPayIsQuarteredUnderReducedCombatPay() {
        AbstractContract contract = contractWith(ContractObjectiveType.OBJECTIVE_RAID, false, true);

        // FixedPay.COMBAT (250) * 0.25 = 62.5
        assertEquals(Money.of(62.5), new FixedPay().getContractCombatPay(mock(Campaign.class), contract));
    }

    @Test
    void getContractCombatPayQuartersACovertPirateRaidUnderReducedCombatPay() {
        AbstractContract contract = contractWith(ContractObjectiveType.PIRATE_RAID, true, true);

        // FixedPay.COMBAT (250) * 0.25 = 62.5
        assertEquals(Money.of(62.5), new FixedPay().getContractCombatPay(mock(Campaign.class), contract));
    }

    // endregion combat pay (reduced combat pay)

    // region false flag premium

    private static AbstractContract falseFlagContract() {
        AbstractContract contract = contractWith(ContractObjectiveType.OBJECTIVE_RAID, false);
        when(contract.isFalseFlag()).thenReturn(true);
        return contract;
    }

    @Test
    void getContractMonthlyPayAppliesAHighStandingMultiplier() {
        AbstractContract contract = contractWith(ContractObjectiveType.OBJECTIVE_RAID, false);

        // Regard 55 is Standing Level 8, which pays x1.2: 500 * 1.2 = 600
        assertEquals(Money.of(600), new FixedPay().getContractMonthlyPay(campaignWithStandingPay(55.0), contract));
    }

    @Test
    void getContractMonthlyPayAppliesALowStandingMultiplier() {
        AbstractContract contract = contractWith(ContractObjectiveType.OBJECTIVE_RAID, false);

        // Regard -55 is Standing Level 0, which pays x0.6: 500 * 0.6 = 300
        assertEquals(Money.of(300), new FixedPay().getContractMonthlyPay(campaignWithStandingPay(-55.0), contract));
    }

    @Test
    void determineContractPayAppliesTheFalseFlagPremiumOnce() {
        AbstractContract contract = falseFlagContract();

        new FixedPay().determineContractPay(campaignWithoutStandingPay(), DATE, contract, mock(AbstractLocation.class));

        ArgumentCaptor<ContractFinanceData> captor = ArgumentCaptor.forClass(ContractFinanceData.class);
        verify(contract).setContractFinanceData(captor.capture());
        assertEquals(Money.of(625), captor.getValue().monthlyPay());
        assertEquals(Money.of(312.5), captor.getValue().combatPay());
        // Transport is cost reimbursement, so it carries no premium
        assertEquals(FixedPay.TRANSPORT, captor.getValue().transport());
    }

    // endregion false flag premium

    // region transport pay

    private static final Money JOURNEY_FEE = Money.of(1_000);
    private static final Money COST_PER_JUMP = Money.of(1_000);
    /** Full-rate Base Pay of 1,000 a day, so travel pay is 1,000 per day travelled. */
    private static final Money FULL_RATE_MONTHLY_PAY = Money.of(1_000 * ContractExpenseProjection.DAYS_PER_MONTH);

    /**
     * Sets up a campaign/contract/location for the transport calculation and runs it. A journey costs
     * {@link #JOURNEY_FEE} plus {@link #COST_PER_JUMP} for each jump, or nothing when the force carries itself. The
     * jump path is stubbed via a static mock; a {@code jumps} of {@code 0} stands in for "no route" (a {@code null}
     * jump path). The journey takes no time.
     */
    private static Money transportPay(int jumps, double transportMultiplier, boolean atHiringHall, boolean twoWayPay,
          boolean carriesItself) {
        return transportPay(jumps, transportMultiplier, atHiringHall, twoWayPay, carriesItself, true, 0, 0);
    }

    /** As above, with a journey of {@code travelDays} to a contract lasting {@code contractMonths}. */
    private static Money transportPay(int jumps, double transportMultiplier, boolean atHiringHall, boolean twoWayPay,
          boolean carriesItself, boolean payForTransport, int travelDays, int contractMonths) {
        CampaignOptions options = mock(CampaignOptions.class);
        when(options.get(CampaignOption.PAY_FOR_TRANSPORT)).thenReturn(payForTransport);
        when(options.get(CampaignOption.IS_USE_TWO_WAY_PAY)).thenReturn(twoWayPay);
        when(options.get(CampaignOption.CAP_CONTRACT_SCALE_BY_HIRING_HALL)).thenReturn(false);
        TransportCostCalculations transportCalculations = mock(TransportCostCalculations.class);
        when(transportCalculations.calculateJourneyCost(eq(options), anyInt())).thenAnswer(invocation ->
              carriesItself
                    ? Money.zero()
                    : JOURNEY_FEE.plus(COST_PER_JUMP.multipliedBy((int) invocation.getArgument(1))));
        Campaign campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(campaign.getTransportCostCalculation()).thenReturn(transportCalculations);
        when(campaign.getPlayerForce()).thenReturn(mock(PlayerForce.class));

        PlanetarySystem currentSystem = mock(PlanetarySystem.class);
        when(currentSystem.isHiringHall(DATE)).thenReturn(atHiringHall);
        AbstractLocation currentLocation = mock(AbstractLocation.class);
        when(currentLocation.getCurrentSystem()).thenReturn(currentSystem);

        AbstractContract contract = mock(AbstractContract.class);
        when(contract.getTransportMultiplier()).thenReturn(transportMultiplier);
        when(contract.getLengthInMonths()).thenReturn(contractMonths);

        JumpPath jumpPath = jumps == 0 ? null : mock(JumpPath.class);
        if (jumpPath != null) {
            when(jumpPath.getJumps()).thenReturn(jumps);
        }

        // Any concrete subclass inherits the shared transport calculation unchanged.
        AbstractContractDeterminationPay payScheme = new ChaosContractDeterminationPay() {
            @Override
            public @Nonnull Money getFullRateMonthlyPay(Campaign campaign, AbstractContract contract) {
                return FULL_RATE_MONTHLY_PAY;
            }
        };
        try (MockedStatic<ContractUtilities> contractUtilities = mockStatic(ContractUtilities.class)) {
            contractUtilities.when(() -> ContractUtilities.getJumpPath(eq(campaign), eq(contract), eq(currentLocation)))
                  .thenReturn(jumpPath);
            contractUtilities.when(() -> ContractUtilities.getTravelDays(eq(campaign), eq(DATE), eq(contract),
                  eq(currentLocation), anyBoolean(), anyBoolean(), any())).thenReturn(travelDays);
            return payScheme.getTransportPay(campaign, DATE, contract, currentLocation);
        }
    }

    @Test
    void transportPayIsZeroWhenThereIsNoJourney() {
        assertEquals(Money.zero(), transportPay(0, 1.0, false, false, false));
    }

    @Test
    void transportPayIsTheCostOfTheJourney() {
        assertEquals(Money.of(3_000), transportPay(2, 1.0, false, false, false));
    }

    @Test
    void transportPayIsZeroWhenTheCampaignDoesNotPayForTransport() {
        assertEquals(Money.zero(), transportPay(2, 1.0, true, true, false, false, 20, 12));
    }

    @Test
    void transportPayIsZeroWhenTheForceCarriesItself() {
        assertEquals(Money.zero(), transportPay(2, 1.0, true, true, true));
    }

    @Test
    void transportPayCoversPayWhileTravelling() {
        // A 1,000 fee and 2 jumps at 1,000, plus 20 days of travel at 1,000 a day
        assertEquals(Money.of(23_000), transportPay(2, 1.0, false, false, false, true, 20, 12));
    }

    @Test
    void transportPayCoversPayWhileTravellingForAForceThatCarriesItself() {
        assertEquals(Money.of(20_000), transportPay(2, 1.0, false, false, true, true, 20, 12));
    }

    @Test
    void transportPayCoversTravelForAtMostOneThirdOfTheContract() {
        // A 6-month contract covers at most 2 months of travel, however long the journey: 3,000 + 60,875
        assertEquals(Money.of(63_875), transportPay(2, 1.0, false, false, false, true, 200, 6));
    }

    @Test
    void transportPayAppliesTheTransportTermToPayWhileTravelling() {
        // (3,000 + 20,000) * 0.5
        assertEquals(Money.of(11_500), transportPay(2, 0.5, false, false, false, true, 20, 12));
    }

    @Test
    void transportPayDoublesPayWhileTravellingForTwoWayHiringHallPay() {
        // The trip back is covered too: 2 * (2,000 + 20,000)
        assertEquals(Money.of(44_000), transportPay(1, 1.0, true, true, false, true, 20, 12));
    }

    @Test
    void transportPayAppliesTheNegotiatedTransportMultiplier() {
        assertEquals(Money.of(3_000), transportPay(1, 1.5, false, false, false));
    }

    @Test
    void transportPayDoublesForTwoWayHiringHallPay() {
        assertEquals(Money.of(4_000), transportPay(1, 1.0, true, true, false));
    }

    @Test
    void transportPayIgnoresHiringHallReturnWhenTwoWayPayIsOff() {
        assertEquals(Money.of(2_000), transportPay(1, 1.0, true, false, false));
    }

    // endregion transport pay
}
