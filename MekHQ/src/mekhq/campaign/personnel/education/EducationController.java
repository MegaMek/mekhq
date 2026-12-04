/*
 * Copyright (C) 2024-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.personnel.education;

import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.lang.Math.round;
import static megamek.common.compute.Compute.d6;
import static megamek.common.compute.Compute.randomInt;
import static mekhq.campaign.enums.DailyReportType.FINANCES;
import static mekhq.campaign.enums.DailyReportType.PERSONNEL;
import static mekhq.campaign.personnel.PersonnelOptions.COMPULSION_CLAN_HATE;
import static mekhq.campaign.personnel.PersonnelOptions.COMPULSION_FACTION_LOYALTY;
import static mekhq.campaign.personnel.PersonnelOptions.COMPULSION_FACTION_PRIDE;
import static mekhq.campaign.personnel.PersonnelOptions.COMPULSION_INNER_SPHERE_HATE;
import static mekhq.campaign.personnel.PersonnelOptions.COMPULSION_MERCENARY_HATE;
import static mekhq.campaign.personnel.PersonnelOptions.COMPULSION_OTHER_FACTION_DISLIKE;
import static mekhq.campaign.personnel.PersonnelOptions.COMPULSION_OTHER_FACTION_HATE;
import static mekhq.campaign.personnel.PersonnelOptions.COMPULSION_PIRATE_HATE;
import static mekhq.campaign.personnel.PersonnelOptions.FLAW_IN_FOR_LIFE;
import static mekhq.campaign.personnel.skills.SkillType.EXP_REGULAR;
import static mekhq.campaign.personnel.skills.SkillType.EXP_VETERAN;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getWarningColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.function.Consumer;

import jakarta.annotation.Nullable;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.AbstractMobileLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.CurrentLocation;
import mekhq.campaign.JumpPath;
import mekhq.campaign.LocalPersonnel;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.persons.PersonChangedEvent;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.location.AcademyCampusLocation;
import mekhq.campaign.location.ILocation;
import mekhq.campaign.location.IPlace;
import mekhq.campaign.location.LocationDispatch;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.log.PerformanceLogger;
import mekhq.campaign.log.ServiceLogger;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.enums.education.EducationLevel;
import mekhq.campaign.personnel.enums.education.EducationStage;
import mekhq.campaign.personnel.familyTree.Genealogy;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.utilities.ReportingUtilities;

/**
 * The EducationController class is responsible for managing the education process. It provides methods to begin the
 * education process, calculate education level, and enroll a person into an academy.
 */
public class EducationController {
    private static final MMLogger LOGGER = MMLogger.create(EducationController.class);

    /** The percentage chance a newly generated adult passes each step of their starting education. */
    static final int INITIAL_EDUCATION_BASE_PASS_RATE = 60;
    /** The highest graduation roll in-unit education allows, which is just short of honors. */
    static final int HOME_SCHOOL_GRADUATION_ROLL_CAP = 89;

    private static final String BUNDLE_NAME = "mekhq.resources.Education";

    private EducationController() {
        // Just here to remove warning.
    }


    /**
     * Determines whether the specified student is currently being homeschooled.
     *
     * <p>This method checks if the student has an associated academy set and retrieves the relevant academy using
     * the student's academy name. If an academy is found, it returns {@code true} only if that academy indicates
     * homeschooling.</p>
     *
     * <p><b>Usage:</b> the primary use of this is to ensure that homeschooled personnel are still being paid their
     * salaries, as they will not appear in a list of active personnel.</p>
     *
     * @param student the {@link Person} whose schooling status is to be checked
     *
     * @return {@code true} if the student is being homeschooled; {@code false} otherwise
     *
     * @author Illiani
     * @since 0.50.06
     */
    public static boolean isBeingHomeSchooled(Person student) {
        if (!student.getStatus().isStudent()) {
            return false;
        }

        if (student.getEduAcademySet() == null) {
            return false;
        }

        Academy academy = getAcademy(student.getEduAcademySet(), student.getEduAcademyNameInSet());
        if (academy == null) {
            return false;
        }

        return academy.isHomeSchool();
    }

    /**
     * Brings someone new to the campaign, such as a new spouse or child, to the relative they join.
     *
     * <p>A student's newcomer tags along with them, the same as family at enrollment. A student away at an academy is
     * joined when they come home; anyone else, a home-schooled student included, is joined at their place straight
     * away.</p>
     *
     * @param campaign the current campaign
     * @param today    the current date
     * @param newcomer the person joining the campaign
     * @param relative the person they join
     */
    public static void joinRelative(Campaign campaign, LocalDate today, Person newcomer, Person relative) {
        if (relative.getStatus().isStudent()) {
            relative.addEduTagAlong(newcomer.getId());
            // camp followers are never placed on leave
            if (!newcomer.getStatus().isCampFollower()) {
                newcomer.changeStatus(campaign, today, PersonnelStatus.ON_LEAVE);
            }
            if (!isBeingHomeSchooled(relative)) {
                return;
            }
        }
        LocationDispatch.movePersonToLocationOf(campaign, newcomer, relative);
    }

    /**
     * Checks eligibility for enrollment in an academy.
     *
     * @param campaign         the current options
     * @param person           the person applying for enrollment
     * @param academySet       the set of academies to search for the desired academy
     * @param academyNameInSet the name of the desired academy within the set
     *
     * @return true if the person is eligible for enrollment, false otherwise
     */
    public static boolean makeEnrollmentCheck(Campaign campaign, Person person, String academySet,
          String academyNameInSet) {
        ResourceBundle resources = ResourceBundle.getBundle(BUNDLE_NAME, MekHQ.getMHQOptions().getLocale());

        Academy academy = findAcademyInSet(academySet, academyNameInSet);

        if (academy == null) {
            return false;
        }

        // these academies always accept applicants so personnel aren't locked out of
        // education
        if (academy.isLocal() || academy.isHomeSchool()) {
            return true;
        }

        // has the character already failed to apply to this academy?
        if (person.getEduFailedApplications().contains(academyNameInSet + "::" + academy.getEducationLevel(person))) {
            campaign.addReport(PERSONNEL, String.format(resources.getString("secondApplication.text"),
                  person.getHyperlinkedFullTitle(),
                  academyNameInSet,
                  spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                  CLOSING_SPAN_TAG));
            return false;
        }

        CampaignOptions campaignOptions = campaign.getCampaignOptions();

        // Calculate the roll based on Reasoning if necessary
        int roll = d6(2);
        if (campaignOptions.get(CampaignOption.USE_RANDOM_TALENT)) {
            roll += (person.getReasoning().getReasoningScore() / 4);
        }
        // Calculate the target number based on base target number and faculty skill
        int targetNumber = campaignOptions.get(CampaignOption.ENTRANCE_EXAM_BASE_TARGET_NUMBER) - academy.getFacultySkill();

        // If the roll meets the target number, the application is successful
        if (roll >= targetNumber) {
            return true;
        } else {
            // Mark the academy in the person's list of failed applications preventing re-application
            person.addEduFailedApplications(academyNameInSet + "::" + academy.getEducationLevel(person));

            campaign.addReport(PERSONNEL, String.format(resources.getString("applicationFailure.text"),
                  person.getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                  CLOSING_SPAN_TAG,
                  academyNameInSet,
                  roll,
                  targetNumber));

            ServiceLogger.eduFailedApplication(person, campaign.getLocalDate(), academyNameInSet);

            return false;
        }
    }

    /**
     * Finds the academy with the given name in the provided academy set.
     *
     * @param academySet       The academy set to search in.
     * @param academyNameInSet The name of the academy to find.
     *
     * @return The academy with the given name, or null if not found.
     */
    private static Academy findAcademyInSet(String academySet, String academyNameInSet) {
        Academy academy = getAcademy(academySet, academyNameInSet);

        if (academy == null) {
            LOGGER.error("No academy found with name {} in set {}", academyNameInSet, academySet);
            return null;
        }

        return academy;
    }

    /**
     * Begins the education process for a Person in a Campaign.
     *
     * @param campaign         The Campaign in which the education process is taking place.
     * @param person           The Person who is enrolling for education.
     * @param academySet       The set name of the academy.
     * @param academyNameInSet The name of the academy within the set.
     * @param courseIndex      The index of the course in the academy.
     * @param campus           The campus location (can be null if the academy is local).
     * @param faction          The faction of the person.
     * @param isReEnrollment   Whether the person is being re-enrolled.
     */
    public static void performEducationPreEnrollmentActions(Campaign campaign, Person person, String academySet,
          String academyNameInSet, int courseIndex, String campus, String faction, boolean isReEnrollment) {
        ResourceBundle resources = ResourceBundle.getBundle(BUNDLE_NAME, MekHQ.getMHQOptions().getLocale());

        Academy academy = findAcademyInSet(academySet, academyNameInSet);

        if (academy == null) {
            return;
        }

        // pay tuition
        double tuition = academy.getTuitionAdjusted(person) * academy.getFactionDiscountAdjusted(campaign, person);

        if (tuition > 0) {
            if (campaign.getPlayerForce().getFinances().getBalance().isLessThan(Money.of(tuition))) {
                String insufficientFundsMessage = String.format(resources.getString("insufficientFunds.text"),
                      person.getFullTitle());
                String reportMessage = ReportingUtilities.messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                                                                 .getFontColorNegativeHexColor(),
                      insufficientFundsMessage);
                campaign.addReport(FINANCES, reportMessage);
                return;
            } else {
                campaign.getPlayerForce().getFinances()
                      .debit(TransactionType.EDUCATION,
                            campaign.getLocalDate(),
                            Money.of(tuition),
                            String.format(resources.getString("payment.text"), person.getFullTitle()));
            }
        }

        // with tuition paid, we can enroll/re-enroll Person
        if (isReEnrollment) {
            reEnrollPerson(campaign, person, academy);
        } else {
            person.setEduCourseIndex(courseIndex);
            enrollPerson(campaign, person, academy, campus, faction, courseIndex);
        }

        // notify the user
        if (person.getPrisonerStatus().isCurrentPrisoner()) {
            campaign.addReport(PERSONNEL, String.format(resources.getString("prisonerEscape.text"),
                  person.getEduAcademyName(),
                  person.getFullTitle(),
                  spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                  CLOSING_SPAN_TAG));
            campaign.getPlayerForce().getHumanResources().removePerson(campaign, person);
        } else if (academy.isHomeSchool()) {
            campaign.addReport(PERSONNEL,
                  String.format(resources.getString("homeSchool.text"), person.getHyperlinkedFullTitle()));
        } else {
            campaign.addReport(PERSONNEL, String.format(resources.getString("offToSchool.text"),
                  person.getHyperlinkedFullTitle(),
                  person.getEduAcademyName(),
                  person.getEduJourneyTime()));
        }
    }

    /**
     * Enrolls a person into an academy and assigns them to a campus. Sets the person's various education-related
     * properties.
     *
     * @param campaign    The campaign the person is being enrolled in.
     * @param person      The person being enrolled.
     * @param academy     The academy the person is being enrolled into.
     * @param campus      The campus where the person will be assigned. This parameter can be null if the academy is
     *                    local.
     * @param faction     The faction of the academy the person is being enrolled into.
     * @param courseIndex The index of the course being taken.
     */
    public static void enrollPerson(Campaign campaign, Person person, Academy academy, String campus, String faction,
          Integer courseIndex) {
        // Resolve the campus before mutating any person state, so an unresolvable academy system aborts the
        // enrollment cleanly instead of queueing travel to a null destination.
        AcademyCampusLocation campusLocation = null;
        if (!academy.isHomeSchool()) {
            String campusSystemId = academy.isLocal()
                                          ? localCampusSystemId(person, campaign)
                                          : academy.getLocationSystems().getFirst();
            campusLocation = campaign.getCampaignLocationManager().getOrCreateCampusLocation(campaign, academy.getSet(),
                  academy.getName(), campusSystemId);
            if (campusLocation == null) {
                LOGGER.error("enrollPerson: could not resolve campus system {} for academy {} — aborting enrollment",
                      campusSystemId, academy.getName());
                return;
            }
        }

        // change status will wipe the academic information, so must always precede the
        // setters. It also unassigns the person's doctor, but home-schooled students remain with the unit and so stay
        // under the care of the infirmary.
        UUID doctorId = person.getDoctorId();
        int daysToWaitForHealing = person.getDaysToWaitForHealing();
        person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.STUDENT);
        if (academy.isHomeSchool()) {
            person.setDoctorId(doctorId, daysToWaitForHealing);
        }

        // remember where the student left from, so they can return there once their education ends
        person.setEduOriginBaseId(LocationUtils.findEffectiveBase(person) instanceof PlayerBase originBase
                                        ? originBase.getId()
                                        : null);

        if (academy.isHomeSchool()) {
            // if the student is being homeschooled, we skip the journey to the 'academy'
            person.setEduEducationStage(EducationStage.EDUCATION);
            IPlace homeSchoolLocation = findHomeLocation(person, campaign);
            AcademyCampusLocation homeSchoolCampus = campaign.getCampaignLocationManager().getOrCreateCampusUnderLocation(
                  academy.getSet(), academy.getName(), homeSchoolLocation);
            person.setParent(homeSchoolCampus.getPersonnel());
            // A trip queued before enrolling would otherwise take the student off the campus the next day
            campaign.getCampaignLocationManager().cancelPendingTravel(person);
        } else if (academy.isLocal()) {
            person.setEduEducationStage(EducationStage.JOURNEY_TO_CAMPUS);
            person.setEduAcademySystem(localCampusSystemId(person, campaign));
            // Overland transit to the local campus (a different root location on the same planet) is
            // dispatched as a GroundTransitLocation next new day. The journey time is retained only for
            // the travel-progress display; arrival is driven by the travel node, not this counter.
            person.setEduJourneyTime(2);
            campaign.getCampaignLocationManager().queueTravel(List.of(person), campusLocation);
        } else {
            person.setEduEducationStage(EducationStage.JOURNEY_TO_CAMPUS);
        }

        person.setEduAcademySet(academy.getSet());
        person.setEduAcademyNameInSet(academy.getName());
        person.setEduEducationTime(academy.getDurationDays());
        person.setEduAcademyFaction(faction);
        person.setEduCourseIndex(courseIndex);

        if (!academy.isHomeSchool() && !academy.isLocal()) {
            PlanetarySystem originSystem = person.getCurrentSystem();
            person.setEduAcademySystem(campus);
            campaign.getCampaignLocationManager().queueTravel(List.of(person), campusLocation);
            double startTransit = originSystem != null && originSystem.equals(campaign.getCurrentSystem())
                                        ? LocationUtils.computeStartTransit(originSystem, campaign)
                                        : 0.0;
            // Travel is queued, not yet dispatched, so plan the route directly to set the journey time.
            JumpPath jumpPath = LocationUtils.planJumpPath(originSystem, campusLocation.getCurrentSystem(), campaign);
            person.setEduJourneyTime(jumpPath != null
                                           ?
                                           LocationUtils.computeJourneyDays(jumpPath,
                                                 campaign.getLocalDate(),
                                                 startTransit)
                                           :
                                           max(2, campaign.getSimplifiedTravelTime(campaign.getSystemById(campus))));
        }

        Genealogy genealogy = person.getGenealogy();
        Person spouse = genealogy.getSpouse();
        List<Person> children = genealogy.getChildren();

        boolean hasActiveParent = false;
        if (spouse != null) {
            boolean spouseTagsAlong = spouse.getStatus().isActiveFlexible()
                                            && (spouse.isDependent() || !spouse.isEmployed());
            if (spouseTagsAlong) {
                person.addEduTagAlong(spouse.getId());
                if (!spouse.getStatus().isCampFollower()) {
                    spouse.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ON_LEAVE);
                }
            }

            // a spouse who tags along can't stay behind to look after the children
            hasActiveParent = !spouseTagsAlong && spouse.getStatus().isActiveFlexible();
        }

        if (!hasActiveParent) {
            for (Person child : children) {
                if (child.getStatus().isActiveFlexible()) {
                    if (child.isChild(campaign.getLocalDate())) {
                        person.addEduTagAlong(child.getId());
                        if (!child.getStatus().isCampFollower()) {
                            child.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ON_LEAVE);
                        }
                    }
                }
            }
        }

        // this should already be 0, but we reset it just in case
        person.setEduDaysOfTravel(0);

        // if the academy is Local, we need to generate a name,
        // otherwise we use the listed name or the campaign name
        if (academy.isHomeSchool()) {
            person.setEduAcademyName(campaign.getPlayerForce().getName());
        } else if (academy.isLocal()) {
            person.setEduAcademyName(generateName(academy, person.getEduAcademySystem()));
        } else {
            person.setEduAcademyName(person.getEduAcademyNameInSet() +
                                           " (" +
                                           campaign.getSystemById(campus).getName(campaign.getLocalDate()) +
                                           ')');
        }

        // we have this all the way at the bottom as a bit of insurance. when
        // troubleshooting, if the log isn't getting entered, we know something
        // went wrong when enrolling.
        ServiceLogger.eduEnrolled(person,
              campaign.getLocalDate(),
              person.getEduAcademyName(),
              academy.getQualifications().get(person.getEduCourseIndex()));
    }

    /** The planetary-system id a local academy's campus sits at: the student's current system, or the campaign's. */
    private static String localCampusSystemId(Person person, Campaign campaign) {
        PlanetarySystem personSystem = person.getCurrentSystem();
        return personSystem != null ? personSystem.getId() : campaign.getCurrentSystem().getId();
    }

    /**
     * Re-enrolls a person into a campaign and updates their education information.
     *
     * @param campaign The campaign in which the person is to be re-enrolled.
     * @param person   The person to be re-enrolled.
     * @param academy  The academy or school that the person is being enrolled into.
     */
    public static void reEnrollPerson(Campaign campaign, Person person, Academy academy) {
        person.setEduEducationTime(academy.getDurationDays());
        person.setEduDaysOfTravel(0);

        // Ending the previous course queued the student's trip back to the unit. Re-enrolling supersedes that trip;
        // left in place it would carry the student away from campus while they are still marked as studying.
        campaign.getCampaignLocationManager().cancelPendingTravel(person);

        if (academy.isHomeSchool()) {
            person.setEduEducationStage(EducationStage.EDUCATION);
            IPlace homeBase = findHomeLocation(person, campaign);
            AcademyCampusLocation campusLocation = campaign.getCampaignLocationManager().getOrCreateCampusUnderLocation(
                  academy.getSet(), academy.getName(), homeBase);
            person.setParent(campusLocation.getPersonnel());
        } else if (academy.isLocal()) {
            if (isAtAcademyCampus(person)) {
                // still at the local campus — restart EDUCATION directly
                person.setEduEducationStage(EducationStage.EDUCATION);
            } else {
                // The student has already set off home, so send them back. Mid-transit students are landed at the
                // campus by the JOURNEY_TO_CAMPUS stage processing once their current trip ends.
                person.setEduEducationStage(EducationStage.JOURNEY_TO_CAMPUS);
                person.setEduJourneyTime(2);
                queueTravelBackToLocalCampus(campaign, person);
            }
        } else {
            // Person is already at the campus — keep them there and restart the course.
            // The 2-day JOURNEY_TO_CAMPUS stage fires landAtCampus via the day-counter fallback
            person.setEduEducationStage(EducationStage.JOURNEY_TO_CAMPUS);
            person.setEduJourneyTime(2);
        }

        // we have this all the way at the bottom as a bit of insurance. when
        // troubleshooting, if the log isn't getting entered, we know something
        // went wrong when enrolling.
        ServiceLogger.eduReEnrolled(person,
              campaign.getLocalDate(),
              person.getEduAcademyName(),
              academy.getQualifications().get(person.getEduCourseIndex()));
        MekHQ.triggerEvent(new PersonChangedEvent(person));
    }

    /**
     * Checks whether {@code person} is currently located at an academy campus, i.e. whether an
     * {@link AcademyCampusLocation} is among their location ancestors.
     *
     * @param person the person to check
     *
     * @return {@code true} if the person is at a campus, otherwise {@code false}
     */
    static boolean isAtAcademyCampus(Person person) {
        for (ILocation cursor = person.getParentLocation(); cursor != null; cursor = cursor.getParentLocation()) {
            if (cursor instanceof AcademyCampusLocation) {
                return true;
            }
        }
        return false;
    }

    /**
     * Queues a re-enrolled local-academy student who has left campus to travel back to it. Students already in transit
     * are left alone; their JOURNEY_TO_CAMPUS stage processing lands them at the campus when their current trip ends.
     *
     * @param campaign the campaign the student belongs to
     * @param person   the re-enrolled student
     */
    private static void queueTravelBackToLocalCampus(Campaign campaign, Person person) {
        if (person.getCurrentLocation() instanceof AbstractMobileLocation) {
            return;
        }

        String campusSystemId = resolveAcademySystemId(campaign, person);
        if (campusSystemId == null) {
            LOGGER.warn("reEnrollPerson: could not resolve the campus system for {}; they will be landed at campus by"
                              + " the journey fallback", person.getFullTitle());
            return;
        }

        AcademyCampusLocation campusLocation = campaign.getCampaignLocationManager()
                                                     .getOrCreateCampusLocation(campaign,
                                                           person.getEduAcademySet(),
                                                           person.getEduAcademyNameInSet(),
                                                           campusSystemId);
        if (campusLocation != null) {
            campaign.getCampaignLocationManager().queueTravel(List.of(person), campusLocation);
        }
    }

    /**
     * Generates a name for a local academy or clan education facility.
     *
     * @param academy The academy to which the person is applying.
     * @param campus  The campus of the academy.
     *
     * @return The generated name.
     */
    public static String generateName(Academy academy, String campus) {
        ResourceBundle resources = ResourceBundle.getBundle(BUNDLE_NAME, MekHQ.getMHQOptions().getLocale());

        if (academy.isPrepSchool()) {
            if (d6(1) <= 3) {
                return campus +
                             ' ' +
                             generateTypeChild(resources) +
                             ' ' +
                             resources.getString("conjoinerOf.text") +
                             ' ' +
                             generateSuffix(resources);
            } else {
                return generateTypeChild(resources) + ' ' + resources.getString("conjoinerOf.text") + ' ' + campus;
            }
        }

        if (d6(1) <= 3) {
            if (academy.isMilitary()) {
                return campus +
                             ' ' +
                             generateMilitaryPrefix(resources) +
                             ' ' +
                             generateTypeAdult(resources) +
                             ' ' +
                             resources.getString("conjoinerOf.text") +
                             ' ' +
                             generateSuffix(resources);
            } else {
                return campus +
                             ' ' +
                             generateTypeAdult(resources) +
                             ' ' +
                             resources.getString("conjoinerOf.text") +
                             ' ' +
                             generateSuffix(resources);
            }
        } else {
            if (academy.isMilitary()) {
                return generateMilitaryPrefix(resources) +
                             ' ' +
                             generateTypeAdult(resources) +
                             ' ' +
                             resources.getString("conjoinerOf.text") +
                             ' ' +
                             campus;
            } else {
                return generateTypeAdult(resources) + ' ' + resources.getString("conjoinerOf.text") + ' ' + campus;
            }
        }
    }

    /**
     * Generates a military academy prefix randomly selected from the resource bundle.
     *
     * @param resources the resource bundle containing the military prefix texts
     *
     * @return a randomly generated military prefix
     *
     * @throws IllegalStateException if an unexpected roll occurs
     */
    private static String generateMilitaryPrefix(ResourceBundle resources) {
        return switch (d6(1)) {
            case 1 -> resources.getString("prefixCombinedArms.text");
            case 2 -> resources.getString("prefixCombinedForces.text");
            case 3 -> resources.getString("prefixMilitary.text");
            case 4 -> resources.getString("prefixWar.text");
            case 5 -> resources.getString("prefixWarFighting.text");
            case 6 -> resources.getString("prefixCombat.text");
            default -> throw new IllegalStateException("Unexpected roll in generateMilitaryPrefix");
        };
    }

    /**
     * This method generates an academy suffix based on a random roll.
     *
     * @param resources The ResourceBundle containing the suffix texts.
     *
     * @return The generated suffix.
     *
     * @throws IllegalStateException if the random roll is unexpected.
     */
    private static String generateSuffix(ResourceBundle resources) {
        return switch (d6(1)) {
            case 1 -> resources.getString("suffixTechnology.text");
            case 2 -> resources.getString("suffixTechnologyAdvanced.text");
            case 3 -> resources.getString("suffixScience.text");
            case 4 -> resources.getString("suffixScienceAdvanced.text");
            case 5 -> resources.getString("suffixStudies.text");
            case 6 -> resources.getString("suffixHigherLearning.text");
            default -> throw new IllegalStateException("Unexpected roll in generateSuffix()");
        };
    }

    /**
     * Generates a random educational institution type from the provided ResourceBundle.
     *
     * @param resources the ResourceBundle containing the localized strings for the educational institution types
     *
     * @return a randomly selected educational institution type
     *
     * @throws IllegalStateException if the generated roll is unexpected
     */
    private static String generateTypeAdult(ResourceBundle resources) {
        return switch (d6(1)) {
            case 1 -> resources.getString("typeAcademy.text");
            case 2 -> resources.getString("typeCollege.text");
            case 3 -> resources.getString("typeInstitute.text");
            case 4 -> resources.getString("typeUniversity.text");
            case 5 -> resources.getString("typePolytechnic.text");
            case 6 -> resources.getString("typeSchool.text");
            default -> throw new IllegalStateException("Unexpected roll in generateTypeAdult");
        };
    }

    /**
     * Generates a random educational institution type from the provided ResourceBundle.
     *
     * @param resources the ResourceBundle containing the localized strings for the educational institution types
     *
     * @return a randomly selected educational institution type
     *
     * @throws IllegalStateException if the generated roll is unexpected
     */
    private static String generateTypeChild(ResourceBundle resources) {
        return switch (d6(1)) {
            case 1 -> resources.getString("typeAcademy.text");
            case 2 -> resources.getString("typePreparatorySchool.text");
            case 3 -> resources.getString("typeInstitute.text");
            case 4 -> resources.getString("typeSchoolBoarding.text");
            case 5 -> resources.getString("typeFinishingSchool.text");
            case 6 -> resources.getString("typeSchool.text");
            default -> throw new IllegalStateException("Unexpected roll in generateTypeChild");
        };
    }

    /**
     * Processes a new day for a person in a campaign.
     *
     * @param campaign  the campaign in which the person is participating
     * @param person    the person for whom the new day is being processed
     * @param ageBypass a flag indicating whether graduation age restrictions should be bypassed
     *
     * @return true if the new day was successfully processed, false otherwise
     */
    public static boolean processNewDay(Campaign campaign, Person person, boolean ageBypass) {
        ResourceBundle resources = ResourceBundle.getBundle(BUNDLE_NAME, MekHQ.getMHQOptions().getLocale());
        Academy academy = getAcademy(person.getEduAcademySet(), person.getEduAcademyNameInSet());

        if (academy == null) {
            LOGGER.debug("Found null academy for {} skipping", person.getFullTitle());
            return false;
        }

        EducationStage educationStage = person.getEduEducationStage();

        // is person in transit to the institution?
        if (educationStage.isJourneyToCampus()) {
            journeyToAcademy(campaign, person);
            return false;
        }

        // is the person on campus and undergoing education
        if (educationStage.isEducation()) {
            return ongoingEducation(campaign, person, academy, ageBypass, resources);
        }

        // if education has concluded and the journey home hasn't started, we begin the
        // journey
        if ((educationStage.isGraduating()) || (educationStage.isDroppingOut())) {
            beginJourneyHome(campaign, person, academy, resources);
            return false;
        }

        // if we reach this point it means Person is already in transit, so we continue
        // their journey
        if (educationStage.isJourneyFromCampus()) {
            processJourneyHome(campaign, person);
            return false;
        }

        LOGGER.error("Failed to process education stage: {}", educationStage);
        return false;
    }

    /**
     * Processes a person's journey to campus.
     *
     * @param campaign  The campaign the person is part of.
     * @param person    The person for whom the journey is being processed.
     */
    private static void journeyToAcademy(Campaign campaign, Person person) {
        PlanetarySystem targetSystem = campaign.getSystemById(person.getEduAcademySystem());
        processJourney(campaign, person, targetSystem,
              () -> landAtCampus(campaign, person, null),
              cl -> landAtCampus(campaign, person, cl));
    }

    private static void landAtCampus(Campaign campaign, Person person,
          @Nullable AbstractMobileLocation travelLocation) {
        // Saves that lost the student's campus and travel data leave nothing in the location tree to land at, so
        // fall back to the academy definition before giving up.
        String systemId = resolveAcademySystemId(campaign, person);
        AcademyCampusLocation campusLocation = (systemId == null)
                                                     ? null
                                                     : campaign.getCampaignLocationManager()
                                                             .getOrCreateCampusLocation(campaign,
                                                                   person.getEduAcademySet(),
                                                                   person.getEduAcademyNameInSet(),
                                                                   systemId);
        if (campusLocation == null) {
            // Throwing here would abort the whole new day, so send this student home instead
            LOGGER.error("Could not resolve a campus for {} (academy='{}', set='{}', system='{}'); returning them "
                               + "to the unit", person.getFullTitle(), person.getEduAcademyNameInSet(),
                  person.getEduAcademySet(), systemId);
            campaign.addReport(PERSONNEL,
                  getFormattedTextAt(BUNDLE_NAME, "campusUnreachable.text", person.getHyperlinkedFullTitle()));
            arriveHome(campaign, person, travelLocation);
            return;
        }

        campaign.addReport(PERSONNEL,
              getFormattedTextAt(BUNDLE_NAME, "arrived.text", person.getHyperlinkedFullTitle()));
        person.setParent(campusLocation.getPersonnel());
        LocationDispatch.removeTravelNode(travelLocation, campaign.getCampaignLocationManager());
        person.setEduEducationStage(EducationStage.EDUCATION);
    }

    /**
     * Processes a person's ongoing education.
     *
     * @param campaign  The campaign the person is part of.
     * @param person    The person for whom the days of education are being processed.
     * @param academy   the academy the person is attending.
     * @param resources The resource bundle containing localized strings.
     *
     * @return The remaining days of education for the person.
     */
    private static boolean ongoingEducation(Campaign campaign, Person person, Academy academy, boolean ageBypass,
          ResourceBundle resources) {
        int daysOfEducation = person.getEduEducationTime();

        if (academy.isPrepSchool()) {
            if ((person.getAge(campaign.getLocalDate()) >= academy.getAgeMax()) || (ageBypass)) {
                graduationPicker(campaign, person, academy, resources);

                person.setEduEducationStage(EducationStage.GRADUATING);

                return true;
            }

            checkForEvents(campaign, person, academy, resources);

            return false;
        } else {
            person.setEduEducationTime(daysOfEducation - 1);

            checkForEvents(campaign, person, academy, resources);

            // we use 2 as that would be the value prior the day's decrement
            if (daysOfEducation < 2) {
                if (graduationPicker(campaign, person, academy, resources)) {
                    return person.getEduEducationStage().isGraduating();
                } else {
                    return false;
                }
            }
        }

        return false;
    }

    /**
     * Checks for any events based on the current date of the campaign.
     *
     * @param campaign  the campaign to check events for
     * @param person    the person involved in the campaign
     * @param academy   the academy related to the campaign
     * @param resources the resource bundle for localized messages
     */
    private static void checkForEvents(Campaign campaign, Person person, Academy academy, ResourceBundle resources) {
        if (campaign.getLocalDate().getDayOfWeek() == DayOfWeek.MONDAY) {
            processNewWeekChecks(campaign, academy, person, resources);
        }

        if (campaign.getLocalDate().getDayOfYear() == 1) {
            processNewYearChecks(campaign, academy, person, resources);
        }
    }

    /**
     * Picks the appropriate graduation method based on the given campaign, person, academy, and resources.
     *
     * @param campaign  the campaign to use for calculations
     * @param person    the person to determine graduation for
     * @param academy   the academy to determine graduation from
     * @param resources the resources to use for graduation
     *
     * @return true, if the person successfully graduates, otherwise, false
     */
    private static boolean graduationPicker(Campaign campaign, Person person, Academy academy,
          ResourceBundle resources) {
        if (academy.isPrepSchool()) {
            graduateChild(campaign, person, academy, resources);
            return true;
        } else {
            return graduateAdult(campaign, person, academy, resources);
        }
    }

    /**
     * Begins the journey for a person to return home from an academy.
     *
     * @param campaign  the current campaign
     * @param person    the person returning from the academy
     * @param academy   the academy being attended
     * @param resources the resource bundle containing localized strings
     */
    private static void beginJourneyHome(Campaign campaign, Person person, Academy academy, ResourceBundle resources) {
        if (academy.isHomeSchool()) {
            IPlace home = findHomeLocation(person, campaign);
            person.setParent(home.getPersonnel());
            person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ACTIVE);
            return;
        }

        if (academy.isLocal()) {
            // Local academy: the campus is a different root location, usually on the same planet as the
            // campaign. Queue the return trip so it dispatches as a GroundTransitLocation next new day (or
            // a jump, if the campaign has since moved off-system). The journey time is retained only for
            // the travel-progress display; arrival is driven by the travel node.
            person.setEduJourneyTime(2);
            person.setEduDaysOfTravel(0);
            campaign.getCampaignLocationManager().queueTravel(List.of(person), findReturnLocation(person, campaign));
            campaign.addReport(PERSONNEL, String.format(resources.getString("returningFromSchool.text"),
                  person.getHyperlinkedFullTitle(), 2));
            person.setEduEducationStage(EducationStage.JOURNEY_FROM_CAMPUS);
            return;
        }

        // Resolve the academy system from the stored id; travel is queued (not dispatched) below, so the person
        // stays in the campus node until the next new day.
        String academySystemId = person.getEduAcademySystem();
        PlanetarySystem academySystem = null;
        if (academySystemId != null) {
            academySystem = campaign.getSystemById(academySystemId);
            if (academySystem == null) {
                LOGGER.error(
                      "beginJourneyHome: could not find academy system '{}' for {} — falling back to campaign location",
                      academySystemId,
                      person.getFullTitle());
            }
        }
        if (academySystem == null) {
            academySystem = campaign.getCurrentSystem();
            if (academySystem == null) {
                LOGGER.error(
                      "beginJourneyHome: campaign current system is also null for {} — travel time calculation may fail",
                      person.getFullTitle());
            }
        }

        IPlace returnLocation = findReturnLocation(person, campaign);
        PlanetarySystem returnSystem = findReturnSystem(returnLocation, campaign);
        campaign.getCampaignLocationManager().queueTravel(List.of(person), returnLocation);

        JumpPath returnPath = LocationUtils.planJumpPath(academySystem, returnSystem, campaign);
        int travelDays = returnPath != null
                               ? LocationUtils.computeJourneyDays(returnPath, campaign.getLocalDate(),
              LocationUtils.computeStartTransit(academySystem, campaign))
                               : max(2, campaign.getSimplifiedTravelTime(academySystem, returnSystem));
        person.setEduJourneyTime(travelDays);
        person.setEduDaysOfTravel(0);

        campaign.addReport(PERSONNEL, String.format(resources.getString("returningFromSchool.text"),
              person.getHyperlinkedFullTitle(), person.getEduJourneyTime()));

        person.setEduEducationStage(EducationStage.JOURNEY_FROM_CAMPUS);
    }

    /**
     * Returns the place a home-schooled student studies at and returns to: the nearest place above them that is not a
     * campus. A player base that has since been deleted no longer counts, so the student goes to the main force.
     */
    private static IPlace findHomeLocation(Person person, Campaign campaign) {
        ILocation current = person.getParentLocation();
        while (current != null) {
            if (current instanceof IPlace place && !(place instanceof AcademyCampusLocation)) {
                if (place instanceof PlayerBase base
                          && !campaign.getCampaignLocationManager().getPlayerBases().contains(base)) {
                    break;
                }
                return place;
            }
            current = current.getParentLocation();
        }
        return campaign.getPlayerForce().getForceDetachment();
    }

    /**
     * Returns the place a student returns to once their education ends: the player base they left from, or the main
     * force when they left from the main force or that base no longer exists.
     */
    private static IPlace findReturnLocation(Person person, Campaign campaign) {
        UUID originBaseId = person.getEduOriginBaseId();
        if (originBaseId != null) {
            PlayerBase originBase = campaign.getCampaignLocationManager().getPlayerBaseById(originBaseId);
            if (originBase != null) {
                return originBase;
            }
        }
        return campaign.getPlayerForce().getForceDetachment();
    }

    /** The planetary system of {@code returnLocation}, or the campaign's when it has none. */
    private static @Nullable PlanetarySystem findReturnSystem(IPlace returnLocation, Campaign campaign) {
        PlanetarySystem returnSystem = returnLocation.getCurrentSystem();
        return returnSystem != null ? returnSystem : campaign.getCurrentSystem();
    }

    /**
     * Processes the journey home for a person.
     *
     * @param campaign the campaign the person is in
     * @param person   the person whose journey home is being processed
     */
    private static void processJourneyHome(Campaign campaign, Person person) {
        PlanetarySystem targetSystem = findReturnSystem(findReturnLocation(person, campaign), campaign);
        processJourney(campaign, person, targetSystem,
              () -> arriveHome(campaign, person, null),
              cl -> arriveHome(campaign, person, cl));
    }

    /**
     * Shared template for both outbound and return academy travel.
     *
     * <p>Each day: increments travel days, recalculates journey time via the simplified estimator
     * (keeping both directions consistent), and drives jump-path correction when the JumpShip has drifted off-course
     * (e.g. the campaign moved while the student was away).</p>
     */
    private static void processJourney(Campaign campaign, Person person,
          @Nullable PlanetarySystem targetSystem,
          Runnable onDayCounterArrival,
          Consumer<AbstractMobileLocation> onTravelArrival) {
        person.incrementEduDaysOfTravel();

        AbstractLocation location = person.getCurrentLocation();

        if (!(location instanceof AbstractMobileLocation travelNode)) {
            // No travel node: dispatch either landed the student directly (already at the campus root) or
            // this is a legacy save. Fall back to the day counter.
            // Local academies are same-system transits; their travel time must not be recalculated from
            // the campaign's current position (which may be on a different planet).
            // An unknown academy system leaves the journey time as-is; landing resolves the campus itself.
            Academy fallbackAcademy = getAcademy(person.getEduAcademySet(), person.getEduAcademyNameInSet());
            PlanetarySystem academySystem = campaign.getSystemById(person.getEduAcademySystem());
            if ((academySystem != null) && (fallbackAcademy == null || !fallbackAcademy.isLocal())) {
                PlanetarySystem homeSystem = findReturnSystem(findReturnLocation(person, campaign), campaign);
                int travelTime = max(2, campaign.getSimplifiedTravelTime(homeSystem, academySystem));
                if (travelTime != person.getEduJourneyTime()) {
                    person.setEduJourneyTime(travelTime);
                }
            }
            if (person.getEduDaysOfTravel() >= person.getEduJourneyTime()) {
                onDayCounterArrival.run();
            }
            return;
        }

        // Interplanetary travel: wait for the JumpShip to reach a planet, correcting the jump path when
        // the campaign has drifted off-course (e.g. it moved while the student was away).
        if (travelNode instanceof CurrentLocation currentLocation) {
            if (!currentLocation.isOnPlanet()) {
                if (isStrandedTravelNode(campaign, currentLocation)) {
                    resumeStrandedJourney(campaign, person, currentLocation, targetSystem, onTravelArrival);
                }
                return;
            }
            if (targetSystem == null) {
                LOGGER.warn("Null target system for person {} during education travel; skipping path correction",
                      person.getFullName());
                return;
            }
            if (!currentLocation.getCurrentSystem().equals(targetSystem)) {
                JumpPath newPath = LocationUtils.planJumpPath(currentLocation.getCurrentSystem(), targetSystem, campaign);
                if (newPath != null) {
                    currentLocation.setJumpPath(newPath);
                    person.setEduJourneyTime(LocationUtils.computeJourneyDays(
                          newPath, campaign.getLocalDate(), currentLocation.getTransitTime()));
                }
                return;
            }
            onTravelArrival.accept(currentLocation);
            return;
        }

        // On-planet overland travel (GroundTransitLocation): no jump path — just wait for arrival.
        if (!travelNode.hasArrived()) {
            return;
        }
        onTravelArrival.accept(travelNode);
    }

    /**
     * Checks whether a student's travel node can never complete on its own: it is still short of the planet but has
     * no jump path, so {@link CurrentLocation#newDay} will never advance its transit. Saves migrated from the legacy
     * day-counter education travel produced such nodes, leaving students stranded indefinitely.
     *
     * <p>The main force's own location is never treated as stranded, since its route belongs to the player.</p>
     */
    private static boolean isStrandedTravelNode(Campaign campaign, CurrentLocation travelNode) {
        if (travelNode == campaign.getPlayerForce().getForceDetachment().getCurrentLocation()) {
            return false;
        }
        JumpPath jumpPath = travelNode.getJumpPath();
        return (jumpPath == null) || jumpPath.isEmpty();
    }

    /**
     * Gives a stranded travel node a route to {@code targetSystem} so the journey resumes: an in-system leg when it
     * is already in the target system, otherwise a planned jump path. When no route exists, the travelers land
     * immediately, matching how dispatch handles destinations without a calculable path.
     */
    private static void resumeStrandedJourney(Campaign campaign, Person person, CurrentLocation travelNode,
          @Nullable PlanetarySystem targetSystem, Consumer<AbstractMobileLocation> onTravelArrival) {
        PlanetarySystem nodeSystem = travelNode.getCurrentSystem();
        if ((targetSystem == null) || (nodeSystem == null)) {
            LOGGER.warn("Stranded education travel for {} has no resolvable system; landing immediately",
                  person.getFullName());
            onTravelArrival.accept(travelNode);
            return;
        }

        JumpPath path;
        int journeyDays;
        if (nodeSystem.equals(targetSystem)) {
            path = LocationUtils.inSystemPath(nodeSystem);
            journeyDays = max(2, (int) Math.ceil(travelNode.getTransitTime()));
        } else {
            path = LocationUtils.planJumpPath(nodeSystem, targetSystem, campaign);
            if (path == null) {
                LOGGER.warn("No route for stranded education travel of {} from {} to {}; landing immediately",
                      person.getFullName(), nodeSystem.getId(), targetSystem.getId());
                onTravelArrival.accept(travelNode);
                return;
            }
            journeyDays = LocationUtils.computeJourneyDays(path, campaign.getLocalDate(),
                  travelNode.getTransitTime());
        }

        LOGGER.info("Resuming stranded education travel for {} toward {}", person.getFullName(),
              targetSystem.getId());
        travelNode.setJumpPath(path);
        person.setEduJourneyTime(journeyDays);
        person.setEduDaysOfTravel(0);
    }

    private static void arriveHome(Campaign campaign, Person person,
          @Nullable AbstractMobileLocation returnLocation) {
        LocalPersonnel arrivingAtPersonnel = findReturnLocation(person, campaign).getPersonnel();
        // changing the student's status reactivates and clears their tag-alongs, so capture them first
        List<UUID> tagAlongs = new ArrayList<>(person.getEduTagAlongs());
        person.setParent(arrivingAtPersonnel);
        person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ACTIVE);

        for (UUID tagAlong : tagAlongs) {
            Person companion = campaign.getPlayerForce().getHumanResources().getPerson(tagAlong);
            if (companion != null) {
                companion.setParent(arrivingAtPersonnel);
            }
        }

        LocationDispatch.removeTravelNode(returnLocation, campaign.getCampaignLocationManager());
    }

    /**
     * Retrieves an Academy object based on the provided parameters.
     *
     * @param academySetName   The academy set name to match.
     * @param academyNameInSet The academy name in the set to match.
     *
     * @return The Academy that matches the provided parameters or null if no match is found.
     */
    public static @Nullable Academy getAcademy(String academySetName, String academyNameInSet) {

        List<String> setNames = AcademyFactory.getInstance().getAllSetNames();

        return setNames.stream()
                     .filter(set -> set.equals(academySetName))
                     .map(set -> AcademyFactory.getInstance().getAllAcademiesForSet(set))
                     .flatMap(Collection::stream)
                     .filter(academy -> academy.getName().equals(academyNameInSet))
                     .findFirst()
                     .orElse(null);
    }

    /**
     * Resolves the planetary system ID for a person's academy attendance.
     *
     * <p>Tries the location-tree-aware {@link Person#getEduAcademySystem()} first (works when the person is already
     * under an {@link AcademyCampusLocation}, or when the transient fallback system was populated). Otherwise falls
     * back to the academy's first location system for non-local academies, the campaign's current system for local
     * academies, and finally to parsing the system name from the trailing {@code (SystemName)} in
     * {@code eduAcademyName}, which is the format written by enrollment for non-local, non-homeschool academies.</p>
     *
     * @param campaign the campaign the person belongs to
     * @param person   the student whose academy system is being resolved
     *
     * @return the academy system ID, or {@code null} if none of the sources yields one
     */
    public static @Nullable String resolveAcademySystemId(Campaign campaign, Person person) {
        String systemId = person.getEduAcademySystem();
        if (systemId != null) {
            return systemId;
        }
        String academyName = person.getEduAcademyName();
        if (academyName == null || academyName.isBlank()) {
            return null;
        }
        Academy academy = getAcademy(person.getEduAcademySet(), person.getEduAcademyNameInSet());
        if ((academy != null) &&
                  !(academy.isLocal() || academy.isHomeSchool()) &&
                  !academy.getLocationSystems().isEmpty()) {

            systemId = academy.getLocationSystems().getFirst();
            if (academy.getLocationSystems().size() == 1) {
                LOGGER.warn("Could not resolve Academy System ID for person {}. Returning only location for " +
                                  "non-homeschool, non-local academy: {}", person, systemId);
            } else {
                LOGGER.warn("Could not resolve Academy System ID for person {} for non-homeschool, " +
                                  "non-local academy with multiple locations, returning first : {}", person, systemId);
            }
            return systemId;

        }

        // Local academy names are generated around the id of the system the campus sits in (see generateName), so
        // recover the system from the name before resorting to the campaign's location, which is wrong whenever the
        // campaign has moved since enrollment.
        if (academy != null && academy.isLocal()) {
            systemId = findSystemIdInLocalAcademyName(campaign, academyName);
            if (systemId != null) {
                LOGGER.info("Resolved Academy System ID for person {} from local academy name '{}': {}",
                      person, academyName, systemId);
                return systemId;
            }
        }

        if (academy != null && campaign.getCurrentSystem() != null) {
            systemId = campaign.getCurrentSystem().getId();
            LOGGER.warn("Could not resolve Academy System ID for person {}. for homeschool, " +
                              "or local academy returning campaign's location : {}", person, systemId);
            return systemId;
        }

        // This is bad if we reach here. This resolution attempt will fail for academy's at systems with parenthesis
        // in the name. But if we've reached here we've run out of other options for getting the academy's location
        // and have to guess based on the limited information we have.
        LOGGER.warn("Could not resolve Academy System ID for person: {}. Guessing based on Academy name.",
              person);
        int lastOpen = academyName.lastIndexOf('(');
        int lastClose = academyName.lastIndexOf(')');
        if (lastOpen < 0 || lastClose <= lastOpen) {
            return null;
        }
        String systemName = academyName.substring(lastOpen + 1, lastClose).trim();
        PlanetarySystem system = campaign.getSystemByName(systemName);
        return system != null ? system.getId() : null;
    }

    /**
     * Finds the planetary system a local academy's generated name was built around. {@link #generateName} always places
     * the campus system id at the very start or very end of the name, separated by a space.
     *
     * @param campaign    the campaign whose systems are searched
     * @param academyName the generated local academy name, e.g. "Kafr Silim University of Higher Learning"
     *
     * @return the id of the matching system, preferring the longest match, or {@code null} if no system matches
     */
    static @Nullable String findSystemIdInLocalAcademyName(Campaign campaign, String academyName) {
        String matchedSystemId = null;
        for (PlanetarySystem system : campaign.getSystems()) {
            String candidateSystemId = system.getId();
            if (candidateSystemId == null || candidateSystemId.isBlank()) {
                continue;
            }
            boolean isNameMatch = academyName.startsWith(candidateSystemId + ' ')
                                        || academyName.endsWith(' ' + candidateSystemId);
            if (isNameMatch && (matchedSystemId == null || candidateSystemId.length() > matchedSystemId.length())) {
                matchedSystemId = candidateSystemId;
            }
        }
        return matchedSystemId;
    }

    /**
     * Checks whether the system hosting a student's local academy campus is still populated. The campus system is
     * taken from the location tree, then from the generated academy name, and only as a last resort from the
     * campaign's current location.
     *
     * @param campaign the campaign the student belongs to
     * @param person   the student enrolled at a local academy
     *
     * @return {@code true} if the campus system has a population greater than zero
     */
    public static boolean isLocalCampusSystemPopulated(Campaign campaign, Person person) {
        String campusSystemId = person.getEduAcademySystem();
        if (campusSystemId == null && person.getEduAcademyName() != null) {
            campusSystemId = findSystemIdInLocalAcademyName(campaign, person.getEduAcademyName());
        }

        PlanetarySystem campusSystem = (campusSystemId == null) ? null : campaign.getSystemById(campusSystemId);
        if (campusSystem == null) {
            campusSystem = campaign.getCurrentSystem();
        }
        return (campusSystem != null) && (campusSystem.getPopulation(campaign.getLocalDate()) > 0);
    }

    /**
     * Processes the new week checks for a specific person in a campaign.
     *
     * @param campaign  The campaign in which the person is participating.
     * @param academy   The academy where the person is receiving education.
     * @param person    The person whose new week checks need to be processed.
     * @param resources The resource bundle used for localized strings.
     */
    private static void processNewWeekChecks(Campaign campaign, Academy academy, Person person,
          ResourceBundle resources) {
        if (!academy.isHomeSchool()) {
            // has the system been depopulated? Nominally similar to destruction, but here
            // we use actual system data, so it's more dynamic.
            PlanetarySystem academySystem = campaign.getSystemById(person.getEduAcademySystem());
            if (academySystem != null && academySystem.getPopulation(campaign.getLocalDate()) == 0) {
                if (checkForAcademyDestruction(campaign, academy, person, resources)) {
                    return;
                }
            }

            // is the academy faction at war with person faction, or the campaign faction?
            if (checkForAcademyFactionConflict(campaign, academy, person, resources)) {
                return;
            }
        }

        // does person want to drop out?
        // We don't process the dropout events for very young children.
        if (person.getAge(campaign.getLocalDate()) > 6) {
            if (checkForDropout(campaign, academy, person, resources)) {
                return;
            }
        }

        // was there a training accident?
        checkForTrainingAccidents(campaign, academy, person, resources);
    }

    /**
     * Processes the new year checks for a specific person in a campaign.
     *
     * @param campaign  The campaign in which the person is participating.
     * @param academy   The academy where the person is receiving education.
     * @param person    The person whose new month checks need to be processed.
     * @param resources The resource bundle used for localized strings.
     */
    private static void processNewYearChecks(Campaign campaign, Academy academy, Person person,
          ResourceBundle resources) {
        if (academy.isHomeSchool()) {
            return;
        }

        // It's unlikely we'll ever get canonical destruction or closure dates for all
        // the academies,
        // so no need to check these more than once a year
        if (campaign.getLocalDate().getDayOfYear() == 1) {
            // time to check whether the academy is still standing.
            if (checkForAcademyDestruction(campaign, academy, person, resources)) {
                return;
            }

            // is the academy still open?
            checkForAcademyClosure(campaign, academy, person, resources);
        }
    }

    /**
     * Checks for training accidents for a person in a campaign.
     *
     * @param campaign  the campaign the person is part of
     * @param academy   the academy the person belongs to
     * @param person    the person to check for training accidents
     * @param resources the resource bundle for getting localized strings
     */
    private static void checkForTrainingAccidents(Campaign campaign, Academy academy, Person person,
          ResourceBundle resources) {
        int bloodmarkSeverity = person.getBloodmark();
        double bloodmarkDivisor = bloodmarkSeverity + 1;

        int accidentDieSize = campaign.getCampaignOptions().get(CampaignOption.MILITARY_ACADEMY_ACCIDENTS);
        accidentDieSize = (int) round(accidentDieSize / bloodmarkDivisor);

        if (academy.isMilitary() || bloodmarkSeverity != 0) {
            int roll;

            if (accidentDieSize > 1) {
                roll = randomInt(accidentDieSize);

                if (academy.isHomeSchool()) {
                    int secondRoll = randomInt(accidentDieSize);

                    if (secondRoll < roll) {
                        roll = secondRoll;
                    }
                }
            } else {
                roll = -1;
            }

            if (roll == 0) {
                if ((!person.isChild(campaign.getLocalDate())) || (campaign.getCampaignOptions().get(CampaignOption.ALL_AGES))) {
                    if (d6(2) >= 5) {
                        processTrainingInjury(campaign, academy, person, resources);
                    } else {
                        String resultString = String.format(resources.getString("eventTrainingAccidentKilled.text"),
                              spanOpeningWithCustomColor(getWarningColor()),
                              CLOSING_SPAN_TAG);

                        String reportMessage = String.format(resources.getString("eventTrainingAccident.text"),
                              person.getHyperlinkedFullTitle(),
                              resultString);

                        if (bloodmarkSeverity != 0) {
                            reportMessage += ' ' + resources.getString("eventTrainingAccidentSuspicious.text");
                        }

                        person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ACCIDENTAL);

                        if (person.getStatus().isDead()) {
                            campaign.addReport(PERSONNEL, reportMessage);
                        }
                    }
                } else {
                    processTrainingInjury(campaign, academy, person, resources);
                }
            }
        }
    }

    /**
     * Processes a training injury for a student
     *
     * @param campaign  the campaign in which the training injury occurred
     * @param academy   the academy where the person is training
     * @param person    the person who suffered the training injury
     * @param resources the ResourceBundle for localized strings
     */
    private static void processTrainingInjury(Campaign campaign, Academy academy, Person person,
          ResourceBundle resources) {
        int roll = d6(3);

        String resultString = String.format(resources.getString("eventTrainingAccidentWounded.text"),
              spanOpeningWithCustomColor(getWarningColor()),
              CLOSING_SPAN_TAG,
              roll);

        String reportMessage = String.format(resources.getString("eventTrainingAccident.text"),
              person.getHyperlinkedFullTitle(),
              resultString);

        if (person.getBloodmark() != 0) {
            reportMessage += ' ' + resources.getString("eventTrainingAccidentSuspicious.text");
        }

        campaign.addReport(PERSONNEL, reportMessage);

        if (!academy.isPrepSchool()) {
            person.setEduEducationTime(person.getEduEducationTime() + roll);
        }
    }

    /**
     * Checks if a person should drop out of an education campaign based on their characteristics and chance factors.
     *
     * @param campaign  The campaign the person is enrolled in.
     * @param academy   The academy the person is attending.
     * @param person    The person being evaluated.
     * @param resources The resource bundle containing localization strings.
     *
     * @return true if the person should drop out, false otherwise.
     */
    private static boolean checkForDropout(Campaign campaign, Academy academy, Person person,
          ResourceBundle resources) {
        int roll;
        int diceSize;

        int adultDiceSize = campaign.getCampaignOptions().get(CampaignOption.ADULT_DROPOUT_CHANCE);
        int childDiceSize = campaign.getCampaignOptions().get(CampaignOption.CHILDREN_DROPOUT_CHANCE);

        // Under 18s don't generally have the same capacity for self-determination as 18+
        // characters, so we treat them as children - even though at 16 they can take Roles.
        if (person.isChild(campaign.getLocalDate(), true)) {
            if (childDiceSize > 1) {
                roll = randomInt(childDiceSize);
            } else {
                roll = -1;
            }

            diceSize = childDiceSize;
        } else {
            if (adultDiceSize > 1) {
                roll = randomInt(adultDiceSize);
            } else {
                roll = -1;
            }

            diceSize = adultDiceSize;
        }

        if (diceSize > 0) {
            if ((diceSize == 1) || (roll == 0)) {
                // we add this limiter to avoid a bad play experience when someone drops out in
                // the final stretch
                if (person.getEduEducationTime() >= 10) {
                    if (academy.isReeducationCamp()) {
                        person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.MISSING);
                    } else {
                        reportDropOut(campaign, person, academy, resources);

                        ServiceLogger.eduFailed(person,
                              campaign.getLocalDate(),
                              person.getEduAcademyName(),
                              academy.getQualifications().get(person.getEduCourseIndex()));
                        person.setEduEducationStage(EducationStage.DROPPING_OUT);
                        addFacultyXp(campaign, person, academy, 0);
                    }
                } else {
                    String reportMessage = String.format(resources.getString("dropOutRejected.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(getWarningColor()),
                          CLOSING_SPAN_TAG);

                    campaign.addReport(PERSONNEL, reportMessage);
                }

                return true;
            } else if ((roll < (diceSize / 20)) && (!academy.isPrepSchool())) {
                // might as well scare the player
                String reportMessage = String.format(resources.getString("dropOutRejected.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(getWarningColor()),
                      CLOSING_SPAN_TAG);

                campaign.addReport(PERSONNEL, reportMessage);
                return true;
            }
        }
        return false;
    }

    /**
     * This method processes a forced drop out for a person.
     *
     * @param campaign the campaign to add the drop-out report to
     * @param person   the person who is forced to drop out
     * @param academy  the academy where the person was studying
     */
    public static void processForcedDropOut(Campaign campaign, Person person, Academy academy) {
        ResourceBundle resources = ResourceBundle.getBundle(BUNDLE_NAME, MekHQ.getMHQOptions().getLocale());

        reportDropOut(campaign, person, academy, resources);

        ServiceLogger.eduFailed(person,
              campaign.getLocalDate(),
              person.getEduAcademyName(),
              academy.getQualifications().get(person.getEduCourseIndex()));
        person.setEduEducationStage(EducationStage.DROPPING_OUT);

        addFacultyXp(campaign, person, academy, 0);
    }

    /**
     * Generates a dropout report and adds it to the campaign's reports.
     *
     * @param campaign  the campaign object to add the report to
     * @param person    the person object representing the dropout
     * @param academy   the academy object the person initially enrolled in
     * @param resources the resource bundle containing localized strings
     */
    private static void reportDropOut(Campaign campaign, Person person, Academy academy, ResourceBundle resources) {
        String personTitle = person.getHyperlinkedFullTitle();
        String negativeHexColor = ReportingUtilities.getNegativeColor();

        String reportText = academy.isHomeSchool() ? "dropOutHomeSchooled.text" : "dropOut.text";

        String coloredOpen = String.format("<span color='%s'>", negativeHexColor);

        String report = String.format(resources.getString(reportText), personTitle, coloredOpen, CLOSING_SPAN_TAG);

        campaign.addReport(PERSONNEL, report);
    }

    /**
     * Checks for a conflict between the academy faction and the person's faction
     *
     * @param campaign  the campaign in which the conflict is being checked
     * @param academy   the academy for which the conflict is being checked
     * @param person    the person whose faction is being tested for conflict
     * @param resources the resource bundle for localized strings
     *
     * @return true if a faction conflict is found and resolved, false otherwise
     */
    private static boolean checkForAcademyFactionConflict(Campaign campaign, Academy academy, Person person,
          ResourceBundle resources) {
        if (academy.isFactionConflict(campaign, person)) {
            String reportMessage = String.format(resources.getString("eventWarExpelled.text"),
                  person.getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                  CLOSING_SPAN_TAG);

            campaign.addReport(PERSONNEL, reportMessage);

            person.setEduEducationStage(EducationStage.DROPPING_OUT);

            return true;
        }
        return false;
    }

    /**
     * Checks if an academy has been closed.
     *
     * @param campaign  the campaign the academy is in
     * @param academy   the academy being checked for closure
     * @param person    the person enrolled in the academy
     * @param resources the resource bundle for localization.
     */
    private static void checkForAcademyClosure(Campaign campaign, Academy academy, Person person,
          ResourceBundle resources) {
        if (campaign.getLocalDate().getYear() >= academy.getClosureYear()) {
            String reportMessage = String.format(resources.getString("eventClosure.text"),
                  person.getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                  CLOSING_SPAN_TAG);

            campaign.addReport(PERSONNEL, reportMessage);
            person.setEduEducationStage(EducationStage.DROPPING_OUT);
        }
    }

    /**
     * Checks if an academy has been destroyed.
     *
     * @param campaign  the campaign the academy is in
     * @param academy   the academy being checked for destruction
     * @param person    the person enrolled in the academy
     * @param resources the resource bundle containing localized text
     *
     * @return true if the academy has been destroyed, false otherwise
     */
    private static boolean checkForAcademyDestruction(Campaign campaign, Academy academy, Person person,
          ResourceBundle resources) {
        // we assume that if the system's population has been depleted, the academy has
        // been destroyed too.
        PlanetarySystem academySystem = campaign.getSystemById(person.getEduAcademySystem());
        if ((campaign.getLocalDate().getYear() >= academy.getDestructionYear()) ||
                  (academySystem != null && academySystem.getPopulation(campaign.getLocalDate()) == 0)) {

            // We use the 'use18' clause here because we don't want to upset players by having
            // children killed when their academy is attacked unless the player has explicitly
            // opted in. While players can assign 16-year-olds to combat roles and have them killed
            // there, that doesn't have the same connotations.
            if ((!person.isChild(campaign.getLocalDate(), true)) || (campaign.getCampaignOptions().get(CampaignOption.ALL_AGES))) {
                if (d6(2) >= 5) {
                    String reportMessage = String.format(resources.getString("eventDestruction.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                          CLOSING_SPAN_TAG,
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                    campaign.addReport(PERSONNEL, reportMessage);

                    person.setEduEducationStage(EducationStage.DROPPING_OUT);
                } else {
                    String reportMessage = String.format(resources.getString("eventDestructionKilled.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                          CLOSING_SPAN_TAG,
                          spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                          CLOSING_SPAN_TAG);

                    campaign.addReport(PERSONNEL, reportMessage);

                    person.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.MISSING);
                }
            } else {
                String reportMessage = String.format(resources.getString("eventDestruction.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                      CLOSING_SPAN_TAG,
                      spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                      CLOSING_SPAN_TAG);

                campaign.addReport(PERSONNEL, reportMessage);

                person.setEduEducationStage(EducationStage.DROPPING_OUT);
            }
            return true;
        }

        return false;
    }

    /**
     * Checks if a person graduates from an academy as an adult.
     *
     * @param campaign  the campaign in which the graduation occurs
     * @param person    the person who is graduating
     * @param academy   the academy from which the person is graduating
     * @param resources the ResourceBundle containing localized messages
     *
     * @return true if the person completed their education, false otherwise
     */
    private static boolean graduateAdult(Campaign campaign, Person person, Academy academy, ResourceBundle resources) {
        int reasoningModifier = campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_TALENT) ?
                                      person.getReasoning().getReasoningScore() :
                                      0;
        int graduationRoll = getAdultGraduationRoll(randomInt(100), randomInt(100), academy.isHomeSchool(),
              reasoningModifier);
        int roll;

        // qualification failed
        if (graduationRoll < 5) {
            String reportMessage;
            if (academy.isHomeSchool()) {
                reportMessage = String.format(resources.getString("graduatedFailedHomeSchooled.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                      CLOSING_SPAN_TAG);

            } else {
                reportMessage = String.format(resources.getString("graduatedFailed.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor()),
                      CLOSING_SPAN_TAG);

            }
            campaign.addReport(PERSONNEL, reportMessage);

            ServiceLogger.eduFailed(person,
                  campaign.getLocalDate(),
                  person.getEduAcademyName(),
                  academy.getQualifications().get(person.getEduCourseIndex()));

            improveSkills(campaign, person, academy, false);
            addFacultyXp(campaign, person, academy, 0);

            person.setEduEducationStage(EducationStage.DROPPING_OUT);

            return true;
        }

        // class resits required
        if (graduationRoll < 20) {
            roll = d6(3);

            String reportMessage = String.format(resources.getString("graduatedClassNeeded.text"),
                  person.getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(getWarningColor()),
                  CLOSING_SPAN_TAG,
                  roll);

            campaign.addReport(PERSONNEL, reportMessage);

            person.setEduEducationTime(roll);

            return false;
        }

        if (graduationRoll >= 99) {
            if (d6(1) >= 5) {
                String reportMessage;
                if (academy.isHomeSchool()) {
                    reportMessage = String.format(resources.getString("graduatedHomeSchooled.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                } else {
                    reportMessage = String.format(resources.getString("graduatedTop.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG,
                          ' ' + resources.getString(graduationEventPicker()),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                }
                campaign.addReport(PERSONNEL, reportMessage);
            } else {
                String reportMessage;
                if (academy.isHomeSchool()) {
                    reportMessage = String.format(resources.getString("graduatedHomeSchooled.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                } else {
                    reportMessage = String.format(resources.getString("graduatedTop.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG,
                          "",
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                }
                campaign.addReport(PERSONNEL, reportMessage);
            }

            ServiceLogger.eduGraduatedPlus(person,
                  campaign.getLocalDate(),
                  resources.getString("graduatedTopLog.text"),
                  person.getEduAcademyName(),
                  academy.getQualifications().get(person.getEduCourseIndex()));

            processGraduation(campaign, person, academy, 2, true, resources);

            person.setEduEducationStage(EducationStage.GRADUATING);

            person.changeLoyalty(academy.getDurationDays() / 300);

            return true;
        }

        // graduated with honors
        if (graduationRoll >= 90) {
            if (d6(1) >= 5) {

                String reportMessage;
                if (academy.isHomeSchool()) {
                    reportMessage = String.format(resources.getString("graduatedHomeSchooled.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                } else {
                    reportMessage = String.format(resources.getString("graduatedHonors.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG,
                          ' ' + resources.getString(graduationEventPicker()),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                }
                campaign.addReport(PERSONNEL, reportMessage);
            } else {
                String reportMessage;
                if (academy.isHomeSchool()) {
                    reportMessage = String.format(resources.getString("graduatedHomeSchooled.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                } else {
                    reportMessage = String.format(resources.getString("graduatedHonors.text"),
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG,
                          "",
                          spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                          CLOSING_SPAN_TAG);

                }
                campaign.addReport(PERSONNEL, reportMessage);
            }

            ServiceLogger.eduGraduatedPlus(person,
                  campaign.getLocalDate(),
                  resources.getString("graduatedHonorsLog.text"),
                  person.getEduAcademyName(),
                  academy.getQualifications().get(person.getEduCourseIndex()));

            processGraduation(campaign, person, academy, 1, true, resources);

            person.setEduEducationStage(EducationStage.GRADUATING);

            person.changeLoyalty(academy.getDurationDays() / 300);

            return true;
        }

        // default graduation
        if (d6(1) >= 5) {
            String reportMessage;
            if (academy.isHomeSchool()) {
                reportMessage = String.format(resources.getString("graduatedHomeSchooled.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                      CLOSING_SPAN_TAG);

            } else {
                reportMessage = String.format(resources.getString("graduated.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                      CLOSING_SPAN_TAG,
                      ' ' + resources.getString(graduationEventPicker()));

            }
            campaign.addReport(PERSONNEL, reportMessage);
        } else {
            String reportMessage;
            if (academy.isHomeSchool()) {
                reportMessage = String.format(resources.getString("graduatedHomeSchooled.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                      CLOSING_SPAN_TAG);

            } else {
                reportMessage = String.format(resources.getString("graduated.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                      CLOSING_SPAN_TAG,
                      "");

            }
            campaign.addReport(PERSONNEL, reportMessage);
        }

        ServiceLogger.eduGraduated(person,
              campaign.getLocalDate(),
              person.getEduAcademyName(),
              academy.getQualifications().get(person.getEduCourseIndex()));

        processGraduation(campaign, person, academy, 0, true, resources);

        person.setEduEducationStage(EducationStage.GRADUATING);

        person.changeLoyalty(academy.getDurationDays() / 300);

        return true;
    }

    /**
     * This method generates a report for individuals who have completed either a Master's or Doctorate degree.
     *
     * @param campaign  the campaign to add the report to
     * @param person    the person who completed the degree
     * @param education the education level taught by the academy
     * @param resources the resource bundle containing localized strings
     */
    private static void reportMastersOrDoctorateGain(Campaign campaign, Person person, Academy academy, int education,
          ResourceBundle resources) {
        EducationLevel educationLevel = EducationLevel.fromLevel(education);

        String qualification = academy.getQualifications().get(person.getEduCourseIndex());
        String personName = person.getHyperlinkedFullTitle();

        if (educationLevel.isPostGraduate()) {
            ServiceLogger.eduGraduatedMasters(person,
                  campaign.getLocalDate(),
                  person.getEduAcademyName(),
                  qualification);

            generatePostGradGraduationReport(campaign,
                  personName,
                  resources.getString("graduatedMasters.text"),
                  qualification,
                  resources);

        } else if (educationLevel.isDoctorate()) {
            ServiceLogger.eduGraduatedDoctorate(person,
                  campaign.getLocalDate(),
                  person.getEduAcademyName(),
                  qualification);

            person.setPreNominal("Dr");

            generatePostGradGraduationReport(campaign,
                  personName,
                  resources.getString("graduatedDoctorate.text"),
                  qualification,
                  resources);
        }
    }

    /**
     * Generates a post-graduate graduation report and publishes it to the daily report.
     *
     * @param campaign       The campaign to which the report will be added.
     * @param personName     The person's name (normally hyperlinked full title)
     * @param graduationText The text to be included in the graduation report.
     * @param qualification  The qualification just completed
     */
    private static void generatePostGradGraduationReport(Campaign campaign, String personName, String graduationText,
          String qualification, ResourceBundle resources) {
        campaign.addReport(PERSONNEL, String.format(resources.getString("graduatedPostGradReport.text"),
              personName,
              spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
              graduationText,
              CLOSING_SPAN_TAG,
              qualification));
    }

    /**
     * Graduates a child from a Prep School.
     *
     * @param campaign the campaign the person belongs to
     * @param person   the person being graduated
     * @param academy  the Prep School from which the person is being graduated
     */
    private static void graduateChild(Campaign campaign, Person person, Academy academy, ResourceBundle resources) {
        int graduationRoll = randomInt(100);

        if (academy.isHomeSchool()) {
            int secondRoll = randomInt(100);

            if (secondRoll < graduationRoll) {
                graduationRoll = secondRoll;
            }
        }

        if (campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_TALENT)) {
            graduationRoll += person.getReasoning().ordinal() - 12;
        }

        // We don't process the granularity of graduation events for very young children.
        if (person.getAge(campaign.getLocalDate()) <= 6) {
            graduationRoll = 30;
        }

        // A child who only barely graduates learns one level less, as an adult who fails to graduate does
        boolean isFullGraduation = graduationRoll >= 30;

        if (!isFullGraduation) {
            String reportMessage;
            if (academy.isHomeSchool()) {
                reportMessage = String.format(resources.getString("graduatedBarelyHomeSchooled.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(getWarningColor()),
                      CLOSING_SPAN_TAG);

            } else {
                reportMessage = String.format(resources.getString("graduatedBarely.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(getWarningColor()),
                      CLOSING_SPAN_TAG);

            }
            campaign.addReport(PERSONNEL, reportMessage);
        } else {
            String reportMessage;
            if (academy.isHomeSchool()) {
                reportMessage = String.format(resources.getString("graduatedHomeSchooled.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                      CLOSING_SPAN_TAG);

            } else {
                reportMessage = String.format(resources.getString("graduatedChild.text"),
                      person.getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(ReportingUtilities.getPositiveColor()),
                      CLOSING_SPAN_TAG);

            }
            campaign.addReport(PERSONNEL, reportMessage);
        }

        ServiceLogger.eduGraduated(person,
              campaign.getLocalDate(),
              person.getEduAcademyName(),
              academy.getQualifications().get(person.getEduCourseIndex()));

        processGraduation(campaign, person, academy, 0, isFullGraduation, resources);
    }

    /**
     * Adjusts the loyalty of a person based on a random roll. If the roll is 1, the loyalty is decreased by 1. If the
     * roll is 4 or greater, the loyalty is increased by 1.
     *
     * @param person the person whose loyalty is to be adjusted
     */
    private static void adjustLoyalty(Person person) {
        int roll = d6(1);

        if (roll == 1) {
            person.setLoyalty(person.getBaseLoyalty() - 1);
        } else if (roll >= 4) {
            person.setLoyalty(person.getBaseLoyalty() + 1);
        }
    }

    /**
     * Graduates a person from an academy and potentially applies a skill bonus.
     *
     * @param campaign   the campaign associated with the person's education
     * @param person     the person who is graduating with a bonus
     * @param academy    the academy from which the person is graduating
     * @param bonusCount       the number of bonuses to be added
     * @param isFullGraduation {@code false} if the person only barely graduated, so learns one level less
     * @param resources        the resource bundle for retrieving localized messages
     */
    private static void processGraduation(Campaign campaign, Person person, Academy academy, Integer bonusCount,
          boolean isFullGraduation, ResourceBundle resources) {
        improveSkills(campaign, person, academy, isFullGraduation);

        addFacultyXp(campaign, person, academy, bonusCount);

        if ((campaign.getCampaignOptions().get(CampaignOption.ENABLE_BONUSES)) && (bonusCount > 0)) {
            addBonus(campaign, person, academy, bonusCount, resources);
        }

        int educationLevel = academy.getEducationLevel(person);

        if (person.getEduHighestEducation().getLevel() < educationLevel) {
            person.setEduHighestEducation(EducationLevel.fromLevel(educationLevel));
        }

        if (academy.isReeducationCamp()) {
            Faction campaignFaction = campaign.getPlayerForce().getFaction();
            boolean isUseReeducationChangesFaction = campaign.getCampaignOptions().get(CampaignOption.USE_REEDUCATION_CAMPS);

            if (isUseReeducationChangesFaction) {
                boolean factionChangeBlocked = isFactionChangeBlocked(person, campaignFaction);
                if (factionChangeBlocked) {
                    campaign.addReport(PERSONNEL, getFormattedTextAt(BUNDLE_NAME,
                          "inForLife.text",
                          person.getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(getWarningColor()),
                          CLOSING_SPAN_TAG));
                    person.changeLoyalty(-1);

                    MekHQ.triggerEvent(new PersonChangedEvent(person));
                    return;
                } else {
                    person.setOriginFaction(campaignFaction);
                }
            }

            // brainwashed personnel should have higher than average loyalty, so they roll
            // 4d6 and drop the lowest roll
            List<Integer> rolls = new ArrayList<>();

            for (int roll = 0; roll < 4; roll++) {
                rolls.add(d6(1));
            }

            Collections.sort(rolls);

            person.setLoyalty(rolls.get(1) + rolls.get(2) + rolls.get(3));

            MekHQ.triggerEvent(new PersonChangedEvent(person));
        } else {
            adjustLoyalty(person);
        }

        if (!academy.isMilitary()) {
            reportMastersOrDoctorateGain(campaign, person, academy, educationLevel, resources);
        }
    }

    /**
     * Determines whether the given {@link Person} is prevented from changing factions based on their psychological
     * traits, flaws, and faction-specific compulsions.
     *
     * <p>The method evaluates two categories of restrictions:</p>
     * <p><b>1. General faction-change blockers:</b> These are traits and flaws that always prohibit a faction change,
     * regardless of the target faction. Examples include lifelong loyalty, faction pride, or compulsive hatred/dislike
     * of other factions. If the person possesses any of these options, faction change is immediately considered
     * blocked.</p>
     *
     * <p><b>2. Target-faction-specific blockers:</b> Additional compulsions prevent a faction change only when the
     * destination faction matches certain categories:</p>
     * <ul>
     *     <li>{@code COMPULSION_INNER_SPHERE_HATE}: blocks change if the campaign faction is Inner Sphere (i.e., not
     *     Clan).</li>
     *     <li>{@code COMPULSION_CLAN_HATE}: blocks change if the campaign faction is Clan.</li>
     *     <li>{@code COMPULSION_MERCENARY_HATE}: blocks change if the campaign faction is Mercenary.</li>
     *     <li>{@code COMPULSION_PIRATE_HATE}: blocks change if the campaign faction is Pirate.</li>
     * </ul>
     *
     * <p>If any of the above conditions apply, the method returns {@code true}; otherwise, it returns {@code false}.</p>
     *
     * @param person          the {@link Person} whose faction-change eligibility is being evaluated
     * @param campaignFaction the destination {@link Faction} for which eligibility is being checked
     *
     * @return {@code true} if the person is blocked from changing to the specified faction; {@code false} otherwise
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static boolean isFactionChangeBlocked(Person person, Faction campaignFaction) {
        List<String> generalFactionChangeBlockers = List.of(FLAW_IN_FOR_LIFE,
              COMPULSION_FACTION_PRIDE,
              COMPULSION_OTHER_FACTION_DISLIKE,
              COMPULSION_FACTION_LOYALTY,
              COMPULSION_OTHER_FACTION_HATE);
        PersonnelOptions options = person.getOptions();
        for (String factionChangeBlocker : generalFactionChangeBlockers) {
            if (options.booleanOption(factionChangeBlocker)) {
                return true;
            }
        }

        if (options.booleanOption(COMPULSION_INNER_SPHERE_HATE) && !campaignFaction.isClan()) {
            return true;
        }

        if (options.booleanOption(COMPULSION_CLAN_HATE) && campaignFaction.isClan()) {
            return true;
        }

        if (options.booleanOption(COMPULSION_MERCENARY_HATE) && campaignFaction.isMercenary()) {
            return true;
        }

        return options.booleanOption(COMPULSION_PIRATE_HATE) && campaignFaction.isPirate();
    }

    /**
     * Improves the skills of a given person based on the curriculum of the course they are attending.
     *
     * @param person       The Person whose skills are being improved.
     * @param academy      The academy the person is attending.
     * @param isGraduating A boolean value indicating whether the person is graduating from the academy or not.
     */
    private static void improveSkills(Campaign campaign, Person person, Academy academy, Boolean isGraduating) {
        String[] curriculum = Arrays.stream(academy.getCurriculums().get(person.getEduCourseIndex()).split(","))
                                    .map(String::trim)
                                    .toArray(String[]::new);

        int educationLevel = Math.clamp(academy.getEducationLevel(person) + academy.getBaseAcademicSkillLevel(), 0, 5);

        if (!isGraduating) {
            educationLevel--;

            if (educationLevel < 0) {
                return;
            }
        }

        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        Integer curriculumXpRate = campaignOptions.get(CampaignOption.CURRICULUM_XP_RATE);
        boolean isLogSkillGain = campaignOptions.get(CampaignOption.PERSONNEL_LOG_SKILL_GAIN);
        for (String skill : curriculum) {
            if (skill.equalsIgnoreCase("none")) {
                return;
            }

            if (skill.equalsIgnoreCase("xp")) {
                // The course tooltip promises the Base XP Rate for each level taught, so award the same
                person.awardXP(campaign, getCurriculumXp(curriculumXpRate, educationLevel));
            } else {
                updateSkill(person, educationLevel, skill);

                String skillParsed = Academy.skillParser(skill);
                int actualSkillLevel = person.hasSkill(skillParsed) ? person.getSkill(skillParsed).getLevel() : 0;
                PerformanceLogger.improvedSkill(isLogSkillGain,
                      person,
                      campaign.getLocalDate(),
                      skill,
                      actualSkillLevel);
            }
        }
    }

    /**
     * Updates the skill level of a person
     *
     * @param person         the person whose skill level should be updated
     * @param educationLevel the new education level for the skill
     * @param skill          the skill to be updated
     */
    private static void updateSkill(Person person, int educationLevel, String skill) {
        String skillParsed = Academy.skillParser(skill);

        if (person.hasSkill(skillParsed)) {
            int bonus = person.getSkill(skillParsed).getBonus();
            adjustSkillLevel(person, skillParsed, educationLevel, bonus);
        } else {
            person.addSkill(skillParsed, 0, 0);
            adjustSkillLevel(person, skillParsed, educationLevel, 0);
        }
    }

    /**
     * Adjusts the skill level of a person until the target level is reached.
     *
     * @param person                The person whose skill level needs adjustment.
     * @param skillParsed           The name of the skill to adjust.
     * @param targetExperienceLevel The desired target level of the skill.
     * @param bonus                 The bonus to apply when increasing the skill level.
     */
    private static void adjustSkillLevel(Person person, String skillParsed, int targetExperienceLevel, int bonus) {
        Skill skill = person.getSkill(skillParsed);
        if (skill == null) {
            LOGGER.error("Skill {} not found for person {}", skillParsed, person.getFullTitle());
            return;
        }

        int currentLevel = skill.getLevel();
        SkillType type = skill.getType();
        int targetLevel = type.getLevelFromExperience(targetExperienceLevel);

        boolean underTarget = currentLevel <= targetLevel;
        if (underTarget) {
            person.addSkill(skillParsed, targetLevel, bonus);
        }
    }

    /**
     * Adds faculty XP to a person based on faculty skill and academy duration.
     *
     * @param campaign   the campaign the person is participating in
     * @param person     the person receiving the bonus XP
     * @param academy    the academy attended by the person
     * @param bonusCount the number of extra bonus XP to be added (based on graduation level)
     */
    private static void addFacultyXp(Campaign campaign, Person person, Academy academy, Integer bonusCount) {
        int academyDuration;

        if (academy.isPrepSchool()) {
            academyDuration = (person.getAge(campaign.getLocalDate()) - academy.getAgeMin()) * 300;
        } else {
            academyDuration = academy.getDurationDays() - person.getEduEducationTime();
        }

        double bonusPercentage = (double) bonusCount / 5;

        if (person.getEduHighestEducation().getLevel() < academy.getEducationLevel(person)) {
            int xpRate = getFacultyXp(academy.getFacultySkill(), academyDuration);

            xpRate = (int) round(xpRate * campaign.getCampaignOptions().get(CampaignOption.FACULTY_XP_RATE));

            int bonusAmount = (int) max(bonusCount, xpRate * bonusPercentage);
            person.awardXP(campaign, xpRate + bonusAmount);
        } else {
            int bonusAmount = (int) max(bonusCount, 1 * bonusPercentage);
            person.awardXP(campaign, 1 + bonusAmount);
        }
    }

    /**
     * Adds bonus to a number of skills based on the course curriculum.
     *
     * @param person     The person to whom the bonus will be added.
     * @param academy    The academy from which the person is studying.
     * @param bonusCount The number of bonuses to be added.
     * @param resources  The resource bundle used for getting localized strings
     */
    private static void addBonus(Campaign campaign, Person person, Academy academy, int bonusCount,
          ResourceBundle resources) {
        List<String> curriculum = Arrays.asList(academy.getCurriculums().get(person.getEduCourseIndex()).split(","));

        curriculum = curriculum.stream().map(String::trim).toList();

        for (int i = 0; i < bonusCount; i++) {
            int roll = randomInt(curriculum.size());

            String skillName = curriculum.get(roll);
            if (skillName.equalsIgnoreCase("xp")) {
                person.awardXP(campaign, campaign.getCampaignOptions().get(CampaignOption.CURRICULUM_XP_RATE));

                campaign.addReport(PERSONNEL, String.format(resources.getString("bonusXp.text"),
                      person.getFirstName(),
                      campaign.getCampaignOptions().get(CampaignOption.CURRICULUM_XP_RATE)));
            } else if (!skillName.equalsIgnoreCase("none")) {
                String skillParsed = Academy.skillParser(skillName);

                // if 'person' already has a +1 bonus for the skill, we give them XP, instead
                if (person.getSkill(skillParsed).getBonus() < 1) {
                    int skillLevel = person.getSkill(skillParsed).getLevel();
                    int bonus = person.getSkill(skillParsed).getBonus() + 1;

                    person.addSkill(skillParsed, skillLevel, bonus);

                    campaign.addReport(PERSONNEL,
                          String.format(resources.getString("bonusAdded.text"), person.getFirstName()));
                } else {
                    person.awardXP(campaign, campaign.getCampaignOptions().get(CampaignOption.CURRICULUM_XP_RATE));

                    campaign.addReport(PERSONNEL, String.format(resources.getString("bonusXp.text"),
                          person.getFirstName(),
                          campaign.getCampaignOptions().get(CampaignOption.CURRICULUM_XP_RATE)));
                }
            }
        }
    }

    /**
     * Works out the curriculum XP a course awards: the Base XP Rate for each level it teaches.
     *
     * @param curriculumXpRate the Base XP Rate campaign option
     * @param educationLevel   the level the course teaches, after any reduction for failing to graduate
     *
     * @return the XP to award, never negative
     *
     * @since 0.51.01
     */
    static int getCurriculumXp(int curriculumXpRate, int educationLevel) {
        return curriculumXpRate * max(0, educationLevel);
    }

    /**
     * Works out the XP a student gains from their teachers: {@code (12 - Faculty Skill) x (days / 600)}, rounded to the
     * nearest whole number, at least 1. Days that don't make up a whole 600-day block still count.
     *
     * @param facultySkill the academy's Faculty Skill
     * @param daysAttended the number of days the student attended
     *
     * @return the faculty XP, before the Faculty XP Multiplier
     *
     * @since 0.51.01
     */
    static int getFacultyXp(int facultySkill, int daysAttended) {
        return max(1, (int) round((12 - facultySkill) * (daysAttended / 600.0)));
    }

    /**
     * Works out an adult's graduation roll. In-unit education rolls twice and keeps the lower roll, and can never award
     * honors, so its roll is capped at 89 after Reasoning is added.
     *
     * @param firstRoll         the first d100 roll, from 0 to 99
     * @param secondRoll        the second d100 roll, only used for in-unit education
     * @param isHomeSchool      whether the education is in-unit
     * @param reasoningModifier the student's Reasoning score, or 0 if Random Personalities are not used
     *
     * @return the modified graduation roll
     *
     * @since 0.51.01
     */
    static int getAdultGraduationRoll(int firstRoll, int secondRoll, boolean isHomeSchool, int reasoningModifier) {
        if (!isHomeSchool) {
            return firstRoll + reasoningModifier;
        }

        return min(min(firstRoll, secondRoll) + reasoningModifier, HOME_SCHOOL_GRADUATION_ROLL_CAP);
    }

    /**
     * Picks a random graduation event from the graduation event table.
     *
     * @return a string representing the chosen graduation event
     */
    private static String graduationEventPicker() {
        List<String> graduationEventTable = graduationEventTable();
        Collections.shuffle(graduationEventTable);

        return graduationEventTable.get(randomInt(graduationEventTable.size()));
    }

    /**
     * Returns a list of graduation event table entries. The list contains various graduation event table entries such
     * as addresses, admirer messages, events, gifts, pet costumes, recognitions, speeches, and surprises.
     *
     * @return a list of graduation event table entries
     */
    private static List<String> graduationEventTable() {
        return Arrays.asList(
              // the events
              "addressEncouragement.text",
              "addressFriendship.text",
              "addressFuturism.text",
              "addressGrowth.text",
              "addressHope.text",
              "addressHumorous.text",
              "addressLegacy.text",
              "addressResilience.text",
              "addressUncertain.text",
              "addressWisdom.text",
              "addressWisdomCelebrity.text",
              "addressWisdomElder.text",
              "addressWisdomFigure.text",
              "addressWisdomVeteran.text",
              "admirerArtwork.text",
              "admirerLetter.text",
              "admirerPoem.text",
              "admirerSpecial.text",
              "eventAccident.text",
              "eventAirRaid.text",
              "eventAlumni.text",
              "eventAngryParent.text",
              "eventArrest.text",
              "eventAudioIssues.text",
              "eventBagCheckProcedure.text",
              "eventBalloons.text",
              "eventBells.text",
              "eventBillboard.text",
              "eventBonfire.text",
              "eventBooing.text",
              "eventCancellations.text",
              "eventCandles.text",
              "eventCatererDelay.text",
              "eventCellPhoneRing.text",
              "eventChaos.text",
              "eventCheerName.text",
              "eventCheerStage.text",
              "eventCoins.text",
              "eventComplaints.text",
              "eventConflict.text",
              "eventCrowdedRestrooms.text",
              "eventCulturalPerformance.text",
              "eventDanceFlashMob.text",
              "eventDanceRoutine.text",
              "eventDanceTraditional.text",
              "eventDelayedStart.text",
              "eventDisappointment.text",
              "eventDisorganization.text",
              "eventDoves.text",
              "eventElevatorMalfunction.text",
              "eventEmbarrassment.text",
              "eventEquipmentAdjustment.text",
              "eventEquipmentFailure.text",
              "eventEvacuation.text",
              "eventFailure.text",
              "eventFainting.text",
              "eventFighting.text",
              "eventFireAlarm.text",
              "eventFireDance.text",
              "eventFireworks.text",
              "eventFoodPoisoning.text",
              "eventFoodShortage.text",
              "eventFoodTruck.text",
              "eventForgottenSpeech.text",
              "eventFundraiser.text",
              "eventGlitter.text",
              "eventGuestLateArrival.text",
              "eventGuestSpeakerCue.text",
              "eventHandshake.text",
              "eventHealthEmergency.text",
              "eventInadequateSeating.text",
              "eventInjury.text",
              "eventKaraoke.text",
              "eventLackluster.text",
              "eventLateProgramDistribution.text",
              "eventLateSpeaker.text",
              "eventLateVendorSetup.text",
              "eventLeak.text",
              "eventLegalIssue.text",
              "eventLetter.text",
              "eventLightingAdjustment.text",
              "eventLiveMusic.text",
              "eventLogisticalNightmare.text",
              "eventLostAndFound.text",
              "eventLostDirections.text",
              "eventMenuChange.text",
              "eventMessage.text",
              "eventMiscommunication.text",
              "eventMissingEquipment.text",
              "eventNoShow.text",
              "eventOutburst.text",
              "eventOutdoorGames.text",
              "eventOvercrowding.text",
              "eventOverflowParking.text",
              "eventOversight.text",
              "eventParkingDirection.text",
              "eventParkingIssues.text",
              "eventPassingTorch.text",
              "eventPhotographerDelay.text",
              "eventPhotographerObstruction.text",
              "eventPoorAttendance.text",
              "eventPowerOutage.text",
              "eventPowerStruggle.text",
              "eventPresentationGlitch.text",
              "eventProcession.text",
              "eventProgramMisprint.text",
              "eventProtest.text",
              "eventPublicAddress.text",
              "eventPublicTransportDelay.text",
              "eventRain.text",
              "eventRoast.text",
              "eventScheduleAdjustment.text",
              "eventSecurityBreach.text",
              "eventSecurityCheckDelay.text",
              "eventSecurityConcern.text",
              "eventSkywriting.text",
              "eventSmokingViolation.text",
              "eventSpeakerIntroductionDelay.text",
              "eventSpeakerPreparation.text",
              "eventStagingError.text",
              "eventTechnicalAdjustments.text",
              "eventTechnicalFailure.text",
              "eventTechnicalGlitch.text",
              "eventTechnicalSupport.text",
              "eventTemperatureAdjustment.text",
              "eventTheft.text",
              "eventTicketMixUp.text",
              "eventTicketScanningDelay.text",
              "eventTimeCapsule.text",
              "eventTraffic.text",
              "eventTrafficControl.text",
              "eventTrafficJam.text",
              "eventTransportationIssue.text",
              "eventTransportationLogistics.text",
              "eventUnexpectedBreak.text",
              "eventUnexpectedGuest.text",
              "eventUnexpectedSpeaker.text",
              "eventUnplanned.text",
              "eventUnprepared.text",
              "eventUpset.text",
              "eventVandalism.text",
              "eventVenueChange.text",
              "eventVenueCleanup.text",
              "eventVenueNavigation.text",
              "eventVenueNoise.text",
              "eventVIPArrival.text",
              "eventVolunteerShortage.text",
              "eventVr.text",
              "eventWardrobeMalfunction.text",
              "eventWeatherDisruption.text",
              "eventWeatherForecastError.text",
              "giftAward.text",
              "giftCompass.text",
              "giftKeepsake.text",
              "giftLetter.text",
              "giftManual.text",
              "giftPersonalized.text",
              "giftPlantSapling.text",
              "giftPortrait.text",
              "giftRecommendation.text",
              "giftScrapbook.text",
              "giftSpecial.text",
              "giftSymbolic.text",
              "giftTravelVoucher.text",
              "giftWristwatch.text",
              "petCostume.text",
              "petGeneral.text",
              "petGown",
              "recognitionAcademic.text",
              "recognitionContributions.text",
              "recognitionCreativity.text",
              "recognitionDedication.text",
              "recognitionExtracurricular.text",
              "recognitionInnovation.text",
              "recognitionLeadership.text",
              "recognitionPublicOrder.text",
              "recognitionTalents.text",
              "speechAchievement.text",
              "speechApology.text",
              "speechBlunder.text",
              "speechCommunityInvolvement.text",
              "speechControversial.text",
              "speechDisrespectful.text",
              "speechEmotional.text",
              "speechHumility.text",
              "speechHumorous.text",
              "speechInsensitive.text",
              "speechInspiration.text",
              "speechMekCommander.text",
              "speechMispronunciation.text",
              "speechMotivation.text",
              "speechPromotion.text",
              "speechRant.text",
              "speechReflection.text",
              "speechRejection.text",
              "speechTriumph.text",
              "speechUninspiring.text",
              "surpriseArgument.text",
              "surpriseArtist.text",
              "surpriseAwardsCeremony.text",
              "surpriseBand.text",
              "surpriseBandLocal.text",
              "surpriseChoir.text",
              "surpriseCommander.text",
              "surpriseDanceBattle.text",
              "surpriseMascot.text",
              "surpriseMotivationalSpeaker.text",
              "surprisePoet.text",
              "surpriseScholarship.text",
              "surpriseScholarshipAward.text",
              "surpriseSpeaker.text",
              "surpriseStandard.text",
              "surpriseCancellation.text",
              "surpriseDisappointment.text",
              "surpriseEmbarrassment.text",
              "surpriseFailure.text",
              "surpriseInjury.text",
              "surpriseLaser.text",
              "surpriseMishap.text",
              "surpriseMisunderstanding.text",
              "surpriseRejection.text");
    }

    /**
     * Sets the initial education level for a person based on their age, experience level, reasoning, a random pass/fail
     * system, and their primary role. Additionally, assigns a pre-nominal ("Dr") for individuals who achieve a
     * doctorate-level education.
     *
     * <p>The method applies the following rules:</p>
     * <ul>
     *   <li>Persons younger than 16 are automatically assigned the "Early Childhood" education level.</li>
     *   <li>For individuals aged 16 or older, a pass/fail rate (based on reasoning and default thresholds)
     *   determines whether they flunk or succeed at further education.</li>
     *   <li>The assigned education level depends on their experience level and whether they have a combat or non-combat role.</li>
     *   <li>If the person's education reaches the doctorate level, they are granted the pre-nominal "Dr".</li>
     * </ul>
     *
     * <p>The pass rate is influenced by the campaign's settings. When using random talent, the person's
     * reasoning modifies the base pass rate (defaulting to average reasoning if talent is disabled).</p>
     *
     * @param campaign the campaign context, used to retrieve the current date, options, and calculate the person's
     *                 experience.
     * @param person   the person whose initial education level is being set.
     */
    public static void setInitialEducationLevel(final Campaign campaign, final Person person) {
        // Retrieve the current date and the person's age
        final LocalDate today = campaign.getLocalDate();
        final int age = person.getAge(today);

        // Assign "Early Childhood" education if the person is younger than 16
        if (age < 16) {
            person.setEduHighestEducation(EducationLevel.EARLY_CHILDHOOD);
            return;
        }

        // Get the person's experience level and role (combat or non-combat)
        final int experienceLevel = person.getExperienceLevel(campaign.getCampaignOptions(),
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate(),
              false,
              true);
        final boolean isCombatRole = person.getPrimaryRole().isCombat();
        final boolean isDoctor = person.isDoctor();

        final int passRate = getInitialEducationPassRate(
              campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_TALENT),
              person.getReasoning().getReasoningScore());

        // passRate is the percentage chance to pass
        final boolean flunked = randomInt(100) >= passRate;

        EducationLevel educationLevel;
        if (isCombatRole) {
            // Determine education levels for combat roles
            educationLevel = getCombatEducationLevel(experienceLevel, flunked, passRate);
        } else {
            // Calculate effective experience level (boost for doctors)
            final int effectiveExperienceLevel = isDoctor ? experienceLevel + EXP_VETERAN : experienceLevel;
            // Determine education levels for non-combat roles
            educationLevel = getNonCombatEducationLevel(effectiveExperienceLevel, flunked, passRate);
        }

        // Assign the determined education level
        person.setEduHighestEducation(educationLevel);

        // Optionally assign a pre-nominal for doctorate-level education
        if (educationLevel.isDoctorate()) {
            person.setPreNominal("Dr");
        }
    }

    /**
     * Calculates the percentage chance a newly generated adult passes each step of their starting education.
     *
     * <p>The base rate is based on US averages. If Random Talent is enabled, the character's Talent score is added to
     * it. Talent scores are centred on 0, so a character of average Talent keeps the base rate.</p>
     *
     * @param isUseRandomTalent whether the Assign Random Talent campaign option is enabled
     * @param talentScore       the character's Talent score, from {@code Reasoning.getReasoningScore()}
     *
     * @return the pass rate, as a percentage
     */
    static int getInitialEducationPassRate(final boolean isUseRandomTalent, final int talentScore) {
        int passRate = INITIAL_EDUCATION_BASE_PASS_RATE;
        if (isUseRandomTalent) {
            passRate += talentScore;
        }
        return passRate;
    }

    /**
     * Determines the education level for individuals in combat roles based on their experience level, reasoning-based
     * pass/fail rate, and whether they flunked previously.
     *
     * <p>The following rules are applied:</p>
     * <ul>
     *   <li>If the experience level is below "regular", the education level is either:</li>
     *       <li>-- "Early Childhood" if the individual flunked (with a second-chance roll based on the pass rate), or</li>
     *       <li>-- "High School" if they succeed.</li>
     *   <li>If the experience level is "regular" or higher, the education level is either:</li>
     *       <li>-- "High School" if the individual flunked, or</li>
     *       <li>-- "College" if they succeed.</li>
     * </ul>
     *
     * @param experienceLevel the person's experience level (e.g., below regular, regular, or higher).
     * @param flunked         whether the person initially flunked based on the pass rate.
     * @param passRate        the calculated pass rate based on default thresholds and reasoning modifiers.
     *
     * @return the appropriate {@link EducationLevel} based on the person's experience level and final success status.
     */
    private static EducationLevel getCombatEducationLevel(final int experienceLevel, boolean flunked,
          final int passRate) {
        if (experienceLevel < EXP_REGULAR) {
            // Second-chance roll for High School
            if (flunked) {
                flunked = randomInt(100) >= passRate;
            }

            return flunked ? EducationLevel.EARLY_CHILDHOOD : EducationLevel.HIGH_SCHOOL;
        }
        return flunked ? EducationLevel.HIGH_SCHOOL : EducationLevel.COLLEGE;
    }

    /**
     * Determines the education level for individuals in non-combat roles based on their experience level,
     * reasoning-based pass/fail rate, and whether they flunked previously.
     *
     * <p>The following rules are applied:</p>
     * <ul>
     *   <li>If the experience level is below "regular", the education level is either:</li>
     *       <li>-- "Early Childhood" if the individual flunked (with a second-chance roll based on the pass rate), or</li>
     *       <li>-- "High School" if they succeed.</li>
     *   <li>If the experience level is "regular", the education level is either:</li>
     *       <li>-- "High School" if the individual flunked, or</li>
     *       <li>-- "College" if they succeed.</li>
     *   <li>If the experience level is "veteran", the education level is either:</li>
     *       <li>-- "College" if the individual flunked, or</li>
     *       <li>-- "Post-Graduate" if they succeed.</li>
     *   <li>If the experience level is above "veteran", the education level is either:</li>
     *       <li>-- "Post-Graduate" if the individual flunked, or</li>
     *       <li>-- "Doctorate" if they succeed.</li>
     * </ul>
     *
     * @param experienceLevel the person's experience level (e.g., below regular, regular, veteran, or higher).
     * @param flunked         whether the person initially flunked based on the pass rate.
     * @param passRate        the calculated pass rate based on default thresholds and reasoning modifiers.
     *
     * @return the appropriate {@link EducationLevel} based on the person's experience level and final success status.
     */
    private static EducationLevel getNonCombatEducationLevel(final int experienceLevel, boolean flunked,
          final int passRate) {
        if (experienceLevel < EXP_REGULAR) {
            // Second-chance roll for High School
            if (flunked) {
                flunked = randomInt(100) >= passRate;
            }

            return flunked ? EducationLevel.EARLY_CHILDHOOD : EducationLevel.HIGH_SCHOOL;
        } else if (experienceLevel == EXP_REGULAR) {
            return flunked ? EducationLevel.HIGH_SCHOOL : EducationLevel.COLLEGE;
        } else if (experienceLevel == EXP_VETERAN) {
            return flunked ? EducationLevel.COLLEGE : EducationLevel.POST_GRADUATE;
        } else {
            return flunked ? EducationLevel.POST_GRADUATE : EducationLevel.DOCTORATE;
        }
    }
}
