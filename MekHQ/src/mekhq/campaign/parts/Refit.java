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
package mekhq.campaign.parts;

import static mekhq.campaign.enums.DailyReportType.PERSONNEL;
import static mekhq.campaign.enums.DailyReportType.TECHNICAL;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;
import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.getPositiveColor;
import static mekhq.utilities.ReportingUtilities.messageSurroundedBySpanWithColor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.IntFunction;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.codeUtilities.StringUtility;
import megamek.common.CriticalSlot;
import megamek.common.TechAdvancement;
import megamek.common.battleArmor.BattleArmor;
import megamek.common.bays.Bay;
import megamek.common.bays.BayType;
import megamek.common.enums.AvailabilityValue;
import megamek.common.enums.Faction;
import megamek.common.enums.TechBase;
import megamek.common.enums.TechRating;
import megamek.common.equipment.AmmoType;
import megamek.common.equipment.Engine;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.IArmorState;
import megamek.common.equipment.MiscMounted;
import megamek.common.equipment.MiscType;
import megamek.common.equipment.Mounted;
import megamek.common.icons.Camouflage;
import megamek.common.loaders.BLKFile;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.EntitySavingException;
import megamek.common.loaders.MekFileParser;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.rolls.TargetRoll;
import megamek.common.units.*;
import megamek.common.util.C3Util;
import megamek.common.verifier.EntityVerifier;
import megamek.common.verifier.TestAdvancedAerospace;
import megamek.common.verifier.TestAero;
import megamek.common.verifier.TestEntity;
import megamek.common.verifier.TestSmallCraft;
import megamek.common.verifier.TestTank;
import megamek.common.weapons.attacks.InfantryAttack;
import megamek.logging.MMLogger;
import megameklab.ui.util.MegaMekLabFileSaver;
import megameklab.util.UnitUtil;
import mekhq.MekHQ;
import mekhq.Utilities;
import mekhq.campaign.Campaign;
import mekhq.campaign.LocalWarehouse;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.enums.CampaignTransportType;
import mekhq.campaign.events.parts.PartChangedEvent;
import mekhq.campaign.events.units.UnitRefitEvent;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.PlanetaryCostReductions;
import mekhq.campaign.log.UnitLogger;
import mekhq.campaign.parts.PartLinkResolver.LinkKind;
import mekhq.campaign.parts.equipment.AmmoBin;
import mekhq.campaign.parts.equipment.EquipmentPart;
import mekhq.campaign.parts.equipment.HeatSink;
import mekhq.campaign.parts.equipment.InfantryAmmoBin;
import mekhq.campaign.parts.equipment.LargeCraftAmmoBin;
import mekhq.campaign.parts.equipment.MissingEquipmentPart;
import mekhq.campaign.parts.meks.MekActuator;
import mekhq.campaign.parts.meks.MekLocation;
import mekhq.campaign.parts.missing.*;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.cleanup.EquipmentUnscrambler;
import mekhq.campaign.unit.cleanup.EquipmentUnscramblerResult;
import mekhq.campaign.work.IAcquisitionWork;
import mekhq.utilities.MHQXMLUtility;
import mekhq.utilities.ReportingUtilities;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * This object tracks the refit of a given unit into a new unit. It has fields for the current entity and the new
 * entity, and it uses these to calculate various characteristics of the refit.
 * <p>
 * It can then also be used to track the actual refit process, by attaching it to a Unit.
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class Refit extends Part implements IAcquisitionWork {
    private static final MMLogger LOGGER = MMLogger.create(Refit.class);
    private static final String REFIT_RESOURCE_BUNDLE = "mekhq.resources.Parts";

    public static final int NO_CHANGE = 0;
    public static final int CLASS_OMNI = 1;
    public static final int CLASS_A = 2;
    public static final int CLASS_B = 3;
    public static final int CLASS_C = 4;
    public static final int CLASS_D = 5;
    public static final int CLASS_E = 6;
    public static final int CLASS_F = 7;

    // These should live elsewhere eventually
    public static final int WORK_HOUR = 60;
    public static final int WORK_DAY = 480;
    public static final int WORK_WEEK = 3360; // 7-day workweek
    public static final int WORK_MONTH = 14400; // 30 day month

    private Unit oldUnit;
    private Entity newEntity;

    private int refitClass;
    // The reasons for the class, kept only while the refit is planned; a saved refit keeps just its class
    private RefitClassGrader classGrader = new RefitClassGrader();
    // Where the planned refit's parts and ammunition come from, kept only while the refit is planned
    private final List<String> partsTakenFromStock = new ArrayList<>();
    /** Parts the refit waits for because they are already bought and on their way, such as ones ordered ahead */
    private final List<String> partsOnTheirWay = new ArrayList<>();
    private final Map<AmmoType, Integer> ammoShotsInStock = new LinkedHashMap<>();
    private final Map<AmmoType, Integer> ammoShotsToBuy = new LinkedHashMap<>();

    // This needs to be converted to FLOAT and handled accordingly.
    private int time;
    private int timeSpent;
    private Money cost;
    private boolean failedCheck;
    private boolean customJob;
    private boolean isRefurbishing;
    private boolean isSavingFile;
    /** The file the player chose for the new design, or {@code null} to use the default customs folder. */
    private @Nullable File designFile;
    private boolean kitFound;
    private boolean replacingLocations;
    private final StringJoiner errorStrings;

    private final List<Part> oldUnitParts;
    private List<Part> newUnitParts;
    private List<Part> shoppingList;
    private final List<Part> oldIntegratedHeatSinks;
    private final List<Part> newIntegratedHeatSinks;
    private final Set<Part> largeCraftBinsToChange;

    private int armorNeeded;
    private Armor newArmorSupplies;
    private boolean sameArmorType;

    private int oldLargeCraftHeatSinks;
    private int oldLargeCraftSinkType;

    private Person assignedTech;

    /**
     * Blank refit constructor. Probably should not be used.
     */
    public Refit() {
        oldUnitParts = new ArrayList<>();
        newUnitParts = new ArrayList<>();
        shoppingList = new ArrayList<>();
        oldIntegratedHeatSinks = new ArrayList<>();
        newIntegratedHeatSinks = new ArrayList<>();
        largeCraftBinsToChange = new HashSet<>();
        errorStrings = new StringJoiner("\n");
        cost = Money.zero();
    }

    /**
     * Standard Refit Constructor
     *
     * @param oldUnit   - The unit that is to be refit
     * @param newEntity - The target design for the unit to be refit into
     * @param custom    - Is this custom work vs using a factory refit kit
     * @param refurbish - Are we refurbishing this unit rather than refitting it
     * @param saveFile  - Does the new unit need to be saved to disk
     */
    public Refit(Unit oldUnit, Entity newEntity, boolean custom, boolean refurbish, boolean saveFile) {
        this();
        isRefurbishing = refurbish;
        customJob = custom;
        isSavingFile = saveFile;
        this.oldUnit = oldUnit;
        this.newEntity = newEntity;
        newEntity.setOwner(oldUnit.getEntity().getOwner());
        newEntity.setGame(oldUnit.getEntity().getGame());
        if (newEntity.getClass() == SmallCraft.class) { // SmallCraft but not subclasses
            // Entity.setGame() will add a Single Hex ECM part to SmallCraft that otherwise has no ECM. This is
            // required for MegaMek, but causes SmallCraft to be overweight when refitting in MekHQ. Work-around is
            // to remove the ECM part early during a refit.
            // Ref: https://github.com/MegaMek/mekhq/issues/1970
            newEntity.removeMisc(BattleArmor.SINGLE_HEX_ECM);
        }
        failedCheck = false;
        timeSpent = 0;
        kitFound = false;
        replacingLocations = false;
        campaign = oldUnit.getCampaign();
        calculate();

        // Using Customize -> Refit/Customize... -> Customize to Model will pass in TRUE for "custom". We do not want
        // to rename infantry if we're refitting to an existing model, but if we're editing in the MekLab tab we
        // should propose a new name.
        if (customJob && isSavingFile) {
            suggestNewName();
        }
    }

    /**
     * @return Is the old unit using the same armor type as the new unit
     */
    public boolean isSameArmorType() {
        return sameArmorType;
    }

    /**
     * @param refitClass - the integer representing the refit class
     *
     * @return the printable name of the refit class
     */
    public static String getRefitClassName(int refitClass) {
        return switch (refitClass) {
            case NO_CHANGE -> "No Change";
            case CLASS_A -> "Class A (Field)";
            case CLASS_B -> "Class B (Field)";
            case CLASS_C -> "Class C (Maintenance)";
            case CLASS_D -> "Class D (Maintenance)";
            case CLASS_E -> "Class E (Factory)";
            case CLASS_F -> "Class F (Factory)";
            case CLASS_OMNI -> "OmniPod Reconfiguration";
            default -> "Unknown";
        };
    }

    /**
     * @return the printable name of our refit class
     */
    public String getRefitClassName() {
        return getRefitClassName(refitClass);
    }

    /**
     * @return the integer representing our refit class
     */
    public int getRefitClass() {
        return refitClass;
    }

    /**
     * @return the changes that set this refit's class, the biggest first, as lines the player can read; empty for a
     *       refit loaded from a save
     */
    public List<String> getRefitClassReasons() {
        return classGrader.describeSteps();
    }

    /**
     * @return the changes that set this refit's class, grouped by class, the biggest first; empty for a refit loaded
     *       from a save
     */
    public List<RefitClassGrader.ReasonGroup> getRefitClassReasonGroups() {
        return classGrader.describeByClass();
    }

    /**
     * @return The cost of carrying out this refit
     */
    public Money getCost() {
        return cost;
    }

    /**
     * Returns a mutable list of parts for the old unit in the refit. This is intended to be mutated only by
     * {@link mekhq.campaign.Campaign Campaign} when merging parts.
     * <p>
     * Refit tests read it to check what a refit plans to keep, remove and add; the refit screens will need the same
     * view. Treat it as read-only outside {@code Campaign}.
     *
     * @return A mutable {@link List} of old parts in the refit.
     *
     * @since 0.50.04
     */
    public List<Part> getOldUnitParts() {
        return oldUnitParts;
    }

    /**
     * Returns a mutable list of parts for the new unit in the refit. This is intended to be mutated only by
     * {@link mekhq.campaign.Campaign Campaign} when merging parts.
     * <p>
     * Refit tests read it to check what a refit plans to keep, remove and add; the refit screens will need the same
     * view. Treat it as read-only outside {@code Campaign}.
     *
     * @return A mutable {@link List} of new part IDs in the refit.
     *
     * @since 0.50.04
     */
    public List<Part> getNewUnitParts() {
        return newUnitParts;
    }

    /**
     * @return A list of parts required to make this refit happen
     */
    public List<Part> getShoppingList() {
        return shoppingList;
    }

    /**
     * @return Printable list of shopping items for display
     */
    public String[] getShoppingListDescription() {
        Hashtable<String, Integer> tally = new Hashtable<>();
        Hashtable<String, String> desc = new Hashtable<>();
        for (Part part : shoppingList) {
            if (part instanceof Armor) {
                continue;
            }
            if (null != tally.get(part.getName())) {
                tally.put(part.getName(), tally.get(part.getName()) + 1);
                desc.put(part.getName(), part.getQuantityName(tally.get(part.getName())));
            } else {
                tally.put(part.getName(), 1);
                desc.put(part.getName(), part.getQuantityName(1));
            }
        }
        if (null != newArmorSupplies) {
            int actualAmountNeeded = armorNeeded;
            Armor existingSupplies = getExistingArmorSupplies();
            if (null != existingSupplies) {
                actualAmountNeeded -= existingSupplies.getAmount();
            }
            if (actualAmountNeeded > 0) {
                Armor armor = (Armor) newArmorSupplies.getNewPart();
                armor.setAmount(actualAmountNeeded);
                desc.put(armor.getName(), armor.getQuantityName(1));
            }
        }
        String[] descriptions = new String[desc.size()];
        int index = 0;
        for (String name : desc.keySet()) {
            descriptions[index] = desc.get(name);
            index++;
        }
        return descriptions;
    }

    /** Where something a planned refit needs will come from, in the order the parts list shows them. */
    public enum Supply {
        /** In the warehouse now */
        IN_STOCK,
        /** Already bought and on its way to the warehouse */
        ON_ITS_WAY,
        /** On the player's procurement list, not yet bought */
        ON_ORDER,
        /** Still to be ordered */
        TO_ORDER
    }

    /**
     * One thing a planned refit needs, and where it will come from.
     *
     * @param description the part, armor or ammunition, for example {@code 2 \u00d7 ER Medium Laser}
     * @param supply      where it will come from
     */
    public record RefitNeed(String description, Supply supply) {
        /**
         * @return {@code true} if the warehouse holds it now
         */
        public boolean isInStock() {
            return supply == Supply.IN_STOCK;
        }

        /**
         * @return {@code true} if it is bought and on its way, or on the procurement list
         */
        public boolean isComing() {
            return (supply == Supply.ON_ITS_WAY) || (supply == Supply.ON_ORDER);
        }
    }

    /**
     * Lists what this planned refit needs: the parts it takes from the warehouse, the parts already on their way, the
     * parts on the player's procurement list, and the parts still to order, with its armor and ammunition split the
     * same way. Ammunition is counted in rounds, since a refit fills its new bins from the warehouse's ammunition; the
     * bins themselves are not ordered.
     *
     * <p>What is on order is read from the procurement list each time, so parts ordered ahead with Order Parts show
     * as on order straight away (issue #7848).</p>
     *
     * @return what the refit needs, the items in stock first and those still to order last; empty for a refit loaded
     *       from a save
     */
    public List<RefitNeed> describeNeeds() {
        List<RefitNeed> needs = new ArrayList<>();
        for (String part : tallyPartNames(partsTakenFromStock)) {
            needs.add(new RefitNeed(part, Supply.IN_STOCK));
        }
        for (Map.Entry<AmmoType, Integer> ammo : ammoShotsInStock.entrySet()) {
            needs.add(new RefitNeed(describeRounds(ammo.getKey(), ammo.getValue()), Supply.IN_STOCK));
        }
        int armorPointsToBuy = getArmorPointsToBuy();
        boolean hasArmorInStock = (newArmorSupplies != null) && (armorNeeded > armorPointsToBuy);
        if (hasArmorInStock) {
            needs.add(new RefitNeed(describeArmorPoints(armorNeeded - armorPointsToBuy), Supply.IN_STOCK));
        }
        for (String part : tallyPartNames(partsOnTheirWay)) {
            needs.add(new RefitNeed(part, Supply.ON_ITS_WAY));
        }

        RefitPartOrders.Shortfall shortfall = RefitPartOrders.find(getCampaign(), this).findShortfall();
        addPartNeeds(needs, shortfall.partsOnOrder(), Supply.ON_ORDER);
        addPartNeeds(needs, shortfall.partsToOrder(), Supply.TO_ORDER);
        for (RefitPartOrders.AmountShortfall ammo : shortfall.ammunition()) {
            addAmountNeeds(needs, ammo, rounds -> describeRounds(ammo.ammoType(), rounds));
        }
        if (shortfall.armor() != null) {
            addAmountNeeds(needs, shortfall.armor(), this::describeArmorPoints);
        }
        // A stable sort keeps each group in the order it was added
        needs.sort(Comparator.comparing(RefitNeed::supply));
        return needs;
    }

    private static void addPartNeeds(List<RefitNeed> needs, List<Part> parts, Supply supply) {
        List<String> names = new ArrayList<>();
        for (Part part : parts) {
            names.add(part.getName());
        }
        for (String part : tallyPartNames(names)) {
            needs.add(new RefitNeed(part, supply));
        }
    }

    private static void addAmountNeeds(List<RefitNeed> needs, RefitPartOrders.AmountShortfall shortfall,
          IntFunction<String> describe) {
        if (shortfall.onItsWay() > 0) {
            needs.add(new RefitNeed(describe.apply(shortfall.onItsWay()), Supply.ON_ITS_WAY));
        }
        if (shortfall.onOrder() > 0) {
            needs.add(new RefitNeed(describe.apply(shortfall.onOrder()), Supply.ON_ORDER));
        }
        if (shortfall.toOrder() > 0) {
            needs.add(new RefitNeed(describe.apply(shortfall.toOrder()), Supply.TO_ORDER));
        }
    }

    /**
     * @return the rounds of each ammunition this planned refit must buy, after the ammunition already in stock
     */
    Map<AmmoType, Integer> getAmmoRoundsToBuy() {
        return Collections.unmodifiableMap(ammoShotsToBuy);
    }

    /**
     * @return the armor points this refit must still buy, after recycled armor and the armor already in stock
     */
    int getArmorPointsToBuy() {
        if (newArmorSupplies == null) {
            return 0;
        }
        Armor existingSupplies = getExistingArmorSupplies();
        int pointsInStock = (existingSupplies == null) ? 0 : existingSupplies.getAmount();
        return Math.max(0, armorNeeded - pointsInStock);
    }

    private String describeArmorPoints(int points) {
        return getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "RefitNeed.armor", newArmorSupplies.getName(), points);
    }

    private static String describeRounds(AmmoType ammoType, int rounds) {
        return getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "RefitNeed.rounds", ammoType.getName(), rounds);
    }

    /**
     * @return each name once, with a count in front when there is more than one, in the order first seen
     */
    private static List<String> tallyPartNames(List<String> names) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String name : names) {
            counts.merge(name, 1, Integer::sum);
        }
        List<String> tallied = new ArrayList<>();
        for (Map.Entry<String, Integer> count : counts.entrySet()) {
            tallied.add((count.getValue() == 1) ? count.getKey()
                              : getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "RefitNeed.count", count.getValue(),
                                    count.getKey()));
        }
        return tallied;
    }

    /**
     * @return the time this refit will take
     */
    public int getTime() {
        return time;
    }

    private static boolean matchesForRefit(Part oldPart, Part newPart) {
        // An installed engine must fit the same way as a replacement. Its warehouse name can differ (issue #11537).
        if (oldPart instanceof EnginePart engine && newPart instanceof EnginePart) {
            return engine.getMissingPart().isAcceptableReplacement(newPart, true);
        }
        return (oldPart instanceof MissingPart missingPart && missingPart.isAcceptableReplacement(newPart, true))
                     || oldPart.isSamePartType(newPart);
    }

    /**
     * Do all the grunt work to determine what parts are being added, removed, moved, and what other manipulations are
     * happening in this refit.
     */
    public void calculate() {
        // A new Unit resets its entity's camouflage; for a refurbishment that entity is the unit's own, so keep it
        Camouflage camouflageBeforeRefit = newEntity.getCamouflage();
        Unit newUnit = new Unit(newEntity, getCampaign());
        newEntity.setCamouflage(camouflageBeforeRefit);
        newUnit.initializeParts(false);
        refitClass = NO_CHANGE;
        classGrader = new RefitClassGrader();
        partsTakenFromStock.clear();
        partsOnTheirWay.clear();
        ammoShotsInStock.clear();
        ammoShotsToBuy.clear();
        boolean isOmniUnit = oldUnit.getEntity().isOmni() && newEntity.isOmni();
        boolean isFixedEquipmentAltered = isOmniUnit && !Utilities.isOmniVariant(oldUnit.getEntity(), newEntity);
        boolean isWeightlessSlotChanged = isOmniUnit
              && RefitClassGrader.haveWeightlessSlotsChanged(oldUnit.getEntity(), newEntity);
        boolean isFixedEquipmentChanged = isFixedEquipmentAltered || isWeightlessSlotChanged;
        if (isFixedEquipmentAltered) {
            // An Omni unit's fixed components can be altered, as a Class F refit worked like any other (CamOps p.212)
            classGrader.gradeFixedOmniChange();
        }
        boolean isOmniRefit = isOmniUnit && !isFixedEquipmentChanged;
        gradeOmniConversion();
        time = 0;
        if (isWeightlessSlotChanged) {
            time += planWeightlessSlotMoves();
        }
        sameArmorType = hasSameArmor(oldUnit.getEntity(), newEntity);
        int recycledArmorPoints = 0;
        boolean[] locationHasNewStuff = new boolean[Math.max(newEntity.locations(), oldUnit.getEntity().locations())];
        boolean[] locationLostOldStuff = new boolean[Math.max(newEntity.locations(), oldUnit.getEntity().locations())];
        HashMap<AmmoType, Integer> ammoNeeded = new HashMap<>();

        // Not used anywhere except to merge data into it but never queried against.
        // HashMap<AmmoType, Integer> ammoRemoved          = new HashMap<>();
        ArrayList<Part> newPartList = new ArrayList<>();

        // Step 1: put all the parts from the current unit into a new arraylist so they can be removed when we find a
        // match.

        for (Part p : oldUnit.getParts()) {
            if (p instanceof SpacecraftCoolingSystem spacecraftCoolingSystem) {
                oldLargeCraftHeatSinks = spacecraftCoolingSystem.getTotalSinks();
                oldLargeCraftSinkType = spacecraftCoolingSystem.getSinkType();
                // The ship keeps its cooling system; a refit only changes the heat sinks in it
                continue;
            }
            if ((!isOmniRefit || p.isOmniPodded()) || (p instanceof TransportBayPart)) {
                oldUnitParts.add(p);
            }
        }

        // Step 2a: loop through the parts arraylist in the newUnit and attempt to find the corresponding part of
        // missing part in the parts arraylist we just created. Depending on what we find, we may have:
        //
        //      a) An exact copy in the same location - we move the part from the old unit parts to the new unit parts.
        //      Nothing needs to be changed in terms of refit class, time, or anything.
        //
        //      b) An exact copy in a different location - move this part to the new unit part list, but change its
        //      location id. Change refit class to C and add time for removing and reinstalling part.
        //
        //      c) We don't find the part in the old unit part list. That means this is a new part. Add this to the
        //      new equipment arraylist from step 3. Don't change anything in terms of refit stats yet, that will
        //      happen later.

        List<Part> partsRemaining = new ArrayList<>();
        Money spacecraftSystemUpgrades = Money.zero();
        for (Part newPart : newUnit.getParts()) {
            if (isOmniRefit && !newPart.isOmniPodded()) {
                continue;
            }

            boolean partFound = false;
            int index = -1;
            for (Part oldPart : oldUnitParts) {
                index++;

                if (isOmniRefit && !oldPart.isOmniPodded()) {
                    continue;
                }

                // If we're changing the size but not type of LC ammo bin, we want to ensure that the ammo gets
                // tracked appropriately - it should unload to the warehouse later in the process and then reload in
                // the correct quantity. For that we must make sure the bin doesn't get dropped off the old parts
                // list here.
                if ((oldPart instanceof LargeCraftAmmoBin oldLargeCraftAmmoBin) &&
                          (newPart instanceof LargeCraftAmmoBin newLargeCraftAmmoBin) &&
                          oldLargeCraftAmmoBin.getType().equals(newLargeCraftAmmoBin.getType())) {
                    largeCraftBinsToChange.add(oldPart);
                }

                // The ship keeps its drive, fire control and life support when only their size or value changes
                boolean isKeptSpacecraftSystem = RefitSpacecraftSystems.isSameSystem(oldPart, newPart);
                if (matchesForRefit(oldPart, newPart) || isKeptSpacecraftSystem) {

                    // need a special check for location and armor amount for armor
                    if ((oldPart instanceof Armor oldArmorPart) &&
                              (newPart instanceof Armor newArmorPart) &&
                              (oldPart.getLocation() != newPart.getLocation() ||
                                     oldArmorPart.isRearMounted() != newArmorPart.isRearMounted() ||
                                     oldArmorPart.getTotalAmount() != newArmorPart.getTotalAmount())) {
                        // Not the same armor
                        continue;
                    }
                    if ((oldPart instanceof VeeStabilizer) &&
                              (newPart instanceof VeeStabilizer) &&
                              (oldPart.getLocation() != newPart.getLocation())) {
                        continue;
                    }

                    if (newPart instanceof EquipmentPart newEquipmentPart) {
                        // check the location to see if this moved. If so ... we actually handle
                        // this in the next loop, not this one.
                        int loc = newPart.getLocation();
                        boolean rear = newEquipmentPart.isRearFacing();
                        boolean oldIsDifferent = (oldPart instanceof EquipmentPart oldEquipmentPart) &&
                                                       (oldPart.getLocation() != loc ||
                                                              oldEquipmentPart.isRearFacing() != rear);
                        boolean oldIsDifferentMissing = (oldPart instanceof MissingEquipmentPart oldMissingEquipmentPart) &&
                                                              (oldPart.getLocation() != loc ||
                                                                     oldMissingEquipmentPart.isRearFacing() != rear);
                        if (oldIsDifferent || oldIsDifferentMissing) {
                            continue;
                        }
                    }
                    if (isKeptSpacecraftSystem) {
                        spacecraftSystemUpgrades = spacecraftSystemUpgrades.plus(
                              RefitSpacecraftSystems.upgradeCost(oldPart, newPart));
                    }
                    newUnitParts.add(oldPart);
                    partFound = true;
                    break;
                }
            }

            if (partFound) {
                oldUnitParts.remove(index);
            } else {
                // Address new and moved parts next
                partsRemaining.add(newPart);
            }
        }

        if (spacecraftSystemUpgrades.isPositive()) {
            cost = cost.plus(spacecraftSystemUpgrades);
            LOGGER.debug("[Refit] {}: keeps its drive, fire control and life support and pays {} to bring them up to"
                  + " the new design", oldUnit.getName(), spacecraftSystemUpgrades.toAmountAndSymbolString());
        }

        // Step 2b: Find parts that moved or add them as new parts
        for (Part newPart : partsRemaining) {
            Part movedPart = null;
            int moveIndex = 0;
            int index = -1;
            for (Part oldPart : oldUnitParts) {
                index++;

                if (isOmniRefit && !oldPart.isOmniPodded()) {
                    continue;
                }

                boolean isKeptSpacecraftSystem = RefitSpacecraftSystems.isSameSystem(oldPart, newPart);
                if (matchesForRefit(oldPart, newPart) || isKeptSpacecraftSystem) {

                    // need a special check for location and armor amount for armor
                    if ((oldPart instanceof Armor oldArmorPart) &&
                              (newPart instanceof Armor newArmorPart) &&
                              ((oldPart.getLocation() != newPart.getLocation()) ||
                                     oldArmorPart.isRearMounted() != newArmorPart.isRearMounted() ||
                                     oldArmorPart.getTotalAmount() != newArmorPart.getTotalAmount())) {
                        continue;
                    }

                    if ((oldPart instanceof VeeStabilizer) &&
                              (newPart instanceof VeeStabilizer) &&
                              (oldPart.getLocation() != newPart.getLocation())) {
                        continue;
                    }

                    if (newPart instanceof EquipmentPart newEquipmentPart) {
                        // check the location to see if this moved. If so, then don't break, but
                        // save this in case we fail to find equipment in the same location.
                        int loc = newPart.getLocation();
                        boolean rear = newEquipmentPart.isRearFacing();
                        boolean oldIsDifferent = (oldPart instanceof EquipmentPart oldEquipmentPart) &&
                                                       ((oldPart.getLocation() != loc) ||
                                                              (oldEquipmentPart.isRearFacing() != rear));
                        boolean oldIsDifferentMissing = (oldPart instanceof MissingEquipmentPart oldMissingEquipmentPart) &&
                                                              ((oldPart.getLocation() != loc) ||
                                                                     (oldMissingEquipmentPart.isRearFacing() != rear));
                        if (oldIsDifferent || oldIsDifferentMissing) {
                            movedPart = oldPart;
                            moveIndex = index;
                            break;
                        }
                    }
                }
            }

            // Actually move the part or add the new part
            if (null != movedPart) {
                newUnitParts.add(movedPart);
                oldUnitParts.remove(moveIndex);
                if (movedPart.getLocation() >= 0) {
                    locationLostOldStuff[movedPart.getLocation()] = true;
                }

                if (isOmniRefit && movedPart.isOmniPodded()) {
                    // A pod moved to another location comes out of one and goes into the other
                    classGrader.gradeOmniPodRemoved(movedPart.getName(),
                          getLocationName(oldUnit.getEntity(), movedPart.getLocation()));
                    classGrader.gradeOmniPodWork(movedPart.getName(), getLocationName(newEntity,
                          newPart.getLocation()));
                } else {
                    int fromLocation = movedPart.getLocation();
                    int toLocation = newPart.getLocation();
                    classGrader.gradeMovedComponent(movedPart.getName(),
                          getLocationName(oldUnit.getEntity(), fromLocation), getLocationName(newEntity, toLocation),
                          fromLocation == toLocation);
                }

                if (movedPart instanceof EquipmentPart) {
                    time += getMoveTime(movedPart);
                }

            } else {
                // it's a new part
                // don't actually add the part itself but rather its missing equivalent
                // except in the case of armor, ammo bins and the spacecraft cooling system
                if (newPart instanceof Armor ||
                          newPart instanceof AmmoBin ||
                          newPart instanceof SpacecraftCoolingSystem ||
                          newPart instanceof TransportBayPart) {
                    newPartList.add(newPart);
                } else {
                    Part mPart = newPart.getMissingPart();
                    if (null != mPart) {
                        newPartList.add(mPart);
                    } else {
                        LOGGER.error("null missing part for {} during refit calculations", newPart.getName());
                    }
                }
            }
        }

        // Step 3: loop through the new equipment list and determine what class of refit it entails, add time for
        // both installing this part. This may involve taking a look at remaining old unit parts to determine whether
        // this item replaces another item of the same or fewer critical slots. Also add cost for new equipment. at the
        // same time, check spare parts for new equipment

        // What is left of the old parts is coming off the unit, so adding to those locations is Class B, not C
        boolean[] locationHadPartsRemoved = findLocationsWithPartsRemoved(locationLostOldStuff.length);
        long newInfantryClips = newPartList.stream().filter(InfantryAmmoBin.class::isInstance).count();
        LOGGER.debug("[Refit] {}: {} new infantry weapon clips leave the refit class to their weapons",
              newEntity.getShortName(), newInfantryClips);

        armorNeeded = 0;
        Map<ArmorFace, Integer> newArmorPointsByFace = new HashMap<>();
        int armorType = 0;
        boolean armorIsClan = false;
        Map<Part, Integer> partQuantity = new HashMap<>();
        List<Part> plannedReplacementParts = new ArrayList<>();
        Map<Integer, Part> oldSuitsByTrooper = getBattleArmorSuitsByTrooper(oldUnit);
        for (Part newPart : newPartList) {
            // A trooper who already has a suit has it altered rather than replaced, so only a trooper the squad adds
            // needs a suit bought
            if (newPart instanceof MissingBattleArmorSuit) {
                if (oldSuitsByTrooper.containsKey(newPart.getLocation())) {
                    continue;
                }
                LOGGER.debug("[Refit] {}: trooper {} is new to the squad and needs a suit bought", getDesc(),
                      newPart.getLocation());
            }

            /* ADD TIMES AND COSTS */
            if (newPart instanceof MissingPart newMissingPart) {
                time += newPart.getBaseTime();
                // TODO : the one weakness here is that we will not pick up damaged parts
                if (!isFoundInTheWarehouse(newMissingPart, partQuantity, plannedReplacementParts)) {
                    Part replacement = newMissingPart.getNewPart();
                    // set entity for variable cost items
                    replacement.setUnit(newUnit);
                    cost = cost.plus(replacement.getPurchaseCost());
                    shoppingList.add(newPart);
                }

            } else if (newPart instanceof Armor newArmorPart) {
                // armor always gets added to the shopping list - it will be checked for
                // differently
                // NOT ANYMORE - I think this is overkill, lets just reuse existing armor parts
                int totalAmount = newArmorPart.getTotalAmount();
                time += totalAmount * newArmorPart.getBaseTimeFor(newEntity);
                armorNeeded += Armor.toWarehousePoints(newEntity, totalAmount);
                newArmorPointsByFace.merge(new ArmorFace(newArmorPart.getLocation(), newArmorPart.isRearMounted()),
                      totalAmount, Integer::sum);
                armorType = newArmorPart.getType();
                armorIsClan = newPart.isClanTechBase();

            } else if (newPart instanceof AmmoBin ammoBin) {
                AmmoType type = ammoBin.getType();

                ammoNeeded.merge(type, ammoBin.getFullShots(), Integer::sum);
                shoppingList.add(newPart);

                if (newPart instanceof LargeCraftAmmoBin) {
                    // Adding ammo requires base 15 minutes per ton of ammo or 60 minutes per
                    // capital missile
                    if (type.hasFlag(AmmoType.F_CAP_MISSILE) ||
                              type.hasFlag(AmmoType.F_CRUISE_MISSILE) ||
                              type.hasFlag(AmmoType.F_SCREEN)) {
                        time += WORK_HOUR * ammoBin.getFullShots();
                    } else {
                        time += (int) Math.ceil(15 * Math.max(1, newPart.getTonnage()));
                    }
                } else {
                    time += 2 * WORK_HOUR;
                }

            } else if (newPart instanceof SpacecraftCoolingSystem spacecraftCoolingSystem) {
                planSpacecraftHeatSinks(spacecraftCoolingSystem, oldLargeCraftHeatSinks, oldLargeCraftSinkType);
            }

            /* CHECK REFIT CLASS */
            gradeNewPart(newPart, newUnit, isOmniRefit, locationHasNewStuff, locationHadPartsRemoved);
        }

        // Removing anything makes this at least a Class A refit
        if (isRemovingPartsOtherThanBays()) {
            if (isOmniRefit) {
                gradeRemovedPods();
            } else {
                classGrader.gradeRemovedComponents();
            }
        }

        planBayWork();

        // Step 4: loop through remaining equipment on old unit parts and add time for removing.
        for (Part oldPart : oldUnitParts) {
            // We're pretending we're changing the old suit rather than removing it. We also want to avoid accounting
            // for legacy InfantryAttack parts.
            if ((oldPart instanceof BattleArmorSuit) ||
                      (oldPart instanceof TransportBayPart) ||
                      ((oldPart instanceof EquipmentPart &&
                              ((EquipmentPart) oldPart).getType() instanceof InfantryAttack))) {
                continue;
            }
            if (oldPart.getLocation() >= 0) {
                locationLostOldStuff[oldPart.getLocation()] = true;
            }
            switch (oldPart) {
                case MissingPart ignored -> {
                    continue;
                }
                case AmmoBin oldAmmoBin -> {
                    int remainingShots = oldAmmoBin.getFullShots() - oldAmmoBin.getShotsNeeded();
                    AmmoType type = oldAmmoBin.getType();
                    if (remainingShots > 0) {
                        if (oldPart instanceof LargeCraftAmmoBin) {
                            if (type.hasFlag(AmmoType.F_CAP_MISSILE) ||
                                      type.hasFlag(AmmoType.F_CRUISE_MISSILE) ||
                                      type.hasFlag(AmmoType.F_SCREEN)) {
                                time += WORK_HOUR * ((LargeCraftAmmoBin) oldPart).getFullShots();
                            } else {
                                time += 15 * Math.max(1, (int) oldPart.getTonnage());
                            }
                        } else {
                            time += 2 * WORK_HOUR;
                        }
                        // ammoRemoved.merge(type, remainingShots, Integer::sum);
                    }
                    continue;
                }
                case Armor oldArmor when sameArmorType -> {
                    recycledArmorPoints += Armor.toWarehousePoints(oldUnit.getEntity(), oldArmor.getAmount());
                    // The points this location keeps were counted above as new armor, so refund their time; the
                    // points taken off take as long to remove as to fit
                    ArmorFace face = new ArmorFace(oldArmor.getLocation(), oldArmor.isRearMounted());
                    int keptPoints = Math.min(oldArmor.getAmount(), newArmorPointsByFace.getOrDefault(face, 0));
                    int removedPoints = oldArmor.getAmount() - keptPoints;
                    time += (removedPoints - keptPoints) * oldArmor.getBaseTimeFor(oldUnit.getEntity());
                    continue;
                }
                default -> {
                }
            }
            boolean isSalvaging = oldUnit.isSalvage();
            oldUnit.setSalvage(true);
            time += oldPart.getBaseTime();
            oldUnit.setSalvage(isSalvaging);
        }

        if (sameArmorType) {
            // if this is the same armor type then we can recycle armor
            armorNeeded -= recycledArmorPoints;
        }

        if (armorNeeded > 0) {
            if (SVArmor.usesBarArmor(newEntity, newEntity.firstArmorIndex())) {
                newArmorSupplies = new SVArmor(newEntity.getBARRating(newEntity.firstArmorIndex()),
                      newEntity.getArmorTechRating(),
                      0,
                      Entity.LOC_NONE,
                      getCampaign());
            } else if (newEntity instanceof BattleArmor) {
                // Battle armor is bought by the point, not by the ton like Mek armor
                newArmorSupplies = new BAArmor(0, 0, armorType, Entity.LOC_NONE, armorIsClan, getCampaign());
            } else {
                newArmorSupplies = new Armor(0, armorType, 0, 0, false, armorIsClan, getCampaign());
            }
            newArmorSupplies.setAmountNeeded(armorNeeded);
            newArmorSupplies.setRefitUnit(oldUnit);
            // check existing supplies before determining cost
            Armor existingArmorSupplies = getExistingArmorSupplies();
            double tonnageNeeded = newArmorSupplies.getTonnageNeeded();
            if (null != existingArmorSupplies) {
                tonnageNeeded = Math.max(0, tonnageNeeded - existingArmorSupplies.getTonnage());
            }
            newArmorSupplies.setUnit(oldUnit);

            cost = cost.plus(newArmorSupplies.adjustCostsForCampaignOptions(newArmorSupplies.getStickerPrice()
                                                                                  .multipliedBy(tonnageNeeded))
                                   .dividedBy(5.0));
            newArmorSupplies.setUnit(null);
            LOGGER.debug("[Refit] {}: needs {} warehouse points ({} tons) of {} armor", oldUnit.getName(), armorNeeded,
                  newArmorSupplies.getTonnageNeeded(), newArmorSupplies.getName());
        }

        // TODO : use ammo removed from the old unit in the case of changing between
        // full ton and half ton MG or OS/regular.
        LocalWarehouse unitStock = campaign.getQuartermaster().getWarehouseOf(oldUnit);
        for (AmmoType type : ammoNeeded.keySet()) {
            int shotsNeeded = Math.max(ammoNeeded.get(type)
                                             - campaign.getQuartermaster().getAmmoAvailable(unitStock, type), 0);
            int shotsInStock = ammoNeeded.get(type) - shotsNeeded;
            if (shotsInStock > 0) {
                ammoShotsInStock.put(type, shotsInStock);
            }
            if (shotsNeeded > 0) {
                ammoShotsToBuy.put(type, shotsNeeded);
                // Priced like any ammunition bought for the campaign, so the campaign price multipliers apply
                cost = cost.plus(new AmmoStorage(0, type, shotsNeeded, campaign).getPurchaseCost());
            }
        }

        /*
         * Figure out how many untracked heat sinks are needed to complete the refit or will be removed. These are
         * engine integrated heat sinks for Meks or ASFs that change the heat sink type or heat sinks required for
         * energy weapons for vehicles and conventional fighters.
         */
        if ((newEntity instanceof Mek) || ((newEntity instanceof Aero) && !(newEntity instanceof ConvFighter))) {
            Part oldHeatSink = getHeatSinkPart(oldUnit.getEntity());
            Part newHeatSink = getHeatSinkPart(newEntity);
            int oldHeatSinkCount = untrackedHeatSinkCount(oldUnit.getEntity());
            int newHeatSinkCount = untrackedHeatSinkCount(newEntity);
            if (oldHeatSink.isSamePartType(newHeatSink)) {
                // If the number changes we need to add them to either the warehouse at the end of refit or the
                // shopping list at the beginning.
                for (int i = 0; i < oldHeatSinkCount - newHeatSinkCount; i++) {
                    oldIntegratedHeatSinks.add(oldHeatSink.clone());
                }
                for (int i = 0; i < newHeatSinkCount - oldHeatSinkCount; i++) {
                    // Heat sink added for supply chain tracking purposes and removed from refit later
                    newIntegratedHeatSinks.add(newHeatSink.getMissingPart());
                }
                if (oldHeatSinkCount != newHeatSinkCount) {
                    classGrader.gradeEngineHeatSinkChange();
                }
            } else {
                for (int i = 0; i < oldHeatSinkCount; i++) {
                    oldIntegratedHeatSinks.add(oldHeatSink.clone());
                }
                for (int i = 0; i < newHeatSinkCount; i++) {
                    // Heat sink added for supply chain tracking purposes and removed from refit later
                    newIntegratedHeatSinks.add(newHeatSink.getMissingPart());
                }
                if ((oldHeatSinkCount > 0) || (newHeatSinkCount > 0)) {
                    classGrader.gradeEngineHeatSinkChange();
                }
            }
        } else if ((newEntity instanceof Tank) || (newEntity instanceof ConvFighter)) {
            int oldHeatSinkCount = untrackedHeatSinkCount(oldUnit.getEntity());
            int newHeatSinkCount = untrackedHeatSinkCount(newEntity);
            // We're only concerned with heat sinks that have to be installed in excess of what may be provided by
            // the engine.
            if (oldUnit.getEntity().hasEngine()) {
                oldHeatSinkCount = Math.max(0,
                      oldHeatSinkCount - oldUnit.getEntity().getEngine().getWeightFreeEngineHeatSinks());
            }
            if (newEntity.hasEngine()) {
                newHeatSinkCount = Math.max(0, newHeatSinkCount - newEntity.getEngine().getWeightFreeEngineHeatSinks());
            }
            if (oldHeatSinkCount != newHeatSinkCount) {
                // only single HS allowed, so they have to be of the same type
                Part heatSinkPart = getHeatSinkPart(newEntity);
                heatSinkPart.setOmniPodded(isOmniRefit);
                for (int i = oldHeatSinkCount; i < newHeatSinkCount; i++) {
                    // Heat sink added for supply chain tracking purposes and removed from refit later
                    newIntegratedHeatSinks.add(heatSinkPart.getMissingPart());
                }
                for (int i = newHeatSinkCount; i < oldHeatSinkCount; i++) {
                    oldIntegratedHeatSinks.add(heatSinkPart.clone());
                }
            }
        }
        time += (oldIntegratedHeatSinks.size() + newIntegratedHeatSinks.size()) * 90;

        for (Part newHeatSinkPart : newIntegratedHeatSinks) {
            // Check warehouse for spare heat sinks before adding to shopping list
            if (!isFoundInTheWarehouse((MissingPart) newHeatSinkPart, partQuantity, plannedReplacementParts)) {
                // Heat sinks built into the engine are parts of the kit like any other: a double heat sink costs the
                // same inside the engine as outside it (TM p.277)
                cost = cost.plus(((MissingPart) newHeatSinkPart).getNewPart().getPurchaseCost());
                shoppingList.add(newHeatSinkPart);
            }
        }

        // clear any planned replacement flags
        for (Part replacementPart : plannedReplacementParts) {
            replacementPart.setUsedForRefitPlanning(false);
        }

        // check for CASE
        // TODO: we still dont have to order the part, we need to get the CASE issues sorted out
        if (!oldUnit.getEntity().isClan()) { // Clan units always have CASE or CASE II everywhere
            for (int loc = 0; loc < newEntity.locations(); loc++) {
                // If the old location has neither kind of CASE and the new location has either, update the refit class
                if (!(oldUnit.getEntity().locationHasCase(loc) ||
                            (oldUnit.getEntity() instanceof Mek && oldUnit.getEntity().hasCASEII(loc))) &&
                          (newEntity.locationHasCase(loc) || (newEntity instanceof Mek && newEntity.hasCASEII(loc)))) {
                    if (!isOmniRefit) {
                        time += WORK_HOUR;
                    }
                    classGrader.gradeCaseAdded(getLocationName(newEntity, loc), isOmniRefit);
                }
            }
        }

        classGrader.gradeWholeUnitChanges(oldUnit.getEntity(), newEntity);
        refitClass = classGrader.getRefitClass();

        // multiply time by refit class
        time = (int) (time * getTimeMultiplier());

        // Refit Kits cost an additional 10% beyond the cost of their components (CamOps p.212)
        if (!customJob) {
            cost = cost.multipliedBy(1.1);
        }

        // TODO: track the number of locations changed so we can get stuff for omni's
        // TODO: some class D stuff is not omni-poddable
        if (refitClass == CLASS_OMNI) {
            int nLocation = 0;
            for (int loc = 0; loc < newEntity.locations(); loc++) {
                if (locationHasNewStuff[loc] || locationLostOldStuff[loc]) {
                    nLocation++;
                }
            }
            // WeaverThree - Actually this is the correct time multiplier for omni swaps...
            time = 30 * nLocation;
        }

        // infantry take zero time to re-organize
        // also check for squad size and number changes
        if (oldUnit.isConventionalInfantry()) {
            if (((Infantry) oldUnit.getEntity()).getSquadCount() != ((Infantry) newEntity).getSquadCount() ||
                      ((Infantry) oldUnit.getEntity()).getSquadSize() != ((Infantry) newEntity).getSquadSize()) {
                classGrader.gradeInfantrySquadChange();
                refitClass = classGrader.getRefitClass();
            }
            time = 0;
        }

        // figure out if we are putting new stuff on a missing location
        if (!replacingLocations) {
            int oldLocations = oldUnit.getEntity().locations();
            for (int loc = 0; loc < Math.min(newEntity.locations(), oldLocations); loc++) {
                if (locationHasNewStuff[loc] && oldUnit.isLocationDestroyed(loc)) {
                    // FIXME: WeaverThree - Why would this be a thing? Surely we'd replace the
                    // location during the refit...
                    // I don't think we do but maybe we should?
                    errorStrings.add("Can't add new equipment to a missing " + newEntity.getLocationAbbr(loc));
                }
            }
        }

        // Now we set the refurbishment values

        if (isRefurbishing) {
            calculateRefurbishment();
        }
        if (oldUnit.hasPrototypeTSM() || newUnit.hasPrototypeTSM()) {
            time *= 2;
        }
    }

    private void calculateRefurbishment() {
        // Refurbishment rules (class, time, and cost) are found in SO p189.
        // FIXME: WeaverThree - This should be its own code path rather than an appendix
        // to the other
        classGrader.gradeRefurbishment();
        refitClass = CLASS_E;

        if (newEntity instanceof Warship || newEntity instanceof SpaceStation) {
            time = WORK_MONTH * 3;
        } else if (newEntity instanceof Dropship || newEntity instanceof Jumpship) {
            time = WORK_MONTH;
        } else if (newEntity instanceof Mek || newEntity instanceof Aero) {
            // ConvFighter and SmallCraft are derived from Aero
            time = WORK_WEEK * 2;
        } else if (newEntity instanceof BattleArmor || newEntity instanceof Tank || newEntity instanceof ProtoMek) {
            time = WORK_WEEK;
        } else {
            time = WORK_WEEK * 2; // Default to same as Mek
            LOGGER.error("Unit {} did not set its time correctly.", newEntity.getModel());
        }

        // The cost is equal to 10 percent of the units base value (not modified for
        // quality). (SO p189)
        cost = oldUnit.getBuyCost().multipliedBy(0.1);
    }

    /**
     * Begins the refit after it's been calculated and configured.
     *
     * @return {@code true} if the refit started, {@code false} if the unit already has a refit or it is a
     *       refurbishment the force cannot pay for
     */
    public boolean begin() throws EntityLoadingException, IOException {
        if (oldUnit.isRefitting()) {
            LOGGER.warn("[Refit] {} already has a refit in progress; a second one is not started", oldUnit.getName());
            return false;
        }
        if (isRefurbishing && !payForRefurbishment()) {
            return false;
        }
        if (customJob && isSavingFile) {
            saveCustomization();
        }
        oldUnit.setRefit(this);
        // Bay space might change, and either way all cargo needs to be unloaded while
        // the refit is in progress
        for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
            if (oldUnit.hasTransportedUnits(campaignTransportType)) {
                oldUnit.unloadTransport(campaignTransportType);
            }
        }

        newEntity.setOwner(oldUnit.getEntity().getOwner());

        // We don't want to require waiting for a refit kit if all that is missing is ammo or ammo bins. Only the bins
        // this refit adds need filling; bins the unit keeps hold on to the ammo they already carry.
        Map<AmmoType, Integer> shotsNeeded = new HashMap<>();
        for (Iterator<Part> iter = shoppingList.iterator(); iter.hasNext(); ) {
            final Part part = iter.next();
            if (part instanceof AmmoBin bin) {
                part.setRefitUnit(oldUnit);
                part.setUnit(null);
                campaign.getQuartermaster().addPart(part, 0, false);
                newUnitParts.add(part);
                bin.setShotsNeeded(bin.getFullShots());
                shotsNeeded.merge(bin.getType(), bin.getShotsNeeded(), Integer::sum);
                iter.remove();
            }
        }

        // If we need ammunition, put it into two buckets:
        // 1. Shots from the warehouse at the unit's place
        // 2. Shots to buy
        LocalWarehouse unitStock = campaign.getQuartermaster().getWarehouseOf(oldUnit);
        for (AmmoType ammoType : shotsNeeded.keySet()) {
            int shotsToBuy = shotsNeeded.get(ammoType);

            // Try pulling from our stock ...
            int shotsRemoved = campaign.getQuartermaster().removeAmmo(unitStock, ammoType, shotsToBuy);
            if (shotsRemoved > 0) {
                shotsToBuy -= shotsRemoved;

                // ... and add that to our list of new unit parts.
                AmmoStorage ammo = new AmmoStorage(0, ammoType, shotsRemoved, campaign);
                ammo.setRefitUnit(oldUnit);
                campaign.getQuartermaster().addPart(ammo, 0, false);
                newUnitParts.add(ammo);
            }

            // Add to our shopping list however many shots we need to purchase
            if (shotsToBuy > 0) {
                int tons = (int) Math.ceil((double) shotsToBuy / ammoType.getShots());
                AmmoStorage ammo = new AmmoStorage(0, ammoType, tons * ammoType.getShots(), campaign);
                newUnitParts.add(ammo);
                shoppingList.add(ammo);
                LOGGER.debug("[Refit] {}: {} shots of {} to buy ({} tons)", getDesc(), shotsToBuy, ammoType.getName(),
                      tons);
            }
        }

        // Orders the player placed ahead, still on the procurement list, are now the refit's to fill (#7848)
        RefitPartOrders.takeOverOpenOrders(campaign, this);
        // From here the refit itself shows whether it is still waiting for parts
        RefitPartOrders.forgetOrdersAheadFor(campaign, oldUnit);
        reserveNewParts();
        if (customJob) {
            // add the stuff on the shopping list to the master shopping list
            ArrayList<Part> newShoppingList = new ArrayList<>();
            for (Part part : shoppingList) {
                part.setUnit(null);
                if (part instanceof AmmoBin ammoBin) {
                    // TODO: custom job ammo...

                    // ammo bins are free
                    ammoBin.setShotsNeeded(ammoBin.getFullShots());
                    part.setRefitUnit(oldUnit);
                    // WeaverThree - the following function ignores ammo bins... only if they don't have a unit
                    getCampaign().getQuartermaster().addPart(part, 0, false);
                    newUnitParts.add(part);

                    // Check if we need more ammo
                    if (ammoBin.needsFixing()) {
                        orderForThisRefit(ammoBin.getNewPart(), 1);
                    }

                } else if (part instanceof IAcquisitionWork acquisitionWork) {
                    int orderQuantity = (part instanceof AmmoStorage ammoToBuy) ? tonsOf(ammoToBuy) : 1;
                    orderForThisRefit(newOrderFor(acquisitionWork), orderQuantity);
                    newShoppingList.add(part);
                }
            }
            shoppingList = newShoppingList;
            if (null != newArmorSupplies) {
                // add enough armor to the shopping list
                int armorSupplied = 0;
                Armor existingArmorSupplies = getExistingArmorSupplies();
                if (null != existingArmorSupplies) {
                    armorSupplied = existingArmorSupplies.getAmount();
                }

                while (armorSupplied < armorNeeded) {
                    Armor armorPart = (Armor) (newArmorSupplies.getNewPart());
                    if (armorPart.getAmount() <= 0) {
                        LOGGER.warn("[Refit] {}: {} cannot be ordered, {} armor points are not ordered", getDesc(),
                              armorPart.getName(), armorNeeded - armorSupplied);
                        break;
                    }
                    armorSupplied += armorPart.getAmount();
                    orderForThisRefit(armorPart, 1);
                }
            }
        } else {
            for (Part part : shoppingList) {
                part.setUnit(null);
                MekHQ.triggerEvent(new PartChangedEvent(part));
            }
            orderArmorSupplies();
            boolean isNothingLeftToBuy = shoppingList.isEmpty()
                  && ((null == newArmorSupplies) || (newArmorSupplies.getAmountNeeded() == 0));
            if (isNothingLeftToBuy || isRefurbishing) {
                // A refurbishment was paid for in full when it started, so it never orders a refit kit on top
                if (!isNothingLeftToBuy) {
                    LOGGER.warn("[Refit] Refurbishment of {} listed {} parts to buy; no kit is ordered for them",
                          getDesc(), shoppingList.size());
                }
                kitFound = true;
            } else {
                getCampaign().getPlayerForce().getShoppingList().addShoppingItem(this, 1, getCampaign());
            }
        }

        MekHQ.triggerEvent(new UnitRefitEvent(oldUnit));
        return true;
    }

    /**
     * Pays for a refurbishment before it starts. When the force cannot afford it, the refurbishment does not start and
     * the daily report says why.
     *
     * @return {@code true} if the refurbishment was paid for and can start
     */
    private boolean payForRefurbishment() {
        String unitName = oldUnit.getEntity().getShortName();
        String cost = campaign.getQuartermaster().getRefurbishmentCost(this).toAmountAndSymbolString();
        if (!campaign.getQuartermaster().buyRefurbishment(this)) {
            LOGGER.debug("[Refit] Refurbishment of {} not started: the force cannot pay {}", unitName, cost);
            campaign.addReport(TECHNICAL, messageSurroundedBySpanWithColor(getNegativeColor(),
                  getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "Refit.refurbishment.cannotAfford", unitName, cost)));
            return false;
        }
        campaign.addReport(TECHNICAL, messageSurroundedBySpanWithColor(getPositiveColor(),
              getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "Refit.refurbishment.paid", unitName, cost)));
        return true;
    }

    /**
     * Makes a fresh procurement order for a part on this refit's shopping list. The refit's own entry is never placed on
     * the procurement list itself: the procurement list adds later orders of the same part to an existing entry, which
     * would change the quantity the refit's list reports.
     *
     * @param shoppingListEntry the refit's shopping list entry to order
     *
     * @return a new order for the same part, or the entry itself when no new order can be made from it
     */
    static IAcquisitionWork newOrderFor(IAcquisitionWork shoppingListEntry) {
        if (shoppingListEntry.getNewEquipment() instanceof Part newPart) {
            return newPart.getAcquisitionWork();
        }
        LOGGER.warn("[Refit] No fresh order can be made for {}; ordering the shopping list entry itself",
              shoppingListEntry.getAcquisitionName());
        return shoppingListEntry;
    }

    /**
     * Places an order on the procurement list for this refit, tagged with the unit being refitted so that it stays
     * apart from the player's own orders and is removed if the refit is cancelled.
     *
     * @param order    the order to place
     * @param quantity how many to order
     */
    private void orderForThisRefit(IAcquisitionWork order, int quantity) {
        if (order instanceof Part orderPart) {
            orderPart.setRefitUnit(oldUnit);
        }
        getCampaign().getPlayerForce().getShoppingList().addShoppingItem(order, quantity, getCampaign());
    }

    /**
     * @return how many tons the given ammunition fills; an ammunition order buys one ton at a time
     */
    private static int tonsOf(AmmoStorage ammo) {
        return (int) Math.ceil((double) ammo.getShots() / ammo.getType().getShots());
    }

    /**
     * Looks in the warehouse for a part the new design needs: first a spare on the shelf, then a spare already bought
     * and on its way, such as one ordered ahead with Order Parts (issue #7848). A spare found is added to the parts the
     * refit uses, and the refit waits for one on its way rather than buying another.
     *
     * @param missingPart             the part the new design needs
     * @param partQuantity            how much of each spare stack the refit has not yet counted
     * @param plannedReplacementParts the spares the refit has counted in full, to clear their planning flag after
     *
     * @return {@code true} if a spare was found, {@code false} if the part must be bought
     */
    private boolean isFoundInTheWarehouse(MissingPart missingPart, Map<Part, Integer> partQuantity,
          List<Part> plannedReplacementParts) {
        LocalWarehouse unitStock = getCampaign().getQuartermaster().getWarehouseOf(oldUnit);
        Part spare = takeSpare(missingPart.findReplacement(true, unitStock), partQuantity, plannedReplacementParts);
        if (spare != null) {
            newUnitParts.add(spare);
            partsTakenFromStock.add(spare.getName());
            return true;
        }
        Part spareOnItsWay = takeSpare(findSpareOnItsWay(missingPart, unitStock), partQuantity,
              plannedReplacementParts);
        if (spareOnItsWay != null) {
            newUnitParts.add(spareOnItsWay);
            partsOnTheirWay.add(spareOnItsWay.getName());
            LOGGER.debug("[RefitParts] {}: {} is on its way, arriving in {} days", getDesc(), spareOnItsWay.getName(),
                  spareOnItsWay.getDaysToArrival());
            return true;
        }
        return false;
    }

    /**
     * Counts one of a spare stack towards this refit while it is planned, so the same spare is not counted twice.
     *
     * @return the spare, or {@code null} if there is none or the refit has already counted all of it
     */
    private static @Nullable Part takeSpare(@Nullable Part spare, Map<Part, Integer> partQuantity,
          List<Part> plannedReplacementParts) {
        if (spare == null) {
            return null;
        }
        int quantityLeft = partQuantity.computeIfAbsent(spare, Part::getQuantity);
        if (quantityLeft <= 0) {
            return null;
        }
        partQuantity.put(spare, quantityLeft - 1);
        if (quantityLeft == 1) {
            // Flagged so the next lookup skips this stack and finds another
            spare.setUsedForRefitPlanning(true);
            plannedReplacementParts.add(spare);
        }
        return spare;
    }

    /**
     * @param missingPart the part the new design needs
     * @param warehouse   the warehouse where the unit being refitted is
     *
     * @return a spare that fits the part and is still on its way to the warehouse, or {@code null} if there is none
     */
    private static @Nullable Part findSpareOnItsWay(MissingPart missingPart, @Nullable LocalWarehouse warehouse) {
        if (warehouse == null) {
            return null;
        }
        return warehouse.streamSpareParts()
                     .filter(part -> !part.isPresent())
                     .filter(part -> !part.isUsedForRefitPlanning())
                     .filter(part -> !part.isReservedForReplacement() && !part.hasParentPart())
                     .filter(part -> missingPart.isAcceptableReplacement(part, true))
                     .findFirst()
                     .orElse(null);
    }

    /**
     * Goes through the required parts and marks them as reserved in the warehouse
     */
    public void reserveNewParts() {
        // we need to loop through the new parts and
        // if they are not on a unit already, then we need
        // to set the refit id. Also, if there is more than one part
        // then we need to clone a part and reserve that instead
        List<Part> newNewUnitParts = new ArrayList<>();
        for (Part newPart : newUnitParts) {
            if (newPart.isSpare()) {
                if (newPart.getQuantity() > 1) {
                    // The part split off takes its share of what was paid for the stack, so cancelling either order
                    // refunds only its own share
                    int stackSize = newPart.getQuantity();
                    Money paidForStack = newPart.getAmountPaid();
                    newPart.keepShareOfAmountPaid(stackSize - 1, stackSize);
                    Money paidForSplitPart = paidForStack.minus(newPart.getAmountPaid());
                    newPart.changeQuantity(-1);
                    // A part split off a stack still on its way arrives with the rest of it
                    int daysToArrival = newPart.getDaysToArrival();
                    newPart = newPart.clone();
                    newPart.setAmountPaid(paidForSplitPart);
                    newPart.setRefitUnit(oldUnit);
                    getCampaign().getQuartermaster().addPart(newPart, daysToArrival, newPart.isBrandNew());
                    newNewUnitParts.add(newPart);
                } else {
                    newPart.setRefitUnit(oldUnit);
                    newNewUnitParts.add(newPart);
                }
            } else {
                newNewUnitParts.add(newPart);
            }
        }
        newUnitParts = newNewUnitParts;
    }

    /** {@link #getDaysUntilPartsArrive()} while the kit or parts are still to be found */
    public static final int PARTS_NOT_FOUND = -1;

    /**
     * How long the refit waits for its kit or parts before work can begin. A kit refit waits until the kit is found
     * and then until every part of it has arrived; a custom refit waits for everything on its shopping list.
     *
     * @return {@link #PARTS_NOT_FOUND} while the kit or parts are still to be found, otherwise the days until the last
     *       part arrives, or {@code 0} when everything is here
     */
    public int getDaysUntilPartsArrive() {
        boolean isStillToBeFound = customJob ? !shoppingList.isEmpty() : !kitFound;
        if (isStillToBeFound) {
            return PARTS_NOT_FOUND;
        }
        int daysUntilArrival = 0;
        for (Part part : newUnitParts) {
            if (!part.isPresent()) {
                daysUntilArrival = Math.max(daysUntilArrival, part.getDaysToArrival());
            }
        }
        if ((newArmorSupplies != null) && !newArmorSupplies.isPresent()) {
            daysUntilArrival = Math.max(daysUntilArrival, newArmorSupplies.getDaysToArrival());
        }
        return daysUntilArrival;
    }

    /**
     * @return if any of our parts are still in transit.
     */
    public boolean partsInTransit() {
        for (Part part : newUnitParts) {
            if (!part.isPresent()) {
                return true;
            }
        }
        return null != newArmorSupplies && !newArmorSupplies.isPresent();
    }

    /**
     * Actually order the parts we need for this refit
     *
     * @return true when the shopping list is empty and there's nothing left to buy
     */
    public boolean acquireParts() {
        if (!customJob) {
            orderArmorSupplies();
            return kitFound &&
                         !partsInTransit() &&
                         (null == newArmorSupplies || (armorNeeded - newArmorSupplies.getAmount()) <= 0);
        }

        ArrayList<Part> newShoppingList = new ArrayList<>();
        LocalWarehouse unitStock = getCampaign().getQuartermaster().getWarehouseOf(oldUnit);
        for (Part part : shoppingList) {
            if (part instanceof AmmoStorage) {
                continue;
            }

            if (part instanceof IAcquisitionWork) {
                // check to see if we found a replacement
                Part replacement = part;
                if (part instanceof MissingPart) {
                    replacement = ((MissingPart) part).findReplacement(true, unitStock);
                }

                if (null != replacement) {
                    if (replacement.getQuantity() > 1) {
                        Part actualReplacement = replacement.clone();
                        actualReplacement.setRefitUnit(oldUnit);
                        getCampaign().getQuartermaster().addPart(actualReplacement, 0,
                              actualReplacement.isBrandNew(), unitStock);
                        newUnitParts.add(actualReplacement);
                        replacement.changeQuantity(-1);
                    } else {
                        replacement.setRefitUnit(oldUnit);
                        newUnitParts.add(replacement);
                    }
                } else {
                    newShoppingList.add(part);
                }
            }
        }

        orderArmorSupplies();
        shoppingList = newShoppingList;

        // Also, check to make sure that they're not still in transit! - ralgith
        // 2013/07/09
        if (partsInTransit()) {
            return false;
        }

        return shoppingList.isEmpty() &&
                     ((null == newArmorSupplies) || (armorNeeded - newArmorSupplies.getAmount()) <= 0);
    }

    /**
     * Orders armor that is required for this refit
     */
    public void orderArmorSupplies() {
        if (null == newArmorSupplies) {
            return;
        }
        Armor existingArmorSupplies = getExistingArmorSupplies();
        int actualNeed = armorNeeded - newArmorSupplies.getAmount();
        if (null != existingArmorSupplies && actualNeed > 0) {
            if (existingArmorSupplies.getAmount() > actualNeed) {
                newArmorSupplies.setAmount(armorNeeded);
                newArmorSupplies.setAmountNeeded(0);
                existingArmorSupplies.setAmount(existingArmorSupplies.getAmount() - actualNeed);

            } else {
                newArmorSupplies.setAmount(newArmorSupplies.getAmount() + existingArmorSupplies.getAmount());
                newArmorSupplies.setAmountNeeded(newArmorSupplies.getAmountNeeded() -
                                                       existingArmorSupplies.getAmount());
                getWarehouse().removePart(existingArmorSupplies);
            }

            if (newArmorSupplies.getId() <= 0) {
                getCampaign().getQuartermaster().addPart(newArmorSupplies, 0, false);
            }
        }
    }

    /**
     * @return Armor that's in our warehouse already, if there is any
     */
    public @Nullable Armor getExistingArmorSupplies() {
        if (null == newArmorSupplies) {
            return null;
        }

        return (Armor) getWarehouse().findSparePart(part -> isSameArmorSupply(part) &&
                                                                  !part.isReservedForRefit() &&
                                                                  part.isOnHand());
    }

    /**
     * @return {@code true} when a warehouse part is the armor this refit buys. Support vehicle armor must also have the
     *       same BAR and armor tech rating, which its armor type alone does not tell.
     */
    private boolean isSameArmorSupply(Part part) {
        if (newArmorSupplies instanceof SVArmor supportVehicleSupplies) {
            return (part instanceof SVArmor) && part.isSamePartType(supportVehicleSupplies);
        }
        return (part instanceof Armor armor) &&
                     (armor.getType() == newArmorSupplies.getType()) &&
                     (part.isClanTechBase() == newArmorSupplies.isClanTechBase());
    }

    /**
     * Tells whether a refit keeps the same kind of armor, so the armor already on the unit can be reused. Support
     * vehicle armor is the same only when both the BAR and the armor tech rating are unchanged.
     *
     * @param oldEntity the unit as it is now
     * @param newEntity the unit as the refit builds it
     *
     * @return {@code true} when the old armor can be reused
     */
    static boolean hasSameArmor(Entity oldEntity, Entity newEntity) {
        int oldLocation = oldEntity.firstArmorIndex();
        int newLocation = newEntity.firstArmorIndex();
        boolean oldUsesBarArmor = SVArmor.usesBarArmor(oldEntity, oldLocation);
        boolean newUsesBarArmor = SVArmor.usesBarArmor(newEntity, newLocation);
        if (!oldUsesBarArmor && !newUsesBarArmor) {
            return newEntity.getArmorType(newLocation) == oldEntity.getArmorType(oldLocation);
        }
        boolean isSameBar = newEntity.getBARRating(newLocation) == oldEntity.getBARRating(oldLocation);
        boolean isSameTechRating = newEntity.getArmorTechRating() == oldEntity.getArmorTechRating();
        boolean isSameArmor = oldUsesBarArmor && newUsesBarArmor && isSameBar && isSameTechRating;
        LOGGER.debug("[Refit] {}: BAR {} at {} to BAR {} at {}, same armor {}", newEntity.getShortName(),
              oldEntity.getBARRating(oldLocation), oldEntity.getArmorTechRating(),
              newEntity.getBARRating(newLocation), newEntity.getArmorTechRating(), isSameArmor);
        return isSameArmor;
    }

    /**
     * @return the time to move a part to another location, which is as long as installing it. Large craft ammunition
     *       is bay capacity rather than a part that can be removed, so it has no install time and adds none.
     */
    private static int getMoveTime(Part movedPart) {
        Part missingPart = movedPart.getMissingPart();
        if (missingPart == null) {
            LOGGER.trace("[Refit] {} has no install time, so moving it adds none", movedPart.getName());
            return 0;
        }
        return missingPart.getBaseTime();
    }

    /**
     * @return {@code true} if a failed refit check costs the unit a quality level when the refit is done
     */
    public boolean isLosingQualityForFailedCheck() {
        return !isRefurbishing && failedCheck;
    }

    /**
     * Customization beyond Class B without a refit kit costs the unit a quality level, over and above any failed
     * check (CamOps p.211). A kit avoids it, and a pod swap is quicker than any class.
     *
     * @return {@code true} if this refit costs the unit a quality level because no kit is used
     */
    public boolean isLosingQualityForNoKit() {
        boolean isBeyondFieldWork = refitClass >= CLASS_C;
        return !isRefurbishing && customJob && isBeyondFieldWork;
    }

    /**
     * Lowers the quality of every part on the unit, new and old, by one level for each reason that applies, and tells
     * the player why.
     */
    private void lowerQualityForTheWorkDone() {
        List<String> reasonKeys = new ArrayList<>();
        if (isLosingQualityForFailedCheck()) {
            reasonKeys.add("Refit.qualityLost.failedCheck");
        }
        if (isLosingQualityForNoKit()) {
            reasonKeys.add("Refit.qualityLost.noKit");
        }
        LOGGER.debug("[Refit] {}: loses {} quality levels on completion", oldUnit.getName(), reasonKeys.size());
        for (String reasonKey : reasonKeys) {
            for (Part part : oldUnit.getParts()) {
                if (!(part instanceof MissingPart)) {
                    part.reduceQuality();
                }
            }
            campaign.addReport(TECHNICAL, getFormattedTextAt(REFIT_RESOURCE_BUNDLE, reasonKey,
                  oldUnit.getHyperlinkedName(), getRefitClassName()));
        }
    }

    /**
     * Grades moving an Omni unit's weightless fixed slots, such as Endo Steel, and works out its time: a base 60
     * minutes for each location the slots move to, however many move there (CamOps p.212, with errata).
     *
     * @return the base minutes for moving the slots
     */
    private int planWeightlessSlotMoves() {
        List<Integer> locationsGainingSlots = RefitClassGrader.getLocationsGainingWeightlessSlots(oldUnit.getEntity(),
              newEntity);
        for (int location : locationsGainingSlots) {
            classGrader.gradeWeightlessSlotsMoved(getLocationName(newEntity, location));
        }
        if (locationsGainingSlots.isEmpty()) {
            // Slots only taken away, as when two Endo Steel slots become one: still a change to fixed components
            classGrader.gradeFixedOmniChange();
        }
        LOGGER.debug("[RefitClass] {}: weightless fixed slots move into {} locations", oldUnit.getName(),
              locationsGainingSlots.size());
        return WORK_HOUR * locationsGainingSlots.size();
    }

    /**
     * Grades one part the new design adds, by the Campaign Operations customization rules (pp. 211-212).
     *
     * @param newPart                 the new part, or the missing part standing in for it
     * @param newUnit                 a unit holding the new design
     * @param isOmniRefit             {@code true} if this is a pod swap on an Omni unit
     * @param locationHasNewStuff     marks the locations that receive something new
     * @param locationHadPartsRemoved the locations that have a part taken out in this refit
     */
    private void gradeNewPart(Part newPart, Unit newUnit, boolean isOmniRefit, boolean[] locationHasNewStuff,
          boolean[] locationHadPartsRemoved) {
        int location = newPart.getLocation();
        if (newPart instanceof MissingEnginePart) {
            Engine oldEngine = oldUnit.getEntity().getEngine();
            Engine newEngine = newUnit.getEntity().getEngine();
            boolean isEngineChanged = (oldEngine.getRating() != newEngine.getRating())
                  || (oldEngine.getEngineType() != newEngine.getEngineType());
            if (isEngineChanged) {
                classGrader.gradeEngineChange(!customJob);
            }
            if (newEngine.getSideTorsoCriticalSlots().length > oldEngine.getSideTorsoCriticalSlots().length) {
                locationHasNewStuff[Mek.LOC_LEFT_TORSO] = true;
                locationHasNewStuff[Mek.LOC_RIGHT_TORSO] = true;
            }
        } else if (newPart instanceof MissingMekGyro) {
            classGrader.gradeGyroChange();
        } else if (newPart instanceof MissingMekActuator) {
            markLocation(locationHasNewStuff, location);
            if (isOmniRefit) {
                // An Omni's lower arm and hand actuators come and go with its pod configuration, as the Timber Wolf
                // D, which has none, shows against its Prime
                classGrader.gradeOmniPodWork(newPart.getName(), getLocationName(newEntity, location));
            } else {
                // An added actuator, such as a hand or lower arm, is a component like any other
                classGrader.gradeAddedComponent(newPart.getName(), getLocationName(newEntity, location),
                      isMarked(locationHadPartsRemoved, location), false);
            }
        } else if (newPart instanceof MissingMekLocation) {
            // If a location is being replaced, the internal structure or myomer must have been changed
            replacingLocations = true;
            classGrader.gradeStructureChange();
        } else if (newPart instanceof Armor) {
            classGrader.gradeArmorChange();
            markLocation(locationHasNewStuff, location);
        } else if (newPart instanceof MissingMekCockpit) {
            classGrader.gradeCockpitChange();
            locationHasNewStuff[Mek.LOC_HEAD] = true;
        } else if (newPart instanceof MissingTurret missingTurret) {
            // A missing turret has no location of its own; it remembers the turret location it fills
            int turretLocation = missingTurret.getTurretLocation();
            classGrader.gradeTurret(getLocationName(newEntity, turretLocation), hasVehicleTurretAt(turretLocation));
        } else if ((newPart instanceof MissingAeroHeatSink) && newPart.isOmniPodded()) {
            // A pod heat sink goes in the fighter's body, so an OmniPod reconfiguration has work there
            locationHasNewStuff[Aero.LOC_FUSELAGE] = true;
        } else if (newPart instanceof MissingInfantryMotiveType || newPart instanceof MissingInfantryArmorPart) {
            classGrader.gradeInfantryKit();
        } else if (RefitSpacecraftSystems.isNewShipComponent(newPart)) {
            classGrader.gradeNewShipComponent(newPart.getName());
        } else if (newPart instanceof InfantryAmmoBin) {
            // The clip comes with its infantry weapon and takes no slot, so the weapon alone sets the class
            LOGGER.trace("[RefitClass] {}: clip graded with its weapon", newPart.getName());
        } else if (newPart instanceof MissingEquipmentPart || newPart instanceof AmmoBin) {
            gradeNewEquipment(newPart, newUnit, isOmniRefit, locationHasNewStuff, locationHadPartsRemoved);
        }
    }

    /**
     * Grades a weapon, ammunition bin or other piece of equipment the new design adds.
     */
    private void gradeNewEquipment(Part newPart, Unit newUnit, boolean isOmniRefit, boolean[] locationHasNewStuff,
          boolean[] locationHadPartsRemoved) {
        // The part's location comes from the design it belongs to, so read it while the part is on the new design
        newPart.setUnit(newUnit);
        int location = newPart.getLocation();
        markLocation(locationHasNewStuff, location);
        EquipmentType type;
        Mounted<?> mounted = null;
        if (newPart instanceof MissingEquipmentPart missingEquipmentPart) {
            type = missingEquipmentPart.getType();
            if (missingEquipmentPart.getEquipmentNum() >= 0) {
                mounted = newEntity.getEquipment(missingEquipmentPart.getEquipmentNum());
            }
        } else {
            type = ((AmmoBin) newPart).getType();
        }
        String partName = newPart.getName();
        double weightOnNewDesign = newPart.getTonnage();
        newPart.setUnit(oldUnit);
        keepWeightOnNewDesign(newPart, weightOnNewDesign);

        if (isOmniRefit && newPart.isOmniPoddable()) {
            classGrader.gradeOmniPodWork(partName, getLocationName(newEntity, location));
            return;
        }

        String locationName = getLocationName(newEntity, location);
        if (RefitClassGrader.isMyomer(type) || RefitClassGrader.isCommandConsole(type)) {
            // Graded for the whole unit, by comparing the old and new designs
            LOGGER.trace("[RefitClass] {}: graded with the whole unit", partName);
        } else if (RefitClassGrader.isMekTurret(type)) {
            classGrader.gradeTurret(locationName, hasMekTurretAt(location));
        } else {
            classGrader.gradeAddedComponent(partName, locationName, isMarked(locationHadPartsRemoved, location),
                  RefitClassGrader.spansLocations(type, mounted));
        }
    }

    /**
     * Keeps the weight the new design gives a part whose weight matters, once the part is back on the unit being
     * refitted. Equipment such as a targeting computer takes its weight from the unit it is on, so the old design would
     * give it another weight, and Order Parts and the refit would order and look for a part of the wrong weight.
     *
     * @param newPart           a part the new design adds
     * @param weightOnNewDesign its weight on the new design
     */
    private void keepWeightOnNewDesign(Part newPart, double weightOnNewDesign) {
        if (!(newPart instanceof MissingEquipmentPart missingEquipmentPart) || !missingEquipmentPart.isWeightMatters()) {
            return;
        }
        if (missingEquipmentPart.getTonnage() != weightOnNewDesign) {
            LOGGER.debug("[WeightMatters] {}: {} weighs {} tons on the new design, not the {} tons the old design gives",
                  getDesc(), missingEquipmentPart.getName(), weightOnNewDesign, missingEquipmentPart.getTonnage());
        }
        missingEquipmentPart.setEquipTonnage(weightOnNewDesign);
    }

    /**
     * Grades each pod an Omni pod swap takes off, by the location it comes from, so the briefing can say what each
     * location's pods become.
     */
    private void gradeRemovedPods() {
        for (Part oldPart : oldUnitParts) {
            if (!(oldPart instanceof TransportBayPart)) {
                classGrader.gradeOmniPodRemoved(oldPart.getName(),
                      getLocationName(oldUnit.getEntity(), oldPart.getLocation()));
            }
        }
    }

    /**
     * Finds every location that has a part taken out in this refit. The old parts not matched to the new design are
     * the ones coming off; armor, an infantry weapon's clip and parts that take no slot do not count. A part moved to
     * another location does not count either: the book's Wolverine WVR-6M example adds heat sinks to the legs its
     * jump jets moved out of as Class C (CamOps p.212).
     *
     * @param locationCount the number of locations to cover
     *
     * @return for each location, {@code true} if a part is taken out of it
     */
    private boolean[] findLocationsWithPartsRemoved(int locationCount) {
        boolean[] locationHadPartsRemoved = new boolean[locationCount];
        for (Part oldPart : oldUnitParts) {
            boolean isNotAComponent = (oldPart instanceof Armor)
                  || (oldPart instanceof InfantryAmmoBin)
                  || (oldPart instanceof BattleArmorSuit)
                  || (oldPart instanceof TransportBayPart);
            if (!isNotAComponent) {
                markLocation(locationHadPartsRemoved, oldPart.getLocation());
            }
        }
        return locationHadPartsRemoved;
    }

    private static void markLocation(boolean[] locationFlags, int location) {
        if ((location >= 0) && (location < locationFlags.length)) {
            locationFlags[location] = true;
        }
    }

    private static boolean isMarked(boolean[] locationFlags, int location) {
        return (location >= 0) && (location < locationFlags.length) && locationFlags[location];
    }

    private static String getLocationName(Entity entity, int location) {
        if ((location < 0) || (location >= entity.locations())) {
            return getTextAt(REFIT_RESOURCE_BUNDLE, "RefitClass.location.unit");
        }
        return entity.getLocationName(location);
    }

    /**
     * @return {@code true} if the unit already has a vehicle turret in this location, so a new one only changes
     *       its weight
     */
    private boolean hasVehicleTurretAt(int location) {
        for (Part oldPart : oldUnit.getParts()) {
            boolean isTurretHere = (oldPart instanceof Turret turret) && (turret.getLoc() == location);
            boolean isMissingTurretHere = (oldPart instanceof MissingTurret) && (oldPart.getLocation() == location);
            if (isTurretHere || isMissingTurretHere) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return {@code true} if the unit already has a Mek turret in this location, so a new one only changes its
     *       weight
     */
    private boolean hasMekTurretAt(int location) {
        for (MiscMounted mounted : oldUnit.getEntity().getMisc()) {
            if (RefitClassGrader.isMekTurret(mounted.getType()) && (mounted.getLocation() == location)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Aborts this refit and releases the various marked parts to be used for other purposes.
     * <p>
     * TODO: WeaverThree - Is it safe to call this on an un-started refit? Looks
     * like no.
     */
    public void cancel() {
        oldUnit.setRefit(null);

        for (Part part : newUnitParts) {
            part.setRefitUnit(null);
            releaseNewPart(part);
        }

        if (null != newArmorSupplies) {
            newArmorSupplies.setRefitUnit(null);
            newArmorSupplies.setUnit(oldUnit);
            getWarehouse().removePart(newArmorSupplies);
            newArmorSupplies.changeAmountAvailable(newArmorSupplies.getAmount());
        }

        // Remove the kit and this refit's orders from the procurement list. Those already bought and in transit are
        // not on the list any more and arrive as usual.
        campaign.getPlayerForce().getShoppingList().removeOrdersForRefit(this);
        MekHQ.triggerEvent(new UnitRefitEvent(oldUnit));
    }

    /**
     * Hands back one part that a cancelled refit had set aside for the new design.
     *
     * <p>Parts on the old unit stay where they are. Ammo bins are unloaded and dropped. A part the campaign already
     * holds goes back to the warehouse as an ordinary spare, keeping its arrival time and brand new status, so parts
     * still in transit arrive when they were due. A part the refit only listed as needed and never obtained, such as
     * ammunition still to be bought, is dropped: the campaign never had it.</p>
     *
     * @param part a part from this refit's new unit parts, already released from the refit
     */
    private void releaseNewPart(Part part) {
        if (part.getUnit() != null) {
            return;
        }
        if (part instanceof AmmoBin ammoBin) {
            ammoBin.unload();
            getWarehouse().removePart(part);
            return;
        }
        if (!isHeldByCampaign(part)) {
            LOGGER.debug("[Refit] Cancelled refit of {}: dropping {}, which was never obtained", getDesc(),
                  part.getName());
            return;
        }
        getCampaign().getQuartermaster().addPart(part, part.getDaysToArrival(), part.isBrandNew());
    }

    /**
     * @return {@code true} if the part is in a campaign warehouse, {@code false} if the refit only listed it as needed
     *       and never obtained it, such as ammunition still to be bought
     */
    private static boolean isHeldByCampaign(Part part) {
        LocalWarehouse partWarehouse = part.getWarehouse();
        return (partWarehouse != null) && (partWarehouse.getPart(part.getId()) == part);
    }

    /**
     * Grades a refit between an Omni unit and a standard one, such as an Eisensturm EST-O refitted to the EST-R3, its
     * standard pre-production version. Every component changes from pod-mounted to fixed or back, so it is Class F.
     */
    private void gradeOmniConversion() {
        boolean wasOmni = oldUnit.getEntity().isOmni();
        if (wasOmni == newEntity.isOmni()) {
            return;
        }
        LOGGER.debug("[Refit] {} converts {} an Omni unit: Class F", oldUnit.getName(), wasOmni ? "from" : "to");
        classGrader.gradeOmniConversion();
    }

    /**
     * An Omni reconfiguration only swaps pod-mounted equipment: the refit neither removes nor adds the unit's fixed
     * parts (engine, gyro, structure, actuators, fixed weapons). Those parts must stay on the unit when its part list is
     * rebuilt from the refit.
     *
     * @param oldEntity the unit's entity before the refit
     *
     * @return the unit's parts the refit does not touch, or an empty list when this is not an Omni reconfiguration
     */
    private List<Part> getFixedPartsKeptByOmniRefit(Entity oldEntity) {
        boolean isOmniRefit = oldEntity.isOmni() && newEntity.isOmni();
        if (!isOmniRefit) {
            return List.of();
        }
        Set<Part> partsTheRefitHandles = Collections.newSetFromMap(new IdentityHashMap<>());
        partsTheRefitHandles.addAll(oldUnitParts);
        partsTheRefitHandles.addAll(newUnitParts);
        List<Part> fixedParts = new ArrayList<>();
        for (Part part : oldUnit.getParts()) {
            if (!partsTheRefitHandles.contains(part)) {
                fixedParts.add(part);
            }
        }
        LOGGER.debug("[Refit] Omni reconfiguration of {} keeps {} fixed parts", oldUnit.getName(), fixedParts.size());
        return fixedParts;
    }

    /**
     * Designs may differ in their lower arm and hand actuators, as Omni configurations often do. The refit matches an
     * actuator by type, not by arm, so an actuator the unit keeps may sit in an arm that no longer has one. Such an
     * actuator is released (given no location), so that {@link #assignArmActuators()} can move it to an arm that now
     * needs one.
     *
     * @param partsTheUnitKeeps the parts the unit carries into the new design
     *
     * @return the actuators released from their arms
     */
    private List<MekActuator> releaseArmActuatorsTheNewDesignLacks(List<Part> partsTheUnitKeeps) {
        List<MekActuator> releasedArmActuators = new ArrayList<>();
        if (!(newEntity instanceof Mek newMek)) {
            return releasedArmActuators;
        }
        for (Part part : partsTheUnitKeeps) {
            if (!(part instanceof MekActuator actuator)) {
                continue;
            }
            boolean isArmActuator = (actuator.getType() == Mek.ACTUATOR_LOWER_ARM)
                  || (actuator.getType() == Mek.ACTUATOR_HAND);
            if (isArmActuator && !newMek.hasSystem(actuator.getType(), actuator.getLocation())) {
                LOGGER.debug("[Refit] {}: releasing {} from location {}", oldUnit.getName(), actuator.getName(),
                      actuator.getLocation());
                actuator.setLocation(Entity.LOC_NONE);
                releasedArmActuators.add(actuator);
            }
        }
        return releasedArmActuators;
    }

    /**
     * Returns released arm actuators that no arm of the new configuration needed to the warehouse as spares.
     *
     * @param releasedArmActuators the actuators released by {@link #releaseArmActuatorsTheNewDesignLacks}
     */
    private void returnUnplacedArmActuators(List<MekActuator> releasedArmActuators) {
        for (MekActuator actuator : releasedArmActuators) {
            if (actuator.getLocation() != Entity.LOC_NONE) {
                continue;
            }
            LOGGER.debug("[Refit] {}: {} is not needed by the new configuration and becomes a spare",
                  oldUnit.getName(), actuator.getName());
            oldUnit.removePart(actuator);
            actuator.setUnit(null);
            getCampaign().getQuartermaster().addPart(actuator, 0, false);
        }
    }

    /**
     * Plans the heat sinks a spacecraft refit adds to, or takes out of, the ship's cooling system. The ship keeps the
     * cooling system itself. Heat sinks built into the engine are never removed or bought; on a change of heat sink
     * type every other heat sink is replaced, and otherwise only the difference is.
     *
     * @param newCoolingSystem the new design's cooling system
     * @param oldTotalSinks    the ship's heat sinks before the refit
     * @param oldSinkType      the ship's heat sink type before the refit
     */
    private void planSpacecraftHeatSinks(SpacecraftCoolingSystem newCoolingSystem, int oldTotalSinks,
          int oldSinkType) {
        int newSinkType = newCoolingSystem.getSinkType();
        int oldRemovableSinks = Math.max(0, oldTotalSinks - weightFreeSpacecraftHeatSinks(oldUnit.getEntity()));
        int newRemovableSinks = Math.max(0,
              newCoolingSystem.getTotalSinks() - weightFreeSpacecraftHeatSinks(newEntity));
        boolean isTypeChanging = newSinkType != oldSinkType;
        int sinksToBuy = isTypeChanging ? newRemovableSinks : Math.max(0, newRemovableSinks - oldRemovableSinks);
        int sinksToReturn = isTypeChanging ? oldRemovableSinks : Math.max(0, oldRemovableSinks - newRemovableSinks);

        for (int sink = 0; sink < sinksToBuy; sink++) {
            shoppingList.add(new MissingAeroHeatSink(0, newSinkType, false, campaign));
        }
        cost = cost.plus(new AeroHeatSink(0, newSinkType, false, campaign).getPurchaseCost().multipliedBy(sinksToBuy));
        for (int sink = 0; sink < sinksToReturn; sink++) {
            oldIntegratedHeatSinks.add(new AeroHeatSink(0, oldSinkType, false, campaign));
        }
        // 60 minutes for each 50 heat sinks installed, or part of 50 (SO errata)
        time += WORK_HOUR * (int) Math.ceil(sinksToBuy / 50.0);
        LOGGER.debug("[Refit] {}: cooling system buys {} heat sinks and returns {}", oldUnit.getName(), sinksToBuy,
              sinksToReturn);
    }

    /**
     * @return the heat sinks built into a spacecraft's engine, which can be neither removed nor replaced
     */
    private static int weightFreeSpacecraftHeatSinks(Entity entity) {
        if (entity instanceof Jumpship jumpship) {
            return TestAdvancedAerospace.weightFreeHeatSinks(jumpship);
        } else if (entity instanceof SmallCraft smallCraft) {
            return TestSmallCraft.weightFreeHeatSinks(smallCraft);
        }
        return 0;
    }

    /**
     * @return the heat sink type a spacecraft's cooling system holds, the same rule the unit uses to create it
     */
    private static int spacecraftHeatSinkType(Entity entity) {
        int sinkType = ((Aero) entity).getHeatType();
        if ((sinkType == Aero.HEAT_DOUBLE) && entity.isClan()) {
            return AeroHeatSink.CLAN_HEAT_DOUBLE;
        }
        return sinkType;
    }

    /**
     * @return the unit's spacecraft cooling system, or {@code null} if it has none
     */
    private static @Nullable SpacecraftCoolingSystem findCoolingSystem(Unit unit) {
        for (Part part : unit.getParts()) {
            if (part instanceof SpacecraftCoolingSystem coolingSystem) {
                return coolingSystem;
            }
        }
        return null;
    }

    /**
     * @return each trooper's suit on the unit, intact or destroyed, by trooper location
     */
    private static Map<Integer, Part> getBattleArmorSuitsByTrooper(Unit unit) {
        Map<Integer, Part> suitsByTrooper = new HashMap<>();
        for (Part part : unit.getParts()) {
            if ((part instanceof BattleArmorSuit) || (part instanceof MissingBattleArmorSuit)) {
                suitsByTrooper.put(part.getLocation(), part);
            }
        }
        return suitsByTrooper;
    }

    /**
     * A battle armor refit alters each trooper's existing suit rather than replacing it: a suit keeps its quality, and
     * a destroyed suit stays destroyed. Only the suit's design changes.
     *
     * @param newBattleArmor    the new design, already on the unit
     * @param oldSuitsByTrooper each trooper's suit before the refit, or the suit bought for a trooper the squad adds
     *
     * @return one suit, or destroyed-suit placeholder, per trooper of the new design
     */
    private List<Part> createSuitsForNewDesign(BattleArmor newBattleArmor, Map<Integer, Part> oldSuitsByTrooper) {
        List<Part> suits = new ArrayList<>();
        for (int trooper = BattleArmor.LOC_TROOPER_1; trooper < newBattleArmor.locations(); trooper++) {
            BattleArmorSuit suit = new BattleArmorSuit(newBattleArmor, trooper, getCampaign());
            Part oldSuit = oldSuitsByTrooper.get(trooper);
            if (oldSuit instanceof MissingBattleArmorSuit) {
                newBattleArmor.setInternal(IArmorState.ARMOR_DESTROYED, trooper);
                MissingPart destroyedSuit = suit.getMissingPart();
                destroyedSuit.setUnit(oldUnit);
                getCampaign().getQuartermaster().addPart(destroyedSuit, 0, false);
                suits.add(destroyedSuit);
                continue;
            }
            if (oldSuit != null) {
                suit.setQuality(oldSuit.getQuality());
                suit.setBrandNew(oldSuit.isBrandNew());
            }
            suit.setUnit(oldUnit);
            suits.add(suit);
        }
        LOGGER.debug("[Refit] {}: {} troopers carried into the new suit design", oldUnit.getName(), suits.size());
        return suits;
    }

    /**
     * Gives each trooper the squad adds one of the suits bought for this refit, so the new trooper's suit takes the
     * bought suit's quality. The bought suits themselves are removed with the rest of the refit's suits.
     *
     * @param newBattleArmor the new design
     * @param suitsByTrooper each trooper's suit before the refit; the bought suits are added for the new troopers
     */
    private void assignBoughtSuitsToNewTroopers(BattleArmor newBattleArmor, Map<Integer, Part> suitsByTrooper) {
        List<Part> boughtSuits = new ArrayList<>();
        for (Part part : newUnitParts) {
            if ((part instanceof BattleArmorSuit) && (part.getUnit() == null)) {
                boughtSuits.add(part);
            }
        }
        int newTroopers = 0;
        for (int trooper = BattleArmor.LOC_TROOPER_1; trooper < newBattleArmor.locations(); trooper++) {
            if (suitsByTrooper.containsKey(trooper)) {
                continue;
            }
            newTroopers++;
            if (!boughtSuits.isEmpty()) {
                suitsByTrooper.put(trooper, boughtSuits.removeFirst());
            }
        }
        if (newTroopers > 0) {
            LOGGER.debug("[Refit] {}: {} troopers added to the squad, {} bought suits left over", oldUnit.getName(),
                  newTroopers, boughtSuits.size());
        }
    }

    /**
     * Actually transform the old unit into the new one, and do all the cleanup that that entails
     */
    private void complete() {
        oldUnit.setRefit(null);
        Entity oldEntity = oldUnit.getEntity();
        List<Part> fixedPartsToKeep = getFixedPartsKeptByOmniRefit(oldEntity);
        List<Part> partsTheUnitKeeps = new ArrayList<>(fixedPartsToKeep);
        partsTheUnitKeeps.addAll(newUnitParts);
        List<MekActuator> releasedArmActuators = releaseArmActuatorsTheNewDesignLacks(partsTheUnitKeeps);
        Map<Integer, Part> oldSuitsByTrooper = getBattleArmorSuitsByTrooper(oldUnit);
        SpacecraftCoolingSystem keptCoolingSystem = findCoolingSystem(oldUnit);
        // add old parts to the warehouse
        for (Part part : oldUnitParts) {
            part.setUnit(null);

            if (part instanceof TransportBayPart) {
                part.removeAllChildParts();
            }

            if (part instanceof MekLocation) {
                int loc = ((MekLocation) part).getLoc();
                // Don't add center locations or limbs with a bad hip or shoulder to warehouse
                if ((loc == Mek.LOC_CENTER_TORSO) ||
                          (oldEntity.getDamagedCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.ACTUATOR_HIP, loc) > 0) ||
                          (oldEntity.getDamagedCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.ACTUATOR_SHOULDER, loc) >
                                 0)) {
                    part.setUnit(null);
                    getWarehouse().removePart(part);
                }

            } else if ((part instanceof StructuralIntegrity) ||
                             (part instanceof BattleArmorSuit) ||
                             (part instanceof TransportBayPart) ||
                             ((part instanceof EquipmentPart) &&
                                    (((EquipmentPart) part).getType() instanceof InfantryAttack))) {
                // SI Should never be "kept" for the Warehouse
                // We also don't want to generate new BA suits that have been replaced
                // or allow legacy InfantryAttack BA parts to show up in the warehouse.
                getWarehouse().removePart(part);

            } else if (part instanceof Armor armor) {
                // let's just re-use this armor part
                if (!sameArmorType) {
                    // give the amount back to the warehouse since we are switching types
                    armor.changeAmountAvailable(Armor.toWarehousePoints(oldEntity, armor.getAmount()));
                    if (null != newArmorSupplies) {
                        armor.changeType(newArmorSupplies.getType(), newArmorSupplies.isClanTechBase());
                    }
                }
                // Removing vehicle turrets or changing BA squad size can reduce the number of armor locations.
                if (part.getLocation() < newEntity.locations()) {
                    newUnitParts.add(part);
                } else {
                    getWarehouse().removePart(part);
                }

            } else if (part instanceof MissingPart) {
                // Don't add missing or destroyed parts to warehouse
                getWarehouse().removePart(part);

            } else if (part instanceof LargeCraftAmmoBin largeCraftAmmoBin) {
                // A spacecraft ammo bin is bay capacity, not a part that can be kept as a spare
                largeCraftAmmoBin.unload();
                getWarehouse().removePart(part);

            } else if (part instanceof AmmoBin ammoBin) {
                // An empty bin is not kept as a spare, the same as when a bin is removed by hand
                ammoBin.unload();
                getWarehouse().removePart(part);

            } else {
                // Stacks only with a spare that matches it, used or brand new
                Part spare = getWarehouse().checkForExistingSparePart(part, true);
                if (spare != null) {
                    spare.changeQuantity(1);
                    getWarehouse().removePart(part);
                }
            }
        }

        // Unload any large craft ammo bins to ensure ammo isn't lost
        // when we're changing the amount but not the type of ammo
        for (Part part : largeCraftBinsToChange) {
            boolean isKeptByTheShip = newUnitParts.contains(part);
            if ((part instanceof AmmoBin ammoBin) && !isKeptByTheShip) {
                ammoBin.unload();
            }
        }
        // add leftover untracked heat sinks to the warehouse
        for (Part part : oldIntegratedHeatSinks) {
            campaign.getQuartermaster().addPart(part, 0, false);
        }

        // capture the model names before we swap entities so we can log the refit against the unit
        final String oldModelName = oldEntity.getShortName();
        final String newModelName = newEntity.getShortName();

        // don't forget to switch entities!
        // ----------------- from here on oldUnit refers to the new entity -------------------------
        newEntity.setCamouflage(oldEntity.getCamouflage());
        oldUnit.setEntity(newEntity);

        UnitLogger.refit(oldUnit, getCampaign().getLocalDate(), oldModelName, newModelName);

        // set up new parts, starting with any fixed parts an Omni reconfiguration leaves in place
        ArrayList<Part> newParts = new ArrayList<>(fixedPartsToKeep);
        if (keptCoolingSystem != null) {
            newParts.add(keptCoolingSystem);
        }
        // Each trooper's suit becomes a suit of the new design, keeping its quality or staying destroyed. A trooper the
        // squad adds wears a suit bought for this refit.
        if (newEntity instanceof BattleArmor newBattleArmor) {
            Map<Integer, Part> suitsByTrooper = new HashMap<>(oldSuitsByTrooper);
            assignBoughtSuitsToNewTroopers(newBattleArmor, suitsByTrooper);
            newParts.addAll(createSuitsForNewDesign(newBattleArmor, suitsByTrooper));
        }

        int expectedHeatSinkParts = 0;
        if (isAerospaceFighter(newEntity)) {
            // Only aerospace fighters are expected to have heat sink parts (Meks handled separately). SmallCraft,
            // DropShip, JumpShip, WarShip, and SpaceStation use SpacecraftCoolingSystem instead
            expectedHeatSinkParts = ((Aero) newEntity).getHeatSinks() -
                                          ((Aero) newEntity).getPodHeatSinks() -
                                          untrackedHeatSinkCount(newEntity);
        }
        Set<AmmoBin> keptAmmoBins = new HashSet<>();
        for (Part part : newUnitParts) {
            if ((part instanceof BattleArmorSuit) || (part instanceof MissingBattleArmorSuit)) {
                // Replaced by the suits built for the new design above
                getWarehouse().removePart(part);
                continue;
            }
            if ((part instanceof AmmoBin keptAmmoBin) && (part.getUnit() == oldUnit)) {
                keptAmmoBins.add(keptAmmoBin);
            }
            if ((!replacingLocations) && (part instanceof MekLocation)) {
                // Preserve any hip or shoulder damage
                int loc = ((MekLocation) part).getLoc();
                if ((oldEntity.getDamagedCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.ACTUATOR_HIP, loc) > 0) ||
                          (oldEntity.getDamagedCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.ACTUATOR_SHOULDER, loc) >
                                 0)) {
                    // Apply damage to hip or shoulder at slot 0
                    newEntity.getCritical(loc, 0).setDestroyed(true);
                }
            }

            if ((part instanceof HeatSink) && (newEntity instanceof Tank)) {
                // Unit should not have heat sink parts
                // Remove heat sink parts added for supply chain tracking purposes
                getWarehouse().removePart(part);
                continue;

            } else if ((part instanceof AeroHeatSink) && (newEntity instanceof Aero) && !part.isOmniPodded()) {
                if (expectedHeatSinkParts > 0) {
                    expectedHeatSinkParts--;
                } else {
                    // Unit has too many heat sink parts
                    // Remove heat sink parts added for supply chain tracking purposes
                    getWarehouse().removePart(part);
                    continue;
                }

            } else if (part instanceof AmmoStorage ammoStorage) {
                // Ammo set aside for the new bins goes back into stock, where the new bins load it from below. Ammo
                // the refit still had to buy was never obtained, so there is nothing to put back.
                if (isHeldByCampaign(ammoStorage)) {
                    getCampaign().getQuartermaster()
                          .addAmmo(getCampaign().getQuartermaster().getWarehouseOf(oldUnit), ammoStorage.getType(),
                                ammoStorage.getShots());
                    getWarehouse().removePart(part);
                } else {
                    LOGGER.debug("[Refit] {}: {} shots of {} were never bought and are not loaded", getDesc(),
                          ammoStorage.getShots(), ammoStorage.getType().getName());
                }
                continue;
            }
            part.setUnit(oldUnit);
            part.setRefitUnit(null);
            newParts.add(part);
            if (part instanceof Armor armor) {
                keepDamageOnUnchangedArmor(armor);
                // get amounts correct for armor
                part.updateConditionFromEntity(false);
            }
        }
        oldUnit.setParts(newParts);

        // WeaverThree - Watford's tool
        final EquipmentUnscrambler unscrambler = EquipmentUnscrambler.create(oldUnit);
        final EquipmentUnscramblerResult result = unscrambler.unscramble();
        if (!result.succeeded()) {
            LOGGER.warn(result.getMessage());
        }

        changeAmmoBinMunitions(oldUnit);

        assignArmActuators();
        returnUnplacedArmActuators(releasedArmActuators);
        assignBayParts();

        if (newEntity instanceof Mek) {
            // Now that Mek part locations have been set
            // Remove heat sink parts added for supply chain tracking purposes
            for (final Iterator<Part> partsIter = oldUnit.getParts().iterator(); partsIter.hasNext(); ) {
                final Part part = partsIter.next();
                if ((part instanceof HeatSink) && (part.getLocation() == Entity.LOC_NONE)) {
                    getWarehouse().removePart(part);
                    partsIter.remove();
                }
            }
        }

        for (Part part : newParts) {
            // CAW: after a refit some parts ended up NOT having a Campaign attached,
            // see https://github.com/MegaMek/mekhq/issues/2703
            part.setCampaign(getCampaign());

            if ((part instanceof AmmoBin ammoBin) && !keptAmmoBins.contains(ammoBin)) {
                // A bin the unit kept holds on to its ammo; only the bins this refit added are loaded, from stock.
                // All large craft ammo got unloaded into the warehouse earlier, though the part IDs have now changed
                // . Consider all LC ammo bins empty and load them back up.
                if (ammoBin instanceof LargeCraftAmmoBin largeCraftAmmoBin) {
                    largeCraftAmmoBin.setShotsNeeded(largeCraftAmmoBin.getFullShots());
                }

                ammoBin.loadBin();
            }
        }

        if (null != newArmorSupplies) {
            getWarehouse().removePart(newArmorSupplies);
        }
        // in some cases we may have had more armor on the original unit, and so we may add more back then we received

        // FIXME: This doesn't deal properly with patchwork armor.
        if (sameArmorType && armorNeeded < 0) {
            Armor armor = getSurplusArmor();
            armor.changeAmountAvailable(armor.getAmount());
        }

        if (keptCoolingSystem != null) {
            // The kept cooling system now holds the new design's heat sinks
            keptCoolingSystem.setSinkType(spacecraftHeatSinkType(newEntity));
            keptCoolingSystem.updateConditionFromEntity(false);
        }
        RefitSpacecraftSystems.refreshKeptSystems(oldUnit);

        for (Part part : oldUnit.getParts()) {
            part.updateConditionFromPart();
        }

        oldUnit.getEntity().setExternalIdAsString(oldUnit.getId().toString());
        getCampaign().clearGameData(oldUnit.getEntity());
        getCampaign().reloadGameEntities();
        C3Util.copyC3Networks(oldEntity, oldUnit.getEntity());

        // Bay capacities might have changed - reset them
        oldUnit.clearAllTransportSpace();
        oldUnit.initializeAllTransportSpace();
        campaign.updateTransportInTransports(oldUnit);

        // Validate crew
        List<String> reports = oldUnit.checkForOverCrewing();
        for (String report : reports) {
            campaign.addReport(PERSONNEL, report);
        }
        oldUnit.resetPilotAndEntity();
        addPartsForNewLocations();
        lowerQualityForTheWorkDone();

        if (isRefurbishing) {
            for (Part part : oldUnit.getParts()) {
                part.improveQuality();
            }
        }
        MekHQ.triggerEvent(new UnitRefitEvent(oldUnit));
    }

    /**
     * @return the armor left over when the new design carries less armor of the same type, with the new design's armor
     *       type and tech base
     */
    private Armor getSurplusArmor() {
        Armor armor;
        Entity en = oldUnit.getEntity();
        boolean isClanArmor = en.isClanArmor(en.firstArmorIndex());
        if (SVArmor.usesBarArmor(en, en.firstArmorIndex())) {
            armor = new SVArmor(en.getBARRating(en.firstArmorIndex()),
                  en.getArmorTechRating(),
                  -armorNeeded,
                  Entity.LOC_NONE,
                  getCampaign());
        } else {
            armor = new Armor(0,
                  en.getArmorType(en.firstArmorIndex()),
                  -1 * armorNeeded,
                  -1,
                  false,
                  isClanArmor,
                  getCampaign());
        }
        armor.setUnit(oldUnit);
        return armor;
    }

    /**
     * A refit kit carries the armor the refit needs. It goes straight into this refit's own armor supplies, which are
     * reserved for the refit, so no repair can use it first, and {@link #partsInTransit()} waits for it to arrive.
     *
     * @param transitDays how long the kit takes to arrive
     */
    private void addKitArmor(int transitDays) {
        int kitArmorPoints = armorNeeded - newArmorSupplies.getAmount();
        if (kitArmorPoints <= 0) {
            return;
        }
        newArmorSupplies.setAmount(armorNeeded);
        newArmorSupplies.setAmountNeeded(0);
        if (newArmorSupplies.getId() <= 0) {
            getCampaign().getQuartermaster().addPart(newArmorSupplies, transitDays, false);
        } else {
            newArmorSupplies.setDaysToArrival(transitDays);
        }
        LOGGER.debug("[Refit] {}: the kit brings {} points of {}, reserved for the refit, arriving in {} days",
              oldUnit.getName(), kitArmorPoints, newArmorSupplies.getName(), transitDays);
    }

    /**
     * Armor on a location whose total the refit does not change is carried over as it is, damage included; only
     * locations the refit changes get new armor. The unit's new design is loaded at full armor, so its value for such
     * a location is set back to what the armor part holds before the part reads it.
     *
     * @param armor an armor part the refitted unit keeps
     */
    private void keepDamageOnUnchangedArmor(Armor armor) {
        Entity entity = oldUnit.getEntity();
        int location = armor.getLocation();
        boolean isRear = armor.isRearMounted();
        boolean isUnchangedLocation = armor.getTotalAmount() == entity.getOArmor(location, isRear);
        if (isUnchangedLocation && (armor.getAmount() < armor.getTotalAmount())) {
            entity.setArmor(armor.getAmount(), location, isRear);
            LOGGER.debug("[Refit] {}: {} keeps its damage, {} of {} armor points", oldUnit.getName(),
                  entity.getLocationAbbr(location), armor.getAmount(), armor.getTotalAmount());
        }
    }

    /**
     * A location the new design adds, such as a vehicle's new turret, has no armor or structure parts yet. The unit
     * creates them the same way it does when a campaign is loaded.
     */
    private void addPartsForNewLocations() {
        int partsBefore = oldUnit.getParts().size();
        oldUnit.initializeParts(true);
        int partsAdded = oldUnit.getParts().size() - partsBefore;
        if (partsAdded > 0) {
            LOGGER.debug("[Refit] {}: added {} parts for locations the new design adds", oldUnit.getName(),
                  partsAdded);
        }
    }

    /**
     * One face of armor on a unit: a location, and whether it is the rear armor there.
     *
     * @param location the location
     * @param isRear   {@code true} for rear armor
     */
    private record ArmorFace(int location, boolean isRear) {}

    /**
     * Deal with ammo bin changing munition type during a refit
     *
     * @param unit - the unit to check
     */
    private void changeAmmoBinMunitions(final Unit unit) {
        for (final Part part : unit.getParts()) {
            if (part instanceof AmmoBin ammoBin) {
                final Mounted<?> mounted = unit.getEntity().getEquipment(ammoBin.getEquipmentNum());
                if ((mounted != null) &&
                          (mounted.getType() instanceof AmmoType) &&
                          !ammoBin.getType().equals(mounted.getType()) &&
                          ammoBin.canChangeMunitions((AmmoType) mounted.getType())) {
                    // AmmoBin changed munition type during a refit
                    ammoBin.updateConditionFromPart();
                    // Unload bin before munition change
                    ammoBin.unload();
                    ammoBin.changeMunition((AmmoType) mounted.getType());
                }
            }
        }
    }

    /**
     * Uses the unit already saved under the new design's name instead of saving a copy. The player picked a name that
     * is taken, and {@link RefitDesignMatch} found the saved unit to be this same design. A saved custom unit is listed
     * among the campaign's customs, so the campaign file keeps its design as it would for a newly saved one.
     *
     * <p>A refitted unit is a new design, so it never keeps the unit file identity of the design it was refitted
     * from. It takes the saved design's identity, so a campaign reload finds that exact file, or a fresh one if the
     * saved file has none yet.</p>
     *
     * @param savedDesign the summary of the unit saved under the new design's name
     */
    public void useSavedDesign(MekSummary savedDesign) {
        isSavingFile = false;
        String savedUnitFileUUID = savedDesign.getUnitFileUUID();
        if (StringUtility.isNullOrBlank(savedUnitFileUUID)) {
            newEntity.regenerateUnitFileUUID();
        } else {
            newEntity.setUnitFileUUID(savedUnitFileUUID);
        }
        if (!savedDesign.isCanon()) {
            getCampaign().addCustom(newEntity.getShortNameRaw());
        }
        LOGGER.info("[Refit] {} uses the design saved in {} instead of saving a copy", newEntity.getShortNameRaw(),
              savedDesign.getSourceFile());
    }

    /**
     * @return {@code true} if beginning this refit writes the new design to a unit file, so the player should be asked
     *       where to put it
     */
    public boolean isSavingNewDesign() {
        return customJob && isSavingFile;
    }

    /**
     * Sets the file the new design is written to when the refit begins.
     *
     * @param designFile the file the player chose, or {@code null} to use the default customs folder
     */
    public void setDesignFile(@Nullable File designFile) {
        this.designFile = designFile;
    }

    /**
     * Writes the configuration for the new side of the refit to a .mtf or .blk file. The file is the one the player
     * chose, or, when none was chosen, a file in the customs directory.
     *
     * @throws IOException            if the file cannot be written, such as when a file with that name already exists;
     *                                its message is shown to the player
     * @throws EntityLoadingException if the written file cannot be read back
     */
    public void saveCustomization() throws EntityLoadingException, IOException {
        UnitUtil.compactCriticalSlots(newEntity);

        String unitName = newEntity.getShortNameRaw();
        // A refit can be given any name, but the file needs one that is legal on every platform
        String fileName = MegaMekLabFileSaver.sanitizeFilename(unitName);
        String fileNameCampaign;
        if (designFile != null) {
            // The new design is read back from the unit list below, so a folder the list never reads would leave the
            // refit without its design (#11303). Refused before anything is written.
            if (!MekSummaryCache.isInUnitListFolder(designFile)) {
                LOGGER.warn("[Refit] {}: not saving the new design to {}, a folder the unit list does not read",
                      unitName, designFile);
                throw new IOException(RefitDesignFolder.describeRefitRefused(designFile));
            }
            // The player picked this file and was asked before an existing one was replaced
            fileNameCampaign = designFile.getPath();
        } else {
            String sCustomsDir = String.join(File.separator, "data", "mekfiles", "customs"); // TODO : Remove inline
            // file path
            String sCustomsDirCampaign = sCustomsDir + File.separator + getCampaign().getPlayerForce().getName();
            File customsDir = new File(sCustomsDir);
            if (!customsDir.exists() && !customsDir.mkdir()) {
                throw new IOException("Failed to create the customs folder " + sCustomsDir +
                                            ", and therefore cannot save the unit.");
            }
            File customsDirCampaign = new File(sCustomsDirCampaign);
            if (!customsDirCampaign.exists() && !customsDirCampaign.mkdir()) {
                throw new IOException("Failed to create the campaign customs folder " + sCustomsDirCampaign +
                                            ", and therefore cannot save the unit.");
            }

            String fileExtension = newEntity instanceof Mek ? ".mtf" : ".blk";
            String fileOutName = sCustomsDir + File.separator + fileName + fileExtension;
            fileNameCampaign = sCustomsDirCampaign + File.separator + fileName + fileExtension;

            // if this file already exists then don't overwrite it, or we might break another unit
            if ((new File(fileOutName)).exists() || (new File(fileNameCampaign)).exists()) {
                throw new IOException("A file already exists with the custom name " +
                                            fileNameCampaign +
                                            ". Please choose a different name. (Unit name and/or model)");
            }
        }

        assignCustomUnitFileIdentity(newEntity);

        try {
            if (newEntity instanceof Mek) {
                try (FileOutputStream out = new FileOutputStream(fileNameCampaign);
                      PrintStream p = new PrintStream(out)) {
                    p.println(((Mek) newEntity).getMtf());

                    if (p.checkError()) {
                        throw new IOException("Could not write " + fileNameCampaign);
                    }
                }

            } else {
                BLKFile.encode(fileNameCampaign, newEntity);
            }
        } catch (IOException | EntitySavingException | RuntimeException ex) {
            LOGGER.error(ex, "Could not save refit entity {} to {}", unitName, fileNameCampaign);
            deleteBadRefitFile(fileNameCampaign);
            throw new IOException("Could not save " + unitName + " to " + fileNameCampaign + ": " + ex.getMessage(),
                  ex);
        }

        getCampaign().addCustom(unitName);
        MekSummaryCache.refreshUnitData(false);

        try {
            MekSummary summary = Utilities.retrieveUnit(newEntity.getShortNameRaw());

            newEntity = new MekFileParser(summary.getSourceFile(), summary.getEntryName()).getEntity();
            LOGGER.info("Saved {} to {}", unitName, summary.getSourceFile());
        } catch (EntityLoadingException | RuntimeException ex) {
            LOGGER.error(ex, "Could not read back refit entity {}", unitName);
            deleteBadRefitFile(fileNameCampaign);
            // Reload the mek cache since we had to delete the file
            MekSummaryCache.refreshUnitData(false);
            if (ex instanceof EntityLoadingException entityLoadingException) {
                throw entityLoadingException;
            }
            throw new EntityLoadingException("Could not read back " + unitName + ": " + ex.getMessage(), ex);
        }
    }

    /**
     * Removes a refit file that could not be written or read back, so it does not block the name or break the unit
     * cache.
     *
     * @param fileName the path of the bad file
     */
    private static void deleteBadRefitFile(String fileName) {
        try {
            if (Files.deleteIfExists(Path.of(fileName))) {
                LOGGER.warn("Deleted invalid refit file {}", fileName);
            }
        } catch (IOException | SecurityException ex) {
            LOGGER.warn(ex, "Could not clean up bad refit file {}", fileName);
        }
    }

    /**
     * Gives a customized refit design its own unit-file identity before it is written to the customs directory. The
     * design is edited from a copy of the source unit's file, so it still carries that file's UUID; writing it
     * unchanged would leave the custom and its source sharing a UUID, and UUID-first lookups would resolve to the
     * source design instead of the custom. The source design's UUID is recorded as the refit-from reference (or
     * cleared when the source file had no UUID), and a fresh UUID is generated for the custom.
     *
     * @param customEntity the refit design about to be saved as a custom unit file
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void assignCustomUnitFileIdentity(Entity customEntity) {
        customEntity.setRefitFromUUID(customEntity.getOriginalUnitFileUUID());
        customEntity.regenerateUnitFileUUID();
    }

    /**
     * Found in Campaign Operations under Refit Kits. Time is reduced by half is using one, no rounding.
     *
     * @return time multiplier for this refit's current class
     */
    private float getTimeMultiplier() {
        float timeMultiplier = switch (refitClass) {
            case NO_CHANGE -> 0.0f;
            case CLASS_A -> 2.0f;
            case CLASS_B -> 3.0f;
            case CLASS_C -> 5.0f;
            case CLASS_D -> 8.0f;
            case CLASS_E -> 9.0f;
            case CLASS_F -> 10.0f;
            default -> 1.0f;
        };

        if (!customJob) {
            timeMultiplier *= 0.5f;
        }

        return timeMultiplier;
    }

    /**
     * @return The entity we're refitting FROM
     */
    public Entity getOriginalEntity() {
        return oldUnit.getEntity();
    }

    /**
     * @return The entity that we're refitting TO.
     */
    public Entity getNewEntity() {
        return newEntity;
    }

    /**
     * @return The unit we're refitting FROM
     */
    public Unit getOriginalUnit() {
        return oldUnit;
    }

    /**
     * @return Have we failed a refit check? If so, the quality of the parts will decrease. unless it's a refurbishment,
     *       at least.
     */
    public boolean hasFailedCheck() {
        return failedCheck;
    }

    /**
     * We always need fixing until the refit is done
     */
    @Override
    public boolean needsFixing() {
        return true;
    }

    /**
     * @return The difficulty modifier for our refit class
     */
    @Override
    public int getDifficulty() {
        return switch (refitClass) {
            case NO_CHANGE -> 0;
            case CLASS_A -> 2;
            case CLASS_B, CLASS_C -> 3;
            case CLASS_D, CLASS_E -> 4;
            case CLASS_F -> 5;
            case CLASS_OMNI -> -2;
            default -> 1;
        };
        // Refit kit bonus added below in getAllMods
    }

    /**
     * @param tech - a Person whose attribute may modify this roll
     *
     * @return a TargetRoll describing all of our difficulty modifiers
     */
    @Override
    public TargetRoll getAllMods(Person tech) {
        TargetRoll mods = new TargetRoll(getDifficulty(), "difficulty");
        mods.append(oldUnit.getSiteMod());
        if (oldUnit.getEntity().hasQuirk("easy_maintain")) {
            mods.addModifier(-1, "easy to maintain");
        } else if (oldUnit.getEntity().hasQuirk("difficult_maintain")) {
            mods.addModifier(1, "difficult to maintain");
        }

        if (!customJob) {
            mods.addModifier(-2, "refit kit used");
        }

        if ((null != tech) && tech.getOptions().booleanOption(PersonnelOptions.TECH_ENGINEER)) {
            mods.addModifier(-2, "Engineer");
        }
        return mods;
    }

    /**
     * @return string describing our already-decided success
     */
    @Override
    public String succeed() {
        complete();
        if (isRefurbishing) {
            return messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                          .getFontColorPositiveHexColor(),
                  "Refurbishment of " + oldUnit.getEntity().getShortName() + " <b>is complete</b>.");
        } else {
            return messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                          .getFontColorPositiveHexColor(),
                  "The customization of " + oldUnit.getEntity().getShortName() + " <b>is complete</b>.");
        }
    }

    /**
     * @param rating - ignored
     *
     * @return string describing our already-decided failure
     */
    @Override
    public String fail(int rating) {
        timeSpent = 0;
        failedCheck = true;
        // Refurbishment doesn't get extra time like standard refits.
        if (isRefurbishing) {
            oldUnit.setRefit(null); // Failed roll results in lost time and money
            return messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                          .getFontColorNegativeHexColor(),
                  "Refurbishment of " + oldUnit.getEntity().getShortName() + " <b>was unsuccessful</b>");
        } else {
            return messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                          .getFontColorNegativeHexColor(),
                  "The customization of " +
                        oldUnit.getEntity().getShortName() +
                        " will take <b>" +
                        getTimeLeft() +
                        " additional minutes</b> to complete.");
        }
    }

    /**
     * Reset time spent on this refit to zero minutes.
     */
    @Override
    public void resetTimeSpent() {
        timeSpent = 0;
    }

    /**
     * @return Name of the refit item
     */
    @Override
    public String getPartName() {
        if (customJob) {
            return newEntity.getShortName() + " Customization";
        } else if (isRefurbishing) {
            return newEntity.getShortName() + " Refurbishment";
        } else {
            return newEntity.getShortName() + " Refit Kit";
        }
    }

    /**
     * @return Name of the refit item
     */
    @Override
    public String getAcquisitionName() {
        return getPartName();
    }

    /**
     * @return Name of the refit item
     */
    @Override
    public String getName() {
        return getPartName();
    }

    /**
     * Anyone can do a refit, even if it's a bad idea. The skill required doesn't change.
     *
     * @return EXP_GREEN
     */
    @Override
    public int getSkillMin() {
        return SkillType.EXP_GREEN;
    }

    /**
     * A refit has the same base and actual time
     *
     * @return minutes to complete refit
     */
    @Override
    public int getBaseTime() {
        return time;
    }

    /**
     * A refit has the same base and actual time
     *
     * @return minutes to complete refit
     */
    @Override
    public int getActualTime() {
        return time;
    }

    /**
     * @return how many minutes have already been spent on this refit
     */
    @Override
    public int getTimeSpent() {
        return timeSpent;
    }

    /**
     * @return how many minutes are left to go on this refit
     */
    @Override
    public int getTimeLeft() {
        return time - timeSpent;
    }

    /**
     * @param time - minutes to add to time spent on this refit
     */
    @Override
    public void addTimeSpent(int time) {
        timeSpent += time;
    }

    /**
     * @return tech Person assigned to this refit
     */
    @Override
    public @Nullable Person getTech() {
        return assignedTech;
    }

    /**
     * @param tech - tech Person to assign to this refit
     */
    @Override
    public void setTech(@Nullable Person tech) {
        assignedTech = tech;
    }

    /**
     * We don't do overtime
     *
     * @return false
     */
    @Override
    public boolean hasWorkedOvertime() {
        return false;
    }

    /**
     * We don't do overtime
     *
     * @param b - ignored
     */
    @Override
    public void setWorkedOvertime(boolean b) {

    }

    /**
     * We don't do short handedness
     */
    @Override
    public int getShorthandedMod() {
        return 0;
    }

    /**
     * We don't do short handedness
     */
    @Override
    public void setShorthandedMod(int i) {

    }

    /**
     * We don't do this
     *
     * @param checkForDestruction - ignored
     */
    @Override
    public void updateConditionFromEntity(boolean checkForDestruction) {

    }

    /**
     * We don't do this
     */
    @Override
    public void updateConditionFromPart() {

    }

    /**
     * We don't do this
     */
    @Override
    public void fix() {

    }

    /**
     * We don't do this
     *
     * @param salvage - ignored
     */
    @Override
    public void remove(boolean salvage) {

    }

    /**
     * There is no missing part version of a refit
     *
     * @return null
     */
    @Override
    public @Nullable MissingPart getMissingPart() {
        // not applicable
        return null;
    }

    /**
     * This should never come up for us
     *
     * @return a description string
     */
    @Override
    public String getDesc() {
        return newEntity.getModel() + " " + getDetails();
    }

    /**
     * Get the details for this item. Always includes repair details that don't exist here.
     *
     * @return Full details string
     */
    @Override
    public String getDetails() {
        return getDetails(true);
    }

    /**
     * Get the details for this item. Repair details optional but don't exist here.
     *
     * @param includeRepairDetails - ignored
     *
     * @return Full details string
     */
    @Override
    public String getDetails(boolean includeRepairDetails) {
        return "(" +
                     getRefitClassName() +
                     "/" +
                     getTimeLeftText() +
                     "/" +
                     getCost().toAmountAndSymbolString() +
                     ")";
    }

    /**
     * @return Always the unit we're refitting FROM
     */
    @Override
    public Unit getUnit() {
        return oldUnit;
    }

    /**
     * We don't do salvage
     *
     * @return false
     */
    @Override
    public boolean isSalvaging() {
        return false;
    }

    /**
     * Is there anything blocking the refit?
     *
     * @return String detailing blockers
     */
    @Override
    public @Nullable String checkFixable() {
        return errorStrings.length() == 0 ? null : errorStrings.toString();
    }

    /**
     * Dumps this object into XML for the save file
     *
     * @param pw     - output writer
     * @param indent - current indent level in the XML
     */
    @Override
    public void writeToXML(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "refit");
        pw.println(MHQXMLUtility.writeEntityToXmlString(newEntity, indent, getCampaign().getEntities()));
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "time", time);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "timeSpent", timeSpent);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "refitClass", refitClass);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "cost", cost);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "failedCheck", failedCheck);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "customJob", customJob);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "kitFound", kitFound);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "isRefurbishing", isRefurbishing);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "armorNeeded", armorNeeded);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "sameArmorType", sameArmorType);
        if (assignedTech != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "assignedTechId", assignedTech.getId());
        }
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "quantity", quantity);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "daysToWait", daysToWait);
        if (!oldUnitParts.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "oldUnitParts");
            for (final Part part : oldUnitParts) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "partUniqueId", part.getUniqueId());
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "oldUnitParts");
        }

        if (!newUnitParts.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "newUnitParts");
            for (final Part part : newUnitParts) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "partUniqueId", part.getUniqueId());
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "newUnitParts");
        }

        if (!oldIntegratedHeatSinks.isEmpty()) {
            // The heat sinks freed from the engine exist only on this refit until it completes, so write them in full
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "oldIntegratedHeatSinks");
            for (final Part part : oldIntegratedHeatSinks) {
                part.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "oldIntegratedHeatSinks");
        }

        if (!largeCraftBinsToChange.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "lcBinsToChange");
            for (Part part : largeCraftBinsToChange) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "partUniqueId", part.getUniqueId());
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "lcBinsToChange");
        }

        if (!shoppingList.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "shoppingList");
            for (final Part part : shoppingList) {
                part.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "shoppingList");
        }

        if (newArmorSupplies != null) {
            if (newArmorSupplies.getId() <= 0) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "newArmorSupplies");
                newArmorSupplies.writeToXML(pw, indent);
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "newArmorSupplies");
            } else {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "newArmorSuppliesUniqueId",
                      newArmorSupplies.getUniqueId());
            }
        }
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "refit");
    }

    public static @Nullable Refit generateInstanceFromXML(final Node wn, final Version version, final Campaign campaign,
          final Unit unit) {
        return generateInstanceFromXML(wn, version, campaign, unit, false);
    }

    /**
     * Recreates a refit from the save data
     *
     * @param wn         - our XML node
     * @param version    - save file version ?
     * @param campaign   - campaign we're loading into
     * @param unit       - unit this refit is attached to
     * @param isUnitTest {@code true} if this is triggered by a unit test. Bypasses MUL parsing to prevent NPE, as Unit
     *                   Tests do not have data access needed for this action.
     *
     * @return a brand-new Refit
     */
    public static @Nullable Refit generateInstanceFromXML(final Node wn, final Version version, final Campaign campaign,
          final Unit unit, boolean isUnitTest) {
        Refit retVal = new Refit();
        retVal.oldUnit = Objects.requireNonNull(unit);

        NodeList nl = wn.getChildNodes();

        try {
            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);

                if (wn2.getNodeName().equalsIgnoreCase("time")) {
                    retVal.time = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("refitClass")) {
                    retVal.refitClass = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("timeSpent")) {
                    retVal.timeSpent = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("quantity")) {
                    retVal.quantity = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("daysToWait")) {
                    retVal.daysToWait = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("cost")) {
                    retVal.cost = Money.fromXmlString(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("newArmorSuppliesUniqueId")) {
                    UUID armorSuppliesId = readPartIdentity(wn2.getTextContent().trim());
                    retVal.newArmorSupplies = (armorSuppliesId == null) ? null : new RefitArmorRef(armorSuppliesId);
                } else if (wn2.getNodeName().equalsIgnoreCase("newArmorSuppliesId")) {
                    retVal.newArmorSupplies = new RefitArmorRef(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("assignedTechId")) {
                    retVal.assignedTech = new RefitPersonRef(UUID.fromString(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("failedCheck")) {
                    retVal.failedCheck = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("customJob")) {
                    retVal.customJob = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("kitFound")) {
                    retVal.kitFound = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("isRefurbishing")) {
                    retVal.isRefurbishing = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("armorNeeded")) {
                    retVal.armorNeeded = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("sameArmorType")) {
                    retVal.sameArmorType = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("entity")) {
                    if (isUnitTest) {
                        continue;
                    }

                    retVal.newEntity = Objects.requireNonNull(MHQXMLUtility.parseSingleEntityMul((Element) wn2,
                          campaign));
                } else if (wn2.getNodeName().equalsIgnoreCase("oldUnitParts")) {
                    readPartLinks(wn2, retVal.oldUnitParts);
                } else if (wn2.getNodeName().equalsIgnoreCase("newUnitParts")) {
                    readPartLinks(wn2, retVal.newUnitParts);
                } else if (wn2.getNodeName().equalsIgnoreCase("lcBinsToChange")) {
                    readPartLinks(wn2, retVal.largeCraftBinsToChange);
                } else if (wn2.getNodeName().equalsIgnoreCase("shoppingList")) {
                    processShoppingListFromXML(retVal, wn2, retVal.oldUnit, version);
                } else if (wn2.getNodeName().equalsIgnoreCase("oldIntegratedHeatSinks")) {
                    processOldIntegratedHeatSinksFromXML(retVal, wn2, version);
                } else if (wn2.getNodeName().equalsIgnoreCase("newArmorSupplies")) {
                    processArmorSuppliesFromXML(retVal, wn2, version);
                }
            }
        } catch (Exception ex) {
            LOGGER.error("", ex);
            return null;
        }

        return retVal;
    }

    /**
     * Reads a saved list of the refit's parts: by identity, or by number in an older save.
     */
    private static void readPartLinks(Node listNode, Collection<Part> links) {
        NodeList linkNodes = listNode.getChildNodes();
        for (int index = 0; index < linkNodes.getLength(); index++) {
            Node linkNode = linkNodes.item(index);
            if (linkNode.getNodeName().equalsIgnoreCase("partUniqueId")) {
                UUID partId = readPartIdentity(linkNode.getTextContent().trim());
                if (partId != null) {
                    links.add(new RefitPartRef(partId));
                }
            } else if (linkNode.getNodeName().equalsIgnoreCase("pid")) {
                try {
                    links.add(new RefitPartRef(Integer.parseInt(linkNode.getTextContent().trim())));
                } catch (NumberFormatException exception) {
                    LOGGER.warn("[PartIdentity] A refit has an unreadable part number '{}'; the link is dropped",
                          linkNode.getTextContent());
                }
            }
        }
    }

    private static @Nullable UUID readPartIdentity(String partIdText) {
        try {
            return UUID.fromString(partIdText);
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("[PartIdentity] A refit has an unreadable part link '{}'; the link is dropped", partIdText);
            return null;
        }
    }

    /**
     * Reads back the heat sinks the refit frees from the engine, which go to the warehouse when the refit completes.
     */
    private static void processOldIntegratedHeatSinksFromXML(Refit refit, Node heatSinksNode, Version version) {
        NodeList childNodes = heatSinksNode.getChildNodes();
        for (int index = 0; index < childNodes.getLength(); index++) {
            Node childNode = childNodes.item(index);
            if ((childNode.getNodeType() != Node.ELEMENT_NODE) || !childNode.getNodeName().equalsIgnoreCase("part")) {
                continue;
            }
            Part heatSink = Part.generateInstanceFromXML(childNode, version);
            if (heatSink == null) {
                LOGGER.error("[Refit] Refit on unit {} has an unreadable freed heat sink", refit.oldUnit.getId());
                continue;
            }
            refit.oldIntegratedHeatSinks.add(heatSink);
        }
    }

    /**
     * @return the heat sinks this refit frees from the engine; they go to the warehouse when the refit completes
     */
    public List<Part> getOldIntegratedHeatSinks() {
        return Collections.unmodifiableList(oldIntegratedHeatSinks);
    }

    private static void processShoppingListFromXML(Refit retVal, Node wn, Unit u, Version version) {
        NodeList wList = wn.getChildNodes();

        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("part")) {
                LOGGER.error("Unknown node type not loaded in Part nodes: {}", wn2.getNodeName());
                continue;
            }

            Part p = Part.generateInstanceFromXML(wn2, version);
            if (p != null) {
                // The part goes back on the unit being refitted, whose old design would give it another weight. The
                // new design may not be read yet, so the saved weight is kept.
                double savedWeight = p.getTonnage();
                p.setUnit(u);
                if ((p instanceof MissingEquipmentPart missingEquipmentPart) && missingEquipmentPart.isWeightMatters()) {
                    missingEquipmentPart.setEquipTonnage(savedWeight);
                }
                retVal.shoppingList.add(p);
            } else {
                LOGGER.error((u != null) ?
                                   String.format("Unit %s has invalid parts in its refit shopping list", u.getId()) :
                                   "Invalid parts in shopping list");
            }
        }
    }

    private static void processArmorSuppliesFromXML(Refit retVal, Node wn, Version version) {
        NodeList wList = wn.getChildNodes();

        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("part")) {
                LOGGER.error("Unknown node type not loaded in Part nodes: {}", wn2.getNodeName());
                continue;
            }
            Part p = Part.generateInstanceFromXML(wn2, version);

            if (p instanceof Armor) {
                retVal.newArmorSupplies = (Armor) p;
                break;
            }
        }
    }

    /**
     * Used after loading from a save.
     */
    public void reCalc() {
        setCampaign(oldUnit.getCampaign());
        for (Part p : shoppingList) {
            p.setCampaign(oldUnit.getCampaign());
        }
        for (Part heatSink : oldIntegratedHeatSinks) {
            heatSink.setCampaign(oldUnit.getCampaign());
        }

        if (null != newArmorSupplies) {
            newArmorSupplies.setCampaign(oldUnit.getCampaign());
        }
    }

    /**
     * We are the new equipment
     */
    @Override
    public Part getNewEquipment() {
        return this;
    }

    /**
     * We don't use this
     */
    @Override
    public String getAcquisitionDesc() {
        return "This should never be seen (Refit.java)";
    }

    /**
     * We don't use this
     */
    @Override
    public String getAcquisitionDisplayName() {
        return null;
    }

    /**
     * We don't use this
     */
    @Override
    public String getAcquisitionExtraDesc() {
        return null;
    }

    /**
     * We don't use this
     */
    @Override
    public String getAcquisitionBonus() {
        return null;
    }

    /**
     * We don't use this
     */
    @Override
    public Part getAcquisitionPart() {
        return null;
    }

    /**
     * @return Cost of carrying otu the refit (mostly relevant for refurbishment)
     */
    @Override
    public Money getStickerPrice() {
        return cost;
    }

    /**
     * @return Cost of carrying otu the refit (mostly relevant for refurbishment)
     */
    @Override
    public Money getActualValue() {
        // This is a case that the price should already be adjusted for campaign options
        return getStickerPrice();
    }

    /**
     * @return Cost of carrying otu the refit (mostly relevant for refurbishment)
     */
    @Override
    public Money getBuyCost() {
        return getActualValue();
    }

    /**
     * @return the refit kit's cost, which already sums each part's purchase cost, so no acquisition multiplier is
     *       added on top
     */
    @Override
    public Money getPurchaseCost() {
        return getActualValue();
    }

    /**
     * Fixes up some special parts and clears the shopping list when we've found the refit kit
     *
     * @param transitDays - How long will it take to acquire kit
     */
    public void addRefitKitParts(int transitDays) {
        for (Part part : shoppingList) {
            if (part instanceof AmmoBin bin) {
                part.setRefitUnit(oldUnit);
                getCampaign().getQuartermaster().addPart(part, 0, false);
                newUnitParts.add(part);
                bin.setShotsNeeded(bin.getFullShots());
                bin.loadBin();
                if (bin.needsFixing()) {
                    getCampaign().getQuartermaster().addPart(bin.getNewPart(), transitDays, false);
                    bin.loadBin();
                }

            } else if (part instanceof MissingPart) {
                // Everything in a refit kit is bought new
                Part newPart = (Part) ((IAcquisitionWork) part).getNewEquipment();
                newPart.setRefitUnit(oldUnit);
                getCampaign().getQuartermaster().addPart(newPart, transitDays, true);
                newUnitParts.add(newPart);

            } else if (part instanceof AmmoStorage) {
                part.setUnit(null);
                part.setRefitUnit(oldUnit);
                campaign.getQuartermaster().addPart(part, transitDays, true);
            }
        }
        if (null != newArmorSupplies) {
            addKitArmor(transitDays);
        }
        shoppingList = new ArrayList<>();
        kitFound = true;
    }

    /**
     * You found the refit kit, now attempt to purchase it
     *
     * @param transitDays - how long it's going to take to get here
     *
     * @return string for report explaining how it went
     */
    @Override
    public String find(int transitDays, double valueMultiplier) {
        double planetaryMultiplier = PlanetaryCostReductions.getRepairAndRefitMultiplier(campaign);
        if (campaign.getQuartermaster().buyPart(this, valueMultiplier * planetaryMultiplier, transitDays)) {
            return messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                          .getFontColorPositiveHexColor(),
                  "<b> refit kit found.</b> Kit will arrive in " + transitDays + " days.");
        } else {
            return messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                          .getFontColorNegativeHexColor(),
                  "<b> You cannot afford this refit kit. Transaction cancelled</b>.");
        }
    }

    /**
     * You failed to find the kit
     *
     * @return string describing this
     */
    @Override
    public String failToFind() {
        return messageSurroundedBySpanWithColor(ReportingUtilities.getNegativeColor(),
              " <b>refit kit not found</b>.");
    }

    /**
     * Get acquisition difficulty based on hardest to find part in the kit
     *
     * @return TargetRoll describing modifiers to roll
     */
    @Override
    public TargetRoll getAllAcquisitionMods() {
        TargetRoll roll = new TargetRoll();
        AvailabilityValue avail = AvailabilityValue.A;
        int techBaseMod = 0;
        for (Part part : shoppingList) {
            techBaseMod = Math.max(techBaseMod, getTechBasePenalty(part.getTechBase()));
            avail = AvailabilityValue.fromIndex(Math.max(avail.getIndex(), part.getAvailability().getIndex()));
        }
        LOGGER.debug("[RefitKitAcquisition] {}: tech base penalty {} from {} parts to buy", getDesc(), techBaseMod,
              shoppingList.size());
        if (techBaseMod > 0) {
            roll.addModifier(techBaseMod, "tech limit");
        }
        int availabilityMod = Availability.getAvailabilityModifier(avail);
        roll.addModifier(availabilityMod, "availability (" + avail.getName() + ")");
        return roll;
    }

    /**
     * The Clan or Inner Sphere acquisition penalty one part of the kit would get if it were bought on its own. The kit
     * itself counts as either tech base, so the penalty has to come from each part. A part either tech base can use
     * takes the lower of the two penalties.
     *
     * @param partTechBase the tech base of the part being bought
     *
     * @return the penalty for that part, or 0 if none applies
     */
    private int getTechBasePenalty(TechBase partTechBase) {
        int clanPenalty = campaign.getCampaignOptions().get(CampaignOption.CLAN_ACQUISITION_PENALTY);
        int innerSpherePenalty = campaign.getCampaignOptions().get(CampaignOption.IS_ACQUISITION_PENALTY);
        return switch (partTechBase) {
            case CLAN -> clanPenalty;
            case IS -> innerSpherePenalty;
            case ALL -> Math.min(clanPenalty, innerSpherePenalty);
            case UNKNOWN -> 0;
        };
    }

    public @Nullable Armor getNewArmorSupplies() {
        return newArmorSupplies;
    }

    /**
     * We don't do this
     */
    @Override
    public void resetOvertime() {
    }

    /**
     * We don't do this
     */
    @Override
    public int getTechLevel() {
        return 0;
    }

    /**
     * Tech base is basically irrelevant for a refit kit
     */
    @Override
    public TechBase getTechBase() {
        return TechBase.ALL;
    }

    /**
     * We don't care what tech type it is, at least not here
     */
    @Override
    public boolean isRightTechType(String skillType) {
        return true;
    }

    /**
     * Suggest a new name for the unit being refit. Only works for infantry.
     */
    public void suggestNewName() {
        if (newEntity instanceof ConvInfantry infantry) {
            String chassis = getChassis(infantry);
            newEntity.setChassis(chassis);
            String model = "?";
            if (infantry.getSecondaryWeaponsPerSquad() > 1 && null != infantry.getSecondaryWeapon()) {
                model = "(" + infantry.getSecondaryWeapon().getInternalName() + ")";
            } else if (null != infantry.getPrimaryWeapon()) {
                model = "(" + infantry.getPrimaryWeapon().getInternalName() + ")";
            }
            newEntity.setModel(model);
        }
    }

    private static String getChassis(Infantry infantry) {
        String chassis = switch (infantry.getMovementMode()) {
            case INF_UMU -> "Scuba ";
            case INF_MOTORIZED -> "Motorized ";
            case INF_JUMP -> "Jump ";
            case HOVER -> "Mechanized Hover ";
            case WHEELED -> "Mechanized Wheeled ";
            case TRACKED -> "Mechanized Tracked ";
            default -> "Foot ";
        };

        if (infantry.isSquad()) {
            chassis += "Squad";
        } else {
            chassis += "Platoon";
        }
        return chassis;
    }

    /**
     * Moves the actuator Parts over from the old unit to the new unit, for BipedMeks
     */
    private void assignArmActuators() {
        if (!(oldUnit.getEntity() instanceof BipedMek m)) {
            return;
        }

        // we only need to worry about lower arm actuators and hands
        Part rightLowerArm = null;
        Part leftLowerArm = null;
        Part rightHand = null;
        Part leftHand = null;
        MekActuator missingHand1 = null;
        MekActuator missingHand2 = null;
        MekActuator missingArm1 = null;
        MekActuator missingArm2 = null;
        for (Part part : oldUnit.getParts()) {
            if (part instanceof MekActuator || part instanceof MissingMekActuator) {
                int type;
                if (part instanceof MekActuator) {
                    type = ((MekActuator) part).getType();
                } else {
                    type = ((MissingMekActuator) part).getType();
                }
                int loc = part.getLocation();

                if (type == Mek.ACTUATOR_LOWER_ARM) {
                    if (loc == Mek.LOC_RIGHT_ARM) {
                        rightLowerArm = part;
                    } else if (loc == Mek.LOC_LEFT_ARM) {
                        leftLowerArm = part;
                    } else if (null == missingArm1 && part instanceof MekActuator) {
                        missingArm1 = (MekActuator) part;
                    } else if (part instanceof MekActuator) {
                        missingArm2 = (MekActuator) part;
                    }
                } else if (type == Mek.ACTUATOR_HAND) {
                    if (loc == Mek.LOC_RIGHT_ARM) {
                        rightHand = part;
                    } else if (loc == Mek.LOC_LEFT_ARM) {
                        leftHand = part;
                    } else if (null == missingHand1 && part instanceof MekActuator) {
                        missingHand1 = (MekActuator) part;
                    } else if (part instanceof MekActuator) {
                        missingHand2 = (MekActuator) part;
                    }
                }
            }
        }

        // ok now check all the conditions, assign right hand stuff first
        if (null == rightHand && m.hasSystem(Mek.ACTUATOR_HAND, Mek.LOC_RIGHT_ARM)) {
            MekActuator part = missingHand1;
            if (null == part || part.getLocation() != Entity.LOC_NONE) {
                part = missingHand2;
            }
            if (null != part) {
                part.setLocation(Mek.LOC_RIGHT_ARM);
            }
        }

        if (null == leftHand && m.hasSystem(Mek.ACTUATOR_HAND, Mek.LOC_LEFT_ARM)) {
            MekActuator part = missingHand1;
            if (null == part || part.getLocation() != Entity.LOC_NONE) {
                part = missingHand2;
            }

            if (null != part) {
                part.setLocation(Mek.LOC_LEFT_ARM);
            }
        }

        if (null == rightLowerArm && m.hasSystem(Mek.ACTUATOR_LOWER_ARM, Mek.LOC_RIGHT_ARM)) {
            MekActuator part = missingArm1;
            if (null == part || part.getLocation() != Entity.LOC_NONE) {
                part = missingArm2;
            }

            if (null != part) {
                part.setLocation(Mek.LOC_RIGHT_ARM);
            }
        }
        if (null == leftLowerArm && m.hasSystem(Mek.ACTUATOR_LOWER_ARM, Mek.LOC_LEFT_ARM)) {
            MekActuator part = missingArm1;
            if (null == part || part.getLocation() != Entity.LOC_NONE) {
                part = missingArm2;
            }

            if (null != part) {
                part.setLocation(Mek.LOC_LEFT_ARM);
            }
        }
    }

    /**
     * Bay parts are always listed among the old unit's parts because completion rebuilds them, so they alone remove
     * nothing from the unit.
     *
     * @return {@code true} if the refit takes out any part other than a bay part
     */
    private boolean isRemovingPartsOtherThanBays() {
        for (Part oldPart : oldUnitParts) {
            if (!(oldPart instanceof TransportBayPart)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Adds the time and refit class of the work on cargo and transport bays that the bays' own parts do not cover.
     *
     * @see RefitBayWork
     */
    private void planBayWork() {
        RefitBayWork bayWork = RefitBayWork.between(oldUnit.getEntity(), newEntity);
        time += bayWork.time();
        if (bayWork.refitClass() > NO_CHANGE) {
            classGrader.gradeBayWork(bayWork.refitClass());
        }
        LOGGER.debug("[Refit] {}: {} cargo or infantry bays change and {} bay doors move, bay work {}",
              oldUnit.getName(), bayWork.baysWithoutCubiclesChanged(), bayWork.doorsMoved(),
              getRefitClassName(bayWork.refitClass()));
    }

    /**
     * Assigns bay doors and cubicles as child parts of the bay part. We also need to make sure the bay number of the
     * parts match up to the Entity. The easiest way to do that is to remove all the bay parts and create new ones from
     * scratch. Then we assign doors and cubicles.
     */
    private void assignBayParts() {
        final Entity entity = oldUnit.getEntity();

        List<Part> doors = new ArrayList<>();
        Map<BayType, List<Part>> cubicles = new HashMap<>();
        List<Part> oldBays = new ArrayList<>();
        for (Part part : oldUnit.getParts()) {
            if (part instanceof BayDoor) {
                doors.add(part);

            } else if (part instanceof Cubicle) {
                cubicles.putIfAbsent(((Cubicle) part).getBayType(), new ArrayList<>());
                cubicles.get(((Cubicle) part).getBayType()).add(part);

            } else if (part instanceof TransportBayPart) {
                oldBays.add(part);
            }
        }
        oldBays.forEach(part -> part.remove(false));
        for (Bay bay : entity.getTransportBays()) {
            if (!TransportBayPart.isWorthAPart(bay)) {
                continue;
            }
            BayType bayType = BayType.getTypeForBay(bay);
            Part bayPart = new TransportBayPart((int) oldUnit.getEntity().getWeight(),
                  bay.getBayNumber(),
                  bay.getCapacity(),
                  campaign);
            oldUnit.addPart(bayPart);
            getCampaign().getQuartermaster().addPart(bayPart, 0, false);
            for (int i = 0; i < bay.getDoors(); i++) {
                Part door;
                if (!doors.isEmpty()) {
                    door = doors.removeFirst();
                } else {
                    // This shouldn't ever happen
                    door = new MissingBayDoor((int) entity.getWeight(), campaign);
                    oldUnit.addPart(door);
                    getCampaign().getQuartermaster().addPart(door, 0, false);
                }
                bayPart.addChildPart(door);
            }
            if (bayType.getCategory() == BayType.CATEGORY_NON_INFANTRY) {
                int cubicleCount = (int) bay.getCapacity();
                for (int i = 0; i < cubicleCount; i++) {
                    Part cubicle;
                    if (cubicles.containsKey(bayType) && !cubicles.get(bayType).isEmpty()) {
                        cubicle = cubicles.get(bayType).removeFirst();
                    } else {
                        cubicle = new MissingCubicle((int) entity.getWeight(), bayType, campaign);
                        oldUnit.addPart(cubicle);
                        getCampaign().getQuartermaster().addPart(cubicle, 0, false);
                    }
                    bayPart.addChildPart(cubicle);
                }
            }
        }
    }

    /**
     * Aerospace fighters carry their heat sinks as parts. A conventional fighter is also an {@link AeroSpaceFighter} in
     * MegaMek but follows its own heat sink rule, and larger craft use a {@link SpacecraftCoolingSystem} instead.
     *
     * @return {@code true} if the entity is an aerospace fighter, not a conventional fighter
     */
    private static boolean isAerospaceFighter(Entity entity) {
        return (entity instanceof AeroSpaceFighter) && !(entity instanceof ConvFighter);
    }

    /**
     * Refits may require adding or removing heat sinks that are not tracked as parts. For Meks and ASFs this would be
     * engine-integrated heat sinks if the heat sink type is changed. For vehicles and conventional fighters this would
     * be heat sinks required by energy weapons.
     *
     * @param entity Either the starting or the ending unit of the refit.
     *
     * @return The number of heat sinks the unit mounts that are not tracked as parts.
     */
    private static int untrackedHeatSinkCount(Entity entity) {
        if (entity instanceof Mek mek) {
            return countEngineHeatSinks(mek);

        } else if (isAerospaceFighter(entity)) {
            return entity.getEngine().getWeightFreeEngineHeatSinks();

        } else {
            EntityVerifier verifier = EntityVerifier.getInstance(new File("data/mekfiles/UnitVerifierOptions.xml"));
            TestEntity testEntity;
            if (entity instanceof Tank) {
                testEntity = new TestTank((Tank) entity, verifier.tankOption, null);
                return testEntity.getCountHeatSinks();
            } else if (entity instanceof ConvFighter) {
                testEntity = new TestAero((Aero) entity, verifier.aeroOption, null);
                return testEntity.getCountHeatSinks();
            } else {
                return 0;
            }
        }
    }

    /**
     * Counts the heat sinks MegaMek placed inside a Mek's engine, which are the ones the unit does not track as parts.
     * An engine can have room for more than the design uses: every Avatar has 10 in a 280 engine that could take 11,
     * so working the number out from the engine's capacity counts a heat sink that is not there (#10673).
     *
     * @param mek the starting or the ending unit of the refit
     *
     * @return the number of heat sinks in the engine
     */
    private static int countEngineHeatSinks(Mek mek) {
        int engineHeatSinks = 0;
        for (MiscMounted mounted : mek.getMisc()) {
            boolean isHeatSink = mounted.getType().hasFlag(MiscType.F_HEAT_SINK)
                  || mounted.getType().hasFlag(MiscType.F_DOUBLE_HEAT_SINK);
            if (isHeatSink && (mounted.getLocation() == Entity.LOC_NONE)) {
                engineHeatSinks++;
            }
        }
        return engineHeatSinks;
    }

    /**
     * Creates an independent heat sink part appropriate to the unit that can be used to track needed and leftover parts
     * for heat sinks that are not actually tracked by the unit.
     *
     * @param entity Either the original or the new unit.
     *
     * @return The part corresponding to the type of heat sink for the unit.
     */
    private Part getHeatSinkPart(Entity entity) {
        if (entity instanceof Aero) {
            if (((Aero) entity).getHeatType() == Aero.HEAT_DOUBLE && entity.isClan()) {
                return new AeroHeatSink(0, AeroHeatSink.CLAN_HEAT_DOUBLE, false, campaign);
            }
            return new AeroHeatSink(0, ((Aero) entity).getHeatType(), false, campaign);
        } else if (entity instanceof Mek) {
            Optional<MiscMounted> mount = entity.getMisc()
                                                .stream()
                                                .filter(m -> m.getType().hasFlag(MiscType.F_HEAT_SINK) ||
                                                                   m.getType().hasFlag(MiscType.F_DOUBLE_HEAT_SINK))
                                                .findAny();
            if (mount.isPresent()) {
                return new HeatSink(0, mount.get().getType(), -1, false, campaign);
            }
        }
        return new HeatSink(0, EquipmentType.get("Heat Sink"), -1, false, campaign);
    }

    /**
     * @param quantity - ignored
     *
     * @return string for report about listing this refit
     */
    @Override
    public String getShoppingListReport(int quantity) {
        return getAcquisitionName() + " has been added to the procurement list.";
    }

    /**
     * Refits don't have a weight
     *
     * @return 0
     */
    @Override
    public double getTonnage() {
        return 0;
    }

    /**
     * We don't have a tech rating
     *
     * @return 0
     */
    @Override
    public @Nonnull TechRating getTechRating() {
        return TechRating.A; // Was 0 pre-conversion to ENUM, so this is the same
    }

    /**
     * We don't compare refits
     *
     * @return false
     */
    @Override
    public boolean isSamePartType(Part part) {
        return false;
    }

    /**
     * We handle this in generateInstanceFromXML
     *
     * @param wn - ignored
     */
    @Override
    protected void loadFieldsFromXmlNode(Node wn) {
    }

    /**
     * You can't clone a refit
     *
     * @return null
     */
    @Override
    public Part clone() {
        return null;
    }

    /**
     * Gets a value indicating whether this refit is a custom job. If false, this is a Refit Kit (CamOps 212).\
     *
     * @return is custom job?
     */
    public boolean isCustomJob() {
        return customJob;
    }

    /**
     * @return Has a refit kit for this refit been found (if applicable).
     */
    public boolean kitFound() {
        return kitFound;
    }

    /**
     * Refits have no location
     *
     * @return null
     */
    @Override
    public String getLocationName() {
        return null;
    }

    /**
     * Refits have no location
     *
     * @return LOC_NONE
     */
    @Override
    public int getLocation() {
        return Entity.LOC_NONE;
    }

    /**
     * Tech Advancement doesn't matter for refit kits
     *
     * @return TA_GENERIC
     */
    @Override
    public TechAdvancement getTechAdvancement() {
        return TA_GENERIC;
    }

    /**
     * @return are we doing a refurbishment?
     */
    public boolean isBeingRefurbished() {
        return isRefurbishing;
    }

    /**
     * Refits are a meta item that has no introduction
     *
     * @return should probably always be true
     */
    @Override
    public boolean isIntroducedBy(int year, boolean clan, Faction techFaction) {
        return getIntroductionDate(clan, techFaction) <= year;
    }

    /**
     * Refits are a meta item that never goes extinct
     *
     * @return should probably always be false
     */
    @Override
    public boolean isExtinctIn(int year, boolean clan, Faction techFaction) {
        return isExtinct(year, clan, techFaction);
    }

    /**
     * Make sure all of our units' parts are properly accounted for
     *
     * @param campaign - campaign that owns the parts
     */
    @Override
    public void fixReferences(Campaign campaign) {
        super.fixReferences(campaign);

        setCampaign(campaign);

        if (newArmorSupplies instanceof RefitArmorRef armorLink) {
            Part armor = PartLinkResolver.resolve(campaign, this, armorLink.toPartLink(), LinkKind.REFIT_ARMOR_SUPPLIES);
            newArmorSupplies = (armor instanceof Armor armorSupplies) ? armorSupplies : null;
        }
        resolvePartLinks(campaign, oldUnitParts, LinkKind.REFIT_OLD_PART);
        resolvePartLinks(campaign, newUnitParts, LinkKind.REFIT_NEW_PART);
        resolvePartLinks(campaign, largeCraftBinsToChange, LinkKind.REFIT_LARGE_CRAFT_BIN);

        if (assignedTech instanceof RefitPersonRef) {
            UUID id = assignedTech.getId();
            assignedTech = campaign.getPlayerForce().getHumanResources().getPerson(id);
            if (assignedTech == null) {
                LOGGER.error("Refit on Unit {} references missing tech {}", getUnit().getId(), id);
            }
        }
    }

    /**
     * Replaces each saved link among the refit's parts with the part it names, dropping links that fit no part. As
     * the campaign loads every entry is a saved link, so a list keeps its order.
     */
    private void resolvePartLinks(Campaign campaign, Collection<Part> links, LinkKind kind) {
        List<Part> resolvedParts = new ArrayList<>();
        Iterator<Part> linkIterator = links.iterator();
        while (linkIterator.hasNext()) {
            if (linkIterator.next() instanceof PartRef link) {
                linkIterator.remove();
                Part part = PartLinkResolver.resolve(campaign, this, link, kind);
                if (part != null) {
                    resolvedParts.add(part);
                }
            }
        }
        links.addAll(resolvedParts);
    }

    /**
     * Proxy Armor that references the armor set aside for the refit, by identity or, in an older save, by number.
     */
    public static class RefitArmorRef extends Armor {
        private final UUID linkedUniqueId;

        private RefitArmorRef(int id) {
            this.id = id;
            this.linkedUniqueId = null;
        }

        private RefitArmorRef(UUID linkedUniqueId) {
            this.linkedUniqueId = linkedUniqueId;
        }

        private PartRef toPartLink() {
            return (linkedUniqueId == null) ? new PartRef(id) : new PartRef(linkedUniqueId);
        }

        /**
         * Armor saved before its link is resolved keeps pointing at the armor it names.
         */
        @Override
        public UUID getUniqueId() {
            return (linkedUniqueId == null) ? super.getUniqueId() : linkedUniqueId;
        }
    }

    /**
     * Proxy Part that references one of the refit's parts, by identity or, in an older save, by number.
     */
    public static class RefitPartRef extends PartRef {
        private RefitPartRef(int id) {
            super(id);
        }

        private RefitPartRef(UUID linkedUniqueId) {
            super(linkedUniqueId);
        }
    }

    /**
     * Proxy Person that references a specific ID
     */
    public static class RefitPersonRef extends Person {
        private RefitPersonRef(UUID id) {
            super(id);
        }
    }
}
