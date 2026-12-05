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
package mekhq.campaign.parts.missing;

import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.messageSurroundedBySpanWithColor;

import java.io.PrintWriter;
import java.text.MessageFormat;

import jakarta.annotation.Nullable;
import megamek.common.enums.AvailabilityValue;
import megamek.common.enums.Faction;
import megamek.common.enums.TechBase;
import megamek.common.rolls.TargetRoll;
import mekhq.campaign.Campaign;
import mekhq.campaign.LocalWarehouse;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.finances.Money;
import mekhq.campaign.parts.Availability;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.PartInventory;
import mekhq.campaign.parts.StockCount;
import mekhq.campaign.parts.equipment.MissingAmmoBin;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.work.IAcquisitionWork;
import mekhq.campaign.work.IFabricatable;
import mekhq.utilities.ReportingUtilities;

/**
 * A missing part is a placeholder on a unit to indicate that a replacement task needs to be performed
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public abstract class MissingPart extends Part implements IAcquisitionWork, IFabricatable {

    public MissingPart(int tonnage, Campaign c) {
        super(tonnage, false, c);
    }

    public MissingPart(int tonnage, boolean isOmniPodded, Campaign c) {
        super(tonnage, isOmniPodded, c);
    }

    @Override
    public MissingPart clone() {
        //should never be called
        return null;
    }

    @Override
    public Money getStickerPrice() {
        // missing parts aren't worth a thing
        return Money.zero();
    }

    @Override
    public Money getBuyCost() {
        return getNewPart().getPurchaseCost();
    }

    @Override
    public boolean isSalvaging() {
        return false;
    }

    @Override
    public String getStatus() {
        return "Destroyed";
    }

    @Override
    public boolean isSamePartType(Part part) {
        //missing parts should always return false
        return false;
    }

    @Override
    public String getDesc() {
        StringBuilder toReturn = new StringBuilder();
        toReturn.append("<html><b>").append(isFabricating() ? "Fabricate " : "Replace ").append(getName());
        if (isUnitTonnageMatters()) {
            toReturn.append(" (").append(getUnitTonnage()).append(" ton)");
        }
        if (isFabricating() && isFabricateUntilSuccess()) {
            toReturn.append(" (until success)");
        }
        toReturn.append(" - ")
              .append(messageSurroundedBySpanWithColor(SkillType.getExperienceLevelColor(getSkillMin()),
                    SkillType.getExperienceLevelName(getSkillMin()) + "+"))
              .append("</b><br/>")
              .append(getDetails())
              .append("<br/>");

        if (getSkillMin() <= SkillType.EXP_LEGENDARY) {
            toReturn.append(getTimeAndTargetText());
        }
        toReturn.append("</html>");
        return toReturn.toString();
    }

    @Override
    public String succeed() {
        boolean wasFabricating = isFabricating();
        if (wasFabricating) {
            // The fabrication cost is charged per attempt, whether it succeeds or fails.
            chargeFabricationAttempt(campaign.getPlayerForce().getFinances());
            // Supply the freshly fabricated component as this part's replacement so the normal fix() path below
            // installs it - with the correct slot/location linkage handled by each part type's own fix() override -
            // exactly as if it had been pulled from stock.
            prepareFabricatedReplacement();
        }
        fix();
        return messageSurroundedBySpanWithColor(ReportingUtilities.getPositiveColor(),
              wasFabricating ? " <b>fabricated</b>." : " <b>replaced</b>.");
    }

    /**
     * Gets a copy of a spare part ready to go on the unit in place of this missing part. Most parts need nothing; a
     * part that is placed by location, such as a turret, moves the copy to this part's location.
     *
     * @param replacement a copy of the spare part that replaces this one
     *
     * @return the part to install
     */
    protected Part prepareReplacement(Part replacement) {
        return replacement;
    }

    @Override
    public void fix() {
        Part replacement = findReplacement(false);
        if (replacement != null) {
            Part actualReplacement = prepareReplacement(replacement.clone());

            // Assign the replacement part to the unit
            unit.addPart(actualReplacement);

            // Add the replacement part to the campaign (after adding to the unit)
            campaign.getQuartermaster().addPart(actualReplacement, 0, false);

            replacement.changeQuantity(-1);

            remove(false);

            actualReplacement.updateConditionFromPart();
        }
    }

    /**
     * Creates a brand-new fabricated component and assigns it as this part's replacement, so the normal {@link #fix()}
     * path for this specific part type installs it (with the correct slot/location linkage). The fabricated component's
     * quality matches that of the unit it is installed in (individual per-part quality tracking from the margin of
     * success is not modeled). The monetary cost of the attempt is charged separately, per attempt, by
     * {@link IFabricatable#chargeFabricationAttempt}.
     */
    private void prepareFabricatedReplacement() {
        if (unit == null) {
            return;
        }

        // Fabricating despite having a spare in stock is a legal choice, and reservePart() (which doesn't know about
        // fabrication) may have reserved that spare for this task. Release it before overwriting the replacement
        // reference, otherwise the stock part is left permanently reservedBy the tech and unusable.
        cancelReservation();

        Part fabricated = getNewPart();
        fabricated.setBrandNew(true);
        fabricated.setQuality(unit.getQuality());
        setReplacementPart(fabricated);
    }

    @Override
    public int getActualTime() {
        return super.getActualTime() * fabricationTimeMultiplier();
    }

    @Override
    public TargetRoll getAllMods(final @Nullable Person tech) {
        TargetRoll mods = super.getAllMods(tech);
        addFabricationMods(mods, tech);
        return mods;
    }

    @Override
    public void remove(boolean salvage) {
        final Unit unit = getUnit();

        getWarehouse().removePart(this);
        if (unit != null) {
            unit.removePart(this);
        }

        setUnit(null);

        // Grab a reference to our parent part so that we don't accidentally NRE
        // when we remove the parent part reference.
        Part parentPart = getParentPart();
        if (parentPart != null) {
            parentPart.removeChildPart(this);
        }
    }

    public abstract boolean isAcceptableReplacement(Part part, boolean refit);

    public Part findReplacement(boolean refit) {
        return findReplacement(refit, getWarehouse());
    }

    /**
     * Looks for a spare to replace this part in the given warehouse. A refit uses this to look where the unit being
     * refitted is, since the parts of the new design belong to no place of their own.
     *
     * @param refit     whether the replacement is for a refit
     * @param warehouse the warehouse to look in
     *
     * @return the best spare found, or {@code null} if there is none
     */
    public @Nullable Part findReplacement(boolean refit, @Nullable LocalWarehouse warehouse) {
        //check to see if we already have a replacement assigned
        if (hasReplacementPart()) {
            return getReplacementPart();
        }
        if (warehouse == null) {
            return null;
        }

        // don't just return with the first part if it is damaged
        return warehouse
                     .streamSpareParts()
                     .filter(MissingPart::isAvailableAsReplacement)
                     .filter(p -> !p.isUsedForRefitPlanning() || !refit)
                     .reduce(null, (bestPart, part) -> {
                         if (isAcceptableReplacement(part, refit)) {
                             if (bestPart == null) {
                                 return part;
                             } else if (bestPart.needsFixing() && !part.needsFixing()) {
                                 return part;
                             } else if (bestPart.getQuality().toNumeric() < part.getQuality().toNumeric()) {
                                 return part;
                             }
                         }
                         return bestPart;
                     });
    }

    /**
     * Gets a value indicating whether a part is available as a replacement.
     *
     * @param part The part being considered as a replacement.
     */
    public static boolean isAvailableAsReplacement(Part part) {
        return !(part.isReservedForRefit() ||
                       part.isBeingWorkedOn() ||
                       part.isReservedForReplacement() ||
                       !part.isOnHand() ||
                       part.hasParentPart());
    }

    public boolean isReplacementAvailable() {
        return null != findReplacement(false);
    }

    @Override
    public String getDetails() {
        return getDetails(true);
    }

    @Override
    public String getDetails(boolean includeRepairDetails) {
        StringBuilder toReturn = new StringBuilder();

        String superDetails = super.getDetails(includeRepairDetails);
        toReturn.append(superDetails);

        if (!(this instanceof MissingAmmoBin)) {
            // Ammo bins don't require/have stock replacements.
            if (!superDetails.isEmpty()) {
                toReturn.append(", ");
            }
            toReturn.append(countStock().describe());
        }
        return toReturn.toString();
    }

    /**
     * A replacement task always shows the stock of replacements.
     */
    @Override
    public @Nullable StockCount getShownStock() {
        return countStock();
    }

    /**
     * Counts the replacements for this part. A spare already taken for another job, such as one being worked on, is
     * not one this job can use, so it is not counted as in stock.
     *
     * @return the replacements here now, the one this job needs, and those on their way or on order
     */
    @Override
    public StockCount countStock() {
        PartInventory inventory = getReplacementInventory();
        int replacementsInStock = isReplacementAvailable() ? inventory.getSupply() : 0;
        return new StockCount(replacementsInStock, 1, inventory);
    }

    @Override
    public boolean needsFixing() {
        //missing parts always need fixing
        if (null != unit) {
            return (!unit.isSalvage() || null != getTech()) && unit.isRepairable();
        }
        return false;
    }

    @Override
    public MissingPart getMissingPart() {
        //do nothing - this should never be accessed
        return null;
    }

    @Override
    public void updateConditionFromEntity(boolean checkForDestruction) {
        //do nothing
    }

    @Override
    public String fail(int rating) {
        if (isFabricating()) {
            // A failed fabrication wastes the time and effort, but another attempt can be made at the same
            // difficulty (Campaign Ops, p.202). The cost is still charged, per attempt.
            chargeFabricationAttempt(campaign.getPlayerForce().getFinances());
            timeSpent = 0;
            shorthandedMod = 0;
            return messageSurroundedBySpanWithColor(getNegativeColor(),
                  "<b> fabrication failed - time and effort wasted</b>") + '.';
        }

        skillMin = ++rating;
        timeSpent = 0;
        shorthandedMod = 0;
        if (skillMin > SkillType.EXP_LEGENDARY) {
            Part part = findReplacement(false);
            if (null != part) {
                part.changeQuantity(-1);
                skillMin = SkillType.EXP_GREEN;
            }
            return messageSurroundedBySpanWithColor(
                  getNegativeColor(),
                  "<b> failed and part destroyed</b>") + '.';
        } else {
            return messageSurroundedBySpanWithColor(
                  getNegativeColor(),
                  "<b> failed</b>") + '.';
        }
    }

    @Override
    public boolean canChangeWorkMode() {
        return !isOmniPodded();
    }

    @Override
    public TargetRoll getAllAcquisitionMods() {
        TargetRoll target = new TargetRoll();
        if (getTechBase() == TechBase.CLAN && campaign.getCampaignOptions().get(CampaignOption.CLAN_ACQUISITION_PENALTY) > 0) {
            target.addModifier(campaign.getCampaignOptions().get(CampaignOption.CLAN_ACQUISITION_PENALTY), "clan-tech");
        } else if (getTechBase() == TechBase.IS && campaign.getCampaignOptions().get(CampaignOption.IS_ACQUISITION_PENALTY) > 0) {
            target.addModifier(campaign.getCampaignOptions().get(CampaignOption.IS_ACQUISITION_PENALTY), "Inner Sphere tech");
        } else if (getTechBase() == TechBase.ALL) {
            int penalty = Math.min(campaign.getCampaignOptions().get(CampaignOption.CLAN_ACQUISITION_PENALTY),
                  campaign.getCampaignOptions().get(CampaignOption.IS_ACQUISITION_PENALTY));
            if (penalty > 0) {
                target.addModifier(penalty, "tech limit");
            }
        }
        //availability mod
        AvailabilityValue avail = getAvailability();
        if (avail == null) {
            target.addModifier(
                  TargetRoll.IMPOSSIBLE,
                  MessageFormat.format(
                        "Attempting to get availability modifier for null availability: {0}",
                        getPartName()
                  )
            );
            return target;
        }
        int availabilityMod = Availability.getAvailabilityModifier(avail);
        target.addModifier(availabilityMod, "availability (" + avail.getName() + ')');

        return target;
    }

    /**
     * Counts the spares that can replace this part. The repair bay and the parts acquisition dialog both ask here, so
     * they agree on how many replacements are on their way.
     *
     * @return the spares on hand and on their way that can replace this part, and how many are on order
     */
    public PartInventory getReplacementInventory() {
        return getPartInventory(getNewPart());
    }

    @Override
    public String getAcquisitionDesc() {
        String toReturn = "<html><font";

        toReturn += ">";
        toReturn += "<b>" + getAcquisitionDisplayName() + "</b> " + getAcquisitionBonus() + "<br/>";
        PartInventory inventories = getReplacementInventory();
        toReturn += inventories.getTransitOrderedDetails();
        if (!isOmniPodded()) {
            Part newPart = getAcquisitionPart();
            newPart.setOmniPodded(true);
            inventories = getPartInventory(newPart);
            if (inventories.getSupply() > 0) {
                toReturn += ", " + inventories.supplyAsString() + " OmniPod";
            }
        }
        toReturn += "<br/>";
        toReturn += getBuyCost().toAmountAndSymbolString() + "<br/>";
        toReturn += "</font></html>";
        return toReturn;
    }

    @Override
    public String getAcquisitionDisplayName() {
        return getAcquisitionName();
    }

    @Override
    public String getAcquisitionExtraDesc() {
        return "";
    }

    @Override
    public String getAcquisitionBonus() {
        String bonus = getAllAcquisitionMods().getValueAsString();
        if (getAllAcquisitionMods().getValue() > -1) {
            bonus = '+' + bonus;
        }

        return '(' + bonus + ')';
    }

    @Override
    public Part getAcquisitionPart() {
        return getNewPart();
    }

    @Override
    public String find(int transitDays, double valueMultiplier) {
        // TODO: Move me to live with procurement functions?
        // Which shopping method is this used for?
        Part newPart = getNewPart();
        newPart.setBrandNew(true);
        newPart.setOrderedAheadForUnitId(getOrderedAheadForUnitId());
        newPart.setDaysToArrival(transitDays);
        // Deliver to this order's own warehouse (a base warehouse for a base order, else the campaign warehouse).
        StringBuilder toReturn = new StringBuilder();
        if (campaign.getQuartermaster().buyPart(newPart, valueMultiplier, transitDays, getWarehouse())) {
            toReturn.append(messageSurroundedBySpanWithColor(
                        ReportingUtilities.getPositiveColor(), "<b> part found</b>"))
                  .append(". It will be delivered in ")
                  .append(transitDays)
                  .append(" days.");
        } else {
            toReturn.append(messageSurroundedBySpanWithColor(
                  getNegativeColor(),
                  "<b> You cannot afford this part. Transaction cancelled</b>"));
        }
        return toReturn.toString();
    }

    @Override
    public Object getNewEquipment() {
        return getNewPart();
    }

    public abstract Part getNewPart();

    /**
     * A missing part requires the same technician skill to replace as the corresponding installed part requires to
     * repair, so this delegates to the replacement part's mapping rather than duplicating it on every missing part.
     *
     * <p>A few missing parts (e.g. docking collars, grav decks) do not supply a replacement part; for those we fall
     * back to the default behavior, which accepts any technician skill.</p>
     */
    @Override
    public boolean isRightTechType(String skillType) {
        Part newPart = getNewPart();
        return (newPart != null) ? newPart.isRightTechType(skillType) : super.isRightTechType(skillType);
    }

    @Override
    public String failToFind() {
        // TODO: Move me to live with procurement functions?
        return messageSurroundedBySpanWithColor(
              getNegativeColor(), "<b> part not found</b>") + ".";
    }

    @Override
    public void writeToXML(final PrintWriter pw, int indent) {
        indent = writeToXMLBegin(pw, indent);
        writeToXMLEnd(pw, indent);
    }

    @Override
    public @Nullable String checkScrappable() {
        if (!isReplacementAvailable()) {
            return "Nothing to scrap";
        }
        return null;
    }

    @Override
    public String scrap() {
        Part replace = findReplacement(false);
        if (null != replace) {
            replace.changeQuantity(-1);
            return replace.getName() + " scrapped.";
        }

        skillMin = SkillType.EXP_GREEN;

        return getName() + " scrapped.";
    }

    @Override
    public String getAcquisitionName() {
        // TODO: Unify shopping system to use these everywhere instead of only some places?
        StringBuilder toReturn = new StringBuilder();
        toReturn.append(getPartName());

        String details = getNewPart().getDetails();
        if (!details.isEmpty()) {
            toReturn.append(" (").append(details).append(')');
        }
        return toReturn.toString();
    }

    @Override
    public int getTechLevel() {
        return getNewPart().getTechLevel();
    }

    @Override
    public void reservePart() {
        reserveReplacementFor(getTech());
    }

    /**
     * Holds the replacement for an overnight job. If the replacement is one of a stack, one is split off to be held.
     *
     * @param reservingTech the tech doing the job; this part's own tech, or the tech on the pod swap it belongs to.
     *                      Nothing is held when {@code null}.
     */
    public void reserveReplacementFor(@Nullable Person reservingTech) {
        Part replacement = findReplacement(false);
        if ((null != replacement) && (null != reservingTech)) {
            if (replacement.getQuantity() > 1) {
                Part actualReplacement = replacement.clone();
                actualReplacement.setReservedBy(reservingTech);
                replacement.getWarehouse().addPart(actualReplacement, true);
                setReplacementPart(actualReplacement);
                replacement.changeQuantity(-1);
            } else {
                replacement.setReservedBy(reservingTech);
                setReplacementPart(replacement);
            }
        }
    }

    @Override
    public void cancelReservation() {
        if (hasReplacementPart()) {
            Part replacement = getReplacementPart();
            if (replacement != null) {
                replacement.setReservedBy(null);

                if (replacement.getQuantity() > 0) {
                    replacement.getWarehouse().addPart(replacement, true);
                }
            }
        }

        setReplacementPart(null);
    }

    @Override
    public boolean needsMaintenance() {
        return false;
    }

    @Override
    public boolean isIntroducedBy(int year, boolean clan, Faction techFaction) {
        return getIntroductionDate(clan, techFaction) <= year;
    }

    @Override
    public boolean isExtinctIn(int year, boolean clan, Faction techFaction) {
        return isExtinct(year, clan, techFaction);
    }
}
