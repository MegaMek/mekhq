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
package mekhq.campaign.personnel.medical.advancedMedicalAlternate;

import static java.lang.Math.round;
import static megamek.common.compute.Compute.randomInt;
import static mekhq.campaign.enums.DailyReportType.MEDICAL;
import static mekhq.campaign.personnel.PersonnelOptions.FLAW_POOR_IMMUNE_SYSTEM;
import static mekhq.campaign.personnel.PersonnelOptions.FLAW_SUPER_SPREADER;
import static mekhq.campaign.personnel.PersonnelOptions.FLAW_VACCINE_DODGER;
import static mekhq.campaign.personnel.PersonnelOptions.UNOFFICIAL_ADAPTIVE_IMMUNITY;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.CanonicalDiseaseType.getAllSystemSpecificDiseasesWithCures;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.getWarningColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.annotation.Nullable;
import megamek.codeUtilities.ObjectUtility;
import megamek.logging.MMLogger;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.location.ILocation;
import mekhq.campaign.location.IPlace;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.log.MedicalLogger;
import mekhq.campaign.personnel.Injury;
import mekhq.campaign.personnel.InjuryType;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.medical.BodyLocation;
import mekhq.campaign.universe.Planet;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogNotification;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogSimple;

/**
 * Manages planetary inoculation systems for campaign personnel.
 *
 * <p>This class handles the vaccination of personnel against planetary diseases, tracking disease spread, and
 * managing the associated costs and administrative processes. It provides functionality for prompting inoculation
 * decisions, processing disease checks, and applying disease effects to personnel.</p>
 *
 * @author Illiani
 * @since 0.50.10
 */
public class Inoculations {
    private static final MMLogger LOGGER = MMLogger.create(Inoculations.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.Inoculations";

    private static final int MONTHLY_NEW_DISEASE_CHANCE = 1000;
    private static final int MONTHLY_DISEASE_SPREAD_CHANCE = 50;

    // ATOW says 50 C-Bills/Person; we've increased it as these vaccines are 100% effective, unlike those in ATOW.
    // They also don't require MedTech checks, and they don't run the risk of an allergic reaction or failing. That
    // suggests these are higher quality. Also, this whole mechanic is meant to be a money sink, so it needs to have
    // some teeth.
    private static final Money INOCULATION_COST_PER_PERSON = Money.of(200);
    // Specific inoculations are more expensive as, in addition to the above benefits, they generally apply to
    // multiple systems.
    private static final Money SPECIFIC_INOCULATION_COST_PER_PERSON = INOCULATION_COST_PER_PERSON.multipliedBy(10);

    private static final int DIALOG_CHOICE_EVERYBODY = 0;
    private static final int DIALOG_CHOICE_MILITARY = 1;
    private static final int DIALOG_CHOICE_CIVILIAN = 2;
    private static final int DIALOG_CHOICE_NOBODY = 3;

    /**
     * Triggers the inoculation prompt dialog for the main force's planet.
     *
     * @param campaign the current campaign
     * @param isAdHoc  {@code true} if this is an adhoc request (player-initiated), {@code false} if automatic
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static void triggerInoculationPrompt(Campaign campaign, boolean isAdHoc) {
        triggerInoculationPrompt(campaign, campaign.getPlayerForce().getForceDetachment(), isAdHoc);
    }

    /**
     * Triggers the inoculation prompt dialog for a place's planet.
     *
     * <p>This method determines which of the personnel at the place need inoculations for its planet, calculates the
     * costs, and presents dialog options to the player. Handles cases where the place is in transit or all its
     * personnel are already vaccinated. Personnel at other places are not offered inoculations for this planet.</p>
     *
     * @param campaign the current campaign
     * @param place    the place whose personnel to inoculate
     * @param isAdHoc  {@code true} if this is an adhoc request (player-initiated), {@code false} if automatic
     */
    public static void triggerInoculationPrompt(Campaign campaign, IPlace place, boolean isAdHoc) {
        AbstractLocation location = findLocationOf(campaign, place);
        if (!location.isOnPlanet()) {
            new ImmersiveDialogNotification(campaign, getTextAt(RESOURCE_BUNDLE, "Inoculations.inTransit"), true);
            return;
        }
        Planet currentPlanet = location.getPlanet();
        String planetId = currentPlanet.getId();
        String systemId = currentPlanet.getParentSystem().getId();
        LocalDate today = campaign.getLocalDate();
        String planetName = currentPlanet.getName(today);

        // Determine who, if anyone, needs inoculations
        Collection<Person> allPersonnel = findPersonnelAt(campaign, place);

        // Generic inoculations
        Set<Person> militaryPersonnelInNeedOfGenericInoculation = new HashSet<>();
        Set<Person> civilianPersonnelInNeedOfGenericInoculation = new HashSet<>();
        gatherPersonnelInNeedOfInoculations(allPersonnel,
              planetId,
              civilianPersonnelInNeedOfGenericInoculation,
              militaryPersonnelInNeedOfGenericInoculation);

        // Canon inoculations
        Set<InjuryType> availableCures = getAllSystemSpecificDiseasesWithCures(systemId, today,
              false);
        Map<String, Set<Person>> militaryPersonnelInNeedOfCanonInoculation = new HashMap<>();
        Map<String, Set<Person>> civilianPersonnelInNeedOfCanonInoculation = new HashMap<>();
        gatherPersonnelInNeedOfCanonInoculations(availableCures,
              allPersonnel,
              civilianPersonnelInNeedOfCanonInoculation,
              militaryPersonnelInNeedOfCanonInoculation);

        // If nobody needs any inoculation, early exit
        if (militaryPersonnelInNeedOfGenericInoculation.isEmpty() &&
                  civilianPersonnelInNeedOfGenericInoculation.isEmpty() &&
                  militaryPersonnelInNeedOfCanonInoculation.isEmpty() &&
                  civilianPersonnelInNeedOfCanonInoculation.isEmpty()) {
            campaign.addReport(MEDICAL, getFormattedTextAt(RESOURCE_BUNDLE, "Inoculations.fullVaccinated", planetName));
            return;
        }

        // Determine inoculation cost
        Money militaryInoculationCost = INOCULATION_COST_PER_PERSON.multipliedBy(
              militaryPersonnelInNeedOfGenericInoculation.size());
        int militaryCanonInoculationMultiplier = 0;
        for (Set<Person> personSet : militaryPersonnelInNeedOfCanonInoculation.values()) {
            militaryCanonInoculationMultiplier += personSet.size();
        }
        Money militaryCanonInoculationCost = SPECIFIC_INOCULATION_COST_PER_PERSON.multipliedBy(
              militaryCanonInoculationMultiplier);

        Money civilianInoculationCost = INOCULATION_COST_PER_PERSON.multipliedBy(
              civilianPersonnelInNeedOfGenericInoculation.size());
        int civilianCanonInoculationMultiplier = 0;
        for (Set<Person> personSet : civilianPersonnelInNeedOfCanonInoculation.values()) {
            civilianCanonInoculationMultiplier += personSet.size();
        }
        Money civilianCanonInoculationCost = SPECIFIC_INOCULATION_COST_PER_PERSON.multipliedBy(
              civilianCanonInoculationMultiplier);

        Money totalMilitaryCost = militaryInoculationCost.plus(militaryCanonInoculationCost);
        Money totalCivilianCost = civilianInoculationCost.plus(civilianCanonInoculationCost);
        Money totalInoculationCost = totalMilitaryCost.plus(totalCivilianCost);

        // Display dialog
        ImmersiveDialogSimple dialog = triggerDialog(campaign,
              allPersonnel,
              planetName,
              totalMilitaryCost.toAmountString(),
              totalCivilianCost.toAmountString(),
              totalInoculationCost.toAmountString(),
              isAdHoc);

        int dialogChoice = dialog.getDialogChoice();
        if (dialogChoice == DIALOG_CHOICE_NOBODY) {
            return;
        }

        // Pool all relevant personnel (we'll filter them later)
        Set<Person> allMilitaryPersonnel = new HashSet<>(militaryPersonnelInNeedOfGenericInoculation);
        for (Set<Person> personnel : militaryPersonnelInNeedOfCanonInoculation.values()) {
            allMilitaryPersonnel.addAll(personnel);
        }

        Set<Person> allCivilianPersonnel = new HashSet<>(civilianPersonnelInNeedOfGenericInoculation);
        for (Set<Person> personnel : civilianPersonnelInNeedOfCanonInoculation.values()) {
            allCivilianPersonnel.addAll(personnel);
        }

        // Process the inculations and fee payment
        handleDialogChoice(campaign,
              dialog.getDialogChoice(),
              today,
              totalInoculationCost,
              allMilitaryPersonnel,
              currentPlanet,
              allCivilianPersonnel,
              militaryInoculationCost,
              civilianInoculationCost);
    }

    /**
     * Silently inoculates eligible personnel at the given place for its planet without displaying a dialog.
     *
     * <p>Only personnel at {@code place} are vaccinated — personnel at other places, including those still on their
     * way to it, are not affected. Vaccine dodgers are still excluded. No cost is charged.</p>
     *
     * @param campaign the current campaign
     * @param place    the place whose personnel should be inoculated
     */
    public static void autoInoculateAll(Campaign campaign, IPlace place) {
        AbstractLocation location = findLocationOf(campaign, place);
        if (!location.isOnPlanet()) {
            return;
        }
        Planet currentPlanet = location.getPlanet();
        LocalDate today = campaign.getLocalDate();

        Set<Person> personnel = new HashSet<>();
        for (Person person : findPersonnelAt(campaign, place)) {
            if (!person.getOptions().booleanOption(FLAW_VACCINE_DODGER)) {
                personnel.add(person);
            }
        }

        inoculatePersonnel(today, personnel, currentPlanet);
    }

    /**
     * Inoculates all campaign personnel when Random Diseases is switched on in a campaign that previously ran without
     * it. No cost is charged.
     *
     * <p>Each place's current planet (if it is not in transit) receives the same coverage as a paid vaccination
     * program for the personnel there, including any galaxy-wide canonical diseases with an available cure. Otherwise,
     * personnel would be left exposed to diseases the infirmary would immediately tell the player to vaccinate
     * against.</p>
     *
     * <p>Personnel are also assumed to hold prior inoculations for their origin planet.</p>
     *
     * @param campaign the current campaign
     *
     * @author Illiani
     * @since 0.51.02
     */
    public static void inoculateAllForNewlyEnabledDiseases(Campaign campaign) {
        LocalDate today = campaign.getLocalDate();
        Set<Person> personnel = new HashSet<>(campaign.getPlayerForce().getHumanResources().getPersonnel());

        for (List<Person> personnelAtPlace : LocationUtils.groupByPlace(personnel, campaign)) {
            AbstractLocation location = findLocationOf(campaign, personnelAtPlace.get(0));
            if (location != null && location.isOnPlanet()) {
                inoculatePersonnel(today, new HashSet<>(personnelAtPlace), location.getPlanet());
            }
        }

        Map<String, Set<InjuryType>> curesBySystem = new HashMap<>();
        for (Person person : personnel) {
            Planet origin = person.getOriginPlanet();
            if (origin == null) {
                continue;
            }

            String originId = origin.getId();
            if (!person.hasPlanetaryInoculation(originId)) {
                person.addPlanetaryInoculation(originId);
                MedicalLogger.inoculation(person, today, origin.getName(today));
            }

            Set<InjuryType> originCures = curesBySystem.computeIfAbsent(origin.getParentSystem().getId(),
                  systemId -> getAllSystemSpecificDiseasesWithCures(systemId, today, true));
            for (InjuryType injuryType : originCures) {
                if (!person.hasCanonDiseaseInoculation(injuryType.getKey())) {
                    person.addCanonDiseaseInoculation(injuryType.getKey());
                    MedicalLogger.specificInoculation(person, today, injuryType.getSimpleName());
                }
            }
        }
    }

    static void gatherPersonnelInNeedOfCanonInoculations(Set<InjuryType> availableCures,
          Collection<Person> allPersonnel,
          Map<String, Set<Person>> civilianPersonnelInNeedOfCanonInoculation,
          Map<String, Set<Person>> militaryPersonnelInNeedOfCanonInoculation) {
        for (InjuryType inoculationType : availableCures) {
            Set<Person> combatantInNeedOfInoculation = new HashSet<>();
            Set<Person> civilianInNeedOfInoculation = new HashSet<>();

            for (Person person : allPersonnel) {
                if (person.getOptions().booleanOption(FLAW_VACCINE_DODGER)) {
                    continue;
                }

                if (!person.hasCanonDiseaseInoculation(inoculationType.getKey())) {
                    if (isCivilianForInoculation(person)) {
                        civilianInNeedOfInoculation.add(person);
                    } else {
                        combatantInNeedOfInoculation.add(person);
                    }
                }
            }

            if (!civilianInNeedOfInoculation.isEmpty()) {
                civilianPersonnelInNeedOfCanonInoculation.put(inoculationType.getKey(), civilianInNeedOfInoculation);
            }

            if (!combatantInNeedOfInoculation.isEmpty()) {
                militaryPersonnelInNeedOfCanonInoculation.put(inoculationType.getKey(), combatantInNeedOfInoculation);
            }
        }
    }

    /**
     * Gathers personnel who need inoculations for the specified planet.
     *
     * <p>Separates personnel into military and civilian lists based on their role and whether they already have
     * inoculations for the current planet.Excludes departed and absent personnel.</p>
     *
     * @param allPersonnel      the collection of all campaign personnel
     * @param planetId          the ID of the planet to check inoculations for
     * @param civilianPersonnel output list to populate with civilians needing inoculations
     * @param militaryPersonnel output list to populate with military personnel needing inoculations
     *
     * @author Illiani
     * @since 0.50.10
     */
    static void gatherPersonnelInNeedOfInoculations(Collection<Person> allPersonnel, String planetId,
          Set<Person> civilianPersonnel, Set<Person> militaryPersonnel) {
        for (Person person : allPersonnel) {
            if (person.getOptions().booleanOption(FLAW_VACCINE_DODGER)) {
                continue;
            }

            if (person.hasPlanetaryInoculation(planetId)) {
                continue;
            }

            if (isCivilianForInoculation(person)) {
                civilianPersonnel.add(person);
            } else {
                militaryPersonnel.add(person);
            }
        }
    }

    /**
     * Civilians assigned to a unit, either as crew or as a tech, are treated as military staff for inoculation
     * purposes.
     */
    private static boolean isCivilianForInoculation(Person person) {
        return person.isCivilian() && person.getUnit() == null && person.getTechUnits().isEmpty();
    }

    /**
     * Creates and displays the inoculation dialog with appropriate options and costs.
     *
     * @param campaign         the current campaign
     * @param personnelAtPlace the personnel at the place being inoculated, whose senior doctor speaks
     * @param planetName   the name of the planet requiring inoculations
     * @param militaryCost the formatted cost string for military personnel inoculations
     * @param civilianCost the formatted cost string for civilian personnel inoculations
     * @param totalCost    the formatted total cost string for all inoculations
     * @param isAdHoc      true if this is an adhoc request, false if automatic
     *
     * @return the dialog instance with the player's choice
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static ImmersiveDialogSimple triggerDialog(Campaign campaign, Collection<Person> personnelAtPlace,
          String planetName, String militaryCost, String civilianCost, String totalCost, boolean isAdHoc) {
        // The doctor who speaks is one at the place being inoculated
        List<Person> doctors = new ArrayList<>(campaign.getPlayerForce().getHumanResources().getDoctors());
        doctors.retainAll(new HashSet<>(personnelAtPlace));
        Person seniorDoctor = getDoctor(doctors, campaign);

        String inCharacterKey = isAdHoc ? "Inoculations.prompt.ic.adHoc" : "Inoculations.prompt.ic";
        String outOfCharacterKey = isAdHoc ? "Inoculations.prompt.ooc.adHoc" : "Inoculations.prompt.ooc";

        return new ImmersiveDialogSimple(campaign,
              seniorDoctor,
              null,
              getFormattedTextAt(RESOURCE_BUNDLE, inCharacterKey, campaign.getCommanderAddress(), planetName,
                    campaign.getPlayerForce().getFunds().toAmountString()),
              getButtons(militaryCost, civilianCost, totalCost),
              getTextAt(RESOURCE_BUNDLE, outOfCharacterKey),
              null,
              true);
    }

    /**
     * Handles the player's dialog choice and processes the corresponding inoculations.
     *
     * <p>Based on the choice index, this method processes payment and inoculation for everybody, military only,
     * civilians only, or nobody. Displays failure alerts if payment cannot be processed.</p>
     *
     * @param campaign                the current campaign
     * @param choiceIndex             the index of the dialog choice selected
     * @param today                   the current date
     * @param totalInoculationCost    the total cost for all inoculations
     * @param militaryPersonnel       the list of military personnel to inoculate
     * @param location                the planet where inoculations are being administered
     * @param civilianPersonnel       the list of civilian personnel to inoculate
     * @param militaryInoculationCost the cost for military personnel inoculations
     * @param civilianInoculationCost the cost for civilian personnel inoculations
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void handleDialogChoice(Campaign campaign, int choiceIndex, LocalDate today,
          Money totalInoculationCost, Set<Person> militaryPersonnel, Planet location, Set<Person> civilianPersonnel,
          Money militaryInoculationCost, Money civilianInoculationCost) {
        Finances finances = campaign.getPlayerForce().getFinances();
        switch (choiceIndex) {
            case DIALOG_CHOICE_EVERYBODY -> {
                if (payForInoculations(finances, today, totalInoculationCost)) {
                    inoculatePersonnel(today, militaryPersonnel, location);
                    inoculatePersonnel(today, civilianPersonnel, location);
                } else {
                    transactionFailureAlert(campaign, totalInoculationCost.toAmountString());
                }
            }
            case DIALOG_CHOICE_MILITARY -> {
                if (payForInoculations(finances, today, militaryInoculationCost)) {
                    inoculatePersonnel(today, militaryPersonnel, location);
                } else {
                    transactionFailureAlert(campaign, militaryInoculationCost.toAmountString());
                }
            }
            case DIALOG_CHOICE_CIVILIAN -> {
                if (payForInoculations(finances, today, civilianInoculationCost)) {
                    inoculatePersonnel(today, civilianPersonnel, location);
                } else {
                    transactionFailureAlert(campaign, civilianInoculationCost.toAmountString());
                }
            }
            case DIALOG_CHOICE_NOBODY -> {}
        }
    }

    /**
     * Inoculates all personnel in the provided list for the specified planet.
     *
     * <p>Adds planetary inoculation records to each person and logs the inoculation event.</p>
     *
     * @param today     the current date
     * @param personnel the list of personnel to inoculate
     * @param planet    the planet for which inoculations are being administered
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void inoculatePersonnel(LocalDate today, Set<Person> personnel, Planet planet) {
        String planetName = planet.getName(today);
        String planetId = planet.getId();
        String systemId = planet.getParentSystem().getId();

        Set<InjuryType> availableCures = getAllSystemSpecificDiseasesWithCures(systemId, today,
              false);

        for (Person person : personnel) {
            if (!person.hasPlanetaryInoculation(planetId)) {
                person.addPlanetaryInoculation(planetId);
                MedicalLogger.inoculation(person, today, planetName);
            }

            for (InjuryType injuryType : availableCures) {
                if (!person.hasCanonDiseaseInoculation(injuryType.getKey())) {
                    person.addCanonDiseaseInoculation(injuryType.getKey());
                    MedicalLogger.specificInoculation(person, today, injuryType.getSimpleName());
                }
            }
        }
    }

    /**
     * Displays an alert dialog indicating that payment for inoculations failed.
     *
     * @param campaign the current campaign
     * @param cost     the formatted cost string that could not be paid
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void transactionFailureAlert(Campaign campaign, String cost) {
        new ImmersiveDialogNotification(campaign,
              getFormattedTextAt(RESOURCE_BUNDLE, "Inoculations.transaction.failed", cost),
              true);
    }

    /**
     * Processes payment for inoculations through the campaign finances.
     *
     * @param finances the campaign finances
     * @param today    the current date
     * @param cost     the cost of the inoculations
     *
     * @return {@code true} if payment was successful, {@code false} otherwise
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static boolean payForInoculations(Finances finances, LocalDate today, Money cost) {
        return finances.debit(TransactionType.MEDICAL_EXPENSES, today, cost,
              getTextAt(RESOURCE_BUNDLE, "Inoculations.transaction"));
    }

    /**
     * Finds the senior doctor from a list of all doctors.
     *
     * <p>Determines seniority based on rank and uses skill as a tiebreaker.</p>
     *
     * @param allDoctors the list of all available doctors
     * @param campaign   the current campaign
     *
     * @return the senior doctor, or {@code null} if no doctors are available
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static @Nullable Person getDoctor(List<Person> allDoctors, Campaign campaign) {
        Person seniorDoctor = null;
        for (Person doctor : allDoctors) {
            if (seniorDoctor == null) {
                seniorDoctor = doctor;
                continue;
            }

            if (doctor.outRanksUsingSkillTiebreaker(campaign, seniorDoctor)) {
                seniorDoctor = doctor;
            }
        }

        return seniorDoctor;
    }

    /**
     * @return where an item is; for the main force, the main force's own location
     */
    private static AbstractLocation findLocationOf(Campaign campaign, ILocation item) {
        if (LocationUtils.isWithMainForce(item, campaign)) {
            return campaign.getPlayerForce().getForceDetachment().getCurrentLocation();
        }
        return LocationUtils.findCurrentLocation(item, campaign);
    }

    /**
     * @return the personnel, not departed or absent, at the same place as {@code place}
     */
    private static List<Person> findPersonnelAt(Campaign campaign, ILocation place) {
        Object placeKey = LocationUtils.findPlaceKey(place, campaign);
        List<Person> personnelAtPlace = new ArrayList<>();
        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnelFilteringOutDepartedAndAbsent()) {
            if (LocationUtils.findPlaceKey(person, campaign) == placeKey) {
                personnelAtPlace.add(person);
            }
        }
        return personnelAtPlace;
    }

    /**
     * Creates the list of button labels for the inoculation dialog.
     *
     * @param militaryCost the formatted cost for military personnel
     * @param civilianCost the formatted cost for civilian personnel
     * @param totalCost    the formatted total cost
     *
     * @return the list of button labels with costs
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static List<String> getButtons(String militaryCost, String civilianCost, String totalCost) {
        String everybodyLabel = getFormattedTextAt(RESOURCE_BUNDLE, "Inoculations.prompt.everybody",
              totalCost);
        String militaryLabel = getFormattedTextAt(RESOURCE_BUNDLE, "Inoculations.prompt.military",
              militaryCost);
        String civilianLabel = getFormattedTextAt(RESOURCE_BUNDLE, "Inoculations.prompt.civilian",
              civilianCost);
        String nobodyLabel = getTextAt(RESOURCE_BUNDLE, "Inoculations.prompt.nobody");

        return List.of(everybodyLabel, militaryLabel, civilianLabel, nobodyLabel);
    }

    /**
     * Performs the disease checks for all campaign personnel, place by place. Diseases spread only among the people
     * at the same place, and each place is exposed to the diseases and bioweapons of its own world.
     *
     * @param campaign the current campaign
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static void performDiseaseChecks(Campaign campaign) {
        List<Person> allPersonnel = campaign.getPlayerForce()
                                          .getHumanResources()
                                          .getPersonnelFilteringOutDepartedAndAbsent();
        for (List<Person> personnelAtPlace : LocationUtils.groupByPlace(allPersonnel, campaign)) {
            performDiseaseChecks(campaign, personnelAtPlace);
        }
    }

    /**
     * Performs the disease checks for the personnel at one place.
     *
     * <p>Identifies active diseases among them, determines disease spread chance, and applies diseases to
     * unvaccinated personnel based on probability rolls. If no diseases are active, a new random disease is
     * introduced.</p>
     *
     * @param campaign     the current campaign
     * @param allPersonnel the personnel at the place, which is where the first of them is
     */
    private static void performDiseaseChecks(Campaign campaign, List<Person> allPersonnel) {
        AbstractLocation location = findLocationOf(campaign, allPersonnel.get(0));
        LocalDate today = campaign.getLocalDate();

        String planetCode = location.isOnPlanet() ? location.getPlanet().getId() : null;
        String systemCode = location.getCurrentSystem().getId();

        // Gather the active diseases in the players' campaign
        DiseaseScanResult diseaseScanResult = getActiveDiseases(allPersonnel);
        Set<InjuryType> activeDiseases = diseaseScanResult.activeDiseases;
        Set<InjuryType> canonDiseases = diseaseScanResult.activeCanonDiseases;

        boolean hasSuperSpreader = diseaseScanResult.hasSuperSpreader;
        int diseaseChance = activeDiseases.isEmpty() ?
                                  MONTHLY_NEW_DISEASE_CHANCE : // Super Spreader doesn't affect new disease chance
                                  hasSuperSpreader ? MONTHLY_DISEASE_SPREAD_CHANCE / 3 : MONTHLY_DISEASE_SPREAD_CHANCE;

        // If there are no active diseases, add one
        if (activeDiseases.isEmpty() && canonDiseases.isEmpty()) {
            if (planetCode != null) {
                // We keep canonical diseases rare for three reasons:
                // 1) to keep them feeling unique.
                // 2) because many of them are deadly (the writers don't write about the 36 flavors of common cold).
                // 3) we don't want them to crowd out the generic diseases as this would make the galaxy feel less
                // dynamic (i.e., we don't want every disease to be the same six canon diseases).
                boolean isCanonicalDisease = randomInt(100) == 0;
                if (isCanonicalDisease) {
                    Set<InjuryType> canonicalDiseasesInLocation = CanonicalDiseaseType.getAllActiveDiseases(systemCode,
                          today, false);
                    canonDiseases.add(ObjectUtility.getRandomItem(canonicalDiseasesInLocation));
                } else {
                    activeDiseases.add(DiseaseService.catchRandomDisease());
                }
            }

            // No new diseases are introduced while in transit
        }

        // Now roll for the spread of disease among unvaccinated characters
        getSpreadingDiseases(campaign, allPersonnel, planetCode, systemCode, activeDiseases, canonDiseases,
              diseaseChance);

        // Now roll for exposure to the system's bioweapons among unvaccinated characters. Exposure requires being
        // on-planet; personnel already carrying a bioweapon continue to spread it via getSpreadingDiseases above.
        if (planetCode != null) {
            Set<InjuryType> activeBioweapons = CanonicalDiseaseType.getAllActiveBioweapons(systemCode, today, false);
            diseaseChance = hasSuperSpreader ? MONTHLY_DISEASE_SPREAD_CHANCE / 3 : MONTHLY_DISEASE_SPREAD_CHANCE;
            getSpreadingBioweapons(campaign, allPersonnel, systemCode, activeBioweapons, diseaseChance);
        }
    }

    /**
     * Determines which diseases are spreading and applies them to unvaccinated personnel.
     *
     * <p>For each person without proper vaccination, rolls for each active disease based on the disease chance.
     * Children are excluded from disease spread. Vaccinations do not protect personnel in transit due to close
     * confines.</p>
     *
     * @param campaign       the current campaign
     * @param allPersonnel   all active personnel
     * @param planetCode     the planet code, or null if in transit
     * @param activeDiseases the set of currently active diseases
     * @param canonDiseases  the set of currently active canonical diseases
     * @param diseaseChance  the chance for disease spread (1 in diseaseChance)
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void getSpreadingDiseases(Campaign campaign, Collection<Person> allPersonnel,
          String planetCode, String systemCode, Set<InjuryType> activeDiseases, Set<InjuryType> canonDiseases,
          int diseaseChance) {
        Map<String, List<Person>> spreadingGenericDiseases = new HashMap<>();
        Map<String, List<Person>> spreadingCanonDiseasesWithCure = new HashMap<>();
        Map<String, List<Person>> spreadingCanonDiseasesNoCure = new HashMap<>();

        LocalDate today = campaign.getLocalDate();
        Set<InjuryType> availableCures = getAllSystemSpecificDiseasesWithCures(systemCode, today, false);

        for (Person person : allPersonnel) {
            Set<InjuryType> activeInjuryTypes = person.getActiveInjuryTypes();

            // Some of these diseases are of a venereal nature, we don't want children getting infected.
            if (person.isChild(today, true)) {
                continue;
            }

            if (person.getOptions().booleanOption(UNOFFICIAL_ADAPTIVE_IMMUNITY)) {
                continue;
            }

            double spreadMultiplier = person.getOptions().booleanOption(FLAW_POOR_IMMUNE_SYSTEM) ? 3.0 : 1.0;
            int personalInfectionChance = (int) round(diseaseChance / spreadMultiplier);

            // If planetCode is null, the campaign is in transit. If they have an active disease while in transit, the
            // close confines remove any benefit from vaccinations
            boolean hasPlanetaryInoculation = planetCode != null && person.hasPlanetaryInoculation(planetCode);
            if (!hasPlanetaryInoculation) {
                for (InjuryType disease : activeDiseases) {
                    // Prevent reinfection of the same disease
                    if (activeInjuryTypes.contains(disease)) {
                        continue;
                    }

                    if (personalInfectionChance == 0 || randomInt(personalInfectionChance) == 0) {
                        if (applyDisease(campaign, person, disease)) {
                            addInfectedPerson(spreadingGenericDiseases, disease, person);
                        }
                    }
                }
            }

            for (InjuryType disease : canonDiseases) {
                // Prevent reinfection of the same disease
                if (activeInjuryTypes.contains(disease)) {
                    continue;
                }

                // Inoculation against canonical diseases is handled on a case-by-case basis, rather than being
                // handled by a single blanket inoculation. As above, inoculations offer no protection while in transit
                boolean isInoculated = planetCode != null && person.hasCanonDiseaseInoculation(disease.getKey());
                if (isInoculated) {
                    continue;
                }

                if (personalInfectionChance == 0 || randomInt(personalInfectionChance) == 0) {
                    if (applyDisease(campaign, person, disease)) {
                        addInfectedPerson(availableCures.contains(disease) ?
                                                spreadingCanonDiseasesWithCure :
                                                spreadingCanonDiseasesNoCure, disease, person);
                    }
                }
            }
        }

        boolean isInTransit = planetCode == null;
        triggerDiseaseSpreadMessages(campaign, isInTransit, spreadingGenericDiseases);
        triggerCanonDiseaseSpreadMessages(campaign, isInTransit, true, spreadingCanonDiseasesWithCure);
        triggerCanonDiseaseSpreadMessages(campaign, isInTransit, false, spreadingCanonDiseasesNoCure);
    }

    private static void getSpreadingBioweapons(Campaign campaign, Collection<Person> allPersonnel,
          String systemCode, Set<InjuryType> activeBioweapons, int diseaseChance) {
        Map<String, List<Person>> spreadingBioweaponsWithCure = new HashMap<>();
        Map<String, List<Person>> spreadingBioweaponsDiseasesNoCure = new HashMap<>();

        LocalDate today = campaign.getLocalDate();
        Set<InjuryType> availableCures = getAllSystemSpecificDiseasesWithCures(systemCode, today, false);

        for (Person person : allPersonnel) {
            Set<InjuryType> activeInjuryTypes = person.getActiveInjuryTypes();

            // Most of these diseases are deadly, we don't want children getting infected.
            if (person.isChild(today, true)) {
                continue;
            }

            // Adaptive immunity won't protect you against bioweapons, so we don't check for that SPA here

            double spreadMultiplier = person.getOptions().booleanOption(FLAW_POOR_IMMUNE_SYSTEM) ? 3.0 : 1.0;
            int personalInfectionChance = (int) round(diseaseChance / spreadMultiplier);

            for (InjuryType disease : activeBioweapons) {
                // Prevent reinfection of the same disease
                if (activeInjuryTypes.contains(disease)) {
                    continue;
                }

                if (person.hasCanonDiseaseInoculation(disease.getKey())) {
                    continue;
                }

                if (personalInfectionChance == 0 || randomInt(personalInfectionChance) == 0) {
                    if (applyDisease(campaign, person, disease)) {
                        addInfectedPerson(availableCures.contains(disease) ?
                                                spreadingBioweaponsWithCure :
                                                spreadingBioweaponsDiseasesNoCure, disease, person);
                    }
                }
            }
        }

        triggerBioweaponSpreadMessages(campaign, false, true, spreadingBioweaponsWithCure);
        triggerBioweaponSpreadMessages(campaign, false, false, spreadingBioweaponsDiseasesNoCure);
    }

    private static void addInfectedPerson(Map<String, List<Person>> spreadingDiseases, InjuryType disease,
          Person person) {
        spreadingDiseases.computeIfAbsent(disease.getSimpleName(), key -> new ArrayList<>()).add(person);
    }

    public record DiseaseScanResult(boolean hasSuperSpreader, Set<InjuryType> activeDiseases,
          Set<InjuryType> activeCanonDiseases) {}

    /**
     * Scans all personnel for transmissible disease-related injuries and the presence of any Super Spreader flaw.
     * Returns the collected sets of active diseases (split by canon vs. generic) and whether at least one Super
     * Spreader is present.
     *
     * <p>Permanent infections are deliberately excluded from both returned sets. The carrier still has the disease
     * on their medical sheet and it still counts as a permanent Hit; it simply does not contribute to the unit-wide
     * contagion pool the spread roll iterates over. Without this exclusion, a permanent canon disease such as
     * Knights-Grasse Syndrome would stay in the active-spread set forever (the carrier never recovers) and cascade
     * through the unit on the next jump, when vaccinations are suppressed for close-confines reasons.</p>
     *
     * @param allPersonnel the collection of personnel to evaluate
     *
     * @return a {@link DiseaseScanResult} containing:
     *       <ul>
     *         <li>{@code hasSuperSpreader} — {@code true} if any person has the Super Spreader flaw</li>
     *         <li>{@code activeDiseases} — non-permanent disease-typed injuries with the {@link InjurySubType#DISEASE_GENERIC}
     *               subtype present across the personnel</li>
     *         <li>{@code activeCanonDiseases} — non-permanent disease-typed injuries with the
     *               {@link InjurySubType#DISEASE_CANON_GENERIC} or {@link InjurySubType#DISEASE_CANON_BIOWEAPON}
     *               subtype present across the personnel</li>
     *       </ul>
     *
     * @author Illiani
     * @since 0.50.10
     */
    static DiseaseScanResult getActiveDiseases(List<Person> allPersonnel) {
        boolean hasSuperSpreader = false;
        Set<InjuryType> activeDiseases = new HashSet<>();
        Set<InjuryType> activeCanonDiseases = new HashSet<>();

        for (Person person : allPersonnel) {
            // Super Spreader is a one-time flag; no stacking
            if (!hasSuperSpreader && person.getOptions().booleanOption(FLAW_SUPER_SPREADER)) {
                hasSuperSpreader = true;
            }

            for (Injury injury : person.getInjuries()) {
                InjurySubType subType = injury.getSubType();
                InjuryType type = injury.getType();

                if (subType.isDisease()) {
                    // Permanent infections do not act as contagion vectors. Without this guard, a permanent
                    // canon disease (e.g. Knights-Grasse Syndrome) keeps its InjuryType in the active-spread
                    // set forever — the carrier never recovers — and on the next jump the disease cascades
                    // through the unit because vaccinations are suppressed in transit.
                    if (injury.isPermanent()) {
                        continue;
                    }
                    if (subType.isCanonDisease()) {
                        activeCanonDiseases.add(type);
                        continue;
                    }
                    activeDiseases.add(type);
                }
            }
        }

        return new DiseaseScanResult(hasSuperSpreader, activeDiseases, activeCanonDiseases);
    }

    /**
     * Applies a disease to a person.
     *
     * <p>Creates a new disease injury with random duration and adds it to the person's injury list. Children are
     * excluded from disease application. The infection is recorded in the person's medical log. If the disease is
     * fatal, changes the person's status to {@link PersonnelStatus#CONTAGIOUS_DISEASE}.</p>
     *
     * @param campaign the current campaign
     * @param person   the person to infect with the disease
     * @param disease  the type of disease to apply
     *
     * @return {@code true} if the person was infected, {@code false} otherwise
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static boolean applyDisease(Campaign campaign, Person person, InjuryType disease) {
        // Some diseases are of a venereal nature, we deliberately exclude children for that reason.
        if (person.isChild(campaign.getLocalDate(), true)) {
            return false;
        }

        Injury newDisease = disease.newInjury(campaign, person, BodyLocation.INTERNAL, 1);
        if (newDisease == null) {
            LOGGER.error("Failed to generate disease of type {} at body location {} with duration multiplier {}",
                  disease, BodyLocation.INTERNAL, 1);
            return false;
        }

        if (newDisease.getOriginalTime() == 0) {
            int duration = DiseaseService.getDiseaseDuration();
            newDisease.setOriginalTime(duration);
            newDisease.setTime(duration);
        }
        person.addInjury(newDisease);
        MedicalLogger.contractedDisease(person, campaign.getLocalDate(), disease.getSimpleName());

        if (disease.impliesDead(BodyLocation.INTERNAL)) {
            person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.CONTAGIOUS_DISEASE);
        }

        return true;
    }

    /**
     * Triggers campaign reports for diseases that have spread.
     *
     * <p>Displays colored alerts for each spreading disease, followed by the personnel who were infected. Alert color
     * is red if in transit (higher danger) or yellow if on a planet.</p>
     *
     * @param campaign          the current campaign
     * @param isInTransit       true if the campaign is in transit between planets
     * @param spreadingDiseases the names of the diseases that have spread, mapped to the personnel they infected
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static void triggerDiseaseSpreadMessages(Campaign campaign, boolean isInTransit,
          Map<String, List<Person>> spreadingDiseases) {
        String alertColor = spanOpeningWithCustomColor(isInTransit ? getNegativeColor() : getWarningColor());
        String reportKey = isInTransit ? "Inoculations.spread.transit" : "Inoculations.spread.normal";
        addSpreadReports(campaign, reportKey, alertColor, spreadingDiseases);
    }

    public static void triggerCanonDiseaseSpreadMessages(Campaign campaign, boolean isInTransit, boolean hasCure,
          Map<String, List<Person>> diseases) {
        String alertColor = isInTransit ? getNegativeColor() : getWarningColor();
        alertColor = spanOpeningWithCustomColor(hasCure ? alertColor : getNegativeColor());

        String reportKey = "Inoculations.spread.normal";
        if (!hasCure) {
            reportKey = "Inoculations.spread.canon.noCure";
        } else if (isInTransit) {
            reportKey = "Inoculations.spread.transit";
        }

        addSpreadReports(campaign, reportKey, alertColor, diseases);
    }

    public static void triggerBioweaponSpreadMessages(Campaign campaign, boolean isInTransit, boolean hasCure,
          Map<String, List<Person>> diseases) {
        String alertColor = isInTransit ? getNegativeColor() : getWarningColor();
        alertColor = spanOpeningWithCustomColor(hasCure ? alertColor : getNegativeColor());

        String reportKey;
        if (!hasCure) {
            reportKey = "Inoculations.spread.bioweapon.noCure";
        } else if (isInTransit) {
            reportKey = "Inoculations.spread.bioweapon.transit";
        } else {
            reportKey = "Inoculations.spread.bioweapon.normal";
        }

        addSpreadReports(campaign, reportKey, alertColor, diseases);
    }

    /**
     * Adds one daily report per spreading disease, each naming the personnel who were infected.
     *
     * @param campaign   the current campaign
     * @param reportKey  the resource key of the alert message
     * @param alertColor the opening span tag used to color the alert
     * @param diseases   the names of the diseases that have spread, mapped to the personnel they infected
     */
    private static void addSpreadReports(Campaign campaign, String reportKey, String alertColor,
          Map<String, List<Person>> diseases) {
        for (Map.Entry<String, List<Person>> spread : diseases.entrySet()) {
            String infectedPersonnel = spread.getValue()
                                             .stream()
                                             .map(Person::getHyperlinkedFullTitle)
                                             .collect(Collectors.joining(", "));

            String report = getFormattedTextAt(RESOURCE_BUNDLE, reportKey, alertColor, CLOSING_SPAN_TAG,
                  spread.getKey());
            if (!infectedPersonnel.isEmpty()) {
                report += getFormattedTextAt(RESOURCE_BUNDLE, "Inoculations.spread.infected", infectedPersonnel);
            }

            campaign.addReport(MEDICAL, report);
        }
    }
}
