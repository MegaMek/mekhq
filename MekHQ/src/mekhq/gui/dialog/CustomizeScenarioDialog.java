/*
 * Copyright (c) 2009 - Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
 * Copyright (C) 2013-2025 The MegaMek Team. All Rights Reserved.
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
package mekhq.gui.dialog;

import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.io.File;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.TableColumn;

import megamek.client.ui.dialogs.clientDialogs.PlanetaryConditionsDialog;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.common.Player;
import megamek.common.planetaryConditions.PlanetaryConditions;
import megamek.common.ui.FastJScrollPane;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.Utilities;
import mekhq.campaign.Campaign;
import mekhq.campaign.digitalGM.stratCon.StratConRulesManager;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.*;
import mekhq.campaign.mission.scenarios.AtBDynamicScenario.ModifierAddition;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier;
import mekhq.gui.CampaignGUI;
import mekhq.gui.FileDialogs;
import mekhq.gui.model.BotForceTableModel;
import mekhq.gui.model.LootTableModel;
import mekhq.gui.model.ObjectiveTableModel;
import mekhq.gui.utilities.MarkdownEditorPanel;

/**
 * @author Taharqa
 */
public class CustomizeScenarioDialog extends JDialog {
    private static final MMLogger LOGGER = MMLogger.create(CustomizeScenarioDialog.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.CustomizeScenarioDialog";

    // region Variable declarations
    private final JFrame frame;
    private final Scenario scenario;
    private final AbstractContract mission;
    private final Campaign campaign;
    private final boolean newScenario;
    private LocalDate date;
    private ScenarioDeploymentLimit deploymentLimits;
    private PlanetaryConditions planetaryConditions;
    private final Player player;
    private final List<BotForce> botForces;
    private final Map<BotForce, ScenarioForceTemplate> botForceTemplates = new HashMap<>();

    // map parameters
    private int mapSizeX;
    private int mapSizeY;
    private String map;
    private boolean usingFixedMap;
    private int boardType;

    // objectives
    private final List<ScenarioObjective> objectives;
    private JTable objectiveTable;
    private final ObjectiveTableModel objectiveModel;

    // loot
    private final ArrayList<Loot> loots;
    private JTable lootTable;
    private final LootTableModel lootModel;

    // other forces
    private JTable forcesTable;
    private final BotForceTableModel forcesModel;

    // panels
    private JPanel panDeploymentLimits;
    private JPanel panLoot;
    private JPanel panObjectives;
    private JPanel panOtherForces;
    private JPanel panPlanetaryConditions;
    private JPanel panMap;

    // labels
    private JLabel lblAllowedUnitsDesc;
    private JLabel lblQuantityLimitDesc;
    private JLabel lblRequiredPersonnelDesc;
    private JLabel lblRequiredUnitsDesc;
    private JLabel lblLightDesc;
    private JLabel lblWindDesc;
    private JLabel lblAtmosphereDesc;
    private JLabel lblWeatherDesc;
    private JLabel lblFogDesc;
    private JLabel lblTemperatureDesc;
    private JLabel lblGravityDesc;
    private JLabel lblOtherConditionsDesc;
    private JLabel lblMap;
    private JLabel lblBoardType;
    private JLabel lblMapSize;
    // end: labels

    // text fields
    private JTextField txtName;

    // combo boxes
    private JComboBox<String> modifierBox;
    private JComboBox<ScenarioStatus> choiceStatus;

    // buttons
    private JButton btnDate;
    private JButton btnDeployment;
    private JButton btnEditLoot;
    private JButton btnDeleteLoot;

    private JButton btnEditObjective;
    private JButton btnDeleteObjective;
    private JButton btnEditForce;
    private JButton btnDeleteForce;

    // markdown editors
    private MarkdownEditorPanel txtDesc;
    private MarkdownEditorPanel txtReport;
    // endregion Variable declarations

    public CustomizeScenarioDialog(JFrame parent, boolean modal, Scenario scenario, AbstractContract contract,
          CampaignGUI gui) {
        super(parent, modal);
        this.frame = parent;
        this.mission = contract;
        if (null == scenario) {
            this.scenario = new Scenario("New Scenario");
            newScenario = true;
        } else {
            this.scenario = scenario;
            newScenario = false;
        }
        campaign = gui.getCampaign();
        if (this.scenario.getDate() == null) {
            this.scenario.setDate(campaign.getLocalDate());
        }
        date = this.scenario.getDate();

        if (this.scenario.getDeploymentLimit() != null) {
            deploymentLimits = this.scenario.getDeploymentLimit().getCopy();
        }

        player = Utilities.createPlayer(this.scenario);

        planetaryConditions = this.scenario.createPlanetaryConditions();

        botForces = new ArrayList<>();
        for (BotForce bf : this.scenario.getBotForces()) {
            BotForce copy = bf.clone();
            botForces.add(copy);
            if (scenario instanceof AtBDynamicScenario dynamicScenario) {
                ScenarioForceTemplate template = dynamicScenario.getBotForceTemplates().get(bf);
                if (template != null) {
                    botForceTemplates.put(copy, template);
                }
            }
        }
        forcesModel = new BotForceTableModel(botForces, campaign);

        loots = new ArrayList<>();
        for (Loot loot : this.scenario.getLoot()) {
            loots.add((Loot) loot.clone());
        }
        lootModel = new LootTableModel(loots);

        objectives = new ArrayList<>();
        for (ScenarioObjective objective : this.scenario.getScenarioObjectives()) {
            objectives.add(new ScenarioObjective(objective));
        }
        objectiveModel = new ObjectiveTableModel(objectives);

        map = this.scenario.getMap();
        mapSizeX = this.scenario.getMapSizeX();
        mapSizeY = this.scenario.getMapSizeY();
        usingFixedMap = this.scenario.isUsingFixedMap();
        boardType = this.scenario.getBoardType();

        initComponents(gui);
        setLocationRelativeTo(parent);
        setUserPreferences();
        pack();
    }

    private void initComponents(CampaignGUI gui) {
        getContentPane().setLayout(new BorderLayout());
        final ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.CustomizeScenarioDialog",
              MekHQ.getMHQOptions().getLocale());
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setName("Form");
        if (newScenario) {
            setTitle(resourceMap.getString("title.new"));
        } else {
            setTitle(resourceMap.getString("title"));
        }

        JTabbedPane panTabs = new JTabbedPane();

        JPanel panBasic = new JPanel(new GridBagLayout());
        JPanel panRewards = new JPanel(new GridLayout(2, 0));

        JPanel panInfo = new JPanel(new GridBagLayout());
        JPanel panWrite = new JPanel(new GridBagLayout());
        JPanel panBtn = new JPanel(new FlowLayout());

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 1;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        gbc.insets = new Insets(5, 5, 5, 5);
        panInfo.add(new JLabel(resourceMap.getString("lblName.text")), gbc);

        txtName = new JTextField();
        txtName.setText(scenario.getName());
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 5, 5, 5);
        panInfo.add(txtName, gbc);

        gbc.gridx = 0;
        gbc.gridy++;
        gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(5, 5, 0, 0);
        panInfo.add(new JLabel(resourceMap.getString("lblStatus.text")), gbc);

        choiceStatus = new JComboBox<>(new DefaultComboBoxModel<>(ScenarioStatus.values()));
        choiceStatus.setSelectedItem(scenario.getStatus());
        choiceStatus.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value, final int index,
                  final boolean isSelected, final boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof ScenarioStatus) {
                    list.setToolTipText(((ScenarioStatus) value).getToolTipText());
                }
                return this;
            }
        });
        gbc.gridx = 1;
        gbc.insets = new Insets(5, 5, 0, 0);
        choiceStatus.setEnabled(!scenario.getStatus().isCurrent());
        panInfo.add(choiceStatus, gbc);

        gbc.gridx = 0;
        gbc.gridy++;
        gbc.gridwidth = 1;
        gbc.insets = new Insets(5, 5, 5, 5);
        panInfo.add(new JLabel(resourceMap.getString("lblDate.text")), gbc);

        btnDate = new JButton(MekHQ.getMHQOptions().getDisplayFormattedDate(date));
        btnDate.addActionListener(evt -> changeDate());
        gbc.gridx = 1;
        gbc.gridwidth = 1;
        gbc.insets = new Insets(5, 5, 0, 0);
        panInfo.add(btnDate, gbc);

        gbc.gridx = 0;
        gbc.gridy++;
        gbc.gridwidth = 1;
        gbc.insets = new Insets(5, 5, 5, 5);
        panInfo.add(new JLabel(resourceMap.getString("lblDeployment.text")), gbc);

        btnDeployment = new JButton(Utilities.getDeploymentString(player));
        btnDeployment.setEnabled(scenario.getStatus().isCurrent());
        btnDeployment.addActionListener(evt -> changeDeployment());
        gbc.gridx = 1;
        gbc.gridwidth = 1;
        gbc.insets = new Insets(5, 5, 0, 0);
        panInfo.add(btnDeployment, gbc);

        if (scenario.getStatus().isCurrent() && (scenario instanceof AtBDynamicScenario dynamicScenario)) {
            gbc.gridx = 0;
            gbc.gridy++;
            gbc.gridwidth = 1;

            modifierBox = new JComboBox<>();
            for (String modifierKey : AtBScenarioModifier.getOrderedModifierKeys()) {
                AtBScenarioModifier modifier = AtBScenarioModifier.getScenarioModifier(modifierKey);
                if ((modifier != null) && dynamicScenario.canAddModifierFromEditor(modifier)) {
                    modifierBox.addItem(modifierKey);
                }
            }
            panInfo.add(modifierBox, gbc);

            JButton addEventButton = new JButton(resourceMap.getString("addEventButton.text"));
            addEventButton.addActionListener(this::btnAddModifierActionPerformed);
            gbc.gridx = 1;
            panInfo.add(addEventButton, gbc);
        }

        initDeployLimitPanel(resourceMap);
        gbc.gridx = 0;
        gbc.gridy++;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panInfo.add(panDeploymentLimits, gbc);

        initPlanetaryConditionsPanel(resourceMap);
        gbc.gridy++;
        panInfo.add(panPlanetaryConditions, gbc);

        initMapPanel(resourceMap);
        gbc.gridy++;
        gbc.weighty = 1.0;
        panInfo.add(panMap, gbc);

        initObjectivesPanel(resourceMap);
        panObjectives.setPreferredSize(new Dimension(400, 150));
        panObjectives.setMinimumSize(new Dimension(400, 150));
        panObjectives.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "panObjectives.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));

        initLootPanel(resourceMap, gui);
        panLoot.setPreferredSize(new Dimension(400, 150));
        panLoot.setMinimumSize(new Dimension(400, 150));
        panLoot.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "panLoot.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));

        initOtherForcesPanel(resourceMap);
        panOtherForces.setPreferredSize(new Dimension(600, 300));
        panOtherForces.setMinimumSize(new Dimension(600, 300));

        txtDesc = new MarkdownEditorPanel(resourceMap.getString("txtDesc.title"));
        txtDesc.setText(scenario.getDescription());
        txtDesc.setMinimumSize(new Dimension(400, 100));
        txtDesc.setPreferredSize(new Dimension(400, 250));
        gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy++;
        gbc.gridwidth = 1;
        gbc.weightx = 1.0;
        gbc.weighty = 1.0;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        gbc.insets = new Insets(5, 5, 5, 5);
        panWrite.add(txtDesc, gbc);

        if (!scenario.getStatus().isCurrent()) {
            txtReport = new MarkdownEditorPanel(resourceMap.getString("txtReport.title"));
            txtReport.setText(scenario.getReport());
            txtReport.setMinimumSize(new Dimension(400, 100));
            txtReport.setPreferredSize(new Dimension(400, 250));
            gbc.gridx = 0;
            gbc.gridy++;
            gbc.gridwidth = 1;
            gbc.weightx = 1.0;
            gbc.weighty = 1.0;
            gbc.fill = GridBagConstraints.BOTH;
            gbc.anchor = GridBagConstraints.NORTHWEST;
            gbc.insets = new Insets(5, 5, 5, 5);
            panWrite.add(txtReport, gbc);
            txtReport.setEnabled(!scenario.getStatus().isCurrent());
        }

        if (newScenario) {
            JButton btnLoad = new JButton("Generate From Template");
            btnLoad.addActionListener(this::btnLoadActionPerformed);
            panBtn.add(btnLoad);
        } else if (scenario instanceof AtBDynamicScenario && scenario.getStatus().isCurrent()) {
            JButton btnFinalize = new JButton();

            if (scenario.getNumBots() > 0) {
                btnFinalize.setText("Regenerate Bot Forces");
            } else {
                btnFinalize.setText("Generate Bot Forces");
            }

            btnFinalize.addActionListener(this::btnFinalizeActionPerformed);
            panBtn.add(btnFinalize);
        }

        JButton btnOK = new JButton(resourceMap.getString("btnOkay.text"));
        btnOK.addActionListener(this::btnOKActionPerformed);
        panBtn.add(btnOK);

        JButton btnClose = new JButton(resourceMap.getString("btnCancel.text"));
        btnClose.addActionListener(this::btnCloseActionPerformed);
        panBtn.add(btnClose);

        gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0.0;
        gbc.weighty = 1.0;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        gbc.fill = GridBagConstraints.BOTH;
        panBasic.add(panInfo, gbc);
        gbc.gridx = 1;
        gbc.gridy = 0;
        gbc.weightx = 1.0;
        panBasic.add(panWrite, gbc);

        panRewards.add(panObjectives);
        panRewards.add(panLoot);

        panTabs.add(resourceMap.getString("panTab.basic"), panBasic);
        panTabs.add(resourceMap.getString("panTab.rewards"), panRewards);
        panTabs.add(resourceMap.getString("panTab.otherforces"), panOtherForces);

        getContentPane().add(panTabs, BorderLayout.CENTER);
        getContentPane().add(panBtn, BorderLayout.PAGE_END);

        pack();
    }

    /**
     * These need to be migrated to the Suite Constants / Suite Options Setup
     */
    private void setUserPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(CustomizeScenarioDialog.class);
            this.setName("dialog");
            preferences.manage(new JWindowPreference(this));
        } catch (Exception ex) {
            LOGGER.error("Failed to set user preferences", ex);
        }
    }

    private void btnOKActionPerformed(ActionEvent evt) {
        scenario.setName(txtName.getText());
        scenario.setDesc(txtDesc.getText());
        if (!scenario.getStatus().isCurrent() ||
                  (campaign.getCampaignOptions().isUseStratCon() && (scenario instanceof AtBScenario))) {
            if (txtReport != null) {
                scenario.setReport(txtReport.getText());
            }

            if (choiceStatus.getSelectedItem() != null) {
                scenario.setStatus((ScenarioStatus) choiceStatus.getSelectedItem());
            }
        }
        scenario.setDeploymentLimit(deploymentLimits);
        Utilities.updatePlayerSettings(scenario, player);
        scenario.readPlanetaryConditions(planetaryConditions);

        if ((scenario instanceof AtBDynamicScenario) &&
                  !date.equals(scenario.getDate()) &&
                  (mission != null) &&
                  (mission.getStratConCampaignState() != null)) {
            StratConRulesManager.rescheduleDynamicScenario(scenario.getId(), mission.getStratConCampaignState(), date);
        }
        scenario.setDate(date);
        scenario.setBotForces(botForces);
        if (scenario instanceof AtBDynamicScenario dynamicScenario) {
            dynamicScenario.setBotForceTemplates(botForceTemplates);
        }
        scenario.setScenarioObjectives(objectives);
        scenario.resetLoot();
        for (Loot loot : lootModel.getAllLoot()) {
            scenario.addLoot(loot);
        }
        if (newScenario) {
            campaign.addScenario(scenario, mission);
        }
        scenario.setMap(map);
        scenario.setMapSizeX(mapSizeX);
        scenario.setMapSizeY(mapSizeY);
        scenario.setBoardType(boardType);
        scenario.setUsingFixedMap(usingFixedMap);
        this.setVisible(false);
    }

    private void btnLoadActionPerformed(ActionEvent evt) {
        File file = FileDialogs.openScenarioTemplate((JFrame) getOwner()).orElse(null);
        if (file == null) {
            return;
        }

        ScenarioTemplate scenarioTemplate = ScenarioTemplate.Deserialize(file);

        if (scenarioTemplate == null) {
            JOptionPane.showMessageDialog(this,
                  "Error loading specified file. See log for details.",
                  "Load Error",
                  JOptionPane.ERROR_MESSAGE);
            return;
        }

        AtBDynamicScenario scenario = AtBDynamicScenarioFactory.initializeScenarioFromTemplate(scenarioTemplate,
              mission,
              campaign);
        if (scenario.getDate() == null) {
            scenario.setDate(date);
        }

        if (newScenario) {
            campaign.addScenario(scenario, mission);
        }

        this.setVisible(false);
    }

    private void btnFinalizeActionPerformed(ActionEvent evt) {
        AtBDynamicScenarioFactory.finalizeScenario((AtBDynamicScenario) scenario, mission, campaign);
        this.setVisible(false);
    }

    public UUID getMissionId() {
        return mission.getId();
    }

    private void btnCloseActionPerformed(ActionEvent evt) {
        this.setVisible(false);
    }

    private void changeDate() {
        // show the date chooser
        DateChooser dc = new DateChooser(frame, date);
        // user can either choose a date or cancel by closing
        if (dc.showDateChooser() == DateChooser.OK_OPTION) {
            if (scenario.getStatus().isCurrent()) {
                if (dc.getDate().isBefore(campaign.getLocalDate())) {
                    JOptionPane.showMessageDialog(frame,
                          "You cannot choose a date before the current date for a pending battle.",
                          "Invalid date",
                          JOptionPane.ERROR_MESSAGE);
                    return;
                }
            }
            date = dc.getDate();
            btnDate.setText(MekHQ.getMHQOptions().getDisplayFormattedDate(date));
        }
    }

    private void changeDeployment() {
        EditDeploymentDialog edd = new EditDeploymentDialog(frame, true, player);
        edd.setVisible(true);
        btnDeployment.setText(Utilities.getDeploymentString(player));
    }

    private void initDeployLimitPanel(ResourceBundle resourceMap) {

        panDeploymentLimits = new JPanel(new GridBagLayout());
        panDeploymentLimits.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0),
              BorderFactory.createTitledBorder(resourceMap.getString("panDeploymentLimits.title"))));

        JPanel panButtons = new JPanel(new GridLayout(0, 2));
        JButton btnEditLimits = new JButton(resourceMap.getString("btnEditLimits.text"));
        btnEditLimits.setEnabled(scenario.getStatus().isCurrent());
        btnEditLimits.addActionListener(this::editLimits);
        panButtons.add(btnEditLimits);
        JButton btnRemoveLimits = new JButton(resourceMap.getString("btnRemoveLimits.text"));
        btnRemoveLimits.setEnabled(scenario.getStatus().isCurrent());
        btnRemoveLimits.addActionListener(this::removeLimits);
        panButtons.add(btnRemoveLimits);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        gbc.weightx = 0.0;
        gbc.weighty = 0.0;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        panDeploymentLimits.add(panButtons, gbc);

        GridBagConstraints leftGbc = new GridBagConstraints();
        leftGbc.gridx = 0;
        leftGbc.gridy = 1;
        leftGbc.gridwidth = 1;
        leftGbc.weightx = 0.0;
        leftGbc.weighty = 0.0;
        leftGbc.insets = new Insets(0, 0, 5, 10);
        leftGbc.fill = GridBagConstraints.NONE;
        leftGbc.anchor = GridBagConstraints.NORTHWEST;

        GridBagConstraints rightGbc = new GridBagConstraints();
        rightGbc.gridx = 1;
        rightGbc.gridy = 1;
        rightGbc.gridwidth = 1;
        rightGbc.weightx = 1.0;
        rightGbc.weighty = 0.0;
        rightGbc.insets = new Insets(0, 10, 5, 0);
        rightGbc.fill = GridBagConstraints.HORIZONTAL;
        rightGbc.anchor = GridBagConstraints.NORTHWEST;

        leftGbc.gridy++;
        panDeploymentLimits.add(new JLabel(resourceMap.getString("lblAllowedUnits.text")), leftGbc);

        lblAllowedUnitsDesc = new JLabel();
        rightGbc.gridy++;
        panDeploymentLimits.add(lblAllowedUnitsDesc, rightGbc);

        leftGbc.gridy++;
        panDeploymentLimits.add(new JLabel(resourceMap.getString("lblQuantityLimit.text")), leftGbc);

        lblQuantityLimitDesc = new JLabel();
        rightGbc.gridy++;
        panDeploymentLimits.add(lblQuantityLimitDesc, rightGbc);

        leftGbc.gridy++;
        panDeploymentLimits.add(new JLabel(resourceMap.getString("lblRequiredPersonnel.text")), leftGbc);

        lblRequiredPersonnelDesc = new JLabel();
        rightGbc.gridy++;
        panDeploymentLimits.add(lblRequiredPersonnelDesc, rightGbc);

        leftGbc.gridy++;
        panDeploymentLimits.add(new JLabel(resourceMap.getString("lblRequiredUnits.text")), leftGbc);

        lblRequiredUnitsDesc = new JLabel();
        rightGbc.gridy++;
        panDeploymentLimits.add(lblRequiredUnitsDesc, rightGbc);

        refreshDeploymentLimits();
    }

    private void refreshDeploymentLimits() {
        if (deploymentLimits != null) {
            lblAllowedUnitsDesc.setText("<html>" + deploymentLimits.getAllowedUnitTypeDesc() + "</html>");
            lblQuantityLimitDesc.setText("<html>" +
                                               deploymentLimits.getQuantityLimitDesc(scenario, campaign) +
                                               "</html>");
            lblRequiredPersonnelDesc.setText("<html>" +
                                                   deploymentLimits.getRequiredPersonnelDesc(campaign) +
                                                   "</html>");
            lblRequiredUnitsDesc.setText("<html>" + deploymentLimits.getRequiredUnitDesc(campaign) + "</html>");
        } else {
            lblAllowedUnitsDesc.setText("All");
            lblQuantityLimitDesc.setText("No Limits");
            lblRequiredPersonnelDesc.setText("None");
            lblRequiredUnitsDesc.setText("None");
        }
    }

    private void editLimits(ActionEvent evt) {
        EditScenarioDeploymentLimitDialog editScenarioDeploymentLimitDialog = new EditScenarioDeploymentLimitDialog(
              frame,
              true,
              deploymentLimits);
        editScenarioDeploymentLimitDialog.setVisible(true);
        deploymentLimits = editScenarioDeploymentLimitDialog.getDeploymentLimit();
        refreshDeploymentLimits();
    }

    private void removeLimits(ActionEvent evt) {
        deploymentLimits = null;
        refreshDeploymentLimits();
    }

    private void initPlanetaryConditionsPanel(ResourceBundle resourceMap) {
        panPlanetaryConditions = new JPanel(new GridBagLayout());
        panPlanetaryConditions.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(0,
              0,
              10,
              0), BorderFactory.createTitledBorder(resourceMap.getString("panPlanetaryConditions.title"))));

        JButton btnPlanetaryConditions = new JButton(resourceMap.getString("btnPlanetaryConditions.text"));
        btnPlanetaryConditions.addActionListener(evt -> changePlanetaryConditions());
        btnPlanetaryConditions.setEnabled(scenario.getStatus().isCurrent());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 4;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(5, 0, 0, 0);
        panPlanetaryConditions.add(btnPlanetaryConditions, gbc);

        GridBagConstraints leftGbc = new GridBagConstraints();
        leftGbc.gridx = 0;
        leftGbc.gridy = 0;
        leftGbc.gridwidth = 1;
        leftGbc.weightx = 0.0;
        leftGbc.weighty = 0.0;
        leftGbc.insets = new Insets(0, 5, 5, 5);
        leftGbc.fill = GridBagConstraints.NONE;
        leftGbc.anchor = GridBagConstraints.NORTHWEST;

        GridBagConstraints rightGbc = new GridBagConstraints();
        rightGbc.gridx = 1;
        rightGbc.gridy = 0;
        rightGbc.gridwidth = 1;
        rightGbc.weightx = 0.0;
        rightGbc.weighty = 0.0;
        rightGbc.insets = new Insets(0, 5, 5, 0);
        rightGbc.fill = GridBagConstraints.NONE;
        rightGbc.anchor = GridBagConstraints.NORTHWEST;

        leftGbc.gridy++;
        panPlanetaryConditions.add(new JLabel(resourceMap.getString("lblLight.text")), leftGbc);

        lblLightDesc = new JLabel(scenario.getLight().toString());
        rightGbc.gridy++;
        panPlanetaryConditions.add(lblLightDesc, rightGbc);

        leftGbc.gridy++;
        panPlanetaryConditions.add(new JLabel(resourceMap.getString("lblWeather.text")), leftGbc);

        lblWeatherDesc = new JLabel(scenario.getWeather().toString());
        rightGbc.gridy++;
        panPlanetaryConditions.add(lblWeatherDesc, rightGbc);

        leftGbc.gridy++;
        panPlanetaryConditions.add(new JLabel(resourceMap.getString("lblWind.text")), leftGbc);

        lblWindDesc = new JLabel(scenario.getWind().toString());
        rightGbc.gridy++;
        panPlanetaryConditions.add(lblWindDesc, rightGbc);

        leftGbc.gridy++;
        panPlanetaryConditions.add(new JLabel(resourceMap.getString("lblFog.text")), leftGbc);

        lblFogDesc = new JLabel(scenario.getFog().toString());
        rightGbc.gridy++;
        rightGbc.weightx = 1.0;
        panPlanetaryConditions.add(lblFogDesc, rightGbc);

        leftGbc.gridy++;
        panPlanetaryConditions.add(new JLabel(resourceMap.getString("lblOtherConditions.text")), leftGbc);

        ArrayList<String> otherConditions = new ArrayList<>();
        if (scenario.getEMI().isEMI()) {
            otherConditions.add(resourceMap.getString("emi.text"));
        }
        if (scenario.getBlowingSand().isBlowingSand()) {
            otherConditions.add(resourceMap.getString("sand.text"));
        }

        lblOtherConditionsDesc = new JLabel(String.join(", ", otherConditions));
        if (otherConditions.isEmpty()) {
            lblOtherConditionsDesc.setText("None");
        }
        rightGbc.gridy++;
        rightGbc.gridwidth = 3;
        panPlanetaryConditions.add(lblOtherConditionsDesc, rightGbc);

        leftGbc.gridx = 2;
        leftGbc.gridy = 1;
        panPlanetaryConditions.add(new JLabel(resourceMap.getString("lblTemperature.text")), leftGbc);

        lblTemperatureDesc = new JLabel(PlanetaryConditions.getTemperatureDisplayableName(scenario.getTemperature()));
        rightGbc.gridx = 3;
        rightGbc.gridy = 1;
        rightGbc.gridwidth = 1;
        panPlanetaryConditions.add(lblTemperatureDesc, rightGbc);

        leftGbc.gridy++;
        panPlanetaryConditions.add(new JLabel(resourceMap.getString("lblGravity.text")), leftGbc);

        lblGravityDesc = new JLabel(DecimalFormat.getInstance().format(scenario.getGravity()));
        rightGbc.gridy++;
        panPlanetaryConditions.add(lblGravityDesc, rightGbc);

        leftGbc.gridy++;
        panPlanetaryConditions.add(new JLabel(resourceMap.getString("lblAtmosphere.text")), leftGbc);

        lblAtmosphereDesc = new JLabel(scenario.getAtmosphere().toString());
        rightGbc.gridy++;
        panPlanetaryConditions.add(lblAtmosphereDesc, rightGbc);
    }

    private void refreshPlanetaryConditions() {
        lblLightDesc.setText(planetaryConditions.getLight().toString());
        lblAtmosphereDesc.setText(planetaryConditions.getAtmosphere().toString());
        lblWeatherDesc.setText(planetaryConditions.getWeather().toString());
        lblFogDesc.setText(planetaryConditions.getFog().toString());
        lblWindDesc.setText(planetaryConditions.getWind().toString());
        lblGravityDesc.setText(DecimalFormat.getInstance().format(planetaryConditions.getGravity()));
        lblTemperatureDesc.setText(PlanetaryConditions.getTemperatureDisplayableName(planetaryConditions.getTemperature()));
        ArrayList<String> otherConditions = new ArrayList<>();
        if (planetaryConditions.getEMI().isEMI()) {
            otherConditions.add("Electromagnetic interference");
        }
        if (planetaryConditions.getBlowingSand().isBlowingSand()) {
            otherConditions.add("Blowing sand");
        }
        if (otherConditions.isEmpty()) {
            lblOtherConditionsDesc.setText("None");
        } else {
            lblOtherConditionsDesc.setText(String.join(", ", otherConditions));
        }
    }

    private void changePlanetaryConditions() {
        PlanetaryConditionsDialog pc = new PlanetaryConditionsDialog(frame, planetaryConditions);
        if (pc.showDialog()) {
            planetaryConditions = pc.getConditions();
        }
        refreshPlanetaryConditions();
    }

    private void initMapPanel(ResourceBundle resourceMap) {
        panMap = new JPanel(new GridBagLayout());
        panMap.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0),
              BorderFactory.createTitledBorder(resourceMap.getString("panMap.title"))));

        JButton btnMapSettings = new JButton(resourceMap.getString("btnMapSettings.text"));
        btnMapSettings.addActionListener(evt -> changeMapSettings());
        btnMapSettings.setEnabled(scenario.getStatus().isCurrent());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(5, 0, 0, 0);
        panMap.add(btnMapSettings, gbc);

        GridBagConstraints leftGbc = new GridBagConstraints();
        leftGbc.gridx = 0;
        leftGbc.gridy = 1;
        leftGbc.gridwidth = 1;
        leftGbc.weightx = 0.0;
        leftGbc.weighty = 0.0;
        leftGbc.insets = new Insets(0, 5, 5, 5);
        leftGbc.fill = GridBagConstraints.NONE;
        leftGbc.anchor = GridBagConstraints.NORTHWEST;

        GridBagConstraints rightGbc = new GridBagConstraints();
        rightGbc.gridx = 1;
        rightGbc.gridy = 1;
        rightGbc.gridwidth = 1;
        rightGbc.weightx = 1.0;
        rightGbc.weighty = 0.0;
        rightGbc.insets = new Insets(0, 5, 5, 0);
        rightGbc.fill = GridBagConstraints.NONE;
        rightGbc.anchor = GridBagConstraints.NORTHWEST;

        panMap.add(new JLabel(resourceMap.getString("lblBoardType.text")), leftGbc);
        lblBoardType = new JLabel(Scenario.getBoardTypeName(boardType));
        panMap.add(lblBoardType, rightGbc);

        leftGbc.gridy++;
        rightGbc.gridy++;
        panMap.add(new JLabel(resourceMap.getString("lblMap.text")), leftGbc);
        StringBuilder sb = new StringBuilder();
        if (map == null) {
            sb.append("None");
        } else {
            sb.append(map).append(usingFixedMap ? " (Fixed)" : " (Random)");
        }
        lblMap = new JLabel(sb.toString());
        panMap.add(lblMap, rightGbc);

        leftGbc.gridy++;
        rightGbc.gridy++;
        panMap.add(new JLabel(resourceMap.getString("lblMapSize.text")), leftGbc);
        sb = new StringBuilder();
        sb.append(mapSizeX).append(" W x ").append(mapSizeY).append(" H");
        lblMapSize = new JLabel(sb.toString());
        panMap.add(lblMapSize, rightGbc);
    }

    private void refreshMapSettings() {
        lblBoardType.setText(Scenario.getBoardTypeName(boardType));
        StringBuilder sb = new StringBuilder();
        if (map == null) {
            sb.append("None");
        } else {
            sb.append(map).append(usingFixedMap ? " (Fixed)" : " (Random)");
        }
        lblMap.setText(sb.toString());
        sb = new StringBuilder();
        sb.append(mapSizeX).append(" W x ").append(mapSizeY).append(" H");
        lblMapSize.setText(sb.toString());
    }

    private void changeMapSettings() {
        EditMapSettingsDialog editMapSettingsDialog = new EditMapSettingsDialog(frame,
              true,
              boardType,
              usingFixedMap,
              map,
              mapSizeX,
              mapSizeY);
        editMapSettingsDialog.setVisible(true);
        boardType = editMapSettingsDialog.getBoardType();
        usingFixedMap = editMapSettingsDialog.getUsingFixedMap();
        map = editMapSettingsDialog.getMap();
        mapSizeX = editMapSettingsDialog.getMapSizeX();
        mapSizeY = editMapSettingsDialog.getMapSizeY();
        refreshMapSettings();
    }

    private void initObjectivesPanel(ResourceBundle resourceMap) {
        panObjectives = new JPanel(new BorderLayout());

        JPanel panButtons = new JPanel(new GridLayout(1, 0));
        JButton btnAddObjective = new JButton(resourceMap.getString("btnAddObjective.text"));
        btnAddObjective.addActionListener(evt -> addObjective());
        btnAddObjective.setEnabled(scenario.getStatus().isCurrent());
        panButtons.add(btnAddObjective);

        btnEditObjective = new JButton(resourceMap.getString("btnEditObjective.text"));
        btnEditObjective.setEnabled(false);
        btnEditObjective.addActionListener(evt -> editObjective());
        panButtons.add(btnEditObjective);

        btnDeleteObjective = new JButton(resourceMap.getString("btnDeleteObjective.text"));
        btnDeleteObjective.setEnabled(false);
        btnDeleteObjective.addActionListener(evt -> deleteObjective());
        panButtons.add(btnDeleteObjective);
        panObjectives.add(panButtons, BorderLayout.PAGE_START);

        objectiveTable = new JTable(objectiveModel);
        TableColumn column;
        for (int i = 0; i < ObjectiveTableModel.N_COL; i++) {
            column = objectiveTable.getColumnModel().getColumn(i);
            column.setPreferredWidth(objectiveModel.getColumnWidth(i));
            column.setCellRenderer(objectiveModel.getRenderer());
        }
        objectiveTable.setIntercellSpacing(new Dimension(0, 0));
        objectiveTable.setShowGrid(false);
        objectiveTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        objectiveTable.getSelectionModel().addListSelectionListener(this::objectiveTableValueChanged);

        panObjectives.add(new FastJScrollPane(objectiveTable), BorderLayout.CENTER);

    }

    private void objectiveTableValueChanged(ListSelectionEvent evt) {
        int row = objectiveTable.getSelectedRow();
        btnDeleteObjective.setEnabled(row != -1);
        btnEditObjective.setEnabled(row != -1);
    }

    private List<String> getBotForceNames() {
        return botForces.stream().map(BotForce::getName).collect(Collectors.toCollection(ArrayList::new));
    }

    private void addObjective() {
        CustomizeScenarioObjectiveDialog customizeScenarioObjectiveDialog = new CustomizeScenarioObjectiveDialog(frame,
              true,
              new ScenarioObjective(),
              getBotForceNames());
        customizeScenarioObjectiveDialog.setVisible(true);
        if (null != customizeScenarioObjectiveDialog.getObjective()) {
            objectives.add(customizeScenarioObjectiveDialog.getObjective());
        }
        refreshObjectiveTable();
    }

    private void editObjective() {
        ScenarioObjective objective = objectiveModel.getObjectiveAt(objectiveTable.getSelectedRow());
        if (null != objective) {
            CustomizeScenarioObjectiveDialog customizeScenarioObjectiveDialog = new CustomizeScenarioObjectiveDialog(
                  frame,
                  true,
                  objective,
                  getBotForceNames());
            customizeScenarioObjectiveDialog.setVisible(true);
            refreshObjectiveTable();
        }
    }

    private void deleteObjective() {
        int row = objectiveTable.getSelectedRow();
        if (-1 != row) {
            objectives.remove(row);
        }
        refreshObjectiveTable();
    }

    private void refreshObjectiveTable() {
        int selectedRow = objectiveTable.getSelectedRow();
        objectiveModel.setData(objectives);
        if (selectedRow != -1) {
            if (objectiveTable.getRowCount() > 0) {
                if (objectiveTable.getRowCount() == selectedRow) {
                    objectiveTable.setRowSelectionInterval(selectedRow - 1, selectedRow - 1);
                } else {
                    objectiveTable.setRowSelectionInterval(selectedRow, selectedRow);
                }
            }
        }
    }

    private void initLootPanel(ResourceBundle resourceMap, CampaignGUI gui) {
        panLoot = new JPanel(new BorderLayout());

        JPanel panButtons = new JPanel(new GridLayout(1, 0));
        JButton btnAddLoot = new JButton(resourceMap.getString("btnAddLoot.text"));
        btnAddLoot.addActionListener(evt -> addLoot(gui));
        btnAddLoot.setEnabled(scenario.getStatus().isCurrent());
        panButtons.add(btnAddLoot);

        btnEditLoot = new JButton(resourceMap.getString("btnEditLoot.text"));
        btnEditLoot.setEnabled(false);
        btnEditLoot.addActionListener(evt -> editLoot(gui));
        panButtons.add(btnEditLoot);

        btnDeleteLoot = new JButton(resourceMap.getString("btnDeleteLoot.text"));
        btnDeleteLoot.setEnabled(false);
        btnDeleteLoot.addActionListener(evt -> deleteLoot());
        panButtons.add(btnDeleteLoot);
        panLoot.add(panButtons, BorderLayout.PAGE_START);

        lootTable = new JTable(lootModel);
        TableColumn column;
        for (int i = 0; i < LootTableModel.N_COL; i++) {
            column = lootTable.getColumnModel().getColumn(i);
            column.setPreferredWidth(lootModel.getColumnWidth(i));
            column.setCellRenderer(lootModel.getRenderer());
        }
        lootTable.setIntercellSpacing(new Dimension(0, 0));
        lootTable.setShowGrid(false);
        lootTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lootTable.getSelectionModel().addListSelectionListener(this::lootTableValueChanged);

        panLoot.add(new FastJScrollPane(lootTable), BorderLayout.CENTER);
    }

    private void lootTableValueChanged(ListSelectionEvent evt) {
        int row = lootTable.getSelectedRow();
        btnDeleteLoot.setEnabled(row != -1);
        btnEditLoot.setEnabled(row != -1);
    }

    private void addLoot(CampaignGUI gui) {
        LootDialog lootDialog = new LootDialog(frame, true, new Loot(), gui);
        lootDialog.setVisible(true);
        if (null != lootDialog.getLoot()) {
            lootModel.addLoot(lootDialog.getLoot());
        }
        refreshLootTable();
    }

    private void editLoot(CampaignGUI gui) {
        Loot loot = lootModel.getLootAt(lootTable.getSelectedRow());
        if (null != loot) {
            LootDialog lootDialog = new LootDialog(frame, true, loot, gui);
            lootDialog.setVisible(true);
            refreshLootTable();
        }
    }

    private void deleteLoot() {
        int row = lootTable.getSelectedRow();
        if (-1 != row) {
            loots.remove(row);
        }
        refreshLootTable();
    }

    private void refreshLootTable() {
        int selectedRow = lootTable.getSelectedRow();
        lootModel.setData(loots);
        if (selectedRow != -1) {
            if (lootTable.getRowCount() > 0) {
                if (lootTable.getRowCount() == selectedRow) {
                    lootTable.setRowSelectionInterval(selectedRow - 1, selectedRow - 1);
                } else {
                    lootTable.setRowSelectionInterval(selectedRow, selectedRow);
                }
            }
        }
    }

    private void initOtherForcesPanel(ResourceBundle resourceMap) {
        panOtherForces = new JPanel(new BorderLayout());

        JPanel panButtons = new JPanel(new GridLayout(1, 0));
        JButton btnAddForce = new JButton(resourceMap.getString("btnAddForce.text"));
        btnAddForce.addActionListener(evt -> addForce());
        btnAddForce.setEnabled(scenario.getStatus().isCurrent());
        panButtons.add(btnAddForce);

        btnEditForce = new JButton(resourceMap.getString("btnEditForce.text"));
        btnEditForce.setEnabled(false);
        btnEditForce.addActionListener(evt -> editForce());
        btnEditForce.setEnabled(false);
        panButtons.add(btnEditForce);

        btnDeleteForce = new JButton(resourceMap.getString("btnDeleteForce.text"));
        btnDeleteForce.setEnabled(false);
        btnDeleteForce.addActionListener(evt -> deleteForce());
        btnDeleteForce.setEnabled(false);
        panButtons.add(btnDeleteForce);
        panOtherForces.add(panButtons, BorderLayout.PAGE_START);

        forcesTable = new JTable(forcesModel);
        TableColumn column;
        for (int i = 0; i < BotForceTableModel.N_COL; i++) {
            column = forcesTable.getColumnModel().getColumn(i);
            column.setPreferredWidth(forcesModel.getColumnWidth(i));
            column.setCellRenderer(forcesModel.getRenderer());
        }
        forcesTable.setIntercellSpacing(new Dimension(0, 0));
        forcesTable.setShowGrid(false);
        forcesTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        forcesTable.getSelectionModel().addListSelectionListener(this::forcesTableValueChanged);

        panOtherForces.add(new FastJScrollPane(forcesTable), BorderLayout.CENTER);
    }

    private void forcesTableValueChanged(ListSelectionEvent evt) {
        int row = forcesTable.getSelectedRow();
        btnDeleteForce.setEnabled(row != -1);
        btnEditForce.setEnabled(row != -1);
    }

    private void addForce() {
        CustomizeBotForceDialog customizeBotForceDialog = new CustomizeBotForceDialog(frame, true, null, campaign);
        customizeBotForceDialog.setVisible(true);
        if (null != customizeBotForceDialog.getBotForce()) {
            forcesModel.addForce(customizeBotForceDialog.getBotForce());
        }
        refreshForcesTable();
    }

    private void editForce() {
        BotForce bf = forcesModel.getBotForceAt(forcesTable.getSelectedRow());
        String nameOld = bf.getName();
        CustomizeBotForceDialog customizeBotForceDialog = new CustomizeBotForceDialog(frame, true, bf, campaign);
        customizeBotForceDialog.setVisible(true);
        refreshForcesTable();
        if (!bf.getName().equals(nameOld)) {
            checkForceRename(nameOld, bf.getName());
            refreshObjectiveTable();
        }
    }

    private void deleteForce() {
        BotForce bf = forcesModel.getBotForceAt(forcesTable.getSelectedRow());
        String nameRemove = bf.getName();
        int row = forcesTable.getSelectedRow();
        if (-1 != row) {
            botForces.remove(row);
            botForceTemplates.remove(bf);
            checkForceDelete(nameRemove);
            refreshObjectiveTable();
        }
        refreshForcesTable();
    }

    private void refreshForcesTable() {
        int selectedRow = forcesTable.getSelectedRow();
        forcesModel.setData(botForces);
        if (selectedRow != -1) {
            if (forcesTable.getRowCount() > 0) {
                if (forcesTable.getRowCount() == selectedRow) {
                    forcesTable.setRowSelectionInterval(selectedRow - 1, selectedRow - 1);
                } else {
                    forcesTable.setRowSelectionInterval(selectedRow, selectedRow);
                }
            }
        }
    }

    /**
     * If a force was renamed, we need to change its name in any corresponding scenario objectives
     */
    private void checkForceRename(String nameOld, String nameNew) {
        for (ScenarioObjective objective : objectives) {
            if (objective.getAssociatedForceNames().contains(nameOld)) {
                objective.removeForce(nameOld);
                objective.addForce(nameNew);
            }
        }
    }

    /**
     * If a force is deleted, check scenario objectives and remove it there as well
     */
    private void checkForceDelete(String nameRemove) {
        for (ScenarioObjective objective : objectives) {
            if (objective.getAssociatedForceNames().contains(nameRemove)) {
                objective.removeForce(nameRemove);
            }
        }
    }

    /**
     * @param event Event for the 'add modifier' button
     */
    private void btnAddModifierActionPerformed(ActionEvent event) {
        if (!(modifierBox.getSelectedItem() instanceof String key)) {
            return;
        }
        AtBScenarioModifier modifier = AtBScenarioModifier.getScenarioModifier(key);
        if (modifier == null) {
            return;
        }

        ModifierAddition result = applyModifierToEdits((AtBDynamicScenario) scenario, modifier);
        String messageKey = switch (result) {
            case SKILL_CONFLICT -> "modifier.skillConflict";
            case SKILL_SKIPPED -> "modifier.skillSkipped";
            case NOT_APPLICABLE -> "modifier.notApplicable";
            case ADDED -> null;
        };
        if (messageKey != null) {
            JOptionPane.showMessageDialog(this, getFormattedTextAt(RESOURCE_BUNDLE, messageKey, key),
                  getTextAt(RESOURCE_BUNDLE, "addEventButton.text"), JOptionPane.INFORMATION_MESSAGE);
        }

        if (result.wasAdded()) {
            refreshForcesTable();
            objectiveModel.setData(objectives);
        }
    }

    private ModifierAddition applyModifierToEdits(AtBDynamicScenario dynamicScenario, AtBScenarioModifier modifier) {
        // Done writes the working copies back, so apply changes to those same forces and objectives.
        List<BotForce> originalForces = scenario.getBotForces();
        Map<BotForce, ScenarioForceTemplate> originalTemplates = dynamicScenario.getBotForceTemplates();
        List<ScenarioObjective> originalObjectives = scenario.getScenarioObjectives();
        String originalDescription = scenario.getDescription();
        try {
            scenario.setBotForces(botForces);
            dynamicScenario.setBotForceTemplates(botForceTemplates);
            scenario.setScenarioObjectives(objectives);
            scenario.setDesc(txtDesc.getText());
            ModifierAddition result = dynamicScenario.addModifierFromEditor(modifier, campaign);
            if (result.wasAdded() && !txtDesc.getText().equals(scenario.getDescription())) {
                txtDesc.setText(scenario.getDescription());
            }
            return result;
        } finally {
            scenario.setBotForces(originalForces);
            dynamicScenario.setBotForceTemplates(originalTemplates);
            scenario.setScenarioObjectives(originalObjectives);
            scenario.setDesc(originalDescription);
        }
    }

}
