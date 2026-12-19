/*
 * Copyright (C) 2025-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.mission.scenarios.salvage;

import static java.lang.Math.max;
import static megamek.common.compute.Compute.d6;
import static megamek.common.equipment.MiscType.F_NAVAL_TUG_ADAPTOR;
import static megamek.common.units.Crew.DEATH;
import static mekhq.campaign.enums.DailyReportType.FINANCES;
import static mekhq.campaign.enums.DailyReportType.GENERAL;
import static mekhq.campaign.enums.DailyReportType.MEDICAL;
import static mekhq.campaign.enums.DailyReportType.PERSONNEL;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.getWarningColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.annotation.Nullable;
import megamek.codeUtilities.ObjectUtility;
import megamek.common.bays.ASFBay;
import megamek.common.bays.Bay;
import megamek.common.bays.SmallCraftBay;
import megamek.common.equipment.Mounted;
import megamek.common.icons.Camouflage;
import megamek.common.loaders.BLKFile;
import megamek.common.loaders.BLKInfantryFile;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.EntitySavingException;
import megamek.common.units.ConvInfantry;
import megamek.common.units.Entity;
import megamek.common.units.IAero;
import megamek.common.units.Mek;
import megamek.common.units.Tank;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.ResolveScenarioTracker;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.StratConCampaignState;
import mekhq.campaign.digitalGM.stratCon.StratConCoords;
import mekhq.campaign.digitalGM.stratCon.StratConScenario;
import mekhq.campaign.digitalGM.stratCon.StratConTrackState;
import mekhq.campaign.enums.CampaignTransportType;
import mekhq.campaign.events.persons.PersonChangedEvent;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.force.Formation;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.MissionStatus;
import mekhq.campaign.mission.contract.utilities.ContractRepairLocation;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.medical.InjurySPAUtility;
import mekhq.campaign.personnel.medical.advancedMedical.InjuryUtil;
import mekhq.campaign.personnel.turnoverAndRetention.Fatigue;
import mekhq.campaign.unit.AerospaceRefueling;
import mekhq.campaign.unit.TestUnit;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.enums.TransporterType;

public class CamOpsSalvageUtilities {
    private static final MMLogger LOGGER = MMLogger.create(CamOpsSalvageUtilities.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.CamOpsSalvage";

    /**
     * Checks whether an entity is able to drag or tow salvage during ground salvage operations.
     *
     * <p>'Meks with two working hands and non-trailer vehicles can tow. Trailers cannot, as they must themselves be
     * towed.</p>
     *
     * @param entity the entity to check
     *
     * @return {@code true} if the entity can tow salvage
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean isTowCapable(@Nullable Entity entity) {
        // A 'Mek needs two working hands to drag salvage
        if (entity instanceof Mek mek) {
            return mek.canPerformGroundSalvageOperations();
        }

        return entity instanceof Tank tank && !tank.isTrailer();
    }

    /**
     * Calculates how much a wreck weighs for the purposes of carrying or dragging it during salvage operations.
     *
     * <p>Conventional infantry normally weigh only as much as their surviving troopers, so a wiped-out platoon would
     * weigh nothing. A wreck is recovered as a whole unit, so infantry that have taken casualties use their
     * full-strength weight instead.</p>
     *
     * @param entity the wreck's entity, or {@code null}
     *
     * @return the wreck's salvage weight, in tons; {@code 0.0} if there is no entity
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static double getSalvageWeight(@Nullable Entity entity) {
        if (entity == null) {
            return 0.0;
        }

        if (entity instanceof ConvInfantry infantry) {
            boolean hasCasualties = infantry.getInternal(ConvInfantry.LOC_INFANTRY) <
                                          infantry.getOInternal(ConvInfantry.LOC_INFANTRY);
            if (hasCasualties) {
                return getFullStrengthWeight(infantry);
            }
        }

        return entity.getWeight();
    }

    /**
     * Calculates the weight of conventional infantry at full strength, counting every original trooper and field
     * weapon whether or not they survived.
     *
     * <p>Infantry weight is calculated from the surviving troopers, so this rebuilds a fresh, undamaged copy of the
     * unit from its design and weighs that instead.</p>
     *
     * @param infantry the infantry to weigh
     *
     * @return the full-strength weight, in tons; the current weight if the unit can't be rebuilt
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static double getFullStrengthWeight(ConvInfantry infantry) {
        try {
            Entity undamagedInfantry = new BLKInfantryFile(BLKFile.getBlock(infantry)).getEntity();
            return undamagedInfantry.getWeight();
        } catch (EntitySavingException | EntityLoadingException exception) {
            LOGGER.error("Could not rebuild {} to find its full-strength weight", infantry.getDisplayName(), exception);
            return infantry.getWeight();
        }
    }

    /**
     * Calculates how much salvage a unit can tow during ground salvage operations.
     *
     * <p>The tow capacity is the unit's own weight, less the weight of any trailers it is already towing. Units that
     * are not tow capable (see {@link #isTowCapable(Entity)}) have no tow capacity.</p>
     *
     * @param unit the unit to check
     *
     * @return the available tow capacity, in tons
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static double getTowCapacity(Unit unit) {
        Entity entity = unit.getEntity();
        if (!isTowCapable(entity)) {
            return 0.0;
        }

        double currentTowWeight = unit.getTotalWeightOfUnitsAssignedToBeTransported(
              CampaignTransportType.TOW_TRANSPORT,
              TransporterType.TANK_TRAILER_HITCH);
        return max(0.0, entity.getWeight() - currentTowWeight);
    }

    /**
     * Determines whether a tech's skill level should be taken from their secondary role.
     *
     * <p>The secondary role is only used when the primary role is not a tech role, but the secondary role is.</p>
     *
     * @param tech the tech to check
     *
     * @return {@code true} if the secondary role's skill level should be used
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean isUseSecondaryTechSkill(Person tech) {
        return !tech.getPrimaryRole().isTech() && tech.getSecondaryRole().isTechSecondary();
    }

    public static boolean hasNavalTug(Entity entity) {
        for (Mounted<?> mounted : entity.getMisc()) {
            if (mounted.getType().hasFlag(F_NAVAL_TUG_ADAPTOR)) {
                // isOperable doesn't check if the mounted location still exists, so we check for that first.
                // Equipment at LOC_NONE has no location to lose.
                int location = mounted.getLocation();
                boolean isLocationIntact = (location == Entity.LOC_NONE) || !entity.isLocationBad(location);
                if (isLocationIntact && mounted.isOperable()) {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Gets how many more fighter wrecks a carrier's fighter bays can take in.
     *
     * <p>Space salvage is limited by free bay slots, not by bays or doors: each recovered wreck fills one slot, and
     * recovery happens after the battle, so the number of doors doesn't limit it. A bay only counts if at least one
     * of its doors still works. Slots already taken by fighters assigned to the carrier in the TO&amp;E are not
     * free.</p>
     *
     * @param carrier the carrying unit
     *
     * @return the number of free fighter bay slots
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int getFreeFighterBaySlots(Unit carrier) {
        return getFreeBaySlots(carrier, ASFBay.class, carrier.getCurrentShipTransportCapacity(TransporterType.ASF_BAY));
    }

    /**
     * Gets how many more small craft or fighter wrecks a carrier's small craft bays can take in.
     *
     * <p>Limited by free bay slots in the same way as {@link #getFreeFighterBaySlots(Unit)}.</p>
     *
     * @param carrier the carrying unit
     *
     * @return the number of free small craft bay slots
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static int getFreeSmallCraftBaySlots(Unit carrier) {
        return getFreeBaySlots(carrier, SmallCraftBay.class,
              carrier.getCurrentShipTransportCapacity(TransporterType.SMALL_CRAFT_BAY));
    }

    /**
     * Gets a carrier's free slots in bays of one type.
     *
     * <p>The unit's tracked capacity already excludes slots used by the TO&amp;E's assigned units, but is only
     * recalculated when those assignments change; the bays' own unused space reflects damage taken since. The smaller
     * of the two is used, and bays with no working doors are left out.</p>
     *
     * @param carrier          the carrying unit
     * @param bayType          the type of bay to count
     * @param trackedFreeSlots the unit's tracked free capacity for that type of bay
     *
     * @return the number of free slots
     */
    private static int getFreeBaySlots(Unit carrier, Class<? extends Bay> bayType, double trackedFreeSlots) {
        Entity entity = carrier.getEntity();
        if (entity == null) {
            return 0;
        }

        double unusedSlots = 0;
        for (Bay bay : entity.getTransportBays()) {
            if (bayType.isInstance(bay) && (bay.getCurrentDoors() > 0)) {
                unusedSlots += Math.max(0, bay.getUnused());
            }
        }
        return (int) Math.floor(Math.max(0, Math.min(unusedSlots, trackedFreeSlots)));
    }

    /**
     * Processes and finalizes salvage after player selection.
     *
     * <p>This method handles the actual processing of salvage units, including:</p>
     * <ul>
     *   <li>Adding claimed salvage units to the campaign</li>
     *   <li>Processing sold salvage units and crediting the account</li>
     *   <li>Charging the player for any salvage they must buy, and paying them any cash share of the employer's
     *   salvage, as the settlement dictates (see {@link SalvageSettlement}), unless the salvage was stolen</li>
     *   <li>Updating contract salvage tracking</li>
     *   <li>Setting repair locations for salvaged units</li>
     * </ul>
     *
     * @param campaign        The current {@link Campaign} to add salvage to.
     * @param mission         The {@link AbstractContract} associated with the salvage.
     * @param scenario        The {@link Scenario} that generated the salvage.
     * @param settlement      How the salvage is divided between the player and their employer.
     * @param keptSalvage     The list of units claimed (or, under salvage purchases, bought) by the player.
     * @param soldSalvage     The list of units that were sold instead of claimed.
     * @param employerSalvage The list of units going to the employer or unclaimed.
     * @param isStolen        {@code true} if the player stole the salvage they kept: they pay nothing for it, and
     *                        receive no cash share of the employer's salvage.
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static void resolveSalvage(Campaign campaign, AbstractContract mission, Scenario scenario,
          SalvageSettlement settlement, List<TestUnit> keptSalvage, List<TestUnit> soldSalvage,
          List<TestUnit> employerSalvage, boolean isStolen) {
        int deliveryTime = getSalvageDeliveryTime(campaign, scenario, mission);
        Money keptSalvageValue = Money.zero();
        boolean isKeepEnemyCamouflage = campaign.getCampaignOptions()
                                              .get(CampaignOption.IS_KEEP_ENEMY_CAMOUFLAGE_ON_SALVAGE);
        boolean isReduceSalvageQuality = campaign.getCampaignOptions().get(CampaignOption.IS_REDUCE_SALVAGE_QUALITY);

        // now let's take care of salvage
        for (TestUnit salvageUnit : keptSalvage) {
            // Adding the unit to the campaign resets its camouflage to our own, so grab it first
            Camouflage fieldedCamouflage = salvageUnit.getEntity().getCamouflage().clone();

            if (salvageUnit.getEntity() instanceof IAero) {
                // Refuel from a fresh copy of the unit. This is only needed for aerospace units and LAMs, and building
                // the status parses the unit's file, so it isn't done for anything else.
                ResolveScenarioTracker.UnitStatus salvageStatus = new ResolveScenarioTracker.UnitStatus(salvageUnit);
                AerospaceRefueling.refuel(salvageUnit.getEntity(), salvageStatus.getBaseEntity());
            }

            campaign.clearGameData(salvageUnit.getEntity());
            // The campaign keeps a new unit wrapped around the salvage's entity, so that's the unit to update
            Unit salvagedUnit = campaign.addTestUnit(salvageUnit, deliveryTime);
            if (isKeepEnemyCamouflage && !fieldedCamouflage.hasDefaultCategory()) {
                salvagedUnit.getEntity().setCamouflage(fieldedCamouflage);
            }
            if (isReduceSalvageQuality) {
                reduceSalvageQuality(salvagedUnit);
            }
            // Units still in transit are given the best repair site when they arrive (see LocationNewDayUtil)
            if (salvagedUnit.isPresent()) {
                salvagedUnit.setSite(ContractRepairLocation.getRepairLocation(mission.getObjectiveType()));
            }

            keptSalvageValue = keptSalvageValue.plus(settlement.getSalvageValue(salvageUnit));
        }

        // Bought salvage is split: the price paid is the employer's share of it, and only the rest counts as the
        // player's. Recording the full value as the player's would put them over their salvage rights, and the
        // overage would be charged again at the end of the contract. Stolen salvage is recorded the same way, as though
        // the player's share had been taken and the rest bought, but nothing is charged.
        Money purchaseCost = isStolen ?
                                   keptSalvageValue.minus(keptSalvageValue.multipliedBy(settlement.getPlayerShare())) :
                                   settlement.chargePurchases(campaign, scenario, keptSalvageValue);
        mission.changeSalvagedByUnitValue(keptSalvageValue.minus(purchaseCost));

        // And any ransomed salvaged units
        if (!soldSalvage.isEmpty()) {
            Money unitRansoms = Money.zero();
            for (TestUnit ransomedUnit : soldSalvage) {
                unitRansoms = unitRansoms.plus(settlement.getSalvageValue(ransomedUnit));
            }

            if (unitRansoms.isPositive()) {
                campaign.getPlayerForce().getFinances()
                      .credit(TransactionType.SALVAGE,
                            campaign.getLocalDate(),
                            unitRansoms,
                            getFormattedTextAt(RESOURCE_BUNDLE, "CamOpsSalvageUtilities.unitSale", scenario.getName()));
                campaign.addReport(FINANCES, getFormattedTextAt(RESOURCE_BUNDLE,
                      "CamOpsSalvageUtilities.unitSale.report",
                      unitRansoms.toAmountString(), scenario.getHyperlinkedName()));

                // if this is a contract, add to the salvaged value
                mission.changeSalvagedByUnitValue(unitRansoms);
            }
        }

        Money employerTakeHome = Money.zero();
        for (TestUnit salvageUnit : employerSalvage) {
            employerTakeHome = employerTakeHome.plus(settlement.getSalvageValue(salvageUnit));
        }

        // Depending on the settlement, the player may be paid a share of the employer's salvage. An employer pays
        // nothing to a unit that has just stolen from them.
        Money playerTakeHome = isStolen ? Money.zero() : settlement.payCashShare(campaign, scenario, employerTakeHome);
        employerTakeHome = employerTakeHome.minus(playerTakeHome).plus(purchaseCost);
        mission.changeSalvagedByUnitValue(playerTakeHome);

        mission.changeSalvagedByEmployerValue(employerTakeHome);
    }

    /**
     * Drops every part of a salvaged unit by one quality level using {@link Part#reduceQuality()}, which leaves parts
     * already at the worst quality where they are.
     *
     * <p>Missing parts have no quality and are left untouched.</p>
     *
     * @param salvagedUnit the {@link Unit} that was just salvaged
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void reduceSalvageQuality(Unit salvagedUnit) {
        for (Part part : salvagedUnit.getParts()) {
            if (!(part instanceof MissingPart)) {
                part.reduceQuality();
            }
        }
    }

    /**
     * Ends a contract the player has breached by stealing salvage.
     *
     * <p>As with any contract ended early, the contract ends the next day. It is to be recorded as a breach, and pays nothing
     * more.</p>
     *
     * @param campaign the current campaign
     * @param contract the contract the salvage was stolen under
     * @param scenario the scenario the salvage was stolen from
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void breachContractForSalvageTheft(Campaign campaign, AbstractContract contract, Scenario scenario) {
        contract.endContractEarly(campaign.getLocalDate().plusDays(1), Money.zero());
        contract.setMandatedCompletionStatus(MissionStatus.BREACH);

        campaign.addReport(GENERAL, getFormattedTextAt(RESOURCE_BUNDLE, "CamOpsSalvageUtilities.theft.report",
              spanOpeningWithCustomColor(getNegativeColor()), CLOSING_SPAN_TAG, scenario.getHyperlinkedName(),
              contract.getHyperlinkedName()));
    }

    /**
     * Gets how many days until salvage from a StratCon scenario reaches the hangar.
     *
     * <p>Salvage travels back with the salvage teams, so it arrives when the last salvage formation assigned to the
     * scenario returns. If no salvage formation has a return date (for example, when not using CamOps salvage), the
     * scenario's own return date is used instead, falling back to the track's deployment time.</p>
     *
     * @param campaign the current campaign
     * @param scenario the scenario the salvage came from
     * @param contract the contract to search within
     *
     * @return the number of days until the salvage arrives, or 0 if the scenario is not found or the contract has no
     *       StratCon state
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static int getSalvageDeliveryTime(Campaign campaign, Scenario scenario, AbstractContract contract) {
        StratConCampaignState campaignState = contract.getStratConCampaignState();
        if (campaignState == null) {
            return 0;
        }

        for (StratConTrackState track : campaignState.getTracks()) {
            StratConScenario stratConScenario = track.getBackingScenariosMap().get(scenario.getId());
            if (stratConScenario == null) {
                continue;
            }

            LocalDate returnDate = null;
            Map<Integer, LocalDate> formationReturnDates = track.getAssignedForceReturnDates();
            for (int formationId : scenario.getSalvageFormations()) {
                LocalDate formationReturnDate = formationReturnDates.get(formationId);
                if ((formationReturnDate != null) &&
                          ((returnDate == null) || formationReturnDate.isAfter(returnDate))) {
                    returnDate = formationReturnDate;
                }
            }

            if (returnDate == null) {
                returnDate = stratConScenario.getReturnDate();
            }

            if (returnDate == null) {
                return track.getDeploymentTime();
            }

            return (int) max(0, ChronoUnit.DAYS.between(campaign.getLocalDate(), returnDate));
        }

        return 0;
    }

    /**
     * Performs risky salvage safety checks for assigned technicians.
     *
     * <p>This method simulates the dangers of salvage operations by rolling for potential accidents and injuries
     * among the assigned technicians. For each salvaged unit, there is a small chance (snake eyes on 2d6) that an
     * injury event occurs. When an injury event occurs, a random technician from the assigned pool is injured.</p>
     *
     * <p>Techs working carefully (see {@link SalvageRecoverySession#setCarefulSalvage(boolean)}) take ten times as
     * long, but only have an accident on a 3 on 3d6.</p>
     *
     * <p>The severity of injuries is determined by rolling 1d6 for hits, which may be modified by the victim's SPAs
     * (Special Pilot Abilities). The method respects the campaign's medical system settings, using either advanced
     * medical injury resolution or simple hit tracking.</p>
     *
     * <p>If a technician accumulates more than 5 injuries or hits as a result of the accident, their status is
     * changed to {@link PersonnelStatus#ACCIDENTAL} (deceased due to accident).</p>
     *
     * <p>Key features:</p>
     * <ul>
     *   <li>Rolls 2d6 for each salvaged unit; snake eyes (2) triggers an injury event. Careful salvage rolls 3d6
     *   instead, and only a 3 triggers one</li>
     *   <li>Random technician selection for each injury event</li>
     *   <li>Injury severity adjusted by victim's SPAs and campaign fatigue settings</li>
     *   <li>Compatible with both simple and advanced medical systems</li>
     *   <li>Generates campaign report if any accidents occur</li>
     * </ul>
     *
     * @param campaign              the current campaign
     * @param techUUIDs             list of technicians assigned to salvage operations (may be modified if techs die)
     * @param numberOfSalvagedUnits the number of units being salvaged
     * @param isCarefulSalvage      {@code true} if the techs worked carefully, making accidents rarer
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static void performRiskySalvageChecks(Campaign campaign, List<UUID> techUUIDs, int numberOfSalvagedUnits,
          boolean isCarefulSalvage) {
        if (techUUIDs.isEmpty()) {
            return;
        }

        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        final boolean isUseAdvancedMedical = campaignOptions.isUseAdvancedMedical();
        final int fatigueRate = campaignOptions.get(CampaignOption.FATIGUE_RATE);
        final boolean useInjuryFatigue = InjurySPAUtility.isUseInjuryFatigue(campaignOptions);

        int injuryEvents = getInjuryEventsCount(numberOfSalvagedUnits, isCarefulSalvage);

        List<Person> techs = getValidTechs(campaign, techUUIDs);

        StringBuilder accidentDetails = new StringBuilder();
        for (int i = 0; i < injuryEvents; i++) {
            if (techs.isEmpty()) {
                break;
            }

            Person victim = ObjectUtility.getRandomItem(techs);

            if (campaignOptions.get(CampaignOption.USE_EDGE) && victim.getCurrentEdge() > 0) {
                if (performEdgeReroll(campaign, victim, isCarefulSalvage)) {
                    continue;
                }
            }

            int newHits = injuryVictim(campaign, victim, useInjuryFatigue, fatigueRate, isUseAdvancedMedical);

            boolean isKilled = testForDeath(campaign, victim, techs);
            accidentDetails.append(getAccidentDetail(victim, newHits, isKilled));

            MekHQ.triggerEvent(new PersonChangedEvent(victim));
        }

        if (!accidentDetails.isEmpty()) {
            campaign.addReport(MEDICAL,
                  getFormattedTextAt(RESOURCE_BUNDLE, "CamOpsSalvageUtilities.accident",
                        spanOpeningWithCustomColor(getWarningColor()), CLOSING_SPAN_TAG) + accidentDetails);
        }
    }

    /**
     * Builds the report line describing what happened to a single accident victim.
     *
     * @param victim   the tech injured in the accident
     * @param newHits  the number of hits the tech took in this accident
     * @param isKilled {@code true} if the accident killed the tech
     *
     * @return a report line naming the tech (hyperlinked), the hits they took, and whether they died
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static String getAccidentDetail(Person victim, int newHits, boolean isKilled) {
        if (isKilled) {
            return getFormattedTextAt(RESOURCE_BUNDLE, "CamOpsSalvageUtilities.accident.killed",
                  victim.getHyperlinkedFullTitle(), newHits, spanOpeningWithCustomColor(getNegativeColor()),
                  CLOSING_SPAN_TAG);
        }

        return getFormattedTextAt(RESOURCE_BUNDLE, "CamOpsSalvageUtilities.accident.injured",
              victim.getHyperlinkedFullTitle(), newHits);
    }

    /**
     * Checks whether an accident victim's injuries have killed them, and if so, marks them as dead.
     *
     * @param campaign the current campaign
     * @param victim   the tech injured in the accident
     * @param techs    the techs still eligible to be injured; the victim is removed if they died
     *
     * @return {@code true} if the victim died
     */
    private static boolean testForDeath(Campaign campaign, Person victim, List<Person> techs) {
        if (victim.getTotalInjurySeverity() >= DEATH) {
            victim.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ACCIDENTAL);
            techs.remove(victim); // We're nice enough that we only kill each tech once
            return true;
        }

        return false;
    }

    /**
     * Injures an accident victim, applying 1d6 hits adjusted for their SPAs.
     *
     * @return the number of hits the victim took
     */
    private static int injuryVictim(Campaign campaign, Person victim, boolean useInjuryFatigue, int fatigueRate,
          boolean isUseAdvancedMedical) {
        int newHits = d6(1);
        newHits = InjurySPAUtility.adjustInjuriesAndFatigueForSPAs(victim, useInjuryFatigue, fatigueRate, newHits);

        if (isUseAdvancedMedical) {
            InjuryUtil.resolveCombatDamage(campaign, victim, newHits);
        } else {
            int priorHits = victim.getHits();
            victim.setHits(priorHits + newHits);
        }

        // Process after the injuries are applied, so the injured victim isn't sent on leave
        if (useInjuryFatigue) {
            Fatigue.processFatigueActions(campaign, victim);
        }

        return newHits;
    }

    private static boolean performEdgeReroll(Campaign campaign, Person victim, boolean isCarefulSalvage) {
        if (victim.getOptions().booleanOption(PersonnelOptions.EDGE_SALVAGE_ACCIDENTS)) {
            campaign.addReport(PERSONNEL,
                  getFormattedTextAt(RESOURCE_BUNDLE, "CamOpsSalvageUtilities.reroll",
                        victim.getHyperlinkedName()));
            victim.spendEdge();

            return !isAccidentRoll(isCarefulSalvage);
        }

        return false;
    }

    private static List<Person> getValidTechs(Campaign campaign, List<UUID> techUUIDs) {
        List<Person> techs = new ArrayList<>();
        for (UUID uuid : techUUIDs) {
            Person tech = campaign.getPlayerForce().getHumanResources().getPerson(uuid);
            if (tech == null) {
                LOGGER.error("Salvage tech {} not found in campaign", uuid);
                continue;
            }

            techs.add(tech);
        }
        return techs;
    }

    private static int getInjuryEventsCount(int numberOfSalvagedUnits, boolean isCarefulSalvage) {
        int injuryEvents = 0;
        for (int i = 0; i < numberOfSalvagedUnits; i++) {
            if (isAccidentRoll(isCarefulSalvage)) {
                injuryEvents++;
            }
        }
        return injuryEvents;
    }

    /**
     * Rolls for a salvage accident: snake eyes on 2d6, or a 3 on 3d6 if the techs are working carefully.
     *
     * @param isCarefulSalvage {@code true} if the techs are working carefully
     *
     * @return {@code true} if there is an accident
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static boolean isAccidentRoll(boolean isCarefulSalvage) {
        if (isCarefulSalvage) {
            return d6(3) == 3;
        }
        return d6(2) == 2;
    }

    /**
     * Deducts the minutes spent on salvage operations from the assigned technicians.
     *
     * <p>The work is spread as evenly as possible across the technicians. Techs with the least remaining time are
     * processed first; any share they cannot cover is carried over to the techs with more time remaining.</p>
     *
     * <p>If a technician UUID cannot be found in the campaign, an error is logged and that entry is skipped.</p>
     *
     * @param campaign    the campaign containing the technicians
     * @param techs       list of technician UUIDs whose time should be depleted
     * @param minutesUsed the total number of minutes spent on salvage operations
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static void depleteTechMinutes(Campaign campaign, List<UUID> techs, int minutesUsed) {
        List<Person> validTechs = getValidTechs(campaign, techs);
        validTechs.sort(Comparator.comparingInt(Person::getMinutesLeft));

        int remainingMinutes = max(0, minutesUsed);
        int techsRemaining = validTechs.size();
        for (Person tech : validTechs) {
            if (remainingMinutes <= 0) {
                break;
            }

            int minutesLeft = max(0, tech.getMinutesLeft());
            int share = (remainingMinutes + techsRemaining - 1) / techsRemaining; // Round up
            int minutesSpent = Math.min(share, minutesLeft);

            tech.setMinutesLeft(minutesLeft - minutesSpent);
            remainingMinutes -= minutesSpent;
            techsRemaining--;
        }
    }

    /**
     * A lightweight record for associating a {@link StratConTrackState} with its corresponding {@link StratConCoords}
     * on the campaign map.
     *
     * <p>This is used internally when resolving which strategic track and coordinates a scenario belongs to during
     * salvage team deployment. It allows both values to be returned together as a single, immutable result.</p>
     *
     * @param track  the {@link StratConTrackState} that contains the scenario
     * @param coords the {@link StratConCoords} location of the scenario within that track
     *
     * @author Illiani
     * @since 0.50.10
     */
    private record TrackLocation(StratConTrackState track, StratConCoords coords) {}

    /**
     * Searches a given {@link StratConCampaignState} for the track and coordinates corresponding to a specific
     * {@link Scenario}.
     *
     * <p>This method iterates over all tracks and scenarios within the provided campaign state, comparing each
     * scenario’s backing scenario ID to the ID of the provided {@link Scenario}. When a match is found, the associated
     * track and coordinates are returned as a {@link TrackLocation}.</p>
     *
     * @param scenario the scenario to locate within the campaign state
     * @param state    the {@link StratConCampaignState} to search
     *
     * @return an {@link Optional} containing the {@link TrackLocation} if found, or an empty Optional if the scenario
     *       is not part of any track
     *
     * @since 0.50.10
     */
    private static Optional<TrackLocation> findTrackAndCoords(Scenario scenario, StratConCampaignState state) {
        final int scenarioId = scenario.getId();
        for (StratConTrackState track : state.getTracks()) {
            for (Map.Entry<StratConCoords, StratConScenario> entry : track.getScenarios().entrySet()) {
                if (entry.getValue().getBackingScenarioID() == scenarioId) {
                    return Optional.of(new TrackLocation(track, entry.getKey()));
                }
            }
        }

        return Optional.empty();
    }

    /**
     * Deploys all salvage forces from a scenario onto its corresponding strategic track location within the contract’s
     * {@link StratConCampaignState}.
     *
     * <p>This method identifies the {@link StratConTrackState} and {@link StratConCoords} that correspond to the
     * given {@link Scenario}, and assigns each salvage-capable {@link Formation} participating in the scenario to that
     * location. If the scenario is not part of an {@link AbstractContract}, or if the contract has no active strategic
     * campaign state, the method exits without making changes.</p>
     *
     * @param campaign the active {@link Campaign} containing forces and missions
     * @param scenario the {@link Scenario} whose salvage teams are being deployed
     *
     * @since 0.50.10
     */
    public static void deploySalvageTeams(Campaign campaign, Scenario scenario) {
        final AbstractContract mission = campaign.getContract(scenario.getMissionId());

        final StratConCampaignState state = mission.getStratConCampaignState();
        if (state == null) {
            return;
        }

        findTrackAndCoords(scenario, state).ifPresent(loc -> {
            for (int forceId : scenario.getSalvageFormations()) {
                Formation formation = campaign.getPlayerForce().getFormation(forceId);
                if (formation != null) {
                    loc.track().assignForce(forceId, loc.coords(), campaign.getLocalDate(), false);
                }
            }
        });
    }

    /**
     * Releases formations that an earlier salvage plan deployed on StratCon for this scenario, but which the player
     * has since left out of the plan.
     *
     * <p>Only formations deployed to this scenario's hex are released. A formation deployed anywhere else, or fighting
     * in this scenario, keeps its deployment.</p>
     *
     * @param campaign     the active {@link Campaign}
     * @param scenario     the scenario the formations were planned to salvage
     * @param formationIds the formations dropped from the salvage plan
     *
     * @since 0.51.01
     */
    public static void withdrawSalvageTeams(Campaign campaign, Scenario scenario, List<Integer> formationIds) {
        final AbstractContract mission = campaign.getContract(scenario.getMissionId());
        if (mission == null) {
            LOGGER.debug("[Salvage] {}: no contract, so no salvage teams to release", scenario.getName());
            return;
        }

        final StratConCampaignState state = mission.getStratConCampaignState();
        if (state == null) {
            LOGGER.debug("[Salvage] {}: contract has no StratCon state, so no salvage teams to release",
                  scenario.getName());
            return;
        }

        Optional<TrackLocation> location = findTrackAndCoords(scenario, state);
        if (location.isEmpty()) {
            LOGGER.debug("[Salvage] {}: scenario is not on a StratCon track, so no salvage teams to release",
                  scenario.getName());
            return;
        }

        StratConTrackState track = location.get().track();
        StratConCoords scenarioCoords = location.get().coords();
        List<Integer> releasedFormationIds = new ArrayList<>();
        for (int formationId : formationIds) {
            boolean isDeployedToScenarioHex = scenarioCoords.equals(track.getAssignedForceCoords().get(formationId));
            Formation formation = campaign.getPlayerForce().getFormation(formationId);
            boolean isFightingInScenario = (formation != null) && (formation.getScenarioId() == scenario.getId());
            if (isDeployedToScenarioHex && !isFightingInScenario) {
                track.unassignFormation(formationId);
                releasedFormationIds.add(formationId);
            }
        }

        LOGGER.debug("[Salvage] {}: released formations {} of dropped formations {} from StratCon", scenario.getName(),
              releasedFormationIds, formationIds);
    }
}
