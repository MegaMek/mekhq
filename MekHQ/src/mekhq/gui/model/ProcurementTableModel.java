/*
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
package mekhq.gui.model;

import java.awt.Component;
import java.text.DecimalFormat;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;

import megamek.common.rolls.TargetRoll;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.parts.Part;
import mekhq.campaign.unit.UnitOrder;
import mekhq.campaign.work.IAcquisitionWork;
import mekhq.campaign.work.PlanetaryAcquisitionModifiers;
import mekhq.campaign.work.PlanetaryAcquisitionModifiers.SearchAreaCache;

/**
 * A table model for displaying acquisitions. Unlike the other table models here, this one can apply to multiple tables,
 * and so we have to be more careful in its design
 */
public class ProcurementTableModel extends DataTableModel<IAcquisitionWork> {
    public static final DecimalFormat FORMATTER = new DecimalFormat();

    static {
        FORMATTER.setMaximumFractionDigits(3);
    }

    //region Variable Declarations
    private final Campaign campaign;
    // made again on each refresh, so changed options or contracts show then
    private transient SearchAreaCache searchAreaCache;

    public static final int COL_NAME = 0;
    public static final int COL_TYPE = 1;
    public static final int COL_COST = 2;
    public static final int COL_TOTAL_COST = 3;
    public static final int COL_MODIFIERS = 4;
    public static final int COL_NEXT = 5;
    public static final int COL_QUEUE = 6;
    public static final int COL_PRIORITY = 7;
    public static final int N_COL = 8;

    private final transient ResourceBundle resources = ResourceBundle.getBundle("mekhq.resources.GUI",
          MekHQ.getMHQOptions().getLocale());
    //endregion Variable Declarations

    //region Constructors
    public ProcurementTableModel(final Campaign campaign) {
        this.campaign = campaign;
        setData(campaign.getPlayerForce().getShoppingList().getPartList());
        columnNames = resources.getString("ProcurementTableModel.columnNames").split(",");
    }
    //endregion Constructors

    @Override
    public void setData(List<IAcquisitionWork> data) {
        searchAreaCache = new SearchAreaCache(campaign);
        super.setData(data);
    }

    @Override
    public int getRowCount() {
        return getData().size();
    }

    @Override
    public int getColumnCount() {
        return N_COL;
    }

    public void incrementItem(final int row) {
        getAcquisition(row).ifPresent(IAcquisitionWork::incrementQuantity);
        fireTableCellUpdated(row, COL_QUEUE);
        fireTableCellUpdated(row, COL_TOTAL_COST);
    }

    public void decrementItem(final int row) {
        getAcquisition(row).ifPresent(IAcquisitionWork::decrementQuantity);
        fireTableCellUpdated(row, COL_QUEUE);
        fireTableCellUpdated(row, COL_TOTAL_COST);
    }

    public void removeRow(final IAcquisitionWork acquisition) {
        getCampaign().getPlayerForce().getShoppingList().removeItem(acquisition.getNewEquipment());
    }

    @Override
    public Object getValueAt(final int row, final int column) {
        return data.isEmpty() ? "" : getAcquisition(row).map(a -> getValueFor(a, row, column)).orElse("?");
    }

    private Object getValueFor(final IAcquisitionWork shoppingItem, final int row, final int column) {
        switch (column) {
            case COL_NAME:
                return shoppingItem.getAcquisitionName();
            case COL_TYPE:
                if (shoppingItem instanceof UnitOrder) {
                    return resources.getString("Unit.text");
                } else if (shoppingItem instanceof Part) {
                    return resources.getString("Part.text");
                } else {
                    return "?";
                }
            case COL_COST:
                return shoppingItem.getBuyCost().toAmountAndSymbolString();
            case COL_TOTAL_COST:
                return shoppingItem.getTotalBuyCost().toAmountAndSymbolString();
            case COL_MODIFIERS:
                return formatModifiers(getAcquisitionModifiers(getCampaign(), searchAreaCache, shoppingItem));
            case COL_NEXT:
                final int days = shoppingItem.getDaysToWait();
                return String.format("%d %s", days, resources.getString((days == 1) ? "Day.text" : "Days.text"));
            case COL_QUEUE:
                return String.format("%s [+%s]",
                      FORMATTER.format(shoppingItem.getQuantity()),
                      FORMATTER.format(shoppingItem.getTotalQuantity()));
            case COL_PRIORITY:
                return row + 1;
            default:
                return "?";

        }
    }

    @Override
    public Class<?> getColumnClass(final int column) {
        return getValueAt(0, column).getClass();
    }

    public Optional<IAcquisitionWork> getAcquisition(final int row) {
        return ((row >= 0) && (row < data.size())) ? Optional.of(data.get(row)) : Optional.empty();
    }

    public int getColumnWidth(final int column) {
        return switch (column) {
            case COL_NAME -> 200;
            case COL_COST, COL_TOTAL_COST, COL_MODIFIERS, COL_NEXT -> 40;
            default -> 15;
        };
    }

    public int getAlignment(final int column) {
        return switch (column) {
            case COL_COST, COL_TOTAL_COST, COL_QUEUE -> SwingConstants.RIGHT;
            case COL_MODIFIERS, COL_NEXT, COL_TYPE, COL_PRIORITY -> SwingConstants.CENTER;
            default -> SwingConstants.LEFT;
        };
    }

    public String getTooltip(final int row, final int column) {
        return getAcquisition(row).map(a -> getTooltipFor(a, column)).orElse(null);
    }

    private String getTooltipFor(final IAcquisitionWork shoppingItem, final int column) {
        if (column == COL_MODIFIERS) {
            String description = getAcquisitionModifiers(getCampaign(), searchAreaCache, shoppingItem).getDesc();
            if (!description.isBlank()) {
                return description;
            }
        }
        return resources.getString("ProcurementTableModel.defaultToolTip.toolTipText");
    }

    /**
     * @param campaign    the campaign
     * @param acquisition what is being bought
     *
     * @return the modifiers to buying the item that do not depend on who buys it, including those of the best world in
     *       the daily search's range when Planetary Acquisition is on
     */
    public static TargetRoll getAcquisitionModifiers(Campaign campaign, IAcquisitionWork acquisition) {
        return getAcquisitionModifiers(campaign, new SearchAreaCache(campaign), acquisition);
    }

    /**
     * As {@link #getAcquisitionModifiers(Campaign, IAcquisitionWork)}, reusing the search areas already worked out in
     * {@code searchAreaCache}.
     *
     * @param campaign        the campaign
     * @param searchAreaCache the search areas worked out so far
     * @param acquisition     what is being bought
     *
     * @return the modifiers to buying the item that do not depend on who buys it
     */
    public static TargetRoll getAcquisitionModifiers(Campaign campaign, SearchAreaCache searchAreaCache,
          IAcquisitionWork acquisition) {
        return PlanetaryAcquisitionModifiers.addForSearchArea(searchAreaCache, acquisition,
              campaign.getAcquisitionModifiers(acquisition));
    }

    /**
     * @param modifiers the acquisition modifiers
     *
     * @return the signed total of the modifiers (e.g. {@code +2}), or the outcome when they settle it
     */
    public static String formatModifiers(TargetRoll modifiers) {
        return modifiers.needsRoll() ? String.format("%+d", modifiers.getValue()) : modifiers.getValueAsString();
    }

    private Campaign getCampaign() {
        return campaign;
    }

    public ProcurementTableModel.Renderer getRenderer() {
        return new ProcurementTableModel.Renderer();
    }

    public class Renderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(final JTable table, final Object value, final boolean isSelected,
              final boolean hasFocus, final int row, final int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setOpaque(true);
            final int actualCol = table.convertColumnIndexToModel(column);
            final int actualRow = table.convertRowIndexToModel(row);
            setHorizontalAlignment(getAlignment(actualCol));
            setToolTipText(getTooltip(actualRow, actualCol));
            return this;
        }
    }
}
