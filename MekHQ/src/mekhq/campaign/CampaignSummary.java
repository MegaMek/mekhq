/*
 * Copyright (C) 2020-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign;

import static mekhq.campaign.mission.utilities.TransportCostCalculations.calculateSpareBayCargoCapacity;
import static mekhq.campaign.personnel.PersonnelOptions.ADMIN_TETRIS_MASTER;
import static mekhq.campaign.personnel.turnoverAndRetention.Fatigue.areFieldKitchensWithinCapacity;
import static mekhq.campaign.personnel.turnoverAndRetention.Fatigue.checkFieldKitchenCapacity;
import static mekhq.campaign.personnel.turnoverAndRetention.Fatigue.checkFieldKitchenUsage;
import static mekhq.campaign.personnel.turnoverAndRetention.RetirementDefectionTracker.getCombinedSkillValues;
import static mekhq.campaign.personnel.turnoverAndRetention.RetirementDefectionTracker.getHRStrain;
import static mekhq.campaign.personnel.turnoverAndRetention.RetirementDefectionTracker.getHRStrainModifier;
import static mekhq.campaign.randomEvents.prisoners.PrisonerEventManager.calculatePrisonerCapacity;
import static mekhq.campaign.randomEvents.prisoners.PrisonerEventManager.calculatePrisonerCapacityUsage;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.getWarningColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import megamek.common.units.Entity;
import megamek.common.units.EntityWeightClass;
import megamek.common.units.Infantry;
import megamek.common.units.UnitType;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.force.Formation;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.MissionStatus;
import mekhq.campaign.mission.rentals.ContractRentalType;
import mekhq.campaign.mission.rentals.FacilityRentals;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.CargoStatistics;
import mekhq.campaign.unit.HangarStatistics;
import mekhq.campaign.unit.Unit;

/**
 * calculates and stores summary information on a campaign for use in reporting, mostly for the command center
 */
public class CampaignSummary {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.CampaignSummary";

    private static final String WARNING_ICON = "\u26A0";

    Campaign campaign;

    // unit totals
    private int mekCount;
    private int veeCount;
    private int aeroCount;
    private int infantryCount;
    private int totalUnitCount;

    // unit weight class (canonical class codes from Entity.getWeightClass, averaged within each unit
    // type so 'Mek thresholds don't get applied to tanks). Gun emplacements and Infantry are
    // intentionally excluded — they aren't meaningful here.
    private int mekWeightCodeSum;
    private int mekWeightCount;
    private int veeWeightCodeSum;
    private int veeWeightCount;
    private int aeroWeightCodeSum;
    private int aeroWeightCount;
    private int protoWeightCodeSum;
    private int protoWeightCount;
    private int baWeightCodeSum;
    private int baWeightCount;

    // unit damage status
    private int[] countDamageStatus;

    // personnel totals
    private int totalCombatPersonnel;
    private int totalSupportPersonnel;
    private int totalInjuries;

    // mission status
    private int[] countMissionByStatus;
    private int completedMissions;

    // cargo
    private double cargoCapacity;
    private double cargoTons;

    // transport capacity
    private int unitsOver;
    private int unitsTransported;
    private int nDS;

    /**
     * Create a CampaignSummary
     */
    public CampaignSummary() {
    }

    /**
     * Link this CampaignSummary to a Campaign instance and update state with information from it.
     *
     * @param campaign Campaign to link
     */
    public void setCampaign(Campaign campaign) {
        this.campaign = campaign;
        updateInformation();
    }

    /**
     * This will update all the values in CampaignSummary to the latest from the campaign. It should be run before
     * pulling out any reports
     */
    public void updateInformation() {
        // personnel
        totalCombatPersonnel = 0;
        totalSupportPersonnel = 0;
        totalInjuries = 0;
        for (Person person : campaign.getPlayerForce().getHumanResources().getActivePersonnel(false, false)) {
            if (person.getPrimaryRole().isCombat()) {
                totalCombatPersonnel++;
            } else if (!person.isDependent()) {
                totalSupportPersonnel++;
            }

            if (person.needsFixing()) {
                totalInjuries++;
            }
        }

        // units
        countDamageStatus = new int[Entity.DMG_CRIPPLED + 1];
        mekCount = 0;
        veeCount = 0;
        aeroCount = 0;
        infantryCount = 0;
        mekWeightCodeSum = 0;
        mekWeightCount = 0;
        veeWeightCodeSum = 0;
        veeWeightCount = 0;
        aeroWeightCodeSum = 0;
        aeroWeightCount = 0;
        protoWeightCodeSum = 0;
        protoWeightCount = 0;
        baWeightCodeSum = 0;
        baWeightCount = 0;
        int squadCount = 0;
        for (Unit unit : campaign.getPlayerForce().allUnits()) {
            Entity entity = unit.getEntity();
            // Support carriers are an organisational wrapper; their occupants are ordinary support personnel
            if (unit.isCarrier() ||
                      unit.isUnmanned() ||
                      unit.isSalvage() ||
                      unit.isMothballed() ||
                      unit.isMothballing() ||
                      !unit.isPresent() ||
                      (null == entity)) {
                continue;
            }
            countDamageStatus[unit.getDamageState()]++;
            // Per-type weight-class buckets use canonical breakpoints from EntityWeightClass:
            // 'Mek 35/55/75/100/135, Tank/VTOL 39/59/79/100/300, Aero 45/70/100,
            // ProtoMek 3/5/7/9/10, BA 0.4/0.75/1/1.5/2 per trooper.
            // Gun Emplacements and Infantry are deliberately not bucketed.
            switch (entity.getUnitType()) {
                case UnitType.MEK:
                    mekCount++;
                    mekWeightCodeSum += entity.getWeightClass();
                    mekWeightCount++;
                    break;
                case UnitType.PROTOMEK:
                    mekCount++;
                    protoWeightCodeSum += entity.getWeightClass();
                    protoWeightCount++;
                    break;
                case UnitType.VTOL:
                case UnitType.TANK:
                    veeCount++;
                    veeWeightCodeSum += entity.getWeightClass();
                    veeWeightCount++;
                    break;
                case UnitType.AEROSPACE_FIGHTER:
                case UnitType.CONV_FIGHTER:
                    aeroCount++;
                    aeroWeightCodeSum += entity.getWeightClass();
                    aeroWeightCount++;
                    break;
                case UnitType.BATTLE_ARMOR:
                    infantryCount++;
                    baWeightCodeSum += entity.getWeightClass();
                    baWeightCount++;
                    break;
                case UnitType.INFANTRY:
                    Infantry i = (Infantry) entity;
                    squadCount += i.getSquadCount();
                    break;
            }
        }
        // squad should count as 1/4 of a unit for force composition
        infantryCount += (int) Math.ceil(squadCount / 4.0);
        totalUnitCount = mekCount + veeCount + infantryCount + aeroCount;

        // missions
        countMissionByStatus = new int[MissionStatus.values().length];
        for (AbstractContract contract : campaign.getContractHistoryAsMap().values()) {
            // No status-based accessor covers "every status including active", so the raw map is right here - but it
            // is unfiltered, so a contract without a status has to be skipped rather than indexed on.
            MissionStatus status = contract.getStatus();
            if (status != null) {
                countMissionByStatus[status.ordinal()]++;
            }
        }

        completedMissions = 0;
        for (MissionStatus status : MissionStatus.values()) {
            if (status.isCompleted()) {
                completedMissions += countMissionByStatus[status.ordinal()];
            }
        }

        // cargo capacity
        CargoStatistics cargoStats = campaign.getCargoStatistics();
        cargoCapacity = cargoStats.getTotalCargoCapacity();

        double tetrisMasterMultiplier = 1.0;
        for (Person person : campaign.getPlayerForce().getHumanResources().getActivePersonnel(false, false)) {
            PersonnelOptions options = person.getOptions();
            if (person.isAdministrator() && options.booleanOption(ADMIN_TETRIS_MASTER)) {
                tetrisMasterMultiplier += 0.05;
            }
        }

        cargoCapacity = cargoCapacity * tetrisMasterMultiplier;
        // Unit bays not needed for our units can carry cargo instead. Cargo rides where the units are, so like the
        // cargo statistics above this counts only the main force's units.
        cargoCapacity += calculateSpareBayCargoCapacity(campaign.getPlayerForce().getHangar().getUnits());

        cargoTons = cargoStats.getCargoTonnage(false);
        double mothballedTonnage = cargoStats.getCargoTonnage(false, true);
        cargoTons = (cargoTons + mothballedTonnage);

        // transport capacity
        HangarStatistics hangarStats = campaign.getHangarStatistics();
        int noMek = Math.max(hangarStats.getNumberOfUnitsByType(Entity.ETYPE_MEK) -
                                   hangarStats.getOccupiedBays(Entity.ETYPE_MEK), 0);
        int noSC = Math.max(hangarStats.getNumberOfUnitsByType(Entity.ETYPE_SMALL_CRAFT) -
                                  hangarStats.getOccupiedBays(Entity.ETYPE_SMALL_CRAFT), 0);
        int noASF = Math.max(hangarStats.getNumberOfUnitsByType(Entity.ETYPE_AEROSPACE_FIGHTER) -
                                   hangarStats.getOccupiedBays(Entity.ETYPE_AEROSPACE_FIGHTER), 0);
        int noLV = Math.max(hangarStats.getNumberOfUnitsByType(Entity.ETYPE_TANK, false, true) -
                                  hangarStats.getOccupiedBays(Entity.ETYPE_TANK, true), 0);
        int noHV = Math.max(hangarStats.getNumberOfUnitsByType(Entity.ETYPE_TANK) -
                                  hangarStats.getOccupiedBays(Entity.ETYPE_TANK), 0);
        int noSH = Math.max(hangarStats.getNumberOfSuperHeavyVehicles() -
                                  hangarStats.getOccupiedSuperHeavyVehicleBays(), 0);
        int noInf = Math.max(hangarStats.getNumberOfUnitsByType(Entity.ETYPE_INFANTRY) -
                                   hangarStats.getOccupiedBays(Entity.ETYPE_INFANTRY), 0);
        int noBA = Math.max(hangarStats.getNumberOfUnitsByType(Entity.ETYPE_BATTLEARMOR) -
                                  hangarStats.getOccupiedBays(Entity.ETYPE_BATTLEARMOR), 0);
        int noProto = Math.max(hangarStats.getNumberOfUnitsByType(Entity.ETYPE_PROTOMEK) -
                                     hangarStats.getOccupiedBays(Entity.ETYPE_PROTOMEK), 0);
        int freeHV = Math.max(hangarStats.getTotalHeavyVehicleBays() - hangarStats.getOccupiedBays(Entity.ETYPE_TANK),
              0);
        int freeSH = Math.max(hangarStats.getTotalSuperHeavyVehicleBays() -
                                    hangarStats.getOccupiedSuperHeavyVehicleBays(), 0);
        int freeSC = Math.max(hangarStats.getTotalSmallCraftBays() -
                                    hangarStats.getOccupiedBays(Entity.ETYPE_SMALL_CRAFT), 0);

        // check for free bays elsewhere
        noASF = Math.max(noASF - freeSC, 0);
        noLV = Math.max(noLV - freeHV, 0);
        int heavyVehiclesInSuperHeavyBays = Math.min(noHV, freeSH);
        noHV -= heavyVehiclesInSuperHeavyBays;
        freeSH -= heavyVehiclesInSuperHeavyBays;
        noLV = Math.max(noLV - freeSH, 0);

        unitsOver = noMek + noSC + noASF + noLV + noHV + noSH + noInf + noBA + noProto;
        int totalBayUnits = hangarStats.getNumberOfUnitsByType(Entity.ETYPE_MEK) +
                                  hangarStats.getNumberOfUnitsByType(Entity.ETYPE_SMALL_CRAFT) +
                                  hangarStats.getNumberOfUnitsByType(Entity.ETYPE_AEROSPACE_FIGHTER) +
                                  hangarStats.getNumberOfUnitsByType(Entity.ETYPE_TANK, false, true) +
                                  hangarStats.getNumberOfUnitsByType(Entity.ETYPE_TANK) +
                                  hangarStats.getNumberOfSuperHeavyVehicles() +
                                  hangarStats.getNumberOfUnitsByType(Entity.ETYPE_INFANTRY) +
                                  hangarStats.getNumberOfUnitsByType(Entity.ETYPE_BATTLEARMOR) +
                                  hangarStats.getNumberOfUnitsByType(Entity.ETYPE_PROTOMEK);
        unitsTransported = Math.max(totalBayUnits - unitsOver, 0);

        nDS = hangarStats.getNumberOfUnitsByType(Entity.ETYPE_DROPSHIP);
    }

    /**
     * A report that gives numbers of combat and support personnel as well as injuries
     *
     * @return a <code>String</code> of the report
     */
    public String getPersonnelReport() {
        return totalCombatPersonnel + " combat, " + totalSupportPersonnel + " support (" + totalInjuries + " injured)";
    }

    /**
     * A report that gives the number of units in different damage states
     *
     * @return a <code>String</code> of the report
     */
    public String getForceRepairReport() {
        return countDamageStatus[Entity.DMG_LIGHT] +
                     " light, " +
                     countDamageStatus[Entity.DMG_MODERATE] +
                     " moderate, " +
                     countDamageStatus[Entity.DMG_HEAVY] +
                     " heavy, " +
                     countDamageStatus[Entity.DMG_CRIPPLED] +
                     " crippled";
    }

    /**
     * Returns the per-unit-type average weight class as a comma-separated string, mirroring the style of
     * {@link #getForceCompositionReport()}. Each unit's class code comes from {@link Entity#getWeightClass()}
     * (Mek 35/55/75/100/135, Tank 39/59/79/100/300, Aero 45/70/100, ProtoMek 3/5/7/9/10, BA per-trooper
     * 0.4/0.75/1/1.5/2), averaged within its own type bucket. Gun Emplacements and Infantry are excluded.
     *
     * @return a string such as {@code "Medium Mek, Heavy Armor, Light Aero"} — empty types are omitted
     */
    public String getUnitWeightReport() {
        List<String> segments = new ArrayList<>();
        appendWeightSegment(segments, mekWeightCodeSum, mekWeightCount, "Mek");
        appendWeightSegment(segments, veeWeightCodeSum, veeWeightCount, "Armor");
        appendWeightSegment(segments, aeroWeightCodeSum, aeroWeightCount, "Aero");
        appendWeightSegment(segments, protoWeightCodeSum, protoWeightCount, "ProtoMek");
        appendWeightSegment(segments, baWeightCodeSum, baWeightCount, "BA");
        return String.join(", ", segments);
    }

    private static void appendWeightSegment(List<String> out, int codeSum, int count, String label) {
        if (count == 0) {
            return;
        }
        int averaged = (int) Math.round((double) codeSum / count);
        out.add(EntityWeightClass.getClassName(averaged) + ' ' + label);
    }

    /**
     * A report that gives the percentage composition of the force in mek, armor, infantry, and aero units.
     *
     * @return a <code>String</code> of the report
     */
    public String getForceCompositionReport() {
        List<String> composition = new ArrayList<>();
        if (mekCount > 0) {
            composition.add((int) Math.round(100 * mekCount / (double) totalUnitCount) + "% mek");
        }
        if (veeCount > 0) {
            composition.add((int) Math.round(100 * veeCount / (double) totalUnitCount) + "% armor");
        }
        if (infantryCount > 0) {
            composition.add((int) Math.round(100 * infantryCount / (double) totalUnitCount) + "% infantry");
        }
        if (aeroCount > 0) {
            composition.add((int) Math.round(100 * aeroCount / (double) totalUnitCount) + "% aero");
        }
        return String.join(", ", composition);
    }

    /**
     * A report that gives the percentage of successful missions
     *
     * @return a <code>String</code> of the report
     */
    public String getMissionSuccessReport() {
        int successRate = (int) Math.round((100 * countMissionByStatus[MissionStatus.SUCCESS.ordinal()]) /
                                                 (double) completedMissions);
        return successRate + "%";
    }

    /**
     * Generates a report string with the current and maximum cargo capacity. It is intended to be embedded into HTML
     * documents.
     * <p>The comparison between the current and maximum cargo capacity determines the font's color in the report.</p>
     * <ul>
     *     <li>If the current cargo exceeds the maximum capacity, the color is set to MHQ's defined negative color.</li>
     *     <li>If the current cargo equals the maximum capacity, the color is set to MHQ's defined warning color.</li>
     *     <li>In other cases, the regular color is used.</li>
     * </ul>
     * <p>The current cargo capacity (cargoTons) and maximum cargo capacity (cargoCapacity) are rounded to 1 decimal
     * place.</p>
     *
     * @return A string containing the cargo capacity report; may contain HTML tags, but it's not wrapped into
     *       &lt;html&gt;
     */
    public String getCargoCapacityReport() {
        // BigDecimal cannot parse "Infinity"/"NaN", so a non-finite figure here throws a
        // NumberFormatException that repeats on every Command Center refresh and effectively bricks the
        // save (see MekHQ issue #9616). Clamp non-finite values to 0 before formatting.
        BigDecimal roundedCargo = new BigDecimal(Double.toString(Double.isFinite(cargoTons) ? cargoTons : 0.0));
        roundedCargo = roundedCargo.setScale(1, RoundingMode.HALF_UP);

        BigDecimal roundedCapacity = new BigDecimal(
              Double.toString(Double.isFinite(cargoCapacity) ? cargoCapacity : 0.0));
        roundedCapacity = roundedCapacity.setScale(1, RoundingMode.HALF_UP);

        int comparison = roundedCargo.compareTo(roundedCapacity);

        StringBuilder report = new StringBuilder();

        if (comparison > 0) {
            report.append("<font color='").append(getWarningColor()).append("'>");
        }
        report.append(roundedCargo).append(" tons (").append(roundedCapacity).append(" tons capacity)");
        if (comparison > 0) {
            report.append("</font>");
        }

        return report.toString();
    }

    /**
     * A report that gives information about the transportation capacity
     *
     * @return a <code>String</code> of the report
     */
    public String getTransportCapacity() {
        int percentTransported = 0;
        if ((unitsOver + unitsTransported) > 0) {
            percentTransported = 100 - (int) Math.round(100 * unitsOver / (double) (unitsOver + unitsTransported));
        }
        String dropshipAppend = "";
        int dockingCollars = campaign.getHangarStatistics().getTotalDockingCollars();
        if (nDS > 0) {
            dropshipAppend = ", " + nDS + " dropships/" + dockingCollars + " docking collars";
        }

        return percentTransported + "% bay capacity" + dropshipAppend;
    }

    /**
     * Generates an administrative capacity report for the Command Center.
     *
     * @param campaign the campaign for which the administrative capacity report is generated
     *
     * @return the administrative capacity report in HTML format
     */
    @Deprecated(since = "0.50.07", forRemoval = true)
    public String getAdministrativeCapacityReport(Campaign campaign) {
        return getHRCapacityReport(campaign);
    }

    /**
     * Generates an administrative capacity report for the Command Center.
     *
     * @param campaign the campaign for which the administrative capacity report is generated
     *
     * @return the administrative capacity report in HTML format
     */
    public String getHRCapacityReport(Campaign campaign) {
        int combinedSkillValues = getCombinedSkillValues(campaign, SkillType.S_ADMIN);

        StringBuilder hrCapacityReport = new StringBuilder().append("<html>")
                                               .append(getHRStrain(campaign))
                                               .append(" / ")
                                               .append(campaign.getCampaignOptions().get(CampaignOption.HR_CAPACITY) *
                                                             combinedSkillValues)
                                               .append(" personnel");

        if (getHRStrainModifier(campaign) > 0) {
            hrCapacityReport.append(spanOpeningWithCustomColor(getNegativeColor()))
                  .append(" (<b>+")
                  .append(getHRStrainModifier(campaign))
                  .append("</b>)")
                  .append(CLOSING_SPAN_TAG)
                  .append(" ")
                  .append(WARNING_ICON);
        }

        hrCapacityReport.append("</html>");

        return hrCapacityReport.toString();
    }

    /**
     * Returns a summary of fatigue related facilities.
     *
     * @return A summary of fatigue related facilities.
     */
    public String getFacilityReport() {
        final String WARNING = " " + WARNING_ICON;
        CampaignOptions campaignOptions = campaign.getCampaignOptions();

        boolean exceedsDoctorCapacity;
        String color;
        String closingSpan;
        String colorBlindWarning;

        StringBuilder report = new StringBuilder("<html>");

        // Field Kitchens
        List<Unit> unitsInToe = campaign.getPlayerForce().getFormation(Formation.FORMATION_ORIGIN)
                                      .getAllUnitsAsUnits(campaign.getPlayerForce().getHangar(), false);
        if (campaignOptions.get(CampaignOption.USE_FATIGUE)) {
            int fieldKitchenCapacity = checkFieldKitchenCapacity(unitsInToe, campaignOptions.get(CampaignOption.FIELD_KITCHEN_CAPACITY));
            fieldKitchenCapacity += FacilityRentals.getCapacityIncreaseFromRentals(campaign.getActiveContracts(),
                  ContractRentalType.KITCHENS);

            int fieldKitchenUsage = checkFieldKitchenUsage(campaign.getPlayerForce()
                                                                 .getHumanResources()
                                                                 .getActivePersonnel(false, false),
                  campaignOptions.get(CampaignOption.FIELD_KITCHEN_IGNORE_NON_COMBATANTS), campaign);

            boolean isWithinCapacity = areFieldKitchensWithinCapacity(fieldKitchenCapacity, fieldKitchenUsage);
            color = isWithinCapacity ?
                          "" :
                          spanOpeningWithCustomColor(getWarningColor());
            closingSpan = isWithinCapacity ? "" : CLOSING_SPAN_TAG;
            colorBlindWarning = isWithinCapacity ? "" : WARNING;

            report.append(getFormattedTextAt(RESOURCE_BUNDLE, "CampaignSummary.facilityReport.fieldKitchens",
                  color,
                  fieldKitchenUsage,
                  fieldKitchenCapacity,
                  closingSpan,
                  colorBlindWarning));
        }

        // Hospital Beds
        if (campaignOptions.isUseAdvancedMedical()) {
            if (campaignOptions.get(CampaignOption.USE_FATIGUE)) {
                report.append("<br>");
            }

            int injuredPersonnel = campaign.getPlayerForce().getHumanResources().getPatients().size();
            int injuredWithMainForce = 0;
            for (Person patient : campaign.getPlayerForce().getHumanResources().getPatients()) {
                if (LocationUtils.isWithMainForce(patient, campaign)) {
                    injuredWithMainForce++;
                }
            }
            boolean useMASHTheatres = campaignOptions.get(CampaignOption.USE_MASH_THEATRES);
            int mashTheatreCapacity;
            mashTheatreCapacity = useMASHTheatres ?
                                        campaign.getPlayerForce().calculateMASHTheaterCapacity(campaign) :
                                        Integer.MAX_VALUE;

            final boolean isDoctorsUseAdministration = campaignOptions.get(CampaignOption.DOCTORS_USE_ADMINISTRATION);
            final int maximumPatients = campaignOptions.get(CampaignOption.MAXIMUM_PATIENTS);
            int doctorCapacity = 0;
            for (Person person : campaign.getPlayerForce().getHumanResources().getActivePersonnel(false, false)) {
                doctorCapacity += person.getDoctorMedicalCapacity(isDoctorsUseAdministration, maximumPatients);
            }

            exceedsDoctorCapacity = injuredPersonnel > doctorCapacity;
            // The MASH theatres travel with the main force, so only its patients fill them
            boolean exceedsMASHCapacity = injuredWithMainForce > mashTheatreCapacity;

            color = exceedsDoctorCapacity ? spanOpeningWithCustomColor(getNegativeColor()) : "";
            closingSpan = exceedsDoctorCapacity ? CLOSING_SPAN_TAG : "";
            colorBlindWarning = exceedsDoctorCapacity ? WARNING : "";

            String mashColor = exceedsMASHCapacity ? spanOpeningWithCustomColor(getNegativeColor()) : "";
            String mashColorBlindWarning = exceedsMASHCapacity ? WARNING : "";
            String mashClosingSpan = exceedsMASHCapacity ? CLOSING_SPAN_TAG : "";

            if (useMASHTheatres) {
                report.append(getFormattedTextAt(RESOURCE_BUNDLE,
                      "CampaignSummary.facilityReport.hospitalBeds.mashTracking",
                      color,
                      injuredPersonnel,
                      doctorCapacity,
                      closingSpan,
                      colorBlindWarning,
                      mashColor,
                      mashTheatreCapacity,
                      mashClosingSpan,
                      mashColorBlindWarning));
            } else {
                report.append(getFormattedTextAt(RESOURCE_BUNDLE,
                      "CampaignSummary.facilityReport.hospitalBeds.normal",
                      color,
                      injuredPersonnel,
                      doctorCapacity,
                      closingSpan,
                      colorBlindWarning));
            }
        }

        // Prisoners
        if (!campaignOptions.get(CampaignOption.PRISONER_CAPTURE_STYLE).isNone()) {
            if (campaignOptions.get(CampaignOption.USE_FATIGUE) || campaignOptions.isUseAdvancedMedical()) {
                report.append("<br>");
            }
            int capacityUsage = calculatePrisonerCapacityUsage(campaign);
            int prisonerCapacity = calculatePrisonerCapacity(campaign);

            exceedsDoctorCapacity = capacityUsage > prisonerCapacity;

            color = capacityUsage > (prisonerCapacity * 0.75) // at risk of a minor event
                          ? spanOpeningWithCustomColor(getWarningColor()) : "";
            color = exceedsDoctorCapacity // at risk of a major event
                          ? spanOpeningWithCustomColor(getNegativeColor()) : color;
            closingSpan = exceedsDoctorCapacity ? CLOSING_SPAN_TAG : "";
            colorBlindWarning = exceedsDoctorCapacity ? WARNING : "";

            report.append(getFormattedTextAt(RESOURCE_BUNDLE, "CampaignSummary.facilityReport.prisonerCapacity",
                  color,
                  capacityUsage,
                  prisonerCapacity,
                  closingSpan,
                  colorBlindWarning));
        }

        return report.append("</html>").toString();
    }
}
