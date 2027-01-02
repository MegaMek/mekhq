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
package mekhq.campaign.personnel.generator;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import jakarta.annotation.Nullable;
import megamek.client.generator.CrewPortraitGenerator;
import megamek.common.icons.Portrait;
import megamek.common.icons.portrait.BuiltPortraits;
import megamek.common.icons.portrait.PortraitImplantKind;
import megamek.common.icons.portrait.PortraitRecipe;
import megamek.common.icons.portrait.PortraitRole;
import megamek.common.icons.portrait.PortraitSubject;
import mekhq.campaign.ExtraData.BooleanKey;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Injury;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.ProstheticType;

/** Builds portraits for people from parts, to suit their gender, age, name and primary role. */
public final class BuiltPortraitGenerator {
    /** Set for someone who was adopted, and so does not look like the parents in their family tree. */
    public static final BooleanKey ADOPTED = new BooleanKey("genealogy:adopted");
    /** There are no faces younger than this; see {@link Person#isChild(LocalDate)}. */
    private static final int YOUNGEST_FACE = 16;

    /** How far the family reaches in which nobody should share a face: up to the brothers and sisters of a spouse. */
    private static final int FAMILY_STEPS = 3;

    private BuiltPortraitGenerator() {}

    /**
     * Rolls a new face for a person.
     *
     * @param person      the person
     * @param options     the campaign options
     * @param today       the date, to work out their age
     * @param nameFaction the code of the faction whose names the person's name was picked from
     *
     * @return the portrait, or {@code null} if one cannot be built because the person is a child or the portrait parts
     *       are not installed
     */
    public static @Nullable Portrait generate(Person person, CampaignOptions options, LocalDate today,
          String nameFaction) {
        // There are no children's faces among the parts.
        if (person.isChild(today) || !BuiltPortraits.isAvailable()) {
            return null;
        }
        return BuiltPortraits.createRandom(describe(person, options, today, nameFaction));
    }

    /**
     * Works like {@link #generate(Person, CampaignOptions, LocalDate, String)}, for a child who is not linked to their
     * parents yet.
     *
     * @param person      the person
     * @param options     the campaign options
     * @param today       the date, to work out their age
     * @param nameFaction the code of the faction whose names the person's name was picked from
     * @param parents     the parents they were born to; those who are not known can be {@code null}
     *
     * @return the portrait, or {@code null} if one cannot be built because the person is a child or the portrait parts
     *       are not installed
     */
    public static @Nullable Portrait generate(Person person, CampaignOptions options, LocalDate today,
          String nameFaction, Collection<Person> parents) {
        if (person.isChild(today) || !BuiltPortraits.isAvailable()) {
            return null;
        }
        PortraitSubject subject = describe(person, options, today, nameFaction)
              .withParents(getRecipes(parents))
              .withHeadsInFamily(findHeadsInFamily(person, parents));
        return BuiltPortraits.createRandom(subject);
    }

    /**
     * Works like {@link #generate(Person, CampaignOptions, LocalDate, String)}, for someone who is about to marry into
     * a family. They do not get the face of anyone in it.
     *
     * @param person      the person
     * @param options     the campaign options
     * @param today       the date, to work out their age
     * @param nameFaction the code of the faction whose names the person's name was picked from
     * @param partner     the person they are about to marry
     *
     * @return the portrait, or {@code null} if one cannot be built because the person is a child or the portrait parts
     *       are not installed
     */
    public static @Nullable Portrait generateSpouse(Person person, CampaignOptions options, LocalDate today,
          String nameFaction, Person partner) {
        if (person.isChild(today) || !BuiltPortraits.isAvailable()) {
            return null;
        }
        return BuiltPortraits.createRandom(describe(person, options, today, nameFaction)
              .withHeadsInFamily(findHeadsInFamily(person, List.of(partner))));
    }

    /**
     * @param people the people who are to get the same portrait
     * @param today  the date, to work out their ages
     *
     * @return {@code true} if that can be a built one, {@code false} if one of them is a child
     */
    public static boolean canAllHaveBuiltFace(Collection<Person> people, LocalDate today) {
        for (Person person : people) {
            if (person.isChild(today)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Gathers what is known about a person, for a portrait that suits them.
     *
     * @param person      the person
     * @param options     the campaign options
     * @param today       the date, to work out their age
     * @param nameFaction the code of the faction whose names the person's name was picked from
     *
     * @return what is known about them; a child has no age here, because there are no children's faces
     */
    public static PortraitSubject describe(Person person, CampaignOptions options, LocalDate today,
          String nameFaction) {
        String name = person.getGivenName() + ' ' + person.getSurname();
        return new PortraitSubject(person.getGender().isFemale(),
              person.isChild(today) ? null : Integer.valueOf(person.getAge(today)),
              getPortraitRole(person),
              CrewPortraitGenerator.findAncestry(name, nameFaction),
              getImplantsToShow(person, options),
              findParents(person),
              findHeadsInFamily(person, List.of()));
    }

    /**
     * Finds the faces that are taken in a family.
     *
     * @param person         the person who needs a face
     * @param closeRelatives relatives who are not linked to the person yet; unknown ones can be {@code null}
     *
     * @return the names of the heads that close relatives and in-laws have in their built portraits
     */
    private static Set<String> findHeadsInFamily(Person person, Collection<Person> closeRelatives) {
        Set<Person> family = new LinkedHashSet<>();
        family.add(person);
        List<Person> newest = getCloseRelatives(person);
        for (Person relative : closeRelatives) {
            if (relative != null) {
                newest.add(relative);
            }
        }
        for (int step = 1; step <= FAMILY_STEPS; step++) {
            List<Person> next = new ArrayList<>();
            for (Person relative : newest) {
                if (family.add(relative) && (step < FAMILY_STEPS)) {
                    next.addAll(getCloseRelatives(relative));
                }
            }
            newest = next;
        }
        family.remove(person);

        Set<String> heads = new HashSet<>();
        for (PortraitRecipe recipe : getRecipes(family)) {
            heads.add(recipe.head());
        }
        return heads;
    }

    private static List<Person> getCloseRelatives(Person person) {
        List<Person> relatives = new ArrayList<>(person.getGenealogy().getParents());
        relatives.addAll(person.getGenealogy().getChildren());
        Person spouse = person.getGenealogy().getSpouse();
        if (spouse != null) {
            relatives.add(spouse);
        }
        return relatives;
    }

    /** Finds the built portraits of the parents a person was born to. */
    private static List<PortraitRecipe> findParents(Person person) {
        boolean isAdopted = person.getExtraData().get(ADOPTED, false);
        return isAdopted ? List.of() : getRecipes(person.getGenealogy().getParents());
    }

    private static List<PortraitRecipe> getRecipes(Collection<Person> people) {
        List<PortraitRecipe> recipes = new ArrayList<>();
        for (Person person : people) {
            Portrait portrait = (person == null) ? null : person.getPortrait();
            PortraitRecipe recipe = (portrait == null) ? null
                  : BuiltPortraits.getRecipe(portrait.getCategory(), portrait.getFilename());
            if (recipe != null) {
                recipes.add(recipe);
            }
        }
        return recipes;
    }

    /**
     * Finds the implants a person has that show in a portrait. Implants from surgery always count, because they are in
     * the medical record. Ones that were only granted count while the campaign uses implants.
     *
     * @param person  the person
     * @param options the campaign options
     *
     * @return the kinds of implants their portrait may show
     */
    public static Set<PortraitImplantKind> getImplantsToShow(Person person, CampaignOptions options) {
        return findImplants(person, options.get(CampaignOption.USE_IMPLANTS));
    }

    /**
     * Finds the implants to compare before and after a change, for {@link #changeImplants(Person, Set, Set)}.
     *
     * @param person the person
     *
     * @return the kinds of implants they have that show in a portrait, whether the campaign uses implants or not;
     *       nothing for someone without a built portrait, because then there is nothing to change
     */
    public static Set<PortraitImplantKind> getInstalledImplants(Person person) {
        return hasBuiltPortrait(person) ? findImplants(person, true) : Set.of();
    }

    private static boolean hasBuiltPortrait(Person person) {
        return BuiltPortraits.isBuilt(person.getPortrait());
    }

    private static Set<PortraitImplantKind> findImplants(Person person, boolean countsGranted) {
        Set<String> fromSurgery = new HashSet<>();
        for (Injury injury : person.getInjuries()) {
            ProstheticType prosthetic = ProstheticType.getProstheticFromInjury(injury.getType());
            if (prosthetic != null) {
                fromSurgery.addAll(prosthetic.getAssociatedPilotOptions());
            }
        }
        return CrewPortraitGenerator.findImplants(implant -> fromSurgery.contains(implant)
              || (countsGranted && person.getOptions().booleanOption(implant)));
    }

    /**
     * Shows implants a person has gained in their built portrait, and takes away the ones they have lost. Call this
     * after every change to someone's implants. An implant the player chose not to show stays hidden.
     *
     * @param person the person
     * @param before the kinds of implants that could show before the change
     * @param after  the kinds of implants that can show now
     *
     * @return {@code true} if the portrait was changed
     */
    public static boolean changeImplants(Person person, Set<PortraitImplantKind> before,
          Set<PortraitImplantKind> after) {
        if (before.equals(after) || !hasBuiltPortrait(person)) {
            return false;
        }
        Portrait current = person.getPortrait();
        Portrait changed = BuiltPortraits.changeImplants(current, before, after);
        if (changed.equals(current)) {
            return false;
        }
        person.setPortrait(changed);
        return true;
    }

    /**
     * Shows or hides the implants a person was given without surgery in their built portrait, after the campaign
     * started or stopped using implants.
     *
     * @param person          the person
     * @param hasUsedImplants {@code true} if the campaign used implants before
     * @param usesImplants    {@code true} if it uses them now
     *
     * @return {@code true} if the portrait was changed
     */
    public static boolean changeGrantedImplants(Person person, boolean hasUsedImplants, boolean usesImplants) {
        if ((hasUsedImplants == usesImplants) || !hasBuiltPortrait(person)) {
            return false;
        }
        return changeImplants(person, findImplants(person, hasUsedImplants), findImplants(person, usesImplants));
    }

    /**
     * Makes the built portrait a person got from someone else show their own implants. One that both have stays as the
     * player chose it for the other person, shown or hidden.
     *
     * @param person  the person, who already has the portrait
     * @param owner   the person the portrait was made for
     * @param options the campaign options
     *
     * @return {@code true} if the portrait was changed
     */
    public static boolean fitImplantsFrom(Person person, Person owner, CampaignOptions options) {
        return changeImplants(person, getImplantsToShow(owner, options), getImplantsToShow(person, options));
    }

    /**
     * Decides whether a portrait has to follow someone's real age.
     *
     * @param options the campaign options
     * @param years   the person's age in years
     *
     * @return the age their built portrait has to show, or {@code null} if the player may choose one because portraits
     *       do not age in this campaign, or because the person is a child
     */
    public static @Nullable Integer getAgeToShow(CampaignOptions options, int years) {
        boolean followsAge = options.get(CampaignOption.AGE_BUILT_PORTRAITS) && (years >= YOUNGEST_FACE);
        return followsAge ? years : null;
    }

    /**
     * Makes a person's built portrait show their real age, if the campaign is set to do so. They stay the same person.
     *
     * @param person  the person
     * @param options the campaign options
     * @param today   the date, to work out their age
     *
     * @return {@code true} if the portrait was changed, {@code false} if it is not a built one, already shows that age,
     *       or does not have to
     */
    public static boolean changeAgeToMatch(Person person, CampaignOptions options, LocalDate today) {
        Integer years = getAgeToShow(options, person.getAge(today));
        if (years == null) {
            return false;
        }
        Portrait current = person.getPortrait();
        Portrait aged = BuiltPortraits.ageTo(current, years);
        if (aged.equals(current)) {
            return false;
        }
        person.setPortrait(aged);
        return true;
    }

    /**
     * Gives a person with a built portrait the uniform and background of their primary role. Their face stays the same.
     *
     * @param person the person
     *
     * @return {@code true} if the portrait was changed, {@code false} if it is not a built one or already suits the
     *       role
     */
    public static boolean changeUniformToMatchRole(Person person) {
        Portrait current = person.getPortrait();
        Portrait dressed = BuiltPortraits.dressForRole(current, getPortraitRole(person));
        if (dressed.equals(current)) {
            return false;
        }
        person.setPortrait(dressed);
        return true;
    }

    /**
     * @param person a person
     *
     * @return the job that decides which uniforms suit them; all civilian professions share one
     */
    static PortraitRole getPortraitRole(Person person) {
        PersonnelRole role = person.getPrimaryRole();
        return switch (role) {
            case MEKWARRIOR -> PortraitRole.MEKWARRIOR;
            case LAM_PILOT -> PortraitRole.LAM_PILOT;
            case VEHICLE_CREW_GROUND, VEHICLE_CREW_NAVAL, VEHICLE_CREW_VTOL -> PortraitRole.VEHICLE_CREW;
            case AEROSPACE_PILOT -> PortraitRole.AEROSPACE_PILOT;
            case CONVENTIONAL_AIRCRAFT_PILOT -> PortraitRole.CONVENTIONAL_AIRCRAFT_CREW;
            case PROTOMEK_PILOT -> PortraitRole.PROTOMEK_PILOT;
            case BATTLE_ARMOUR -> person.isClanPersonnel() ? PortraitRole.ELEMENTAL : PortraitRole.BATTLE_ARMOR_PILOT;
            case SOLDIER -> PortraitRole.SOLDIER;
            case VESSEL_PILOT -> PortraitRole.VESSEL_PILOT;
            case VESSEL_GUNNER -> PortraitRole.VESSEL_GUNNER;
            case VESSEL_CREW -> PortraitRole.VESSEL_CREW;
            case VESSEL_NAVIGATOR -> PortraitRole.HYPERSPACE_NAVIGATOR;
            case MEK_TECH -> PortraitRole.MEK_TECH;
            case MECHANIC -> PortraitRole.MECHANIC;
            case AERO_TEK -> PortraitRole.AERO_TEK;
            case BA_TECH -> PortraitRole.BATTLE_ARMOR_TECH;
            case ASTECH -> PortraitRole.ASTECH;
            case DOCTOR -> PortraitRole.DOCTOR;
            case MEDIC -> PortraitRole.MEDIC;
            default -> role.isAdministrator() ? PortraitRole.ADMINISTRATOR : PortraitRole.CIVILIAN;
        };
    }
}
