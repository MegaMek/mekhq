/*
 * Copyright (C) 2021-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.market.unitMarket;

import java.io.PrintWriter;

import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.common.enums.TechRating;
import megamek.common.loaders.MekFileParser;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.chaosCampaign.ChaosCampaignUtilities;
import mekhq.campaign.finances.AcquisitionPriceMultipliers;
import mekhq.campaign.finances.Money;
import mekhq.campaign.market.enums.UnitMarketType;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Faction;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public class UnitMarketOffer {
    private static final MMLogger LOGGER = MMLogger.create(UnitMarketOffer.class);
    private final CampaignOptions campaignOptions;

    // region Variable Declarations
    private UnitMarketType marketType;
    private int unitType;
    private MekSummary unit;
    private int percent;
    private int transitDuration;
    /**
     * The facts about the offered unit that its price needs. Loading the unit means parsing its file, and the market
     * table prices every row it paints or sorts, so these are read from the file once rather than on every repaint.
     */
    private @Nullable PriceTraits priceTraits;
    // endregion Variable Declarations

    // region Constructors
    private UnitMarketOffer(CampaignOptions campaignOptions) {
        this.campaignOptions = campaignOptions;
    }

    public UnitMarketOffer(final UnitMarketType marketType, final int unitType,
          final MekSummary unit, final int percent, final int transitDuration, CampaignOptions campaignOptions) {
        setMarketType(marketType);
        setUnitType(unitType);
        setUnit(unit);
        setPercent(percent);
        setTransitDuration(transitDuration);
        this.campaignOptions = campaignOptions;
    }
    // endregion Constructors

    // region Getters/Setters
    public UnitMarketType getMarketType() {
        return marketType;
    }

    public void setMarketType(final UnitMarketType marketType) {
        this.marketType = marketType;
    }

    public int getUnitType() {
        return unitType;
    }

    public void setUnitType(final int unitType) {
        this.unitType = unitType;
    }

    public MekSummary getUnit() {
        return unit;
    }

    public void setUnit(final MekSummary unit) {
        this.unit = unit;
        priceTraits = null;
    }

    public int getPercent() {
        return percent;
    }

    public void setPercent(final int percent) {
        this.percent = percent;
    }

    public int getTransitDuration() {
        return transitDuration;
    }

    public void setTransitDuration(final int transitDuration) {
        this.transitDuration = transitDuration;
    }
    // endregion Getters/Setters

    /**
     * @return the Entity offered in this UnitMarketOffer
     */
    public @Nullable Entity getEntity() {
        try {
            return new MekFileParser(getUnit().getSourceFile(), getUnit().getEntryName()).getEntity();
        } catch (Exception e) {
            LOGGER.error(e, "Unable to load entity: {}: {}. Returning null.",
                  getUnit().getSourceFile(),
                  getUnit().getEntryName());
            return null;
        }
    }

    /** The amount due for this offer under the campaign's current payment setting. */
    public Money getPurchasePrice(Campaign campaign) {
        return campaign.getCampaignOptions().get(CampaignOption.PAY_FOR_UNITS)
              ? getPrice(campaign.getPlayerForce().getFaction(), campaign.getGameYear())
              : Money.zero();
    }

    /**
     * @param faction  the buying campaign's faction, or {@code null} to treat it as neither Clan nor ComStar
     * @param gameYear the current year
     *
     * @return the final price of this Offer
     */
    public Money getPrice(@Nullable Faction faction, int gameYear) {
        Money cost = getBaseCost().multipliedBy(getPercent()).dividedBy(100);

        final PriceTraits traits = getPriceTraits();
        if (!traits.loaded()) {
            // The unit failed to load; skip the unit price multiplier rather than crashing the market display.
            // We should be dropping it elsewhere, so this is just added security.
            return cost;
        }

        cost = cost.multipliedBy(Unit.getUnitPriceMultiplier(traits.mixedTech(), traits.clan(), campaignOptions))
                     .multipliedBy(AcquisitionPriceMultipliers.getUnitMultiplier(campaignOptions, faction, gameYear,
                           traits.clan(), traits.mixedTech(), traits.techRating()));

        // Battle Value ignores price quirks, which the construction cost already includes
        if (isBattleValueCost()) {
            cost = cost.multipliedBy(traits.quirkPriceMultiplier());
        }

        return cost;
    }

    private PriceTraits getPriceTraits() {
        if (priceTraits == null) {
            priceTraits = PriceTraits.of(getEntity());
        }
        return priceTraits;
    }

    /**
     * @param loaded               {@code false} when the unit file could not be loaded
     * @param mixedTech            whether the unit is mixed tech
     * @param clan                 whether the unit is Clan tech
     * @param techRating           the unit's tech rating, for the acquisition multipliers; {@code null} if unknown
     * @param quirkPriceMultiplier the unit's price quirk multiplier, see {@link Unit#getQuirkPriceMultiplier(Entity)}
     */
    private record PriceTraits(boolean loaded, boolean mixedTech, boolean clan, @Nullable TechRating techRating,
          double quirkPriceMultiplier) {
        static PriceTraits of(@Nullable Entity entity) {
            if (entity == null) {
                return new PriceTraits(false, false, false, null, 1.0);
            }
            return new PriceTraits(true, entity.isMixedTech(), entity.isClan(), entity.getTechRating(),
                  Unit.getQuirkPriceMultiplier(entity));
        }
    }

    /**
     * @return {@code true} if the {@link CampaignOption#UNIT_COST_MODEL} values the offered unit by Battle Value
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean isBattleValueCost() {
        return campaignOptions.get(CampaignOption.UNIT_COST_MODEL).isBattleValueCost(getUnit());
    }

    /**
     * @return the offered unit's list price before the market percentage and unit price multipliers: its construction
     *       cost (equipment-only for infantry, see {@link Unit#getConstructionCost(MekSummary)}), or, when the
     *       {@link CampaignOption#UNIT_COST_MODEL} values it by Battle Value, one support point per point of Battle
     *       Value
     *
     * @author Illiani
     * @since 0.51.01
     */
    private Money getBaseCost() {
        if (!isBattleValueCost()) {
            return Unit.getConstructionCost(getUnit());
        }

        // The summary's Battle Value is the unit's own, with no pilot, C3, or TAG adjustments
        double valueInSupportPoints = getUnit().getBV();
        if (!campaignOptions.get(CampaignOption.USE_CHAOS_SUPPORT_POINT_CONVERSION)) {
            return Money.of(valueInSupportPoints);
        }
        return Money.of(valueInSupportPoints * ChaosCampaignUtilities.SUPPORT_POINTS_TO_MONEY_CONVERSION);
    }

    // region File I/O
    public void writeToXML(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "offer");
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "market", getMarketType().name());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "unitType", getUnitType());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "unit", getUnit().getName());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "percent", getPercent());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "transitDuration", getTransitDuration());
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "offer");
    }

    public static @Nullable UnitMarketOffer generateInstanceFromXML(final Node wn, final Campaign campaign,
          final Version version) {
        UnitMarketOffer retVal = new UnitMarketOffer(campaign.getCampaignOptions());
        NodeList nl = wn.getChildNodes();

        try {
            for (int i = 0; i < nl.getLength(); i++) {
                Node wn3 = nl.item(i);
                if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                    continue;
                }

                if (wn3.getNodeName().equalsIgnoreCase("market")) {
                    retVal.setMarketType(UnitMarketType.parseFromString(wn3.getTextContent().trim()));
                } else if (wn3.getNodeName().equalsIgnoreCase("unitType")) {
                    retVal.setUnitType(Integer.parseInt(wn3.getTextContent().trim()));
                } else if (wn3.getNodeName().equalsIgnoreCase("unit")) {
                    final String unitName = wn3.getTextContent().trim();
                    retVal.setUnit(MekSummaryCache.getInstance().getMek(unitName));
                    if (retVal.getUnit() == null) {
                        LOGGER.error("Failed to find unit with name {}, removing the offer from the market.", unitName);
                        return null;
                    }
                } else if (wn3.getNodeName().equalsIgnoreCase("percent")) {
                    retVal.setPercent(Integer.parseInt(wn3.getTextContent().trim()));
                } else if (wn3.getNodeName().equalsIgnoreCase("transitDuration")) {
                    retVal.setTransitDuration(Integer.parseInt(wn3.getTextContent().trim()));
                }
            }
        } catch (Exception ex) {
            LOGGER.error("", ex);
            return null;
        }

        // The MekSummary can be present in the cache index while the underlying file no longer parses
        // (stale/broken custom, moved or corrupt file). Such an offer is unpurchasable, so drop it here
        // rather than let it linger as a phantom row that crashes the market display and cannot be bought.
        final Entity entity = retVal.getEntity();
        if (entity == null) {
            LOGGER.error("Failed to load entity for unit {}, removing the offer from the market.",
                  retVal.getUnit().getName());
            return null;
        }
        retVal.priceTraits = PriceTraits.of(entity);

        return retVal;
    }
    // endregion File I/O
}
