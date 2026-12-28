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
package mekhq;

import static java.lang.Math.max;
import static mekhq.campaign.personnel.skills.SkillType.EXP_ELITE;
import static mekhq.campaign.personnel.skills.SkillType.EXP_GREEN;
import static mekhq.campaign.personnel.skills.SkillType.EXP_LEGENDARY;
import static mekhq.campaign.personnel.skills.SkillType.EXP_NONE;
import static mekhq.campaign.personnel.skills.SkillType.EXP_REGULAR;
import static mekhq.campaign.personnel.skills.SkillType.EXP_ULTRA_GREEN;
import static mekhq.campaign.personnel.skills.SkillType.EXP_VETERAN;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilenameFilter;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.Map.Entry;
import java.util.function.Consumer;
import javax.swing.JTable;
import javax.swing.table.TableModel;

import jakarta.annotation.Nullable;
import megamek.client.Client;
import megamek.client.generator.RandomNameGenerator;
import megamek.codeUtilities.ObjectUtility;
import megamek.codeUtilities.StringUtility;
import megamek.common.Player;
import megamek.common.TechConstants;
import megamek.common.battleArmor.BattleArmor;
import megamek.common.bays.ASFBay;
import megamek.common.bays.Bay;
import megamek.common.bays.HeavyVehicleBay;
import megamek.common.bays.InfantryBay;
import megamek.common.bays.LightVehicleBay;
import megamek.common.bays.SmallCraftBay;
import megamek.common.bays.SuperHeavyVehicleBay;
import megamek.common.compute.Compute;
import megamek.common.enums.Gender;
import megamek.common.equipment.AmmoType;
import megamek.common.equipment.DockingCollar;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.EquipmentTypeLookup;
import megamek.common.equipment.Mounted;
import megamek.common.interfaces.IStartingPositions;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.options.IOption;
import megamek.common.options.OptionsConstants;
import megamek.common.units.*;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.finances.Money;
import mekhq.campaign.mission.scenarios.IPlayerSettings;
import mekhq.campaign.parts.RefitDesignSearch;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.Phenotype;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.CrewType;
import mekhq.campaign.unit.ITransportAssignment;
import mekhq.campaign.unit.Unit;
import mekhq.gui.baseComponents.tables.MHQTableModel;
import mekhq.utilities.ReportingUtilities;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.lang3.SerializationException;
import org.apache.commons.lang3.SerializationUtils;
import org.w3c.dom.Node;

public class Utilities {
    private static final MMLogger LOGGER = MMLogger.create(Utilities.class);

    private Utilities() {
        throw new IllegalStateException("Utilities - Utility Class");
    }

    private static final ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.Utilities",
          MekHQ.getMHQOptions().getLocale());

    /**
     * How deep {@link #lastFileModified(String, FilenameFilter)} searches below the starting directory by default: the
     * directory itself and two levels of subdirectories.
     */
    public static final int LAST_FILE_MODIFIED_DEFAULT_DEPTH = 3;

    // A couple of arrays for use in the getLevelName() method
    private static final int[] arabicNumbers = { 1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1 };
    private static final String[] romanNumerals = "M,CM,D,CD,C,XC,L,XL,X,IX,V,IV,I".split(",");

    public static int roll3d6() {
        ArrayList<Integer> rolls = new ArrayList<>();
        rolls.add(Compute.d6());
        rolls.add(Compute.d6());
        rolls.add(Compute.d6());
        Collections.sort(rolls);
        return (rolls.getFirst() + rolls.get(1));
    }

    /**
     * Roll a certain number of dice with a certain number of faces
     */
    public static int dice(int num, int faces) {
        int result = 0;

        // Roll however many dice as necessary
        for (int i = 0; i < num; i++) {
            result += Compute.randomInt(faces) + 1;
        }

        return result;
    }

    /**
     * Lists the munitions a bin can be switched to. They must have the Clan or Inner Sphere tech base of the weapon the
     * bin feeds. Comparing with the ammunition in the bin instead left a Clan launcher holding Inner Sphere ammunition,
     * as a salvaged mixed tech unit can, unable to switch to any Clan round, such as Artemis V ammunition.
     *
     * @param entity          the unit
     * @param launcherType    the weapon the bin feeds, or {@code null} to use the tech base of the ammunition in it
     * @param currentAmmoType the ammunition in the bin
     * @param techLvl         the campaign's tech level
     *
     * @return the munitions the bin can hold
     */
    public static List<AmmoType> getMunitionsFor(Entity entity, @Nullable EquipmentType launcherType,
          AmmoType currentAmmoType, int techLvl) {
        if (currentAmmoType == null) {
            return Collections.emptyList();
        }

        final Vector<AmmoType> munitions = AmmoType.getMunitionsFor(currentAmmoType.getAmmoType());
        if (munitions == null) {
            LOGGER.error("Cannot getMunitions for {} because of a null munitions list for ammo type {}",
                  entity.getDisplayName(),
                  currentAmmoType.getAmmoType());
            return Collections.emptyList();
        }

        EquipmentType techBaseSource = (launcherType != null) ? launcherType : currentAmmoType;
        boolean isClanTechBase = TechConstants.isClan(techBaseSource.getTechLevel(entity.getTechLevelYear()));
        List<AmmoType> ammoTypes = new ArrayList<>();
        for (AmmoType ammoType : munitions) {
            // this is an abbreviated version of setupMunitions in the CustomMekDialog
            // TODO : clan/IS limitations?

            if ((entity instanceof Aero) &&
                      !ammoType.canAeroUse(entity.getGame()
                                                 .getOptions()
                                                 .booleanOption(OptionsConstants.ADVANCED_AERO_RULES_AERO_ARTILLERY_MUNITIONS))) {
                continue;
            }

            int lvl = ammoType.getTechLevel(entity.getTechLevelYear());
            if (lvl < 0) {
                lvl = 0;
            }

            if ((techLvl < Utilities.getSimpleTechLevel(lvl)) || (isClanTechBase != TechConstants.isClan(lvl))) {
                continue;
            }

            // Only ProtoMeks can use Proto-specific ammo
            if (ammoType.hasFlag(AmmoType.F_PROTOMEK) && !(entity instanceof ProtoMek)) {
                continue;
            }

            // When dealing with machine guns, ProtoMeks can only use proto-specific machine
            // gun ammo
            if ((entity instanceof ProtoMek) &&
                      ammoType.hasFlag(AmmoType.F_MG) &&
                      !ammoType.hasFlag(AmmoType.F_PROTOMEK)) {
                continue;
            }

            if (ammoType.hasFlag(AmmoType.F_NUCLEAR) &&
                      ammoType.hasFlag(AmmoType.F_CAP_MISSILE) &&
                      !entity.getGame().getOptions().booleanOption(OptionsConstants.ADVANCED_AERO_RULES_AT2_NUKES)) {
                continue;
            }

            // Battle Armor ammo can't be selected at all.
            // All other ammo types need to match on rack size and tech.
            if ((ammoType.getRackSize() == currentAmmoType.getRackSize()) &&
                      (ammoType.hasFlag(AmmoType.F_BATTLEARMOR) == currentAmmoType.hasFlag(AmmoType.F_BATTLEARMOR)) &&
                      (ammoType.hasFlag(AmmoType.F_ENCUMBERING) == currentAmmoType.hasFlag(AmmoType.F_ENCUMBERING)) &&
                      ((ammoType.getTonnage(entity) == currentAmmoType.getTonnage(entity)) ||
                             ammoType.hasFlag(AmmoType.F_CAP_MISSILE))) {
                ammoTypes.add(ammoType);
            }
        }
        return ammoTypes;
    }

    /**
     * Returns the last file modified in a directory and its subdirectories, down to
     * {@link #LAST_FILE_MODIFIED_DEFAULT_DEPTH}, that conforms to a FilenameFilter
     *
     * @param dir    directory name
     * @param filter filter for the file's name
     *
     * @return the last file modified in that dir that fits the filter
     */
    public static @Nullable File lastFileModified(String dir, FilenameFilter filter) {
        return lastFileModified(dir, filter, LAST_FILE_MODIFIED_DEFAULT_DEPTH);
    }

    /**
     * Returns the last file modified in a directory and its subdirectories that conforms to a FilenameFilter.
     *
     * <p>Symbolic links are not followed and unreadable directories are skipped, so a directory with a link loop or a
     * huge tree (such as a Downloads folder picked as the campaigns directory) cannot stall the search.</p>
     *
     * @param dir      directory name
     * @param filter   filter for the file's name
     * @param maxDepth how many directory levels to search, where 1 is only the files directly in {@code dir}
     *
     * @return the last file modified in that dir that fits the filter
     */
    public static @Nullable File lastFileModified(String dir, FilenameFilter filter, int maxDepth) {
        final Path root = Paths.get(dir);
        if (!Files.isDirectory(root)) {
            return null;
        }

        final File[] choice = { null };
        final long[] lastMod = { Long.MIN_VALUE };
        try {
            Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class), maxDepth, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    long modified = attributes.lastModifiedTime().toMillis();
                    if (attributes.isRegularFile() && (modified > lastMod[0])
                              && filter.accept(file.getParent().toFile(), file.getFileName().toString())) {
                        choice[0] = file.toFile();
                        lastMod[0] = modified;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exception) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ex) {
            LOGGER.error(ex, "Unable to search {} for the last modified file", dir);
        }

        return choice[0];
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static File[] getAllFiles(String dir, FilenameFilter filter) {
        File fl = new File(dir);
        return fl.listFiles(filter);
    }

    /**
     * @return the model names of the designs this unit could be refitted to with a refit kit
     *
     * @see RefitDesignSearch#findDesigns(Entity, Campaign)
     */
    public static ArrayList<String> getAllVariants(Entity en, Campaign campaign) {
        return new ArrayList<>(RefitDesignSearch.findDesigns(en, campaign).models());
    }

    public static boolean isOmniVariant(Entity entity1, Entity entity2) {
        if (!entity1.isOmni() || !entity2.isOmni()) {
            return false;
        } else if (entity1.getWeight() != entity2.getWeight()) {
            return false;
        } else if (entity1.getClass() != entity2.getClass()) {
            return false;
        } else if ((entity1.getEngine().getRating(entity1) != entity2.getEngine().getRating(entity2)) ||
                         (entity1.getEngine().getEngineType() != entity2.getEngine().getEngineType()) ||
                         (entity1.getEngine().getFlags() != entity2.getEngine().getFlags())) {
            return false;
        } else if (entity1.getStructureType() != entity2.getStructureType()) {
            return false;
        }

        switch (entity1) {
            case Mek mek -> {
                if (mek.getCockpitType() != ((Mek) entity2).getCockpitType()) {
                    return false;
                } else if (entity1.getGyroType() != entity2.getGyroType()) {
                    return false;
                }
            }
            case Aero aero -> {
                if (aero.getCockpitType() != ((Aero) entity2).getCockpitType()) {
                    return false;
                }
            }
            case Tank ignored -> {
                if (entity1.getMovementMode() != entity2.getMovementMode()) {
                    return false;
                }
            }
            default -> {
            }
        }
        for (int loc = 0; loc < entity1.locations(); loc++) {
            if ((entity1.getArmorType(loc) != entity2.getArmorType(loc)) ||
                      (entity1.getOArmor(loc) != entity2.getOArmor(loc))) {
                return false;
            }
        }
        Map<String, Integer> firstFixedEquipment = getFixedEquipmentByLocation(entity1);
        Map<String, Integer> secondFixedEquipment = getFixedEquipmentByLocation(entity2);
        if (!firstFixedEquipment.equals(secondFixedEquipment)) {
            LOGGER.debug("[Refit] {} to {}: fixed equipment differs, {} against {}", entity1.getShortName(),
                  entity2.getModel(), firstFixedEquipment, secondFixedEquipment);
            return false;
        }
        return true;
    }

    /**
     * Counts the equipment fixed to an omni's base chassis in each location. Which slot an item sits in does not
     * matter, only how many of it a location holds. Left out are pods; armor and structure that take slots, such as
     * Endo Steel, whose type is compared on its own; the Clan CASE MegaMek adds wherever explosive ammunition sits; and
     * ammunition with no location, which one-shot launchers and infantry weapons carry with them. Fixed ammunition is
     * counted by the weapon it feeds, so loading a different munition in a fixed bin is not a change.
     *
     * @param entity the unit
     *
     * @return the count of each fixed item, keyed by location and item
     */
    private static Map<String, Integer> getFixedEquipmentByLocation(Entity entity) {
        Map<String, Integer> fixedEquipment = new TreeMap<>();
        for (Mounted<?> mounted : entity.getEquipment()) {
            EquipmentType equipmentType = mounted.getType();
            boolean isSlotFillingArmorOrStructure = EquipmentType.isArmorType(equipmentType)
                                                          || EquipmentType.isStructureType(equipmentType);
            boolean isAutomaticClanCase = EquipmentTypeLookup.CLAN_CASE.equals(equipmentType.getInternalName());
            boolean isAmmunitionCarriedByItsWeapon = (equipmentType instanceof AmmoType)
                                                           && (mounted.getLocation() == Entity.LOC_NONE);
            if (mounted.isOmniPodMounted() || isSlotFillingArmorOrStructure || isAutomaticClanCase
                      || isAmmunitionCarriedByItsWeapon) {
                continue;
            }
            String item = (equipmentType instanceof AmmoType ammoType)
                                ? ammoType.getAmmoType() + " ammunition, rack " + ammoType.getRackSize()
                                : equipmentType.getInternalName();
            fixedEquipment.merge(mounted.getLocation() + " " + item, 1, Integer::sum);
        }
        return fixedEquipment;
    }

    /**
     * Generates an experience level based on a 2d6 roll modified by the bonus value.
     *
     * @param bonus the bonus value to be added to the roll
     *
     * @return the generated experience level
     *
     * @throws IllegalStateException if the roll is not within the expected range
     */
    public static int generateExpLevel(int bonus) {
        int roll = Math.clamp(Compute.d6(2) + bonus, 1, 12);

        return switch (roll) {
            case 1 -> EXP_ULTRA_GREEN;
            case 2, 3, 4, 5 -> EXP_GREEN;
            case 6, 7, 8, 9 -> EXP_REGULAR;
            case 10, 11 -> EXP_VETERAN;
            case 12 -> EXP_ELITE;
            default ->
                  throw new IllegalStateException("Unexpected value in mekhq/Utilities.java/generateExpLevel: " + roll);
        };
    }

    /**
     * Simple utility function to take a specified number and randomize it a little bit roll 1d6 results in: 1: target -
     * 2 2: target - 1 3 &amp; 4: target 5: target + 1 6: target + 2
     */
    public static int randomSkillFromTarget(int target) {
        int dice = Compute.d6();
        if (dice == 1) {
            target -= 2;
        } else if (dice == 2) {
            target -= 1;
        } else if (dice == 5) {
            target += 1;
        } else if (dice == 6) {
            target += 2;
        }
        return max(target, 0);
    }

    public static Map<CrewType, Collection<Person>> genRandomCrewWithCombinedSkill(Campaign campaign, Unit unit,
          String factionCode) {
        Objects.requireNonNull(campaign);
        Objects.requireNonNull(unit);
        Objects.requireNonNull(unit.getEntity(), "Unit needs to have a valid Entity attached");
        Crew oldCrew = unit.getEntity().getCrew();

        int numberPeopleGenerated = 0;
        List<Person> drivers = new ArrayList<>();
        List<Person> gunners = new ArrayList<>();
        List<Person> vesselCrew = new ArrayList<>();
        Person navigator = null;
        Person consoleCommander = null;

        // If the entire crew is dead, we still want to generate them. This is because
        // they might
        // not be truly dead - this will be the case for BA for example
        // Also, the user may choose to GM make them un-dead in the resolve scenario
        // dialog

        // Generate solo crews
        if (unit.usesSoloPilot()) {
            // region Solo Pilot
            Person person;
            if (unit.getEntity() instanceof LandAirMek) {
                final megamek.common.enums.Gender gender = oldCrew.getGender();
                person = campaign.getPlayerForce()
                               .getHumanResources()
                               .newPerson(campaign,
                                     mekhq.campaign.personnel.enums.PersonnelRole.LAM_PILOT,
                                     factionCode,
                                     gender);
                person.addSkill(SkillType.S_PILOT_MEK,
                      SkillType.getType(SkillType.S_PILOT_MEK).getTarget() - oldCrew.getPiloting(),
                      0);
                person.addSkill(SkillType.S_GUN_MEK,
                      SkillType.getType(SkillType.S_GUN_MEK).getTarget() - oldCrew.getGunnery(),
                      0);
                person.addSkill(SkillType.S_PILOT_AERO,
                      SkillType.getType(SkillType.S_PILOT_AERO).getTarget() - oldCrew.getPiloting(),
                      0);
                person.addSkill(SkillType.S_GUN_AERO,
                      SkillType.getType(SkillType.S_GUN_AERO).getTarget() - oldCrew.getGunnery(),
                      0);
            } else if (unit.getEntity() instanceof Mek) {
                final megamek.common.enums.Gender gender = oldCrew.getGender();
                person = campaign.getPlayerForce()
                               .getHumanResources()
                               .newPerson(campaign,
                                     mekhq.campaign.personnel.enums.PersonnelRole.MEKWARRIOR,
                                     factionCode,
                                     gender);
                person.addSkill(SkillType.S_PILOT_MEK,
                      SkillType.getType(SkillType.S_PILOT_MEK).getTarget() - oldCrew.getPiloting(),
                      0);
                person.addSkill(SkillType.S_GUN_MEK,
                      SkillType.getType(SkillType.S_GUN_MEK).getTarget() - oldCrew.getGunnery(),
                      0);
            } else if (unit.getEntity() instanceof Aero) {
                final megamek.common.enums.Gender gender = oldCrew.getGender();
                person = campaign.getPlayerForce()
                               .getHumanResources()
                               .newPerson(campaign,
                                     mekhq.campaign.personnel.enums.PersonnelRole.AEROSPACE_PILOT,
                                     factionCode,
                                     gender);
                person.addSkill(SkillType.S_PILOT_AERO,
                      SkillType.getType(SkillType.S_PILOT_AERO).getTarget() - oldCrew.getPiloting(),
                      0);
                person.addSkill(SkillType.S_GUN_AERO,
                      SkillType.getType(SkillType.S_GUN_AERO).getTarget() - oldCrew.getGunnery(),
                      0);
            } else if (unit.getEntity() instanceof ConvFighter) {
                final megamek.common.enums.Gender gender = oldCrew.getGender();
                person = campaign.getPlayerForce()
                               .getHumanResources()
                               .newPerson(campaign,
                                     mekhq.campaign.personnel.enums.PersonnelRole.CONVENTIONAL_AIRCRAFT_PILOT,
                                     factionCode,
                                     gender);
                person.addSkill(SkillType.S_PILOT_JET,
                      SkillType.getType(SkillType.S_PILOT_JET).getTarget() - oldCrew.getPiloting(),
                      0);
                person.addSkill(SkillType.S_GUN_JET,
                      SkillType.getType(SkillType.S_GUN_JET).getTarget() - oldCrew.getGunnery(),
                      0);
            } else if (unit.getEntity() instanceof ProtoMek) {
                final megamek.common.enums.Gender gender = oldCrew.getGender();
                person = campaign.getPlayerForce()
                               .getHumanResources()
                               .newPerson(campaign,
                                     mekhq.campaign.personnel.enums.PersonnelRole.PROTOMEK_PILOT,
                                     factionCode,
                                     gender);
                person.addSkill(SkillType.S_GUN_PROTO,
                      SkillType.getType(SkillType.S_GUN_PROTO).getTarget() - oldCrew.getGunnery(),
                      0);
                person.addSkill(SkillType.S_PILOT_PROTO,
                      SkillType.getType(SkillType.S_PILOT_PROTO).getTarget() - oldCrew.getPiloting(),
                      0);
            } else if (unit.getEntity() instanceof VTOL) {
                final megamek.common.enums.Gender gender = oldCrew.getGender();
                person = campaign.getPlayerForce()
                               .getHumanResources()
                               .newPerson(campaign,
                                     mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_VTOL,
                                     factionCode,
                                     gender);
                person.addSkill(SkillType.S_PILOT_VTOL,
                      SkillType.getType(SkillType.S_PILOT_VTOL).getTarget() - oldCrew.getPiloting(),
                      0);
                person.addSkill(SkillType.S_GUN_VEE,
                      SkillType.getType(SkillType.S_GUN_VEE).getTarget() - oldCrew.getGunnery(),
                      0);
            } else {
                // assume tanker if we got here
                final megamek.common.enums.Gender gender = oldCrew.getGender();
                person = campaign.getPlayerForce()
                               .getHumanResources()
                               .newPerson(campaign,
                                     mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_GROUND,
                                     factionCode,
                                     gender);
                person.addSkill(SkillType.S_PILOT_GVEE,
                      SkillType.getType(SkillType.S_PILOT_GVEE).getTarget() - oldCrew.getPiloting(),
                      0);
                person.addSkill(SkillType.S_GUN_VEE,
                      SkillType.getType(SkillType.S_GUN_VEE).getTarget() - oldCrew.getGunnery(),
                      0);
            }

            migrateCrewData(person, oldCrew, 0, true);
            drivers.add(person);
            // endregion Solo Pilot
        } else {
            if (oldCrew.getSlotCount() > 1) {
                // region Multi-Slot Crew
                for (int slot = 0; slot < oldCrew.getSlotCount(); slot++) {
                    Person person = null;
                    if (unit.getEntity() instanceof Mek) {
                        final megamek.common.enums.Gender gender = oldCrew.getGender(slot);
                        person = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.MEKWARRIOR,
                                        factionCode,
                                        gender);
                        person.addSkill(SkillType.S_PILOT_MEK,
                              SkillType.getType(SkillType.S_PILOT_MEK).getTarget() - oldCrew.getPiloting(slot),
                              0);
                        person.addSkill(SkillType.S_GUN_MEK,
                              SkillType.getType(SkillType.S_GUN_MEK).getTarget() - oldCrew.getGunnery(slot),
                              0);
                    } else if (unit.getEntity() instanceof Aero) {
                        final megamek.common.enums.Gender gender = oldCrew.getGender(slot);
                        person = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.AEROSPACE_PILOT,
                                        factionCode,
                                        gender);
                        person.addSkill(SkillType.S_PILOT_AERO,
                              SkillType.getType(SkillType.S_PILOT_AERO).getTarget() - oldCrew.getPiloting(slot),
                              0);
                        person.addSkill(SkillType.S_GUN_AERO,
                              SkillType.getType(SkillType.S_GUN_AERO).getTarget() - oldCrew.getGunnery(slot),
                              0);
                    }
                    if (null != person) {
                        if (!oldCrew.getExternalIdAsString(numberPeopleGenerated).equals("-1")) {
                            person.setId(UUID.fromString(oldCrew.getExternalIdAsString(numberPeopleGenerated)));
                        }

                        migrateCrewData(person, oldCrew, numberPeopleGenerated++, true);
                        drivers.add(person);
                    }
                }
                // endregion Multi-Slot Crew
            }
            // This is a nightmare case, not just for BA. We are also currently assuming
            // that MM and
            // therefore the MUL will contain the correct number of crew if more than 1 is
            // included.
            // TODO : This should not be an else statement, but rather based on a comparison
            // between
            // TODO : the numberPeopleGenerated and a fixed u.getFullCrewSize() (because
            // that doesn't
            // TODO : necessarily provide the correct number when called based on my current
            // read on
            // TODO : 26-Feb-2020)
            else {
                // Generate drivers for multi-crewed vehicles and vessels

                // BA are a nightmare. The getTotalDriverNeeds will adjust for
                // missing/destroyed suits,
                // but we can't change that because lots of other stuff needs that to be right,
                // so we will hack
                // it here to make it the starting squad size
                int driversNeeded = unit.getTotalDriverNeeds();
                if (unit.getEntity() instanceof BattleArmor) {
                    driversNeeded = ((BattleArmor) unit.getEntity()).getSquadSize();
                }

                for (int slot = 0; slot < driversNeeded; slot++) {
                    Person person;
                    if (unit.getEntity() instanceof SmallCraft || unit.getEntity() instanceof Jumpship) {
                        final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                        person = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.VESSEL_PILOT,
                                        factionCode,
                                        gender);
                        person.addSkill(SkillType.S_PILOT_SPACE,
                              randomSkillFromTarget(SkillType.getType(SkillType.S_PILOT_SPACE).getTarget() -
                                                          oldCrew.getPiloting()),
                              0);
                    } else if (unit.getEntity() instanceof BattleArmor) {
                        final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                        person = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.BATTLE_ARMOUR,
                                        factionCode,
                                        gender);
                        person.addSkill(SkillType.S_GUN_BA,
                              randomSkillFromTarget(SkillType.getType(SkillType.S_GUN_BA).getTarget() -
                                                          oldCrew.getGunnery()),
                              0);
                    } else if (unit.getEntity() instanceof Infantry) {
                        final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                        person = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.SOLDIER,
                                        factionCode,
                                        gender);
                        person.addSkill(SkillType.S_SMALL_ARMS,
                              randomSkillFromTarget(SkillType.getType(SkillType.S_SMALL_ARMS).getTarget() -
                                                          oldCrew.getGunnery()),
                              0);
                    } else if (unit.getEntity() instanceof VTOL) {
                        final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                        person = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_VTOL,
                                        factionCode,
                                        gender);
                        person.addSkill(SkillType.S_PILOT_VTOL,
                              SkillType.getType(SkillType.S_PILOT_VTOL).getTarget() - oldCrew.getPiloting(),
                              0);
                        person.addSkill(SkillType.S_GUN_VEE,
                              SkillType.getType(SkillType.S_GUN_VEE).getTarget() - oldCrew.getGunnery(),
                              0);
                    } else if (unit.getEntity() instanceof Mek) {
                        final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                        person = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.MEKWARRIOR,
                                        factionCode,
                                        gender);
                        person.addSkill(SkillType.S_PILOT_MEK,
                              SkillType.getType(SkillType.S_PILOT_MEK).getTarget() - oldCrew.getPiloting(),
                              0);
                        person.addSkill(SkillType.S_GUN_MEK,
                              SkillType.getType(SkillType.S_GUN_MEK).getTarget() - oldCrew.getGunnery(),
                              0);
                    } else {
                        // assume tanker if we got here
                        final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                        person = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_GROUND,
                                        factionCode,
                                        gender);
                        person.addSkill(SkillType.S_PILOT_GVEE,
                              SkillType.getType(SkillType.S_PILOT_GVEE).getTarget() - oldCrew.getPiloting(),
                              0);
                        person.addSkill(SkillType.S_GUN_VEE,
                              SkillType.getType(SkillType.S_GUN_VEE).getTarget() - oldCrew.getGunnery(),
                              0);
                    }

                    migrateCrewData(person, oldCrew, numberPeopleGenerated++, true);
                    drivers.add(person);
                }

                // Re-balance as needed to balance
                if (!drivers.isEmpty()) {
                    if (unit.getEntity() instanceof SmallCraft || unit.getEntity() instanceof Jumpship) {
                        rebalanceCrew(oldCrew.getPiloting(), drivers, SkillType.S_PILOT_SPACE);
                    } else if (unit.getEntity() instanceof BattleArmor) {
                        rebalanceCrew(oldCrew.getGunnery(), drivers, SkillType.S_GUN_BA);
                    } else if (unit.getEntity() instanceof Infantry) {
                        rebalanceCrew(oldCrew.getGunnery(), drivers, SkillType.S_SMALL_ARMS);
                    }
                }

                if (!unit.usesSoldiers()) {
                    // Generate gunners for multi-crew vehicles
                    for (int slot = 0; slot < unit.getTotalGunnerNeeds(); slot++) {
                        Person person;
                        if (unit.getEntity() instanceof SmallCraft || unit.getEntity() instanceof Jumpship) {
                            final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                            person = campaign.getPlayerForce()
                                      .getHumanResources()
                                      .newPerson(campaign,
                                            mekhq.campaign.personnel.enums.PersonnelRole.VESSEL_GUNNER,
                                            factionCode,
                                            gender);
                            person.addSkill(SkillType.S_GUN_SPACE,
                                  randomSkillFromTarget(SkillType.getType(SkillType.S_GUN_SPACE).getTarget() -
                                                              oldCrew.getGunnery()),
                                  0);
                        } else if (unit.getEntity() instanceof Mek) {
                            final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                            person = campaign.getPlayerForce()
                                      .getHumanResources()
                                      .newPerson(campaign,
                                            mekhq.campaign.personnel.enums.PersonnelRole.MEKWARRIOR,
                                            factionCode,
                                            gender);
                            person.addSkill(SkillType.S_PILOT_MEK,
                                  SkillType.getType(SkillType.S_PILOT_MEK).getTarget() - oldCrew.getPiloting(),
                                  0);
                            person.addSkill(SkillType.S_GUN_MEK,
                                  SkillType.getType(SkillType.S_GUN_MEK).getTarget() - oldCrew.getGunnery(),
                                  0);
                        } else {
                            if (unit.getEntity().getMovementMode().isMarine()) {
                                final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                                person = campaign.getPlayerForce()
                                          .getHumanResources()
                                          .newPerson(campaign,
                                                mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_NAVAL,
                                                factionCode,
                                                gender);
                                person.addSkill(SkillType.S_PILOT_NVEE,
                                      SkillType.getType(SkillType.S_PILOT_NVEE).getTarget() - oldCrew.getPiloting(),
                                      0);
                            } else if (unit.getEntity() instanceof VTOL) {

                                final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                                person = campaign.getPlayerForce()
                                          .getHumanResources()
                                          .newPerson(campaign,
                                                mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_VTOL,
                                                factionCode,
                                                gender);
                                person.addSkill(SkillType.S_PILOT_VTOL,
                                      SkillType.getType(SkillType.S_PILOT_VTOL).getTarget() - oldCrew.getPiloting(),
                                      0);
                            } else {
                                final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                                person = campaign.getPlayerForce()
                                          .getHumanResources()
                                          .newPerson(campaign,
                                                mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_GROUND,
                                                factionCode,
                                                gender);
                                person.addSkill(SkillType.S_PILOT_GVEE,
                                      SkillType.getType(SkillType.S_PILOT_GVEE).getTarget() - oldCrew.getPiloting(),
                                      0);
                            }

                            person.addSkill(SkillType.S_GUN_VEE,
                                  randomSkillFromTarget(SkillType.getType(SkillType.S_GUN_VEE).getTarget() -
                                                              oldCrew.getGunnery()),
                                  0);
                        }

                        migrateCrewData(person, oldCrew, numberPeopleGenerated++, true);
                        gunners.add(person);
                    }

                    // Regenerate gunners as needed to balance
                    if (!gunners.isEmpty()) {
                        if (unit.getEntity() instanceof Tank) {
                            rebalanceCrew(oldCrew.getGunnery(), gunners, SkillType.S_GUN_VEE);
                        } else if (unit.getEntity() instanceof SmallCraft || unit.getEntity() instanceof Jumpship) {
                            rebalanceCrew(oldCrew.getGunnery(), gunners, SkillType.S_GUN_SPACE);
                        }
                    }
                }
            }

            for (int slot = 0; slot < unit.getTotalCrewNeeds(); slot++) {
                PersonnelRole role;
                if (unit.getEntity().isLargeCraft()) {
                    role = PersonnelRole.VESSEL_CREW;
                } else if (unit.getEntity() instanceof Tank) {
                    if (unit.getEntity().getMovementMode().isMarine()) {
                        role = PersonnelRole.VEHICLE_CREW_NAVAL;
                    } else if (unit.getEntity().getMovementMode().isVTOL()) {
                        role = PersonnelRole.VEHICLE_CREW_VTOL;
                    } else {
                        role = PersonnelRole.VEHICLE_CREW_GROUND;
                    }
                } else if (unit.getEntity().isConventionalFighter()) {
                    role = PersonnelRole.CONVENTIONAL_AIRCRAFT_PILOT;
                } else {
                    role = PersonnelRole.ASTECH;
                }
                final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                Person person = campaign.getPlayerForce()
                                      .getHumanResources()
                                      .newPerson(campaign, role, factionCode, gender);

                migrateCrewData(person, oldCrew, numberPeopleGenerated++, false);
                vesselCrew.add(person);
            }

            if (unit.canTakeNavigator()) {
                final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                navigator = campaign.getPlayerForce()
                                  .getHumanResources()
                                  .newPerson(campaign,
                                        mekhq.campaign.personnel.enums.PersonnelRole.VESSEL_NAVIGATOR,
                                        factionCode,
                                        gender);
                migrateCrewData(navigator, oldCrew, numberPeopleGenerated++, false);
            }

            if (unit.canTakeTechOfficer()) {
                if (unit.getEntity().getMovementMode().isMarine()) {
                    final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                    consoleCommander = campaign.getPlayerForce()
                                        .getHumanResources()
                                        .newPerson(campaign,
                                              mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_NAVAL,
                                              factionCode,
                                              gender);
                } else if (unit.getEntity() instanceof VTOL) {
                    final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                    consoleCommander = campaign.getPlayerForce()
                                        .getHumanResources()
                                        .newPerson(campaign,
                                              mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_VTOL,
                                              factionCode,
                                              gender);
                } else {
                    final megamek.common.enums.Gender gender = oldCrew.getGender(numberPeopleGenerated);
                    consoleCommander = campaign.getPlayerForce()
                                        .getHumanResources()
                                        .newPerson(campaign,
                                              mekhq.campaign.personnel.enums.PersonnelRole.VEHICLE_CREW_GROUND,
                                              factionCode,
                                              gender);
                }

                migrateCrewData(consoleCommander, oldCrew, numberPeopleGenerated, false);
            }
        }

        // region Data Gathering
        Map<CrewType, Collection<Person>> result = new HashMap<>();
        if (!drivers.isEmpty()) {
            if (unit.usesSoloPilot()) {
                result.put(CrewType.PILOT, drivers);
            } else if (unit.usesSoldiers()) {
                result.put(CrewType.SOLDIER, drivers);
            } else {
                result.put(CrewType.DRIVER, drivers);
            }
        }
        if (!gunners.isEmpty()) {
            result.put(CrewType.GUNNER, gunners);
        }
        if (!vesselCrew.isEmpty()) {
            result.put(CrewType.VESSEL_CREW, vesselCrew);
        }
        if (null != navigator) {
            result.put(CrewType.NAVIGATOR, Collections.singletonList(navigator));
        }
        if (null != consoleCommander) {
            result.put(CrewType.TECH_OFFICER, Collections.singletonList(consoleCommander));
        }
        // endregion Data Gathering
        return result;
    }

    /**
     * Adjusts the skill levels of the given list of people in the given skill until the average skill level matches the
     * given desired skill level (desiredSkill)
     */
    private static void rebalanceCrew(int desiredSkill, List<Person> people, String skillType) {
        int totalGunnery = 0;
        int targetNum = SkillType.getType(skillType).getTarget();

        for (Person person : people) {
            totalGunnery += (targetNum - person.getSkill(skillType).getLevel());
        }

        int averageGunnery = (int) Math.round(((double) totalGunnery) / people.size());
        int skillIncrement = averageGunnery > desiredSkill ? 1 : -1;

        List<Person> eligiblePeople = new ArrayList<>(people);

        // instead of using a monte carlo method:
        // pick a random person from the crew, update their desired skill one point in
        // the direction we want to go. Eventually we will reach the desired skill we
        // want.
        while (averageGunnery != desiredSkill) {
            Person person = ObjectUtility.getRandomItem(eligiblePeople);
            int skillLevel = person.getSkill(skillType).getLevel();

            // this is put in place to prevent skills from going below minimum or above
            // maximum
            // we eliminate people from the group of that can have their skills changed
            // if they would do so.
            boolean skillCannotChange = true;
            while (skillCannotChange) {
                if ((skillLevel < 0) && (skillIncrement == -1) ||
                          (skillLevel >= SkillType.NUM_LEVELS) && (skillIncrement == 1)) {
                    eligiblePeople.remove(person);
                    person = ObjectUtility.getRandomItem(eligiblePeople);

                    // if we can't drop anyone's skill any lower or raise it any higher than forget
                    // it
                    if (person == null) {
                        return;
                    }

                    skillLevel = person.getSkill(skillType).getLevel();
                } else {
                    skillCannotChange = false;
                }
            }

            // this is counter-intuitive, but skills go from 0 (best) to 8 (worst)
            person.getSkill(skillType).setLevel(skillLevel + skillIncrement);
            totalGunnery -= skillIncrement;
            averageGunnery = (int) Math.round(((double) totalGunnery) / people.size());
        }
    }

    /**
     * Function that determines what name should be used by a person that is created through crew And then assigns them
     * a pre-selected portrait, provided one is to their index Additionally, any extraData parameters should be migrated
     * here
     *
     * @param person      the person to be renamed, if applicable
     * @param oldCrew     the crew object they were a part of
     * @param crewIndex   the index of the person in the crew
     * @param crewOptions whether to run the populateOptionsFromCrew for this person
     */
    private static void migrateCrewData(Person person, Crew oldCrew, int crewIndex, boolean crewOptions) {
        if (crewOptions) {
            populateOptionsFromCrew(person, oldCrew);
        }

        // this is a bit of a hack, but instead of tracking it elsewhere we only set
        // gender to
        // male or female when a name is generated. G_RANDOMIZE will therefore only be
        // returned for
        // crew that don't have names, so we can just leave them with their randomly
        // generated name
        if (oldCrew.getGender(crewIndex) != Gender.RANDOMIZE) {
            String givenName = oldCrew.getExtraDataValue(crewIndex, Crew.MAP_GIVEN_NAME);

            if (StringUtility.isNullOrBlank(givenName)) {
                String name = oldCrew.getName(crewIndex);

                if (!(name.equalsIgnoreCase(RandomNameGenerator.UNNAMED) ||
                            name.equalsIgnoreCase(RandomNameGenerator.UNNAMED_FULL_NAME))) {
                    person.migrateName(name);
                }
            } else {
                person.setGivenName(givenName);
                person.setSurname(oldCrew.getExtraDataValue(crewIndex, Crew.MAP_SURNAME));
                if (person.getSurname() == null) {
                    person.setSurname("");
                }

                String phenotype = oldCrew.getExtraDataValue(crewIndex, Crew.MAP_PHENOTYPE);
                if (phenotype != null) {
                    Phenotype resolvedPhenotype = Phenotype.fromString(phenotype);
                    person.setPhenotype(resolvedPhenotype);
                    applyPhenotypeSkillBonus(person, resolvedPhenotype);
                }

                String bloodname = oldCrew.getExtraDataValue(crewIndex, Crew.MAP_BLOOD_NAME);
                person.setBloodname(bloodname == null ? "" : bloodname);
            }

            // Only created crew can be assigned a portrait, so this is safe to put in here
            if (!oldCrew.getPortrait(crewIndex).isDefault()) {
                person.setPortrait(oldCrew.getPortrait(crewIndex).clone());
            }
        }
    }

    /**
     * Applies the Clan Trueborn {@code +1} "Misc bonus" to a person's phenotype-appropriate profession skills.
     *
     * <p>Personnel converted from an {@link Crew} (such as captured enemy pilots) have their skills
     * seeded directly from the crew's gunnery and piloting, so they never pass through the skill generator that would
     * otherwise apply this bonus. Without this, Trueborn prisoners and bondsmen were missing the {@code +1} bonus that
     * hired and Ronin Trueborn personnel receive.</p>
     *
     * @param person    the person whose skills should receive the bonus
     * @param phenotype the phenotype determining which skills are bonused
     */
    static void applyPhenotypeSkillBonus(Person person, Phenotype phenotype) {
        for (String skillName : phenotype.getBonusSkills()) {
            Skill skill = person.getSkill(skillName);
            if (skill != null) {
                skill.setBonus(skill.getBonus() + 1);
            }
        }
    }

    /**
     * Worker function that takes the PersonnelOptions (SPAs, in other words) from the given "old crew" and sets them
     * for a person.
     *
     * @param p       The person whose SPAs to populate
     * @param oldCrew The entity the SPAs of whose crew we're importing
     */
    private static void populateOptionsFromCrew(Person p, Crew oldCrew) {
        Enumeration<IOption> optionsEnum = oldCrew.getOptions().getOptions();
        while (optionsEnum.hasMoreElements()) {
            IOption currentOption = optionsEnum.nextElement();
            p.getOptions().getOption(currentOption.getName()).setValue(currentOption.getValue());
        }
    }

    public static int generateRandomExp() {
        int roll = Compute.randomInt(100);
        if (roll < 20) { // 20% chance of a randomized xp
            return (Compute.randomInt(8) + 1);
        } else if (roll < 40) { // 20% chance of 3 xp
            return 3;
        } else if (roll < 60) { // 20% chance of 2 xp
            return 2;
        } else if (roll < 80) { // 20% chance of 1 xp
            return 1;
        } else {
            return 0; // 20% chance of no xp
        }
    }

    public static int rollSpecialAbilities(int bonus) {
        int roll = Compute.d6(2) + bonus;
        if (roll < 10) {
            return 0;
        } else if (roll < 12) {
            return 1;
        } else {
            return 2;
        }
    }

    public static boolean rollProbability(int prob) {
        return Compute.randomInt(100) <= prob;
    }

    /**
     * Calculates the age based on the experience level and clan status.
     *
     * <p>This method computes the age of a character by rolling a number of exploding d6 dice determined by
     * the experience level, adding the results to a base age. The number of dice rolled and starting conditions vary by
     * level:</p>
     * <ul>
     *   <li>All levels except {@code EXP_NONE}: rolls {@code (2 * experienceLevel) + 1} dice and starts
     *       with a base age of {@code 14}.</li>
     *   <li>{@code EXP_NONE}: rolls {@code (EXP_ELITE * 2) + 1} dice but starts with a base age of
     *       {@code 0}, using only the raw dice sum as the result.</li>
     * </ul>
     *
     * <p>Each die may explode: if a d6 rolls {@code 6}, one additional d6 is rolled and
     * {@code (additionalRoll - 1)} is added, giving an effective single-die range of {@code 1–11}.</p>
     *
     * <p>If {@code isClan} is {@code true} and the experience level is not {@code EXP_NONE}, each
     * individual die result (after any explosion) is halved and rounded up before being added to the
     * running total.</p>
     *
     * <p>For all experience levels except {@code EXP_NONE}, the final age is clamped to a minimum
     * of {@code 16}.</p>
     *
     * <p>The calculated average age for each experience level is shown below (rounded to one decimal):</p>
     *
     * <table border="1">
     *   <caption><strong>Average Ages by Experience Level</strong></caption>
     *   <tr>
     *     <th>Experience Level</th>
     *     <th>Non-Clan Average Age</th>
     *     <th>Clan Average Age</th>
     *   </tr>
     *   <tr>
     *     <td>EXP_NONE</td>
     *     <td>27.4</td>
     *     <td>27.4</td>
     *   </tr>
     *   <tr>
     *     <td>EXP_ULTRA_GREEN</td>
     *     <td>21.8</td>
     *     <td>18.9</td>
     *   </tr>
     *   <tr>
     *     <td>EXP_GREEN</td>
     *     <td>27.8</td>
     *     <td>22.8</td>
     *   </tr>
     *   <tr>
     *     <td>EXP_REGULAR</td>
     *     <td>35.6</td>
     *     <td>27.3</td>
     *   </tr>
     *   <tr>
     *     <td>EXP_VETERAN</td>
     *     <td>43.4</td>
     *     <td>31.7</td>
     *   </tr>
     *   <tr>
     *     <td>EXP_ELITE</td>
     *     <td>51.3</td>
     *     <td>36.3</td>
     *   </tr>
     *   <tr>
     *     <td>EXP_HEROIC</td>
     *     <td>59.1</td>
     *     <td>40.7</td>
     *   </tr>
     *   <tr>
     *     <td>EXP_LEGENDARY</td>
     *     <td>66.9</td>
     *     <td>45.2</td>
     *   </tr>
     * </table>
     *
     * <p><strong>Note:</strong> {@code EXP_NONE} produces identical averages for Clan and non-Clan
     * characters because the Clan halving modifier is not applied at that experience level.</p>
     *
     * @param experienceLevel The experience level of the character. Must be one of the constants defined in
     *                        {@code SkillType}. Values above {@code EXP_LEGENDARY} are clamped to
     *                        {@code EXP_LEGENDARY}.
     * @param isClan          {@code true} if the character is part of a Clan, halving each die result (rounded up)
     *                        before adding it to the age total; does not apply when {@code experienceLevel} is
     *                        {@code EXP_NONE}. {@code false} otherwise.
     *
     * @return The calculated age of the character based on the input parameters.
     */
    public static int getAgeByExpLevel(int experienceLevel, boolean isClan) {
        if (experienceLevel > EXP_LEGENDARY) {
            experienceLevel = EXP_LEGENDARY;
        }

        final int MINIMUM_DIE_COUNT = 2;
        int baseAge = 16 - MINIMUM_DIE_COUNT;

        if (experienceLevel == EXP_NONE) {
            baseAge = 0; // only use the result of the dice roll
        }

        int age = baseAge;

        // How many dice to roll
        final int DIE_MULTIPLIER = 2;
        int diceCount = MINIMUM_DIE_COUNT;

        if (experienceLevel == EXP_NONE) {
            diceCount = (EXP_ELITE * DIE_MULTIPLIER) + 1;
        } else if (experienceLevel != EXP_ULTRA_GREEN) {
            diceCount = (experienceLevel * DIE_MULTIPLIER) + 1;
        }

        // Handle exploding dice
        for (int i = 0; i < diceCount; i++) {
            int roll = Compute.d6(1);

            if (roll == 6) {
                roll += (Compute.d6() - 1);
            }

            if (isClan && (experienceLevel != EXP_NONE)) {
                roll = (int) Math.ceil(roll / 2.0);
            }

            age += roll;
        }

        // Clamp age, if necessary
        if (experienceLevel != EXP_NONE) {
            age = Math.max(16, age);
        }

        return age;
    }

    public static String getOptionDisplayName(IOption option) {
        String name = option.getDisplayableNameWithValue();
        name = name.replaceAll("\\(.+?\\)", "");
        return name;
    }

    public static String printMoneyArray(Money... array) {
        StringJoiner joiner = new StringJoiner(",");
        for (Money value : array) {
            joiner.add(value.toXmlString());
        }
        return joiner.toString();
    }

    public static Money[] readMoneyArray(Node node) {
        return readMoneyArray(node, 0);
    }

    public static Money[] readMoneyArray(Node node, int minimumSize) {
        String[] values = node.getTextContent().trim().split(",");
        Money[] result = new Money[max(values.length, minimumSize)];

        for (int i = 0; i < values.length; i++) {
            result[i] = Money.fromXmlString(values[i]);
        }

        for (int i = values.length; i < result.length; i++) {
            result[i] = Money.zero();
        }

        return result;
    }

    public static int getSimpleTechLevel(int level) {
        return switch (level) {
            case TechConstants.T_IS_TW_NON_BOX,
                 TechConstants.T_CLAN_TW,
                 TechConstants.T_IS_TW_ALL,
                 TechConstants.T_TW_ALL -> CampaignOptions.TECH_STANDARD;
            case TechConstants.T_IS_ADVANCED, TechConstants.T_CLAN_ADVANCED -> CampaignOptions.TECH_ADVANCED;
            case TechConstants.T_IS_EXPERIMENTAL, TechConstants.T_CLAN_EXPERIMENTAL ->
                  CampaignOptions.TECH_EXPERIMENTAL;
            case TechConstants.T_IS_UNOFFICIAL, TechConstants.T_CLAN_UNOFFICIAL -> CampaignOptions.TECH_UNOFFICIAL;
            case TechConstants.T_TECH_UNKNOWN -> CampaignOptions.TECH_UNKNOWN;
            default -> CampaignOptions.TECH_INTRO;
        };
    }

    /**
     * Copied an existing file into a new file
     *
     * @param inFile  the existing input file
     * @param outFile the new file to copy into
     *
     * @see <a href="http://www.roseindia.net/java/beginners/copyfile.shtml">Rose
     *       India's tutorial</a> for the original code source
     */
    public static void copyfile(final File inFile, final File outFile) {
        try (FileInputStream fis = new FileInputStream(inFile); FileOutputStream fos = new FileOutputStream(outFile)) {
            byte[] buf = new byte[1024];
            int len;
            while ((len = fis.read(buf)) > 0) {
                fos.write(buf, 0, len);
            }

            LOGGER.info("Copied file {} to file {}", inFile.getPath(), outFile.getPath());
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }
    }

    /**
     * Exports a JTable to a CSV file, using column text converters for {@link MHQTableModel} cells. HTML line breaks
     * become newlines within CSV fields, and other HTML tags are removed.
     *
     * @param table the table to save to csv
     * @param file  the file to save to
     *
     * @return a report summarizing how many rows were written if the operation succeeded or an error report otherwise
     */
    public static String exportTableToCSV(JTable table, File file) {
        TableModel model = table.getModel();
        String[] columns = new String[model.getColumnCount()];
        for (int i = 0; i < model.getColumnCount(); i++) {
            columns[i] = model.getColumnName(i);
        }

        String report;
        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(file.getPath()));
              CSVPrinter csvPrinter = new CSVPrinter(writer, CSVFormat.DEFAULT.withHeader(columns))) {
            for (int i = 0; i < model.getRowCount(); i++) {
                Object[] toWrite = new String[model.getColumnCount()];
                for (int j = 0; j < model.getColumnCount(); j++) {
                    Object value = model.getValueAt(i, j);
                    String text = null;
                    if (value != null) {
                        text = model instanceof MHQTableModel<?, ?> mhqTableModel
                                     ? mhqTableModel.getAllColumns().get(j).getText(value)
                                     : value.toString();
                    }
                    toWrite[j] = (text != null)
                                       ? ReportingUtilities.stripHtmlTags(text.replaceAll("(?i)<br\\s*/?>", "\n"))
                                       : "";
                }
                csvPrinter.printRecord(toWrite);
            }

            csvPrinter.flush();

            report = model.getRowCount() + " " + resourceMap.getString("RowsWritten.text");
        } catch (Exception ioe) {
            LOGGER.error("Error exporting JTable", ioe);
            report = "Error exporting JTable. See log for details.";
        }
        return report;
    }

    public static Vector<String> splitString(String str, String sep) {
        StringTokenizer st = new StringTokenizer(str, sep);
        Vector<String> output = new Vector<>();
        while (st.hasMoreTokens()) {
            output.add(st.nextToken());
        }
        return output;
    }

    public static String combineString(Collection<String> vec, String sep) {
        if ((null == vec) || (null == sep)) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (String part : vec) {
            if (first) {
                first = false;
            } else {
                sb.append(sep);
            }
            sb.append(part);
        }
        return sb.toString();
    }

    /** @return the input string with all words capitalized */
    public static String capitalize(String str) {
        if ((null == str) || str.isEmpty()) {
            return str;
        }
        final char[] buffer = str.toCharArray();
        boolean capitalizeNext = true;
        for (int i = 0; i < buffer.length; i++) {
            final char ch = buffer[i];
            if (Character.isWhitespace(ch)) {
                capitalizeNext = true;
            } else if (capitalizeNext) {
                buffer[i] = Character.toTitleCase(ch);
                capitalizeNext = false;
            }
        }
        return new String(buffer);
    }

    public static String getRomanNumeralsFromArabicNumber(int level, boolean checkZero) {
        // If we're 0, then we just return an empty string
        if (checkZero && level == 0) {
            return "";
        }

        // Roman numeral, prepended with a space for display purposes
        StringBuilder roman = new StringBuilder(" ");
        int num = level + 1;

        for (int i = 0; i < arabicNumbers.length; i++) {
            while (num > arabicNumbers[i]) {
                roman.append(romanNumerals[i]);
                num -= arabicNumbers[i];
            }
        }

        return roman.toString();
    }

    public static Map<String, Integer> sortMapByValue(Map<String, Integer> unsortMap, boolean highFirst) {

        // Convert Map to List
        List<Entry<String, Integer>> list = new LinkedList<>(unsortMap.entrySet());

        // Sort list with comparator, to compare the Map values
        list.sort(Entry.comparingByValue());

        // Convert sorted map back to a Map
        Map<String, Integer> sortedMap = new LinkedHashMap<>();
        if (highFirst) {
            ListIterator<Entry<String, Integer>> li = list.listIterator(list.size());
            while (li.hasPrevious()) {
                Entry<String, Integer> entry = li.previous();
                sortedMap.put(entry.getKey(), entry.getValue());
            }
        } else {
            for (Entry<String, Integer> entry : list) {
                sortedMap.put(entry.getKey(), entry.getValue());
            }
        }

        return sortedMap;
    }

    public static boolean isLikelyCapture(Entity en) {
        // most of these conditions are now controlled better in en.canEscape, but there
        // are some additional ones we want to add
        if (!en.canEscape()) {
            return true;
        }
        return en.isDestroyed() || en.isDoomed() || en.isStalled() || en.isStuck();
    }

    /**
     * Run through the directory and call parser.parse(fis) for each XML file found. Don't recurse.
     */
    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void parseXMLFiles(String dirName, Consumer<FileInputStream> parser) {
        parseXMLFiles(dirName, parser, false);
    }

    /**
     * Run through the directory and call parser.parse(fis) for each XML file found. This was originally used to read in
     * the planetary system data, but we are now doing that with YML code in Systems.java#loadDefault. Leaving this
     * here, in case it is useful for something in the future.
     */
    public static void parseXMLFiles(String dirName, Consumer<FileInputStream> parser, boolean recurse) {
        if ((null == dirName) || (null == parser)) {
            throw new NullPointerException();
        }
        File dir = new File(dirName);
        if (dir.isDirectory()) {
            File[] files = dir.listFiles((dir1, name) -> name.toLowerCase(Locale.ROOT).endsWith(".xml"));
            if ((null != files) && (files.length > 0)) {
                // Case-insensitive sorting. Yes, even on Windows. Deal with it.
                Arrays.sort(files, Comparator.comparing(File::getPath));
                // Try parsing and updating the main list, one by one
                for (File file : files) {
                    if (file.isFile()) {
                        try (FileInputStream fis = new FileInputStream(file)) {
                            parser.accept(fis);
                        } catch (Exception ex) {
                            // Ignore this file then
                            LOGGER.error(ex, "Exception trying to parse {} - ignoring.", file.getPath());
                        }
                    }
                }
            }

            if (!recurse) {
                // We're done
                return;
            }

            // Get subdirectories too
            File[] dirs = dir.listFiles();
            if (null != dirs && dirs.length > 0) {
                Arrays.sort(dirs, Comparator.comparing(File::getPath));
                for (File subDirectory : dirs) {
                    if (subDirectory.isDirectory()) {
                        parseXMLFiles(subDirectory.getPath(), parser, true);
                    }
                }
            }
        }
    }

    /**
     * Converts a given Image into a BufferedImage
     *
     * @param img The Image to be converted
     *
     * @return The converted BufferedImage
     */
    public static BufferedImage toBufferedImage(Image img) {
        if (img instanceof BufferedImage) {
            return (BufferedImage) img;
        }

        // Create a buffered image with transparency
        BufferedImage bImage = new BufferedImage(img.getWidth(null), img.getHeight(null), BufferedImage.TYPE_INT_ARGB);

        // Draw the image on to the buffered image
        Graphics2D bGr = bImage.createGraphics();
        bGr.drawImage(img, 0, 0, null);
        bGr.dispose();

        // Return the buffered image
        return bImage;
    }

    /**
     * Checks whether the lobby can load this passenger after allocating bays to earlier deploying passengers.
     * The lobby resets TO&amp;E reservations, so neither checking current space nor reserving live bays is safe here.
     *
     * @param passenger the unit that needs transport
     * @param ship      the assigned ship
     * @param deploying units that passed the general deployment checks
     *
     * @return whether the passenger gets a usable bay
     */
    public static boolean canLoadOnShip(Unit passenger, Unit ship, Set<Unit> deploying) {
        Entity transport;
        try {
            transport = SerializationUtils.clone(ship.getEntity());
        } catch (SerializationException ex) {
            LOGGER.error(ex, "Cannot check bay space on transport {}", ship.getId());
            return false;
        }
        Entity cargo = passenger.getEntity();
        // The owner is transient. The lobby gives all player units the same owner.
        if (cargo.getOwner() != null) {
            transport.setOwner(cargo.getOwner());
        }
        transport.resetTransporter();
        if (!transport.canLoad(cargo, false)) {
            return false;
        }

        for (Unit unit : GameThread.inTOEOrder(new ArrayList<>(deploying), passenger.getCampaign())) {
            var assignment = unit.getTransportShipAssignment();
            if ((assignment == null) || !ship.equals(assignment.getTransportShip())) {
                continue;
            }
            int bay = selectBestBayFor(unit.getEntity(), transport);
            if (unit.equals(passenger)) {
                return bay != -1;
            }
        }
        return false;
    }

    /**
     * Handles loading a player's transported units onto their transports once a megamek scenario has actually started.
     * This separates loading air and ground units, since map type and planetary conditions may prohibit ground unit
     * deployment while the player wants fighters launched to defend the transport
     *
     * @param trnId          - The MM id of the transport entity we want to load
     * @param toLoad         - List of Entity ids for the units we want to load into this transport
     * @param client         - the player's Client instance
     * @param loadDropShips  - Should DropShip units be loaded?
     * @param loadSmallCraft - Should Small Craft units be loaded?
     * @param loadFighters   - Should aero type units be loaded?
     * @param loadGround     - should ground units be loaded?
     */
    public static void loadPlayerTransports(int trnId, Set<Integer> toLoad, Client client, boolean loadDropShips,
          boolean loadSmallCraft, boolean loadFighters, boolean loadGround) {
        if (!loadDropShips && !loadSmallCraft && !loadFighters && !loadGround) {
            return;
        }
        Entity transport = client.getEntity(trnId);
        // Reset transporter status, as currentSpace might still retain updates from
        // when the Unit
        // was assigned to the Transport on the TO&E tab
        transport.resetTransporter();
        for (int id : toLoad) {
            Entity cargo = client.getEntity(id);
            if (cargo == null) {
                continue;
            }
            // Find a bay with space in it and update that space so the next unit can
            // process
            cargo.setTargetBay(selectBestBayFor(cargo, transport));
        }
        // Reset transporter status again so that sendLoadEntity can process correctly
        transport.resetTransporter();
        for (int id : toLoad) {
            Entity cargo = client.getEntity(id);
            if (!transport.canLoad(cargo, false) || (cargo.getTargetBay() == -1)) {
                continue;
            }

            // And now load the units
            if (cargo.getUnitType() == UnitType.DROPSHIP) {
                if (loadDropShips) {
                    sendLoadEntity(client, id, trnId, cargo);
                }
            } else if (cargo.getUnitType() == UnitType.SMALL_CRAFT) {
                if (loadSmallCraft) {
                    sendLoadEntity(client, id, trnId, cargo);
                }
            } else if (cargo.isFighter()) {
                if (loadFighters) {
                    sendLoadEntity(client, id, trnId, cargo);
                }
            } else if (loadGround) {
                sendLoadEntity(client, id, trnId, cargo);
            }
        }
    }

    /**
     * Handles loading a player's transported units onto their transports once a megamek scenario has actually started.
     *
     * @param trnId          - The MM id of the transport entity we want to load
     * @param toLoad         - Map of entity ids and transport assignments for the units we want to load
     * @param client         - the player's Client instance
     * @param loadTactical   - Should "tactical"-ly transported units be loaded?
     * @param isAlreadyReset - transports loaded via "Ship" will have been reset once, don't do it again here
     *
     * @see mekhq.campaign.enums.CampaignTransportType#TACTICAL_TRANSPORT
     * @see ITransportAssignment
     */
    public static void loadPlayerTransports(int trnId, Map<Integer, ? extends ITransportAssignment> toLoad,
          Client client, boolean loadTactical, boolean isAlreadyReset) {
        Set<Entity> alreadyTransportedEntities = new HashSet<>();

        if (!loadTactical) {
            return;
        }
        Entity transport = client.getEntity(trnId);

        if (transport == null) {
            return;
        }

        // Reset transporter status, as currentSpace might still retain updates from
        // when the Unit
        // was assigned to the Transport on the TO&E tab
        if (!isAlreadyReset) {
            transport.resetTransporter();
        }

        for (int id : toLoad.keySet()) {
            Entity cargo = client.getEntity(id);
            if (cargo == null) {
                continue;
            }

            ITransportAssignment transportAssignment = toLoad.get(id);

            if (transportAssignment == null) {
                continue;
            }

            // Find a bay with space in it and update that space so the next unit can
            // process, unless the unit isn't being loaded into a bay
            if (transportAssignment.getTransportedLocation() instanceof Bay bay) {
                cargo.setTargetBay(bay.getBayNumber());
            } else {
                if (transportAssignment.isTransportedInBay()) {
                    cargo.setTargetBay(selectBestBayFor(cargo, transport));
                }
            }
        }

        // If we reset the transporters for the Ship transport, we'll need to save those units
        // before we remove the fake capacity that was removed by selectBestBayFor
        if (isAlreadyReset) {
            alreadyTransportedEntities.addAll(transport.getLoadedUnits());
        }

        // Reset transporter status again so that sendLoadEntity can process correctly
        transport.resetTransporter();

        //Restore the Ship transported entities
        for (Entity alreadyTransportedEntity : alreadyTransportedEntities) {
            transport.load(alreadyTransportedEntity, alreadyTransportedEntity.getTargetBay());
        }
        for (int id : toLoad.keySet()) {
            Entity cargo = client.getEntity(id);
            if (!transport.canLoad(cargo, false)) {
                continue;
            }

            //Transported units should deploy on their transport's turn
            cargo.setDeployRound(transport.getDeployRound());

            sendLoadEntity(client, id, trnId, cargo);
        }
    }

    private static void sendLoadEntity(Client client, int id, int trnId, Entity cargo) {
        client.sendLoadEntity(id, trnId, cargo.getTargetBay());
        // Add a wait to make sure that we don't start processing client.sendLoadEntity
        // out of order
        try {
            Thread.sleep(500);
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }
    }

    /**
     * Handles towing a player's trailers by their tractors once a megamek scenario has actually started. The whole
     * train is built in one server request, which validates every link and rolls back if any trailer cannot be
     * hitched.
     *
     * @param tractorId         - The MM id of the tractor entity heading the train
     * @param orderedTrailerIds - Entity ids of the trailers, in hitch order from front to back
     * @param client            - the player's Client instance
     * @param isAlreadyReset    - transports loaded via "Ship" will have been reset once, don't do it again here
     *
     * @see mekhq.campaign.enums.CampaignTransportType#TOW_TRANSPORT
     * @see ITransportAssignment
     */
    public static void towPlayerTrailers(int tractorId, List<Integer> orderedTrailerIds, Client client,
          boolean isAlreadyReset) {
        Entity tractor = client.getEntity(tractorId);

        if ((tractor == null) || orderedTrailerIds.isEmpty()) {
            return;
        }

        // Reset transporter status, as unit might still
        // retain updates from when the Unit
        // was assigned to the tractor on the TO&E tab
        Set<Entity> alreadyTransportedEntities = new HashSet<>();
        if (isAlreadyReset) {
            alreadyTransportedEntities.addAll(tractor.getLoadedUnits());
        }
        tractor.resetTransporter();

        //Restore the normal transported entities
        for (Entity alreadyTransportedEntity : alreadyTransportedEntities) {
            tractor.load(alreadyTransportedEntity, alreadyTransportedEntity.getTargetBay());
        }

        //Towed units should deploy on their tractor's turn
        sendBuildTrain(client, tractorId, orderedTrailerIds);
    }

    private static void sendBuildTrain(Client client, int tractorId, List<Integer> orderedTrailerIds) {
        client.sendBuildTrain(tractorId, orderedTrailerIds);
        // Add a wait to make sure that we don't start processing client.sendBuildTrain
        // out of order
        try {
            Thread.sleep(500);
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }
    }

    /**
     * Method that loops through a Transport ship's bays and finds one with enough available space to load the Cargo
     * unit Helps assign a bay number to the Unit record so that transport bays can be automatically filled once a game
     * of MegaMek is started
     *
     * @param cargo     The Entity we wish to load into a bay
     * @param transport The Bay-equipped Entity we want to load Cargo aboard
     *
     * @return integer representing the (lowest) bay number on Transport that has space to carry Cargo
     */
    public static int selectBestBayFor(Entity cargo, Entity transport) {
        if (cargo.getUnitType() == UnitType.DROPSHIP) {
            for (final DockingCollar dockingCollar : transport.getDockingCollars()) {
                if (dockingCollar.canLoad(cargo)) {
                    return dockingCollar.getCollarNumber();
                }
            }
        }
        if (cargo.getUnitType() == UnitType.SMALL_CRAFT) {
            for (Bay b : transport.getTransportBays()) {
                if ((b instanceof SmallCraftBay) && b.canLoad(cargo)) {
                    // Load 1 unit into the bay
                    b.setCurrentSpace(1);
                    return b.getBayNumber();
                }
            }
        } else if (cargo.isFighter()) {
            // Try to load ASF bays first, so as not to hog SC bays
            for (Bay b : transport.getTransportBays()) {
                if ((b instanceof ASFBay) && b.canLoad(cargo)) {
                    // Load 1 unit into the bay
                    b.setCurrentSpace(1);
                    return b.getBayNumber();
                }
            }

            for (Bay b : transport.getTransportBays()) {
                if ((b instanceof SmallCraftBay) && b.canLoad(cargo)) {
                    // Load 1 unit into the bay
                    b.setCurrentSpace(1);
                    return b.getBayNumber();
                }
            }
        } else if (cargo.getUnitType() == UnitType.TANK) {
            // Try to fit lighter tanks into smaller bays first
            for (Bay b : transport.getTransportBays()) {
                if ((b instanceof LightVehicleBay) && b.canLoad(cargo)) {
                    // Load 1 unit into the bay
                    b.setCurrentSpace(1);
                    return b.getBayNumber();
                }
            }

            for (Bay b : transport.getTransportBays()) {
                if ((b instanceof HeavyVehicleBay) && b.canLoad(cargo)) {
                    // Load 1 unit into the bay
                    b.setCurrentSpace(1);
                    return b.getBayNumber();
                }
            }

            for (Bay b : transport.getTransportBays()) {
                if ((b instanceof SuperHeavyVehicleBay) && b.canLoad(cargo)) {
                    // Load 1 unit into the bay
                    b.setCurrentSpace(1);
                    return b.getBayNumber();
                }
            }
        } else if (cargo.getUnitType() == UnitType.INFANTRY) {
            for (Bay b : transport.getTransportBays()) {
                if ((b instanceof InfantryBay) && b.canLoad(cargo)) {
                    // Update bay tonnage based on platoon/squad weight
                    b.setCurrentSpace(b.spaceForUnit(cargo));
                    return b.getBayNumber();
                }
            }
        } else {
            // Just return the first available bay
            for (Bay b : transport.getTransportBays()) {
                if (b.canLoad(cargo)) {
                    // Load 1 unit into the bay
                    b.setCurrentSpace(1);
                    return b.getBayNumber();
                }
            }
        }

        // Shouldn't happen
        return -1;
    }

    /**
     * @param shortNameRaw complete Entity name as returned by getShortNameRaw()
     *
     */
    public static MekSummary retrieveUnit(String shortNameRaw) throws EntityLoadingException {
        MekSummary summary = MekSummaryCache.getInstance().getMek(shortNameRaw);

        // If we got this far with no summary loaded, give up
        if (null == summary) {
            throw new EntityLoadingException(String.format("Could not load %s from the mek cache", shortNameRaw));
        }

        return summary;
    }

    public static List<String> generateEntityStub(List<Entity> entities) {
        List<String> stub = new ArrayList<>();
        for (Entity en : entities) {
            if (null == en) {
                stub.add("<html><font color='" +
                               ReportingUtilities.getNegativeColor() +
                               "'>No random assignment table found for faction</font></html>");
            } else {
                stub.add("<html>" +
                               en.getCrew().getName() +
                               " (" +
                               en.getCrew().getGunnery() +
                               '/' +
                               en.getCrew().getPiloting() +
                               "), " +
                               "<i>" +
                               en.getShortName() +
                               "</i>" +
                               "</html>");
            }
        }
        return stub;
    }

    /**
     * Display a descriptive character string for the deployment parameters in an object that implements
     * IPlayerSettings
     *
     * @param player object that implements IPlayerSettings
     *
     * @return A character string
     */
    public static String getDeploymentString(Player player) {
        StringBuilder result = new StringBuilder();

        if (player.getStartingPos() >= 0 && player.getStartingPos() <= IStartingPositions.START_LOCATION_NAMES.length) {
            result.append(IStartingPositions.START_LOCATION_NAMES[player.getStartingPos()]);
        }

        if (player.getStartingPos() == 0) {
            int NWx = player.getStartingAnyNWx() + 1;
            int NWy = player.getStartingAnyNWy() + 1;
            int SEx = player.getStartingAnySEx() + 1;
            int SEy = player.getStartingAnySEy() + 1;
            if ((NWx + NWy + SEx + SEy) > 0) {
                result.append(" (")
                      .append(NWx)
                      .append(", ")
                      .append(NWy)
                      .append(")-(")
                      .append(SEx)
                      .append(", ")
                      .append(SEy)
                      .append(')');
            }
        }
        int so = player.getStartOffset();
        int sw = player.getStartWidth();
        if ((so != 0) || (sw != 3)) {
            result.append(", ").append(so);
            result.append(", ").append(sw);
        }

        return result.toString();
    }

    public static String getDeploymentString(IPlayerSettings settings) {
        return getDeploymentString(createPlayer(settings));
    }

    /**
     * Create a Player object from IPlayerSettings parameters. Useful for tracking these variables in dialogs.
     *
     * @param settings an object that implements IPlayerSettings
     *
     * @return A Player object
     */
    public static Player createPlayer(IPlayerSettings settings) {
        Player p = new Player(1, "fake");
        p.setStartingPos(settings.getStartingPos());
        p.setStartWidth(settings.getStartWidth());
        p.setStartOffset(settings.getStartOffset());
        p.setStartingAnyNWx(settings.getStartingAnyNWx());
        p.setStartingAnyNWy(settings.getStartingAnyNWy());
        p.setStartingAnySEx(settings.getStartingAnySEx());
        p.setStartingAnySEy(settings.getStartingAnySEy());

        return p;
    }

    /**
     * Update values of an object that implements IPlayerSettings from a player object
     *
     * @param settings An object that implements IPlayerSettings
     * @param player   A Player object from which to read values
     */
    public static void updatePlayerSettings(IPlayerSettings settings, Player player) {
        settings.setStartingPos(player.getStartingPos());
        settings.setStartWidth(player.getStartWidth());
        settings.setStartOffset(player.getStartOffset());
        settings.setStartingAnyNWx(player.getStartingAnyNWx());
        settings.setStartingAnyNWy(player.getStartingAnyNWy());
        settings.setStartingAnySEx(player.getStartingAnySEx());
        settings.setStartingAnySEy(player.getStartingAnySEy());
    }
}
