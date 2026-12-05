/*
 * Copyright (C) 2017-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.gui;

import static mekhq.campaign.parts.enums.PartQuality.QUALITY_A;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import javax.swing.*;
import javax.swing.RowSorter.SortKey;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;

import jakarta.annotation.Nullable;
import megamek.client.ui.preferences.JComboBoxPreference;
import megamek.client.ui.preferences.JTablePreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.client.ui.util.UIUtil;
import megamek.common.event.Subscribe;
import megamek.common.rolls.TargetRoll;
import megamek.common.ui.FastJScrollPane;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.events.AcquisitionEvent;
import mekhq.campaign.events.AsTechPoolChangedEvent;
import mekhq.campaign.events.BulkGenerationCompletedEvent;
import mekhq.campaign.events.OvertimeModeEvent;
import mekhq.campaign.events.parts.PartChangedEvent;
import mekhq.campaign.events.parts.PartModeChangedEvent;
import mekhq.campaign.events.parts.PartNewEvent;
import mekhq.campaign.events.parts.PartRemovedEvent;
import mekhq.campaign.events.parts.PartWorkEvent;
import mekhq.campaign.events.persons.PersonEvent;
import mekhq.campaign.events.units.UnitChangedEvent;
import mekhq.campaign.events.units.UnitNewEvent;
import mekhq.campaign.events.units.UnitRefitEvent;
import mekhq.campaign.events.units.UnitRemovedEvent;
import mekhq.campaign.market.PartsInUseManager;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.PartInUse;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.work.RepairTechEligibility;
import mekhq.campaign.work.RepairTechEligibility.TechListToggles;
import mekhq.gui.adapter.PartsTableMouseAdapter;
import mekhq.gui.baseComponents.roundedComponents.RoundedJButton;
import mekhq.gui.baseComponents.roundedComponents.RoundedLineBorder;
import mekhq.gui.baseComponents.roundedComponents.RoundedMMToggleButton;
import mekhq.gui.dialog.MRMSDialog;
import mekhq.gui.dialog.PartsReportDialog;
import mekhq.gui.enums.MHQTabType;
import mekhq.gui.model.LocationFilterItem;
import mekhq.gui.model.PartsFilterGroup;
import mekhq.gui.model.PartsTableModel;
import mekhq.gui.model.TechTableModel;
import mekhq.gui.panels.TutorialHyperlinkPanel;
import mekhq.gui.sorter.FormattedNumberSorter;
import mekhq.gui.sorter.PartsDetailSorter;
import mekhq.gui.sorter.TechSorter;
import mekhq.gui.sorter.WarehouseStatusSorter;
import mekhq.service.enums.MRMSMode;

/**
 * Displays all spare parts in stock, parts on order, and permits repair of damaged parts.
 */
public final class WarehouseTab extends CampaignGuiTab implements ITechWorkPanel {
    private static final int TECH_ROW_HEIGHT = 75;
    private static final MMLogger LOGGER = MMLogger.create(WarehouseTab.class);
    private static final String IN_USE_RECOUNT = "WarehouseTab.inUseRecount";
    private static final String RESOURCE_BUNDLE = "mekhq.resources.CampaignGUI";

    // parts views
    private static final int SV_ALL = 0;
    private static final int SV_PRESENT = 1;
    private static final int SV_SPARE = 2;
    private static final int SV_IN_TRANSIT = 3;
    private static final int SV_RESERVED = 4;
    private static final int SV_UNDAMAGED = 5;
    private static final int SV_DAMAGED = 6;
    private static final int SV_NUM = 7;

    private JTable partsTable;
    private JTable techTable;
    private RoundedJButton btnDoTask;
    private RoundedMMToggleButton btnShowAllTechsWarehouse;
    private JLabel lblTargetNumWarehouse;
    private JTextArea textTargetWarehouse;
    private RoundedMMToggleButton btnOvertime;
    private JLabel asTechPoolLabel;
    private JComboBox<String> choiceParts;
    private JComboBox<String> choicePartsView;
    private JTextField txtPartsSearch;

    private PartsTableModel partsModel;
    private TechTableModel techsModel;

    private TableRowSorter<PartsTableModel> partsSorter;
    private TableRowSorter<TechTableModel> techSorter;

    // remember current selections so they can be restored after refresh
    private int selectedRow = -1;
    private int partId = -1;
    private Person selectedTech;

    // region Constructors
    public WarehouseTab(CampaignGUI gui, String name) {
        super(gui, name);
        setUserPreferences();
    }
    // endregion Constructors

    /*
     * (non-Javadoc)
     *
     * @see mekhq.gui.CampaignGuiTab#initTab()
     */
    @Override
    public void initTab() {
        final ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.CampaignGUI",
              MekHQ.getMHQOptions().getLocale());

        JPanel panSupplies = new JPanel(new GridBagLayout());
        panSupplies.setBorder(RoundedLineBorder.createRoundedLineBorder());

        RoundedJButton btnPartsReport = new RoundedJButton(resourceMap.getString("btnPartsReport.text"));
        btnPartsReport.setToolTipText(resourceMap.getString("btnPartsReport.toolTipText"));
        btnPartsReport.addActionListener(evt -> new PartsReportDialog(getCampaignGui(), true).setVisible(true));

        RoundedJButton btnMassRepair = new RoundedJButton(resourceMap.getString("btnMassRepair.text"));
        btnMassRepair.setToolTipText(resourceMap.getString("btnMassRepair.toolTipText"));
        btnMassRepair.addActionListener(evt -> new MRMSDialog(getCampaignGui().getFrame(), true, getCampaignGui(),
              MRMSMode.WAREHOUSE).setVisible(true));

        RoundedJButton btnPartsMarket = new RoundedJButton(resourceMap.getString("btnPartsMarket.manual"));
        btnPartsMarket.addActionListener(e -> getCampaignGui().showPartsMarket());

        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 0);
        panSupplies.add(new JLabel(resourceMap.getString("lblPartsChoice.text")), gridBagConstraints);

        DefaultComboBoxModel<String> partsGroupModel = new DefaultComboBoxModel<>();
        for (PartsFilterGroup group : PartsFilterGroup.values()) {
            partsGroupModel.addElement(group.getGroupName());
        }
        choiceParts = new JComboBox<>(partsGroupModel);
        choiceParts.setSelectedIndex(0);
        choiceParts.addActionListener(ev -> filterParts());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 0);
        panSupplies.add(choiceParts, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 0);
        panSupplies.add(new JLabel(resourceMap.getString("lblPartsChoiceView.text")), gridBagConstraints);

        DefaultComboBoxModel<String> partsGroupViewModel = new DefaultComboBoxModel<>();
        for (int i = 0; i < SV_NUM; i++) {
            partsGroupViewModel.addElement(getPartsGroupViewName(i));
        }
        choicePartsView = new JComboBox<>(partsGroupViewModel);
        choicePartsView.setSelectedIndex(0);
        choicePartsView.addActionListener(ev -> filterParts());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 4;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 0);
        panSupplies.add(choicePartsView, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 5;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 0);
        panSupplies.add(new JLabel(getTextAt(RESOURCE_BUNDLE, "lblPartsSearch.text")), gridBagConstraints);

        txtPartsSearch = new JTextField(15);
        txtPartsSearch.setToolTipText(getTextAt(RESOURCE_BUNDLE, "txtPartsSearch.tooltip"));
        txtPartsSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                filterParts();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                filterParts();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                filterParts();
            }
        });
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 6;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panSupplies.add(txtPartsSearch, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 7;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panSupplies.add(btnPartsReport, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 8;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panSupplies.add(btnMassRepair, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 9;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 1.0; // expand for layout padding
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        panSupplies.add(btnPartsMarket, gridBagConstraints);

        PartsInUseManager partsInUseManager = new PartsInUseManager(getCampaign());
        Set<PartInUse> partsInUse = partsInUseManager.getPartsInUse(true, false, QUALITY_A);
        partsModel = new PartsTableModel(partsInUse);
        partsTable = new JTable(partsModel);
        partsSorter = new TableRowSorter<>(partsModel);
        partsSorter.setComparator(PartsTableModel.COL_COST, new FormattedNumberSorter());
        partsSorter.setComparator(PartsTableModel.COL_DETAIL, new PartsDetailSorter());
        partsSorter.setComparator(PartsTableModel.COL_STATUS, new WarehouseStatusSorter());
        partsSorter.setComparator(PartsTableModel.COL_TOTAL_COST, new FormattedNumberSorter());
        partsTable.setRowSorter(partsSorter);
        TableColumn column;
        for (int i = 0; i < PartsTableModel.N_COL; i++) {
            column = partsTable.getColumnModel().getColumn(i);
            column.setPreferredWidth(partsModel.getColumnWidth(i));
            column.setCellRenderer(partsModel.getRenderer());
        }
        partsTable.setIntercellSpacing(new Dimension(0, 0));
        partsTable.setShowGrid(false);
        partsTable.getSelectionModel().addListSelectionListener(ev -> {
            // Wait for the final event: a filter or sort restores the selection through adjusting events, and
            // reacting during that restore can clear the table's cached selection mid-restore
            if (ev.getValueIsAdjusting()) {
                return;
            }
            filterTechs();
            updateTechTarget();
        });
        PartsTableMouseAdapter.connect(getCampaignGui(), partsTable, partsModel);

        JScrollPane scrollPartsTable = new FastJScrollPane(partsTable);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 10;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        panSupplies.add(scrollPartsTable, gridBagConstraints);

        JPanel panelDoTask = new JPanel(new GridBagLayout());

        btnDoTask = new RoundedJButton(resourceMap.getString("btnDoTask.text"));
        btnDoTask.setToolTipText(resourceMap.getString("btnDoTask.toolTipText"));
        btnDoTask.setEnabled(false);
        btnDoTask.setName("btnDoTask");
        btnDoTask.addActionListener(ev -> doTask());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        panelDoTask.add(btnDoTask, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.anchor = GridBagConstraints.SOUTH;
        panelDoTask.add(new JLabel(resourceMap.getString("lblTarget.text")), gridBagConstraints);

        lblTargetNumWarehouse = new JLabel(resourceMap.getString("lblTargetNum.text"));
        lblTargetNumWarehouse.setHorizontalAlignment(SwingConstants.CENTER);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.anchor = GridBagConstraints.NORTH;
        panelDoTask.add(lblTargetNumWarehouse, gridBagConstraints);

        textTargetWarehouse = new JTextArea();
        textTargetWarehouse.setColumns(20);
        textTargetWarehouse.setEditable(false);
        textTargetWarehouse.setLineWrap(true);
        textTargetWarehouse.setRows(5);
        textTargetWarehouse.setText("");
        textTargetWarehouse.setWrapStyleWord(true);
        textTargetWarehouse.setBorder(null);
        JScrollPane scrTargetWarehouse = new FastJScrollPane(textTargetWarehouse);
        scrTargetWarehouse.setBorder(RoundedLineBorder.createRoundedLineBorder());

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridheight = 3;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.insets = new Insets(2, 2, 2, 2);
        panelDoTask.add(scrTargetWarehouse, gridBagConstraints);

        btnShowAllTechsWarehouse = new RoundedMMToggleButton(resourceMap.getString("btnShowAllTechs.text"));
        btnShowAllTechsWarehouse.setToolTipText(resourceMap.getString("btnShowAllTechs.toolTipText"));
        btnShowAllTechsWarehouse.addActionListener(ev -> filterTechs());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.insets = new Insets(2, 2, 2, 2);
        panelDoTask.add(btnShowAllTechsWarehouse, gridBagConstraints);

        techsModel = new TechTableModel(getCampaignGui(), this);
        techTable = new JTable(techsModel);
        // The minimum row height; the renderer grows a row when its tech's description needs more lines
        techTable.setRowHeight(UIUtil.scaleForGUI(TECH_ROW_HEIGHT));
        techTable.getColumnModel().getColumn(0).setCellRenderer(techsModel.getRenderer());
        techTable.getSelectionModel().addListSelectionListener(ev -> {
            if (!ev.getValueIsAdjusting()) {
                updateTechTarget();
            }
        });
        techSorter = new TableRowSorter<>(techsModel);
        techSorter.setComparator(0, new TechSorter());
        techTable.setRowSorter(techSorter);
        ArrayList<SortKey> sortKeys = new ArrayList<>();
        sortKeys.add(new SortKey(0, SortOrder.ASCENDING));
        techSorter.setSortKeys(sortKeys);
        JScrollPane scrollTechTable = new FastJScrollPane(techTable);
        scrollTechTable.setBorder(RoundedLineBorder.createRoundedLineBorder());
        scrollTechTable.setMinimumSize(new Dimension(200, 200));
        scrollTechTable.setPreferredSize(new Dimension(300, 300));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.insets = new Insets(2, 2, 2, 2);
        panelDoTask.add(scrollTechTable, gridBagConstraints);

        btnOvertime = new RoundedMMToggleButton(resourceMap.getString("btnOvertime.text"));
        btnOvertime.setToolTipText(resourceMap.getString("btnOvertime.toolTipText"));
        btnOvertime.addActionListener(evt -> {
            getCampaign().setOvertime(btnOvertime.isSelected());
            refreshAsTechPool();
            RepairTab repairBayTab = getCampaignGui().getRepairBayTab();
            repairBayTab.refreshOvertimeStatus();
            repairBayTab.refreshAsTechPool();
        });
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        panelDoTask.add(btnOvertime, gridBagConstraints);

        asTechPoolLabel = new JLabel();
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 6;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;;
        panelDoTask.add(asTechPoolLabel, gridBagConstraints);

        JSplitPane splitWarehouse = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, panSupplies, panelDoTask);
        splitWarehouse.setOneTouchExpandable(true);
        splitWarehouse.setResizeWeight(1.0);

        JPanel pnlTutorial = new TutorialHyperlinkPanel("warehouseTab.keyText");

        setLayout(new BorderLayout());
        add(splitWarehouse, BorderLayout.CENTER);
        add(pnlTutorial, BorderLayout.SOUTH);

        refreshAsTechPool();
    }

    /**
     * These need to be migrated to the Suite Constants / Suite Options Setup
     */
    private void setUserPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(WarehouseTab.class);

            choiceParts.setName("partsType");
            preferences.manage(new JComboBoxPreference(choiceParts));

            choicePartsView.setName("partsView");
            preferences.manage(new JComboBoxPreference(choicePartsView));

            partsTable.setName("partsTable");
            preferences.manage(new JTablePreference(partsTable));
        } catch (Exception ex) {
            LOGGER.error("Failed to set user preferences", ex);
        }
    }

    /* For parts export */
    public JTable getPartsTable() {
        return partsTable;
    }

    public PartsTableModel getPartsModel() {
        return partsModel;
    }

    /*
     * (non-Javadoc)
     *
     * @see mekhq.gui.CampaignGuiTab#refreshAll()
     */
    @Override
    public void refreshAll() {
        refreshTechsList();
        refreshPartsList();
        refreshOvertimeStatus();
    }

    /*
     * (non-Javadoc)
     *
     * @see mekhq.gui.CampaignGuiTab#tabType()
     */
    @Override
    public MHQTabType tabType() {
        return MHQTabType.WAREHOUSE;
    }

    public void filterParts() {
        if (getCampaign().isBulkGenerationInProgress()) {
            LOGGER.debug("[CompanyGen] warehouse filter skipped. Bulk generation in progress");
            return;
        }

        final int nGroup = choiceParts.getSelectedIndex();
        final int nGroupView = choicePartsView.getSelectedIndex();
        RowFilter<PartsTableModel, Integer> partsTypeFilter = new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends PartsTableModel, ? extends Integer> entry) {
                PartsTableModel partsModel = entry.getModel();
                Part part = partsModel.getPartAt(entry.getIdentifier());
                boolean inView = false;

                // Check grouping
                boolean inGroup = PartsFilterGroup.matches(nGroup, part);

                // Parts set aside for a refit or repair belong only in the views that track them
                boolean isShownInThisView = part.isSpare() || (nGroupView == SV_IN_TRANSIT)
                      || (nGroupView == SV_RESERVED);
                if (!isShownInThisView) {
                    return false;
                }

                // Check view
                if (nGroupView == SV_ALL) {
                    inView = true;
                } else if (nGroupView == SV_IN_TRANSIT) {
                    inView = !part.isPresent();
                } else if (nGroupView == SV_RESERVED) {
                    inView = part.isReservedForRefit() || part.isReservedForReplacement();
                } else if (nGroupView == SV_SPARE) {
                    inView = part.isSpare();
                } else if (nGroupView == SV_UNDAMAGED) {
                    inView = !part.needsFixing();
                } else if (nGroupView == SV_DAMAGED) {
                    inView = part.needsFixing();
                } else if (nGroupView == SV_PRESENT) {
                    inView = part.isSpare() && part.isPresent();
                }

                String searchText = txtPartsSearch.getText().trim();
                String searchTextAsLowerCase = searchText.toLowerCase(Locale.ROOT);

                String partNameAsLowerCase = part.getName().toLowerCase(Locale.ROOT);

                boolean inSearch = searchText.isEmpty() || partNameAsLowerCase.contains(searchTextAsLowerCase);

                return (inGroup && inView && inSearch);
            }
        };
        partsSorter.setRowFilter(partsTypeFilter);
    }

    public static String getPartsGroupViewName(int view) {
        return switch (view) {
            case SV_ALL -> getTextAt(RESOURCE_BUNDLE, "partsView.All.text");
            case SV_IN_TRANSIT -> getTextAt(RESOURCE_BUNDLE, "partsView.InTransit.text");
            case SV_RESERVED -> getTextAt(RESOURCE_BUNDLE, "partsView.Reserved.text");
            case SV_SPARE -> getTextAt(RESOURCE_BUNDLE, "partsView.Spares.text");
            case SV_UNDAMAGED -> getTextAt(RESOURCE_BUNDLE, "partsView.Undamaged.text");
            case SV_DAMAGED -> getTextAt(RESOURCE_BUNDLE, "partsView.Damaged.text");
            case SV_PRESENT -> getTextAt(RESOURCE_BUNDLE, "partsView.Present.text");
            default -> "?";
        };
    }

    public void filterTechs() {
        final Part part = getSelectedTask();
        // The bench works on spares, so there is no unit to suit; the switch widens the list beyond technicians
        final TechListToggles toggles = new TechListToggles(false, btnShowAllTechsWarehouse.isSelected());
        RowFilter<TechTableModel, Integer> techTypeFilter = new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends TechTableModel, ? extends Integer> entry) {
                if (null == part) {
                    return false;
                }
                Person tech = entry.getModel().getTechAt(entry.getIdentifier());
                return RepairTechEligibility.findRefusal(getCampaign(), part, part.getUnit(), tech, toggles) == null;
            }
        };
        ((TechSorter) techSorter.getComparator(0)).setPart(part);
        techSorter.setRowFilter(techTypeFilter);
    }

    private void updateTechTarget() {
        TargetRoll target = null;

        Part part = getSelectedTask();
        if (null != part) {
            Unit u = part.getUnit();
            Person tech = getSelectedTech();
            if (null != u && u.isSelfCrewed()) {
                tech = u.getEngineer();
                if (null == tech) {
                    target = new TargetRoll(TargetRoll.IMPOSSIBLE,
                          u.isSelfMaintainedInfantry() ?
                                "You must have soldiers assigned to this infantry unit to attempt repairs." :
                                "You must have a crew assigned to large vessels to attempt repairs.");
                }
            }
            if (null != tech) {
                boolean wasNull = false;
                // Temporarily set the Team ID if it isn't already.
                // This is needed for the Clan Tech flag
                if (part.getTech() == null) {
                    part.setTech(tech);
                    wasNull = true;
                }
                target = getCampaign().getTargetFor(part, tech);
                if (wasNull) { // If it was null, make it null again
                    part.setTech(null);
                }
            }
        }

        if (null != target) {
            btnDoTask.setEnabled(target.getValue() != TargetRoll.IMPOSSIBLE);
            textTargetWarehouse.setText(target.getDesc());
            lblTargetNumWarehouse.setText(target.getValueAsString());
        } else {
            btnDoTask.setEnabled(false);
            textTargetWarehouse.setText("");
            lblTargetNumWarehouse.setText("-");
        }
    }

    private void refreshTechsList() {
        // Gathering techs walks the personnel roster, which a bulk generation grows off the EDT; the
        // BulkGenerationCompletedEvent fired when it completes reschedules this refresh.
        if (getCampaign().isBulkGenerationInProgress()) {
            return;
        }

        // The next gets all techs who have more than 0 minutes free, and sorted by
        // skill descending (elites at bottom)
        Campaign campaign = getCampaign();
        techsModel.setData(campaign.getPlayerForce()
                                 .getHumanResources()
                                 .getTechs(campaign.getAllUnits(),
                                       campaign.getCampaignOptions(),
                                       campaign.getPlayerForce().isClanForce(),
                                       campaign.getLocalDate(),
                                       true));
        refreshAsTechPool();

        // If requested, switch to top entry
        if ((null == selectedTech || getCampaign().getCampaignOptions().get(CampaignOption.RESET_TO_FIRST_TECH)) &&
                  techTable.getRowCount() > 0) {
            techTable.setRowSelectionInterval(0, 0);
        } else if (null != selectedTech) {
            // Or get the selected tech back
            for (int i = 0; i < techTable.getRowCount(); i++) {
                Person p = techsModel.getTechAt(techTable.convertRowIndexToModel(i));
                if (selectedTech.getId().equals(p.getId())) {
                    techTable.setRowSelectionInterval(i, i);
                    break;
                }
            }
        }
    }

    /**
     * Updates the AsTech pool statistics (minutes, overtime availability, and AsTech count) in the UI label.
     */
    public void refreshAsTechPool() {
        String astechString = "<html><b>AsTech Pool Minutes:</b> " +
                                    getCampaign().getPlayerForce().getHumanResources().getAsTechPoolMinutes(getCampaign(), null);
        if (getCampaign().isOvertimeAllowed()) {
            astechString += " [" +
                                  getCampaign().getPlayerForce().getHumanResources().getAsTechPoolOvertime(getCampaign(), null) +
                                  " overtime]";
        }
        astechString += " (" + getCampaign().getNumberAsTechs() + " AsTechs)</html>";
        asTechPoolLabel.setText(astechString);
    }

    /**
     * Updates 'Overtime Allowed' button state.
     */
    public void refreshOvertimeStatus() {
        btnOvertime.setSelected(getCampaign().isOvertimeAllowed());
    }

    /**
     * Recounts how many of each part the campaign's units carry, for the In Use column, and redraws the parts table so
     * the column shows the new counts.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void recountPartsInUse() {
        // Held until the tab is shown, so this can run during a bulk generation; its completion event recounts
        if (getCampaign().isBulkGenerationInProgress()) {
            return;
        }
        PartsInUseManager partsInUseManager = new PartsInUseManager(getCampaign());
        partsModel.setPartsInUse(partsInUseManager.getPartsInUse(true, false, QUALITY_A));
        // Rows updated rather than data changed, so the selection survives a recount run when the tab is shown
        if (partsModel.getRowCount() > 0) {
            partsModel.fireTableRowsUpdated(0, partsModel.getRowCount() - 1);
        }
    }

    public void refreshPartsList() {
        // While a bulk generation is adding units/parts off the EDT, skip this refresh: the In Use
        // computation walks every part in the warehouse and asks each one what it would cost to
        // replace, which reads the part's owning unit. The worker is concurrently detaching parts
        // from units, so a part could pass its own "do I have a unit" check here and have lost it a
        // moment later, throwing NullPointerException out of the modal progress dialog's event pump.
        // The generation fires a BulkGenerationCompletedEvent when it completes, which reschedules this
        // refresh against the finished, consistent campaign.
        if (getCampaign().isBulkGenerationInProgress()) {
            LOGGER.debug("[CompanyGen] warehouse refresh skipped - bulk generation in progress");
            return;
        }

        // Recompute the In Use snapshot on every refresh. PartsTableModel renders the In Use column
        // from a one-shot map; without this it stays at whatever it was at construction time,
        // so a campaign that adds units after the WarehouseTab exists (force-generated or imported)
        // reads 0 across the board even when units clearly carry the parts. The recount walks every
        // part in the campaign, so while the tab is hidden it waits until the tab is shown.
        refreshWhenShown(IN_USE_RECOUNT, this::recountPartsInUse);

        LocationFilterItem locationFilter = getCampaignGui().getActiveLocation();
        // Reserved parts are listed too, but only the In Transit and Reserved views show them
        List<Part> parts = locationFilter.selectHeldParts(getCampaign());
        partsModel.setData(parts);
        getCampaign().getPlayerForce().getShoppingList().removeZeroQuantityFromList(); // To
        // prevent
        // zero
        // quantity
        // from
        // hanging
        // around
        // get the selected row back for tasks
        if (selectedRow != -1) {
            boolean found = false;
            for (int i = 0; i < partsTable.getRowCount(); i++) {
                Part p = partsModel.getPartAt(partsTable.convertRowIndexToModel(i));
                if (p.getId() == partId) {
                    partsTable.setRowSelectionInterval(i, i);
                    partsTable.scrollRectToVisible(partsTable.getCellRect(i, 0, true));
                    found = true;
                    break;
                }
            }
            if (!found) {
                // then set to the current selected row
                if (partsTable.getRowCount() > 0) {
                    if (partsTable.getRowCount() <= selectedRow) {
                        selectedRow = partsTable.getRowCount() - 1;
                    }
                    partsTable.setRowSelectionInterval(selectedRow, selectedRow);
                }
            }
        }
    }

    private void doTask() {
        selectedTech = getSelectedTech();
        selectedRow = partsTable.getSelectedRow();

        Part part = getSelectedTask();
        if (null == part) {
            return;
        }
        if (null == selectedTech) {
            return;
        }
        if (!part.isSpare()) {
            LOGGER.debug("[Warehouse] {} is set aside for a refit or repair, so it is not worked on here",
                  part.getName());
            return;
        }
        partId = part.getId();

        Part repairable = getCampaign().fixWarehousePart(part, selectedTech);
        // if the break off part failed to be repaired, then follow it with
        // the focus
        // otherwise keep the focus on the current row
        if (repairable.needsFixing() && !repairable.isBeingWorkedOn()) {
            partId = repairable.getId();
        }
    }

    @Override
    public Person getSelectedTech() {
        int row = techTable.getSelectedRow();
        if (row < 0) {
            return null;
        }
        return techsModel.getTechAt(techTable.convertRowIndexToModel(row));
    }

    @Override
    public Part getSelectedTask() {
        int row = partsTable.getSelectedRow();
        if (row < 0) {
            return null;
        }
        return partsModel.getPartAt(partsTable.convertRowIndexToModel(row));
    }

    private final ActionScheduler partsScheduler = new ActionScheduler(this::refreshPartsList);
    /** Debounces re-filtering, so a burst of part changes (e.g. a bulk kit issue) re-filters the table once. */
    private final ActionScheduler partsFilterScheduler = new ActionScheduler(this::filterParts);
    private final ActionScheduler techsScheduler = new ActionScheduler(this::refreshTechsList);

    /**
     * A unit arriving, leaving or changing (stripped, repaired, refitted) changes how many of each part are in use, so
     * the In Use column is recounted, not just re-filtered. The scheduler runs one refresh for a burst of events.
     */
    @Subscribe
    public void handleUnitAdded(UnitNewEvent unitNewEvent) {
        scheduleInUseRecount(unitNewEvent.getUnit(), "added");
    }

    @Subscribe
    public void handleUnitRemoved(UnitRemovedEvent unitRemovedEvent) {
        scheduleInUseRecount(unitRemovedEvent.getUnit(), "removed");
    }

    @Subscribe
    public void handleUnitChanged(UnitChangedEvent unitChangedEvent) {
        scheduleInUseRecount(unitChangedEvent.getUnit(), "changed");
    }

    private void scheduleInUseRecount(@Nullable Unit unit, String change) {
        LOGGER.debug("[Warehouse] {} {}; In Use will be recounted", (unit == null) ? "a unit" : unit.getName(), change);
        partsScheduler.schedule();
    }

    @Subscribe
    public void handle(UnitRefitEvent ev) {
        partsScheduler.schedule();
    }

    @Subscribe
    public void handle(PersonEvent ev) {
        techsScheduler.schedule();
    }

    @Subscribe
    public void handle(PartNewEvent ev) {
        partsScheduler.schedule();
    }

    @Subscribe
    public void handle(PartRemovedEvent ev) {
        partsScheduler.schedule();
    }

    @Subscribe
    public void handle(PartChangedEvent ev) {
        // Dispatch onto the EDT regardless of caller thread. filterParts() rebuilds a RowFilter
        // and applies it to the TableRowSorter; both are Swing operations and must run on the
        // EDT. Off-EDT calls are possible whenever a worker thread (e.g. the ratgen pipeline's
        // Stage 8 spare-parts stock-up) triggers a PartChangedEvent through Quartermaster.addPart,
        // which would race the EDT for the underlying Document/table locks the same way the
        // ReportEvent deadlock did. The scheduler's timer fires on the EDT, and debouncing it means a
        // burst of changes (one event per part touched) re-filters and re-sorts the whole table once
        // rather than once per event.
        partsFilterScheduler.schedule();
    }

    /**
     * A force generation adds its parts while {@link Campaign#isBulkGenerationInProgress()} is true, so every
     * {@link PartNewEvent} it raises is dropped by the guard at the top of {@link #refreshPartsList()}. Generation ends
     * by firing this event and nothing else, so without this handler no refresh ever runs against the finished
     * campaign: the warehouse is full and the table still shows what it held before the build. The tech list is
     * skipped during generation in the same way, so it is rescheduled here too.
     */
    @Subscribe
    public void handle(BulkGenerationCompletedEvent ev) {
        partsScheduler.schedule();
        techsScheduler.schedule();
    }

    @Subscribe
    public void handle(AcquisitionEvent ev) {
        partsScheduler.schedule();
    }

    @Subscribe
    public void handle(PartWorkEvent ev) {
        if (ev.getPartWork().getUnit() == null) {
            partsScheduler.schedule();
        }
        techsScheduler.schedule();
    }

    @Subscribe
    public void handle(OvertimeModeEvent ev) {
        filterTechs();
    }

    @Subscribe
    public void handle(AsTechPoolChangedEvent ev) {
        filterTechs();
    }

    @Subscribe
    public void handle(PartModeChangedEvent ev) {
        updateTechTarget();
    }
}
