/*
 * Copyright (C) 2018-2026 The MegaMek Team. All Rights Reserved.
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

/**
 * Describes the inventory details of a part.
 */
public class PartInventory {
    private int supply;
    private int transit;
    private int ordered;
    private boolean hasArrivals;
    private int daysToFirstArrival;
    private int daysToLastArrival;
    private String countModifier = "";

    /**
     * Gets the count of a part on hand.
     *
     * @return part count on hand.
     */
    public int getSupply() {
        return this.supply;
    }

    /**
     * Sets the count of a part on hand.
     *
     * @param count count of a part on hand.
     */
    public void setSupply(int count) {
        this.supply = count;
    }

    /**
     * Formats the count of a supply on hand as a String.
     *
     * @return the count of a part's supply on hand as a String.
     */
    public String supplyAsString() {
        return this.supply + this.countModifier;
    }

    /**
     * Gets the count in transit of a part.
     *
     * @return the count of a part in transit.
     */
    public int getTransit() {
        return this.transit;
    }

    /**
     * Sets the count in transit of a part.
     *
     * @param count count in transit of a part.
     */
    public void setTransit(int count) {
        this.transit = count;
    }

    /**
     * Formats the count in transit of a part as a String.
     *
     * @return the count in transit of a part as a String.
     */
    public String transitAsString() {
        return this.transit + this.countModifier;
    }

    /**
     * Notes when one lot of the parts in transit arrives, so the soonest and latest arrivals are known.
     *
     * @param daysToArrival the days until that lot arrives
     */
    public void recordArrival(int daysToArrival) {
        if (!hasArrivals) {
            daysToFirstArrival = daysToArrival;
            daysToLastArrival = daysToArrival;
            hasArrivals = true;
            return;
        }
        daysToFirstArrival = Math.min(daysToFirstArrival, daysToArrival);
        daysToLastArrival = Math.max(daysToLastArrival, daysToArrival);
    }

    /**
     * @return {@code true} if the arrival day of at least one lot in transit is known. Spares travelling from another
     *       place have no delivery countdown, so a count in transit can have no known arrival.
     */
    public boolean hasArrivals() {
        return hasArrivals;
    }

    /**
     * @return the days until the first parts in transit arrive, or {@code 0} when no arrival is known
     */
    public int getDaysToFirstArrival() {
        return daysToFirstArrival;
    }

    /**
     * @return the days until the last parts in transit arrive, or {@code 0} when no arrival is known
     */
    public int getDaysToLastArrival() {
        return daysToLastArrival;
    }

    /**
     * Gets the count ordered of a part.
     *
     * @return count ordered of a part.
     */
    public int getOrdered() {
        return this.ordered;
    }

    /**
     * Sets the count ordered of a part.
     *
     * @param count count ordered of a part.
     */
    public void setOrdered(int count) {
        this.ordered = count;
    }

    /**
     * Formats the count ordered of a part as a String.
     *
     * @return count ordered of a part as a String.
     */
    public String orderedAsString() {
        return this.ordered + this.countModifier;
    }

    /**
     * Gets the modifier to display next to a count when formatted as a String.
     *
     * @return modifier displayed next to a count when formatted as a String.
     */
    public String getCountModifier() {
        return this.countModifier;
    }

    /**
     * Sets the modifier to display next to a count when formatted as a String.
     *
     * @param countModifier modifier to display next to a count when formatted as a String.
     */
    public void setCountModifier(String countModifier) {
        if (countModifier != null && !countModifier.isBlank()) {
            this.countModifier = " " + countModifier;
        }
    }

    /**
     * Gets the transit and ordered counts formatted as a String.
     *
     * @return A String like, <code>&quot;X in transit, Y on order&quot;</code>, describing the transit and ordered
     *       counts.
     *
     * @see #transitAsString()
     * @see #orderedAsString()
     */
    public String getTransitOrderedDetails() {
        StringBuilder toReturn = new StringBuilder();
        if (transit > 0) {
            toReturn.append(transitAsString())
                  .append(" in transit");
        }
        if (ordered > 0) {
            if (transit > 0) {
                toReturn.append(", ");
            }
            toReturn.append(orderedAsString())
                  .append(" on order");
        }
        return toReturn.toString();
    }
}
