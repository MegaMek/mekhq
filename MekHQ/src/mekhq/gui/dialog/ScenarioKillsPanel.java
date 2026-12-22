/*
 * Copyright (C) 2026 The MegaMek Team. All Rights Reserved.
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

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;

import megamek.client.ui.util.UIUtil;
import megamek.common.equipment.GunEmplacement;
import megamek.common.units.KillCredit;
import megamek.common.util.sorter.NaturalOrderComparator;
import mekhq.campaign.ResolveScenarioTracker;
import mekhq.campaign.unit.Unit;

/**
 * The Assign Kills page of the {@link ResolveScenarioWizardDialog}, with one row for each destroyed enemy.
 */
class ScenarioKillsPanel extends JPanel {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.ResolveScenarioWizardDialog";

    private final transient ResolveScenarioTracker tracker;
    /** The units offered in every dropdown, in the same order, after "None". */
    private final transient List<Unit> claimants = new ArrayList<>();
    private final transient Map<KillCredit, JComboBox<String>> killChoices = new LinkedHashMap<>();

    ScenarioKillsPanel(ResolveScenarioTracker tracker) {
        super(new GridBagLayout());
        this.tracker = tracker;

        List<String> claimantNames = new ArrayList<>();
        claimantNames.add(getTextAt(RESOURCE_BUNDLE, "none"));
        for (Unit unit : tracker.getUnits()) {
            if (unit.getEntity() instanceof GunEmplacement) {
                claimants.add(unit);
                claimantNames.add(getFormattedTextAt(RESOURCE_BUNDLE, "kill.autoTurret", unit.getName()));
            } else if (unit.hasCommander()) {
                // If there's no commander we don't need to show anything because we only credit kills to personnel.
                claimants.add(unit);
                claimantNames.add(getFormattedTextAt(RESOURCE_BUNDLE,
                      "kill.claimant",
                      unit.getCommander().getFullTitle(),
                      unit.getName()));
            }
        }

        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        add(new JLabel(getTextAt(RESOURCE_BUNDLE, "kill")), gridBagConstraints);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.weightx = 1.0;
        add(new JLabel(getTextAt(RESOURCE_BUNDLE, "claim")), gridBagConstraints);
        gridBagConstraints.weightx = 0.0;

        List<KillCredit> kills = new ArrayList<>(tracker.getKillCredits());
        kills.sort(Comparator.comparing(KillCredit::victimName, new NaturalOrderComparator()));
        for (KillCredit kill : kills) {
            JComboBox<String> choice = new JComboBox<>(claimantNames.toArray(String[]::new));
            choice.setSelectedIndex(indexOfClaimant(kill.killerId()) + 1);
            killChoices.put(kill, choice);

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy++;
            if (killChoices.size() == kills.size()) {
                gridBagConstraints.weighty = 1.0;
            }
            add(new JLabel(kill.victimName()), gridBagConstraints);
            gridBagConstraints.gridx = 1;
            add(choice, gridBagConstraints);
        }
    }

    private int indexOfClaimant(String unitId) {
        for (int i = 0; i < claimants.size(); i++) {
            if (claimants.get(i).getId().toString().equals(unitId)) {
                return i;
            }
        }
        return -1;
    }

    /** Credits each kill to the unit shown in its dropdown. */
    void updateKillCredits() {
        killChoices.forEach((kill, choice) -> {
            int selected = choice.getSelectedIndex();
            tracker.setKiller(kill, (selected == 0) ? null : claimants.get(selected - 1));
        });
    }
}
