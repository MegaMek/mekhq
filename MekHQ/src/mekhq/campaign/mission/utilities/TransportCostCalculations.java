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
package mekhq.campaign.mission.utilities;

import static java.lang.Math.ceil;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.lang.Math.round;
import static megamek.common.units.Jumpship.DRIVE_CORE_NONE;
import static mekhq.campaign.mission.contract.contractGeneration.AbstractContractDeterminationPay.DEFAULT_TRANSPORT_COST_MULTIPLIER;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.annotation.Nullable;
import megamek.codeUtilities.MathUtility;
import megamek.common.battleArmor.BattleArmor;
import megamek.common.bays.BattleArmorBay;
import megamek.common.bays.Bay;
import megamek.common.bays.InfantryBay;
import megamek.common.units.Entity;
import megamek.common.units.Infantry;
import megamek.common.units.Jumpship;
import megamek.common.units.LandAirMek;
import megamek.common.units.PlatoonType;
import megamek.common.units.SpaceStation;
import megamek.logging.MMLogger;
import mekhq.campaign.JumpPath;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.chaosCampaign.ChaosCampaignUtilities;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.mission.contract.contractGeneration.ChaosContractDeterminationScale;
import mekhq.campaign.parts.Part;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.unit.CargoStatistics;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.PlanetarySystem;

/**
 * Calculates the transport a force lacks and what its jumps cost.
 *
 * <p>The requirements (DropShip bays, JumpShip collars, cargo space and passenger berths the force must hire) follow
 * BattleTech Campaign Operations, pg 43. Each is weighted by its Campaign Operations daily hire rate, which is used only
 * to work out how much of the force's transport has to be hired: its transport need.</p>
 *
 * <p>The money charged for travel follows the Chaos Campaign (Hot Spots: Draconis Reach first printing pg 26): a
 * journey of one or more jumps costs 50 support points plus 50 support points per jump, per point of travel Scale,
 * multiplied by the transport need. The flat part is a {@link #getJourneyFee journey fee} paid once per journey; the
 * rest is the {@link #getCostPerJump cost per jump}. A force that carries itself pays nothing, and travel within a
 * system is free. Contract transport pay is worked out from the same cost, so the employer reimburses what the trip
 * actually costs.</p>
 *
 * <p>Usage: create an instance for the traveling units, personnel and spare parts, then call
 * {@link #calculateJourneyCost(CampaignOptions, int)}, {@link #getJourneyFee(CampaignOptions)} or
 * {@link #getCostPerJump(CampaignOptions)}.</p>
 *
 * <p><b>A Rules Note:</b> The rules state that Space Stations must be shut down for jump transit. We received a
 * rule clarification that this was intended to take them out of combat and not render them wholly inoperable for
 * purposes of transport calculations. Therefore, they continue to provide bay and personnel transportation. This was
 * not an official rules forum clarification, but did come from the CGL 'space guru' Mike Miller, so is as official as
 * we'll get.</p>
 *
 * @author Illiani
 * @since 50.10
 */
public class TransportCostCalculations {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.TransportCostCalculations";
    private static final MMLogger LOGGER = MMLogger.create(TransportCostCalculations.class);

    // Most costs are listed as per month. There are n days in the average month. Therefore, the cost/day is the base
    // cost divided by n.
    public static final double PER_DAY_DIVIDER = 30.436875;
    // Collar hiring is per week. There are 7 days in a week. Therefore, the cost/day is the base cost divided by 7
    private static final double PER_DAY_WEEK = 7.0;

    static final double COLLARS_PER_JUMPSHIP = 4.0;

    // The flat part of a journey's cost, in support points per point of travel Scale (Draconis Reach first printing
    // pg 26)
    static final int JOURNEY_FEE_SUPPORT_POINTS = 50;

    // This value is derived from the Union (2708). We do make some assumptions, however. Namely, we assume that the
    // player is always able to find a DropShip that has the exact bay types they need. Use of this magical DropShip
    // allows us to greatly simplify the amount of processing. It also helps make the logic easier for players to
    // understand.
    static final double BAYS_PER_DROPSHIP = 14.0;
    // This value is derived from the Union (2708) (Cargo).
    static final double CARGO_PER_DROPSHIP = 1874.5;

    // These values are taken from CamOps pg 43.
    static final double JUMP_SHIP_COLLAR_COST = 100000 / PER_DAY_WEEK; // Collar prices are per week
    static final double SMALL_CRAFT_COST = 100000 / PER_DAY_DIVIDER;
    static final double MEK_COST = 50000 / PER_DAY_DIVIDER;
    static final double ASF_COST = 50000 / PER_DAY_DIVIDER;
    static final double SUPER_HEAVY_VEHICLE_COST = 100000 / PER_DAY_DIVIDER;
    static final double HEAVY_VEHICLE_COST = 50000 / PER_DAY_DIVIDER;
    static final double LIGHT_VEHICLE_COST = 25000 / PER_DAY_DIVIDER;
    static final double INFANTRY_COST = 100000 / PER_DAY_DIVIDER;
    static final double BATTLE_ARMOR_COST = 100000 / PER_DAY_DIVIDER;
    static final double PROTOMEK_COST = 100000 / PER_DAY_DIVIDER;
    static final double OTHER_UNIT_COST = 50000 / PER_DAY_DIVIDER; // (Unofficial)
    static final double CARGO_PER_TON_COST = 100000 / 1200.0 / PER_DAY_DIVIDER;


    // Some bays can accept multiple units. These values are based on the bay sizes of various DropShips. Largely
    // Unions and union equivalents.
    static final int PLATOONS_PER_BAY = 4;
    static final int BATTLE_ARMOR_SQUADS_PER_BAY = 4;
    static final int PROTOMEKS_PER_BAY = 5;
    static final double SPACE_STATION_ADAPTOR_COLLAR_NEED_DIVIDER = 50000.0; // StratOps pg 55
    static final double SPACE_STATION_MODULAR_COLLAR_NEED_DIVIDER = 100000.0; // StratOps pg 55

    // The only canon passenger DropShip is the Princess Luxury Liner. However, hiring one using CamOps rules proves
    // unreasonably expensive. Therefore, we're instead assuming that the player can find retrofit DropShips that has
    // passenger 'bays' that roughly equate to 15 passengers per bay. This number was determined by taking the
    // passenger capacity of the Princess Luxury Liner and dividing it by the number of bays in our magical DropShip.
    // We then assume a passenger bay cost is about the same as an Infantry Platoon bay. Presumably with nice
    // accommodations, which is why fewer people can fit.
    static final double PASSENGERS_PER_BAY = 15;
    // Hiring a Princess for dependents proved to be insanely expensive. So we're instead assuming
    static final double PASSENGERS_COST = INFANTRY_COST;

    // An unused unit bay can be filled with cargo instead. The cargo it holds is based on the bay's capacity, not its
    // weight: the maximum tonnage of the unit, or troopers, it could have held (TechManual Transport Bays table).
    static final double SMALL_CRAFT_BAY_CARGO_TONNAGE = 200.0;
    static final double ASF_BAY_CARGO_TONNAGE = 100.0;
    static final double MEK_BAY_CARGO_TONNAGE = 100.0;
    static final double SUPER_HEAVY_VEHICLE_BAY_CARGO_TONNAGE = 200.0;
    static final double HEAVY_VEHICLE_BAY_CARGO_TONNAGE = 100.0;
    static final double LIGHT_VEHICLE_BAY_CARGO_TONNAGE = 50.0;
    static final double PROTOMEK_BAY_CARGO_TONNAGE = 15.0; // Per ProtoMek
    // Battle Armor bays hold 2 tons of bay per trooper (BattleArmorBay#getWeight), and the heaviest suits weigh 2 tons,
    // so bay tonnage and capacity tonnage are the same
    static final double BATTLE_ARMOR_BAY_TONNAGE_PER_TROOPER = 2.0;
    static final int CONVENTIONAL_INFANTRY_TROOPERS_PER_PLATOON_SLOT = 30;
    static final int MECHANIZED_INFANTRY_TROOPERS_PER_SQUAD_SLOT = 7;
    // The heaviest base trooper weight for each platoon type, from the conventional infantry construction rules
    static final double FOOT_TROOPER_TONNAGE = 0.085;
    static final double JUMP_TROOPER_TONNAGE = 0.165;
    static final double MOTORIZED_TROOPER_TONNAGE = 0.195;
    static final double MECHANIZED_TROOPER_TONNAGE = 1.9; // VTOL

    private final Collection<Unit> travelingUnits;
    private final Collection<Person> travelingPersonnel;
    private final Collection<Part> travelingSpareParts;
    /** When set, the force's own bays, cargo holds, berths and docking collars are ignored, as if it owned none. */
    private final boolean ignoreOwnedTransport;
    private Set<Unit> unitsToMothball = Set.of();

    private double additionalCargoSpaceRequired;
    private double spareBayCargoCapacity;
    private double cargoBayCost;
    private double tetrisMasterMultiplier = 1.0;
    private int requiredCargoDropShips;

    private int additionalSmallCraftBaysRequired;
    private double additionalSmallCraftBaysCost;
    private int additionalASFBaysRequired;
    private double additionalASFBaysCost;
    private int additionalMekBaysRequired;
    private double additionalMekBaysCost;
    private int additionalSuperHeavyVehicleBaysRequired;
    private double additionalSuperHeavyVehicleBaysCost;
    private int additionalHeavyVehicleBaysRequired;
    private double additionalHeavyVehicleBaysCost;
    private int additionalLightVehicleBaysRequired;
    private double additionalLightVehicleBaysCost;
    private int additionalProtoMekBaysRequired;
    private double additionalProtoMekBaysCost;
    private int additionalBattleArmorBaysRequired;
    private double additionalBattleArmorBaysCost;
    private int additionalInfantryBaysRequired;
    private double additionalInfantryBaysCost;
    private double additionalOtherUnitBaysCost;
    private int additionalPassengerBaysRequired;
    private double additionalPassengerBaysCost;

    private int totalAdditionalBaysRequired;
    private int additionalDropShipsRequired;
    private int additionalCollarsRequired;
    private double dockingCollarCost;
    private double jumpShipsRequired;

    private int dropShipCount;
    private int smallCraftCount;
    private int superHeavyVehicleCount;
    private int heavyVehicleCount;
    private int lightVehicleCount;
    private int mekCount;
    private int asfCount;
    private int lamCount;
    private int protoMekCount;
    private int battleArmorCount;
    private int infantryCount;
    private final Map<PlatoonType, Double> infantryBayTonnageRequired = new EnumMap<>(PlatoonType.class);
    private double battleArmorBayTonnageRequired;
    private int otherUnitCount;

    /** The Campaign Operations daily hire cost of the transport the force lacks; see {@link #calculateRequirements()} */
    private Money dailyHireCost = null;
    private boolean areRequirementsCalculated;
    private Double transportNeed = null;
    private Integer travelingBattleValue = null;

    /**
     * @return the Campaign Operations daily hire cost of the transport the force lacks, or {@code null} if
     *       {@link #calculateRequirements()} hasn't been run
     */
    @Nullable Money getDailyHireCost() {
        return dailyHireCost;
    }

    void setDailyHireCost(Money dailyHireCost) {
        this.dailyHireCost = dailyHireCost;
    }

    public double getAdditionalCargoSpaceRequired() {
        return additionalCargoSpaceRequired;
    }

    /**
     * @return the cargo tonnage provided by unit bays that are not needed to transport units
     *
     * @author Illiani
     * @since 0.51.01
     */
    public double getSpareBayCargoCapacity() {
        return spareBayCargoCapacity;
    }

    public double getCargoBayCost() {
        return cargoBayCost;
    }

    public int getRequiredCargoDropShips() {
        return requiredCargoDropShips;
    }

    public int getAdditionalSmallCraftBaysRequired() {
        return additionalSmallCraftBaysRequired;
    }

    public double getAdditionalSmallCraftBaysCost() {
        return additionalSmallCraftBaysCost;
    }

    public int getAdditionalASFBaysRequired() {
        return additionalASFBaysRequired;
    }

    public double getAdditionalASFBaysCost() {
        return additionalASFBaysCost;
    }

    public int getAdditionalMekBaysRequired() {
        return additionalMekBaysRequired;
    }

    public double getAdditionalMekBaysCost() {
        return additionalMekBaysCost;
    }

    public int getAdditionalSuperHeavyVehicleBaysRequired() {
        return additionalSuperHeavyVehicleBaysRequired;
    }

    public double getAdditionalSuperHeavyVehicleBaysCost() {
        return additionalSuperHeavyVehicleBaysCost;
    }

    public int getAdditionalHeavyVehicleBaysRequired() {
        return additionalHeavyVehicleBaysRequired;
    }

    public double getAdditionalHeavyVehicleBaysCost() {
        return additionalHeavyVehicleBaysCost;
    }

    public int getAdditionalLightVehicleBaysRequired() {
        return additionalLightVehicleBaysRequired;
    }

    public double getAdditionalLightVehicleBaysCost() {
        return additionalLightVehicleBaysCost;
    }

    public int getAdditionalProtoMekBaysRequired() {
        return additionalProtoMekBaysRequired;
    }

    public double getAdditionalProtoMekBaysCost() {
        return additionalProtoMekBaysCost;
    }

    public int getAdditionalBattleArmorBaysRequired() {
        return additionalBattleArmorBaysRequired;
    }

    public double getAdditionalBattleArmorBaysCost() {
        return additionalBattleArmorBaysCost;
    }

    public int getAdditionalInfantryBaysRequired() {
        return additionalInfantryBaysRequired;
    }

    public double getAdditionalInfantryBaysCost() {
        return additionalInfantryBaysCost;
    }

    public double getAdditionalOtherUnitBaysCost() {
        return additionalOtherUnitBaysCost;
    }

    public int getAdditionalPassengerBaysRequired() {
        return additionalPassengerBaysRequired;
    }

    public double getAdditionalPassengerBaysCost() {
        return additionalPassengerBaysCost;
    }

    public int getTotalAdditionalBaysRequired() {
        return totalAdditionalBaysRequired;
    }

    public int getAdditionalDropShipsRequired() {
        return additionalDropShipsRequired;
    }

    void setAdditionalDropShipsRequired(int additionalDropShipsRequired) {
        this.additionalDropShipsRequired = additionalDropShipsRequired;
    }

    public int getAdditionalCollarsRequired() {
        return additionalCollarsRequired;
    }

    public double getDockingCollarCost() {
        return dockingCollarCost;
    }

    public double getJumpShipsRequired() {
        return jumpShipsRequired;
    }

    int getDropShipCount() {
        return dropShipCount;
    }

    void setDropShipCount(int dropShipCount) {
        this.dropShipCount = dropShipCount;
    }

    int getSmallCraftCount() {
        return smallCraftCount;
    }

    public void setSmallCraftCount(int smallCraftCount) {
        this.smallCraftCount = smallCraftCount;
    }

    int getSuperHeavyVehicleCount() {
        return superHeavyVehicleCount;
    }

    public void setSuperHeavyVehicleCount(int superHeavyVehicleCount) {
        this.superHeavyVehicleCount = superHeavyVehicleCount;
    }

    int getHeavyVehicleCount() {
        return heavyVehicleCount;
    }

    public void setHeavyVehicleCount(int heavyVehicleCount) {
        this.heavyVehicleCount = heavyVehicleCount;
    }

    int getLightVehicleCount() {
        return lightVehicleCount;
    }

    public void setLightVehicleCount(int lightVehicleCount) {
        this.lightVehicleCount = lightVehicleCount;
    }

    int getMekCount() {
        return mekCount;
    }

    public void setMekCount(int mekCount) {
        this.mekCount = mekCount;
    }

    int getLAMCount() {
        return lamCount;
    }

    public void setLAMCount(int lamCount) {
        this.lamCount = lamCount;
    }

    int getAsfCount() {
        return asfCount;
    }

    public void setASFCount(int asfCount) {
        this.asfCount = asfCount;
    }

    int getProtoMekCount() {
        return protoMekCount;
    }

    public void setProtoMekCount(int protoMekCount) {
        this.protoMekCount = protoMekCount;
    }

    int getBattleArmorCount() {
        return battleArmorCount;
    }

    public void setBattleArmorCount(int battleArmorCount) {
        this.battleArmorCount = battleArmorCount;
    }

    int getInfantryCount() {
        return infantryCount;
    }

    public void setInfantryCount(int infantryCount) {
        this.infantryCount = infantryCount;
    }

    public int getOtherUnitCount() {
        return otherUnitCount;
    }

    public void setOtherUnitCount(int otherUnitCount) {
        this.otherUnitCount = otherUnitCount;
    }

    /**
     * Constructs a new TransportCostCalculations class for evaluating transport requirements and jump costs.
     *
     * @param travelingUnits      The collection of {@link Unit}s being evaluated for transport.
     * @param travelingSpareParts The {@link Part} collection representing spare parts to be transported as cargo.
     * @param travelingPersonnel  The {@link Person} list representing personnel to be transported.
     *
     * @author Illiani
     * @since 50.10
     */
    public TransportCostCalculations(final Collection<Unit> travelingUnits, final Collection<Part> travelingSpareParts,
          final Collection<Person> travelingPersonnel) {
        this(travelingUnits, travelingSpareParts, travelingPersonnel, false);
    }

    private TransportCostCalculations(final Collection<Unit> travelingUnits,
          final Collection<Part> travelingSpareParts, final Collection<Person> travelingPersonnel,
          final boolean ignoreOwnedTransport) {
        this.travelingUnits = travelingUnits;
        this.travelingSpareParts = travelingSpareParts;
        this.travelingPersonnel = travelingPersonnel;
        this.ignoreOwnedTransport = ignoreOwnedTransport;

        setSPAValues();
    }

    /**
     * Prices the journey as if these units were already mothballed, for a projection made before they are: they travel
     * as cargo rather than in bays. Call it before anything is calculated.
     *
     * @param units the traveling units that will be mothballed before departure
     *
     * @return these calculations, for chaining
     */
    public TransportCostCalculations withUnitsMothballed(final Collection<Unit> units) {
        unitsToMothball = Set.copyOf(units);
        return this;
    }

    private boolean isMothballed(final Unit unit) {
        return unit.isMothballed() || unitsToMothball.contains(unit);
    }

    /**
     * Calculates the cargo tonnage provided by unit bays that are not needed to carry the supplied units. Each unused
     * bay contributes the maximum tonnage of the unit it could have held.
     *
     * @param units the units whose bays, and transport needs, are being considered
     *
     * @return the cargo tonnage available in unused unit bays
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static double calculateSpareBayCargoCapacity(final Collection<Unit> units) {
        TransportCostCalculations calculations = new TransportCostCalculations(units, List.of(), List.of());
        calculations.dailyHireCost = Money.zero();
        calculations.countUnitsByType();
        calculations.calculateAdditionalBayRequirementsFromUnits();
        return calculations.getSpareBayCargoCapacity();
    }

    /**
     * Calculates and sets the Tetris Master multiplier based on active personnel.
     *
     * <p>This method examines all active personnel in the provided collection and increments the
     * tetrisMasterMultiplier by 0.05 (5%) for each person who has the ADMIN_TETRIS_MASTER personnel option enabled. The
     * multiplier accumulates across all qualifying personnel.</p>
     *
     * @author Illiani
     * @since 0.50.10
     */
    private void setSPAValues() {
        for (Person person : travelingPersonnel) {
            if (person.getStatus().isActive() && person.isAdministrator()
                      && person.getOptions().booleanOption(PersonnelOptions.ADMIN_TETRIS_MASTER)) {
                tetrisMasterMultiplier += 0.05;
            }
        }
    }

    /**
     * Works out the transport the force lacks: the bays, cargo space, passenger berths, DropShips and docking collars it
     * must hire, and their Campaign Operations daily hire cost. Running it again does nothing, so callers can share
     * one set of calculations.
     *
     * @author Illiani
     * @since 50.10
     */
    public void calculateRequirements() {
        if (areRequirementsCalculated) {
            return;
        }
        areRequirementsCalculated = true;
        dailyHireCost = Money.zero();

        countUnitsByType();
        calculateAdditionalBayRequirementsFromUnits();
        // Must follow the bay calculations, as unused unit bays are made available for cargo
        calculateCargoRequirements();
        calculateAdditionalBayRequirementsFromPassengers(getTotalLargeCraftPassengerCapacity());
        additionalDropShipsRequired += (int) ceil(totalAdditionalBaysRequired / BAYS_PER_DROPSHIP);
        calculateAdditionalJumpCollarsRequirements();

        dailyHireCost = dailyHireCost.round();
    }

    /**
     * How much of its transport the force must hire: the daily hire cost of the transport it lacks, as a share of the
     * daily hire cost of all the transport it would need if it owned none. Its own DropShips still need docking
     * collars either way.
     *
     * @return the transport need, from {@code 0} (the force carries itself) to {@code 1} (it owns no transport)
     */
    public double getTransportNeed() {
        if (transportNeed == null) {
            calculateRequirements();
            TransportCostCalculations withoutOwnedTransport = new TransportCostCalculations(travelingUnits,
                  travelingSpareParts, travelingPersonnel, true).withUnitsMothballed(unitsToMothball);
            withoutOwnedTransport.calculateRequirements();

            double fullHireCost = withoutOwnedTransport.dailyHireCost.getAmount().doubleValue();
            double hireCost = dailyHireCost.getAmount().doubleValue();
            transportNeed = (fullHireCost <= 0) ? 0.0 : min(1.0, hireCost / fullHireCost);
        }
        return transportNeed;
    }

    /**
     * The Scale travel is priced at: the Battle Value of every traveling unit, mothballed and non-combat units
     * included, as all of them have to be moved. It is converted to Scale the way contract Scale is, and is never below
     * the smallest Scale; a force with nothing to move has no transport need, so it pays nothing anyway.
     *
     * @param useFractionalScale                whether the Fractional Scale option is set
     * @param convertSupportPointsToBattleValue whether the per-Scale battlefield support point allotment is folded into
     *                                          the per-Scale Battle Value
     *
     * @return the travel Scale
     */
    public double getTravelScale(boolean useFractionalScale, boolean convertSupportPointsToBattleValue) {
        double exactScale = ChaosContractDeterminationScale.convertBattleValueToExactScale(getTravelingBattleValue(),
              convertSupportPointsToBattleValue);
        double minimumScale = useFractionalScale ? ChaosContractDeterminationScale.MINIMUM_FRACTIONAL_SCALE : 1.0;
        return max(minimumScale, ChaosContractDeterminationScale.getEconomicScale(exactScale, useFractionalScale));
    }

    private int getTravelingBattleValue() {
        if (travelingBattleValue == null) {
            int total = 0;
            for (Unit unit : travelingUnits) {
                Entity entity = unit.getEntity();
                // Support carriers are an organisational wrapper, not a unit that is moved
                if (!unit.isCarrier() && (entity != null)) {
                    total += entity.calculateBattleValue(true, true);
                }
            }
            travelingBattleValue = total;
        }
        return travelingBattleValue;
    }

    /**
     * @param campaignOptions the campaign's options
     *
     * @return the travel Scale under the campaign's Scale options
     *
     * @see #getTravelScale(boolean, boolean)
     */
    public double getTravelScale(CampaignOptions campaignOptions) {
        return getTravelScale(campaignOptions.get(CampaignOption.USE_FRACTIONAL_SCALE),
              campaignOptions.get(CampaignOption.USE_CHAOS_SCALE_SUPPORT_POINT_CONVERSION));
    }

    /**
     * The cost of one jump for a force that owns no transport: 50 support points per point of travel Scale (Hot Spots:
     * Draconis Reach first printing pg 26).
     *
     * @param campaignOptions the campaign's options
     *
     * @return the cost of one jump before the transport need is applied
     */
    public Money getBaseCostPerJump(CampaignOptions campaignOptions) {
        return toMoney(campaignOptions, DEFAULT_TRANSPORT_COST_MULTIPLIER * getTravelScale(campaignOptions));
    }

    /**
     * @param campaignOptions the campaign's options
     *
     * @return the cost of one jump: the {@link #getBaseCostPerJump base cost} multiplied by the
     *       {@link #getTransportNeed() transport need}
     */
    public Money getCostPerJump(CampaignOptions campaignOptions) {
        return getBaseCostPerJump(campaignOptions).multipliedBy(getTransportNeed()).round();
    }

    /**
     * The flat part of a journey's cost for a force that owns no transport: 50 support points per point of travel
     * Scale, paid once for any journey of one or more jumps (Hot Spots: Draconis Reach first printing pg 26).
     *
     * @param campaignOptions the campaign's options
     *
     * @return the journey fee before the transport need is applied
     */
    public Money getBaseJourneyFee(CampaignOptions campaignOptions) {
        return toMoney(campaignOptions, JOURNEY_FEE_SUPPORT_POINTS * getTravelScale(campaignOptions));
    }

    /**
     * @param campaignOptions the campaign's options
     *
     * @return the flat fee paid once for any journey of one or more jumps: the {@link #getBaseJourneyFee base fee}
     *       multiplied by the {@link #getTransportNeed() transport need}
     */
    public Money getJourneyFee(CampaignOptions campaignOptions) {
        return getBaseJourneyFee(campaignOptions).multipliedBy(getTransportNeed()).round();
    }

    /**
     * Calculates the cost of a journey: the {@link #getJourneyFee journey fee} plus the
     * {@link #getCostPerJump cost per jump} for each jump. Only journeys with jumps are charged: travel within a system
     * is free.
     *
     * @param campaignOptions the campaign's options
     * @param jumps           the number of jumps in the journey
     *
     * @return the cost of the journey
     */
    public Money calculateJourneyCost(CampaignOptions campaignOptions, int jumps) {
        if (jumps <= 0) {
            return Money.zero();
        }
        return getJourneyFee(campaignOptions).plus(getCostPerJump(campaignOptions).multipliedBy(jumps));
    }

    /**
     * Calculates what is left to pay for a journey already under way. The {@link #getJourneyFee journey fee} was paid
     * when the force set out, so only the {@link #getCostPerJump cost per jump} of the remaining jumps counts.
     *
     * @param campaignOptions the campaign's options
     * @param remainingJumps  the number of jumps left in the journey
     *
     * @return the cost of the remaining jumps
     */
    public Money calculateRemainingJourneyCost(CampaignOptions campaignOptions, int remainingJumps) {
        if (remainingJumps <= 0) {
            return Money.zero();
        }
        return getCostPerJump(campaignOptions).multipliedBy(remainingJumps);
    }

    /**
     * Converts support points to money, at the Chaos Campaign rate when the campaign uses it and one for one
     * otherwise.
     */
    private static Money toMoney(CampaignOptions campaignOptions, double supportPoints) {
        if (!campaignOptions.get(CampaignOption.USE_CHAOS_SUPPORT_POINT_CONVERSION)) {
            return Money.of(supportPoints).round();
        }
        return Money.of(supportPoints * ChaosCampaignUtilities.SUPPORT_POINTS_TO_MONEY_CONVERSION).round();
    }

    /**
     * @param campaignOptions the campaign's options
     * @param path            the route being travelled
     *
     * @return the cost of travelling {@code path}
     *
     * @see #calculateJourneyCost(CampaignOptions, int)
     */
    public Money calculateJourneyCost(CampaignOptions campaignOptions, JumpPath path) {
        return calculateJourneyCost(campaignOptions, path.getJumps());
    }

    /**
     * Calculates and updates the number of additional JumpShip docking collars required for transportation based on the
     * current number of available docking collars and DropShips present.
     *
     * <p>Every DropShip that travels, owned or hired, needs a collar. Collars on the force's own JumpShips are used
     * first; the shortage is recorded in {@link #additionalCollarsRequired}.</p>
     *
     * @author Illiani
     * @since 50.10
     */
    void calculateAdditionalJumpCollarsRequirements() {
        additionalCollarsRequired = max(0, dropShipCount + additionalDropShipsRequired - getTotalDockingCollars());

        dockingCollarCost = round(additionalCollarsRequired * JUMP_SHIP_COLLAR_COST);
        dailyHireCost = dailyHireCost.plus(dockingCollarCost);

        jumpShipsRequired = ceil(additionalCollarsRequired / COLLARS_PER_JUMPSHIP);
    }

    /**
     * Calculates and updates the cargo requirements, determines additional DropShips needed, and computes the cargo bay
     * costs. Updates running cost totals as a side effect.
     *
     * @author Illiani
     * @since 50.10
     */
    void calculateCargoRequirements() {
        double totalCargoCapacity = getTotalCargoCapacity();

        double totalCargoUsage = CargoStatistics.getCargoTonnage(travelingUnits, travelingSpareParts, false, false);
        totalCargoUsage += CargoStatistics.getCargoTonnage(travelingUnits, travelingSpareParts, false, true);
        totalCargoUsage += getProjectedMothballedTonnage();

        additionalCargoSpaceRequired = max(0, totalCargoUsage - totalCargoCapacity);
        cargoBayCost = round(additionalCargoSpaceRequired * CARGO_PER_TON_COST);

        requiredCargoDropShips = (int) ceil(additionalCargoSpaceRequired / CARGO_PER_DROPSHIP);

        additionalDropShipsRequired += requiredCargoDropShips;

        dailyHireCost = dailyHireCost.plus(cargoBayCost);
    }

    /** The tonnage of the units that are only projected to be mothballed, which travel as cargo once they are. */
    private double getProjectedMothballedTonnage() {
        double tonnage = 0;
        for (Unit unit : unitsToMothball) {
            Entity entity = unit.getEntity();
            if (!unit.isMothballed() && unit.isPresent() && (entity != null) && travelingUnits.contains(unit)) {
                tonnage += entity.getWeight();
            }
        }
        return tonnage;
    }

    private double getTotalCargoCapacity() {
        double totalCargoCapacity = CargoStatistics.getTotalCargoCapacity(getOwnedTransport());
        totalCargoCapacity *= tetrisMasterMultiplier;
        totalCargoCapacity += spareBayCargoCapacity;
        return totalCargoCapacity;
    }

    /**
     * Determines and updates the additional bay requirements and costs for each unit category, using current
     * HangarStatistics and counted unit types. Cargo and passenger bays are not included here. Updates running cost
     * totals as a side effect.
     *
     * @author Illiani
     * @since 50.10
     */
    void calculateAdditionalBayRequirementsFromUnits() {
        // Small Craft
        int smallCraftBays = getTotalSmallCraftBays();
        int smallCraftBayUsage = smallCraftBays - smallCraftCount;
        additionalSmallCraftBaysRequired = -min(0, smallCraftBayUsage);
        additionalSmallCraftBaysCost = round(additionalSmallCraftBaysRequired * SMALL_CRAFT_COST);
        dailyHireCost = dailyHireCost.plus(additionalSmallCraftBaysCost);
        int smallCraftSpareCapacity = max(0, smallCraftBayUsage);

        // ASF (including Conv Fighters)
        int asfBays = getTotalASFBays() + smallCraftSpareCapacity;
        int asfBayUsage = asfBays - asfCount;

        if (asfBays > asfCount) {
            int spareCapacity = asfBays - asfCount;
            int deduction = Math.min(spareCapacity, lamCount);
            asfCount += deduction;
            lamCount -= deduction;
        }

        additionalASFBaysRequired = -min(0, asfBayUsage);
        additionalASFBaysCost = round(additionalASFBaysRequired * ASF_COST);
        dailyHireCost = dailyHireCost.plus(additionalASFBaysCost);

        // Meks
        int mekBays = getTotalMekBays();
        int mekBayUsage = mekBays - (mekCount + lamCount);
        additionalMekBaysRequired = -min(0, mekBayUsage);
        additionalMekBaysCost = round(additionalMekBaysRequired * MEK_COST);
        dailyHireCost = dailyHireCost.plus(additionalMekBaysCost);

        // Super Heavy Vehicles
        int superHeavyVehicleBays = getTotalSuperHeavyVehicleBays();
        int superHeavyVehicleBayUsage = superHeavyVehicleBays - superHeavyVehicleCount;
        additionalSuperHeavyVehicleBaysRequired = -min(0, superHeavyVehicleBayUsage);
        int superHeavyVehicleSpareCapacity = max(0, superHeavyVehicleBayUsage);
        additionalSuperHeavyVehicleBaysCost = round(additionalSuperHeavyVehicleBaysRequired * SUPER_HEAVY_VEHICLE_COST);
        dailyHireCost = dailyHireCost.plus(additionalSuperHeavyVehicleBaysCost);

        // Heavy Vehicles`
        int heavyVehicleBays = getTotalHeavyVehicleBays() + superHeavyVehicleSpareCapacity;
        int heavyVehicleBayUsage = heavyVehicleBays - heavyVehicleCount;
        additionalHeavyVehicleBaysRequired = -min(0, heavyVehicleBayUsage);
        int heavyVehicleSpareCapacity = max(0, heavyVehicleBayUsage);
        additionalHeavyVehicleBaysCost = round(additionalHeavyVehicleBaysRequired * HEAVY_VEHICLE_COST);
        dailyHireCost = dailyHireCost.plus(additionalHeavyVehicleBaysCost);

        // Light Vehicles
        // heavyVehicleSpareCapacity also factors in any surplus super heavy vehicle bays
        int lightVehicleBays = getTotalLightVehicleBays() + heavyVehicleSpareCapacity;
        int lightVehicleBayUsage = lightVehicleBays - lightVehicleCount;
        additionalLightVehicleBaysRequired = -min(0, lightVehicleBayUsage);
        additionalLightVehicleBaysCost = round(additionalLightVehicleBaysRequired * LIGHT_VEHICLE_COST);
        dailyHireCost = dailyHireCost.plus(additionalLightVehicleBaysCost);

        // ProtoMeks
        int protoMekBays = getTotalProtoMekBays();
        double protoMekBayUsage = protoMekBays - protoMekCount;
        protoMekBayUsage = protoMekBayUsage / PROTOMEKS_PER_BAY;
        int adjustedProtoMekBayUsage = MathUtility.roundAwayFromZero(protoMekBayUsage);
        additionalProtoMekBaysRequired = -min(0, adjustedProtoMekBayUsage);
        additionalProtoMekBaysCost = round(additionalProtoMekBaysRequired * PROTOMEK_COST);
        dailyHireCost = dailyHireCost.plus(additionalProtoMekBaysCost);

        // Battle Armor
        int battleArmorBays = getTotalBattleArmorBays();
        double battleArmorBayUsage = battleArmorBays - battleArmorCount;
        battleArmorBayUsage = battleArmorBayUsage / BATTLE_ARMOR_SQUADS_PER_BAY;
        int adjustedBattleArmorBayUsage = MathUtility.roundAwayFromZero(battleArmorBayUsage);
        additionalBattleArmorBaysRequired = -min(0, adjustedBattleArmorBayUsage);
        additionalBattleArmorBaysCost = round(additionalBattleArmorBaysRequired * BATTLE_ARMOR_COST);
        dailyHireCost = dailyHireCost.plus(additionalBattleArmorBaysCost);

        // Infantry
        int infantryBays = getTotalInfantryBays();
        double infantryBayUsage = infantryBays - infantryCount;
        infantryBayUsage = infantryBayUsage / PLATOONS_PER_BAY;
        int adjustedInfantryBayUsage = MathUtility.roundAwayFromZero(infantryBayUsage);
        additionalInfantryBaysRequired = -min(0, adjustedInfantryBayUsage);
        additionalInfantryBaysCost = round(additionalInfantryBaysRequired * INFANTRY_COST);
        dailyHireCost = dailyHireCost.plus(additionalInfantryBaysCost);

        // Spare bays left over after all units have been allocated can carry cargo. Surplus larger bays cascade down
        // into smaller bay categories, and are only used once the smaller category's own bays are full. So whatever
        // remains unused is drawn first from the larger bays.
        int unusedASFLevelBays = max(0, asfBays - asfCount);
        int unusedSmallCraftBays = min(smallCraftSpareCapacity, unusedASFLevelBays);
        int unusedASFBays = unusedASFLevelBays - unusedSmallCraftBays;

        int unusedLightVehicleLevelBays = max(0, lightVehicleBayUsage);
        int unusedHeavyVehicleLevelBays = min(heavyVehicleSpareCapacity, unusedLightVehicleLevelBays);
        int unusedSuperHeavyVehicleBays = min(superHeavyVehicleSpareCapacity, unusedHeavyVehicleLevelBays);
        int unusedHeavyVehicleBays = unusedHeavyVehicleLevelBays - unusedSuperHeavyVehicleBays;
        int unusedLightVehicleBays = unusedLightVehicleLevelBays - unusedHeavyVehicleLevelBays;

        spareBayCargoCapacity = unusedSmallCraftBays * SMALL_CRAFT_BAY_CARGO_TONNAGE +
                                      unusedASFBays * ASF_BAY_CARGO_TONNAGE +
                                      max(0, mekBayUsage) * MEK_BAY_CARGO_TONNAGE +
                                      unusedSuperHeavyVehicleBays * SUPER_HEAVY_VEHICLE_BAY_CARGO_TONNAGE +
                                      unusedHeavyVehicleBays * HEAVY_VEHICLE_BAY_CARGO_TONNAGE +
                                      unusedLightVehicleBays * LIGHT_VEHICLE_BAY_CARGO_TONNAGE +
                                      max(0, protoMekBays - protoMekCount) * PROTOMEK_BAY_CARGO_TONNAGE +
                                      max(0, getTotalBattleArmorBayTonnage() - battleArmorBayTonnageRequired) +
                                      getSpareInfantryBayCargoCapacity();

        // Other Units
        additionalOtherUnitBaysCost = round(otherUnitCount * OTHER_UNIT_COST);
        dailyHireCost = dailyHireCost.plus(additionalOtherUnitBaysCost);

        // Total of all requirements
        totalAdditionalBaysRequired += additionalSmallCraftBaysRequired +
                                             additionalASFBaysRequired +
                                             additionalMekBaysRequired +
                                             additionalSuperHeavyVehicleBaysRequired +
                                             additionalHeavyVehicleBaysRequired +
                                             additionalLightVehicleBaysRequired +
                                             additionalProtoMekBaysRequired +
                                             additionalBattleArmorBaysRequired +
                                             additionalInfantryBaysRequired +
                                             additionalPassengerBaysRequired +
                                             otherUnitCount;
    }

    /**
     * Counts units by type (vehicles by weight and non-vehicles by entity type) and updates internal counters for each
     * tracked unit category, ignoring mothballed units and skipping units lacking valid entities.
     *
     * @author Illiani
     * @since 50.10
     */
    void countUnitsByType() {
        for (Unit unit : travelingUnits) {
            // Support carriers are an organisational wrapper; their occupants are counted as passengers instead
            if (isMothballed(unit) || unit.isCarrier()) {
                continue;
            }

            Entity entity = unit.getEntity();
            if (entity == null) {
                LOGGER.warn("Entity is null for unit: {}. Skipping", unit.getName());
                continue;
            }

            // Vehicles are handled separately based on their weight
            if (entity.isVehicle()) {
                double weight = entity.getWeight();
                if (weight > 100) {
                    superHeavyVehicleCount++;
                } else if (weight > 50) {
                    heavyVehicleCount++;
                } else {
                    lightVehicleCount++;
                }
            }

            // Non-vehicle entities are categorized based on the entity types
            else {
                if (entity.isDropShip()) { // Both require jump collars
                    dropShipCount++;
                } else if (entity instanceof SpaceStation spaceStation) { // Typecasting is purposeful here
                    dropShipCount += getAdditionalCollarNeeds(spaceStation);
                } else if (entity.isSmallCraft()) {
                    smallCraftCount++;
                } else if (entity instanceof LandAirMek) {
                    lamCount++;
                } else if (entity.isMek()) {
                    mekCount++;
                } else if (entity.isFighter()) {
                    asfCount++;
                } else if (entity.isProtoMek()) {
                    protoMekCount++;
                } else if (entity.isBattleArmor()) {
                    battleArmorCount++;
                    if (entity instanceof BattleArmor battleArmor) {
                        battleArmorBayTonnageRequired += battleArmor.getOriginalTrooperCount() *
                                                               BATTLE_ARMOR_BAY_TONNAGE_PER_TROOPER;
                    }
                } else if (entity.isInfantry()) {
                    infantryCount++;
                    infantryBayTonnageRequired.merge(PlatoonType.getPlatoonType(entity),
                          getInfantryBayTonnageRequired(entity), Double::sum);
                } else if (!(entity instanceof Jumpship) && !entity.isHandheldWeapon()) {
                    // Includes WarShips
                    otherUnitCount++;
                }
            }
        }
    }

    /**
     * Calculates how many additional JumpShip docking collars are required to transport a {@link SpaceStation}.
     *
     * <p>This method only considers stations that are actually capable of making a jump. If the station has no drive
     * core ({@code DRIVE_CORE_NONE}) or {@link SpaceStation#canJump()} is {@code false}, this method returns {@code 0}
     * because a non-jump-capable station cannot meaningfully contribute to collar requirements.</p>
     *
     * <p>For jump-capable stations, the collar requirement is based on tonnage and the station type:</p>
     * <ul>
     *     <li>If the station has a KF adapter, collars needed are {@code ceil(tonnage / SPACE_STATION_ADAPTOR_COLLAR_NEED_DIVIDER)}.</li>
     *     <li>If the station is modular, collars needed are {@code ceil(tonnage / SPACE_STATION_MODULAR_COLLAR_NEED_DIVIDER)}.</li>
     *     <li>If neither condition applies, the station is treated as requiring {@code 0} additional collars.</li>
     * </ul>
     *
     * @param spaceStation the {@link SpaceStation} to evaluate; must not be {@code null}
     *
     * @return the number of additional docking collars required for the given station, or {@code 0} if none are
     *       required
     *
     * @author Illiani
     * @since 0.50.11
     */
    private static int getAdditionalCollarNeeds(SpaceStation spaceStation) {
        // This unit can't jump, so no point in adding a collar requirement
        if (spaceStation.getDriveCoreType() == DRIVE_CORE_NONE || !spaceStation.canJump()) {
            return 0;
        }

        double tonnage = spaceStation.getWeight();
        if (spaceStation.hasKFAdapter()) {
            return (int) ceil(tonnage / SPACE_STATION_ADAPTOR_COLLAR_NEED_DIVIDER);
        }

        if (spaceStation.isModular()) {
            return (int) ceil(tonnage / SPACE_STATION_MODULAR_COLLAR_NEED_DIVIDER);
        }

        return 0;
    }

    /**
     * Calculates passenger bay requirements and costs based on the personnel list, counting only those present and
     * assigned to the force. Updates totals for passenger bay counts and costs.
     *
     * @param passengerCapacity the total passenger capacity of all Large Craft in the campaign combined
     *
     * @author Illiani
     * @since 50.10
     */
    void calculateAdditionalBayRequirementsFromPassengers(int passengerCapacity) {
        int passengerCount = getPassengerCount();
        int additionalPassengerNeeds = max(0, passengerCount - passengerCapacity);
        additionalPassengerBaysRequired = (int) ceil(additionalPassengerNeeds / PASSENGERS_PER_BAY);
        additionalPassengerBaysCost = round(additionalPassengerBaysRequired * PASSENGERS_COST);
        dailyHireCost = dailyHireCost.plus(additionalPassengerBaysCost);
        totalAdditionalBaysRequired += additionalPassengerBaysRequired;
    }

    /**
     * Calculates and returns the total number of passengers. A person is considered a passenger if:
     *
     * <ul>
     *     <li>They are not associated with any unit.</li>
     *     <li>Their associated unit does not have an associated entity.</li>
     *     <li>The entity associated with their unit is not a WarShip, JumpShip, or DropShip.</li>
     * </ul>
     *
     * @return The total count of passengers based on the conditions specified.
     *
     * @author Illiani
     * @since 50.10
     */
    private int getPassengerCount() {
        int passengerCount = 0;
        for (Person person : travelingPersonnel) {
            Unit unit = person.getUnit();
            if (unit == null) {
                passengerCount++;
                continue;
            }

            Entity entity = unit.getEntity();
            if (entity == null) {
                passengerCount++;
                continue;
            }

            // We exclude Space Stations here, as CamOps pg 35 states that only crew of the below unit types are
            // excluded from passenger counts
            if (!entity.isSmallCraft() && !entity.isWarShip() && !entity.isJumpShip() && !entity.isDropShip()) {
                passengerCount++;
            }
        }

        return passengerCount;
    }

    /**
     * Executes a financial transaction for performing a jump between two planetary systems, debiting the specified
     * journey cost from the provided finances. Generates and includes a report of the transaction outcome.
     *
     * <p>If the account lacks sufficient funds, returns a formatted message indicating payment failure. If the
     * transaction succeeds, returns an empty string.</p>
     *
     * <p>When {@code isPayForTransport} is {@code false} the campaign is not paying for transport, and when
     * {@code journeyCost} is zero there is nothing to pay; either way nothing is debited and the journey always goes ahead (an empty string is returned) regardless of available funds.</p>
     *
     * @param finances          The {@link Finances} object to debit the jump cost from.
     * @param jumpPath          The {@link JumpPath} representing the journey, used to construct the report.
     * @param today             The current {@link LocalDate}, used to date the transaction and report.
     * @param journeyCost       The {@link Money} amount required for the jump.
     * @param currentSystem     The {@link PlanetarySystem} where the journey begins.
     * @param isPayForTransport Whether the campaign's 'Pay for Transport' option is enabled.
     *
     * @return An HTML-formatted report string if payment failed, or an empty string if the transaction succeeded or
     *       no payment was required.
     *
     * @author Illiani
     * @since 50.10
     */
    public static String performJumpTransaction(Finances finances, JumpPath jumpPath, LocalDate today,
          Money journeyCost, PlanetarySystem currentSystem, boolean isPayForTransport) {
        if (!isPayForTransport || journeyCost.isZero()) {
            return "";
        }

        String jumpReport = getFormattedTextAt(RESOURCE_BUNDLE, "TransportCostCalculations.transactionReport",
              currentSystem.getName(today), jumpPath.getLastSystem().getName(today));
        if (!finances.debit(TransactionType.TRANSPORTATION, today, journeyCost, jumpReport)) {
            return getFormattedTextAt(RESOURCE_BUNDLE, "TransportCostCalculations.unableToAffordJump",
                  spanOpeningWithCustomColor(getNegativeColor()), CLOSING_SPAN_TAG);
        }

        return "";
    }

    int getTotalSmallCraftBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getSmallCraftCapacity();
        }

        return (int) Math.round(total);
    }

    int getTotalASFBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getASFCapacity();
        }

        return (int) Math.round(total);
    }

    int getTotalMekBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getMekCapacity();
        }

        return (int) Math.round(total);
    }

    int getTotalSuperHeavyVehicleBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getSuperHeavyVehicleCapacity();
        }

        return (int) Math.round(total);
    }

    int getTotalHeavyVehicleBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getHeavyVehicleCapacity();
        }

        return (int) Math.round(total);
    }

    int getTotalLightVehicleBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getLightVehicleCapacity();
        }

        return (int) Math.round(total);
    }

    int getTotalProtoMekBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getProtoMekCapacity();
        }

        return (int) Math.round(total);
    }

    int getTotalBattleArmorBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getBattleArmorCapacity();
        }

        return (int) Math.round(total);
    }

    int getTotalInfantryBays() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            total += unit.getInfantryCapacity();
        }

        return (int) Math.round(total);
    }

    /**
     * Calculates the bay tonnage needed to carry a conventional infantry unit. This mirrors
     * {@link InfantryBay#spaceForUnit(Entity)}: each platoon type takes up a different amount of space, and mechanized
     * infantry take up space for each squad.
     *
     * @param entity the conventional infantry unit
     *
     * @return the infantry bay tonnage required to carry it
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static double getInfantryBayTonnageRequired(Entity entity) {
        PlatoonType platoonType = PlatoonType.getPlatoonType(entity);
        if ((platoonType == PlatoonType.MECHANIZED) && (entity instanceof Infantry infantry)) {
            return platoonType.getWeight() * infantry.getSquadCount();
        }
        return platoonType.getWeight();
    }

    /**
     * Calculates the cargo that unused conventional infantry bays could carry. Each bay's spare space is converted
     * into the number of troopers it could have held, multiplied by the heaviest trooper weight for that bay's platoon
     * type.
     *
     * <p>Infantry are first placed in bays of their own platoon type. Any that don't fit there take up spare space in
     * other infantry bays.</p>
     *
     * @return the cargo tonnage available in unused infantry bays
     *
     * @author Illiani
     * @since 0.51.01
     */
    double getSpareInfantryBayCargoCapacity() {
        Map<PlatoonType, Double> spareBayTonnage = new EnumMap<>(PlatoonType.class);
        double overflowTonnage = 0.0;

        for (PlatoonType platoonType : PlatoonType.values()) {
            double bayTonnage = getTotalInfantryBayTonnage(platoonType);
            double requiredTonnage = infantryBayTonnageRequired.getOrDefault(platoonType, 0.0);
            spareBayTonnage.put(platoonType, max(0, bayTonnage - requiredTonnage));
            overflowTonnage += max(0, requiredTonnage - bayTonnage);
        }

        double spareCargoCapacity = 0.0;
        for (PlatoonType platoonType : PlatoonType.values()) {
            double spareTonnage = spareBayTonnage.get(platoonType);
            double absorbedOverflow = min(spareTonnage, overflowTonnage);
            spareTonnage -= absorbedOverflow;
            overflowTonnage -= absorbedOverflow;

            double spareSlots = spareTonnage / platoonType.getWeight();
            spareCargoCapacity += spareSlots * getInfantryBayCargoTonnagePerSlot(platoonType);
        }

        return spareCargoCapacity;
    }

    /**
     * @param platoonType the infantry bay's platoon type
     *
     * @return the cargo tonnage one slot of that bay could hold: its trooper capacity multiplied by the heaviest base
     *       trooper weight for that platoon type
     *
     * @author Illiani
     * @since 0.51.01
     */
    static double getInfantryBayCargoTonnagePerSlot(PlatoonType platoonType) {
        return switch (platoonType) {
            case FOOT -> CONVENTIONAL_INFANTRY_TROOPERS_PER_PLATOON_SLOT * FOOT_TROOPER_TONNAGE;
            case JUMP -> CONVENTIONAL_INFANTRY_TROOPERS_PER_PLATOON_SLOT * JUMP_TROOPER_TONNAGE;
            case MOTORIZED -> CONVENTIONAL_INFANTRY_TROOPERS_PER_PLATOON_SLOT * MOTORIZED_TROOPER_TONNAGE;
            case MECHANIZED -> MECHANIZED_INFANTRY_TROOPERS_PER_SQUAD_SLOT * MECHANIZED_TROOPER_TONNAGE;
        };
    }

    /**
     * @param platoonType the platoon type of the bays to total
     *
     * @return the total bay tonnage of conventional infantry bays of the given platoon type across all traveling units
     *
     * @author Illiani
     * @since 0.51.01
     */
    double getTotalInfantryBayTonnage(PlatoonType platoonType) {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            for (Bay bay : getTransportBays(unit)) {
                if (bay instanceof InfantryBay infantryBay && infantryBay.getPlatoonType() == platoonType) {
                    // Infantry bay capacity is already tracked in bay tons
                    total += infantryBay.getCapacity();
                }
            }
        }

        return total;
    }

    /**
     * @return the total tonnage of Battle Armor bays across all traveling units
     *
     * @author Illiani
     * @since 0.51.01
     */
    double getTotalBattleArmorBayTonnage() {
        double total = 0.0;

        for (Unit unit : getOwnedTransport()) {
            for (Bay bay : getTransportBays(unit)) {
                if (bay instanceof BattleArmorBay) {
                    // The bay's tonnage already accounts for IS, Clan, or ComStar squad sizes
                    total += bay.getWeight();
                }
            }
        }

        return total;
    }

    /**
     * @return the traveling units whose transport capacity the force can use: none when working out the cost of a
     *       force that owns no transport
     */
    private Collection<Unit> getOwnedTransport() {
        return ignoreOwnedTransport ? List.of() : travelingUnits;
    }

    private static List<Bay> getTransportBays(Unit unit) {
        Entity entity = unit.getEntity();
        if ((entity == null) || (entity.getTransportBays() == null)) {
            return List.of();
        }
        return entity.getTransportBays();
    }

    public int getTotalDockingCollars() {
        int total = 0;

        for (Unit unit : getOwnedTransport()) {
            Entity entity = unit.getEntity();
            if (!(entity instanceof Jumpship)) {
                continue;
            }
            total += unit.getDocks();
        }

        return total;
    }

    public int getTotalLargeCraftPassengerCapacity() {
        int total = 0;

        for (Unit unit : getOwnedTransport()) {
            Entity entity = unit.getEntity();

            if (!entity.isLargeCraft() && !entity.isSmallCraft() && !entity.isSpaceStation()) {
                continue;
            }

            total += entity.getNPassenger() + entity.getBayPersonnel();
        }

        return total;
    }
}
