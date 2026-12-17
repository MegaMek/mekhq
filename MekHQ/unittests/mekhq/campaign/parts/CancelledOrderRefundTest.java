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
package mekhq.campaign.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mekhq.campaign.Campaign;
import mekhq.campaign.ForceQuartermaster;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.parts.equipment.AmmoBin;
import mekhq.campaign.parts.equipment.EquipmentPart;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * Cancelling an order refunds a share of what was actually paid for it, so a free order refunds nothing (issue
 * #11613).
 */
class CancelledOrderRefundTest {
    private static final int TRANSIT_DAYS = 5;

    private PartsScenario scenario;
    private Campaign campaign;
    private ForceQuartermaster quartermaster;
    private EquipmentPart autocannon;

    @BeforeEach
    void setUp() {
        scenario = PartsScenario.create();
        campaign = scenario.getCampaign();
        quartermaster = campaign.getQuartermaster();
        campaign.getCampaignOptions().set(CampaignOption.CANCELLED_ORDER_REFUND_MULTIPLIER, 0.5);
        campaign.getPlayerForce()
              .getFinances()
              .credit(TransactionType.STARTING_CAPITAL, campaign.getLocalDate(), Money.of(100000000), "Test funds");

        Unit wolverine = scenario.withUnit(UnitFixture.WOLVERINE_WVR_6R);
        for (EquipmentPart equipmentPart : PartsScenario.unitParts(wolverine, EquipmentPart.class)) {
            if (equipmentPart.getName().startsWith("AC/5") && !(equipmentPart instanceof AmmoBin)) {
                autocannon = equipmentPart;
            }
        }
        assertNotNull(autocannon, "The WVR-6R carries an AC/5");
    }

    private Money balance() {
        return campaign.getPlayerForce().getFinances().getBalance();
    }

    private Part orderAutocannon(boolean isPaying) {
        campaign.getCampaignOptions().set(CampaignOption.PAY_FOR_PARTS, isPaying);
        Part ordered = autocannon.clone();
        assertTrue(quartermaster.buyPart(ordered, TRANSIT_DAYS));
        return ordered;
    }

    private Unit orderWolverine(boolean isPaying) {
        campaign.getCampaignOptions().set(CampaignOption.PAY_FOR_UNITS, isPaying);
        assertTrue(quartermaster.buyUnit(UnitFixture.WOLVERINE_WVR_6R.loadEntity(), TRANSIT_DAYS));
        for (Unit unit : campaign.getUnits()) {
            if (!unit.isPresent()) {
                return unit;
            }
        }
        throw new AssertionError("The ordered Wolverine is not on its way");
    }

    @Test
    void cancellingAPaidPartOrderRefundsHalfOfWhatWasPaid() {
        Money balanceBefore = balance();
        Part order = orderAutocannon(true);
        Money paid = balanceBefore.minus(balance());
        assertTrue(paid.isPositive());

        quartermaster.cancelPartOrder(order);

        assertEquals(balanceBefore.minus(paid.dividedBy(2)), balance());
    }

    @Test
    void cancellingAFreePartOrderRefundsNothing() {
        Money balanceBefore = balance();
        Part order = orderAutocannon(false);

        quartermaster.cancelPartOrder(order);

        assertEquals(balanceBefore, balance());
        assertFalse(scenario.getWarehouse().getParts().contains(order), "The cancelled order is gone");
    }

    @Test
    void aPaidAndAFreeOrderInOneStackRefundOnlyWhatWasPaid() {
        Money balanceBefore = balance();
        Part stack = orderAutocannon(true);
        Money paid = balanceBefore.minus(balance());
        orderAutocannon(false);
        assertEquals(2, stack.getQuantity(), "Both orders arrive the same day, so they share one stack");

        quartermaster.cancelPartOrder(stack);

        assertEquals(balanceBefore.minus(paid.dividedBy(2)), balance());
    }

    @Test
    void removingPartOfAStackOnOrderKeepsOnlyTheRemainingShareOfWhatWasPaid() {
        Money balanceBefore = balance();
        Part stack = orderAutocannon(true);
        orderAutocannon(true);
        Money paid = balanceBefore.minus(balance());

        scenario.getWarehouse().removePart(stack, 1);

        assertEquals(paid.dividedBy(2), stack.getAmountPaid());
    }

    @Test
    void anArrivedPartNoLongerCarriesWhatWasPaid() {
        Part order = orderAutocannon(true);

        quartermaster.arrivePart(order);

        assertTrue(order.getAmountPaid().isZero());
    }

    @Test
    void cancellingAPaidUnitOrderRefundsHalfOfWhatWasPaid() {
        Money balanceBefore = balance();
        Unit order = orderWolverine(true);
        Money paid = balanceBefore.minus(balance());
        assertTrue(paid.isPositive());

        quartermaster.cancelUnitOrder(order);

        assertEquals(balanceBefore.minus(paid.dividedBy(2)), balance());
    }

    @Test
    void cancellingAFreeUnitOrderRefundsNothing() {
        Money balanceBefore = balance();
        Unit order = orderWolverine(false);

        quartermaster.cancelUnitOrder(order);

        assertEquals(balanceBefore, balance());
        assertFalse(campaign.getUnits().contains(order), "The cancelled order is gone");
    }
}
