/*
 * Copyright (c) 2009 Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
 * Copyright (C) 2014-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.personnel;

import java.io.FileInputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Vector;

import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.codeUtilities.MathUtility;
import megamek.common.TechConstants;
import megamek.common.enums.Faction;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.Mounted;
import megamek.common.equipment.WeaponType;
import megamek.common.options.IOption;
import megamek.common.util.weightedMaps.WeightedIntMap;
import megamek.common.weapons.attacks.InfantryAttack;
import megamek.common.weapons.autoCannons.ACWeapon;
import megamek.common.weapons.autoCannons.LBXACWeapon;
import megamek.common.weapons.autoCannons.UACWeapon;
import megamek.common.weapons.bayWeapons.BayWeapon;
import megamek.common.weapons.infantry.InfantryWeapon;
import megamek.logging.MMLogger;
import mekhq.Utilities;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.skills.Skills;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * This object will serve as a wrapper for a specific pilot special ability. In the actual person object we will use
 * PersonnelOptions, so these objects will not get written to actual personnel. Instead, we will keep track of a full
 * static hash of SPAs that will contain important information on XP costs and pre-reqs that can be looked up to see if
 * a person is eligible for a particular option. All of this will be customizable via an external XML file that can be
 * user selected in the campaign options (and possibly user editable).
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class SpecialAbility {
    private static final MMLogger LOGGER = MMLogger.create(SpecialAbility.class);

    // Keys for miscellaneous prerequisites (i.e. not skill or ability)
    private static final String PREREQ_MISC_CLAN_PILOT = "clanperson";
    private static String SPA_DIRECTORY = "data/universe/defaultspa.xml";
    private static String TEST_DIRECTORY = "testresources/data/universe/defaultspa_test.xml";

    private static Map<String, SpecialAbility> specialAbilities = new HashMap<>();
    private static final Map<String, SpecialAbility> defaultSpecialAbilities = new HashMap<>();

    private static final Version REMOVE_ABILITIES_REPAIR_VERSION = new Version("0.51.02");

    private String displayName;
    private String lookupName;
    private String desc;

    private int xpCost;
    private boolean originOnly; // This determines if the SPA is excluded from post-character creation award generation

    // this determines how much weight to give this SPA when creating new personnel
    private int weight;

    // prerequisite skills and options
    private Vector<String> prereqAbilities;
    private Vector<SkillPrerequisite> prereqSkills;
    private Map<String, String> prereqMisc;

    // these are abilities that will disqualify the person from getting the current
    // ability
    private Vector<String> invalidAbilities;

    // these are abilities that should be removed if the person gets this ability
    // (typically this is a lower value ability on the same chain (e.g. Cluster
    // Hitter removed when you get Cluster Master)
    private Vector<String> removeAbilities;

    // For custom SPAs of type CHOICE the legal values need to be provided.
    private Vector<String> choiceValues;

    public SpecialAbility() {
        this("unknown");
    }

    public SpecialAbility(String name) {
        this(name, "", "");
    }

    public SpecialAbility(String name, String display, String description) {
        lookupName = name;
        displayName = display;
        desc = description;
        prereqAbilities = new Vector<>();
        invalidAbilities = new Vector<>();
        removeAbilities = new Vector<>();
        choiceValues = new Vector<>();
        prereqSkills = new Vector<>();
        prereqMisc = new HashMap<>();
        xpCost = 1;
        originOnly = false;
        weight = 1;
    }

    @Override
    @SuppressWarnings(value = "unchecked")
    public SpecialAbility clone() {
        SpecialAbility clone = new SpecialAbility(lookupName);
        clone.displayName = this.displayName;
        clone.desc = this.desc;
        clone.xpCost = this.xpCost;
        clone.originOnly = this.originOnly;
        clone.weight = this.weight;
        clone.prereqAbilities = (Vector<String>) this.prereqAbilities.clone();
        clone.invalidAbilities = (Vector<String>) this.invalidAbilities.clone();
        clone.removeAbilities = (Vector<String>) this.removeAbilities.clone();
        clone.choiceValues = (Vector<String>) this.choiceValues.clone();
        clone.prereqSkills = (Vector<SkillPrerequisite>) this.prereqSkills.clone();
        clone.prereqMisc = new HashMap<>(this.prereqMisc);
        return clone;
    }

    public boolean isEligible(Person p) {
        for (SkillPrerequisite sp : prereqSkills) {
            if (!sp.qualifies(p)) {
                return false;
            }
        }

        for (String ability : prereqAbilities) {
            // TODO : will this work for choice options like weapon specialist?
            if (!p.getOptions().booleanOption(ability)) {
                return false;
            }
        }

        for (String ability : invalidAbilities) {
            // TODO : will this work for choice options like weapon specialist?
            if (p.getOptions().booleanOption(ability)) {
                return false;
            }
        }

        return !prereqMisc.containsKey(PREREQ_MISC_CLAN_PILOT) ||
                     (p.isClanPersonnel() == Boolean.parseBoolean(prereqMisc.get(PREREQ_MISC_CLAN_PILOT)));
    }

    public boolean isEligible(boolean isClanPilot, Skills skills, PersonnelOptions options) {
        for (SkillPrerequisite sp : prereqSkills) {
            if (!sp.qualifies(skills)) {
                return false;
            }
        }

        for (String ability : prereqAbilities) {
            // TODO : will this work for choice options like weapon specialist?
            if (!options.booleanOption(ability)) {
                return false;
            }
        }

        for (String ability : invalidAbilities) {
            // TODO : will this work for choice options like weapon specialist?
            if (options.booleanOption(ability)) {
                return false;
            }
        }

        return isClanRequirementMet(isClanPilot);
    }

    /**
     * Checks only this ability's Clan requirement, for callers that check its skill and ability prerequisites
     * themselves, such as the Training Console checking them against training that is staged but not yet applied.
     *
     * @param isClanPilot whether the person is Clan personnel
     *
     * @return {@code true} if the ability has no Clan requirement, or the person meets it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isClanRequirementMet(boolean isClanPilot) {
        return !prereqMisc.containsKey(PREREQ_MISC_CLAN_PILOT) ||
                     (isClanPilot == Boolean.parseBoolean(prereqMisc.get(PREREQ_MISC_CLAN_PILOT)));
    }

    public boolean isEligible(int unitType) {
        return prereqSkills.stream().allMatch(sp -> sp.qualifies(unitType));
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return desc;
    }

    public String getName() {
        return lookupName;
    }

    public int getCost() {
        return xpCost;
    }

    public void setCost(int cost) {
        xpCost = cost;
    }

    public boolean getOriginOnly() {
        return originOnly;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public void setOriginOnly(boolean originOnly) {
        this.originOnly = originOnly;
    }

    public int getWeight() {
        return weight;
    }

    public void setWeight(int weight) {
        this.weight = weight;
    }

    public Vector<SkillPrerequisite> getPrereqSkills() {
        return prereqSkills;
    }

    public void setPrereqSkills(Vector<SkillPrerequisite> prereq) {
        prereqSkills = prereq;
    }

    public Vector<String> getPrereqAbilities() {
        return prereqAbilities;
    }

    public void setPrereqAbilities(Vector<String> prereq) {
        prereqAbilities = prereq;
    }

    public Vector<String> getInvalidAbilities() {
        return invalidAbilities;
    }

    public void setInvalidAbilities(Vector<String> invalid) {
        invalidAbilities = invalid;
    }

    public Vector<String> getRemovedAbilities() {
        return removeAbilities;
    }

    public void setRemovedAbilities(Vector<String> remove) {
        removeAbilities = remove;
    }

    public Vector<String> getChoiceValues() {
        return choiceValues;
    }

    public void writeToXML(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "ability");
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "lookupName", lookupName);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "xpCost", xpCost);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "originOnly", originOnly);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "prereqAbilities", Utilities.combineString(prereqAbilities, "::"));
        MHQXMLUtility.writeSimpleXMLTag(pw,
              indent,
              "invalidAbilities",
              Utilities.combineString(invalidAbilities, "::"));
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "removeAbilities", Utilities.combineString(removeAbilities, "::"));
        for (SkillPrerequisite skillPrerequisite : prereqSkills) {
            skillPrerequisite.writeToXML(pw, indent);
        }
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "ability");
    }

    /**
     * Whether an ability read from a file no longer exists, such as the retired Natural Aptitude SPAs. Such abilities
     * are skipped: offering them would let players spend XP on an ability that does nothing.
     *
     * @param lookupName the ability's lookup name
     * @param options    the options the ability must exist in, or {@code null} to skip the check
     *
     * @return {@code true} if the ability should be skipped
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static boolean isRemovedAbility(@Nullable String lookupName, @Nullable PersonnelOptions options) {
        if ((options == null) || (lookupName == null) || (options.getOption(lookupName) != null)) {
            return false;
        }

        LOGGER.warn("Skipping special ability {}, which no longer exists", lookupName);
        return true;
    }

    /**
     * Restores an ability's {@code removeAbilities} from its default for files written before
     * {@link #REMOVE_ABILITIES_REPAIR_VERSION}. Those versions read the list into the wrong field, so it was dropped
     * on load and written back out empty, letting a person hold both abilities of a pair such as Slow Learner and Fast
     * Learner.
     *
     * @param specialAbility the ability just read from the file
     * @param defaultAbility the matching default ability, or {@code null} if there is none
     * @param version        the version the file was written by
     *
     * @author Illiani
     * @since 0.51.02
     */
    private static void repairRemovedAbilities(SpecialAbility specialAbility, @Nullable SpecialAbility defaultAbility,
          Version version) {
        if ((defaultAbility != null)
                  && specialAbility.removeAbilities.isEmpty()
                  && version.isLowerThan(REMOVE_ABILITIES_REPAIR_VERSION)) {
            specialAbility.removeAbilities = new Vector<>(defaultAbility.removeAbilities);
        }
    }

    public static void generateInstanceFromXML(Node wn, PersonnelOptions options, Version v) {
        try {
            SpecialAbility retVal = new SpecialAbility();
            NodeList nl = wn.getChildNodes();

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);
                if (wn2.getNodeName().equalsIgnoreCase("displayName")) {
                    retVal.displayName = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("desc")) {
                    retVal.desc = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("lookupName")) {
                    retVal.lookupName = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("xpCost")) {
                    retVal.xpCost = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("originOnly")) {
                    retVal.originOnly = Boolean.parseBoolean(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("weight")) {
                    retVal.weight = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("prereqAbilities")) {
                    retVal.prereqAbilities = Utilities.splitString(wn2.getTextContent(), "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("invalidAbilities")) {
                    retVal.invalidAbilities = Utilities.splitString(wn2.getTextContent(), "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("removeAbilities")) {
                    retVal.removeAbilities = Utilities.splitString(wn2.getTextContent(), "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("choiceValues")) {
                    retVal.choiceValues = Utilities.splitString(wn2.getTextContent(), "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("skillPrereq")) {
                    SkillPrerequisite skill = SkillPrerequisite.generateInstanceFromXML(wn2);
                    if (!skill.isEmpty()) {
                        retVal.prereqSkills.add(skill);
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("miscPrereq")) {
                    String[] fields = wn2.getTextContent().split(":");
                    retVal.prereqMisc.put(fields[0], fields[1]);
                }
            }

            if (retVal.displayName.isEmpty()) {
                IOption option = options.getOption(retVal.lookupName);
                if (null != option) {
                    retVal.displayName = option.getDisplayableName();
                }
            }

            if (retVal.desc.isEmpty()) {
                IOption option = options.getOption(retVal.lookupName);
                if (null != option) {
                    retVal.desc = option.getDescription();
                }
            }

            if (isRemovedAbility(retVal.lookupName, options)) {
                return;
            }

            specialAbilities.put(retVal.lookupName, retVal);
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }
    }

    public static void generateInstanceFromCampaignXML(Node wn, PersonnelOptions options, Version v) {
        try {
            SpecialAbility specialAbility = new SpecialAbility();
            NodeList nl = wn.getChildNodes();

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);
                if (wn2.getNodeName().equalsIgnoreCase("lookupName")) {
                    specialAbility.lookupName = wn2.getTextContent().trim();
                }
            }

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);
                String textContent = wn2.getTextContent().trim();

                if (wn2.getNodeName().equalsIgnoreCase("xpCost")) {
                    specialAbility.xpCost = MathUtility.parseInt(textContent);
                } else if (wn2.getNodeName().equalsIgnoreCase("prereqAbilities")) {
                    specialAbility.prereqAbilities = Utilities.splitString(textContent, "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("invalidAbilities")) {
                    specialAbility.invalidAbilities = Utilities.splitString(textContent, "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("removeAbilities")) {
                    specialAbility.removeAbilities = Utilities.splitString(textContent, "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("skillPrereq")) {
                    SkillPrerequisite skill = SkillPrerequisite.generateInstanceFromXML(wn2);
                    if (!skill.isEmpty()) {
                        specialAbility.prereqSkills.add(skill);
                    }
                }
            }

            SpecialAbility defaultAbility = getDefaultSpecialAbilities().get(specialAbility.lookupName);
            if (null != defaultAbility) {
                specialAbility.displayName = defaultAbility.displayName;
                specialAbility.desc = defaultAbility.desc;
                specialAbility.originOnly = defaultAbility.originOnly;
                specialAbility.weight = defaultAbility.weight;
                specialAbility.choiceValues = defaultAbility.choiceValues;
                specialAbility.prereqMisc = defaultAbility.prereqMisc;
            } else {
                LOGGER.warn("Unable to find default ability for {}. It may have been removed. Skipping",
                      specialAbility.lookupName);
            }

            if (specialAbility.displayName.isEmpty()) {
                IOption option = options.getOption(specialAbility.lookupName);
                if (null != option) {
                    specialAbility.displayName = option.getDisplayableName();
                }
            }

            if (specialAbility.desc.isEmpty()) {
                IOption option = options.getOption(specialAbility.lookupName);
                if (null != option) {
                    specialAbility.desc = option.getDescription();
                }
            }

            if (isRemovedAbility(specialAbility.lookupName, options)) {
                return;
            }

            repairRemovedAbilities(specialAbility, defaultAbility, v);

            specialAbilities.put(specialAbility.lookupName, specialAbility);
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }
    }

    public static void generateSeparateInstanceFromXML(Node wn, Map<String, SpecialAbility> spHash,
          PersonnelOptions options, Version version) {
        try {
            SpecialAbility specialAbility = new SpecialAbility();
            NodeList nl = wn.getChildNodes();

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);
                if (wn2.getNodeName().equalsIgnoreCase("lookupName")) {
                    specialAbility.lookupName = wn2.getTextContent().trim();
                }
            }

            if (isRemovedAbility(specialAbility.lookupName, options)) {
                return;
            }

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);
                String textContent = wn2.getTextContent().trim();

                if (wn2.getNodeName().equalsIgnoreCase("xpCost")) {
                    specialAbility.xpCost = MathUtility.parseInt(textContent);
                } else if (wn2.getNodeName().equalsIgnoreCase("prereqAbilities")) {
                    specialAbility.prereqAbilities = Utilities.splitString(textContent, "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("invalidAbilities")) {
                    specialAbility.invalidAbilities = Utilities.splitString(textContent, "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("removeAbilities")) {
                    specialAbility.removeAbilities = Utilities.splitString(textContent, "::");
                } else if (wn2.getNodeName().equalsIgnoreCase("skillPrereq")) {
                    SkillPrerequisite skill = SkillPrerequisite.generateInstanceFromXML(wn2);
                    if (!skill.isEmpty()) {
                        specialAbility.prereqSkills.add(skill);
                    }
                }
            }

            SpecialAbility defaultAbility = getDefaultSpecialAbilities().get(specialAbility.lookupName);
            if (null != defaultAbility) {
                specialAbility.displayName = defaultAbility.displayName;
                specialAbility.desc = defaultAbility.desc;
                specialAbility.originOnly = defaultAbility.originOnly;
                specialAbility.weight = defaultAbility.weight;
                specialAbility.choiceValues = defaultAbility.choiceValues;
                specialAbility.prereqMisc = defaultAbility.prereqMisc;
            } else {
                LOGGER.warn("Unable to find default ability for {}. It may have been removed. Skipping",
                      specialAbility.lookupName);
            }

            if (specialAbility.displayName.isEmpty()) {
                IOption option = options.getOption(specialAbility.lookupName);
                if (null != option) {
                    specialAbility.displayName = option.getDisplayableName();
                }
            }

            if (specialAbility.desc.isEmpty()) {
                IOption option = options.getOption(specialAbility.lookupName);
                if (null != option) {
                    specialAbility.desc = option.getDescription();
                }
            }

            repairRemovedAbilities(specialAbility, defaultAbility, version);

            spHash.put(specialAbility.lookupName, specialAbility);
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }
    }

    public static void initializeSPA(boolean useTestDirectory) {
        if (!getDefaultSpecialAbilities().isEmpty()) {
            return;
        }

        Document xmlDoc;
        try (InputStream is = new FileInputStream(useTestDirectory ? TEST_DIRECTORY : SPA_DIRECTORY)) {
            xmlDoc = MHQXMLUtility.newSafeDocumentBuilder().parse(is);
        } catch (Exception ex) {
            LOGGER.error("", ex);
            return;
        }

        Element spaEle = xmlDoc.getDocumentElement();
        spaEle.normalize();

        PersonnelOptions options = new PersonnelOptions();

        NodeList nl = spaEle.getChildNodes();
        for (int x = 0; x < nl.getLength(); x++) {
            Node wn = nl.item(x);

            if (wn.getParentNode() != spaEle) {
                continue;
            }

            int xc = wn.getNodeType();

            if (xc == Node.ELEMENT_NODE) {
                String xn = wn.getNodeName();

                if (xn.equalsIgnoreCase("ability")) {
                    SpecialAbility.generateInstanceFromXML(wn, options, null);
                }
            }
        }

        for (final Entry<String, SpecialAbility> entry : getSpecialAbilities().entrySet()) {
            getDefaultSpecialAbilities().put(entry.getKey(), entry.getValue().clone());
        }
    }

    public static SpecialAbility getAbility(String name) {
        return getSpecialAbilities().get(name);
    }

    public static Map<String, SpecialAbility> getSpecialAbilities() {
        return specialAbilities;
    }

    public static @Nullable SpecialAbility getDefaultAbility(String name) {
        return getDefaultSpecialAbilities().get(name);
    }

    public static Map<String, SpecialAbility> getDefaultSpecialAbilities() {
        return defaultSpecialAbilities;
    }

    public static void replaceSpecialAbilities(Map<String, SpecialAbility> spas) {
        specialAbilities = spas;
    }

    public static @Nullable SpecialAbility getOption(String name) {
        SpecialAbility retVal = specialAbilities.get(name);
        return (retVal == null) ? getDefaultSpecialAbilities().get(name) : retVal;
    }

    /**
     * This return a random weapon to specialize in, selected based on weightings. IntroTech weaponry is weighted at 50,
     * standard weaponry at 25, advanced weaponry at 5, while experimental and unofficial weaponry are both weighted at
     * 1.
     *
     * @param person      the person to generate the weapon specialization for
     * @param techLevel   the maximum tech level to generate a weapon for
     * @param year        the year to generate the specialization for
     * @param clusterOnly whether to only consider cluster weapons or not
     *
     * @return the name of the selected weapon, or null if there are no weapons that can be selected
     */
    public static @Nullable String chooseWeaponSpecialization(final Person person, final int techLevel, final int year,
          final boolean clusterOnly) {
        final WeightedIntMap<EquipmentType> weapons = new WeightedIntMap<>();
        // First try to generate based on the person's unit
        if ((person.getUnit() != null) && (person.getUnit().getEntity() != null)) {
            for (final Mounted<?> mounted : person.getUnit().getEntity().getEquipment()) {
                addValidWeaponryToMap(mounted.getType(), person, techLevel, year, clusterOnly, weapons);
            }
        }

        // If that doesn't generate a valid weapon, then turn to the wider list
        if (weapons.isEmpty()) {
            for (Enumeration<EquipmentType> e = EquipmentType.getAllTypes(); e.hasMoreElements(); ) {
                final EquipmentType equipmentType = e.nextElement();
                addValidWeaponryToMap(equipmentType, person, techLevel, year, clusterOnly, weapons);
            }
        }

        return weapons.isEmpty() ? null : weapons.randomItem().getName();
    }

    /**
     * This is a worker method to add any valid weaponry to the weighted map used to generate a random weapon
     * specialization
     *
     * @param equipmentType the equipment type to test for validity
     * @param person        the person to generate the weapon specialization for
     * @param techLevel     the maximum tech level to generate a weapon for
     * @param year          the year to generate the specialization for
     * @param clusterOnly   whether to only consider cluster weapons or not
     * @param weapons       the weighted map of weaponry to add the equipmentType to if valid
     */
    private static void addValidWeaponryToMap(final EquipmentType equipmentType, final Person person,
          final int techLevel, final int year, final boolean clusterOnly,
          final WeightedIntMap<EquipmentType> weapons) {
        boolean isClanCharacter = person.isClanPersonnel();

        mekhq.campaign.universe.Faction originFaction = person.getOriginFaction();
        Faction fallbackFaction = originFaction.isClan() ? Faction.CLAN : Faction.IS;
        Faction megamekFaction = Faction.fromMMAbbr(originFaction.getShortName());
        megamekFaction = (megamekFaction == Faction.NONE) ? fallbackFaction : megamekFaction;

        // Ensure it is a weapon eligible for the SPA in question, and the tech level is
        // IS for IS personnel and
        // CLAN for Clan personnel
        if (!isWeaponEligibleForSPA(equipmentType, person.getPrimaryRole(), clusterOnly) ||
                  (TechConstants.isClan(equipmentType.getTechLevel(year)) != person.isClanPersonnel())) {
            return;
        }

        // Ensure the weapon's tech level is valid (zero or above)
        boolean isWeaponAvailable = equipmentType.isAvailableIn(year, isClanCharacter, megamekFaction);
        if (!isWeaponAvailable) {
            return;
        }

        // Ensure that the weapon's rules level is no higher than the specified tech level. Both use the simple rules
        // level scale (Intro = 0 through Unofficial = 4); getTechLevel would return a compound TechConstants value that
        // also encodes tech base, which cannot be compared against the campaign's tech level.
        int simpleTechLevel = equipmentType.getSimpleLevel(year, isClanCharacter, megamekFaction).ordinal();
        if (techLevel < simpleTechLevel) {
            return;
        }

        // Determine the weight based on the tech level
        final int weight = (simpleTechLevel < CampaignOptions.TECH_STANDARD) ?
                                 50 :
                                 (simpleTechLevel < CampaignOptions.TECH_ADVANCED) ?
                                       25 :
                                       (simpleTechLevel < CampaignOptions.TECH_EXPERIMENTAL) ? 5 : 1;
        weapons.add(weight, equipmentType);
    }

    /**
     * Worker function that determines if a piece of equipment is eligible for being selected for an SPA.
     *
     * @param et          Equipment type to check
     * @param role        Person's primary role. This check is ignored if PersonnelRole.NONE is passed in.
     * @param clusterOnly All weapon types or just ones that do rolls on the cluster table
     */
    public static boolean isWeaponEligibleForSPA(EquipmentType et, PersonnelRole role, boolean clusterOnly) {
        if (!(et instanceof WeaponType wt)) {
            return false;
        } else if ((et instanceof InfantryWeapon) || (et instanceof BayWeapon) || (et instanceof InfantryAttack)) {
            return false;
        }
        if (wt.isCapital() ||
                  wt.isSubCapital() ||
                  wt.hasFlag(WeaponType.F_INFANTRY) ||
                  wt.hasFlag(WeaponType.F_ONE_SHOT) ||
                  wt.hasFlag(WeaponType.F_PROTOTYPE)) {
            return false;
        }

        if (!role.isCivilian() &&
                  !((wt.hasFlag(WeaponType.F_MEK_WEAPON) && !role.isMekWarrior()) ||
                          (wt.hasFlag(WeaponType.F_AERO_WEAPON) && !role.isAerospacePilot()) ||
                          (wt.hasFlag(WeaponType.F_TANK_WEAPON) && !role.isVehicleCrewMember()) ||
                          (wt.hasFlag(WeaponType.F_BA_WEAPON) && !role.isBattleArmour()) ||
                          (wt.hasFlag(WeaponType.F_PROTO_WEAPON) && !role.isProtoMekPilot()))) {
            return false;
        }

        // Should only apply to Large Ship-mounted weapons
        if (wt.getAtClass() == WeaponType.CLASS_NONE ||
                  wt.getAtClass() == WeaponType.CLASS_POINT_DEFENSE ||
                  (wt.getAtClass() >= WeaponType.CLASS_CAPITAL_LASER &&
                         wt.getAtClass() <= WeaponType.CLASS_TELE_MISSILE)) {
            return false;
        }

        return !clusterOnly ||
                     ((wt.getDamage() == WeaponType.DAMAGE_BY_CLUSTER_TABLE) ||
                            (wt instanceof ACWeapon) ||
                            (wt instanceof UACWeapon) ||
                            (wt instanceof LBXACWeapon));
    }

    public String getAllPrereqDesc() {
        StringBuilder toReturn = new StringBuilder();
        for (String prereq : prereqAbilities) {
            toReturn.append(getDisplayName(prereq)).append("<br>");
        }

        for (SkillPrerequisite skPr : prereqSkills) {
            toReturn.append(skPr).append("<br>");
        }

        for (String pr : prereqMisc.keySet()) {
            toReturn.append(pr).append(": ").append(prereqMisc.get(pr)).append("<br/>");
        }

        return (toReturn.isEmpty()) ? "" : toReturn.toString();
    }

    public String getInvalidDesc() {
        StringBuilder toReturn = new StringBuilder();
        for (String invalid : invalidAbilities) {
            toReturn.append(getDisplayName(invalid)).append("<br>");
        }
        return (toReturn.isEmpty()) ? "" : toReturn.toString();
    }

    public String getRemovedDesc() {
        StringBuilder toReturn = new StringBuilder();
        for (String remove : removeAbilities) {
            toReturn.append(getDisplayName(remove)).append("<br>");
        }
        return (toReturn.isEmpty()) ? "" : toReturn.toString();
    }

    public static String getDisplayName(String name) {
        final IOption option = new PersonnelOptions().getOption(name);
        return (option == null) ? "??" : option.getDisplayableName();
    }

    public static void clearSPA() {
        specialAbilities.clear();
    }

    public static void setSpecialAbilities(Map<String, SpecialAbility> spHash) {
        specialAbilities = spHash;
    }

    public static List<SpecialAbility> getWeightedSpecialAbilities() {
        return getWeightedSpecialAbilities(getSpecialAbilities().values());
    }

    public static List<SpecialAbility> getWeightedSpecialAbilities(Collection<SpecialAbility> source) {
        List<SpecialAbility> retVal = new ArrayList<>();

        for (SpecialAbility spa : source) {
            int weight = spa.getWeight();
            while (weight > 0) {
                retVal.add(spa);
                weight--;
            }
        }

        return retVal;
    }
}
