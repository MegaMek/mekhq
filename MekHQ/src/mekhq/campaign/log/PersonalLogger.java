/*
 * Copyright (C) 2018-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.log;

import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.text.MessageFormat;
import java.time.LocalDate;
import java.util.ResourceBundle;

import megamek.codeUtilities.StringUtility;
import mekhq.MekHQ;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.GenderDescriptors;
import mekhq.campaign.personnel.procreation.ChildArrivalType;

/**
 * This class is responsible to control the logging of Personal Log Entries.
 *
 * @author Miguel Azevedo
 */
public class PersonalLogger {
    @Deprecated(since = "0.51.01")
    private static final ResourceBundle resources = ResourceBundle.getBundle("mekhq.resources.LogEntries",
          MekHQ.getMHQOptions().getLocale());

    private static final String RESOURCE_BUNDLE = "mekhq.resources.LogEntries";

    public static void spouseKia(Person spouse, Person person, LocalDate date) {
        String message = resources.getString("spouseKia.text");
        spouse.addPersonalLogEntry(new PersonalLogEntry(date, MessageFormat.format(message, person.getFullName())));
    }

    public static void RelativeHasDied(Person person, Person relative, String relation, LocalDate date) {
        String message = resources.getString("relativeHasDied.text");
        person.addPersonalLogEntry(new PersonalLogEntry(date,
              MessageFormat.format(message, relation, relative.getFullName())));
    }

    public static void divorcedFrom(Person person, Person spouse, LocalDate date) {
        String message = resources.getString("divorcedFrom.text");
        person.addPersonalLogEntry(new PersonalLogEntry(date, MessageFormat.format(message, spouse.getFullName())));
    }

    public static void widowedBy(Person person, Person spouse, LocalDate date) {
        String message = resources.getString("widowedBy.text");
        person.addPersonalLogEntry(new PersonalLogEntry(date, MessageFormat.format(message, spouse.getFullName())));
    }

    public static void marriage(Person person, Person spouse, LocalDate date) {
        String message = resources.getString("marries.text");
        person.addPersonalLogEntry(new PersonalLogEntry(date, MessageFormat.format(message, spouse.getFullName())));
    }

    public static void marriageNameChange(Person person, Person spouse, LocalDate date) {
        String message = resources.getString("marriageNameChange.text");

        message = MessageFormat.format(message,
              GenderDescriptors.HIS_HER_THEIR.getDescriptor(person.getGender()),
              (!StringUtility.isNullOrBlank(person.getMaidenName())) ?
                    person.getMaidenName() :
                    resources.getString("marriageNameChange.emptyMaidenName.text"),
              person.getSurname(),
              spouse.getFullName());

        person.addPersonalLogEntry(new PersonalLogEntry(date, message));
    }

    public static void spouseConceived(Person person, String spouseName, LocalDate date, String sizeString) {
        String message = MessageFormat.format(resources.getString("spouseConceived.text"), spouseName);

        if (sizeString != null) {
            message += ' ' + sizeString;
        }

        person.addPersonalLogEntry(new PersonalLogEntry(date, message));
    }

    //this is called to log the child being born on the father's personal log
    public static void ourChildBorn(Person person, Person baby, String spouseName, LocalDate date) {
        person.addPersonalLogEntry(new PersonalLogEntry(date,
              MessageFormat.format(resources.getString("ourChildBorn.text"),
                    spouseName,
                    GenderDescriptors.BOY_GIRL.getDescriptor(baby.getGender()))));
    }

    /**
     * Logs a child joining the person's family later in life, such as through adoption.
     *
     * @param person      the parent whose log is updated
     * @param child       the child who joined the family
     * @param arrivalType how the child came to join the family
     * @param date        the date the child joined
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static void childJoinedFamily(Person person, Person child, ChildArrivalType arrivalType, LocalDate date) {
        person.addPersonalLogEntry(new PersonalLogEntry(date,
              getFormattedTextAt(RESOURCE_BUNDLE, arrivalType.getReportKey() + ".text", child.getFullName())));
    }

    /**
     * Logs the XP refunded for the removed Transport Negotiator special ability.
     *
     * @param person the person who had the ability
     * @param xp     the XP refunded
     * @param date   the date of the refund
     */
    public static void transportNegotiatorRefunded(Person person, int xp, LocalDate date) {
        person.addPersonalLogEntry(new PersonalLogEntry(date,
              getFormattedTextAt(RESOURCE_BUNDLE, "transportNegotiatorRefunded.text", xp)));
    }

    public static void cheatedDeath(Person person, LocalDate date) {
        String message = getTextAt(RESOURCE_BUNDLE, "cheatedDeath.text");
        person.addPersonalLogEntry(new PersonalLogEntry(date, message));
    }
}
