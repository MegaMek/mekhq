/*
 * Copyright (C) 2024-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.gui.campaignOptions.contents;

import static megamek.client.ui.WrapLayout.wordWrap;
import static megamek.client.ui.util.FlatLafStyleBuilder.setFontScaling;
import static megamek.common.options.OptionsConstants.ALLOWED_YEAR;
import static mekhq.campaign.universe.Faction.MERCENARY_FACTION_CODE;
import static mekhq.campaign.universe.Faction.TORTUGA_DOMINIONS_FACTION_CODE;
import static mekhq.gui.campaignOptions.CampaignOptionsUtilities.campaignOptionsLegendEntries;
import static mekhq.gui.campaignOptions.CampaignOptionsUtilities.formatBadges;
import static mekhq.gui.campaignOptions.CampaignOptionsUtilities.getCampaignOptionsResourceBundle;
import static mekhq.gui.campaignOptions.CampaignOptionsUtilities.getMetadata;
import static mekhq.gui.campaignOptions.CampaignOptionsUtilities.processWrapSize;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.time.LocalDate;
import java.util.List;
import javax.swing.*;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.client.ui.comboBoxes.MMComboBox;
import megamek.client.ui.dialogs.iconChooser.CamoChooserDialog;
import megamek.client.ui.settings.SettingsFormPanel;
import megamek.client.ui.settings.SettingsIconLegend;
import megamek.client.ui.settings.SettingsIntroPanel;
import megamek.client.ui.util.UIUtil;
import megamek.codeUtilities.ObjectUtility;
import megamek.common.icons.Camouflage;
import megamek.common.util.DateUtilities;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.icons.StandardFormationIcon;
import mekhq.campaign.personnel.backgrounds.BackgroundsController;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.StartingLocationChoice;
import mekhq.campaign.universe.enums.StartingLocationMode;
import mekhq.gui.baseComponents.AbstractMHQTabbedPane;
import mekhq.gui.campaignOptions.CampaignOptionsDialog.CampaignOptionsDialogMode;
import mekhq.gui.campaignOptions.CampaignOptionsMetadata;
import mekhq.gui.campaignOptions.components.CampaignOptionsCheckBox;
import mekhq.gui.campaignOptions.components.CampaignOptionsLabel;
import mekhq.gui.campaignOptions.components.CampaignOptionsPagePanel;
import mekhq.gui.campaignOptions.components.CampaignOptionsTextField;
import mekhq.gui.dialog.DateChooser;
import mekhq.gui.dialog.iconDialogs.UnitIconDialog;
import mekhq.gui.displayWrappers.FactionDisplay;

/**
 * Represents a page within the campaign options UI that allows the user to configure general campaign settings. This
 * includes options for:
 * <ul>
 *     <li>Configuring the campaign name</li>
 *     <li>Setting the faction and faction-related options</li>
 *     <li>Adjusting reputation and manual unit rating modifiers</li>
 *     <li>Specifying the campaign start date</li>
 *     <li>Choosing a camouflage pattern and unit icon</li>
 * </ul>
 * <p>
 * This class extends the user interface features provided by {@link AbstractMHQTabbedPane}.
 */
public class GeneralPage {
    // Intentional exception to the shared SettingsFormPanel default widths: the landing page uses a narrow
    // label column and a wide control column to fit the faction and date pickers.
    private static final int FORM_LABEL_COLUMN_WIDTH = 150;
    private static final int FORM_CONTROL_COLUMN_WIDTH = 360;
    private static final int GENERAL_HEADER_IMAGE_SIZE = 200;
    private static final int BASIC_FIELD_WIDTH = 270;
    private static final int FURTHER_READING_TEXT_WIDTH = 700;

    private static final LocalDate RANDOM_DATE_EARLIEST = LocalDate.of(2775, 1, 1);
    private static final LocalDate RANDOM_DATE_LATEST = LocalDate.of(3151, 1, 1);
    private static final String HTML_OPEN_TAG = "<html>";
    private static final String HTML_CLOSE_TAG = "</html>";

    private final JFrame frame;
    private final Campaign campaign;
    private final CampaignOptionsDialogMode mode;

    private JLabel lblName;
    private JTextField txtName;
    private JButton btnNameGenerator;
    private JLabel lblFaction;
    private MMComboBox<FactionDisplay> comboFaction;
    private JButton btnRandomFaction;
    private JLabel lblDate;
    private JButton btnDate;
    private JButton btnRandomDate;
    private LocalDate date;
    private JLabel lblCamo;
    private JButton btnCamo;
    private Camouflage camouflage;
    private JLabel lblIcon;
    private JButton btnIcon;
    private StandardFormationIcon unitIcon;

    private JLabel lblStartingLocation;
    private MMComboBox<StartingLocationMode> comboStartingLocation;
    private JLabel lblStartingLocationFaction;
    private MMComboBox<FactionDisplay> comboStartingLocationFaction;
    private JComponent startingLocationControl;
    private JComponent startingLocationFactionControl;
    private JLabel lblStartingWorld;
    private MMComboBox<String> comboStartingWorld;
    private JComponent startingWorldControl;
    private JCheckBox chkIncludeDeepPeriphery;

    /**
     * Constructs a new instance of the {@code GeneralPage} using the provided {@link Campaign} and {@link JFrame}.
     *
     * @param campaign The {@link Campaign} associated with this page, which contains the core game data.
     * @param frame    The parent {@link JFrame} used to display this page.
     * @param mode     The {@link CampaignOptionsDialogMode} enum determining what state caused the dialog to be
     *                 triggered.
     */
    public GeneralPage(@Nonnull Campaign campaign, JFrame frame, CampaignOptionsDialogMode mode) {
        // region Variable Declarations
        this.frame = frame;
        this.campaign = campaign;
        this.date = campaign.getLocalDate();
        this.camouflage = campaign.getPlayerForce().getCamouflage();
        this.unitIcon = campaign.getPlayerForce().getUnitIcon();
        this.mode = mode;

        initialize();
    }

    /**
     * @return the currently selected date
     */
    public @Nonnull LocalDate getDate() {
        return date;
    }

    /**
     * Retrieves the currently selected faction.
     *
     * <p>If no faction is selected, the method defaults to returning the "MERC" faction.</p>
     *
     * @return the {@link Faction} object representing the selected faction, or the "MERC" faction if no selection is
     *       made.
     */
    public Faction getFaction() {
        if (comboFaction.getSelectedItem() == null) {
            return Factions.getInstance().getFaction("MERC");
        } else {
            return comboFaction.getSelectedItem().getFaction();
        }
    }

    /**
     * Creates the UI components displayed in the general page.
     * <p>
     * The general page includes various configurable fields and panels:
     * </p>
     * <ul>
     *     <li>An editable text field for setting the campaign name</li>
     *     <li>A dropdown for selecting the campaign's faction</li>
     *     <li>Controls for managing reputation and manual rating modifiers</li>
     *     <li>Date selection associated with the campaign</li>
     *     <li>Buttons for choosing camouflage and unit icons</li>
     * </ul>
     *
     * @return A {@link JPanel} containing the general page content.
     */
    public @Nonnull JPanel createGeneralPage() {
        // Campaign name
        lblName = new CampaignOptionsLabel("Name");
        txtName = new CampaignOptionsTextField("Name");
        txtName.setColumns(24);

        // Generate new random campaign name
        btnNameGenerator = createButton("NameGenerator");
        btnNameGenerator.addActionListener(event -> {
            String generatedName = BackgroundsController.randomMercenaryCompanyNameGenerator(campaign.getPlayerForce()
                                                                                                   .getHumanResources()
                                                                                                   .getCommander(
                                                                                                         campaign.getCampaignOptions(),
                                                                                                         campaign.getPlayerForce().isClanForce(),
                                                                                                         campaign.getLocalDate()));
            txtName.setText(generatedName);
        });

        // Campaign faction
        lblFaction = new CampaignOptionsLabel("Faction");
        comboFaction.setSelectedItem(new FactionDisplay(campaign.getPlayerForce().getFaction(), campaign.getLocalDate()));
        comboFaction.setToolTipText(wordWrap(getTextAt(getCampaignOptionsResourceBundle(), "lblFaction.tooltip")));

        // Randomize faction
        btnRandomFaction = createButton("RandomFaction", getMetadata(new Version("0.50.07")));
        btnRandomFaction.addActionListener(event -> {
            FactionDisplay randomFaction = pickRandomFaction();
            if (randomFaction != null) {
                comboFaction.setSelectedItem(randomFaction);
            }
        });

        // Date
        lblDate = new CampaignOptionsLabel("Date");
        btnDate = createButton("Date");
        btnDate.setText(MekHQ.getMHQOptions().getDisplayFormattedDate(date));
        btnDate.addActionListener(this::btnDateActionPerformed);

        // Randomize starting date
        btnRandomDate = createButton("RandomDate", getMetadata(new Version("0.50.07")));
        btnRandomDate.addActionListener(event -> {
            LocalDate randomDate = DateUtilities.getRandomDateBetween(RANDOM_DATE_EARLIEST, RANDOM_DATE_LATEST);
            setDate(randomDate);
        });

        if (mode != CampaignOptionsDialogMode.STARTUP && mode != CampaignOptionsDialogMode.STARTUP_ABRIDGED) {
            lblDate.setEnabled(false);
            btnDate.setEnabled(false);
            btnRandomDate.setEnabled(false);
        }

        // Starting location
        lblStartingLocation = new CampaignOptionsLabel("StartingLocation",
              getMetadata(new Version("0.51.01.1")));
        lblStartingLocationFaction = new CampaignOptionsLabel("StartingLocationFaction",
              getMetadata(new Version("0.51.01.1")));
        lblStartingWorld = new CampaignOptionsLabel("StartingWorld",
              getMetadata(new Version("0.51.01.1")));
        comboStartingLocation.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                  boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof StartingLocationMode locationMode) {
                    setText(getStartingLocationModeLabel(locationMode));
                }
                return this;
            }
        });
        startingLocationControl = createInlineControls(createFixedWidthControl(comboStartingLocation));
        startingLocationFactionControl = createInlineControls(createFixedWidthControl(comboStartingLocationFaction));
        startingWorldControl = createInlineControls(createFixedWidthControl(comboStartingWorld));

        // Keep the starting-location controls in sync with the selected faction and mode
        comboFaction.addActionListener(evt -> updateStartingLocationVisibility());
        comboStartingLocation.addActionListener(evt -> updateStartingLocationVisibility());

        // Camouflage
        lblCamo = new CampaignOptionsLabel("Camo");
        btnCamo.setName("btnCamo");
        btnCamo.addActionListener(this::btnCamoActionPerformed);
        btnCamo.setIcon(camouflage.getImageIcon(UIUtil.scaleForGUI(75)));

        // Unit icon
        lblIcon = new CampaignOptionsLabel("Icon");
        btnIcon.setName("btnIcon");
        btnIcon.addActionListener(this::btnIconActionPerformed);
        btnIcon.setIcon(unitIcon.getImageIcon(UIUtil.scaleForGUI(75)));

        updateStartingLocationVisibility();

        // This landing page always starts expanded, regardless of the client preference.
        return CampaignOptionsPagePanel.builder("GeneralPage", "General", "data/images/misc/MekHQ.png")
              .headerImageSize(GENERAL_HEADER_IMAGE_SIZE)
              .tintHeaderImage(false)
              .showDetailsPanel(false)
              .sectionsExpandedByDefault(true)
              .quote("generalPanel")
              .introComponent(new SettingsIconLegend(campaignOptionsLegendEntries()))
              .section("lblGeneralCampaignBasicsPanel.text",
                    "lblGeneralCampaignBasicsPanel.summary",
                    createCampaignBasicsPanel())
              .section("lblGeneralIdentityArtworkPanel.text",
                    "lblGeneralIdentityArtworkPanel.summary",
                    createIdentityArtworkPanel())
              .section("lblFurtherReadingPanel.text",
                    "lblFurtherReadingPanel.summary",
                    createFurtherReadingPanel())
              .build();
    }

    private @Nonnull JPanel createCampaignBasicsPanel() {
        SettingsFormPanel panel = new SettingsFormPanel("GeneralCampaignBasicsPanel",
              FORM_LABEL_COLUMN_WIDTH,
              FORM_CONTROL_COLUMN_WIDTH);
        panel.addRow(lblDate, createInlineControls(btnDate, btnRandomDate));
        panel.addRow(lblName, createInlineControls(createFixedWidthControl(txtName), btnNameGenerator));
        panel.addRow(lblFaction,
              createInlineControls(createFixedWidthControl(comboFaction), btnRandomFaction));
        panel.addRow(lblStartingLocation, startingLocationControl);
        panel.addRow(lblStartingLocationFaction, startingLocationFactionControl);
        panel.addRow(lblStartingWorld, startingWorldControl);
        panel.addFullWidthComponent(chkIncludeDeepPeriphery);
        return panel;
    }

    private JButton createButton(String name) {
        return createButton(name, null);
    }

    private JButton createButton(String name, @Nullable CampaignOptionsMetadata metadata) {
        JButton button = new JButton(getTextAt(getCampaignOptionsResourceBundle(), "lbl" + name + ".text")
              + formatBadges(metadata));
        String tooltipText = getTextAt(getCampaignOptionsResourceBundle(), "lbl" + name + ".tooltip");
        if (!tooltipText.isEmpty()) {
            button.setToolTipText(wordWrap(tooltipText, processWrapSize(null)));
        }
        button.setName("btn" + name);
        setFontScaling(button, false, 1);
        return button;
    }

    private void setControlWidth(JComponent component, int width) {
        Dimension preferredSize = component.getPreferredSize();
        Dimension adjustedSize = new Dimension(UIUtil.scaleForGUI(width), preferredSize.height);
        component.setPreferredSize(adjustedSize);
        component.setMinimumSize(adjustedSize);
        component.setMaximumSize(adjustedSize);
    }

    private JComponent createFixedWidthControl(JComponent component) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        panel.add(component, BorderLayout.CENTER);
        setControlWidth(panel, BASIC_FIELD_WIDTH);
        return panel;
    }

    private @Nonnull JPanel createIdentityArtworkPanel() {
        SettingsFormPanel panel = new SettingsFormPanel("GeneralIdentityArtworkPanel",
              FORM_LABEL_COLUMN_WIDTH,
              UIUtil.scaleForGUI(120));
        panel.addRow(lblIcon, createInlineControls(btnIcon));
        panel.addRow(lblCamo, createInlineControls(btnCamo));
        return panel;
    }

    private JPanel createInlineControls(JComponent... components) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, UIUtil.scaleForGUI(5), 0));
        panel.setOpaque(false);

        for (JComponent component : components) {
            panel.add(component);
        }

        return panel;
    }

    /**
     * Initializes the UI components used throughout the general page.
     * <p>
     * This method sets up the components for all editable campaign settings, including:
     * <p>
     * <li>Labels, text fields, dropdowns, and buttons for campaign settings</li>
     * <li>Default values fetched from the campaign instance</li>
     * </p>
     */
    private void initialize() {
        lblName = new JLabel();
        txtName = new JTextField();

        btnNameGenerator = new JButton();

        lblFaction = new JLabel();
        comboFaction = new MMComboBox<>("comboFaction", buildFactionDisplayOptions());
        btnRandomFaction = new JButton();

        lblDate = new JLabel();
        btnDate = new JButton();
        btnRandomDate = new JButton();

        lblCamo = new JLabel();
        btnCamo = new JButton() {
            @Override
            public Dimension getPreferredSize() {
                return UIUtil.scaleForGUI(100, 100);
            }
        };

        lblIcon = new JLabel();
        btnIcon = new JButton() {
            @Override
            public Dimension getPreferredSize() {
                return UIUtil.scaleForGUI(100, 100);
            }
        };

        lblStartingLocation = new JLabel();
        comboStartingLocation = new MMComboBox<>("comboStartingLocation",
              new StartingLocationMode[] { StartingLocationMode.RANDOM,
                                           StartingLocationMode.RANDOM_GREAT_HOUSE,
                                           StartingLocationMode.RANDOM_PERIPHERY,
                                           StartingLocationMode.MERCENARY_CAPITAL,
                                           StartingLocationMode.SPECIFIC_FACTION });
        lblStartingLocationFaction = new JLabel();
        comboStartingLocationFaction = new MMComboBox<>("comboStartingLocationFaction",
              buildStartingLocationFactionModel(date));
        lblStartingWorld = new JLabel();
        // Faction Capital first (the default), then Random Hiring Hall
        comboStartingWorld = new MMComboBox<>("comboStartingWorld",
              new String[] { getTextAt(getCampaignOptionsResourceBundle(), "startingWorld.factionCapital"),
                             getTextAt(getCampaignOptionsResourceBundle(), "startingWorld.randomHiringHall") });
        chkIncludeDeepPeriphery = new CampaignOptionsCheckBox("IncludeDeepPeriphery",
              getMetadata(new Version("0.51.01.1")));
    }

    /**
     * Builds a {@link DefaultComboBoxModel} containing faction options based on the current campaign data. These
     * options allow users to choose valid factions appropriate to the campaign's start date.
     *
     * @return A {@link DefaultComboBoxModel} populated with available {@link FactionDisplay} options.
     */
    private DefaultComboBoxModel<FactionDisplay> buildFactionDisplayOptions() {
        List<FactionDisplay> factionOptions = FactionDisplay.getSortedValidFactionDisplays(
              Factions.getInstance().getChoosableFactions(), date);
        return new DefaultComboBoxModel<>(factionOptions.toArray(FactionDisplay[]::new));
    }

    /**
     * Picks and returns a random {@link FactionDisplay} from the available faction display options.
     *
     * <p>This method builds a {@link DefaultComboBoxModel} of faction options using
     * {@link #buildFactionDisplayOptions()}. If the model contains any options, a random index is selected and the
     * corresponding {@link FactionDisplay} is returned. If no options are available, this method returns
     * {@code null}.</p>
     *
     * @return a randomly selected {@link FactionDisplay}, or {@code null} if no factions are available
     *
     * @author Illiani
     * @since 0.50.07
     */
    private @Nullable FactionDisplay pickRandomFaction() {
        List<FactionDisplay> factionOptions = FactionDisplay.getSortedValidFactionDisplays(
              Factions.getInstance().getChoosableFactions(), date);
        return ObjectUtility.getRandomItem(factionOptions);
    }

    /**
     * Handles the "Date" button action, which triggers a date selection via a {@link DateChooser} dialog. If the user
     * confirms their date choice, it updates the campaign's start date accordingly.
     *
     * @param actionEvent The {@link ActionEvent} triggered by the "Date" button.
     */
    private void btnDateActionPerformed(ActionEvent actionEvent) {
        // show the date chooser
        DateChooser dateChooser = new DateChooser(frame, date);
        // user can either choose a date or cancel by closing
        if (dateChooser.showDateChooser() == DateChooser.OK_OPTION) {
            setDate(dateChooser.getDate());
        }
    }

    /**
     * Updates the campaign start date and refreshes the dependent UI components based on the changes.
     *
     * @param date The selected {@link LocalDate} to set as the campaign start date. Can be null.
     */
    private void setDate(final @Nullable LocalDate date) {
        if (date == null) {
            return;
        }

        this.date = date;
        btnDate.setText(MekHQ.getMHQOptions().getDisplayFormattedDate(date));
        btnDate.revalidate();
        btnDate.repaint();

        final FactionDisplay factionDisplay = comboFaction.getSelectedItem();
        comboFaction.setModel(buildFactionDisplayOptions());
        if (factionDisplay != null) {
            comboFaction.setSelectedItem(factionDisplay);
        }

        if (comboStartingLocationFaction != null) {
            final FactionDisplay startingFactionDisplay = comboStartingLocationFaction.getSelectedItem();
            comboStartingLocationFaction.setModel(buildStartingLocationFactionModel(date));
            if (startingFactionDisplay != null) {
                comboStartingLocationFaction.setSelectedItem(startingFactionDisplay);
            }
        }

        // The mercenary capital can move over time, so refresh its label for the new date
        if (comboStartingLocation != null) {
            comboStartingLocation.repaint();
        }
    }

    /**
     * Handles the "Camouflage" button action, which opens a {@link CamoChooserDialog}. If the user confirms their
     * camouflage selection, it updates the button icon to display the chosen camouflage.
     *
     * @param actionEvent The {@link ActionEvent} triggered by the "Camouflage" button.
     */
    private void btnCamoActionPerformed(ActionEvent actionEvent) {
        CamoChooserDialog camoChooserDialog = new CamoChooserDialog(frame, camouflage);
        if (camoChooserDialog.showDialog().isConfirmed()) {
            camouflage = camoChooserDialog.getSelectedItem();
            btnCamo.setIcon(camouflage.getImageIcon(UIUtil.scaleForGUI(75)));
        }
    }

    /**
     * Handles the "Unit Icon" button action, which opens a {@link UnitIconDialog}. If the user selects a new unit icon
     * and confirms, this method updates the button icon to reflect the selection.
     *
     * @param actionEvent The {@link ActionEvent} triggered by the "Unit Icon" button.
     */
    private void btnIconActionPerformed(ActionEvent actionEvent) {
        final UnitIconDialog unitIconDialog = new UnitIconDialog(frame, unitIcon);
        if (unitIconDialog.showDialog().isConfirmed() && (unitIconDialog.getSelectedItem() != null)) {
            unitIcon = unitIconDialog.getSelectedItem();
            btnIcon.setIcon(unitIcon.getImageIcon(UIUtil.scaleForGUI(75)));
        }
    }

    /**
     * Creates a "Further Reading" panel that provides links or additional details to guide users in understanding the
     * campaign options.
     *
     * @return A {@link JPanel} containing additional informational components.
     */
    private @Nonnull JPanel createFurtherReadingPanel() {
        return new SettingsIntroPanel("FurtherReadingPanel",
              getFurtherReadingText(),
              UIUtil.scaleForGUI(FURTHER_READING_TEXT_WIDTH));
    }

    private String getFurtherReadingText() {
        String text = getTextAt(getCampaignOptionsResourceBundle(), "lblFurtherReading.text");
        if (text.startsWith(HTML_OPEN_TAG) && text.endsWith(HTML_CLOSE_TAG)) {
            return text.substring(HTML_OPEN_TAG.length(), text.length() - HTML_CLOSE_TAG.length());
        }
        return text;
    }

    /**
     * Loads the values from the current campaign's {@link CampaignOptions} and updates the user interface components.
     * <p>
     * This is a convenience method that uses the default campaign options, default date, and default faction to
     * populate the relevant data fields in the user interface. It essentially delegates the work to the overloaded
     * method {@link #loadValuesFromCampaignOptions(LocalDate, Faction)} with all parameters set to {@code null}.
     */
    public void loadValuesFromCampaignOptions() {
        loadValuesFromCampaignOptions(null, null);
    }

    /**
     * Loads values from the specified {@link CampaignOptions}, date, and faction into the user interface components.
     * <p>
     * This method updates the UI fields (e.g., text fields, combo boxes, and buttons) with the corresponding values
     * from the provided options or defaults to the current campaign's settings if no presets are provided.
     * <p>
     * Specific actions include:
     * <ul>
     *     <li>Setting the campaign name and faction in the respective fields.</li>
     *     <li>Updating the unit rating method and manual unit rating modifier based on the campaign
     *     options.</li>
     *     <li>Synchronizing the date to the UI, accounting for a preset date if provided.</li>
     *     <li>Setting the camouflage pattern and unit icon to align with the campaign's default or
     *     custom configuration.</li>
     *     <li>Performing required UI updates (e.g., repainting date labels).</li>
     * </ul>
     * <p>
     *  @param presetDate            Optional {@link LocalDate} to be used as the active date. If {@code null}, the
     *                              campaign's current date is used.
     *
     * @param presetFaction Optional {@link Faction} to be used in the faction selection field. If {@code null}, the
     *                      campaign's default faction is used.
     */
    public void loadValuesFromCampaignOptions(@Nullable LocalDate presetDate, @Nullable Faction presetFaction) {
        txtName.setText(campaign.getPlayerForce().getName());

        setDate((presetDate != null) ? presetDate : campaign.getLocalDate());

        comboFaction.setSelectedItem(new FactionDisplay(campaign.getPlayerForce().getFaction(), date));
        if (presetFaction != null) {
            comboFaction.setSelectedItem(new FactionDisplay(presetFaction, date));
        }

        camouflage = campaign.getPlayerForce().getCamouflage();
        unitIcon = campaign.getPlayerForce().getUnitIcon();
    }

    /**
     * Applies the updated campaign options from the general page's UI components to the {@link Campaign}. This method
     * ensures that any changes made in the UI are reflected in the campaign's settings.
     *
     * @param isStartUp    A boolean indicating if the campaign is in a startup state.
     * @param isSaveAction A boolean indicating if this is a save action.
     */
    public void applyCampaignOptionsToCampaign(boolean isStartUp, boolean isSaveAction) {
        // First, we apply any updates to the campaign
        if (!isSaveAction) {
            String s = txtName.getText();
            campaign.getPlayerForce().setName(s);

            if (isStartUp) {
                campaign.getPlayerForce().getFormations().setName(campaign.getPlayerForce().getName());
                campaign.setLocalDate(date);
            }

            if ((campaign.getCampaignStartDate() == null) ||
                      (campaign.getCampaignStartDate().isAfter(campaign.getLocalDate()))) {
                campaign.setCampaignStartDate(date);
            }
            // Ensure that the MegaMek year GameOption matches the campaign year
            campaign.getGameOptions().getOption(ALLOWED_YEAR).setValue(campaign.getGameYear());

            // Null state handled during validation
            FactionDisplay newFaction = comboFaction.getSelectedItem();
            if (newFaction != null) {
                final Faction faction = newFaction.getFaction();
                campaign.getPlayerForce().setFaction(faction);
            }

            campaign.getPlayerForce().setCamouflage(camouflage);
            campaign.getPlayerForce().setUnitIcon(unitIcon);

            if (isStartUp) {
                // Resolve and set the starting system from the starting-location controls
                campaign.setStartingSystem(campaign.getNewCampaignStartingPlanet(buildStartingLocationChoice()));
            }
        }
    }

    /**
     * Returns the localized label for a starting-location mode. The mercenary-capital option is relabelled as the
     * pirate haven for pirate campaigns.
     *
     * @param locationMode the mode to label
     *
     * @return the localized label
     */
    private String getStartingLocationModeLabel(StartingLocationMode locationMode) {
        if (locationMode == StartingLocationMode.MERCENARY_CAPITAL) {
            boolean isPirate = getFaction().isPirate();
            String modeLabel = isPirate
                                     ? getTextAt(getCampaignOptionsResourceBundle(),
                                           "lblStartingLocationMode.MERCENARY_CAPITAL.pirate.text")
                                     : getTextAt(getCampaignOptionsResourceBundle(),
                                           "lblStartingLocationMode.MERCENARY_CAPITAL.text");
            String capitalName = getMercenaryCapitalName(isPirate);
            if (capitalName == null) {
                return modeLabel;
            }
            return getFormattedTextAt(getCampaignOptionsResourceBundle(),
                  "lblStartingLocationMode.withCapital.text", modeLabel, capitalName);
        }
        return getTextAt(getCampaignOptionsResourceBundle(),
                "lblStartingLocationMode." + locationMode.name() + ".text");
    }

    /**
     * Looks up the name of the system a mercenary or pirate campaign would start on when using the mercenary-capital
     * (or pirate-haven) option, mirroring the faction choice made when the campaign is created: the Mercenary faction
     * for mercenaries, and the Tortuga Dominions for pirates (or the default faction if the Dominions are not active
     * on the start date).
     *
     * @param isPirate {@code true} to look up the pirate haven rather than the mercenary capital
     *
     * @return the capital system's name on the selected start date, or {@code null} if it cannot be determined
     */
    private @Nullable String getMercenaryCapitalName(boolean isPirate) {
        if (date == null) {
            return null;
        }

        Factions factions = Factions.getInstance();
        Faction capitalFaction = factions.getFaction(isPirate ? TORTUGA_DOMINIONS_FACTION_CODE
                                                           : MERCENARY_FACTION_CODE);
        if (isPirate && ((capitalFaction == null) || !capitalFaction.validIn(date))) {
            capitalFaction = factions.getDefaultFaction();
        }
        if (capitalFaction == null) {
            return null;
        }

        PlanetarySystem capitalSystem = capitalFaction.getStartingPlanet(campaign, date);
        return (capitalSystem != null) ? capitalSystem.getName(date) : null;
    }

    /**
     * @return the {@link StartingLocationMode} currently selected in the starting-location combo
     */
    private StartingLocationMode getSelectedStartingLocationMode() {
        StartingLocationMode selectedMode = comboStartingLocation.getSelectedItem();
        return (selectedMode != null) ? selectedMode : StartingLocationMode.RANDOM;
    }

    /**
     * Builds the list of factions offered for a specific-faction start, excluding mercenary and pirate factions (which
     * hold no territory of their own).
     *
     * @param date the date used to filter valid factions
     *
     * @return the sorted list of selectable faction displays
     */
    private static List<FactionDisplay> buildStartingLocationFactionDisplays(LocalDate date) {
        List<Faction> factions = Factions.getInstance()
                                       .getChoosableFactions()
                                       .stream()
                                       .filter(faction -> !faction.isMercenary() && !faction.isPirate())
                                       .toList();
        return FactionDisplay.getSortedValidFactionDisplays(factions, date);
    }

    private static DefaultComboBoxModel<FactionDisplay> buildStartingLocationFactionModel(LocalDate date) {
        List<FactionDisplay> factionOptions = buildStartingLocationFactionDisplays(date);
        return new DefaultComboBoxModel<>(factionOptions.toArray(FactionDisplay[]::new));
    }

    /**
     * Shows the starting-location controls relevant to the current mode and faction, and hides the rest. Everything is
     * hidden unless the dialog is in a startup mode, mirroring how the campaign start date is only editable at startup.
     */
    private void updateStartingLocationVisibility() {
        boolean isStartUp = (mode == CampaignOptionsDialogMode.STARTUP)
                                  || (mode == CampaignOptionsDialogMode.STARTUP_ABRIDGED);
        Faction selectedFaction = getFaction();
        // The Bandit Caste always starts at its capital, so the mercenary/pirate starting-location controls don't apply
        boolean isBanditCaste = selectedFaction.isBanditCaste();
        boolean isMercenaryOrPirate = selectedFaction.isMercenary() || (selectedFaction.isPirate() && !isBanditCaste);

        // The capital-vs-hiring-hall choice applies to every campaign
        lblStartingWorld.setVisible(isStartUp);
        startingWorldControl.setVisible(isStartUp);

        // The mode, specific faction, and Deep Periphery controls only apply to mercenary and pirate campaigns
        boolean modeVisible = isStartUp && isMercenaryOrPirate;
        lblStartingLocation.setVisible(modeVisible);
        startingLocationControl.setVisible(modeVisible);

        StartingLocationMode selectedMode = getSelectedStartingLocationMode();

        boolean specificFactionVisible = modeVisible && selectedMode.isSpecificFaction();
        lblStartingLocationFaction.setVisible(specificFactionVisible);
        startingLocationFactionControl.setVisible(specificFactionVisible);

        chkIncludeDeepPeriphery.setVisible(modeVisible && selectedMode.isRandomPeriphery());

        // Refresh the mercenary-capital / pirate-haven label for the current faction
        comboStartingLocation.repaint();

        // Re-layout the form so hidden rows collapse instead of leaving gaps
        if (lblStartingWorld.getParent() != null) {
            lblStartingWorld.getParent().revalidate();
            lblStartingWorld.getParent().repaint();
        }
    }

    /**
     * @return a {@link StartingLocationChoice} built from the current starting-location controls
     */
    private StartingLocationChoice buildStartingLocationChoice() {
        Faction specificFaction = null;
        FactionDisplay selectedDisplay = comboStartingLocationFaction.getSelectedItem();
        if (selectedDisplay != null) {
            specificFaction = selectedDisplay.getFaction();
        }
        // Starting-world combo: index 0 is Faction Capital, index 1 is Random Hiring Hall
        boolean useFactionCapital = comboStartingWorld.getSelectedIndex() == 0;
        return new StartingLocationChoice(getSelectedStartingLocationMode(),
              specificFaction,
              useFactionCapital,
              chkIncludeDeepPeriphery.isSelected());
    }
}
