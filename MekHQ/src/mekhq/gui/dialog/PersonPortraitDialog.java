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

import java.time.LocalDate;
import java.util.List;
import javax.swing.JFrame;

import megamek.client.ui.dialogs.iconChooser.PortraitChooserDialog;
import megamek.client.ui.dialogs.iconChooser.PortraitWindowOptions;
import megamek.common.icons.Portrait;
import mekhq.campaign.Campaign;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.generator.BuiltPortraitGenerator;

/**
 * The portrait window for someone in a campaign. A face that is rolled for them suits what the campaign knows about
 * them: gender, age, primary role and name. Children can only get a finished picture, because there are no children's
 * faces.
 */
public class PersonPortraitDialog extends PortraitChooserDialog {
    /**
     * @param frame    the frame this dialog belongs to
     * @param campaign the campaign
     * @param person   the person whose portrait is shown first
     */
    public PersonPortraitDialog(JFrame frame, Campaign campaign, Person person) {
        this(frame, campaign, person, person.getPortrait());
    }

    /**
     * @param frame    the frame this dialog belongs to
     * @param campaign the campaign
     * @param person   the person the portrait is for
     * @param portrait the portrait to show first, for someone whose new portrait is not saved yet
     */
    public PersonPortraitDialog(JFrame frame, Campaign campaign, Person person, Portrait portrait) {
        this(frame, campaign, person, portrait, List.of(person));
    }

    private PersonPortraitDialog(JFrame frame, Campaign campaign, Person person, Portrait portrait,
          List<Person> people) {
        super(frame, portrait,
              BuiltPortraitGenerator.describe(person, campaign.getCampaignOptions(), campaign.getLocalDate(),
                    ForceHumanResources.getNameFactionFor(campaign.getCampaignOptions(), person)),
              new PortraitWindowOptions(BuiltPortraitGenerator.canAllHaveBuiltFace(people, campaign.getLocalDate()),
                    isAgeFixed(campaign, person),
                    true));
    }

    /**
     * Opens the portrait window and gives the chosen portrait to people in the campaign. If one of them is a child,
     * only finished pictures are offered.
     *
     * @param frame    the frame the window belongs to
     * @param campaign the campaign
     * @param shown    the person whose portrait is shown first
     * @param people   everyone who gets the chosen portrait
     */
    public static void changePortrait(JFrame frame, Campaign campaign, Person shown, List<Person> people) {
        PersonPortraitDialog portraitDialog = new PersonPortraitDialog(frame, campaign, shown, shown.getPortrait(), people);
        if (!portraitDialog.showDialog().isConfirmed()) {
            return;
        }
        Portrait chosen = portraitDialog.getSelectedItem();
        for (Person person : people) {
            if (!person.getPortrait().equals(chosen)) {
                person.setPortrait(chosen);
                BuiltPortraitGenerator.fitImplantsFrom(person, shown, campaign.getCampaignOptions());
                BuiltPortraitGenerator.changeAgeToMatch(person, campaign.getCampaignOptions(),
                      campaign.getLocalDate());
                campaign.getPlayerForce().getHumanResources().personUpdated(campaign, person);
            }
        }
    }

    private static boolean isAgeFixed(Campaign campaign, Person person) {
        CampaignOptions options = campaign.getCampaignOptions();
        LocalDate today = campaign.getLocalDate();
        return BuiltPortraitGenerator.getAgeToShow(options, person.getAge(today)) != null;
    }
}
