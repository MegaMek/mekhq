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
package mekhq.campaign.mission.contract;

import static mekhq.MHQConstants.BATTLE_OF_TUKAYYID;
import static mekhq.campaign.mission.contract.contractData.ContractMoraleLevel.MAXIMUM_MORALE_LEVEL;
import static mekhq.campaign.mission.contract.contractData.ContractMoraleLevel.MINIMUM_MORALE_LEVEL;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import megamek.client.ui.util.PlayerColour;
import megamek.common.enums.SkillLevel;
import megamek.common.icons.Camouflage;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.JumpPath;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConCampaignState;
import mekhq.campaign.digitalGM.stratCon.SupportPointNegotiation;
import mekhq.campaign.finances.Money;
import mekhq.campaign.mission.contract.contractData.*;
import mekhq.campaign.mission.contract.contractGeneration.ChaosContractDeterminationScale;
import mekhq.campaign.mission.contract.contractGeneration.ChaosEmployerType;
import mekhq.campaign.mission.contract.io.ContractXmlCodec;
import mekhq.campaign.mission.scenarios.AtBScenario;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.mission.utilities.ContractUtilities;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.PlanetarySystem;

/**
 * This is the base template for all ChaosContract subclasses.
 *
 * <p>Note for reviewers: this is intended to be a pure data class, with no logic. The class that preceded it ended up
 * getting incredibly bloated with logic that ballooned the class into an unmanageable size. Please keep this class, and
 * its inheritors, as thin as possible.</p>
 */
public abstract class AbstractContract {
    /**
     * Support points negotiable per required combat team at the start of a contract. Sole definition of the rule - read
     * it through {@link #getMaximumSupportPoints()} rather than recomputing it.
     */
    public static final int INITIAL_SUPPORT_POINTS_PER_COMBAT_TEAM = 3;
    /** The share of each monthly payment owed to shareholding personnel when the share system is enabled. */
    public static final int DEFAULT_SHARES_PERCENT = 30;
    /**
     * The {@link #getDeclaredCombatBonusScenarios() declared combat bonus scenarios} of a contract whose player has not
     * declared them.
     */
    public static final int UNDECLARED_COMBAT_BONUS_SCENARIOS = -1;

    private UUID contractId;
    private String contractName;
    /**
     * Whether {@link #contractName} is an operation codename (e.g. "Operation RED PLUNDER"), which is opposition-free,
     * rather than a descriptive title that names the enemy. A codename title stays visible even when the opposition is
     * hidden, since it reveals nothing about it.
     */
    private boolean nameIsOperationCodename;
    private @Nonnull String description = "";

    private EmployerData employerData;
    private EnemyData enemyData;

    private ContractTermsData contractTerms;
    private ContractObjectiveData objectiveData;
    private ContractFinanceData contractFinanceData;

    private @Nonnull Money salvagedByUnitValue = Money.zero();
    private @Nonnull Money salvagedByEmployerValue = Money.zero();
    private @Nonnull Money withheldSupportPayments = Money.zero();

    private MissionStatus missionStatus;
    /**
     * The outcome this contract must be recorded with when it is completed, overriding the outcome its performance
     * would otherwise recommend. {@code null} when the contract's performance decides.
     */
    private @Nullable MissionStatus mandatedCompletionStatus;
    /**
     * The first day of the contract's emergency extension (see
     * {@link mekhq.campaign.mission.contract.utilities.ContractEmergencyExtension}), or {@code null} if it has never
     * been extended. An extension moves the end date and recomputes the length, so this is the only record of where the
     * agreed term ended. Extended more than once, it keeps the first.
     */
    private @Nullable LocalDate emergencyExtensionStartDate;
    /**
     * Whether the enemy has raided this garrison-type contract yet (see
     * {@link mekhq.campaign.mission.contract.utilities.MHQMorale#checkMorale}). The first raid brings a Batchall.
     */
    private boolean hasBeenRaided = false;
    private ContractScheduleData scheduleData;
    private SystemsTargetData systemsTargetData;

    private RentedFacilitiesData rentedFacilitiesData;
    private NonNegotiableTermsData nonNegotiableTermsData;
    private ActiveNegotiationData activeNegotiationData;

    private @Nonnull MoraleData moraleData = new MoraleData(ContractMoraleLevel.STALEMATE);
    private NegotiationData negotiationData;
    private Person playerNegotiator;

    private int sharesPercent = DEFAULT_SHARES_PERCENT;

    /**
     * Running tally for the {@link ChaosObjectiveSpecialRules#END_CONTRACT_AFTER_TWO_CONSECUTIVE_TRACKS} special rule.
     */
    private int consecutiveTrackResultTally = 0;
    private final EnumSet<ObfuscatableIntel> obfuscatedIntel = EnumSet.noneOf(ObfuscatableIntel.class);
    private final EnumSet<ContractCharacteristic> characteristics = EnumSet.noneOf(ContractCharacteristic.class);

    private StratConCampaignState stratConCampaignState;
    // Scale, required combat elements, required victory points, track count, and the scenario schedule - the contract's
    // scenario-generation parameters, bundled together. Immutable like the other data records, so the scalar setters
    // below replace it with a one-field-changed copy.
    private ContractIntensityData intensityData = new ContractIntensityData();
    private ContractNature nature = ContractNature.NORMAL;

    private final List<Scenario> scenarios = new ArrayList<>();

    /*
     * This is a transient variable meant to keep track of a single jump path while the contract runs through initial
     * calculations, as the same jump path is referenced multiple times and calculating it each time is expensive. No
     * need to preserve it in save data.
     */
    private transient JumpPath cachedJumpPath;
    private transient int cachedContractDifficulty;

    /**
     * Marks a legacy contract that was still active when converted on load, and therefore force-closed by the legacy
     * handler. Transient; set during legacy conversion and consumed by the post-load pass, which uses it to
     * auto-resolve any prisoners still held once the closed-out contracts are settled. See
     * {@link #wasClosedOutActiveOnLoad()}.
     */
    private transient boolean closedOutActiveOnLoad;

    /**
     * The id of {@link #playerNegotiator} as read from a save, held until it can be resolved.
     *
     * <p>Contracts are written inside {@code <info>}, which the loader parses before the personnel roster exists, so
     * the negotiator cannot be looked up while the contract itself is being read. The codec stashes the raw id here and
     * the loader resolves it in a post-load pass once the whole save has been read. Never serialized - the negotiator
     * is written from {@link #playerNegotiator}.</p>
     */
    private transient UUID pendingPlayerNegotiatorId;
    private transient Double pendingLegacySettlementMultiplier;
    private transient CampaignOptions campaignOptions;
    /** Salvage rights multiplier from the Scale taper; 1.0 for contracts signed without it */
    private double salvageTaperMultiplier = 1.0;
    /**
     * How many combat bonus scenarios the player has declared this contract will offer, for a contract played without
     * StratCon; {@link #UNDECLARED_COMBAT_BONUS_SCENARIOS} until they declare it.
     */
    private int declaredCombatBonusScenarios = UNDECLARED_COMBAT_BONUS_SCENARIOS;

    /**
     * The player's response to their employer losing control of this contract's planet, chosen in the end-of-day nag
     * and applied as the new day is processed. Transient; the choice and the day advance happen together.
     */
    private transient @Nullable PlanetLossResponse pendingPlanetLossResponse;

    public @Nonnull List<Scenario> getScenarios() {
        return scenarios;
    }

    /**
     * Don't use this method directly as it will not add an id to the added scenario. Use Campaign#AddScenario instead
     *
     * @param scenario the scenario to add this mission
     */
    public void addScenario(final Scenario scenario) {
        scenario.setMissionId(getId());
        getScenarios().add(scenario);
    }

    public List<Scenario> getVisibleScenarios() {
        List<Scenario> filteredScenarios = new ArrayList<>();

        for (Scenario scenario : getScenarios()) {
            if (!scenario.isCloaked()) {
                filteredScenarios.add(scenario);
            }
        }

        return filteredScenarios;
    }

    public List<Scenario> getCurrentScenarios() {
        List<Scenario> filteredScenarios = new ArrayList<>();

        for (Scenario scenario : getScenarios()) {
            if (scenario.getStatus().isCurrent()) {
                filteredScenarios.add(scenario);
            }
        }

        return filteredScenarios;
    }

    public List<Scenario> getCompletedScenarios() {
        List<Scenario> filteredScenarios = new ArrayList<>();

        for (Scenario scenario : getScenarios()) {
            if (!scenario.getStatus().isCurrent()) {
                filteredScenarios.add(scenario);
            }
        }

        return filteredScenarios;
    }

    public List<AtBScenario> getCurrentAtBScenarios() {
        List<AtBScenario> filteredScenarios = new ArrayList<>();

        for (Scenario scenario : getScenarios()) {
            if (scenario instanceof AtBScenario atBScenario && atBScenario.getStatus().isCurrent()) {
                filteredScenarios.add(atBScenario);
            }
        }

        return filteredScenarios;
    }

    public void clearScenarios() {
        scenarios.clear();
    }

    public UUID getId() {
        return contractId;
    }

    public void setContractId(UUID contractId) {
        this.contractId = contractId;
    }

    public String getName() {
        return contractName;
    }

    public void setContractName(String contractName) {
        this.contractName = contractName;
    }

    /**
     * @return {@code true} if this contract's name is an operation codename (opposition-free), rather than a descriptive
     *       title that names the enemy. Such a title stays visible even when the opposition is hidden.
     */
    public boolean isNameOperationCodename() {
        return nameIsOperationCodename;
    }

    public void setNameOperationCodename(boolean nameIsOperationCodename) {
        this.nameIsOperationCodename = nameIsOperationCodename;
    }

    /**
     * @return the contract's name, so UI components that render a contract directly (such as the Briefing Room's
     *       current-mission selector) show it by name rather than by object identity
     */
    @Override
    public String toString() {
        return getName();
    }

    /**
     * Returns the name of this object as an HTML hyperlink.
     *
     * <p>The hyperlink is formatted with a "MISSION:" protocol prefix followed by the object's ID. This allows UI
     * components that support HTML to render the name as a clickable link, which can be used to navigate to or focus on
     * this specific object when clicked.</p>
     *
     * @return An HTML formatted string containing the object's name as a hyperlink with its ID
     *
     * @author Illiani
     * @since 0.50.05
     */
    public String getHyperlinkedName() {
        return String.format("<a href='MISSION:%s'>%s</a>", getId(), getName());
    }

    public @Nonnull String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public EmployerData getEmployerData() {
        return employerData;
    }

    public void setEmployerData(EmployerData employerData) {
        this.employerData = employerData;
    }

    public EnemyData getEnemyData() {
        return enemyData;
    }

    public void setEnemyData(EnemyData enemyData) {
        this.enemyData = enemyData;
    }

    public ContractTermsData getContractTerms() {
        return contractTerms;
    }

    public void setContractTerms(ContractTermsData contractTerms) {
        this.contractTerms = contractTerms;
    }

    /**
     * @return the random flavor characteristics this contract carries (an at-most-one-per-category set). The returned
     *       set is the contract's own, live {@link EnumSet}; callers must not mutate it - use
     *       {@link #setCharacteristics(Collection)}.
     */
    public EnumSet<ContractCharacteristic> getCharacteristics() {
        return characteristics;
    }

    /** Replaces this contract's characteristics with the supplied collection. */
    public void setCharacteristics(Collection<ContractCharacteristic> newCharacteristics) {
        characteristics.clear();
        characteristics.addAll(newCharacteristics);
    }

    /** @return {@code true} if this contract carries the given characteristic */
    public boolean hasCharacteristic(ContractCharacteristic characteristic) {
        return characteristics.contains(characteristic);
    }

    /**
     * @return the single characteristic this contract carries from the given category, or {@code null} if none. At most
     *       one characteristic per category is ever present, so the first match is the only match.
     */
    public @Nullable ContractCharacteristic getCharacteristic(ContractCharacteristic.Category category) {
        for (ContractCharacteristic characteristic : characteristics) {
            if (characteristic.getCategory() == category) {
                return characteristic;
            }
        }
        return null;
    }

    public ContractObjectiveData getObjectiveData() {
        return objectiveData;
    }

    public void setObjectiveData(ContractObjectiveData objectiveData) {
        this.objectiveData = objectiveData;
    }

    public ContractFinanceData getContractFinanceData() {
        return contractFinanceData;
    }

    public void setContractFinanceData(ContractFinanceData contractFinanceData) {
        this.contractFinanceData = contractFinanceData;
    }

    public void updateMonthlyPay(Money newMoney) {
        contractFinanceData = contractFinanceData.withMonthlyPay(newMoney);
    }

    public void updateTransportPay(Money newMoney) {
        contractFinanceData = contractFinanceData.withTransport(newMoney);
    }

    public void updateCombatPay(Money newMoney) {
        contractFinanceData = contractFinanceData.withCombatPay(newMoney);
    }

    /**
     * @return this contract's status, or {@code null} for a market offer that has not been accepted - an offer is not a
     *       mission yet, and {@link ContractXmlCodec} persists the absent status as such
     */
    public @Nullable MissionStatus getStatus() {
        return missionStatus;
    }

    public void setStatus(MissionStatus missionStatus) {
        this.missionStatus = missionStatus;
    }

    /**
     * @return the outcome this contract must be recorded with on completion, or {@code null} when its performance
     *       decides
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable MissionStatus getMandatedCompletionStatus() {
        return mandatedCompletionStatus;
    }

    /**
     * @param mandatedCompletionStatus the outcome this contract must be recorded with on completion, or {@code null} to
     *                                 let its performance decide
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setMandatedCompletionStatus(@Nullable MissionStatus mandatedCompletionStatus) {
        this.mandatedCompletionStatus = mandatedCompletionStatus;
    }

    /**
     * @return the first day of the contract's emergency extension, or {@code null} if it has never been extended
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable LocalDate getEmergencyExtensionStartDate() {
        return emergencyExtensionStartDate;
    }

    /**
     * @param emergencyExtensionStartDate the first day of the contract's emergency extension, or {@code null} if it has
     *                                    never been extended
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setEmergencyExtensionStartDate(@Nullable LocalDate emergencyExtensionStartDate) {
        this.emergencyExtensionStartDate = emergencyExtensionStartDate;
    }

    /**
     * @return {@code true} if the enemy has raided this garrison-type contract yet
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean hasBeenRaided() {
        return hasBeenRaided;
    }

    /**
     * @param hasBeenRaided whether the enemy has raided this garrison-type contract yet
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setHasBeenRaided(boolean hasBeenRaided) {
        this.hasBeenRaided = hasBeenRaided;
    }

    /**
     * @return the player's pending response to their employer losing control of this contract's planet, or
     *       {@code null} when there is none
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable PlanetLossResponse getPendingPlanetLossResponse() {
        return pendingPlanetLossResponse;
    }

    /**
     * @param pendingPlanetLossResponse the player's response to their employer losing control of this contract's
     *                                  planet, or {@code null} to clear it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setPendingPlanetLossResponse(@Nullable PlanetLossResponse pendingPlanetLossResponse) {
        this.pendingPlanetLossResponse = pendingPlanetLossResponse;
    }

    public ContractScheduleData getScheduleData() {
        return scheduleData;
    }

    public void setScheduleData(ContractScheduleData scheduleData) {
        this.scheduleData = scheduleData;
    }

    public void updateScheduleData(@Nullable LocalDate newStartDate, @Nullable LocalDate newEndDate) {
        ContractScheduleData updated = scheduleData;
        if (newStartDate != null) {
            updated = updated.withStartDate(newStartDate);
        }
        if (newEndDate != null) {
            updated = updated.withEndDate(newEndDate);
        }
        setScheduleData(updated);
    }

    public boolean isActiveOn(LocalDate date) {
        return scheduleData.isActiveOn(date);
    }

    public SystemsTargetData getSystemsTargetData() {
        return systemsTargetData;
    }

    public void setSystemsTargetData(SystemsTargetData systemsTargetData) {
        this.systemsTargetData = systemsTargetData;
    }

    public RentedFacilitiesData getRentedFacilitiesData() {
        return rentedFacilitiesData;
    }

    public void setRentedFacilitiesData(RentedFacilitiesData rentedFacilitiesData) {
        this.rentedFacilitiesData = rentedFacilitiesData;
    }

    public @Nullable NonNegotiableTermsData getNonNegotiableTermsData() {
        return nonNegotiableTermsData;
    }

    public void setNonNegotiableTermsData(NonNegotiableTermsData nonNegotiableTermsData) {
        this.nonNegotiableTermsData = nonNegotiableTermsData;
    }

    public @Nullable ActiveNegotiationData getActiveNegotiationData() {
        return activeNegotiationData;
    }

    public void setActiveNegotiationData(ActiveNegotiationData activeNegotiationData) {
        this.activeNegotiationData = activeNegotiationData;
    }

    public @Nonnull MoraleData getMoraleData() {
        return moraleData;
    }

    public void setMoraleData(@Nonnull MoraleData moraleData) {
        this.moraleData = moraleData;
    }

    /**
     * Sets the enemy's morale level. Whether the contract is peaceful, and any final payout already set, are left
     * untouched.
     *
     * @param newMoraleLevel the new morale level
     */
    public void changeMorale(ContractMoraleLevel newMoraleLevel) {
        setMoraleData(moraleData.withMoraleLevel(newMoraleLevel));
    }

    /**
     * Sets whether this contract is between raids, with no enemy activity in the Area of Operations. Only has an effect
     * on garrison-type contracts (see {@link #isPeaceful()}).
     *
     * @param isPeaceful {@code true} if the contract is now between raids
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setPeaceful(boolean isPeaceful) {
        setMoraleData(moraleData.withPeaceful(isPeaceful));
    }

    /**
     * Ends this contract early by moving its end date to {@code newEndDate} and storing the final payout that will be
     * paid on completion in place of the remaining monthly payments.
     *
     * <p>The morale level and peaceful state are left untouched, and the contract length is preserved so that
     * length-based calculations are not affected by the early finish.</p>
     *
     * @param newEndDate  the day the contract should now end
     * @param finalPayout the payout to award on completion
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void endContractEarly(LocalDate newEndDate, Money finalPayout) {
        setMoraleData(moraleData.withFinalPayout(finalPayout));
        setScheduleData(new ContractScheduleData(scheduleData.startDate(), newEndDate, scheduleData.lengthInMonths()));
    }

    /**
     * Gives an open-ended contract an end date on the day it is completed, so everything that reads completed
     * contracts (history, reputation windows, auto-awards) can rely on one. The length is recomputed from the resulting
     * dates. A contract that already has an end date is left untouched.
     *
     * <p>A contract completed before its start date is ended on its start date, so it never ends before it begins.</p>
     *
     * @param completionDate the day the contract is completed
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void closeOpenEndedSchedule(LocalDate completionDate) {
        if (getEndingDate() != null) {
            return;
        }

        LocalDate startDate = getStartDate();
        LocalDate endDate = ((startDate != null) && startDate.isAfter(completionDate)) ? startDate : completionDate;
        setScheduleData(scheduleData.withEndDate(endDate));
    }

    /**
     * Adjusts the current {@link ContractMoraleLevel} by the specified delta and returns the resulting morale level.
     *
     * <p>The method computes a new integer morale value by adding the given {@code delta} to the unit's current
     * morale level, then clamps the result to the valid range defined by {@code MINIMUM_MORALE_LEVEL} and
     * {@code MAXIMUM_MORALE_LEVEL}. It then attempts to resolve the resulting value to a corresponding
     * {@link ContractMoraleLevel}.</p>
     *
     * <p>If the resolved morale level is valid (i.e., non-{@code null}), the unit's internal morale state is updated.
     * If no valid enum constant exists for the computed level, the method leaves the current morale unchanged and
     * returns the existing level.</p>
     *
     * <p><b>Note:</b> a positive delta improves the enemy morale, a negative delta decreases enemy morale.</p>
     *
     * @param delta the amount to adjust the current morale level by; may be positive or negative
     *
     * @return the new {@link ContractMoraleLevel} after applying the delta; if no corresponding morale level exists for
     *       the computed value, the current morale level is returned unchanged
     *
     * @author Illiani
     * @since 0.50.10
     */
    public ContractMoraleLevel changeMorale(final int delta) {
        int currentLevel = getMoraleLevel().getLevel();
        int newLevel = Math.clamp(currentLevel + delta, MINIMUM_MORALE_LEVEL, MAXIMUM_MORALE_LEVEL);

        ContractMoraleLevel newMoraleLevel = ContractMoraleLevel.parseFromLevel(newLevel);
        if (newMoraleLevel != null) {
            changeMorale(newMoraleLevel);
        }

        return newMoraleLevel != null ? newMoraleLevel : getMoraleLevel();
    }

    public ContractMoraleLevel getMoraleLevel() {
        return moraleData.moraleLevel();
    }

    /**
     * @return the lump sum paid on a successful completion in place of the remaining escrow, or {@code null} when the
     *       remaining escrow is paid as normal (see {@link #endContractEarly(LocalDate, Money)})
     */
    public @Nullable Money getFinalPayout() {
        return moraleData.finalPayout();
    }

    public @Nullable NegotiationData getNegotiationData() {
        return negotiationData;
    }

    public void setNegotiationData(NegotiationData negotiationData) {
        this.negotiationData = negotiationData;
    }

    public @Nullable Person getPlayerNegotiator() {
        return playerNegotiator;
    }

    public void setPlayerNegotiator(Person playerNegotiator) {
        this.playerNegotiator = playerNegotiator;
    }

    /**
     * @return the unresolved negotiator id stashed during a save load, or {@code null} when there is nothing pending
     */
    public @Nullable UUID getPendingPlayerNegotiatorId() {
        return pendingPlayerNegotiatorId;
    }

    /**
     * Stashes the negotiator id read from a save so the loader can resolve it once the roster is populated. Cleared by
     * that pass; not for general use.
     *
     * @param pendingPlayerNegotiatorId the id to resolve later, or {@code null} to clear
     */
    public void setPendingPlayerNegotiatorId(final @Nullable UUID pendingPlayerNegotiatorId) {
        this.pendingPlayerNegotiatorId = pendingPlayerNegotiatorId;
    }

    /**
     * @return the payment multiplier of a converted-active legacy contract whose remaining balance still needs
     *       settling, or {@code null} when there is nothing pending. A non-{@code null} value marks a legacy contract
     *       closed out on load whose base pay must be reconstructed from the campaign's contract base in a post-load
     *       pass (forces, which the contract base needs, are not loaded when the contract is converted).
     */
    public @Nullable Double getPendingLegacySettlementMultiplier() {
        return pendingLegacySettlementMultiplier;
    }

    /**
     * Stashes the legacy contract's payment multiplier so the loader can settle its remaining balance once the force is
     * populated. Cleared by that pass; not for general use.
     *
     * @param pendingLegacySettlementMultiplier the payment multiplier to settle with later, or {@code null} to clear
     */
    public void setPendingLegacySettlementMultiplier(final @Nullable Double pendingLegacySettlementMultiplier) {
        this.pendingLegacySettlementMultiplier = pendingLegacySettlementMultiplier;
    }

    /**
     * @return {@code true} if this contract was still active when converted on load and was therefore force-closed by
     *       the legacy handler. Used by the post-load pass to decide whether held prisoners should be auto-resolved.
     */
    public boolean wasClosedOutActiveOnLoad() {
        return closedOutActiveOnLoad;
    }

    /**
     * Marks whether this legacy contract was force-closed while active on load. Set during legacy conversion and read
     * by the post-load pass; not for general use.
     *
     * @param closedOutActiveOnLoad {@code true} if the contract was still active when converted and was force-closed
     */
    public void setClosedOutActiveOnLoad(final boolean closedOutActiveOnLoad) {
        this.closedOutActiveOnLoad = closedOutActiveOnLoad;
    }

    /**
     * @return an unmodifiable view of the intel fields hidden from the player while this contract is a market offer
     */
    public Set<ObfuscatableIntel> getObfuscatedIntel() {
        return Collections.unmodifiableSet(obfuscatedIntel);
    }

    /**
     * @param field the intel field to test
     *
     * @return {@code true} when that intel field is hidden from the player in the contract market
     */
    public boolean isIntelObfuscated(ObfuscatableIntel field) {
        return obfuscatedIntel.contains(field);
    }

    /** Hides or reveals one intel field in the contract market. */
    public void setIntelObfuscated(ObfuscatableIntel field, boolean obfuscated) {
        if (obfuscated) {
            obfuscatedIntel.add(field);
        } else {
            obfuscatedIntel.remove(field);
        }
    }

    /** Replaces the whole set of hidden intel fields (used by save loading). */
    public void setObfuscatedIntel(Set<ObfuscatableIntel> fields) {
        obfuscatedIntel.clear();
        obfuscatedIntel.addAll(fields);
    }

    /**
     * @return the percentage of each monthly payment owed to shareholding personnel, applied when the share system is
     *       enabled
     */
    public int getSharesPercent() {
        return sharesPercent;
    }

    public void setSharesPercent(int sharesPercent) {
        this.sharesPercent = sharesPercent;
    }

    public int getConsecutiveTrackResultTally() {
        return consecutiveTrackResultTally;
    }

    public void setConsecutiveTrackResultTally(int consecutiveTrackResultTally) {
        this.consecutiveTrackResultTally = consecutiveTrackResultTally;
    }

    public void changeConsecutiveTrackResultTally(int delta) {
        consecutiveTrackResultTally += delta;
    }

    public @Nullable StratConCampaignState getStratConCampaignState() {
        return stratConCampaignState;
    }

    public void setStratConCampaignState(@Nullable StratConCampaignState stratConCampaignState) {
        this.stratConCampaignState = stratConCampaignState;
    }

    /** @return the contract's scenario-generation parameters (scale, required forces, track count, and schedule) */
    public ContractIntensityData getIntensityData() {
        return intensityData;
    }

    /**
     * @return the contract's Scale rounded to the nearest whole number. Anything Scale counts (facilities, track rolls,
     *       negotiation steps, support points) reads this, whatever the {@link CampaignOption#USE_FRACTIONAL_SCALE}
     *       option says.
     */
    public int getScale() {
        return ChaosContractDeterminationScale.roundScale(intensityData.scale());
    }

    /**
     * @return the contract's exact, unrounded Scale
     *
     * @author Illiani
     * @since 0.51.01
     */
    public double getExactScale() {
        return intensityData.scale();
    }

    /**
     * @param useFractionalScale whether the {@link CampaignOption#USE_FRACTIONAL_SCALE} option is set
     *
     * @return the Scale money and supplies are worked out from: exact when the option is set, otherwise
     *       {@link #getScale()}
     *
     * @author Illiani
     * @since 0.51.01
     */
    public double getEconomicScale(boolean useFractionalScale) {
        return ChaosContractDeterminationScale.getEconomicScale(intensityData.scale(), useFractionalScale);
    }

    /**
     * @param scale the contract's exact Scale; a whole number for a rules-as-written Scale
     */
    public void setScale(double scale) {
        intensityData = intensityData.withScale(ChaosContractDeterminationScale.cleanExactScale(scale));
    }

    public int getTrackCount() {
        return intensityData.trackCount();
    }

    public void setTrackCount(int trackCount) {
        intensityData = intensityData.withTrackCount(trackCount);
    }

    /**
     * @return how this contract's tracks are spread across the months it runs, rolled from the Track Intensity Tables,
     *       as per-month track counts. Never {@code null}; empty until a schedule has been generated. Nothing consumes
     *       it yet.
     */
    public List<Integer> getScenarioSchedule() {
        return intensityData.monthlyTrackCounts();
    }

    public void setScenarioSchedule(List<Integer> scenarioSchedule) {
        intensityData = intensityData.withMonthlyTrackCounts(scenarioSchedule);
    }

    /** @return this contract's special designation ({@link ContractNature#NORMAL} if it has none) */
    public ContractNature getNature() {
        return nature;
    }

    public void setNature(ContractNature nature) {
        this.nature = (nature == null) ? ContractNature.NORMAL : nature;
    }

    /** @return {@code true} if this is a pity ("Proving Ground") contract - an easy top-up offer for a struggling force */
    public boolean isProvingGround() {
        return nature.isProvingGround();
    }

    /**
     * @return {@code true} if this is specifically a plain covert operation (not a false flag), where the employer is
     *       concealed from the market outright
     */
    public boolean isCovert() {
        return nature.isCovert();
    }

    /** @return {@code true} if this is a false flag operation, presenting a front faction as its cover-story employer */
    public boolean isFalseFlag() {
        return nature.isFalseFlag();
    }

    /**
     * @return {@code true} if this is any kind of covert operation ({@link ContractNature#COVERT} or
     *       {@link ContractNature#FALSE_FLAG}), which share covert enemy selection and conceal the true employer from
     *       the market
     */
    public boolean isCovertOperation() {
        return nature.isCovertOperation();
    }

    public int getRequiredVictoryPoints() {
        return intensityData.requiredVictoryPoints();
    }

    public void setRequiredVictoryPoints(int requiredVictoryPoints) {
        intensityData = intensityData.withRequiredVictoryPoints(requiredVictoryPoints);
    }

    /**
     * Generally you want to use {@link ContractUtilities#getJumpPath(Campaign, AbstractContract, AbstractLocation)}
     */
    public @Nullable JumpPath getCachedJumpPathDirect() {
        return cachedJumpPath;
    }

    public void setCachedJumpPath(JumpPath cachedJumpPath) {
        this.cachedJumpPath = cachedJumpPath;
    }

    public int getCachedContractDifficulty() {
        return cachedContractDifficulty;
    }

    public void setCachedContractDifficulty(int cachedContractDifficulty) {
        this.cachedContractDifficulty = cachedContractDifficulty;
    }

    public ChaosEmployerType getEmployerType() {
        return employerData.type();
    }

    public String getEmployerFactionCode() {
        return employerData.factionCode();
    }

    /**
     * The code of the faction whose Faction Standing governs this contract's employer side - and so whose regard
     * decides perks such as Command Circuit access. This is the covert sponsor when there is one (for a false flag
     * operation, the real backer rather than the front), otherwise the employer.
     *
     * @return the employer's sponsor code when one exists, otherwise the employer's faction code
     *
     * @see #getStandingEmployerFaction()
     */
    public String getStandingEmployerFactionCode() {
        return employerData.standingFactionCode();
    }

    public Faction getEmployerFaction() {
        return employerData.getFaction();
    }

    public String getEmployerDisplayName() {
        return employerData.displayName();
    }

    /**
     * The employer's display name with a parenthesized employer-type tag appended, for example
     * {@code "Freedom United (Rebels)"}. Intended <em>only</em> for the contract-market GUI, where the tag helps the
     * player tell an employer's kind at a glance; everywhere else (briefing, scenarios, ally force names) use
     * {@link #getEmployerDisplayName()}.
     *
     * <p>Employer types that keep their faction's own name (system owners, planetary governments, nobles) have no tag,
     * so this returns the plain display name unchanged.</p>
     *
     * <p>A plain covert operation conceals its employing faction from the player, returning an "Undisclosed Employer"
     * placeholder; only the market display is affected, as {@link #getEmployerDisplayName()} still returns the true
     * employer everywhere else. A false flag operation needs no special handling here: its visible employer is already
     * the cover-story front (the real employer is preserved as the covert sponsor), so it displays like any normal
     * contract.</p>
     *
     * @return the display name, with a {@code " (Tag)"} suffix when the employer type carries a market tag, or an
     *       "Undisclosed Employer" placeholder for a plain covert operation
     */
    public String getEmployerMarketDisplayName() {
        if (isCovert()) {
            return getTextAt("mekhq.resources.ChaosContractMarketDialog", "value.contractMarket.employer.hidden");
        }
        String tag = employerData.type().getMarketDisplayTag();
        String displayName = employerData.displayName();
        return (tag == null) ? displayName : displayName + " (" + tag + ')';
    }

    public Person getEmployerNegotiator() {
        return employerData.negotiator();
    }

    public Person getEmployerLiaison() {
        return employerData.liaison();
    }

    public SkillLevel getEmployerForceSkill() {
        return employerData.forceSkill();
    }

    public int getEmployerEquipmentRating() {
        return employerData.equipmentRating();
    }

    public Camouflage getEmployerCamouflage() {
        return employerData.camouflage();
    }

    /** You almost always need {@link #getEmployerCamouflage()} */
    public PlayerColour getEmployerColor() {
        return employerData.color();
    }

    /**
     * The faction whose Faction Standing shifts for this contract's <em>employer</em> side. When the employer is
     * fronting for a covert sponsor, the standing change accrues to that hidden patron rather than the visible
     * employer; otherwise it is the employer itself.
     *
     * @return the employer's sponsor when one exists, otherwise the employer faction
     */
    public Faction getStandingEmployerFaction() {
        Faction sponsor = employerData.getSponsorFaction();
        return (sponsor != null) ? sponsor : getEmployerFaction();
    }

    public String getEnemyFactionCode() {
        return enemyData.factionCode();
    }

    public Faction getEnemyFaction() {
        return enemyData.getFaction();
    }

    /**
     * @return the code of the covert patron bankrolling the <em>enemy</em>, or {@code null} if it has none. The
     *       employer may have a sponsor of its own; reach that through {@link #getEmployerData()}.
     */
    public @Nullable String getEnemySponsorFactionCode() {
        return enemyData.sponsorFactionCode();
    }

    /**
     * @return the covert patron bankrolling the <em>enemy</em>, or {@code null} if it has none. The employer may have a
     *       sponsor of its own; reach that through {@link #getEmployerData()}.
     */
    public @Nullable Faction getEnemySponsorFaction() {
        final String sponsorFactionCode = enemyData.sponsorFactionCode();
        // Factions.getFaction hands back a blank Faction rather than null for an unknown code, so guard here or
        // callers get an empty placeholder that passes their null check.
        return (sponsorFactionCode == null) ? null : Factions.getInstance().getFaction(sponsorFactionCode);
    }

    /**
     * The faction whose Faction Standing shifts for this contract's <em>enemy</em> side. When the enemy is fronting for
     * a covert sponsor, the standing change accrues to that hidden patron rather than the visible belligerent;
     * otherwise it is the enemy itself.
     *
     * @return the enemy's sponsor when one exists, otherwise the enemy faction
     */
    public Faction getStandingEnemyFaction() {
        Faction sponsor = getEnemySponsorFaction();
        return (sponsor != null) ? sponsor : getEnemyFaction();
    }

    public String getEnemyDisplayName() {
        return enemyData.displayName();
    }

    public String getEnemyDisplayNameIncludingFaction(int gameYear) {
        return ContractUtilities.getEnemyDisplayNameIncludingFaction(enemyData.getFaction(),
              enemyData.displayName(),
              gameYear);
    }

    public SkillLevel getEnemyForceSkill() {
        return enemyData.forceSkill();
    }

    public int getEnemyEquipmentRating() {
        return enemyData.equipmentRating();
    }

    public Camouflage getEnemyCamouflage() {
        return enemyData.camouflage();
    }

    /** You almost always need {@link #getEnemyCamouflage()} */
    public PlayerColour getEnemyColour() {
        return enemyData.color();
    }

    public boolean isBatchallAccepted() {
        return enemyData.batchallAccepted();
    }

    public int getRentedHospitalBeds() {
        return rentedFacilitiesData.hospitalBeds();
    }

    public int getRentedKitchens() {
        return rentedFacilitiesData.kitchens();
    }

    public int getRentedHoldingCells() {
        return rentedFacilitiesData.holdingCells();
    }

    /**
     * @return the id of the system this contract is fought in, or {@code null} when none is known
     */
    public @Nullable String getTargetSystemId() {
        return systemsTargetData.systemId();
    }

    public @Nullable PlanetarySystem getTargetSystem() {
        return systemsTargetData.getSystem();
    }

    public String getTargetSystemName(LocalDate currentDate) {
        return systemsTargetData.getSystemName(currentDate);
    }

    public String getTargetPlanetId() {
        return systemsTargetData.planetId();
    }

    public @Nullable Planet getTargetPlanet() {
        return systemsTargetData.getPlanet();
    }

    public @Nullable String getTargetPlanetName(LocalDate currentDate) {
        return systemsTargetData.getPlanetName(currentDate);
    }

    public Money getTransportPayment() {
        return contractFinanceData.transport();
    }

    public Money getMonthlyPayOut() {
        return contractFinanceData.monthlyPay();
    }

    public Money getTotalMonthlyPay() {
        int contractLengthInMonths = scheduleData.lengthInMonths();
        return contractFinanceData.getTotalMonthlyPay(contractLengthInMonths);
    }

    public Money getTotalPay() {
        int contractLengthInMonths = scheduleData.lengthInMonths();
        return contractFinanceData.getTotalPay(contractLengthInMonths);
    }

    public ContractObjectiveType getObjectiveType() {
        return objectiveData.playerObjectiveType();
    }

    public ContractObjectiveType getOpposingObjectiveType() {
        return objectiveData.opposingObjectiveType();
    }

    /**
     * @return the day this contract begins, or {@code null} when its schedule is not settled
     */
    public @Nullable LocalDate getStartDate() {
        return scheduleData.startDate();
    }

    /**
     * @return the day this contract ends, or {@code null} when it is open-ended
     */
    public @Nullable LocalDate getEndingDate() {
        return scheduleData.endDate();
    }

    public int getLengthInMonths() {
        return scheduleData.lengthInMonths();
    }

    public ChaosContractStepsTable getCommandRightsStep() {
        return contractTerms.commandRights();
    }

    public ContractCommandRights getCommandRights() {
        return getCommandRightsStep().getContractCommandRights();
    }

    public ChaosContractStepsTable getBasePayRateStep() {
        return contractTerms.payRate();
    }

    public double getBasePayMultiplier() {
        return getBasePayRateStep().getBasePayMultiplier() * contractTermMultiplier(
              CampaignOption.CONTRACT_BASE_PAY_MULTIPLIER);
    }

    /**
     * Injects the active campaign options so the term getters can apply the configured per-term multipliers. Set at
     * generation, on load, and on mission registration; when unset the getters apply no adjustment.
     */
    public void setCampaignOptions(CampaignOptions campaignOptions) {
        this.campaignOptions = campaignOptions;
    }

    /**
     * The campaign's configured multiplier for a contract term, or {@code 1.0} (no adjustment) when the options have
     * not been injected.
     */
    private double contractTermMultiplier(CampaignOption<Double> option) {
        return campaignOptions == null ? 1.0 : campaignOptions.get(option);
    }

    public ChaosContractStepsTable getSupportStep() {
        return contractTerms.support();
    }

    public double getSupportMultiplier() {
        return getSupportStep().getStraightSupportMultiplier() * contractTermMultiplier(
              CampaignOption.CONTRACT_STRAIGHT_SUPPORT_MULTIPLIER);
    }

    public double getBattlefieldLossMultiplier() {
        return getSupportStep().getBattlefieldLossMultiplier() * contractTermMultiplier(
              CampaignOption.CONTRACT_BATTLEFIELD_LOSS_MULTIPLIER);
    }

    public ChaosContractStepsTable getTransportStep() {
        return contractTerms.transport();
    }

    public double getTransportMultiplier() {
        return getTransportStep().getTransportMultiplier() * contractTermMultiplier(
              CampaignOption.CONTRACT_TRANSPORT_MULTIPLIER);
    }

    public ChaosContractStepsTable getSalvageRightsStep() {
        return contractTerms.salvageRights();
    }

    public double getSalvageRightsMultiplier() {
        final double salvageRightsMultiplier = getSalvageRightsStep().getSalvageMultiplier() * contractTermMultiplier(
              CampaignOption.CONTRACT_SALVAGE_MULTIPLIER);
        return salvageRightsMultiplier * salvageTaperMultiplier;
    }

    /**
     * @return the multiplier applied to salvage rights by the Scale taper, locked in when the contract's pay was set
     *
     * @author Illiani
     * @since 0.51.01
     */
    public double getSalvageTaperMultiplier() {
        return salvageTaperMultiplier;
    }

    /**
     * @param salvageTaperMultiplier the multiplier applied to salvage rights by the Scale taper
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setSalvageTaperMultiplier(double salvageTaperMultiplier) {
        this.salvageTaperMultiplier = salvageTaperMultiplier;
    }

    /**
     * @return how many combat bonus scenarios the player has declared this contract will offer when played without
     *       StratCon, or {@link #UNDECLARED_COMBAT_BONUS_SCENARIOS} if they have not declared it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public int getDeclaredCombatBonusScenarios() {
        return declaredCombatBonusScenarios;
    }

    /**
     * @param declaredCombatBonusScenarios how many combat bonus scenarios the player declares this contract will offer
     *                                     when played without StratCon, or {@link #UNDECLARED_COMBAT_BONUS_SCENARIOS}
     *                                     to clear the declaration
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setDeclaredCombatBonusScenarios(int declaredCombatBonusScenarios) {
        this.declaredCombatBonusScenarios = Math.max(UNDECLARED_COMBAT_BONUS_SCENARIOS, declaredCombatBonusScenarios);
    }

    /**
     * @return {@code true} if the player has declared how many combat bonus scenarios this contract will offer
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isCombatBonusScenariosDeclared() {
        return declaredCombatBonusScenarios != UNDECLARED_COMBAT_BONUS_SCENARIOS;
    }

    public boolean isSalvageExchange() {
        return getSalvageRightsStep().isExchangeSalvage();
    }

    /**
     * Checks whether the employer is evoking the special Clan salvage clause.
     *
     * <p>If the {@link CampaignOption#USE_CLAN_SALVAGE_CLAUSE} campaign option is enabled, then up to and including
     * the Battle of Tukayyid, a non-Clan employer facing a Clan enemy claims all salvage for itself: the salvage is
     * treated as exchange, whatever the contract's salvage rights. The contract's salvage terms are left unchanged, so
     * the clause lapses once its conditions no longer hold.</p>
     *
     * <p>Pirate Raids backed by pirates (see {@link #getStandingEmployerFaction()}) are exempt: pirates keep all their
     * hard-won loot.</p>
     *
     * @param campaign the current campaign
     *
     * @return {@code true} if the clause is in effect
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isEmployerEvokingClanSalvageClause(Campaign campaign) {
        return campaign.getCampaignOptions().get(CampaignOption.USE_CLAN_SALVAGE_CLAUSE) &&
                     !isPirateBackedPirateRaid() &&
                     getEnemyFaction().isClan() &&
                     !getEmployerFaction().isClan() &&
                     !campaign.getLocalDate().isAfter(BATTLE_OF_TUKAYYID);
    }

    private boolean isPirateBackedPirateRaid() {
        return getObjectiveType().isPirateRaid() &&
                     Faction.isPirateOrBanditCaste(getStandingEmployerFaction().getShortName());
    }

    /**
     * Checks whether this contract's salvage is treated as exchange: either its salvage rights are exchange rights, or
     * the employer is evoking the special Clan salvage clause (see {@link #isEmployerEvokingClanSalvageClause}).
     *
     * @param campaign the current campaign
     *
     * @return {@code true} if salvage is treated as exchange
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isSalvageTreatedAsExchange(Campaign campaign) {
        return isSalvageExchange() || isEmployerEvokingClanSalvageClause(campaign);
    }

    public boolean canSalvage() {
        return getSalvageRightsMultiplier() > 0;
    }

    public boolean isPlayerAttacker() {
        return getObjectiveType().getChaosObjectiveType().isAttacker();
    }

    /**
     * Reports whether this contract's objective carries the given Chaos special rule.
     *
     * @param specialRule the special rule to test for
     *
     * @return {@code true} when the contract's objective type uses the special rule; {@code false} when it does not,
     *       when no objective data has been assigned, or when the objective data has no player objective type
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean usesSpecialRule(ChaosObjectiveSpecialRules specialRule) {
        if (objectiveData == null) {
            return false;
        }

        ContractObjectiveType objectiveType = getObjectiveType();
        return (objectiveType != null) && objectiveType.getChaosObjectiveType().usesSpecialRule(specialRule);
    }

    /**
     * Lists the Chaos special rules carried by this contract's objective.
     *
     * @return the objective type's special rules, or an empty list when no objective data has been assigned or the
     *       objective data has no player objective type
     *
     * @author Illiani
     * @since 0.51.01
     */
    public List<ChaosObjectiveSpecialRules> getSpecialRules() {
        if (objectiveData == null) {
            return List.of();
        }

        ContractObjectiveType objectiveType = getObjectiveType();
        return (objectiveType == null) ? List.of() : objectiveType.getChaosObjectiveType().getSpecialRules();
    }

    public @Nonnull Money getSalvagedByEmployerValue() {
        return salvagedByEmployerValue;
    }

    public void setSalvagedByEmployerValue(@Nonnull Money salvagedByEmployerValue) {
        this.salvagedByEmployerValue = salvagedByEmployerValue;
    }

    public void changeSalvagedByEmployerValue(Money delta) {
        salvagedByEmployerValue = salvagedByEmployerValue.plus(delta);
    }

    public @Nonnull Money getWithheldSupportPayments() {
        return withheldSupportPayments;
    }

    public void setWithheldSupportPayments(@Nonnull Money withheldSupportPayments) {
        this.withheldSupportPayments = withheldSupportPayments;
    }

    public void changeWithheldSupportPayments(Money delta) {
        withheldSupportPayments = withheldSupportPayments.plus(delta);
    }

    public @Nonnull Money getSalvagedByUnitValue() {
        return salvagedByUnitValue;
    }

    public void setSalvagedByUnitValue(@Nonnull Money salvagedByUnitValue) {
        this.salvagedByUnitValue = salvagedByUnitValue;
    }

    public void changeSalvagedByUnitValue(Money delta) {
        salvagedByUnitValue = salvagedByUnitValue.plus(delta);
    }

    /**
     * @param localDate the day to count from
     *
     * @return whole months from {@code localDate} until this contract ends, never negative, and {@code 0} when it has
     *       no end date. Every caller multiplies this by the monthly pay to settle outstanding escrow, so neither an
     *       unsettled schedule nor a date past the contract's end owes anything.
     */
    public long getMonthsLeft(LocalDate localDate) {
        final LocalDate endingDate = getEndingDate();
        if (endingDate == null) {
            return 0;
        }

        // Escrow is owed a full month for any partial month still to run, so round the whole-month count up whenever
        // it does not reach the end date. Example: from 20 March to a 15 June end date is 2 whole months plus a
        // partial, which owes 3 months of escrow.
        long monthsLeft = ChronoUnit.MONTHS.between(localDate, endingDate);
        if (localDate.plusMonths(monthsLeft).isBefore(endingDate)) {
            monthsLeft++;
        }
        return Math.max(0, monthsLeft);
    }

    /**
     * A contract that follows the garrison raid model (see {@link ContractObjectiveType#isGarrisonType()}) is
     * peaceful between raids: there is no enemy activity in the Area of Operations. Each month there is a chance of a
     * raid (see
     * {@link mekhq.campaign.mission.contract.utilities.MHQMorale#checkMorale(Campaign, AbstractContract, boolean)}).
     *
     * @return {@code true} if this is a garrison-type contract between raids
     */
    public boolean isPeaceful() {
        // The flag is checked first: most contracts are never peaceful, and some have no objective data to read
        return moraleData.peaceful()
                     && (objectiveData != null)
                     && (objectiveData.playerObjectiveType() != null)
                     && objectiveData.playerObjectiveType().isGarrisonType();
    }

    /**
     * Sets the contract's start date, and its end date from its length. Moving the start also moves StratCon's
     * pre-rolled schedule by the same number of days (see {@link StratConCampaignState#shiftScheduledDates}), since
     * that schedule was rolled from the old start: otherwise, when the start slips to the arrival day, every date
     * before it would fire at once on arrival and the contract's last weeks would be left short.
     *
     * @param localDate the new start date
     */
    public void setStartAndEndDate(LocalDate localDate) {
        LocalDate previousStartDate = getStartDate();
        setScheduleData(scheduleData.withStartDate(localDate)
                              .withEndDate(localDate.plusMonths(getLengthInMonths())));

        if ((previousStartDate != null) && (stratConCampaignState != null)) {
            stratConCampaignState.shiftScheduledDates(ChronoUnit.DAYS.between(previousStartDate, localDate));
        }
    }

    /**
     * @return the contract's available support points, or 0 when it has no StratCon campaign state (the player opted
     *       out of StratCon for this contract, or it came from a save that never had one)
     */
    public int getCurrentSupportPoints() {
        if (stratConCampaignState == null) {
            return 0;
        }

        return stratConCampaignState.getSupportPoints();
    }

    /**
     * Returns the support-point reserve this contract can be negotiated up to, used as the "full reserves" reference
     * when displaying support points, and the cap applied during both initial and periodic support-point negotiation -
     * which calls this rather than repeating the rule (see {@link SupportPointNegotiation}).
     *
     * @return the maximum support points the contract can hold in reserve
     */
    public int getMaximumSupportPoints() {
        return getScale() * INITIAL_SUPPORT_POINTS_PER_COMBAT_TEAM;
    }
}
