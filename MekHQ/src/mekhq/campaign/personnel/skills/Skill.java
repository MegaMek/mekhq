/*
 * Copyright (c) 2009 Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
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
package mekhq.campaign.personnel.skills;

import static java.lang.Math.floor;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static megamek.common.options.OptionsConstants.UNOFFICIAL_SENSOR_GEEK;
import static mekhq.campaign.personnel.PersonnelOptions.*;
import static mekhq.campaign.personnel.skills.SkillModifierData.IGNORE_AGE;
import static mekhq.campaign.personnel.skills.SkillType.*;
import static mekhq.campaign.personnel.skills.enums.SkillAttribute.CHARISMA;
import static mekhq.campaign.personnel.skills.enums.SkillAttribute.INTELLIGENCE;
import static mekhq.campaign.personnel.skills.enums.SkillSubType.COMBAT_GUNNERY;
import static mekhq.campaign.personnel.skills.enums.SkillSubType.COMBAT_PILOTING;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.io.PrintWriter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.annotation.Nullable;
import megamek.codeUtilities.MathUtility;
import megamek.common.compute.Compute;
import megamek.common.enums.SkillLevel;
import megamek.common.rolls.TargetRoll;
import megamek.logging.MMLogger;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.InjuryEffect;
import mekhq.campaign.personnel.skills.enums.SkillAttribute;
import mekhq.campaign.randomEvents.personalities.Reasoning;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * As ov v0.1.9, we will be tracking a group of skills on the person. These skills will define personnel rather than
 * subtypes wrapped around pilots and teams. This will allow for considerably more flexibility in the kinds of personnel
 * available.
 * <p>
 * Four important characteristics will determine how each skill works
 * <p>
 * level - this is the level of the skill. By default, this will go from 0 to 10, but the max will be customizable.
 * These won't necessarily correspond to named levels (e.g. Green, Elite).
 * <p>
 * By assigning skill costs of 0 to some levels, these can basically be skipped and by assigning skill costs of -1, they
 * can be made inaccessible.
 * <p>
 * bonus - this is a bonus that the given person has for this skill which is separable from level. Primarily this allows
 * for rpg-style attribute bonuses to come into play.
 * <p>
 * target - this is the baseline target number for the skill when level and bonus are zero.
 * <p>
 * isCountUp - this is a boolean that defines whether this skill's target is a "roll greater than or equal to" (false)
 * or a rpg-style bonus to a roll (true)
 * <p>
 * The actual target number for a skill is given by
 * <p>
 * isCountUp: target + lvl + bonus !isCountUp: target - level - bonus
 * <p>
 * by clever manipulation of these values and skill costs in campaignOptions, players should be able to recreate any of
 * the rpg versions or their own homebrew system. The default setup will follow the core rule books (not aToW).
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class Skill {
    public static final int COUNT_UP_MAX_VALUE = 10;
    public static final int COUNT_DOWN_MIN_VALUE = 0;

    private static final String RESOURCE_BUNDLE = "mekhq.resources.Skill";
    private static final MMLogger logger = MMLogger.create(Skill.class);

    private SkillType type;
    private int level;
    private int bonus;
    private int xpProgress;
    private boolean hasNaturalAptitude;
    /** XP put towards gaining a Natural Aptitude in this skill, which reduces the cost of buying it. */
    private int naturalAptitudeXpProgress;

    protected Skill() {

    }

    public Skill(String type) {
        this.type = SkillType.getType(type);
        this.level = this.type.getLevelFromExperience(EXP_REGULAR);
    }

    public Skill(String type, int level, int bonus) {
        this(SkillType.getType(type), level, bonus, 0, false);
    }

    public Skill(SkillType type, int level, int bonus) {
        this(type, level, bonus, 0, false);
    }

    public Skill(SkillType type, int level, int bonus, int xpProgress, boolean hasNaturalAptitude) {
        this(type, level, bonus, xpProgress, hasNaturalAptitude, 0);
    }

    /**
     * @param type                      the skill type
     * @param level                     the skill level
     * @param bonus                     the skill bonus
     * @param xpProgress                XP put towards the next skill level
     * @param hasNaturalAptitude        whether the character has a Natural Aptitude in this skill
     * @param naturalAptitudeXpProgress XP put towards gaining a Natural Aptitude in this skill
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Skill(SkillType type, int level, int bonus, int xpProgress, boolean hasNaturalAptitude,
          int naturalAptitudeXpProgress) {
        this.type = type;
        this.level = level;
        this.bonus = bonus;
        this.xpProgress = xpProgress;
        this.hasNaturalAptitude = hasNaturalAptitude;
        this.naturalAptitudeXpProgress = max(0, naturalAptitudeXpProgress);
    }

    /**
     * Retrieves the maximum value that can be used for skills that count up.
     */
    public static int getCountUpMaxValue() {
        return COUNT_UP_MAX_VALUE;
    }

    /**
     * Retrieves the minimum value that can be used for skills that count down.
     */
    @Deprecated(since = "0.51.0", forRemoval = true)
    public static int getCountDownMaxValue() {
        return COUNT_DOWN_MIN_VALUE;
    }

    /**
     * @return {@code true} if the progression type is "count up", {@code false} otherwise.
     */
    public boolean isCountUp() {
        return type.isCountUp();
    }

    /**
     * Evaluates whether the current skill or attribute level is eligible for improvement based on progression type,
     * current value, and min-max limitations.
     *
     * <p>For a "count up" progression (increasing value), the improvement is valid only if the calculated skill value
     * is less than the defined maximum value. In contrast, for a "count down" progression (decreasing value), the
     * improvement is valid only if the calculated skill value is greater than the defined minimum value.</p>
     *
     * @return {@code true} if the current state satisfies the eligibility criteria for legal improvement based on the
     *       progression type; {@code false} otherwise.
     */
    public boolean isImprovementLegal() {
        if (isCountUp()) {
            return getSkillValue() < COUNT_UP_MAX_VALUE;
        } else {
            return getSkillValue() > COUNT_DOWN_MIN_VALUE;
        }
    }

    /**
     * Creates a new {@link Skill} from the given experience level and bonus.
     *
     * @param type            The {@link SkillType} name.
     * @param experienceLevel An experience level (e.g. {@link SkillType#EXP_GREEN}).
     * @param bonus           The bonus for the resulting {@link Skill}.
     *
     * @return A new {@link Skill} of the appropriate type, with a level based on {@code experienceLevel} and the bonus.
     */
    public static Skill createFromExperience(String type, int experienceLevel, int bonus) {
        SkillType skillType = SkillType.getType(type);
        int level = skillType.getLevelFromExperience(experienceLevel);
        return new Skill(skillType, level, bonus);
    }

    /**
     * Creates a new {@link Skill} with a randomized level.
     *
     * @param type            The {@link SkillType} name.
     * @param experienceLevel An experience level (e.g. {@link SkillType#EXP_GREEN}).
     * @param bonus           The bonus for the resulting {@link Skill}.
     * @param rollModifier    The roll modifier on a 1D6.
     *
     * @return A new {@link Skill} of the appropriate type, with a randomized level based on the experience level and a
     *       1D6 roll.
     */
    public static Skill randomizeLevel(String type, int experienceLevel, int bonus, int rollModifier) {
        SkillType skillType = SkillType.getType(type);
        int level = skillType.getLevelFromExperience(experienceLevel);

        int roll = Compute.d6() + rollModifier;
        if (roll < 2 && level > 0) {
            level--;
        } else if (roll > 5 && level < 10) {
            level++;
        }

        return new Skill(skillType, level, bonus);
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int l) {
        this.level = l;
    }

    public int getBonus() {
        return bonus;
    }

    public void setBonus(int b) {
        this.bonus = b;
    }

    public int getXpProgress() {
        return xpProgress;
    }

    public void changeXpProgress(int delta) {
        xpProgress = max(0, xpProgress + delta);
    }

    public boolean getHasNaturalAptitude() {
        return hasNaturalAptitude;
    }

    public void setHasNaturalAptitude(boolean hasNaturalAptitude) {
        this.hasNaturalAptitude = hasNaturalAptitude;
    }

    /**
     * @return the XP put towards gaining a Natural Aptitude in this skill
     *
     * @author Illiani
     * @since 0.51.01
     */
    public int getNaturalAptitudeXpProgress() {
        return naturalAptitudeXpProgress;
    }

    /**
     * Adds (or, with a negative delta, removes) XP put towards gaining a Natural Aptitude in this skill. Progress never
     * drops below zero.
     *
     * @param delta the XP to add
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void changeNaturalAptitudeXpProgress(int delta) {
        naturalAptitudeXpProgress = max(0, naturalAptitudeXpProgress + delta);
    }

    public SkillType getType() {
        return type;
    }

    /**
     * Calculates the final skill value for a character by applying progression rules, attribute modifiers, SPA (Special
     * Pilot Abilities) modifiers, and reputation, then clamps the value within the legal range for the skill type.
     *
     * <p>The calculation sequence is as follows:</p>
     * <ul>
     *   <li>SPA modifiers are determined based on the provided character options and reputation value.</li>
     *   <li>Attribute modifiers relevant to the skill type are computed using the given attributes.</li>
     *   <li>For "count up" progression, the summed result is capped at the maximum allowed value.</li>
     *   <li>For "count down" progression, the result is floored at the minimum allowed value.</li>
     * </ul>
     *
     * <p>The reputation value is included as part of the modifiers to the skill value.</p>
     *
     * @param skillModifierData the {@link SkillModifierData} containing information about modifiers that affect this
     *                          skill. Obtained using {@link Person#getSkillModifierData(boolean, boolean, LocalDate)}
     *                          or {@link Person#getSkillModifierData()}
     *
     * @return the calculated final skill value, after applying all modifiers and bounds
     */
    public int getFinalSkillValue(SkillModifierData skillModifierData) {
        return getFinalSkillValue(skillModifierData, 0);
    }

    /**
     * As {@link #getFinalSkillValue(SkillModifierData)}, but also applies the combat Chassis Familiarity bonus the
     * caller has already computed for this skill's role (piloting or gunnery) from the crew member's familiarity and
     * the active {@code FamiliarityMode}. The bonus may be negative (Hard mode). Pass {@code 0} for no bonus.
     *
     * @param skillModifierData the modifiers that affect this skill
     * @param familiarityBonus  the (signed) chassis familiarity bonus for this skill's role
     *
     * @return the calculated final skill value, after applying all modifiers and bounds
     */
    public int getFinalSkillValue(SkillModifierData skillModifierData, int familiarityBonus) {
        int modifiers = getModifiers(skillModifierData, familiarityBonus);

        // Equipment-kit bonuses modify the skill check only, never the underlying skill level: they are applied here at
        // the final skill value but deliberately kept out of getModifiers(), so getTotalSkillLevel()/getExperienceLevel()
        // (a character's rating) do not pick them up.
        modifiers += skillModifierData.equipmentKitBonuses().getOrDefault(type.getName(), 0);

        if (isCountUp()) {
            return min(COUNT_UP_MAX_VALUE, getSkillValue() + modifiers);
        } else {
            return max(COUNT_DOWN_MIN_VALUE, getSkillValue() - modifiers);
        }
    }

    public String getSkillTargetNumber(SkillModifierData skillModifierData, int familiarityBonus) {
        if (isCountUp()) {
            return "+" + getFinalSkillValue(skillModifierData, familiarityBonus);
        } else {
            return getFinalSkillValue(skillModifierData, familiarityBonus) + "+";
        }
    }

    /**
     * Calculates the skill modifiers for the current skill type based on the character's SPAs.
     *
     * <p><b>Usage:</b> Positive modifiers make the skill check easier, negative make it harder.</p>
     *
     * @param characterOptions The {@link PersonnelOptions} with the character's attributes and options.
     * @param reputation       The character's reputation
     *
     * @return The calculated skill modifier for the current skill type.
     */
    public int getSPAModifiers(PersonnelOptions characterOptions, int reputation) {
        return getSPAModifiers(characterOptions, reputation, 0);
    }

    /**
     * As {@link #getSPAModifiers(PersonnelOptions, int)}, but also adds the combat Chassis Familiarity bonus the caller
     * has already computed for this skill's role (piloting or gunnery); it applies only to combat piloting/gunnery
     * skills and may be negative (Hard mode). Pass {@code 0} for no bonus.
     *
     * @param characterOptions the character's options and special traits
     * @param reputation       the character's reputation
     * @param familiarityBonus the (signed) chassis familiarity bonus for this skill's role
     *
     * @return the calculated skill modifier for the current skill type
     */
    public int getSPAModifiers(PersonnelOptions characterOptions, int reputation, int familiarityBonus) {
        int modifier = 0;

        if (characterOptions == null) {
            logger.warn("Character options are null. Cannot calculate SPA Modifiers.", new Exception());
            return modifier;
        }

        final boolean hasReligiousFanaticism = characterOptions.booleanOption(COMPULSION_RELIGIOUS_FANATICISM);

        String name = type.getName();
        // Reputation and Alternate ID
        if (Objects.equals(name, S_NEGOTIATION) ||
                  Objects.equals(name, S_PROTOCOLS) ||
                  Objects.equals(name, S_STREETWISE)) {
            if (characterOptions.booleanOption(ATOW_ALTERNATE_ID) && reputation < 0) {
                reputation = min(0, reputation + 2);
            }

            modifier += reputation;
        }

        // Animal Empathy and Animal Antipathy
        if (Objects.equals(name, S_ANIMAL_HANDLING)) {
            if (characterOptions.booleanOption(FLAW_ANIMAL_ANTIPATHY)) {
                modifier -= 2;
            }

            if (characterOptions.booleanOption(ATOW_ANIMAL_EMPATHY)) {
                modifier += 2;
            }
        }

        // Houdini
        if (Objects.equals(name, S_ESCAPE_ARTIST)) {
            if (characterOptions.booleanOption(UNOFFICIAL_HOUDINI)) {
                modifier += 2;
            }
        }

        // Master Impersonator
        if (Objects.equals(name, S_DISGUISE)) {
            if (characterOptions.booleanOption(UNOFFICIAL_MASTER_IMPERSONATOR)) {
                modifier += 2;
            }
        }

        // Counterfeiter
        if (Objects.equals(name, S_FORGERY)) {
            if (characterOptions.booleanOption(UNOFFICIAL_COUNTERFEITER)) {
                modifier += 2;
            }
        }

        // Natural Thespian
        if (Objects.equals(name, S_ACTING)) {
            if (characterOptions.booleanOption(UNOFFICIAL_NATURAL_THESPIAN)) {
                modifier += 2;
            }
        }

        // Pick Pocket
        if (Objects.equals(name, S_SLEIGHT_OF_HAND)) {
            if (characterOptions.booleanOption(UNOFFICIAL_PICK_POCKET)) {
                modifier += 2;
            }
        }

        // Attractive, Unattractive, Freakish Strength, some compulsions
        if (type.hasAttribute(CHARISMA)) {
            if (characterOptions.booleanOption(FLAW_UNATTRACTIVE)) {
                modifier -= 2;
            }

            if (characterOptions.booleanOption(MUTATION_FREAKISH_STRENGTH)) {
                modifier -= 2;
            }

            if (characterOptions.booleanOption(MADNESS_CLINICAL_PARANOIA)) {
                modifier -= 2;
            }

            if (hasReligiousFanaticism) {
                modifier -= 1;
            }

            if (characterOptions.booleanOption(ATOW_ATTRACTIVE)) {
                modifier += 2;
            }
        }

        // Illiterate
        if (type.hasAttribute(INTELLIGENCE)) {
            if (characterOptions.booleanOption(FLAW_ILLITERATE)) {
                modifier -= 4;
            }
        }

        // Poor Hearing, Good Hearing, Poor Vision, Good Vision, Sixth Sense, Cat Girl
        if (Objects.equals(name, S_PERCEPTION)) {
            if (characterOptions.booleanOption(FLAW_POOR_HEARING)) {
                modifier -= 1;
            }

            if (characterOptions.booleanOption(ATOW_GOOD_HEARING)) {
                modifier += 1;
            }

            if (characterOptions.booleanOption(MUTATION_CAT_GIRL)) {
                modifier += 1;
            }

            if (characterOptions.booleanOption(MUTATION_CAT_GIRL_UNOFFICIAL)) {
                modifier += 1;
            }

            if (characterOptions.booleanOption(FLAW_POOR_VISION)) {
                modifier -= 1;
            }

            if (characterOptions.booleanOption(ATOW_GOOD_VISION)) {
                modifier += 1;
            }

            if (characterOptions.booleanOption(ATOW_SIXTH_SENSE)) {
                modifier += 3;
            }
        }

        // Introvert, Gregarious
        if (Objects.equals(name, S_ACTING) || Objects.equals(name, S_NEGOTIATION)) {
            if (characterOptions.booleanOption(FLAW_INTROVERT)) {
                modifier -= 1;
            }

            if (characterOptions.booleanOption(ATOW_GREGARIOUS)) {
                modifier += 1;
            }
        }

        // Impatient, Patient
        if (type.isAffectedByImpatientOrPatient()) {
            if (characterOptions.booleanOption(FLAW_IMPATIENT)) {
                modifier -= 1;
            }

            if (characterOptions.booleanOption(ATOW_PATIENT)) {
                modifier += 1;
            }
        }

        // Gremlins, Tech Empathy
        if (type.isAffectedByGremlinsOrTechEmpathy()) {
            if (characterOptions.booleanOption(FLAW_IMPATIENT)) {
                modifier -= 1;
            }

            if (characterOptions.booleanOption(ATOW_PATIENT)) {
                modifier += 1;
            }
        }

        // Trivial Compulsion - Religious Fanaticism
        if (Objects.equals(S_INTEREST_THEOLOGY, name)) {
            if (hasReligiousFanaticism) {
                modifier += 2;
            }
        }

        // Sensor Geek
        if (Objects.equals(S_SENSOR_OPERATIONS, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_SENSOR_GEEK)) {
                modifier += 2;
            }
        }

        // Tracking
        if (Objects.equals(S_TRACKING, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_RANGER)) {
                modifier += 1;
            }
        }

        // Stealth
        if (Objects.equals(S_STEALTH, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_GHOST)) {
                modifier += 1;
            }

            if (characterOptions.booleanOption(UNOFFICIAL_LOUD_MOUTH)) {
                modifier -= 1;
            }
        }

        // Appraisal
        if (Objects.equals(S_APPRAISAL, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_BARGAIN_HUNTER)) {
                modifier += 2;
            }
        }

        // Surgery/Any
        if (Objects.equals(S_SURGERY, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_SHAKEY_SCALPEL)) {
                modifier -= 2;
            }
            if (characterOptions.booleanOption(UNOFFICIAL_PAPER_SURGEON)) {
                modifier -= 2;
            }
        }

        // Training
        if (Objects.equals(S_TRAINING, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_PATIENT_EDUCATOR)) {
                modifier += 2;
            }
        }

        // Communications/Any
        if (Objects.equals(S_COMMUNICATIONS, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_RADIO_HOBBYIST)) {
                modifier += 2;
            }
        }

        // Administration
        if (Objects.equals(S_ADMIN, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_LOSES_PAPERWORK)) {
                modifier -= 2;
            }
        }

        // Art/Cooking
        if (Objects.equals(S_ART_COOKING, name)) {
            if (characterOptions.booleanOption(UNOFFICIAL_SPICE_IS_RIGHT)) {
                modifier += 2;
            }
            if (characterOptions.booleanOption(UNOFFICIAL_KITCHEN_MENACE)) {
                modifier -= 2;
            }
        }

        // Tech Specialist SPAs: a technician who specializes in one granular Tech/... discipline gets +1 to it and -1 to
        // every other specialist discipline. The abilities are mutually exclusive, so at most one is ever set.
        String techSpecialistSpa = TECH_SPECIALIST_SPA_BY_SKILL.get(name);
        if (techSpecialistSpa != null) {
            if (characterOptions.booleanOption(techSpecialistSpa)) {
                modifier += 1;
            } else if (hasAnyTechSpecialistSpa(characterOptions)) {
                modifier -= 1;
            }
        }

        // Chassis Familiarity (combat): the caller supplies the bonus already computed for this skill's role (piloting
        // or gunnery) from the crew member's familiarity and the active FamiliarityMode; it may be negative (Hard
        // mode). It applies to every skill a unit is driven or fought with - which is exactly the combat
        // piloting/gunnery subtypes, covering Anti-Mek and Gunnery/ProtoMek alongside Piloting/Mek, the infantry
        // gunnery skills alongside Small Arms, and Artillery. Support and roleplay skills never receive it.
        if ((familiarityBonus != 0) && isCombatPilotingOrGunnery()) {
            modifier += familiarityBonus;
        }

        return modifier;
    }

    /**
     * Maps each granular Tech/... specialist skill name to the Tech Specialist SPA that boosts it. A person holding the
     * SPA for one skill gets +1 to that skill and -1 to every other skill in this map (see
     * {@link #getSPAModifiers(PersonnelOptions, int, int)}).
     */
    static final Map<String, String> TECH_SPECIALIST_SPA_BY_SKILL = Map.of(
          S_TECH_ELECTRONIC, TECH_SPECIALIST_ELECTRONIC,
          S_TECH_NUCLEAR, TECH_SPECIALIST_NUCLEAR,
          S_TECH_AERONAUTICS, TECH_SPECIALIST_AERONAUTICS,
          S_TECH_MECHANICAL, TECH_SPECIALIST_MECHANICAL,
          S_TECH_MYOMER, TECH_SPECIALIST_MYOMER,
          S_TECH_JETS, TECH_SPECIALIST_JETS,
          S_TECH_WEAPONS, TECH_SPECIALIST_WEAPONS,
          S_TECH_CYBERNETICS, TECH_SPECIALIST_CYBERNETICS);

    /** Whether the character holds any Tech Specialist SPA (they are mutually exclusive, so at most one). */
    private static boolean hasAnyTechSpecialistSpa(PersonnelOptions characterOptions) {
        for (String spa : TECH_SPECIALIST_SPA_BY_SKILL.values()) {
            if (characterOptions.booleanOption(spa)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return {@code true} if this skill is one a unit is piloted or shot with, and so is eligible for the combat
     *       Chassis Familiarity bonus
     */
    private boolean isCombatPilotingOrGunnery() {
        return type.isSubTypeOf(COMBAT_PILOTING) || type.isSubTypeOf(COMBAT_GUNNERY);
    }


    /**
     * Calculates the total attribute modifier for a given skill type based on the character's attributes and applies
     * the modifiers to the target roll.
     *
     * <p>This method retrieves the attributes linked to the specified {@link SkillType} and calculates
     * the total contribution of their modifiers to the target roll. Each attribute's score is converted into an
     * individual modifier using {@link #getIndividualAttributeModifier(int)}, and the modifier is then added to
     * both:</p>
     *
     * <ul>
     *   <li>The total attribute modifier (returned by the method), and</li>
     *   <li>The {@link TargetRoll}, where the attribute modifier is applied as a negative value.</li>
     * </ul>
     *
     * <p>Attributes that are set to {@link SkillAttribute#NO_ATTRIBUTE} are ignored during this process.</p>
     *
     * <p>The calculated attribute modifiers are applied directly to the {@link TargetRoll} using
     * {@link TargetRoll#addModifier(int, String)}, where the negative modifier is associated with the
     * attribute's label.</p>
     *
     * @param targetNumber        the {@link TargetRoll} representing the current target number, which will be adjusted
     *                            based on the character's attribute modifiers
     * @param characterAttributes the {@link Attributes} object representing the character's raw attribute scores that
     *                            determine the skill check modifiers
     * @param skillType           the {@link SkillType} being assessed, whose linked attributes contribute to the total
     *                            modifier calculation
     *
     * @return the total attribute modifier calculated for the given skill type, which is the sum of the individual
     *       modifiers for each linked attribute. If any of the parameters are {@code null} returns 0.
     *
     * @author Illiani
     * @since 0.50.05
     */
    public static int getTotalAttributeModifier(TargetRoll targetNumber, final Attributes characterAttributes,
          final SkillType skillType, final List<InjuryEffect> injuryEffects, final PersonnelOptions options,
          int characterAge) {
        if (targetNumber == null || characterAttributes == null || skillType == null) {
            return 0;
        }

        List<SkillAttribute> linkedAttributes = List.of(skillType.getFirstAttribute(), skillType.getSecondAttribute());

        int totalModifier = 0;
        for (SkillAttribute attribute : linkedAttributes) {
            if (attribute == SkillAttribute.NO_ATTRIBUTE) {
                continue;
            }

            int attributeScore = characterAttributes.getAdjustedAttributeScore(attribute,
                  injuryEffects,
                  options,
                  characterAge);
            int attributeModifier = getIndividualAttributeModifier(attributeScore);
            totalModifier += attributeModifier;
            targetNumber.addModifier(-attributeModifier, attribute.getLabel());
        }

        return totalModifier;
    }

    /**
     * Calculates the individual attribute modifier for a given attribute score.
     *
     * <p>The modification is based on a predefined scale, with higher scores providing positive modifiers and lower
     * scores providing negative modifiers.</p>
     *
     * @param attributeScore the score of the attribute
     *
     * @return the attribute modifier for the given score
     *
     * @author Illiani
     * @since 0.50.05
     */
    public static int getIndividualAttributeModifier(int attributeScore) {
        int actualScore = max(attributeScore, 0);

        return switch (actualScore) { // ATOW pg 41
            case 0 -> -4;
            case 1 -> -2;
            case 2, 3 -> -1;
            case 4, 5, 6 -> 0;
            case 7, 8, 9 -> 1;
            case 10 -> 2;
            default -> min(5, (int) floor((double) actualScore / 3));
        };
    }

    /**
     * Calculates the raw skill value based on the skill type's progression rules, level, bonus, and aging modifier.
     *
     * <p>This method determines the skill value using the following logic:</p>
     * <ul>
     *     <li>If the progression type is "count up," the value is calculated by adding the target value, level, and
     *     bonus. If the aging modifier is set, it is also added to the result.</li>
     *     <li>If the progression type is "count down," the value is calculated by subtracting the level and bonus from
     *     the target value. If the aging modifier is set, it is also subtracted from the result.</li>
     * </ul>
     *
     * @return the calculated raw skill value, including the type's target value, level, bonus, and (when applicable)
     *       the aging modifier.
     */
    private int getSkillValue() {
        int baseValue = type.getTarget();
        int valueAdjustment = isCountUp() ? level + bonus : -level - bonus;

        return baseValue + valueAdjustment;
    }

    /**
     * Calculates the total skill level for a character, factoring in the level, bonuses, aging modifiers, SPA
     * modifiers, and attribute modifiers.
     *
     * <p>The total skill level is determined by summing:</p>
     * <ul>
     *   <li>The base level of the skill, any additional bonuses, and any modifiers due to aging.</li>
     *   <li>SPA modifiers based on the provided character options and reputation.</li>
     *   <li>Attribute-based modifiers relevant to the skill type derived from the character's attributes.</li>
     * </ul>
     *
     * @param skillModifierData the {@link SkillModifierData} containing information about modifiers that affect this
     *                          skill. Obtained using {@link Person#getSkillModifierData(boolean, boolean, LocalDate)}
     *                          or {@link Person#getSkillModifierData()}
     *
     * @return the complete skill level after all relevant modifiers have been applied
     *
     * @author Illiani
     * @since 0.50.06
     */
    public int getTotalSkillLevel(@Nullable SkillModifierData skillModifierData) {
        if (skillModifierData == null) {
            skillModifierData = new SkillModifierData(new PersonnelOptions(),
                  new Attributes(),
                  0,
                  new ArrayList<>(),
                  IGNORE_AGE,
                  Map.of());
        }

        int baseValue = level + bonus;

        int modifiers = getModifiers(skillModifierData);

        return baseValue + modifiers;
    }

    /**
     * Calculates the total modifiers for a character based on their SPA (Special Pilot Abilities), attributes, possible
     * illiteracy penalty, and reputation.
     *
     * @param skillModifierData the {@link SkillModifierData} containing information about modifiers that affect this
     *                          skill. Obtained using {@link Person#getSkillModifierData(boolean, boolean, LocalDate)}
     *                          or {@link Person#getSkillModifierData()}
     *
     * @return the sum of SPA modifiers, attribute-based modifiers, and any additional penalty (such as for illiteracy)
     *
     * @author Illiani
     * @since 0.50.07
     */
    private int getModifiers(SkillModifierData skillModifierData) {
        return getModifiers(skillModifierData, 0);
    }

    private int getModifiers(SkillModifierData skillModifierData, int familiarityBonus) {
        int spaModifiers = getSPAModifiers(skillModifierData.characterOptions(),
              skillModifierData.adjustedReputation(), familiarityBonus);
        int attributeModifiers = getTotalAttributeModifier(new TargetRoll(), skillModifierData.attributes(), type,
              skillModifierData.injuryEffects(), skillModifierData.characterOptions(), skillModifierData.age());
        int totalInjuryModifier = getTotalInjuryModifier(skillModifierData, type);

        // Equipment-kit bonuses are intentionally NOT summed here: they modify a skill check (the final skill value)
        // but not the character's skill level or experience rating. See getFinalSkillValue().
        return spaModifiers + attributeModifiers + totalInjuryModifier;
    }

    public static int getTotalInjuryModifier(SkillModifierData skillModifierData, SkillType type) {
        int totalInjuryModifier = 0;
        for (InjuryEffect injuryEffect : skillModifierData.injuryEffects()) {
            int perceptionModifier = type.getName().equals(S_PERCEPTION) ? injuryEffect.getPerceptionModifier() : 0;
            int survivalModifier = type.getName().equals(S_SURVIVAL) ? injuryEffect.getSurvivalModifier() : 0;
            int actingModifier = type.getName().equals(S_ACTING) ? injuryEffect.getActingModifier() : 0;
            int negotiationModifier = type.getName().equals(S_NEGOTIATION) ? injuryEffect.getNegotiationModifier() : 0;
            int leadershipModifier = type.getName().equals(S_LEADER) ? injuryEffect.getLeadershipModifier() : 0;
            int interrogationModifier = type.getName().equals(S_INTERROGATION) ?
                                              injuryEffect.getInterrogationModifier() :
                                              0;
            int acrobaticsModifier = type.getName().equals(S_ACROBATICS) ? injuryEffect.getInterrogationModifier() : 0;

            totalInjuryModifier += perceptionModifier +
                                         survivalModifier +
                                         actingModifier +
                                         negotiationModifier +
                                         leadershipModifier +
                                         interrogationModifier +
                                         acrobaticsModifier;
        }
        return totalInjuryModifier;
    }

    public void improve() {
        if (level >= NUM_LEVELS - 1) {
            // Can't improve past the max
            return;
        }
        level = level + 1;
        // if the cost for the next level is zero (or less than zero), then
        // keep improve until you hit a non-zero cost
        if (type.getCost(level) <= 0) {
            improve();
        }
    }

    /**
     * Calculates the cost required to improve this skill to a higher level.
     *
     * <p>This method iterates through skill levels starting from the current level and returns
     * the cost for the next valid level if it exists.</p>
     *
     * <p><b>Usage:</b> For most use cases you probably want to call {@code getCostToImprove(String)} from a
     * {@link Person} object, as that will factor in things like {@link Reasoning}.</p>
     *
     * @return the cost to improve the skill, or 0 if no valid level with a positive cost is found.
     */
    public int getCostToImprove() {
        int cost = 0;
        int i = 1;
        while (cost <= 0 && (level + i) < NUM_LEVELS) {
            cost = type.getCost(level + i);
            ++i;
        }

        return cost;
    }

    /**
     * Determines the {@link SkillLevel} of a character based on their options, attributes, and reputation.
     *
     * <p>This method calculates the experience level index using the provided {@code characterOptions},
     * {@code attributes}, and {@code reputation}, and returns the corresponding {@link SkillLevel} from the
     * {@link Skills#SKILL_LEVELS} array. The returned value represents the skill proficiency tier for the given
     * parameters.</p>
     *
     * @param skillModifierData the {@link SkillModifierData} containing information about modifiers that affect this
     *                          skill. Obtained using {@link Person#getSkillModifierData(boolean, boolean, LocalDate)}
     *                          or {@link Person#getSkillModifierData()}
     *
     * @return the corresponding {@link SkillLevel} for the evaluated experience level
     */
    public SkillLevel getSkillLevel(SkillModifierData skillModifierData) {
        int experienceLevel = getExperienceLevel(skillModifierData);

        return SkillType.skillLevelFromExperienceLevel(experienceLevel);
    }

    /**
     * Calculates and returns the experience level for this skill based on the given personnel options, attributes, and
     * reputation.
     *
     * <p>This method uses the specified character's options, attributes, and reputation to
     * determine the total skill level and then delegates to the skill type to derive the corresponding experience
     * level.</p>
     *
     * @param skillModifierData the {@link SkillModifierData} containing information about modifiers that affect this
     *                          skill. Obtained using {@link Person#getSkillModifierData(boolean, boolean, LocalDate)}
     *                          or {@link Person#getSkillModifierData()}
     *
     * @return the computed experience level as determined by the underlying skill type
     *
     * @author Illiani
     * @since 0.50.06
     */
    public int getExperienceLevel(@Nullable SkillModifierData skillModifierData) {
        int totalSkillLevel = getTotalSkillLevel(skillModifierData);
        return type.getExperienceLevel(totalSkillLevel);
    }

    /**
     * Returns a string representation of the object using default parameters.
     *
     * <p>This method calls {@link #toString(SkillModifierData)} with a default
     * {@link PersonnelOptions} instance and a reputation value of {@code 0}.</p>
     *
     * <p><b>Usage:</b> Generally you want to use the above-cited method, and pass in the character's SPAs and
     * Reputation. As those can have an effect on the skill's Target Number. If you don't care about SPAs and
     * Reputation, though, this method is great shortcut.</p>
     *
     * @return A string representation of the object based on default options and reputation.
     */
    @Override
    public String toString() {
        SkillModifierData skillModifierData = new SkillModifierData(new PersonnelOptions(), new Attributes(),
              0, new ArrayList<>(), IGNORE_AGE, Map.of());
        return toString(skillModifierData);
    }

    /**
     * Returns a string representation of the object based on the given parameters.
     *
     * <ul>
     *   <li>If {@link #isCountUp()} is {@code true}, the final skill value is prefixed with a plus sign (<code>+</code>).</li>
     *   <li>Otherwise, the final skill value is suffixed with a plus sign (<code>+</code>).</li>
     * </ul>
     *
     * @param skillModifierData the {@link SkillModifierData} containing information about modifiers that affect this
     *                          skill. Obtained using {@link Person#getSkillModifierData(boolean, boolean, LocalDate)}
     *                          or {@link Person#getSkillModifierData()}
     *
     * @return A string representation of the calculated final skill value, formatted depending on the state of
     *       {@link #isCountUp()}.
     *
     * @see #isCountUp()
     * @see #getFinalSkillValue(SkillModifierData)
     */
    public String toString(SkillModifierData skillModifierData) {
        return toString(skillModifierData, 0);
    }

    /**
     * As {@link #toString(SkillModifierData)}, but the target number also includes the combat Chassis Familiarity
     * bonus the caller has computed for this skill in the character's assigned unit. The skill level and experience
     * label are left as they are: familiarity changes how well the character handles one chassis, not how skilled they
     * are.
     *
     * @param skillModifierData the modifiers that affect this skill
     * @param familiarityBonus  the (signed) chassis familiarity bonus for this skill; pass {@code 0} for none
     *
     * @return the target number followed by the skill level and experience label
     *
     * @author Illiani
     * @since 0.51.01
     */
    public String toString(SkillModifierData skillModifierData, int familiarityBonus) {
        String display = getSkillTargetNumber(skillModifierData, familiarityBonus);

        int baseSkillLevel = level;
        int totalSkillLevel = getTotalSkillLevel(skillModifierData);
        SkillLevel skillLevel = getSkillLevel(skillModifierData);
        String skillLevelLabel = skillLevel.getShortName();
        if (baseSkillLevel != totalSkillLevel) {
            display += String.format(" (<s><font color='gray'>%d</font></s> %d %s)",
                  baseSkillLevel, totalSkillLevel, skillLevelLabel);
        } else {
            display += String.format(" (%d %s)", baseSkillLevel, skillLevelLabel);
        }

        return display;
    }

    /**
     * Creates an HTML-formatted tooltip string for the skill, incorporating flavor text, aging modifiers, SPA
     * modifiers, and linked attribute modifiers. The content is constructed using resource bundle formatting and the
     * provided personnel options, attribute values, and reputation adjustment.
     *
     * @param skillModifierData the {@link SkillModifierData} containing information about modifiers that affect this
     *                          skill. Obtained using {@link Person#getSkillModifierData(boolean, boolean, LocalDate)}
     *                          or {@link Person#getSkillModifierData()}
     *
     * @return an HTML-formatted string representing the generated skill tooltip
     *
     * @author Illiani
     * @since 0.50.06
     */
    public String getTooltip(SkillModifierData skillModifierData) {
        return getTooltip(skillModifierData, 0);
    }

    /**
     * As {@link #getTooltip(SkillModifierData)}, but also lists the combat Chassis Familiarity bonus the caller has
     * computed for this skill in the character's assigned unit, when there is one.
     *
     * @param skillModifierData the modifiers that affect this skill
     * @param familiarityBonus  the (signed) chassis familiarity bonus for this skill; pass {@code 0} for none
     *
     * @return an HTML-formatted string representing the generated skill tooltip
     *
     * @author Illiani
     * @since 0.51.01
     */
    public String getTooltip(SkillModifierData skillModifierData, int familiarityBonus) {
        StringBuilder tooltip = new StringBuilder();

        String flavorText = getType().getFlavorText(false, false);
        if (!flavorText.isBlank()) {
            tooltip.append(flavorText).append("<br><br>");
        }

        if (hasNaturalAptitude) {
            tooltip.append(getTextAt(RESOURCE_BUNDLE, "tooltip.naturalAptitude")).append("<br><br>");
        }

        if (bonus != 0) {
            tooltip.append(getFormattedTextAt(RESOURCE_BUNDLE,
                  "tooltip.format.bonus",
                  (bonus > 0 ? "+" : "") + bonus));
        }

        int spaModifier = getSPAModifiers(skillModifierData.characterOptions(), skillModifierData.adjustedReputation());
        if (spaModifier != 0) {
            tooltip.append(getFormattedTextAt(RESOURCE_BUNDLE,
                  "tooltip.format.spa",
                  (spaModifier > 0 ? "+" : "") + spaModifier));
        }

        int injuryModifier = getTotalInjuryModifier(skillModifierData, type);
        if (injuryModifier != 0) {
            tooltip.append(getFormattedTextAt(RESOURCE_BUNDLE,
                  "tooltip.format.injury",
                  (injuryModifier > 0 ? "+" : "") + injuryModifier));
        }

        if ((familiarityBonus != 0) && isCombatPilotingOrGunnery()) {
            tooltip.append(getFormattedTextAt(RESOURCE_BUNDLE,
                  "tooltip.format.chassisFamiliarity",
                  (familiarityBonus > 0 ? "+" : "") + familiarityBonus));
        }

        Attributes attributes = skillModifierData.attributes();
        List<InjuryEffect> activeInjuryEffects = skillModifierData.injuryEffects();
        SkillAttribute firstLinkedAttribute = type.getFirstAttribute();
        PersonnelOptions options = skillModifierData.characterOptions();
        int firstLinkedAttributeModifier = attributes.getAttributeModifier(firstLinkedAttribute,
              activeInjuryEffects,
              options,
              skillModifierData.age());
        String additionSymbol = getTextAt(RESOURCE_BUNDLE, "tooltip.format.addition");
        tooltip.append(getFormattedTextAt(RESOURCE_BUNDLE,
              "tooltip.format.linkedAttribute",
              firstLinkedAttribute.getLabel(),
              (firstLinkedAttributeModifier > 0 ? additionSymbol : "") + firstLinkedAttributeModifier));

        SkillAttribute secondLinkedAttribute = type.getSecondAttribute();
        if (secondLinkedAttribute != SkillAttribute.NO_ATTRIBUTE) {
            int secondLinkedAttributeModifier = attributes.getAttributeModifier(secondLinkedAttribute,
                  activeInjuryEffects, options, skillModifierData.age());
            tooltip.append(getFormattedTextAt(RESOURCE_BUNDLE,
                  "tooltip.format.linkedAttribute",
                  secondLinkedAttribute.getLabel(),
                  (secondLinkedAttributeModifier > 0 ? additionSymbol : "") + secondLinkedAttributeModifier));
        }

        return tooltip.toString();
    }

    public void writeToXML(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "skill");
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "type", type.getName());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "level", level);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "bonus", bonus);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "xpProgress", xpProgress);
        if (hasNaturalAptitude) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "hasNaturalAptitude", true);
        }
        if (naturalAptitudeXpProgress > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "naturalAptitudeXpProgress", naturalAptitudeXpProgress);
        }
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "skill");
    }

    public static Skill generateInstanceFromXML(final Node wn) {
        Skill retVal = null;

        try {
            retVal = new Skill();

            // Okay, now load Skill-specific fields!
            NodeList nl = wn.getChildNodes();

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);

                if (wn2.getNodeName().equalsIgnoreCase("type")) {
                    String text = wn2.getTextContent();
                    retVal.type = SkillType.getType(text);
                } else if (wn2.getNodeName().equalsIgnoreCase("level")) {
                    retVal.level = MathUtility.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("bonus")) {
                    retVal.bonus = MathUtility.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("xpProgress")) {
                    retVal.xpProgress = MathUtility.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("hasNaturalAptitude")) {
                    retVal.hasNaturalAptitude = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("naturalAptitudeXpProgress")) {
                    retVal.naturalAptitudeXpProgress = max(0, MathUtility.parseInt(wn2.getTextContent()));
                }
            }
        } catch (Exception ex) {
            logger.error("", ex);
        }

        return retVal;
    }

    public void updateType() {
        type = SkillType.getType(type.getName());
    }
}
