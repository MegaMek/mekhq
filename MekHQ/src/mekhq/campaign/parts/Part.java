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
package mekhq.campaign.parts;

import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.io.PrintWriter;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.StringJoiner;
import java.util.UUID;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.common.SimpleTechLevel;
import megamek.common.TechAdvancement;
import megamek.common.enums.AvailabilityValue;
import megamek.common.enums.Era;
import megamek.common.enums.Faction;
import megamek.common.enums.TechBase;
import megamek.common.enums.TechRating;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.WeaponType;
import megamek.common.interfaces.ITechnology;
import megamek.common.options.OptionsConstants;
import megamek.common.rolls.TargetRoll;
import megamek.common.units.Entity;
import megamek.common.units.Tank;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.LocalHangar;
import mekhq.campaign.LocalWarehouse;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.finances.AcquisitionPriceMultipliers;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.RepairCosts;
import mekhq.campaign.io.RemovedEquipmentNames;
import mekhq.campaign.location.ILocatable;
import mekhq.campaign.location.ILocation;
import mekhq.campaign.location.IPlace;
import mekhq.campaign.location.LocationNode;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.mission.contract.utilities.ContractRepairLocation;
import mekhq.campaign.parts.PartLinkResolver.LinkKind;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.parts.enums.PartRepairType;
import mekhq.campaign.parts.equipment.EquipmentPart;
import mekhq.campaign.parts.equipment.MissingEquipmentPart;
import mekhq.campaign.parts.meks.MekActuator;
import mekhq.campaign.parts.meks.MekGyro;
import mekhq.campaign.parts.meks.MekLocation;
import mekhq.campaign.parts.missing.MissingMekActuator;
import mekhq.campaign.parts.missing.MissingMekLocation;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.parts.missing.MissingVeeStabilizer;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.work.IAcquisitionWork;
import mekhq.campaign.work.IPartWork;
import mekhq.campaign.work.PlanetaryWorkConditions;
import mekhq.campaign.work.WorkTime;
import mekhq.campaign.work.WorkTimeEstimate;
import mekhq.utilities.MHQXMLUtility;
import mekhq.utilities.ReportingUtilities;
import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Parts do the lions share of the work of repairing, salvaging, reloading, refueling, etc. for units. Each unit has an
 * ArrayList of all its relevant parts. There is a corresponding unit variable in part but this can be null when we are
 * dealing with a spare part, so when putting in calls to unit, you should always check to make sure it is not null.
 * <p>
 * There are two kinds of parts: Part and MissingPart. The latter is used as a placeholder on a unit to indicate it is
 * missing the given part. When parts are removed from a unit, they should be replaced with the appropriate missing part
 * which will remind MHQ that a replacement needs to be done.
 * <p>
 * Parts implement IPartWork and MissingParts also implement IAcquisitionWork. These interfaces allow for most of the
 * actual work that can be done on parts. There is a lot of variability in how parts actually handle this work
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public abstract class Part implements IPartWork, ITechnology, ILocatable {
    private static final MMLogger LOGGER = MMLogger.create(Part.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.Parts";

    private static final DecimalFormat TONNAGE_FORMATTER = new DecimalFormat("0.#");

    protected static final TechAdvancement TA_POD = Entity.getOmniAdvancement();
    // Generic TechAdvancement for a number of basic components.
    protected static final TechAdvancement TA_GENERIC = new TechAdvancement(TechBase.ALL)
                                                              .setAdvancement(DATE_ES, DATE_ES, DATE_ES)
                                                              .setTechRating(TechRating.C)
                                                              .setAvailability(AvailabilityValue.C,
                                                                    AvailabilityValue.C,
                                                                    AvailabilityValue.C,
                                                                    AvailabilityValue.C)
                                                              .setStaticTechLevel(SimpleTechLevel.STANDARD);

    private final LocationNode locationNode = new LocationNode(this);

    protected String name;
    /** The part's number in its warehouse, shown to the player; numbers repeat between warehouses */
    protected int id;
    /** The part's identity, unique across the whole campaign and kept when the part moves */
    private UUID uniqueId = UUID.randomUUID();

    /**
     * This is the unitTonnage which needs to be tracked for some parts even when off the unit. Actual tonnage is
     * returned via the getTonnage() method
     */
    protected int unitTonnage;
    /**
     * Is this part's unitTonnage something that differentiates it from other parts
     */
    protected boolean unitTonnageMatters;

    protected boolean omniPodded;

    // hits to this part
    protected int hits;

    // time spent on the task so far for tasks that span days
    protected int timeSpent;
    // the minimum skill level in order to attempt
    protected int skillMin;
    // current repair mode for part
    protected WorkTime mode;

    protected Person tech;
    private boolean isTeamSalvaging;
    // when true, this (missing) part is being fabricated from scratch rather than replaced from stock
    private boolean isFabricating;
    // when true (and fabricating), a failed attempt is automatically retried until it succeeds
    private boolean fabricateUntilSuccess;

    // null is valid. It indicates parts that are not attached to units.
    protected Unit unit;

    protected PartQuality quality;

    protected boolean brandNew;

    // we need to keep track of a couple of potential mods that result from carrying
    // over a task, otherwise people can get away with working overtime with no
    // consequence
    protected boolean workingOvertime;
    protected int shorthandedMod;

    /** This tracks the unit which reserved the part for a refit */
    private Unit refitUnit;
    /**
     * The unit whose refit this part was ordered ahead for with Order Parts (issue #7848), or {@code null}. The part
     * stays an ordinary spare; the label only says what it was bought for. It is an id rather than the unit, because
     * an order read back from a save keeps an unresolved reference to its unit.
     */
    private @Nullable UUID orderedAheadForUnitId;
    /**
     * The unique identifier of the tech who is reserving this part for overnight work
     */
    private Person reservedBy;
    // temporarily mark the part used by current refit planning
    protected transient boolean usedForRefitPlanning;

    // The units the salvage task names as needing this part, set when the Repair Bay refreshes its task list
    private transient PartDemand taskDemand = PartDemand.NONE;

    // for delivery
    protected int daysToArrival;
    // What the force paid for this whole stack while it is on order, so a cancelled order refunds only real money
    private Money amountPaid = Money.zero();

    // all parts need a reference to campaign
    protected Campaign campaign;

    /*
     * This will be unusual but in some circumstances certain parts will be linked
     * to other parts.
     * These linked parts will be considered integral and subsidiary to those other
     * parts and will
     * not show up independently. Currently (8/8/2015), we are only using this for
     * BA suits
     * We need a parent part id and a vector of children parts to represent this.
     */
    protected Part parentPart;
    protected ArrayList<Part> childParts;

    /**
     * The number of parts in exactly the same condition, to track multiple spare parts more efficiently and also the
     * shopping list
     */
    protected int quantity;

    // only relevant for parts that can be acquired
    protected int daysToWait;

    /** The part which will be used as a replacement */
    private Part replacementPart;

    protected final transient ResourceBundle resources = ResourceBundle.getBundle("mekhq.resources.Parts",
          MekHQ.getMHQOptions().getLocale());

    public Part() {
        this(0, false, null);
    }

    public Part(int tonnage, Campaign c) {
        this(tonnage, false, c);
    }

    public Part(int tonnage, boolean omniPodded, Campaign c) {
        this.name = "Unknown";
        this.unitTonnage = tonnage;
        this.unitTonnageMatters = false;
        this.omniPodded = omniPodded;
        this.hits = 0;
        this.skillMin = SkillType.EXP_GREEN;
        this.mode = WorkTime.NORMAL;
        this.timeSpent = 0;
        this.workingOvertime = false;
        this.shorthandedMod = 0;
        this.usedForRefitPlanning = false;
        this.daysToArrival = 0;
        this.campaign = c;
        this.brandNew = true;
        this.quantity = 1;
        this.quality = PartQuality.QUALITY_D;
        this.childParts = new ArrayList<>();
        this.isTeamSalvaging = false;
    }

    public String getQualityName() {
        return quality.toName(campaign.getCampaignOptions().get(CampaignOption.REVERSE_QUALITY_NAMES));
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    /**
     * @return the part's identity, unique across the campaign: every warehouse numbers its parts from 1, so use this,
     *       not {@link #getId()}, to find or link a part
     */
    public UUID getUniqueId() {
        return uniqueId;
    }


    public void setCampaign(Campaign c) {
        this.campaign = c;
    }

    public Campaign getCampaign() {
        return campaign;
    }

    public String getName() {
        return name;
    }

    /**
     * This is the value of the part that may be affected by characteristics and campaign options
     *
     * @return the part's actual value
     */
    @Override
    public Money getActualValue() {
        return adjustCostsForCampaignOptions(getStickerPrice());
    }

    /**
     * The acquisition multiplier only applies when buying or selling (see {@link #getSalePrice()}), so it never
     * touches the part's value once owned (salvage, the parts-based unit value).
     *
     * @return what the campaign pays to buy this part: its {@link #getActualValue()} times its Campaign Operations
     *       acquisition multiplier (see {@link AcquisitionPriceMultipliers})
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Money getPurchaseCost() {
        return getActualValue().multipliedBy(getAcquisitionMultiplier());
    }

    /**
     * The sale side of {@link #getPurchaseCost()}. Only actual sales of spares use this.
     *
     * @return what the campaign receives for selling this part: its {@link #getActualValue()} times its Campaign
     *       Operations acquisition multiplier (see {@link AcquisitionPriceMultipliers})
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Money getSalePrice() {
        return getActualValue().multipliedBy(getAcquisitionMultiplier());
    }

    /**
     * @return this part's Campaign Operations acquisition multiplier for the campaign's current faction and year
     */
    private double getAcquisitionMultiplier() {
        return AcquisitionPriceMultipliers.getPartMultiplier(campaign.getCampaignOptions(),
              campaign.getPlayerForce().getFaction(), campaign.getGameYear(), this);
    }

    @Override
    public Money getUndamagedValue() {
        return adjustCostsForCampaignOptions(getStickerPrice(), true);
    }

    @Override
    public boolean isPriceAdjustedForAmount() {
        return false;
    }

    /**
     * Adjusts the cost of a part based on campaign options and the part's condition
     *
     * @param cost the part's base cost
     *
     * @return the part's cost adjusted for campaign options
     */
    public Money adjustCostsForCampaignOptions(@Nullable Money cost) {
        return adjustCostsForCampaignOptions(cost, false);
    }

    /**
     * Adjusts the cost of a part based on campaign options
     *
     * @param cost         the part's base cost
     * @param ignoreDamage do we ignore damaged condition
     *
     * @return the part's cost adjusted for campaign options
     */
    public Money adjustCostsForCampaignOptions(@Nullable Money cost, boolean ignoreDamage) {
        // if the part doesn't cost anything, no amount of multiplication will change it
        if ((cost == null) || cost.isZero()) {
            return Money.zero();
        }

        switch (getTechBase()) {
            case IS:
                cost = cost.multipliedBy(campaign.getCampaignOptions().get(CampaignOption.INNER_SPHERE_PART_PRICE_MULTIPLIER));
                break;
            case CLAN:
                cost = cost.multipliedBy(campaign.getCampaignOptions().get(CampaignOption.CLAN_PART_PRICE_MULTIPLIER));
                break;
            case ALL:
            default:
                cost = cost.multipliedBy(campaign.getCampaignOptions().get(CampaignOption.COMMON_PART_PRICE_MULTIPLIER));
                break;
        }

        if (!isBrandNew()) {
            cost = cost.multipliedBy(campaign.getCampaignOptions()
                                           .get(CampaignOption.USED_PART_PRICE_MULTIPLIERS)[getQuality().toNumeric()]);
        }

        if (!ignoreDamage && needsFixing() && !isPriceAdjustedForAmount()) {
            cost = cost.multipliedBy((getSkillMin() > SkillType.EXP_LEGENDARY) ?
                                           campaign.getCampaignOptions().get(CampaignOption.UNREPAIRABLE_PARTS_VALUE_MULTIPLIER) :
                                           campaign.getCampaignOptions().get(CampaignOption.DAMAGED_PARTS_VALUE_MULTIPLIER));
        }

        return cost;
    }

    public boolean isBrandNew() {
        return brandNew;
    }

    public boolean isDamagedBeyondRepair() {
        return getSkillMin() > SkillType.EXP_LEGENDARY;
    }

    public void setBrandNew(boolean b) {
        this.brandNew = b;
    }

    /**
     * Gets a value indicating if there is a replacement part assigned to this part.
     */
    public boolean hasReplacementPart() {
        return replacementPart != null;
    }

    /**
     * Gets the replacement for this part.
     */
    @Nullable
    public Part getReplacementPart() {
        return replacementPart;
    }

    /**
     * Sets the replacement part for this part.
     */
    public void setReplacementPart(@Nullable Part part) {
        replacementPart = part;
    }

    public int getUnitTonnage() {
        return unitTonnage;
    }

    /**
     * @return Is this an item that exists in multiple forms for units of different tonnages?
     */
    public boolean isUnitTonnageMatters() {
        return unitTonnageMatters;
    }

    /**
     * @return {@code true} when the part's details name the weight of the unit it is for
     */
    protected boolean showsUnitTonnageInDetails() {
        return isUnitTonnageMatters();
    }

    public abstract double getTonnage();

    public boolean isOmniPodded() {
        return omniPodded;
    }

    public void setOmniPodded(boolean omniPod) {
        this.omniPodded = omniPod;
    }

    @Override
    public @Nonnull LocationNode getLocationNode() {
        return locationNode;
    }

    /**
     * A part installed on a unit lives wherever the unit is, so its place resolves through the unit's
     * {@link LocationNode} chain; spares resolve via their own node.
     */
    @Override
    public @Nullable IPlace getPlace() {
        Unit unit = getUnit();
        if (unit != null) {
            return ILocation.findPlace(unit.getLocationNode());
        }
        return ILocation.findPlace(getLocationNode());
    }

    @Override
    public @Nullable LocalWarehouse getWarehouse() {
        IPlace place = getPlace();
        return place != null ? place.getWarehouse() : campaign.getPlayerForce().getWarehouse();
    }

    @Override
    public Set<Part> fetchPartsAtLocation() {
        return Set.of(this);
    }

    public PartInventory getPartInventory(Part forPart) {
        IPlace place = getPlace();
        return place != null ? place.getPartInventory(forPart) : campaign.getPartInventory(forPart);
    }

    @Override
    public @Nullable Unit getUnit() {
        return unit;
    }

    public void setUnit(@Nullable Unit u) {
        unit = u;
        if (null != unit) {
            unitTonnage = (int) unit.getEntity().getWeight();
        }
    }

    public String getStatus() {
        String toReturn = getConditionStatus();
        if (isReservedForRefit()) {
            toReturn = getTextAt(RESOURCE_BUNDLE, "Part.status.reservedForRefit");
        }
        if (isReservedForReplacement()) {
            toReturn = getTextAt(RESOURCE_BUNDLE, "Part.status.reservedForRepair");
        }
        if (isBeingWorkedOn()) {
            toReturn = getTextAt(RESOURCE_BUNDLE, "Part.status.beingWorkedOn");
        }
        if (!isPresent()) {
            // The warehouse sorts statuses by the number in "(N days)", so the text keeps that shape
            toReturn = getFormattedTextAt(RESOURCE_BUNDLE, "Part.status.inTransit",
                  String.valueOf(getDaysToArrival()), getDaysToArrival());
        }
        return toReturn;
    }

    /**
     * @return the part's status when it is not reserved, being worked on or in transit: whether it works or is
     *       damaged
     */
    protected String getConditionStatus() {
        return getTextAt(RESOURCE_BUNDLE, needsFixing() ? "Part.status.damaged" : "Part.status.functional");
    }

    /**
     * Gets the number of hits on the part.
     */
    public int getHits() {
        return hits;
    }

    /**
     * Sets the number of hits on the part.
     * <p>
     * NOTE: It is the caller's responsibility to update the condition of the part and any attached unit.
     *
     * @param hits The number of hits on the part.
     */
    public void setHits(int hits) {
        this.hits = Math.max(hits, 0);
    }

    @Override
    public String getDesc() {
        StringBuilder toReturn = new StringBuilder();
        toReturn.append("<html><b>").append(isSalvaging() ? "Salvage  " : "Repair ").append(getName());
        if (isUnitTonnageMatters()) {
            toReturn.append(" (").append(getUnitTonnage()).append(" ton)");
        }

        if (this instanceof MekGyro gyro) {
            // We only want to display the decimal point if it's not zero
            String tonnage = TONNAGE_FORMATTER.format(gyro.getTonnage());
            toReturn.append(" (").append(tonnage).append(" ton)");
        }

        if (!getCampaign().getCampaignOptions().get(CampaignOption.DESTROY_BY_MARGIN)) {
            toReturn.append(" - ")
                  .append(ReportingUtilities.messageSurroundedBySpanWithColor(SkillType.getExperienceLevelColor(
                        getSkillMin()), SkillType.getExperienceLevelName(getSkillMin()) + "+"));
        }

        // Each line ends with its own break, so the task reads without a blank line between details and stock
        toReturn.append("</b><br>");
        String details = getDetails();
        if ((details != null) && !details.isBlank()) {
            toReturn.append(details).append("<br>");
        }
        if (isSalvaging()) {
            toReturn.append(countStock().describe()).append("<br>");
            if (taskDemand.isNeeded()) {
                toReturn.append(taskDemand.describe()).append("<br>");
            }
        }

        if (!isDamagedBeyondRepair()) {
            toReturn.append(getTimeAndTargetText());
        } else {
            toReturn.append(ReportingUtilities.messageSurroundedBySpanWithColor(
                  MekHQ.getMHQOptions().getFontColorNegativeHexColor(),
                  getTextAt(RESOURCE_BUNDLE, "Part.damaged.beyond.repair")));
        }
        toReturn.append("</html>");
        return toReturn.toString();
    }

    /**
     * Counts the spares like this part for its Repair Bay task: those here now, and those on their way or on order.
     * Salvaging needs none, so it is never short. Parts whose job uses something else, such as a reload's ammunition,
     * count that instead.
     *
     * @return the stock this task can draw on
     */
    public StockCount countStock() {
        PartInventory inventory = getPartInventory(this);
        return new StockCount(inventory.getSupply(), 0, inventory);
    }

    /**
     * A part's own task shows its stock only when salvaging; repairing it needs no spare.
     */
    @Override
    public @Nullable StockCount getShownStock() {
        return isSalvaging() ? countStock() : null;
    }

    /**
     * Finds the hangar at this part's place, falling back to the force's own, as {@link #getWarehouse()} does for the
     * warehouse. Its units draw on the same stock as this part, so they are the ones a salvaged part could repair.
     *
     * @return the hangar at this part's place
     */
    public LocalHangar findHangarAtPlace() {
        IPlace place = getPlace();
        LocalHangar hangar = (place != null) ? place.getHangar() : null;
        return (hangar != null) ? hangar : campaign.getPlayerForce().getHangar();
    }

    /**
     * Finds the other units that need a part like this one, so the player can see whether stripping it would repair
     * something else. This goes through every unit in {@link #findHangarAtPlace()}; to check many parts, gather the
     * gaps once with {@link PartDemand#findGaps} and use {@link #countDemand(List)}.
     *
     * @return the units missing a part this one could replace, or {@link PartDemand#NONE}
     */
    public PartDemand countDemand() {
        return countDemand(PartDemand.findGaps(findHangarAtPlace().getUnits()));
    }

    /**
     * Finds which of the given gaps a part like this one could fill.
     *
     * @param gaps the gaps waiting for a part, from {@link PartDemand#findGaps}
     *
     * @return the units missing a part this one could replace, or {@link PartDemand#NONE}
     */
    public PartDemand countDemand(List<MissingPart> gaps) {
        return PartDemand.findFor(this, gaps);
    }

    /**
     * Sets the units this part's salvage task names as needing it. The Repair Bay works this out when it refreshes its
     * task list, so the check runs once per refresh rather than every time a row is drawn.
     *
     * @param taskDemand the units that need the part, or {@link PartDemand#NONE} to name none
     */
    public void setTaskDemand(PartDemand taskDemand) {
        this.taskDemand = Objects.requireNonNull(taskDemand);
    }

    /**
     * @return the units this part's salvage task names as needing it, as of the Repair Bay's last refresh
     */
    public PartDemand getTaskDemand() {
        return taskDemand;
    }

    /**
     * Describes the repair the part needs for the warehouse's Repair Details column. A part with nothing to repair
     * says what it is for instead, so the column is not blank: for example, a Small Laser on its way for a refit is
     * {@code Held for the refit of Locust LCT-1V}, one ordered ahead of a refit names the unit, and an ordinary spare
     * on its way needs no repairs.
     *
     * @return the repair the part needs, what it is held for, or an empty string for an undamaged part in stock
     */
    public String getRepairDesc() {
        StringBuilder toReturn = new StringBuilder();

        if (needsFixing()) {
            toReturn.append("<html>").append(getTimeLeftText());

            if (!getCampaign().getCampaignOptions().get(CampaignOption.DESTROY_BY_MARGIN)) {
                toReturn.append(" - <b>")
                      .append(ReportingUtilities.messageSurroundedBySpanWithColor(SkillType.getExperienceLevelColor(
                            getSkillMin()), SkillType.getExperienceLevelName(getSkillMin()) + "+"))
                      .append("</b>");
            }

            toReturn.append(", ")
                  .append(getFormattedTextAt(RESOURCE_BUNDLE, "Part.task.targetNumberPlain",
                        formatTargetModifier(getAllMods(null))))
                  .append(getWorkModeText())
                  .append("</html>");
        } else {
            toReturn.append(describeWhatTheUndamagedPartIsFor());
        }
        return toReturn.toString();
    }

    private String describeWhatTheUndamagedPartIsFor() {
        Unit unitRefitted = getRefitUnit();
        if (unitRefitted != null) {
            return getFormattedTextAt(RESOURCE_BUNDLE, "Part.repairDesc.heldForRefit", unitRefitted.getName());
        }
        Unit unitOrderedFor = (orderedAheadForUnitId == null) ? null : getCampaign().getUnit(orderedAheadForUnitId);
        if (unitOrderedFor != null) {
            return getFormattedTextAt(RESOURCE_BUNDLE, "Part.repairDesc.orderedAhead", unitOrderedFor.getName());
        }
        if (!isPresent()) {
            return getTextAt(RESOURCE_BUNDLE, "Part.repairDesc.noRepairsNeeded");
        }
        return "";
    }

    public String getTechBaseName() {
        return getTechBaseName(getTechBase());
    }

    public static String getTechBaseName(TechBase base) {
        return switch (base) {
            case ALL -> "IS/Clan";
            case CLAN -> "Clan";
            case IS -> "IS";
            case UNKNOWN -> "UNKNOWN";
        };
    }

    /**
     * @return TechConstants tech level
     */
    public int getTechLevel() {
        return getSimpleTechLevel().getCompoundTechLevel(campaign.getPlayerForce().getFaction().isClan());
    }

    public SimpleTechLevel getSimpleTechLevel() {
        if (campaign.useVariableTechLevel()) {
            return getSimpleLevel(campaign.getGameYear());
        } else {
            return getStaticTechLevel();
        }
    }

    public SimpleTechLevel getSimpleTechLevel(int year) {
        if (campaign.useVariableTechLevel()) {
            return getSimpleLevel(year);
        } else {
            return getStaticTechLevel();
        }
    }

    public SimpleTechLevel getSimpleTechLevel(int year, boolean clan, Faction faction) {
        if (campaign.useVariableTechLevel()) {
            return getSimpleLevel(year, clan, faction);
        } else {
            return getStaticTechLevel();
        }
    }

    /**
     * We are going to only limit parts by year if they totally haven't been produced otherwise, we will just replace
     * the existing availability code with X
     */
    public boolean isIntroducedBy(int year) {
        return year >= getIntroductionDate();
    }

    /**
     * Checks if the current part is exactly the "same kind" of part as the part given in argument. This is used to
     * determine whether we need to add new spare parts, or increment existing ones.
     *
     * @param part The part to be compared with the current part
     */
    public boolean isSamePartTypeAndStatus(Part part) {
        // A part ordered ahead for a refit stays in its own stack, so it keeps saying which refit it is for
        boolean isOrderedAheadForTheSameRefit = Objects.equals(orderedAheadForUnitId, part.orderedAheadForUnitId);
        return isSamePartType(part) && isSameStatus(part) && isOrderedAheadForTheSameRefit && isOnTheSameTrip(part);
    }

    /**
     * A spare on its way to another place only stacks with spares on the same trip, so a new spare never vanishes into
     * a travelling stack, and a travelling spare never merges into the stock at hand.
     */
    private boolean isOnTheSameTrip(Part otherPart) {
        boolean isOnTheWay = LocationUtils.isOnTheWay(this);
        if (isOnTheWay != LocationUtils.isOnTheWay(otherPart)) {
            return false;
        }
        return !isOnTheWay || (getPlace() == otherPart.getPlace());
    }

    public abstract boolean isSamePartType(Part part);

    public boolean isSameStatus(Part otherPart) {
        // parts that are reserved for refit or being worked on are never the same
        // status
        if (isReservedForRefit() ||
                  isBeingWorkedOn() ||
                  isReservedForReplacement() ||
                  hasParentPart() ||
                  otherPart.isReservedForRefit() ||
                  otherPart.isBeingWorkedOn() ||
                  otherPart.isReservedForReplacement() ||
                  otherPart.hasParentPart()) {
            return false;
        }
        return getQuality() == otherPart.getQuality() &&
                     getHits() == otherPart.getHits() &&
                     getSkillMin() == otherPart.getSkillMin() &&
                     getDaysToArrival() == otherPart.getDaysToArrival();
    }

    protected boolean isClanTechBase() {
        return getTechBase() == TechBase.CLAN;
    }

    public abstract void writeToXML(PrintWriter pw, int indent);

    protected int writeToXMLBegin(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "part", "id", id, "type", getClass());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "id", id);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "uniqueId", uniqueId);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "name", getName());
        if (omniPodded) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "omniPodded", true);
        }
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "unitTonnage", unitTonnage);
        if (hits > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "hits", hits);
        }

        if (timeSpent > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "timeSpent", timeSpent);
        }
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "mode", mode.name());
        if (tech != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "techId", tech.getId());
        }
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "skillMin", skillMin);
        if (unit != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "unitId", unit.getId());
        }

        if (workingOvertime) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "workingOvertime", true);
        }

        if (shorthandedMod != 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "shorthandedMod", shorthandedMod);
        }

        if (refitUnit != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "refitId", refitUnit.getId());
        }

        if (orderedAheadForUnitId != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "orderedAheadForUnitId", orderedAheadForUnitId);
        }

        if (daysToArrival > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "daysToArrival", daysToArrival);
            if (amountPaid.isPositive()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "amountPaid", amountPaid);
            }
        }

        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "brandNew", brandNew);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "quantity", quantity);

        if (daysToWait > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "daysToWait", daysToWait);
        }

        if (replacementPart != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "replacementUniqueId", replacementPart.getUniqueId());
        }

        if (reservedBy != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "reserveId", reservedBy.getId());
        }
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "quality", quality.toNumeric());
        if (isTeamSalvaging) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "isTeamSalvaging", true);
        }

        if (isFabricating) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "isFabricating", true);
        }

        if (fabricateUntilSuccess) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "fabricateUntilSuccess", true);
        }

        if (parentPart != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "parentPartUniqueId", parentPart.getUniqueId());
        }

        for (final Part childPart : childParts) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "childPartUniqueId", childPart.getUniqueId());
        }

        return indent;
    }

    protected void writeToXMLEnd(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "part");
    }

    /**
     * Fixes the class name for renamed classes. This is used to handle cases where the class name has changed in a way
     * that would break XML loading.
     * <p>
     * Example: "OldClassName" have been renamed to "NewClassName".
     * <p>
     * In this case, you would add a case for "OldClassName" that returns NewClassName.class.getSimpleName().
     *
     * @param className the name of the class to fix (if necessary)
     *
     * @return the fixed class name, or the passed class name if no fix is needed
     */
    private static String fixForRenamedClasses(String className) {
        return switch (className) {
            // case "OldClassName" -> NewClassName.class.getSimpleName();
            case "VeeStabiliser" -> VeeStabilizer.class.getSimpleName();
            case "MissingVeeStabiliser" -> MissingVeeStabilizer.class.getSimpleName();
            // <50.07 compatibility handlers
            case "mekhq.campaign.parts.BaArmor" -> "mekhq.campaign.parts.BAArmor";
            case "mekhq.campaign.parts.MekLocation" -> "mekhq.campaign.parts.meks.MekLocation";
            case "mekhq.campaign.parts.MekGyro" -> "mekhq.campaign.parts.meks.MekGyro";
            case "mekhq.campaign.parts.MekLifeSupport" -> "mekhq.campaign.parts.meks.MekLifeSupport";
            case "mekhq.campaign.parts.MekSensor" -> "mekhq.campaign.parts.meks.MekSensor";
            case "mekhq.campaign.parts.MekActuator" -> "mekhq.campaign.parts.meks.MekActuator";
            case "mekhq.campaign.parts.MekCockpit" -> "mekhq.campaign.parts.meks.MekCockpit";
            case "mekhq.campaign.parts.KfBoom" -> "mekhq.campaign.parts.kfs.KFBoom";
            case "mekhq.campaign.parts.KFChargingSystem" -> "mekhq.campaign.parts.kfs.KFChargingSystem";
            case "mekhq.campaign.parts.KFDriveCoil" -> "mekhq.campaign.parts.kfs.KFDriveCoil";
            case "mekhq.campaign.parts.KFDriveController" -> "mekhq.campaign.parts.kfs.KFDriveController";
            case "mekhq.campaign.parts.KFFieldInitiator" -> "mekhq.campaign.parts.kfs.KFFieldInitiator";
            case "mekhq.campaign.parts.KFHeliumTank" -> "mekhq.campaign.parts.kfs.KFHeliumTank";
            case "mekhq.campaign.parts.ProtoMekArmActuator" -> "mekhq.campaign.parts.protomeks.ProtoMekArmActuator";
            case "mekhq.campaign.parts.ProtoMekArmor" -> "mekhq.campaign.parts.protomeks.ProtoMekArmor";
            case "mekhq.campaign.parts.ProtoMekJumpJet" -> "mekhq.campaign.parts.protomeks.ProtoMekJumpJet";
            case "mekhq.campaign.parts.ProtoMekLegActuator" -> "mekhq.campaign.parts.protomeks.ProtoMekLegActuator";
            case "mekhq.campaign.parts.ProtoMekLocation" -> "mekhq.campaign.parts.protomeks.ProtoMekLocation";
            case "mekhq.campaign.parts.ProtoMekSensor" -> "mekhq.campaign.parts.protomeks.ProtoMekSensor";

            case "mekhq.campaign.parts.MissingAeroHeatSink" -> "mekhq.campaign.parts.missing.MissingAeroHeatSink";
            case "mekhq.campaign.parts.MissingAeroLifeSupport" -> "mekhq.campaign.parts.missing.MissingAeroLifeSupport";
            case "mekhq.campaign.parts.MissingAeroSensor" -> "mekhq.campaign.parts.missing.MissingAeroSensor";
            case "mekhq.campaign.parts.MissingAvionics" -> "mekhq.campaign.parts.missing.MissingAvionics";
            case "mekhq.campaign.parts.MissingBattleArmorSuit" -> "mekhq.campaign.parts.missing.MissingBattleArmorSuit";
            case "mekhq.campaign.parts.MissingBayDoor" -> "mekhq.campaign.parts.missing.MissingBayDoor";
            case "mekhq.campaign.parts.MissingCIC" -> "mekhq.campaign.parts.missing.MissingCIC";
            case "mekhq.campaign.parts.MissingCubicle" -> "mekhq.campaign.parts.missing.MissingCubicle";
            case "mekhq.campaign.parts.MissingDropshipDockingCollar" ->
                  "mekhq.campaign.parts.missing.MissingDropshipDockingCollar";
            case "mekhq.campaign.parts.MissingEnginePart" -> "mekhq.campaign.parts.missing.MissingEnginePart";
            case "mekhq.campaign.parts.MissingFireControlSystem" ->
                  "mekhq.campaign.parts.missing.MissingFireControlSystem";
            case "mekhq.campaign.parts.MissingGravDeck" -> "mekhq.campaign.parts.missing.MissingGravDeck";
            case "mekhq.campaign.parts.MissingInfantryArmorPart" ->
                  "mekhq.campaign.parts.missing.MissingInfantryArmorPart";
            case "mekhq.campaign.parts.MissingInfantryMotiveType" ->
                  "mekhq.campaign.parts.missing.MissingInfantryMotiveType";
            case "mekhq.campaign.parts.MissingJumpshipDockingCollar" ->
                  "mekhq.campaign.parts.missing.MissingJumpshipDockingCollar";
            case "mekhq.campaign.parts.MissingKFBoom" -> "mekhq.campaign.parts.missing.MissingKFBoom";
            case "mekhq.campaign.parts.MissingKFChargingSystem" ->
                  "mekhq.campaign.parts.missing.MissingKFChargingSystem";
            case "mekhq.campaign.parts.MissingKFDriveCoil" -> "mekhq.campaign.parts.missing.MissingKFDriveCoil";
            case "mekhq.campaign.parts.MissingKFDriveController" ->
                  "mekhq.campaign.parts.missing.MissingKFDriveController";
            case "mekhq.campaign.parts.MissingKFFieldInitiator" ->
                  "mekhq.campaign.parts.missing.MissingKFFieldInitiator";
            case "mekhq.campaign.parts.MissingKFHeliumTank" -> "mekhq.campaign.parts.missing.MissingKFHeliumTank";
            case "mekhq.campaign.parts.MissingLandingGear" -> "mekhq.campaign.parts.missing.MissingLandingGear";
            case "mekhq.campaign.parts.MissingLFBattery" -> "mekhq.campaign.parts.missing.MissingLFBattery";
            case "mekhq.campaign.parts.MissingMekActuator" -> "mekhq.campaign.parts.missing.MissingMekActuator";
            case "mekhq.campaign.parts.MissingMekCockpit" -> "mekhq.campaign.parts.missing.MissingMekCockpit";
            case "mekhq.campaign.parts.MissingMekGyro" -> "mekhq.campaign.parts.missing.MissingMekGyro";
            case "mekhq.campaign.parts.MissingMekLifeSupport" -> "mekhq.campaign.parts.missing.MissingMekLifeSupport";
            case "mekhq.campaign.parts.MissingMekLocation" -> "mekhq.campaign.parts.missing.MissingMekLocation";
            case "mekhq.campaign.parts.MissingMekSensor" -> "mekhq.campaign.parts.missing.MissingMekSensor";
            case "mekhq.campaign.parts.MissingOmniPod" -> "mekhq.campaign.parts.missing.MissingOmniPod";
            case "mekhq.campaign.parts.MissingPart" -> "mekhq.campaign.parts.missing.MissingPart";
            case "mekhq.campaign.parts.MissingProtoMekArmActuator" ->
                  "mekhq.campaign.parts.missing.MissingProtoMekArmActuator";
            case "mekhq.campaign.parts.MissingProtoMekJumpJet" -> "mekhq.campaign.parts.missing.MissingProtoMekJumpJet";
            case "mekhq.campaign.parts.MissingProtoMekLegActuator" ->
                  "mekhq.campaign.parts.missing.MissingProtoMekLegActuator";
            case "mekhq.campaign.parts.MissingProtoMekLocation" ->
                  "mekhq.campaign.parts.missing.MissingProtoMekLocation";
            case "mekhq.campaign.parts.MissingProtoMekSensor" -> "mekhq.campaign.parts.missing.MissingProtoMekSensor";
            case "mekhq.campaign.parts.MissingQuadVeeGear" -> "mekhq.campaign.parts.missing.MissingQuadVeeGear";
            case "mekhq.campaign.parts.MissingRotor" -> "mekhq.campaign.parts.missing.MissingRotor";
            case "mekhq.campaign.parts.MissingSpacecraftEngine" ->
                  "mekhq.campaign.parts.missing.MissingSpacecraftEngine";
            case "mekhq.campaign.parts.MissingSVEngine" -> "mekhq.campaign.parts.missing.MissingSVEngine";
            case "mekhq.campaign.parts.MissingThrusters" -> "mekhq.campaign.parts.missing.MissingThrusters";
            case "mekhq.campaign.parts.MissingTurret" -> "mekhq.campaign.parts.missing.MissingTurret";
            case "mekhq.campaign.parts.MissingVeeSensor" -> "mekhq.campaign.parts.missing.MissingVeeSensor";
            case "mekhq.campaign.parts.MissingVeeStabilizer" -> "mekhq.campaign.parts.missing.MissingVeeStabilizer";
            default -> className;
        };
    }

    /**
     * Fixes the saved name of a part whose name has since changed. Part names are written to the save file and read
     * back over the name the constructor sets, so without this a renamed part keeps its old name in existing saves.
     * Parts made from equipment MegaMek has since removed are renamed after the equipment that replaced it.
     *
     * @param partName the part name read from the save file
     *
     * @return the current part name, or the passed name if it hasn't changed
     *
     * @author Illiani
     * @since 0.51.01
     */
    static String fixForRenamedParts(String partName) {
        return switch (partName) {
            // CHECKSTYLE IGNORE ForbiddenWords FOR 2 LINES
            case "Mech Life Support System" -> "Mek Life Support System";
            case "ProtoMech Arm Actuator" -> "ProtoMek Arm Actuator";
            default -> RemovedEquipmentNames.replaceRemovedMunitionNames(partName);
        };
    }

    public static Part generateInstanceFromXML(Node wn, Version version) {
        NamedNodeMap attrs = wn.getAttributes();
        Node classNameNode = attrs.getNamedItem("type");
        // fix for migrations
        String className = fixForRenamedClasses(classNameNode.getTextContent());

        Part retVal = null;
        try {
            // Instantiate the correct child class, and call its parsing function.
            retVal = (Part) Class.forName(className).getDeclaredConstructor().newInstance();
            retVal.loadFieldsFromXmlNode(wn);

            // Okay, now load Part-specific fields!
            NodeList nl = wn.getChildNodes();

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);

                if (wn2.getNodeName().equalsIgnoreCase("id")) {
                    retVal.id = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("uniqueId")) {
                    // a save from before parts had an identity has none, and the part keeps the one it was made with
                    readUniqueId(retVal, wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("name")) {
                    retVal.name = fixForRenamedParts(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("unitTonnage")) {
                    retVal.unitTonnage = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("omniPodded")) {
                    retVal.omniPodded = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("quantity")) {
                    retVal.quantity = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("hits")) {
                    retVal.hits = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("timeSpent")) {
                    retVal.timeSpent = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("skillMin")) {
                    retVal.skillMin = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("mode")) {
                    retVal.mode = WorkTime.parseFromString(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("daysToWait")) {
                    retVal.daysToWait = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("techId")) {
                    if (!wn2.getTextContent().equals("null")) {
                        retVal.tech = new PartPersonRef(UUID.fromString(wn2.getTextContent()));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("unitId")) {
                    if (!wn2.getTextContent().equals("null")) {
                        retVal.unit = new PartUnitRef(UUID.fromString(wn2.getTextContent()));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("shorthandedMod")) {
                    retVal.shorthandedMod = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("refitId")) {
                    if (!wn2.getTextContent().equals("null")) {
                        retVal.refitUnit = new PartUnitRef(UUID.fromString(wn2.getTextContent()));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("orderedAheadForUnitId")) {
                    retVal.orderedAheadForUnitId = UUID.fromString(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("daysToArrival")) {
                    retVal.daysToArrival = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("amountPaid")) {
                    retVal.amountPaid = Money.fromXmlString(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("workingOvertime")) {
                    retVal.workingOvertime = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("isTeamSalvaging")) {
                    retVal.isTeamSalvaging = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("isFabricating")) {
                    retVal.isFabricating = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("fabricateUntilSuccess")) {
                    retVal.fabricateUntilSuccess = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("brandNew")) {
                    retVal.brandNew = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("replacementUniqueId")) {
                    retVal.replacementPart = readLinkByIdentity(retVal, wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("replacementId")) {
                    retVal.replacementPart = new PartRef(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("quality")) {
                    retVal.quality = PartQuality.fromNumeric(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("parentPartUniqueId")) {
                    retVal.parentPart = readLinkByIdentity(retVal, wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("parentPartId")) {
                    retVal.parentPart = new PartRef(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("childPartUniqueId")) {
                    PartRef childLink = readLinkByIdentity(retVal, wn2.getTextContent().trim());
                    if (childLink != null) {
                        retVal.childParts.add(childLink);
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("childPartId")) {
                    int childPartId = Integer.parseInt(wn2.getTextContent());
                    if (childPartId > 0) {
                        retVal.childParts.add(new PartRef(childPartId));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("reserveId")) {
                    retVal.reservedBy = new PartPersonRef(UUID.fromString(wn2.getTextContent()));
                }
            }

            // Refit protection of unit id
            if (retVal.unit != null && retVal.refitUnit != null) {
                retVal.setUnit(null);
            }
        } catch (ClassNotFoundException classNotFoundException) {
            LOGGER.error(classNotFoundException, "Could not find Part subclass with name {}, please check if this " +
                                                       "class was not renamed, if that's the case, register its new " +
                                                       "name in the function Part#fixForRenamedClasses", className);
        } catch (Exception ex) {
            LOGGER.error(ex, "Unexpected error {}", ex.getMessage());
        }

        return retVal;
    }

    protected abstract void loadFieldsFromXmlNode(Node wn);

    @Override
    public int getActualTime() {
        double time = getBaseTime() * mode.timeMultiplier;
        if ((getUnit() != null) && (getUnit().hasPrototypeTSM())) {
            time *= 2;
        }
        time *= PlanetaryWorkConditions.getTimeMultiplier(getCampaign(), getUnit());
        return (int) Math.ceil(time);
    }

    @Override
    public int getTimeLeft() {
        // Cannot be less than 0 time left.
        return Math.max(0, getActualTime() - getTimeSpent());
    }

    @Override
    public int getTimeSpent() {
        return timeSpent;
    }

    @Override
    public void addTimeSpent(int m) {
        this.timeSpent += m;
    }

    @Override
    public void resetTimeSpent() {
        this.timeSpent = 0;
    }

    @Override
    public void resetOvertime() {
        this.workingOvertime = false;
    }

    @Override
    public int getSkillMin() {
        return skillMin;
    }

    public void setSkillMin(int i) {
        this.skillMin = i;
    }

    @Override
    public WorkTime getMode() {
        return mode;
    }

    public void setMode(WorkTime wt) {
        if (canChangeWorkMode()) {
            this.mode = wt;
        } else {
            this.mode = WorkTime.NORMAL;
        }
    }

    /*
     * Reset our WorkTime back to normal so that we can adjust as
     * necessary
     */
    public void resetModeToNormal() {
        setMode(WorkTime.NORMAL);
    }

    @Override
    public boolean canChangeWorkMode() {
        return !(isOmniPodded() && isSalvaging());
    }

    /**
     * @return {@code true} if the Weapon Specialist ability applies to work on this part: weapons and physical
     *       weapons
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isWeaponSpecialistWork() {
        return (IPartWork.findCorrectRepairType(this) == PartRepairType.WEAPON) ||
                     (IPartWork.findCorrectMRMSType(this) == PartRepairType.PHYSICAL_WEAPON);
    }

    /**
     * @return {@code true} if the Armor Specialist ability applies to work on this part: any armor
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isArmorSpecialistWork() {
        return IPartWork.findCorrectRepairType(this).isArmour();
    }

    /**
     * @return {@code true} if the Internal Specialist ability applies to work on this part: actuators, electronics,
     *       engines, gyros and locations
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isInternalSpecialistWork() {
        return (IPartWork.findCorrectRepairType(this) == PartRepairType.ACTUATOR) ||
                     (IPartWork.findCorrectMRMSType(this) == PartRepairType.ELECTRONICS) ||
                     (IPartWork.findCorrectMRMSType(this) == PartRepairType.ENGINE) ||
                     (IPartWork.findCorrectMRMSType(this) == PartRepairType.GYRO) ||
                     (IPartWork.findCorrectMRMSType(this) == PartRepairType.MEK_LOCATION) ||
                     (IPartWork.findCorrectMRMSType(this) == PartRepairType.GENERAL_LOCATION);
    }

    @Override
    public TargetRoll getAllMods(final @Nullable Person tech) {
        int difficulty = getDifficulty();

        if (isOmniPodded() &&
                  (isSalvaging() || (this instanceof MissingPart)) &&
                  (getUnit() != null) &&
                  !(getUnit().getEntity() instanceof Tank)) {
            difficulty -= 2;
        }

        if (getMode() == null) {
            resetModeToNormal();
        }

        final TargetRoll mods = new TargetRoll(difficulty, "difficulty");
        final int modeMod = getMode().getMod(getCampaign().getCampaignOptions().get(CampaignOption.DESTROY_BY_MARGIN));
        if (modeMod != 0) {
            mods.addModifier(modeMod, getCurrentModeName());
        }

        if (getUnit() != null) {
            mods.append(getUnit().getSiteMod());
            if (getUnit().getEntity() != null) {
                if (getUnit().getEntity().hasQuirk(OptionsConstants.QUIRK_POS_EASY_MAINTAIN)) {
                    mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.easyToMaintain"));
                } else if (getUnit().getEntity().hasQuirk(OptionsConstants.QUIRK_NEG_DIFFICULT_MAINTAIN)) {
                    mods.addModifier(1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.difficultToMaintain"));
                }

                // Apply obsolete quirk modifier
                int obsoleteMod = getUnit().getEntity().getObsoleteRepairModifier(campaign.getGameYear());
                if (obsoleteMod > 0) {
                    mods.addModifier(obsoleteMod,
                          getFormattedTextAt(RESOURCE_BUNDLE, "Part.modifier.obsolete"));
                }
            }

            if (getUnit().hasPrototypeTSM() &&
                      ((this instanceof MekLocation) ||
                             (this instanceof MissingMekLocation) ||
                             (this instanceof MekActuator) ||
                             (this instanceof MissingMekActuator))) {
                mods.addModifier(2, getTextAt(RESOURCE_BUNDLE, "Part.modifier.prototypeTsm"));
            }
        } else {
            // Parts repaired in the warehouse work under the same conditions a unit would be assigned on arrival,
            // otherwise pulling a component out of a unit would dodge the contract's repair site penalty.
            int warehouseSite = ContractRepairLocation.getBestRepairLocation(getCampaign().getActiveContracts());
            mods.append(Unit.getSiteMod(warehouseSite));
        }

        if (tech != null) {
            if (tech.getOptions().booleanOption(PersonnelOptions.TECH_WEAPON_SPECIALIST) &&
                      isWeaponSpecialistWork()) {
                mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.weaponSpecialist"));
            }

            if (tech.getOptions().booleanOption(PersonnelOptions.TECH_ARMOR_SPECIALIST) &&
                      isArmorSpecialistWork()) {
                mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.armorSpecialist"));
            }

            if (tech.getOptions().booleanOption(PersonnelOptions.TECH_INTERNAL_SPECIALIST) &&
                      isInternalSpecialistWork()) {
                mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.internalSpecialist"));
            }

            if (tech.getOptions().booleanOption(PersonnelOptions.TECH_MAINTAINER)) {
                mods.addModifier(1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.maintainer"));
            }
        }

        return getQualityMods(mods, tech);
    }

    @Override
    public TargetRoll getAllModsForMaintenance() {
        // according to Campaign Ops [p.197] you get a -1 mod when performing a maintenance check on individual parts,
        // but we will make this user customizable
        final TargetRoll mods = new TargetRoll(campaign.getCampaignOptions().get(CampaignOption.MAINTENANCE_BONUS), "maintenance");
        mods.addModifier(Availability.getTechModifier(getTechRating()),
              "tech rating " + getTechRating().getName());

        if (getUnit() == null) {
            return mods;
        }

        mods.append(getUnit().getSiteMod());
        if (getUnit().getEntity() != null) {
            if (getUnit().getEntity().hasQuirk(OptionsConstants.QUIRK_POS_EASY_MAINTAIN)) {
                mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.easyToMaintain"));
            } else if (getUnit().getEntity().hasQuirk(OptionsConstants.QUIRK_NEG_DIFFICULT_MAINTAIN)) {
                mods.addModifier(1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.difficultToMaintain"));
            }

            // Apply obsolete quirk modifier
            int obsoleteMod = getUnit().getEntity().getObsoleteRepairModifier(campaign.getGameYear());
            if (obsoleteMod > 0) {
                mods.addModifier(obsoleteMod,
                      getFormattedTextAt(RESOURCE_BUNDLE, "Part.modifier.obsolete"));
            }
        }

        if (getUnit().getTech() != null) {
            if (getUnit().getTech().getOptions().booleanOption(PersonnelOptions.TECH_WEAPON_SPECIALIST) &&
                      isWeaponSpecialistWork()) {
                mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.weaponSpecialist"));
            }

            if (getUnit().getTech().getOptions().booleanOption(PersonnelOptions.TECH_ARMOR_SPECIALIST) &&
                      isArmorSpecialistWork()) {
                mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.armorSpecialist"));
            }

            if (getUnit().getTech().getOptions().booleanOption(PersonnelOptions.TECH_INTERNAL_SPECIALIST) &&
                      isInternalSpecialistWork()) {
                mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.internalSpecialist"));
            }

            if (getUnit().getTech().getOptions().booleanOption(PersonnelOptions.TECH_MAINTAINER)) {
                mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.maintainer"));
            }
        }

        if (getUnit().hasPrototypeTSM()) {
            mods.addModifier(1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.prototypeTsm"));
        }

        return getCampaign().getCampaignOptions().get(CampaignOption.USE_QUALITY_MAINTENANCE) ?
                     getQualityMods(mods, getUnit().getTech()) :
                     mods;
    }

    /**
     * adds the quality modifiers for repair and maintenance of this part to a TargetRoll
     *
     * @param mods - the {@link TargetRoll} that quality modifiers should be added to
     * @param tech - the {@link Person} that will make the repair or maintenance check, may be null
     *
     * @return the modified {@link TargetRoll}
     */
    private TargetRoll getQualityMods(TargetRoll mods, Person tech) {
        mods.addModifier(getQuality().getRepairModifier(), getQualityName());
        if ((getQuality().getRepairModifier() > 0) &&
                  (null != tech) &&
                  tech.getOptions().booleanOption(PersonnelOptions.TECH_FIXER)) {
            // fixers can ignore the first point of penalty for poor quality
            mods.addModifier(-1, getTextAt(RESOURCE_BUNDLE, "Part.modifier.fixer"));
        }
        return mods;
    }

    public String getCurrentModeName() {
        return mode.name;
    }

    /**
     * @return the time left on this job, as the player's chosen work time display shows it, for example
     *       {@code 3 days (2 days with overtime)}
     */
    protected String getTimeLeftText() {
        return WorkTimeEstimate.describeTimeLeft(getCampaign(), this);
    }

    /**
     * @return the target number modifier for this job, for example {@code <b>TN:</b> +2}
     */
    protected String getTargetNumberText() {
        return formatTargetNumberText(getAllMods(null));
    }

    /**
     * @return the work mode in italics with a leading space, or an empty string in normal mode
     */
    protected String getWorkModeText() {
        return (getMode() == WorkTime.NORMAL) ? "" : (" <i>" + getCurrentModeName() + "</i>");
    }

    /**
     * @return the time left, the target number modifier and the work mode, as one line of the task list
     */
    protected String getTimeAndTargetText() {
        String timeLeft = getTimeLeftText();
        // A job with no time to show, such as armor with none in stock, starts with its target number
        String timePrefix = timeLeft.isEmpty() ? "" : (timeLeft + ' ');
        return timePrefix + getTargetNumberText() + getWorkModeText();
    }

    /**
     * @param targetRoll the modifiers for a job
     *
     * @return the modifiers as the task list labels them, for example {@code <b>TN:</b> +2}
     */
    public static String formatTargetNumberText(TargetRoll targetRoll) {
        return getFormattedTextAt(RESOURCE_BUNDLE, "Part.task.targetNumber", formatTargetModifier(targetRoll));
    }

    /**
     * @param targetRoll the modifiers for a job
     *
     * @return the total modifier with its sign, for example {@code +2} or {@code -1}
     */
    public static String formatTargetModifier(TargetRoll targetRoll) {
        return ((targetRoll.getValue() > -1) ? "+" : "") + targetRoll.getValueAsString();
    }

    @Override
    public @Nullable Person getTech() {
        return tech;
    }

    @Override
    public void setTech(@Nullable Person tech) {
        // keep track of whether this was a salvage operation
        // because the entity may change
        if (null == tech) {
            this.isTeamSalvaging = false;
        } else if (null == getTech()) {
            this.isTeamSalvaging = isSalvaging();
        }
        this.tech = tech;
    }

    public boolean isTeamSalvaging() {
        return null != getTech() && isTeamSalvaging;
    }

    /**
     * @return {@code true} if this (missing) part is being fabricated from scratch rather than replaced from stock
     */
    public boolean isFabricating() {
        return isFabricating;
    }

    /**
     * Flags this part as being fabricated from scratch. Only meaningful for
     * {@link mekhq.campaign.parts.missing.MissingPart} instances; other part types ignore the flag.
     *
     * @param isFabricating whether the part is being fabricated
     */
    public void setFabricating(final boolean isFabricating) {
        this.isFabricating = isFabricating;
    }

    /**
     * @return {@code true} if a failed fabrication attempt should be automatically retried until it succeeds. Only
     *       meaningful while {@link #isFabricating()} is {@code true}.
     */
    public boolean isFabricateUntilSuccess() {
        return fabricateUntilSuccess;
    }

    /**
     * Sets whether a failed fabrication attempt is automatically retried until it succeeds.
     *
     * @param fabricateUntilSuccess whether to retry fabrication until success
     */
    public void setFabricateUntilSuccess(final boolean fabricateUntilSuccess) {
        this.fabricateUntilSuccess = fabricateUntilSuccess;
    }

    /**
     * Gets the team member who has reserved this part for overnight work.
     *
     * @return the {@link Person} who reserved this part, or {@code null} if the part is not reserved
     */
    @Deprecated(since = "0.51.0", forRemoval = true)
    public Person getReservedBy() {
        return reservedBy;
    }

    /**
     * Sets the team member who has reserved this part for work they are performing overnight.
     *
     * @param tech The team member.
     */
    public void setReservedBy(@Nullable Person tech) {
        this.reservedBy = tech;
    }

    @Override
    public String getPartName() {
        return name;
    }

    @Override
    public PartRepairType getMRMSOptionType() {
        return PartRepairType.GENERAL;
    }

    @Override
    public PartRepairType getRepairPartType() {
        return getMRMSOptionType();
    }

    @Override
    public void fix() {
        setHits(0);
        resetRepairSettings();
    }

    /**
     * Sets minimum skill, shorthanded mod, and rush job/extra time setting to defaults.
     */
    public void resetRepairSettings() {
        skillMin = SkillType.EXP_GREEN;
        shorthandedMod = 0;
        mode = WorkTime.NORMAL;
    }

    @Override
    public String fail(int rating) {
        skillMin = ++rating;
        timeSpent = 0;
        shorthandedMod = 0;
        return ReportingUtilities.messageSurroundedBySpanWithColor(ReportingUtilities.getNegativeColor(),
              "<b> failed</b>") + "." + getBeyondRepairReport();
    }

    /**
     * Tells the player when a failed repair has left this part beyond repair, which no tech can then work on. Without
     * it the report only said the repair failed, and the part just dropped out of the repair lists.
     *
     * @return the sentence to add to the failure report, or an empty string while the part can still be repaired
     */
    private String getBeyondRepairReport() {
        if (!isDamagedBeyondRepair()) {
            return "";
        }
        boolean isReplaceable = isReplaceable();
        LOGGER.info("[BeyondRepair] {} on {} is now damaged beyond repair; replaceable: {}", getName(),
              (unit == null) ? "no unit" : unit.getName(), isReplaceable);
        String reportKey = isReplaceable ? "Part.fail.beyondRepair" : "Part.fail.beyondRepairNotReplaceable";
        return " " + getTextAt(RESOURCE_BUNDLE, reportKey);
    }

    /**
     * @return {@code true} if this part can be scrapped and a replacement fitted, which is how a part beyond repair is
     *       dealt with. A part that can never be scrapped, such as a vehicle location, cannot be replaced either.
     */
    public boolean isReplaceable() {
        return !canNeverScrap();
    }

    /**
     * Whether this part's current task can fail its own check. A task that cannot, such as a routine reload that
     * succeeds automatically, can only have been left impossible in error.
     *
     * @return {@code true} if the current task can genuinely fail
     *
     * @author Illiani
     * @since 0.51.01
     */
    protected boolean canFailItsOwnCheck() {
        return true;
    }

    /**
     * Clears a difficulty raised above Legendary on a task that can never genuinely fail. Before impossible tasks were
     * held, a task carried over while its unit was deployed was rolled anyway and failed, which left such a task
     * impossible for good. A task that can genuinely fail keeps its difficulty, since a failure at Legendary is
     * permanent.
     *
     * @return {@code true} if the difficulty was cleared
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean clearImpossibleDifficulty() {
        if ((getSkillMin() <= SkillType.EXP_LEGENDARY) || canFailItsOwnCheck()) {
            return false;
        }

        resetRepairSettings();
        return true;
    }

    @Override
    public String succeed() {
        if (isSalvaging()) {
            remove(true);
            return ReportingUtilities.messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                                             .getFontColorPositiveHexColor(),
                  "<b> salvaged</b>") + ".";
        } else {
            fix();
            return ReportingUtilities.messageSurroundedBySpanWithColor(MekHQ.getMHQOptions()
                                                                             .getFontColorPositiveHexColor(),
                  "<b> fixed</b>") + ".";
        }
    }

    /**
     * Gets a string containing details regarding the part, e.g. OmniPod or how many hits it has taken and its repair
     * cost.
     *
     * @return A string containing details regarding the part.
     */
    @Override
    public String getDetails() {
        return getDetails(true);
    }

    /**
     * Gets a string containing details regarding the part, and optionally include information on its repair status.
     *
     * @param includeRepairDetails {@code true} if the details should include information such as the number of hits or
     *                             how much it would cost to repair the part.
     *
     * @return A string containing details regarding the part.
     */
    @Override
    public String getDetails(boolean includeRepairDetails) {
        StringJoiner details = new StringJoiner(", ");
        if (!StringUtils.isEmpty(getLocationName())) {
            details.add(getLocationName());
        }

        if (isOmniPodded()) {
            details.add("OmniPod");
        }

        if (showsUnitTonnageInDetails()) {
            details.add(getUnitTonnage() + " tons");
        }

        if (this instanceof MekGyro gyro) {
            // We only want to display the decimal point if it's not zero
            String tonnage = TONNAGE_FORMATTER.format(gyro.getTonnage());
            details.add(tonnage + " ton");
        }

        if (includeRepairDetails && hits > 0) {
            details.add(hits + (hits == 1 ? " hit" : " hits"));
            if (campaign.getCampaignOptions().get(CampaignOption.PAY_FOR_REPAIRS)) {
                details.add(getFormattedTextAt(RESOURCE_BUNDLE, "Part.repairCost.details",
                      getRepairCost()
                                  .multipliedBy(RepairCosts.getRepairCostMultiplier(campaign, unit))
                                  .toAmountAndSymbolString()));
            }
        }
        return details.toString();
    }

    @Override
    public boolean isSalvaging() {
        if (null != unit) {
            return unit.isSalvage() || isMountedOnDestroyedLocation() || isTeamSalvaging();
        }
        return false;
    }

    public String checkScrappable() {
        return null;
    }

    public boolean canNeverScrap() {
        return false;
    }

    public String scrap() {
        String msg;

        if (null == getUnit()) {
            msg = getName() + " scrapped.";
        } else {
            msg = getName() + " on " + unit.getName() + " scrapped.";
        }

        remove(false);
        return msg;
    }

    @Override
    public boolean hasWorkedOvertime() {
        return workingOvertime;
    }

    @Override
    public void setWorkedOvertime(boolean b) {
        workingOvertime = b;
    }

    @Override
    public int getShorthandedMod() {
        return shorthandedMod;
    }

    @Override
    public void setShorthandedMod(int i) {
        shorthandedMod = i;
    }

    @Override
    public abstract Part clone();

    /**
     * Reads a saved link to another part by its identity.
     *
     * @return the link, or {@code null} if the identity cannot be read, which drops the link
     */
    private static @Nullable PartRef readLinkByIdentity(Part part, String uniqueIdText) {
        try {
            return new PartRef(UUID.fromString(uniqueIdText));
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("[PartIdentity] Part {} has an unreadable link '{}'; the link is dropped", part.id,
                  uniqueIdText);
            return null;
        }
    }

    private static void readUniqueId(Part part, String uniqueIdText) {
        try {
            part.uniqueId = UUID.fromString(uniqueIdText);
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("[PartIdentity] Part {} has an unreadable identity '{}'; it keeps a new one", part.id,
                  uniqueIdText);
        }
    }

    protected void copyBaseData(Part part) {
        this.mode = part.mode;
        this.hits = part.hits;
        this.brandNew = part.brandNew;
        this.omniPodded = part.omniPodded;
        this.quality = part.quality;
    }

    /**
     * Sets the unit which has reserved this part for a refit.
     *
     * @param unit The unit reserving this part for a refit.
     */
    public void setRefitUnit(@Nullable Unit unit) {
        refitUnit = unit;
    }

    /**
     * Gets the unit which reserved this part for a refit.
     *
     * @return The unit reserving this part.
     */
    public @Nullable Unit getRefitUnit() {
        return refitUnit;
    }

    /**
     * Gets a value indicating if the part is reserved for a refit.
     */
    public boolean isReservedForRefit() {
        return refitUnit != null;
    }

    /**
     * @return the id of the unit whose refit this part was ordered ahead for, or {@code null} for an ordinary spare
     */
    public @Nullable UUID getOrderedAheadForUnitId() {
        return orderedAheadForUnitId;
    }

    /**
     * Labels the part, or its order, with the unit whose refit it was ordered ahead for.
     *
     * @param unitId the unit's id, or {@code null} to clear the label
     */
    public void setOrderedAheadForUnitId(@Nullable UUID unitId) {
        orderedAheadForUnitId = unitId;
    }

    /**
     * @param personId a person's id
     *
     * @return {@code true} if this part is reserved for overnight work by that person
     */
    boolean isReservedByPerson(UUID personId) {
        return (reservedBy != null) && personId.equals(reservedBy.getId());
    }

    /**
     * Gets a value indicating if the part is reserved for an overnight replacement task.
     */
    public boolean isReservedForReplacement() {
        return reservedBy != null;
    }

    public boolean isUsedForRefitPlanning() {
        return usedForRefitPlanning;
    }

    public void setUsedForRefitPlanning(boolean flag) {
        usedForRefitPlanning = flag;
    }

    /**
     * Sets the number of days until the part arrives.
     *
     * @param days The number of days until the part arrives.
     */
    public void setDaysToArrival(int days) {
        daysToArrival = Math.max(days, 0);
        if (daysToArrival == 0) {
            // an order that has arrived can no longer be cancelled, so there is nothing left to refund
            amountPaid = Money.zero();
        }
    }

    /**
     * Gets the number of days until the part arrives.
     */
    public int getDaysToArrival() {
        return daysToArrival;
    }

    /**
     * @return what the force paid for this whole stack while it is on order; zero once it has arrived, or when it cost
     *       nothing (a free order, salvage, or a part that came with a refit kit)
     */
    public Money getAmountPaid() {
        return amountPaid;
    }

    /**
     * Records what the force paid for this whole stack while it is on order, so cancelling the order refunds only what
     * was actually spent.
     *
     * @param amountPaid the total paid for the stack
     */
    public void setAmountPaid(Money amountPaid) {
        this.amountPaid = Objects.requireNonNull(amountPaid);
    }

    /**
     * Shrinks what was paid for this stack in proportion when some of it is taken away, so what is left only carries
     * its own share.
     *
     * @param remaining how much of the stack is left (parts, armor points or shots)
     * @param total     how much the stack held before
     */
    public void keepShareOfAmountPaid(int remaining, int total) {
        if ((remaining >= 0) && (remaining < total)) {
            amountPaid = amountPaid.multipliedBy((long) remaining).dividedBy(total);
        }
    }

    /**
     * Gets a value indicating whether the part is present.
     */
    public boolean isPresent() {
        return daysToArrival == 0;
    }

    /**
     * Gets a value indicating whether the part is on hand where it is kept: delivered, and not on its way to another
     * place. A spare sent to another place is filed in that place's warehouse while it travels, but can't be used
     * there until it lands.
     *
     * @see LocationUtils#isOnTheWay
     */
    public boolean isOnHand() {
        return isPresent() && !LocationUtils.isOnTheWay(this);
    }

    @Override
    public boolean canBeManuallyDispatched() {
        // A part still in transit from a purchase hasn't arrived yet, and a reserved part is committed to work.
        return isPresent() && !isReservedForRefit() && !isReservedForReplacement();
    }

    @Override
    public boolean isBeingWorkedOn() {
        return getTech() != null;
    }

    public boolean onBadHipOrShoulder() {
        return false;
    }

    public boolean isMountedOnDestroyedLocation() {
        return false;
    }

    public boolean isPartForEquipmentNum(int index, int loc) {
        return false;
    }

    public boolean isInSupply() {
        return true;
    }

    /**
     * Gets the number of parts on-hand.
     */
    public int getQuantity() {
        return quantity;
    }

    public int getTotalQuantity() {
        return getQuantity();
    }

    public int getSellableQuantity() {
        return getQuantity();
    }

    /**
     * Adjusts the quantity of parts in stock by a specified delta value. The new quantity is calculated by adding the
     * given delta to the current quantity. The part will be removed if the final quantity is less than 1.
     *
     * @param delta The value by which to change the quantity. A positive value increases the stock, while a negative
     *              value decreases it.
     */
    public void changeQuantity(int delta) {
        setQuantity(quantity + delta);
    }

    /**
     * Increases the stock quantity of the part by one. The method calls {@link #changeQuantity(int)} with a delta of
     * {@code 1}. The part will be removed if the final quantity is less than 1.
     *
     * @deprecated Use {@link #changeQuantity(int)} directly with a delta of {@code 1} for more explicit control over
     *       quantity adjustments.
     */
    @Deprecated(since = "0.50.04")
    public void incrementQuantity() {
        changeQuantity(1);
    }

    /**
     * Decreases the stock quantity of the part by one. The method calls {@link #changeQuantity(int)} with a delta of
     * {@code -1}. The part will be removed if the final quantity is less than 1.
     *
     * @deprecated Use {@link #changeQuantity(int)} directly with a delta of {@code -1} for more explicit control over
     *       quantity adjustments.
     */
    @Deprecated(since = "0.50.04")
    public void decrementQuantity() {
        changeQuantity(-1);
    }

    /**
     * A method to set the number of parts en masse.
     *
     * @param number The new number of spares in the pile.
     */
    public void setQuantity(int number) {
        quantity = Math.max(number, 0);
        if (quantity == 0) {
            for (Part childPart : childParts) {
                getWarehouse().removePart(childPart);
            }
            getWarehouse().removePart(this);
        }
    }

    /**
     * Gets a value indicating whether this is a spare part.
     */
    public boolean isSpare() {
        return (unit == null) && (parentPart == null) && (refitUnit == null) && (reservedBy == null);
    }

    /**
     * Determines whether this part is currently in use or reserved, making it unavailable as a spare.
     *
     * <p>A part is considered used or reserved if it meets any of the following conditions:</p>
     * <ul>
     *     <li>It has a parent part (is installed in another part or unit)</li>
     *     <li>It is reserved for a refit</li>
     *     <li>It is reserved by a technician</li>
     * </ul>
     *
     * <p>This method uses less restrictive criteria than {@link #isSpare()}, which also checks whether
     * the part is assigned to a unit.</p>
     *
     * @return {@code true} if this part is in use or reserved; {@code false} if it is available as a spare
     *
     * @author Illiani
     * @since 0.50.10
     */
    public boolean isPartUsedOrReserved() {
        return !((parentPart == null) && (refitUnit == null) && (reservedBy == null));
    }

    /**
     * Returns the base quantity of this part for Parts In Use reporting, without checking whether the part is reserved
     * or in use.
     *
     * <p>Returns {@code 1} if the part is assigned to a unit, or the part's stored quantity otherwise.</p>
     *
     * <p>Subclasses that track quantity differently (e.g. {@code Armor} using armor points, or {@code AmmoStorage}
     * using shots) should override this method.</p>
     *
     * @return the base quantity of this part for reporting purposes
     *
     * @see #getQuantityForPartsInUse()
     */
    public int getBaseQuantityForPartsInUse() {
        return (this.getUnit() != null) ? 1 : this.getQuantity();
    }

    /**
     * Gets the quantity of this part if it is currently in use (not available as a spare).
     *
     * <p>This method returns {@code 0} if {@link #isPartUsedOrReserved()} is {@code true}, which covers
     * any of the following conditions:</p>
     * <ul>
     *     <li>The part is a sub-component of another part ({@code parentPart != null})</li>
     *     <li>The part is reserved for a refit ({@code refitUnit != null})</li>
     *     <li>The part is reserved by a technician for overnight work ({@code reservedBy != null})</li>
     * </ul>
     *
     * <p>Otherwise, it delegates to {@link #getBaseQuantityForPartsInUse()}.</p>
     *
     * @return {@code 0} if the part is reserved or a sub-component, otherwise the base quantity
     *
     * @see #isPartUsedOrReserved()
     * @see #getBaseQuantityForPartsInUse()
     */
    public int getQuantityForPartsInUse() {
        if (isPartUsedOrReserved()) {
            return 0;
        }

        return getBaseQuantityForPartsInUse();
    }

    @Override
    public boolean isRightTechType(String skillType) {
        return true;
    }

    public boolean isOmniPoddable() {
        return false;
    }

    public int getDaysToWait() {
        return daysToWait;
    }

    public void resetDaysToWait() {
        this.daysToWait = campaign.getCampaignOptions().get(CampaignOption.WAITING_PERIOD);
    }

    public void decrementDaysToWait() {
        if (daysToWait > 0) {
            daysToWait--;
        }
    }

    public String getShoppingListReport(int quan) {
        return getFormattedTextAt(RESOURCE_BUNDLE, "Part.shoppingListReport", getQuantityName(quan), quan);
    }

    public String getArrivalReport() {
        return getFormattedTextAt(RESOURCE_BUNDLE, "Part.arrivalReport", getQuantityName(quantity), quantity);
    }

    public String getQuantityName(int quantity) {
        return formatQuantityName(quantity, getName());
    }

    /**
     * Names a quantity of an item without guessing at an English plural, which turned "Vehicle Sensors" into
     * "Vehicle Sensorss": one item reads "1 Medium Laser", more read "2 x Medium Laser".
     *
     * @param quantity how many there are
     * @param name     the item's name
     *
     * @return the quantity and name for a report
     */
    public static String formatQuantityName(int quantity, String name) {
        return getFormattedTextAt(RESOURCE_BUNDLE, "Part.quantityName", quantity, name);
    }

    /**
     * Get the acquisition work to acquire a new part of this type For most parts this is just getMissingPart(), but
     * some override it
     *
     * @return the acquisition work to acquire a new part of this type
     */
    public IAcquisitionWork getAcquisitionWork() {
        return getMissingPart();
    }

    public void doMaintenanceDamage(int d) {
        setHits(getHits() + d);
        updateConditionFromPart();
        updateConditionFromEntity(false);
    }

    /**
     * Whether a failed maintenance check can still damage this part. A location or hull that is already destroyed has
     * nothing left to damage.
     *
     * @return {@code true} if maintenance damage would change this part
     */
    public boolean canTakeMaintenanceDamage() {
        return true;
    }

    /**
     * The structure a location or hull keeps after maintenance damage. Maintenance damage never destroys it, so it stops
     * at 1 point. One that is already destroyed stays destroyed: raising it back to 1 point would make a wreck
     * repairable again.
     *
     * @param structure the structure points before the damage
     * @param damage    the maintenance damage
     *
     * @return the structure points after the damage
     */
    protected int getStructureAfterMaintenanceDamage(int structure, int damage) {
        if (structure < 1) {
            LOGGER.debug("[MaintenanceDamage] {} on {}: already destroyed, so maintenance damage leaves it as it is",
                  getName(), (unit == null) ? "no unit" : unit.getName());
            return structure;
        }
        return Math.max(structure - damage, 1);
    }

    public PartQuality getQuality() {
        return quality;
    }

    public void improveQuality() {
        quality = quality.improveQuality();
    }

    public void reduceQuality() {
        quality = quality.reduceQuality();
    }

    public void setQuality(PartQuality q) {
        quality = q;
    }

    public boolean needsMaintenance() {
        return true;
    }

    public abstract String getLocationName();

    /**
     * Sets the parent part.
     *
     * @param part The parent part.
     */
    public void setParentPart(@Nullable Part part) {
        parentPart = part;
    }

    /**
     * Gets the parent part, or null if none exists.
     */
    public @Nullable Part getParentPart() {
        return parentPart;
    }

    /**
     * Gets a value indicating whether this part has a parent part.
     */
    public boolean hasParentPart() {
        return parentPart != null;
    }

    /**
     * Gets a value indicating whether this part has child parts.
     */
    public boolean hasChildParts() {
        return !childParts.isEmpty();
    }

    /**
     * Gets a list of child parts for this part.
     */
    public List<Part> getChildParts() {
        return Collections.unmodifiableList(childParts);
    }

    /**
     * Adds a child part to this part.
     *
     * @param childPart The part to add as a child.
     */
    public void addChildPart(Part childPart) {
        childParts.add(Objects.requireNonNull(childPart));
        childPart.setParentPart(this);
    }

    /**
     * Removes a child part from this part.
     *
     * @param childPart The child part to remove.
     */
    public void removeChildPart(Part childPart) {
        Objects.requireNonNull(childPart);

        if (childParts.remove(childPart)) {
            childPart.setParentPart(null);
        }
    }

    /**
     * Removes all child parts from this part.
     */
    public void removeAllChildParts() {
        for (Part childPart : childParts) {
            childPart.setParentPart(null);
        }
        childParts = new ArrayList<>();
    }

    /**
     * Reserve a part for overnight work
     */
    @Override
    public void reservePart() {
        // nothing goes here for real parts. Only missing parts need to reserve a
        // replacement
    }

    @Override
    public void cancelReservation() {
        // nothing goes here for real parts. Only missing parts need to reserve a
        // replacement
    }

    /**
     * Make any changes to the part needed for adding to the campaign
     */
    public void postProcessCampaignAddition() {
        // do nothing
    }

    public boolean isInLocation(String loc) {
        if (null == unit || null == unit.getEntity()) {
            return false;
        }
        return getLocation() == getUnit().getEntity().getLocationFromAbbr(loc);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(getName());
        sb.append(' ');
        sb.append(getDetails());
        sb.append(", q: ");
        sb.append(quantity);
        if (null != unit) {
            sb.append(", mounted: ");
            sb.append(unit);
        }
        return sb.toString();
    }

    public static String[] findPartImage(IPartWork part) {
        String imgBase = null;
        PartRepairType repairType = IPartWork.findCorrectRepairType(part);

        switch (repairType) {
            case ARMOUR:
                imgBase = "armor";
                break;
            case AMMUNITION:
                imgBase = "ammo";
                break;
            case ACTUATOR:
                imgBase = "actuator";
                break;
            case ENGINE:
                imgBase = "engine";
                break;
            case ELECTRONICS:
                imgBase = "electronics";
                break;
            case HEAT_SINK:
                imgBase = "heatsink";
                break;
            case WEAPON:
                EquipmentType equipmentType = null;

                if (part instanceof EquipmentPart) {
                    equipmentType = ((EquipmentPart) part).getType();
                } else if (part instanceof MissingEquipmentPart) {
                    equipmentType = ((MissingEquipmentPart) part).getType();
                }

                if (equipmentType != null) {
                    if (equipmentType.hasFlag(WeaponType.F_LASER)) {
                        imgBase = "laser";
                    } else if (equipmentType.hasFlag(WeaponType.F_MISSILE)) {
                        imgBase = "missile";
                    } else if (equipmentType.hasFlag(WeaponType.F_BALLISTIC)) {
                        imgBase = "ballistic";
                    } else if (equipmentType.hasFlag(WeaponType.F_ARTILLERY)) {
                        imgBase = "artillery";
                    }
                }

                break;
            case MEK_LOCATION:
            case POD_SPACE:
                imgBase = "location_mek";
                break;
            case PHYSICAL_WEAPON:
                imgBase = "melee";
                break;
            default:
                break;
        }

        if (imgBase == null) {
            imgBase = "equipment";
        }

        String[] imgData = new String[2];
        imgData[0] = "data/images/misc/repair/";
        imgData[1] = imgBase;

        return imgData;
    }

    public abstract ITechnology getTechAdvancement();

    @Override
    public boolean isClan() {
        return getTechAdvancement().isClan();
    }

    @Override
    public boolean isMixedTech() {
        return false;
    }

    @Override
    public TechBase getTechBase() {
        return getTechAdvancement().getTechBase();
    }

    @Override
    public @Nonnull TechRating getTechRating() {
        return getTechAdvancement().getTechRating();
    }

    @Override
    public int getIntroductionDate() {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getIntroductionDate(), TA_POD.getIntroductionDate());
        }
        return getTechAdvancement().getIntroductionDate();
    }

    @Override
    public int getIntroductionDate(boolean clan) {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getIntroductionDate(clan), TA_POD.getIntroductionDate(clan));
        }
        return getTechAdvancement().getIntroductionDate(clan);
    }

    @Override
    public int getPrototypeDate() {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getPrototypeDate(), TA_POD.getPrototypeDate());
        }
        return getTechAdvancement().getPrototypeDate();
    }

    @Override
    public int getPrototypeDate(boolean clan) {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getPrototypeDate(clan), TA_POD.getPrototypeDate(clan));
        }
        return getTechAdvancement().getPrototypeDate(clan);
    }

    @Override
    public int getProductionDate() {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getProductionDate(), TA_POD.getProductionDate());
        }
        return getTechAdvancement().getProductionDate();
    }

    @Override
    public int getProductionDate(boolean clan) {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getProductionDate(clan), TA_POD.getProductionDate(clan));
        }
        return getTechAdvancement().getProductionDate(clan);
    }

    @Override
    public int getCommonDate() {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getCommonDate(), TA_POD.getCommonDate());
        }
        return getTechAdvancement().getCommonDate();
    }

    @Override
    public int getCommonDate(boolean clan) {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getCommonDate(clan), TA_POD.getCommonDate(clan));
        }
        return getTechAdvancement().getCommonDate(clan);
    }

    @Override
    public int getExtinctionDate() {
        return getTechAdvancement().getExtinctionDate();
    }

    @Override
    public int getExtinctionDate(boolean clan) {
        return getTechAdvancement().getExtinctionDate(clan);
    }

    @Override
    public int getReintroductionDate() {
        return getTechAdvancement().getReintroductionDate();
    }

    @Override
    public int getReintroductionDate(boolean clan) {
        return getTechAdvancement().getReintroductionDate(clan);
    }

    @Override
    public AvailabilityValue getBaseAvailability(Era era) {
        if (omniPodded) {
            AvailabilityValue av = getTechAdvancement().getBaseAvailability(era);
            AvailabilityValue podRating = TA_POD.getBaseAvailability(era);
            return podRating.isBetterThan(av) ? podRating : av;
        }
        return getTechAdvancement().getBaseAvailability(era);
    }

    public AvailabilityValue getAvailability() {
        return calcYearAvailability(campaign.getGameYear(), campaign.useClanTechBase(), campaign.getTechFaction());
    }

    @Override
    public AvailabilityValue calcYearAvailability(int year, boolean clan) {
        AvailabilityValue av = getTechAdvancement().calcYearAvailability(campaign.getGameYear(),
              campaign.getPlayerForce().getFaction().isClan());
        if (omniPodded) {
            AvailabilityValue podRating = TA_POD.calcYearAvailability(campaign.getGameYear(),
                  campaign.getPlayerForce().getFaction().isClan());
            if (podRating.isBetterThan(av)) {
                av = podRating;
            }
        }
        return av;
    }

    @Override
    public int getIntroductionDate(boolean clan, Faction faction) {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getIntroductionDate(clan, faction),
                  TA_POD.getIntroductionDate(clan, faction));
        }
        return getTechAdvancement().getIntroductionDate(clan, faction);
    }

    @Override
    public int getPrototypeDate(boolean clan, Faction faction) {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getPrototypeDate(clan, faction),
                  TA_POD.getPrototypeDate(clan, faction));
        }
        return getTechAdvancement().getPrototypeDate(clan, faction);
    }

    @Override
    public int getProductionDate(boolean clan, Faction faction) {
        if (omniPodded) {
            return Math.max(getTechAdvancement().getProductionDate(clan, faction),
                  TA_POD.getProductionDate(clan, faction));
        }
        return getTechAdvancement().getProductionDate(clan, faction);
    }

    @Override
    public int getExtinctionDate(boolean clan, Faction faction) {
        return getTechAdvancement().getExtinctionDate(clan, faction);
    }

    @Override
    public int getReintroductionDate(boolean clan, Faction faction) {
        return getTechAdvancement().getReintroductionDate(clan, faction);
    }

    @Override
    public SimpleTechLevel getStaticTechLevel() {
        if (omniPodded) {
            return SimpleTechLevel.max(getTechAdvancement().getStaticTechLevel(), SimpleTechLevel.STANDARD);
        }
        return getTechAdvancement().getStaticTechLevel();
    }

    public void fixReferences(Campaign campaign) {
        if (replacementPart instanceof PartRef replacementLink) {
            replacementPart = PartLinkResolver.resolve(campaign, this, replacementLink, LinkKind.REPLACEMENT);
        }

        if (parentPart instanceof PartRef parentLink) {
            parentPart = PartLinkResolver.resolve(campaign, this, parentLink, LinkKind.PARENT);
        }

        for (int childIndex = childParts.size() - 1; childIndex >= 0; --childIndex) {
            if (childParts.get(childIndex) instanceof PartRef childLink) {
                Part childPart = PartLinkResolver.resolve(campaign, this, childLink, LinkKind.CHILD);
                if (childPart != null) {
                    childParts.set(childIndex, childPart);
                } else {
                    childParts.remove(childIndex);
                }
            }
        }

        if (tech instanceof PartPersonRef) {
            UUID id = tech.getId();
            tech = campaign.getPlayerForce().getHumanResources().getPerson(id);
            if (tech == null) {
                LOGGER.error("Part {} ('{}') references missing tech {}", getId(), getName(), id);
            }
        }
        if (reservedBy instanceof PartPersonRef) {
            UUID id = reservedBy.getId();
            reservedBy = campaign.getPlayerForce().getHumanResources().getPerson(id);
            if (reservedBy == null) {
                LOGGER.error("Part {} ('{}') references missing tech (reservation) {}", getId(), getName(), id);
            }
        }

        if (unit instanceof PartUnitRef) {
            UUID id = unit.getId();
            unit = campaign.getUnit(id);
            if (unit == null) {
                LOGGER.error("Part {} ('{}') references missing unit (reservation) {}", getId(), getName(), id);
            }
        }

        if (refitUnit instanceof PartUnitRef) {
            UUID id = refitUnit.getId();
            refitUnit = campaign.getUnit(id);
            if (refitUnit == null) {
                LOGGER.error("Part {} ('{}') references missing refit unit {}", getId(), getName(), id);
            }
        }
    }

    public static class PartRef extends Part {
        /** The identity of the linked part, or {@code null} for a link from an older save, which names a number */
        private final UUID linkedUniqueId;

        public PartRef(int id) {
            this.id = id;
            this.linkedUniqueId = null;
        }

        /**
         * @param linkedUniqueId the identity of the linked part
         */
        public PartRef(UUID linkedUniqueId) {
            this.linkedUniqueId = linkedUniqueId;
        }

        /**
         * @return the identity of the linked part, or {@code null} if the link names a part number from an older save
         */
        public @Nullable UUID getLinkedUniqueId() {
            return linkedUniqueId;
        }

        /**
         * A link that is saved before it is resolved keeps pointing at the part it names.
         */
        @Override
        public UUID getUniqueId() {
            return (linkedUniqueId == null) ? super.getUniqueId() : linkedUniqueId;
        }

        @Override
        public int getBaseTime() {
            return 0;
        }

        @Override
        public void updateConditionFromEntity(boolean checkForDestruction) {
        }

        @Override
        public void updateConditionFromPart() {
        }

        @Override
        public void remove(boolean salvage) {
        }

        @Override
        public MissingPart getMissingPart() {
            return null;
        }

        @Override
        public int getLocation() {
            return 0;
        }

        @Override
        public @Nullable String checkFixable() {
            return null;
        }

        @Override
        public boolean needsFixing() {
            return false;
        }

        @Override
        public int getDifficulty() {
            return 0;
        }

        @Override
        public Money getStickerPrice() {
            return null;
        }

        @Override
        public double getTonnage() {
            return 0;
        }

        @Override
        public boolean isSamePartType(Part part) {
            return false;
        }

        @Override
        public void writeToXML(final PrintWriter pw, int indent) {

        }

        @Override
        protected void loadFieldsFromXmlNode(Node wn) {

        }

        @Override
        public Part clone() {
            return null;
        }

        @Override
        public String getLocationName() {
            return null;
        }

        @Override
        public ITechnology getTechAdvancement() {
            return null;
        }
    }

    public static class PartPersonRef extends Person {
        private PartPersonRef(UUID id) {
            super(id);
        }
    }

    public static class PartUnitRef extends Unit {

        private PartUnitRef(UUID id) {
            setId(id);
        }
    }
}
