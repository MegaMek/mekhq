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
package mekhq.campaign.market;

import static mekhq.campaign.mission.resupplyAndCaches.Resupply.isProhibitedUnitType;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import megamek.common.equipment.AmmoType;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.MiscType;
import megamek.common.equipment.WeaponType;
import megamek.common.equipment.enums.BombType;
import megamek.common.equipment.enums.BombType.BombTypeEnum;
import megamek.common.units.Entity;
import megamek.common.units.IBomber;
import megamek.common.units.Mek;
import megamek.common.units.ProtoMek;
import mekhq.campaign.Campaign;
import mekhq.campaign.LocalWarehouse;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.location.ILocatable;
import mekhq.campaign.location.IPlace;
import mekhq.campaign.parts.AmmoStorage;
import mekhq.campaign.parts.Armor;
import mekhq.campaign.parts.BattleArmorSuit;
import mekhq.campaign.parts.EnginePart;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.PartInUse;
import mekhq.campaign.parts.StructuralIntegrity;
import mekhq.campaign.parts.TankLocation;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.parts.equipment.AmmoBin;
import mekhq.campaign.parts.equipment.EquipmentPart;
import mekhq.campaign.parts.equipment.HeatSink;
import mekhq.campaign.parts.equipment.JumpJet;
import mekhq.campaign.parts.meks.MekActuator;
import mekhq.campaign.parts.meks.MekCockpit;
import mekhq.campaign.parts.meks.MekGyro;
import mekhq.campaign.parts.meks.MekLifeSupport;
import mekhq.campaign.parts.meks.MekLocation;
import mekhq.campaign.parts.meks.MekSensor;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.parts.protomeks.ProtoMekArmActuator;
import mekhq.campaign.parts.protomeks.ProtoMekJumpJet;
import mekhq.campaign.parts.protomeks.ProtoMekLegActuator;
import mekhq.campaign.parts.protomeks.ProtoMekLocation;
import mekhq.campaign.parts.protomeks.ProtoMekSensor;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.quartermaster.ArmorKitCatalog;
import mekhq.campaign.personnel.quartermaster.EquipmentKitCatalog;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.work.IAcquisitionWork;

/**
 * Manages the tracking and automatic stocking of parts currently in use across a campaign.
 *
 * <p>This class provides functionality for analyzing warehouse inventory, tracking parts in use on units, managing
 * spare parts, and automatically maintaining stock levels according to configured targets.</p>
 *
 * <p>It supports both normal acquisition through the shopping list and Game Master instant acquisition modes.</p>
 *
 * <p>This functionality previously lived in {@link Campaign} and was extracted into its own class during the 0.50.10
 * development cycle to improve maintainability.</p>
 *
 * <p>Key capabilities include:</p>
 * <ul>
 *     <li>Analyzing parts in use across all units</li>
 *     <li>Tracking spare parts in the warehouse</li>
 *     <li>Monitoring parts in transit and on order</li>
 *     <li>Automatically stocking parts to maintain configured inventory levels</li>
 *     <li>Filtering based on unit status (e.g., mothballed) and part quality</li>
 *     <li>Supporting different stock percentage targets for different part types</li>
 * </ul>
 */
public class PartsInUseManager {
    private final Campaign campaign;
    private final IPlace place;
    private final CampaignOptions campaignOptions;
    private final LocalWarehouse warehouse;
    private final ForceShoppingList shoppingList;
    private final mekhq.campaign.ForceQuartermaster quartermaster;
    private final Map<String, Double> partsInUseRequestedStockMap;

    /**
     * Creates a new {@link PartsInUseManager} for the campaign's main force.
     *
     * @param campaign the {@link Campaign} to manage parts for
     */
    public PartsInUseManager(Campaign campaign) {
        this(campaign, campaign.getPlayerForce().getForceDetachment());
    }

    /**
     * Creates a new {@link PartsInUseManager} scoped to a specific location.
     *
     * <p>The parts, spares, and requested stock levels are all drawn from {@code place}: the campaign for the main
     * force, or a base for that base's warehouse. The shopping list and quartermaster remain campaign-level.</p>
     *
     * @param campaign the owning {@link Campaign}
     * @param place    the {@link IPlace} whose warehouse and stock levels this manager operates on
     */
    public PartsInUseManager(Campaign campaign, IPlace place) {
        this.campaign = campaign;
        this.place = place;
        this.campaignOptions = campaign.getCampaignOptions();
        LocalWarehouse placeWarehouse = place.getWarehouse();
        this.warehouse = placeWarehouse != null ? placeWarehouse : campaign.getPlayerForce().getWarehouse();
        this.shoppingList = campaign.getPlayerForce().getShoppingList();
        this.quartermaster = campaign.getQuartermaster();
        this.partsInUseRequestedStockMap = place.getRequestedStockLevels().getStockMap();
    }

    /**
     * The place something is located at — a part's unit location (or warehouse for spares), or the place a person or
     * unit resides at. Falls back to the main-force detachment when the location tree resolves no place.
     */
    private IPlace placeOf(ILocatable locatable) {
        IPlace located = locatable.getPlace();
        return (located != null) ? located : campaign.getPlayerForce().getForceDetachment();
    }

    /**
     * Applies {@code consumer} to every part, across the main-force and all base warehouses, whose location resolves to
     * this manager's {@code place}. Attributing each part by {@link Part#getPlace()} scopes the report to the selected
     * location regardless of which warehouse map physically holds the part (installed parts follow their unit's base).
     */
    private void forEachPartAtPlace(Consumer<Part> consumer) {
        for (LocalWarehouse forceWarehouse : campaign.getPlayerForce().allWarehouses()) {
            forceWarehouse.forEachPart(part -> {
                if (placeOf(part) == place) {
                    consumer.accept(part);
                }
            });
        }
        for (PlayerBase base : campaign.getCampaignLocationManager().getPlayerBases()) {
            base.getBaseWarehouse().forEachPart(part -> {
                if (placeOf(part) == place) {
                    consumer.accept(part);
                }
            });
        }
    }

    /**
     * Creates a {@link PartInUse} wrapper for the specified part, if applicable.
     *
     * <p>This method determines whether a part should be tracked for stock management and returns an appropriate
     * {@link PartInUse} instance with the default stock percentage set. Certain part types are excluded:</p>
     *
     * <ul>
     *     <li>{@link StructuralIntegrity} - not a proper part</li>
     *     <li>{@link Armor} with unknown type - represents absent armor (0 points)</li>
     *     <li>{@link EquipmentPart} with chassis modifications - should not be purchased separately from the chassis</li>
     * </ul>
     *
     * <p>If the part is a {@link MissingPart}, it is converted to its corresponding new part before wrapping.</p>
     *
     * @param part the {@link Part} to wrap
     *
     * @return a {@link PartInUse} instance with default stock settings, or {@code null} if the part should not be
     *       tracked
     */
    private PartInUse getPartInUse(Part part) {
        // SI isn't a proper "part"
        if (part instanceof StructuralIntegrity) {
            return null;
        }
        // Skip out on "not armor" (as in 0 point armor on men or field guns)
        if ((part instanceof Armor armor) && (armor.getType() == EquipmentType.T_ARMOR_UNKNOWN)) {
            return null;
        }
        // Makes no sense buying those separately from the chassis
        if ((part instanceof EquipmentPart equipmentPart) &&
                  (equipmentPart.getType() instanceof MiscType miscType) &&
                  (miscType.hasFlag(MiscType.F_CHASSIS_MODIFICATION))) {
            return null;
        }
        // Replace a "missing" part with a corresponding "new" one.
        if (part instanceof MissingPart missingPart) {
            part = missingPart.getNewPart();
        }
        PartInUse result = new PartInUse(part);
        result.setRequestedStock(getDefaultStockPercent(part));
        return (null != result.getPartToBuy()) ? result : null;
    }

    /**
     * Determines the default stock percentage for a given part type.
     *
     * <p>This method uses the type of the provided {@link Part} to decide which default stock percentage to return.
     * The values for each part type are retrieved from the campaign options.</p>
     *
     * <p>If the provided {@link Part} is a {@link MissingPart} we use {@link MissingPart#getNewPart()} to fetch the
     * right part. We do this here to avoid an issue with inheritance. Chiefly, missing parts can be a type of part, but
     * most parts aren't missing parts.</p>
     *
     * <p>We could filter earlier in the pipeline, but that would rely on all future developers knowing about
     * this risk and accounting for it. By self-correcting here, we avoid that issue entirely.</p>
     *
     * @param part The {@link Part} for which the default stock percentage is to be determined. The part must not be
     *             {@code null}.
     *
     * @return An {@code int} representing the default stock percentage for the given part type, as defined in the
     *       campaign options.
     */
    private int getDefaultStockPercent(Part part) {
        if (part instanceof MissingPart missingPart) {
            part = missingPart.getNewPart();
        }

        if (part instanceof HeatSink) {
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_HEAT_SINK);
        } else if (part instanceof MekLocation) {
            if (((MekLocation) part).getLoc() == Mek.LOC_HEAD) {
                return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_MEK_HEAD);
            }

            if (((MekLocation) part).getLoc() == Mek.LOC_CENTER_TORSO) {
                return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_NON_REPAIRABLE_LOCATION);
            }

            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_MEK_LOCATION);
        } else if (part instanceof ProtoMekLocation protoMekLocation) {
            if (protoMekLocation.getLoc() == ProtoMek.LOC_HEAD) {
                return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_MEK_HEAD);
            }

            if (protoMekLocation.getLoc() == ProtoMek.LOC_TORSO) {
                return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_NON_REPAIRABLE_LOCATION);
            }

            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_MEK_LOCATION);
        } else if (part instanceof TankLocation) {
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_NON_REPAIRABLE_LOCATION);
        } else if (part instanceof BattleArmorSuit) {
            // Not strictly a location, but a lost suit is to a Battle Armor squad what a lost limb is to a 'Mek
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_MEK_LOCATION);
        } else if (part instanceof AmmoBin || part instanceof AmmoStorage) {
            if (isBombPart(part)) {
                return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_BOMB);
            }
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_AMMUNITION);
        } else if (part instanceof Armor) {
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_ARMOR);
        } else if (part instanceof MekActuator
                         || part instanceof ProtoMekArmActuator
                         || part instanceof ProtoMekLegActuator) {
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_ACTUATORS);
        } else if (part instanceof JumpJet || part instanceof ProtoMekJumpJet) {
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_JUMP_JETS);
        } else if (part instanceof EnginePart) {
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_ENGINES);
        } else if (part instanceof MekGyro) {
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_GYROS);
        } else if (part instanceof MekCockpit
                         || part instanceof MekSensor
                         || part instanceof MekLifeSupport
                         || part instanceof ProtoMekSensor) {
            return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_HEAD_COMPONENTS);
        } else if (part instanceof EquipmentPart equipmentPart) {
            if (equipmentPart.getType() instanceof WeaponType) {
                return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_WEAPONS);
            }
            if (equipmentPart.getType() instanceof MiscType miscType
                      && (miscType.hasFlag(MiscType.F_ARMOR_KIT)
                                || EquipmentKitCatalog.allKitNames().contains(miscType.getInternalName()))) {
                return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_EQUIPMENT_KIT);
            }
        }

        return campaignOptions.get(CampaignOption.AUTO_LOGISTICS_OTHER);
    }


    /**
     * Updates a {@link PartInUse} record with data from an incoming {@link Part}.
     *
     * <p>This method processes the incoming part to update the usage, storage, or transfer count of the specified part
     * in use, based on the type, quality, and associated unit of the incoming part. Certain parts are ignored based on
     * their state or configuration, such as being part of conventional infantry, salvage, or mothballed units.</p>
     *
     * @param partInUse                the {@link PartInUse} record to update.
     * @param incomingPart             the new {@link Part} that is being processed for this record.
     * @param ignoreMothballedUnits    if {@code true}, parts belonging to mothballed units are excluded.
     * @param ignoreSparesUnderQuality spares with a quality lower than this threshold are excluded from counting.
     */
    private void updatePartInUseData(PartInUse partInUse, Part incomingPart, boolean ignoreMothballedUnits,
          PartQuality ignoreSparesUnderQuality) {
        Unit unit = incomingPart.getUnit();
        if (unit != null) {
            // Ignore conventional infantry
            if (unit.isConventionalInfantry()) {
                return;
            }

            // Ignore parts if they are from mothballed units and the flag is set.
            // Uses the unit captured above rather than re-reading getUnit(): the warehouse can be
            // refreshed on the EDT while a generation worker is still attaching and detaching parts, and
            // re-fetching left a window where the part was detached between the null check and the call.
            if (ignoreMothballedUnits && unit.isMothballed()) {
                return;
            }

            // Ignore units set to salvage
            if (unit.isSalvage()) {
                return;
            }
        }

        // Case 1: Part is associated with a unit or is a MissingPart
        if ((unit != null) || (incomingPart instanceof MissingPart)) {
            partInUse.setUseCount(partInUse.getUseCount() + incomingPart.getQuantityForPartsInUse());
            // A MissingPart is a destroyed slot awaiting replacement. It needs to be tracked separately, so it can
            // be given a greater weighting.
            if (incomingPart instanceof MissingPart) {
                partInUse.setMissingCount(partInUse.getMissingCount() + incomingPart.getQuantityForPartsInUse());
            }
            return;
        }

        // Case 2: Part is reserved for a refit — count as in-use if present, or as
        // in-transfer if still being delivered, so the auto-resupply system sees the
        // real available warehouse stock, not parts committed to refits.
        if (incomingPart.isReservedForRefit()) {
            if (incomingPart.isPresent()) {
                partInUse.setUseCount(partInUse.getUseCount() + findReservedUseCount(partInUse, incomingPart));
            } else {
                partInUse.setTransferCount(
                      partInUse.getTransferCount() + incomingPart.getBaseQuantityForPartsInUse());
            }
            return;
        }

        // Case 3: Part is present and meets quality requirements
        if (incomingPart.isPresent()) {
            if (incomingPart.getQuality().toNumeric() >= ignoreSparesUnderQuality.toNumeric()) {
                partInUse.setStoreCount(partInUse.getStoreCount() + incomingPart.getQuantityForPartsInUse());
                partInUse.addSpare(incomingPart);
            }
            return;
        }

        // Case 4: Part is not present, update transfer count
        partInUse.setTransferCount(partInUse.getTransferCount() + incomingPart.getQuantityForPartsInUse());
    }


    /**
     * How much a part set aside for a refit adds to the in-use count. Ammunition in use is counted by the bin, about
     * a ton each, while a warehouse holds it as shots; reserved ammunition is turned into tons so that a ton of
     * machine gun rounds counts as one, not two hundred.
     *
     * @param partInUse    the record being counted, which knows the weight of one shot
     * @param reservedPart the part the refit has set aside
     *
     * @return the amount to add to the in-use count
     */
    private static int findReservedUseCount(PartInUse partInUse, Part reservedPart) {
        int baseQuantity = reservedPart.getBaseQuantityForPartsInUse();
        if (!(reservedPart instanceof AmmoStorage)) {
            return baseQuantity;
        }
        return (int) Math.ceil(baseQuantity * partInUse.getTonnagePerItem());
    }

    /**
     * Find all the parts that match this PartInUse and update their data
     *
     * @param partInUse                part in use record to update
     * @param ignoreMothballedUnits    don't count parts in mothballed units
     * @param ignoreSparesUnderQuality don't count spare parts lower than this quality
     */
    public void updatePartInUse(PartInUse partInUse, boolean ignoreMothballedUnits,
          PartQuality ignoreSparesUnderQuality) {
        partInUse.setUseCount(0);
        partInUse.setStoreCount(0);
        partInUse.setTransferCount(0);
        partInUse.setPlannedCount(0);
        partInUse.setMissingCount(0);
        forEachPartAtPlace(incomingPart -> {
            PartInUse newPartInUse = getPartInUse(incomingPart);
            if (partInUse.equals(newPartInUse)) {
                updatePartInUseData(partInUse, incomingPart, ignoreMothballedUnits, ignoreSparesUnderQuality);
            }
        });
        for (IAcquisitionWork maybePart : shoppingList.getPartList()) {
            if (placeOf((Part) maybePart) != place) {
                continue;
            }
            PartInUse newPartInUse = getPartInUse((Part) maybePart);
            if (partInUse.equals(newPartInUse)) {
                Part newPart = (maybePart instanceof MissingPart)
                                     ? ((MissingPart) maybePart).getNewPart()
                                     : (Part) maybePart;
                partInUse.setPlannedCount(
                      partInUse.getPlannedCount() +
                            newPart.getQuantityForPartsInUse() * maybePart.getQuantity()
                );
            }
        }
        // Armor kits worn by personnel and issued to infantry platoons aren't warehouse parts, so fold them in here.
        for (Map.Entry<String, Integer> worn : wornArmorKitCounts(ignoreMothballedUnits).entrySet()) {
            if (partInUse.equals(armorKitPartInUse(worn.getKey()))) {
                partInUse.setUseCount(partInUse.getUseCount() + worn.getValue());
            }
        }
        // Bombs loaded on aircraft leave the warehouse for the entity's loadout, so fold them in the same way.
        for (Map.Entry<BombTypeEnum, Integer> loaded : loadedBombCounts(ignoreMothballedUnits).entrySet()) {
            if (partInUse.equals(bombPartInUse(loaded.getKey()))) {
                partInUse.setUseCount(partInUse.getUseCount() + loaded.getValue());
            }
        }
    }

    /**
     * Analyzes the warehouse inventory and returns a data set that summarizes the usage state of all parts, including
     * their use counts, store counts, and planned counts, while filtering based on specific conditions.
     *
     * <p>This method aggregates all parts currently in use or available as spares, while taking into account
     * constraints like ignoring mothballed units or filtering spares below a specific quality. It uses a map structure
     * to efficiently track and update parts during processing.</p>
     *
     * @param ignoreMothballedUnits    If {@code true}, parts from mothballed units will not be included in the
     *                                 results.
     * @param isResupply               If {@code true}, specific units (e.g., prohibited unit types) are skipped based
     *                                 on the current context as defined in {@code Resupply.isProhibitedUnitType()}.
     * @param ignoreSparesUnderQuality Spare parts of a lower quality than the specified value will be excluded from the
     *                                 results.
     *
     * @return A {@link Set} of {@link PartInUse} objects detailing the state of each relevant part, including:
     *       <ul>
     *           <li>Use count: How many of this part are currently in use.</li>
     *           <li>Store count: How many of this part are available as spares in the warehouse.</li>
     *           <li>Planned count: The quantity of this part included in acquisition orders or planned
     *           procurement.</li>
     *           <li>Requested stock: The target or default quantity to maintain, as derived from settings or
     *           requests.</li>
     *       </ul>
     *       Only parts with non-zero counts (use, store, or planned) will be included in the result.
     */
    public Set<PartInUse> getPartsInUse(boolean ignoreMothballedUnits, boolean isResupply,
          PartQuality ignoreSparesUnderQuality) {
        // java.util.Set doesn't supply a get(Object) method, so we have to use a
        // java.util.Map
        Map<PartInUse, PartInUse> inUse = new HashMap<>();
        forEachPartAtPlace(incomingPart -> {
            if (isResupply) {
                Unit unit = incomingPart.getUnit();

                Entity entity = null;
                if (unit != null) {
                    entity = unit.getEntity();
                }

                if (entity != null) {
                    if (isProhibitedUnitType(entity, false, false)) {
                        return;
                    }
                }
            }

            PartInUse partInUse = getPartInUse(incomingPart);
            if (null == partInUse) {
                return;
            }

            String stockKey = getStockKey(partInUse);

            if (inUse.containsKey(partInUse)) {
                partInUse = inUse.get(partInUse);
            } else {
                if (partsInUseRequestedStockMap.containsKey(stockKey)) {
                    partInUse.setRequestedStock(partsInUseRequestedStockMap.get(stockKey));
                } else {
                    partInUse.setRequestedStock(getDefaultStockPercent(incomingPart));
                }
                inUse.put(partInUse, partInUse);
            }
            updatePartInUseData(partInUse, incomingPart, ignoreMothballedUnits, ignoreSparesUnderQuality);
        });

        for (IAcquisitionWork maybePart : shoppingList.getPartList()) {
            if (!(maybePart instanceof Part)) {
                continue;
            }
            if (placeOf((Part) maybePart) != place) {
                continue;
            }
            PartInUse partInUse = getPartInUse((Part) maybePart);
            if (null == partInUse) {
                continue;
            }

            String stockKey = getStockKey(partInUse);

            if (inUse.containsKey(partInUse)) {
                partInUse = inUse.get(partInUse);
            } else {
                if (partsInUseRequestedStockMap.containsKey(stockKey)) {
                    partInUse.setRequestedStock(partsInUseRequestedStockMap.get(stockKey));
                } else {
                    partInUse.setRequestedStock(getDefaultStockPercent((Part) maybePart));
                }
                inUse.put(partInUse, partInUse);
            }

            Part newPart = (maybePart instanceof MissingPart)
                                 ? ((MissingPart) maybePart).getNewPart()
                                 : (Part) maybePart;
            partInUse.setPlannedCount(
                  partInUse.getPlannedCount() +
                        newPart.getQuantityForPartsInUse() * maybePart.getQuantity()
            );
        }

        addWornArmorKitsInUse(inUse, ignoreMothballedUnits);
        addLoadedBombsInUse(inUse, ignoreMothballedUnits);

        return inUse.keySet()
                     .stream()
                     // Hacky but otherwise we end up with zero lines when filtering things out
                     .filter(p -> p.getUseCount() != 0 || p.getStoreCount() != 0 || p.getPlannedCount() != 0)
                     .collect(Collectors.toSet());
    }

    /**
     * Adds parts to the shopping list to stock up to the requested levels for all parts currently in use.
     *
     * <p>For each part in the provided set, this method calculates how many units need to be purchased to meet
     * the requested stock level and adds them to the shopping list if the quantity is positive.</p>
     *
     * @param partsInUse the set of {@link PartInUse} instances to stock up
     *
     * @return the number of distinct part types added to the shopping list
     */
    public int stockUpPartsInUse(Set<PartInUse> partsInUse) {
        int bought = 0;
        for (PartInUse partInUse : partsInUse) {
            int toBuy = findStockUpAmount(partInUse);
            if (toBuy > 0) {
                IAcquisitionWork partToBuy = partInUse.getPartToBuy();
                shoppingList.addShoppingItem(partToBuy, toBuy, campaign, place);
                bought += 1;
            }
        }
        return bought;
    }

    /**
     * Immediately adds parts to inventory (GM mode) to stock up to the requested levels for all parts currently in
     * use.
     *
     * <p>This is the Game Master version of {@link #stockUpPartsInUse(Set)}, which bypasses the shopping list and
     * acquisition process, directly adding parts to the quartermaster's inventory with no delay or cost.</p>
     *
     * @param partsInUse the set of {@link PartInUse} instances to stock up
     *
     * @see #stockUpPartsInUse(Set)
     */
    public void stockUpPartsInUseGM(Set<PartInUse> partsInUse) {
        for (PartInUse partInUse : partsInUse) {
            int toBuy = findStockUpAmount(partInUse);
            while (toBuy > 0) {
                IAcquisitionWork partToBuy = partInUse.getPartToBuy();
                quartermaster.addPart((Part) partToBuy.getNewEquipment(), 0, true, warehouse);
                --toBuy;
            }
        }
    }


    /**
     * Calculates the number of units needed to stock up a part to its requested level.
     *
     * <p>The calculation considers:</p>
     * <ul>
     *     <li>Current inventory: parts in storage, in transfer, and planned acquisitions</li>
     *     <li>Required stock: the requested stock percentage applied to the part's usage count</li>
     *     <li>Ammo storage adjustment: for ammo the amount in the inventory is the number of shots, so this needs to
     *     be converted to its tonnage to determine the amount to buy.</li>
     *     <li>Bundle adjustment: for bundled items (e.g., armor sold in 5-ton blocks), the quantity is adjusted
     *         based on tonnage per item</li>
     * </ul>
     *
     * @param partInUse the {@link PartInUse} instance to calculate stock requirements for
     *
     * @return the number of units to purchase, or {@code 0} if no additional stock is needed
     */
    private int findStockUpAmount(PartInUse partInUse) {
        int inventory = partInUse.getStoreCount() + partInUse.getTransferCount() + partInUse.getPlannedCount();
        if (partInUse.getPartToBuy() instanceof AmmoStorage) {
            inventory = (int) Math.ceil((float) inventory * partInUse.getTonnagePerItem());
        }
        int needed = (int) Math.ceil(partInUse.getRequestedStock() / 100.0 * partInUse.getUseCount());
        int toBuy = needed - inventory;

        if (partInUse.getIsBundle()) {
            toBuy = (int) Math.ceil((float) toBuy * partInUse.getTonnagePerItem() / 5);
            // special case for armor only, as it's bought in 5 ton blocks. Armor is the
            // only kind of item that's assigned isBundle()
        }

        return toBuy;
    }

    /**
     * The {@link PartInUse} record for a worn armor kit, built from a spare {@link EquipmentPart} template of that kit
     * so it matches the record the warehouse pass produces for the same kit.
     *
     * @param kitInternalName the internal name of the kit
     *
     * @return the matching {@link PartInUse}, or {@code null} if the kit is unknown or not trackable
     */
    private PartInUse armorKitPartInUse(String kitInternalName) {
        EquipmentType kit = EquipmentType.get(kitInternalName);
        if (kit == null) {
            return null;
        }
        return getPartInUse(new EquipmentPart(0, kit, -1, 1.0, false, campaign));
    }

    /**
     * Counts the armor kits currently worn at this place but not held as warehouse parts: one per active person wearing
     * a real kit, and one per trooper for each conventional infantry platoon issued a kit. Keyed by kit internal name.
     *
     * <p>Coveralls (the no-protection default) and unknown kit names are skipped. Personnel are always counted while
     * active; infantry platoons honor the same mothballed and salvage exclusions the warehouse pass applies.</p>
     *
     * @param ignoreMothballedUnits if {@code true}, platoons on mothballed units are excluded
     *
     * @return worn-kit counts by kit internal name
     */
    private Map<String, Integer> wornArmorKitCounts(boolean ignoreMothballedUnits) {
        Map<String, Integer> counts = new HashMap<>();
        for (Person person : campaign.getPlayerForce().getHumanResources().getActivePersonnel(false, false)) {
            if (placeOf(person) == place) {
                addWornKit(counts, person.getArmorKitName(), 1);
                addWornKit(counts, person.getRepairKitName(), 1);
                addWornKit(counts, person.getSecondaryKitName(), 1);
            }
        }
        for (Unit unit : campaign.getUnits()) {
            if (!unit.isConventionalInfantry() || (placeOf(unit) != place)) {
                continue;
            }
            if ((ignoreMothballedUnits && unit.isMothballed()) || unit.isSalvage()) {
                continue;
            }
            addWornKit(counts, unit.getArmorKitName(), Math.max(1, unit.getCrew().size()));
        }
        return counts;
    }

    /** Adds {@code quantity} of a worn kit to the tally, skipping coveralls and any name that isn't a real kit. */
    private static void addWornKit(Map<String, Integer> counts, String kitInternalName, int quantity) {
        if ((kitInternalName == null)
                  || kitInternalName.equals(ArmorKitCatalog.DEFAULT_ARMOR_KIT_NAME)
                  || (EquipmentType.get(kitInternalName) == null)) {
            return;
        }
        counts.merge(kitInternalName, quantity, Integer::sum);
    }

    /**
     * Folds worn armor kits into the parts-in-use map as use count, creating a record for any kit that has no warehouse
     * spares (and so no record yet) with its requested stock resolved the same way the warehouse pass does.
     */
    private void addWornArmorKitsInUse(Map<PartInUse, PartInUse> inUse, boolean ignoreMothballedUnits) {
        for (Map.Entry<String, Integer> worn : wornArmorKitCounts(ignoreMothballedUnits).entrySet()) {
            PartInUse partInUse = armorKitPartInUse(worn.getKey());
            if (partInUse == null) {
                continue;
            }
            PartInUse tracked = inUse.get(partInUse);
            if (tracked == null) {
                String stockKey = getStockKey(partInUse);
                if (partsInUseRequestedStockMap.containsKey(stockKey)) {
                    partInUse.setRequestedStock(partsInUseRequestedStockMap.get(stockKey));
                }
                inUse.put(partInUse, partInUse);
                tracked = partInUse;
            }
            tracked.setUseCount(tracked.getUseCount() + worn.getValue());
        }
    }

    /** Whether an ammo part holds bombs (external ordnance) rather than ordinary ammunition. */
    private static boolean isBombPart(Part part) {
        if (part instanceof AmmoStorage ammoStorage) {
            return ammoStorage.getType() instanceof BombType;
        }
        if (part instanceof AmmoBin ammoBin) {
            return ammoBin.getType() instanceof BombType;
        }
        return false;
    }

    /**
     * The {@link PartInUse} record for a bomb type, built from a spare {@link AmmoStorage} template of that bomb so it
     * matches the record the warehouse pass produces for the same bomb.
     *
     * @param bombType the bomb type
     *
     * @return the matching {@link PartInUse}, or {@code null} if the bomb type has no ammo equipment or isn't trackable
     */
    private PartInUse bombPartInUse(BombTypeEnum bombType) {
        if ((bombType == null) || (bombType == BombTypeEnum.NONE)) {
            return null;
        }
        if (!(EquipmentType.get(bombType.getInternalName()) instanceof AmmoType ammoType)) {
            return null;
        }
        return getPartInUse(new AmmoStorage(0, ammoType, 1, campaign));
    }

    /**
     * Counts the bombs currently loaded on aircraft at this place but not held as warehouse parts, keyed by bomb type.
     * A loaded bomb has been drawn from stores into the entity's {@link megamek.common.equipment.BombLoadout}, so like
     * a worn armor kit it is counted here rather than through the warehouse pass.
     *
     * <p>Aircraft honor the same mothballed and salvage exclusions the warehouse pass applies.</p>
     *
     * @param ignoreMothballedUnits if {@code true}, bombs on mothballed aircraft are excluded
     *
     * @return loaded-bomb counts by bomb type
     */
    private Map<BombTypeEnum, Integer> loadedBombCounts(boolean ignoreMothballedUnits) {
        Map<BombTypeEnum, Integer> counts = new EnumMap<>(BombTypeEnum.class);
        for (Unit unit : campaign.getUnits()) {
            if (!(unit.getEntity() instanceof IBomber bomber) || (placeOf(unit) != place)) {
                continue;
            }
            if ((ignoreMothballedUnits && unit.isMothballed()) || unit.isSalvage()) {
                continue;
            }
            for (Map.Entry<BombTypeEnum, Integer> loaded : bomber.getBombChoices().entrySet()) {
                BombTypeEnum bombType = loaded.getKey();
                int count = loaded.getValue();
                if ((bombType == null) || (bombType == BombTypeEnum.NONE) || (count <= 0)) {
                    continue;
                }
                counts.merge(bombType, count, Integer::sum);
            }
        }
        return counts;
    }

    /**
     * Folds bombs loaded on aircraft into the parts-in-use map as use count, creating a record for any bomb type that
     * has no warehouse stores (and so no record yet) with its requested stock resolved the same way the warehouse pass
     * does.
     */
    private void addLoadedBombsInUse(Map<PartInUse, PartInUse> inUse, boolean ignoreMothballedUnits) {
        for (Map.Entry<BombTypeEnum, Integer> loaded : loadedBombCounts(ignoreMothballedUnits).entrySet()) {
            PartInUse partInUse = bombPartInUse(loaded.getKey());
            if (partInUse == null) {
                continue;
            }
            PartInUse tracked = inUse.get(partInUse);
            if (tracked == null) {
                String stockKey = getStockKey(partInUse);
                if (partsInUseRequestedStockMap.containsKey(stockKey)) {
                    partInUse.setRequestedStock(partsInUseRequestedStockMap.get(stockKey));
                }
                inUse.put(partInUse, partInUse);
                tracked = partInUse;
            }
            tracked.setUseCount(tracked.getUseCount() + loaded.getValue());
        }
    }

    /**
     * Generates a unique stock key for a part by combining its description and tech base name.
     *
     * @param partInUse the part to generate a stock key for
     *
     * @return a string combining the part's description and tech base name
     */
    public static String getStockKey(PartInUse partInUse) {
        String stockKey = partInUse.getDescription();
        stockKey += Part.getTechBaseName(partInUse.getTechBase());
        return stockKey;
    }
}
