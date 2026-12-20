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
package mekhq.gui.panes;

import static mekhq.campaign.market.enums.UnitMarketType.BLACK_MARKET;
import static mekhq.campaign.market.enums.UnitMarketType.OPEN;
import static mekhq.utilities.MHQInternationalization.getText;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import java.util.Arrays;
import java.util.List;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

import megamek.common.compute.Compute;
import megamek.common.loaders.MekSummary;
import megamek.common.units.UnitType;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.enums.DailyReportType;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.market.enums.UnitMarketType;
import mekhq.campaign.market.unitMarket.AtBMonthlyUnitMarket;
import mekhq.campaign.market.unitMarket.UnitMarketOffer;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.unit.Unit;
import mekhq.gui.model.UnitMarketTableModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import testUtilities.MHQTestUtilities;
import testUtilities.parts.UnitFixture;

class UnitMarketPaneTest {
    private static final int TRANSIT_DAYS = 5;

    private Campaign campaign;
    private Finances finances;
    private List<UnitMarketOffer> offers;
    private final MekSummary griffin = new MekSummary();

    @BeforeEach
    void setUp() {
        campaign = MHQTestUtilities.getTestCampaign();
        campaign.setUnitMarket(new AtBMonthlyUnitMarket());
        campaign.getCampaignOptions().set(CampaignOption.INSTANT_UNIT_MARKET_DELIVERY, false);
        campaign.getCampaignOptions().set(CampaignOption.USE_RANDOM_UNIT_QUALITIES, false);
        campaign.getCampaignOptions().set(CampaignOption.CANCELLED_ORDER_REFUND_MULTIPLIER, 0.5);
        finances = campaign.getPlayerForce().getFinances();
        offers = campaign.getUnitMarket().getOffers();
        griffin.setSourceFile(UnitFixture.GRIFFIN_GRF_1N.getFile());
        griffin.setUnitType(UnitType.getTypeName(UnitType.MEK));
        griffin.setCost((long) UnitFixture.GRIFFIN_GRF_1N.loadEntity().getCost(false));
    }

    private UnitMarketOffer addOffer(UnitMarketType type, int percent) {
        UnitMarketOffer offer = new UnitMarketOffer(type, UnitType.MEK, griffin, percent, TRANSIT_DAYS,
              campaign.getCampaignOptions());
        offers.add(offer);
        return offer;
    }

    private void purchase(boolean payForUnits, Money funds, int roll) throws Exception {
        campaign.getCampaignOptions().set(CampaignOption.PAY_FOR_UNITS, payForUnits);
        finances.credit(TransactionType.STARTING_CAPITAL, campaign.getLocalDate(), funds, "Test funds");
        SwingUtilities.invokeAndWait(() -> {
            // Exercise selection and purchase without constructing the unit preview or loading window preferences.
            UnitMarketPane pane = new UnitMarketPane(null, campaign) {
                @Override
                protected void initialize() {
                    setMarketModel(new UnitMarketTableModel(offers, getCampaign().getPlayerForce().getFaction(),
                          getCampaign().getGameYear()));
                    setMarketTable(new JTable(getMarketModel()));
                }
            };
            pane.getMarketTable().setRowSelectionInterval(0, offers.size() - 1);
            try (MockedStatic<Compute> dice = mockStatic(Compute.class, CALLS_REAL_METHODS)) {
                dice.when(Compute::d6).thenReturn(roll);
                pane.purchaseSelectedOffers();
            }
        });
    }

    @ParameterizedTest
    @ValueSource(ints = { 100_000, 10_000_000 })
    void freePurchaseKeepsMarketDeliveryAndCannotBeRefunded(int funds) throws Exception {
        addOffer(OPEN, 100);
        purchase(false, Money.of(funds), 3);

        assertTrue(offers.isEmpty());
        assertEquals(1, campaign.getUnits().size());
        Unit unit = campaign.getUnits().iterator().next();
        assertEquals(TRANSIT_DAYS, unit.getDaysToArrival());
        assertEquals(PartQuality.QUALITY_C, unit.getQuality());
        assertEquals(Money.zero(), unit.getAmountPaid());
        assertEquals(Money.of(funds), finances.getBalance());

        campaign.getCampaignOptions().set(CampaignOption.PAY_FOR_UNITS, true);
        campaign.getQuartermaster().cancelUnitOrder(unit);
        assertTrue(campaign.getUnits().isEmpty());
        assertEquals(Money.of(funds), finances.getBalance());
        assertEquals(1, finances.getTransactions().size());
    }

    @Test
    void paidPurchaseSkipsUnaffordableOfferButBuysNextAtMarketPrice() throws Exception {
        UnitMarketOffer expensive = addOffer(OPEN, 110);
        UnitMarketOffer affordable = addOffer(BLACK_MARKET, 60);
        Money price = affordable.getPrice(campaign.getPlayerForce().getFaction(), campaign.getGameYear());
        purchase(true, price, 3);

        assertEquals(List.of(expensive), offers);
        assertEquals(1, campaign.getUnits().size());
        assertEquals(price, campaign.getUnits().iterator().next().getAmountPaid());
        assertEquals(Money.zero(), finances.getBalance());
        assertEquals(TransactionType.UNIT_PURCHASE, finances.getTransactions().getLast().getType());
    }

    @ParameterizedTest
    @CsvSource({ "false, 1", "false, 2", "true, 1", "true, 2" })
    void swindleAlwaysConsumesOfferButOnlyCostsMoneyWhenPaying(boolean payForUnits, int roll) throws Exception {
        UnitMarketOffer offer = addOffer(BLACK_MARKET, 60);
        Money price = offer.getPrice(campaign.getPlayerForce().getFaction(), campaign.getGameYear());
        purchase(payForUnits, price, roll);

        assertTrue(offers.isEmpty());
        assertTrue(campaign.getUnits().isEmpty());
        assertEquals(payForUnits ? 2 : 1, finances.getTransactions().size());
        assertEquals(payForUnits ? price.minus(price.dividedBy(roll)) : price, finances.getBalance());
        String report = getText(payForUnits ? "UnitMarketPane.BlackMarketSwindled.report" :
                                      "UnitMarketPane.BlackMarketSwindledNoPayment.report");
        assertTrue(Arrays.stream(DailyReportType.values())
                         .anyMatch(type -> campaign.getDailyReportLog().getHtml(type).contains(report)));
    }
}
