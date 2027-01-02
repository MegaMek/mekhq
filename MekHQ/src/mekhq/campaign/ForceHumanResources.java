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
package mekhq.campaign;

import static java.lang.Math.floor;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static megamek.common.compute.Compute.d6;
import static megamek.common.compute.Compute.randomInt;
import static mekhq.campaign.personnel.PersonUtility.setVeterancyAwardEligibility;
import static mekhq.campaign.personnel.PersonnelOptions.UNOFFICIAL_ILL_DO_IT_MYSELF;
import static mekhq.campaign.personnel.education.EducationController.isBeingHomeSchooled;
import static mekhq.campaign.personnel.education.EducationController.setInitialEducationLevel;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.AdvancedMedicalAlternateImplants.giveEIImplant;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.CanonicalDiseaseType.getAllActiveDiseases;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.CanonicalDiseaseType.getAllSystemSpecificDiseasesWithCures;
import static mekhq.campaign.personnel.skills.SkillType.S_ADMIN;
import static mekhq.campaign.personnel.skills.SkillType.S_MEDTECH;
import static mekhq.campaign.personnel.skills.SkillType.S_NEGOTIATION;
import static mekhq.gui.campaignOptions.enums.ProcurementPersonnelPick.isIneligibleToPerformProcurement;

import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.client.generator.RandomNameGenerator;
import megamek.codeUtilities.MathUtility;
import megamek.codeUtilities.ObjectUtility;
import megamek.common.enums.Gender;
import megamek.common.icons.Portrait;
import megamek.common.icons.portrait.BuiltPortraits;
import megamek.common.options.IOption;
import megamek.common.rolls.TargetRoll;
import megamek.common.units.Aero;
import megamek.common.units.ConvFighter;
import megamek.common.units.Infantry;
import megamek.logging.MMLogger;
import mekhq.MHQConstants;
import mekhq.MekHQ;
import mekhq.campaign.campaignOptions.AcquisitionsType;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.enums.DailyReportType;
import mekhq.campaign.enums.DragoonRating;
import mekhq.campaign.events.*;
import mekhq.campaign.events.persons.PersonChangedEvent;
import mekhq.campaign.events.persons.PersonNewEvent;
import mekhq.campaign.events.persons.PersonRemovedEvent;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.force.Formation;
import mekhq.campaign.location.ILocation;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.log.MedicalLogger;
import mekhq.campaign.market.personnelMarket.markets.NewPersonnelMarket;
import mekhq.campaign.personnel.Bloodname;
import mekhq.campaign.personnel.InjuryType;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.RecruitmentCosts;
import mekhq.campaign.personnel.divorce.AbstractDivorce;
import mekhq.campaign.personnel.enums.GeneticLegacyRole;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.enums.Phenotype;
import mekhq.campaign.personnel.generator.AbstractPersonnelGenerator;
import mekhq.campaign.personnel.generator.AbstractSpecialAbilityGenerator;
import mekhq.campaign.personnel.generator.BuiltPortraitGenerator;
import mekhq.campaign.personnel.generator.DefaultPersonnelGenerator;
import mekhq.campaign.personnel.generator.DefaultSpecialAbilityGenerator;
import mekhq.campaign.personnel.generator.RandomPortraitGenerator;
import mekhq.campaign.personnel.marriage.AbstractMarriage;
import mekhq.campaign.personnel.medical.advancedMedical.InjuryTypes;
import mekhq.campaign.personnel.procreation.AbstractProcreation;
import mekhq.campaign.personnel.quartermaster.ArmorKitIssuer;
import mekhq.campaign.personnel.quartermaster.EquipmentKitIssuer;
import mekhq.campaign.personnel.skills.RandomSkillPreferences;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillModifierData;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.turnoverAndRetention.RetirementDefectionTracker;
import mekhq.campaign.randomEvents.prisoners.PrisonerStatus;
import mekhq.campaign.reputation.chaosReputation.ChaosReputation;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.selectors.factionSelectors.AbstractFactionSelector;
import mekhq.campaign.universe.selectors.factionSelectors.DefaultFactionSelector;
import mekhq.campaign.universe.selectors.factionSelectors.RangedFactionSelector;
import mekhq.campaign.universe.selectors.planetSelectors.AbstractPlanetSelector;
import mekhq.campaign.universe.selectors.planetSelectors.DefaultPlanetSelector;
import mekhq.campaign.universe.selectors.planetSelectors.RangedPlanetSelector;
import mekhq.gui.campaignOptions.enums.ProcurementPersonnelPick;
import mekhq.utilities.MHQXMLUtility;
import mekhq.utilities.ReportingUtilities;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Manages all human-resource concerns for a {@link Campaign}: the personnel roster, support pools (AsTech, Medic, temp
 * crew), personnel markets, genealogy modules, and related operations.
 *
 * <p>No back-reference to Campaign is stored; dependencies are injected per call.</p>
 */
public class ForceHumanResources {
    private static final MMLogger LOGGER = MMLogger.create(ForceHumanResources.class);


    private final LocalPersonnel personnel = new LocalPersonnel();

    /**
     * Transient cache of active personnel lists, keyed by filter options string. Can be null; rebuilt lazily.
     */
    private transient Map<String, List<Person>> activePersonnelCache = new HashMap<>();

    private int asTechPool;
    private int medicPool;
    /**
     * AsTech time spent today with the main force. Like every place, only the time spent is kept: what is left is
     * worked out from the AsTechs there now, so hiring, departures, status changes, deployments and arrivals need no
     * bookkeeping of their own.
     */
    private final AsTechTimeSpent mainForceAsTechTime = new AsTechTimeSpent();
    /** AsTech time spent today at each place away from the main force, keyed as {@link #findAsTechTimeSpent} describes. */
    private final Map<Object, AsTechTimeSpent> awayAsTechTime = new IdentityHashMap<>();
    /**
     * The main force's AsTech minutes, and overtime, left as an older save kept them. They are turned into time spent
     * once everyone is loaded; {@code null} once settled.
     */
    private @Nullable Integer savedAsTechPoolMinutes;
    private @Nullable Integer savedAsTechPoolOvertime;

    /**
     * Map of PersonnelRole to temp crew pool size. Tracks TOTAL pool (not available). Use
     * {@link #getAvailableTempCrewPool(Campaign, PersonnelRole)} for available count.
     */
    private Map<PersonnelRole, Integer> tempPersonnelRoleMap = new HashMap<>();

    private List<Person> personnelWhoAdvancedInXP = new ArrayList<>();
    private RetirementDefectionTracker retirementDefectionTracker;

    private NewPersonnelMarket newPersonnelMarket;

    private transient AbstractDivorce divorce;
    private transient AbstractMarriage marriage;
    private transient AbstractProcreation procreation;


    /**
     * Imports a {@link Person} into the campaign.
     *
     * @param person A {@link Person} to import into the campaign.
     */
    public void importPerson(Person person) {
        personnel.put(person.getId(), person);
        MekHQ.triggerEvent(new PersonNewEvent(person));
    }

    public @Nullable Person getPerson(final UUID id) {
        return personnel.get(id);
    }

    public Collection<Person> getPersonnel() {
        return Collections.unmodifiableCollection(personnel.values());
    }

    /**
     * Retrieves a list of personnel, excluding those whose status indicates they have left the unit.
     *
     * @return a {@code List} of {@link Person} objects who have not left the unit
     */
    public List<Person> getPersonnelFilteringOutDeparted() {
        return getPersonnel().stream()
                     .filter(person -> !person.getStatus().isDepartedUnit())
                     .collect(Collectors.toList());
    }

    /**
     * Retrieves a list of personnel, excluding those whose status indicates they have either left the unit, or are
     * presently away.
     *
     * @return a {@code List} of {@link Person} objects who have not left the unit
     */
    public List<Person> getPersonnelFilteringOutDepartedAndAbsent() {
        return getPersonnel().stream()
                     .filter(person -> !person.getStatus().isDepartedUnit())
                     .filter(person -> !person.getStatus().isAbsent())
                     .collect(Collectors.toList());
    }

    /**
     * Returns a list of personnel who are considered "active" according to various status filters.
     *
     * @param includePrisoners     {@code true} to include prisoners
     * @param includeCampFollowers {@code true} to include non-prisoner camp followers
     *
     * @return a {@link List} of {@link Person} objects matching the criteria
     */
    public List<Person> getActivePersonnel(boolean includePrisoners, boolean includeCampFollowers) {
        String cacheKey = "includePrisoners:" + includePrisoners + "_" + "includeCampFollowers:" + includeCampFollowers;

        if (activePersonnelCache != null &&
                  activePersonnelCache.containsKey(cacheKey) &&
                  !activePersonnelCache.get(cacheKey).isEmpty()) {
            return new ArrayList<>(activePersonnelCache.get(cacheKey));
        }

        List<Person> activePersonnel = new ArrayList<>();

        // Snapshot the personnel collection before iterating: the Force Generator's SwingWorker
        // mutates the personnel map (recruitPerson during support-personnel generation) while the EDT
        // calls this method (e.g. through PartsAcquisitionService.generateSummaryCounts ->
        // Campaign.getLogisticsPerson, triggered by Swing Timers in RepairTab.refreshPartsAcquisition).
        // Without the snapshot the EDT trips ConcurrentModificationException on the iterator backing
        // getPersonnel(). Matches the snapshot pattern applied to getServiceableUnits.
        for (Person person : new ArrayList<>(getPersonnel())) {
            PersonnelStatus status = person.getStatus();
            PrisonerStatus prisonerStatus = person.getPrisonerStatus();
            boolean isActive = status.isActiveFlexible();
            boolean isCampFollower = prisonerStatus.isFreeOrBondsman() && status.isCampFollower();
            boolean isActivePrisoner = person.getPrisonerStatus().isCurrentPrisoner() && isActive;

            if (!isActive) {
                continue;
            }

            if (!includeCampFollowers && isCampFollower) {
                continue;
            }

            if (!includePrisoners && isActivePrisoner) {
                continue;
            }

            activePersonnel.add(person);
        }

        if (activePersonnelCache == null) {
            activePersonnelCache = new HashMap<>();
        }
        activePersonnelCache.put(cacheKey, new ArrayList<>(activePersonnel));
        return activePersonnel;
    }

    /**
     * Clears the {@code activePersonnelCache} so it's recalculated next time we getActivePersonnel.
     */
    public void invalidateActivePersonnelCache() {
        activePersonnelCache.clear();
    }

    /**
     * @return a list of people who are currently eligible to receive a salary.
     */
    public static List<Person> getSalaryEligiblePersonnel(Collection<Person> people) {
        return people.stream()
                     .filter(person -> person.getStatus().isSalaryEligible())
                     .collect(Collectors.toList());
    }

    public List<Person> getSalaryEligiblePersonnel() {
        return getSalaryEligiblePersonnel(getActivePersonnel(false, false));
    }

    /**
     * Retrieves a filtered list of personnel who have at least one combat profession.
     *
     * @deprecated
     */
    @Deprecated(since = "0.51.0", forRemoval = true)
    public static List<Person> getActiveCombatPersonnel(Collection<Person> people) {
        return people.stream()
                     .filter(p -> p.getPrimaryRole().isCombat() || p.getSecondaryRole().isCombat())
                     .collect(Collectors.toList());
    }

    /**
     * Provides a filtered list of personnel including only active Dependents (including camp followers).
     *
     * @return a {@link Person} {@code List} containing all active dependents
     */
    public static List<Person> getActiveDependents(Collection<Person> people) {
        return people.stream()
                     .filter(person -> person.getPrimaryRole().isDependent())
                     .filter(person -> person.getStatus().isActiveFlexible())
                     .collect(Collectors.toList());
    }

    public List<Person> getActiveDependents() {
        return getActiveDependents(personnel.values());
    }

    /**
     * Provides a filtered list of personnel including only active prisoners.
     *
     * @return a {@link Person} {@code List} containing all active prisoners
     */
    public static List<Person> getCurrentPrisoners(Collection<Person> people) {
        return people.stream()
                     .filter(person -> person.getPrisonerStatus().isCurrentPrisoner())
                     .collect(Collectors.toList());
    }

    public List<Person> getCurrentPrisoners() {
        return getCurrentPrisoners(getActivePersonnel(true, false));
    }

    /**
     * Provides a filtered list of personnel including only active prisoners who are willing to defect.
     *
     * @return a {@link Person} {@code List} containing prisoner defectors
     */
    public List<Person> getPrisonerDefectors() {
        return getActivePersonnel(true, false).stream()
                     .filter(person -> person.getPrisonerStatus().isPrisonerDefector())
                     .collect(Collectors.toList());
    }

    /**
     * Provides a filtered list of personnel including only friendly PoWs.
     *
     * @return a {@link Person} {@code List} containing friendly prisoners
     */
    public List<Person> getFriendlyPrisoners() {
        return getPersonnel().stream().filter(p -> p.getStatus().isPoW()).collect(Collectors.toList());
    }

    /**
     * Provides a filtered list of personnel including only Persons with the Student status.
     *
     * @return a {@link Person} {@code List} containing students
     */
    public List<Person> getStudents() {
        return getPersonnel().stream().filter(p -> p.getStatus().isStudent()).collect(Collectors.toList());
    }

    public static List<Person> getDoctors(Collection<Person> people) {
        return people.stream().filter(Person::isDoctor).collect(Collectors.toList());
    }

    public List<Person> getDoctors() {
        return getDoctors(getActivePersonnel(false, false));
    }

    public static List<Person> getPatients(Collection<Person> people) {
        return people.stream().filter(Person::needsFixing).collect(Collectors.toList());
    }

    public List<Person> getPatients() {
        return getPatients(getInfirmaryEligiblePersonnel());
    }

    /**
     * Retrieves all personnel who can be treated in the infirmary, as determined by
     * {@link PersonnelStatus#isInfirmaryEligible()}. This includes prisoners and camp followers, as well as students
     * being home-schooled, who remain with the unit.
     *
     * @return a {@link List} of {@link Person} objects who can be treated in the infirmary
     */
    public List<Person> getInfirmaryEligiblePersonnel() {
        return new ArrayList<>(getPersonnel()).stream()
                     .filter(person -> person.getStatus().isInfirmaryEligible() || isBeingHomeSchooled(person))
                     .collect(Collectors.toList());
    }

    public List<Person> getPatientsAssignedToDoctors() {
        return getPatients()
                     .stream()
                     .filter(patient -> patient.getDoctorId() != null)
                     .toList();
    }

    public List<Person> getPatientsWithNonPermanentInjuries() {
        return getPatients()
                     .stream()
                     .filter(patient -> !patient.getNonPermanentInjuries().isEmpty() || patient.getHits() > 0)
                     .toList();
    }

    public int getPatientsFor(Person doctor) {
        int patients = 0;
        UUID doctorId = doctor.getId();
        for (Person person : getInfirmaryEligiblePersonnel()) {
            if ((null != person.getDoctorId()) && person.getDoctorId().equals(doctorId)) {
                patients++;
            }
        }
        return patients;
    }

    public void removeAllPatientsFor(Person doctor, CampaignOptions campaignOptions) {
        for (Person person : getPersonnel()) {
            if (null != person.getDoctorId() && person.getDoctorId().equals(doctor.getId())) {
                person.setDoctorId(null, campaignOptions.get(CampaignOption.NATURAL_HEALING_WAITING_PERIOD));
            }
        }
    }

    public static List<Person> getAdmins(Collection<Person> people) {
        return people.stream().filter(Person::isAdministrator).collect(Collectors.toList());
    }

    public List<Person> getAdmins() {
        return getAdmins(getActivePersonnel(false, false));
    }


    /**
     * Gives the AsTechs a fresh day: no time has been spent yet at any place.
     */
    public void resetAsTechMinutes() {
        mainForceAsTechTime.minutes = 0;
        mainForceAsTechTime.overtime = 0;
        savedAsTechPoolMinutes = null;
        savedAsTechPoolOvertime = null;
        awayAsTechTime.clear();
    }

    /**
     * Charges AsTech time at a work site, taking the normal minutes first and then the overtime. The charge is added to
     * the time spent, never worked back from the time left, so time spent beyond what the AsTechs there now can give,
     * say after some of them deploy, is kept.
     *
     * @param campaign      the campaign, which decides who is with the main force
     * @param workSite      where the work is done, such as the unit being repaired; {@code null} for the main force
     * @param asTechMinutes the AsTech minutes the work took, counting every AsTech who helped
     */
    public void spendAsTechTime(Campaign campaign, @Nullable ILocation workSite, int asTechMinutes) {
        int fromMinutes = min(asTechMinutes, getAsTechPoolMinutes(campaign, workSite));
        AsTechTimeSpent spent = findAsTechTimeSpent(campaign, workSite);
        spent.minutes += fromMinutes;
        spent.overtime += asTechMinutes - fromMinutes;
    }

    /**
     * @param campaign the campaign, which decides who is with the main force
     * @param workSite where the work is done, such as the unit being repaired; {@code null} for the main force
     *
     * @return the AsTech minutes left today at the work site
     */
    public int getAsTechPoolMinutes(Campaign campaign, @Nullable ILocation workSite) {
        return max(0, getPossibleAsTechPoolMinutes(campaign, workSite) - findAsTechTimeSpent(campaign, workSite).minutes);
    }

    /**
     * @param campaign the campaign, which decides who is with the main force
     * @param workSite where the work is done, such as the unit being repaired; {@code null} for the main force
     * @param minutes  the AsTech minutes left today at the work site
     */
    public void setAsTechPoolMinutes(Campaign campaign, @Nullable ILocation workSite, int minutes) {
        findAsTechTimeSpent(campaign, workSite).minutes = getPossibleAsTechPoolMinutes(campaign, workSite) - minutes;
    }

    /**
     * @param campaign the campaign, which decides who is with the main force
     * @param workSite where the work is done, such as the unit being repaired; {@code null} for the main force
     *
     * @return the AsTech overtime minutes left today at the work site
     */
    public int getAsTechPoolOvertime(Campaign campaign, @Nullable ILocation workSite) {
        return max(0, getPossibleAsTechPoolOvertime(campaign, workSite) - findAsTechTimeSpent(campaign, workSite).overtime);
    }

    /**
     * @param campaign the campaign, which decides who is with the main force
     * @param workSite where the work is done, such as the unit being repaired; {@code null} for the main force
     * @param overtime the AsTech overtime minutes left today at the work site
     */
    public void setAsTechPoolOvertime(Campaign campaign, @Nullable ILocation workSite, int overtime) {
        findAsTechTimeSpent(campaign, workSite).overtime = getPossibleAsTechPoolOvertime(campaign, workSite) - overtime;
    }

    /**
     * Finds the AsTech time spent today at a work site's place. What is left is worked out from the full day of the
     * AsTechs there now, the same as the AsTech time warning weighs it, so AsTechs who arrive, join, leave or change
     * status change it straight away without giving back time already spent. Away from the main force, the time is
     * kept by {@link LocationUtils#findPlaceKey}, so on the way somewhere only those travelling together share it.
     *
     * <p>Only the main force's time is saved, so the AsTechs at other places start a loaded campaign afresh.</p>
     */
    private AsTechTimeSpent findAsTechTimeSpent(Campaign campaign, @Nullable ILocation workSite) {
        if (LocationUtils.isWithMainForce(workSite, campaign)) {
            settleSavedAsTechTime(campaign);
            return mainForceAsTechTime;
        }
        return awayAsTechTime.computeIfAbsent(LocationUtils.findPlaceKey(workSite, campaign),
              key -> new AsTechTimeSpent());
    }

    /** The AsTech minutes, and overtime minutes, spent today at one place. */
    private static final class AsTechTimeSpent {
        private int minutes;
        private int overtime;
    }

    /**
     * Records the main force's AsTech minutes left, as read from an older save. They become time spent once everyone
     * is loaded, see {@link #settleSavedAsTechTime}.
     *
     * @param minutes the AsTech minutes left when the campaign was saved
     */
    public void setSavedAsTechPoolMinutes(int minutes) {
        savedAsTechPoolMinutes = minutes;
    }

    /**
     * Records the main force's AsTech overtime left, as read from an older save. It becomes time spent once everyone
     * is loaded, see {@link #settleSavedAsTechTime}.
     *
     * @param overtime the AsTech overtime minutes left when the campaign was saved
     */
    public void setSavedAsTechPoolOvertime(int overtime) {
        savedAsTechPoolOvertime = overtime;
    }

    /**
     * Turns the main force's AsTech time left, as an older save kept it, into time spent, so a loaded campaign has the
     * time left that it was saved with. Call once everyone is loaded and placed; later calls do nothing.
     *
     * @param campaign the campaign, which decides who is with the main force
     */
    public void settleSavedAsTechTime(Campaign campaign) {
        if (savedAsTechPoolMinutes != null) {
            mainForceAsTechTime.minutes = getPossibleAsTechPoolMinutes(campaign, null) - savedAsTechPoolMinutes;
            savedAsTechPoolMinutes = null;
        }
        if (savedAsTechPoolOvertime != null) {
            mainForceAsTechTime.overtime = getPossibleAsTechPoolOvertime(campaign, null) - savedAsTechPoolOvertime;
            savedAsTechPoolOvertime = null;
        }
    }

    /**
     * @param campaign the campaign, which decides who is with the main force
     * @param workSite where the work is done; {@code null} for the main force
     *
     * @return the AsTech minutes a full day gives the AsTechs at the work site
     */
    public int getPossibleAsTechPoolMinutes(Campaign campaign, @Nullable ILocation workSite) {
        return Person.PRIMARY_ROLE_SUPPORT_TIME * countAsTechsAt(campaign, workSite, true)
                     + Person.SECONDARY_ROLE_SUPPORT_TIME * countAsTechsAt(campaign, workSite, false);
    }

    /**
     * @param campaign the campaign, which decides who is with the main force
     * @param workSite where the work is done; {@code null} for the main force
     *
     * @return the AsTech overtime minutes a full day gives the AsTechs at the work site
     */
    public int getPossibleAsTechPoolOvertime(Campaign campaign, @Nullable ILocation workSite) {
        return Person.PRIMARY_ROLE_OVERTIME_SUPPORT_TIME * countAsTechsAt(campaign, workSite, true)
                     + Person.SECONDARY_ROLE_OVERTIME_SUPPORT_TIME * countAsTechsAt(campaign, workSite, false);
    }

    public void setAsTechPool(int size) {
        asTechPool = size;
    }

    public int getTemporaryAsTechPool() {
        return asTechPool;
    }

    public boolean requiresAdditionalAsTechs(CampaignOptions campaignOptions) {
        return getAsTechNeed(campaignOptions) > 0;
    }

    public int getAsTechNeed(CampaignOptions campaignOptions) {
        List<Person> techs = getActivePersonnel(false, false).stream()
                                   .filter(Person::isTech)
                                   .toList();
        int techCount = techs.size();

        for (Person person : techs) {
            if (person.getOptions().booleanOption(UNOFFICIAL_ILL_DO_IT_MYSELF)) {
                techCount--;
            }
        }

        return (techCount * MHQConstants.AS_TECH_TEAM_SIZE) - getNumberAsTechs(campaignOptions);
    }

    public void increaseAsTechPool(Campaign campaign, int i) {
        asTechPool += i;
        MekHQ.triggerEvent(new AsTechPoolChangedEvent(campaign, i));
    }

    public void decreaseAsTechPool(Campaign campaign, int i) {
        asTechPool = max(0, asTechPool - i);
        MekHQ.triggerEvent(new AsTechPoolChangedEvent(campaign, -i));
    }

    public void resetAsTechPool(Campaign campaign) {
        emptyAsTechPool(campaign);
        fillAsTechPool(campaign);
    }

    public void emptyAsTechPool(Campaign campaign) {
        final int currentAsTechs = getTemporaryAsTechPool();
        decreaseAsTechPool(campaign, currentAsTechs);
    }

    public void fillAsTechPool(Campaign campaign) {
        final int need = getAsTechNeed(campaign.getCampaignOptions());
        if (need > 0) {
            increaseAsTechPool(campaign, need);
        }
    }

    /**
     * Calculates the total number of primary AsTechs available in the campaign.
     *
     * @param campaignOptions the campaign options (may be null if not using useful AsTechs)
     *
     * @return the total number of primary AsTechs
     */
    public int getNumberPrimaryAsTechs(CampaignOptions campaignOptions) {
        boolean isUseUsefulAsTechs = campaignOptions != null && campaignOptions.get(CampaignOption.USE_USEFUL_AS_TECHS);

        int asTechs = getTemporaryAsTechPool();

        for (Person person : getActivePersonnel(false, false)) {
            if (person.getPrimaryRole().isAstech() && !person.isDeployed() && person.isEmployed()) {
                asTechs++;
                asTechs += isUseUsefulAsTechs ? person.getAdvancedAsTechContribution() : 0;
            }
        }

        return asTechs;
    }

    /**
     * Calculates the total number of secondary AsTechs available in the campaign.
     *
     * @param campaignOptions the campaign options (may be null if not using useful AsTechs)
     *
     * @return the total number of secondary AsTechs
     */
    public int getNumberSecondaryAsTechs(CampaignOptions campaignOptions) {
        boolean isUseUsefulAsTechs = campaignOptions != null && campaignOptions.get(CampaignOption.USE_USEFUL_AS_TECHS);

        int asTechs = 0;

        for (Person person : getActivePersonnel(false, false)) {
            if (person.getSecondaryRole().isAstech() && !person.isDeployed() && person.isEmployed()) {
                asTechs++;
                asTechs += isUseUsefulAsTechs ? person.getAdvancedAsTechContribution() : 0;
            }
        }

        return asTechs;
    }

    /**
     * Counts the AsTechs at a work site. The temporary AsTechs stay with the main force, so they only help there.
     *
     * @param campaign the campaign, which decides who is with the main force
     * @param workSite where the work is done, such as the unit being repaired; {@code null} for the main force
     *
     * @return how many AsTechs can help at the work site
     */
    public int getNumberAsTechsAt(Campaign campaign, @Nullable ILocation workSite) {
        return countAsTechsAt(campaign, workSite, true) + countAsTechsAt(campaign, workSite, false);
    }

    /** How many AsTechs this person counts as: one, plus their skill bonus when Useful AsTechs is on. */
    private static int getAsTechWeight(Campaign campaign, Person asTech) {
        boolean isUseUsefulAsTechs = campaign.getCampaignOptions().get(CampaignOption.USE_USEFUL_AS_TECHS);
        return 1 + (isUseUsefulAsTechs ? asTech.getAdvancedAsTechContribution() : 0);
    }

    /**
     * Whether the daily pool counts this person's AsTech time: active, employed, not a prisoner and not deployed. Their
     * role and place are checked separately.
     */
    private static boolean isOnAsTechDuty(Person person) {
        return person.getStatus().isActiveFlexible() && person.isEmployed()
                     && !person.getPrisonerStatus().isCurrentPrisoner() && !person.isDeployed();
    }

    private int countAsTechsAt(Campaign campaign, @Nullable ILocation workSite, boolean isPrimary) {
        boolean isAtMainForce = LocationUtils.isWithMainForce(workSite, campaign);

        int asTechs = (isPrimary && isAtMainForce) ? getTemporaryAsTechPool() : 0;
        for (Person person : getActivePersonnel(false, false)) {
            PersonnelRole role = isPrimary ? person.getPrimaryRole() : person.getSecondaryRole();
            if (!role.isAstech() || !isOnAsTechDuty(person)) {
                continue;
            }
            boolean isAtWorkSite = isAtMainForce ?
                                         LocationUtils.isWithMainForce(person, campaign) :
                                         LocationUtils.areSameEffectiveLocation(person, workSite);
            if (isAtWorkSite) {
                asTechs += getAsTechWeight(campaign, person);
            }
        }
        return asTechs;
    }

    /**
     * Works out how many AsTechs at a work site can help with a job, from the time they have left today.
     *
     * @param minutes           the minutes the job takes
     * @param alreadyOvertime   whether the tech is already working overtime on it
     * @param isOvertimeAllowed whether the campaign allows overtime
     * @param campaign          the campaign, which decides who is with the main force
     * @param workSite          where the work is done, such as the unit being repaired; {@code null} for the main
     *                          force
     *
     * @return how many AsTechs help, at most {@link MHQConstants#AS_TECH_TEAM_SIZE}
     */
    public int getAvailableAsTechs(final int minutes, final boolean alreadyOvertime, boolean isOvertimeAllowed,
          Campaign campaign, @Nullable ILocation workSite) {
        if (minutes == 0) {
            return 0;
        }

        final int poolMinutes = getAsTechPoolMinutes(campaign, workSite);
        int availableHelp = (int) floor(((double) poolMinutes) / minutes);
        if (isOvertimeAllowed && (availableHelp < MHQConstants.AS_TECH_TEAM_SIZE)) {
            final int shortMod = getShorthandedMod(availableHelp, false);
            final int remainingMinutes = poolMinutes - availableHelp * minutes;
            final int extraHelp = (remainingMinutes + getAsTechPoolOvertime(campaign, workSite)) / minutes;
            final int helpNeeded = MHQConstants.AS_TECH_TEAM_SIZE - availableHelp;
            if (alreadyOvertime && (shortMod > 0)) {
                availableHelp += extraHelp;
            } else if (shortMod > 3) {
                if (extraHelp >= helpNeeded) {
                    availableHelp = MHQConstants.AS_TECH_TEAM_SIZE;
                }
            }
        }
        return Math.min(Math.min(availableHelp, MHQConstants.AS_TECH_TEAM_SIZE), getNumberAsTechsAt(campaign, workSite));
    }

    public int getShorthandedMod(int availableHelp, boolean medicalStaff) {
        if (medicalStaff) {
            availableHelp += 2;
        }
        int helpMod = 0;
        if (availableHelp == 0) {
            helpMod = 4;
        } else if (availableHelp == 1) {
            helpMod = 3;
        } else if (availableHelp < 4) {
            helpMod = 2;
        } else if (availableHelp < 6) {
            helpMod = 1;
        }
        return helpMod;
    }


    public void setMedicPool(int size) {
        medicPool = size;
    }

    public int getTemporaryMedicPool() {
        return medicPool;
    }

    public boolean requiresAdditionalMedics() {
        return getMedicsNeed() > 0;
    }

    public int getMedicsNeed() {
        List<Person> doctors = getActivePersonnel(false, false).stream()
                                     .filter(Person::isDoctor)
                                     .toList();
        int doctorCount = doctors.size();

        for (Person person : doctors) {
            boolean hasDoItMyself = person.getOptions().booleanOption(UNOFFICIAL_ILL_DO_IT_MYSELF);
            if (hasDoItMyself) {
                doctorCount--;
            }
        }

        return (doctorCount * MHQConstants.MEDIC_TEAM_SIZE) - getNumberMedics();
    }

    public int getNumberMedics() {
        return getTemporaryMedicPool() + getPermanentMedicPool(null);
    }

    /**
     * Calculates the total number of medics available.
     *
     * @param campaignOptions the campaign options (may be null)
     *
     * @return the permanent medic pool count
     */
    public int getPermanentMedicPool(CampaignOptions campaignOptions) {
        final boolean isUseUsefulMedics = campaignOptions != null && campaignOptions.get(CampaignOption.USE_USEFUL_MEDICS);
        int permanentMedicPool = 0;

        for (Person person : getActivePersonnel(false, false)) {
            if (person.getPrimaryRole().isMedic() || person.getSecondaryRole().isMedic()) {
                if (person.isDeployed()) {
                    continue;
                }
                if (!person.isEmployed()) {
                    continue;
                }

                if (!isUseUsefulMedics) {
                    permanentMedicPool++;
                } else {
                    Skill medicSkill = person.getSkill(S_MEDTECH);
                    if (medicSkill != null) {
                        SkillModifierData skillModifierData = person.getSkillModifierData();
                        int skillLevel = medicSkill.getTotalSkillLevel(skillModifierData);

                        permanentMedicPool++;
                        permanentMedicPool += (int) floor(skillLevel / Campaign.ASSISTANT_SKILL_LEVEL_DIVIDER);
                    }
                }
            }
        }

        return permanentMedicPool;
    }

    public void increaseMedicPool(Campaign campaign, int i) {
        medicPool += i;
        MekHQ.triggerEvent(new MedicPoolChangedEvent(campaign, i));
    }

    public void decreaseMedicPool(Campaign campaign, int i) {
        medicPool = max(0, medicPool - i);
        MekHQ.triggerEvent(new MedicPoolChangedEvent(campaign, -i));
    }

    public void resetMedicPool(Campaign campaign) {
        emptyMedicPool(campaign);
        fillMedicPool(campaign);
    }

    public void emptyMedicPool(Campaign campaign) {
        final int currentMedicPool = getTemporaryMedicPool();
        decreaseMedicPool(campaign, currentMedicPool);
    }

    public void fillMedicPool(Campaign campaign) {
        final int need = getMedicsNeed();
        if (need > 0) {
            increaseMedicPool(campaign, need);
        }
    }

    public Map<PersonnelRole, Integer> getTempPersonnelRoleMap() {
        return Map.copyOf(tempPersonnelRoleMap);
    }


    /**
     * Gets the total temp crew pool size for a specific personnel role.
     *
     * @param role the personnel role
     *
     * @return the total number of temp crew in the pool for this role
     */
    public int getTempCrewPool(PersonnelRole role) {
        return tempPersonnelRoleMap.getOrDefault(role, 0);
    }

    public Set<PersonnelRole> getTempCrewRoleKeys() {
        return tempPersonnelRoleMap.keySet();
    }

    /**
     * Sets the total temp crew pool size for a specific personnel role.
     *
     * @param campaign the campaign (for event firing)
     * @param role     the personnel role
     * @param size     the total number of temp crew in the pool
     */
    public void setTempCrewPool(Campaign campaign, PersonnelRole role, int size) {
        int oldSize = tempPersonnelRoleMap.getOrDefault(role, 0);
        if (size <= 0) {
            tempPersonnelRoleMap.remove(role);
        } else {
            tempPersonnelRoleMap.put(role, size);
        }

        if (size != oldSize) {
            fireTempCrewPoolChangedEvent(campaign, role, size - oldSize);
            fireTempCrewPoolChangedEvent(campaign, role, size - oldSize);
        }
    }

    /**
     * Checks if a specific blob crew type is enabled in campaign options.
     *
     * @param role            the personnel role to check
     * @param campaignOptions the campaign options
     *
     * @return true if this blob crew type is enabled
     */
    public boolean isBlobCrewEnabled(PersonnelRole role, CampaignOptions campaignOptions) {
        return switch (role) {
            case SOLDIER -> campaignOptions.get(CampaignOption.USE_BLOB_INFANTRY);
            case BATTLE_ARMOUR -> campaignOptions.get(CampaignOption.USE_BLOB_BATTLE_ARMOR);
            case VEHICLE_CREW_GROUND -> campaignOptions.get(CampaignOption.USE_BLOB_VEHICLE_CREW_GROUND);
            case VEHICLE_CREW_VTOL -> campaignOptions.get(CampaignOption.USE_BLOB_VEHICLE_CREW_VTOL);
            case VEHICLE_CREW_NAVAL -> campaignOptions.get(CampaignOption.USE_BLOB_VEHICLE_CREW_NAVAL);
            case VESSEL_PILOT -> campaignOptions.get(CampaignOption.USE_BLOB_VESSEL_PILOT);
            case VESSEL_GUNNER -> campaignOptions.get(CampaignOption.USE_BLOB_VESSEL_GUNNER);
            case VESSEL_CREW -> campaignOptions.get(CampaignOption.USE_BLOB_VESSEL_CREW);
            default -> false;
        };
    }

    /**
     * Gets the number of temp crew currently in use by units for a specific role.
     *
     * @param campaign the campaign (for unit access)
     * @param role     the personnel role
     *
     * @return the number of temp crew in use
     */
    public int getTempCrewInUse(Campaign campaign, PersonnelRole role) {
        return campaign.getUnits().stream()
                     .mapToInt(unit -> unit.getTempCrewByPersonnelRole(role))
                     .sum();
    }

    /**
     * Gets the number of temp crew available for assignment for a specific role.
     *
     * @param campaign the campaign
     * @param role     the personnel role
     *
     * @return total pool minus crew currently in use
     */
    public int getAvailableTempCrewPool(Campaign campaign, PersonnelRole role) {
        int pool = getTempCrewPool(role);
        int inUse = getTempCrewInUse(campaign, role);
        return Math.max(0, pool - inUse);
    }

    /**
     * Fires the appropriate pool changed event for a specific personnel role.
     *
     * @param campaign the campaign
     * @param role     the personnel role
     * @param change   the change amount (positive for increase, negative for decrease)
     */
    public void fireTempCrewPoolChangedEvent(Campaign campaign, PersonnelRole role, int change) {
        switch (role) {
            case SOLDIER -> MekHQ.triggerEvent(new SoldierPoolChangedEvent(campaign, change));
            case BATTLE_ARMOUR -> MekHQ.triggerEvent(new BattleArmorPoolChangedEvent(campaign, change));
            case VEHICLE_CREW_GROUND -> MekHQ.triggerEvent(new VehicleCrewGroundPoolChangedEvent(campaign, change));
            case VEHICLE_CREW_VTOL -> MekHQ.triggerEvent(new VehicleCrewVTOLPoolChangedEvent(campaign, change));
            case VEHICLE_CREW_NAVAL -> MekHQ.triggerEvent(new VehicleCrewNavalPoolChangedEvent(campaign, change));
            case VESSEL_PILOT -> MekHQ.triggerEvent(new VesselPilotPoolChangedEvent(campaign, change));
            case VESSEL_GUNNER -> MekHQ.triggerEvent(new VesselGunnerPoolChangedEvent(campaign, change));
            case VESSEL_CREW -> MekHQ.triggerEvent(new VesselCrewPoolChangedEvent(campaign, change));
            default -> throw new IllegalStateException("Unexpected value: " + role);
        }
    }

    /**
     * Empties the temp crew pool for a specific role by setting it to the number of active temp crew for that role.
     *
     * @param campaign the campaign
     * @param role     the personnel role to reduce to the minimum
     */
    public void emptyTempCrewPoolForRole(Campaign campaign, PersonnelRole role) {
        setTempCrewPool(campaign, role, getTempCrewInUse(campaign, role));
    }

    /**
     * Fills the temp crew pool for a specific role by calculating crew needs across all units. Only runs if the
     * corresponding blob crew option is enabled.
     *
     * @param campaign        the campaign
     * @param campaignOptions the campaign options
     * @param role            the personnel role to fill
     */
    public void fillTempCrewPoolForRole(Campaign campaign, CampaignOptions campaignOptions, PersonnelRole role) {
        if (!isBlobCrewEnabled(role, campaignOptions)) {
            return;
        }

        int need = 0;
        for (Unit unit : campaign.getUnits()) {
            if (unitCanUseTempCrewRole(unit, role)) {
                int roleSpecificNeed = getRoleSpecificNeeds(unit, role);
                if (roleSpecificNeed > 0) {
                    need += roleSpecificNeed;
                }
            }
        }

        if (need > 0) {
            increaseTempCrewPool(campaign, role, need);
        }
    }

    /**
     * Resets the temp crew pool for a specific role by emptying and then filling it.
     *
     * @param campaign        the campaign
     * @param campaignOptions the campaign options
     * @param role            the personnel role to reset
     */
    public void resetTempCrewPoolForRole(Campaign campaign, CampaignOptions campaignOptions, PersonnelRole role) {
        emptyTempCrewPoolForRole(campaign, role);
        fillTempCrewPoolForRole(campaign, campaignOptions, role);
    }

    /**
     * Increases the temp crew pool for a specific personnel role.
     *
     * @param campaign the campaign
     * @param role     the personnel role
     * @param amount   the amount to increase by
     */
    public void increaseTempCrewPool(Campaign campaign, PersonnelRole role, int amount) {
        setTempCrewPool(campaign, role, getTempCrewPool(role) + amount);
    }

    /**
     * Decreases the temp crew pool for a specific personnel role.
     *
     * @param campaign the campaign
     * @param role     the personnel role
     * @param amount   the amount to decrease by
     */
    public void decreaseTempCrewPool(Campaign campaign, PersonnelRole role, int amount) {
        setTempCrewPool(campaign, role, Math.max(0, getTempCrewPool(role) - amount));
    }

    private boolean unitCanUseTempCrewRole(Unit unit, PersonnelRole role) {
        if (unit.getCommander() == null || unit.getEntity() == null) {
            return false;
        }

        return switch (role) {
            case SOLDIER,
                 BATTLE_ARMOUR,
                 VEHICLE_CREW_GROUND,
                 VEHICLE_CREW_VTOL,
                 VEHICLE_CREW_NAVAL,
                 VESSEL_PILOT -> unit.getDriverRole() == role;
            case VESSEL_GUNNER -> unit.getGunnerRole() == role;
            case VESSEL_CREW -> (unit.getEntity() instanceof Aero aero && !(aero instanceof ConvFighter))
                                      && unit.canTakeMoreVesselCrew();
            default -> false;
        };
    }

    /**
     * Returns the number of temp crew slots still available for the given role on the given unit. A negative value
     * means the role is over-allocated. For vessel roles (pilot, gunner, crew), the calculation uses role-specific slot
     * counts so that each role's budget is tracked independently. For all other roles the unit's total crew size is
     * used (correct for single-role units such as infantry).
     *
     * @param unit the unit
     * @param role the personnel role
     *
     * @return available slots (negative = surplus temp crew)
     */
    private int getRoleSpecificNeeds(Unit unit, PersonnelRole role) {
        // Large vessels require at least one real crew member in a role before temp crew may fill the rest.
        return switch (role) {
            case VESSEL_PILOT -> unit.hasRealCrewInVesselRole(PersonnelRole.VESSEL_PILOT) ?
                                       unit.getTotalDriverNeeds()
                                             - unit.getDrivers().size()
                                             - unit.getTempCrewByPersonnelRole(PersonnelRole.VESSEL_PILOT) :
                                       -unit.getTempCrewByPersonnelRole(PersonnelRole.VESSEL_PILOT);
            case VESSEL_GUNNER -> unit.hasRealCrewInVesselRole(PersonnelRole.VESSEL_GUNNER) ?
                                        unit.getTotalGunnerNeeds()
                                              - unit.getGunners().size()
                                              - unit.getTempCrewByPersonnelRole(PersonnelRole.VESSEL_GUNNER) :
                                        -unit.getTempCrewByPersonnelRole(PersonnelRole.VESSEL_GUNNER);
            case VESSEL_CREW -> unit.hasRealCrewInVesselRole(PersonnelRole.VESSEL_CREW) ?
                                      unit.getTotalCrewNeeds()
                                            - unit.getVesselCrew().size()
                                            - unit.getTempCrewByPersonnelRole(PersonnelRole.VESSEL_CREW) :
                                      -unit.getTempCrewByPersonnelRole(PersonnelRole.VESSEL_CREW);
            default -> unit.getFullCrewSize()
                             - unit.getActiveCrew().size()
                             - unit.getTempCrewByPersonnelRole(role);
        };
    }

    /**
     * Distributes temp crew from the pool to units that need crew for a specific personnel role.
     *
     * @param campaign        the campaign
     * @param campaignOptions the campaign options
     * @param role            the personnel role to distribute
     */
    public void distributeTempCrewPoolToUnits(Campaign campaign, CampaignOptions campaignOptions, PersonnelRole role) {
        if (!isBlobCrewEnabled(role, campaignOptions)) {
            return;
        }

        int availablePool = getAvailableTempCrewPool(campaign, role);
        for (Unit unit : campaign.getUnits()) {
            if (availablePool <= 0) {
                break;
            }

            if (unitCanUseTempCrewRole(unit, role)) {
                int needed = getRoleSpecificNeeds(unit, role);

                if (needed > 0) {
                    int toAssign = Math.min(needed, availablePool);
                    unit.setTempCrew(role, unit.getTempCrewByPersonnelRole(role) + toAssign);
                    availablePool -= toAssign;
                }
            }
        }
    }

    /**
     * Clears blob crew for a specific personnel role from units and empties the campaign pool.
     *
     * @param campaign the campaign
     * @param role     the personnel role to clear
     */
    public void clearBlobCrewForRole(Campaign campaign, PersonnelRole role) {
        for (Unit unit : campaign.getUnits()) {
            if (unit.getTempCrewByPersonnelRole(role) > 0) {
                unit.setTempCrew(role, 0);
            }
        }

        if (getTempCrewPool(role) > 0) {
            setTempCrewPool(campaign, role, 0);
        }
    }

    /**
     * Releases surplus AsTechs from the pool, keeping only what is currently needed. If the pool is at or below the
     * required amount, no change is made.
     *
     * @param campaign the campaign
     */
    public void releaseSurplusAsTechPool(Campaign campaign) {
        int surplus = Math.max(0, -getAsTechNeed(campaign.getCampaignOptions()));
        if (surplus > 0) {
            decreaseAsTechPool(campaign, surplus);
        }
    }

    /**
     * Releases surplus Medics from the pool, keeping only what is currently needed. If the pool is at or below the
     * required amount, no change is made.
     *
     * @param campaign the campaign
     */
    public void releaseSurplusMedicPool(Campaign campaign) {
        int surplus = Math.max(0, -getMedicsNeed());
        if (surplus > 0) {
            decreaseMedicPool(campaign, surplus);
        }
    }

    /**
     * Releases surplus temp crew for a specific blob crew role.
     *
     * <p>For each unit, any assigned temp crew beyond what the unit needs (i.e., where real crew
     * already fills or exceeds {@code fullCrewSize}) is removed. The unassigned pool is then emptied.</p>
     *
     * @param campaign the campaign
     * @param role     the personnel role to trim
     */
    public void releaseSurplusBlobCrewForRole(Campaign campaign, PersonnelRole role) {
        for (Unit unit : campaign.getUnits()) {
            returnSurplusTempCrewToPool(unit, role);
        }
        emptyTempCrewPoolForRole(campaign, role);
    }

    /**
     * Takes surplus temp crew off every unit, in every role, and returns them to the campaign pool.
     *
     * <p>A unit has surplus temp crew when its real crew and temp crew together hold more seats than it has, for
     * example after an injured crew member was covered by a temp and has since recovered. Left alone, the unit stays
     * over-crewed and {@link Unit#isFullyCrewed()} reports it as not fully crewed. The pool itself is unchanged, so
     * the returned temp crew are simply free for other units; whether surplus pool members are released is left to
     * the pool's own fill and release settings.</p>
     *
     * @param campaign the campaign
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void returnSurplusTempCrewToPool(Campaign campaign) {
        for (Unit unit : campaign.getUnits()) {
            for (PersonnelRole role : unit.getTempCrewRoles()) {
                returnSurplusTempCrewToPool(unit, role);
            }
        }
    }

    /**
     * Takes any temp crew of the given role that the unit has no seats for off the unit. The removed temp crew stay in
     * the campaign pool.
     *
     * @param unit the unit
     * @param role the temp crew role
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void returnSurplusTempCrewToPool(Unit unit, PersonnelRole role) {
        int currentTemp = unit.getTempCrewByPersonnelRole(role);
        if (currentTemp <= 0) {
            return;
        }

        // Real crew alone can exceed the seats; never take away more temp crew than the unit has
        int excess = Math.min(currentTemp, max(0, -getRoleSpecificNeeds(unit, role)));
        if (excess > 0) {
            unit.setTempCrew(role, currentTemp - excess);
        }
    }

    public NewPersonnelMarket getNewPersonnelMarket() {
        return newPersonnelMarket;
    }

    public void setNewPersonnelMarket(final NewPersonnelMarket newPersonnelMarket) {
        this.newPersonnelMarket = newPersonnelMarket;
    }

    /**
     * Refreshes the applicants based on the current market style and the current date.
     *
     * @param campaign               the campaign
     * @param bypassDateRestrictions {@code true} if we want the applicants to refresh at an unusual time, such as
     *                               campaign start
     */
    public void refreshApplicants(Campaign campaign, boolean bypassDateRestrictions) {
        LocalDate currentDay = campaign.getLocalDate();

        if (currentDay.getDayOfMonth() == 1 || bypassDateRestrictions) {
                newPersonnelMarket.gatherApplications();
        }
    }


    public AbstractDivorce getDivorce() {
        return divorce;
    }

    public void setDivorce(final AbstractDivorce divorce) {
        this.divorce = divorce;
    }

    public AbstractMarriage getMarriage() {
        return marriage;
    }

    public void setMarriage(final AbstractMarriage marriage) {
        this.marriage = marriage;
    }

    public AbstractProcreation getProcreation() {
        return procreation;
    }

    public void setProcreation(final AbstractProcreation procreation) {
        this.procreation = procreation;
    }


    /**
     * Sets the list of personnel who have advanced in experience points via vocational XP.
     *
     * @param personnelWhoAdvancedInXP a {@link List} of {@link Person} objects
     */
    public void setPersonnelWhoAdvancedInXP(List<Person> personnelWhoAdvancedInXP) {
        this.personnelWhoAdvancedInXP = personnelWhoAdvancedInXP;
    }

    /**
     * Retrieves the list of personnel who have advanced in experience points via vocational XP.
     *
     * @return a {@link List} of {@link Person} objects
     */
    public List<Person> getPersonnelWhoAdvancedInXP() {
        return personnelWhoAdvancedInXP;
    }


    public void setRetirementDefectionTracker(RetirementDefectionTracker rdt) {
        retirementDefectionTracker = rdt;
    }

    public RetirementDefectionTracker getRetirementDefectionTracker() {
        return retirementDefectionTracker;
    }


    /**
     * Gets the {@link AbstractFactionSelector} to use with this campaign.
     *
     * @param campaignOptions the campaign options
     *
     * @return an {@link AbstractFactionSelector}
     */
    public AbstractFactionSelector getFactionSelector(CampaignOptions campaignOptions) {
        return getFactionSelector(campaignOptions.get(CampaignOption.RANDOM_ORIGIN_OPTIONS));
    }

    /**
     * Gets the {@link AbstractFactionSelector} to use.
     *
     * @param options the random origin options to use
     *
     * @return an {@link AbstractFactionSelector}
     */
    public AbstractFactionSelector getFactionSelector(final RandomOriginOptions options) {
        return options.isRandomizeOrigin() ? new RangedFactionSelector(options) : new DefaultFactionSelector(options);
    }

    /**
     * Gets the {@link AbstractPlanetSelector} to use with this campaign.
     *
     * @param campaignOptions the campaign options
     *
     * @return an {@link AbstractPlanetSelector}
     */
    public AbstractPlanetSelector getPlanetSelector(CampaignOptions campaignOptions) {
        return getPlanetSelector(campaignOptions.get(CampaignOption.RANDOM_ORIGIN_OPTIONS));
    }

    /**
     * Gets the {@link AbstractPlanetSelector} to use.
     *
     * @param options the random origin options to use
     *
     * @return an {@link AbstractPlanetSelector}
     */
    public AbstractPlanetSelector getPlanetSelector(final RandomOriginOptions options) {
        return options.isRandomizeOrigin() ? new RangedPlanetSelector(options) : new DefaultPlanetSelector(options);
    }

    /**
     * Gets the {@link AbstractPersonnelGenerator} to use with this campaign.
     *
     * @param factionSelector the faction selector
     * @param planetSelector  the planet selector
     *
     * @return an {@link AbstractPersonnelGenerator}
     */
    public AbstractPersonnelGenerator getPersonnelGenerator(final AbstractFactionSelector factionSelector,
          final AbstractPlanetSelector planetSelector) {
        final DefaultPersonnelGenerator generator = new DefaultPersonnelGenerator(factionSelector, planetSelector);
        generator.setNameGenerator(RandomNameGenerator.getInstance());
        generator.setSkillPreferences(new RandomSkillPreferences());
        return generator;
    }

    /**
     * @deprecated Use {@link #getPersonnelGenerator(AbstractFactionSelector, AbstractPlanetSelector)} instead. The
     *       {@code campaignOptions} parameter was never used.
     */
    @Deprecated(since = "0.50.07")
    public AbstractPersonnelGenerator getPersonnelGenerator(CampaignOptions campaignOptions,
          final AbstractFactionSelector factionSelector,
          final AbstractPlanetSelector planetSelector) {
        return getPersonnelGenerator(factionSelector, planetSelector);
    }

    /**
     * Assigns a random portrait to a {@link Person}, from the source chosen in the campaign options. If no face can be
     * built for them, they get an installed picture instead. If there is none either, they keep the portrait they have.
     *
     * @param campaign the campaign
     * @param person   the person who should receive a randomized portrait
     */
    public void assignRandomPortraitFor(Campaign campaign, final Person person) {
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        if (campaignOptions.get(CampaignOption.RANDOM_PORTRAIT_SOURCE).isBuiltFaces()) {
            final Portrait builtPortrait = BuiltPortraitGenerator.generate(person, campaignOptions, campaign.getLocalDate(),
                  getNameFactionFor(campaignOptions, person));
            if (builtPortrait != null) {
                person.setPortrait(builtPortrait);
                return;
            }
            LOGGER.debug("[PortraitBuilder] {}: no face can be built, looking for an installed picture",
                  person.getFullName());
        }
        assignRandomInstalledPortraitFor(campaignOptions, person);
    }

    /**
     * @param campaignOptions the campaign options
     * @param person          the person
     *
     * @return the code of the faction whose names people like this get
     */
    public static String getNameFactionFor(CampaignOptions campaignOptions, final Person person) {
        return campaignOptions.get(CampaignOption.USE_ORIGIN_FACTION_FOR_NAMES) ?
                     person.getOriginFaction().getShortName() :
                     RandomNameGenerator.getInstance().getChosenFaction();
    }

    /**
     * Rolls a new face for someone whose age or gender was changed after they were created. Portraits that were not
     * built from parts are left alone.
     *
     * @param campaign the campaign
     * @param person   the person who was changed
     */
    public void replaceOutdatedBuiltPortrait(Campaign campaign, final Person person) {
        if (BuiltPortraits.isBuilt(person.getPortrait())) {
            person.setPortrait(new Portrait());
            assignRandomPortraitFor(campaign, person);
        }
    }

    /**
     * Updates the built portrait of someone whose date of birth was edited. They stay the same person at their new
     * age. A child gets another portrait, because there are no children's faces.
     *
     * @param campaign the campaign
     * @param person   the person, with their new date of birth
     */
    public void updatePortraitOnAgeEdit(Campaign campaign, final Person person) {
        if (person.isChild(campaign.getLocalDate())) {
            replaceOutdatedBuiltPortrait(campaign, person);
        } else {
            BuiltPortraitGenerator.changeAgeToMatch(person, campaign.getCampaignOptions(), campaign.getLocalDate());
        }
    }

    /**
     * Updates everyone's built portrait after the campaign may have started or stopped using implants.
     *
     * @param campaign        the campaign, with its new options
     * @param hasUsedImplants {@code true} if it used implants before
     */
    public void updatePortraitsOnImplantOption(Campaign campaign, boolean hasUsedImplants) {
        final boolean usesImplants = campaign.getCampaignOptions().get(CampaignOption.USE_IMPLANTS);
        if (usesImplants == hasUsedImplants) {
            return;
        }
        int changedPortraits = 0;
        for (Person person : getPersonnel()) {
            if (BuiltPortraitGenerator.changeGrantedImplants(person, hasUsedImplants, usesImplants)) {
                personUpdated(campaign, person);
                changedPortraits++;
            }
        }
        LOGGER.info("[PortraitBuilder] Use Implants is now {}: changed {} portraits", usesImplants ? "on" : "off",
              changedPortraits);
    }

    /**
     * Makes everyone's built portrait show their real age after the campaign started to age them. When it stops, they
     * stay as they are.
     *
     * @param campaign         the campaign, with its new options
     * @param hasAgedPortraits {@code true} if portraits aged before
     */
    public void updatePortraitsOnAgeOption(Campaign campaign, boolean hasAgedPortraits) {
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        if (hasAgedPortraits || !campaignOptions.get(CampaignOption.AGE_BUILT_PORTRAITS)) {
            return;
        }
        int changedPortraits = 0;
        for (Person person : getPersonnel()) {
            if (BuiltPortraitGenerator.changeAgeToMatch(person, campaignOptions, campaign.getLocalDate())) {
                personUpdated(campaign, person);
                changedPortraits++;
            }
        }
        LOGGER.info("[PortraitBuilder] Built portraits now age: changed {} portraits", changedPortraits);
    }

    /**
     * Rolls a new face for someone who was just created with a built one, to marry a person. It suits their real age,
     * and nobody in the family they marry into has it.
     *
     * @param campaign the campaign
     * @param spouse   the new spouse, who does not have to be linked to their partner yet
     * @param partner  the person they are about to marry
     */
    public void replaceOutdatedBuiltPortraitOfSpouse(Campaign campaign, final Person spouse, final Person partner) {
        if (!BuiltPortraits.isBuilt(spouse.getPortrait())) {
            return;
        }
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        final Portrait builtPortrait = BuiltPortraitGenerator.generateSpouse(spouse, campaignOptions,
              campaign.getLocalDate(), getNameFactionFor(campaignOptions, spouse), partner);
        if (builtPortrait == null) {
            replaceOutdatedBuiltPortrait(campaign, spouse);
        } else {
            spouse.setPortrait(builtPortrait);
        }
    }

    /**
     * Rolls a new face for a child who was just created with a built one. It suits their real age, and takes after the
     * parents they were born to.
     *
     * @param campaign the campaign
     * @param child    the child, who does not have to be linked to their parents yet
     * @param parents  the parents they were born to, empty for a child who is adopted; unknown ones can be {@code null}
     */
    public void replaceOutdatedBuiltPortrait(Campaign campaign, final Person child, final Collection<Person> parents) {
        if (!BuiltPortraits.isBuilt(child.getPortrait())) {
            return;
        }
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        final Portrait builtPortrait = BuiltPortraitGenerator.generate(child, campaignOptions, campaign.getLocalDate(),
              getNameFactionFor(campaignOptions, child), parents);
        if (builtPortrait == null) {
            replaceOutdatedBuiltPortrait(campaign, child);
        } else {
            child.setPortrait(builtPortrait);
        }
    }

    /**
     * Updates the portrait of a person whose primary role has changed, if the campaign is set to do so. A built
     * portrait keeps its face and changes its uniform. Someone without a portrait gets a random one, if their new role
     * and rank allow it. An installed picture stays as it is.
     *
     * @param campaign the campaign
     * @param person   the person whose primary role has changed
     */
    public void updatePortraitOnRoleChange(Campaign campaign, final Person person) {
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        if (!campaignOptions.get(CampaignOption.ASSIGN_PORTRAIT_ON_ROLE_CHANGE)) {
            return;
        }
        if (BuiltPortraits.isBuilt(person.getPortrait())) {
            BuiltPortraitGenerator.changeUniformToMatchRole(person);
            return;
        }
        if (person.getPortrait().hasDefaultFilename()
                  && campaignOptions.isUsePortraitForRole(person.getPrimaryRole())
                  && isRankEligibleForRandomPortrait(campaignOptions, person)) {
            assignRandomPortraitFor(campaign, person);
        }
    }

    /**
     * @deprecated Use {@link #assignRandomPortraitFor(Campaign, Person)} instead. This version only picks from the
     *       installed pictures.
     */
    @Deprecated(since = "0.51.01", forRemoval = true)
    public void assignRandomPortraitFor(CampaignOptions campaignOptions, final Person person) {
        assignRandomInstalledPortraitFor(campaignOptions, person);
    }

    private void assignRandomInstalledPortraitFor(CampaignOptions campaignOptions, final Person person) {
        final boolean allowDuplicatePortraits = campaignOptions.get(CampaignOption.ALLOW_DUPLICATE_PORTRAITS);
        final boolean genderedPortraitsOnly = campaignOptions.get(CampaignOption.USE_GENDERED_PORTRAITS_ONLY);
        final Portrait portrait = RandomPortraitGenerator.generate(getPersonnel(),
              person,
              allowDuplicatePortraits,
              genderedPortraitsOnly);
        if (!portrait.isDefault()) {
            person.setPortrait(portrait);
        }
    }

    /**
     * Checks whether the campaign's rank restriction on automatic random portraits allows the given person to receive
     * one.
     *
     * <p>When {@link CampaignOption#RANDOM_PORTRAITS_FOR_OFFICERS_ONLY} is disabled, every person passes. When it is
     * enabled, only persons currently holding an officer rank pass. This does not check the per-role portrait
     * settings, and it does not apply to portraits the player assigns manually.</p>
     *
     * @param campaignOptions the campaign options
     * @param person          the person to check
     *
     * @return {@code true} if the person's rank permits an automatically assigned random portrait
     */
    public static boolean isRankEligibleForRandomPortrait(CampaignOptions campaignOptions, final Person person) {
        return !campaignOptions.get(CampaignOption.RANDOM_PORTRAITS_FOR_OFFICERS_ONLY) ||
                     person.getRank().isOfficer();
    }

    /**
     * Assigns a random portrait to a person who has just changed rank, if the campaign is set to give random portraits
     * to officers only.
     *
     * <p>This only has an effect when the officers-only option is enabled, the person now holds an officer rank, their
     * primary role is enabled for random portraits, and they do not already have a portrait.</p>
     *
     * @param campaign the campaign
     * @param person   the person whose rank has changed
     */
    public void assignRandomPortraitOnRankChange(Campaign campaign, final Person person) {
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        if (!campaignOptions.get(CampaignOption.RANDOM_PORTRAITS_FOR_OFFICERS_ONLY) ||
                  !person.getRank().isOfficer() ||
                  !person.getPortrait().hasDefaultFilename() ||
                  !campaignOptions.isUsePortraitForRole(person.getPrimaryRole())) {
            return;
        }

        if (campaignOptions.get(CampaignOption.NO_RANDOM_PORTRAITS_FOR_CHILDREN) &&
                  person.isChild(campaign.getLocalDate(), false)) {
            return;
        }

        assignRandomPortraitFor(campaign, person);
    }

    /**
     * Assigns a random origin to a {@link Person}.
     *
     * @param campaign        the campaign
     * @param campaignOptions the campaign options
     * @param person          the person who should receive a randomized origin
     */
    public void assignRandomOriginFor(Campaign campaign, CampaignOptions campaignOptions, final Person person) {
        final Faction faction = getFactionSelector(campaignOptions).selectFaction(campaign);
        if (faction != null) {
            person.setOriginFaction(faction);
        }

        final Planet planet = getPlanetSelector(campaignOptions).selectPlanet(campaign, faction);
        if (planet != null) {
            person.setOriginPlanet(planet);
        }
    }


    /**
     * Returns the highest-ranking administrator of the given specialization from {@code people}.
     *
     * @param people          the collection of people to search
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return the senior administrator, or {@code null} if none found
     */
    public static @Nullable Person getSeniorAdminPerson(Collection<Person> people, CampaignOptions campaignOptions,
          boolean isClanCampaign, LocalDate today) {
        Person seniorAdmin = null;

        for (Person person : people) {
            boolean isEligible = person.isAdministrator();

            if (isEligible) {
                if (seniorAdmin == null) {
                    seniorAdmin = person;
                    continue;
                }

                if (person.outRanksUsingSkillTiebreaker(campaignOptions, isClanCampaign, today, seniorAdmin)) {
                    seniorAdmin = person;
                }
            }
        }
        return seniorAdmin;
    }

    public @Nullable Person getSeniorAdminPerson(CampaignOptions campaignOptions, boolean isClanCampaign,
          LocalDate today) {
        return getSeniorAdminPerson(getAdmins(), campaignOptions, isClanCampaign, today);
    }

    /**
     * Returns the highest-ranking character from {@code people}.
     *
     * @param people          the collection of people to search
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return the senior person, or {@code null} if none found
     */
    public static @Nullable Person getSeniorPerson(Collection<Person> people,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        Person senior = null;

        for (Person person : people) {
            if (senior == null) {
                senior = person;
                continue;
            }

            if (person.outRanksUsingSkillTiebreaker(campaignOptions, isClanCampaign, today, senior)) {
                senior = person;
            }
        }

        return senior;
    }

    public @Nullable Person getSeniorMedicalPerson(CampaignOptions campaignOptions, boolean isClanCampaign,
          LocalDate today) {
        return getSeniorPerson(getDoctors(), campaignOptions, isClanCampaign, today);
    }

    public @Nullable Person getSeniorTechPerson(CampaignOptions campaignOptions, boolean isClanCampaign,
          LocalDate today) {
        return getSeniorPerson(getTechPersonnel(false), campaignOptions, isClanCampaign, today);
    }


    /**
     * Retrieves the current campaign commander.
     *
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return the {@link Person} who is the commander, or {@code null}
     */
    public @Nullable Person getCommander(CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        return findTopCommanders(campaignOptions, isClanCampaign, today)[0];
    }

    /**
     * Retrieves the second-in-command.
     *
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return the {@link Person} who is second-in-command, or {@code null}
     */
    public @Nullable Person getSecondInCommand(CampaignOptions campaignOptions, boolean isClanCampaign,
          LocalDate today) {
        return findTopCommanders(campaignOptions, isClanCampaign, today)[1];
    }

    /**
     * Finds the current top two candidates for command among active personnel.
     *
     * @param people          the collection of people to search
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return array where index 0 is commander, index 1 is second-in-command
     */
    public static Person[] findTopCommanders(Collection<Person> people,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        Person flaggedCommander = people.stream().filter(Person::isCommander).findFirst().orElse(null);
        Person commander = flaggedCommander;

        Person flaggedSecondInCommand = people.stream().filter(Person::isSecondInCommand).findFirst().orElse(null);
        Person secondInCommand = flaggedSecondInCommand;

        if (flaggedCommander != null && flaggedSecondInCommand != null) {
            return new Person[] { commander, secondInCommand };
        }

        for (Person person : people) {
            if (person == null) {
                continue;
            }

            if (person.equals(flaggedCommander) || person.equals(flaggedSecondInCommand)) {
                continue;
            }

            if (flaggedCommander == null) {
                if (commander == null) {
                    commander = person;
                    continue;
                }

                if (!person.equals(commander) &&
                          person.outRanksUsingSkillTiebreaker(campaignOptions, isClanCampaign, today, commander)) {
                    Person previousCommander = commander;
                    commander = person;

                    if (flaggedSecondInCommand == null && !previousCommander.equals(commander)) {
                        if (secondInCommand == null) {
                            secondInCommand = previousCommander;
                        } else if (!previousCommander.equals(secondInCommand)
                                         &&
                                         previousCommander.outRanksUsingSkillTiebreaker(campaignOptions,
                                               isClanCampaign,
                                               today,
                                               secondInCommand)) {
                            secondInCommand = previousCommander;
                        }
                    }
                    continue;
                }
            }

            if (flaggedSecondInCommand == null) {
                if (person.equals(commander)) {
                    continue;
                }

                if (secondInCommand == null) {
                    secondInCommand = person;
                    continue;
                }

                if (!person.equals(secondInCommand) &&
                          person.outRanksUsingSkillTiebreaker(campaignOptions,
                                isClanCampaign,
                                today,
                                secondInCommand)) {
                    secondInCommand = person;
                }
            }
        }

        if (commander != null && commander.equals(secondInCommand)) {
            secondInCommand = null;
        }

        return new Person[] { commander, secondInCommand };
    }

    public Person[] findTopCommanders(CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        return findTopCommanders(getActivePersonnel(false, false), campaignOptions, isClanCampaign, today);
    }


    public List<Person> getTechs(Collection<Unit> units, CampaignOptions campaignOptions,
          boolean isClanCampaign, LocalDate today) {
        return getTechs(units, campaignOptions, isClanCampaign, today, false);
    }

    public List<Person> getTechs(Collection<Unit> units, CampaignOptions campaignOptions,
          boolean isClanCampaign, LocalDate today, boolean noZeroMinute) {
        return getTechs(units, campaignOptions, isClanCampaign, today, noZeroMinute, false);
    }

    public List<Person> getTechsExpanded(Collection<Unit> units, CampaignOptions campaignOptions,
          boolean isClanCampaign, LocalDate today) {
        return getTechsExpanded(units, campaignOptions, isClanCampaign, today, false, false, true);
    }

    public List<Person> getTechs(Collection<Unit> units, CampaignOptions campaignOptions,
          boolean isClanCampaign, LocalDate today, boolean noZeroMinute, boolean eliteFirst) {
        return getTechsExpanded(units, campaignOptions, isClanCampaign, today, noZeroMinute, eliteFirst, false);
    }

    public List<Person> getTechPersonnel(boolean expanded) {
        return getActivePersonnel(false, false).stream()
                     .filter(person -> (expanded ? person.isTechExpanded() : person.isTech()))
                     .toList();
    }

    /**
     * Retrieves a list of active technicians.
     *
     * @param people          the collection of people to search
     * @param units           the collection of units (for self-crewed engineers)
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     * @param noZeroMinute    if {@code true}, excludes technicians with no remaining available minutes
     * @param eliteFirst      if {@code true}, sorts the list to place the most skilled technicians at the top
     * @param expanded        if {@code true}, includes technicians with expanded roles
     *
     * @return a list of active technicians sorted appropriately
     */
    public static List<Person> getTechsExpanded(Collection<Person> people, Collection<Unit> units,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today,
          boolean noZeroMinute, boolean eliteFirst, boolean expanded) {
        return getTechs(people, units, campaignOptions, isClanCampaign, today, noZeroMinute, eliteFirst,
              expanded ? Person::isTechExpanded : Person::isTech);
    }

    /**
     * Retrieves a list of active technicians eligible under a supplied eligibility predicate, applying the same minute
     * filtering, self-crewed engineer inclusion, and sorting as the role-based variants.
     *
     * <p>This lets callers decide eligibility by whatever rule fits their context - for example a role-based test
     * ({@link Person#isTech()}) for maintenance capacity, or a purely skill-based test ({@link Person#hasTechSkill()})
     * for the repair tab, where any person who has the right skill should be offered regardless of their
     * profession.</p>
     *
     * @param people          the collection of people to search
     * @param units           the collection of units (for self-crewed engineers)
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     * @param noZeroMinute    if {@code true}, excludes technicians with no remaining available minutes
     * @param eliteFirst      if {@code true}, sorts the list to place the most skilled technicians at the top
     * @param isEligibleTech  the predicate deciding whether a person qualifies as a technician
     *
     * @return a list of active technicians sorted appropriately
     */
    public static List<Person> getTechs(Collection<Person> people, Collection<Unit> units,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today,
          boolean noZeroMinute, boolean eliteFirst, Predicate<Person> isEligibleTech) {
        final List<Person> techs = people.stream()
                                         .filter(person -> isEligibleTech.test(person) &&
                                                                 (!noZeroMinute || (person.getMinutesLeft() > 0)))
                                         .collect(Collectors.toList());

        for (final Unit unit : units) {
            if (unit.isSelfCrewed() && !(unit.getEntity() instanceof Infantry) &&
                      (unit.getEngineer() != null)) {
                // As we're directly fetching the engineer, we need to make sure that we're not fetching twice;
                // otherwise the engineer may appear multiple times in the array
                if (!techs.contains(unit.getEngineer())) {
                    techs.add(unit.getEngineer());
                }
            }
        }

        techs.sort(Comparator.comparingInt(person -> person.getSkillLevel(campaignOptions, isClanCampaign, today,
              !person.getPrimaryRole().isTech() && person.getSecondaryRole().isTechSecondary(), true).ordinal()));

        if (eliteFirst) {
            Collections.reverse(techs);
        }

        techs.sort(Comparator.comparingInt(person -> -person.getDailyAvailableTechTime(
              campaignOptions.get(CampaignOption.TECHS_USE_ADMINISTRATION))));

        techs.sort((person1, person2) -> {
            if (person1.outRanks(person2)) {
                return 1;
            } else if (person2.outRanks(person1)) {
                return -1;
            } else {
                return 0;
            }
        });

        return techs;
    }

    public List<Person> getTechsExpanded(Collection<Unit> units, CampaignOptions campaignOptions,
          boolean isClanCampaign, LocalDate today, boolean noZeroMinute, boolean eliteFirst, boolean expanded) {
        return getTechsExpanded(getActivePersonnel(false, false), units, campaignOptions, isClanCampaign, today,
              noZeroMinute, eliteFirst, expanded);
    }

    /**
     * Retrieves active personnel eligible to work on a part by <em>skill</em> rather than profession: anyone who has a
     * technician repair skill ({@link Person#hasTechSkill()}) is included, regardless of their assigned role. Self-
     * crewed unit engineers are added and the list is sorted as with the role-based variants.
     *
     * <p>Used by the repair tab so a specialist (e.g. a pilot who happens to have Technician/Weapons) can be offered
     * for a job even though they hold no tech profession.</p>
     *
     * @param units           the collection of units (for self-crewed engineers)
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     * @param noZeroMinute    if {@code true}, excludes technicians with no remaining available minutes
     *
     * @return a list of skill-eligible technicians sorted appropriately
     */
    public List<Person> getSkilledTechs(Collection<Unit> units, CampaignOptions campaignOptions,
          boolean isClanCampaign, LocalDate today, boolean noZeroMinute) {
        List<Person> techs = getTechs(getActivePersonnel(false, false), units, campaignOptions, isClanCampaign,
              today, noZeroMinute, false, Person::hasTechSkill);
        addSelfMaintainedInfantryEngineers(techs, units, noZeroMinute);
        return techs;
    }

    /**
     * Adds the engineer (ranking soldier) of each self-maintaining conventional infantry unit to the given list, so
     * the Repair tab can offer them for work on their own unit. They are deliberately left out of
     * {@link #getTechs(Collection, Collection, CampaignOptions, boolean, LocalDate, boolean, boolean, Predicate)} so
     * they never count towards tech or maintenance capacity.
     *
     * @param techs        the list to add the engineers to
     * @param units        the units to check
     * @param noZeroMinute if {@code true}, engineers with no remaining available minutes are skipped
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void addSelfMaintainedInfantryEngineers(List<Person> techs, Collection<Unit> units,
          boolean noZeroMinute) {
        for (Unit unit : units) {
            if (!unit.isSelfMaintainedInfantry()) {
                continue;
            }

            Person engineer = unit.getEngineer();
            if ((engineer == null) || techs.contains(engineer)) {
                continue;
            }

            if (noZeroMinute && (engineer.getMinutesLeft() <= 0)) {
                continue;
            }

            techs.add(engineer);
        }
    }

    /**
     * Parses a {@code <humanResources>} node and returns a populated {@link ForceHumanResources} instance.
     *
     * @param wn       the {@code <humanResources>} node
     * @param campaign the campaign (for context during personnel parsing)
     * @param version  the save file version
     *
     * @return a populated {@link ForceHumanResources} instance
     */
    public static ForceHumanResources loadFromXML(Node wn, Campaign campaign, Version version) {
        LOGGER.info("Loading HumanResources from XML...");
        ForceHumanResources hr = campaign.getPlayerForce().getHumanResources();

        NodeList wList = wn.getChildNodes();
        for (int x = 0; x < wList.getLength(); x++) {
            Node childNode = wList.item(x);
            if (childNode.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            String nodeName = childNode.getNodeName();
            try {
                if (nodeName.equalsIgnoreCase("asTechPool") || nodeName.equalsIgnoreCase("astechPool")) {
                    hr.asTechPool = MathUtility.parseInt(childNode.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("asTechPoolMinutes") ||
                                 nodeName.equalsIgnoreCase("astechPoolMinutes")) {
                    hr.setSavedAsTechPoolMinutes(MathUtility.parseInt(childNode.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("asTechPoolOvertime") ||
                                 nodeName.equalsIgnoreCase("astechPoolOvertime")) {
                    hr.setSavedAsTechPoolOvertime(MathUtility.parseInt(childNode.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("asTechMinutesSpent")) {
                    hr.mainForceAsTechTime.minutes = MathUtility.parseInt(childNode.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("asTechOvertimeSpent")) {
                    hr.mainForceAsTechTime.overtime = MathUtility.parseInt(childNode.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("medicPool")) {
                    hr.medicPool = MathUtility.parseInt(childNode.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("tempCrewPools")) {
                    parseTempCrewPools(hr, childNode);
                } else if (nodeName.equalsIgnoreCase("personnelWhoAdvancedInXP")) {
                    hr.personnelWhoAdvancedInXP = parsePersonnelWhoAdvancedInXP(childNode, campaign);
                } else if (nodeName.equalsIgnoreCase("personnel")) {
                    InjuryTypes.registerAll();
                    LocalPersonnel.loadFromXML(childNode, campaign, version);
                } else if (nodeName.equalsIgnoreCase("retirementDefectionTracker")) {
                    hr.retirementDefectionTracker = RetirementDefectionTracker.generateInstanceFromXML(childNode,
                          campaign);
                }
            } catch (Exception e) {
                LOGGER.error("Error loading humanResources child node '{}'", nodeName, e);
            }
        }

        LOGGER.info("Load HumanResources from XML complete.");
        return hr;
    }


    /**
     * Returns the best procurement character from {@code people} given the campaign's acquisition settings.
     *
     * @param people          the collection of people to search
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return the best logistics person, or {@code null} if none found or acquisition is automatic
     */
    public static @Nullable Person getLogisticsPerson(Collection<Person> people,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        final AcquisitionsType acquisitionsType = campaignOptions.get(CampaignOption.ACQUISITIONS_TYPE);
        String fixedSkillName = "";
        boolean isAnyTech = false;

        switch (acquisitionsType) {
            case ADMINISTRATION -> fixedSkillName = S_ADMIN;
            case ANY_TECH -> isAnyTech = true;
            case AUTOMATIC -> {
                return null;
            }
            case NEGOTIATION -> fixedSkillName = S_NEGOTIATION;
        }

        final ProcurementPersonnelPick acquisitionCategory = campaignOptions.get(CampaignOption.ACQUISITION_PERSONNEL_CATEGORY);
        final int defaultMaxAcquisitions = campaignOptions.get(CampaignOption.MAX_ACQUISITIONS);

        boolean isUseAgingEffects = campaignOptions.get(CampaignOption.USE_AGE_EFFECTS);

        int bestSkill = Integer.MIN_VALUE;
        Person procurementCharacter = null;
        for (Person person : people) {
            if (isIneligibleToPerformProcurement(person, acquisitionCategory)) {
                continue;
            }

            if (defaultMaxAcquisitions > 0 &&
                      (person.getAcquisitions() >= maxAcquisitionsFor(person, defaultMaxAcquisitions))) {
                continue;
            }

            int totalSkillLevel = logisticsSkillLevel(person, isAnyTech, fixedSkillName, isUseAgingEffects,
                  isClanCampaign, today);

            if (totalSkillLevel > bestSkill) {
                procurementCharacter = person;
                bestSkill = totalSkillLevel;
            }
        }

        return procurementCharacter;
    }

    public @Nullable Person getLogisticsPerson(CampaignOptions campaignOptions, boolean isClanCampaign,
          LocalDate today) {
        return getLogisticsPerson(getActivePersonnel(false, false), campaignOptions, isClanCampaign, today);
    }

    private static @Nullable Skill pickLogisticsSkill(Person person, boolean isAnyTech, String fixedSkillName) {
        return isAnyTech ? person.getBestTechSkill() : person.getSkill(fixedSkillName);
    }

    private static int logisticsSkillLevel(Person person, boolean isAnyTech, String fixedSkillName,
          boolean isUseAgingEffects, boolean isClanCampaign, LocalDate today) {
        Skill skill = pickLogisticsSkill(person, isAnyTech, fixedSkillName);
        if (skill == null) {
            return Integer.MIN_VALUE;
        }
        return skill.getTotalSkillLevel(person.getSkillModifierData(isUseAgingEffects, isClanCampaign, today));
    }

    /**
     * Returns the maximum number of acquisition attempts {@code person} is allowed in a period.
     *
     * <p>This is the campaign's base {@link CampaignOption#MAX_ACQUISITIONS} limit, plus one for personnel with the
     * {@link PersonnelOptions#ADMIN_SCROUNGE} special ability. A {@code baseMaxAcquisitions} of zero or less means the
     * limit is disabled (unlimited attempts) and is returned unchanged so callers can keep their existing "no limit"
     * checks.</p>
     *
     * <p>This must be the single source of truth for the per-person cap: both the procurement personnel filters
     * ({@link #getLogisticsPerson} and {@link #getLogisticsPersonnel}) and {@code Campaign.canAcquireParts} rely on it
     * agreeing, otherwise a Scrounge admin at the base cap can be filtered out before their bonus attempt is ever
     * considered.</p>
     *
     * @param person              the person whose cap is being computed
     * @param baseMaxAcquisitions the campaign's base acquisition limit
     *
     * @return the effective maximum acquisition attempts for {@code person}
     */
    public static int maxAcquisitionsFor(Person person, int baseMaxAcquisitions) {
        if (baseMaxAcquisitions <= 0) {
            return baseMaxAcquisitions;
        }
        if (person.getOptions().booleanOption(PersonnelOptions.ADMIN_SCROUNGE)) {
            return baseMaxAcquisitions + 1;
        }
        return baseMaxAcquisitions;
    }

    /**
     * Returns all eligible procurement characters from {@code people} sorted by skill, best last.
     *
     * @param people          the collection of people to search
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return list of eligible logistics personnel, sorted ascending by skill level
     */
    public static List<Person> getLogisticsPersonnel(Collection<Person> people,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        final AcquisitionsType acquisitionsType = campaignOptions.get(CampaignOption.ACQUISITIONS_TYPE);

        String fixedSkillName = "";
        boolean isAnyTech = false;

        switch (acquisitionsType) {
            case ADMINISTRATION -> fixedSkillName = S_ADMIN;
            case ANY_TECH -> isAnyTech = true;
            case AUTOMATIC -> {
                return Collections.emptyList();
            }
            case NEGOTIATION -> fixedSkillName = S_NEGOTIATION;
        }

        final int maxAcquisitions = campaignOptions.get(CampaignOption.MAX_ACQUISITIONS);
        final ProcurementPersonnelPick acquisitionCategory = campaignOptions.get(CampaignOption.ACQUISITION_PERSONNEL_CATEGORY);
        List<Person> logisticsPersonnel = new ArrayList<>();

        for (Person person : people) {
            if (isIneligibleToPerformProcurement(person, acquisitionCategory)) {
                continue;
            }

            if ((maxAcquisitions > 0) &&
                      (person.getAcquisitions() >= maxAcquisitionsFor(person, maxAcquisitions))) {
                continue;
            }
            if (isAnyTech) {
                if (null != person.getBestTechSkill()) {
                    logisticsPersonnel.add(person);
                }
            } else if (person.hasSkill(fixedSkillName)) {
                logisticsPersonnel.add(person);
            }
        }

        boolean isUseAgingEffects = campaignOptions.get(CampaignOption.USE_AGE_EFFECTS);
        final boolean sortByAnyTech = isAnyTech;
        final String sortBySkillName = fixedSkillName;
        logisticsPersonnel.sort((person1, person2) -> {
            int level1 = logisticsSkillLevel(person1, sortByAnyTech, sortBySkillName, isUseAgingEffects,
                  isClanCampaign, today);
            int level2 = logisticsSkillLevel(person2, sortByAnyTech, sortBySkillName, isUseAgingEffects,
                  isClanCampaign, today);
            return Integer.compare(level1, level2);
        });

        return logisticsPersonnel;
    }

    public List<Person> getLogisticsPersonnel(CampaignOptions campaignOptions, boolean isClanCampaign,
          LocalDate today) {
        return getLogisticsPersonnel(getActivePersonnel(false, false), campaignOptions, isClanCampaign, today);
    }

    public int getNumberAsTechs(CampaignOptions campaignOptions) {
        return getNumberPrimaryAsTechs(campaignOptions) + getNumberSecondaryAsTechs(campaignOptions);
    }


    public Person newDependent(Campaign campaign, Gender gender) {
        return newDependent(campaign, gender, null, null);
    }

    /**
     * Creates a new dependent with the given gender, origin faction, and origin planet.
     *
     * @param campaign      the campaign
     * @param gender        the {@link Gender} of the new dependent
     * @param originFaction the {@link Faction} that represents the origin faction, or null
     * @param originPlanet  the {@link Planet} that represents the origin planet, or null
     *
     * @return a new {@link Person} representing the dependent
     */
    public Person newDependent(Campaign campaign, Gender gender, @Nullable Faction originFaction,
          @Nullable Planet originPlanet) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        PersonnelRole civilianProfession = PersonnelRole.MISCELLANEOUS_JOB;

        int dependentProfessionDieSize = campaignOptions.get(CampaignOption.DEPENDENT_PROFESSION_DIE_SIZE);
        if (dependentProfessionDieSize == 0 || randomInt(dependentProfessionDieSize) == 0) {
            civilianProfession = PersonnelRole.DEPENDENT;
        }

        int civilianProfessionDieSize = campaignOptions.get(CampaignOption.CIVILIAN_PROFESSION_DIE_SIZE);
        if (civilianProfessionDieSize > 0) {
            if (randomInt(civilianProfessionDieSize) == 0) {
                List<PersonnelRole> civilianRoles = PersonnelRole.getCivilianRolesExceptNone();
                civilianProfession = ObjectUtility.getRandomItem(civilianRoles);
            }
        }

        return newPerson(campaign,
              civilianProfession,
              PersonnelRole.NONE,
              new DefaultFactionSelector(campaignOptions.get(CampaignOption.RANDOM_ORIGIN_OPTIONS), originFaction),
              new DefaultPlanetSelector(campaignOptions.get(CampaignOption.RANDOM_ORIGIN_OPTIONS), originPlanet),
              gender);
    }

    public Person newPerson(Campaign campaign, final PersonnelRole role) {
        return newPerson(campaign, role, PersonnelRole.NONE);
    }

    public Person newPerson(Campaign campaign, final PersonnelRole primaryRole, final PersonnelRole secondaryRole) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        return newPerson(campaign,
              primaryRole,
              secondaryRole,
              getFactionSelector(campaignOptions),
              getPlanetSelector(campaignOptions),
              Gender.RANDOMIZE);
    }

    public Person newPerson(Campaign campaign, final PersonnelRole primaryRole, final String factionCode,
          final Gender gender) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        return newPerson(campaign,
              primaryRole,
              PersonnelRole.NONE,
              new DefaultFactionSelector(campaignOptions.get(CampaignOption.RANDOM_ORIGIN_OPTIONS),
                    (factionCode == null) ? null : Factions.getInstance().getFaction(factionCode)),
              getPlanetSelector(campaignOptions),
              gender);
    }

    public Person newPerson(Campaign campaign, final PersonnelRole primaryRole, final PersonnelRole secondaryRole,
          final AbstractFactionSelector factionSelector, final AbstractPlanetSelector planetSelector,
          final Gender gender) {
        return newPerson(campaign,
              primaryRole,
              secondaryRole,
              getPersonnelGenerator(factionSelector, planetSelector),
              gender);
    }

    public Person newPerson(Campaign campaign, final PersonnelRole primaryRole,
          final AbstractPersonnelGenerator personnelGenerator) {
        return newPerson(campaign, primaryRole, PersonnelRole.NONE, personnelGenerator, Gender.RANDOMIZE);
    }

    /**
     * Generate a new {@link Person} of the given role, using the supplied {@link AbstractPersonnelGenerator}.
     *
     * @param campaign           the campaign
     * @param primaryRole        the primary role
     * @param secondaryRole      the secondary role
     * @param personnelGenerator the generator to use
     * @param gender             the gender of the person to generate, or a randomize value
     *
     * @return a new {@link Person}
     */
    public Person newPerson(Campaign campaign, final PersonnelRole primaryRole, final PersonnelRole secondaryRole,
          final AbstractPersonnelGenerator personnelGenerator, final Gender gender) {
        final Person person = personnelGenerator.generate(campaign, primaryRole, secondaryRole, gender);

        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        LocalDate currentDay = campaign.getLocalDate();

        // Assign a random portrait after we generate a new person
        if (campaignOptions.isUsePortraitForRole(primaryRole) && isRankEligibleForRandomPortrait(campaignOptions, person)) {
            if (!campaignOptions.get(CampaignOption.NO_RANDOM_PORTRAITS_FOR_CHILDREN) || !person.isChild(currentDay, false)) {
                assignRandomPortraitFor(campaign, person);
            }
        }

        if (campaignOptions.get(CampaignOption.USE_IMPLANTS) && campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)) {
            if (primaryRole.isProtoMekPilot() || secondaryRole.isProtoMekPilot()) {
                giveEIImplant(campaign, person);
            } else if (primaryRole.isMekWarrior() && person.isClanPersonnel()) {
                boolean isOver40 = person.getAge(currentDay) >= 40;
                boolean isOver30 = person.getAge(currentDay) >= 30;

                int implantChance = 100;
                if (isOver40) {
                    implantChance = 50;
                } else if (isOver30) {
                    implantChance = 75;
                }

                if (randomInt(implantChance) == 0) {
                    giveEIImplant(campaign, person);
                }
            }
        }

        setVeterancyAwardEligibility(campaign, person);

        // Per-character starting reputation only matters under personnel tracking; campaign-level tracking uses a
        // single stored value, so there is nothing to seed per character.
        boolean applyStartingReputation = campaignOptions.get(CampaignOption.USE_CHAOS_REPUTATION) &&
                                                !campaignOptions.get(CampaignOption.CAMPAIGN_LEVEL_CHAOS_REPUTATION) &&
                                                campaignOptions.get(CampaignOption.CHAOS_NEW_RECRUITS_HAVE_REPUTATION);
        if (applyStartingReputation) {
            ChaosReputation.applyStartingReputation(campaignOptions,
                  campaign.getPlayerForce().isClanForce(),
                  currentDay,
                  person);
            ChaosReputation.applyStartingCriminalRecord(currentDay, person);
        }

        return person;
    }

    private static List<Person> parsePersonnelWhoAdvancedInXP(Node workingNode, Campaign campaign) {
        LOGGER.info("Loading personnelWhoAdvancedInXP Nodes from XML...");
        List<Person> result = new ArrayList<>();

        NodeList wList = workingNode.getChildNodes();
        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("personWhoAdvancedInXP")) {
                LOGGER.warn("Unknown node type not loaded in personnelWhoAdvancedInXP nodes: {}",
                      wn2.getNodeName());
                continue;
            }

            try {
                UUID id = UUID.fromString(wn2.getTextContent().trim());
                Person person = campaign.getPlayerForce().getHumanResources().getPerson(id);
                if (person != null) {
                    result.add(person);
                }
            } catch (Exception e) {
                LOGGER.error("Failed to parse personWhoAdvancedInXP UUID", e);
            }
        }

        return result;
    }


    public boolean recruitPerson(Campaign campaign, Person person) {
        return recruitPerson(campaign, person, person.getPrisonerStatus(), false, true, true, false);
    }

    public boolean recruitPerson(Campaign campaign, Person person, boolean gmAdd, boolean employ) {
        return recruitPerson(campaign, person, person.getPrisonerStatus(), gmAdd, true, employ, false);
    }

    public boolean recruitPerson(Campaign campaign, Person person, PrisonerStatus prisonerStatus, boolean employ) {
        return recruitPerson(campaign, person, prisonerStatus, false, true, employ, false);
    }

    public boolean recruitPerson(Campaign campaign, Person person, PrisonerStatus prisonerStatus, boolean gmAdd,
          boolean log, boolean employ) {
        return recruitPerson(campaign, person, prisonerStatus, gmAdd, log, employ, false);
    }

    /**
     * Recruits a person whose recruitment cost has already been paid, such as a hire from the personnel market, which
     * charges its own hiring cost. Pay for Recruitment is not charged a second time.
     *
     * @param campaign the campaign
     * @param person   the person to recruit
     * @param gmAdd    if {@code true}, the person is added by the GM
     *
     * @return {@code true} if recruitment was successful; {@code false} otherwise
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean recruitPrepaidPerson(Campaign campaign, Person person, boolean gmAdd) {
        return recruitPerson(campaign, person, person.getPrisonerStatus(), gmAdd, true, true, false, true);
    }

    /**
     * The hardest a Bloodname roll can get. 2d6 reaches 12, so a target above this could never be met
     * and a warrior on it still has one chance in thirty-six.
     */
    static final int MAXIMUM_BLOODNAME_TARGET = 12;

    /**
     * One Bloodnamed warrior in this many has their genetic legacy in active use in the breeding
     * program.
     *
     * <p>Winning a Bloodname makes a legacy eligible, not used. A House holds twenty-five Bloodrights
     * and a Clan runs far fewer sibkos than it has Bloodnamed warriors, so most carry no role. The
     * exact share is not given in any source; this is a judgement that keeps genefathers and
     * genemothers uncommon enough to be worth remarking on.</p>
     */
    private static final int LEGACY_IN_USE_DENOMINATOR = 4;

    /**
     * If the person does not already have a bloodname, assigns a chance of having one based on skill and rank.
     *
     * @param campaign   the campaign
     * @param person     the bloodname candidate
     * @param ignoreDice if true, skips the random roll and assigns a bloodname automatically
     */
    public void checkBloodnameAdd(Campaign campaign, Person person, boolean ignoreDice) {
        checkBloodnameAdd(campaign, person, ignoreDice, 0);
    }

    /**
     * As {@link #checkBloodnameAdd(Campaign, Person, boolean)}, with an adjustment to the target
     * number the roll has to beat.
     *
     * <p>The roll is made on 2d6 against a target built from the warrior's skills, the unit's rating,
     * the era and their rank, so a lower target means a better chance. A caller that knows something
     * about the warrior's standing which those inputs do not capture can shift it here - the Force
     * Generator uses this to reflect the calibre of the force as a whole, a veteran or front-line
     * Cluster carrying more Bloodnamed warriors than a garrison unit of the same individual skills.
     *
     * @param campaign       the campaign the person belongs to
     * @param person         the person who may earn a Bloodname
     * @param ignoreDice     {@code true} to award one outright, bypassing the roll entirely
     * @param targetModifier added to the target number; negative values make a Bloodname likelier
     */
    public void checkBloodnameAdd(Campaign campaign, Person person, boolean ignoreDice,
          int targetModifier) {
        if (!person.isClanPersonnel() || person.getPhenotype().isNone()) {
            return;
        }

        if (!person.getBloodname().isEmpty()) {
            if (!ignoreDice) {
                return;
            }
            // ignoreDice == true means the caller has already confirmed replacement
        }

        SkillModifierData skillModifierData = person.getSkillModifierData();

        int bloodnameTarget = 6;
        if (!ignoreDice) {
            switch (person.getPhenotype()) {
                case MEKWARRIOR: {
                    bloodnameTarget += person.hasSkill(SkillType.S_GUN_MEK) ?
                                             person.getSkill(SkillType.S_GUN_MEK)
                                                   .getFinalSkillValue(skillModifierData) :
                                             TargetRoll.AUTOMATIC_FAIL;
                    bloodnameTarget += person.hasSkill(SkillType.S_PILOT_MEK) ?
                                             person.getSkill(SkillType.S_PILOT_MEK)
                                                   .getFinalSkillValue(skillModifierData) :
                                             TargetRoll.AUTOMATIC_FAIL;
                    break;
                }
                case AEROSPACE: {
                    bloodnameTarget += person.hasSkill(SkillType.S_GUN_AERO) ?
                                             person.getSkill(SkillType.S_GUN_AERO)
                                                   .getFinalSkillValue(skillModifierData) :
                                             TargetRoll.AUTOMATIC_FAIL;
                    bloodnameTarget += person.hasSkill(SkillType.S_PILOT_AERO) ?
                                             person.getSkill(SkillType.S_PILOT_AERO)
                                                   .getFinalSkillValue(skillModifierData) :
                                             TargetRoll.AUTOMATIC_FAIL;
                    break;
                }
                case ELEMENTAL: {
                    bloodnameTarget += person.hasSkill(SkillType.S_GUN_BA) ?
                                             person.getSkill(SkillType.S_GUN_BA)
                                                   .getFinalSkillValue(skillModifierData) :
                                             TargetRoll.AUTOMATIC_FAIL;
                    bloodnameTarget += person.hasSkill(SkillType.S_ANTI_MEK) ?
                                             person.getSkill(SkillType.S_ANTI_MEK)
                                                   .getFinalSkillValue(skillModifierData) :
                                             TargetRoll.AUTOMATIC_FAIL;
                    break;
                }
                case VEHICLE: {
                    bloodnameTarget += person.hasSkill(SkillType.S_GUN_VEE) ?
                                             person.getSkill(SkillType.S_GUN_VEE)
                                                   .getFinalSkillValue(skillModifierData) :
                                             TargetRoll.AUTOMATIC_FAIL;
                    switch (person.getPrimaryRole()) {
                        case VEHICLE_CREW_GROUND:
                            bloodnameTarget += person.hasSkill(SkillType.S_PILOT_GVEE) ?
                                                     person.getSkill(SkillType.S_PILOT_GVEE)
                                                           .getFinalSkillValue(skillModifierData) :
                                                     TargetRoll.AUTOMATIC_FAIL;
                            break;
                        case VEHICLE_CREW_NAVAL:
                            bloodnameTarget += person.hasSkill(SkillType.S_PILOT_NVEE) ?
                                                     person.getSkill(SkillType.S_PILOT_NVEE)
                                                           .getFinalSkillValue(skillModifierData) :
                                                     TargetRoll.AUTOMATIC_FAIL;
                            break;
                        case VEHICLE_CREW_VTOL:
                            bloodnameTarget += person.hasSkill(SkillType.S_PILOT_VTOL) ?
                                                     person.getSkill(SkillType.S_PILOT_VTOL)
                                                           .getFinalSkillValue(skillModifierData) :
                                                     TargetRoll.AUTOMATIC_FAIL;
                            break;
                        default:
                            break;
                    }
                    break;
                }
                case PROTOMEK: {
                    bloodnameTarget += 2 *
                                             (person.hasSkill(SkillType.S_GUN_PROTO) ?
                                                    person.getSkill(SkillType.S_GUN_PROTO)
                                                          .getFinalSkillValue(skillModifierData) :
                                                    TargetRoll.AUTOMATIC_FAIL);
                    break;
                }
                case NAVAL: {
                    switch (person.getPrimaryRole()) {
                        case VESSEL_PILOT:
                            bloodnameTarget += 2 *
                                                     (person.hasSkill(SkillType.S_PILOT_SPACE) ?
                                                            person.getSkill(SkillType.S_PILOT_SPACE)
                                                                  .getFinalSkillValue(skillModifierData) :
                                                            TargetRoll.AUTOMATIC_FAIL);
                            break;
                        case VESSEL_GUNNER:
                            bloodnameTarget += 2 *
                                                     (person.hasSkill(SkillType.S_GUN_SPACE) ?
                                                            person.getSkill(SkillType.S_GUN_SPACE)
                                                                  .getFinalSkillValue(skillModifierData) :
                                                            TargetRoll.AUTOMATIC_FAIL);
                            break;
                        case VESSEL_CREW:
                            bloodnameTarget += 2 *
                                                     (person.hasSkill(SkillType.S_TECH_VESSEL) ?
                                                            person.getSkill(SkillType.S_TECH_VESSEL)
                                                                  .getFinalSkillValue(skillModifierData) :
                                                            TargetRoll.AUTOMATIC_FAIL);
                            break;
                        case VESSEL_NAVIGATOR:
                            bloodnameTarget += 2 *
                                                     (person.hasSkill(SkillType.S_NAVIGATION) ?
                                                            person.getSkill(SkillType.S_NAVIGATION)
                                                                  .getFinalSkillValue(skillModifierData) :
                                                            TargetRoll.AUTOMATIC_FAIL);
                            break;
                        default:
                            break;
                    }
                    break;
                }
                default: {
                    break;
                }
            }
            bloodnameTarget += DragoonRating.DRAGOON_C.getRating() - campaign.getAtBUnitRatingMod();

            int year = campaign.getGameYear();
            if (year <= 2950) {
                bloodnameTarget--;
            }

            if (year > 3055) {
                bloodnameTarget++;
            }

            if (year > 3065) {
                bloodnameTarget++;
            }

            if (year > 3080) {
                bloodnameTarget++;
            }

            bloodnameTarget += Math.min(0,
                  campaign.getPlayerForce().getRankSystem().getOfficerCut() - person.getRankNumeric());
            // 2d6 cannot beat 12, so a higher target is not "hard", it is impossible - and the target
            // starts at 6 plus two skill values, which puts every tier below Elite out of reach on
            // skill alone. Winning a Trial of Bloodright is meant to be a long shot for an ordinary
            // warrior, not something the dice forbid outright.
            bloodnameTarget = Math.min(bloodnameTarget, MAXIMUM_BLOODNAME_TARGET);

            // The caller's adjustment lands on the capped target rather than being absorbed by it, so
            // a better force is genuinely better off instead of being levelled with a green one.
            bloodnameTarget = Math.min(bloodnameTarget + targetModifier, MAXIMUM_BLOODNAME_TARGET);
        }

        // Every trueborn descends from a House whether or not they ever win its name, so the descent is
        // settled first and the roll only decides whether they may carry it.
        assignBloodhouse(campaign, person);

        if (ignoreDice || (d6(2) >= bloodnameTarget)) {
            if (!person.hasBloodhouse()) {
                LOGGER.debug("[Bloodname] {} won a Bloodright but has no House to take a name from",
                      person.getFullName());
                return;
            }
            // A warrior competes for a Bloodright within their own House, so the name they win is that
            // House's - not an unrelated legacy drawn afresh.
            person.setBloodname(person.getBloodhouse());
            assignGeneticLegacyRole(person);
            personUpdated(campaign, person);
        }
    }

    /**
     * Decides whether a newly Bloodnamed warrior's genetic legacy has been taken into their Clan's
     * breeding program, and in which role.
     *
     * <p>Winning a Bloodname makes a warrior's legacy eligible; it does not put it to use. Only a
     * minority are drawn on at any one time, so most Bloodnamed warriors carry no role.</p>
     *
     * <p>Neither role follows from the warrior's own sex. Clan scientists implant the DNA of either
     * sex into either cell, so a woman may be a genefather and a man a genemother.</p>
     *
     * @param person the warrior who has just won their Bloodname
     */
    private static void assignGeneticLegacyRole(Person person) {
        if (randomInt(LEGACY_IN_USE_DENOMINATOR) != 0) {
            return;
        }

        GeneticLegacyRole role = (randomInt(2) == 0)
              ? GeneticLegacyRole.GENEFATHER
              : GeneticLegacyRole.GENEMOTHER;
        person.setGeneticLegacyRole(role);
        LOGGER.debug("[Bloodname] {}'s legacy taken into the breeding program as {}",
              person.getFullName(), role);
    }

    /**
     * Records which Bloodname House a trueborn warrior was bred from, if it is not already known.
     *
     * <p>Every trueborn comes out of a House's genetic legacy; only a minority ever win the right to
     * carry its name. This is the first of those two facts, and it holds for a warrior who never wins a
     * Trial of Bloodright at all.</p>
     *
     * <p>The House is drawn with the same weighting that decides which name a warrior could win, so a
     * warrior descends from a legacy their Clan actually holds, of a phenotype it breeds for.</p>
     *
     * @param campaign the campaign the warrior belongs to, supplying the Clan and the year
     * @param person   the warrior whose descent is being settled
     */
    public void assignBloodhouse(Campaign campaign, Person person) {
        if (!person.isClanPersonnel() || !person.getPhenotype().isTrueborn()) {
            return;
        }
        if (person.hasBloodhouse()) {
            return;
        }

        Phenotype phenotype = person.getPhenotype().isNone() ? Phenotype.GENERAL : person.getPhenotype();
        Faction bloodhouseFaction = campaign.getPlayerForce().getFaction().isClan()
              ? campaign.getPlayerForce().getFaction()
              : person.getOriginFaction();
        Bloodname house = Bloodname.randomBloodname(bloodhouseFaction.getShortName(), phenotype,
              campaign.getGameYear());
        if (house == null) {
            LOGGER.debug("[Bloodname] no House available for {} of {} in {}", person.getFullName(),
                  bloodhouseFaction.getShortName(), campaign.getGameYear());
            return;
        }
        person.setBloodhouse(house.getName());
        personUpdated(campaign, person);
    }

    /**
     * Employs the given camp follower and integrates them into the campaign.
     *
     * @param campaign the campaign
     * @param person   the {@code Person} being employed; may be {@code null}
     */
    public void employCampFollower(Campaign campaign, Person person) {
        if (person == null) {
            LOGGER.warn("A null person was passed into employCampFollower.");
            return;
        }

        LocalDate currentDay = campaign.getLocalDate();
        person.changeStatus(campaign, currentDay, PersonnelStatus.ACTIVE);
        person.setRecruitment(currentDay);
        invalidateActivePersonnelCache();

        MekHQ.triggerEvent(new PersonNewEvent(person));
    }

    private void simulateRelationshipHistory(Campaign campaign, Person person) {
        LocalDate localDate = campaign.getLocalDate();
        long weeksBetween = ChronoUnit.WEEKS.between(person.getDateOfBirth().plusYears(18), localDate);

        if (weeksBetween == 0) {
            return;
        }

        Person babysFather = null;
        Person spousesBabysFather = null;
        List<Person> currentChildren = new ArrayList<>();
        List<Person> priorChildren = new ArrayList<>();

        Person currentSpouse = null;
        List<Person> allSpouses = new ArrayList<>();
        // Ex-spouses who were pregnant at the time of the divorce, mapped to the father of the pregnancy (if known).
        // Any still pregnant once the simulation ends become background characters, so their birth is resolved by
        // processBackgroundCharacterPregnancy instead.
        Map<Person, Person> pregnantExSpouses = new LinkedHashMap<>();

        for (long weeksRemaining = weeksBetween; weeksRemaining >= 0; weeksRemaining--) {
            LocalDate currentDate = localDate.minusWeeks(weeksRemaining);

            if (currentSpouse != null) {
                divorce.processNewWeek(campaign, currentDate, person, true);

                if (!person.getGenealogy().hasSpouse()) {
                    List<Person> toRemove = new ArrayList<>();

                    for (Person child : currentChildren) {
                        if (child.getGenealogy().getParents().contains(currentSpouse)) {
                            if (randomInt(2) == 0) {
                                toRemove.add(child);
                            }
                        }
                    }

                    currentChildren.removeAll(toRemove);
                    priorChildren.addAll(toRemove);

                    // The pregnancy outlives the marriage, so we need to keep tracking it until the birth
                    if (currentSpouse.isPregnant()) {
                        pregnantExSpouses.put(currentSpouse, spousesBabysFather);
                        spousesBabysFather = null;
                    }

                    currentSpouse = null;
                }
            } else {
                marriage.processBackgroundMarriageRolls(campaign, currentDate, person);

                if (person.getGenealogy().hasSpouse()) {
                    currentSpouse = person.getGenealogy().getSpouse();
                    allSpouses.add(currentSpouse);
                }
            }

            if ((person.getGender().isFemale()) && (!person.isPregnant())) {
                procreation.processRandomProcreationCheck(campaign,
                      localDate.minusWeeks(weeksRemaining),
                      person,
                      true);

                if (person.isPregnant()) {
                    if ((currentSpouse != null) && (currentSpouse.getGender().isMale())) {
                        babysFather = currentSpouse;
                    }
                }
            }

            if ((currentSpouse != null) && (currentSpouse.getGender().isFemale()) && (!currentSpouse.isPregnant())) {
                procreation.processRandomProcreationCheck(campaign,
                      localDate.minusWeeks(weeksRemaining),
                      currentSpouse,
                      true);

                if (currentSpouse.isPregnant()) {
                    if (person.getGender().isMale()) {
                        spousesBabysFather = person;
                    }
                }
            }

            if ((person.isPregnant()) && (currentDate.isAfter(person.getDueDate()))) {
                currentChildren.addAll(procreation.birthHistoric(campaign, currentDate, person, babysFather));
                babysFather = null;
            }

            if ((currentSpouse != null) &&
                      (currentSpouse.isPregnant()) &&
                      (currentDate.isAfter(currentSpouse.getDueDate()))) {
                currentChildren.addAll(procreation.birthHistoric(campaign,
                      currentDate,
                      currentSpouse,
                      spousesBabysFather));
                spousesBabysFather = null;
            }

            Iterator<Map.Entry<Person, Person>> exSpouseIterator = pregnantExSpouses.entrySet().iterator();
            while (exSpouseIterator.hasNext()) {
                Map.Entry<Person, Person> pregnantExSpouse = exSpouseIterator.next();
                Person exSpouse = pregnantExSpouse.getKey();

                if (!exSpouse.isPregnant()) {
                    exSpouseIterator.remove();
                } else if (currentDate.isAfter(exSpouse.getDueDate())) {
                    // As with children born before the divorce, there is an even chance the child stays with the
                    // campaign
                    for (Person child : procreation.birthHistoric(campaign,
                          currentDate,
                          exSpouse,
                          pregnantExSpouse.getValue())) {
                        if (randomInt(2) == 0) {
                            priorChildren.add(child);
                        } else {
                            currentChildren.add(child);
                        }
                    }
                    exSpouseIterator.remove();
                }
            }
        }

        ResourceBundle resources = campaign.getResources();

        for (Person spouse : allSpouses) {
            recruitPerson(campaign, spouse, PrisonerStatus.FREE, true, false, false, true);

            if (currentSpouse == spouse) {
                campaign.addReport(DailyReportType.PERSONNEL,
                      String.format(resources.getString("relativeJoinsForce.text"),
                            spouse.getHyperlinkedFullTitle(),
                            person.getHyperlinkedFullTitle(),
                            resources.getString("relativeJoinsForceSpouse.text")));
            } else {
                spouse.setStatus(PersonnelStatus.BACKGROUND_CHARACTER);
            }

            MekHQ.triggerEvent(new PersonChangedEvent(spouse));
        }

        List<Person> allChildren = new ArrayList<>();
        allChildren.addAll(currentChildren);
        allChildren.addAll(priorChildren);

        for (Person child : allChildren) {
            child.setOriginFaction(person.getOriginFaction());
            child.setOriginPlanet(person.getOriginPlanet());

            prepareNonInfantChild(campaign, child);

            recruitPerson(campaign, child, PrisonerStatus.FREE, true, false, false, true);

            if (currentChildren.contains(child)) {
                campaign.addReport(DailyReportType.PERSONNEL,
                      String.format(resources.getString("relativeJoinsForce.text"),
                            child.getHyperlinkedFullTitle(),
                            person.getHyperlinkedFullTitle(),
                            resources.getString("relativeJoinsForceChild.text")));
            } else {
                child.setStatus(PersonnelStatus.BACKGROUND_CHARACTER);
            }

            MekHQ.triggerEvent(new PersonChangedEvent(child));
        }

        MekHQ.triggerEvent(new PersonChangedEvent(person));
    }

    /**
     * Resolves the pregnancy of a background character once their due date has arrived.
     *
     * <p>Background characters count as having departed the campaign, so they are skipped by the regular weekly
     * procreation processing. Without this, a pregnant background character (such as a spouse divorced during a new
     * recruit's simulated relationship history) would remain pregnant indefinitely.</p>
     *
     * <p>The babies are born on the mother's due date and, like their mother, are background characters.</p>
     *
     * @param campaign the current campaign
     * @param today    the current date
     * @param mother   the background character to process
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void processBackgroundCharacterPregnancy(Campaign campaign, LocalDate today, Person mother) {
        if (!mother.getStatus().isBackground() || !mother.isPregnant() || today.isBefore(mother.getDueDate())) {
            return;
        }

        for (Person baby : procreation.birthBackground(campaign, mother)) {
            // The due date may be long past (e.g., a pregnancy left unresolved in an older save), so the child's
            // education needs to reflect their real age
            rerollBackgroundChildEducation(campaign, baby);
            recruitPerson(campaign, baby, PrisonerStatus.FREE, true, false, false, true);
            baby.setStatus(PersonnelStatus.BACKGROUND_CHARACTER);
            MekHQ.triggerEvent(new PersonChangedEvent(baby));
        }

        MekHQ.triggerEvent(new PersonChangedEvent(mother));
    }

    /**
     * Brings a child whose date of birth lies in the past in line with their real age.
     *
     * <p>Children are generated with a random adult age, which is used to roll their skills, special abilities,
     * education, and titles. Once their date of birth has been set, this method trims their skills to suit their age,
     * re-rolls their education, and sets their loyalty and special abilities based on their resulting experience
     * level.</p>
     *
     * <p>The child is <b>not</b> recruited, so the caller can choose how they join the campaign.</p>
     *
     * @param campaign the current campaign
     * @param child    the child to update, whose date of birth must already be set
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void prepareNonInfantChild(Campaign campaign, Person child) {
        int age = child.getAge(campaign.getLocalDate());

        if (age < 16) {
            child.removeAllSkills();
        } else if (age < 18) {
            child.limitSkills(0);
        }

        Enumeration<IOption> options = new PersonnelOptions().getOptions(PersonnelOptions.LVL3_ADVANTAGES);
        for (IOption option : Collections.list(options)) {
            child.getOptions().getOption(option.getName()).clearValue();
        }

        rerollBackgroundChildEducation(campaign, child);

        int experienceLevel = child.getExperienceLevel(campaign.getCampaignOptions(),
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate(),
              false,
              false);

        if (experienceLevel <= 0) {
            child.setLoyalty(d6(3) + 2);
        } else if (experienceLevel == 1) {
            child.setLoyalty(d6(3) + 1);
        } else {
            child.setLoyalty(d6(3));
        }

        if (experienceLevel >= 0) {
            AbstractSpecialAbilityGenerator specialAbilityGenerator = new DefaultSpecialAbilityGenerator();
            specialAbilityGenerator.setSkillPreferences(campaign.getRandomSkillPreferences());
            specialAbilityGenerator.generateSpecialAbilities(campaign, child, experienceLevel);
        }
    }

    /**
     * Re-rolls the education of a child generated as part of a new recruit's background family.
     *
     * <p>Background children are created by the personnel generator with a random adult age, which is used to roll
     * their education (and any 'Dr' pre-nominal), and only afterwards have their date of birth backdated. This clears
     * those titles and rolls education again against the child's real age.</p>
     *
     * @param campaign the current campaign
     * @param child    the background child to update
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void rerollBackgroundChildEducation(Campaign campaign, Person child) {
        child.setPreNominal("");
        child.setPostNominal("");
        setInitialEducationLevel(campaign, child);
    }

    public void removePerson(Campaign campaign, final @Nullable Person person) {
        removePerson(campaign, person, true);
    }

    /**
     * Recruits a person into the campaign roster.
     *
     * @param campaign                    the campaign
     * @param person                      the person to recruit; must not be {@code null}
     * @param prisonerStatus              the prison status to assign to the person
     * @param gmAdd                       if {@code true}, bypasses funds check
     * @param log                         if {@code true}, recruitment is logged
     * @param employ                      if {@code true}, the person is marked as employed
     * @param bypassSimulateRelationships if {@code true}, relationship simulation does not occur
     *
     * @return {@code true} if recruitment was successful; {@code false} otherwise
     */
    public boolean recruitPerson(Campaign campaign, Person person, PrisonerStatus prisonerStatus, boolean gmAdd,
          boolean log, boolean employ, boolean bypassSimulateRelationships) {
        return recruitPerson(campaign, person, prisonerStatus, gmAdd, log, employ, bypassSimulateRelationships, false);
    }

    /**
     * Recruits a person into the campaign roster.
     *
     * @param campaign                    the campaign
     * @param person                      the person to recruit; must not be {@code null}
     * @param prisonerStatus              the prison status to assign to the person
     * @param gmAdd                       if {@code true}, bypasses funds check
     * @param log                         if {@code true}, recruitment is logged
     * @param employ                      if {@code true}, the person is marked as employed
     * @param bypassSimulateRelationships if {@code true}, relationship simulation does not occur
     * @param isRecruitmentPrepaid        if {@code true}, the recruitment cost has already been paid elsewhere and is not
     *                                    charged again
     *
     * @return {@code true} if recruitment was successful; {@code false} otherwise
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean recruitPerson(Campaign campaign, Person person, PrisonerStatus prisonerStatus, boolean gmAdd,
          boolean log, boolean employ, boolean bypassSimulateRelationships, boolean isRecruitmentPrepaid) {
        if (person == null) {
            LOGGER.warn("A null person was passed into recruitPerson.");
            return false;
        }

        ResourceBundle resources = campaign.getResources();
        LocalDate currentDay = campaign.getLocalDate();
        Finances finances = campaign.getPlayerForce().getFinances();

        if (employ && !person.isEmployed() && prisonerStatus.isFree()) {
            if (campaign.getCampaignOptions().get(CampaignOption.PAY_FOR_RECRUITMENT) && !gmAdd
                      && !isRecruitmentPrepaid) {
                if (!finances.debit(TransactionType.RECRUITMENT,
                      currentDay,
                      RecruitmentCosts.getRecruitmentCost(campaign, person),
                      String.format(resources.getString("personnelRecruitmentFinancesReason.text"),
                            person.getFullName()))) {
                    campaign.addReport(DailyReportType.FINANCES,
                          String.format(resources.getString("personnelRecruitmentInsufficientFunds.text"),
                                ReportingUtilities.getNegativeColor(),
                                person.getFullName()));
                    return false;
                }
            }
        }

        String formerSurname = person.getSurname();

        if (!personnel.containsKey(person.getId())) {
            person.setJoinedCampaign(currentDay);
            personnel.put(person.getId(), person);
            person.setParent(campaign.getPlayerForce().getPersonnel());

            if (!bypassSimulateRelationships && campaign.getCampaignOptions().get(CampaignOption.USE_SIMULATED_RELATIONSHIPS)) {
                if ((prisonerStatus.isFree()) &&
                          (!person.getOriginFaction().isClan()) &&
                          (!person.getPrimaryRole().isCivilian())) {
                    simulateRelationshipHistory(campaign, person);
                }
            }
        }

        if (!employ) {
            person.setStatus(PersonnelStatus.CAMP_FOLLOWER);
        }
        invalidateActivePersonnelCache();

        person.setPrisonerStatus(campaign, prisonerStatus, log);

        if (log) {
            formerSurname = person.getSurname().equals(formerSurname) ?
                                  "" :
                                  ' ' +
                                        String.format(resources.getString("personnelRecruitmentFormerSurname.text") +
                                                            ' ', formerSurname);
            String add = !prisonerStatus.isFree() ?
                               (' ' +
                                      resources.getString(prisonerStatus.isBondsman() ?
                                                                "personnelRecruitmentBondsman.text" :
                                                                "personnelRecruitmentPrisoner.text")) :
                               "";
            campaign.addReport(DailyReportType.PERSONNEL,
                  String.format(resources.getString("personnelRecruitmentAddedToRoster.text"),
                        person.getHyperlinkedFullTitle(),
                        formerSurname,
                        add));
        }

        AbstractLocation location = campaign.getPlayerForce().getForceDetachment().getCurrentLocation();
        if (location.isOnPlanet()) {
            Planet planet = location.getPlanet();
            String planetId = planet.getId();
            String systemId = planet.getParentSystem().getId();

            if (!person.hasPlanetaryInoculation(planetId)) {
                person.addPlanetaryInoculation(planetId);
                MedicalLogger.inoculation(person, currentDay, planet.getName(currentDay));
            }

            Set<InjuryType> activeCures = getAllSystemSpecificDiseasesWithCures(systemId, currentDay, true);
            for (InjuryType injuryType : activeCures) {
                if (!person.hasCanonDiseaseInoculation(injuryType.getKey())) {
                    person.addCanonDiseaseInoculation(injuryType.getKey());
                    MedicalLogger.specificInoculation(person, currentDay, injuryType.getSimpleName());
                }
            }
        }

        Planet planet = person.getOriginPlanet();
        if (planet != location.getPlanet()) {
            String planetName = planet.getName(currentDay);
            String planetId = planet.getId();
            String systemId = planet.getParentSystem().getId();

            if (!person.hasPlanetaryInoculation(planetId)) {
                person.addPlanetaryInoculation(planetId);
                MedicalLogger.antibodies(person, currentDay, planetName);
            }

            Set<InjuryType> activeDiseases = getAllActiveDiseases(systemId, currentDay, true);
            for (InjuryType injuryType : activeDiseases) {
                if (!person.hasCanonDiseaseInoculation(injuryType.getKey())) {
                    person.addCanonDiseaseInoculation(injuryType.getKey());
                    MedicalLogger.specificAntibodies(person, currentDay, injuryType.getSimpleName());
                }
            }

            Set<InjuryType> activeCures = getAllSystemSpecificDiseasesWithCures(systemId, currentDay, true);
            for (InjuryType injuryType : activeCures) {
                if (!person.hasCanonDiseaseInoculation(injuryType.getKey())) {
                    person.addCanonDiseaseInoculation(injuryType.getKey());
                    MedicalLogger.specificAntibodies(person, currentDay, injuryType.getSimpleName());
                }
            }
        }

        if (employ && prisonerStatus.isFreeOrBondsman()) {
            ArmorKitIssuer.equipDefaultKitOnRecruitment(person, campaign, gmAdd);
            EquipmentKitIssuer.equipDefaultToolKitOnRecruitment(person, campaign, gmAdd);
        }

        MekHQ.triggerEvent(new PersonNewEvent(person));
        return true;
    }

    /**
     * Removes a person from the campaign roster and cleans up all references.
     *
     * @param campaign the campaign
     * @param person   the person to remove, or {@code null} (no-op)
     * @param log      if {@code true}, add a report about the removal
     */
    public void removePerson(Campaign campaign, final @Nullable Person person, final boolean log) {
        if (person == null) {
            return;
        }

        Formation formation = campaign.getPlayerForce().getFormationFor(person);
        if (formation != null) {
            formation.updateCommander(campaign);
        }

        person.getGenealogy().clearGenealogyLinks();

        final Unit unit = person.getUnit();
        if (unit != null) {
            unit.remove(person, true);
        }
        person.setDoctorId(null, 0);
        removeAllPatientsFor(person, campaign.getCampaignOptions());
        person.removeAllTechJobs(campaign);
        campaign.removeKillsFor(person.getId());
        getRetirementDefectionTracker().removePerson(person);
        if (log) {
            campaign.addReport(DailyReportType.PERSONNEL,
                  person.getFullTitle() + " has been removed from the personnel roster.");
        }

        personnel.remove(person.getId());
        person.setParent(null);
        invalidateActivePersonnelCache();

        MekHQ.triggerEvent(new PersonRemovedEvent(person));
    }


    /**
     * Returns the person from {@code people} best suited to the given role, ranked by primary skill then secondary
     * skill as a tiebreaker.
     *
     * @param people          the collection of people to search
     * @param role            the required personnel role (primary or secondary)
     * @param primary         the name of the primary skill to rank by
     * @param secondary       optional secondary skill name used as a tiebreaker, or {@code null}
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return the best person for the role, or {@code null} if none qualify
     */
    public static Person findBestInRole(Collection<Person> people, PersonnelRole role,
          String primary, @Nullable String secondary,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        int highest = 0;
        Person bestInRole = null;

        boolean isUseAgingEffects = campaignOptions.get(CampaignOption.USE_AGE_EFFECTS);

        for (Person person : people) {
            SkillModifierData skillModifierData = person.getSkillModifierData(isUseAgingEffects, isClanCampaign,
                  today);
            if (((person.getPrimaryRole() == role) || (person.getSecondaryRole() == role)) &&
                      (person.getSkill(primary) != null)) {
                Skill primarySkill = person.getSkill(primary);
                int currentSkillLevel = Integer.MIN_VALUE;

                if (primarySkill != null) {
                    currentSkillLevel = primarySkill.getTotalSkillLevel(skillModifierData);
                }

                if (bestInRole == null || currentSkillLevel > highest) {
                    bestInRole = person;
                    highest = currentSkillLevel;
                } else if (secondary != null && currentSkillLevel == highest) {
                    Skill secondarySkill = person.getSkill(secondary);

                    if (secondarySkill == null) {
                        continue;
                    }

                    currentSkillLevel = secondarySkill.getTotalSkillLevel(skillModifierData);

                    int bestInRoleSecondarySkill = Integer.MIN_VALUE;
                    if (bestInRole.hasSkill(secondary)) {
                        bestInRoleSecondarySkill = secondarySkill.getTotalSkillLevel(skillModifierData);
                    }

                    if (currentSkillLevel > bestInRoleSecondarySkill) {
                        bestInRole = person;
                    }
                }
            }
        }
        return bestInRole;
    }

    public Person findBestInRole(PersonnelRole role, String primary, @Nullable String secondary,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        return findBestInRole(getActivePersonnel(false, false),
              role,
              primary,
              secondary,
              campaignOptions,
              isClanCampaign,
              today);
    }

    public Person findBestInRole(PersonnelRole role, String skill,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        return findBestInRole(role, skill, null, campaignOptions, isClanCampaign, today);
    }

    /**
     * Returns the person from {@code people} with the highest total level in the named skill.
     *
     * @param people          the collection of people to search
     * @param skillName       the name of the skill to rank by
     * @param campaignOptions the campaign options
     * @param isClanCampaign  whether this is a Clan campaign
     * @param today           the current in-game date
     *
     * @return the person with the highest skill level, or {@code null} if none have the skill
     */
    public static @Nullable Person findBestAtSkill(Collection<Person> people, String skillName,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        boolean isUseAgingEffects = campaignOptions.get(CampaignOption.USE_AGE_EFFECTS);

        Person bestAtSkill = null;
        int highest = 0;
        for (Person person : people) {
            Skill skill = person.getSkill(skillName);

            int totalSkillLevel = Integer.MIN_VALUE;
            if (skill != null) {
                SkillModifierData skillModifierData = person.getSkillModifierData(isUseAgingEffects, isClanCampaign,
                      today);
                totalSkillLevel = skill.getTotalSkillLevel(skillModifierData);
            }

            if (totalSkillLevel > highest) {
                highest = totalSkillLevel;
                bestAtSkill = person;
            }
        }
        return bestAtSkill;
    }

    public @Nullable Person findBestAtSkill(String skillName,
          CampaignOptions campaignOptions, boolean isClanCampaign, LocalDate today) {
        return findBestAtSkill(getActivePersonnel(false, false), skillName, campaignOptions, isClanCampaign, today);
    }


    /**
     * Writes the human resources state to XML inside a {@code <humanResources>} wrapper element.
     *
     * @param writer   the print writer
     * @param indent   the current indentation level
     * @param campaign the campaign (needed for personnel write)
     */
    public void writeToXML(PrintWriter writer, int indent, Campaign campaign) {
        MHQXMLUtility.writeSimpleXMLOpenTag(writer, indent++, "humanResources");

        // Pool fields
        MHQXMLUtility.writeSimpleXMLTag(writer, indent, "asTechPool", asTechPool);
        // The time spent, not the time left, so time spent beyond what the AsTechs there now can give is kept
        settleSavedAsTechTime(campaign);
        MHQXMLUtility.writeSimpleXMLTag(writer, indent, "asTechMinutesSpent", mainForceAsTechTime.minutes);
        MHQXMLUtility.writeSimpleXMLTag(writer, indent, "asTechOvertimeSpent", mainForceAsTechTime.overtime);
        MHQXMLUtility.writeSimpleXMLTag(writer, indent, "medicPool", medicPool);

        // Temp crew pools
        if (!tempPersonnelRoleMap.isEmpty()) {
            writer.println(MHQXMLUtility.indentStr(indent++) + "<tempCrewPools>");
            for (Map.Entry<PersonnelRole, Integer> entry : tempPersonnelRoleMap.entrySet()) {
                writer.println(MHQXMLUtility.indentStr(indent++) + "<tempCrewPool>");
                MHQXMLUtility.writeSimpleXMLTag(writer, indent, "role", entry.getKey().name());
                MHQXMLUtility.writeSimpleXMLTag(writer, indent, "size", entry.getValue());
                writer.println(MHQXMLUtility.indentStr(--indent) + "</tempCrewPool>");
            }
            writer.println(MHQXMLUtility.indentStr(--indent) + "</tempCrewPools>");
        }

        // Personnel roster must be written before personnelWhoAdvancedInXP so that UUID→Person
        // resolution in parsePersonnelWhoAdvancedInXP has the full roster available on reload.
        personnel.writeToXML(writer, indent, campaign);

        // Personnel who advanced in XP
        MHQXMLUtility.writeSimpleXMLOpenTag(writer, indent++, "personnelWhoAdvancedInXP");
        for (Person person : personnelWhoAdvancedInXP) {
            MHQXMLUtility.writeSimpleXMLTag(writer, indent, "personWhoAdvancedInXP", person.getId());
        }
        MHQXMLUtility.writeSimpleXMLCloseTag(writer, --indent, "personnelWhoAdvancedInXP");

        // New recruitment is managed at campaign level (newPersonnelMarket) — not written here
        // as it writes at campaign info level

        // Retirement defection tracker
        if (retirementDefectionTracker != null) {
            retirementDefectionTracker.writeToXML(writer, indent);
        }

        MHQXMLUtility.writeSimpleXMLCloseTag(writer, --indent, "humanResources");
    }

    private static void parseTempCrewPools(ForceHumanResources hr, Node tempCrewPoolsNode) {
        NodeList tempCrewNodes = tempCrewPoolsNode.getChildNodes();
        for (int i = 0; i < tempCrewNodes.getLength(); i++) {
            Node tempCrewNode = tempCrewNodes.item(i);
            if (tempCrewNode.getNodeName().equalsIgnoreCase("tempCrewPool")) {
                String roleStr = null;
                int size = 0;

                NodeList poolDataNodes = tempCrewNode.getChildNodes();
                for (int j = 0; j < poolDataNodes.getLength(); j++) {
                    Node dataNode = poolDataNodes.item(j);
                    String dataNodeName = dataNode.getNodeName();

                    if (dataNodeName.equalsIgnoreCase("role")) {
                        roleStr = dataNode.getTextContent().trim();
                    } else if (dataNodeName.equalsIgnoreCase("size")) {
                        size = MathUtility.parseInt(dataNode.getTextContent().trim());
                    }
                }

                if (roleStr != null) {
                    try {
                        PersonnelRole role = PersonnelRole.valueOf(roleStr);
                        if (size <= 0) {
                            hr.tempPersonnelRoleMap.remove(role);
                        } else {
                            hr.tempPersonnelRoleMap.put(role, size);
                        }
                    } catch (IllegalArgumentException e) {
                        LOGGER.warn("Unknown PersonnelRole: {}", roleStr);
                    }
                }
            }
        }
    }

    public boolean isWorkingOnRefit(LocalHangar hangar, Person person) {
        return findUnitRefitBy(hangar, person) != null;
    }

    /**
     * Finds the unit whose refit this person is working on. A refit ties its tech up from the day it starts until it
     * is completed or cancelled, including days spent waiting for parts.
     *
     * @param hangar the hangar to search
     * @param person the person to look for
     *
     * @return the unit being refitted by this person, or {@code null} if they are not working on a refit
     */
    public @Nullable Unit findUnitRefitBy(LocalHangar hangar, Person person) {
        Objects.requireNonNull(person);
        return hangar.findUnit(unit -> unit.isRefitting() && person.equals(unit.getRefit().getTech()));
    }

    /**
     * Fires events and updates state when a person's data has changed.
     *
     * @param campaign the campaign
     * @param person   the person who was updated
     */
    public void personUpdated(Campaign campaign, Person person) {
        Unit u = person.getUnit();
        if (null != u) {
            u.resetPilotAndEntity();
        }

        Formation formation = campaign.getPlayerForce().getFormationFor(person);
        if (formation != null) {
            formation.updateCommander(campaign);
        }

        MekHQ.triggerEvent(new PersonChangedEvent(person));
    }
}
