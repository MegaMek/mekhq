/*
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

import static megamek.client.ui.util.UIUtil.scaleForGUI;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.BorderLayout;
import java.awt.EventQueue;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.*;

import megamek.client.ui.comboBoxes.MMComboBox;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.gui.utilities.JMoneyTextField;

/**
 * @author natit
 */
public class AddFundsDialog extends JDialog implements FocusListener {
    private static final MMLogger LOGGER = MMLogger.create(AddFundsDialog.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.AddFundsDialog";

    private JMoneyTextField fundsQuantityField;
    private JFormattedTextField descriptionField;
    private MMComboBox<TransactionType> categoryCombo;
    private JRadioButton creditRadioButton;
    private JRadioButton debitRadioButton;
    private int closedType = JOptionPane.CLOSED_OPTION;

    public AddFundsDialog(final JFrame frame, final boolean modal) {
        super(frame, modal);
        initComponents();
        setUserPreferences();
    }

    private void initComponents() {
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setName("Form");
        setTitle(getTextAt(RESOURCE_BUNDLE, "Form.title"));

        JButton btnAddFunds = new JButton();
        btnAddFunds.setText(getTextAt(RESOURCE_BUNDLE, "btnAddFunds.text"));
        btnAddFunds.setActionCommand(getTextAt(RESOURCE_BUNDLE, "btnAddFunds.actionCommand"));
        btnAddFunds.setName("btnAddFunds");
        btnAddFunds.addActionListener(this::btnAddFundsActionPerformed);

        getContentPane().add(buildFieldsPanel(), BorderLayout.NORTH);
        getContentPane().add(btnAddFunds, BorderLayout.PAGE_END);

        setLocationRelativeTo(getParent());
        pack();
        // A narrower saved window wraps the description below the single visible row.
        setMinimumSize(getSize());
    }

    /**
     * These need to be migrated to the Suite Constants / Suite Options Setup
     */
    private void setUserPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(AddFundsDialog.class);
            this.setName("dialog");
            preferences.manage(new JWindowPreference(this));
        } catch (Exception ex) {
            LOGGER.error("Failed to set user preferences", ex);
        }
    }

    private JPanel buildFieldsPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, scaleForGUI(2), scaleForGUI(2)));

        fundsQuantityField = new JMoneyTextField();
        fundsQuantityField.setText(getTextAt(RESOURCE_BUNDLE, "fundsQuantityField.text"));
        fundsQuantityField.setToolTipText(getTextAt(RESOURCE_BUNDLE, "fundsQuantityField.toolTipText"));
        fundsQuantityField.setName("fundsQuantityField");
        fundsQuantityField.setColumns(10);
        panel.add(fundsQuantityField);

        creditRadioButton = new JRadioButton(getTextAt(RESOURCE_BUNDLE, "creditRadioButton.text"));
        creditRadioButton.setToolTipText(getTextAt(RESOURCE_BUNDLE, "creditRadioButton.toolTipText"));
        creditRadioButton.setName("creditRadioButton");
        creditRadioButton.setSelected(true);
        panel.add(creditRadioButton);

        debitRadioButton = new JRadioButton(getTextAt(RESOURCE_BUNDLE, "debitRadioButton.text"));
        debitRadioButton.setToolTipText(getTextAt(RESOURCE_BUNDLE, "debitRadioButton.toolTipText"));
        debitRadioButton.setName("debitRadioButton");
        panel.add(debitRadioButton);

        ButtonGroup directionButtonGroup = new ButtonGroup();
        directionButtonGroup.add(creditRadioButton);
        directionButtonGroup.add(debitRadioButton);

        categoryCombo = new MMComboBox<>("categoryCombo", TransactionType.values());
        categoryCombo.setSelectedItem(TransactionType.MISCELLANEOUS);
        categoryCombo.setToolTipText(getTextAt(RESOURCE_BUNDLE, "categoryCombo.toolTipText"));
        categoryCombo.setName("categoryCombo");
        panel.add(categoryCombo);

        descriptionField = new JFormattedTextField(getTextAt(RESOURCE_BUNDLE, "descriptionField.text"));
        descriptionField.addActionListener(x -> this.btnAddFundsActionPerformed(null));
        descriptionField.addFocusListener(this);
        descriptionField.setToolTipText(getTextAt(RESOURCE_BUNDLE, "descriptionField.toolTipText"));
        descriptionField.setName("descriptionField");
        descriptionField.setColumns(20);
        panel.add(descriptionField);
        return panel;
    }

    /**
     * Returns the signed amount of this transaction. A debit always removes money, so the entered amount is negated
     * regardless of its sign; a credit uses the entered amount as-is.
     */
    public Money getFundsQuantityField() {
        Money enteredAmount = fundsQuantityField.getMoney();
        if (debitRadioButton.isSelected()) {
            return enteredAmount.absolute().multipliedBy(-1);
        }
        return enteredAmount;
    }

    public String getFundsDescription() {
        return descriptionField.getText();
    }

    public TransactionType getTransactionType() {
        return categoryCombo.getSelectedItem();
    }

    @Override
    public void focusGained(FocusEvent e) {
        if (descriptionField.equals(e.getSource())) {
            SwingUtilities.invokeLater(() -> descriptionField.selectAll());
        }
    }

    @Override
    public void focusLost(FocusEvent e) {
        // not used
    }

    public int getClosedType() {
        return closedType;
    }

    private void btnAddFundsActionPerformed(ActionEvent evt) {
        this.closedType = JOptionPane.OK_OPTION;
        this.setVisible(false);
    }

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        EventQueue.invokeLater(() -> {
            AddFundsDialog dialog = new AddFundsDialog(new JFrame(), true);
            dialog.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    System.exit(0);
                }
            });
            dialog.setVisible(true);
        });
    }
}
