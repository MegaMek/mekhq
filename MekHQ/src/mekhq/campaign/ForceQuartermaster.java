/*
 * Copyright (C) 2020-2026 The MegaMek Team. All Rights Reserved.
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

import static mekhq.campaign.enums.DailyReportType.ACQUISITIONS;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import jakarta.annotation.Nullable;
import megamek.common.equipment.AmmoType;
import megamek.common.units.Entity;
import megamek.common.weapons.infantry.InfantryWeapon;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.parts.PartArrivedEvent;
import mekhq.campaign.events.parts.PartChangedEvent;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.PlanetaryCostReductions;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.parts.AmmoStorage;
import mekhq.campaign.parts.Armor;
import mekhq.campaign.parts.InfantryAmmoStorage;
import mekhq.campaign.parts.OmniPod;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.Refit;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.parts.equipment.AmmoBin;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.unit.TestUnit;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.UnitAcquisitionType;

/**
 * Manages machines and material for a campaign.
 */
public record ForceQuartermaster(Campaign campaign) {
    private static final String FINANCES_RESOURCE_BUNDLE = "mekhq.resources.Finances";

    private static final MMLogger LOGGER = MMLogger.create(ForceQuartermaster.class);

    public enum PartAcquisitionResult {
        PartInherentFailure,
        PlanetSpecificFailure,
        /** No roll can reach this person's target number on this planet, so no contact roll was made. */
        OutOfReach,
        Success
    }

    /**
     * Initializes a new instance of the Quartermaster class.
     *
     * @param campaign The campaign being managed by the Quartermaster.
     */
    public ForceQuartermaster(Campaign campaign) {
        this.campaign = Objects.requireNonNull(campaign);
    }

    /**
     * Gets the Campaign being managed by the Quartermaster.
     */
    @Override
    public Campaign campaign() {
        return campaign;
    }

    /**
     * Gets the CampaignOptions from the Campaign.
     */
    private CampaignOptions getCampaignOptions() {
        return campaign().getCampaignOptions();
    }

    /**
     * Gets the Warehouse from the Campaign.
     */
    private LocalWarehouse getWarehouse() {
        return campaign().getPlayerForce().getWarehouse();
    }

    /**
     * Returns the warehouse at a unit's place, such as a base's, so its stock comes from and goes back to where the
     * unit is.
     *
     * @param unit the unit
     *
     * @return the warehouse at the unit's place, or the main force's when the unit has none
     */
    public LocalWarehouse getWarehouseOf(Unit unit) {
        LocalWarehouse unitWarehouse = unit.getWarehouse();
        return (unitWarehouse != null) ? unitWarehouse : getWarehouse();
    }

    /**
     * Adds a part to the campaign, arriving in a set number of days. By default, the part is treated as not brand new.
     * This method is deprecated in favor of the overloaded method that explicitly accepts a flag to indicate whether
     * the part is brand new.
     *
     * <p>This method delegates its behavior to {@link #addPart(Part, int, boolean)} with the
     * {@code isBrandNew} flag set to {@code false}.</p>
     *
     * @param part        The part to add to the campaign. Cannot be {@code null}.
     * @param transitDays The number of days until the part arrives, or zero if the part is already here.
     *
     * @deprecated Use {@link #addPart(Part, int, boolean)} instead to explicitly indicate whether the part is brand
     *       new.
     */
    @Deprecated
    public void addPart(Part part, int transitDays) {
        addPart(part, transitDays, false);
    }

    /**
     * Returns the warehouse a part physically lives in — its own (a base warehouse for a base spare, resolved through
     * the location tree), falling back to the campaign warehouse.
     */
    private LocalWarehouse warehouseFor(Part part) {
        // a spare bought or set aside for a refit is kept with the unit being refitted, which may be at a base
        Unit refitUnit = part.getRefitUnit();
        boolean isForARefit = (part.getUnit() == null) && (refitUnit != null);
        LocalWarehouse partWarehouse = isForARefit ? refitUnit.getWarehouse() : part.getWarehouse();
        return (partWarehouse != null) ? partWarehouse : getWarehouse();
    }

    /**
     * Adds a part to the campaign's warehouse, specifying the number of transit days for its arrival and whether the
     * part is considered brand new. The method validates the input and decides whether to skip the addition based on
     * specific conditions, such as test units, spare ammo bins, or missing parts without associated units.
     *
     * <p>Once validated, the part is marked as new or used, set to arrive in the specified number of
     * days, processed for campaign addition, and added to the campaign's warehouse.</p>
     *
     * @param part        The part to add to the campaign. Cannot be {@code null}.
     * @param transitDays The number of days until the part arrives. If the value is negative, it will be adjusted to
     *                    zero, indicating the part is already here.
     * @param isBrandNew  A {@code boolean} indicating whether the part is brand new. {@code true} if the part is new,
     *                    otherwise {@code false}.
     *
     * @throws NullPointerException If {@code part} is {@code null}.
     */
    public void addPart(Part part, int transitDays, boolean isBrandNew) {
        addPart(part, transitDays, isBrandNew, null);
    }

    /**
     * Adds a part to a warehouse, specifying the number of transit days for its arrival and whether the part is
     * considered brand new. Behaves like {@link #addPart(Part, int, boolean)} but allows the caller to direct the part
     * to a specific {@code target} warehouse (e.g. a base's warehouse for a location-scoped purchase or GM add).
     *
     * @param part        The part to add. Cannot be {@code null}.
     * @param transitDays The number of days until the part arrives; negative values are treated as zero.
     * @param isBrandNew  {@code true} if the part is brand new.
     * @param target      The warehouse to add the part to, or {@code null} to use the warehouse the part resolves to
     *                    through its own location (a base warehouse for a base spare), falling back to the campaign
     *                    warehouse.
     */
    public void addPart(Part part, int transitDays, boolean isBrandNew, @Nullable LocalWarehouse target) {
        Objects.requireNonNull(part);

        // Refit kits are special, if this is for a refit kit use that method
        if (part instanceof Refit refit) {
            refit.addRefitKitParts(transitDays);
            return;
        }

        if (part.getUnit() instanceof TestUnit) {
            // If this is a test unit, then we won't add the part
            return;
        }

        // don't add missing parts if they don't have units or units with not id
        if ((part instanceof MissingPart) && (null == part.getUnit())) {
            return;
        }

        // don't keep around spare ammo bins; a bin set aside for a refit is not spare and must survive a save
        boolean isLooseAmmoBin = (part instanceof AmmoBin) && (null == part.getUnit());
        if (isLooseAmmoBin && !part.isReservedForRefit()) {
            return;
        }

        part.setDaysToArrival(Math.max(transitDays, 0));

        part.setBrandNew(isBrandNew);

        // be careful in using this next line
        part.postProcessCampaignAddition();

        // Add the part to the requested target warehouse, or the warehouse local to the part (e.g. a base warehouse for
        // a unit or spare at a base), and merge it with any existing part if possible
        LocalWarehouse warehouse = (target != null) ? target : warehouseFor(part);
        warehouse.addPart(part, true);
    }

    /**
     * Adds ammo to a specific warehouse.
     *
     * @param warehouse The warehouse to add ammo to.
     * @param ammoType  The type of ammo to add.
     * @param shots     The number of rounds of ammo to add.
     */
    public void addAmmo(LocalWarehouse warehouse, AmmoType ammoType, int shots) {
        Objects.requireNonNull(ammoType);
        if (shots > 0) {
            AmmoStorage storage = new AmmoStorage(0, ammoType, shots, campaign());
            storage.setDaysToArrival(0);
            storage.setBrandNew(false);
            storage.postProcessCampaignAddition();
            warehouse.addPart(storage, true);
        }
    }

    /**
     * Adds ammo to the campaign.
     *
     * @param ammoType The type of ammo to add.
     * @param shots    The number of rounds of ammo to add.
     */
    public void addAmmo(AmmoType ammoType, int shots) {
        addAmmo(getWarehouse(), ammoType, shots);
    }

    /**
     * Adds infantry ammo to a specific warehouse.
     *
     * @param warehouse      The warehouse to add ammo to.
     * @param ammoType       The type of ammo to add.
     * @param infantryWeapon The type of infantry weapon using the ammo.
     * @param shots          The number of rounds of ammo to add.
     */
    public void addAmmo(LocalWarehouse warehouse, AmmoType ammoType, InfantryWeapon infantryWeapon, int shots) {
        Objects.requireNonNull(ammoType);
        Objects.requireNonNull(infantryWeapon);
        if (shots > 0) {
            InfantryAmmoStorage storage = new InfantryAmmoStorage(0, ammoType, shots, infantryWeapon, campaign());
            storage.setDaysToArrival(0);
            storage.setBrandNew(false);
            storage.postProcessCampaignAddition();
            warehouse.addPart(storage, true);
        }
    }

    /**
     * Adds infantry ammo to the campaign.
     *
     * @param ammoType       The type of ammo to add.
     * @param infantryWeapon The type of infantry weapon using the ammo.
     * @param shots          The number of rounds of ammo to add.
     */
    public void addAmmo(AmmoType ammoType, InfantryWeapon infantryWeapon, int shots) {
        addAmmo(getWarehouse(), ammoType, infantryWeapon, shots);
    }

    /**
     * Removes ammo from a specific warehouse, if available.
     *
     * @param warehouse   The warehouse to remove ammo from.
     * @param ammoType    The type of ammo to remove.
     * @param shotsNeeded The number of rounds of ammo needed.
     *
     * @return The number of rounds of ammo removed. This value may be less than or equal to {@code shotsNeeded}.
     */
    public int removeAmmo(LocalWarehouse warehouse, AmmoType ammoType, int shotsNeeded) {
        Objects.requireNonNull(ammoType);

        if (shotsNeeded <= 0) {
            return 0;
        }

        AmmoStorage ammoStorage = findSpareAmmo(warehouse, ammoType);
        int shotsRemoved = removeAmmo(warehouse, ammoStorage, shotsNeeded);
        int shotsRemaining = shotsNeeded - shotsRemoved;

        if ((shotsRemaining > 0) && getCampaignOptions().get(CampaignOption.USE_AMMO_BY_TYPE)) {
            shotsRemoved += removeCompatibleAmmo(warehouse, ammoType, shotsRemaining);
        }

        return shotsRemoved;
    }

    /**
     * Removes ammo from the campaign, if available.
     *
     * @param ammoType    The type of ammo to remove.
     * @param shotsNeeded The number of rounds of ammo needed.
     *
     * @return The number of rounds of ammo removed from the campaign. This value may be less than or equal to
     *       {@code shotsNeeded}.
     */
    public int removeAmmo(AmmoType ammoType, int shotsNeeded) {
        return removeAmmo(getWarehouse(), ammoType, shotsNeeded);
    }

    /**
     * Remove ammo directly from an AmmoStorage part, using the given warehouse for cleanup.
     */
    private int removeAmmo(LocalWarehouse warehouse, @Nullable AmmoStorage ammoStorage, int shotsNeeded) {
        if (ammoStorage == null) {
            return 0;
        }

        if (ammoStorage.getShots() == 0) {
            // Clean up empty AmmoStorage that shouldn't exist in the warehouse
            warehouse.removePart(ammoStorage);
            return 0;
        }

        // We've got at least one round of ammo,
        // so calculate how many shots we can take
        // from this AmmoStorage.
        int shotsRemoved = Math.min(ammoStorage.getShots(), shotsNeeded);

        // Update the number of rounds available ...
        ammoStorage.changeShots(-shotsRemoved);
        if (ammoStorage.getShots() == 0) {
            // ... and remove the part if we've run out.
            warehouse.removePart(ammoStorage);
        } else {
            MekHQ.triggerEvent(new PartChangedEvent(ammoStorage));
        }

        return shotsRemoved;
    }

    /**
     * Removes compatible ammo from a specific warehouse, if available.
     *
     * @param warehouse   The warehouse to remove ammo from.
     * @param ammoType    The type of ammo to remove.
     * @param shotsNeeded The number of rounds of ammo needed.
     *
     * @return The number of rounds of ammo removed. This value may be less than or equal to {@code shotsNeeded}.
     */
    public int removeCompatibleAmmo(LocalWarehouse warehouse, AmmoType ammoType, int shotsNeeded) {
        Objects.requireNonNull(ammoType);

        if (shotsNeeded <= 0) {
            return 0;
        }

        int shotsRemoved = 0;

        List<AmmoStorage> compatibleAmmo = findCompatibleSpareAmmo(warehouse, ammoType);
        for (AmmoStorage compatible : compatibleAmmo) {
            if (shotsRemoved >= shotsNeeded) {
                break;
            }

            int shotsAvailable = convertShots(compatible.getType(), compatible.getShots(), ammoType);
            if (shotsAvailable <= 0) {
                continue;
            }

            int compatibleShotsNeeded = convertShotsNeeded(ammoType, shotsNeeded, compatible.getType());
            int compatibleShotsRemoved = removeAmmo(warehouse, compatible, compatibleShotsNeeded);
            if (compatibleShotsRemoved > 0) {
                shotsRemoved += convertShots(compatible.getType(), compatibleShotsRemoved, ammoType);
            }
        }

        int unusedShots = shotsRemoved - shotsNeeded;
        if (unusedShots > 0) {
            addAmmo(warehouse, ammoType, unusedShots);
        }

        return Math.min(shotsNeeded, shotsRemoved);
    }

    /**
     * Removes compatible ammo from the campaign, if available.
     *
     * @param ammoType    The type of ammo to remove.
     * @param shotsNeeded The number of rounds of ammo needed.
     *
     * @return The number of rounds of ammo removed from the campaign. This value may be less than or equal to
     *       {@code shotsNeeded}.
     */
    public int removeCompatibleAmmo(AmmoType ammoType, int shotsNeeded) {
        return removeCompatibleAmmo(getWarehouse(), ammoType, shotsNeeded);
    }

    /**
     * Finds spare ammo of a given type in a specific warehouse, if any.
     */
    private @Nullable AmmoStorage findSpareAmmo(LocalWarehouse warehouse, AmmoType ammoType) {
        return (AmmoStorage) warehouse.findSparePart(part -> isAvailableAsSpareAmmo(part)
                                                                  &&
                                                                  ((AmmoStorage) part).isSameAmmoType(ammoType));
    }

    /**
     * Finds spare ammo of a given type, if any.
     *
     * @param ammoType The AmmoType to search for.
     *
     * @return The matching spare {@code AmmoStorage} part, otherwise {@code null}.
     */
    private @Nullable AmmoStorage findSpareAmmo(AmmoType ammoType) {
        return findSpareAmmo(getWarehouse(), ammoType);
    }

    /**
     * Find compatible ammo in a specific warehouse.
     */
    private List<AmmoStorage> findCompatibleSpareAmmo(LocalWarehouse warehouse, AmmoType ammoType) {
        List<AmmoStorage> compatibleAmmo = new ArrayList<>();
        warehouse.forEachSparePart(part -> {
            if (!isAvailableAsSpareAmmo(part)) {
                return;
            }

            AmmoStorage spare = (AmmoStorage) part;
            if (spare.isSameAmmoType(ammoType)) {
                return;
            }

            if (spare.isCompatibleAmmo(ammoType) && (spare.getShots() > 0)) {
                compatibleAmmo.add(spare);
            }
        });

        return compatibleAmmo;
    }

    /**
     * Find compatible ammo in the warehouse.
     *
     * @param ammoType The AmmoType to search for compatible types.
     *
     * @return A list of spare {@code AmmoStorage} parts in the warehouse.
     */
    private List<AmmoStorage> findCompatibleSpareAmmo(AmmoType ammoType) {
        return findCompatibleSpareAmmo(getWarehouse(), ammoType);
    }

    /**
     * Converts shots from one ammo type to another. NB: it is up to the caller to ensure the ammo types are
     * compatible.
     *
     * @param from  The AmmoType for which {@code shots} represents.
     * @param shots The number of shots of {@code from}.
     * @param to    The AmmoType which {@code shots} should be converted to.
     *
     * @return The value of {@code shots} when converted to a specific AmmoType.
     */
    public static int convertShots(AmmoType from, int shots, AmmoType to) {
        if (shots <= 0) {
            return 0;
        }

        int fromRackSize = Math.max(from.getRackSize(), 1);
        int toRackSize = Math.max(to.getRackSize(), 1);
        if (fromRackSize == toRackSize) {
            // Exactly compatible rack sizes
            return shots;
        }

        // Convert the shots (rounding down)
        return (shots * fromRackSize) / toRackSize;
    }

    /**
     * Calculates the shots needed when converting from a source ammo to a target ammo. NB: it is up to the caller to
     * ensure the ammo types are compatible.
     *
     * @param target      The target ammo type.
     * @param shotsNeeded The number of shots needed in the target ammo type.
     * @param source      The source ammo type.
     *
     * @return The number of shots needed from the source ammo type.
     */
    public static int convertShotsNeeded(AmmoType target, int shotsNeeded, AmmoType source) {
        if (shotsNeeded <= 0) {
            return 0;
        }

        int targetRackSize = Math.max(target.getRackSize(), 1);
        int sourceRackSize = Math.max(source.getRackSize(), 1);
        if (targetRackSize == sourceRackSize) {
            // Exactly compatible rack sizes
            return shotsNeeded;
        }

        // Calculate the converted shots needed (rounding up)

        return (shotsNeeded * targetRackSize - 1) / sourceRackSize + 1;
    }

    /**
     * Gets the amount of ammo available of a given type.
     *
     * @param ammoType The type of ammo.
     *
     * @return The number of shots available of the given ammo type.
     */
    public int getAmmoAvailable(AmmoType ammoType) {
        return getAmmoAvailable(getWarehouse(), ammoType);
    }

    /**
     * Gets the amount of ammo of a given type available in a warehouse, such as a base's.
     *
     * @param warehouse The warehouse to count in; the main force's when {@code null}.
     * @param ammoType  The type of ammo.
     *
     * @return The number of shots available of the given ammo type.
     */
    public int getAmmoAvailable(@Nullable LocalWarehouse warehouse, AmmoType ammoType) {
        Objects.requireNonNull(ammoType);
        LocalWarehouse stock = (warehouse != null) ? warehouse : getWarehouse();

        if (!getCampaignOptions().get(CampaignOption.USE_AMMO_BY_TYPE)) {
            // We can't just use findSpareAmmo, that will return the first
            // matching ammo. There may be multiple instances of matching
            // ammo that have different qualities, so we should return
            // all of those counts as viable and not just the first we find.
            return stock
                         .streamSpareParts()
                         .filter(ForceQuartermaster::isAvailableAsSpareAmmo)
                         .mapToInt(part -> {
                             AmmoStorage spare = (AmmoStorage) part;
                             if (spare.isSameAmmoType(ammoType)) {
                                 return spare.getShots();
                             }
                             return 0;
                         })
                         .sum();

        } else {
            // If we're using ammo by type, stream through all
            // the ammo that matches strictly or is compatible.
            return stock
                         .streamSpareParts()
                         .filter(ForceQuartermaster::isAvailableAsSpareAmmo)
                         .mapToInt(part -> {
                             AmmoStorage spare = (AmmoStorage) part;
                             if (spare.isSameAmmoType(ammoType)) {
                                 return spare.getShots();
                             } else if (spare.isCompatibleAmmo(ammoType)) {
                                 return convertShots(spare.getType(), spare.getShots(), ammoType);
                             }
                             return 0;
                         })
                         .sum();
        }
    }

    /**
     * Gets a value indicating whether a given {@code Part} is available for use as spare ammo.
     *
     * @param part The part to check if it can be used as spare ammo.
     */
    private static boolean isAvailableAsSpareAmmo(@Nullable Part part) {
        return (part instanceof AmmoStorage)
                     && part.isOnHand()
                     && !part.isReservedForRefit();
    }

    /**
     * Gets the amount of ammo available of a given type.
     *
     * @param ammoType The type of ammo.
     *
     * @return The number of shots available of the given ammo type.
     */
    public int getAmmoAvailable(AmmoType ammoType, InfantryWeapon weaponType) {
        return getAmmoAvailable(getWarehouse(), ammoType, weaponType);
    }

    /**
     * Gets the amount of infantry ammo of a given type available in a warehouse, such as a base's.
     *
     * @param warehouse  The warehouse to count in; the main force's when {@code null}.
     * @param ammoType   The type of ammo.
     * @param weaponType The infantry weapon using the ammo.
     *
     * @return The number of shots available of the given ammo type.
     */
    public int getAmmoAvailable(@Nullable LocalWarehouse warehouse, AmmoType ammoType, InfantryWeapon weaponType) {
        Objects.requireNonNull(ammoType);

        LocalWarehouse stock = (warehouse != null) ? warehouse : getWarehouse();
        InfantryAmmoStorage spare = findSpareAmmo(stock, ammoType, weaponType);
        return (spare != null) ? spare.getShots() : 0;
    }

    /**
     * Finds spare infantry ammo of a given type in a specific warehouse, if any.
     */
    private @Nullable InfantryAmmoStorage findSpareAmmo(LocalWarehouse warehouse, AmmoType ammoType,
          InfantryWeapon weaponType) {
        return (InfantryAmmoStorage) warehouse.findSparePart(part -> {
            if (!(part instanceof InfantryAmmoStorage) || !isAvailableAsSpareAmmo(part)) {
                return false;
            }
            return ((InfantryAmmoStorage) part).isSameAmmoType(ammoType, weaponType);
        });
    }

    /**
     * Removes infantry ammo from a specific warehouse, if available.
     *
     * @param warehouse      The warehouse to remove ammo from.
     * @param ammoType       The type of ammo to remove.
     * @param infantryWeapon The infantry weapon using the ammo.
     * @param shotsNeeded    The number of rounds of ammo needed.
     *
     * @return The number of rounds of ammo removed. This value may be less than or equal to {@code shotsNeeded}.
     */
    public int removeAmmo(LocalWarehouse warehouse, AmmoType ammoType, InfantryWeapon infantryWeapon, int shotsNeeded) {
        Objects.requireNonNull(ammoType);

        if (shotsNeeded <= 0) {
            return 0;
        }

        InfantryAmmoStorage ammoStorage = findSpareAmmo(warehouse, ammoType, infantryWeapon);
        return removeAmmo(warehouse, ammoStorage, shotsNeeded);
    }

    /**
     * Removes infantry ammo from the campaign, if available.
     *
     * @param ammoType       The type of ammo to remove.
     * @param infantryWeapon The infantry weapon using the ammo.
     * @param shotsNeeded    The number of rounds of ammo needed.
     *
     * @return The number of rounds of ammo removed from the campaign. This value may be less than or equal to
     *       {@code shotsNeeded}.
     */
    public int removeAmmo(AmmoType ammoType, InfantryWeapon infantryWeapon, int shotsNeeded) {
        return removeAmmo(getWarehouse(), ammoType, infantryWeapon, shotsNeeded);
    }

    /**
     * Denotes that a part in-transit has arrived. Should be called when a part goes from 1 daysToArrival to zero.
     *
     * @param part The part which has arrived.
     */
    public void arrivePart(Part part) {
        Objects.requireNonNull(part);

        // Parts on a unit do not need to be reported as being "arrived",
        // the unit itself will receive an arrival event.
        if (part.getUnit() != null) {
            return;
        }

        part.setDaysToArrival(0);

        // TODO: move to an event listener, but ensure PartArrivedEvent
        //       includes the quantity which arrived rather than the
        //       quantity in the warehouse.
        campaign().addReport(ACQUISITIONS, part.getArrivalReport());

        // Add the part back to the Warehouse it belongs to, asking that it be merged with
        // any existing spare part. Use the part's own warehouse (e.g., a base warehouse)
        // rather than always defaulting to the campaign's main warehouse.
        LocalWarehouse target = (part.getWarehouse() != null) ? part.getWarehouse() : getWarehouse();
        part = target.addPart(part, true);
        MekHQ.triggerEvent(new PartArrivedEvent(part));
    }

    public boolean buyUnit(Entity en, int days) {
        return buyUnit(en, days, 1.0);
    }

    /**
     * Tries to buy a unit.
     *
     * @param en              The entity which represents the unit.
     * @param days            The number of days until the new unit arrives.
     * @param valueMultiplier A multiplier to apply to the unit's value.
     *
     * @return True if the unit was purchased, otherwise false.
     */
    public boolean buyUnit(Entity en, int days, double valueMultiplier) {
        Objects.requireNonNull(en);

        PartQuality quality = PartQuality.QUALITY_D;

        if (campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_UNIT_QUALITIES)) {
            quality = Unit.getRandomUnitQuality(0);
        }

        if (getCampaignOptions().get(CampaignOption.PAY_FOR_UNITS)) {
            double contractMultiplier = campaign().getPlayerForce().getPurchaseCostMultiplier(campaign().getActiveContracts());
            Money cost = new Unit(en, campaign()).getPurchaseCost()
                               .multipliedBy(valueMultiplier)
                               .multipliedBy(contractMultiplier);
            if (campaign().getPlayerForce()
                      .getFinances()
                      .debit(TransactionType.UNIT_PURCHASE, campaign().getLocalDate(),
                  cost, "Purchased " + en.getShortName())) {

                Unit unit = campaign().addNewUnit(en, false, days, quality, UnitAcquisitionType.PURCHASED);
                unit.setAmountPaid(cost);

                return true;
            } else {
                return false;
            }
        } else {
            campaign().addNewUnit(en, false, days, quality, UnitAcquisitionType.PURCHASED);
            return true;
        }
    }

    /**
     * Cancels the order for a unit that has not arrived yet, refunding the campaign's cancelled order share of what was
     * actually paid for it. A unit that cost nothing, such as a free order or salvage, refunds nothing.
     *
     * @param unit The unit whose order is cancelled.
     */
    public void cancelUnitOrder(Unit unit) {
        Objects.requireNonNull(unit);

        Money refund = getCancelledOrderRefund(unit.getAmountPaid());
        // a unit the campaign cannot find is not cancelled, so nothing is refunded for it
        if (campaign().removeUnit(unit.getId()) && refund.isPositive()) {
            campaign().getPlayerForce().getFinances().credit(TransactionType.UNIT_PURCHASE, campaign().getLocalDate(),
                  refund, getFormattedTextAt(FINANCES_RESOURCE_BUNDLE, "CancelledOrder.finances", unit.getName()));
        }
    }

    /**
     * Cancels the order for a stack of parts that has not arrived yet, refunding the campaign's cancelled order share
     * of what was actually paid for it. Parts that cost nothing refund nothing.
     *
     * @param part The in-transit stack whose order is cancelled.
     */
    public void cancelPartOrder(Part part) {
        Objects.requireNonNull(part);

        Money refund = getCancelledOrderRefund(part.getAmountPaid());
        // a stack already cancelled or merged into another is not removed, so nothing is refunded for it
        if (getWarehouse().removePart(part) && refund.isPositive()) {
            campaign().getPlayerForce().getFinances().credit(TransactionType.EQUIPMENT_PURCHASE,
                  campaign().getLocalDate(), refund,
                  getFormattedTextAt(FINANCES_RESOURCE_BUNDLE, "CancelledOrder.finances", part.getName()));
        }
    }

    private Money getCancelledOrderRefund(Money amountPaid) {
        return amountPaid.multipliedBy(getCampaignOptions().get(CampaignOption.CANCELLED_ORDER_REFUND_MULTIPLIER));
    }

    /**
     * Sells a unit.
     *
     * @param unit The unit to sell.
     */
    public void sellUnit(Unit unit) {
        Objects.requireNonNull(unit);

        Money sellValue = unit.getSalePrice();

        // a unit the campaign cannot find is not sold, so nothing is paid for it
        if (campaign().removeUnit(unit.getId())) {
            campaign().getPlayerForce().getFinances().credit(TransactionType.UNIT_SALE, campaign().getLocalDate(),
                  sellValue, getFormattedTextAt(FINANCES_RESOURCE_BUNDLE, "UnitSale.finances", unit.getName()));
        }
    }

    /**
     * Sell all the parts on hand.
     *
     * @param part The part to sell.
     */
    public void sellPart(Part part) {
        Objects.requireNonNull(part);

        if (part instanceof AmmoStorage) {
            sellAmmo((AmmoStorage) part);
            return;
        } else if (part instanceof Armor) {
            sellArmor((Armor) part);
            return;
        }

        sellPart(part, part.getQuantity());
    }

    /**
     * Sell one or more units of a part.
     *
     * @param part     The part to sell.
     * @param quantity The amount to sell of the part.
     */
    public void sellPart(Part part, int quantity) {
        Objects.requireNonNull(part);

        if (part instanceof AmmoStorage) {
            sellAmmo((AmmoStorage) part, quantity);
            return;
        } else if (part instanceof Armor) {
            sellArmor((Armor) part, quantity);
            return;
        }

        if (!isForSale(part)) {
            return;
        }

        // Do not sell more than we have
        quantity = Math.min(quantity, part.getQuantity());
        if (quantity <= 0) {
            return;
        }

        Money cost = part.getSalePrice().multipliedBy(quantity);
        String plural = "";
        if (quantity > 1) {
            plural = "s";
        }

        campaign().getPlayerForce().getFinances().credit(TransactionType.EQUIPMENT_SALE, campaign().getLocalDate(),
              cost, "Sale of " + quantity + " " + part.getName() + plural);

        warehouseFor(part).removePart(part, quantity);
    }

    /**
     * Only a spare can be sold. A part on a unit, reserved or being worked on is not for sale: paying for it would
     * leave the part where it is as well.
     *
     * @return {@code true} if the part is a spare
     */
    private boolean isForSale(Part part) {
        if (!part.isSpare()) {
            LOGGER.warn("[Quartermaster] {} was not sold: it is not a spare", part.getName());
            return false;
        }
        return true;
    }

    /**
     * Sell all the ammo on hand.
     *
     * @param ammo The ammo to sell.
     */
    public void sellAmmo(AmmoStorage ammo) {
        Objects.requireNonNull(ammo);

        sellAmmo(ammo, ammo.getShots());
    }

    /**
     * Sell one or more shots of ammo.
     *
     * @param ammo  The ammo to sell.
     * @param shots The number of shots of ammo to sell.
     */
    public void sellAmmo(AmmoStorage ammo, int shots) {
        Objects.requireNonNull(ammo);
        if (!isForSale(ammo)) {
            return;
        }

        // Do not sell more than we have
        shots = Math.min(shots, ammo.getShots());
        if (shots <= 0) {
            return;
        }

        // How much are we selling?
        double saleProportion = (shots / (double) ammo.getShots());
        if (shots == ammo.getShots()) {
            // Correct for rounding errors
            saleProportion = 1.0;
        }

        Money cost = ammo.getSalePrice().multipliedBy(saleProportion);

        campaign().getPlayerForce().getFinances().credit(TransactionType.EQUIPMENT_SALE, campaign().getLocalDate(),
              cost, "Sale of " + shots + " " + ammo.getName());

        warehouseFor(ammo).removeAmmo(ammo, shots);
    }

    /**
     * Sell all the armor on hand.
     *
     * @param armor The armor to sell.
     */
    public void sellArmor(Armor armor) {
        Objects.requireNonNull(armor);

        sellArmor(armor, armor.getAmount());
    }

    /**
     * Sell one or more points of armor
     *
     * @param armor  The armor to sell.
     * @param points The number of points of armor to sell.
     */
    public void sellArmor(Armor armor, int points) {
        Objects.requireNonNull(armor);
        if (!isForSale(armor)) {
            return;
        }

        // Do not sell more than we have
        points = Math.min(points, armor.getAmount());
        if (points <= 0) {
            return;
        }

        // How much are we selling?
        double saleProportion = ((double) points / armor.getAmount());
        if (points == armor.getAmount()) {
            // Correct for rounding errors
            saleProportion = 1.0;
        }

        Money cost = armor.getSalePrice().multipliedBy(saleProportion);

        campaign().getPlayerForce().getFinances().credit(TransactionType.EQUIPMENT_SALE, campaign().getLocalDate(),
              cost, "Sale of " + points + " " + armor.getName());

        warehouseFor(armor).removeArmor(armor, points);
    }

    /**
     * Removes one or more parts from its OmniPod.
     *
     * @param part The OmniPodded part.
     */
    public void remotePartFromPod(Part part) {
        Objects.requireNonNull(part);

        remotePartFromPod(part, part.getQuantity());
    }

    /**
     * Removes one or more parts from its OmniPod.
     *
     * @param part     The OmniPodded part.
     * @param quantity The number of OmniPodded parts to de-pod.
     */
    public void remotePartFromPod(Part part, int quantity) {
        Objects.requireNonNull(part);

        if (!part.isOmniPodded()) {
            // We cannot de-pod non-OmniPodded parts.
            return;
        }

        // We cannot de-pod any more than we have
        quantity = Math.min(quantity, part.getQuantity());
        if (quantity <= 0) {
            return;
        }

        // Create a copy of the part that is no longer in an OmniPod.
        Part unpodded = part.clone();
        unpodded.setOmniPodded(false);

        // Create a new OmniPod part to hold a part of this type
        OmniPod pod = new OmniPod(unpodded, campaign());

        // The part and its pod stay in the warehouse the podded part was in, which may be a base's
        LocalWarehouse warehouse = warehouseFor(part);
        while (quantity > 0) {
            // Now when we 'de-pod' the part we add to the warehouse
            // the part itself and the OmniPod which held the part.
            addPart(unpodded.clone(), 0, false, warehouse);
            addPart(pod.clone(), 0, false, warehouse);

            part.changeQuantity(-1);
            quantity--;
        }

        // Part::decrementQuantity will handle PartRemovedEvent
        // if the part reaches 0 quantity, otherwise we need to
        // send along the PartChangedEvent if some parts remain.
        if (part.getQuantity() > 0) {
            MekHQ.triggerEvent(new PartChangedEvent(part));
        }
    }

    /**
     * Tries to buy a refurbishment for a given part.
     *
     * @param part The part being refurbished.
     *
     * @return True if the refurbishment was purchased, otherwise false.
     */
    public boolean buyRefurbishment(Part part) {
        if (getCampaignOptions().get(CampaignOption.PAY_FOR_PARTS)) {
            return campaign().getPlayerForce().getFinances().debit(TransactionType.EQUIPMENT_PURCHASE,
                  campaign().getLocalDate(), getRefurbishmentCost(part),
                  "Purchase of " + part.getName());
        } else {
            return true;
        }
    }

    /**
     * Gets what a refurbishment costs the force, including any contract purchase cost multiplier.
     *
     * @param part The refurbishment to price.
     *
     * @return The price, or zero when the campaign does not pay for parts.
     */
    public Money getRefurbishmentCost(Part part) {
        if (!getCampaignOptions().get(CampaignOption.PAY_FOR_PARTS)) {
            return Money.zero();
        }
        double contractMultiplier = campaign().getPlayerForce().getPurchaseCostMultiplier(campaign().getActiveContracts());
        Money cost = part.getActualValue().multipliedBy(contractMultiplier);
        if (part instanceof Refit) {
            cost = cost.multipliedBy(PlanetaryCostReductions.getRepairAndRefitMultiplier(campaign()));
        }
        return cost;
    }

    /**
     * Tries to buy a part arriving in a given number of days.
     *
     * @param part        The part to buy.
     * @param transitDays The number of days until the new part arrives.
     *
     * @return True if the part was purchased, otherwise false.
     */
    public boolean buyPart(Part part, int transitDays) {
        return buyPart(part, 1.0, transitDays);
    }

    /**
     * Tries to buy a part with a cost multiplier, arriving in a given number of days.
     *
     * @param part           The part to buy.
     * @param costMultiplier The cost multiplier for the purchase.
     * @param transitDays    The number of days until the new part arrives.
     *
     * @return True if the part was purchased, otherwise false.
     */
    public boolean buyPart(Part part, double costMultiplier, int transitDays) {
        return buyPart(part, costMultiplier, transitDays, null);
    }

    /**
     * Tries to buy a part with a cost multiplier, arriving in a given number of days, delivered to a specific
     * warehouse.
     *
     * @param part           The part to buy.
     * @param costMultiplier The cost multiplier for the purchase.
     * @param transitDays    The number of days until the new part arrives.
     * @param target         The warehouse to deliver to, or {@code null} to use the part's own location.
     *
     * @return True if the part was purchased, otherwise false.
     */
    public boolean buyPart(Part part, double costMultiplier, int transitDays, @Nullable LocalWarehouse target) {
        Objects.requireNonNull(part);

        if (getCampaignOptions().get(CampaignOption.PAY_FOR_PARTS)) {
            double contractMultiplier = campaign().getPlayerForce().getPurchaseCostMultiplier(campaign().getActiveContracts());
            Money cost = part.getPurchaseCost()
                               .multipliedBy(costMultiplier)
                               .multipliedBy(contractMultiplier);

            if (campaign().getPlayerForce().getFinances().debit(TransactionType.EQUIPMENT_PURCHASE,
                  campaign().getLocalDate(), cost, "Purchase of " + part.getName())) {
                // recorded before adding, so a part merged into a stack already on order adds its price to the stack's
                part.setAmountPaid(cost);
                addPart(part, transitDays, true, target);
                return true;
            } else {
                return false;
            }
        } else {
            addPart(part, transitDays, true, target);
            return true;
        }
    }
}
