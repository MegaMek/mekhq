/*
 * Copyright (C) 2019-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.finances;

import java.util.stream.Collectors;

import megamek.common.battleArmor.BattleArmor;
import megamek.common.units.Aero;
import megamek.common.units.Dropship;
import megamek.common.units.Infantry;
import megamek.common.units.Jumpship;
import megamek.common.units.Mek;
import megamek.common.units.ProtoMek;
import megamek.common.units.Tank;
import mekhq.campaign.Campaign;
import mekhq.campaign.LocalWarehouse;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.mission.contract.AbstractContract;

public class FinancialReport {
    private Money assets = Money.zero();
    private final Money liabilities = Money.zero();
    private Money cash = Money.zero();
    private Money loans = Money.zero();
    private Money mek = Money.zero();
    private Money vee = Money.zero();
    private Money ba = Money.zero();
    private Money infantry = Money.zero();
    private Money smallCraft = Money.zero();
    private Money largeCraft = Money.zero();
    private Money proto = Money.zero();
    private Money spareParts = Money.zero();
    private Money coSpareParts = Money.zero();
    private Money coFuel = Money.zero();
    private Money coAmmo = Money.zero();
    private Money maintenance = Money.zero();
    private Money salaries = Money.zero();
    private Money overhead = Money.zero();
    private Money hotSpotsUpkeep = Money.zero();
    private Money contracts = Money.zero();
    private Money rentals = Money.zero();
    private Money foodAndHousing = Money.zero();

    public Money getNetWorth() {
        return getTotalAssets().minus(getTotalLiabilities());
    }

    public Money getTotalAssets() {
        return assets.plus(cash).plus(mek).plus(vee).plus(ba).plus(infantry).plus(largeCraft)
                     .plus(smallCraft).plus(proto).plus(spareParts);
    }

    public Money getTotalLiabilities() {
        return liabilities.plus(loans);
    }

    public Money getMonthlyIncome() {
        return contracts;
    }

    public Money getMonthlyExpenses() {
        return maintenance.plus(salaries)
                     .plus(overhead)
                     .plus(hotSpotsUpkeep)
                     .plus(coSpareParts)
                     .plus(coAmmo)
                     .plus(coFuel)
                     .plus(rentals)
                     .plus(foodAndHousing);
    }

    public Money getCash() {
        return cash;
    }

    public Money getLoans() {
        return loans;
    }

    public Money getContracts() {
        return contracts;
    }

    public Money getOverheadCosts() {
        return overhead;
    }

    /**
     * @return the monthly Hot Spots upkeep cost
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Money getHotSpotsUpkeepCosts() {
        return hotSpotsUpkeep;
    }

    public Money getSalaries() {
        return salaries;
    }

    public Money getMaintenance() {
        return maintenance;
    }

    public Money getMonthlyAmmoCosts() {
        return coAmmo;
    }

    public Money getMonthlyFuelCosts() {
        return coFuel;
    }

    public Money getMonthlySparePartCosts() {
        return coSpareParts;
    }

    public Money getSparePartsValue() {
        return spareParts;
    }

    public Money getProtoMekValue() {
        return proto;
    }

    public Money getLargeCraftValue() {
        return largeCraft;
    }

    public Money getSmallCraftValue() {
        return smallCraft;
    }

    public Money getInfantryValue() {
        return infantry;
    }

    public Money getBattleArmorValue() {
        return ba;
    }

    public Money getVeeValue() {
        return vee;
    }

    public Money getMekValue() {
        return mek;
    }

    public Money getRentals() {
        return rentals;
    }

    public Money getFoodAndHousing() {return foodAndHousing;}

    public static FinancialReport calculate(Campaign campaign) {
        FinancialReport financialReport = new FinancialReport();

        financialReport.cash = campaign.getPlayerForce().getFinances().getBalance();
        financialReport.loans = campaign.getPlayerForce().getFinances().getLoanBalance();
        financialReport.assets = campaign.getPlayerForce().getFinances().getTotalAssetValue();
        financialReport.rentals = campaign.getTotalRentFeesExcludingBays();

        campaign.getPlayerForce().allUnits().forEach(u -> {
            Money value = u.getSellValue();
            if (u.getEntity() instanceof Mek) {
                financialReport.mek = financialReport.mek.plus(value);
            } else if (u.getEntity() instanceof Tank) {
                financialReport.vee = financialReport.vee.plus(value);
            } else if (u.getEntity() instanceof BattleArmor) {
                financialReport.ba = financialReport.ba.plus(value);
            } else if (u.getEntity() instanceof Infantry) {
                financialReport.infantry = financialReport.infantry.plus(value);
            } else if (u.getEntity() instanceof Dropship
                             || u.getEntity() instanceof Jumpship) {
                financialReport.largeCraft = financialReport.largeCraft.plus(value);
            } else if (u.getEntity() instanceof Aero) {
                financialReport.smallCraft = financialReport.smallCraft.plus(value);
            } else if (u.getEntity() instanceof ProtoMek) {
                financialReport.proto = financialReport.proto.plus(value);
            }
        });

        for (LocalWarehouse warehouse : campaign.getPlayerForce().allWarehouses()) {
            financialReport.spareParts = financialReport.spareParts.plus(
                  warehouse.streamSpareParts()
                        .map(x -> x.getActualValue().multipliedBy(x.getQuantity()))
                        .collect(Collectors.toList()));
        }

        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        Accountant accountant = campaign.getAccountant();

        if (campaignOptions.isChargingMaintenance()) {
            financialReport.maintenance = accountant.getProjectedMonthlyMaintenanceCosts();
        }
        if (campaignOptions.get(CampaignOption.PAY_FOR_SALARIES)) {
            financialReport.salaries = accountant.getPayRoll();
        }
        if (campaignOptions.isChargingOverhead()) {
            financialReport.overhead = accountant.getOverheadExpenses();
        }
        if (campaignOptions.get(CampaignOption.PAY_FOR_HOT_SPOTS_UPKEEP)) {
            financialReport.hotSpotsUpkeep = accountant.getHotSpotsUpkeepCosts();
        }
        if (campaignOptions.isChargingPeacetimeCost() && accountant.isForceAtPeace()) {
            if (campaignOptions.isChargingPeacetimeSpareParts()) {
                financialReport.coSpareParts = accountant.getMonthlySpareParts();
            }
            if (campaignOptions.isChargingPeacetimeTrainingMunitions()) {
                financialReport.coAmmo = accountant.getMonthlyAmmo();
            }
            if (campaignOptions.isChargingPeacetimeFuel()) {
                financialReport.coFuel = accountant.getMonthlyFuel();
            }
        }

        financialReport.contracts = financialReport.contracts.plus(
              campaign.getActiveContracts()
                    .stream().map(AbstractContract::getMonthlyPayOut)
                    .collect(Collectors.toList()));

        if (campaignOptions.get(CampaignOption.PAY_FOR_FOOD) || campaignOptions.get(CampaignOption.PAY_FOR_HOUSING)) {
            financialReport.foodAndHousing = accountant.getMonthlyFoodAndHousingExpenses();
        }

        return financialReport;
    }
}
