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
package mekhq.campaign.work;

import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;

import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.Nullable;
import megamek.common.TargetRollModifier;
import megamek.common.enums.TechBase;
import megamek.common.rolls.TargetRoll;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.personnel.skills.SkillCheck;
import mekhq.campaign.universe.PlanetarySystem;

/**
 * The planet's own modifiers to an acquisition roll under Planetary Acquisition: its tech level, industry and output.
 * The daily search adds them for each system it tries. The screens that show acquisition odds add those of the world
 * in the search's range with the best modifiers, so a target number shown as 3+ is the best one the search can roll
 * against.
 */
public final class PlanetaryAcquisitionModifiers {
    private static final MMLogger LOGGER = MMLogger.create(PlanetaryAcquisitionModifiers.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.ActionCheck";

    private PlanetaryAcquisitionModifiers() {}

    /**
     * @param campaign    the campaign
     * @param acquisition what is being bought
     * @param system      the system the purchase is tried in, or {@code null} when it is not tied to one
     *
     * @return the modifiers buying in that system adds, empty when there is no system
     */
    public static List<TargetRollModifier> forSystem(Campaign campaign, IAcquisitionWork acquisition,
          @Nullable PlanetarySystem system) {
        if (system == null) {
            return List.of();
        }
        boolean isClanItem = acquisition.getTechBase() == TechBase.CLAN;
        return system.getPrimaryPlanet()
                     .getAcquisitionMods(campaign.getLocalDate(), campaign.getCampaignOptions(),
                           campaign.getPlayerForce().getFaction(), isClanItem);
    }

    /**
     * Adds the planet modifiers of the best world in the daily search's range to an acquisition check that is only
     * shown to the player, when Planetary Acquisition is on.
     *
     * @param campaign    the campaign
     * @param acquisition what is being bought
     * @param check       the check to show
     *
     * @return the same check, with the best world's modifiers when they apply
     */
    public static SkillCheck addForSearchArea(Campaign campaign, IAcquisitionWork acquisition, SkillCheck check) {
        return check.withExternalModifiers(forSearchArea(campaign, acquisition));
    }

    /**
     * Adds the planet modifiers of the best world in the daily search's range to acquisition modifiers that are only
     * shown to the player, when Planetary Acquisition is on. Modifiers that already settle the outcome are left as they
     * are.
     *
     * @param campaign    the campaign
     * @param acquisition what is being bought
     * @param modifiers   the modifiers to show, such as those from {@link Campaign#getAcquisitionModifiers}
     *
     * @return the same modifiers, with the best world's modifiers when they apply
     */
    public static TargetRoll addForSearchArea(Campaign campaign, IAcquisitionWork acquisition,
          TargetRoll modifiers) {
        if (modifiers.needsRoll()) {
            forSearchArea(campaign, acquisition).forEach(modifiers::addModifier);
        }
        return modifiers;
    }

    private static List<TargetRollModifier> forSearchArea(Campaign campaign, IAcquisitionWork acquisition) {
        if (!campaign.getCampaignOptions().get(CampaignOption.USE_PLANETARY_ACQUISITION)) {
            return List.of();
        }
        // an order is searched for around where it is delivered: its base, or the force
        PlanetarySystem origin = campaign.getPlanetaryAcquisitionOrigin(acquisition);
        if (origin == null) {
            LOGGER.trace("[Acquisition] {}: no system to search around, so the shown odds leave out planet modifiers",
                  acquisition.getAcquisitionName());
            return List.of();
        }
        return forBestSystem(campaign, acquisition, campaign.getPlanetaryAcquisitionSystems(origin));
    }

    /**
     * The daily search tries every world in its range, so the best target number it can roll against is the one on
     * the world whose modifiers add up to the least. Worlds that cannot supply the item at all are passed over, as the
     * search passes them over. Each modifier returned names its world, so the player can see where the odds come
     * from.
     *
     * @param campaign    the campaign
     * @param acquisition what is being bought
     * @param systems     the systems the daily search tries, in the order it tries them
     *
     * @return the modifiers of the world with the lowest total, the first of them on a tie; or a single impossible
     *       modifier saying why when no world in {@code systems} can supply the item
     */
    static List<TargetRollModifier> forBestSystem(Campaign campaign, IAcquisitionWork acquisition,
          List<PlanetarySystem> systems) {
        int maxJumps = campaign.getCampaignOptions().get(CampaignOption.MAX_JUMPS_PLANETARY_ACQUISITION);
        if (systems.isEmpty()) {
            return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                  getFormattedTextAt(RESOURCE_BUNDLE, "acquisition.modifier.noInhabitedWorld", maxJumps)));
        }

        PlanetarySystem bestSystem = null;
        List<TargetRollModifier> bestModifiers = List.of();
        int bestTotal = Integer.MAX_VALUE;
        for (PlanetarySystem system : systems) {
            List<TargetRollModifier> modifiers = forSystem(campaign, acquisition, system);
            if (findImpossibleModifier(modifiers) != null) {
                continue;
            }
            int total = modifiers.stream().mapToInt(TargetRollModifier::value).sum();
            if (total < bestTotal) {
                bestSystem = system;
                bestModifiers = modifiers;
                bestTotal = total;
            }
        }

        if (bestSystem == null) {
            PlanetarySystem nearestSystem = systems.getFirst();
            TargetRollModifier nearestRefusal = findImpossibleModifier(forSystem(campaign, acquisition,
                  nearestSystem));
            String reason = (nearestRefusal == null) ? "" : nearestRefusal.getDesc();
            return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                  getFormattedTextAt(RESOURCE_BUNDLE, "acquisition.modifier.noWorldCanSupply", maxJumps,
                        nearestSystem.getPrintableName(campaign.getLocalDate()), reason)));
        }

        String bestSystemName = bestSystem.getPrintableName(campaign.getLocalDate());
        LOGGER.trace("[Acquisition] {}: shown odds use {}, the best of {} systems in range",
              acquisition.getAcquisitionName(), bestSystemName, systems.size());
        List<TargetRollModifier> namedModifiers = new ArrayList<>(bestModifiers.size());
        for (TargetRollModifier modifier : bestModifiers) {
            namedModifiers.add(new TargetRollModifier(modifier.value(),
                  getFormattedTextAt(RESOURCE_BUNDLE, "acquisition.modifier.onWorld", bestSystemName,
                        modifier.getDesc()),
                  modifier.cumulative()));
        }
        return namedModifiers;
    }

    private static @Nullable TargetRollModifier findImpossibleModifier(List<TargetRollModifier> modifiers) {
        for (TargetRollModifier modifier : modifiers) {
            if (modifier.value() == TargetRoll.IMPOSSIBLE) {
                return modifier;
            }
        }
        return null;
    }
}
