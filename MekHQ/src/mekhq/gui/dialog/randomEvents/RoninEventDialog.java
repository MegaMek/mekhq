/*
 * Copyright (C) 2025 The MegaMek Team. All Rights Reserved.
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
package mekhq.gui.dialog.randomEvents;

import static java.lang.Math.min;
import static megamek.client.ui.util.UIUtil.scaleForGUI;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;

import jakarta.annotation.Nullable;
import megamek.common.ui.FastJScrollPane;
import mekhq.campaign.Campaign;
import mekhq.campaign.personnel.Person;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogCore;
import mekhq.gui.view.PersonViewPanel;

public class RoninEventDialog extends ImmersiveDialogCore {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.RoninOffer";

    /** The tallest the personnel record asks to be; anything beyond this scrolls instead of stretching the dialog. */
    private static final int PERSONNEL_RECORD_PREFERRED_HEIGHT = scaleForGUI(450);
    /** The shortest the personnel record may be squeezed to before the dialog stops shrinking. */
    private static final int PERSONNEL_RECORD_MINIMUM_HEIGHT = scaleForGUI(200);

    public RoninEventDialog(Campaign campaign, Person ronin, String centerMessage, String outOfCharacterMessage) {
        super(campaign,
              ronin,
              ronin, // This is so the Person View panel displays
              centerMessage,
              getButtons(),
              outOfCharacterMessage,
              400,
              true,
              null,
              null,
              true);
    }

    private static List<ButtonLabelTooltipPair> getButtons() {
        ButtonLabelTooltipPair btnAccept = new ButtonLabelTooltipPair(
              getFormattedTextAt(RESOURCE_BUNDLE, "button.fromRonin.accept"), null);

        ButtonLabelTooltipPair btnDeclinePolite = new ButtonLabelTooltipPair(
              getFormattedTextAt(RESOURCE_BUNDLE, "button.fromRonin.decline.polite"), null);

        ButtonLabelTooltipPair btnDeclineNeutral = new ButtonLabelTooltipPair(
              getFormattedTextAt(RESOURCE_BUNDLE, "button.fromRonin.decline.neutral"), null);

        ButtonLabelTooltipPair btnDeclineRude = new ButtonLabelTooltipPair(
              getFormattedTextAt(RESOURCE_BUNDLE, "button.fromRonin.decline.rude"), null);

        return List.of(btnAccept, btnDeclinePolite, btnDeclineNeutral, btnDeclineRude);
    }

    /**
     * Shows the ronin's full personnel record in a scroll pane, so the record keeps its natural width and scrolls
     * vertically instead of being clipped when the dialog is smaller than the record.
     */
    @Override
    protected JPanel buildRightSpeakerPanel(@Nullable Person speaker, Campaign campaign) {
        PersonViewPanel personViewPanel = new PersonViewPanel(speaker, campaign, campaign.getGUI());
        Dimension recordPreferredSize = personViewPanel.getPreferredSize();

        FastJScrollPane recordScrollPane = new FastJScrollPane(personViewPanel);
        recordScrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        recordScrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        recordScrollPane.setBorder(BorderFactory.createEmptyBorder());
        recordScrollPane.getVerticalScrollBar().setUnitIncrement(scaleForGUI(16));

        // Leave room for the scroll bar so it never covers the record's right-hand column
        int recordWidth = recordPreferredSize.width + recordScrollPane.getVerticalScrollBar().getPreferredSize().width;
        recordScrollPane.setPreferredSize(new Dimension(recordWidth,
              min(recordPreferredSize.height, PERSONNEL_RECORD_PREFERRED_HEIGHT)));
        // Without a minimum width the layout squeezes the record to a sliver whenever the dialog is narrower than
        // its preferred size
        recordScrollPane.setMinimumSize(new Dimension(recordWidth,
              min(recordPreferredSize.height, PERSONNEL_RECORD_MINIMUM_HEIGHT)));

        SwingUtilities.invokeLater(() -> recordScrollPane.getVerticalScrollBar().setValue(0));

        JPanel speakerBox = new JPanel(new BorderLayout());
        speakerBox.setOpaque(false);
        speakerBox.add(recordScrollPane, BorderLayout.CENTER);
        return speakerBox;
    }

    /** Lets the personnel record share any extra width when the dialog is widened. */
    @Override
    protected double getRightSpeakerWeightX() {
        return 1;
    }
}
