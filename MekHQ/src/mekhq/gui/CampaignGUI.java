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
package mekhq.gui;

import static megamek.client.ui.WrapLayout.wordWrap;
import static mekhq.campaign.force.Formation.NO_ASSIGNED_SCENARIO;
import static mekhq.campaign.market.personnelMarket.enums.PersonnelMarketStyle.PERSONNEL_MARKET_DISABLED;
import static mekhq.campaign.personnel.skills.SkillType.getExperienceLevelName;
import static mekhq.gui.dialog.nagDialogs.NagController.triggerDailyNags;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import java.util.stream.IntStream;
import java.util.zip.GZIPOutputStream;
import javax.swing.*;
import javax.swing.border.Border;

import jakarta.annotation.Nullable;
import megamek.client.ui.dialogs.UnitLoadingDialog;
import megamek.client.ui.dialogs.unitSelectorDialogs.AbstractUnitSelectorDialog;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.client.ui.util.UIUtil;
import megamek.common.battleArmor.BattleArmor;
import megamek.common.event.Subscribe;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.MekFileParser;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.ui.AppIcons;
import megamek.common.ui.EnhancedTabbedPane;
import megamek.common.units.Dropship;
import megamek.common.units.Entity;
import megamek.common.units.Infantry;
import megamek.common.units.Jumpship;
import megamek.logging.MMLogger;
import mekhq.IconPackage;
import mekhq.MHQConstants;
import mekhq.MHQOptionsChangedEvent;
import mekhq.MekHQ;
import mekhq.Utilities;
import mekhq.campaign.Campaign;
import mekhq.campaign.CampaignController;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.LocalHangar;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.AcquisitionsType;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.enums.DailyReportType;
import mekhq.campaign.events.*;
import mekhq.campaign.events.loans.LoanEvent;
import mekhq.campaign.events.missions.MissionEvent;
import mekhq.campaign.events.persons.PersonEvent;
import mekhq.campaign.events.transactions.TransactionEvent;
import mekhq.campaign.events.units.UnitRefitEvent;
import mekhq.campaign.finances.Money;
import mekhq.campaign.force.Formation;
import mekhq.campaign.icons.StandardFormationIcon;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.market.personnelMarket.enums.PersonnelMarketStyle;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.ShellContract;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.Refit;
import mekhq.campaign.parts.RefitBriefing;
import mekhq.campaign.parts.RefitFacility;
import mekhq.campaign.parts.RefitPartOrders;
import mekhq.campaign.parts.RefitWorkCheck;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.TurnoverPromptOutcome;
import mekhq.campaign.personnel.skills.SkillModifierData;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.roleplay.CampaignChronicleListener;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.UnitSiteChange;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.NewsItem;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.utilities.AutomatedTechAssignments;
import mekhq.campaign.work.RepairTechEligibility;
import mekhq.campaign.work.TechTaskEstimate;
import mekhq.campaign.work.WorkTimeEstimate;
import mekhq.gui.baseComponents.ScalingWidthConstrainedPanel;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogSimple;
import mekhq.gui.baseComponents.roundedComponents.AccentRoundedJButton;
import mekhq.gui.baseComponents.roundedComponents.AccentRoundedJButton.Accent;
import mekhq.gui.baseComponents.roundedComponents.RoundedJButton;
import mekhq.gui.baseComponents.roundedComponents.RoundedLineBorder;
import mekhq.gui.baseComponents.roundedComponents.RoundedMMToggleButton;
import mekhq.gui.commandGeneration.CommandGenerationDialog;
import mekhq.gui.dialog.*;
import mekhq.gui.dialog.glossary.GlossaryConsole;
import mekhq.gui.dialog.markets.contractMarket.ChaosContractMarketDialog;
import mekhq.gui.enums.MHQTabType;
import mekhq.gui.menus.MekHQMenuBar;
import mekhq.gui.model.LocationFilterItem;
import mekhq.gui.model.PartsTableModel;
import mekhq.gui.preferences.TabOrderPreference;
import mekhq.gui.roleplay.OracleConsole;
import mekhq.gui.view.AdvanceTimePanel;
import mekhq.gui.view.CommandSummaryPanel;
import mekhq.gui.view.CurrentLocationPanel;

/**
 * The application's main frame.
 */
public class CampaignGUI extends JPanel {
    private static final MMLogger logger = MMLogger.create(CampaignGUI.class);
    private static final String REFIT_RESOURCE_BUNDLE = "mekhq.resources.CampaignGUI";
    /** The buttons of the refit site question, in the order they are shown */
    private static final int REFIT_SITE_CANCEL = 0;
    private static final int REFIT_SITE_MOVE = 2;
    private static final int REFIT_CONFIRM_BEGIN = 1;

    @Serial
    private static final long serialVersionUID = 3126634639249129512L;
    // region Variable Declarations
    private static final int MAX_START_WIDTH = 1400;
    private static final int MAX_START_HEIGHT = 900;
    private static final int MIN_WINDOW_WIDTH = 1024;
    private static final int MIN_WINDOW_HEIGHT = 768;
    private static final int TOP_PANEL_HEIGHT = 90;
    public static final int THIN_GAP = 2;
    public static final int SMALL_GAP = 4;
    public static final int MEDIUM_GAP = 8;

    // the max quantity when mass purchasing parts, hiring, etc. using the JSpinner
    public static final int MAX_QUANTITY_SPINNER = 10000;

    private JFrame frame;

    private final MekHQ app;

    private final ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.CampaignGUI",
          MekHQ.getMHQOptions().getLocale());

    /* for the main panel */
    private EnhancedTabbedPane tabMain;
    /** The user's preferred order of the main tabs, holding every tab type, including hidden and detached tabs. */
    private final List<MHQTabType> tabOrder = new ArrayList<>(List.of(MHQTabType.values()));

    private MekHQMenuBar windowMenu;

    private final CommandCenterTab commandCenterTab;
    private final TOETab toeTab;
    private final BriefingTab briefingRoomTab;
    private final StratConTab stratConTab;
    private final NavigationTab navigationTab;
    private final PersonnelTab personnelTab;
    private final HangarTab hangarTab;
    private final WarehouseTab warehouseTab;
    private final RepairTab repairBayTab;
    private final InfirmaryTab infirmaryTab;
    private final MekLabTab mekLabTab;
    private final FinancesTab financesTab;

    private boolean isDayAdvanceBatchInProgress;

    /** The Advance Multiple Days dialog most recently opened, kept so a second one is never opened alongside it. */
    private AdvanceDaysDialog advanceDaysDialog;

    /* Components for the status panel */
    private JPanel statusPanel;
    private JLabel lblFunds;
    private JComboBox<LocationFilterItem> choiceActiveLocation;
    private JLabel lblTempAsTechs;
    private JLabel lblTempMedics;
    private JLabel lblTempSoldiers;
    private JLabel lblTempBattleArmor;
    private JLabel lblTempVehicleCrewGround;
    private JLabel lblTempVehicleCrewVTOL;
    private JLabel lblTempVehicleCrewNaval;
    private JPanel pnlVehicleCrew;
    private JLabel lblTempVesselPilot;
    private JLabel lblTempVesselGunner;
    private JLabel lblTempVesselCrew;
    private JPanel pnlVesselCrew;
    private JLabel lblPartsAvailabilityRating;

    /* Top Panel */
    private JPanel pnlTop;
    private AccentRoundedJButton btnCommandGenerator;
    private RoundedJButton btnOracle;
    private CampaignChronicleListener chronicleListener;
    private final RoundedJButton btnContractMarket =
          new RoundedJButton(resourceMap.getString("btnContractMarket.market"));
    private final RoundedJButton btnUnitMarket = new RoundedJButton(resourceMap.getString("btnUnitMarket.market"));

    ReportHyperlinkListener reportHLL;

    private boolean logNagActive = false;

    private transient StandardFormationIcon copyFormationIcon = null;
    // endregion Variable Declarations

    // region Constructors
    public CampaignGUI(MekHQ app) {
        this.app = app;
        reportHLL = new ReportHyperlinkListener(this);
        initComponents();
        setUserPreferences();

        commandCenterTab = new CommandCenterTab(this, MHQTabType.COMMAND_CENTER.toString());
        toeTab = new TOETab(this, MHQTabType.TOE.toString());
        briefingRoomTab = new BriefingTab(app, this, MHQTabType.BRIEFING_ROOM.toString());
        stratConTab = new StratConTab(this, MHQTabType.STRAT_CON.toString());
        navigationTab = new NavigationTab(this, MHQTabType.NAVIGATION.toString());
        personnelTab = new PersonnelTab(this, MHQTabType.PERSONNEL.toString());
        hangarTab = new HangarTab(this, MHQTabType.HANGAR.toString());
        warehouseTab = new WarehouseTab(this, MHQTabType.WAREHOUSE.toString());
        repairBayTab = new RepairTab(this, MHQTabType.REPAIR_BAY.toString());
        infirmaryTab = new InfirmaryTab(this, MHQTabType.INFIRMARY.toString());
        mekLabTab = new MekLabTab(this, MHQTabType.MEK_LAB.toString());
        financesTab = new FinancesTab(this, MHQTabType.FINANCES.toString());

        activateTab(commandCenterTab);
        activateTab(toeTab);
        activateTab(briefingRoomTab);
        if (getCampaign().getCampaignOptions().isUseStratCon()) {
            activateTab(stratConTab);
        }
        activateTab(navigationTab);
        activateTab(personnelTab);
        activateTab(hangarTab);
        activateTab(warehouseTab);
        activateTab(repairBayTab);
        activateTab(infirmaryTab);
        activateTab(mekLabTab);
        activateTab(financesTab);
    }
    // endregion Constructors

    @Override
    public void addNotify() {
        super.addNotify();
        MekHQ.registerHandler(this);
        // The chronicle writes campaign events into the Oracle journal while this campaign is open.
        if (chronicleListener == null) {
            chronicleListener = new CampaignChronicleListener(getCampaign());
        }
        MekHQ.registerHandler(chronicleListener);
    }

    @Override
    public void removeNotify() {
        MekHQ.unregisterHandler(this);
        if (chronicleListener != null) {
            MekHQ.unregisterHandler(chronicleListener);
        }
        super.removeNotify();
    }

    // region Getters/Setters
    public JFrame getFrame() {
        return frame;
    }

    protected MekHQ getApplication() {
        return app;
    }

    public Campaign getCampaign() {
        return getApplication().getCampaign();
    }

    public CampaignController getCampaignController() {
        return getApplication().getCampaignController();
    }

    public IconPackage getIconPackage() {
        return getApplication().getIconPackage();
    }

    public ResourceBundle getResourceMap() {
        return resourceMap;
    }

    public EnhancedTabbedPane getTabMain() {
        return tabMain;
    }

    public ReportHyperlinkListener getReportHLL() {
        return reportHLL;
    }

    /**
     * @return the formation icon to paste
     */
    public @Nullable StandardFormationIcon getCopyFormationIcon() {
        return copyFormationIcon;
    }

    public void setCopyFormationIcon(final @Nullable StandardFormationIcon copyFormationIcon) {
        this.copyFormationIcon = copyFormationIcon;
    }
    // endregion Getters/Setters

    // region Initialization
    private void initComponents() {
        frame = new JFrame("MekHQ");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        AppIcons.apply(frame, "mekhq");

        tabMain = new EnhancedTabbedPane(true, true);
        tabMain.setToolTipText("");
        tabMain.setMinimumSize(new Dimension(600, 200));
        tabMain.setPreferredSize(new Dimension(900, 300));
        applyTabLockOptions();

        // While the tab order is locked, a tab dropped back onto the tab strip returns to its usual place rather than
        // wherever it was dropped
        tabMain.addTabStateListener(new EnhancedTabbedPane.TabStateListener() {
            @Override
            public void onTabReattached(int tabIndex, Component component) {
                if (MekHQ.getMHQOptions().getLockMainTabOrder() && (component instanceof CampaignGuiTab tab)) {
                    tabMain.remove(tab);
                    int index = tabInsertIndex(tab);
                    tabMain.insertTab(tab.getTabName(), null, tab, null, index);
                    tabMain.setMnemonicAt(index, tab.tabType().getMnemonic());
                    tabMain.setSelectedIndex(index);
                }
            }
        });

        boolean isMaplessMode = getCampaign().getCampaignOptions().isUseStratConMaplessMode();
        int stratConTabIndex = tabMain.indexOfTab(MHQTabType.STRAT_CON.toString());

        if (stratConTabIndex != -1) {
            tabMain.setEnabledAt(stratConTabIndex, !isMaplessMode);
        }

        // check to see if we just selected the command center tab
        // and if so change its color to standard
        tabMain.addChangeListener(evt -> {
            if ((commandCenterTab != null) && (tabMain.getSelectedComponent() == commandCenterTab)) {
                tabMain.setBackgroundAt(tabMain.getSelectedIndex(), null);
                logNagActive = false;
            }
        });

        // Remember the order the user drags the tabs into, so it can be restored on the next launch
        tabMain.addTabStateListener(new EnhancedTabbedPane.TabStateListener() {
            @Override
            public void onTabMoved(int oldIndex, int tabIndex, Component component) {
                recordTabOrder();
            }

            @Override
            public void onTabReattached(int tabIndex, Component component) {
                recordTabOrder();
            }
        });

        initTopPanel();
        initStatusBar();

        setLayout(new BorderLayout());

        add(tabMain, BorderLayout.CENTER);
        add(pnlTop, BorderLayout.PAGE_START);
        add(statusPanel, BorderLayout.PAGE_END);

        refreshWindowTitle();
        refreshCampaignControlButtons();
        refreshTempAsTechs();
        refreshTempMedics();
        refreshTempSoldiers();
        refreshTempBattleArmor();
        refreshTempVehicleCrewGround();
        refreshTempVehicleCrewVTOL();
        refreshTempVehicleCrewNaval();
        refreshTempVesselPilot();
        refreshTempVesselGunner();
        refreshTempVesselCrew();
        refreshPartsAvailability();

        Dimension screenSize = getUsableScreenSize();

        frame.setSize(Math.min(MAX_START_WIDTH, screenSize.width), Math.min(MAX_START_HEIGHT, screenSize.height));
        refreshGuiScale();

        // Determine the new location of the window
        int w = frame.getSize().width;
        int h = frame.getSize().height;
        int x = (screenSize.width - w) / 2;
        int y = (screenSize.height - h) / 2;

        // Move the window
        frame.setLocation(x, y);

        windowMenu = new MekHQMenuBar(getApplication(), this);
        frame.setJMenuBar(windowMenu);

        frame.getContentPane().setLayout(new BorderLayout());
        frame.getContentPane().add(this, BorderLayout.CENTER);
        frame.validate();

        frame.setVisible(true);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent evt) {
                getApplication().exit(true);
            }
        });

        // on Mac, override auto-added "Quit MekHQ" behavior to work like other exit variants (ask for save etc)
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
            Desktop.getDesktop().setQuitHandler((e, response) -> {
                getApplication().exit(true);
                response.cancelQuit(); // don't remove this
            });
        }

    }

    /**
     * These need to be migrated to the Suite Constants / Suite Options Setup
     */
    private void setUserPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(CampaignGUI.class);
            frame.setName("mainWindow");
            preferences.manage(new JWindowPreference(frame));
            preferences.manage(new TabOrderPreference("mainTabOrder", tabOrder));
            UIUtil.keepOnScreen(frame);
        } catch (Exception ex) {
            logger.error("Failed to set user preferences", ex);
        }
    }

    private void initStatusBar() {
        statusPanel = new JPanel(new FlowLayout(FlowLayout.LEADING, 20, 4));
        statusPanel.getAccessibleContext().setAccessibleName("Status Bar");

        lblTempAsTechs = new JLabel();
        lblTempMedics = new JLabel();
        lblTempSoldiers = new JLabel();
        lblTempBattleArmor = new JLabel();
        lblTempVehicleCrewGround = new JLabel();
        lblTempVehicleCrewVTOL = new JLabel();
        lblTempVehicleCrewNaval = new JLabel();
        lblTempVesselPilot = new JLabel();
        lblTempVesselGunner = new JLabel();
        lblTempVesselCrew = new JLabel();
        lblPartsAvailabilityRating = new JLabel();

        statusPanel.add(new JLabel(getTextAt(resourceMap.getBaseBundleName(), "lblActiveLocation.text")));
        choiceActiveLocation = new JComboBox<>(buildActiveLocationModel());
        choiceActiveLocation.addActionListener(ev -> refreshLocationFilteredTabs());
        statusPanel.add(choiceActiveLocation);
        Border innerBorder = BorderFactory.createCompoundBorder(
              new RoundedLineBorder(UIUtil.uiIndependentGray(), 1, 8),
              BorderFactory.createEmptyBorder(1, 3, 1, 3));

        pnlVehicleCrew = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        pnlVehicleCrew.setBorder(innerBorder);
        pnlVehicleCrew.add(new JLabel(statusBarLabel("statusBar.pnlVehicleCrew.title")));
        pnlVehicleCrew.add(lblTempVehicleCrewGround);
        pnlVehicleCrew.add(lblTempVehicleCrewVTOL);
        pnlVehicleCrew.add(lblTempVehicleCrewNaval);

        pnlVesselCrew = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        pnlVesselCrew.setBorder(innerBorder);
        pnlVesselCrew.add(new JLabel(statusBarLabel("statusBar.pnlVesselCrew.title")));
        pnlVesselCrew.add(lblTempVesselPilot);
        pnlVesselCrew.add(lblTempVesselGunner);
        pnlVesselCrew.add(lblTempVesselCrew);

        JPanel pnlTempPersonnel = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 2));
        pnlTempPersonnel.setBorder(RoundedLineBorder.createSubtleRoundedLineBorder());
        pnlTempPersonnel.add(new JLabel(statusBarLabel("statusBar.pnlTempPersonnel.title")));
        pnlTempPersonnel.add(lblTempAsTechs);
        pnlTempPersonnel.add(lblTempMedics);
        pnlTempPersonnel.add(lblTempSoldiers);
        pnlTempPersonnel.add(lblTempBattleArmor);
        pnlTempPersonnel.add(pnlVehicleCrew);
        pnlTempPersonnel.add(pnlVesselCrew);

        statusPanel.add(pnlTempPersonnel);
        statusPanel.add(lblPartsAvailabilityRating);
    }

    /**
     * Initializes and arranges the top button panel and its components in the user interface.
     *
     * <p>This method sets up the location label with a travel status report, applies visual borders, and positions
     * the major controls at the top of the panel using a {@link GridBagLayout}:</p>
     *
     * <ul>
     *   <li>Adds the current location and travel status label.</li>
     *   <li>Places market-related controls beside the location label.</li>
     *   <li>Adds the main button panel for user actions.</li>
     * </ul>
     *
     * <p>Accessibility names and layout constraints are assigned to ensure that the UI is properly arranged and
     * accessible.</p>
     */
    private void initTopPanel() {
        pnlTop = new JPanel();
        pnlTop.setLayout(new BoxLayout(pnlTop, BoxLayout.X_AXIS));

        pnlTop.add(new CurrentLocationPanel(365, 420, TOP_PANEL_HEIGHT - 30,
              getCampaign(), this::openRecruitmentDialog));
        pnlTop.add(createMarketsPanel(95, 130));
        pnlTop.add(new CommandSummaryPanel(250, 280, getCampaign()));
        pnlTop.add(Box.createHorizontalGlue());
        AdvanceTimePanel advanceTimePanel = new AdvanceTimePanel(170, 240, getCampaign().getLocalDate(),
              getCampaignController()::advanceDay, this::openAdvanceDaysDialog);
        pnlTop.add(createCommandGeneratorButton());
        pnlTop.add(Box.createHorizontalStrut(SMALL_GAP));
        pnlTop.add(createOracleButton());
        pnlTop.add(Box.createHorizontalStrut(SMALL_GAP));
        pnlTop.add(advanceTimePanel);
        pnlTop.add(createCampaignControlPanel(140, 170));

        // The box layout stretches every child to the panel's height, so the button is squared to that height,
        // measured once all the other children are in place.
        int side = pnlTop.getPreferredSize().height;
        btnCommandGenerator.setMinimumSize(new Dimension(side, side));
        btnCommandGenerator.setPreferredSize(new Dimension(side, side));
        btnCommandGenerator.setMaximumSize(new Dimension(side, side));
        btnOracle.setMinimumSize(new Dimension(side, side));
        btnOracle.setPreferredSize(new Dimension(side, side));
        btnOracle.setMaximumSize(new Dimension(side, side));
    }

    /**
     * Opens the Advance Multiple Days dialog. If one is already showing, it is brought to the front instead, as two
     * of these dialogs open at once could each advance the campaign independently of the other.
     *
     * @return the Advance Multiple Days dialog that is now showing
     */
    public AdvanceDaysDialog openAdvanceDaysDialog() {
        if ((advanceDaysDialog != null) && advanceDaysDialog.isVisible()) {
            advanceDaysDialog.toFront();
            advanceDaysDialog.requestFocus();
        } else {
            advanceDaysDialog = new AdvanceDaysDialog(getFrame(), this);
            advanceDaysDialog.setVisible(true);
        }
        return advanceDaysDialog;
    }

    /**
     * Creates the Oracle button that sits between the Command Generator button and the Advance Day panel. It opens
     * the {@link OracleConsole}, the solo-roleplay console for the Fate Chart, plot threads, cast and journal. It is
     * squared to the top panel's height by {@link #initTopPanel()}.
     *
     * @return the button
     */
    private RoundedJButton createOracleButton() {
        btnOracle = new RoundedJButton(resourceMap.getString("btnOracle.text"));
        btnOracle.setToolTipText(resourceMap.getString("btnOracle.toolTipText"));
        btnOracle.setHorizontalAlignment(SwingConstants.CENTER);
        btnOracle.setFont(btnOracle.getFont().deriveFont(Font.BOLD));
        btnOracle.addActionListener(event -> OracleConsole.showFor(getFrame(), getCampaign()));
        return btnOracle;
    }

    /**
     * Creates the Command Generator button that sits to the left of the Advance Day panel. It is squared to the
     * top panel's height by {@link #initTopPanel()}, and is only shown while the campaign has no units and no
     * personnel - the one time a player needs it. See {@link #refreshCampaignControlButtons()}.
     *
     * @return the button
     */
    private AccentRoundedJButton createCommandGeneratorButton() {
        // Painted in hazard yellow and black: it is only on screen while the campaign is empty, and players
        // regularly miss that they have to press something to get a starting force at all.
        btnCommandGenerator = new AccentRoundedJButton(resourceMap.getString("btnCommandGenerator.text"),
              Accent.CAUTION);
        btnCommandGenerator.setToolTipText(wordWrap(resourceMap.getString("btnCommandGenerator.toolTipText")));
        btnCommandGenerator.setHorizontalAlignment(SwingConstants.CENTER);
        btnCommandGenerator.addActionListener(event -> {
            new CommandGenerationDialog(getFrame(), getCampaign()).setVisible(true);
            refreshCampaignControlButtons();
        });
        return btnCommandGenerator;
    }

    private JPanel createMarketsPanel(int minWidth, int maxWidth) {
        JPanel pnlMarkets = new ScalingWidthConstrainedPanel(minWidth, maxWidth);
        pnlMarkets.setLayout(new GridBagLayout());
        pnlMarkets.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("pnlMarkets.title")));

        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1;
        gridBagConstraints.weighty = 1;

        btnContractMarket.setToolTipText(resourceMap.getString("btnContractMarket.toolTipText"));
        btnContractMarket.addActionListener(e -> showContractMarket());
        btnContractMarket.setHorizontalTextPosition(SwingConstants.CENTER);
        btnContractMarket.setVerticalTextPosition(SwingConstants.CENTER);
        gridBagConstraints.gridy = 0;
        pnlMarkets.add(btnContractMarket, gridBagConstraints);

        btnUnitMarket.setToolTipText(resourceMap.getString("btnUnitMarket.toolTipText"));
        btnUnitMarket.addActionListener(e -> showUnitMarket());
        btnUnitMarket.setHorizontalTextPosition(SwingConstants.CENTER);
        btnUnitMarket.setVerticalTextPosition(SwingConstants.CENTER);
        gridBagConstraints.gridy = 1;
        gridBagConstraints.insets = new Insets(SMALL_GAP, 0, 0, 0);
        pnlMarkets.add(btnUnitMarket, gridBagConstraints);

        refreshMarketButtonLabels();

        return pnlMarkets;
    }

    public void refreshMarketButtonLabels() {
        CampaignOptions campaignOptions = getCampaign().getCampaignOptions();
        String labelKey = campaignOptions.get(CampaignOption.CONTRACT_MARKET_METHOD).isNone() ? "manual" : "market";
        String label = resourceMap.getString("btnContractMarket." + labelKey);

        btnContractMarket.setText(label);

        labelKey = getCampaign().getUnitMarket().getMethod().isNone() ? "manual" : "market";
        label = resourceMap.getString("btnUnitMarket." + labelKey);
        btnUnitMarket.setText(label);
    }

    private JPanel createCampaignControlPanel(int minWidth, int maxWidth) {
        JPanel pnlButton = new ScalingWidthConstrainedPanel(minWidth, maxWidth);
        pnlButton.setLayout(new GridBagLayout());
        GridBagConstraints gridBagConstraints = new GridBagConstraints();

        gridBagConstraints.weightx = 1;
        gridBagConstraints.weighty = 1;
        gridBagConstraints.fill = GridBagConstraints.BOTH;

        AccentRoundedJButton btnGlossary = new AccentRoundedJButton(resourceMap.getString("btnGlossary.text"),
              Accent.REFERENCE);
        btnGlossary.setToolTipText(resourceMap.getString("btnGlossary.toolTipText"));
        btnGlossary.addActionListener(event -> GlossaryConsole.showFor(getFrame()));
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new Insets(MEDIUM_GAP - 2, SMALL_GAP, -2, SMALL_GAP);
        pnlButton.add(btnGlossary, gridBagConstraints);

        AccentRoundedJButton btnBugReport = new AccentRoundedJButton(resourceMap.getString("btnBugReport.text"),
              Accent.HAZARD);
        btnBugReport.setToolTipText(resourceMap.getString("btnBugReport.toolTipText"));
        btnBugReport.addActionListener(event -> new EasyBugReportDialog(getFrame(), getCampaign()));
        gridBagConstraints.gridy = 1;
        gridBagConstraints.insets = new Insets(MEDIUM_GAP - 2, SMALL_GAP, -2, SMALL_GAP);
        pnlButton.add(btnBugReport, gridBagConstraints);

        RoundedMMToggleButton btnGMMode = new RoundedMMToggleButton(resourceMap.getString("btnGMMode.text"));
        btnGMMode.setToolTipText(resourceMap.getString("btnGMMode.toolTipText"));
        btnGMMode.setSelected(getCampaign().isGM());
        btnGMMode.addActionListener(event -> {
            getCampaign().setGMMode(btnGMMode.isSelected());
            windowMenu.refreshGMMenuItems();
        });
        gridBagConstraints.gridy = 2;
        gridBagConstraints.insets = new Insets(MEDIUM_GAP - 2, SMALL_GAP, SMALL_GAP, SMALL_GAP);
        pnlButton.add(btnGMMode, gridBagConstraints);

        return pnlButton;
    }

    // endregion Initialization

    public CommandCenterTab getCommandCenterTab() {
        return commandCenterTab;
    }

    public TOETab getTOETab() {
        return toeTab;
    }

    public Optional<StratConTab> getStratConTab() {
        return tabMain.indexOfComponent(stratConTab) >= 0 ? Optional.of(stratConTab) : Optional.empty();
    }

    public NavigationTab getNavigationTab() {
        return navigationTab;
    }

    public PersonnelTab getPersonnelTab() {
        return personnelTab;
    }

    public WarehouseTab getWarehouseTab() {
        return warehouseTab;
    }

    public RepairTab getRepairBayTab() {
        return repairBayTab;
    }

    public BriefingTab getBriefingRoomTab() {
        return briefingRoomTab;
    }

    public HangarTab getHangarTab() {
        return hangarTab;
    }

    public MekLabTab getMekLabTab() {
        return mekLabTab;
    }

    public InfirmaryTab getInfirmaryTab() {
        return infirmaryTab;
    }

    public FinancesTab getFinancesTab() {
        return financesTab;
    }

    /**
     * Sets the selected tab.
     */
    public void setSelectedTab(CampaignGuiTab tab) {
        int index = tabMain.indexOfComponent(tab);
        if (index >= 0) {
            tabMain.setSelectedIndex(index);
        }
    }

    /**
     * Sets the selected tab by its {@link MHQTabType}.
     *
     * @param tabType The type of tab to select.
     */
    public void setSelectedTab(MHQTabType tabType) {
        Optional<? extends CampaignGuiTab> tab = switch (tabType) {
            case COMMAND_CENTER -> Optional.of(getCommandCenterTab());
            case NAVIGATION -> Optional.of(getNavigationTab());
            case TOE -> Optional.of(getTOETab());
            case BRIEFING_ROOM -> Optional.of(getBriefingRoomTab());
            case STRAT_CON -> getStratConTab();
            case PERSONNEL -> Optional.of(getPersonnelTab());
            case HANGAR -> Optional.of(getHangarTab());
            case REPAIR_BAY -> Optional.of(getRepairBayTab());
            case WAREHOUSE -> Optional.of(getWarehouseTab());
            case INFIRMARY -> Optional.of(getInfirmaryTab());
            case FINANCES -> Optional.of(getFinancesTab());
            case MEK_LAB -> Optional.of(getMekLabTab());
        };
        tab.ifPresent(this::setSelectedTab);
    }

    /**
     * Checks if tab is present in the tab panel. If not, adds it to the panel at its place in the user's preferred tab
     * order and activates it.
     *
     * @param tab The tab to activate
     */
    public void activateTab(CampaignGuiTab tab) {
        if (tabMain.indexOfComponent(tab) >= 0) {
            return;
        }
        int index = tabInsertIndex(tab);
        tabMain.insertTab(tab.getTabName(), null, tab, null, index);
        tabMain.setMnemonicAt(index, tab.tabType().getMnemonic());
        SwingUtilities.invokeLater(tab::refreshAll);
    }

    /**
     * @param tab a tab that is not currently in the tab panel
     *
     * @return the index the tab belongs at in the tab panel, before the first tab that comes after it
     */
    private int tabInsertIndex(CampaignGuiTab tab) {
        int position = tabOrder.indexOf(tab.tabType());
        return IntStream.range(0, tabMain.getTabCount())
                     .filter(i -> tabOrder.indexOf(((CampaignGuiTab) tabMain.getComponentAt(i)).tabType()) > position)
                     .findFirst()
                     .orElse(tabMain.getTabCount());
    }

    /**
     * Applies the client options that lock the main tabs against being reordered or detached.
     */
    private void applyTabLockOptions() {
        tabMain.setTabReorderingEnabled(!MekHQ.getMHQOptions().getLockMainTabOrder());
        tabMain.setTabDetachingEnabled(!MekHQ.getMHQOptions().getLockMainTabDetaching());
    }

    /**
     * Removes a tab from the tab panel and deactivates it.
     *
     * @param tab The tab to deactivate
     */
    private void deactivateTab(CampaignGuiTab tab) {
        tabMain.remove(tab);
    }

    /**
     * Updates the preferred tab order to match the tabs currently in the tab panel. Tabs not in the panel (hidden or
     * detached) keep their existing slots, so they return to the same place when shown again.
     */
    private void recordTabOrder() {
        List<MHQTabType> attachedOrder = IntStream.range(0, tabMain.getTabCount())
                                               .mapToObj(i -> ((CampaignGuiTab) tabMain.getComponentAt(i)).tabType())
                                               .toList();
        Iterator<MHQTabType> attached = attachedOrder.iterator();
        tabOrder.replaceAll(tabType -> attachedOrder.contains(tabType) ? attached.next() : tabType);
    }

    public boolean showRetirementDefectionDialog() {
        /*
         * if there are unresolved personnel, show the results view; otherwise,
         * present the retirement view to give the player a chance to follow a
         * custom schedule
         */
        boolean doRetirement = getCampaign().getPlayerForce()
                                     .getHumanResources()
                                     .getRetirementDefectionTracker()
                                     .getRetirees().isEmpty();
        RetirementDefectionDialog dialog = new RetirementDefectionDialog(this, null, doRetirement);

        if (!dialog.wasAborted()) {
            getCampaign().applyRetirement(dialog.totalPayout(), dialog.getUnitAssignments());
            return true;
        } else {
            return false;
        }
    }

    private void refreshGuiScale() {
        Dimension screenSize = getUsableScreenSize();
        int minWidth = Math.min(UIUtil.scaleForGUI(MIN_WINDOW_WIDTH), screenSize.width);
        int minHeight = Math.min(UIUtil.scaleForGUI(MIN_WINDOW_HEIGHT), screenSize.height);
        frame.setMinimumSize(new Dimension(minWidth, minHeight));
        pnlTop.setMinimumSize(new Dimension(minWidth, UIUtil.scaleForGUI(TOP_PANEL_HEIGHT)));
        pnlTop.setMaximumSize(new Dimension(Integer.MAX_VALUE, UIUtil.scaleForGUI(TOP_PANEL_HEIGHT)));
    }

    private static Dimension getUsableScreenSize() {
        GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
        Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
        Insets screenInsets = Toolkit.getDefaultToolkit().getScreenInsets(gd.getDefaultConfiguration());
        int usableScreenWidth = screenSize.width - screenInsets.left - screenInsets.right;
        int usableScreenHeight = screenSize.height - screenInsets.top - screenInsets.bottom;
        return new Dimension(usableScreenWidth, usableScreenHeight);
    }

    public void focusOnUnit(UUID id) {
        if (null == id) {
            return;
        }
        getHangarTab().focusOnUnit(id);
        tabMain.setSelectedIndex(getTabIndexByName(resourceMap.getString("panHangar.TabConstraints.tabTitle")));
    }

    /**
     * Focuses the UI on a specific scenario by its ID.
     *
     * <p>This method first retrieves the Briefing Room tab. If the tab exists, it:</p>
     *
     * <ol>
     *   <li>Delegates to the {@link BriefingTab}'s {@link BriefingTab#focusOnScenario} method to select the
     *   specific scenario</li>
     *   <li>Switches the main tab view to display the Briefing Room tab</li>
     * </ol>
     *
     * <p>If the Briefing Room tab cannot be found, no action is taken.</p>
     *
     * @param targetId The unique identifier of the scenario to focus on
     *
     * @author Illiani
     * @since 0.50.05
     */
    public void focusOnScenario(int targetId) {
        getBriefingRoomTab().focusOnScenario(targetId);
        tabMain.setSelectedIndex(getTabIndexByName(resourceMap.getString("panBriefing.TabConstraints.tabTitle")));
    }

    /**
     * Focuses the UI on a specific mission by its ID.
     *
     * <p>This method first retrieves the {@link BriefingTab} tab. If the tab exists, it:</p>
     *
     * <ol>
     *   <li>Delegates to the {@link BriefingTab}'s {@link BriefingTab#focusOnMission} method to select the specific
     *   mission</li>
     *   <li>Switches the main tab view to display the Briefing Room tab</li>
     * </ol>
     *
     * <p>If the Briefing Room tab cannot be found, no action is taken.</p>
     *
     * @param targetId The unique identifier of the mission to focus on
     *
     * @author Illiani
     * @since 0.50.05
     */
    public void focusOnMission(UUID targetId) {
        getBriefingRoomTab().focusOnMission(targetId);
        tabMain.setSelectedIndex(getTabIndexByName(resourceMap.getString("panBriefing.TabConstraints.tabTitle")));
    }

    /**
     * Brings the StratCon tab forward on the given sector, switching the contract it is showing to the sector's
     * contract when that contract is one the tab can show. Does nothing if the StratCon tab is not in use, or if it does
     * not list the contract.
     *
     * @param contractId the ID of the contract whose map holds the sector
     * @param trackIndex the sector's index within that contract's tracks
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void focusOnStratConSector(UUID contractId, int trackIndex) {
        getStratConTab().ifPresent(stratConTab -> {
            // Only switch tabs when the sector can be shown; otherwise the link would open whatever contract is showing.
            if (stratConTab.focusOnSector(contractId, trackIndex)) {
                tabMain.setSelectedComponent(stratConTab);
            } else {
                logger.debug("StratCon tab does not list contract {}; not following the link to sector {}.",
                      contractId,
                      trackIndex);
            }
        });
    }

    /**
     * Shows the given system on the interstellar map and brings the navigation tab forward.
     *
     * @param system the system to focus on; ignored when {@code null}, as an unresolvable link should do nothing rather
     *               than switch tabs
     */
    public void focusOnSystem(final @Nullable PlanetarySystem system) {
        if (system == null) {
            return;
        }

        getNavigationTab().showSystem(system);
        tabMain.setSelectedComponent(getNavigationTab());
    }

    public void focusOnUnitInRepairBay(UUID id) {
        if (null == id) {
            return;
        }
        getRepairBayTab().focusOnUnit(id);
        tabMain.setSelectedComponent(getRepairBayTab());
    }

    public void focusOnPerson(Person person) {
        if (person != null) {
            focusOnPerson(person.getId());
        }
    }

    public void focusOnPerson(UUID id) {
        if (id == null) {
            return;
        }
        getPersonnelTab().focusOnPerson(id);
        tabMain.setSelectedComponent(getPersonnelTab());
    }

    public void showNews(int id) {
        NewsItem news = getCampaign().getNews().getNewsItem(id);
        if (null != news) {
            new NewsDialog(getCampaign(), news.getFullDescription());
        }
    }

    /**
     * Opens the recruitment dialog to hire a person, using the appropriate market style based on campaign options.
     *
     * <p>The new recruitment dialog is shown according to the campaign's current market style.</p>
     *
     * <p>If all recruitment options are disabled, display the bulk recruitment dialog (GM), instead.</p>
     */
    public void openRecruitmentDialog() {
        CampaignOptions campaignOptions = getCampaign().getCampaignOptions();
        PersonnelMarketStyle marketStyle = campaignOptions.get(CampaignOption.PERSONNEL_MARKET_STYLE);

        if (marketStyle != PERSONNEL_MARKET_DISABLED) {
            getCampaign().getPlayerForce().getHumanResources().getNewPersonnelMarket().showPersonnelMarketDialog();
        } else {
            openBulkRecruitmentDialog();
        }
    }

    public void openBulkRecruitmentDialog() {
        HireBulkPersonnelDialog hireBulkPersonnelDialog = new HireBulkPersonnelDialog(getFrame(), true, getCampaign());
        hireBulkPersonnelDialog.setVisible(true);
    }

    public void showContractMarket() {
        if (isContractMarketBlockedByActiveContract()) {
            JOptionPane.showMessageDialog(frame,
                  getTextAt(resourceMap.getBaseBundleName(), "contractMarketBlocked.text"),
                  getTextAt(resourceMap.getBaseBundleName(), "contractMarketBlocked.title"),
                  JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        new ChaosContractMarketDialog(getCampaign());
    }

    /**
     * Determines whether the contract market should be inaccessible because the campaign already holds a contract.
     *
     * <p>Access is only permitted while a contract is held if StratCon is disabled campaign-wide and none of the held
     * contracts (including accepted contracts that have not yet started) have StratCon enabled. Shell contracts never
     * block it, as they are never tied into StratCon, so a shell can be followed by a market contract. The reverse is
     * not true: shells are created from the market, so none can be added while a StratCon contract blocks it.</p>
     *
     * @return {@code true} if the contract market should be blocked
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean isContractMarketBlockedByActiveContract() {
        Campaign campaign = getCampaign();
        List<AbstractContract> heldContracts = new ArrayList<>();
        for (AbstractContract contract : campaign.getActiveContracts(true)) {
            if (!(contract instanceof ShellContract)) {
                heldContracts.add(contract);
            }
        }
        if (heldContracts.isEmpty()) {
            return false;
        }

        if (campaign.getCampaignOptions().isUseStratCon()) {
            return true;
        }

        for (AbstractContract contract : heldContracts) {
            if (contract.getStratConCampaignState() != null) {
                return true;
            }
        }
        return false;
    }

    public void showUnitMarket() {
        if (!getCampaign().getUnitMarket().getMethod().isNone()) {
            new UnitMarketDialog(getFrame(), getCampaign()).showDialog();
        } else {
            UnitLoadingDialog unitLoadingDialog = new UnitLoadingDialog(getFrame());
            if (!MekSummaryCache.getInstance().isInitialized()) {
                unitLoadingDialog.setVisible(true);
            }
            AbstractUnitSelectorDialog mekHQUnitSelectorDialog = new MekHQUnitSelectorDialog(getFrame(),
                  unitLoadingDialog, getCampaign(), true);
            mekHQUnitSelectorDialog.setVisible(true);
        }
    }

    public void showPartsMarket() {
        PartsStoreDialog store = new PartsStoreDialog(true, this);
        store.setVisible(true);
    }

    public boolean saveCampaign(ActionEvent evt) {
        logger.info("Saving campaign...");
        // Choose a file...
        File file = FileDialogs.saveCampaign(frame, getCampaign()).orElse(null);
        if (file == null) {
            // I want a file, you know!
            return false;
        }

        return saveCampaign(getFrame(), getCampaign(), file, false);
    }

    public static boolean saveCampaign(JFrame frame, Campaign campaign, File file) {
        return saveCampaign(frame, campaign, file, false);
    }

    /**
     * Attempts to save the given campaign to the given file.
     *
     * @param frame The parent frame in which to display the error message. May be null.
     */
    public static boolean saveCampaign(JFrame frame, Campaign campaign, File file, boolean isForBugReport) {
        String path = file.getPath();
        if (!path.endsWith(".cpnx") && !path.endsWith(".cpnx.gz")) {
            path += ".cpnx";
            file = new File(path);
        }

        // check for existing file and make a back-up if found
        String path2 = path + "_backup";
        File backupFile = new File(path2);
        if (file.exists()) {
            Utilities.copyfile(file, backupFile);
        }

        // Then save it out to that file.
        try (FileOutputStream fos = new FileOutputStream(file);
              OutputStream os = path.endsWith(".gz") ? new GZIPOutputStream(fos) : fos;
              BufferedOutputStream bos = new BufferedOutputStream(os);
              OutputStreamWriter osw = new OutputStreamWriter(bos, StandardCharsets.UTF_8);
              PrintWriter pw = new PrintWriter(osw)) {
            campaign.writeToXML(pw, isForBugReport);
            pw.flush();
            // delete the backup file because we didn't need it
            if (backupFile.exists() && !backupFile.delete()) {
                logger.error(
                      "Backup file deletion failure. This means that the backup file of {} will be retained instead of being properly deleted.",
                      backupFile.getPath());
            }
            logger.info("Campaign saved to {}", file);
        } catch (Exception ex) {
            logger.error("", ex);
            JOptionPane.showMessageDialog(frame, """
                  Oh no! The program was unable to correctly save your game. We know this
                  is annoying and apologize. Please help us out and submit a bug with the
                  mekhq.log file from this game so we can prevent this from happening in
                  the future.""", "Could not save game", JOptionPane.ERROR_MESSAGE);

            // restore the backup file
            if (file.delete()) {
                if (backupFile.exists()) {
                    Utilities.copyfile(backupFile, file);
                    if (!backupFile.delete()) {
                        logger.error(
                              "Backup file deletion failure after restoring the original file. This means that the " +
                                    "backup file of {} will be retained instead of being properly deleted.",
                              backupFile.getPath());
                    }
                }
            } else {
                logger.error("File deletion failure. This means that the file at {} will be retained instead of being " +
                                   "properly deleted, with any backup at {} not being restored nor deleted.",
                      file.getPath(),
                      backupFile.getPath());
            }

            return false;
        }

        return true;
    }

    /**
     * Asks the player which tech should work on a refit, offering only techs who can do the work.
     *
     * @param refit the refit
     *
     * @return the chosen tech, or {@code null} if the player cancelled or no tech can do the work
     */
    private @Nullable Person selectRefitTech(Refit refit) {
        Campaign campaign = getCampaign();
        boolean hasAnyTech = campaign.getPlayerForce()
                                   .getHumanResources()
                                   .getActivePersonnel(false, false)
                                   .stream()
                                   .anyMatch(Person::isTech);
        if (!hasAnyTech) {
            JOptionPane.showMessageDialog(frame,
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.noTechs.text"),
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.noTechs.title"),
                  JOptionPane.WARNING_MESSAGE);
            return null;
        }

        ForceHumanResources humanResources = campaign.getPlayerForce().getHumanResources();
        LocalHangar hangar = campaign.getPlayerForce().getHangar();
        List<Person> techs = humanResources.getTechs(hangar.getUnits(),
              campaign.getCampaignOptions(),
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate(),
              false,
              true);

        Map<String, Person> techsByLabel = new HashMap<>();
        List<String> techLabels = new ArrayList<>();
        int lastRightTechIndex = 0;
        for (Person tech : techs) {
            if ((RepairTechEligibility.findUnitRefitBy(campaign, tech) != null) || tech.isEngineer()) {
                continue;
            }
            // Only offer techs who can actually do the work: at the unit's location, with a possible target
            if (RefitWorkCheck.reasonTechCannotWork(campaign, refit, tech) != null) {
                continue;
            }

            // The same estimate the Repair tab's tech card shows: the tech's day, the job and its finish date.
            // Refits never use overtime, so none is shown.
            String techLabel = getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.techLabel",
                  tech.getFullName(),
                  SkillType.getColoredExperienceLevelName(tech.getSkillLevel(campaign, false, true)),
                  tech.getPrimaryRoleDesc(),
                  WorkTimeEstimate.describeTechJobAndFinish(campaign, TechTaskEstimate.estimate(campaign, refit,
                        tech)),
                  WorkTimeEstimate.describeTechDay(campaign, tech, false));
            techsByLabel.put(techLabel, tech);
            if (tech.isRightTechTypeFor(refit)) {
                techLabels.add(lastRightTechIndex++, techLabel);
            } else {
                techLabels.add(techLabel);
            }
        }

        if (techLabels.isEmpty()) {
            JOptionPane.showMessageDialog(frame,
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.noTechs.text"),
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.noTechs.title"),
                  JOptionPane.WARNING_MESSAGE);
            return null;
        }

        String chosenLabel = (String) JOptionPane.showInputDialog(frame,
              getTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.prompt"),
              getTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.title"),
              JOptionPane.PLAIN_MESSAGE,
              null,
              techLabels.toArray(),
              techLabels.getFirst());
        if (chosenLabel == null) {
            return null;
        }

        Person selectedTech = techsByLabel.get(chosenLabel);
        if (!selectedTech.isRightTechTypeFor(refit)) {
            int response = JOptionPane.showConfirmDialog(frame,
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.wrongType.text"),
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitSelectTech.wrongType.title"),
                  JOptionPane.YES_NO_OPTION);
            if (response == JOptionPane.NO_OPTION) {
                return null;
            }
        }
        return selectedTech;
    }

    /**
     * Gives a refit a new tech after its tech has left. The refit keeps its progress and carries on with the new
     * tech from the next day.
     *
     * @param refit the refit without a tech
     */
    public void assignRefitTech(Refit refit) {
        Person selectedTech = selectRefitTech(refit);
        if (selectedTech == null) {
            return;
        }
        refit.setTech(selectedTech);
        logger.info("[Refit] {} now works on the refit of {}", selectedTech.getFullName(), refit.getUnit().getName());
        MekHQ.triggerEvent(new UnitRefitEvent(refit.getUnit()));
    }

    /**
     * Tells the player a refit cannot begin while the unit is deployed. The notice that a refit's parts have arrived
     * can come while the unit is in a scenario, and a deployed unit can neither move to the site its refit needs nor
     * be worked on.
     *
     * @return {@code true} if the unit is deployed, so the refit must not begin
     */
    private boolean isRefusedAsDeployed(Unit unit) {
        if (!unit.isDeployed()) {
            return false;
        }
        logger.debug("[RefitStart] {}: refused, the unit is deployed", unit.getName());
        JOptionPane.showMessageDialog(frame,
              getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "refitUnitDeployed.text", unit.getName()),
              getTextAt(REFIT_RESOURCE_BUNDLE, "refitUnitDeployed.title"),
              JOptionPane.WARNING_MESSAGE);
        return true;
    }

    public void refitUnit(Refit refit, boolean selectModelName) {
        Campaign campaign = getCampaign();
        if (isRefusedAsDeployed(refit.getOriginalUnit())) {
            return;
        }
        // Settled before the tech is chosen, so the tech list shows the target number at the site the work is done
        if (!isRefitSiteSettled(refit)) {
            return;
        }
        if (refit.getOriginalEntity() instanceof Infantry && !(refit.getOriginalEntity() instanceof BattleArmor)) {
            refit.setTech(null);
        } else if (refit.getOriginalEntity() instanceof Dropship || refit.getOriginalEntity() instanceof Jumpship) {
            Person engineer = refit.getOriginalUnit().getEngineer();
            if (engineer == null) {
                JOptionPane.showMessageDialog(frame,
                      getTextAt(REFIT_RESOURCE_BUNDLE, "refitNoEngineer.text"),
                      getTextAt(REFIT_RESOURCE_BUNDLE, "refitNoEngineer.title"),
                      JOptionPane.WARNING_MESSAGE);
                return;
            }
            String reasonEngineerCannotWork = RefitWorkCheck.reasonTechCannotWork(campaign, refit, engineer);
            if (reasonEngineerCannotWork != null) {
                JOptionPane.showMessageDialog(frame,
                      getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "refitEngineerCannotWork.text",
                            engineer.getFullName(), reasonEngineerCannotWork),
                      getTextAt(REFIT_RESOURCE_BUNDLE, "refitEngineerCannotWork.title"),
                      JOptionPane.WARNING_MESSAGE);
                return;
            }
            refit.setTech(engineer);
        } else {
            Person selectedTech = selectRefitTech(refit);
            if (selectedTech == null) {
                return;
            }
            refit.setTech(selectedTech);
        }
        logger.debug("[RefitStart] {}: tech chosen, {}", refit.getUnit().getName(),
              (refit.getTech() == null) ? "none needed" : refit.getTech().getFullName());
        if (selectModelName) {
            // select a model name
            RefitNameDialog refitNameDialog = new RefitNameDialog(frame, true, refit);
            refitNameDialog.setVisible(true);
            if (refitNameDialog.wasCancelled()) {
                // Set the tech team to null since we may want to change it when we re-do the
                // refit
                logger.debug("[RefitStart] {}: naming the new model was cancelled", refit.getUnit().getName());
                refit.setTech(null);
                return;
            }
            logger.debug("[RefitStart] {}: new model named", refit.getUnit().getName());
        }
        if (refit.isSavingNewDesign()) {
            // Asked where to save the new design, as "Save For Later" does; cancelling backs out like cancelling the
            // naming above, so nothing has started
            File designFile = getMekLabTab().chooseDesignFile(refit.getNewEntity());
            if (designFile == null) {
                logger.debug("[RefitStart] {}: choosing the design file was cancelled", refit.getUnit().getName());
                refit.setTech(null);
                refit.setDesignFile(null);
                return;
            }
            refit.setDesignFile(designFile);
        }
        // TODO: allow overtime work?
        // The chosen tech briefs the commander on the refit class and why. Every dialog here has the main window as
        // its parent: a dialog without one can open behind MekHQ, which then looks frozen while it waits for an answer
        // the player cannot see (issues #4072 and #4554); the immersive dialog opens over the main window.
        logger.debug("[RefitStart] {}: asking the player to confirm the refit", refit.getUnit().getName());
        if (!isRefitConfirmed(refit)) {
            logger.debug("[RefitStart] {}: the refit was not confirmed", refit.getUnit().getName());
            return;
        }
        try {
            if (!refit.begin()) {
                // Refused before it started: the unit already has a refit, or the refurbishment cannot be paid for
                logger.debug("[RefitStart] {}: the refit was refused as it began", refit.getUnit().getName());
                return;
            }
        } catch (EntityLoadingException exception) {
            logger.error(exception, "[RefitStart] %s: the new design could not be loaded", refit.getUnit().getName());
            JOptionPane.showMessageDialog(frame,
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitLoadFailed.text"),
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitLoadFailed.title"),
                  JOptionPane.ERROR_MESSAGE);
            return;
        } catch (IOException exception) {
            logger.error(exception, "[RefitStart] %s: the new design could not be saved", refit.getUnit().getName());
            JOptionPane.showMessageDialog(frame, exception.getMessage(),
                  getTextAt(REFIT_RESOURCE_BUNDLE, "refitIOException.title"), JOptionPane.ERROR_MESSAGE);
            return;
        }
        logger.debug("[RefitStart] {}: refit begun, doing the first work", refit.getUnit().getName());
        campaign.refit(refit);
        getMekLabTab().clearUnit();
        logger.debug("[RefitStart] {}: refit started", refit.getUnit().getName());
    }

    /**
     * Offers to move the unit to the repair site its refit needs when its site is too low for the refit's class, by
     * Campaign Operations p.211 (issue #3437). For example, a Class C refit of a unit in an improvised site needs a
     * field workshop or better. The player may move the unit, keep it where it is, or cancel the refit. If the player
     * chooses to move it but no such site can be had, such as a factory while the force is travelling, the refit is
     * cancelled.
     *
     * @return {@code false} if the player cancelled the refit, or the unit could not be moved
     */
    private boolean isRefitSiteSettled(Refit refit) {
        Campaign campaign = getCampaign();
        Unit unit = refit.getOriginalUnit();
        if (RefitFacility.isSiteGoodEnough(refit, unit.getSite())) {
            return true;
        }
        int requiredSite = RefitFacility.getRequiredSite(refit);
        String currentSiteName = Unit.getSiteName(unit.getSite());
        String requiredSiteName = Unit.getSiteName(requiredSite);
        logger.debug("[RefitFacility] {}: {} work needs {}, the unit is at {}; asking whether to move it",
              unit.getName(), refit.getRefitClassName(), requiredSiteName, currentSiteName);

        Person speaker = campaign.getPlayerForce()
                               .getHumanResources()
                               .getSeniorAdminPerson(campaign.getCampaignOptions(),
                                     campaign.getPlayerForce().isClanForce(), campaign.getLocalDate());
        String inCharacter = getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "refitSite.text",
              campaign.getCommanderAddress(), unit.getName(), refit.getNewEntity().getModel(),
              refit.getRefitClassName(), RefitFacility.describeRequiredSite(refit), currentSiteName);
        List<String> buttons = List.of(getTextAt(REFIT_RESOURCE_BUNDLE, "refitSite.button.cancel"),
              getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "refitSite.button.stay", currentSiteName),
              getFormattedTextAt(REFIT_RESOURCE_BUNDLE, "refitSite.button.move", requiredSiteName));
        // Cancel stays first, so closing with X cancels, but the move the rules call for has focus
        ImmersiveDialogSimple dialog = new ImmersiveDialogSimple(campaign, speaker, null, inCharacter, buttons,
              getTextAt(REFIT_RESOURCE_BUNDLE, "refitSite.rules"), null, false, REFIT_SITE_MOVE);

        return switch (dialog.getDialogChoice()) {
            case REFIT_SITE_CANCEL -> {
                logger.debug("[RefitFacility] {}: the refit was cancelled at the site question", unit.getName());
                yield false;
            }
            case REFIT_SITE_MOVE -> {
                // When no facility can be had, such as a factory while travelling, the player has already been told
                // why, so the refit stops here rather than going on to the choice of tech
                boolean isMoved = UnitSiteChange.moveToSite(campaign, new Unit[] { unit }, requiredSite);
                logger.debug("[RefitFacility] {}: {} to {}", unit.getName(),
                      isMoved ? "moved" : "could not move, so the refit is cancelled", requiredSiteName);
                yield isMoved;
            }
            default -> {
                logger.debug("[RefitFacility] {}: stays at {} for the refit", unit.getName(), currentSiteName);
                yield true;
            }
        };
    }

    /**
     * Opens Choose Refit Kit for the units, all of one model, and begins the refit the player chooses on each of them.
     * Used by the Hangar's Refit/Customize, by the notice that a refit's parts have arrived, and by the warehouse.
     *
     * @param units            the units to refit; the first one is shown in the window
     * @param preselectedModel the model to select in the list, such as the one parts were ordered ahead for, or
     *                         {@code null} to select nothing
     */
    public void chooseRefit(Unit[] units, @Nullable String preselectedModel) {
        ChooseRefitDialog chooseRefitDialog = new ChooseRefitDialog(getFrame(), true, getCampaign(), units[0]);
        chooseRefitDialog.selectRefitModel(preselectedModel);
        chooseRefitDialog.setVisible(true);
        if (!chooseRefitDialog.isConfirmed()) {
            return;
        }
        MekSummary summary = MekSummaryCache.getInstance()
                                   .getMek(chooseRefitDialog.getSelectedRefit().getNewEntity().getShortNameRaw());
        if (summary == null) {
            return;
        }
        for (Unit unit : units) {
            try {
                Entity refitEntity = new MekFileParser(summary.getSourceFile(), summary.getEntryName()).getEntity();
                if (refitEntity != null) {
                    Refit refit = new Refit(unit, refitEntity, chooseRefitDialog.isCustomize(), false, false);
                    if (refit.checkFixable() == null) {
                        refitUnit(refit, false);
                    }
                }
            } catch (EntityLoadingException exception) {
                logger.error("", exception);
            }
        }
    }

    /**
     * Tells the player that everything ordered ahead for a unit's refit has arrived, and opens Choose Refit Kit with
     * that refit selected if they choose to begin it.
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param refitPartsArrivedEvent the event naming the unit whose parts have arrived
     */
    @Subscribe
    public void handleRefitPartsArrived(RefitPartsArrivedEvent refitPartsArrivedEvent) {
        Unit unit = refitPartsArrivedEvent.getUnit();
        Refit plannedRefit = RefitPartOrders.planPendingRefit(unit);
        List<String> stillToBuy = (plannedRefit == null) ? List.of() : RefitPartOrders.describeStillToBuy(plannedRefit);
        if (!RefitPartsArrivedNotice.askToBegin(getCampaign(), unit, stillToBuy)) {
            logger.debug("[RefitParts] {}: parts arrived, the refit is left for later", unit.getName());
            return;
        }
        beginPendingRefit(unit, plannedRefit);
    }

    /**
     * Begins the refit a unit's parts were ordered ahead for, as a kit refit, going straight to the repair site
     * question, the choice of tech and the tech's briefing. The player already chose the design when ordering.
     *
     * @param unit the unit with a pending refit
     */
    public void beginPendingRefit(Unit unit) {
        beginPendingRefit(unit, RefitPartOrders.planPendingRefit(unit));
    }

    private void beginPendingRefit(Unit unit, @Nullable Refit plannedRefit) {
        // Checked before Choose Refit Kit can open below, so the player does not pick a kit for nothing
        if (isRefusedAsDeployed(unit)) {
            return;
        }
        String fixableProblem = (plannedRefit == null) ? null : plannedRefit.checkFixable();
        if ((plannedRefit == null) || (fixableProblem != null)) {
            // Fall back to choosing the refit by hand, with the ordered design selected
            logger.debug("[RefitParts] {}: the pending refit cannot begin directly ({}); opening Choose Refit Kit",
                  unit.getName(), (plannedRefit == null) ? "design not loaded" : fixableProblem);
            chooseRefit(new Unit[] { unit }, unit.getPendingRefitModel());
            return;
        }
        logger.debug("[RefitParts] {}: beginning the pending refit to {} as a kit refit", unit.getName(),
              unit.getPendingRefitModel());
        refitUnit(plannedRefit, false);
    }

    /**
     * Has the tech chosen for the refit brief the commander on its class and why, with any rules the player should
     * know, such as a loss of quality, and asks whether to begin.
     *
     * @return {@code true} if the player chose to begin the refit
     */
    private boolean isRefitConfirmed(Refit refit) {
        List<String> buttons = List.of(getTextAt(REFIT_RESOURCE_BUNDLE, "refitConfirm.button.cancel"),
              getTextAt(REFIT_RESOURCE_BUNDLE, "refitConfirm.button.begin"));
        // Cancel stays first, so closing with X cancels, but Begin has focus: the player just chose the tech
        ImmersiveDialogSimple dialog = new ImmersiveDialogSimple(getCampaign(), refit.getTech(), null,
              RefitBriefing.describeInCharacter(getCampaign(), refit), buttons,
              RefitBriefing.describeOutOfCharacter(getCampaign(), refit), null, false, REFIT_CONFIRM_BEGIN);
        return dialog.getDialogChoice() == REFIT_CONFIRM_BEGIN;
    }

    /**
     * Shows a dialog that lets the user select a tech for a task on a particular unit
     *
     * @param unit              The unit to be serviced, used to filter techs for skill on the unit.
     * @param desc              The description of the task
     * @param ignoreMaintenance If true, ignores the time required for maintenance tasks when displaying the tech's time
     *                          available.
     *
     * @return The ID of the selected tech, or null if none is selected.
     */
    public @Nullable UUID selectTech(Unit unit, String desc, boolean ignoreMaintenance) {
        String name;
        Map<String, Person> techHash = new LinkedHashMap<>();
        Campaign campaign = getCampaign();
        for (Person tech : campaign.getPlayerForce()
                                 .getHumanResources()
                                 .getTechsExpanded(campaign.getAllUnits(),
                                       campaign.getCampaignOptions(),
                                       campaign.getPlayerForce().isClanForce(),
                                       campaign.getLocalDate())) {
            if (tech.isTechLargeVessel()) {
                Entity entity = unit.getEntity();
                if (entity == null) {
                    logger.error("(selectTech) Unit {} has no entity", unit);
                    continue;
                }

                if (unit.getEntity().isLargeCraft()) {
                    Unit techUnit = tech.getUnit();
                    // This stops vessel crew from other vessels appearing in the list. A support carrier seat is a
                    // holding assignment, not a vessel, so its crew remain available.
                    if (techUnit != null && !techUnit.equals(unit) && !techUnit.isCarrier()) {
                        continue;
                    }
                }
            }

            if (!tech.isMothballing() && tech.canTech(unit.getEntity())
                      && LocationUtils.areSameEffectiveLocation(tech, unit)) {
                int time = tech.getMinutesLeft();
                if (!ignoreMaintenance) {
                    time -= Math.max(0, tech.getMaintenanceTimeUsing());
                }
                SkillModifierData skillModifierData = tech.getSkillModifierData(true);
                name = tech.getFullTitle() +
                             ", " +
                             getExperienceLevelName(tech.getSkillForWorkingOn(unit)
                                                          .getExperienceLevel(skillModifierData)) +
                             " (" +
                             time +
                             "min)";
                techHash.put(name, tech);
            }
        }
        if (techHash.isEmpty()) {
            JOptionPane.showMessageDialog(frame,
                  "You have no techs available.",
                  "No Techs",
                  JOptionPane.WARNING_MESSAGE);
            return null;
        }

        Object[] nameArray = techHash.keySet().toArray();

        String s = (String) JOptionPane.showInputDialog(frame,
              "Which tech should work on " + desc + '?',
              "Select Tech",
              JOptionPane.PLAIN_MESSAGE,
              null,
              nameArray,
              nameArray[0]);
        if (null == s) {
            return null;
        }
        return techHash.get(s).getId();
    }

    public void savePersonFile() {
        File file = FileDialogs.savePersonnel(frame, getCampaign()).orElse(null);
        if (file == null) {
            // I want a file, you know!
            return;
        }
        String path = file.getPath();
        if (!path.endsWith(".prsx")) {
            path += ".prsx";
            file = new File(path);
        }

        // check for existing file and make a back-up if found
        String path2 = path + "_backup";
        File backupFile = new File(path2);
        if (file.exists()) {
            Utilities.copyfile(file, backupFile);
        }

        PersonnelTab pt = getPersonnelTab();
        int row = pt.getPersonnelTable().getSelectedRow();
        if (row < 0) {
            logger.warn("Cannot export person if no one is selected! Ignoring.");
            return;
        }
        Person selectedPerson = pt.getPersonnelTableModel()
                                      .getPerson(pt.getPersonnelTable().convertRowIndexToModel(row));
        int[] rows = pt.getPersonnelTable().getSelectedRows();
        Person[] people = Arrays.stream(rows)
                                .mapToObj(j -> pt.getPersonnelTableModel()
                                                     .getPerson(pt.getPersonnelTable().convertRowIndexToModel(j)))
                                .toArray(Person[]::new);

        // Then save it out to that file.
        try (FileOutputStream fos = new FileOutputStream(file);
              OutputStreamWriter osw = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
              PrintWriter pw = new PrintWriter(osw)) {
            // File header
            pw.println("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");

            // Start the XML root.
            pw.println("<personnel version=\"" + MHQConstants.VERSION + "\">");

            if (rows.length > 1) {
                for (int i = 0; i < rows.length; i++) {
                    people[i].writeToXML(pw, 1, getCampaign());
                }
            } else {
                selectedPerson.writeToXML(pw, 1, getCampaign());
            }
            // Okay, we're done.
            // Close everything out and be done with it.
            pw.println("</personnel>");
            pw.flush();
            // delete the backup file because we didn't need it
            if (backupFile.exists()) {
                backupFile.delete();
            }
            logger.info("Personnel saved to {}", file);
        } catch (Exception ex) {
            logger.error("", ex);
            JOptionPane.showMessageDialog(getFrame(), """
                  Oh no! The program was unable to correctly export your personnel. We know this
                  is annoying and apologize. Please help us out and submit a bug with the
                  mekhq.log file from this game so we can prevent this from happening in
                  the future.""", "Could not export personnel", JOptionPane.ERROR_MESSAGE);
            // restore the backup file
            file.delete();
            if (backupFile.exists()) {
                Utilities.copyfile(backupFile, file);
                backupFile.delete();
            }
        }
    }

    public void savePartsFile() {
        Optional<File> maybeFile = FileDialogs.saveParts(frame, getCampaign());

        if (maybeFile.isEmpty()) {
            return;
        }

        File file = maybeFile.get();

        if (!file.getName().endsWith(".parts")) {
            file = new File(file.getAbsolutePath() + ".parts");
        }

        // check for existing file and make a back-up if found
        String path2 = file.getAbsolutePath() + "_backup";
        File backupFile = new File(path2);
        if (file.exists()) {
            Utilities.copyfile(file, backupFile);
        }

        // Get the information to export
        final WarehouseTab warehouseTab = getWarehouseTab();
        if (warehouseTab == null) {
            logger.error("Cannot export parts for a null warehouse tab");
            return;
        }

        JTable partsTable = warehouseTab.getPartsTable();
        PartsTableModel partsModel = warehouseTab.getPartsModel();
        int row = partsTable.getSelectedRow();
        if (row < 0) {
            logger.warn("Cannot export parts if none are selected! Ignoring.");
            return;
        }
        Part selectedPart = partsModel.getPartAt(partsTable.convertRowIndexToModel(row));
        int[] rows = partsTable.getSelectedRows();
        Part[] parts = Arrays.stream(rows)
                             .mapToObj(j -> partsModel.getPartAt(partsTable.convertRowIndexToModel(j)))
                             .toArray(Part[]::new);

        // Then save it out to the file.
        try (FileOutputStream fos = new FileOutputStream(file);
              OutputStreamWriter osw = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
              PrintWriter pw = new PrintWriter(osw)) {
            // File header
            pw.println("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");

            // Start the XML root.
            pw.println("<parts version=\"" + MHQConstants.VERSION + "\">");

            if (rows.length > 1) {
                for (int i = 0; i < rows.length; i++) {
                    parts[i].writeToXML(pw, 1);
                }
            } else {
                selectedPart.writeToXML(pw, 1);
            }
            // Okay, we're done.
            // Close everything out and be done with it.
            pw.println("</parts>");
            pw.flush();
            // delete the backup file because we didn't need it
            if (backupFile.exists()) {
                backupFile.delete();
            }
            logger.info("Parts saved to {}", file);
        } catch (Exception ex) {
            logger.error("", ex);
            JOptionPane.showMessageDialog(getFrame(), """
                  Oh no! The program was unable to correctly export your parts. We know this
                  is annoying and apologize. Please help us out and submit a bug with the
                  mekhq.log file from this game so we can prevent this from happening in
                  the future.""", "Could not export parts", JOptionPane.ERROR_MESSAGE);
            // restore the backup file
            file.delete();
            if (backupFile.exists()) {
                Utilities.copyfile(backupFile, file);
                backupFile.delete();
            }
        }
    }

    @Override
    public void updateUI() {
        super.updateUI();
        // Tab backgrounds are not reset by a theme change, so recolor an active Command Center nag for the new theme
        if (logNagActive && (tabMain != null) && (commandCenterTab != null)) {
            int commandCenterIndex = tabMain.indexOfComponent(commandCenterTab);
            if (commandCenterIndex >= 0) {
                tabMain.setBackgroundAt(commandCenterIndex, UIUtil.uiDarkBlue());
            }
        }
    }

    /**
     * Checks if the user should be prompted (nagged) to view the daily log and highlights the Command Center tab if
     * needed.
     *
     * <p>If the {@code logNagActive} flag is already set, the method returns immediately to prevent repeat
     * processing. If the currently selected tab is the Command Center, no nag is performed. Otherwise, the method
     * iterates through the tab list and highlights the Command Center tab by changing its label color and sets the
     * {@code logNagActive} flag.</p>
     *
     * <p>If no tab is currently selected, a warning is logged and no action is taken.</p>
     *
     * @param logType the category of daily report the UI should prompt the user to review
     */
    public void checkDailyLogNag(DailyReportType logType) {
        CommandCenterTab commandCenterTab = getCommandCenterTab();
        if (commandCenterTab == null) {
            logger.warn("Command Center tab is unavailable, cannot check for daily log nag");
            return;
        }

        // If we're already nagging, no need to nag again
        boolean subTabNagActive = commandCenterTab.isLogNagActive(logType);
        // Resolve the log tab's live position by identity, so it stays correct after the user reorders or detaches tabs.
        int relevantIndex = commandCenterTab.getLogTabIndex(logType);

        // We're already nagging
        if (logNagActive && subTabNagActive) {
            return;
        }

        final int selectedIndex = tabMain.getSelectedIndex();
        final Component selectedTab = ((selectedIndex >= 0) && (selectedIndex < tabMain.getTabCount())) ?
                                            tabMain.getComponentAt(selectedIndex) : null;

        EnhancedTabbedPane tabLogs = commandCenterTab.getTabLogs();
        int logsSelected = tabLogs.getSelectedIndex();

        // If the player is already viewing the correct log tab, no nag needed. A negative relevantIndex means the tab is
        // detached (not in the pane), so it can never be the selected tab.
        if (commandCenterTab.isShowing() && (relevantIndex >= 0) && (logsSelected == relevantIndex)) {
            return;
        }

        // If the Command Center is still attached and not currently selected, color that tab's label.
        int commandCenterIndex = tabMain.indexOfComponent(commandCenterTab);
        if ((commandCenterIndex >= 0) && (selectedTab != commandCenterTab)) {
            tabMain.setBackgroundAt(commandCenterIndex, UIUtil.uiDarkBlue());
            logNagActive = true;
        }

        if (logsSelected != relevantIndex) {
            DailyReportLogPanel reportTab = switch (logType) {
                case GENERAL -> commandCenterTab.getGeneralLog();
                case BATTLE -> commandCenterTab.getBattleLog();
                case PERSONNEL -> commandCenterTab.getPersonnelLog();
                case MEDICAL -> commandCenterTab.getMedicalLog();
                case FINANCES -> commandCenterTab.getFinancesLog();
                case ACQUISITIONS -> commandCenterTab.getAcquisitionsLog();
                case TECHNICAL -> commandCenterTab.getTechnicalLog();
                case POLITICS -> commandCenterTab.getPoliticsLog();
                case SKILL_CHECKS -> commandCenterTab.getSkillLog();
                case AGGREGATE -> commandCenterTab.getAggregateLog();
            };

            if (!DailyReportLogPanel.isDateOnly(List.of(reportTab.getLogText()))) {
                commandCenterTab.nagLogTab(logType);
                commandCenterTab.setLogNagActive(logType, true);
            }
        }
    }

    public void refreshAllTabs() {
        refreshActiveLocation();
        for (int i = 0; i < tabMain.getTabCount(); i++) {
            ((CampaignGuiTab) tabMain.getComponentAt(i)).refreshAll();
        }
    }

    public void refreshLab() {
        MekLabTab lab = getMekLabTab();
        if (lab == null) {
            return;
        }
        Unit u = lab.getUnit();
        if (null == u) {
            return;
        }

        if (null == getCampaign().getUnit(u.getId())) {
            // this unit has been removed so clear the mek lab
            lab.clearUnit();
        } else {
            // put a try-catch here so that bugs in the mek lab don't screw up other stuff
            try {
                lab.refreshRefitSummary();
            } catch (Exception e) {
                logger.error("", e);
            }
        }
    }

    public void refreshWindowTitle() {
        getFrame().setTitle(getCampaign().getTitle());
    }

    private String statusBarLabel(String key, Object... args) {
        String label = getFormattedTextAt("mekhq.resources.CampaignGUI", key);
        if (args.length == 0) {
            return "<html><b>" + label + "</b></html>";
        }
        return "<html><b>" + label + "</b>: " + args[0] + "</html>";
    }

    /**
     * Returns the currently selected {@link LocationFilterItem}, defaulting to {@link LocationFilterItem#ALL} when the
     * combo has not yet been initialized.
     */
    public LocationFilterItem getActiveLocation() {
        if (choiceActiveLocation == null) {
            return LocationFilterItem.ALL;
        }
        LocationFilterItem item = (LocationFilterItem) choiceActiveLocation.getSelectedItem();
        return item != null ? item : LocationFilterItem.ALL;
    }

    /**
     * Rebuilds the Active Location dropdown to reflect the current set of player bases. Always shows ALL and MAIN_FORCE
     * sentinels plus every {@link PlayerBase} regardless of whether it has any units, parts, or personnel.
     */
    public void refreshActiveLocation() {
        LocationFilterItem previous = getActiveLocation();
        ActionListener[] listeners = choiceActiveLocation.getActionListeners();
        if (listeners.length > 0) {
            choiceActiveLocation.removeActionListener(listeners[0]);
        }
        DefaultComboBoxModel<LocationFilterItem> model = buildActiveLocationModel();
        choiceActiveLocation.setModel(model);

        // Restore previous selection by sentinel identity or base UUID
        if (!previous.isAll()) {
            for (int i = 0; i < model.getSize(); i++) {
                LocationFilterItem item = model.getElementAt(i);
                if (previous.isMainForce() && item.isMainForce()) {
                    choiceActiveLocation.setSelectedIndex(i);
                    break;
                }
                if (!previous.isMainForce() && !item.isAll() && !item.isMainForce()
                          && previous.getBase() != null && item.getBase() != null
                          && previous.getBase().getId().equals(item.getBase().getId())) {
                    choiceActiveLocation.setSelectedIndex(i);
                    break;
                }
            }
        }

        choiceActiveLocation.addActionListener(ev -> refreshLocationFilteredTabs());
    }

    private DefaultComboBoxModel<LocationFilterItem> buildActiveLocationModel() {
        DefaultComboBoxModel<LocationFilterItem> model = new DefaultComboBoxModel<>();
        model.addElement(LocationFilterItem.ALL);
        model.addElement(LocationFilterItem.MAIN_FORCE);
        for (PlayerBase base : getCampaign().getCampaignLocationManager().getPlayerBases()) {
            model.addElement(LocationFilterItem.forBase(base));
        }
        return model;
    }

    /** Refreshes the three location-filtered tabs when the Active Location selection changes. */
    private void refreshLocationFilteredTabs() {
        HangarTab hangarTab = getHangarTab();
        if (hangarTab != null) {
            hangarTab.refreshUnitList();
        }
        PersonnelTab personnelTab = getPersonnelTab();
        if (personnelTab != null) {
            personnelTab.refreshPersonnelList();
        }
        WarehouseTab wt = getWarehouseTab();
        if (wt != null) {
            wt.refreshPartsList();
        }
        RepairTab rt = (getRepairBayTab());
        if (rt != null) {
            rt.refreshServicedUnitList();
        }
    }

    private void refreshTempAsTechs() {
        lblTempAsTechs.setText(statusBarLabel("statusBar.lblTempAsTechs.text",
              getCampaign().getPlayerForce().getHumanResources().getTemporaryAsTechPool()));
    }

    private void refreshTempMedics() {
        lblTempMedics.setText(statusBarLabel("statusBar.lblTempMedics.text",
              getCampaign().getPlayerForce().getHumanResources().getTemporaryMedicPool()));
    }

    private void refreshTempSoldiers() {
        if (!getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_INFANTRY)) {
            lblTempSoldiers.setVisible(false);
            return;
        }
        lblTempSoldiers.setVisible(true);
        Campaign campaign = getCampaign();
        lblTempSoldiers.setText(statusBarLabel("statusBar.lblTempSoldiers.text",
              campaign.getPlayerForce().getHumanResources().getTempCrewPool(PersonnelRole.SOLDIER)));
    }

    private void refreshTempBattleArmor() {
        if (!getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_BATTLE_ARMOR)) {
            lblTempBattleArmor.setVisible(false);
            return;
        }
        lblTempBattleArmor.setVisible(true);
        Campaign campaign = getCampaign();
        lblTempBattleArmor.setText(statusBarLabel("statusBar.lblTempBattleArmor.text",
              campaign.getPlayerForce().getHumanResources().getTempCrewPool(PersonnelRole.BATTLE_ARMOUR)));
    }

    private void refreshTempVehicleCrewGround() {
        if (!getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VEHICLE_CREW_GROUND)) {
            lblTempVehicleCrewGround.setVisible(false);
            refreshVehicleCrewPanelVisibility();
            return;
        }
        lblTempVehicleCrewGround.setVisible(true);
        Campaign campaign = getCampaign();
        lblTempVehicleCrewGround.setText(statusBarLabel("statusBar.lblTempVehicleCrewGround.text",
              campaign.getPlayerForce().getHumanResources().getTempCrewPool(PersonnelRole.VEHICLE_CREW_GROUND)));
        refreshVehicleCrewPanelVisibility();
    }

    private void refreshTempVehicleCrewVTOL() {
        if (!getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VEHICLE_CREW_VTOL)) {
            lblTempVehicleCrewVTOL.setVisible(false);
            refreshVehicleCrewPanelVisibility();
            return;
        }
        lblTempVehicleCrewVTOL.setVisible(true);
        Campaign campaign = getCampaign();
        lblTempVehicleCrewVTOL.setText(statusBarLabel("statusBar.lblTempVehicleCrewVTOL.text",
              campaign.getPlayerForce().getHumanResources().getTempCrewPool(PersonnelRole.VEHICLE_CREW_VTOL)));
        refreshVehicleCrewPanelVisibility();
    }

    private void refreshTempVehicleCrewNaval() {
        if (!getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VEHICLE_CREW_NAVAL)) {
            lblTempVehicleCrewNaval.setVisible(false);
            refreshVehicleCrewPanelVisibility();
            return;
        }
        lblTempVehicleCrewNaval.setVisible(true);
        Campaign campaign = getCampaign();
        lblTempVehicleCrewNaval.setText(statusBarLabel("statusBar.lblTempVehicleCrewNaval.text",
              campaign.getPlayerForce().getHumanResources().getTempCrewPool(PersonnelRole.VEHICLE_CREW_NAVAL)));
        refreshVehicleCrewPanelVisibility();
    }

    private void refreshVehicleCrewPanelVisibility() {
        pnlVehicleCrew.setVisible(lblTempVehicleCrewGround.isVisible()
                                        || lblTempVehicleCrewVTOL.isVisible()
                                        || lblTempVehicleCrewNaval.isVisible());
    }

    private void refreshTempVesselPilot() {
        if (!getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VESSEL_PILOT)) {
            lblTempVesselPilot.setVisible(false);
            refreshVesselCrewPanelVisibility();
            return;
        }
        lblTempVesselPilot.setVisible(true);
        Campaign campaign = getCampaign();
        lblTempVesselPilot.setText(statusBarLabel("statusBar.lblTempVesselPilot.text",
              campaign.getPlayerForce().getHumanResources().getTempCrewPool(PersonnelRole.VESSEL_PILOT)));
        refreshVesselCrewPanelVisibility();
    }

    private void refreshTempVesselGunner() {
        if (!getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VESSEL_GUNNER)) {
            lblTempVesselGunner.setVisible(false);
            refreshVesselCrewPanelVisibility();
            return;
        }
        lblTempVesselGunner.setVisible(true);
        Campaign campaign = getCampaign();
        lblTempVesselGunner.setText(statusBarLabel("statusBar.lblTempVesselGunner.text",
              campaign.getPlayerForce().getHumanResources().getTempCrewPool(PersonnelRole.VESSEL_GUNNER)));
        refreshVesselCrewPanelVisibility();
    }

    private void refreshTempVesselCrew() {
        if (!getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VESSEL_CREW)) {
            lblTempVesselCrew.setVisible(false);
            refreshVesselCrewPanelVisibility();
            return;
        }
        lblTempVesselCrew.setVisible(true);
        Campaign campaign = getCampaign();
        lblTempVesselCrew.setText(statusBarLabel("statusBar.lblTempVesselCrew.text",
              campaign.getPlayerForce().getHumanResources().getTempCrewPool(PersonnelRole.VESSEL_CREW)));
        refreshVesselCrewPanelVisibility();
    }

    private void refreshVesselCrewPanelVisibility() {
        pnlVesselCrew.setVisible(lblTempVesselPilot.isVisible()
                                       || lblTempVesselGunner.isVisible()
                                       || lblTempVesselCrew.isVisible());
    }

    private void refreshPartsAvailability() {
        if (getCampaign().getCampaignOptions().get(CampaignOption.ACQUISITIONS_TYPE) == AcquisitionsType.ANY_TECH) {
            lblPartsAvailabilityRating.setText("");
        } else {
            int partsAvailability = getCampaign().findPartsAvailabilityLevel();
            lblPartsAvailabilityRating.setText(statusBarLabel("statusBar.lblPartsAvailabilityRating.text",
                  partsAvailability));
        }
    }

    /**
     * Shows the Command Generator button only while the campaign is empty: no units anywhere, including base
     * hangars, and no personnel.
     */
    private void refreshCampaignControlButtons() {
        btnCommandGenerator.setVisible(isHangarEmpty() && getPlayerPersonnel().isEmpty());
    }

    private boolean isHangarEmpty() {
        if (!getCampaign().getUnits().isEmpty()) {
            return false;
        }
        for (PlayerBase base : getCampaign().getCampaignLocationManager().getPlayerBases()) {
            if (!base.getBaseHangar().getUnits().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private Collection<Person> getPlayerPersonnel() {
        return getCampaign().getPlayerForce().getHumanResources().getPersonnel();
    }

    public int getTabIndexByName(String tabTitle) {
        int retVal = -1;
        for (int i = 0; i < tabMain.getTabCount(); i++) {
            if (tabMain.getTitleAt(i).equals(tabTitle)) {
                retVal = i;
                break;
            }
        }
        return retVal;
    }

    public void undeployUnit(Unit u) {
        Campaign campaign = getCampaign();
        int id = u.getFormationId();
        Formation f = campaign.getPlayerForce().getFormation(id);
        if (f != null) {
            undeployForce(f, false);
        }
        Scenario s = getCampaign().getScenario(u.getScenarioId());
        s.removeUnit(u.getId());
        u.undeploy();
        MekHQ.triggerEvent(new DeploymentChangedEvent(u, s));
    }

    public void undeployForce(Formation f) {
        undeployForce(f, true);
    }

    public void undeployForce(Formation f, boolean killSubs) {
        int sid = f.getScenarioId();
        Scenario scenario = getCampaign().getScenario(sid);
        if (null != scenario) {
            f.clearScenarioIds(getCampaign(), killSubs);
            scenario.removeFormation(f.getId());
            if (killSubs) {
                for (UUID uid : f.getAllUnits(false)) {
                    Unit u = getCampaign().getUnit(uid);
                    if (null != u) {
                        scenario.removeUnit(u.getId());
                        u.undeploy();
                    }
                }
            }

            // We have to clear out the parents as well.
            Formation parent = f;
            int prevId = f.getId();
            while ((parent = parent.getParentFormation()) != null) {
                if (parent.getScenarioId() == NO_ASSIGNED_SCENARIO) {
                    break;
                }
                parent.clearScenarioIds(getCampaign(), false);
                scenario.removeFormation(parent.getId());
                for (Formation sub : parent.getSubFormations()) {
                    if (sub.getId() == prevId) {
                        continue;
                    }
                    scenario.addForces(sub.getId());
                    sub.setScenarioId(scenario.getId(), getCampaign());
                }
                prevId = parent.getId();
            }
        }

        if (null != scenario) {
            MekHQ.triggerEvent(new DeploymentChangedEvent(f, scenario));
        }
    }

    // region Subscriptions

    /**
     * Handles the {@link DayEndingEvent} that is published immediately before a day ends in the campaign.
     *
     * <p>This method is subscribed to day-ending events and implements logic that can block or allow the end of the
     * day, depending on the current campaign state and conditions. If certain criteria are met (such as outstanding
     * loans, faction issues, overdue scenarios, or random retirement prompts), the event will be cancelled—preventing
     * day transition.</p>
     *
     * <ul>
     *   <li>Checks if daily nag dialogs should be shown and blocks day end if needed.</li>
     *   <li>Blocks new day progression for overdue loans, invalid faction status, or due scenarios.</li>
     *   <li>Handles the random retirement option, prompting the user and conditionally blocking end-of-day if required.</li>
     * </ul>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is wrong.</p>
     *
     * @param dayEndingEvent the event signaling the end of the day; may be canceled by this handler to halt day
     *                       progression
     */
    @Subscribe
    public void handleDayEnding(DayEndingEvent dayEndingEvent) {
        if (MekHQ.getMHQOptions().getNewDayAutomaticallyAssignUnmaintainedUnits()) {
            boolean skipReports = false;
            AutomatedTechAssignments.handleTheAutomaticAssignmentOfUnmaintainedUnits(getCampaign(), skipReports);
        }

        if (triggerDailyNags(getCampaign())) {
            dayEndingEvent.cancel();
            return;
        }

        // Compulsory New Day Blockers
        if (checkForOverdueLoans(dayEndingEvent)) {
            return;
        }

        if (checkForInvalidFaction(dayEndingEvent)) {
            return;
        }

        if (checkForDueScenarios(dayEndingEvent)) {
            return;
        }

        // Optional New Day Blocker
        if (getCampaign().getCampaignOptions().get(CampaignOption.USE_RANDOM_RETIREMENT)) {
            TurnoverPromptOutcome turnoverPrompt = getCampaign().checkTurnoverPrompt();

            switch (turnoverPrompt) {
                case NOT_PROMPTED, ADVANCE_DAY_REGARDLESS -> {
                    // Nothing blocks the new day
                }
                case EMPLOYEE_TURNOVER -> {
                    if (!showRetirementDefectionDialog()) {
                        dayEndingEvent.cancel();
                    }
                }
                case CANCEL_ADVANCE_DAY -> dayEndingEvent.cancel();
            }
        }
    }

    /**
     * Handles updates when a mission event occurs.
     *
     * <p>Refreshes the availability of parts to ensure inventory and options reflect the latest mission context.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param missionEvent the event signaling a mission change
     */
    @Subscribe
    public void handleMissionChanged(MissionEvent missionEvent) {
        refreshPartsAvailability();
    }

    /**
     * The tech on a refit whose check failed tells the commander what went wrong and how much longer it will take.
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param refitCheckFailedEvent the event naming the refit whose check failed
     */
    @Subscribe
    public void handleRefitCheckFailed(RefitCheckFailedEvent refitCheckFailedEvent) {
        Refit refit = refitCheckFailedEvent.getRefit();
        logger.debug("[RefitCheck] {}: check failed, telling the player", refit.getUnit().getName());
        new ImmersiveDialogSimple(getCampaign(), refit.getTech(), null,
              RefitBriefing.describeFailedCheck(getCampaign(), refit), null,
              RefitBriefing.describeFailedCheckRules(refit), null, false);
    }

    /**
     * Handles updates to personnel records.
     *
     * <p>If a logistics administrator has been updated, recalculates AtB parts availability, ensuring that changes
     * in roles are properly reflected in inventory calculations.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param personEvent the event containing updates related to a person in the campaign
     */
    @Subscribe
    public void handlePersonUpdate(PersonEvent personEvent) {
        // only bother recalculating AtB parts availability if a logistics admin has been changed
        // refreshPartsAvailability cuts out early with a "use AtB" check so it's not necessary here
        if (personEvent.getPerson().hasRole(PersonnelRole.ADMINISTRATOR)) {
            refreshPartsAvailability();
        }
    }

    /**
     * Checks if there are any due instances of the {@link Scenario} class. If the {@code checkScenariosDue()} method of
     * the {@link Campaign} associated with the given {@link DayEndingEvent} returns {@code true}, a dialog shows up
     * informing the user of the due scenarios, and the {@link DayEndingEvent} is canceled.
     *
     * @param dayEndingEvent the {@link DayEndingEvent} being checked.
     *
     * @return {@code true} if there are due scenarios and {@code false} otherwise.
     */
    private boolean checkForDueScenarios(DayEndingEvent dayEndingEvent) {
        if (getCampaign().checkScenariosDue()) {
            JOptionPane.showMessageDialog(null,
                  getResourceMap().getString("dialogCheckDueScenarios.text"),
                  getResourceMap().getString("dialogCheckDueScenarios.title"),
                  JOptionPane.WARNING_MESSAGE);

            dayEndingEvent.cancel();

            return true;
        }
        return false;
    }

    /**
     * Checks for overdue loan payments in the campaign and handles them by displaying a warning dialog and canceling
     * the current event if overdue payments are found.
     *
     * <p>This method queries the campaign’s finances to determine whether there are any overdue loan payments.
     * If an overdue amount is detected, it refreshes the campaign's funds, displays an immersive dialog containing both
     * in-character and out-of-character messages, and cancels the current {@link DayEndingEvent}. The method then
     * returns {@code true} to indicate that overdue payments were found and processed.</p>
     *
     * @param dayEndingEvent The {@link DayEndingEvent} representing the end-of-day event. This event will be canceled
     *                       if overdue payments are detected.
     *
     * @return {@code true} if overdue loan payments were detected and the event was canceled; {@code false} otherwise,
     *       indicating no overdue loans.
     */
    private boolean checkForOverdueLoans(DayEndingEvent dayEndingEvent) {
        Campaign campaign = getCampaign();
        Money overdueAmount = campaign.getPlayerForce().getFinances().checkOverdueLoanPayments(campaign);
        if (overdueAmount.isPositive()) {
            String inCharacterMessage = getFormattedTextAt(resourceMap.getBaseBundleName(),
                  "dialogOverdueLoans.ic",
                  campaign.getCommanderAddress());
            String outOfCharacterMessage = getFormattedTextAt(resourceMap.getBaseBundleName(),
                  "dialogOverdueLoans.ooc");

            new ImmersiveDialogSimple(campaign,
                  campaign.getPlayerForce().getHumanResources()
                        .getSeniorAdminPerson(campaign.getCampaignOptions(),
                              campaign.getPlayerForce().isClanForce(),
                              campaign.getLocalDate()),
                  null,
                  inCharacterMessage,
                  null,
                  outOfCharacterMessage,
                  null,
                  false);

            dayEndingEvent.cancel();

            return true;
        }
        return false;
    }

    /**
     * Checks whether the player’s current faction in the campaign is invalid for the current date, and if so, displays
     * a warning dialog and cancels the current event.
     *
     * <p>This method retrieves the campaign's current date and faction, then verifies if the faction
     * is valid using the {@link Faction#validIn(LocalDate)} method. If the faction is invalid, both an in-character and
     * an out-of-character message are displayed using an {@link ImmersiveDialogSimple} dialog. The event is
     * subsequently canceled, and the method returns {@code true} to indicate that an invalid faction was detected.</p>
     *
     * @param dayEndingEvent The {@link DayEndingEvent} instance that represents the end-of-day event. This event will
     *                       be canceled if an invalid faction is found.
     *
     * @return {@code true} if the faction was found to be invalid and the event was canceled; {@code false} otherwise.
     */
    private boolean checkForInvalidFaction(DayEndingEvent dayEndingEvent) {
        Campaign campaign = getCampaign();
        Faction campaignFaction = campaign.getPlayerForce().getFaction();
        LocalDate currentDate = campaign.getLocalDate();

        if (!campaignFaction.validIn(currentDate)) {
            String inCharacterMessage = getFormattedTextAt(resourceMap.getBaseBundleName(),
                  "dialogInvalidFaction.ic",
                  campaign.getCommanderAddress());
            String outOfCharacterMessage = getFormattedTextAt(resourceMap.getBaseBundleName(),
                  "dialogInvalidFaction.ooc");

            new ImmersiveDialogSimple(campaign,
                  campaign.getPlayerForce().getHumanResources()
                        .getSeniorAdminPerson(campaign.getCampaignOptions(),
                              campaign.getPlayerForce().isClanForce(),
                              campaign.getLocalDate()),
                  null,
                  inCharacterMessage,
                  null,
                  outOfCharacterMessage,
                  null,
                  false);

            dayEndingEvent.cancel();

            return true;
        }

        return false;
    }

    /**
     * Hides the Company Generator button as soon as the campaign gains units or personnel, which the generator
     * reports by firing this event when it completes.
     *
     * @param organizationChangedEvent the event
     */
    @Subscribe
    public void handleOrganizationChanged(OrganizationChangedEvent organizationChangedEvent) {
        refreshCampaignControlButtons();
    }

    /**
     * Rebuilds the Active Location dropdown when the set of player bases changes, so a newly added (or removed) base
     * appears in the location filter picker without waiting for the next new day.
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param locationEvent the event signalling that a tracked location (player base) was added or removed
     */
    @Subscribe
    public void handleLocationSetChanged(LocationEvent locationEvent) {
        refreshActiveLocation();
    }

    /**
     * Handles the transition to a new day in the campaign.
     *
     * <p>Refreshes the calendar, location, funds, parts availability, and all relevant UI tabs to ensure the user
     * interface and data are up to date at the beginning of a new day.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param newDayEvent the event signalling that a new day has started
     */
    @Subscribe
    public void handleNewDay(NewDayEvent newDayEvent) {
        refreshWindowTitle();
        refreshCampaignControlButtons();
        refreshPartsAvailability();
        refreshMarketButtonLabels();

        if (isDayAdvanceBatchInProgress) {
            // The Command Center still refreshes every day: it collects the report lines added after its own new
            // day handler ran, and the advance days dialog would otherwise show those lines twice.
            commandCenterTab.refreshAll();
            return;
        }
        refreshAllTabs();
    }

    /**
     * Starts a run of days advanced together, such as from the advance days dialog. Until
     * {@link #endDayAdvanceBatch()} is called, each new day refreshes only the Command Center tab rather than every
     * tab, because the days in between are never shown. The caller must refresh every tab once the run ends.
     */
    public void beginDayAdvanceBatch() {
        logger.debug("[AdvanceDays] Deferring tab refreshes until the advance ends");
        isDayAdvanceBatchInProgress = true;
    }

    /**
     * Ends a run started with {@link #beginDayAdvanceBatch()}, so each new day refreshes every tab again.
     */
    public void endDayAdvanceBatch() {
        logger.debug("[AdvanceDays] Advance ended, tab refreshes resume");
        isDayAdvanceBatchInProgress = false;
    }

    /**
     * Processes changes in campaign options.
     *
     * <p>Updates the visibility and availability of UI tabs and menu items based on the new campaign settings.
     * Also triggers a refresh of all tabs and schedules updates for funds and parts availability.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param optionsChangedEvent the event containing the updated options
     */
    @Subscribe
    public void handle(final OptionsChangedEvent optionsChangedEvent) {
        if (!getCampaign().getCampaignOptions().isUseStratCon() && getStratConTab().isPresent()) {
            deactivateTab(stratConTab);
        } else if (getCampaign().getCampaignOptions().isUseStratCon() && getStratConTab().isEmpty()) {
            activateTab(stratConTab);
        }

        // Update blob crew label visibility
        refreshTempSoldiers();
        refreshTempBattleArmor();
        refreshTempVehicleCrewGround();
        refreshTempVehicleCrewVTOL();
        refreshTempVehicleCrewNaval();
        refreshTempVesselPilot();
        refreshTempVesselGunner();
        refreshTempVesselCrew();

        refreshAllTabs();
        refreshPartsAvailability();

        boolean isMaplessMode = getCampaign().getCampaignOptions().isUseStratConMaplessMode();
        int stratConTabIndex = tabMain.indexOfTab(MHQTabType.STRAT_CON.toString());

        if (stratConTabIndex != -1) {
            tabMain.setEnabledAt(stratConTabIndex, !isMaplessMode);
        }
    }

    /**
     * Handles updates to campaign state following a transaction event.
     *
     * <p>Schedules an update to the funds and refreshes parts availability to reflect the new state after
     * a transaction has occurred.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param transactionEvent the event signaling the completion of a transaction
     */
    @Subscribe
    public void handle(TransactionEvent transactionEvent) {
        refreshPartsAvailability();
    }

    /**
     * Handles changes in campaign funds due to a loan event.
     *
     * <p>Schedules a funds update and refreshes parts availability after a loan transaction is processed.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param loanEvent the event representing a loan-related action
     */
    @Subscribe
    public void handle(LoanEvent loanEvent) {
        refreshPartsAvailability();
    }

    /**
     * Handles updates when the pool of available AsTechs changes.
     *
     * <p>Refreshes the temporary AsTech pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param asTechPoolChangedEvent the event indicating a change in the AsTech pool
     */
    @Subscribe
    public void handle(AsTechPoolChangedEvent asTechPoolChangedEvent) {
        refreshTempAsTechs();
    }

    /**
     * Handles updates when the pool of available medics changes.
     *
     * <p>Refreshes the temporary medic pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param medicPoolChangedEvent the event indicating a change in the medic pool
     */
    @Subscribe
    public void handle(MedicPoolChangedEvent medicPoolChangedEvent) {
        refreshTempMedics();
    }

    /**
     * Handles updates when the pool of available soldiers changes.
     *
     * <p>Refreshes the temporary soldier pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param soldierPoolChangedEvent the event indicating a change in the soldier pool
     */
    @Subscribe
    public void handle(SoldierPoolChangedEvent soldierPoolChangedEvent) {
        refreshTempSoldiers();
    }

    /**
     * Handles updates when the pool of available battle armor personnel changes.
     *
     * <p>Refreshes the temporary battle armor pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param battleArmorPoolChangedEvent the event indicating a change in the battle armor pool
     */
    @Subscribe
    public void handle(BattleArmorPoolChangedEvent battleArmorPoolChangedEvent) {
        refreshTempBattleArmor();
    }

    /**
     * Handles updates when the pool of available ground vehicle crew changes.
     *
     * <p>Refreshes the temporary ground vehicle crew pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param vehicleCrewGroundPoolChangedEvent the event indicating a change in the vehicle crew ground pool
     */
    @Subscribe
    public void handle(VehicleCrewGroundPoolChangedEvent vehicleCrewGroundPoolChangedEvent) {
        refreshTempVehicleCrewGround();
    }

    /**
     * Handles updates when the pool of available VTOL crew changes.
     *
     * <p>Refreshes the temporary VTOL crew pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param vehicleCrewVTOLPoolChangedEvent the event indicating a change in the vehicle crew VTOL pool
     */
    @Subscribe
    public void handle(VehicleCrewVTOLPoolChangedEvent vehicleCrewVTOLPoolChangedEvent) {
        refreshTempVehicleCrewVTOL();
    }

    /**
     * Handles updates when the pool of available naval vehicle crew changes.
     *
     * <p>Refreshes the temporary naval vehicle crew pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param vehicleCrewNavalPoolChangedEvent the event indicating a change in the vehicle crew naval pool
     */
    @Subscribe
    public void handle(VehicleCrewNavalPoolChangedEvent vehicleCrewNavalPoolChangedEvent) {
        refreshTempVehicleCrewNaval();
    }

    /**
     * Handles updates when the pool of available vessel pilots changes.
     *
     * <p>Refreshes the temporary vessel pilot pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param vesselPilotPoolChangedEvent the event indicating a change in the vessel pilot pool
     */
    @Subscribe
    public void handle(VesselPilotPoolChangedEvent vesselPilotPoolChangedEvent) {
        refreshTempVesselPilot();
    }

    /**
     * Handles updates when the pool of available vessel gunners changes.
     *
     * <p>Refreshes the temporary vessel gunner pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param vesselGunnerPoolChangedEvent the event indicating a change in the vessel gunner pool
     */
    @Subscribe
    public void handle(VesselGunnerPoolChangedEvent vesselGunnerPoolChangedEvent) {
        refreshTempVesselGunner();
    }

    /**
     * Handles updates when the pool of available vessel crew changes.
     *
     * <p>Refreshes the temporary vessel crew pool, updating the related UI and game state.</p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param vesselCrewPoolChangedEvent the event indicating a change in the vessel crew pool
     */
    @Subscribe
    public void handle(VesselCrewPoolChangedEvent vesselCrewPoolChangedEvent) {
        refreshTempVesselCrew();
    }

    /**
     * Handles changes to general application options.
     *
     * <p>
     * Updates the visibility of the company generator menu item according to the new option settings. Ensures that GUI
     * scale changes are applied.
     * </p>
     *
     * <p><b>Important:</b> This method is not directly evoked, so IDEA will tell you it has no uses. IDEA is
     * wrong.</p>
     *
     * @param mhqOptionsChangedEvent the event containing the updated general options
     */
    @Subscribe
    public void handle(final MHQOptionsChangedEvent mhqOptionsChangedEvent) {
        refreshGuiScale();
        applyTabLockOptions();
    }
    // endregion Subscriptions
}
