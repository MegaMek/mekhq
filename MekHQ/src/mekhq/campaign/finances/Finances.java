/*
 * Copyright (c) 2009 - Jay Lawson (jaylawson39 at yahoo.com). All Rights Reserved.
 * Copyright (C) 2013-2026 The MegaMek Team. All Rights Reserved.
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

import static mekhq.campaign.enums.DailyReportType.FINANCES;
import static mekhq.campaign.enums.DailyReportType.PERSONNEL;
import static mekhq.campaign.finances.WeeklyNetWorth.parseWeeklyNetWorthFromXML;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;
import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.messageSurroundedBySpanWithColor;

import java.io.BufferedWriter;
import java.io.File;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import jakarta.annotation.Nullable;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.loans.LoanDefaultedEvent;
import mekhq.campaign.events.transactions.TransactionCreditEvent;
import mekhq.campaign.events.transactions.TransactionDebitEvent;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.MissionStatus;
import mekhq.campaign.mission.contract.contractSpecialRules.ContractSupportPayments;
import mekhq.campaign.personnel.Person;
import mekhq.io.FileType;
import mekhq.utilities.MHQXMLUtility;
import mekhq.utilities.ReportingUtilities;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class Finances {
    private static final MMLogger LOGGER = MMLogger.create(Finances.class);

    private static final String RESOURCE_BUNDLE = "mekhq.resources.Finances";
    private final transient ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.Finances",
          MekHQ.getMHQOptions().getLocale());

    private List<Transaction> transactions;
    private List<Loan> loans;
    private List<Asset> assets;
    private int loanDefaults;
    private int failedCollateral;
    private LocalDate wentIntoDebt;

    private List<WeeklyNetWorth> netWorthOverTime;

    private Money balance;
    private int transactionSize = -1;

    public Finances() {
        transactions = new ArrayList<>();
        loans = new ArrayList<>();
        assets = new ArrayList<>();
        loanDefaults = 0;
        failedCollateral = 0;
        wentIntoDebt = null;
        netWorthOverTime = new ArrayList<>();
    }

    public List<Transaction> getTransactions() {
        return transactions;
    }

    public void setTransactions(final List<Transaction> transactions) {
        this.transactions = transactions;
    }

    public List<Loan> getLoans() {
        return loans;
    }

    public void setLoans(final List<Loan> loans) {
        this.loans = loans;
    }

    public List<Asset> getAssets() {
        return assets;
    }

    public void setAssets(final List<Asset> assets) {
        this.assets = assets;
    }

    public int getLoanDefaults() {
        return loanDefaults;
    }

    public void setLoanDefaults(final int loanDefaults) {
        this.loanDefaults = loanDefaults;
    }

    public int getFailedCollateral() {
        return failedCollateral;
    }

    public void setFailedCollateral(final int failedCollateral) {
        this.failedCollateral = failedCollateral;
    }

    public @Nullable LocalDate getWentIntoDebt() {
        return wentIntoDebt;
    }

    public void setWentIntoDebt(final @Nullable LocalDate wentIntoDebt) {
        this.wentIntoDebt = wentIntoDebt;
    }

    public List<WeeklyNetWorth> getNetWorthOverTime() {
        return netWorthOverTime;
    }

    public void setNetWorthOverTime(List<WeeklyNetWorth> netWorthOverTime) {
        this.netWorthOverTime = netWorthOverTime;
    }

    public void addWeeklyNetWorth(LocalDate date, Money amount) {
        if (netWorthOverTime.size() == (52 * 10)) { //keep about 10 years max TODO add option to select number of years
            netWorthOverTime.removeFirst();
        }
        this.netWorthOverTime.add(new WeeklyNetWorth(date, amount));
    }

    /**
     * Current campaign balance. Will calculate the current campaign balance based on the campaign's transactions.
     * Cached using the current transaction count.
     *
     * @return current balance (Money)
     *
     * @see #clearCachedBalance()
     */
    public Money getBalance() {
        Money newBalance = Money.zero();

        // If our # of transactions matches what we expect, and the balance isn't null, we should return the cached balance:
        if (transactions.size() == transactionSize && balance != null) {
            return newBalance.plus(balance);
        }

        // Recalculate the current balance
        newBalance = newBalance.plus(transactions.stream().map(Transaction::getAmount).collect(Collectors.toList()));

        // Update our cached balance & note the transactions size.
        balance = Money.zero();
        balance = balance.plus(newBalance);
        transactionSize = transactions.size();

        return newBalance;
    }

    /**
     * Next time getBalance() is called force it to recalculate the current balance Should be called if transactions are
     * modified or deleted. Should not be needed when adding new transactions - the balance should automatically
     * recalculate.
     *
     * @see #getBalance()
     */
    public void clearCachedBalance() {
        transactionSize = -1;
    }

    public Money getLoanBalance() {
        Money balance = Money.zero();
        return balance.plus(loans.stream().map(Loan::determineRemainingValue).collect(Collectors.toList()));
    }

    /**
     * Checks whether the company currently has any active loans.
     *
     * @return {@code true} if the loan balance is positive, {@code false} otherwise
     */
    public boolean hasActiveLoans() {
        return getLoanBalance().isPositive();
    }

    public int getFullYearsInDebt(LocalDate date) {
        if (wentIntoDebt == null) {
            return 0;
        } else {
            return Math.toIntExact(ChronoUnit.YEARS.between(wentIntoDebt, date));
        }
    }

    public int getPartialYearsInDebt(LocalDate date) {
        if (wentIntoDebt != null) {
            Period period = Period.between(wentIntoDebt, date);
            if ((period.getMonths() > 0) || (period.getDays() > 0)) {
                return 1;
            }
        }

        return 0;
    }

    /**
     * Debits (removes) money from the campaign's balance. Consider the debit method that takes a Map of Person to Money
     * if this debit is for paying your crew.
     *
     * @param type   TransactionType being debited
     * @param date   when the transaction occurred
     * @param amount Money to remove from the campaign's balance
     * @param reason String displayed in the ledger
     *
     * @return true if the transaction succeeds, false if it doesn't, such as from insufficient balance
     */
    public boolean debit(final TransactionType type, final LocalDate date, final Money amount, final String reason) {
        if (getBalance().isLessThan(amount)) {
            return false;
        }
        Transaction t = new Transaction(type, date, amount.multipliedBy(-1), reason);
        transactions.add(t);
        if ((wentIntoDebt != null) && !hasActiveLoans()) {
            wentIntoDebt = null;
        }
        MekHQ.triggerEvent(new TransactionDebitEvent(t));
        return true;
    }


    /**
     * Debits (removes) money from the campaign's balance. When debiting money to people in the Campaign, if
     * TrackTotalEarnings is true we'll want to pay each Person what they're owed. Use this method to debit (remove)
     * money from your Campaign's balance while paying it to the provided people (Person) in the individualPayoutsMap.
     *
     * @param type                 TransactionType being debited
     * @param date                 when the transaction occurred
     * @param amount               total money - it's usually displayed outside of this method
     * @param reason               String displayed in the ledger
     * @param individualPayouts    Map of Person to the Money they're owed
     * @param isTrackTotalEarnings true if we want to apply earnings to individual people (Person)
     *
     * @return true if the transaction succeeds, false if it doesn't, such as from insufficient balance
     */
    public boolean debit(final TransactionType type, final LocalDate date, Money amount, String reason,
          Map<Person, Money> individualPayouts, boolean isTrackTotalEarnings) {
        if (debit(type, date, amount, reason)) {
            if (isTrackTotalEarnings && !individualPayouts.isEmpty()) {
                for (Person person : individualPayouts.keySet()) {
                    Money payout = individualPayouts.get(person);
                    if (person != null) { // Null person will be used for temp personnel
                        person.payPerson(payout);
                    }
                }
            } else {
                LOGGER.error("Individual Payouts is Empty! Transaction Type: {} Date: {} Reason: {}",
                      type,
                      date,
                      reason);
            }
            return true;
        }

        return false;
    }

    public void credit(final TransactionType type, final LocalDate date, final Money amount, final String reason) {
        Transaction t = new Transaction(type, date, amount, reason);
        transactions.add(t);
        if ((wentIntoDebt == null) && hasActiveLoans()) {
            wentIntoDebt = date;
        }
        MekHQ.triggerEvent(new TransactionCreditEvent(t));
    }

    /**
     * This function will update the starting amount to the current balance and clear transactions. This will be called
     * at the beginning of each new financial term
     */
    public void newFiscalYear(final Campaign campaign) {
        if (campaign.getCampaignOptions().get(CampaignOption.NEW_FINANCIAL_YEAR_FINANCES_TO_CSV_EXPORT)) {
            final String exportFileName = campaign.getPlayerForce().getName() +
                                                " Finances for " +
                                                campaign.getCampaignOptions()
                                                      .get(CampaignOption.FINANCIAL_YEAR_DURATION)
                                                      .getExportFilenameDateString(campaign.getLocalDate()) +
                                                '.' +
                                                FileType.CSV.getRecommendedExtension();
            exportFinancesToCSV(new File(MekHQ.getCampaignsDirectory().getValue(), exportFileName).getPath(),
                  FileType.CSV.getRecommendedExtension());
        }

        Money carryover = getBalance();
        transactions = new ArrayList<>();
        clearCachedBalance();

        credit(TransactionType.FINANCIAL_TERM_END_CARRYOVER,
              campaign.getLocalDate(),
              carryover,
              resourceMap.getString("FinancialTermEndCarryover.finances"));
    }

    public void addLoan(Loan loan) {
        loans.add(loan);
    }

    public void addReportInsufficientFunds(Campaign campaign, String report) {
        String stringToColor = String.format(resourceMap.getString("InsufficientFunds.text"), report);
        String colorToUse = getNegativeColor();
        campaign.addReport(FINANCES, messageSurroundedBySpanWithColor(colorToUse, stringToColor));
    }

    /**
     * Closes the previous financial term before crediting contract pay and distributing shares. Run before rentals
     * and unit maintenance so they can use the remaining proceeds.
     */
    public void startDay(final Campaign campaign, final LocalDate today) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        boolean isNewYear = campaignOptions.get(CampaignOption.FINANCIAL_YEAR_DURATION).isEndOfFinancialYear(today);
        if (isNewYear) {
            // calculate profits
            Money profits = getProfits();
            campaign.addReport(FINANCES, String.format(resourceMap.getString("Profits.finances"),
                  profits.toAmountAndSymbolString()));

            // clear the ledger
            newFiscalYear(campaign);

            // pay taxes
            if ((campaignOptions.get(CampaignOption.USE_TAXES)) && (!profits.isZero())) {
                payTaxes(campaign, profits);
            }
        }

        // Handle contract payments
        if (today.getDayOfMonth() == 1) {
            for (AbstractContract contract : campaign.getActiveContracts()) {
                // A breached contract pays nothing more, even if it is still running out its last day
                if (contract.getMandatedCompletionStatus() == MissionStatus.BREACH) {
                    continue;
                }

                credit(TransactionType.CONTRACT_PAYMENT,
                      today,
                      contract.getMonthlyPayOut(),
                      String.format(resourceMap.getString("MonthlyContractPayment.text"), contract.getName()));
                campaign.addReport(FINANCES, String.format(resourceMap.getString("ContractPaymentCredit.text"),
                      contract.getMonthlyPayOut().toAmountAndSymbolString(),
                      contract.getHyperlinkedName()));

                payoutShares(campaign, contract, today);
            }
        }
    }

    /**
     * Processes assets, recurring expenses, loans and net worth after unit upkeep and procurement.
     */
    public void finishDay(final Campaign campaign, final LocalDate yesterday, final LocalDate today) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        boolean isNewMonth = today.getDayOfMonth() == 1;
        boolean isMonday = today.getDayOfWeek() == DayOfWeek.MONDAY;
        Accountant accountant = campaign.getAccountant();

        // Handle assets
        getAssets().forEach(asset -> asset.processNewDay(campaign, yesterday, today, this));

        // Handle peacetime operating expenses, payroll, and loan payments
        if (isNewMonth) {
            boolean isChargingPeacetimeCost = campaignOptions.isChargingPeacetimeCost() && accountant.isForceAtPeace();
            boolean isChargingSpareParts = isChargingPeacetimeCost && campaignOptions.isChargingPeacetimeSpareParts();
            boolean isChargingTrainingMunitions = isChargingPeacetimeCost && campaignOptions.isChargingPeacetimeTrainingMunitions();
            boolean isChargingFuel = isChargingPeacetimeCost && campaignOptions.isChargingPeacetimeFuel();
            if (isChargingSpareParts || isChargingTrainingMunitions || isChargingFuel) {
                if (!campaignOptions.get(CampaignOption.SHOW_PEACETIME_COST)) {
                    // Do not include salaries as that will be tracked below
                    Money peacetimeCost = accountant.getPeacetimeCost(false);

                    if (debit(TransactionType.MAINTENANCE,
                          today,
                          peacetimeCost,
                          resourceMap.getString("PeacetimeCosts.title"))) {
                        campaign.addReport(FINANCES, String.format(resourceMap.getString("PeacetimeCosts.text"),
                              peacetimeCost.toAmountAndSymbolString()));
                    } else {
                        addReportInsufficientFunds(campaign, resourceMap.getString("OperatingCosts.text"));
                    }
                } else {
                    if (isChargingSpareParts) {
                        Money sparePartsCost = accountant.getMonthlySpareParts();
                        if (debit(TransactionType.MAINTENANCE,
                              today,
                              sparePartsCost,
                              resourceMap.getString("PeacetimeCostsParts.title"))) {
                            campaign.addReport(FINANCES,
                                  String.format(resourceMap.getString("PeacetimeCostsParts.text"),
                                        sparePartsCost.toAmountAndSymbolString()));
                        } else {
                            addReportInsufficientFunds(campaign, resourceMap.getString("SpareParts.text"));
                        }
                    }

                    if (isChargingTrainingMunitions) {
                        Money ammoCost = accountant.getMonthlyAmmo();
                        if (debit(TransactionType.MAINTENANCE,
                              today,
                              ammoCost,
                              resourceMap.getString("PeacetimeCostsAmmunition.title"))) {
                            campaign.addReport(FINANCES,
                                  String.format(resourceMap.getString("PeacetimeCostsAmmunition.text"),
                                        ammoCost.toAmountAndSymbolString()));
                        } else {
                            addReportInsufficientFunds(campaign, resourceMap.getString("TrainingMunitions.text"));
                        }
                    }

                    if (isChargingFuel) {
                        Money fuelCost = accountant.getMonthlyFuel();
                        if (debit(TransactionType.MAINTENANCE,
                              today,
                              fuelCost,
                              resourceMap.getString("PeacetimeCostsFuel.title"))) {
                            campaign.addReport(FINANCES,
                                  String.format(resourceMap.getString("PeacetimeCostsFuel.text"),
                                        fuelCost.toAmountAndSymbolString()));
                        } else {
                            addReportInsufficientFunds(campaign, resourceMap.getString("Fuel.text"));
                        }
                    }
                }
            }

            if (campaignOptions.get(CampaignOption.PAY_FOR_SALARIES)) {

                Money payRollCost = accountant.getPayRoll();

                if (debit(TransactionType.SALARIES,
                      today,
                      payRollCost,
                      resourceMap.getString("Salaries.title"),
                      accountant.getPayRollSummary(),
                      campaignOptions.get(CampaignOption.TRACK_TOTAL_EARNINGS))) {
                    campaign.addReport(FINANCES, String.format(resourceMap.getString("Salaries.text"),
                          payRollCost.toAmountAndSymbolString()));

                } else {
                    addReportInsufficientFunds(campaign, resourceMap.getString("Payroll.text"));

                    if (campaignOptions.get(CampaignOption.USE_LOYALTY_MODIFIERS)) {
                        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
                            if (person.getStatus().isDepartedUnit()) {
                                continue;
                            }

                            if (person.getPrisonerStatus().isCurrentPrisoner()) {
                                continue;
                            }

                            person.performForcedDirectionLoyaltyChange(campaign, false, false, false);
                        }
                    }

                    ResourceBundle loyaltyChangeResources = ResourceBundle.getBundle("mekhq.resources.Personnel",
                          MekHQ.getMHQOptions().getLocale());

                    campaign.addReport(PERSONNEL,
                          String.format(loyaltyChangeResources.getString("loyaltyChangeGroup.text"),
                                ReportingUtilities.spanOpeningWithCustomColor(getNegativeColor()),
                                ReportingUtilities.CLOSING_SPAN_TAG));
                }
            }

            // Handle overhead expenses
            if (campaignOptions.isChargingOverhead()) {
                Money overheadCost = accountant.getOverheadExpenses();

                if (debit(TransactionType.OVERHEAD, today, overheadCost, resourceMap.getString("Overhead.title"))) {
                    campaign.addReport(FINANCES, String.format(resourceMap.getString("Overhead.text"),
                          overheadCost.toAmountAndSymbolString()));
                    ContractSupportPayments.reimburseMonthlyStraightSupport(campaign, overheadCost,
                          resourceMap.getString("OverheadCosts.text"));
                } else {
                    addReportInsufficientFunds(campaign, resourceMap.getString("OverheadCosts.text"));
                }
            }

            // Handle Hot Spots upkeep
            // A force with no Scale owes no upkeep, so there is nothing to charge or report
            Money hotSpotsUpkeepCost = campaignOptions.get(CampaignOption.PAY_FOR_HOT_SPOTS_UPKEEP)
                                             ? accountant.getHotSpotsUpkeepCosts()
                                             : Money.zero();
            if (hotSpotsUpkeepCost.isPositive()) {
                if (debit(TransactionType.MAINTENANCE,
                      today,
                      hotSpotsUpkeepCost,
                      getTextAt(RESOURCE_BUNDLE, "HotSpotsUpkeep.title"))) {
                    campaign.addReport(FINANCES, getFormattedTextAt(RESOURCE_BUNDLE, "HotSpotsUpkeep.text",
                          hotSpotsUpkeepCost.toAmountAndSymbolString()));
                } else {
                    addReportInsufficientFunds(campaign, getTextAt(RESOURCE_BUNDLE, "HotSpotsUpkeepCosts.text"));
                }
            }

            Money foodAndHousingExpenses = accountant.getMonthlyFoodAndHousingExpenses();
            if (!foodAndHousingExpenses.equals(Money.zero())) {
                if (debit(TransactionType.OVERHEAD,
                      today,
                      foodAndHousingExpenses,
                      resourceMap.getString("FoodAndHousing.title"))) {
                    campaign.addReport(FINANCES, String.format(resourceMap.getString("FoodAndHousing.text"),
                          foodAndHousingExpenses.toAmountAndSymbolString()));
                    ContractSupportPayments.reimburseMonthlyStraightSupport(campaign, foodAndHousingExpenses,
                          resourceMap.getString("HousingAndFoodCosts.text"));
                } else {
                    addReportInsufficientFunds(campaign, resourceMap.getString("HousingAndFoodCosts.text"));
                }
            }
        }

        List<Loan> newLoans = new ArrayList<>();
        for (Loan loan : getLoans()) {
            if (loan.checkLoanPayment(today)) {
                if (debit(TransactionType.LOAN_PAYMENT,
                      today,
                      loan.getPaymentAmount(),
                      String.format(resourceMap.getString("Loan.title"), loan))) {
                    campaign.addReport(FINANCES, resourceMap.getString("Loan.text"),
                          loan.getPaymentAmount().toAmountAndSymbolString(),
                          loan);
                    loan.paidLoan();
                } else {
                    campaign.addReport(FINANCES, "<font color='" +
                                                       MekHQ.getMHQOptions().getFontColorNegativeHexColor() +
                                                       "'>" +
                                                       resourceMap.getString("Loan.insufficient.report"),
                          loan,
                          "</font>",
                          loan.getPaymentAmount().toAmountAndSymbolString());
                    loan.setOverdue(true);
                }
            }

            if (loan.getRemainingPayments() > 0) {
                newLoans.add(loan);
            } else {
                campaign.addReport(FINANCES, resourceMap.getString("Loan.paid.report"), loan);
            }
        }

        if ((getWentIntoDebt() != null) && !hasActiveLoans()) {
            setWentIntoDebt(null);
        }

        loans = newLoans;

        //Create a starting datapoint when there are none so far, then add one each monday
        if (netWorthOverTime.isEmpty() || isMonday) {
            boolean alreadyRecordedToday = !netWorthOverTime.isEmpty() &&
                                                 netWorthOverTime.getLast().getDate().equals(campaign.getLocalDate());
            if (!alreadyRecordedToday) {
                FinancialReport financialReport = FinancialReport.calculate(campaign);
                addWeeklyNetWorth(campaign.getLocalDate(), financialReport.getNetWorth());
            }
        }
    }

    /**
     * Calculates the profits made by the campaign based on the transactions recorded.
     *
     * @return The profits made by the campaign, or zero if no profits were made.
     */
    public Money getProfits() {
        List<Money> startingCapital = getTransactions().stream()
                                            .filter(transaction -> (transaction.getType().isStartingCapital()) ||
                                                                         (transaction.getType()
                                                                                .isFinancialTermEndCarryover()))
                                            .map(Transaction::getAmount)
                                            .collect(Collectors.toList());

        Money profits = getBalance().minus(startingCapital);

        if (profits.isPositive()) {
            return profits;
        } else {
            return Money.zero();
        }
    }

    private void payoutShares(Campaign campaign, AbstractContract contract, LocalDate date) {
        if (!campaign.getCampaignOptions().get(CampaignOption.USE_SHARE_SYSTEM)) {
            return;
        }

        Money shares = contract.getMonthlyPayOut().multipliedBy(contract.getSharesPercent()).dividedBy(100);
        if (!shares.isGreaterThan(Money.zero())) {
            return;
        }

        if (debit(TransactionType.SALARIES, date, shares,
              String.format(resourceMap.getString("ContractSharePayment.text"), contract.getName()))) {
            campaign.addReport(FINANCES, resourceMap.getString("DistributedShares.text"),
                  shares.toAmountAndSymbolString());

            payOutSharesToPersonnel(campaign, shares);
        } else {
            campaign.addReport(FINANCES, messageSurroundedBySpanWithColor(getNegativeColor(),
                  String.format(resourceMap.getString("InsufficientFunds.text"),
                        resourceMap.getString("Shares.text"))));
            LOGGER.error("Attempted to payout share amount larger than the payment of the contract");
        }
    }

    /**
     * Distributes an already-debited share pot across the personnel holding shares, in proportion to how many each
     * holds.
     *
     * @param campaign where to pull personnel from
     * @param shares   total value of the shares to pay out
     */
    public void payOutSharesToPersonnel(Campaign campaign, Money shares) {
        boolean sharesForAll = campaign.getCampaignOptions().get(CampaignOption.SHARES_FOR_ALL);
        List<Person> shareholders = campaign.getPlayerForce().getHumanResources().getActivePersonnel(false, true);

        int numberOfShares = shareholders.stream()
                                   .mapToInt(person -> person.getNumShares(campaign, sharesForAll))
                                   .sum();
        if (numberOfShares <= 0) {
            return;
        }

        Money singleShare = shares.dividedBy(numberOfShares);
        for (Person person : shareholders) {
            person.payPersonShares(campaign, singleShare, sharesForAll);
        }
    }

    /**
     * Calculates and pays the taxes for the given campaign based on the profits.
     *
     * @param campaign The campaign for which taxes are to be paid.
     * @param profits  The profits made by the campaign.
     */
    private void payTaxes(Campaign campaign, Money profits) {
        Money taxAmount = profits.multipliedBy(campaign.getCampaignOptions().get(CampaignOption.TAXES_PERCENTAGE) *
                                                     0.01);
        debit(TransactionType.TAXES, campaign.getLocalDate(), taxAmount, resourceMap.getString("Taxes.finances"));
    }

    public Money checkOverdueLoanPayments(Campaign campaign) {
        List<Loan> newLoans = new ArrayList<>();
        Money overdueAmount = Money.zero();
        for (Loan loan : loans) {
            if (loan.isOverdue()) {
                if (debit(TransactionType.LOAN_PAYMENT,
                      campaign.getLocalDate(),
                      loan.getPaymentAmount(),
                      String.format(resourceMap.getString("Loan.title"), loan))) {
                    campaign.addReport(FINANCES, resourceMap.getString("Loan.text"),
                          loan.getPaymentAmount().toAmountAndSymbolString(),
                          loan);
                    loan.paidLoan();
                } else {
                    overdueAmount = overdueAmount.plus(loan.getPaymentAmount());
                }
            }
            if (loan.getRemainingPayments() > 0) {
                newLoans.add(loan);
            } else {
                campaign.addReport(FINANCES, resourceMap.getString("Loan.paid.report"), loan);
            }
        }
        loans = newLoans;
        if ((wentIntoDebt != null) && !hasActiveLoans()) {
            wentIntoDebt = null;
        }
        return overdueAmount;
    }

    public void removeLoan(Loan loan) {
        loans.remove(loan);
        if ((wentIntoDebt != null) && !hasActiveLoans()) {
            wentIntoDebt = null;
        }
    }

    public void defaultOnLoan(Loan loan, boolean paidCollateral) {
        loanDefaults++;
        if (!paidCollateral) {
            failedCollateral++;
        }
        removeLoan(loan);
        MekHQ.triggerEvent(new LoanDefaultedEvent(loan));
    }

    public Money getTotalLoanCollateral() {
        Money amount = Money.zero();
        return amount.plus(loans.stream().map(Loan::determineCollateralAmount).collect(Collectors.toList()));
    }

    public Money getTotalAssetValue() {
        Money amount = Money.zero();
        return amount.plus(assets.stream().map(Asset::getValue).collect(Collectors.toList()));
    }

    public Money getMaxCollateral(Campaign c) {
        return c.getAccountant().getTotalEquipmentValue().plus(getTotalAssetValue()).minus(getTotalLoanCollateral());
    }

    // region File I/O
    // region CSV
    public String exportFinancesToCSV(String path, String format) {
        String report;

        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(path));
              CSVPrinter csvPrinter = new CSVPrinter(writer,
                    CSVFormat.DEFAULT.builder()
                          .setHeader("Date", "Type", "Description", "Amount", "RunningTotal").get())) {
            Money runningTotal = Money.zero();
            for (Transaction transaction : getTransactions()) {
                runningTotal = runningTotal.plus(transaction.getAmount());
                csvPrinter.printRecord(MekHQ.getMHQOptions().getDisplayFormattedDate(transaction.getDate()),
                      transaction.getType(),
                      transaction.getDescription(),
                      transaction.getAmount(),
                      runningTotal.toAmountAndSymbolString());
            }

            csvPrinter.flush();

            report = String.format(resourceMap.getString("FinanceExport.format"), transactions.size());
        } catch (Exception ex) {
            LOGGER.error("Error exporting finances to {}", format, ex);
            report = "Error exporting finances. See log for details.";
        }

        return report;
    }
    // endregion CSV

    // region XML
    public void writeToXML(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "finances");
        if (!getTransactions().isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "transactions");
            for (final Transaction transaction : getTransactions()) {
                transaction.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "transactions");
        }

        if (!getLoans().isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "loans");
            for (final Loan loan : getLoans()) {
                loan.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "loans");
        }

        if (!getAssets().isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "assets");
            for (final Asset asset : getAssets()) {
                asset.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "assets");
        }
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "loanDefaults", getLoanDefaults());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "failedCollateral", getFailedCollateral());
        if (getWentIntoDebt() != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "wentIntoDebt", getWentIntoDebt());
        }
        if (!getNetWorthOverTime().isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "netWorthOverTime");
            for (final WeeklyNetWorth weeklyNetWorth : getNetWorthOverTime()) {
                weeklyNetWorth.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "netWorthOverTime");
        }
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "finances");
    }

    public static Finances generateInstanceFromXML(Node wn) {
        Finances retVal = new Finances();
        NodeList nl = wn.getChildNodes();
        for (int x = 0; x < nl.getLength(); x++) {
            Node wn2 = nl.item(x);
            try {
                switch (wn2.getNodeName()) {
                    case "transactions":
                        retVal.setTransactions(parseTransactionsFromXML(wn2));
                        break;
                    case "loans":
                        retVal.setLoans(parseLoansFromXML(wn2));
                        break;
                    case "assets":
                        retVal.setAssets(parseAssetsFromXML(wn2));
                        break;
                    case "loanDefaults":
                        retVal.setLoanDefaults(Integer.parseInt(wn2.getTextContent().trim()));
                        break;
                    case "failedCollateral":
                        retVal.setFailedCollateral(Integer.parseInt(wn2.getTextContent().trim()));
                        break;
                    case "wentIntoDebt":
                        retVal.setWentIntoDebt(MHQXMLUtility.parseDate(wn2.getTextContent().trim()));
                        break;
                    case "netWorthOverTime":
                        retVal.setNetWorthOverTime(parseWeeklyNetWorthFromXML(wn2));
                        break;
                    default:
                        break;
                }
            } catch (Exception ex) {
                LOGGER.error("", ex);
            }
        }

        return retVal;
    }

    private static List<Transaction> parseTransactionsFromXML(final Node wn) {
        if (!wn.hasChildNodes()) {
            return new ArrayList<>();
        }

        // Walk the siblings rather than indexing getChildNodes(): each child's own NodeList can take this list's
        // shared Xerces cache, after which every getLength() and item(x) re-walks the list from the start, making
        // a large campaign's load quadratic in the number of transactions
        List<Transaction> transactions = new ArrayList<>();
        for (Node node = wn.getFirstChild(); node != null; node = node.getNextSibling()) {
            if ("transaction".equals(node.getNodeName())) {
                transactions.add(Transaction.generateInstanceFromXML(node));
            }
        }
        return transactions;
    }

    private static List<Loan> parseLoansFromXML(final Node wn) {
        if (!wn.hasChildNodes()) {
            return new ArrayList<>();
        }

        final NodeList nl = wn.getChildNodes();
        return IntStream.range(0, nl.getLength())
                     .mapToObj(nl::item)
                     .filter(node -> "loan".equals(node.getNodeName()))
                     .map(Loan::generateInstanceFromXML)
                     .collect(Collectors.toList());
    }

    private static List<Asset> parseAssetsFromXML(final Node wn) {
        if (!wn.hasChildNodes()) {
            return new ArrayList<>();
        }

        final NodeList nl = wn.getChildNodes();
        return IntStream.range(0, nl.getLength())
                     .mapToObj(nl::item)
                     .filter(node -> "asset".equals(node.getNodeName()))
                     .map(Asset::generateInstanceFromXML)
                     .collect(Collectors.toList());
    }

    // endregion XML
    // endregion File I/O
}
